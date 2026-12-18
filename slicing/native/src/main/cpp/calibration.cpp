#include <algorithm>
#include <cmath>
#include <cstdio>
#include <functional>
#include <limits>
#include <mutex>

#include <boost/filesystem.hpp>

#include "engine_context.hpp"
#include "project_3mf.hpp"
#include "settings_dialogs.hpp"
#include "tab_printer.hpp"
#include "libslic3r/Arrange.hpp"
#include "libslic3r/CutUtils.hpp"
#include "libslic3r/Flow.hpp"
#include "libslic3r/Geometry.hpp"
#include "libslic3r/Model.hpp"
#include "libslic3r/ParameterUtils.hpp"
#include "libslic3r/PresetBundle.hpp"
#include "libslic3r/Utils.hpp"
#include "libslic3r/calib.hpp"

namespace orcinus::orca {

namespace detail {

Slic3r::Calib_Params calib_params(const CalibrationParams& params)
{
    Slic3r::Calib_Params calib;
    calib.mode = static_cast<Slic3r::CalibMode>(params.mode);
    calib.extruder_id = params.extruder_id;
    calib.start = params.start;
    calib.end = params.end;
    calib.step = params.step;
    calib.print_numbers = params.print_numbers;
    calib.freqStartX = params.freq_start_x;
    calib.freqEndX = params.freq_end_x;
    calib.freqStartY = params.freq_start_y;
    calib.freqEndY = params.freq_end_y;
    calib.test_model = params.test_model;
    calib.shaper_type = params.shaper_type;
    calib.accelerations = params.accelerations;
    calib.speeds = params.speeds;
    calib.vfa_layer_height = params.vfa_layer_height;
    calib.nozzle_based_resize = params.nozzle_based_resize;
    return calib;
}

}  // namespace detail

namespace {

// set_config_values() of Plater.cpp: every value of the option at key, one per
// extruder variant, set to value; nothing when the config has no such option.
template <typename T, typename OptionType>
void set_config_values(Slic3r::DynamicPrintConfig* config, const std::string& key, T value)
{
    auto config_opt = config->option<OptionType>(key);
    if (config_opt) {
        for (size_t i = 0; i < config_opt->values.size(); ++i) {
            config_opt->values[i] = value;
        }
    }
}

// zero_pressure_advance_where_disabled() of Plater.cpp: a calibration print
// sets pressure advance explicitly to 0 on each extruder variant that has it
// disabled, so the value stored in the printer does not skew the result.
// Variants with pressure advance enabled keep their own value.
void zero_pressure_advance_where_disabled(Slic3r::DynamicPrintConfig* filament_config)
{
    using namespace Slic3r;
    auto enable_pa = filament_config->option<ConfigOptionBools>("enable_pressure_advance");
    auto pa = filament_config->option<ConfigOptionFloats>("pressure_advance");
    auto adaptive_pa = filament_config->option<ConfigOptionBools>("adaptive_pressure_advance");
    if (!enable_pa || !pa || !adaptive_pa || pa->empty() || adaptive_pa->empty())
        return;
    // All variant keys share the variant count; widen a short one rather than index past it.
    if (pa->size() < enable_pa->size())
        pa->resize(enable_pa->size());
    if (adaptive_pa->size() < enable_pa->size())
        adaptive_pa->resize(enable_pa->size());
    for (size_t variant = 0; variant < enable_pa->size(); ++variant) {
        if (enable_pa->get_at(variant))
            continue;
        enable_pa->values[variant] = true;
        pa->values[variant] = 0.0;
        adaptive_pa->values[variant] = false;
    }
}

// update_speed_parameter() of CalibUtils.cpp: the speed at key of every
// extruder's variant set to what the filament's volumetric speed allows for
// the process's line width and layer height.
void update_speed_parameter(Slic3r::PresetBundle& bundle, const std::string& key)
{
    using namespace Slic3r;
    auto& printer_config = bundle.printers.get_edited_preset().config;
    auto& filament_config = bundle.filaments.get_edited_preset().config;
    auto& print_config = bundle.prints.get_edited_preset().config;

    int extruder_nums = bundle.get_printer_extruder_count();
    std::vector<int> extruder_types = printer_config.option<ConfigOptionEnumsGeneric>("extruder_type")->values;
    std::vector<int> nozzle_volume_types = bundle.project_config.option<ConfigOptionEnumsGeneric>("nozzle_volume_type")->values;

    float nozzle_diameter = printer_config.option<ConfigOptionFloats>("nozzle_diameter")->values[0];
    float layer_height = print_config.option<ConfigOptionFloat>("layer_height")->value;
    float line_width = print_config.get_abs_value("line_width", nozzle_diameter);
    if (line_width <= 0.) line_width = Flow::auto_extrusion_width(frPerimeter, nozzle_diameter);

    Flow flow = Flow(line_width, layer_height, nozzle_diameter);

    for (size_t i = 0; i < size_t(extruder_nums); ++i) {
        int index = get_index_for_extruder_parameter(filament_config, "filament_max_volumetric_speed", int(i), ExtruderType(extruder_types[i]), NozzleVolumeType(nozzle_volume_types[i]));
        double filament_max_volumetric_speed = filament_config.option<ConfigOptionFloats>("filament_max_volumetric_speed")->get_at(index);
        double max_speed = filament_max_volumetric_speed / flow.mm3_per_mm();

        index = get_index_for_extruder_parameter(print_config, key, int(i), ExtruderType(extruder_types[i]), NozzleVolumeType(nozzle_volume_types[i]));
        ConfigOptionFloatsNullable* speed_opt = print_config.option<ConfigOptionFloatsNullable>(key);
        speed_opt->values[index] = max_speed;
    }
}

// generate_max_speed_parameter_value() of CalibUtils.cpp: the speed at key of
// every extruder's variant, capped at what the filament's volumetric speed
// allows for the test's line width and layer height, as the flow rate tests
// print it.
std::vector<double> generate_max_speed_parameter_value(Slic3r::PresetBundle& bundle, const std::string& key, const float line_width, const float layer_height,
                                                       const bool linear, const int pass)
{
    using namespace Slic3r;
    auto& printer_config = bundle.printers.get_edited_preset().config;
    auto& filament_config = bundle.filaments.get_edited_preset().config;
    auto& print_config = bundle.prints.get_edited_preset().config;

    int extruder_nums = bundle.get_printer_extruder_count();
    std::vector<int> extruder_types = printer_config.option<ConfigOptionEnumsGeneric>("extruder_type")->values;
    std::vector<int> nozzle_volume_types = bundle.project_config.option<ConfigOptionEnumsGeneric>("nozzle_volume_type")->values;

    float nozzle_diameter = printer_config.option<ConfigOptionFloats>("nozzle_diameter")->values[0];

    Flow flow = Flow(line_width, layer_height, nozzle_diameter);

    std::vector<double> speed_values;
    speed_values.reserve(extruder_nums * nozzle_volume_types.size());

    for (size_t i = 0; i < size_t(extruder_nums); ++i) {
        int index = get_index_for_extruder_parameter(filament_config, "filament_max_volumetric_speed", int(i), ExtruderType(extruder_types[i]),
                                                     NozzleVolumeType(nozzle_volume_types[i]));
        double filament_max_volumetric_speed = filament_config.option<ConfigOptionFloats>("filament_max_volumetric_speed")->get_at(index);
        double cur_flowrate = filament_config.option<ConfigOptionFloats>("filament_flow_ratio")->get_at(index);
        double max_speed = linear ? filament_max_volumetric_speed / (flow.mm3_per_mm() * (cur_flowrate + (pass == 2 ? 0.035 : 0.05)) / cur_flowrate) :
                                    filament_max_volumetric_speed / (flow.mm3_per_mm() * (pass == 1 ? 1.2 : 1));

        index = get_index_for_extruder_parameter(print_config, key, int(i), ExtruderType(extruder_types[i]), NozzleVolumeType(nozzle_volume_types[i]));
        ConfigOptionFloatsNullable* speed_opt = print_config.option<ConfigOptionFloatsNullable>(key);
        double speed_value = std::floor(std::min(speed_opt->values[index], max_speed));
        for (size_t v_id = 0; v_id < nozzle_volume_types.size(); ++v_id) {
            speed_values.emplace_back(speed_value);
        }
    }
    return speed_values;
}

// Plater::add_model() of a calibration's model on the plate the new project
// left empty (Plater::priv::load_files): read from OrcaSlicer's resources,
// turned by preferred_orientation, centred around its origin, and standing on
// the plate's centre.
Slic3r::ModelObject* add_calibration_model(Slic3r::Model& model, const std::string& file, const Slic3r::DynamicPrintConfig& config)
{
    const std::string path = Slic3r::resources_dir() + "/calib/" + file;
    Slic3r::Model read = Slic3r::Model::read_from_file(path, nullptr, nullptr, Slic3r::LoadStrategy::LoadModel);
    if (read.objects.empty()) {
        throw Slic3r::RuntimeError("The calibration model " + path + " is empty");
    }
    Slic3r::ModelObject* object = model.add_object(*read.objects.front());
    if (object->name.empty()) {
        object->name = boost::filesystem::path(path).filename().string();
    }
    object->rotate(Slic3r::Geometry::deg2rad(config.opt_float("preferred_orientation")), Slic3r::Axis::Z);
    object->center_around_origin(false);
    object->clear_instances();
    Slic3r::ModelInstance* instance = object->add_instance();
    const Slic3r::Vec2d center = detail::bed_center(config);
    instance->set_offset({center.x(), center.y(), 0.0});
    object->ensure_on_bed(false);
    return object;
}

// Plater::add_model() of a calibration's 3MF file on the plate the new
// project left empty (Plater::priv::load_files() of a file loaded as
// geometry): its objects as the file placed them, standing on the plate and
// gathered around its centre as they stood to each other.
std::vector<Slic3r::ModelObject*> add_calibration_3mf(
    Slic3r::Model& model,
    const std::string& file,
    const Slic3r::DynamicPrintConfig& config,
    detail::SettingsDialogs& dialogs,
    detail::Archive3mf& archive
)
{
    const std::string path = Slic3r::resources_dir() + "/calib/" + file;
    Slic3r::Model read = detail::read_3mf(path, false, config, dialogs, archive);
    if (read.objects.empty()) {
        throw Slic3r::RuntimeError("The calibration model " + path + " is empty");
    }
    for (Slic3r::ModelObject* object : read.objects) {
        if (!object->instances.empty()) {
            object->ensure_on_bed(false);
        }
    }
    read.center_instances_around_point(detail::bed_center(config));
    std::vector<Slic3r::ModelObject*> objects;
    for (const Slic3r::ModelObject* object : read.objects) {
        Slic3r::ModelObject* added = model.add_object(*object);
        added->sort_volumes(true);
        if (added->instances.empty()) {
            added->center_around_origin();
            const Slic3r::Vec2d center = detail::bed_center(config);
            added->add_instance()->set_offset({center.x(), center.y(), 0.0});
        }
        added->ensure_on_bed(false);
        objects.push_back(added);
    }
    return objects;
}

// Selection::scale() of the objects load_files() selected, relative to the
// world: around the centre of their bounding box (Selection::setup_cache()),
// their places spreading with them; then GLCanvas3D::do_scale(), which drops
// every copy onto the bed.
void scale_selection(const std::vector<Slic3r::ModelObject*>& objects, const Slic3r::Vec3d& scale)
{
    // Selection::get_bounding_box(): the convex hulls of the selected volumes.
    Slic3r::BoundingBoxf3 box;
    for (const Slic3r::ModelObject* object : objects) {
        for (std::size_t instance = 0; instance < object->instances.size(); ++instance) {
            box.merge(object->instance_convex_hull_bounding_box(instance));
        }
    }
    // Selection::transform_instance_relative() about m_cache.dragging_center.
    const Slic3r::Vec3d pivot = box.center();
    const Slic3r::Transform3d transform = Slic3r::Geometry::translation_transform(pivot) * Slic3r::Geometry::scale_transform(scale) *
                                          Slic3r::Geometry::translation_transform(-pivot);
    for (Slic3r::ModelObject* object : objects) {
        for (Slic3r::ModelInstance* instance : object->instances) {
            instance->set_transformation(Slic3r::Geometry::Transformation(transform * instance->get_matrix()));
        }
        object->invalidate_bounding_box();
    }
    // Fixes sinking/flying instances (snaps object to buildplate)
    for (Slic3r::ModelObject* object : objects) {
        for (std::size_t instance = 0; instance < object->instances.size(); ++instance) {
            const double shift_z = object->get_instance_min_z(instance);
            if (shift_z != 0.0) {
                object->translate_instance(instance, Slic3r::Vec3d(0.0, 0.0, -shift_z));
            }
        }
    }
}

// adjust_settings_for_flowrate_calib() of Plater.cpp: the objects scaled to
// ten layers (and to the nozzle when it is much larger than 0.6 mm), their
// infill speeds kept within the filament's volumetric speed, each object's
// flow ratio from its name (flowrate_xxx), and the process at the layer the
// test prints with. For the linear (YOLO) test, pass 1 is the normal version
// and pass 2 the one for perfectionists.
void adjust_settings_for_flowrate_calib(
    std::vector<Slic3r::ModelObject*>& objects,
    bool linear,
    int pass,
    Slic3r::InfillPattern pattern,
    Slic3r::PresetBundle& bundle
)
{
    using namespace Slic3r;
    auto print_config = &bundle.prints.get_edited_preset().config;
    auto printer_config = &bundle.printers.get_edited_preset().config;
    auto filament_config = &bundle.filaments.get_edited_preset().config;

    /// -- scale --
    // model is created for a 0.4 nozzle, scale z with nozzle size.
    const ConfigOptionFloats* nozzle_diameter_config = printer_config->option<ConfigOptionFloats>("nozzle_diameter");
    assert(nozzle_diameter_config->values.size() > 0);
    float nozzle_diameter = nozzle_diameter_config->values[0];
    float xyScale = nozzle_diameter / 0.6;
    //scale z to have 10 layers
    // 2 bottom, 5 top, 3 sparse infill
    double first_layer_height = print_config->option<ConfigOptionFloat>("initial_layer_print_height")->value;
    double layer_height = nozzle_diameter / 2.0; // prefer 0.2 layer height for 0.4 nozzle
    first_layer_height = std::max(first_layer_height, layer_height);

    float zscale = (first_layer_height + 9 * layer_height) / 2;
    // only enlarge
    if (xyScale > 1.2) {
        scale_selection(objects, {xyScale, xyScale, zscale});
    } else {
        scale_selection(objects, {1, 1, zscale});
    }

    auto cur_flowrate = filament_config->option<ConfigOptionFloats>("filament_flow_ratio")->get_at(0); // TODO: per-filament param
    // Cap the speeds for the extrusion the test prints, not the profile's line width and layer height
    const float infill_line_width = nozzle_diameter * 1.2f;
    std::vector<double> internal_solid_speeds = generate_max_speed_parameter_value(bundle, "internal_solid_infill_speed", infill_line_width, layer_height, linear, pass);
    std::vector<double> top_surface_speeds = generate_max_speed_parameter_value(bundle, "top_surface_speed", infill_line_width, layer_height, linear, pass);

    // adjust parameters
    for (auto _obj : objects) {
        _obj->ensure_on_bed();
        _obj->config.set_key_value("wall_loops", new ConfigOptionInt(1));
        _obj->config.set_key_value("only_one_wall_top", new ConfigOptionBool(true));
        _obj->config.set_key_value("thick_internal_bridges", new ConfigOptionBool(false));
        _obj->config.set_key_value("enable_extra_bridge_layer", new ConfigOptionEnum<EnableExtraBridgeLayer>(eblDisabled));
        _obj->config.set_key_value("internal_bridge_density", new ConfigOptionPercent(100));
        _obj->config.set_key_value("sparse_infill_density", new ConfigOptionPercent(35));
        _obj->config.set_key_value("min_width_top_surface", new ConfigOptionFloatOrPercent(100,true));
        _obj->config.set_key_value("bottom_shell_layers", new ConfigOptionInt(2));
        _obj->config.set_key_value("top_shell_layers", new ConfigOptionInt(5));
        _obj->config.set_key_value("top_shell_thickness", new ConfigOptionFloat(0));
        _obj->config.set_key_value("bottom_shell_thickness", new ConfigOptionFloat(0));
        _obj->config.set_key_value("detect_thin_wall", new ConfigOptionBool(true));
        _obj->config.set_key_value("filter_out_gap_fill", new ConfigOptionFloat(0));
        _obj->config.set_key_value("sparse_infill_pattern", new ConfigOptionEnum<InfillPattern>(ipRectilinear));
        _obj->config.set_key_value("top_surface_line_width", new ConfigOptionFloatOrPercent(infill_line_width, false));
        _obj->config.set_key_value("internal_solid_infill_line_width", new ConfigOptionFloatOrPercent(infill_line_width, false));
        // ORCA: use the pattern parameter
        _obj->config.set_key_value("top_surface_pattern", new ConfigOptionEnum<InfillPattern>(pattern));
        const auto *top_solid_flow = dynamic_cast<const ConfigOptionFloatsNullable *>(_obj->config.option("top_solid_infill_flow_ratio"));
        _obj->config.set_key_value("top_solid_infill_flow_ratio",
                                   new ConfigOptionFloatsNullable(top_solid_flow ? top_solid_flow->size() : 1, 1.0f));
        _obj->config.set_key_value("infill_direction", new ConfigOptionFloat(45));
        _obj->config.set_key_value("solid_infill_direction", new ConfigOptionFloat(135));
        _obj->config.set_key_value("center_of_surface_pattern", new ConfigOptionEnum<CenterOfSurfacePattern>(CenterOfSurfacePattern::Each_Surface));
        _obj->config.set_key_value("separated_infills", new ConfigOptionBool(false));
        _obj->config.set_key_value("align_infill_direction_to_model", new ConfigOptionBool(true));
        _obj->config.set_key_value("ironing_type", new ConfigOptionEnum<IroningType>(IroningType::NoIroning));
        _obj->config.set_key_value("internal_solid_infill_speed", new ConfigOptionFloatsNullable(internal_solid_speeds));
        _obj->config.set_key_value("top_surface_speed", new ConfigOptionFloatsNullable(top_surface_speeds));
        _obj->config.set_key_value("seam_slope_type", new ConfigOptionEnum<SeamScarfType>(SeamScarfType::None));
        _obj->config.set_key_value("gap_fill_target", new ConfigOptionEnum<GapFillTarget>(GapFillTarget::gftNowhere));
        print_config->set_key_value("max_volumetric_extrusion_rate_slope", new ConfigOptionFloat(0));
        // ORCA: request the calibration's special toolpath order (chords first, center spiral
        // last and inside-out) so opposing directions collide into the tactile lip the test
        // reads. The special order only applies while the fill order is Default, so reset the
        // profile's fill order on the calibration objects; changing the setting on the object
        // afterwards deliberately overrides the special order.
        _obj->config.set_key_value("calib_flowrate_topinfill_special_order", new ConfigOptionBool(true));
        _obj->config.set_key_value("top_surface_fill_order", new ConfigOptionEnum<SurfaceFillOrder>(SurfaceFillOrder::Default));

        // extract flowrate from name, filename format: flowrate_xxx
        std::string obj_name = _obj->name;
        assert(obj_name.length() > 9);
        obj_name = obj_name.substr(9);
        if (obj_name[0] == 'm')
            obj_name[0] = '-';
        // Orca: force set locale to C to avoid parsing error; the engine keeps
        // the C locale throughout.
        auto              modifier  = 1.0f;
        try {
            modifier = stof(obj_name);
        } catch (...) {
        }

        if(linear)
            _obj->config.set_key_value("print_flow_ratio", new ConfigOptionFloat((cur_flowrate + modifier)/cur_flowrate));
        else
            _obj->config.set_key_value("print_flow_ratio", new ConfigOptionFloat(1.0f + modifier/100.f));

    }

    print_config->set_key_value("layer_height", new ConfigOptionFloat(layer_height));
    print_config->set_key_value("alternate_extra_wall", new ConfigOptionBool(false));
    print_config->set_key_value("initial_layer_print_height", new ConfigOptionFloat(first_layer_height));
    print_config->set_key_value("reduce_crossing_wall", new ConfigOptionBool(true));
    print_config->set_key_value("enable_wrapping_detection", new ConfigOptionBool(false));
}

// Plater::cut_horizontal() at height z of the object's copy: the part the
// attributes keep takes the object's place (apply_cut_object_to_model).
Slic3r::ModelObject* cut_horizontal(Slic3r::Model& model, Slic3r::ModelObject* object, double z, Slic3r::ModelObjectCutAttributes attributes)
{
    const Slic3r::Vec3d instance_offset = object->instances.front()->get_offset();
    Slic3r::Cut cut(object, 0, Slic3r::Geometry::translation_transform(z * Slic3r::Vec3d::UnitZ() - instance_offset), attributes);
    const Slic3r::ModelObjectPtrs& new_objects = cut.perform_with_plane();
    if (new_objects.empty()) {
        return object;
    }
    // The cut's objects are its own until it ends.
    Slic3r::ModelObject* kept = model.add_object(*new_objects.front());
    model.delete_object(object);
    kept->ensure_on_bed(false);
    return kept;
}

// belt_calib_rotation_params() of Plater.cpp (ORCA-Belt): belt slicing turns
// every mesh by a global pre-slice rotation R(angle, axis) so the slicing
// planes match the tilted gantry (BeltTransform.hpp). The calibration models
// are designed for upright slicing, so counter-rotating each of them by the
// inverse rotation in world space keeps every test's designed meaning; the
// object then leans over the belt, and per-object supports fill the wedge
// between its bottom face and the belt. False for a printer other than a belt
// printer, and for a Z rotation (an in-plane spin) or none, which slice upright.
bool belt_calib_rotation_params(const Slic3r::PresetBundle& bundle, double& angle_rad, Slic3r::Vec3d& axis)
{
    using namespace Slic3r;
    const DynamicPrintConfig& printer_config = bundle.printers.get_edited_preset().config;
    const auto* belt_opt = printer_config.option<ConfigOptionBool>("belt_printer");
    if (belt_opt == nullptr || !belt_opt->value)
        return false;
    const auto* axis_opt = printer_config.option<ConfigOptionEnum<BeltRotationAxis>>("belt_slice_rotation");
    const auto* angle_opt = printer_config.option<ConfigOptionFloat>("belt_slice_rotation_angle");
    if (axis_opt == nullptr || angle_opt == nullptr)
        return false;
    switch (axis_opt->value) {
    case BeltRotationAxis::X: axis = Vec3d::UnitX(); break;
    case BeltRotationAxis::Y: axis = Vec3d::UnitY(); break;
    // Z rotation is an in-plane spin and None means no tilt; objects already
    // slice upright in those cases and need no special handling.
    default: return false;
    }
    angle_rad = -Geometry::deg2rad(angle_opt->value);
    return std::abs(angle_rad) > EPSILON;
}

// is_belt_printer_selected() of calib_dlg.cpp: belt_printer of the edited printer preset.
bool is_belt_printer_selected(const Slic3r::PresetBundle& bundle)
{
    const auto* opt = bundle.printers.get_edited_preset().config.option<Slic3r::ConfigOptionBool>("belt_printer");
    return opt != nullptr && opt->value;
}

// belt_calib_flip_ringing_tower() (ORCA-Belt): the ringing tower turned 180° about
// Z before the belt counter-rotation, so its sloped face leans over the belt and
// the support wedge gets much smaller.
void belt_calib_flip_ringing_tower(Slic3r::Model& model, const Slic3r::PresetBundle& bundle)
{
    double angle_rad = 0.;
    Slic3r::Vec3d axis = Slic3r::Vec3d::UnitX();
    if (belt_calib_rotation_params(bundle, angle_rad, axis) && !model.objects.empty())
        model.objects.front()->rotate(M_PI, Slic3r::Vec3d::UnitZ());
}

// Plater::_calib_apply_belt_mode() (ORCA-Belt): on a belt printer every
// calibration object of one copy is counter-rotated the way the rotate gizmo
// would and dropped to the bed, with manual tree supports (hybrid, whose
// non-organic generator hosts the belt-floor extension of TreeSupport::generate())
// that fill only the wedge under its floating bottom face, and no skirt, which
// would lie in the first slicing plane above the belt. The rows of a multi-part
// test open up along the belt just enough for each wedge's shadow.
void calib_apply_belt_mode(Slic3r::Model& model, Slic3r::PresetBundle& bundle)
{
    using namespace Slic3r;
    double angle_rad = 0.;
    Vec3d axis = Vec3d::UnitX();
    if (!belt_calib_rotation_params(bundle, angle_rad, axis))
        return;

    auto print_config = &bundle.prints.get_edited_preset().config;
    // Spiral vase stays enabled where the tests request it: the support wedge
    // lies strictly below the object, support layers never spiralize, and the
    // spiral/support exclusivity check only applies to globally enabled supports.
    // A skirt would be drawn in the first slicing plane, which lies mostly
    // above the belt surface.
    print_config->set_key_value("skirt_loops", new ConfigOptionInt(0));

    const Matrix3d cancel_rotation = Eigen::AngleAxisd(angle_rad, axis).toRotationMatrix();
    std::vector<ModelObject*> objects;
    for (ModelObject* obj : model.objects) {
        if (obj->instances.size() != 1)
            continue;
        objects.emplace_back(obj);

        // Manual tree support: only the floating bottom face gets a support
        // wedge, leaving the test features untouched. The style is pinned to
        // hybrid because the default style resolves to organic.
        obj->config.set_key_value("enable_support", new ConfigOptionBool(true));
        obj->config.set_key_value("support_type", new ConfigOptionEnum<SupportType>(stTree));
        obj->config.set_key_value("support_style", new ConfigOptionEnum<SupportMaterialStyle>(smsTreeHybrid));
        obj->config.set_key_value("support_on_build_plate_only", new ConfigOptionBool(false));
        // With the default base pattern, tree support base areas print as
        // hollow outlines (no infill) — the wedge needs a real pattern.
        obj->config.set_key_value("support_base_pattern", new ConfigOptionEnum<SupportMaterialPattern>(smpRectilinear));

        // Counter-rotate exactly the way the rotate gizmo would: rotation on
        // the instance, then a plain drop to the bed.
        ModelInstance* inst = obj->instances.front();
        inst->rotate(cancel_rotation);
        obj->invalidate_bounding_box();
        obj->ensure_on_bed();
    }

    // Each object's support wedge extends upstream of it by roughly its own
    // depth (at 45°): keep the grid rows of the test layouts together and open
    // up the space between rows just enough for the wedge shadow.
    if (objects.size() > 1) {
        std::vector<ModelObject*> sorted_objs = objects;
        std::sort(sorted_objs.begin(), sorted_objs.end(), [](const ModelObject* a, const ModelObject* b) {
            return a->instances.front()->get_offset(Y) < b->instances.front()->get_offset(Y);
        });
        std::vector<std::vector<ModelObject*>> rows;
        double row_y = std::numeric_limits<double>::quiet_NaN();
        for (ModelObject* o : sorted_objs) {
            const double oy = o->instances.front()->get_offset(Y);
            if (rows.empty() || oy - row_y > 1.)
                rows.emplace_back();
            rows.back().emplace_back(o);
            row_y = oy;
        }
        const double wedge_factor = std::abs(std::tan(angle_rad));
        double cursor = std::numeric_limits<double>::quiet_NaN();
        for (std::vector<ModelObject*>& row : rows) {
            double rmin = std::numeric_limits<double>::max();
            double rmax = std::numeric_limits<double>::lowest();
            for (ModelObject* o : row) {
                const BoundingBoxf3 bb = o->instance_bounding_box(0);
                rmin = std::min(rmin, bb.min.y());
                rmax = std::max(rmax, bb.max.y());
            }
            if (std::isnan(cursor))
                cursor = rmin; // the first row anchors the layout
            const double shift = cursor - rmin;
            for (ModelObject* o : row) {
                ModelInstance* inst = o->instances.front();
                inst->set_offset(Y, inst->get_offset(Y) + shift);
                o->invalidate_bounding_box();
            }
            cursor += (rmax - rmin) * (1. + wedge_factor) + 5.;
        }
    }
}

// belt_temp_tower_asset(): the belt provini tower (Calib_Params::test_model 1)
// is one embossed model per temperature range, under resources/calib.
std::string belt_temp_tower_asset(const CalibrationParams& params)
{
    const int t_start = (int) std::lround(params.start);
    const int t_end = (int) std::lround(params.end);
    return "temperature_tower/belt_temp_tower_" + std::to_string(t_start) + "_" + std::to_string(t_end) + ".stl";
}

// Plater::_calib_temp_belt_sectioned() (ORCA-Belt): each temperature gets its own
// block cut out of the temperature tower model, printed in native belt
// orientation (no counter-rotation, no support wedge) and spaced along the belt
// so the blocks' layer ranges are disjoint — they print strictly one after
// another, starting with the start temperature closest to the gantry. The
// temperature is encoded in the object name ("temp_230") and applied per object
// by the Calib_Temp_Tower handler at G-code time.
std::vector<Slic3r::ModelObject*> calib_temp_belt_sectioned(
    Slic3r::Model& model, const CalibrationParams& params, const double belt_angle_rad, const Slic3r::DynamicPrintConfig& config, Slic3r::PresetBundle& bundle)
{
    using namespace Slic3r;
    constexpr double base_temp_tower_nozzle_diameter = 0.4;
    constexpr double base_temp_tower_block_height = 10.0;
    constexpr int base_temp_tower_temp_step = 5;

    auto printer_config = &bundle.printers.get_edited_preset().config;
    auto filament_config = &bundle.filaments.get_edited_preset().config;
    auto print_config = &bundle.prints.get_edited_preset().config;

    const long start_temp = std::lround(params.start);
    const long end_temp = std::lround(params.end);
    const int n_blocks = std::max(1, int((start_temp - end_temp) / base_temp_tower_temp_step) + 1);

    const ConfigOptionFloats* nozzle_diameter_config = printer_config->option<ConfigOptionFloats>("nozzle_diameter");
    size_t nozzle_id = static_cast<size_t>(std::max(params.extruder_id, 0));
    double nozzle_diameter = base_temp_tower_nozzle_diameter;
    if (nozzle_diameter_config && !nozzle_diameter_config->values.empty()) {
        nozzle_id = std::min(nozzle_id, nozzle_diameter_config->values.size() - 1);
        nozzle_diameter = nozzle_diameter_config->values[nozzle_id];
    }
    if (nozzle_diameter <= 0.0)
        nozzle_diameter = base_temp_tower_nozzle_diameter;
    const double nozzle_scale = nozzle_diameter / base_temp_tower_nozzle_diameter;

    std::vector<ModelObject*> objects;
    for (int i = 0; i < n_blocks; ++i) {
        const long temp = start_temp - long(i) * base_temp_tower_temp_step;
        ModelObject* obj = add_calibration_model(model, "temperature_tower/temperature_tower.drc", config);

        // Isolate this temperature's block (full-tower coordinates, the same
        // 500-down-to-temp indexing the monolithic flow cuts with).
        const double block_bottom = double(std::lround(double(500 - temp) / base_temp_tower_temp_step)) * base_temp_tower_block_height;
        auto obj_bb = obj->bounding_box_exact();
        if (block_bottom + base_temp_tower_block_height < obj_bb.size().z())
            obj = cut_horizontal(model, obj, block_bottom + base_temp_tower_block_height - EPSILON, ModelObjectCutAttribute::KeepLower);
        if (block_bottom > 0)
            obj = cut_horizontal(model, obj, block_bottom + EPSILON, ModelObjectCutAttribute::KeepUpper);

        if (std::abs(nozzle_scale - 1.0) > EPSILON)
            obj->scale(nozzle_scale, nozzle_scale, nozzle_scale);
        obj->name = std::string("temp_") + std::to_string(temp);
        obj->config.set_key_value("layer_height", new ConfigOptionFloat(nozzle_diameter / 2));
        obj->config.set_key_value("alternate_extra_wall", new ConfigOptionBool(false));
        obj->config.set_key_value("seam_slope_type", new ConfigOptionEnum<SeamScarfType>(SeamScarfType::None));
        obj->config.set_key_value("overhang_reverse", new ConfigOptionBool(false));
        obj->config.set_key_value("precise_z_height", new ConfigOptionBool(false));
        obj->ensure_on_bed();
        objects.emplace_back(obj);
    }

    // Space the blocks along the belt with strictly increasing layer ranges:
    // each block must start past the previous block's highest slicing plane,
    // which trails its far edge by height / tan(angle). Anchor the row near
    // the gantry so the whole test stays in the plate area.
    const double cot_a = 1. / std::max(0.1, std::tan(belt_angle_rad));
    double cursor = 20.;
    for (ModelObject* obj : objects) {
        ModelInstance* inst = obj->instances.front();
        const BoundingBoxf3 bb = obj->instance_bounding_box(0);
        inst->set_offset(Y, inst->get_offset(Y) + (cursor - bb.min.y()));
        obj->invalidate_bounding_box();
        cursor += bb.size().y() + bb.size().z() * cot_a + 5.;
    }

    printer_config->set_key_value("resonance_avoidance", new ConfigOptionBool{false});
    filament_config->set_key_value("nozzle_temperature_initial_layer", new ConfigOptionInts(1, (int) start_temp));
    filament_config->set_key_value("nozzle_temperature", new ConfigOptionInts(1, (int) start_temp));
    print_config->set_key_value("enable_wrapping_detection", new ConfigOptionBool(false));
    print_config->set_key_value("initial_layer_print_height", new ConfigOptionFloat(nozzle_diameter / 2));
    print_config->set_key_value("skirt_loops", new ConfigOptionInt(0));
    return objects;
}

// Plater::calib_temp() of a belt printer with the "Overhang" test model
// (Calib_Params::test_model 1): a row of DISCRETE provini (one per temperature)
// along the belt, the temperature changing in discrete steps by custom per-layer
// G-code (M104) put on the plate's layers. The print is told no calibration:
// set_calib_params()'s per-layer interpolation would overwrite these events.
Slic3r::ModelObject* calib_temp_belt_provini(
    Slic3r::Model& model, const CalibrationParams& params, const Slic3r::DynamicPrintConfig& config, Slic3r::PresetBundle& bundle, std::vector<LayerGcode>& layer_gcodes)
{
    using namespace Slic3r;
    auto belt_printer_config = &bundle.printers.get_edited_preset().config;
    constexpr int TEMP_STEP = 5; // matches Temp_Calibration_Dlg
    // Shared geometry contract with the offline asset generator
    // (resources/calib/temperature_tower/gen_belt_temp_tower.py): provini are
    // replicated along the belt (designed Y) at this pitch. The slicing plane
    // is oblique (belt_slice_rotation_angle), so the per-zone advance in the
    // layer print_z space the custom-gcode matcher uses is PITCH*cos(theta).
    constexpr double PITCH_Y = 74.718; // designed-Y pitch == gen PITCH
    const double angle = belt_printer_config->has("belt_slice_rotation_angle") ? belt_printer_config->opt_float("belt_slice_rotation_angle") : 45.0;
    const double zone_topz = PITCH_Y * std::cos(angle * M_PI / 180.0);
    // The custom-gcode matcher attaches each event to a real sliced layer, and the
    // empty inter-provino gap has none: fire it 70 layers ABOVE provino i's start,
    // inside the provino body, past the gap and the overlap with provino i-1's tail.
    auto belt_print_config = &bundle.prints.get_edited_preset().config;
    const double layer_h = belt_print_config->has("layer_height") ? belt_print_config->opt_float("layer_height") : 0.2;
    const double into_provino = 70.0 * layer_h;

    const int t_start = (int) std::lround(params.start);
    const int t_end = (int) std::lround(params.end);
    std::vector<int> temps;
    const int tstep = (t_start >= t_end) ? -TEMP_STEP : TEMP_STEP;
    for (int t = t_start; (tstep < 0) ? (t >= t_end) : (t <= t_end); t += tstep)
        temps.push_back(t);
    if (temps.empty())
        temps.push_back(t_start);

    ModelObject* obj = add_calibration_model(model, belt_temp_tower_asset(params), config);

    // Place keel-first asset at the belt entry (designed Y = 0) so Z_gcode
    // starts at 0, centered laterally on the bed, resting on the conveyor.
    obj->ensure_on_bed();
    BoundingBoxf3 obb = obj->bounding_box_exact();
    auto bed_shape = belt_printer_config->option<ConfigOptionPoints>("printable_area")->values;
    BoundingBoxf bed_ext = get_extents(bed_shape);
    obj->translate_instances(Vec3d(bed_ext.center().x() - obb.center().x(), -obb.min.y(), 0.0));

    auto belt_filament_config = &bundle.filaments.get_edited_preset().config;
    belt_filament_config->set_key_value("nozzle_temperature_initial_layer", new ConfigOptionInts(1, temps.front()));
    belt_filament_config->set_key_value("nozzle_temperature", new ConfigOptionInts(1, temps.front()));
    obj->config.set_key_value("brim_type", new ConfigOptionEnum<BrimType>(btNoBrim));
    obj->config.set_key_value("seam_slope_type", new ConfigOptionEnum<SeamScarfType>(SeamScarfType::None));
    obj->config.set_key_value("overhang_reverse", new ConfigOptionBool(false));
    belt_printer_config->set_key_value("resonance_avoidance", new ConfigOptionBool{false});

    // model().plates_custom_gcodes[plate_idx]: SingleExtruder mode, cleared, an
    // M104 for every temperature after the first, 70 layers into its provino.
    layer_gcodes.clear();
    for (size_t i = 1; i < temps.size(); ++i) {
        LayerGcode& code = layer_gcodes.emplace_back();
        code.print_z = double(i) * zone_topz + into_provino;
        code.type = LayerGcodeType::custom;
        code.extruder = 1;
        code.extra = "M104 S" + std::to_string(temps[i]) + " ; belt temp zone " + std::to_string(temps[i]);
    }
    return obj;
}

// Plater::calib_temp(): the temperature tower, a block for every 5 °C from
// 500 °C down, cut to the blocks from the start to the end temperature,
// scaled to the nozzle and printed with a layer of half the nozzle unless the
// test keeps the 0.4 mm reference model (nozzle_based_resize), with an outer
// brim, from the start temperature.
Slic3r::ModelObject* calib_temp(Slic3r::Model& model, const CalibrationParams& params, const Slic3r::DynamicPrintConfig& config, Slic3r::PresetBundle& bundle)
{
    constexpr double base_temp_tower_nozzle_diameter = 0.4;
    constexpr double base_temp_tower_block_height = 10.0;
    constexpr int base_temp_tower_temp_step = 5;

    Slic3r::ModelObject* object = add_calibration_model(model, "temperature_tower/temperature_tower.drc", config);
    auto printer_config = &bundle.printers.get_edited_preset().config;
    auto filament_config = &bundle.filaments.get_edited_preset().config;
    auto start_temp = std::lround(params.start);
    const Slic3r::ConfigOptionFloats* nozzle_diameter_config = printer_config->option<Slic3r::ConfigOptionFloats>("nozzle_diameter");
    std::size_t nozzle_id = static_cast<std::size_t>(std::max(params.extruder_id, 0));
    double nozzle_diameter = base_temp_tower_nozzle_diameter;
    if (nozzle_diameter_config && !nozzle_diameter_config->values.empty()) {
        nozzle_id = std::min(nozzle_id, nozzle_diameter_config->values.size() - 1);
        nozzle_diameter = nozzle_diameter_config->values[nozzle_id];
    }
    if (nozzle_diameter <= 0.0)
        nozzle_diameter = base_temp_tower_nozzle_diameter;

    const double nozzle_scale = nozzle_diameter / base_temp_tower_nozzle_diameter;
    const double block_height = base_temp_tower_block_height;

    // cut upper
    auto obj_bb = object->bounding_box_exact();
    auto block_count = std::lround((500 - params.end) / base_temp_tower_temp_step + 1);
    if (block_count > 0) {
        // subtract EPSILON offset to avoid cutting at the exact location where the flat surface is
        auto new_height = block_count * block_height - EPSILON;
        if (new_height < obj_bb.size().z()) {
            object = cut_horizontal(model, object, new_height, Slic3r::ModelObjectCutAttribute::KeepLower);
        }
    }

    // cut bottom
    obj_bb = object->bounding_box_exact();
    block_count = std::lround((500 - params.start) / base_temp_tower_temp_step);
    if (block_count > 0) {
        auto new_height = block_count * block_height + EPSILON;
        if (new_height < obj_bb.size().z()) {
            object = cut_horizontal(model, object, new_height, Slic3r::ModelObjectCutAttribute::KeepUpper);
        }
    }

    if (params.nozzle_based_resize && std::abs(nozzle_scale - 1.0) > EPSILON)
        object->scale(nozzle_scale, nozzle_scale, nozzle_scale);

    object->ensure_on_bed();

    printer_config->set_key_value("resonance_avoidance", new Slic3r::ConfigOptionBool{false});
    set_config_values<int, Slic3r::ConfigOptionInts>(filament_config, "nozzle_temperature_initial_layer", (int) start_temp);
    set_config_values<int, Slic3r::ConfigOptionInts>(filament_config, "nozzle_temperature", (int) start_temp);
    // When resizing is disabled the 0.4 mm / 0.2 mm reference model is printed as-is (preset layer height kept).
    if (params.nozzle_based_resize)
        object->config.set_key_value("layer_height", new Slic3r::ConfigOptionFloat(nozzle_diameter / 2));
    object->config.set_key_value("brim_type", new Slic3r::ConfigOptionEnum<Slic3r::BrimType>(Slic3r::btOuterOnly));
    object->config.set_key_value("brim_width", new Slic3r::ConfigOptionFloat(5.0));
    object->config.set_key_value("brim_object_gap", new Slic3r::ConfigOptionFloat(0.0));
    object->config.set_key_value("alternate_extra_wall", new Slic3r::ConfigOptionBool(false));
    object->config.set_key_value("seam_slope_type", new Slic3r::ConfigOptionEnum<Slic3r::SeamScarfType>(Slic3r::SeamScarfType::None));
    object->config.set_key_value("overhang_reverse", new Slic3r::ConfigOptionBool(false));
    object->config.set_key_value("precise_z_height", new Slic3r::ConfigOptionBool(false));

    auto print_config = &bundle.prints.get_edited_preset().config;
    print_config->set_key_value("enable_wrapping_detection", new Slic3r::ConfigOptionBool(false));
    if (params.nozzle_based_resize)
        print_config->set_key_value("initial_layer_print_height", new Slic3r::ConfigOptionFloat(nozzle_diameter / 2));
    return object;
}

// The printer's max_layer_height of every extruder variant raised to a test's layer height.
void allow_layer_height(Slic3r::DynamicPrintConfig& printer_config, double layer_height)
{
    auto max_lh = printer_config.option<Slic3r::ConfigOptionFloats>("max_layer_height");
    for (size_t i = 0; i < max_lh->values.size(); ++i) {
        if (max_lh->values[i] < layer_height)
            max_lh->values[i] = layer_height;
    }
}

// Plater::calib_max_vol_speed(): the speed test structure, narrowed to the
// bed, printed in spiral vase mode with one wall a line of 1.75 nozzles wide
// and layers of 0.8 nozzles, cut to the heights of the volumetric speeds; the
// print is told the speeds these volumes take.
Slic3r::ModelObject* calib_max_vol_speed(Slic3r::Model& model, CalibrationParams& params, const Slic3r::DynamicPrintConfig& config, Slic3r::PresetBundle& bundle)
{
    Slic3r::ModelObject* obj = add_calibration_model(model, "volumetric_speed/SpeedTestStructure.drc", config);

    auto print_config = &bundle.prints.get_edited_preset().config;
    auto filament_config = &bundle.filaments.get_edited_preset().config;
    auto printer_config = &bundle.printers.get_edited_preset().config;
    auto& obj_cfg = obj->config;

    auto bed_shape = printer_config->option<Slic3r::ConfigOptionPoints>("printable_area")->values;
    Slic3r::BoundingBoxf bed_ext = Slic3r::get_extents(bed_shape);
    auto scale_obj = (bed_ext.size().x() - 10) / obj->bounding_box_exact().size().x();
    if (scale_obj < 1.0)
        obj->scale(scale_obj, 1, 1);

    const Slic3r::ConfigOptionFloats* nozzle_diameter_config = printer_config->option<Slic3r::ConfigOptionFloats>("nozzle_diameter");
    double nozzle_diameter = nozzle_diameter_config->values[0];
    double line_width = nozzle_diameter * 1.75;
    double layer_height = nozzle_diameter * 0.8;

    allow_layer_height(*printer_config, layer_height);

    const double filament_max_volumetric_speed = filament_config->option<Slic3r::ConfigOptionFloats>("filament_max_volumetric_speed")->get_at(0);
    set_config_values<double, Slic3r::ConfigOptionFloats>(filament_config, "filament_max_volumetric_speed", std::max(filament_max_volumetric_speed, 200.0));
    filament_config->set_key_value("slow_down_layer_time", new Slic3r::ConfigOptionFloats{0.0});
    printer_config->set_key_value("resonance_avoidance", new Slic3r::ConfigOptionBool{false});
    obj_cfg.set_key_value("enable_overhang_speed", new Slic3r::ConfigOptionBoolsNullable(1, false));
    obj_cfg.set_key_value("wall_loops", new Slic3r::ConfigOptionInt(1));
    obj_cfg.set_key_value("alternate_extra_wall", new Slic3r::ConfigOptionBool(false));
    obj_cfg.set_key_value("top_shell_layers", new Slic3r::ConfigOptionInt(0));
    obj_cfg.set_key_value("bottom_shell_layers", new Slic3r::ConfigOptionInt(0));
    obj_cfg.set_key_value("sparse_infill_density", new Slic3r::ConfigOptionPercent(0));
    obj_cfg.set_key_value("outer_wall_line_width", new Slic3r::ConfigOptionFloatOrPercent(line_width, false));
    obj_cfg.set_key_value("layer_height", new Slic3r::ConfigOptionFloat(layer_height));
    obj_cfg.set_key_value("brim_type", new Slic3r::ConfigOptionEnum<Slic3r::BrimType>(Slic3r::btOuterAndInner));
    obj_cfg.set_key_value("brim_width", new Slic3r::ConfigOptionFloat(5.0));
    obj_cfg.set_key_value("brim_object_gap", new Slic3r::ConfigOptionFloat(0.0));
    obj_cfg.set_key_value("precise_z_height", new Slic3r::ConfigOptionBool(false));
    print_config->set_key_value("timelapse_type", new Slic3r::ConfigOptionEnum<Slic3r::TimelapseType>(Slic3r::tlTraditional));
    print_config->set_key_value("spiral_mode", new Slic3r::ConfigOptionBool(true));
    print_config->set_key_value("spiral_starting_flow_ratio", new Slic3r::ConfigOptionFloat(1));
    print_config->set_key_value("max_volumetric_extrusion_rate_slope", new Slic3r::ConfigOptionFloat(0));
    print_config->set_key_value("enable_wrapping_detection", new Slic3r::ConfigOptionBool(false));

    //  cut upper
    auto obj_bb = obj->bounding_box_exact();
    auto height = (params.end - params.start + 1) / params.step;
    if (height < obj_bb.size().z()) {
        obj = cut_horizontal(model, obj, height, Slic3r::ModelObjectCutAttribute::KeepLower);
    }

    calib_apply_belt_mode(model, bundle);

    // filament_flow_ratio is nullable, as the desktop app reads it.
    double flow_ratio = 1.0;
    if (const auto* ratio = filament_config->option<Slic3r::ConfigOptionFloatsNullable>("filament_flow_ratio"); ratio != nullptr) {
        flow_ratio = ratio->get_at(0);
    } else if (const auto* plain = filament_config->option<Slic3r::ConfigOptionFloats>("filament_flow_ratio"); plain != nullptr) {
        flow_ratio = plain->get_at(0);
    }
    auto mm3_per_mm = Slic3r::Flow(float(line_width), float(layer_height), float(nozzle_diameter)).mm3_per_mm() * flow_ratio;
    params.end = params.end / mm3_per_mm;
    params.start = params.start / mm3_per_mm;
    params.step = params.step / mm3_per_mm;
    return obj;
}

// Plater::calib_retraction(): the retraction tower, with layers of 0.2 mm
// (less for a fine nozzle), two walls and three bottom layers, aligned seams
// and the firmware's retraction off, cut to the heights of the lengths.
Slic3r::ModelObject* calib_retraction(Slic3r::Model& model, const CalibrationParams& params, const Slic3r::DynamicPrintConfig& config, Slic3r::PresetBundle& bundle)
{
    Slic3r::ModelObject* obj = add_calibration_model(model, "retraction/retraction_tower.drc", config);

    auto print_config = &bundle.prints.get_edited_preset().config;
    auto printer_config = &bundle.printers.get_edited_preset().config;

    print_config->set_key_value("enable_wrapping_detection", new Slic3r::ConfigOptionBool(false));
    print_config->set_key_value("wipe_inward", new Slic3r::ConfigOptionBool(false));

    float nozzle_diameter = printer_config->option<Slic3r::ConfigOptionFloats>("nozzle_diameter")->get_at(0);
    float layer_height;
    if (nozzle_diameter <= 0.1f) {
        layer_height = 0.05f;
    } else if (nozzle_diameter <= 0.2f) {
        layer_height = 0.1f;
    } else {
        layer_height = 0.2f;
    }

    allow_layer_height(*printer_config, layer_height);

    printer_config->set_key_value("resonance_avoidance", new Slic3r::ConfigOptionBool{false});
    printer_config->set_key_value("use_firmware_retraction", new Slic3r::ConfigOptionBool(false));
    obj->config.set_key_value("wall_loops", new Slic3r::ConfigOptionInt(2));
    obj->config.set_key_value("top_shell_layers", new Slic3r::ConfigOptionInt(0));
    obj->config.set_key_value("bottom_shell_layers", new Slic3r::ConfigOptionInt(3));
    obj->config.set_key_value("sparse_infill_density", new Slic3r::ConfigOptionPercent(0));
    print_config->set_key_value("initial_layer_print_height", new Slic3r::ConfigOptionFloat(layer_height));
    obj->config.set_key_value("layer_height", new Slic3r::ConfigOptionFloat(layer_height));
    obj->config.set_key_value("alternate_extra_wall", new Slic3r::ConfigOptionBool(false));
    obj->config.set_key_value("seam_position", new Slic3r::ConfigOptionEnum<Slic3r::SeamPosition>(Slic3r::spAligned));
    obj->config.set_key_value("wall_sequence", new Slic3r::ConfigOptionEnum<Slic3r::WallSequence>(Slic3r::WallSequence::InnerOuter));
    obj->config.set_key_value("overhang_reverse", new Slic3r::ConfigOptionBool(false));
    obj->config.set_key_value("precise_z_height", new Slic3r::ConfigOptionBool(false));
    obj->config.set_key_value("seam_slope_type", new Slic3r::ConfigOptionEnum<Slic3r::SeamScarfType>(Slic3r::SeamScarfType::None));

    //  cut upper
    auto obj_bb = obj->bounding_box_exact();
    auto height = 1.0 + 0.4 + ((params.end - params.start)) / params.step - EPSILON;
    if (height < obj_bb.size().z()) {
        obj = cut_horizontal(model, obj, height, Slic3r::ModelObjectCutAttribute::KeepLower);
    }

    calib_apply_belt_mode(model, bundle);
    return obj;
}

// Plater::calib_VFA(): the VFA tower in spiral vase mode with one wall and an
// outer brim, cut to a block for every speed; unless the test keeps the
// 0.4 mm reference model (nozzle_based_resize), scaled to the nozzle and to
// vfa_layers_per_block layers of the test's layer height (half the nozzle
// when the dialog left it automatic) a block. The print is told that layer
// height through params.
Slic3r::ModelObject* calib_vfa(Slic3r::Model& model, CalibrationParams& params, const Slic3r::DynamicPrintConfig& config, Slic3r::PresetBundle& bundle)
{
    using namespace Slic3r;
    ModelObject* obj = add_calibration_model(model, "vfa/vfa.drc", config);
    auto print_config = &bundle.prints.get_edited_preset().config;
    auto filament_config = &bundle.filaments.get_edited_preset().config;
    auto printer_config = &bundle.printers.get_edited_preset().config;

    const ConfigOptionFloats* nozzle_diameter_config = printer_config->option<ConfigOptionFloats>("nozzle_diameter");
    size_t nozzle_id = static_cast<size_t>(std::max(params.extruder_id, 0));
    double nozzle_diameter = vfa_base_nozzle_diameter;
    if (nozzle_diameter_config && !nozzle_diameter_config->values.empty()) {
        nozzle_id = std::min(nozzle_id, nozzle_diameter_config->values.size() - 1);
        nozzle_diameter = nozzle_diameter_config->values[nozzle_id];
    }
    if (nozzle_diameter <= 0.0)
        nozzle_diameter = vfa_base_nozzle_diameter;

    // Resolved layer height: use the (possibly auto-adjusted) value from the dialog, else default to nozzle/2.
    double layer_height = params.vfa_layer_height > 0.0 ? params.vfa_layer_height : nozzle_diameter / 2.0;

    // cut upper (on the unscaled model, using the base block height); the scaling below keeps the physical
    // block height (vfa_layers_per_block * layer_height) in sync with the speed stepping in GCode::process_layer.
    // Subtract EPSILON (as the temperature tower does) so the cut lands just below the flat block surface instead
    // of exactly on it, which would otherwise add a degenerate extra layer.
    auto obj_bb = obj->bounding_box_exact();
    auto height = vfa_base_block_height * ((params.end - params.start) / params.step + 1) - EPSILON;
    if (height < obj_bb.size().z()) {
        obj = cut_horizontal(model, obj, height, ModelObjectCutAttribute::KeepLower);
    }

    // When resizing is enabled, XY scales with the nozzle (footprint / line width) and Z scales so each base
    // block becomes vfa_layers_per_block layers of the resolved layer height. When disabled the 0.4 mm / 0.2 mm
    // reference model is printed as-is (preset layer height kept).
    if (params.nozzle_based_resize) {
        const double xy_scale = nozzle_diameter / vfa_base_nozzle_diameter;
        const double z_scale = (vfa_layers_per_block * layer_height) / vfa_base_block_height;
        if (std::abs(xy_scale - 1.0) > EPSILON || std::abs(z_scale - 1.0) > EPSILON)
            obj->scale(xy_scale, xy_scale, z_scale);
    }

    obj->ensure_on_bed();

    printer_config->set_key_value("resonance_avoidance", new ConfigOptionBool{false});
    filament_config->set_key_value("slow_down_layer_time", new ConfigOptionFloats{0.0});
    set_config_values<bool, ConfigOptionBoolsNullable>(print_config, "enable_overhang_speed", false);
    print_config->set_key_value("timelapse_type", new ConfigOptionEnum<TimelapseType>(tlTraditional));
    print_config->set_key_value("wall_loops", new ConfigOptionInt(1));
    print_config->set_key_value("alternate_extra_wall", new ConfigOptionBool(false));
    print_config->set_key_value("top_shell_layers", new ConfigOptionInt(0));
    print_config->set_key_value("bottom_shell_layers", new ConfigOptionInt(1));
    print_config->set_key_value("sparse_infill_density", new ConfigOptionPercent(0));
    print_config->set_key_value("detect_thin_wall", new ConfigOptionBool(false));
    print_config->set_key_value("spiral_mode", new ConfigOptionBool(true));
    print_config->set_key_value("enable_wrapping_detection", new ConfigOptionBool(false));
    print_config->set_key_value("precise_z_height", new ConfigOptionBool(false));
    if (params.nozzle_based_resize) {
        print_config->set_key_value("initial_layer_print_height", new ConfigOptionFloat(layer_height));
        obj->config.set_key_value("layer_height", new ConfigOptionFloat(layer_height));
    }
    obj->config.set_key_value("brim_type", new ConfigOptionEnum<BrimType>(btOuterOnly));
    obj->config.set_key_value("brim_width", new ConfigOptionFloat(3.0));
    obj->config.set_key_value("brim_object_gap", new ConfigOptionFloat(0.0));

    calib_apply_belt_mode(model, bundle);
    // Pass the resolved layer height on (only meaningful when resized). GCode's VFA stepping is layer-based, so
    // it does not require it, but keep it consistent with the geometry.
    params.vfa_layer_height = params.nozzle_based_resize ? layer_height : 0.0;
    return obj;
}

// Plater::calib_pa() before its method: the process without reversed
// overhangs, precise Z height and inward wipes, and the printer without
// resonance avoidance.
void calib_pa_common(Slic3r::PresetBundle& bundle)
{
    auto print_config = &bundle.prints.get_edited_preset().config;
    auto printer_config = &bundle.printers.get_edited_preset().config;
    print_config->set_key_value("overhang_reverse", new Slic3r::ConfigOptionBool(false));
    print_config->set_key_value("precise_z_height", new Slic3r::ConfigOptionBool(false));
    print_config->set_key_value("wipe_inward", new Slic3r::ConfigOptionBool(false));
    printer_config->set_key_value("resonance_avoidance", new Slic3r::ConfigOptionBool{false});
}

// Plater::_calib_pa_tower(): the tower with its seam, the process's wall
// speeds of every extruder variant at what the filament's volumetric speed
// allows (update_speed_parameter()), two walls without shells or infill and
// an ear brim, cut to a millimetre for every step.
Slic3r::ModelObject* calib_pa_tower(Slic3r::Model& model, const CalibrationParams& params, const Slic3r::DynamicPrintConfig& config, Slic3r::PresetBundle& bundle)
{
    Slic3r::ModelObject* obj = add_calibration_model(model, "pressure_advance/tower_with_seam.drc", config);

    auto& print_config = bundle.prints.get_edited_preset().config;
    auto printer_config = &bundle.printers.get_edited_preset().config;
    auto filament_config = &bundle.filaments.get_edited_preset().config;

    print_config.set_key_value("enable_wrapping_detection", new Slic3r::ConfigOptionBool(false));
    filament_config->set_key_value("slow_down_layer_time", new Slic3r::ConfigOptionFloats{1.0f});

    auto& obj_cfg = obj->config;

    obj_cfg.set_key_value("alternate_extra_wall", new Slic3r::ConfigOptionBool(false));
    update_speed_parameter(bundle, "outer_wall_speed");
    update_speed_parameter(bundle, "inner_wall_speed");
    obj_cfg.set_key_value("seam_position", new Slic3r::ConfigOptionEnum<Slic3r::SeamPosition>(Slic3r::spRear));
    obj_cfg.set_key_value("wall_loops", new Slic3r::ConfigOptionInt(2));
    obj_cfg.set_key_value("top_shell_layers", new Slic3r::ConfigOptionInt(0));
    obj_cfg.set_key_value("bottom_shell_layers", new Slic3r::ConfigOptionInt(0));
    obj_cfg.set_key_value("sparse_infill_density", new Slic3r::ConfigOptionPercent(0));
    obj_cfg.set_key_value("brim_type", new Slic3r::ConfigOptionEnum<Slic3r::BrimType>(Slic3r::btEar));
    obj_cfg.set_key_value("brim_object_gap", new Slic3r::ConfigOptionFloat(.0f));
    obj_cfg.set_key_value("brim_ears_max_angle", new Slic3r::ConfigOptionFloat(135.f));
    obj_cfg.set_key_value("brim_width", new Slic3r::ConfigOptionFloat(6.f));
    obj_cfg.set_key_value("seam_slope_type", new Slic3r::ConfigOptionEnum<Slic3r::SeamScarfType>(Slic3r::SeamScarfType::None));
    print_config.set_key_value("max_volumetric_extrusion_rate_slope", new Slic3r::ConfigOptionFloat(0));

    auto new_height = std::ceil((params.end - params.start) / params.step) + 1;
    auto obj_bb = obj->bounding_box_exact();
    if (new_height < obj_bb.size().z()) {
        obj = cut_horizontal(model, obj, new_height, Slic3r::ModelObjectCutAttribute::KeepLower);
    }

    calib_apply_belt_mode(model, bundle);
    return obj;
}

// Plater::has_junction_deviation(): Marlin 2 with a junction deviation.
bool has_junction_deviation(const Slic3r::DynamicPrintConfig* printer_config)
{
    if (!printer_config) {
        return false;
    }
    const auto gcode_flavor = printer_config->option<Slic3r::ConfigOptionEnum<Slic3r::GCodeFlavor>>("gcode_flavor");
    const auto junction_dev = printer_config->option<Slic3r::ConfigOptionFloats>("machine_max_junction_deviation");
    return gcode_flavor &&
           gcode_flavor->value == Slic3r::GCodeFlavor::gcfMarlinFirmware &&
           junction_dev &&
           !junction_dev->values.empty() &&
           junction_dev->values.front() > 0.0;
}

// Plater::calib_input_shaping_freq(): the ringing tower or the fast tower,
// printed as a vase with one wall at the printer's maximum speed and
// acceleration and an outer brim, with enough jerk (or junction deviation)
// and pressure advance on, the input shaping the G-code sets layer by layer
// (GCode::change_layer).
Slic3r::ModelObject* calib_input_shaping_freq(Slic3r::Model& model, const CalibrationParams& params, const Slic3r::DynamicPrintConfig& config, Slic3r::PresetBundle& bundle)
{
    using namespace Slic3r;
    add_calibration_model(model, (params.test_model < 1 ? "input_shaping/ringing_tower.drc" : "input_shaping/fast_tower_test.drc"), config);
    if (params.test_model < 1)
        belt_calib_flip_ringing_tower(model, bundle);
    auto print_config = &bundle.prints.get_edited_preset().config;
    auto filament_config = &bundle.filaments.get_edited_preset().config;
    auto printer_config  = &bundle.printers.get_edited_preset().config;
    const auto gcode_flavor_option = printer_config->option<ConfigOptionEnum<GCodeFlavor>>("gcode_flavor");

    if (has_junction_deviation(printer_config)) {
        printer_config->set_key_value("machine_max_junction_deviation", new ConfigOptionFloats {(std::max(printer_config->option<ConfigOptionFloats>("machine_max_junction_deviation")->values.front(), 0.25))});
        set_config_values<double, ConfigOptionFloatsNullable>(print_config, "default_junction_deviation", 0);
    } else {
        const double jerk_value = (gcode_flavor_option && gcode_flavor_option->value == GCodeFlavor::gcfKlipper) ? 5.0 : 10.0;
        printer_config->set_key_value("machine_max_jerk_x", new ConfigOptionFloats{std::max(printer_config->option<ConfigOptionFloats>("machine_max_jerk_x")->values.front(), jerk_value)});
        printer_config->set_key_value("machine_max_jerk_y", new ConfigOptionFloats{std::max(printer_config->option<ConfigOptionFloats>("machine_max_jerk_y")->values.front(), jerk_value)});
        set_config_values<double, ConfigOptionFloatsNullable>(print_config, "default_jerk", 0);
    }

    zero_pressure_advance_where_disabled(filament_config);

    printer_config->set_key_value("resonance_avoidance", new ConfigOptionBool{false});
    printer_config->set_key_value("input_shaping_emit", new ConfigOptionBool{false});
    filament_config->set_key_value("slow_down_layer_time", new ConfigOptionFloats { 0.0 });
    filament_config->set_key_value("slow_down_min_speed", new ConfigOptionFloats { 0.0 });
    filament_config->set_key_value("slow_down_for_layer_cooling", new ConfigOptionBools{false});
    print_config->set_key_value("layer_height", new ConfigOptionFloat(0.2));
    set_config_values<bool, ConfigOptionBools>(print_config, "enable_overhang_speed", false);
    // A 100% factor sends Klipper MINIMUM_CRUISE_RATIO=0 with every acceleration change, for the whole test.
    print_config->set_key_value("accel_to_decel_enable", new ConfigOptionBool(true));
    print_config->set_key_value("accel_to_decel_factor", new ConfigOptionPercent(100));
    print_config->set_key_value("timelapse_type", new ConfigOptionEnum<TimelapseType>(tlTraditional));
    print_config->set_key_value("wall_loops", new ConfigOptionInt(1));
    print_config->set_key_value("top_shell_layers", new ConfigOptionInt(0));
    print_config->set_key_value("bottom_shell_layers", new ConfigOptionInt(1));
    print_config->set_key_value("sparse_infill_density", new ConfigOptionPercent(0));
    print_config->set_key_value("detect_thin_wall", new ConfigOptionBool(false));
    print_config->set_key_value("spiral_mode", new ConfigOptionBool(true));
    print_config->set_key_value("spiral_mode_smooth", new ConfigOptionBool(false));
    print_config->set_key_value("bottom_surface_pattern", new ConfigOptionEnum<InfillPattern>(ipRectilinear));
    const double machine_max_speed = std::min(printer_config->option<ConfigOptionFloats>("machine_max_speed_x")->get_at(0), printer_config->option<ConfigOptionFloats>("machine_max_speed_y")->get_at(0));
    const double machine_max_acceleration = printer_config->option<ConfigOptionFloats>("machine_max_acceleration_extruding")->get_at(0);
    set_config_values<double, ConfigOptionFloatsNullable>(print_config, "outer_wall_speed", machine_max_speed);
    set_config_values<double, ConfigOptionFloatsNullable>(print_config, "default_acceleration", machine_max_acceleration);
    set_config_values<double, ConfigOptionFloatsNullable>(print_config, "outer_wall_acceleration", machine_max_acceleration);
    print_config->set_key_value("precise_z_height", new ConfigOptionBool(false));
    model.objects[0]->config.set_key_value("brim_type", new ConfigOptionEnum<BrimType>(btOuterOnly));
    model.objects[0]->config.set_key_value("brim_width", new ConfigOptionFloat(3.0));
    model.objects[0]->config.set_key_value("brim_object_gap", new ConfigOptionFloat(0.0));

    calib_apply_belt_mode(model, bundle);
    return model.objects[0];
}

// Plater::calib_input_shaping_damp(): the tower of calib_input_shaping_freq()
// at the layer of the process, the G-code stepping the damping instead.
Slic3r::ModelObject* calib_input_shaping_damp(Slic3r::Model& model, const CalibrationParams& params, const Slic3r::DynamicPrintConfig& config, Slic3r::PresetBundle& bundle)
{
    using namespace Slic3r;
    add_calibration_model(model, (params.test_model < 1 ? "input_shaping/ringing_tower.drc" : "input_shaping/fast_tower_test.drc"), config);
    if (params.test_model < 1)
        belt_calib_flip_ringing_tower(model, bundle);
    auto print_config = &bundle.prints.get_edited_preset().config;
    auto filament_config = &bundle.filaments.get_edited_preset().config;
    auto printer_config  = &bundle.printers.get_edited_preset().config;
    const auto gcode_flavor_option = printer_config->option<ConfigOptionEnum<GCodeFlavor>>("gcode_flavor");

    if (has_junction_deviation(printer_config)) {
        printer_config->set_key_value("machine_max_junction_deviation", new ConfigOptionFloats {(std::max(printer_config->option<ConfigOptionFloats>("machine_max_junction_deviation")->values.front(), 0.25))});
        set_config_values<double, ConfigOptionFloatsNullable>(print_config, "default_junction_deviation", 0);
    } else {
        const double jerk_value = (gcode_flavor_option && gcode_flavor_option->value == GCodeFlavor::gcfKlipper) ? 5.0 : 10.0;
        printer_config->set_key_value("machine_max_jerk_x", new ConfigOptionFloats{std::max(printer_config->option<ConfigOptionFloats>("machine_max_jerk_x")->values.front(), jerk_value)});
        printer_config->set_key_value("machine_max_jerk_y", new ConfigOptionFloats{std::max(printer_config->option<ConfigOptionFloats>("machine_max_jerk_y")->values.front(), jerk_value)});
        set_config_values<double, ConfigOptionFloatsNullable>(print_config, "default_jerk", 0);
    }

    zero_pressure_advance_where_disabled(filament_config);

    printer_config->set_key_value("resonance_avoidance", new ConfigOptionBool{false});
    printer_config->set_key_value("input_shaping_emit", new ConfigOptionBool{false});
    filament_config->set_key_value("slow_down_layer_time", new ConfigOptionFloats { 0.0 });
    filament_config->set_key_value("slow_down_min_speed", new ConfigOptionFloats { 0.0 });
    filament_config->set_key_value("slow_down_for_layer_cooling", new ConfigOptionBools{false});
    set_config_values<bool, ConfigOptionBools>(print_config, "enable_overhang_speed", false);
    // A 100% factor sends Klipper MINIMUM_CRUISE_RATIO=0 with every acceleration change, for the whole test.
    print_config->set_key_value("accel_to_decel_enable", new ConfigOptionBool(true));
    print_config->set_key_value("accel_to_decel_factor", new ConfigOptionPercent(100));
    print_config->set_key_value("timelapse_type", new ConfigOptionEnum<TimelapseType>(tlTraditional));
    print_config->set_key_value("wall_loops", new ConfigOptionInt(1));
    print_config->set_key_value("top_shell_layers", new ConfigOptionInt(0));
    print_config->set_key_value("bottom_shell_layers", new ConfigOptionInt(1));
    print_config->set_key_value("sparse_infill_density", new ConfigOptionPercent(0));
    print_config->set_key_value("detect_thin_wall", new ConfigOptionBool(false));
    print_config->set_key_value("spiral_mode", new ConfigOptionBool(true));
    print_config->set_key_value("spiral_mode_smooth", new ConfigOptionBool(false));
    print_config->set_key_value("bottom_surface_pattern", new ConfigOptionEnum<InfillPattern>(ipRectilinear));
    const double machine_max_speed = std::min(printer_config->option<ConfigOptionFloats>("machine_max_speed_x")->get_at(0), printer_config->option<ConfigOptionFloats>("machine_max_speed_y")->get_at(0));
    const double machine_max_acceleration = printer_config->option<ConfigOptionFloats>("machine_max_acceleration_extruding")->get_at(0);
    set_config_values<double, ConfigOptionFloatsNullable>(print_config, "outer_wall_speed", machine_max_speed);
    set_config_values<double, ConfigOptionFloatsNullable>(print_config, "default_acceleration", machine_max_acceleration);
    set_config_values<double, ConfigOptionFloatsNullable>(print_config, "outer_wall_acceleration", machine_max_acceleration);
    print_config->set_key_value("precise_z_height", new ConfigOptionBool(false));
    model.objects[0]->config.set_key_value("brim_type", new ConfigOptionEnum<BrimType>(btOuterOnly));
    model.objects[0]->config.set_key_value("brim_width", new ConfigOptionFloat(3.0));
    model.objects[0]->config.set_key_value("brim_object_gap", new ConfigOptionFloat(0.0));

    calib_apply_belt_mode(model, bundle);
    return model.objects[0];
}

// Plater::Calib_Cornering(): the ringing tower, the fast tower or SCV-V2,
// printed as a vase at the printer's maximum speed and acceleration with the
// printer's jerk (or
// junction deviation) at the end of the test, which the G-code steps up to
// layer by layer, and input shaping off.
Slic3r::ModelObject* calib_cornering(Slic3r::Model& model, const CalibrationParams& params, const Slic3r::DynamicPrintConfig& config, Slic3r::PresetBundle& bundle)
{
    using namespace Slic3r;
    const std::string cornering_model_path = params.test_model == 0
        ? "input_shaping/ringing_tower.drc"
        : (params.test_model == 1 ? "input_shaping/fast_tower_test.drc" : "cornering/SCV-V2.drc");
    add_calibration_model(model, cornering_model_path, config);
    if (params.test_model == 0)
        belt_calib_flip_ringing_tower(model, bundle);
    auto print_config = &bundle.prints.get_edited_preset().config;
    auto filament_config = &bundle.filaments.get_edited_preset().config;
    auto printer_config  = &bundle.printers.get_edited_preset().config;

    if (has_junction_deviation(printer_config)) {
        printer_config->set_key_value("machine_max_junction_deviation", new ConfigOptionFloats{params.end});
        set_config_values<double, ConfigOptionFloatsNullable>(print_config, "default_junction_deviation", 0);
    } else {
        printer_config->set_key_value("machine_max_jerk_x", new ConfigOptionFloats{params.end});
        printer_config->set_key_value("machine_max_jerk_y", new ConfigOptionFloats{params.end});
        set_config_values<double, ConfigOptionFloatsNullable>(print_config, "default_jerk", 0);
    }

    zero_pressure_advance_where_disabled(filament_config);

    printer_config->set_key_value("resonance_avoidance", new ConfigOptionBool{false});
    printer_config->set_key_value("input_shaping_emit", new ConfigOptionBool{true});
    printer_config->set_key_value("input_shaping_type", new ConfigOptionEnum<InputShaperType>(InputShaperType::Disable));
    filament_config->set_key_value("slow_down_layer_time", new ConfigOptionFloats { 0.0 });
    filament_config->set_key_value("slow_down_min_speed", new ConfigOptionFloats { 0.0 });
    filament_config->set_key_value("slow_down_for_layer_cooling", new ConfigOptionBools{false});
    const double filament_max_volumetric_speed = filament_config->option<ConfigOptionFloats>("filament_max_volumetric_speed")->get_at(0);
    filament_config->set_key_value("filament_max_volumetric_speed", new ConfigOptionFloats{std::max(filament_max_volumetric_speed, 200.0)});
    set_config_values<bool, ConfigOptionBools>(print_config, "enable_overhang_speed", false);
    print_config->set_key_value("timelapse_type", new ConfigOptionEnum<TimelapseType>(tlTraditional));
    print_config->set_key_value("wall_loops", new ConfigOptionInt(1));
    print_config->set_key_value("top_shell_layers", new ConfigOptionInt(0));
    print_config->set_key_value("bottom_shell_layers", new ConfigOptionInt(1));
    print_config->set_key_value("sparse_infill_density", new ConfigOptionPercent(0));
    print_config->set_key_value("detect_thin_wall", new ConfigOptionBool(false));
    print_config->set_key_value("spiral_mode", new ConfigOptionBool(true));
    print_config->set_key_value("spiral_mode_smooth", new ConfigOptionBool(false));
    print_config->set_key_value("bottom_surface_pattern", new ConfigOptionEnum<InfillPattern>(ipRectilinear));
    const double machine_max_speed = std::min(printer_config->option<ConfigOptionFloats>("machine_max_speed_x")->get_at(0), printer_config->option<ConfigOptionFloats>("machine_max_speed_y")->get_at(0));
    const double machine_max_acceleration = printer_config->option<ConfigOptionFloats>("machine_max_acceleration_extruding")->get_at(0);
    set_config_values<double, ConfigOptionFloatsNullable>(print_config, "outer_wall_speed", machine_max_speed);
    set_config_values<double, ConfigOptionFloatsNullable>(print_config, "default_acceleration", machine_max_acceleration);
    set_config_values<double, ConfigOptionFloatsNullable>(print_config, "outer_wall_acceleration", machine_max_acceleration);
    print_config->set_key_value("precise_z_height", new ConfigOptionBool(false));
    model.objects[0]->config.set_key_value("brim_type", new ConfigOptionEnum<BrimType>(btOuterOnly));
    model.objects[0]->config.set_key_value("brim_width", new ConfigOptionFloat(3.0));
    model.objects[0]->config.set_key_value("brim_object_gap", new ConfigOptionFloat(0.0));

    calib_apply_belt_mode(model, bundle);
    return model.objects[0];
}

// Plater::_calib_pa_pattern(): the presets set up for the pattern, and a
// handle cube for every speed and acceleration, arranged as the patterns
// they stand for would be (the plates after the first take what the first
// does not hold), named after its speed and acceleration, with its own when
// the test has several. The G-code of the patterns is generated as each
// plate is sliced (pa_pattern_gcodes of the adapter). The notifications
// OrcaSlicer pushes for the figures it chose show as notices.
std::vector<Slic3r::ModelObject*> calib_pa_pattern(
    Slic3r::Model& model,
    const CalibrationParams& calibration,
    const Slic3r::DynamicPrintConfig& config,
    Slic3r::PresetBundle& bundle,
    detail::SettingsDialogs& dialogs,
    int& plate_count
)
{
    using namespace Slic3r;
    // The pattern keeps a reference to its figures (CalibPressureAdvancePattern::m_params).
    const Calib_Params params = detail::calib_params(calibration);
    std::vector<double> speeds{params.speeds};
    std::vector<double> accels{params.accelerations};
    /* Set common parameters */
    auto printer_config = &bundle.printers.get_edited_preset().config;
    DynamicPrintConfig& print_config = bundle.prints.get_edited_preset().config;
    auto filament_config = &bundle.filaments.get_edited_preset().config;
    double nozzle_diameter = printer_config->option<ConfigOptionFloats>("nozzle_diameter")->get_at(0);
    set_config_values<bool, ConfigOptionBoolsNullable>(filament_config, "filament_retract_when_changing_layer", false);
    set_config_values<bool, ConfigOptionBoolsNullable>(filament_config, "filament_wipe", false);
    set_config_values<bool, ConfigOptionBools>(printer_config, "wipe", false);
    set_config_values<bool, ConfigOptionBools>(printer_config, "retract_when_changing_layer", false);
    printer_config->set_key_value("resonance_avoidance", new ConfigOptionBool(false));

    //Orca: find acceleration to use in the test
    auto accel = print_config.get_abs_value_at("outer_wall_acceleration", params.extruder_id); // get the outer wall acceleration
    if (accel == 0) // if outer wall accel isnt defined, fall back to inner wall accel
        accel = print_config.get_abs_value_at("inner_wall_acceleration", params.extruder_id);
    if (accel == 0) // if inner wall accel is not defined fall back to default accel
        accel = print_config.get_abs_value_at("default_acceleration", params.extruder_id);
    // Orca: Set all accelerations except first layer, as the first layer accel doesnt affect the PA test since accel
    // is set to the travel accel before printing the pattern.
    if (accels.empty()) {
        accels.assign({accel});
        dialogs.inform("pa_pattern_accelerations",
                       {detail::ui_text("INFO:"), detail::ui_text("%s", {"\n"}),
                        detail::ui_text("No accelerations provided for calibration. Use default acceleration value %1%mm/s²", {std::to_string(long(accel))})},
                       {}, DialogIcon::info);
    } else {
        // set max acceleration in case of batch mode to get correct test pattern size
        accel = *std::max_element(accels.begin(), accels.end());
    }
    set_config_values<double, ConfigOptionFloatsNullable>(&print_config, "outer_wall_acceleration", accel);
    print_config.set_key_value("print_sequence", new ConfigOptionEnum(PrintSequence::ByLayer));

    //Orca: find jerk value to use in the test
    if (!has_junction_deviation(printer_config) && print_config.get_abs_value_at("default_jerk", params.extruder_id) > 0) { // we have set a jerk value
        auto jerk = print_config.get_abs_value_at("outer_wall_jerk", params.extruder_id); // get outer wall jerk
        if (jerk == 0) // if outer wall jerk is not defined, get inner wall jerk
            jerk = print_config.get_abs_value_at("inner_wall_jerk", params.extruder_id);
        if (jerk == 0) // if inner wall jerk is not defined, get the default jerk
            jerk = print_config.get_abs_value_at("default_jerk", params.extruder_id);

        //Orca: Set jerk values. Again first layer jerk should not matter as it is reset to the travel jerk before the
        // first PA pattern is printed.
        set_config_values<double, ConfigOptionFloatsNullable>(&print_config, "default_jerk", jerk);
        set_config_values<double, ConfigOptionFloatsNullable>(&print_config, "outer_wall_jerk", jerk);
        set_config_values<double, ConfigOptionFloatsNullable>(&print_config, "inner_wall_jerk", jerk);
        set_config_values<double, ConfigOptionFloatsNullable>(&print_config, "top_surface_jerk", jerk);
        set_config_values<double, ConfigOptionFloatsNullable>(&print_config, "infill_jerk", jerk);
        set_config_values<double, ConfigOptionFloatsNullable>(&print_config, "travel_jerk", jerk);
    }

    if (has_junction_deviation(printer_config)) {
        set_config_values<double, ConfigOptionFloatsNullable>(&print_config, "default_junction_deviation", 0);
    }

    for (const auto& opt : SuggestedConfigCalibPAPattern().floats_pairs) {
        set_config_values<double, ConfigOptionFloatsNullable>(&print_config, opt.first, opt.second[0]);
    }

    for (const auto& opt : SuggestedConfigCalibPAPattern().nozzle_ratio_pairs) {
        print_config.set_key_value(opt.first, new ConfigOptionFloatOrPercent(nozzle_diameter * opt.second / 100, false));
    }

    for (const auto& opt : SuggestedConfigCalibPAPattern().int_pairs) {
        print_config.set_key_value(opt.first, new ConfigOptionInt(opt.second));
    }

    print_config.set_key_value(SuggestedConfigCalibPAPattern().brim_pair.first,
                               new ConfigOptionEnum<BrimType>(SuggestedConfigCalibPAPattern().brim_pair.second));

    print_config.set_key_value("enable_wrapping_detection", new ConfigOptionBool(false));

    // Orca: Set the outer wall speed to the optimal speed for the test, cap it with max volumetric speed
    if (speeds.empty()) {
        // TODO: per-variant cap
        double speed = CalibPressureAdvance::find_optimal_PA_speed(bundle.full_config(), print_config.get_abs_value("line_width", nozzle_diameter),
                                                                   print_config.get_abs_value("layer_height"), 0, 0);
        set_config_values<double, ConfigOptionFloatsNullable>(&print_config, "outer_wall_speed", speed);

        speeds.assign({speed});
        dialogs.inform("pa_pattern_speeds",
                       {detail::ui_text("INFO:"), detail::ui_text("%s", {"\n"}),
                        detail::ui_text("No speeds provided for calibration. Use default optimal speed %1%mm/s", {std::to_string(long(speed))})},
                       {}, DialogIcon::info);
    } else if (speeds.size() == 1) {
        // If we have single value provided, set speed using global configuration.
        // per-object config is not set in this case
        set_config_values<double, ConfigOptionFloatsNullable>(&print_config, "outer_wall_speed", speeds.front());
    }

    const DynamicPrintConfig full_config = bundle.full_config();
    const bool is_bbl_machine = bundle.is_bbl_vendor();

    // add "handle" cube
    ModelObject* cube = detail::add_shape_object(model, "Cube", "Cube", config);

    CalibPressureAdvancePattern pa_pattern(params, full_config, is_bbl_machine, *cube, to_3d(detail::plate_origin(config, 0, 1), 0.));

    /* Having PA pattern configured, we could make a set of polygons resembling N test patterns.
     * We'll arrange this set of polygons, so we would know position of each test pattern and
     * could position test cubes later on
     *
     * We'll take advantage of already existing cube: scale it up to test pattern size to use
     * as a reference for objects arrangement. Polygon is slightly oversized to add spaces between patterns.
     * That arrangement will be used to place 'handle cubes' for each test. */
    auto cube_bb = cube->raw_bounding_box();
    cube->scale((pa_pattern.print_size_x() + 4) / cube_bb.size().x(),
                (pa_pattern.print_size_y() + 4) / cube_bb.size().y(),
                pa_pattern.max_layer_z() / cube_bb.size().z());

    arrangement::ArrangePolygons arranged_items;
    {
        arrangement::ArrangeParams ap;
        Points bedpts = arrangement::get_shrink_bedpts(&full_config, ap);

        for (size_t i = 0; i < speeds.size() * accels.size(); i++) {
            arrangement::ArrangePolygon p;
            cube->instances[0]->get_arrange_polygon(&p);
            p.bed_idx = 0;
            arranged_items.emplace_back(p);
        }

        arrangement::arrange(arranged_items, bedpts, ap);
    }

    /* scale cube back to the size of test pattern 'handle' */
    cube_bb = cube->raw_bounding_box();
    cube->scale(pa_pattern.handle_xy_size() / cube_bb.size().x(),
                pa_pattern.handle_xy_size() / cube_bb.size().y(),
                pa_pattern.max_layer_z() / cube_bb.size().z());

    // PartPlateList::create_plate() for a test the plates so far do not hold.
    plate_count = 1;
    for (const auto& ai : arranged_items) {
        plate_count = std::max(plate_count, ai.bed_idx + 1);
    }

    /* Set speed and acceleration on per-object basis and arrange anchor object on the plates.
     * Test gcode will be genecated during plate slicing */
    std::vector<ModelObject*> objects;
    for (size_t test_idx = 0; test_idx < arranged_items.size(); test_idx++) {
        const auto& ai = arranged_items[test_idx];
        int plate_idx = std::max(ai.bed_idx, 0);
        auto tspd = speeds[test_idx % speeds.size()];
        auto tacc = accels[test_idx / speeds.size()];

        /* make an own copy of anchor cube for each test */
        auto obj = test_idx == 0 ? cube : model.add_object(*cube);
        obj->name.assign(std::string("pa_pattern_") + std::to_string(int(tspd)) + std::string("_") + std::to_string(int(tacc)));

        auto& obj_config = obj->config;
        if (speeds.size() > 1)
            obj_config.set_key_value("outer_wall_speed", new ConfigOptionFloatsNullable(1, tspd));
        if (accels.size() > 1)
            obj_config.set_key_value("outer_wall_acceleration", new ConfigOptionFloatsNullable(1, tacc));

        const Vec3d obj_offset{unscale<double>(ai.translation(X)), unscale<double>(ai.translation(Y)), 0};
        obj->instances[0]->set_offset(to_3d(detail::plate_origin(config, plate_idx, plate_count), 0.) + obj_offset + pa_pattern.handle_pos_offset());
        obj->ensure_on_bed();
        objects.push_back(obj);
    }
    return objects;
}

// The objects a calibration set up on the empty plate, with the plates they
// stand on.
struct CalibrationSetup {
    std::vector<Slic3r::ModelObject*> objects;
    int plate_count{1};
};

// What every calibration of the menu does once its new project stands: the
// selected presets, the objects setup() adds to the empty plate with the
// changes to the edited presets, written as import_model() writes them.
// Tab::reload_config() only shows the values the calibration changed, without
// Tab::update() and its questions (a spiral vase test leaves the walls of the
// process preset to the object), as the tabs show the edited presets whenever
// they are described.
ImportedModels prepare(
    const ProfileSelection& profiles,
    const std::string& output_prefix,
    const std::function<CalibrationSetup(Slic3r::Model&, const Slic3r::DynamicPrintConfig&, Slic3r::PresetBundle&, detail::SettingsDialogs&, ImportedModels&)>& setup
)
{
    ImportedModels result;
    const std::lock_guard<std::mutex> engine_lock(detail::engine().mutex);
    if (detail::engine().bundle == nullptr) {
        result.status = SceneStatus::engine_not_ready;
        result.message = "OrcaSlicer profiles are not loaded";
        return result;
    }
    try {
        Slic3r::PresetBundle& bundle = *detail::engine().bundle;
        Slic3r::DynamicPrintConfig config;
        if (const SliceStatus status = detail::select_profiles(bundle, profiles, config, result.message);
            status != SliceStatus::success) {
            result.status = SceneStatus::profile_not_found;
            return result;
        }
        Slic3r::Model model;
        const DialogAnswers no_answers;
        detail::SettingsDialogs dialogs(no_answers);
        const CalibrationSetup set_up = setup(model, config, bundle, dialogs, result);
        if (set_up.objects.empty()) {
            return result;
        }
        result.plate_count = set_up.plate_count;
        result.notices = dialogs.take_notices();
        result.presets_changed = true;
        if (!detail::write_objects(set_up.objects, output_prefix, result)) {
            return result;
        }
        result.status = SceneStatus::success;
    } catch (const std::exception& error) {
        result.status = SceneStatus::model_read_failed;
        result.message = error.what();
    }
    return result;
}

}  // namespace

ImportedModels prepare_calibration(const CalibrationParams& params, const ProfileSelection& profiles, const std::string& output_prefix)
{
    return prepare(profiles, output_prefix, [&params](Slic3r::Model& model, const Slic3r::DynamicPrintConfig& config, Slic3r::PresetBundle& bundle,
                                                      detail::SettingsDialogs& dialogs, ImportedModels& result) {
        CalibrationSetup set_up;
        Slic3r::ModelObject* object = nullptr;
        // What the plate's print is told, which a test may turn into other figures.
        CalibrationParams print_params = params;
        switch (params.mode) {
        case CalibrationMode::temp_tower:
            // Belt printers build along the conveyor, not vertically: a tall tower
            // cannot be sliced. Test model 0 ("Standard") is the sectioned tower;
            // 1 ("Overhang") the provini, which tell the print no calibration.
            if (is_belt_printer_selected(bundle)) {
                if (params.test_model < 1) {
                    double belt_angle_rad = 0.;
                    Slic3r::Vec3d belt_axis = Slic3r::Vec3d::UnitX();
                    belt_calib_rotation_params(bundle, belt_angle_rad, belt_axis);
                    set_up.objects = calib_temp_belt_sectioned(model, params, std::abs(belt_angle_rad), config, bundle);
                } else {
                    object = calib_temp_belt_provini(model, params, config, bundle, result.layer_gcodes);
                    print_params = CalibrationParams();
                }
                break;
            }
            object = calib_temp(model, params, config, bundle);
            break;
        case CalibrationMode::vol_speed_tower: object = calib_max_vol_speed(model, print_params, config, bundle); break;
        case CalibrationMode::retraction_tower: object = calib_retraction(model, params, config, bundle); break;
        case CalibrationMode::vfa_tower: object = calib_vfa(model, print_params, config, bundle); break;
        case CalibrationMode::pa_tower:
            calib_pa_common(bundle);
            object = calib_pa_tower(model, params, config, bundle);
            break;
        case CalibrationMode::pa_line:
        case CalibrationMode::pa_pattern: {
            // Plater::calib_pa() (ORCA-Belt): PA Line / PA Pattern have the belt plumbing in
            // place but are not validated yet, so belt printers keep to the PA Tower.
            double angle_rad = 0.;
            Slic3r::Vec3d axis = Slic3r::Vec3d::UnitX();
            if (belt_calib_rotation_params(bundle, angle_rad, axis)) {
                result.message = "PA Line and PA Pattern tests are not enabled yet on belt printers.\nPlease use the PA Tower method instead.";
                return set_up;
            }
            if (params.mode == CalibrationMode::pa_pattern) {
                calib_pa_common(bundle);
                set_up.objects = calib_pa_pattern(model, params, config, bundle, dialogs, set_up.plate_count);
                break;
            }
            // The G-code draws the lines itself (CalibPressureAdvanceLine); the model stands in for them.
            calib_pa_common(bundle);
            object = add_calibration_model(model, "pressure_advance/pressure_advance_test.drc", config);
            break;
        }
        case CalibrationMode::input_shaping_freq: object = calib_input_shaping_freq(model, params, config, bundle); break;
        case CalibrationMode::input_shaping_damp: object = calib_input_shaping_damp(model, params, config, bundle); break;
        case CalibrationMode::cornering: object = calib_cornering(model, params, config, bundle); break;
        default: result.message = "This calibration is not ported yet"; return set_up;
        }
        result.calibration = print_params;
        if (object != nullptr) {
            set_up.objects.push_back(object);
        }
        return set_up;
    });
}

CalibrationPrinter describe_calibration_printer(const ProfileSelection& profiles)
{
    CalibrationPrinter result;
    const std::lock_guard<std::mutex> engine_lock(detail::engine().mutex);
    if (detail::engine().bundle == nullptr) {
        result.message = "OrcaSlicer profiles are not loaded";
        return result;
    }
    Slic3r::PresetBundle& bundle = *detail::engine().bundle;
    Slic3r::DynamicPrintConfig config;
    if (const SliceStatus status = detail::select_profiles(bundle, profiles, config, result.message); status != SliceStatus::success) {
        result.status = SceneStatus::profile_not_found;
        return result;
    }
    const Slic3r::DynamicPrintConfig* printer_config = &bundle.printers.get_edited_preset().config;
    const auto* gcode_flavor_option = printer_config->option<Slic3r::ConfigOptionEnum<Slic3r::GCodeFlavor>>("gcode_flavor");
    if (gcode_flavor_option != nullptr) {
        result.gcode_flavor = gcode_flavor_option->serialize();
    }
    result.junction_deviation = has_junction_deviation(printer_config);

    // get_shaper_type_values()
    const Slic3r::ConfigOptionDef* def = printer_config->def()->get("input_shaping_type");
    if (gcode_flavor_option) {
        auto types = detail::input_shaper_types_for_flavor(gcode_flavor_option->value);
        for (Slic3r::InputShaperType type : types) {
            if (type == Slic3r::InputShaperType::Disable)
                continue;
            const std::size_t idx = static_cast<std::size_t>(type);
            if (def && idx < def->enum_values.size())
                result.shaper_types.push_back(def->enum_values[idx]);
            else
                result.shaper_types.push_back(std::to_string(static_cast<int>(type)));
        }
    }
    if (result.shaper_types.empty()) {
        if (def && !def->enum_values.empty())
            result.shaper_types = {def->enum_values.front()};
        else
            result.shaper_types = {"Default"};
    }
    result.belt_printer = is_belt_printer_selected(bundle);
    double angle_rad = 0.;
    Slic3r::Vec3d axis = Slic3r::Vec3d::UnitX();
    result.belt_tilted = belt_calib_rotation_params(bundle, angle_rad, axis);
    // boost::filesystem::exists(belt_temp_tower_asset(params)) of every range there is.
    boost::system::error_code error;
    const boost::filesystem::path towers = boost::filesystem::path(Slic3r::resources_dir()) / "calib" / "temperature_tower";
    for (boost::filesystem::directory_iterator it(towers, error), end; !error && it != end; it.increment(error)) {
        int start = 0;
        int finish = 0;
        char tail = 0;
        if (std::sscanf(it->path().filename().string().c_str(), "belt_temp_tower_%d_%d.st%c", &start, &finish, &tail) == 3 && tail == 'l') {
            result.belt_temp_towers.insert(result.belt_temp_towers.end(), {start, finish});
        }
    }
    result.status = SceneStatus::success;
    return result;
}

ImportedModels prepare_flow_rate_calibration(
    const bool linear,
    const int pass,
    const std::string& top_surface_pattern,
    const ProfileSelection& profiles,
    const std::string& output_prefix
)
{
    return prepare(profiles, output_prefix, [&](Slic3r::Model& model, const Slic3r::DynamicPrintConfig& config, Slic3r::PresetBundle& bundle,
                                                detail::SettingsDialogs& dialogs, ImportedModels& result) {
        CalibrationSetup set_up;
        Slic3r::ConfigOptionEnum<Slic3r::InfillPattern> pattern;
        if ((pass != 1 && pass != 2) || !pattern.deserialize(top_surface_pattern)) {
            result.message = "Unknown flow rate calibration";
            return set_up;
        }
        std::string file;
        if (linear) {
            file = pass == 1 ? "filament_flow/Orca-LinearFlow.3mf" : "filament_flow/Orca-LinearFlow_fine.3mf";
        } else {
            file = pass == 1 ? "filament_flow/flowrate-test-pass1.3mf" : "filament_flow/flowrate-test-pass2.3mf";
        }
        detail::Archive3mf archive;
        set_up.objects = add_calibration_3mf(model, file, config, dialogs, archive);
        // What the file brings into the presets, as load_files() applies it.
        detail::apply_3mf(archive, boost::filesystem::path(file).filename().string(), dialogs, result);

        // ORCA: pass the pattern
        adjust_settings_for_flowrate_calib(set_up.objects, linear, pass, pattern.value, bundle);
        auto printer_config = &bundle.printers.get_edited_preset().config;
        printer_config->set_key_value("resonance_avoidance", new Slic3r::ConfigOptionBool{false});

        calib_apply_belt_mode(model, bundle);
        return set_up;
    });
}

}  // namespace orcinus::orca

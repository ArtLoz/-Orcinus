// Belt printers, ported from OrcaSlicer's GUI, where the belt lives beside the
// plate and the G-code viewer: the designed (upright) view of belt G-code and
// its layer list (GCodeViewer::load_as_gcode()), the belt's open Y axis
// (PartPlate::belt_open_y()), the purge prism that replaces the wipe tower
// (ensure_belt_purge_tower() of BeltPurgeTower.cpp), the arrange parameters
// and reserved regions (init_arrange_params(), ArrangeJob::prepare_belt_regions())
// and the tilted plate's up direction the bed's gravity arrow shows
// (build_plate_tilt_up_direction() of GUI_App.cpp). The belt transform itself is
// libslic3r's (BeltTransformPipeline of BeltTransform.hpp).

#include <algorithm>
#include <cmath>
#include <limits>
#include <set>
#include <string>
#include <utility>
#include <vector>

#include "libslic3r/Arrange.hpp"
#include "libslic3r/BeltTransform.hpp"
#include "libslic3r/BoundingBox.hpp"
#include "libslic3r/BuildVolume.hpp"
#include "libslic3r/FilamentMixer.hpp"
#include "libslic3r/GCode/GCodeProcessor.hpp"
#include "libslic3r/Geometry.hpp"
#include "libslic3r/I18N.hpp"
#include "libslic3r/Model.hpp"
#include "libslic3r/PresetBundle.hpp"
#include "libslic3r/Print.hpp"
#include "libslic3r/PrintConfig.hpp"
#include "libslic3r/TriangleMesh.hpp"
#include "libslic3r/libslic3r.h"

#include "engine_context.hpp"
#include "orca_engine_adapter.hpp"

namespace orcinus::orca::detail {

BeltView belt_view(const Slic3r::GCodeProcessorResult& gcode_result, const Slic3r::Print& print)
{
    using namespace Slic3r;
    BeltView view;
    // Belt printers: drive the designed/raw view UI from the G-code itself. Only
    // BeltGCode writes the belt header, so its tilt (belt_tilt_angle) says whether
    // this is belt G-code.
    view.enabled = gcode_result.belt_tilt_angle > 0.f;
    view.angle = gcode_result.belt_tilt_angle;
    const bool is_belt = view.enabled && print.config().belt_printer.value;
    view.belt = is_belt;
    if (!is_belt) {
        return view;
    }

    // The designed view: the general belt inverse back to model/Cartesian space.
    Transform3d belt_inv = BeltTransformPipeline::build_gcode_back_transform(print.config());
    // Belt: move positions are stored as gcode_Z + belt_z_origin (the start G-code's
    // purge-blob advance baked into the machine-Z origin by its G92 Z0 resets).
    // Subtract that constant before the linear back-transform so every toolpath maps
    // to the model's belt coordinate.
    if (gcode_result.belt_z_origin != 0.0f)
        belt_inv = belt_inv * Transform3d(Eigen::Translation3d(Vec3d(0.0, 0.0, -double(gcode_result.belt_z_origin))));
    const bool apply_belt = !belt_inv.matrix().isApprox(Transform3d::Identity().matrix());
    if (apply_belt) {
        // The linear belt back-transform recovers the print's shape and orientation but
        // not the per-object placement/lift translation, which is recovered by anchoring
        // the back-transformed object body onto the upright model bounding box.
        BoundingBoxf3 model_bb;
        for (const PrintObject* po : print.objects())
            for (const ModelInstance* mi : po->model_object()->instances)
                model_bb.merge(po->model_object()->instance_bounding_box(*mi));
        // Tolerance around the model bbox for outlier rejection, and the minimum fraction
        // of MOVES (by count) the clip must retain before we trust it over the full bbox.
        constexpr double ANCHOR_CLIP_MARGIN_MM = 10.0;
        constexpr double ANCHOR_CLIP_MIN_KEEP = 0.5;
        BoundingBoxf3 tp_bb_clip, tp_bb_full;
        size_t n_filtered = 0, n_clip = 0;
        const double y_lo = model_bb.defined ? model_bb.min.y() - ANCHOR_CLIP_MARGIN_MM : -1e30;
        const double y_hi = model_bb.defined ? model_bb.max.y() + ANCHOR_CLIP_MARGIN_MM : 1e30;
        // The anchor aligns the toolpath body onto the object-only model bbox, so it is
        // built from OBJECT-body toolpaths only: support, skirt, brim and wipe-tower
        // extrusions are not part of the model mesh and extend past it.
        auto is_object_body = [](ExtrusionRole r) {
            return r != erSupportMaterial && r != erSupportMaterialInterface && r != erSupportTransition && r != erSkirt &&
                   r != erBrim && r != erWipeTower;
        };
        auto accumulate = [&](bool body_only) {
            tp_bb_clip = BoundingBoxf3();
            tp_bb_full = BoundingBoxf3();
            n_filtered = 0;
            n_clip = 0;
            for (const GCodeProcessorResult::MoveVertex& mv : gcode_result.moves)
                if (mv.type == EMoveType::Extrude && mv.layer_id >= 1 // skip layer-0 prime/skirt
                    && (!body_only || is_object_body(mv.extrusion_role))) {
                    ++n_filtered;
                    const Vec3d p = belt_inv * mv.position.cast<double>();
                    tp_bb_full.merge(p);
                    if (p.y() >= y_lo && p.y() <= y_hi) {
                        tp_bb_clip.merge(p);
                        ++n_clip;
                    }
                }
        };
        accumulate(/*body_only=*/true);
        // Fallback: a plate with no object-body extrusions above layer 0 (e.g. a
        // support-only object) re-accumulates over ALL extrude moves.
        if (n_filtered == 0)
            accumulate(/*body_only=*/false);
        // Use the clipped bbox when it still holds the bulk of the moves (outliers removed).
        const BoundingBoxf3& tp_bb =
            (tp_bb_clip.defined && n_filtered > 0 && double(n_clip) >= ANCHOR_CLIP_MIN_KEEP * double(n_filtered)) ? tp_bb_clip : tp_bb_full;
        if (model_bb.defined && tp_bb.defined) {
            // Anchor the back-transformed toolpath body onto the upright model bbox by its MIN corner.
            const Vec3d d = model_bb.min - tp_bb.min;
            belt_inv = Transform3d(Eigen::Translation3d(d)) * belt_inv;
        }
        view.designed = true;
        view.transform = belt_inv;
        // ORCA Tilt the marker to the layer normal of the designed belt view
        view.nozzle_axis = BeltTransformPipeline::build_rotation_matrix(print.config()).row(2).transpose();
    }

    // libvgcode labels a layer with the height of its toolpaths, which on a tilted
    // layer is wherever its last extrusion happened to end: the layers' print Z
    // instead (the slicer's layer Z, which increases along the belt), numbered the
    // way libvgcode::convert() numbers the layers: consecutively over the moves that exist.
    unsigned int src_layer_id = std::numeric_limits<unsigned int>::max();
    for (size_t i = 1; i < gcode_result.moves.size(); ++i) {
        const GCodeProcessorResult::MoveVertex& mv = gcode_result.moves[i];
        if (mv.layer_id != src_layer_id) {
            src_layer_id = mv.layer_id;
            view.layer_zs.emplace_back(mv.print_z);
        }
    }
    return view;
}

bool belt_open_y(const Slic3r::DynamicPrintConfig& printer)
{
    // PartPlate::belt_open_y(): a belt printer with belt_printer_infinite_y is open
    // along Y for the containment tests (the drawn plate keeps its shape).
    const auto* belt = printer.option<Slic3r::ConfigOptionBool>("belt_printer");
    const auto* infinite_y = printer.option<Slic3r::ConfigOptionBool>("belt_printer_infinite_y");
    return belt != nullptr && belt->value && infinite_y != nullptr && infinite_y->value;
}

Slic3r::Vec3d build_plate_tilt_up_direction(const Slic3r::DynamicPrintConfig& cfg)
{
    const auto* opt_x = cfg.option<Slic3r::ConfigOptionFloat>("build_plate_tilt_x");
    const auto* opt_y = cfg.option<Slic3r::ConfigOptionFloat>("build_plate_tilt_y");
    const double tilt_x = opt_x != nullptr ? opt_x->value : 0.;
    const double tilt_y = opt_y != nullptr ? opt_y->value : 0.;
    if (tilt_x == 0. && tilt_y == 0.)
        return Slic3r::Vec3d::UnitZ();
    return Slic3r::Vec3d(std::tan(Slic3r::Geometry::deg2rad(tilt_y)), std::tan(Slic3r::Geometry::deg2rad(tilt_x)), 1.).normalized();
}

bool is_belt_purge_prism(const Slic3r::ModelObject& object)
{
    const Slic3r::ConfigOption* opt = object.config.option("belt_purge_tower_object");
    return opt != nullptr && opt->getBool();
}

namespace {

// ensure_belt_purge_tower()'s Plan of a plate: what the plate needs.
struct Plan {
    bool wanted = false;
    BeltPurgeSignature sig;
    bool belt_is_y = true;
    int n_islands = 1;
    double w_sub = 0., length = 0., height = 0.;
    Slic3r::Vec3d center = Slic3r::Vec3d::Zero();
};

// The gap between the prism's sub-bars, which keeps them separate islands.
constexpr double PRISM_GAP = 1.0;

// PartPlate::contain_instance_totally() by check_outside(): the copy's box inside
// the plate's, open along Y on a belt with an infinite Y axis (open_belt_y()); a
// sinking copy counts from the plate up. The bed's excluded regions are not taken.
bool contained_totally(const Slic3r::ModelObject& object, const std::size_t instance, const Slic3r::BoundingBoxf3& plate_box, const bool open_y)
{
    const Slic3r::BoundingBoxf3 instance_box = object.instance_convex_hull_bounding_box(instance);
    Slic3r::BoundingBoxf3 box = plate_box;
    if (open_y) {
        box.min.y() = -1e5;
        box.max.y() = 1e5;
    }
    if (instance_box.max.z() > box.min.z())
        box.min.z() += instance_box.min.z(); // not considering outsize if sinking
    return box.contains(instance_box);
}

// The sizing and placement half of ensure_belt_purge_tower() for the one plate,
// read from full_cfg (preset_bundle->full_config(), the config the backend slices
// with), with the plate's origin at plate_origin.
Plan plan_belt_purge_tower(const Slic3r::Model& model, const Slic3r::DynamicPrintConfig& full_cfg, const Slic3r::Vec2d& plate_origin_2d)
{
    using namespace Slic3r;
    Plan plan;
    const DynamicPrintConfig& printer_config = full_cfg;
    const DynamicPrintConfig& print_config = full_cfg;
    const DynamicPrintConfig& project_config = full_cfg;

    const auto* belt_opt = printer_config.option<ConfigOptionBool>("belt_printer");
    const bool belt = belt_opt != nullptr && belt_opt->value;
    // Belt purge tower is its own type, gated by the belt-only printer option
    // enable_belt_purge_tower (not the classic process enable_prime_tower).
    const bool prime_tower_enabled = printer_config.has("enable_belt_purge_tower") && printer_config.opt_bool("enable_belt_purge_tower");
    const auto* seq_opt = print_config.option<ConfigOptionEnum<PrintSequence>>("print_sequence");
    const bool by_object = seq_opt != nullptr && seq_opt->value == PrintSequence::ByObject;
    const bool open_y = belt_open_y(printer_config);

    // Mixed filament slots are expanded to their physical components below.
    std::vector<unsigned char> is_mixed;
    std::vector<std::string> comp_strs;
    if (const auto* o = full_cfg.option<ConfigOptionBools>("filament_is_mixed"))
        is_mixed = o->values;
    if (const auto* o = full_cfg.option<ConfigOptionStrings>("filament_mixed_components"))
        comp_strs = o->values;

    const double gap = PRISM_GAP;
    const double layer_h = print_config.has("layer_height") ? print_config.opt_float("layer_height") : 0.2;

    // Belt geometry. The rotation axis is the gantry tilt axis; the belt travels
    // along the *other* horizontal axis (X-rotation -> belt along Y). For no/Z
    // rotation we fall back to vertical slicing geometry (theta = 90 deg).
    const auto* axis_opt = printer_config.option<ConfigOptionEnum<BeltRotationAxis>>("belt_slice_rotation");
    const auto* angle_opt = printer_config.option<ConfigOptionFloat>("belt_slice_rotation_angle");
    const BeltRotationAxis rot = axis_opt != nullptr ? axis_opt->value : BeltRotationAxis::X;
    const bool belt_is_y = (rot != BeltRotationAxis::Y); // X / None / Z -> belt along Y
    double theta = M_PI / 2.;
    if ((rot == BeltRotationAxis::X || rot == BeltRotationAxis::Y) && angle_opt != nullptr && std::abs(angle_opt->value) > EPSILON)
        theta = std::clamp(Geometry::deg2rad(std::abs(angle_opt->value)), Geometry::deg2rad(5.), M_PI / 2.);
    const double sin_t = std::sin(theta);
    const double cot_t = std::cos(theta) / sin_t;

    // purge_in_prime_tower and single_extruder_multi_material are printer options.
    const bool use_matrix = (printer_config.has("purge_in_prime_tower") && printer_config.opt_bool("purge_in_prime_tower")) &&
                            (printer_config.has("single_extruder_multi_material") && printer_config.opt_bool("single_extruder_multi_material"));
    const double prime_volume = print_config.has("prime_volume") ? print_config.opt_float("prime_volume") : 45.;
    const double printable_height = printer_config.has("printable_height") ? printer_config.opt_float("printable_height") : 250.;

    // The bed (printable_area) is plate-local but model instances live in the
    // plate's world frame, so the plate origin is added to every bed coordinate.
    const double inset = 1.;
    BoundingBoxf bed_ext;
    if (const auto* bed_opt = printer_config.option<ConfigOptionPoints>("printable_area"); bed_opt != nullptr && !bed_opt->values.empty())
        bed_ext = get_extents(bed_opt->values);
    // PartPlate::get_build_volume(): the plate's box the copies are checked against.
    const double eps = BuildVolume::SceneEpsilon;
    BoundingBoxf3 plate_box;
    if (bed_ext.defined)
        plate_box = BoundingBoxf3(Vec3d(bed_ext.min.x() + plate_origin_2d.x() - eps, bed_ext.min.y() + plate_origin_2d.y() - eps, -eps),
                                  Vec3d(bed_ext.max.x() + plate_origin_2d.x() + eps, bed_ext.max.y() + plate_origin_2d.y() + eps, printable_height + eps));

    // Filaments used and bounding extent of the non-prism objects on this plate
    // (1-based filament ids; volume extruder 0 = object default).
    std::set<int> filaments;
    double x_min = std::numeric_limits<double>::max();
    double x_max = -std::numeric_limits<double>::max();
    double y_min = std::numeric_limits<double>::max();
    double y_max = -std::numeric_limits<double>::max();
    double z_max = 0.;
    bool have_objects = false;
    if (belt) {
        for (const ModelObject* mo : model.objects) {
            if (is_belt_purge_prism(*mo))
                continue;
            int obj_extruder = 1;
            if (const ConfigOption* opt = mo->config.option("extruder"); opt != nullptr && opt->getInt() > 0)
                obj_extruder = opt->getInt();
            bool any_instance_on_plate = false;
            for (int inst_idx = 0; inst_idx < (int) mo->instances.size(); ++inst_idx) {
                if (!contained_totally(*mo, std::size_t(inst_idx), plate_box, open_y))
                    continue;
                any_instance_on_plate = true;
                const BoundingBoxf3 bb = mo->instance_bounding_box(inst_idx);
                x_min = std::min(x_min, bb.min.x());
                x_max = std::max(x_max, bb.max.x());
                y_min = std::min(y_min, bb.min.y());
                y_max = std::max(y_max, bb.max.y());
                z_max = std::max(z_max, bb.max.z());
            }
            if (!any_instance_on_plate)
                continue;
            have_objects = true;
            for (const ModelVolume* mv : mo->volumes)
                for (int e : mv->get_extruders())
                    filaments.insert(e > 0 ? e : obj_extruder);
        }
    }

    // A mixed filament slot is VIRTUAL: the toolchanges the prism has to absorb are
    // between its physical components, so the slots are expanded as the backend does.
    if (has_any_mixed_filament(is_mixed)) {
        std::vector<unsigned int> zero_based;
        zero_based.reserve(filaments.size());
        for (int f : filaments)
            if (f > 0)
                zero_based.push_back((unsigned int) (f - 1));
        zero_based = expand_mixed_filaments(zero_based, is_mixed, comp_strs);
        filaments.clear();
        for (unsigned int f : zero_based)
            filaments.insert((int) f + 1);
    }

    plan.wanted = belt && prime_tower_enabled && !by_object && have_objects && filaments.size() > 1;
    if (!plan.wanted)
        return plan;

    // --- Sizing -----------------------------------------------------------
    const int n_islands = std::max(1, (int) filaments.size() - 1);
    // Every disconnected island needs at least 1 mm of printable width.
    const double min_width = n_islands + (n_islands - 1) * gap;
    const double width = std::max(min_width, print_config.has("belt_purge_tower_width") ? print_config.opt_float("belt_purge_tower_width") : 35.);
    const double printable_width = width - (n_islands - 1) * gap;

    // Parts' extent along the belt-travel axis and the lateral (across-belt) axis.
    const double belt_min = belt_is_y ? y_min : x_min;
    const double belt_max = belt_is_y ? y_max : x_max;
    const double lat_min = belt_is_y ? x_min : y_min;
    const double lat_max = belt_is_y ? x_max : y_max;

    // Worst-case purge volume of one layer: up to (filament count - 1) toolchanges,
    // each needing the worst flush matrix entry (Print::_plan_belt_purge()).
    double max_flush = prime_volume;
    if (use_matrix) {
        const size_t extruder_nums = engine().bundle->get_printer_extruder_count();
        const std::vector<double> matrix = get_flush_volumes_matrix(project_config.option<ConfigOptionFloats>("flush_volumes_matrix")->values, 0, extruder_nums);
        const auto* multi_opt = project_config.option<ConfigOptionFloats>("flush_multiplier");
        const double multiplier = multi_opt != nullptr && !multi_opt->values.empty() ? multi_opt->get_at(0) : 1.;
        const int n_total = (int) (std::sqrt(double(matrix.size())) + 0.5);
        double m = 0.;
        for (int i : filaments)
            for (int j : filaments)
                if (i != j && i <= n_total && j <= n_total)
                    m = std::max(m, matrix[size_t(i - 1) * n_total + size_t(j - 1)]);
        if (m > 0.)
            max_flush = m * multiplier;
    }
    const double v_layer = double(filaments.size() - 1) * max_flush;

    // Height from the per-layer purge demand: a tilted slicing plane cuts a
    // printable_width x (height/sin) rectangle out of the bars.
    const double eta = 0.85;
    const double safety = 1.6;
    double height = safety * v_layer * sin_t / (printable_width * layer_h * eta);
    height = std::clamp(height, 8.0, std::max(8.0, printable_height));

    // --- Idempotence (input-keyed) ----------------------------------------
    // Keyed on the inputs, not the prism's resulting box: the user may move the
    // prism, which then stays where it was put until the inputs change.
    const Vec3d plate_origin(plate_origin_2d.x(), plate_origin_2d.y(), 0.);
    auto q = [](double v) { return std::lround(v * 10.0); }; // 0.1 mm quantization
    BeltPurgeSignature& new_sig = plan.sig;
    new_sig.valid = true;
    new_sig.filament_count = (int) filaments.size();
    new_sig.key[0] = q(width);
    new_sig.key[1] = q(layer_h);
    new_sig.key[2] = q(height);
    new_sig.key[3] = q(belt_min);
    new_sig.key[4] = q(belt_max);
    new_sig.key[5] = q(lat_min);
    new_sig.key[6] = q(z_max);
    new_sig.key[7] = static_cast<long>(rot);
    new_sig.key[8] = std::lround(theta * 10000.0);
    new_sig.key[9] = q(lat_max);
    new_sig.key[10] = q(plate_origin.x());
    new_sig.key[11] = q(plate_origin.y());
    if (bed_ext.defined) {
        new_sig.key[12] = q(bed_ext.max.x());
        new_sig.key[13] = q(bed_ext.max.y());
    }

    // --- Position ----------------------------------------------------------
    // Covering the parts' whole band needs belt_start <= y_min - H*cot (bar's own
    // leading ramp) and belt_end >= y_max + z_max*cot (parts' top features print
    // further up the belt). Along the belt the bar stops at the end of the plate.
    const double margin = 5.;
    const double ramp_compensation = height / sin_t;
    const double belt_origin = plate_origin[belt_is_y ? 1 : 0];
    double belt_end = belt_max + margin + ramp_compensation + z_max * cot_t; // + parts' top-feature belt reach
    if (bed_ext.defined)
        belt_end = std::min(belt_end, belt_origin + (belt_is_y ? bed_ext.max.y() : bed_ext.max.x()) - inset);
    const double belt_start = std::max(belt_origin, std::min(belt_min - ramp_compensation, belt_end - 10.)); // leading ramp, toward belt origin
    const double length = std::max(belt_end - belt_start, 10.);
    belt_end = belt_start + length;
    const double belt_center = 0.5 * (belt_start + belt_end);

    // Across-belt: flush against the bed's maximum edge, inset by half the bar width.
    const double lat_origin = plate_origin[belt_is_y ? 0 : 1];
    double lat_center = lat_max + 5. + 0.5 * width; // fallback: just past the parts
    if (bed_ext.defined) {
        const double bed_lat_max = belt_is_y ? bed_ext.max.x() : bed_ext.max.y();
        lat_center = lat_origin + bed_lat_max - inset - 0.5 * width;
    }

    plan.belt_is_y = belt_is_y;
    plan.n_islands = n_islands;
    plan.w_sub = (width - (n_islands - 1) * gap) / n_islands;
    plan.length = length;
    plan.height = height;
    plan.center = Vec3d(belt_is_y ? lat_center : belt_center, belt_is_y ? belt_center : lat_center, 0.5 * height);
    return plan;
}

} // namespace

bool ensure_belt_purge_tower(
    Slic3r::Model& model,
    const Slic3r::DynamicPrintConfig& full_cfg,
    const int plate_count,
    std::vector<BeltPurgeSignature>& sigs,
    std::vector<int>& removed,
    std::vector<Slic3r::ModelObject*>& created
)
{
    using namespace Slic3r;
    // GUI::ensure_belt_purge_tower(): every plate gets its own prism. A prism
    // belongs to the plate it lies on (PartPlateList::find_instance()); one that
    // lies on no plate is stale.
    sigs.resize(size_t(std::max(plate_count, 0)));
    std::vector<std::vector<int>> prisms_by_plate(static_cast<size_t>(std::max(plate_count, 0)));
    std::vector<int> stale_prisms;
    for (int i = 0; i < (int) model.objects.size(); ++i)
        if (is_belt_purge_prism(*model.objects[i])) {
            const int plate_idx = model.objects[i]->instances.empty() ? -1 : plate_of(*model.objects[i], 0, full_cfg, plate_count);
            if (plate_idx >= 0 && plate_idx < plate_count)
                prisms_by_plate[size_t(plate_idx)].push_back(i);
            else
                stale_prisms.push_back(i);
        }

    // Deletes prism objects (Plater::priv::remove() without the scene update),
    // highest index first, so the others stay valid; the app removes the same
    // indices from its list.
    auto remove_prisms = [&](std::vector<int> idxs) {
        std::sort(idxs.begin(), idxs.end());
        for (auto it = idxs.rbegin(); it != idxs.rend(); ++it) {
            model.delete_object(size_t(*it));
            removed.push_back(*it);
        }
    };
    auto all_prisms = [&]() {
        std::vector<int> all = stale_prisms;
        for (const auto& v : prisms_by_plate)
            all.insert(all.end(), v.begin(), v.end());
        return all;
    };

    // Cheap early-out for non-belt printers, which also tidies up a stale prism
    // if the user switched away from a belt printer.
    {
        const auto* belt_pre = full_cfg.option<ConfigOptionBool>("belt_printer");
        if (belt_pre == nullptr || !belt_pre->value) {
            std::fill(sigs.begin(), sigs.end(), BeltPurgeSignature{});
            const std::vector<int> all = all_prisms();
            if (all.empty())
                return false;
            remove_prisms(all);
            return true;
        }
    }

    // What each plate needs, decided before anything is deleted or created.
    std::vector<Plan> plans(static_cast<size_t>(std::max(plate_count, 0)));
    for (int plate_idx = 0; plate_idx < plate_count; ++plate_idx)
        plans[size_t(plate_idx)] = plan_belt_purge_tower(model, full_cfg, plate_origin(full_cfg, plate_idx, plate_count));

    // --- Decide ---------------------------------------------------------------
    // A plate whose prism exists and matches its recorded inputs is left alone, so
    // subsequent ticks are no-ops until the parts/config actually change.
    std::vector<int> to_delete = stale_prisms;
    std::vector<int> to_create;
    for (int plate_idx = 0; plate_idx < plate_count; ++plate_idx) {
        const Plan& plan = plans[size_t(plate_idx)];
        const std::vector<int>& existing = prisms_by_plate[size_t(plate_idx)];
        BeltPurgeSignature& sig = sigs[size_t(plate_idx)];
        if (!plan.wanted) {
            sig = BeltPurgeSignature{};
            to_delete.insert(to_delete.end(), existing.begin(), existing.end());
        } else if (existing.size() == 1 && model.objects[size_t(existing.front())]->instances.size() == 1 && plan.sig == sig) {
            continue;
        } else {
            to_delete.insert(to_delete.end(), existing.begin(), existing.end());
            to_create.push_back(plate_idx);
        }
    }
    if (to_delete.empty() && to_create.empty())
        return false;

    remove_prisms(to_delete);

    // --- (Re)create -----------------------------------------------------------
    // Build the prism as N DISCONNECTED sub-bars side by side across the belt,
    // N = (filaments - 1) = the worst-case number of toolchanges on one layer, so
    // each swap on a layer claims an island (an infill collection) of its own.
    for (int plate_idx : to_create) {
        const Plan& plan = plans[size_t(plate_idx)];

        TriangleMesh prism_mesh;
        for (int i = 0; i < plan.n_islands; ++i) {
            const double lat_off = i * (plan.w_sub + PRISM_GAP);
            // Box dims: lateral = w_sub, along-belt = length, vertical = height.
            TriangleMesh box = plan.belt_is_y ? make_cube(plan.w_sub, plan.length, plan.height)  // X = lateral, Y = belt
                                              : make_cube(plan.length, plan.w_sub, plan.height); // X = belt,    Y = lateral
            box.translate(plan.belt_is_y ? Vec3f((float) lat_off, 0.f, 0.f) : Vec3f(0.f, (float) lat_off, 0.f));
            prism_mesh.merge(box);
        }

        ModelObject* new_object = model.add_object();
        new_object->name = I18N::translate("Belt Purge Tower");
        new_object->add_instance();
        ModelVolume* new_volume = new_object->add_volume(std::move(prism_mesh));
        new_volume->name = new_object->name;

        auto& cfg = new_object->config;
        cfg.set_key_value("belt_purge_tower_object", new ConfigOptionBool(true));
        cfg.set_key_value("flush_into_objects", new ConfigOptionBool(true));
        cfg.set_key_value("extruder", new ConfigOptionInt(1));
        // Sacrificial solid prism: one wall, no shells, dense rectilinear infill —
        // every extrusion is overriddable, so the absorbed volume matches the
        // cross-section x layer-height estimate used for the height above.
        cfg.set_key_value("wall_loops", new ConfigOptionInt(1));
        cfg.set_key_value("top_shell_layers", new ConfigOptionInt(0));
        cfg.set_key_value("bottom_shell_layers", new ConfigOptionInt(0));
        cfg.set_key_value("sparse_infill_density", new ConfigOptionPercent(100));
        cfg.set_key_value("sparse_infill_pattern", new ConfigOptionEnum<InfillPattern>(ipRectilinear));
        cfg.set_key_value("enable_support", new ConfigOptionBool(false));
        cfg.set_key_value("brim_type", new ConfigOptionEnum<BrimType>(btNoBrim));
        cfg.set_key_value("seam_slope_type", new ConfigOptionEnum<SeamScarfType>(SeamScarfType::None));
        cfg.set_key_value("precise_z_height", new ConfigOptionBool(false));

        // Drop to the bed, then translate the instance by the delta between the
        // object's ACTUAL bbox center and the target.
        new_object->invalidate_bounding_box();
        new_object->ensure_on_bed();
        const BoundingBoxf3 cur = new_object->bounding_box_exact();
        new_object->translate_instances(Vec3d(plan.center.x() - cur.center().x(), plan.center.y() - cur.center().y(), 0.0));
        new_object->instances.front()->set_assemble_transformation(new_object->instances.front()->get_transformation());

        // add_object_to_list(obj_idx, false): the object joins the end of the
        // list; selection is left untouched (auto-managed object).
        created.push_back(new_object);
        sigs[size_t(plate_idx)] = plan.sig;
    }
    return true;
}

void set_belt_arrange_params(Slic3r::arrangement::ArrangeParams& params, const Slic3r::PrintConfig& print_config)
{
    using namespace Slic3r;
    if (!print_config.belt_printer.value)
        return;
    // Parts print in belt order: the belt runs across the gantry's tilt axis, a
    // rotation about X prints toward +Y and one about Y toward -X (see
    // BeltTransform), a negative angle flips that, and a tilted layer reaches
    // cot(angle) * height past a part's far edge.
    const BeltRotationAxis axis = print_config.belt_slice_rotation.value;
    const double angle = print_config.belt_slice_rotation_angle.value;
    const bool tilted = (axis == BeltRotationAxis::X || axis == BeltRotationAxis::Y) && std::abs(angle) > EPSILON;
    params.is_belt = true;
    params.belt_axis = axis == BeltRotationAxis::Y ? 0 : 1;
    params.belt_reversed = tilted && ((axis == BeltRotationAxis::Y) != (angle < 0.));
    params.belt_tilt_slope = tilted ? float(1. / std::tan(Geometry::deg2rad(std::clamp(std::abs(angle), 5., 90.)))) : 0.f;
}

void add_belt_regions(
    std::vector<Slic3r::arrangement::ArrangePolygon>& unselected,
    const std::vector<Slic3r::arrangement::ArrangePolygon>& selected,
    const Slic3r::DynamicPrintConfig& config,
    const Slic3r::arrangement::ArrangeParams& params,
    const int num_plates
)
{
    using namespace Slic3r;
    using arrangement::ArrangePolygon;
    // Belt printers pack their parts against the edges of the bed, so what has to
    // stay free there is reserved with fixed virtual items on every plate, the way
    // the bed's own exclusion areas are:
    // - the strip the purge prism comes back to, flush with the far lateral edge (see
    //   ensure_belt_purge_tower), when the parts use more than one filament;
    // - the brim along every edge: a belt brim is printed brim_width wide for every brim
    //   type but none. Between parts the brims may overlap, as on any printer.
    if (!params.is_belt || params.is_seq_print)
        return;
    const BoundingBoxf bed = get_extents(config.opt<ConfigOptionPoints>("printable_area")->values);
    const bool belt_is_y = params.belt_axis == 1;
    std::vector<BoundingBoxf> regions;

    std::set<int> filaments;
    for (const std::vector<ArrangePolygon>* items : {&selected, const_cast<const std::vector<ArrangePolygon>*>(&unselected)})
        for (const ArrangePolygon& ap : *items)
            if (!ap.is_virt_object)
                filaments.insert(ap.extrude_ids.begin(), ap.extrude_ids.end());
    if (config.opt_bool("enable_belt_purge_tower") && filaments.size() > 1) {
        // The prism is at least one millimetre per island plus the gaps between them.
        const int islands = int(filaments.size()) - 1;
        const double width = std::max(config.opt_float("belt_purge_tower_width"), 2. * islands - 1.) + 1.; // + the prism's edge inset
        BoundingBoxf strip = bed;
        if (belt_is_y)
            strip.min.x() = std::max(bed.min.x(), bed.max.x() - width);
        else
            strip.min.y() = std::max(bed.min.y(), bed.max.y() - width);
        regions.push_back(strip);
    }

    // Virtual items are inflated by the one millimetre exclusion gap already.
    const double brim = config.opt_enum<BrimType>("brim_type") == btNoBrim ?
                            0. :
                            config.opt_float("brim_width") + config.opt_float("brim_object_gap") + config.opt_float("extra_brim_width") - 1.;
    if (brim > 0.) {
        regions.emplace_back(bed.min, Vec2d(bed.min.x() + brim, bed.max.y()));
        regions.emplace_back(Vec2d(bed.max.x() - brim, bed.min.y()), bed.max);
        regions.emplace_back(bed.min, Vec2d(bed.max.x(), bed.min.y() + brim));
        regions.emplace_back(Vec2d(bed.min.x(), bed.max.y() - brim), bed.max);
    }

    for (int j = 0; j < num_plates; ++j)
        for (size_t i = 0; i < regions.size(); ++i) {
            ArrangePolygon ap;
            ap.poly.contour = scaled(regions[i]).polygon();
            ap.translation = Vec2crd(0, 0);
            ap.rotation = 0.f;
            ap.is_virt_object = true;
            ap.bed_idx = j;
            ap.height = 1;
            ap.name = "BeltRegion" + std::to_string(i);
            unselected.emplace_back(std::move(ap));
        }
}

} // namespace orcinus::orca::detail

// IDEX/IQEX (IMEX) parallel printing of the plates, ported from OrcaSlicer's
// GUI, where it lives beside the plate: a plate's mode and the zones it lays
// on the plate (PartPlate::get_imex_mode(), get_effective_imex_mode(),
// calc_imex_zones(), imex_placement_violation(),
// has_imex_multimaterial_conflict()), the plate's mode icon
// (PartPlate::render() with PLATE_IMEX_MODE_ID), Plater's
// imex_placement_error() and collect_imex_warnings(), and
// ArrangeJob::prepare_imex_zones(). The layout itself is libslic3r's
// (compute_imex_zone_layout() of IMEXZones.hpp), as are the arranger
// (IMEXArrange.hpp) and the routing of the filaments (IMEXHelpers.hpp).

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <map>
#include <optional>
#include <string>
#include <vector>

#include <boost/format.hpp>

#include "libslic3r/BoundingBox.hpp"
#include "libslic3r/ClipperUtils.hpp"
#include "libslic3r/ExPolygon.hpp"
#include "libslic3r/FilamentMixer.hpp"
#include "libslic3r/GCode/WipeTowerEstimate.hpp"
#include "libslic3r/Geometry.hpp"
#include "libslic3r/I18N.hpp"
#include "libslic3r/IMEXArrange.hpp"
#include "libslic3r/IMEXHelpers.hpp"
#include "libslic3r/IMEXZones.hpp"
#include "libslic3r/Model.hpp"
#include "libslic3r/Polygon.hpp"
#include "libslic3r/Preset.hpp"
#include "libslic3r/PresetBundle.hpp"
#include "libslic3r/PrintConfig.hpp"
#include "libslic3r/Tesselate.hpp"
#include "libslic3r/libslic3r.h"

#include "engine_context.hpp"
#include "orca_engine_adapter.hpp"

namespace orcinus::orca::detail {
namespace {

const std::string IMEX_PARALLEL_MODE = "imex_parallel_mode";
const std::string IMEX_HEAD_FILAMENT_MAP = "imex_head_filament_map";

// The value a plate's own settings give key; empty for none.
std::string plate_value(const ModelSettings& settings, const std::string& key)
{
    for (std::size_t index = 0; index < settings.keys.size() && index < settings.values.size(); ++index) {
        if (settings.keys[index] == key) {
            return settings.values[index];
        }
    }
    return {};
}

const Slic3r::DynamicPrintConfig& printer_config()
{
    return engine().bundle->printers.get_edited_preset().config;
}

bool printer_is_imex(const Slic3r::DynamicPrintConfig& printer_cfg)
{
    const auto* is_imex_opt = printer_cfg.option<Slic3r::ConfigOptionBool>("is_imex");
    return is_imex_opt != nullptr && is_imex_opt->value;
}

// The process preset's imex_parallel_mode, the fallback a plate on Primary prints in.
std::string process_mode()
{
    const auto* mode_opt = engine().bundle->prints.get_edited_preset().config.option<Slic3r::ConfigOptionString>(IMEX_PARALLEL_MODE);
    return mode_opt != nullptr ? mode_opt->value : std::string();
}

// PartPlate::get_shape() of the current plate: its printable area at its origin.
Slic3r::Pointfs current_plate_shape(const Slic3r::DynamicPrintConfig& config)
{
    Slic3r::Pointfs shape = config.option<Slic3r::ConfigOptionPoints>("printable_area")->values;
    const Slic3r::Vec2d origin = plate_origin(config, engine().plate_index, engine().plate_count);
    for (Slic3r::Vec2d& point : shape) {
        point += origin;
    }
    return shape;
}

// PartPlate::imex_hull_violates(): the hull overlaps a secondary zone or a
// carriage danger strip, the one definition of overlap the object and prime
// tower checks share.
bool imex_hull_violates(const Slic3r::ImexZoneLayout& layout, const Slic3r::Polygon& hull)
{
    return Slic3r::imex_hull_violates_zones(layout.secondary_zone_boxes, hull)
        || Slic3r::imex_hull_violates_zones(layout.collision_zones, hull);
}

// PartPlate::imex_wipe_tower_hull(): the prime tower is not a ModelObject, so
// the footprint the scene draws is validated, in the plate-list coordinates
// the zones use; empty when the plate prints no tower. Whether a tower is
// printed is libslic3r's prime_tower_is_printed(), with the plate's print
// sequence and its printable copies. The footprint is the tower the 3D view
// draws (plate_tower(), describe_wipe_tower()), grown by its brim and turned
// about its anchor corner as the real tower is.
Slic3r::Polygon imex_wipe_tower_hull(const Slic3r::Model& model, const Slic3r::DynamicPrintConfig& config, const ModelSettings& plate_settings)
{
    using namespace Slic3r;
    Model plate = model;
    keep_current_plate(plate, config);
    if (plate.objects.empty()) {
        return {};
    }
    const DynamicPrintConfig& print_cfg = engine().bundle->prints.get_edited_preset().config;
    const bool placed = std::find(plate_settings.keys.begin(), plate_settings.keys.end(), std::string("wipe_tower_x")) != plate_settings.keys.end();
    const PlateTower tower = plate_tower(plate, config, placed);

    int printable_instances = 0;
    for (const ModelObject* object : plate.objects) {
        for (const ModelInstance* instance : object->instances) {
            if (instance->printable) {
                ++printable_instances;
            }
        }
    }
    // The mixed flags are project settings; each mixed slot counts once, as in normalize_fdm_2.
    const auto* mixed_opt = engine().bundle->project_config.option<ConfigOptionBools>("filament_is_mixed");
    const bool has_mixed = mixed_opt != nullptr && has_any_mixed_filament(mixed_opt->values);
    if (!prime_tower_is_printed(print_cfg, config.opt_enum<PrintSequence>("print_sequence"), int(tower.filaments.size()), printable_instances, has_mixed)) {
        return {};
    }
    if (tower.width <= 0. || tower.depth <= 0.) {
        return {};
    }

    const double brim = tower.brim_width;
    Polygon hull({
        {scaled(tower.x - brim), scaled(tower.y - brim)},
        {scaled(tower.x + tower.width + brim), scaled(tower.y - brim)},
        {scaled(tower.x + tower.width + brim), scaled(tower.y + tower.depth + brim)},
        {scaled(tower.x - brim), scaled(tower.y + tower.depth + brim)},
    });
    // The estimate is an axis-aligned box, but the real tower is rotated about its anchor
    // corner before placement, so without this a rotated footprint escapes the hull.
    if (const auto* rot = config.option<ConfigOptionFloat>("wipe_tower_rotation_angle"); rot != nullptr && rot->value != 0.) {
        hull.rotate(Geometry::deg2rad(rot->value), Point(scaled(tower.x), scaled(tower.y)));
    }
    // Plate-local mm to plate-list coordinates, which the zones and instance hulls use.
    const Vec2d origin = plate_origin(config, engine().plate_index, engine().plate_count);
    hull.translate(Point(scaled(origin.x()), scaled(origin.y())));
    return hull;
}

// What PartPlate::calc_imex_zones() turns every rectangle into: the rectangle
// clipped to the bed outline, the first piece of it triangulated as
// init_model_from_poly() fills it; nothing for one entirely off the bed.
void push_zone_fill(
    const std::string& mode,
    const ImexZoneKind kind,
    const Slic3r::BoundingBoxf& box,
    const Slic3r::ExPolygon& bed_poly,
    PlateDescription& result
)
{
    using namespace Slic3r;
    ExPolygon cell;
    cell.contour.append({scale_(box.min.x()), scale_(box.min.y())});
    cell.contour.append({scale_(box.max.x()), scale_(box.min.y())});
    cell.contour.append({scale_(box.max.x()), scale_(box.max.y())});
    cell.contour.append({scale_(box.min.x()), scale_(box.max.y())});
    const ExPolygons clipped = intersection_ex(ExPolygons{cell}, ExPolygons{bed_poly});
    if (clipped.empty() || clipped.front().contour.size() < 3) {
        return;
    }
    const std::vector<Vec2f> corners = triangulate_expolygon_2f(clipped.front(), NORMALS_UP);
    if (corners.empty()) {
        return;
    }
    result.imex_zone_modes.push_back(mode);
    result.imex_zone_kinds.push_back(std::int32_t(kind));
    result.imex_zone_counts.push_back(std::int32_t(corners.size()));
    for (const Vec2f& corner : corners) {
        result.imex_zone_triangles.push_back(corner.x());
        result.imex_zone_triangles.push_back(corner.y());
    }
}

}  // namespace

std::string imex_plate_mode(const ModelSettings& plate_settings)
{
    // PartPlate::get_imex_mode()
    const std::string mode = plate_value(plate_settings, IMEX_PARALLEL_MODE);
    return mode.empty() ? std::string(Slic3r::kImexPrimaryMode) : mode;
}

std::string effective_imex_mode(const ModelSettings& plate_settings)
{
    // PartPlate::get_effective_imex_mode(): the plate's own mode takes priority over the
    // process preset's, which a plate on Primary slices in.
    const std::string mode = imex_plate_mode(plate_settings);
    if (mode != Slic3r::kImexPrimaryMode) {
        return mode;
    }
    const std::string process = process_mode();
    return process.empty() ? std::string(Slic3r::kImexPrimaryMode) : process;
}

Slic3r::ImexZoneLayout imex_zone_layout(const ModelSettings& plate_settings, const Slic3r::BoundingBoxf& bed_extents)
{
    // PartPlate::calc_imex_zones(): the edited printer, the plate's own mode and the
    // process preset's, which the library falls back to while the plate is on Primary.
    return Slic3r::compute_imex_zone_layout(printer_config(), imex_plate_mode(plate_settings), process_mode(), bed_extents);
}

std::string imex_placement_error(Slic3r::Model& model, const Slic3r::DynamicPrintConfig& config, const ModelSettings& plate_settings)
{
    using namespace Slic3r;
    // PartPlate::imex_placement_violation(), on the zones of the current plate where it stands.
    const ImexZoneLayout layout = imex_zone_layout(plate_settings, get_extents(current_plate_shape(config)));
    if (layout.secondary_zone_boxes.empty() && layout.collision_zones.empty()) {
        return {};
    }
    enum class Violation { None, Object, PrimeTower };
    Violation violation = Violation::None;
    // obj_to_instance_set: the copies the current plate holds (PartPlateList::find_instance).
    for (ModelObject* object : model.objects) {
        for (std::size_t index = 0; index < object->instances.size() && violation == Violation::None; ++index) {
            if (plate_of(*object, index, config, engine().plate_count) != engine().plate_index) {
                continue;
            }
            if (imex_hull_violates(layout, object->instances[index]->convex_hull_2d())) {
                violation = Violation::Object;
            }
        }
    }
    if (violation == Violation::None && imex_hull_violates(layout, imex_wipe_tower_hull(model, config, plate_settings))) {
        violation = Violation::PrimeTower;
    }

    // Plater.cpp's imex_placement_error(): the message names both kinds of reserved area,
    // because the carriage clearance strips sit inside the primary zone.
    switch (violation) {
    case Violation::Object:
        return I18N::translate("Cannot slice: an object overlaps an area reserved for IDEX/IQEX parallel printing "
                               "(a secondary zone, or a carriage clearance strip inside the primary zone).");
    case Violation::PrimeTower:
        return I18N::translate("Cannot slice: the prime tower overlaps an area reserved for IDEX/IQEX parallel printing "
                               "(a secondary zone, or a carriage clearance strip inside the primary zone).");
    case Violation::None:
        break;
    }
    return {};
}

bool imex_multimaterial_conflict(const std::vector<int>& used_1b, const ModelSettings& plate_settings)
{
    using namespace Slic3r;
    // PartPlate::has_imex_multimaterial_conflict(): the badge fires exactly when
    // Print::validate() would block the plate, through imex_multicolor_block_reason().
    PresetBundle& bundle = *engine().bundle;
    const DynamicPrintConfig& printer_cfg = printer_config();
    if (!printer_is_imex(printer_cfg)) {
        return false;
    }
    // Resolved, not the raw plate value: a plate left on Primary still slices in the
    // process preset's mode.
    const std::string mode = effective_imex_mode(plate_settings);
    if (mode == kImexPrimaryMode) {
        return false;
    }
    // A routing conflict is only reported on the printer's real configuration.
    const auto* tpg_opt = printer_cfg.option<ConfigOptionInt>("imex_tools_per_gantry");
    if (tpg_opt == nullptr) {
        return false;
    }
    const ConfigOptionInts pem = effective_physical_extruder_map(bundle);
    const std::string active_tools_str = find_imex_mode(printer_cfg, mode).active_tools;
    // The plate's filament slots as authored (a mixed slot counts once), 0-based.
    std::vector<int> used_0b;
    used_0b.reserve(used_1b.size());
    for (const int filament : used_1b) {
        if (filament > 0) {
            used_0b.push_back(filament - 1);
        }
    }
    // validate()'s first rule: a mixed filament is unsupported in a parallel mode outright.
    if (const auto* is_mixed_opt = bundle.project_config.option<ConfigOptionBools>("filament_is_mixed")) {
        const auto& is_mixed = is_mixed_opt->values;
        if (std::any_of(used_0b.begin(), used_0b.end(), [&](int slot) { return slot >= 0 && slot < int(is_mixed.size()) && is_mixed[slot]; })) {
            return true;
        }
    }
    return !imex_multicolor_block_reason(mode, active_tools_str, tpg_opt->value, used_0b, pem).empty();
}

std::vector<std::string> collect_imex_warnings(const ModelSettings& plate_settings, const std::vector<int>& used_1b)
{
    using namespace Slic3r;
    std::vector<std::string> warnings;
    // Plater.cpp's collect_imex_warnings(): the plate's resolved mode, since a plate on
    // Primary still slices in the process preset's.
    const std::string mode = effective_imex_mode(plate_settings);
    if (mode == kImexPrimaryMode) {
        return warnings;
    }
    PresetBundle& bundle = *engine().bundle;

    // The roster, its declared primary and the primary's filament, as Print::validate() resolves them.
    const ConfigOptionInts pem = effective_physical_extruder_map(bundle);
    const ImexRouting routing = imex_resolve_routing(printer_config(), mode, used_1b, pem);

    // Every warning names a filament preset, so a tool without one is left out.
    const std::size_t max_tool = std::min<std::size_t>(bundle.filament_presets.size(), MAXIMUM_EXTRUDER_NUMBER);

    std::vector<int> active_tools;
    const int primary_tool = routing.primary_phys;
    for (const auto& [phys_idx, role] : routing.tools) {
        (void) role;
        if (max_tool == 0 || std::size_t(phys_idx) < max_tool) {
            active_tools.push_back(phys_idx);
        }
    }
    // Both checks compare the primary with a secondary.
    if (active_tools.size() < 2 || primary_tool < 0) {
        return warnings;
    }
    const DynamicPrintConfig full_cfg = bundle.full_config();
    // Bed temps are per-plate-type; resolve the active plate's bed type to get the right key.
    const BedType bed_type = bundle.project_config.opt_enum<BedType>("curr_bed_type");
    const std::string bed_temp_key = get_bed_temp_key(bed_type);
    const auto* bed_temps = bed_temp_key.empty() ? nullptr : full_cfg.option<ConfigOptionInts>(bed_temp_key);
    const std::vector<std::string>& filament_presets = bundle.filament_presets;

    // Physical tools to logical filament slots: the primary's from the routing, a
    // secondary's from the plate's imex_head_filament_map override.
    const std::map<int, int> plate_head_map = parse_imex_head_filament_map(plate_value(plate_settings, IMEX_HEAD_FILAMENT_MAP));
    const auto logical_for_secondary = [&](int physical_idx) -> int {
        const int logical = resolve_filament_for_head(plate_head_map, pem, physical_idx);
        return logical >= 0 ? logical : physical_idx;
    };

    const int primary_logical = routing.routes_to_primary() ? routing.primary_logical : first_filament_for_physical_head(pem, primary_tool);
    const int primary_bed_temp = (bed_temps != nullptr && primary_logical >= 0 && primary_logical < int(bed_temps->values.size()))
        ? bed_temps->values[primary_logical] : 0;
    std::string primary_display_type;
    if (primary_logical >= 0 && primary_logical < int(filament_presets.size())) {
        if (Preset* preset = bundle.filaments.find_preset(filament_presets[primary_logical])) {
            preset->get_filament_type(primary_display_type);
        }
    }
    if (primary_display_type.empty()) {
        primary_display_type = "unknown";
    }

    // wxString::Format() of the translated message; the message as written when a
    // translation does not take the arguments.
    const auto format = [](const char* msgid, const auto&... args) {
        try {
            return (boost::format(I18N::translate(msgid)) % ... % args).str();
        } catch (const std::exception&) {
            return (boost::format(msgid) % ... % args).str();
        }
    };

    for (const int tool_idx : active_tools) {
        if (tool_idx == primary_tool) {
            continue;
        }
        const int secondary_logical = logical_for_secondary(tool_idx);

        std::string secondary_display_type;
        if (secondary_logical < int(filament_presets.size())) {
            if (Preset* preset = bundle.filaments.find_preset(filament_presets[secondary_logical])) {
                preset->get_filament_type(secondary_display_type);
            }
        }
        if (secondary_display_type.empty()) {
            secondary_display_type = "unknown";
        }

        // Check 1: bed temperature — primary wins, secondary may not get what it needs
        if (bed_temps != nullptr && primary_bed_temp > 0 && secondary_logical < int(bed_temps->values.size())) {
            const int secondary_bed_temp = bed_temps->values[secondary_logical];
            if (secondary_bed_temp > 0 && std::abs(secondary_bed_temp - primary_bed_temp) > 5) {
                warnings.push_back(format(
                    "Bed temperature conflict: T%d (%s) sets the bed to %d℃ — "
                    "T%d (%s) requires %d℃. The primary tool controls the bed; "
                    "secondary tools print at whatever temperature it sets.",
                    primary_tool + 1, primary_display_type, primary_bed_temp,
                    tool_idx + 1, secondary_display_type, secondary_bed_temp));
            }
        }

        // Check 2: filament type mismatch
        if (primary_display_type != secondary_display_type && primary_display_type != "unknown" && secondary_display_type != "unknown") {
            warnings.push_back(format(
                "Filament type mismatch: T%d uses %s and T%d uses %s. "
                "These materials have incompatible requirements and are not designed to print together.",
                primary_tool + 1, primary_display_type, tool_idx + 1, secondary_display_type));
        }
    }
    return warnings;
}

void describe_imex_zones(const Slic3r::Pointfs& shape, PlateDescription& result)
{
    using namespace Slic3r;
    const DynamicPrintConfig& printer_cfg = printer_config();
    // render_imex_zones(): the theme the printer picks.
    result.imex_viz_theme = std::int32_t(imex_cfg_enum<ImexVizTheme>(printer_cfg, "imex_viz_theme"));
    if (!printer_is_imex(printer_cfg)) {
        return;
    }
    // generate_print_polygon(): the bed outline every zone is clipped to.
    ExPolygon bed_poly;
    for (const Vec2d& point : shape) {
        bed_poly.contour.append({scale_(point(0)), scale_(point(1))});
    }
    const BoundingBoxf extents = get_extents(shape);
    // calc_imex_zones() of a plate set to each mode it can take; Primary lays none.
    for (const std::string& mode : imex_plate_mode_choices(printer_cfg)) {
        if (mode == kImexPrimaryMode) {
            continue;
        }
        const ImexZoneLayout layout = compute_imex_zone_layout(printer_cfg, mode, std::string(), extents);
        // No primary zone means the layout is empty.
        if (!layout.primary_zone_box.has_value()) {
            continue;
        }
        for (const BoundingBoxf& box : layout.copy_zones) {
            push_zone_fill(mode, ImexZoneKind::copy, box, bed_poly, result);
        }
        for (const BoundingBoxf& box : layout.mirror_zones) {
            push_zone_fill(mode, ImexZoneKind::mirror, box, bed_poly, result);
        }
        // The carriage danger strips and the advisory bands just inside them, visual only.
        for (const BoundingBoxf3& box : layout.collision_zones) {
            push_zone_fill(mode, ImexZoneKind::collision, BoundingBoxf(Vec2d(box.min.head<2>()), Vec2d(box.max.head<2>())), bed_poly, result);
        }
        for (const BoundingBoxf& box : layout.margin_bands) {
            push_zone_fill(mode, ImexZoneKind::margin, box, bed_poly, result);
        }
    }
}

void describe_imex_modes(const Slic3r::PresetBundle& bundle, PresetState& state)
{
    using namespace Slic3r;
    const DynamicPrintConfig& printer_cfg = bundle.printers.get_edited_preset().config;
    if (const auto* mode_opt = bundle.prints.get_edited_preset().config.option<ConfigOptionString>(IMEX_PARALLEL_MODE)) {
        state.imex_process_mode = mode_opt->value;
    }
    // The plate's mode icon shows only while is_imex is on.
    if (!printer_is_imex(printer_cfg)) {
        return;
    }
    // Plater::select_plate_by_hover_id() of PLATE_IMEX_MODE_ID: the modes in the order the
    // icon cycles them, and the icon of each (resolve_active_mode_tools(), imex_mode_kind()):
    // a mode the table does not resolve to a primary shows Primary's.
    for (const std::string& mode : imex_plate_mode_choices(printer_cfg)) {
        ImexModeKind kind = ImexModeKind::Primary;
        if (mode != kImexPrimaryMode) {
            const ImexMode row = find_imex_mode(printer_cfg, mode);
            if (row.found() && imex_primary_tool_for_mode(row.active_tools) >= 0) {
                kind = imex_mode_kind(row.active_tools);
            }
        }
        state.imex_modes.push_back(mode);
        state.imex_mode_kinds.push_back(std::int32_t(kind));
    }
}

Slic3r::ImexArrangeInput imex_arrange_input(
    const Slic3r::DynamicPrintConfig& config,
    const std::vector<ModelSettings>& plate_settings,
    const std::vector<int>& plates,
    const bool adds_plates
)
{
    using namespace Slic3r;
    // ArrangeJob::prepare_imex_zones(): each arranged plate's zones, in plate-local
    // millimetres, in the order of the arranger's beds; a plate with no primary zone
    // lets its parts go anywhere on the bed.
    ImexArrangeInput input;
    const BoundingBoxf extents = get_extents(config.option<ConfigOptionPoints>("printable_area")->values);
    for (const int plate : plates) {
        const ModelSettings settings = plate >= 0 && std::size_t(plate) < plate_settings.size() ? plate_settings[std::size_t(plate)] : ModelSettings{};
        input.beds.push_back(imex_arrange_zones(imex_zone_layout(settings, extents)));
    }
    input.adds_plates = adds_plates;
    input.read_config(config);
    return input;
}

}  // namespace orcinus::orca::detail

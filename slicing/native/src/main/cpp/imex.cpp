// IDEX/IQEX (IMEX) parallel printing of the plates, ported from OrcaSlicer's
// GUI, where it lives beside the plate: a plate's mode and the zones it lays
// on the plate (PartPlate::get_imex_mode(), get_effective_imex_mode(),
// calc_imex_zones(), imex_placement_violation(),
// has_imex_multimaterial_conflict()), the plate's mode icon
// (PartPlate::render() with PLATE_IMEX_MODE_ID), Plater's
// imex_placement_error() and collect_imex_warnings(),
// ArrangeJob::prepare_imex_zones(), the ghosts of the secondary heads
// (PartPlate::calc_imex_ghosts()) and the preview's carriage markers
// (GCodeViewer::resolve_imex_marker_plan()). The layout itself is libslic3r's
// (compute_imex_zone_layout() of IMEXZones.hpp), as are the arranger
// (IMEXArrange.hpp) and the routing of the filaments (IMEXHelpers.hpp).

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <map>
#include <optional>
#include <set>
#include <string>
#include <utility>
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

namespace {

// GCodeViewer::ImexMarkerPlan: everything render_markers() needs to place the
// secondary carriage markers and the toolhead footprint boxes.
struct ImexMarkerPlan {
    // One entry per secondary carriage that owns a zone, in marker order. Each axis
    // either TRACKS the primary (pos + term) or MIRRORS it about the boundary the two
    // zones share (term - pos); which of the two, and the term itself, depend only on
    // the zone geometry, so both are resolved up front.
    struct Carriage {
        int phys_head = -1;  // physical head this carriage is, for its filament colour
        bool mirror_x = false;
        bool mirror_y = false;
        float x_term = 0.0f;
        float y_term = 0.0f;
        float box_offset_x = 0.0f;
        float box_offset_y = 0.0f;
    };
    std::vector<Carriage> carriages;  // empty => no secondary carriages to draw
    int pri_head = -1;                // the primary's physical head, same purpose
    float pri_box_offset_x = 0.0f;
    float pri_box_offset_y = 0.0f;
    float box_wx = 0.0f;  // imex_nozzle_clearance_x / _y
    float box_wy = 0.0f;
};

// GCodeViewer::resolve_imex_marker_plan(): where every secondary carriage marker sits,
// relative to the primary, for one (printer preset, active mode, plate bed) triple.
//
// `mode` is already resolved (the plate's mode beats the process preset). An empty
// `carriages` list means "no secondary markers for this configuration" — IMEX off in this
// mode, firmware-managed zones, or a mode whose roster has no zone-owning secondary.
ImexMarkerPlan resolve_imex_marker_plan(const Slic3r::DynamicPrintConfig& printer_cfg, const std::string& mode, const Slic3r::BoundingBoxf& bed_extents)
{
    using namespace Slic3r;
    ImexMarkerPlan plan;

    // Firmware-managed-zones centers the slice at bed origin, so prim_pos
    // and the preview toolpaths sit in a shifted frame relative to the
    // plate-local bed bounds the zone math uses. Computing secondaries here
    // would place them off-bed. The firmware physically fans the centered
    // toolpath out into the zones, so the centered preview with no
    // secondaries is the honest representation.
    if (imex_cfg_bool(printer_cfg, "imex_firmware_managed_zones"))
        return plan;
    if (mode.empty() || mode == kImexPrimaryMode)
        return plan;

    // Only the gantry grouping and the mirror axis are decided here; the zone grid itself comes
    // from compute_imex_zone_layout() below, which reads the same keys through the same accessor.
    const int tools_per_gantry = std::max(1, imex_cfg_int(printer_cfg, "imex_tools_per_gantry"));
    plan.box_wx = (float) imex_cfg_float(printer_cfg, "imex_nozzle_clearance_x");
    plan.box_wy = (float) imex_cfg_float(printer_cfg, "imex_nozzle_clearance_y");

    // Parse "idx:P/C/M" via shared helpers — matches PartPlate::calc_imex_zones.
    int pri_tool = -1;
    std::vector<int> sec_tool_ids;
    std::map<int, ImexRole> sec_tool_roles;  // tool_id -> Copy or Mirror
    std::set<int> sec_aggregated;            // representatives standing in for a whole gantry
    {
        // Same lookup rule as PartPlate's zones and ghosts, and as the slicer:
        // an unresolved mode, and a mode the tools array is too short to cover,
        // both come back empty and leave the marker roster empty.
        const std::string entry = find_imex_mode(printer_cfg, mode).active_tools;
        pri_tool = imex_primary_tool_for_mode(entry);
        // Aggregate per gantry via the same source of truth as PartPlate's
        // zone/ghost aggregation: in Span modes only one tool prints per
        // zone at a time, so a non-primary gantry collapses to one
        // representative marker. Non-Span gantries keep per-tool markers.
        const ImexGantryGrouping grouping = group_imex_active_tools_by_gantry(entry, tools_per_gantry);
        auto add_tool = [&](int phys_idx, ImexRole role, bool aggregated) {
            if (phys_idx < 0 || phys_idx == pri_tool)
                return;
            // Only Copy and Mirror print in a zone of their own, so only they
            // get a marker.
            switch (role) {
            case ImexRole::Copy:
            case ImexRole::Mirror:
                break;
            case ImexRole::Primary:  // not a secondary carriage
            case ImexRole::Span:     // rides in the primary's zone
                return;
            }
            sec_tool_roles[phys_idx] = role;
            sec_tool_ids.push_back(phys_idx);
            if (aggregated)
                sec_aggregated.insert(phys_idx);
        };
        // Out-of-grid tool indices are left in the roster exactly as they are, and such a
        // tool falls back to the first zone below (see the upstream note on why the
        // layout's own primary_head cannot stand in for pri_tool here).
        for (const auto& grp : grouping.groups) {
            // Markers: an aggregated non-primary gantry shows only its rep.
            if (grp.aggregate && grp.gantry_index != grouping.primary_gantry)
                add_tool(grp.representative_phys, grp.representative_role, true);
            else
                for (const auto& [phys_idx, role] : grp.tools)
                    add_tool(phys_idx, role, false);
        }
    }
    const int sec_count = (int) sec_tool_ids.size();
    if (sec_count == 0)
        return plan;

    // The zone grid is not re-derived here: this is the same call
    // PartPlate::calc_imex_zones() makes, with the same printer config and the
    // same bed extents, so the preview and the plate cannot place a tool
    // differently for the same mode. `mode` is already resolved, so it goes
    // in as the plate mode with no process fallback.
    const ImexZoneLayout zone_layout = compute_imex_zone_layout(printer_cfg, mode, std::string(), bed_extents);

    // Centre of zone (0,0), the fallback for any head the layout gave no zone —
    // a mode string naming a tool outside this printer's grid. Zone indices are
    // dense, so the lowest centre on each axis IS zone 0's. An empty layout
    // means one undivided zone, whose centre is the bed's.
    Vec2d zone0_center = bed_extents.center();
    if (!zone_layout.head_zone_centers.empty()) {
        zone0_center = zone_layout.head_zone_centers.begin()->second;
        for (const auto& head_center : zone_layout.head_zone_centers) {
            zone0_center.x() = std::min(zone0_center.x(), head_center.second.x());
            zone0_center.y() = std::min(zone0_center.y(), head_center.second.y());
        }
    }
    auto zone_center_of = [&](int tid) -> Vec2d {
        auto it = zone_layout.head_zone_centers.find(tid);
        return (it == zone_layout.head_zone_centers.end()) ? zone0_center : it->second;
    };
    const Vec2d pri_center = zone_center_of(pri_tool);

    // An aggregated gantry's zone is a full-X row strip with no column of its
    // own, so its marker tracks primary's X.
    auto sec_center_of = [&](int tid) -> Vec2d {
        Vec2d c = zone_center_of(tid);
        if (sec_aggregated.count(tid))
            c.x() = pri_center.x();
        return c;
    };

    // Primary carriage box: seeded from whether primary holds the leftmost zone
    // column, then turned by any secondary sitting to one side of it.
    plan.pri_box_offset_x = (pri_center.x() <= zone0_center.x()) ? 0.0f : -plan.box_wx;
    plan.pri_box_offset_y = -plan.box_wy;
    for (int i = 0; i < sec_count; ++i) {
        const Vec2d sc = sec_center_of(sec_tool_ids[i]);
        if (sc.x() > pri_center.x()) {
            plan.pri_box_offset_x = 0.0f;
        } else if (sc.x() < pri_center.x()) {
            plan.pri_box_offset_x = -plan.box_wx;
        }
        if (sc.y() > pri_center.y()) {
            plan.pri_box_offset_y = 0.0f;
        } else if (sc.y() < pri_center.y()) {
            plan.pri_box_offset_y = -plan.box_wy;
        }
    }

    plan.pri_head = pri_tool;
    plan.carriages.reserve(sec_count);
    for (int i = 0; i < sec_count; ++i) {
        const int sec_tool = sec_tool_ids[i];
        const Vec2d sec_center = sec_center_of(sec_tool);
        const ImexRole sec_role = sec_tool_roles[sec_tool];

        // A carriage stays inside its own zone; a Mirror reflects its
        // zone-relative offset about that zone's centerline, on the axis of the
        // boundary it shares with primary — the same rule the ghosts use:
        //   Copy                  → tracks primary on both axes.
        //   Mirror, same gantry   → reflect X (zones sit side by side).
        //   Mirror, other gantry  → reflect Y (zones sit front-to-back); X
        //                           tracks primary.
        const bool is_mirror = (sec_role == ImexRole::Mirror);
        const bool cross_gantry = imex_mirror_axis_for(pri_tool, sec_tool, tools_per_gantry) == ImexMirrorAxis::Y;

        // Tracking an axis translates by the gap between the two zone centres.
        // Mirroring it reflects primary about the midpoint of those centres.
        // Both are a single term applied to the live primary position each frame:
        // `term - pos` when mirrored, `pos + term` when tracked.
        ImexMarkerPlan::Carriage carriage;
        carriage.phys_head = sec_tool;
        carriage.mirror_x = is_mirror && !cross_gantry;
        carriage.mirror_y = is_mirror && cross_gantry;
        carriage.x_term = carriage.mirror_x ? (float) (sec_center.x() + pri_center.x()) : (float) (sec_center.x() - pri_center.x());
        carriage.y_term = carriage.mirror_y ? (float) (sec_center.y() + pri_center.y()) : (float) (sec_center.y() - pri_center.y());

        // The box shows the side a toolhead could COLLIDE from: only in a same-gantry
        // (X-axis) mirror do the tools converge, so that is the one case where the
        // secondary's box flips to face the primary.
        if (is_mirror && !cross_gantry) {
            if (sec_center.x() > pri_center.x()) {
                carriage.box_offset_x = -plan.box_wx;
            } else if (sec_center.x() < pri_center.x()) {
                carriage.box_offset_x = 0.0f;
            } else {
                carriage.box_offset_x = plan.pri_box_offset_x;
            }
        } else {
            carriage.box_offset_x = plan.pri_box_offset_x;
        }
        // Y follows the same collision rule: face the gantry you could hit.
        if (sec_center.y() > pri_center.y()) {
            carriage.box_offset_y = -plan.box_wy;
        } else if (sec_center.y() < pri_center.y()) {
            carriage.box_offset_y = 0.0f;
        } else {
            carriage.box_offset_y = plan.pri_box_offset_y;
        }

        plan.carriages.push_back(carriage);
    }

    return plan;
}

// PartPlate's IMEX_GHOST_MAX_HEADS: the heads a ghost's composite id can carry.
constexpr int IMEX_GHOST_MAX_HEADS = 256;

// PartPlate::calc_imex_ghosts() of a plate whose effective mode is `mode`, on a plate of
// bed_extents: imex_head_transform() of every secondary head that gets a ghost, in the
// order the ghosts are baked for each copy. The ghost of a copy is the transform times
// the copy's matrix (update_imex_ghost_transforms()). Empty when the plate shows none.
std::vector<std::pair<int, Slic3r::Transform3d>> imex_ghost_head_transforms(
    const Slic3r::DynamicPrintConfig& printer_cfg,
    const std::string& mode,
    const Slic3r::BoundingBoxf& bed_ext
)
{
    using namespace Slic3r;
    std::vector<std::pair<int, Transform3d>> result;

    // PartPlate::resolve_active_mode_tools()
    if (!printer_is_imex(printer_cfg) || mode == kImexPrimaryMode)
        return result;
    const ImexMode found = find_imex_mode(printer_cfg, mode);
    if (!found.found())
        return result;
    const int primary_phys = imex_primary_tool_for_mode(found.active_tools);
    if (primary_phys < 0)
        return result;
    const std::string& active_tools_str = found.active_tools;

    // IMEX firmware-managed zones: the slicer emits a centered single-half slice and the
    // firmware fans copies/mirrors out from there — placement is not slicer-authoritative,
    // so no ghost is generated.
    if (imex_cfg_bool(printer_cfg, "imex_firmware_managed_zones"))
        return result;

    // ensure_imex_zones(): the zone centres of the plate in this mode (calc_imex_zones()).
    const ImexZoneLayout layout = compute_imex_zone_layout(printer_cfg, mode, std::string(), bed_ext);

    const auto heads = parse_imex_active_tools(active_tools_str);

    // When primary's gantry has a Span tool, paired-gantry aggregation means each
    // non-primary gantry is represented by a single ghost — its column-paired rep —
    // so non-rep tools on aggregated gantries are skipped.
    const int tpg = std::max(1, imex_cfg_int(printer_cfg, "imex_tools_per_gantry"));
    const ImexGantryGrouping grouping = group_imex_active_tools_by_gantry(active_tools_str, tpg);
    auto is_aggregated = [&](int phys) -> bool {
        const int g = phys / tpg;
        for (const auto& grp : grouping.groups)
            if (grp.gantry_index == g)
                return grp.aggregate;
        return false;
    };
    auto skip_for_aggregation = [&](int phys) -> bool {
        const int g = phys / tpg;
        for (const auto& grp : grouping.groups) {
            if (grp.gantry_index != g)
                continue;
            return grp.aggregate && phys != grp.representative_phys;
        }
        return false;
    };

    auto mirror_axis_for = [&](int phys) { return imex_mirror_axis_for(primary_phys, phys, tpg); };

    // Zone centers are the source of truth for ghost placement: they come from the
    // same grid math that paints the colored secondary zones, so a ghost always lands
    // in its own tool's zone. (A head the layout gave no zone falls back to the origin,
    // here the origin of this plate rather than of the plate list.)
    auto center_for = [&](int phys) -> Vec2d {
        auto it = layout.head_zone_centers.find(phys);
        return (it == layout.head_zone_centers.end()) ? Vec2d::Zero() : it->second;
    };
    const Vec2d primary_off = center_for(primary_phys);

    // An aggregated gantry's zone is a full-X row strip, so it has no column of its own to
    // align to. Putting BOTH the primary and target X frames on the bed centerline makes
    // gantry_offset.x zero: a cross-gantry tool tracks primary's X and only translates along Y.
    const double bed_x_center = 0.5 * (bed_ext.min(0) + bed_ext.max(0));
    auto resolve_centers = [&](int phys) -> std::pair<Vec2d, Vec2d> {
        const Vec2d target_off = center_for(phys);
        if (!is_aggregated(phys)) {
            // Per-tool: target stays at its column-aligned zone center.
            return {primary_off, target_off - primary_off};
        }
        const Vec2d aggregated_primary{bed_x_center, primary_off.y()};
        const Vec2d aggregated_target{bed_x_center, target_off.y()};
        return {aggregated_primary, aggregated_target - aggregated_primary};
    };

    for (const auto& [phys, role] : heads) {
        if (phys == primary_phys)
            continue;
        if (phys >= IMEX_GHOST_MAX_HEADS)
            continue;
        if (role == ImexRole::Span)
            continue;  // within-gantry partner; primary's zone covers it
        if (skip_for_aggregation(phys))
            continue;  // non-rep on an aggregated gantry

        const auto [pri_center, gantry] = resolve_centers(phys);
        // A mirror on the primary's own gantry reflects across the vertical boundary
        // between their zones; a mirror on another gantry across the horizontal one.
        result.emplace_back(phys, imex_head_transform(primary_phys, phys, role, gantry, pri_center, mirror_axis_for(phys)));
    }
    return result;
}

}  // namespace

void describe_imex_carriages(const Slic3r::Pointfs& shape, PlateDescription& result)
{
    using namespace Slic3r;
    const DynamicPrintConfig& printer_cfg = printer_config();
    if (!printer_is_imex(printer_cfg)) {
        return;
    }
    // GCodeViewer::render_markers() and PartPlate::calc_imex_ghosts() read the current
    // plate's shape; a plate at the origin stands for every plate here.
    const BoundingBoxf extents = get_extents(shape);
    for (const std::string& mode : imex_plate_mode_choices(printer_cfg)) {
        if (mode == kImexPrimaryMode) {
            continue;
        }
        const ImexMarkerPlan plan = resolve_imex_marker_plan(printer_cfg, mode, extents);
        if (!plan.carriages.empty()) {
            result.imex_marker_modes.push_back(mode);
            result.imex_marker_primary_heads.push_back(plan.pri_head);
            result.imex_marker_boxes.insert(result.imex_marker_boxes.end(), {plan.pri_box_offset_x, plan.pri_box_offset_y, plan.box_wx, plan.box_wy});
            result.imex_marker_counts.push_back(std::int32_t(plan.carriages.size()));
            for (const ImexMarkerPlan::Carriage& carriage : plan.carriages) {
                result.imex_marker_heads.push_back(carriage.phys_head);
                result.imex_marker_carriages.insert(
                    result.imex_marker_carriages.end(),
                    {carriage.mirror_x ? 1.0f : 0.0f, carriage.mirror_y ? 1.0f : 0.0f, carriage.x_term, carriage.y_term, carriage.box_offset_x,
                     carriage.box_offset_y}
                );
            }
        }
        for (const auto& [head, transform] : imex_ghost_head_transforms(printer_cfg, mode, extents)) {
            result.imex_ghost_modes.push_back(mode);
            result.imex_ghost_heads.push_back(head);
            const auto& matrix = transform.matrix();
            for (int column = 0; column < 4; ++column) {
                for (int row = 0; row < 4; ++row) {
                    result.imex_ghost_transforms.push_back(matrix(row, column));
                }
            }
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
    // effective_physical_extruder_map(PresetBundle), which PartPlate::get_imex_head_filament_color(),
    // Plater::format_imex_ghost_tooltip() and on_imex_ghost_click() resolve the heads with.
    const ConfigOptionInts pem = effective_physical_extruder_map(bundle);
    state.imex_physical_extruder_map.assign(pem.values.begin(), pem.values.end());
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

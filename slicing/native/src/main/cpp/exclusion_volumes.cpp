// Toolhead collision volumes (bed_exclude_volumes, bed_exclude_volume_mode,
// extruder_bed_exclude_volumes), ported from OrcaSlicer's GUI, where they live
// beside the plate: the nozzles a placed object prints with
// (PartPlate::get_effective_exclusion_filament_maps(),
// get_object_filament_extruders()), the obstacles of the arrangement
// (set_arrange_polygon_bed_exclusion_extruders() of ArrangeJob.cpp,
// PartPlateList::preprocess_exclude_areas()), the preview of the volumes on the
// plate (PartPlate::update_exclusion_volume_preview_models()), the parts of the
// copies inside them, and the copies they turn Colliding
// (GLVolumeCollection::check_outside_state()). The regions themselves are
// libslic3r's (get_bed_excluded_regions_by_extruder() of PrintConfig.hpp), as
// is the intersection of a copy with them (ModelInstance::intersects_bed_exclude_region()).

#include <algorithm>
#include <array>
#include <cstddef>
#include <cstdint>
#include <map>
#include <set>
#include <string>
#include <utility>
#include <vector>

#include "libslic3r/Arrange.hpp"
#include "libslic3r/BoundingBox.hpp"
#include "libslic3r/ClipperUtils.hpp"
#include "libslic3r/Color.hpp"
#include "libslic3r/ExPolygon.hpp"
#include "libslic3r/ExclusionVolumeGeometry.hpp"
#include "libslic3r/FilamentMixer.hpp"
#include "libslic3r/Model.hpp"
#include "libslic3r/Polygon.hpp"
#include "libslic3r/PresetBundle.hpp"
#include "libslic3r/PrintConfig.hpp"
#include "libslic3r/Tesselate.hpp"
#include "libslic3r/TriangleMesh.hpp"
#include "libslic3r/libslic3r.h"

#include "engine_context.hpp"
#include "orca_engine_adapter.hpp"

namespace orcinus::orca::detail {
namespace {

using Slic3r::BedExcludeRegion;
using Slic3r::BedExcludeVolumeMode;

// PartPlate::get_real_filament_map_mode() of a plate whose config is the
// presets' with its own settings over them: the plate's own mode, or the
// project's while it has none (fmmDefault).
Slic3r::FilamentMapMode real_filament_map_mode(const Slic3r::DynamicPrintConfig& plate_config)
{
    using ModeOption = Slic3r::ConfigOptionEnum<Slic3r::FilamentMapMode>;
    if (const auto* mode = plate_config.option<ModeOption>("filament_map_mode"); mode != nullptr && mode->value != Slic3r::fmmDefault) {
        return mode->value;
    }
    const auto* project = engine().bundle->project_config.option<ModeOption>("filament_map_mode");
    return project != nullptr ? project->value : Slic3r::fmmAutoForFlush;
}

// PartPlate::get_effective_exclusion_filament_maps(): the nozzle, from 1, the
// exclusion regions of every one of filament_count filaments are resolved to,
// 0 while automatic Bambu Lab mapping has not given the plate a map of its
// own. plate_maps: the plate has filament maps of its own (get_filament_maps()).
std::vector<int> effective_exclusion_filament_maps(
    const Slic3r::DynamicPrintConfig& plate_config, const bool plate_maps, const std::size_t filament_count, const std::size_t extruder_count)
{
    std::vector<int> result(filament_count, 0);
    if (extruder_count == 0) {
        return result;
    }

    // get_real_filament_maps(): the plate's own map, which its settings put over the project's.
    const auto* maps = plate_config.option<Slic3r::ConfigOptionInts>("filament_map");
    const std::vector<int> configured_map = maps != nullptr ? maps->values : std::vector<int>{};
    const Slic3r::FilamentMapMode map_mode = real_filament_map_mode(plate_config);
    const bool is_bambu = engine().bundle->is_bbl_vendor();
    const bool automatic = Slic3r::is_auto_filament_map_mode(map_mode);
    const bool automatic_map_resolved = !automatic || plate_maps;
    for (std::size_t filament_id = 0; filament_id < filament_count; ++filament_id) {
        const int extruder_id = Slic3r::bed_exclusion_extruder_for_filament(
            filament_id, configured_map, map_mode, is_bambu, automatic_map_resolved, extruder_count);
        if (extruder_id >= 0) {
            result[filament_id] = extruder_id + 1;
        }
    }
    return result;
}

// PartPlate::get_object_filament_extruders(): the nozzle (from 0) of every
// filament (from 1) the object prints with on the plate, its parts' and
// painted ones, its features' and its support's, each its own or the process
// preset's.
std::map<int, std::size_t> object_filament_extruders(
    const Slic3r::ModelObject& object, const Slic3r::DynamicPrintConfig& plate_config, const bool plate_maps, const std::size_t extruder_count)
{
    using namespace Slic3r;
    std::set<int> filament_ids;
    const DynamicPrintConfig& process_config = engine().bundle->prints.get_edited_preset().config;
    const auto effective_option = [&object, &process_config](const char* key) -> const ConfigOption* {
        if (const ConfigOption* option = object.config.option(key); option != nullptr)
            return option;
        return process_config.option(key);
    };
    const auto effective_int = [&effective_option](const char* key) {
        const ConfigOption* option = effective_option(key);
        return option != nullptr ? option->getInt() : 0;
    };
    const auto effective_float = [&effective_option](const char* key) {
        const ConfigOption* option = effective_option(key);
        return option != nullptr ? option->getFloat() : 0.0;
    };
    const auto effective_bool = [&effective_option](const char* key) {
        const ConfigOption* option = effective_option(key);
        return option != nullptr && option->getBool();
    };

    const bool has_brim = effective_int("brim_type") != int(BrimType::btNoBrim) && effective_float("brim_width") > 0.0;
    const int wall_loops = effective_int("wall_loops");
    const double sparse_infill_density = effective_float("sparse_infill_density");
    const int top_shell_layers = effective_int("top_shell_layers");
    const int bottom_shell_layers = effective_int("bottom_shell_layers");
    const std::array<std::pair<const char*, bool>, 6> feature_filament_keys = {
        std::pair{"outer_wall_filament_id", wall_loops > 0 || has_brim},
        std::pair{"inner_wall_filament_id", wall_loops > 1},
        std::pair{"sparse_infill_filament_id", sparse_infill_density > 0.0},
        std::pair{"internal_solid_filament_id", sparse_infill_density > 0.0 || top_shell_layers > 0 || bottom_shell_layers > 0},
        std::pair{"top_surface_filament_id", top_shell_layers > 0},
        std::pair{"bottom_surface_filament_id", bottom_shell_layers > 0},
    };
    auto collect_config_filaments = [&filament_ids, &feature_filament_keys](const DynamicConfig& config) {
        for (const auto& [key, active] : feature_filament_keys) {
            if (active) {
                if (const ConfigOption* option = config.option(key); option != nullptr && option->getInt() > 0)
                    filament_ids.emplace(option->getInt());
            }
        }
        if (const ConfigOption* option = config.option("extruder"); option != nullptr && option->getInt() > 0)
            filament_ids.emplace(option->getInt());
    };

    for (const ModelVolume* volume : object.volumes) {
        const std::vector<int> volume_filaments = volume->get_extruders();
        filament_ids.insert(volume_filaments.begin(), volume_filaments.end());
        collect_config_filaments(volume->config.get());
    }
    collect_config_filaments(object.config.get());
    for (const auto& layer_range : object.layer_config_ranges)
        collect_config_filaments(layer_range.second.get());

    // Process-level feature assignments also apply when the object has no
    // override. This mirrors the relevant parts of PrintObject::printing_extruders()
    // closely enough for an unsliced placement preview.
    for (const auto& [key, active] : feature_filament_keys) {
        if (active && !object.config.has(key) && process_config.has(key) && process_config.opt_int(key) > 0)
            filament_ids.emplace(process_config.opt_int(key));
    }

    const bool has_support = effective_bool("enable_support") || effective_int("raft_layers") > 0;
    if (has_support) {
        const int support_filament = effective_int("support_filament");
        const int interface_filament = effective_int("support_interface_filament");
        if (support_filament > 0)
            filament_ids.emplace(support_filament);
        if (interface_filament > 0)
            filament_ids.emplace(interface_filament);
    }

    // A mixed filament prints with its component filaments.
    std::vector<int> physical_filament_ids = expand_mixed_filament_ids(std::vector<int>(filament_ids.begin(), filament_ids.end()), plate_config);
    // Match Orca's normal fallback for an unassigned object.
    if (physical_filament_ids.empty())
        physical_filament_ids.emplace_back(1);

    const std::size_t required_filament_count = std::size_t(physical_filament_ids.back());
    const std::vector<int> filament_map = effective_exclusion_filament_maps(plate_config, plate_maps, required_filament_count, extruder_count);
    std::map<int, std::size_t> result;
    for (const int filament_id : physical_filament_ids) {
        if (filament_id <= 0)
            continue;

        const int mapped_extruder = std::size_t(filament_id) <= filament_map.size() && filament_map[filament_id - 1] > 0 ? filament_map[filament_id - 1] - 1 : -1;
        if (mapped_extruder >= 0 && std::size_t(mapped_extruder) < extruder_count)
            result.emplace(filament_id, std::size_t(mapped_extruder));
    }
    return result;
}

// expolygon_from_polygon() of PartPlate.cpp
Slic3r::ExPolygon expolygon_from_polygon(const Slic3r::Polygon& polygon)
{
    Slic3r::ExPolygon expolygon;
    expolygon.contour = polygon;
    expolygon.contour.make_counter_clockwise();
    return expolygon;
}

// append_expolygon_triangles() of PartPlate.cpp: the corners of expolygon's
// triangles, x and y, into out, none for a degenerate one; how many corners.
std::int32_t append_triangles(std::vector<float>& out, const Slic3r::ExPolygon& expolygon)
{
    const std::vector<Slic3r::Vec2f> triangles = Slic3r::triangulate_expolygon_2f(expolygon, Slic3r::NORMALS_UP);
    if (triangles.empty() || triangles.size() % 3 != 0)
        return 0;

    Slic3r::Vec2f min = triangles.front();
    Slic3r::Vec2f max = min;
    for (const Slic3r::Vec2f& v : triangles) {
        min = min.cwiseMin(v).eval();
        max = max.cwiseMax(v).eval();
    }
    const Slic3r::Vec2f size = max - min;
    if (size.x() <= 0.0f || size.y() <= 0.0f)
        return 0;

    for (const Slic3r::Vec2f& v : triangles) {
        out.push_back(v.x());
        out.push_back(v.y());
    }
    return std::int32_t(triangles.size());
}

// The border of footprint width wide inside it, as update_exclusion_volume_preview_models()
// cuts it: the footprint less its inward offset, or all of it when nothing is left inside.
Slic3r::ExPolygons inner_border(const Slic3r::Polygon& footprint, const coord_t width)
{
    const Slic3r::Polygons inner = Slic3r::offset(Slic3r::Polygons{footprint}, float(-width), Slic3r::jtMiter, 2.0);
    return inner.empty() ? Slic3r::ExPolygons{expolygon_from_polygon(footprint)} : Slic3r::diff_ex(Slic3r::Polygons{footprint}, inner);
}

// The collision volumes the preview draws, and the legacy areas with them
// (preview_regions of update_exclusion_volume_preview_models()): every
// extruder's, but in the Shared mode the first's alone, whose regions are the
// same for every nozzle; the legacy area once, as the first extruder's.
struct PreviewRegion {
    BedExcludeRegion region;
    std::size_t extruder_id{0};
};

std::vector<PreviewRegion> preview_regions_of(const std::vector<std::vector<BedExcludeRegion>>& regions_by_extruder, const BedExcludeVolumeMode mode)
{
    std::vector<PreviewRegion> result;
    for (std::size_t extruder_id = 0; extruder_id < regions_by_extruder.size(); ++extruder_id) {
        // Shared regions are identical for every nozzle. Keeping one copy
        // avoids duplicate floor, prism and intersection geometry.
        if (mode == BedExcludeVolumeMode::Shared && extruder_id > 0)
            break;
        for (const BedExcludeRegion& region_src : regions_by_extruder[extruder_id]) {
            // The legacy area is shared and bed-fixed, even when nozzle-specific
            // collision volumes are active. Keep only one preview copy.
            if (!region_src.is_collision_volume() && extruder_id > 0)
                continue;
            PreviewRegion preview{region_src, extruder_id};
            preview.region.polygon.make_counter_clockwise();
            result.push_back(std::move(preview));
        }
    }
    return result;
}

// update_exclusion_volume_preview_models()'s preview_colors, decoded as
// m_extruder_exclusion_volume_borders are coloured: the colour of the first
// filament plate_config's map gives every extruder, else its extruder_colour,
// with the alpha of the borders, or the fallback colour of the extruder.
std::vector<float> extruder_colors_of(const Slic3r::DynamicPrintConfig& plate_config, const bool plate_maps, const std::size_t extruder_count)
{
    using Slic3r::ColorRGBA;
    static const std::array<ColorRGBA, 6> fallback_colors = {
        ColorRGBA{.18f, .52f, .95f, .92f}, ColorRGBA{.95f, .35f, .22f, .92f},
        ColorRGBA{.25f, .72f, .38f, .92f}, ColorRGBA{.72f, .34f, .88f, .92f},
        ColorRGBA{.95f, .68f, .16f, .92f}, ColorRGBA{.18f, .76f, .78f, .92f},
    };
    // Plater::get_extruder_colors_from_plater_config(): the project's filament colours.
    const auto* colours = plate_config.option<Slic3r::ConfigOptionStrings>("filament_colour");
    const std::vector<std::string> filament_colors = colours != nullptr ? colours->values : std::vector<std::string>{};
    std::vector<std::string> preview_colors(extruder_count);
    // Use the same effective filament-to-nozzle policy as collision checks so
    // the coloured border never implies a mapping the validator does not use.
    const std::vector<int> filament_map = effective_exclusion_filament_maps(plate_config, plate_maps, filament_colors.size(), extruder_count);
    for (std::size_t filament_id = 0; filament_id < filament_colors.size(); ++filament_id) {
        const int mapped_extruder = filament_id < filament_map.size() ? filament_map[filament_id] - 1 : int(filament_id);
        if (mapped_extruder >= 0 && std::size_t(mapped_extruder) < preview_colors.size() && preview_colors[mapped_extruder].empty())
            preview_colors[mapped_extruder] = filament_colors[filament_id];
    }
    if (const auto* extruder_colors = plate_config.opt<Slic3r::ConfigOptionStrings>("extruder_colour"); extruder_colors != nullptr) {
        for (std::size_t extruder_id = 0; extruder_id < preview_colors.size() && extruder_id < extruder_colors->size(); ++extruder_id)
            if (preview_colors[extruder_id].empty())
                preview_colors[extruder_id] = extruder_colors->values[extruder_id];
    }

    std::vector<float> result;
    for (std::size_t extruder_id = 0; extruder_id < extruder_count; ++extruder_id) {
        ColorRGBA color = fallback_colors[extruder_id % fallback_colors.size()];
        ColorRGBA decoded;
        if (Slic3r::decode_color(preview_colors[extruder_id], decoded)) {
            color = decoded;
            color.a(0.92f);
        }
        result.insert(result.end(), {color.r(), color.g(), color.b(), color.a()});
    }
    return result;
}

}  // namespace

bool has_plate_filament_maps(const ModelSettings& plate_settings)
{
    return std::find(plate_settings.keys.begin(), plate_settings.keys.end(), std::string("filament_map")) != plate_settings.keys.end();
}

void set_arrange_polygon_bed_exclusion_extruders(
    Slic3r::arrangement::ArrangePolygon& polygon, const Slic3r::ModelObject& object, const Slic3r::DynamicPrintConfig& plate_config, const bool plate_maps)
{
    polygon.bed_exclusion_extruder_ids.clear();
    if (Slic3r::active_bed_exclude_volume_mode(plate_config) == BedExcludeVolumeMode::Shared)
        return;

    const auto* nozzle_diameters = plate_config.opt<Slic3r::ConfigOptionFloats>("nozzle_diameter");
    const std::size_t extruder_count = nozzle_diameters != nullptr ? nozzle_diameters->size() : 0;
    if (extruder_count == 0)
        return;

    // Automatic Bambu mapping may be recalculated after arrangement or differ
    // between destination plates. Leave it unresolved so every nozzle volume
    // is checked rather than embedding a temporary assignment in the item.
    if (engine().bundle->is_bbl_vendor() && Slic3r::is_auto_filament_map_mode(real_filament_map_mode(plate_config)))
        return;

    std::set<int> extruder_ids;
    for (const auto& mapping : object_filament_extruders(object, plate_config, plate_maps, extruder_count))
        extruder_ids.emplace(int(mapping.second));
    polygon.bed_exclusion_extruder_ids.assign(extruder_ids.begin(), extruder_ids.end());
}

bool add_bed_exclusion_volumes(
    std::vector<Slic3r::arrangement::ArrangePolygon>& unselected, const Slic3r::DynamicPrintConfig& config, const int num_plates, const float inflation)
{
    using namespace Slic3r;
    bool added = false;
    const BedExcludeVolumeMode mode = active_bed_exclude_volume_mode(config);
    const bool use_resolved_regions = has_bed_exclude_volumes(config);

    if (use_resolved_regions) {
        const std::vector<std::vector<BedExcludeRegion>> regions_by_extruder = get_bed_excluded_regions_by_extruder(config);
        const std::size_t extruder_count = mode == BedExcludeVolumeMode::Shared ? std::min<std::size_t>(1, regions_by_extruder.size())
                                                                                : regions_by_extruder.size();

        for (std::size_t extruder_id = 0; extruder_id < extruder_count; ++extruder_id) {
            for (std::size_t region_id = 0; region_id < regions_by_extruder[extruder_id].size(); ++region_id) {
                const BedExcludeRegion& region = regions_by_extruder[extruder_id][region_id];
                if (!region.is_collision_volume() || region.polygon.points.size() < 3 ||
                    (region.has_z_range && region.z_max <= region.z_min + EPSILON))
                    continue;

                for (int plate_idx = 0; plate_idx < num_plates; ++plate_idx) {
                    arrangement::ArrangePolygon blocker;
                    blocker.poly.contour = bed_exclusion_arrange_polygon(region.polygon);
                    blocker.translation = Vec2crd::Zero();
                    blocker.rotation = 0.0;
                    blocker.is_virt_object = true;
                    blocker.is_bed_exclusion = true;
                    blocker.bed_exclusion_extruder_id = mode == BedExcludeVolumeMode::Shared ? -1 : int(extruder_id);
                    blocker.bed_idx = plate_idx;
                    blocker.height = std::max(0.0, region.z_max - region.z_min);
                    blocker.z_min = region.z_min;
                    blocker.z_max = region.z_max;
                    blocker.has_z_range = region.has_z_range;
                    blocker.name = "BedExclusionVolume" + std::to_string(extruder_id) + "_" + std::to_string(region_id);
                    blocker.inflation = inflation;
                    unselected.emplace_back(std::move(blocker));
                }
                added = true;
            }
        }
    }
    return added;
}

void describe_exclusion_volumes(const Slic3r::DynamicPrintConfig& config, PlateDescription& result)
{
    using namespace Slic3r;
    const std::vector<std::vector<BedExcludeRegion>> regions_by_extruder = get_bed_excluded_regions_by_extruder(config);
    const BedExcludeVolumeMode mode = active_bed_exclude_volume_mode(config);
    // A coloured border communicates which physical nozzle owns a footprint.
    // With only one nozzle the exclusion applies to every filament, so using
    // the first filament colour would incorrectly imply material ownership.
    const bool show_nozzle_ownership = regions_by_extruder.size() > 1 && mode != BedExcludeVolumeMode::Shared;
    const coord_t ribbon_width = scale_(1.6);
    const coord_t tool_border_width = scale_(0.55);

    for (const PreviewRegion& preview : preview_regions_of(regions_by_extruder, mode)) {
        // Legacy polygons continue to use Orca's existing grey bed preview;
        // the additional floor/ribbon/prism belongs only to collision volumes.
        const BedExcludeRegion& region = preview.region;
        if (!region.is_collision_volume())
            continue;
        result.exclusion_volume_extruders.push_back(std::int32_t(preview.extruder_id));
        // The prisms of the active volumes rise from there (render_exclusion_volume_previews()).
        result.exclusion_volume_ranges.push_back(region.has_z_range ? region.z_min : 0.0);
        result.exclusion_volume_ranges.push_back(region.z_max);

        const std::size_t outline_count = region.polygon.points.size();
        for (const Point& point : region.polygon.points) {
            result.exclusion_volume_points.push_back(unscale<float>(point.x()));
            result.exclusion_volume_points.push_back(unscale<float>(point.y()));
        }
        result.exclusion_volume_counts.push_back(std::int32_t(outline_count));
        // init_exclusion_volume_prism_model()'s cap, which init_model_from_polygons() fills the floor with too.
        result.exclusion_volume_counts.push_back(append_triangles(result.exclusion_volume_points, expolygon_from_polygon(region.polygon)));
        // A volume from the bed lies on it as its floor; one above it shows its outline as a ribbon.
        std::int32_t ribbon = 0;
        if (region.has_z_range && region.z_min > EPSILON) {
            for (const ExPolygon& border : inner_border(region.polygon, ribbon_width))
                ribbon += append_triangles(result.exclusion_volume_points, border);
        }
        result.exclusion_volume_counts.push_back(ribbon);
        std::int32_t owner = 0;
        if (show_nozzle_ownership) {
            for (const ExPolygon& border : inner_border(region.polygon, tool_border_width))
                owner += append_triangles(result.exclusion_volume_points, border);
        }
        result.exclusion_volume_counts.push_back(owner);
    }
    if (show_nozzle_ownership) {
        // No plate of its own: the project's filament map.
        result.exclusion_extruder_colors = extruder_colors_of(config, false, regions_by_extruder.size());
    }
}

void check_exclusion_volumes(
    Slic3r::Model& model,
    const Slic3r::DynamicPrintConfig& base_config,
    const Slic3r::DynamicPrintConfig& plate_config,
    const ModelSettings& plate_settings,
    PlateValidation& result
)
{
    using namespace Slic3r;
    const int plates = engine().plate_count;
    const int current = engine().plate_index;
    const bool plate_maps = has_plate_filament_maps(plate_settings);
    const std::vector<std::vector<BedExcludeRegion>> regions_by_extruder = get_bed_excluded_regions_by_extruder(plate_config);
    const BedExcludeVolumeMode mode = active_bed_exclude_volume_mode(plate_config);
    const std::vector<PreviewRegion> preview_regions = preview_regions_of(regions_by_extruder, mode);
    if (regions_by_extruder.size() > 1 && mode != BedExcludeVolumeMode::Shared)
        result.exclusion_extruder_colors = extruder_colors_of(plate_config, plate_maps, regions_by_extruder.size());

    // Every plate's preview, of the copies on it (obj_to_instance_set), with
    // its own settings for the current plate and the presets' for the others.
    result.exclusion_heights.assign(std::size_t(std::max(plates, 1)), 0.0);
    indexed_triangle_set intersection_triangles;
    if (!preview_regions.empty()) {
        for (std::size_t obj_id = 0; obj_id < model.objects.size(); ++obj_id) {
            ModelObject* object = model.objects[obj_id];
            for (std::size_t instance_id = 0; instance_id < object->instances.size(); ++instance_id) {
                ModelInstance* instance = object->instances[instance_id];
                if (!instance->printable)
                    continue;
                const int plate = plate_of(*object, instance_id, base_config, plates);
                if (plate < 0)
                    continue;
                const Vec2d origin = plate_origin(base_config, plate, plates);
                const Point plate_offset(scale_(origin.x()), scale_(origin.y()));
                const DynamicPrintConfig& config = plate == current ? plate_config : base_config;

                // max_broad_phase_intersecting_object_height(): the tallest copy
                // whose outline meets a footprint, legacy areas among them.
                const Polygon hull = instance->convex_hull_2d();
                const BoundingBoxf3 instance_box = object->instance_convex_hull_bounding_box(instance_id);
                bool intersects_region = false;
                for (const PreviewRegion& preview : preview_regions) {
                    Polygon footprint = preview.region.polygon;
                    footprint.translate(plate_offset);
                    if (!intersection(Polygons{footprint}, Polygons{hull}).empty()) {
                        intersects_region = true;
                        break;
                    }
                }
                if (intersects_region)
                    result.exclusion_heights[std::size_t(plate)] = std::max(result.exclusion_heights[std::size_t(plate)], instance_box.max.z());

                std::set<std::size_t> relevant_extruders;
                if (mode != BedExcludeVolumeMode::Shared) {
                    for (const auto& mapping : object_filament_extruders(*object, config, plate == current && plate_maps, regions_by_extruder.size()))
                        relevant_extruders.emplace(mapping.second);
                }

                for (const PreviewRegion& preview : preview_regions) {
                    if (preview.region.is_collision_volume() && mode != BedExcludeVolumeMode::Shared &&
                        relevant_extruders.find(preview.extruder_id) == relevant_extruders.end())
                        continue;

                    BedExcludeRegion region = preview.region;
                    region.polygon.translate(plate_offset);
                    if (intersection(Polygons{region.polygon}, Polygons{hull}).empty())
                        continue;
                    if (instance_box.max.z() < region.z_min || instance_box.min.z() > region.z_max)
                        continue;

                    // The preview path intentionally requests the full clipped mesh.
                    // Boolean-only placement checks call this without an output mesh.
                    indexed_triangle_set region_intersections;
                    if (instance->intersects_bed_exclude_region(region, &region_intersections) && !region_intersections.empty())
                        its_merge(intersection_triangles, region_intersections);
                }
            }
        }
    }
    for (const stl_triangle_vertex_indices& face : intersection_triangles.indices) {
        for (int corner = 0; corner < 3; ++corner) {
            const Vec3f& vertex = intersection_triangles.vertices[std::size_t(face[corner])];
            result.exclusion_intersections.insert(result.exclusion_intersections.end(), {vertex.x(), vertex.y(), vertex.z()});
        }
    }

    // GLVolumeCollection::check_outside_state(): the opt-in collision volumes
    // of every nozzle, on the current plate, limit the copies inside the build
    // volume that meet them; with a single nozzle such a copy is Colliding.
    if (!has_bed_exclude_volumes(plate_config))
        return;
    std::vector<std::vector<BedExcludeRegion>> exclusion_regions = regions_by_extruder;
    const Vec2d origin = plate_origin(base_config, current, plates);
    const Point exclusion_offset(scale_(origin.x()), scale_(origin.y()));
    for (std::vector<BedExcludeRegion>& regions : exclusion_regions) {
        regions.erase(std::remove_if(regions.begin(), regions.end(), [](const BedExcludeRegion& region) { return !region.is_collision_volume(); }),
                      regions.end());
        for (BedExcludeRegion& region : regions)
            region.polygon.translate(exclusion_offset);
    }
    // build_volume.get_extruder_area_count(): the extruders' own printable areas.
    const auto* extruder_areas = plate_config.option<ConfigOptionPointsGroups>("extruder_printable_area");
    const std::size_t build_volume_extruder_count = extruder_areas != nullptr ? extruder_areas->values.size() : 0;
    const std::size_t extruder_count = std::max(build_volume_extruder_count, exclusion_regions.size());
    // With several nozzles the copy is Limited instead (state = extruder_count > 1 ?
    // Limited : Colliding): it is not is_outside, the exclusion does not join the
    // unprintable filaments (printable_area_inside_extruders is taken before it), and
    // GLCanvas3D shows nothing for it (EWarning::ObjectLimited is commented out there).
    // Print::validate() refuses it when its filaments' own nozzle has the volume.
    if (extruder_count > 1)
        return;
    for (std::size_t obj_id = 0; obj_id < model.objects.size(); ++obj_id) {
        const ModelObject* object = model.objects[obj_id];
        for (std::size_t instance_id = 0; instance_id < object->instances.size(); ++instance_id) {
            const ModelInstance* instance = object->instances[instance_id];
            if (!instance->printable || instance->print_volume_state != ModelInstancePVS_Inside)
                continue;
            const bool limited = std::any_of(exclusion_regions.begin(), exclusion_regions.end(), [instance](const std::vector<BedExcludeRegion>& regions) {
                return instance->intersects_bed_exclude_regions(regions);
            });
            if (limited) {
                result.exclusion_colliding_objects.push_back(std::int32_t(obj_id));
                result.exclusion_colliding_instances.push_back(std::int32_t(instance_id));
            }
        }
    }
}

}  // namespace orcinus::orca::detail

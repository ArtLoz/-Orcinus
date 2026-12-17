// Texture displacement of OrcaSlicer 2.5 (GLGizmoTextureDisplacement,
// TextureDisplacementBakeJob and TextureLibrary), without wxWidgets: the layer
// stack is edited and baked here, the paint masks go through the painting
// session (PaintKind::texture_displacement), and the app keeps both in the
// painted files of the object's volumes (painting.cpp).

#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <fstream>
#include <iterator>
#include <limits>
#include <memory>
#include <mutex>
#include <optional>
#include <string>
#include <vector>

#include <boost/algorithm/string/case_conv.hpp>
#include <boost/filesystem.hpp>
#include <boost/log/trivial.hpp>
#include <opencv2/core.hpp>
#include <opencv2/imgcodecs.hpp>
#include <tbb/blocked_range.h>
#include <tbb/parallel_for.h>

#include "engine_context.hpp"
#include "libslic3r/AABBMesh.hpp"
#include "libslic3r/AABBTreeIndirect.hpp"
#include "libslic3r/Geometry.hpp"
#include "libslic3r/MeshBoolean.hpp"
#include "libslic3r/Model.hpp"
#include "libslic3r/PNGReadWrite.hpp"
#include "libslic3r/TextureDisplacement.hpp"
#include "libslic3r/TriangleMesh.hpp"
#include "libslic3r/TriangleSelector.hpp"
#include "libslic3r/Utils.hpp"
#include "orca_engine_adapter.hpp"
#include "settings_dialogs.hpp"

namespace orcinus::orca {

namespace {

namespace fs = boost::filesystem;

// The preview or bake that runs (the job's Cancel).
std::atomic<bool> cancel_flag{false};

// TextureLibrary's is_image_file().
bool is_image_file(const fs::path& path)
{
    std::string ext = path.extension().string();
    boost::algorithm::to_lower(ext);
    return ext == ".png" || ext == ".jpg" || ext == ".jpeg" || ext == ".bmp";
}

void scan_dir(const fs::path& dir, const bool user, std::vector<TextureLibraryEntry>& out)
{
    boost::system::error_code ec;
    if (!fs::is_directory(dir, ec)) {
        return;
    }
    const std::size_t first = out.size();
    for (fs::directory_iterator it(dir, ec), end; it != end && !ec; it.increment(ec)) {
        if (!fs::is_regular_file(it->path(), ec) || !is_image_file(it->path())) {
            continue;
        }
        out.push_back({it->path().stem().string(), it->path().string(), user});
    }
    std::sort(out.begin() + std::ptrdiff_t(first), out.end(),
              [](const TextureLibraryEntry& a, const TextureLibraryEntry& b) { return a.name < b.name; });
}

// user_texture_dir(): <data_dir>/textures/displacement, created if missing.
std::string user_texture_dir()
{
    const fs::path dir = fs::path(Slic3r::data_dir()) / "textures" / "displacement";
    boost::system::error_code ec;
    fs::create_directories(dir, ec);
    return fs::is_directory(dir, ec) ? dir.string() : std::string();
}

std::vector<unsigned char> read_file_bytes(const std::string& path)
{
    std::ifstream in(path, std::ios::binary);
    return std::vector<unsigned char>(std::istreambuf_iterator<char>(in), std::istreambuf_iterator<char>());
}

// encode_png_bytes(): an image as the PNG a layer keeps, grey when no pixel
// has colour (image_has_color()), the colours kept otherwise; alpha dropped.
bool encode_png_bytes(const cv::Mat& bgr, std::vector<unsigned char>& out)
{
    if (bgr.empty()) {
        return false;
    }
    bool color = false;
    for (int row = 0; row < bgr.rows && !color; ++row) {
        const cv::Vec3b* pixels = bgr.ptr<cv::Vec3b>(row);
        for (int col = 0; col < bgr.cols; ++col) {
            if (pixels[col][0] != pixels[col][1] || pixels[col][1] != pixels[col][2]) {
                color = true;
                break;
            }
        }
    }
    cv::Mat image = bgr;
    if (!color) {
        cv::extractChannel(bgr, image, 0);
    }
    return cv::imencode(".png", image, out) && !out.empty();
}

// load_texture_image_data(): the bytes of a texture file, as a layer keeps
// them; an image decode_height_texture() cannot read is converted.
std::shared_ptr<std::vector<unsigned char>> load_texture_image_data(const std::string& path)
{
    std::vector<unsigned char> bytes = read_file_bytes(path);
    if (bytes.empty()) {
        return nullptr;
    }
    if (Slic3r::png::is_decodable_8bit_png(Slic3r::png::ReadBuf{bytes.data(), bytes.size()})) {
        return std::make_shared<std::vector<unsigned char>>(std::move(bytes));
    }
    const cv::Mat image = cv::imdecode(bytes, cv::IMREAD_COLOR);
    std::vector<unsigned char> converted;
    if (!encode_png_bytes(image, converted)) {
        return nullptr;
    }
    return std::make_shared<std::vector<unsigned char>>(std::move(converted));
}

// The object of the request, read with its painted files.
bool load_object(const PlateObject& object, const ProfileSelection& profiles, Slic3r::Model& model, std::string& message)
{
    Slic3r::DynamicPrintConfig config;
    if (detail::select_profiles(*detail::engine().bundle, profiles, config, message) != SliceStatus::success) {
        return false;
    }
    if (!detail::load_plate({object}, config, model, message) || model.objects.empty()) {
        if (message.empty()) {
            message = "The object could not be read";
        }
        return false;
    }
    return true;
}

// texture_volume(): the first model part, which holds the layer stack.
Slic3r::ModelVolume* texture_volume(Slic3r::ModelObject& object)
{
    for (Slic3r::ModelVolume* volume : object.volumes) {
        if (volume->is_model_part()) {
            return volume;
        }
    }
    return nullptr;
}

std::vector<Slic3r::ModelVolume*> texture_parts(Slic3r::ModelObject& object)
{
    std::vector<Slic3r::ModelVolume*> out;
    for (Slic3r::ModelVolume* volume : object.volumes) {
        if (volume->is_model_part()) {
            out.push_back(volume);
        }
    }
    return out;
}

bool slot_painted(Slic3r::ModelObject& object, const int slot)
{
    for (const Slic3r::ModelVolume* part : texture_parts(object)) {
        if (!part->texture_displacement_facet(slot).empty()) {
            return true;
        }
    }
    return false;
}

TextureLayerSettings settings_of(const Slic3r::TextureDisplacementLayer& layer)
{
    TextureLayerSettings settings;
    settings.slot = layer.slot;
    settings.name = layer.name;
    settings.depth = layer.depth_mm;
    settings.tile_size = layer.tiling_scale;
    settings.rotation = layer.rotation_deg;
    settings.midlevel = layer.midlevel;
    settings.smoothing = layer.smoothing;
    settings.edge_fade = layer.edge_smoothing;
    settings.edge_fade_amount = layer.edge_smoothing_amount;
    settings.invert = layer.invert;
    settings.tile = layer.tile_enabled;
    settings.tile_method = int(layer.tile_method);
    settings.projection = int(layer.projection_method);
    settings.blend = int(layer.blend_mode);
    settings.view_projective = layer.view_project_projective;
    return settings;
}

void apply_settings(const TextureLayerSettings& settings, Slic3r::TextureDisplacementLayer& layer)
{
    layer.name = settings.name;
    layer.depth_mm = float(settings.depth);
    layer.tiling_scale = float(settings.tile_size);
    layer.rotation_deg = float(settings.rotation);
    layer.midlevel = float(settings.midlevel);
    layer.smoothing = float(std::clamp(settings.smoothing, 0.0, 1.0));
    layer.edge_smoothing = settings.edge_fade;
    layer.edge_smoothing_amount = float(std::clamp(settings.edge_fade_amount, 0.0, 1.0));
    layer.invert = settings.invert;
    layer.tile_enabled = settings.tile;
    layer.tile_method = static_cast<Slic3r::TextureTileMethod>(settings.tile_method);
    layer.projection_method = static_cast<Slic3r::TextureProjectionMethod>(settings.projection);
    layer.blend_mode = static_cast<Slic3r::TextureBlendMode>(settings.blend);
    // The projection frame's "Clear": back to the plain axis projection.
    if (!settings.view_projective) {
        layer.view_project_projective = false;
    }
}

// set_layer_texture(): the layer takes the texture at path, by its file's name.
bool set_layer_texture(Slic3r::TextureDisplacementLayer& layer, const std::string& path)
{
    std::shared_ptr<std::vector<unsigned char>> data = load_texture_image_data(path);
    if (!data) {
        return false;
    }
    layer.name = fs::path(path).stem().string();
    layer.path = path;
    layer.image_data = std::move(data);
    return true;
}

namespace prep {
double painted_area_mm2(const Slic3r::ModelVolume& mv);
double mean_edge_mm(const indexed_triangle_set& its);
}  // namespace prep

// The state of the object's stack, and with files the painted files of its volumes.
TextureDisplacementState state_of(Slic3r::ModelObject& object, const std::string& output_prefix, const bool files)
{
    TextureDisplacementState result;
    Slic3r::ModelVolume* owner = texture_volume(object);
    if (owner == nullptr) {
        result.status = SceneStatus::model_read_failed;
        result.message = "The object has no model part";
        return result;
    }
    std::vector<Slic3r::TextureDisplacementLayer> layers = owner->texture_displacement_layers;
    std::sort(layers.begin(), layers.end(), [](const auto& a, const auto& b) { return a.slot < b.slot; });
    for (const Slic3r::TextureDisplacementLayer& layer : layers) {
        TextureLayerState state;
        state.settings = settings_of(layer);
        state.painted = layer.slot >= 0 && layer.slot < int(Slic3r::TEXTURE_DISPLACEMENT_MAX_LAYERS) && slot_painted(object, layer.slot);
        if (!layer.empty()) {
            state.has_color = Slic3r::height_texture_has_color(layer);
            state.image = output_prefix + "-texture-" + std::to_string(layer.slot) + ".png";
            std::ofstream out(state.image, std::ios::binary | std::ios::trunc);
            out.write(reinterpret_cast<const char*>(layer.image_data->data()), std::streamsize(layer.image_data->size()));
            if (!out) {
                state.image.clear();
            }
        }
        result.layers.push_back(std::move(state));
    }
    const Slic3r::TextureDisplacementOptions& options = owner->texture_displacement_options;
    result.refine_mm = options.v2_refine_mm;
    result.budget_k = options.v2_max_triangles_k;
    const Slic3r::V2Resolution recommended = Slic3r::recommend_v2_resolution(
        owner->mesh().its, owner->texture_displacement_layers, Slic3r::texture_displacement_volume_to_world(*owner));
    result.recommended_refine_mm = recommended.edge_mm;
    result.recommended_budget_k = recommended.budget_k;
    // The panel's count: the painted parts, or every part while nothing is painted.
    std::size_t base = 0;
    for (Slic3r::ModelVolume* part : texture_parts(object)) {
        if (part->is_texture_displacement_painted()) {
            base += part->mesh().facets_count();
        }
    }
    if (base == 0) {
        for (Slic3r::ModelVolume* part : texture_parts(object)) {
            base += part->mesh().facets_count();
        }
    }
    result.base_triangles = int(base);
    result.options.displace_border = options.displace_border;
    result.options.smooth_enabled = options.smooth_enabled;
    result.options.smooth_strength = options.smooth_strength;
    result.options.smooth_iterations = options.smooth_iterations;
    result.options.smooth_skip_border = options.smooth_skip_border;
    result.options.pipeline_v2 = options.pipeline_v2;
    result.options.panel_mode = std::clamp(options.panel_mode, 0, 1);
    result.options.active_slot = options.active_slot;
    result.mean_edge_mm = prep::mean_edge_mm(owner->mesh().its);
    result.painted_area_mm2 = prep::painted_area_mm2(*owner);
    result.has_model_uv = owner->has_texture_uv();
    if (files) {
        for (std::size_t index = 0; index < object.volumes.size(); ++index) {
            const std::string painted = painted_facets_of(*object.volumes[index], output_prefix + "-" + std::to_string(index) + ".painted");
            if (index == 0) {
                result.facets = painted;
            } else {
                result.part_facets.push_back(painted);
            }
        }
    }
    result.status = SceneStatus::success;
    return result;
}

// What a part bakes from (TextureDisplacementBakeVolume), copied so the
// engine's lock is let go while the bake runs.
struct BakeVolume {
    std::size_t index{0};
    indexed_triangle_set base_mesh;
    std::vector<Slic3r::TextureDisplacementLayer> layers;
    Slic3r::TextureDisplacementFacetsData facets_data;
    Slic3r::TextureDisplacementOptions options;
    Slic3r::Transform3d volume_to_world{Slic3r::Transform3d::Identity()};
    std::vector<Slic3r::Vec2f> model_uv;
    Slic3r::Vec3d texture_anchor{Slic3r::Vec3d::Zero()};
    float resting_drop{0.f};
};

// GLGizmoTextureDisplacement::bake()'s inputs: every painted model part with
// the owner's stack (layers_for_part()), the object's texture anchor and each
// part's drop to the object's lowest point (resting_drops()).
std::vector<BakeVolume> bake_volumes(Slic3r::ModelObject& object)
{
    std::vector<BakeVolume> volumes;
    Slic3r::ModelVolume* owner = texture_volume(object);
    if (owner == nullptr) {
        return volumes;
    }
    const std::vector<Slic3r::ModelVolume*> parts = texture_parts(object);
    const Slic3r::Vec3d anchor = Slic3r::texture_displacement_volume_to_world(*owner).translation();
    const auto bottom = [](const Slic3r::ModelVolume& part) {
        return part.mesh().transformed_bounding_box(Slic3r::texture_displacement_volume_to_world(part)).min.z();
    };
    double object_bottom = std::numeric_limits<double>::max();
    for (const Slic3r::ModelVolume* part : parts) {
        object_bottom = std::min(object_bottom, bottom(*part));
    }
    for (std::size_t index = 0; index < object.volumes.size(); ++index) {
        Slic3r::ModelVolume& part = *object.volumes[index];
        if (!part.is_model_part() || !part.is_texture_displacement_painted()) {
            continue;
        }
        BakeVolume volume;
        volume.index = index;
        volume.base_mesh = part.mesh().its;
        volume.layers = owner->texture_displacement_layers;
        if (&part != owner) {
            for (Slic3r::TextureDisplacementLayer& layer : volume.layers) {
                layer.lscm_seam_edges.clear();
                layer.islands.clear();
                layer.island_groups.clear();
                layer.lscm_uv_overrides.clear();
            }
        }
        volume.options = owner->texture_displacement_options;
        // apply_standard_mode_presets(): Standard bakes with the border displaced and no smoothing.
        if (volume.options.panel_mode == 0) {
            volume.options.displace_border = true;
            volume.options.smooth_enabled = false;
        }
        volume.volume_to_world = Slic3r::texture_displacement_volume_to_world(part);
        if (part.has_texture_uv()) {
            volume.model_uv = part.texture_uv;
        }
        for (int slot = 0; slot < int(Slic3r::TEXTURE_DISPLACEMENT_MAX_LAYERS); ++slot) {
            volume.facets_data[std::size_t(slot)] = part.texture_displacement_facet(slot).get_data();
        }
        volume.texture_anchor = anchor;
        volume.resting_drop = float(bottom(part) - object_bottom);
        volumes.push_back(std::move(volume));
    }
    return volumes;
}

// TextureDisplacementBakeJob::process(): each part displaced in turn, each
// taking its share of the progress.
std::vector<indexed_triangle_set> bake(const std::vector<BakeVolume>& volumes, const std::function<void(int)>& progress,
                                       std::vector<Slic3r::TextureBakeStats>& stats)
{
    std::vector<indexed_triangle_set> meshes(volumes.size());
    stats.assign(volumes.size(), Slic3r::TextureBakeStats{});
    const std::size_t count = volumes.size();
    for (std::size_t i = 0; i < count; ++i) {
        const BakeVolume& volume = volumes[i];
        meshes[i] = Slic3r::build_texture_displacement(
            volume.base_mesh, volume.layers, volume.facets_data, volume.options,
            [&progress, i, count](const int percent) {
                if (cancel_flag.load()) {
                    return false;
                }
                if (progress) {
                    progress(int((i * 100 + std::size_t(std::max(0, percent))) / count));
                }
                return true;
            },
            nullptr, volume.volume_to_world, nullptr, &stats[i], volume.model_uv.empty() ? nullptr : &volume.model_uv,
            &volume.texture_anchor, volume.resting_drop);
        if (cancel_flag.load()) {
            break;
        }
    }
    return meshes;
}

// Pro mode's mesh preparation, as GLGizmoTextureDisplacement.cpp has it:
// prepare_mesh() with collect_paint_region(), masks_after_subdivision(),
// plan_remesh() and remap_texture_paint_spatial(), which the desktop app
// keeps in its GUI library.
namespace prep {

using namespace Slic3r;

// BORDER_BAND_RINGS: how many rings of vertex-adjacent triangles either side
// of the paint's edge join the border refine band (see collect_paint_region()).
constexpr int BORDER_BAND_RINGS = 2;

// point_in_triangle_coplanar(): is `p` inside triangle `t`, given that it
// already lies in the triangle's plane?
bool point_in_triangle_coplanar(const Vec3f& p, const std::array<Vec3f, 3>& t)
{
    const Vec3f n = (t[1] - t[0]).cross(t[2] - t[0]);
    const float n2 = n.squaredNorm();
    if (n2 < 1e-20f) {
        return false; // degenerate: it covers no area, so nothing is inside it
    }
    // A small negative tolerance, scaled by the triangle, keeps a centroid sitting exactly on a shared
    // edge from falling through the gap between two neighbouring pieces.
    const float eps = -1e-4f * n2;
    return (t[1] - t[0]).cross(p - t[0]).dot(n) >= eps && (t[2] - t[1]).cross(p - t[1]).dot(n) >= eps &&
           (t[0] - t[2]).cross(p - t[2]).dot(n) >= eps;
}

// remap_texture_paint_spatial(): carries one texture-displacement paint mask
// from `src_mesh` onto `dst_mesh`, a different tessellation of the same
// surface (an isotropic remesh): each target triangle asks whether the point
// on the source surface closest to its centroid is inside a painted piece.
TriangleSelector::TriangleSplittingData remap_texture_paint_spatial(
    const TriangleMesh& src_mesh, const TriangleSelector::TriangleSplittingData& src_data,
    const AABBTreeIndirect::Tree3f& src_tree, const TriangleMesh& dst_mesh, const Vec3f& dst_to_src)
{
    const indexed_triangle_set& src = src_mesh.its;
    const indexed_triangle_set& dst = dst_mesh.its;
    const size_t ntri = src.indices.size();
    if (src_data.bitstream.empty() || ntri == 0 || dst.indices.empty() || src_tree.empty()) {
        return {};
    }

    // The painted patch, split into per-source-triangle pieces - the same shape collect_paint_region()
    // builds: a source triangle the brush only partly covered answers "is this point painted"
    // geometrically rather than being rounded to painted-or-not.
    TriangleSelector src_sel(src_mesh);
    src_sel.deserialize(src_data, false);
    std::vector<int> piece_src;
    const indexed_triangle_set patch = src_sel.get_facets_strict(EnforcerBlockerType::ENFORCER, &piece_src);
    if (patch.indices.empty()) {
        return {};
    }

    const auto tri_area2 = [](const Vec3f& a, const Vec3f& b, const Vec3f& c) { return (b - a).cross(c - a).norm(); };
    std::vector<float> src_area2(ntri, 0.f), covered2(ntri, 0.f);
    for (size_t i = 0; i < ntri; ++i) {
        src_area2[i] = tri_area2(src.vertices[size_t(src.indices[i][0])], src.vertices[size_t(src.indices[i][1])],
                                 src.vertices[size_t(src.indices[i][2])]);
    }
    for (size_t j = 0; j < patch.indices.size() && j < piece_src.size(); ++j) {
        if (size_t(piece_src[j]) >= ntri) {
            continue;
        }
        const stl_triangle_vertex_indices& t = patch.indices[j];
        covered2[size_t(piece_src[j])] += tri_area2(patch.vertices[size_t(t[0])], patch.vertices[size_t(t[1])], patch.vertices[size_t(t[2])]);
    }
    std::vector<uint8_t> full(ntri, 0);
    for (size_t i = 0; i < ntri; ++i) {
        full[i] = (src_area2[i] > 0.f && covered2[i] >= 0.999f * src_area2[i]) ? 1 : 0;
    }

    // CSR pieces, kept for partly covered sources only - a full one answers every query "painted".
    std::vector<int> part_start(ntri + 1, 0);
    for (size_t j = 0; j < patch.indices.size() && j < piece_src.size(); ++j) {
        if (size_t(piece_src[j]) < ntri && !full[size_t(piece_src[j])]) {
            ++part_start[size_t(piece_src[j]) + 1];
        }
    }
    for (size_t i = 0; i < ntri; ++i) {
        part_start[i + 1] += part_start[i];
    }
    std::vector<std::array<Vec3f, 3>> part;
    part.resize(size_t(part_start[ntri]));
    {
        std::vector<int> fill(part_start.begin(), part_start.begin() + std::ptrdiff_t(ntri));
        for (size_t j = 0; j < patch.indices.size() && j < piece_src.size(); ++j) {
            const size_t s = size_t(piece_src[j]);
            if (s >= ntri || full[s]) {
                continue;
            }
            const stl_triangle_vertex_indices& t = patch.indices[j];
            part[size_t(fill[s]++)] = {patch.vertices[size_t(t[0])], patch.vertices[size_t(t[1])], patch.vertices[size_t(t[2])]};
        }
    }

    // Classify in parallel, then write the mask serially - TriangleSelector is not thread safe.
    std::vector<uint8_t> painted(dst.indices.size(), 0);
    tbb::parallel_for(tbb::blocked_range<size_t>(0, dst.indices.size()), [&](const tbb::blocked_range<size_t>& range) {
        for (size_t i = range.begin(); i < range.end(); ++i) {
            const stl_triangle_vertex_indices& t = dst.indices[i];
            const Vec3f centroid = (dst.vertices[size_t(t[0])] + dst.vertices[size_t(t[1])] + dst.vertices[size_t(t[2])]) / 3.f + dst_to_src;
            size_t hit = 0;
            Vec3f hit_pos = Vec3f::Zero();
            if (AABBTreeIndirect::squared_distance_to_indexed_triangle_set(src.vertices, src.indices, src_tree, centroid, hit, hit_pos) < 0.f ||
                hit >= ntri) {
                continue;
            }
            if (full[hit]) {
                painted[i] = 1;
                continue;
            }
            for (int k = part_start[hit]; k < part_start[hit + 1]; ++k) {
                if (point_in_triangle_coplanar(hit_pos, part[size_t(k)])) {
                    painted[i] = 1;
                    break;
                }
            }
        }
    });

    TriangleSelector dst_sel(dst_mesh);
    for (size_t i = 0; i < painted.size(); ++i) {
        if (painted[i]) {
            dst_sel.set_facet(int(i), EnforcerBlockerType::ENFORCER);
        }
    }
    return dst_sel.serialize();
}

// LayerPaintMap: how one layer's paint sits on the pre-subdivision mesh,
// precise enough to carry across the refinement.
struct LayerPaintMap {
    std::vector<uint8_t> full;                // per source triangle: covered edge to edge
    std::vector<int> part_start;              // CSR offsets into `part`, size (source tris + 1)
    std::vector<std::array<Vec3f, 3>> part;   // painted pieces of partly covered source triangles
    bool empty() const { return full.empty(); }
};
using LayerPaintMaps = std::array<LayerPaintMap, TEXTURE_DISPLACEMENT_MAX_LAYERS>;

// collect_paint_region(): `region` (per triangle, a REFINE_* bitmask) from the
// union of every layer's painted area plus the band straddling its edge, and,
// with `paint`, the per-layer coverage the subdivision carries forward. False
// when nothing is painted at all.
bool collect_paint_region(const TriangleMesh& mesh, const TextureDisplacementFacetsData& facets, std::vector<uint8_t>& region, LayerPaintMaps* paint)
{
    const indexed_triangle_set& its = mesh.its;
    const size_t ntri = its.indices.size();
    const size_t nvert = its.vertices.size();

    region.assign(ntri, 0);
    if (paint) {
        for (LayerPaintMap& pm : *paint) {
            pm = LayerPaintMap{};
        }
    }

    const auto tri_area2 = [](const Vec3f& a, const Vec3f& b, const Vec3f& c) { return (b - a).cross(c - a).norm(); };
    std::vector<float> source_area2;
    if (paint) {
        source_area2.resize(ntri);
        for (size_t i = 0; i < ntri; ++i) {
            source_area2[i] = tri_area2(its.vertices[size_t(its.indices[i][0])], its.vertices[size_t(its.indices[i][1])],
                                        its.vertices[size_t(its.indices[i][2])]);
        }
    }

    bool any_paint = false;
    for (int slot = 0; slot < int(TEXTURE_DISPLACEMENT_MAX_LAYERS); ++slot) {
        const TriangleSelector::TriangleSplittingData& data = facets[size_t(slot)];
        if (!TriangleSelector::has_facets(data, EnforcerBlockerType::ENFORCER)) {
            continue;
        }
        // The refine region is exactly the original triangles the brush touched.
        for (const TriangleSelector::TriangleBitStreamMapping& m : data.triangles_to_split) {
            if (size_t(m.triangle_idx) < ntri) {
                region[size_t(m.triangle_idx)] |= REFINE_PAINTED;
            }
        }

        if (paint) {
            TriangleSelector sel(mesh);
            sel.deserialize(data, false);
            std::vector<int> src;
            const indexed_triangle_set patch = sel.get_facets_strict(EnforcerBlockerType::ENFORCER, &src);

            LayerPaintMap& pm = (*paint)[size_t(slot)];
            pm.full.assign(ntri, 0);
            pm.part_start.assign(ntri + 1, 0);

            std::vector<float> covered2(ntri, 0.f);
            for (size_t j = 0; j < patch.indices.size() && j < src.size(); ++j) {
                if (size_t(src[j]) >= ntri) {
                    continue;
                }
                const stl_triangle_vertex_indices& t = patch.indices[j];
                covered2[size_t(src[j])] += tri_area2(patch.vertices[size_t(t[0])], patch.vertices[size_t(t[1])], patch.vertices[size_t(t[2])]);
            }
            for (size_t i = 0; i < ntri; ++i) {
                pm.full[i] = (source_area2[i] > 0.f && covered2[i] >= 0.999f * source_area2[i]) ? 1 : 0;
            }

            // Only partly covered sources need their pieces kept.
            for (size_t j = 0; j < patch.indices.size() && j < src.size(); ++j) {
                if (size_t(src[j]) < ntri && !pm.full[size_t(src[j])]) {
                    ++pm.part_start[size_t(src[j]) + 1];
                }
            }
            for (size_t i = 0; i < ntri; ++i) {
                pm.part_start[i + 1] += pm.part_start[i];
            }
            pm.part.resize(size_t(pm.part_start[ntri]));
            {
                std::vector<int> fill(pm.part_start.begin(), pm.part_start.begin() + std::ptrdiff_t(ntri));
                for (size_t j = 0; j < patch.indices.size() && j < src.size(); ++j) {
                    const size_t s = size_t(src[j]);
                    if (s >= ntri || pm.full[s]) {
                        continue;
                    }
                    const stl_triangle_vertex_indices& t = patch.indices[j];
                    pm.part[size_t(fill[s]++)] = {patch.vertices[size_t(t[0])], patch.vertices[size_t(t[1])], patch.vertices[size_t(t[2])]};
                }
            }
        }
        any_paint = true;
    }
    if (!any_paint) {
        return false;
    }

    // The band straddling the paint's edge, seeded from the vertices shared by a painted and an
    // unpainted triangle and grown outward over vertex adjacency.
    if (BORDER_BAND_RINGS > 0) {
        std::vector<int> vstart(nvert + 1, 0);
        for (size_t i = 0; i < ntri; ++i) {
            for (int k = 0; k < 3; ++k) {
                if (size_t(its.indices[i][k]) < nvert) {
                    ++vstart[size_t(its.indices[i][k]) + 1];
                }
            }
        }
        for (size_t v = 0; v < nvert; ++v) {
            vstart[v + 1] += vstart[v];
        }
        std::vector<int> vtri(static_cast<size_t>(vstart[nvert]), 0);
        {
            std::vector<int> fill(vstart.begin(), vstart.begin() + std::ptrdiff_t(nvert));
            for (size_t i = 0; i < ntri; ++i) {
                for (int k = 0; k < 3; ++k) {
                    if (size_t(its.indices[i][k]) < nvert) {
                        vtri[size_t(fill[size_t(its.indices[i][k])]++)] = int(i);
                    }
                }
            }
        }

        // A vertex used by both a painted and an unpainted triangle sits exactly on the paint's edge.
        std::vector<uint8_t> ring_vertex(nvert, 0);
        for (size_t v = 0; v < nvert; ++v) {
            bool painted = false, unpainted = false;
            for (int k = vstart[v]; k < vstart[v + 1]; ++k) {
                ((region[size_t(vtri[size_t(k)])] & REFINE_PAINTED) ? painted : unpainted) = true;
            }
            ring_vertex[v] = (painted && unpainted) ? 1 : 0;
        }

        for (int ring = 0; ring < BORDER_BAND_RINGS; ++ring) {
            std::vector<uint8_t> next = ring_vertex;
            for (size_t v = 0; v < nvert; ++v) {
                if (!ring_vertex[v]) {
                    continue;
                }
                for (int k = vstart[v]; k < vstart[v + 1]; ++k) {
                    const size_t t = size_t(vtri[size_t(k)]);
                    region[t] |= REFINE_BORDER;
                    for (int c = 0; c < 3; ++c) {
                        if (size_t(its.indices[t][c]) < nvert) {
                            next[size_t(its.indices[t][c])] = 1;
                        }
                    }
                }
            }
            ring_vertex.swap(next);
        }
    }
    return true;
}

// masks_after_subdivision(): every layer's mask rebuilt on a subdivided mesh
// from `source` (new triangle -> the input triangle it descends from) and the
// pre-subdivision coverage in `paint`.
TextureDisplacementFacetsData masks_after_subdivision(const TriangleMesh& new_mesh, const std::vector<int>& source, const LayerPaintMaps& paint)
{
    TextureDisplacementFacetsData out{};
    const indexed_triangle_set& its = new_mesh.its;
    for (int slot = 0; slot < int(TEXTURE_DISPLACEMENT_MAX_LAYERS); ++slot) {
        const LayerPaintMap& pm = paint[size_t(slot)];
        if (pm.empty()) {
            continue;
        }
        TriangleSelector sel(new_mesh);
        for (size_t i = 0; i < source.size() && i < its.indices.size(); ++i) {
            const size_t s = size_t(source[i]);
            if (s >= pm.full.size()) {
                continue;
            }
            bool painted = pm.full[s] != 0;
            if (!painted && pm.part_start[s] != pm.part_start[s + 1]) {
                const stl_triangle_vertex_indices& t = its.indices[i];
                const Vec3f centroid = (its.vertices[size_t(t[0])] + its.vertices[size_t(t[1])] + its.vertices[size_t(t[2])]) / 3.f;
                for (int k = pm.part_start[s]; k < pm.part_start[s + 1] && !painted; ++k) {
                    painted = point_in_triangle_coplanar(centroid, pm.part[size_t(k)]);
                }
            }
            if (painted) {
                sel.set_facet(int(i), EnforcerBlockerType::ENFORCER);
            }
        }
        out[size_t(slot)] = sel.serialize();
    }
    return out;
}

// plan_remesh(): false when the remesh failed or changed nothing. The target
// is clamped against the part's surface area first, as CGAL's cost grows with
// the square of 1/target.
bool plan_remesh(const indexed_triangle_set& src, float target_edge_mm, const float sharp_angle_deg, indexed_triangle_set& out)
{
    if (target_edge_mm <= 0.f) {
        return false;
    }
    static constexpr double REMESH_MAX_TRIANGLES = 150000.0;
    double area = 0.0;
    for (const stl_triangle_vertex_indices& tri : src.indices) {
        area += 0.5 * double((src.vertices[size_t(tri[1])] - src.vertices[size_t(tri[0])]).cross(src.vertices[size_t(tri[2])] - src.vertices[size_t(tri[0])]).norm());
    }
    if (const double budget_edge = std::sqrt(area / (0.4330127 * REMESH_MAX_TRIANGLES)); budget_edge > double(target_edge_mm)) {
        BOOST_LOG_TRIVIAL(info) << "Texture displacement: remesh target raised from " << target_edge_mm << " mm to " << budget_edge
                                << " mm to stay within " << int(REMESH_MAX_TRIANGLES) << " triangles.";
        target_edge_mm = float(budget_edge);
    }
    // Five iterations with three relaxation passes each, rather than CGAL's three-and-one.
    indexed_triangle_set remeshed = MeshBoolean::cgal::remesh_isotropic(src, double(target_edge_mm), /* iterations */ 5, double(sharp_angle_deg),
                                                                        /* relaxation steps */ 3);
    // remesh_isotropic() signals failure by handing the input straight back.
    if (remeshed.indices.empty() ||
        (remeshed.vertices.size() == src.vertices.size() && remeshed.indices.size() == src.indices.size() && remeshed.indices == src.indices)) {
        return false;
    }
    out = std::move(remeshed);
    return true;
}

// prepare_mesh(): remesh, carry the paint across, refine where the texture
// bends and cut it along its steps, as one pure function. The colour
// criterion needs the palette of a colouring layer (color_settings_for()),
// which the app does not make, so it runs as with an empty one. An empty
// result means nothing needed doing.
TextureDisplacementPrepareResult prepare_mesh(const indexed_triangle_set& base, const TextureDisplacementFacetsData& masks,
                                              const std::vector<TextureDisplacementLayer>& layers, const std::vector<Vec2f>& model_uv,
                                              const Transform3d& texture_frame, const TextureDisplacementPrepareParams& params,
                                              const DisplacementProgressFn& progress)
{
    TextureDisplacementPrepareResult out;
    const auto report = [&progress](int pct) { return !progress || progress(pct); };

    // The samplers are built over a copy of the current mesh moved into `texture_frame`, and queried
    // with points and normals mapped across, so the stages below go on measuring the mesh itself.
    const bool framed = !texture_frame.matrix().isApprox(Transform3d::Identity().matrix());
    const Matrix3d frame_normal = texture_frame.linear().inverse().transpose();
    indexed_triangle_set framed_mesh;
    const auto mesh_to_sample = [&](const indexed_triangle_set& its) -> const indexed_triangle_set& {
        if (!framed) {
            return its;
        }
        framed_mesh = its;
        for (Vec3f& v : framed_mesh.vertices) {
            v = (texture_frame * v.cast<double>()).cast<float>();
        }
        return framed_mesh;
    };
    const auto sample_in_frame = [&](auto sampler) -> decltype(sampler) {
        if (!framed || !sampler) {
            return sampler;
        }
        return [sampler, frame = texture_frame, frame_normal](const Vec3f& pos, const Vec3f& normal) {
            return sampler((frame * pos.cast<double>()).cast<float>(), (frame_normal * normal.cast<double>()).normalized().cast<float>());
        };
    };

    TriangleMesh mesh(base);
    TextureDisplacementFacetsData current = masks;
    bool changed = false;
    bool had_paint = false;
    for (const TriangleSelector::TriangleSplittingData& m : masks) {
        had_paint = had_paint || TriangleSelector::has_facets(m, EnforcerBlockerType::ENFORCER);
    }
    const auto uv_now = [&]() { return (model_uv.empty() || !changed) ? model_uv : transfer_uv_channel(base, model_uv, mesh.its); };
    if (!report(1)) {
        return out;
    }

    // 1. Even out the triangle density, and carry the paint onto the result.
    if (params.remesh_edge_mm > 0.f) {
        indexed_triangle_set remeshed;
        if (plan_remesh(mesh.its, params.remesh_edge_mm, params.remesh_sharp_deg, remeshed)) {
            TriangleMesh new_mesh(std::move(remeshed));
            const AABBTreeIndirect::Tree3f old_tree = AABBTreeIndirect::build_aabb_tree_over_indexed_triangle_set(mesh.its.vertices, mesh.its.indices);
            TextureDisplacementFacetsData carried{};
            bool any = false;
            for (int i = 0; i < int(TEXTURE_DISPLACEMENT_MAX_LAYERS); ++i) {
                carried[size_t(i)] = remap_texture_paint_spatial(mesh, current[size_t(i)], old_tree, new_mesh, Vec3f::Zero());
                any = any || !carried[size_t(i)].bitstream.empty();
            }
            mesh = std::move(new_mesh);
            current = std::move(carried);
            changed = true;
            if (had_paint && !any) {
                out.paint_lost = true;
                return out;
            }
        }
    }
    if (!report(50)) {
        return {};
    }

    // 2. Refine where the texture bends - the painted area only, plus the graded band around it.
    if (params.subdiv_target_mm > 0.f) {
        std::vector<uint8_t> region;
        LayerPaintMaps paint;
        if (collect_paint_region(mesh, current, region, &paint)) {
            const std::vector<Vec2f> uv_stage = uv_now();
            const std::vector<Vec2f>* uv_ptr = uv_stage.empty() ? nullptr : &uv_stage;
            const indexed_triangle_set& sampled = mesh_to_sample(mesh.its);
            HeightFieldSampler sampler;
            if (params.subdiv_feature) {
                sampler = sample_in_frame(make_combined_displacement_sampler(sampled, layers, current, uv_ptr));
            }
            ColorFieldSampler color;
            const float tol = params.subdiv_feature ? params.subdiv_detail_mm : 0.f;
            const float floor = params.subdiv_feature ? params.subdiv_min_edge_mm : 0.f;
            float texel_mm = std::numeric_limits<float>::max();
            if (params.cut_steps && sampler) {
                for (const TextureDisplacementLayer& layer : layers) {
                    if (layer.empty()) {
                        continue;
                    }
                    const DecodedHeightTexture& tex = decode_height_texture(layer);
                    if (tex.width > 0 && layer.tiling_scale > 0.f) {
                        texel_mm = std::min(texel_mm, layer.tiling_scale / float(tex.width));
                    }
                }
            }
            const bool cut_steps = texel_mm < std::numeric_limits<float>::max() &&
                                   texture_has_steps_to_cut(mesh.its, region, sampler, 2.f * texel_mm, 2.f * texel_mm);
            bool aborted = false;
            std::vector<int> source;
            // The budget is "triangles the refinement may *add*", so the mesh's own count is the baseline.
            indexed_triangle_set refined = subdivide_mesh_adaptive(
                mesh.its, region, params.subdiv_target_mm, int(mesh.its.indices.size()) + params.subdiv_added_triangles, &source, sampler, tol,
                floor, params.subdiv_border_mm,
                [&](int pct) {
                    aborted = !report(50 + pct / 2);
                    return !aborted;
                },
                color, params.subdiv_color_edge_mm, cut_steps);
            if (aborted) {
                return {};
            }
            if (refined.indices.size() != mesh.its.indices.size()) {
                mesh = TriangleMesh(std::move(refined));
                current = masks_after_subdivision(mesh, source, paint);
                changed = true;
            }

            // 3. Cut the painted area along the texture's sharp steps so they bake as walls.
            if (cut_steps) {
                std::vector<uint8_t> cut_region(mesh.its.indices.size(), 0);
                for (size_t i = 0; i < cut_region.size() && i < source.size(); ++i) {
                    cut_region[i] = (region[size_t(source[i])] & REFINE_PAINTED) ? 1 : 0;
                }
                const std::vector<Vec2f> uv_refined = uv_now();
                const HeightFieldSampler refined_sampler = sample_in_frame(
                    make_combined_displacement_sampler(mesh_to_sample(mesh.its), layers, current, uv_refined.empty() ? nullptr : &uv_refined));
                std::vector<int> cut_source;
                size_t cuts = 0;
                indexed_triangle_set cut = cut_mesh_at_steps(mesh.its, cut_region, refined_sampler, 2.f * texel_mm, 2.f * texel_mm, 0.f, &cut_source, &cuts);
                if (cuts > 0) {
                    for (int& s : cut_source) {
                        s = source[size_t(s)];
                    }
                    mesh = TriangleMesh(std::move(cut));
                    current = masks_after_subdivision(mesh, cut_source, paint);
                    changed = true;
                }
            }
        }
    }
    if (!report(100) || !changed) {
        return out; // an empty result: nothing to commit, which is not a failure
    }

    out.uv = uv_now();
    out.mesh = std::move(mesh.its);
    out.masks = std::move(current);
    return out;
}

// facets_data_of(): the volume's eight texture-displacement masks.
TextureDisplacementFacetsData facets_data_of(const ModelVolume& mv)
{
    TextureDisplacementFacetsData out{};
    for (int i = 0; i < int(TEXTURE_DISPLACEMENT_MAX_LAYERS); ++i) {
        out[size_t(i)] = mv.texture_displacement_facet(i).get_data();
    }
    return out;
}

// painted_area_mm2(): the world area of everything painted on `mv`, in the
// frame the bake refines in.
double painted_area_mm2(const ModelVolume& mv)
{
    const TriangleMesh& mesh = mv.mesh();
    std::vector<uint8_t> region;
    double area = 0.;
    if (collect_paint_region(mesh, facets_data_of(mv), region, nullptr)) {
        const Transform3d frame = texture_displacement_bake_frame(texture_displacement_volume_to_world(mv));
        const indexed_triangle_set& its = mesh.its;
        for (size_t t = 0; t < its.indices.size() && t < region.size(); ++t) {
            if ((region[t] & REFINE_PAINTED) == 0) {
                continue;
            }
            const stl_triangle_vertex_indices& tri = its.indices[t];
            const Vec3d a = frame * its.vertices[size_t(tri[0])].cast<double>();
            const Vec3d b = frame * its.vertices[size_t(tri[1])].cast<double>();
            const Vec3d c = frame * its.vertices[size_t(tri[2])].cast<double>();
            area += 0.5 * (b - a).cross(c - a).norm();
        }
    }
    return area;
}

// The mean edge length of a mesh, which on_render_input_window() seeds the
// subdivision's and the remesh's targets with.
double mean_edge_mm(const indexed_triangle_set& its)
{
    double sum = 0.0;
    size_t cnt = 0;
    for (const stl_triangle_vertex_indices& tri : its.indices) {
        for (int i = 0; i < 3; ++i) {
            sum += (its.vertices[size_t(tri[i])] - its.vertices[size_t(tri[(i + 1) % 3])]).norm();
            ++cnt;
        }
    }
    return cnt > 0 ? sum / double(cnt) : 0.0;
}

}  // namespace prep

// layers_for_part(): the object's layer stack as it applies to `part`; the
// fields indexing the owner's mesh and its unwrap are dropped on another part.
std::vector<Slic3r::TextureDisplacementLayer> layers_for_part(Slic3r::ModelObject& object, const Slic3r::ModelVolume& part)
{
    const Slic3r::ModelVolume* owner = texture_volume(object);
    if (owner == nullptr) {
        return {};
    }
    std::vector<Slic3r::TextureDisplacementLayer> out = owner->texture_displacement_layers;
    if (&part == owner) {
        return out;
    }
    for (Slic3r::TextureDisplacementLayer& layer : out) {
        layer.lscm_seam_edges.clear();
        layer.islands.clear();
        layer.island_groups.clear();
        layer.lscm_uv_overrides.clear();
    }
    return out;
}

// prepare_texture_frame(): the frame a part's texture is sampled in by the
// refinement - the bake's when the object has several model parts.
Slic3r::Transform3d prepare_texture_frame(Slic3r::ModelObject& object, const Slic3r::ModelVolume& part)
{
    const Slic3r::ModelVolume* owner = texture_volume(object);
    if (texture_parts(object).size() < 2 || owner == nullptr) {
        return Slic3r::Transform3d::Identity();
    }
    return Slic3r::texture_displacement_bake_frame(Slic3r::texture_displacement_volume_to_world(part),
                                                   Slic3r::texture_displacement_volume_to_world(*owner).translation());
}

// The camera of a project_view edit, as Camera gives it.
struct ViewCamera {
    Slic3r::Matrix4d view{Slic3r::Matrix4d::Identity()};
    Slic3r::Matrix4d projection{Slic3r::Matrix4d::Identity()};
    std::array<double, 4> viewport{0.0, 0.0, 0.0, 0.0};
    bool valid{false};

    // Camera::get_position(), get_dir_forward() and get_type() == Ortho.
    Slic3r::Vec3d position() const { return Slic3r::Vec3d(view.inverse().block<3, 1>(0, 3)); }
    Slic3r::Vec3d dir_forward() const { return -Slic3r::Vec3d(view.block<1, 3>(2, 0).transpose()); }
    bool ortho() const { return projection(3, 3) != 0.0; }
};

ViewCamera view_camera(const TextureViewProjection& projection)
{
    ViewCamera camera;
    if (projection.view.size() != 16 || projection.projection.size() != 16 || projection.viewport.size() != 4) {
        return camera;
    }
    for (int i = 0; i < 16; ++i) {
        camera.view(i % 4, i / 4) = projection.view[std::size_t(i)];
        camera.projection(i % 4, i / 4) = projection.projection[std::size_t(i)];
    }
    for (std::size_t i = 0; i < 4; ++i) {
        camera.viewport[i] = projection.viewport[i];
    }
    camera.valid = true;
    return camera;
}

// The copy's placement times the volume's own (the trafo the gizmo draws and picks with).
Slic3r::Transform3d copy_trafo(Slic3r::ModelObject& object, const int instance, const Slic3r::ModelVolume& volume)
{
    const std::size_t index = std::size_t(std::clamp(instance, 0, std::max(0, int(object.instances.size()) - 1)));
    const Slic3r::Transform3d placement = object.instances.empty() ? Slic3r::Transform3d::Identity() : object.instances[index]->get_transformation().get_matrix();
    return placement * volume.get_matrix();
}

// capture_view_projection(): the camera's right and up axes, in the volume's
// local frame, as the layer's projector.
void capture_view_projection(Slic3r::TextureDisplacementLayer& layer, const ViewCamera& camera, const Slic3r::Transform3d& trafo)
{
    const Slic3r::Matrix3d view_rot = camera.view.block<3, 3>(0, 0);
    const Slic3r::Matrix3d trafo_rot = trafo.matrix().block<3, 3>(0, 0);
    const Slic3r::Matrix3d world_to_local = trafo_rot.inverse();
    const Slic3r::Vec3d local_right = world_to_local * Slic3r::Vec3d(view_rot.row(0).transpose());
    const Slic3r::Vec3d local_up = world_to_local * Slic3r::Vec3d(view_rot.row(1).transpose());
    // Unit axes: the projected planar coordinate must stay in mm so tiling_scale keeps meaning mm.
    layer.view_project_right = local_right.norm() > 1e-9 ? Slic3r::Vec3f(local_right.normalized().cast<float>()) : Slic3r::Vec3f::UnitX();
    layer.view_project_up = local_up.norm() > 1e-9 ? Slic3r::Vec3f(local_up.normalized().cast<float>()) : Slic3r::Vec3f::UnitY();
}

// select_visible_faces(): the active layer's paint on every model part
// replaced by the facets visible from the camera - facing it, and not hidden
// behind any part (MeshRaycaster::get_unobscured_idxs()) - clipped to the
// projection frame's uv square when uv_clip is given. The number painted.
int select_visible_faces(Slic3r::ModelObject& object, const int instance, const int slot, const ViewCamera& camera,
                         const std::array<float, 12>* uv_clip = nullptr)
{
    const Slic3r::ModelVolume* owner = texture_volume(object);
    const std::vector<Slic3r::ModelVolume*> parts = texture_parts(object);
    if (owner == nullptr || slot < 0 || slot >= int(Slic3r::TEXTURE_DISPLACEMENT_MAX_LAYERS)) {
        return 0;
    }
    const Slic3r::Transform3d owner_to_world = copy_trafo(object, instance, *owner);
    // Pass 1 (cheap): drop back-facing triangles.
    const Slic3r::Vec3d eye = camera.position();
    const bool ortho = camera.ortho();
    const Slic3r::Vec3d fwd = camera.dir_forward();

    std::vector<Slic3r::Geometry::Transformation> trafos;
    std::vector<std::vector<Slic3r::Vec3f>> centroids(parts.size());
    std::vector<std::vector<unsigned>> front_facing(parts.size());
    trafos.reserve(parts.size());
    for (std::size_t p = 0; p < parts.size(); ++p) {
        const Slic3r::ModelVolume& part = *parts[p];
        const indexed_triangle_set& its = part.mesh().its;
        trafos.emplace_back(copy_trafo(object, instance, part));
        const Slic3r::Transform3d& to_world = trafos.back().get_matrix();
        const Slic3r::Transform3d to_owner = (&part == owner) ? Slic3r::Transform3d::Identity() : Slic3r::Transform3d(owner_to_world.inverse() * to_world);
        const Slic3r::Matrix3d normal_matrix = to_world.matrix().block<3, 3>(0, 0).inverse().transpose();
        for (std::size_t f = 0; f < its.indices.size(); ++f) {
            const stl_triangle_vertex_indices& tri = its.indices[f];
            const Slic3r::Vec3d a = its.vertices[tri[0]].cast<double>();
            const Slic3r::Vec3d b = its.vertices[tri[1]].cast<double>();
            const Slic3r::Vec3d c = its.vertices[tri[2]].cast<double>();
            const Slic3r::Vec3d n_world = normal_matrix * (b - a).cross(c - a);
            if (n_world.squaredNorm() < 1e-20) {
                continue;
            }
            const Slic3r::Vec3d centroid_local = (a + b + c) / 3.0;
            const Slic3r::Vec3d centroid_world = to_world * centroid_local;
            const Slic3r::Vec3d view_dir = ortho ? fwd : Slic3r::Vec3d(centroid_world - eye);
            if (n_world.dot(view_dir) >= 0.0) {
                continue;
            }
            // Clipped to the projection frame before the raycast.
            if (uv_clip != nullptr) {
                Slic3r::Vec2f uv;
                if (!Slic3r::project_uv_projective(*uv_clip, (to_owner * centroid_local).cast<float>(), uv)) {
                    continue;
                }
                if (uv.x() < 0.f || uv.x() > 1.f || uv.y() < 0.f || uv.y() > 1.f) {
                    continue;
                }
            }
            centroids[p].emplace_back(centroid_world.cast<float>());
            front_facing[p].push_back(unsigned(f));
        }
    }

    // Pass 2: a real ray query per surviving centroid against every part, its own first.
    std::vector<std::unique_ptr<Slic3r::AABBMesh>> meshes;
    meshes.reserve(parts.size());
    for (const Slic3r::ModelVolume* part : parts) {
        meshes.push_back(std::make_unique<Slic3r::AABBMesh>(part->mesh()));
    }
    // MeshRaycaster::get_unobscured_idxs(), without a clipping plane.
    const auto unobscured = [&](const std::size_t q, const std::vector<Slic3r::Vec3f>& points) {
        std::vector<unsigned> out;
        const Slic3r::Geometry::Transformation& trafo = trafos[q];
        const Slic3r::Transform3d rotation = trafo.get_rotation_matrix();
        const Slic3r::Vec3d direction_to_camera = -camera.dir_forward();
        Slic3r::Vec3d direction_to_camera_mesh = (rotation.inverse() * direction_to_camera).normalized().eval();
        direction_to_camera_mesh = direction_to_camera_mesh.cwiseProduct(trafo.get_scaling_factor());
        const Slic3r::Transform3d inverse_trafo = trafo.get_matrix().inverse();
        for (std::size_t i = 0; i < points.size(); ++i) {
            const std::vector<Slic3r::AABBMesh::hit_result> hits =
                meshes[q]->query_ray_hits(inverse_trafo * points[i].cast<double>() + direction_to_camera_mesh * EPSILON, direction_to_camera_mesh);
            if (hits.empty()) {
                out.push_back(unsigned(i));
            }
        }
        return out;
    };
    std::size_t visible = 0;
    for (std::size_t p = 0; p < parts.size(); ++p) {
        std::vector<Slic3r::Vec3f>& points = centroids[p];
        std::vector<unsigned>& facets = front_facing[p];
        const auto keep_unobscured_by = [&](const std::size_t q) {
            const std::vector<unsigned> clear = unobscured(q, points);
            std::vector<Slic3r::Vec3f> kept_points;
            std::vector<unsigned> kept_facets;
            kept_points.reserve(clear.size());
            kept_facets.reserve(clear.size());
            for (const unsigned i : clear) {
                kept_points.push_back(points[i]);
                kept_facets.push_back(facets[i]);
            }
            points = std::move(kept_points);
            facets = std::move(kept_facets);
        };
        if (!points.empty()) {
            keep_unobscured_by(p);
        }
        for (std::size_t q = 0; q < parts.size() && !points.empty(); ++q) {
            if (q != p) {
                keep_unobscured_by(q);
            }
        }
        visible += facets.size();
    }
    if (visible == 0) {
        return 0;
    }
    // Replaces the layer's paint rather than adding to it, on every part.
    for (std::size_t p = 0; p < parts.size(); ++p) {
        Slic3r::TriangleSelector selector(parts[p]->mesh());
        for (const unsigned f : front_facing[p]) {
            selector.set_facet(int(f), Slic3r::EnforcerBlockerType::ENFORCER);
        }
        parts[p]->texture_displacement_facet(slot).set(selector);
    }
    return int(visible);
}

// apply_projection_frame(): the exact projective local -> uv matrix of the
// frame's rectangle seen by the camera, false when the frame is empty.
bool projection_frame_matrix(const ViewCamera& camera, const std::vector<double>& rect, const Slic3r::Transform3d& trafo, std::array<float, 12>& m)
{
    if (rect.size() != 4) {
        return false;
    }
    const double rx = rect[0], ry = rect[1], rw = rect[2], rh = rect[3];
    if (rw < 1.0 || rh < 1.0) {
        return false;
    }
    const std::array<double, 4>& vp = camera.viewport;
    // Local space -> clip space, the same product the renderer uses.
    const Slic3r::Matrix4d K = camera.projection * camera.view * trafo.matrix();
    const double A = vp[2] / (2.0 * rw);
    const double B = (vp[0] + vp[2] * 0.5 - rx) / rw;
    const double C = -vp[3] / (2.0 * rh);
    const double D = (vp[3] * 0.5 - vp[1] - ry) / rh;
    const Eigen::Vector4d row_u = A * K.row(0).transpose() + B * K.row(3).transpose();
    const Eigen::Vector4d row_v = C * K.row(1).transpose() + D * K.row(3).transpose();
    const Eigen::Vector4d row_w = K.row(3).transpose();
    for (int i = 0; i < 4; ++i) {
        m[std::size_t(i)] = float(row_u[i]);
        m[std::size_t(4 + i)] = float(row_v[i]);
        m[std::size_t(8 + i)] = float(row_w[i]);
    }
    return true;
}

// write_user_texture(): the bytes saved into the user's own texture folder as
// stem.png, never over an existing texture.
TextureLibraryEntry write_user_texture(const std::vector<unsigned char>& bytes, const std::string& stem, std::string& error)
{
    const std::string user = user_texture_dir();
    if (user.empty()) {
        error = "Could not create the folder for imported textures.";
        return {};
    }
    fs::path dest = fs::path(user) / (stem + ".png");
    for (int i = 2; fs::exists(dest); ++i) {
        dest = fs::path(user) / (stem + " (" + std::to_string(i) + ").png");
    }
    std::ofstream out(dest.string(), std::ios::binary | std::ios::trunc);
    out.write(reinterpret_cast<const char*>(bytes.data()), std::streamsize(bytes.size()));
    if (!out) {
        error = "Failed to save the imported texture.";
        return {};
    }
    return {dest.stem().string(), dest.string(), true};
}

// image_from_decoded(): a decoded texture as the BGR image the PNG encoder takes.
cv::Mat image_from_decoded(const Slic3r::DecodedHeightTexture& image)
{
    if (image.empty()) {
        return {};
    }
    cv::Mat bgr(image.height, image.width, CV_8UC3);
    const std::size_t n = std::size_t(image.width) * std::size_t(image.height);
    for (std::size_t i = 0; i < n; ++i) {
        cv::Vec3b& pixel = bgr.at<cv::Vec3b>(int(i / std::size_t(image.width)), int(i % std::size_t(image.width)));
        if (image.has_color()) {
            pixel = cv::Vec3b(image.rgb[i * 3 + 2], image.rgb[i * 3 + 1], image.rgb[i * 3]);
        } else {
            pixel = cv::Vec3b(image.pixels[i], image.pixels[i], image.pixels[i]);
        }
    }
    return bgr;
}

// TextureImageAdjust as TextureAdjustments.
Slic3r::TextureAdjustments adjustments_of(const TextureImageAdjust& adjust)
{
    Slic3r::TextureAdjustments out;
    out.brightness = std::clamp(float(adjust.brightness), -1.f, 1.f);
    out.contrast = std::clamp(float(adjust.contrast), -1.f, 1.f);
    out.sharpness = std::clamp(float(adjust.sharpness), 0.f, 1.f);
    out.blur = std::clamp(float(adjust.blur), 0.f, 1.f);
    out.hue_deg = std::clamp(float(adjust.hue_deg), -180.f, 180.f);
    return out;
}

// load_image_adjust_source(): the layer's image as stored - neither its
// Smoothing nor a live adjustment.
Slic3r::DecodedHeightTexture adjust_source(const Slic3r::TextureDisplacementLayer& layer)
{
    Slic3r::TextureDisplacementLayer raw = layer;
    raw.smoothing = 0.f;
    raw.preview_adjust = Slic3r::TextureAdjustments{};
    return Slic3r::decode_height_texture(raw);
}

// ADJUST_PREVIEW_MAX_PX: the size the panel's preview of the image is adjusted at.
constexpr int ADJUST_PREVIEW_MAX_PX = 384;

}  // namespace

TextureDisplacementState texture_displacement_state(const PlateObject& object, const ProfileSelection& profiles, const std::string& output_prefix)
{
    TextureDisplacementState result;
    const std::lock_guard<std::mutex> engine_lock(detail::engine().mutex);
    if (detail::engine().bundle == nullptr) {
        result.message = "OrcaSlicer profiles are not loaded";
        return result;
    }
    try {
        Slic3r::Model model;
        if (!load_object(object, profiles, model, result.message)) {
            result.status = SceneStatus::model_read_failed;
            return result;
        }
        return state_of(*model.objects.front(), output_prefix, false);
    } catch (const std::exception& error) {
        result.status = SceneStatus::model_read_failed;
        result.message = error.what();
        return result;
    }
}

TextureDisplacementState edit_texture_displacement(
    const PlateObject& object,
    const TextureLayerEdit& edit,
    const ProfileSelection& profiles,
    const std::string& output_prefix
)
{
    TextureDisplacementState result;
    const std::lock_guard<std::mutex> engine_lock(detail::engine().mutex);
    if (detail::engine().bundle == nullptr) {
        result.message = "OrcaSlicer profiles are not loaded";
        return result;
    }
    try {
        Slic3r::Model model;
        if (!load_object(object, profiles, model, result.message)) {
            result.status = SceneStatus::model_read_failed;
            return result;
        }
        Slic3r::ModelObject& loaded = *model.objects.front();
        Slic3r::ModelVolume* owner = texture_volume(loaded);
        if (owner == nullptr) {
            result.status = SceneStatus::model_read_failed;
            result.message = "The object has no model part";
            return result;
        }
        detail::SettingsDialogs dialogs({});
        std::vector<Slic3r::TextureDisplacementLayer>& layers = owner->texture_displacement_layers;
        const auto layer_of = [&layers](const int slot) {
            const auto found = std::find_if(layers.begin(), layers.end(), [slot](const auto& layer) { return layer.slot == slot; });
            return found == layers.end() ? nullptr : &*found;
        };
        const auto valid_slot = [](const int slot) { return slot >= 0 && slot < int(Slic3r::TEXTURE_DISPLACEMENT_MAX_LAYERS); };
        switch (edit.kind) {
        case TextureLayerEditKind::add: {
            // add_texture_layer(): the first free slot, on the first library
            // texture unless one is given; a model with its own UV channel is
            // mapped by it.
            std::array<bool, Slic3r::TEXTURE_DISPLACEMENT_MAX_LAYERS> used{};
            for (const auto& layer : layers) {
                if (valid_slot(layer.slot)) {
                    used[std::size_t(layer.slot)] = true;
                }
            }
            const auto free = std::find(used.begin(), used.end(), false);
            if (free == used.end()) {
                result.status = SceneStatus::model_read_failed;
                result.message = "Maximum number of texture displacement layers reached.";
                return result;
            }
            Slic3r::TextureDisplacementLayer layer;
            layer.slot = int(free - used.begin());
            if (owner->has_texture_uv()) {
                layer.projection_method = Slic3r::TextureProjectionMethod::ModelUV;
            }
            std::string texture = edit.texture;
            if (texture.empty()) {
                const std::vector<TextureLibraryEntry> library = texture_library();
                if (!library.empty()) {
                    texture = library.front().path;
                }
            }
            if (!texture.empty()) {
                set_layer_texture(layer, texture);
            }
            layers.push_back(std::move(layer));
            break;
        }
        case TextureLayerEditKind::remove:
            // remove_texture_layer(): its paint goes from every model part, as the slot is used again.
            layers.erase(std::remove_if(layers.begin(), layers.end(), [&edit](const auto& layer) { return layer.slot == edit.slot; }), layers.end());
            if (valid_slot(edit.slot)) {
                for (Slic3r::ModelVolume* part : texture_parts(loaded)) {
                    part->texture_displacement_facet(edit.slot).reset();
                }
            }
            break;
        case TextureLayerEditKind::swap: {
            // swap_layer_slots(): the two layers and their paint on every model part change places.
            if (!valid_slot(edit.slot) || !valid_slot(edit.other_slot) || edit.slot == edit.other_slot) {
                break;
            }
            for (Slic3r::ModelVolume* part : texture_parts(loaded)) {
                Slic3r::TriangleSelector::TriangleSplittingData a = part->texture_displacement_facet(edit.slot).get_data();
                Slic3r::TriangleSelector::TriangleSplittingData b = part->texture_displacement_facet(edit.other_slot).get_data();
                part->texture_displacement_facet(edit.slot).set_data(std::move(b));
                part->texture_displacement_facet(edit.other_slot).set_data(std::move(a));
            }
            for (Slic3r::TextureDisplacementLayer& layer : layers) {
                if (layer.slot == edit.slot) {
                    layer.slot = edit.other_slot;
                } else if (layer.slot == edit.other_slot) {
                    layer.slot = edit.slot;
                }
            }
            break;
        }
        case TextureLayerEditKind::set_texture:
            if (Slic3r::TextureDisplacementLayer* layer = layer_of(edit.slot); layer != nullptr && !set_layer_texture(*layer, edit.texture)) {
                result.status = SceneStatus::model_read_failed;
                result.message = "Could not load the selected texture.";
                return result;
            }
            break;
        case TextureLayerEditKind::set_settings:
            if (Slic3r::TextureDisplacementLayer* layer = layer_of(edit.settings.slot)) {
                apply_settings(edit.settings, *layer);
            }
            break;
        case TextureLayerEditKind::set_quality:
            owner->texture_displacement_options.v2_refine_mm = float(std::max(0.0, edit.refine_mm));
            owner->texture_displacement_options.v2_max_triangles_k = std::max(-1, edit.budget_k);
            break;
        case TextureLayerEditKind::set_options: {
            // store_panel_state() and Pro mode's "Result".
            Slic3r::TextureDisplacementOptions& options = owner->texture_displacement_options;
            options.displace_border = edit.options.displace_border;
            options.smooth_enabled = edit.options.smooth_enabled;
            options.smooth_strength = std::clamp(float(edit.options.smooth_strength), 0.01f, 1.f);
            options.smooth_iterations = std::clamp(edit.options.smooth_iterations, 1, 10);
            options.smooth_skip_border = edit.options.smooth_skip_border;
            options.panel_mode = std::clamp(edit.options.panel_mode, 0, 1);
            options.active_slot = edit.options.active_slot;
            // apply_standard_mode_presets(): Standard pins what it hides.
            if (options.panel_mode == 0) {
                options.displace_border = true;
                options.smooth_enabled = false;
            }
            break;
        }
        case TextureLayerEditKind::select_whole_model:
            // select_whole_model(): every facet of every model part painted with the layer.
            if (valid_slot(edit.slot)) {
                for (Slic3r::ModelVolume* part : texture_parts(loaded)) {
                    Slic3r::TriangleSelector selector(part->mesh());
                    for (std::size_t i = 0; i < part->mesh().its.indices.size(); ++i) {
                        selector.set_facet(int(i), Slic3r::EnforcerBlockerType::ENFORCER);
                    }
                    part->texture_displacement_facet(edit.slot).set(selector);
                }
            }
            break;
        case TextureLayerEditKind::project_view: {
            Slic3r::TextureDisplacementLayer* layer = layer_of(edit.slot);
            const ViewCamera camera = view_camera(edit.view);
            if (layer == nullptr || !camera.valid) {
                break;
            }
            // Picking "From view" captures the view the moment it is chosen.
            if (edit.settings.slot == edit.slot) {
                apply_settings(edit.settings, *layer);
            }
            const Slic3r::Transform3d trafo = copy_trafo(loaded, edit.instance, *owner);
            if (edit.view.frame) {
                // apply_projection_frame()
                std::array<float, 12> m{};
                if (!projection_frame_matrix(camera, edit.view.frame_rect, trafo, m)) {
                    dialogs.error("texture_frame_unusable", {detail::ui_text("The frame could not be applied. Make sure it overlaps the 3D view.")});
                    break;
                }
                layer->projection_method = Slic3r::TextureProjectionMethod::ViewProjected;
                layer->view_project_projective = true;
                layer->view_project_matrix = m;
                // Off, so the frame's border becomes a hard edge of the displacement.
                layer->tile_enabled = false;
                capture_view_projection(*layer, camera, trafo);
                if (select_visible_faces(loaded, edit.instance, edit.slot, camera, &m) == 0) {
                    dialogs.error("texture_frame_empty",
                                  {detail::ui_text("Nothing of the model is inside the frame - move it over the part you want to project onto.")});
                }
                break;
            }
            if (edit.view.capture) {
                capture_view_projection(*layer, camera, trafo);
            }
            if (edit.view.visible_only && select_visible_faces(loaded, edit.instance, edit.slot, camera) == 0) {
                dialogs.error("texture_nothing_visible",
                              {detail::ui_text("Nothing is visible from this angle - turn the model to face the part you want to project onto.")});
            }
            break;
        }
        case TextureLayerEditKind::adjust_image: {
            // commit_image_adjust(): the adjusted image saved into the user's library, the layer pointed at it.
            Slic3r::TextureDisplacementLayer* layer = layer_of(edit.slot);
            if (layer == nullptr || layer->empty()) {
                break;
            }
            const Slic3r::TextureAdjustments adjust = adjustments_of(edit.adjust);
            const Slic3r::DecodedHeightTexture source = adjust_source(*layer);
            if (source.empty() || adjust.identity()) {
                break;
            }
            const Slic3r::DecodedHeightTexture adjusted = Slic3r::apply_texture_adjustments(source, adjust);
            std::vector<unsigned char> png;
            std::string error;
            TextureLibraryEntry entry;
            if (!encode_png_bytes(image_from_decoded(adjusted), png)) {
                error = "The selected image is empty.";
            } else {
                entry = write_user_texture(png, layer->name.empty() ? std::string("texture") : layer->name, error);
            }
            if (entry.path.empty() || !set_layer_texture(*layer, entry.path)) {
                result.status = SceneStatus::model_read_failed;
                result.message = error.empty() ? "Failed to save the imported texture." : error;
                return result;
            }
            break;
        }
        }
        result = state_of(loaded, output_prefix, true);
        result.notices = dialogs.take_notices();
        return result;
    } catch (const std::exception& error) {
        result.status = SceneStatus::model_read_failed;
        result.message = error.what();
        return result;
    }
}

TextureDisplacementPreview preview_texture_displacement(
    const PlateObject& object,
    const ProfileSelection& profiles,
    const std::string& output_prefix,
    const std::function<void(int)>& progress,
    const std::function<bool()>& cancel,
    const TextureJob& job
)
{
    TextureDisplacementPreview result;
    std::vector<BakeVolume> volumes;
    // rebuild_subdivide_preview()'s and the image-adjustment panel's inputs: the first model part.
    std::size_t owner_index = 0;
    indexed_triangle_set owner_mesh;
    std::vector<Slic3r::TextureDisplacementLayer> owner_layers;
    Slic3r::TextureDisplacementFacetsData owner_facets{};
    {
        const std::lock_guard<std::mutex> engine_lock(detail::engine().mutex);
        if (detail::engine().bundle == nullptr) {
            result.message = "OrcaSlicer profiles are not loaded";
            return result;
        }
        try {
            Slic3r::Model model;
            if (!load_object(object, profiles, model, result.message)) {
                result.status = SceneStatus::model_read_failed;
                return result;
            }
            Slic3r::ModelObject& loaded = *model.objects.front();
            volumes = bake_volumes(loaded);
            if (const Slic3r::ModelVolume* owner = texture_volume(loaded)) {
                owner_index = std::size_t(std::find(loaded.volumes.begin(), loaded.volumes.end(), owner) - loaded.volumes.begin());
                owner_mesh = owner->mesh().its;
                owner_layers = owner->texture_displacement_layers;
                owner_facets = prep::facets_data_of(*owner);
            }
        } catch (const std::exception& error) {
            result.status = SceneStatus::model_read_failed;
            result.message = error.what();
            return result;
        }
    }
    try {
        if (job.kind == TextureJobKind::subdivide || job.kind == TextureJobKind::subdivide_adaptive) {
            // rebuild_subdivide_preview(): the subdivision Subdivide would commit, in a throwaway mesh.
            indexed_triangle_set its;
            if (job.kind == TextureJobKind::subdivide_adaptive) {
                std::vector<uint8_t> region;
                if (job.subdiv_target_mm > 0.0 && prep::collect_paint_region(Slic3r::TriangleMesh(owner_mesh), owner_facets, region, nullptr)) {
                    Slic3r::HeightFieldSampler sampler;
                    if (job.subdiv_feature) {
                        sampler = Slic3r::make_combined_displacement_sampler(owner_mesh, owner_layers, owner_facets);
                    }
                    const float tol = job.subdiv_feature ? float(job.subdiv_detail_mm) : 0.f;
                    const float floor = job.subdiv_feature ? float(job.subdiv_min_edge_mm) : 0.f;
                    its = Slic3r::subdivide_mesh_adaptive(owner_mesh, region, float(job.subdiv_target_mm),
                                                          int(owner_mesh.indices.size()) + job.subdiv_budget_k * 1000, nullptr, sampler, tol, floor,
                                                          float(job.subdiv_border_mm));
                }
            } else if (job.subdivide_count >= 1) {
                its = Slic3r::subdivide_mesh_uniform(owner_mesh, 0.f, job.subdivide_count);
            }
            result.status = SceneStatus::success;
            if (its.indices.empty()) {
                return result;
            }
            const std::string path = output_prefix + "-texture-subdivide-" + std::to_string(owner_index) + ".mesh";
            if (!detail::write_mesh(its, path)) {
                result.status = SceneStatus::model_read_failed;
                result.message = "The preview could not be written";
                return result;
            }
            result.meshes.push_back(path);
            result.volumes.push_back(int(owner_index));
            result.triangles = int(its.indices.size());
            return result;
        }
        if (job.kind == TextureJobKind::adjust_image) {
            // update_image_adjust_preview(): the panel's small copy of the image, adjusted.
            const auto layer = std::find_if(owner_layers.begin(), owner_layers.end(), [&job](const auto& l) { return l.slot == job.adjust_slot; });
            const Slic3r::DecodedHeightTexture source =
                layer == owner_layers.end() || layer->empty() ? Slic3r::DecodedHeightTexture{} : adjust_source(*layer);
            if (source.empty()) {
                result.status = SceneStatus::model_read_failed;
                result.message = "Could not load the selected texture.";
                return result;
            }
            const Slic3r::DecodedHeightTexture adjusted =
                Slic3r::apply_texture_adjustments(Slic3r::downscale_height_texture(source, ADJUST_PREVIEW_MAX_PX), adjustments_of(job.adjust));
            const cv::Mat image = image_from_decoded(adjusted);
            const std::string path = output_prefix + "-texture-adjust-" + std::to_string(job.adjust_slot) + ".png";
            if (image.empty() || !cv::imwrite(path, image)) {
                result.status = SceneStatus::model_read_failed;
                result.message = "The preview could not be written";
                return result;
            }
            result.image = path;
            result.status = SceneStatus::success;
            return result;
        }
    } catch (const std::exception& error) {
        result.status = SceneStatus::model_read_failed;
        result.message = error.what();
        return result;
    }
    // The image-adjustment panel's live adjustment (preview_adjust) of the layer it is open on.
    if (job.adjust_slot >= 0) {
        for (BakeVolume& volume : volumes) {
            for (Slic3r::TextureDisplacementLayer& layer : volume.layers) {
                if (layer.slot == job.adjust_slot) {
                    layer.preview_adjust = adjustments_of(job.adjust);
                }
            }
        }
    }
    cancel_flag = false;
    try {
        std::vector<Slic3r::TextureBakeStats> stats;
        const std::vector<indexed_triangle_set> meshes = bake(volumes, [&](const int percent) {
            if (cancel && cancel()) {
                cancel_flag = true;
            }
            if (progress) {
                progress(percent);
            }
        }, stats);
        if (cancel_flag.load()) {
            result.status = SceneStatus::success;
            result.cancelled = true;
            return result;
        }
        for (std::size_t i = 0; i < volumes.size(); ++i) {
            if (meshes[i].indices.empty()) {
                continue;
            }
            const std::string path = output_prefix + "-texture-preview-" + std::to_string(volumes[i].index) + ".mesh";
            if (!detail::write_mesh(meshes[i], path)) {
                result.status = SceneStatus::model_read_failed;
                result.message = "The preview could not be written";
                return result;
            }
            result.meshes.push_back(path);
            result.volumes.push_back(int(volumes[i].index));
        }
        result.status = SceneStatus::success;
        return result;
    } catch (const std::exception& error) {
        result.status = SceneStatus::model_read_failed;
        result.message = error.what();
        return result;
    }
}

namespace {

// One part a prepare runs on (TextureDisplacementPrepareVolume).
struct PrepareVolume {
    std::size_t index{0};
    indexed_triangle_set base_mesh;
    Slic3r::TextureDisplacementFacetsData masks{};
    std::vector<Slic3r::TextureDisplacementLayer> layers;
    std::vector<Slic3r::Vec2f> model_uv;
    Slic3r::Transform3d texture_frame{Slic3r::Transform3d::Identity()};
};

// Plater::changed_object(): the object rests on the bed again, and is written
// as import_model() writes objects.
bool commit_object(Slic3r::ModelObject& object, const std::string& output_prefix, ImportedModels& result)
{
    object.invalidate_bounding_box();
    object.ensure_on_bed(true);
    return detail::write_objects({&object}, output_prefix, result);
}

// Pro mode's mesh buttons: remesh_model() and subdivide_model_adaptive()
// through queue_prepare() and TextureDisplacementPrepareJob, subdivide_model()
// and smooth_model().
ImportedModels run_mesh_job(
    const std::vector<PlateObject>& plate,
    const std::size_t object_index,
    const ProfileSelection& profiles,
    const std::string& output_prefix,
    const std::function<void(int)>& progress,
    const std::function<bool()>& cancel,
    const TextureJob& job
)
{
    ImportedModels result;
    Slic3r::Model model;
    detail::SettingsDialogs dialogs({});
    // Done: what the job told, and nothing to load unless it wrote the object.
    const auto finish = [&]() {
        result.notices = dialogs.take_notices();
        result.status = SceneStatus::success;
        return result;
    };
    std::vector<PrepareVolume> volumes;
    Slic3r::TextureDisplacementPrepareParams params;
    std::string unchanged;
    {
        const std::lock_guard<std::mutex> engine_lock(detail::engine().mutex);
        if (detail::engine().bundle == nullptr) {
            result.status = SceneStatus::engine_not_ready;
            result.message = "OrcaSlicer profiles are not loaded";
            return result;
        }
        try {
            Slic3r::DynamicPrintConfig config;
            if (detail::select_profiles(*detail::engine().bundle, profiles, config, result.message) != SliceStatus::success) {
                result.status = SceneStatus::profile_not_found;
                return result;
            }
            if (!detail::load_plate(plate, config, model, result.message)) {
                return result;
            }
            if (object_index >= model.objects.size()) {
                result.message = "The object is not on the plate";
                return result;
            }
            Slic3r::ModelObject& object = *model.objects[object_index];
            Slic3r::ModelVolume* owner = texture_volume(object);
            if (owner == nullptr) {
                result.message = "The object has no model part";
                return result;
            }
            std::vector<Slic3r::ModelVolume*> parts;
            switch (job.kind) {
            case TextureJobKind::subdivide: {
                // subdivide_model(): every model part split into four job.subdivide_count times over. The
                // standard paint channels are remapped onto the new triangles; texture displacement paint
                // has no remap and is dropped.
                if (job.subdivide_count < 1) {
                    return finish();
                }
                for (Slic3r::ModelVolume* part : texture_parts(object)) {
                    const std::optional<Slic3r::TriangleSelector::SavedPainting> saved = part->save_painting();
                    Slic3r::TriangleMesh new_mesh(Slic3r::subdivide_mesh_uniform(part->mesh().its, 0.f, job.subdivide_count));
                    part->set_mesh(std::move(new_mesh));
                    part->set_new_unique_id();
                    part->calculate_convex_hull();
                    part->restore_painting(saved);
                }
                if (!commit_object(object, output_prefix, result)) {
                    return result;
                }
                return finish();
            }
            case TextureJobKind::smooth: {
                // smooth_model(): the stack's smoothing run over the committed geometry of the first model
                // part, the painted area only; topology-preserving, so every paint channel is kept.
                const Slic3r::TextureDisplacementOptions& opts = owner->texture_displacement_options;
                if (opts.smooth_strength <= 0.f || opts.smooth_iterations <= 0) {
                    return finish();
                }
                const indexed_triangle_set& its = owner->mesh().its;
                std::vector<uint8_t> painted_face(its.indices.size(), 0);
                bool any = false;
                for (int slot = 0; slot < int(Slic3r::TEXTURE_DISPLACEMENT_MAX_LAYERS); ++slot) {
                    for (const Slic3r::TriangleSelector::TriangleBitStreamMapping& m : owner->texture_displacement_facet(slot).get_data().triangles_to_split) {
                        if (std::size_t(m.triangle_idx) < its.indices.size()) {
                            painted_face[std::size_t(m.triangle_idx)] = 1;
                            any = true;
                        }
                    }
                }
                if (!any) {
                    dialogs.error("texture_smooth_unpainted",
                                  {detail::ui_text("Paint the area you want to smooth first - smoothing only touches the painted part of the model.")});
                    return finish();
                }
                std::vector<uint8_t> movable(its.vertices.size(), 0);
                for (std::size_t i = 0; i < its.indices.size(); ++i) {
                    if (painted_face[i]) {
                        for (int k = 0; k < 3; ++k) {
                            movable[std::size_t(its.indices[i][k])] = 1;
                        }
                    }
                }
                if (opts.smooth_skip_border) {
                    for (std::size_t i = 0; i < its.indices.size(); ++i) {
                        if (!painted_face[i]) {
                            for (int k = 0; k < 3; ++k) {
                                movable[std::size_t(its.indices[i][k])] = 0; // also used by unpainted geometry -> the rim
                            }
                        }
                    }
                }
                if (std::none_of(movable.begin(), movable.end(), [](const uint8_t m) { return m != 0; })) {
                    dialogs.error("texture_smooth_rim",
                                  {detail::ui_text("Nothing to smooth - the painted area is only one triangle deep, so with \"Ignore outer ring\" on "
                                                   "there are no interior vertices to relax.")});
                    return finish();
                }
                indexed_triangle_set smoothed = its;
                Slic3r::smooth_mesh_vertices(smoothed, movable, opts.smooth_strength, opts.smooth_iterations);
                const std::optional<Slic3r::TriangleSelector::SavedPainting> saved = owner->save_painting();
                std::array<Slic3r::TriangleSelector::TriangleSplittingData, Slic3r::TEXTURE_DISPLACEMENT_MAX_LAYERS> saved_texture;
                for (int i = 0; i < int(Slic3r::TEXTURE_DISPLACEMENT_MAX_LAYERS); ++i) {
                    saved_texture[std::size_t(i)] = owner->texture_displacement_facet(i).get_data();
                }
                owner->set_mesh(Slic3r::TriangleMesh(std::move(smoothed)));
                owner->set_new_unique_id();
                owner->calculate_convex_hull();
                owner->restore_painting(saved);
                for (int i = 0; i < int(Slic3r::TEXTURE_DISPLACEMENT_MAX_LAYERS); ++i) {
                    owner->texture_displacement_facet(i).set_data(std::move(saved_texture[std::size_t(i)]));
                }
                if (!commit_object(object, output_prefix, result)) {
                    return result;
                }
                return finish();
            }
            case TextureJobKind::remesh:
                // remesh_model(): every model part, as a plain mesh operation on the object.
                if (job.remesh_edge_mm <= 0.0) {
                    return finish();
                }
                params.remesh_edge_mm = float(job.remesh_edge_mm);
                params.remesh_sharp_deg = float(job.remesh_sharp_deg);
                unchanged = "Remeshing did not change the model. It may be non-manifold (open edges or edges shared by more than two triangles), "
                            "or the target edge length may already be met.";
                parts = texture_parts(object);
                break;
            case TextureJobKind::subdivide_adaptive:
                // subdivide_model_adaptive(): the painted parts.
                if (job.subdiv_target_mm <= 0.0) {
                    return finish();
                }
                for (Slic3r::ModelVolume* part : texture_parts(object)) {
                    if (part->is_texture_displacement_painted()) {
                        parts.push_back(part);
                    }
                }
                if (parts.empty()) {
                    dialogs.error("texture_subdivide_unpainted",
                                  {detail::ui_text("Paint the area you want to subdivide first - adaptive subdivision only refines where you have painted.")});
                    return finish();
                }
                params.subdiv_target_mm = float(job.subdiv_target_mm);
                params.subdiv_detail_mm = float(job.subdiv_detail_mm);
                params.subdiv_min_edge_mm = float(job.subdiv_min_edge_mm);
                params.subdiv_border_mm = float(job.subdiv_border_mm);
                params.subdiv_feature = job.subdiv_feature;
                params.subdiv_added_triangles = job.subdiv_budget_k * 1000;
                unchanged = "Nothing to subdivide - the painted area already meets the target edge length and detail tolerance, or the triangle "
                            "budget is already used up.";
                break;
            case TextureJobKind::bake:
            case TextureJobKind::adjust_image:
                return finish();
            }
            // queue_prepare(): what each part prepares from.
            for (Slic3r::ModelVolume* part : parts) {
                PrepareVolume entry;
                entry.index = std::size_t(std::find(object.volumes.begin(), object.volumes.end(), part) - object.volumes.begin());
                entry.base_mesh = part->mesh().its;
                entry.masks = prep::facets_data_of(*part);
                entry.layers = layers_for_part(object, *part);
                if (part->has_texture_uv()) {
                    entry.model_uv = part->texture_uv;
                }
                entry.texture_frame = prepare_texture_frame(object, *part);
                volumes.push_back(std::move(entry));
            }
        } catch (const std::exception& error) {
            result.message = error.what();
            return result;
        }
    }

    // TextureDisplacementPrepareJob::process(): each part prepared in turn, each taking its share of the progress.
    cancel_flag = false;
    std::vector<Slic3r::TextureDisplacementPrepareResult> results(volumes.size());
    try {
        const std::size_t count = volumes.size();
        for (std::size_t i = 0; i < count; ++i) {
            const PrepareVolume& volume = volumes[i];
            results[i] = prep::prepare_mesh(volume.base_mesh, volume.masks, volume.layers, volume.model_uv, volume.texture_frame, params,
                                            [&](const int percent) {
                                                if (cancel && cancel()) {
                                                    cancel_flag = true;
                                                }
                                                if (cancel_flag.load()) {
                                                    return false;
                                                }
                                                if (progress) {
                                                    progress(int((i * 100 + std::size_t(std::max(0, percent))) / count));
                                                }
                                                return true;
                                            });
            if (cancel_flag.load()) {
                break;
            }
        }
    } catch (const std::exception& error) {
        result.message = error.what();
        return result;
    }
    if (cancel_flag.load()) {
        result.status = SceneStatus::success;
        result.cancelled = true;
        return result;
    }

    // TextureDisplacementPrepareJob::finalize(): one part losing its paint stops the whole prepare.
    for (const Slic3r::TextureDisplacementPrepareResult& prepared : results) {
        if (prepared.paint_lost) {
            dialogs.error("texture_prepare_paint_lost",
                          {detail::ui_text("The painted area could not be carried onto the remeshed model, so nothing was changed. Switch to Pro "
                                           "mode and remesh before painting.")});
            return finish();
        }
    }
    const std::lock_guard<std::mutex> engine_lock(detail::engine().mutex);
    try {
        Slic3r::ModelObject& object = *model.objects[object_index];
        bool committed = false;
        for (std::size_t i = 0; i < results.size(); ++i) {
            if (results[i].mesh.indices.empty()) {
                continue;
            }
            // The standard paint channels ride across on the volume's own remap; the texture masks were
            // carried by the run, so they go back after restore_painting(), as does the UV channel.
            Slic3r::ModelVolume& volume = *object.volumes[volumes[i].index];
            const std::optional<Slic3r::TriangleSelector::SavedPainting> saved = volume.save_painting();
            volume.set_mesh(Slic3r::TriangleMesh(std::move(results[i].mesh)));
            volume.set_new_unique_id();
            volume.calculate_convex_hull();
            volume.restore_painting(saved);
            for (int slot = 0; slot < int(Slic3r::TEXTURE_DISPLACEMENT_MAX_LAYERS); ++slot) {
                volume.texture_displacement_facet(slot).set_data(std::move(results[i].masks[std::size_t(slot)]));
            }
            volume.texture_uv = std::move(results[i].uv);
            committed = true;
        }
        if (!committed) {
            // Nothing needed doing anywhere, which is not an error.
            if (!unchanged.empty()) {
                dialogs.error("texture_prepare_unchanged", {detail::ui_text(unchanged)});
            }
            return finish();
        }
        if (!commit_object(object, output_prefix, result)) {
            return result;
        }
        return finish();
    } catch (const std::exception& error) {
        result.objects.clear();
        result.message = error.what();
        return result;
    }
}

}  // namespace

ImportedModels bake_texture_displacement(
    const std::vector<PlateObject>& plate,
    const std::size_t object_index,
    const ProfileSelection& profiles,
    const std::string& output_prefix,
    const std::function<void(int)>& progress,
    const std::function<bool()>& cancel,
    const TextureJob& job
)
{
    if (job.kind != TextureJobKind::bake) {
        return run_mesh_job(plate, object_index, profiles, output_prefix, progress, cancel, job);
    }
    ImportedModels result;
    Slic3r::Model model;
    std::vector<BakeVolume> volumes;
    {
        const std::lock_guard<std::mutex> engine_lock(detail::engine().mutex);
        if (detail::engine().bundle == nullptr) {
            result.status = SceneStatus::engine_not_ready;
            result.message = "OrcaSlicer profiles are not loaded";
            return result;
        }
        try {
            Slic3r::DynamicPrintConfig config;
            if (detail::select_profiles(*detail::engine().bundle, profiles, config, result.message) != SliceStatus::success) {
                result.status = SceneStatus::profile_not_found;
                return result;
            }
            if (!detail::load_plate(plate, config, model, result.message)) {
                return result;
            }
            if (object_index >= model.objects.size()) {
                result.message = "The object is not on the plate";
                return result;
            }
            volumes = bake_volumes(*model.objects[object_index]);
        } catch (const std::exception& error) {
            result.message = error.what();
            return result;
        }
    }
    detail::SettingsDialogs dialogs({});
    if (volumes.empty()) {
        dialogs.error("texture_nothing_painted", {detail::ui_text("Nothing is painted, there is nothing to bake.")});
        result.notices = dialogs.take_notices();
        result.status = SceneStatus::success;
        return result;
    }
    cancel_flag = false;
    std::vector<Slic3r::TextureBakeStats> stats;
    std::vector<indexed_triangle_set> meshes;
    try {
        meshes = bake(volumes, [&](const int percent) {
            if (cancel && cancel()) {
                cancel_flag = true;
            }
            if (progress) {
                progress(percent);
            }
        }, stats);
    } catch (const std::exception& error) {
        result.message = error.what();
        return result;
    }
    if (cancel_flag.load()) {
        result.status = SceneStatus::success;
        result.cancelled = true;
        return result;
    }

    const std::lock_guard<std::mutex> engine_lock(detail::engine().mutex);
    try {
        // TextureDisplacementBakeJob::finalize(): a part the bake did not move keeps its paint.
        const auto moved = [&](const std::size_t i) {
            const indexed_triangle_set& out = meshes[i];
            if (out.indices.empty()) {
                return false;
            }
            const indexed_triangle_set& base = volumes[i].base_mesh;
            bool unchanged = out.indices.size() == base.indices.size() && out.vertices.size() == base.vertices.size();
            for (std::size_t v = 0; unchanged && v < out.vertices.size(); ++v) {
                unchanged = (out.vertices[v] - base.vertices[v]).cwiseAbs().maxCoeff() < 1e-5f;
            }
            return !unchanged;
        };
        Slic3r::ModelObject& object = *model.objects[object_index];
        bool committed = false;
        for (std::size_t i = 0; i < volumes.size(); ++i) {
            if (!moved(i)) {
                continue;
            }
            const BakeVolume& input = volumes[i];
            Slic3r::ModelVolume& volume = *object.volumes[input.index];
            const bool topology_changed = input.options.pipeline_v2 || meshes[i].indices.size() != input.base_mesh.indices.size();
            // The volume's other painting carried onto the new triangles (transfer_facet_paint()).
            std::array<Slic3r::TriangleSelector::TriangleSplittingData, 4> before;
            if (topology_changed) {
                before[0] = volume.supported_facets.get_data();
                before[1] = volume.seam_facets.get_data();
                before[2] = volume.mmu_segmentation_facets.get_data();
                before[3] = volume.fuzzy_skin_facets.get_data();
            }
            volume.set_mesh(Slic3r::TriangleMesh(std::move(meshes[i])));
            volume.set_new_unique_id();
            volume.calculate_convex_hull();
            if (topology_changed) {
                const std::array<Slic3r::FacetsAnnotation*, 4> target{&volume.supported_facets, &volume.seam_facets,
                                                                      &volume.mmu_segmentation_facets, &volume.fuzzy_skin_facets};
                for (std::size_t channel = 0; channel < target.size(); ++channel) {
                    const std::vector<uint8_t> state = Slic3r::transfer_facet_paint(input.base_mesh, before[channel], volume.mesh().its);
                    if (state.empty()) {
                        target[channel]->reset();
                        continue;
                    }
                    Slic3r::TriangleSelector selector(volume.mesh());
                    bool any = false;
                    for (std::size_t t = 0; t < state.size(); ++t) {
                        if (state[t] != 0) {
                            selector.set_facet(int(t), Slic3r::EnforcerBlockerType(state[t]));
                            any = true;
                        }
                    }
                    if (any) {
                        target[channel]->set(selector);
                    } else {
                        target[channel]->reset();
                    }
                }
            }
            // The baked layers' paint goes, and on a rebuilt mesh every layer's.
            for (int slot = 0; slot < int(Slic3r::TEXTURE_DISPLACEMENT_MAX_LAYERS); ++slot) {
                const auto it = std::find_if(input.layers.begin(), input.layers.end(), [slot](const auto& layer) { return layer.slot == slot; });
                if (topology_changed || (it != input.layers.end() && !it->empty())) {
                    volume.texture_displacement_facet(slot).reset();
                }
            }
            if (!input.model_uv.empty()) {
                volume.texture_uv = topology_changed ? Slic3r::transfer_uv_channel(input.base_mesh, input.model_uv, volume.mesh().its) : input.model_uv;
            }
            committed = true;
        }
        if (!committed) {
            dialogs.error("texture_bake_nothing",
                          {detail::ui_text("The bake produced no displacement, so nothing was changed and the paint was kept. "
                                           "Check that the painted layer has a texture and a non-zero depth.")});
            result.notices = dialogs.take_notices();
            result.status = SceneStatus::success;
            return result;
        }
        // Plater::changed_object(): the object rests on the bed again.
        object.invalidate_bounding_box();
        object.ensure_on_bed(true);
        if (!detail::write_objects({&object}, output_prefix, result)) {
            return result;
        }
        // The triangle budget took detail back out of the refinement.
        std::size_t refined = 0;
        std::size_t budget = 0;
        for (const Slic3r::TextureBakeStats& stat : stats) {
            if (stat.budget_limited) {
                refined += stat.triangles_refined;
                budget += stat.triangles_budget;
            }
        }
        if (refined > 0) {
            const auto count = [](const std::size_t n) {
                char text[32];
                if (n >= 1000000) {
                    std::snprintf(text, sizeof(text), "%.1f M", double(n) / 1000000.);
                } else {
                    std::snprintf(text, sizeof(text), "%zu k", (n + 500) / 1000);
                }
                return std::string(text);
            };
            dialogs.inform("texture_budget_limited",
                           {detail::ui_text("The triangle budget limited the detail: this resolution needs %1% triangles, the budget kept %2%. "
                                            "Raise Budget or use a coarser Resolution for the full detail.",
                                            {count(refined), count(budget)})},
                           {}, DialogIcon::warning);
        }
        result.notices = dialogs.take_notices();
        result.status = SceneStatus::success;
        return result;
    } catch (const std::exception& error) {
        result.objects.clear();
        result.message = error.what();
        return result;
    }
}

void cancel_texture_displacement()
{
    cancel_flag = true;
}

std::vector<TextureLibraryEntry> texture_library()
{
    std::vector<TextureLibraryEntry> library;
    scan_dir(fs::path(Slic3r::resources_dir()) / "textures" / "displacement", false, library);
    const std::string user = user_texture_dir();
    if (!user.empty()) {
        scan_dir(user, true, library);
    }
    return library;
}

TextureLibraryEntry import_texture_to_library(const std::string& source, const std::string& name, std::string& error)
{
    const std::vector<unsigned char> bytes = read_file_bytes(source);
    const cv::Mat image = bytes.empty() ? cv::Mat() : cv::imdecode(bytes, cv::IMREAD_COLOR);
    if (image.empty()) {
        error = "The selected image could not be read.";
        return {};
    }
    std::vector<unsigned char> png;
    if (!encode_png_bytes(image, png)) {
        error = "Failed to prepare the texture for use.";
        return {};
    }
    const std::string stem = name.empty() ? fs::path(source).stem().string() : fs::path(name).stem().string();
    return write_user_texture(png, stem, error);
}

bool remove_user_texture(const std::string& path, std::string& error)
{
    const std::string user = user_texture_dir();
    const fs::path file(path);
    if (user.empty() || file.parent_path() != fs::path(user)) {
        error = "Only your own textures can be removed.";
        return false;
    }
    boost::system::error_code ec;
    if (!fs::remove(file, ec) || ec) {
        error = "Could not remove the texture.";
        return false;
    }
    return true;
}

}  // namespace orcinus::orca

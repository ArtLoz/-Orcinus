// Texture displacement of OrcaSlicer 2.5 (GLGizmoTextureDisplacement,
// TextureDisplacementBakeJob and TextureLibrary), without wxWidgets: the layer
// stack is edited and baked here, the paint masks go through the painting
// session (PaintKind::texture_displacement), and the app keeps both in the
// painted files of the object's volumes (painting.cpp).

#include <algorithm>
#include <array>
#include <atomic>
#include <cstdint>
#include <fstream>
#include <iterator>
#include <limits>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

#include <boost/algorithm/string/case_conv.hpp>
#include <boost/filesystem.hpp>
#include <boost/log/trivial.hpp>
#include <opencv2/core.hpp>
#include <opencv2/imgcodecs.hpp>

#include "engine_context.hpp"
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
        }
        return state_of(loaded, output_prefix, true);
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
    const std::function<bool()>& cancel
)
{
    TextureDisplacementPreview result;
    std::vector<BakeVolume> volumes;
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
            volumes = bake_volumes(*model.objects.front());
        } catch (const std::exception& error) {
            result.status = SceneStatus::model_read_failed;
            result.message = error.what();
            return result;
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

ImportedModels bake_texture_displacement(
    const std::vector<PlateObject>& plate,
    const std::size_t object_index,
    const ProfileSelection& profiles,
    const std::string& output_prefix,
    const std::function<void(int)>& progress,
    const std::function<bool()>& cancel
)
{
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
    const std::string user = user_texture_dir();
    if (user.empty()) {
        error = "Could not create the folder for imported textures.";
        return {};
    }
    const std::string stem = name.empty() ? fs::path(source).stem().string() : fs::path(name).stem().string();
    fs::path dest = fs::path(user) / (stem + ".png");
    for (int i = 2; fs::exists(dest); ++i) {
        dest = fs::path(user) / (stem + " (" + std::to_string(i) + ").png");
    }
    std::ofstream out(dest.string(), std::ios::binary | std::ios::trunc);
    out.write(reinterpret_cast<const char*>(png.data()), std::streamsize(png.size()));
    if (!out) {
        error = "Failed to save the imported texture.";
        return {};
    }
    return {dest.stem().string(), dest.string(), true};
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

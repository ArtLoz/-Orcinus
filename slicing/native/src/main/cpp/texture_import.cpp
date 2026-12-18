#include "texture_import.hpp"

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <map>
#include <memory>
#include <mutex>
#include <numeric>

#include <boost/filesystem.hpp>

#include "engine_context.hpp"
#include "libslic3r/FilamentMixer.hpp"
#include "libslic3r/MeshRepair.hpp"
#include "libslic3r/Preset.hpp"
#include "libslic3r/PresetBundle.hpp"
#include "libslic3r/TexturePainting.hpp"
#include "libslic3r/TriangleMesh.hpp"

// TextureImportDialog.cpp and the texture import of Plater.cpp
// (run_textured_mesh_import_dialog(), apply_textured_mesh_import_result()) of
// OrcaSlicer 2.5, without wxWidgets: the dialog's matching runs in the app,
// which gets the computations from here and gives back the filament of
// every colour.

namespace orcinus::orca {

namespace {

// DEFAULT_VIRTUAL_FILAMENT_NAME of TextureImportDialog.cpp.
constexpr const char* default_virtual_filament_name = "Bambu PLA Basic";

// The colours file :render:scene reads beside a mesh file: a palette of
// 0x00RRGGBB colours and the palette index of every triangle (none_color for
// a triangle without colour).
constexpr char colors_file_magic[4] = {'O', 'C', 'L', 'R'};
constexpr std::uint32_t colors_file_version = 1;
constexpr std::uint32_t none_color = 0xFFFFFFFFu;

// The texture file :render:scene reads beside the "Original" view's mesh
// (write_original_texture()): its images as RGB rows, and the texture and the
// UVs of every triangle.
constexpr char texture_file_magic[4] = {'O', 'T', 'E', 'X'};
constexpr std::uint32_t texture_file_version = 1;

// TexturePreviewCanvas::upload_textures() hands every image to OpenGL whole.
// OpenGL ES 3.0 promises 2048 pixels a side (GL_MAX_TEXTURE_SIZE), and a
// phone's memory takes several images of that size, not of 8192: a larger
// image is shrunk by a whole factor first, each pixel the mean of those it
// stands for. Orca shrinks none.
constexpr int max_texture_side = 2048;

// What the dialog keeps of a file between its requests: the textured mesh
// (TextureImportDialog::m_textured_mesh) and its last painting (m_painted),
// until the load that asked ends.
struct KeptTexture {
    std::shared_ptr<const Slic3r::TexturedMesh> mesh;
    std::shared_ptr<const Slic3r::PaintedMesh> painted;
};

std::mutex kept_mutex;
std::map<std::string, KeptTexture> kept;

// TextureImportDialog::m_cancel_flag.
std::atomic<bool> cancel_flag{false};

std::uint32_t packed(const std::array<std::size_t, 3>& rgb)
{
    return (std::uint32_t(std::min<std::size_t>(rgb[0], 255)) << 16) | (std::uint32_t(std::min<std::size_t>(rgb[1], 255)) << 8) |
           std::uint32_t(std::min<std::size_t>(rgb[2], 255));
}

std::string html_color(const std::array<std::size_t, 3>& rgb)
{
    char text[8];
    std::snprintf(text, sizeof(text), "#%02X%02X%02X", unsigned(std::min<std::size_t>(rgb[0], 255)), unsigned(std::min<std::size_t>(rgb[1], 255)),
                  unsigned(std::min<std::size_t>(rgb[2], 255)));
    return text;
}

// The triangles of the dialog's meshes as indexed_triangle_set.
indexed_triangle_set triangle_set(const std::vector<std::array<float, 3>>& vertices, const std::vector<std::array<int, 3>>& indices)
{
    indexed_triangle_set its;
    its.vertices.reserve(vertices.size());
    for (const auto& vertex : vertices) {
        its.vertices.emplace_back(vertex[0], vertex[1], vertex[2]);
    }
    its.indices.reserve(indices.size());
    for (const auto& face : indices) {
        its.indices.emplace_back(face[0], face[1], face[2]);
    }
    return its;
}

// Writes the colours of the faces as a colours file: palette holds the
// colours a face may take, and face_colors the colour of each face, looked up
// in it.
bool write_face_colors(const std::vector<std::array<std::size_t, 3>>& palette, const std::vector<std::array<std::size_t, 3>>& face_colors,
                       const std::string& path)
{
    std::map<std::uint32_t, std::uint32_t> index_of;
    for (const auto& color : palette) {
        index_of.emplace(packed(color), std::uint32_t(index_of.size()));
    }
    std::vector<std::uint32_t> colors(index_of.size());
    for (const auto& [color, index] : index_of) {
        colors[index] = color;
    }
    const std::string temporary_path = path + ".part";
    {
        std::ofstream out(temporary_path, std::ios::binary | std::ios::trunc);
        const auto write_u32 = [&out](const std::uint32_t value) { out.write(reinterpret_cast<const char*>(&value), sizeof(value)); };
        out.write(colors_file_magic, sizeof(colors_file_magic));
        write_u32(colors_file_version);
        write_u32(std::uint32_t(colors.size()));
        for (const std::uint32_t color : colors) {
            write_u32(color);
        }
        write_u32(std::uint32_t(face_colors.size()));
        for (const auto& face : face_colors) {
            const auto found = index_of.find(packed(face));
            write_u32(found == index_of.end() ? none_color : found->second);
        }
        if (!out) {
            out.close();
            std::remove(temporary_path.c_str());
            return false;
        }
    }
    boost::system::error_code error;
    boost::filesystem::rename(temporary_path, path, error);
    return !error;
}

// The distinct colours of faces, the palette of their colours file.
std::vector<std::array<std::size_t, 3>> distinct_colors(const std::vector<std::array<std::size_t, 3>>& faces)
{
    std::vector<std::array<std::size_t, 3>> colors(faces);
    std::sort(colors.begin(), colors.end());
    colors.erase(std::unique(colors.begin(), colors.end()), colors.end());
    return colors;
}

// has_importable_texture() of Plater.cpp.
bool has_importable_texture(const Slic3r::TexturedMesh& textured_mesh)
{
    if (textured_mesh.vertices.empty() || textured_mesh.indices.empty()) {
        return false;
    }
    if (!textured_mesh.precomputed_face_colors.empty()) {
        return true;
    }
    return std::any_of(textured_mesh.textures.begin(), textured_mesh.textures.end(),
                       [](const Slic3r::TextureImage& texture) { return !texture.data.empty(); });
}

bool starts_with_preset_name(const std::string& name, const char* prefix)
{
    const std::size_t prefix_len = std::strlen(prefix);
    return name.size() >= prefix_len && name.compare(0, prefix_len, prefix) == 0;
}

// resolve_default_virtual_filament_preset_name() of TextureImportDialog.cpp.
std::string default_virtual_filament_preset(const Slic3r::PresetBundle& bundle)
{
    const auto valid_preset_name = [&bundle](const std::string& name) {
        return !name.empty() && bundle.filaments.find_preset(name, false) != nullptr;
    };
    const auto* default_profiles = bundle.printers.get_selected_preset().config.option<Slic3r::ConfigOptionStrings>("default_filament_profile");
    if (default_profiles != nullptr) {
        for (const std::string& name : default_profiles->values) {
            if (starts_with_preset_name(name, default_virtual_filament_name) && valid_preset_name(name)) {
                return name;
            }
        }
    }
    for (const Slic3r::Preset& preset : bundle.filaments.get_presets()) {
        if (preset.is_system && preset.is_visible && preset.is_compatible && starts_with_preset_name(preset.name, default_virtual_filament_name)) {
            return preset.name;
        }
    }
    for (const Slic3r::Preset& preset : bundle.filaments.get_presets()) {
        if (preset.is_visible && preset.is_compatible && starts_with_preset_name(preset.name, default_virtual_filament_name)) {
            return preset.name;
        }
    }
    const std::string selected = bundle.filaments.get_selected_preset_name();
    return valid_preset_name(selected) ? selected : std::string();
}

// run_textured_mesh_import_dialog(): the project's filaments as the dialog
// offers them. A filament without a preset is left nameless; the app names it
// "Filament %d".
std::vector<TextureFilamentEntry> project_filaments(Slic3r::PresetBundle& bundle)
{
    const Slic3r::DynamicPrintConfig& project_config = bundle.project_config;
    const auto* colours_opt = project_config.option<Slic3r::ConfigOptionStrings>("filament_colour");
    const auto* is_mixed_opt = project_config.option<Slic3r::ConfigOptionBools>("filament_is_mixed");
    const auto* type_opt = project_config.option<Slic3r::ConfigOptionStrings>("filament_type");
    const auto* components_opt = project_config.option<Slic3r::ConfigOptionStrings>("filament_mixed_components");
    const auto* ratios_opt = project_config.option<Slic3r::ConfigOptionStrings>("filament_mixed_sublayer_ratios");
    const std::size_t total = bundle.filament_presets.size();
    std::vector<TextureFilamentEntry> entries;
    entries.reserve(total);
    for (std::size_t i = 0; i < total; ++i) {
        TextureFilamentEntry entry;
        entry.kind = is_mixed_opt != nullptr && i < is_mixed_opt->values.size() && is_mixed_opt->values[i] ? TextureFilamentKind::existing_mixed
                                                                                                             : TextureFilamentKind::existing_physical;
        entry.project_index = int(i);
        entry.color = colours_opt != nullptr && i < colours_opt->values.size() ? colours_opt->values[i] : "#808080";
        entry.type = type_opt != nullptr && i < type_opt->values.size() ? type_opt->values[i] : "";
        if (const Slic3r::Preset* preset = bundle.filaments.find_preset(bundle.filament_presets[i])) {
            entry.name = preset->label(false);
        }
        if (entry.kind == TextureFilamentKind::existing_mixed) {
            if (components_opt != nullptr && i < components_opt->values.size()) {
                for (const unsigned int component : Slic3r::parse_mixed_components(components_opt->values[i])) {
                    entry.mixed_components.push_back(int(component));
                }
            }
            const std::vector<double> ratios =
                Slic3r::parse_mixed_ratios(ratios_opt != nullptr && i < ratios_opt->values.size() ? ratios_opt->values[i] : "",
                                           entry.mixed_components.size());
            for (const double ratio : ratios) {
                entry.mixed_ratios.push_back(int(std::lround(ratio * 100.0)));
            }
        }
        entries.push_back(std::move(entry));
    }
    return entries;
}

// An image of width x height RGB pixels shrunk by the smallest whole factor
// that brings both sides to max_texture_side or less.
void shrink_texture(std::vector<unsigned char>& pixels, int& width, int& height)
{
    const int factor = (std::max(width, height) + max_texture_side - 1) / max_texture_side;
    if (factor <= 1) {
        return;
    }
    const int shrunk_width = std::max(1, width / factor);
    const int shrunk_height = std::max(1, height / factor);
    std::vector<unsigned char> shrunk(std::size_t(shrunk_width) * std::size_t(shrunk_height) * 3);
    for (int y = 0; y < shrunk_height; ++y) {
        for (int x = 0; x < shrunk_width; ++x) {
            std::array<std::uint64_t, 3> sum{0, 0, 0};
            std::uint64_t count = 0;
            for (int sy = y * factor; sy < std::min(height, (y + 1) * factor); ++sy) {
                for (int sx = x * factor; sx < std::min(width, (x + 1) * factor); ++sx) {
                    const unsigned char* pixel = pixels.data() + (std::size_t(sy) * std::size_t(width) + std::size_t(sx)) * 3;
                    sum[0] += pixel[0];
                    sum[1] += pixel[1];
                    sum[2] += pixel[2];
                    ++count;
                }
            }
            unsigned char* out = shrunk.data() + (std::size_t(y) * std::size_t(shrunk_width) + std::size_t(x)) * 3;
            for (int channel = 0; channel < 3; ++channel) {
                out[channel] = static_cast<unsigned char>((sum[std::size_t(channel)] + count / 2) / std::max<std::uint64_t>(count, 1));
            }
        }
    }
    pixels = std::move(shrunk);
    width = shrunk_width;
    height = shrunk_height;
}

// The TextureImportDialog constructor's texture data for the "Original" view
// (set_texture_render_data()), written as a texture file: every texture
// decoded and turned from BGR to RGB, nothing for one that does not decode;
// the UVs of every face's corners, from the mesh's own UVs of every face or
// of every vertex, (0, 0) without them; and the texture of every face, from
// its material, or the first one without materials.
bool write_original_texture(const Slic3r::TexturedMesh& mesh, const std::string& path)
{
    std::vector<std::vector<unsigned char>> tex_pixels_rgb;
    std::vector<int> tex_widths;
    std::vector<int> tex_heights;
    tex_pixels_rgb.reserve(mesh.textures.size());
    for (const Slic3r::TextureImage& ti : mesh.textures) {
        std::vector<unsigned char> bgr_pixels;
        int w = 0;
        int h = 0;
        if (Slic3r::decode_texture_to_pixels(ti, bgr_pixels, w, h) && !bgr_pixels.empty()) {
            // Convert BGR to RGB for OpenGL
            for (std::size_t p = 0; p + 2 < bgr_pixels.size(); p += 3) {
                std::swap(bgr_pixels[p], bgr_pixels[p + 2]);
            }
            shrink_texture(bgr_pixels, w, h);
            tex_pixels_rgb.push_back(std::move(bgr_pixels));
        } else {
            tex_pixels_rgb.emplace_back();
            w = 0;
            h = 0;
        }
        tex_widths.push_back(w);
        tex_heights.push_back(h);
    }

    const std::size_t nf = mesh.indices.size();
    const bool has_mapping = !mesh.material_texture_map.empty();

    // Build per-face UV array
    std::vector<std::array<std::array<float, 2>, 3>> face_uvs(nf);
    for (std::size_t fi = 0; fi < nf; ++fi) {
        for (int vi = 0; vi < 3; ++vi) {
            face_uvs[fi][std::size_t(vi)] = {0.f, 0.f};
        }
        if (mesh.has_face_uvs()) {
            if (fi >= mesh.uv_indices.size()) {
                continue;
            }
            const auto& ui = mesh.uv_indices[fi];
            for (int vi = 0; vi < 3; ++vi) {
                const int idx = ui[std::size_t(vi)];
                if (idx >= 0 && std::size_t(idx) < mesh.uv_coords.size()) {
                    face_uvs[fi][std::size_t(vi)] = mesh.uv_coords[std::size_t(idx)];
                }
            }
        } else if (!mesh.uvs.empty()) {
            const auto& face = mesh.indices[fi];
            for (int vi = 0; vi < 3; ++vi) {
                const int idx = face[std::size_t(vi)];
                if (idx >= 0 && std::size_t(idx) < mesh.uvs.size()) {
                    face_uvs[fi][std::size_t(vi)] = mesh.uvs[std::size_t(idx)];
                }
            }
        }
    }

    // Build per-face texture index
    std::vector<int> face_tex_ids(nf, 0);
    for (std::size_t fi = 0; fi < nf; ++fi) {
        const int mat_idx = fi < mesh.material_ids.size() ? mesh.material_ids[fi] : -1;
        if (has_mapping && mat_idx >= 0 && std::size_t(mat_idx) < mesh.material_texture_map.size()) {
            face_tex_ids[fi] = mesh.material_texture_map[std::size_t(mat_idx)];
        } else if (!tex_pixels_rgb.empty()) {
            face_tex_ids[fi] = 0;
        } else {
            face_tex_ids[fi] = -1;
        }
    }

    const std::string temporary_path = path + ".part";
    {
        std::ofstream out(temporary_path, std::ios::binary | std::ios::trunc);
        const auto write_u32 = [&out](const std::uint32_t value) { out.write(reinterpret_cast<const char*>(&value), sizeof(value)); };
        out.write(texture_file_magic, sizeof(texture_file_magic));
        write_u32(texture_file_version);
        write_u32(std::uint32_t(tex_pixels_rgb.size()));
        for (std::size_t i = 0; i < tex_pixels_rgb.size(); ++i) {
            write_u32(std::uint32_t(std::max(tex_widths[i], 0)));
            write_u32(std::uint32_t(std::max(tex_heights[i], 0)));
            out.write(reinterpret_cast<const char*>(tex_pixels_rgb[i].data()), std::streamsize(tex_pixels_rgb[i].size()));
        }
        write_u32(std::uint32_t(nf));
        for (std::size_t fi = 0; fi < nf; ++fi) {
            const std::int32_t texture = face_tex_ids[fi];
            out.write(reinterpret_cast<const char*>(&texture), sizeof(texture));
            for (const auto& uv : face_uvs[fi]) {
                out.write(reinterpret_cast<const char*>(uv.data()), 2 * sizeof(float));
            }
        }
        if (!out) {
            out.close();
            std::remove(temporary_path.c_str());
            return false;
        }
    }
    boost::system::error_code error;
    boost::filesystem::rename(temporary_path, path, error);
    return !error;
}

// The TextureImportDialog constructor's "Original" view: the textured mesh in
// the colours the file gives its faces, or with its textures and, for the
// faces without one, the colours they give them (sample_original_face_colors());
// the faces stay grey without either.
void write_original(const Slic3r::TexturedMesh& mesh, const std::string& output_prefix, TextureImportQuestion& question)
{
    std::vector<std::array<std::size_t, 3>> colors = mesh.precomputed_face_colors;
    if (colors.empty() && !Slic3r::sample_original_face_colors(mesh, colors)) {
        colors.clear();
    }
    question.original_mesh = output_prefix + "-texture-original.mesh";
    question.original_colors = output_prefix + "-texture-original.colors";
    if (!detail::write_mesh(triangle_set(mesh.vertices, mesh.indices), question.original_mesh) ||
        !write_face_colors(distinct_colors(colors), colors, question.original_colors)) {
        question.original_mesh.clear();
        question.original_colors.clear();
        return;
    }
    // Pre-computed face colors (OBJ vertex colors / MTL face colors) are the
    // Original preview by themselves; textures show only without them.
    if (mesh.precomputed_face_colors.empty() && !mesh.textures.empty()) {
        question.original_texture = output_prefix + "-texture-original.texture";
        if (!write_original_texture(mesh, question.original_texture)) {
            question.original_texture.clear();
        }
    }
}

}  // namespace

TexturePainting texture_painting(const std::string& path, const TexturePaintingRequest& request, const std::string& output_prefix,
                                 const std::function<void(int)>& progress, const std::function<bool()>& cancel)
{
    TexturePainting result;
    std::shared_ptr<const Slic3r::TexturedMesh> mesh;
    {
        const std::lock_guard<std::mutex> lock(kept_mutex);
        const auto found = kept.find(path);
        if (found == kept.end() || found->second.mesh == nullptr) {
            return result;
        }
        mesh = found->second.mesh;
    }
    cancel_flag = false;

    // TextureImportDialog::start_computation().
    Slic3r::TexturePaintingSettings settings;
    settings.target_colors_num = request.color_count <= 0 ? 0 : std::size_t(request.color_count);
    settings.smooth_weight = std::clamp(request.smooth, 0, 10) / 10.0;
    switch (request.repair) {
    case TextureMeshRepair::ask: settings.mesh_repair_decision = Slic3r::TexturePaintingSettings::MeshRepairDecision::Ask; break;
    case TextureMeshRepair::repair_and_import:
        settings.mesh_repair_decision = Slic3r::TexturePaintingSettings::MeshRepairDecision::RepairAndImport;
        break;
    case TextureMeshRepair::import_without_repair:
    default: settings.mesh_repair_decision = Slic3r::TexturePaintingSettings::MeshRepairDecision::ImportWithoutRepair; break;
    }
    settings.mesh_repair_callback = [](const indexed_triangle_set& its, indexed_triangle_set& repaired_mesh,
                                       std::function<void(const char*, unsigned)> progress_callback, std::function<bool()> cancel_callback,
                                       std::string* error_message) -> bool {
        if (progress_callback) {
            progress_callback("Repairing mesh", 0);
        }
        struct Canceled {};
        Slic3r::TriangleMesh tm(its);
        try {
            if (!Slic3r::repair_mesh(tm, nullptr, error_message, [&cancel_callback](int) {
                    if (cancel_callback && cancel_callback()) {
                        throw Canceled();
                    }
                })) {
                return false;
            }
        } catch (const Canceled&) {
            return false;
        }
        repaired_mesh = tm.its;
        if (progress_callback) {
            progress_callback("Repairing mesh", 100);
        }
        return true;
    };
    bool repair_required = false;
    settings.mesh_repair_decision_required = &repair_required;
    const auto progress_cb = [&progress](int percent, const char*) {
        if (progress) {
            progress(std::clamp(percent, 0, 100));
        }
    };
    const auto cancel_cb = [&cancel]() { return cancel_flag.load() || (cancel && cancel()); };

    auto painted = std::make_shared<Slic3r::PaintedMesh>();
    bool ok = false;
    try {
        ok = !mesh->precomputed_face_colors.empty() ? Slic3r::face_colors_to_painting(*mesh, *painted, settings, progress_cb, cancel_cb)
                                                     : Slic3r::texture_to_painting(*mesh, *painted, settings, progress_cb, cancel_cb);
    } catch (const std::exception&) {
        ok = false;
    }
    if (cancel_cb()) {
        result.cancelled = true;
        return result;
    }
    if (!ok && repair_required) {
        result.repair_required = true;
        return result;
    }
    if (!ok) {
        return result;
    }

    // on_computation_complete(): the preview shows the painted mesh in the
    // colours of the painting.
    result.painted_mesh = output_prefix + "-texture-painted.mesh";
    result.painted_colors = output_prefix + "-texture-painted.colors";
    if (!detail::write_mesh(triangle_set(painted->vertices, painted->indices), result.painted_mesh) ||
        !write_face_colors(painted->cluster_colors, painted->face_colors, result.painted_colors)) {
        return TexturePainting{};
    }
    for (const auto& color : painted->cluster_colors) {
        result.cluster_colors.push_back(html_color(color));
    }
    {
        const std::lock_guard<std::mutex> lock(kept_mutex);
        const auto found = kept.find(path);
        if (found == kept.end()) {
            return TexturePainting{};
        }
        found->second.painted = std::move(painted);
    }
    result.ok = true;
    return result;
}

void cancel_texture_painting()
{
    cancel_flag = true;
}

void release_textures()
{
    const std::lock_guard<std::mutex> lock(kept_mutex);
    kept.clear();
}

namespace detail {

void import_texture(Slic3r::Model& model, const std::string& path, const TextureImportChoice& choice, const std::string& output_prefix,
                    SettingsDialogs& dialogs)
{
    if (!model.texture_mesh || !has_importable_texture(*model.texture_mesh)) {
        return;
    }
    // run_textured_mesh_import_dialog(): nothing to paint without geometry.
    if (model.objects.empty()) {
        model.texture_mesh.reset();
        return;
    }
    const std::vector<UiText> fallback_warning = {ui_text(
        "Texture import failed. The model appears to contain texture data, but the texture import process could not be completed. "
        "The model will be imported as geometry only.")};
    const auto fall_back = [&]() {
        model.texture_mesh.reset();
        dialogs.inform("texture_import_failed", fallback_warning, {ui_text("Texture Import Warning")}, DialogIcon::warning);
    };

    switch (choice.answer) {
    case TextureImportAnswer::none: {
        // The dialog opens, and the load waits for its answer.
        TextureImportQuestion question;
        question.filaments = project_filaments(*engine().bundle);
        question.default_preset = default_virtual_filament_preset(*engine().bundle);
        write_original(*model.texture_mesh, output_prefix, question);
        {
            const std::lock_guard<std::mutex> lock(kept_mutex);
            kept[path] = KeptTexture{model.texture_mesh, nullptr};
        }
        throw TexturePending{std::move(question)};
    }
    case TextureImportAnswer::skipped: model.texture_mesh.reset(); return;
    case TextureImportAnswer::failed: fall_back(); return;
    case TextureImportAnswer::confirmed: break;
    }

    std::shared_ptr<const Slic3r::PaintedMesh> painted;
    {
        const std::lock_guard<std::mutex> lock(kept_mutex);
        const auto found = kept.find(path);
        if (found != kept.end()) {
            painted = found->second.painted;
        }
    }
    // apply_textured_mesh_import_result(): every colour of the painting with
    // the filament the dialog gave it.
    std::vector<Slic3r::FilamentMatch> matches;
    if (painted != nullptr) {
        for (std::size_t cluster = 0; cluster < painted->cluster_colors.size() && cluster < choice.cluster_filaments.size(); ++cluster) {
            Slic3r::FilamentMatch match;
            match.cluster_index = int(cluster);
            match.cluster_color = painted->cluster_colors[cluster];
            match.filament_index = choice.cluster_filaments[cluster];
            matches.push_back(match);
        }
    }
    if (painted == nullptr || painted->face_colors.empty() || matches.empty()) {
        fall_back();
        return;
    }

    int min_used_filament_1based = -1;
    {
        std::map<std::array<std::size_t, 3>, int> color_to_filament;
        for (const auto& m : matches) {
            if (m.cluster_index >= 0 && m.cluster_index < int(painted->cluster_colors.size()) && m.filament_index >= 0) {
                color_to_filament[painted->cluster_colors[m.cluster_index]] = m.filament_index + 1;
            }
        }
        for (const auto& face_color : painted->face_colors) {
            const auto it = color_to_filament.find(face_color);
            if (it == color_to_filament.end()) {
                continue;
            }
            if (min_used_filament_1based < 0 || it->second < min_used_filament_1based) {
                min_used_filament_1based = it->second;
            }
        }
    }

    for (Slic3r::ModelObject* obj : model.objects) {
        if (obj == nullptr) {
            continue;
        }
        // The painting belongs to the whole textured mesh: only the object's
        // first model part takes it.
        Slic3r::ModelVolume* target = nullptr;
        for (Slic3r::ModelVolume* vol : obj->volumes) {
            if (vol != nullptr && vol->is_model_part()) {
                target = vol;
                break;
            }
        }
        if (target == nullptr) {
            continue;
        }
        if (Slic3r::apply_painted_mesh_to_volume(*painted, matches, *target) && min_used_filament_1based > 0) {
            target->config.set("extruder", min_used_filament_1based);
            obj->config.set("extruder", min_used_filament_1based);
        }
        obj->ensure_on_bed();
    }
    model.texture_mesh.reset();
}

}  // namespace detail

}  // namespace orcinus::orca

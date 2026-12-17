#include <algorithm>
#include <cctype>
#include <cstddef>
#include <fstream>
#include <mutex>
#include <set>
#include <string>
#include <vector>

#include "engine_context.hpp"
#include "mixed_filaments.hpp"
#include "nlohmann/json.hpp"
#include "orca_engine_adapter.hpp"

#include "libslic3r/ColorDecomposeRecipe.hpp"
#include "libslic3r/Preset.hpp"
#include "libslic3r/PresetBundle.hpp"
#include "libslic3r/Utils.hpp"

// ColorDecomposeDialog.cpp and ColorDecomposeSupport.cpp of OrcaSlicer 2.5, and
// Sidebar::decompose_filament_color() of Plater.cpp, without wxWidgets: the
// recipes of a target colour and what the sidebar's OK makes of them. The
// dialog itself, its cards, type choice and limit warning, runs in the app.
// The desktop app translates filament ids through its NetworkAgent; with no
// agent it keeps them as they are, which the port does.

namespace orcinus::orca {

namespace {

using Slic3r::ColorDecomposeRecipeMode;
using Slic3r::ColorDecomposeRgb;

// Constants of ColorDecomposeSupport.hpp
constexpr const char* kDecomposePlaBasicType = "PLA Basic";
constexpr const char* kDecomposePetgBasicType = "PETG Basic";
constexpr const char* kDecomposePlaShortType = "PLA";
constexpr const char* kDecomposePetgShortType = "PETG";
constexpr const char* kDecomposePlaFilamentId = "GFA00";
constexpr const char* kDecomposePetgFilamentId = "GFG00";
constexpr const char* kDecomposeBambuPresetPrefix = "Bambu ";

// The standard base colours of ColorDecomposeDialog.cpp
constexpr ColorDecomposeRgb CMYW_CYAN{0, 255, 255};
constexpr ColorDecomposeRgb CMYW_MAGENTA{255, 0, 255};
constexpr ColorDecomposeRgb CMYW_YELLOW{255, 255, 0};
constexpr ColorDecomposeRgb CMYW_WHITE{255, 255, 255};
constexpr ColorDecomposeRgb RYBW_RED{255, 0, 0};
constexpr ColorDecomposeRgb RYBW_YELLOW{255, 255, 0};
constexpr ColorDecomposeRgb RYBW_BLUE{0, 0, 255};
constexpr ColorDecomposeRgb RYBW_WHITE{255, 255, 255};
constexpr ColorDecomposeRgb BLACK{0, 0, 0};

bool same_rgb(const ColorDecomposeRgb& lhs, const ColorDecomposeRgb& rhs)
{
    return lhs.r == rhs.r && lhs.g == rhs.g && lhs.b == rhs.b;
}

std::string hex_of(const ColorDecomposeRgb& rgb) { return Slic3r::color_decompose_rgb_to_hex(rgb); }

// decompose_normalize_color_hex()
std::string decompose_normalize_color_hex(std::string color)
{
    if (color.size() >= 7) {
        color = color.substr(0, 7);
    }
    std::transform(color.begin(), color.end(), color.begin(), [](unsigned char c) { return static_cast<char>(std::toupper(c)); });
    return color;
}

// hex_to_wx_colour(): the colour hex names, or fallback when it names none;
// "#RRGGBB" as the dialog's wxColour reads it back.
std::string colour_or(const std::string& hex, const std::string& fallback)
{
    ColorDecomposeRgb rgb;
    return Slic3r::color_decompose_hex_to_rgb(hex, rgb) ? hex_of(rgb) : fallback;
}

ColorDecomposeRgb rgb_of(const std::string& hex)
{
    ColorDecomposeRgb rgb;
    Slic3r::color_decompose_hex_to_rgb(hex, rgb);
    return rgb;
}

// decompose_base_color_en()
const char* decompose_base_color_en(const DecomposeBaseColor color)
{
    switch (color) {
    case DecomposeBaseColor::cyan: return "Cyan";
    case DecomposeBaseColor::magenta: return "Magenta";
    case DecomposeBaseColor::yellow: return "Yellow";
    case DecomposeBaseColor::white: return "White";
    case DecomposeBaseColor::red: return "Red";
    case DecomposeBaseColor::green: return "Green";
    case DecomposeBaseColor::blue: return "Blue";
    default: return "";
    }
}

// standard_base_color_from_key()
DecomposeBaseColor standard_base_color_from_key(const std::string& key)
{
    if (key == "Cyan") return DecomposeBaseColor::cyan;
    if (key == "Magenta") return DecomposeBaseColor::magenta;
    if (key == "Yellow") return DecomposeBaseColor::yellow;
    if (key == "White") return DecomposeBaseColor::white;
    if (key == "Red") return DecomposeBaseColor::red;
    if (key == "Green") return DecomposeBaseColor::green;
    if (key == "Blue") return DecomposeBaseColor::blue;
    return DecomposeBaseColor::none;
}

// pure_color_for_base()
ColorDecomposeRgb pure_color_for_base(const DecomposeBaseColor base)
{
    switch (base) {
    case DecomposeBaseColor::cyan: return CMYW_CYAN;
    case DecomposeBaseColor::magenta: return CMYW_MAGENTA;
    case DecomposeBaseColor::yellow: return CMYW_YELLOW;
    case DecomposeBaseColor::white: return CMYW_WHITE;
    case DecomposeBaseColor::red: return RYBW_RED;
    case DecomposeBaseColor::blue: return RYBW_BLUE;
    default: return BLACK;
    }
}

// standard_base_color_for()
DecomposeBaseColor standard_base_color_for(const ColorDecomposeMode mode, const std::string& color)
{
    const ColorDecomposeRgb rgb = rgb_of(color);
    if (mode == ColorDecomposeMode::cmyw) {
        if (same_rgb(rgb, CMYW_CYAN)) return DecomposeBaseColor::cyan;
        if (same_rgb(rgb, CMYW_MAGENTA)) return DecomposeBaseColor::magenta;
        if (same_rgb(rgb, CMYW_YELLOW)) return DecomposeBaseColor::yellow;
        if (same_rgb(rgb, CMYW_WHITE)) return DecomposeBaseColor::white;
    } else if (mode == ColorDecomposeMode::rybw) {
        if (same_rgb(rgb, RYBW_RED)) return DecomposeBaseColor::red;
        if (same_rgb(rgb, RYBW_YELLOW)) return DecomposeBaseColor::yellow;
        if (same_rgb(rgb, RYBW_BLUE)) return DecomposeBaseColor::blue;
        if (same_rgb(rgb, RYBW_WHITE)) return DecomposeBaseColor::white;
    }
    return DecomposeBaseColor::none;
}

ColorDecomposeMode mode_of(const ColorDecomposeRecipeMode mode)
{
    switch (mode) {
    case ColorDecomposeRecipeMode::CMYW: return ColorDecomposeMode::cmyw;
    case ColorDecomposeRecipeMode::RYBW: return ColorDecomposeMode::rybw;
    default: return ColorDecomposeMode::material_list;
    }
}

// to_dialog_result()
ColorDecomposeResult to_dialog_result(const Slic3r::ColorDecomposeRecipeResult& recipe, const std::string& fallback)
{
    ColorDecomposeResult result;
    result.mode = mode_of(recipe.mode);
    result.matched_color = colour_or(recipe.matched_color_hex, fallback);
    for (const auto& comp_recipe : recipe.components) {
        DecomposeComponent comp;
        comp.color = colour_or(comp_recipe.color_hex, fallback);
        comp.ratio = comp_recipe.ratio;
        comp.filament = static_cast<int>(comp_recipe.filament_index);
        comp.base = standard_base_color_from_key(comp_recipe.base_color);
        if (comp.base == DecomposeBaseColor::none) {
            comp.base = standard_base_color_for(result.mode, comp.color);
        }
        result.components.push_back(comp);
    }
    return result;
}

// compute_decomposition()'s fallback_result: the components blended by their shares.
ColorDecomposeResult fallback_result(const ColorDecomposeMode mode, std::vector<DecomposeComponent> components, const std::string& target)
{
    ColorDecomposeResult result;
    result.mode = mode;
    result.components = std::move(components);
    int total = 0;
    double r = 0.0;
    double g = 0.0;
    double b = 0.0;
    for (const auto& comp : result.components) {
        total += comp.ratio;
    }
    if (total <= 0) {
        total = 100;
    }
    for (const auto& comp : result.components) {
        const double w = static_cast<double>(comp.ratio) / total;
        const ColorDecomposeRgb rgb = rgb_of(comp.color);
        r += rgb.r * w;
        g += rgb.g * w;
        b += rgb.b * w;
    }
    result.matched_color = result.components.empty()
        ? target
        : hex_of({static_cast<unsigned char>(std::clamp(r, 0.0, 255.0)), static_cast<unsigned char>(std::clamp(g, 0.0, 255.0)),
                  static_cast<unsigned char>(std::clamp(b, 0.0, 255.0))});
    return result;
}

// DecomposeOfficialComponent
struct DecomposeOfficialComponent {
    DecomposeBaseColor base_color{DecomposeBaseColor::none};
    std::string color_hex;
    std::string filament_id;
};

// The filament_id and filament_type of project_config. Neither is a project
// option (PresetBundle's s_project_options), so both are null as on the
// desktop; the lookups stay as upstream has them.
const Slic3r::ConfigOptionStrings* project_strings(const Slic3r::PresetBundle& bundle, const char* key)
{
    return bundle.project_config.option<Slic3r::ConfigOptionStrings>(key);
}

// decompose_basic_type_from_source()
std::string decompose_basic_type_from_source(const Slic3r::PresetBundle& bundle, const std::size_t source_config_idx,
                                             const std::size_t source_physical_idx, const std::vector<std::string>& physical_types)
{
    if (const auto* filament_id_opt = project_strings(bundle, "filament_id")) {
        if (source_config_idx < filament_id_opt->values.size()) {
            const std::string& printer_filament_id = filament_id_opt->values[source_config_idx];
            if (printer_filament_id == kDecomposePetgFilamentId) return kDecomposePetgBasicType;
            if (printer_filament_id == kDecomposePlaFilamentId) return kDecomposePlaBasicType;
        }
    }
    if (source_physical_idx < physical_types.size()) {
        const std::string& type = physical_types[source_physical_idx];
        if (type == kDecomposePetgShortType || type == kDecomposePetgBasicType) return kDecomposePetgBasicType;
        if (type == kDecomposePlaShortType || type == kDecomposePlaBasicType) return kDecomposePlaBasicType;
    }
    return kDecomposePlaBasicType;
}

// decompose_basic_filament_id()
std::string decompose_basic_filament_id(const std::string& basic_type)
{
    return basic_type == kDecomposePetgBasicType ? kDecomposePetgFilamentId : kDecomposePlaFilamentId;
}

// lookup_decompose_official_component(): the colour and id the Bambu Lab
// colour table gives the base colour of basic_type.
DecomposeOfficialComponent lookup_decompose_official_component(const std::string& basic_type, const DecomposeBaseColor base_color,
                                                               const std::string& fallback)
{
    DecomposeOfficialComponent result;
    result.base_color = base_color;
    result.color_hex = decompose_normalize_color_hex(fallback);
    result.filament_id = decompose_basic_filament_id(basic_type);

    const std::string color_name = decompose_base_color_en(base_color);
    if (color_name.empty()) {
        return result;
    }
    // PETG Basic's RYBW blue base is "Reflex Blue", never "Navy Blue".
    std::vector<std::string> candidate_names{color_name};
    if (base_color == DecomposeBaseColor::blue && basic_type == kDecomposePetgBasicType) {
        candidate_names.emplace_back("Reflex Blue");
    }

    std::ifstream ifs(Slic3r::resources_dir() + "/profiles/BBL/filament/filaments_color_codes.json");
    if (!ifs) {
        return result;
    }
    const nlohmann::json root = nlohmann::json::parse(ifs, nullptr, false);
    if (root.is_discarded() || !root.contains("data") || !root["data"].is_array()) {
        return result;
    }
    for (const std::string& candidate : candidate_names) {
        for (const auto& item : root["data"]) {
            if (!item.is_object() || item.value("fila_type", "") != basic_type || !item.contains("fila_color_name")) {
                continue;
            }
            const auto& names = item["fila_color_name"];
            if (!names.is_object() || names.value("en", "") != candidate) {
                continue;
            }
            if (item.contains("fila_color") && item["fila_color"].is_array() && !item["fila_color"].empty() && item["fila_color"][0].is_string()) {
                result.color_hex = decompose_normalize_color_hex(item["fila_color"][0].get<std::string>());
            }
            result.filament_id = item.value("fila_id", result.filament_id);
            return result;
        }
    }
    return result;
}

// find_decompose_standard_preset_name(): the source's preset when it is the
// Bambu Lab basic one, else the first of that type the plate prints with.
std::string find_decompose_standard_preset_name(const Slic3r::PresetBundle& bundle, const std::size_t source_config_idx,
                                                const std::string& basic_type)
{
    if (source_config_idx < bundle.filament_presets.size()) {
        const std::string& source_name = bundle.filament_presets[source_config_idx];
        if (source_name.find(std::string(kDecomposeBambuPresetPrefix) + basic_type) != std::string::npos) {
            return source_name;
        }
    }
    const std::string prefix = std::string(kDecomposeBambuPresetPrefix) + basic_type + " @BBL ";
    for (const std::string& preset_name : bundle.filament_presets) {
        if (preset_name.find(prefix) == 0) {
            return preset_name;
        }
    }
    return {};
}

// official_basic_type_from_preset_name()
std::string official_basic_type_from_preset_name(const std::string& preset_name)
{
    if (preset_name.find(std::string(kDecomposeBambuPresetPrefix) + kDecomposePlaBasicType) != std::string::npos) return kDecomposePlaBasicType;
    if (preset_name.find(std::string(kDecomposeBambuPresetPrefix) + kDecomposePetgBasicType) != std::string::npos) return kDecomposePetgBasicType;
    return {};
}

// filament_type_for_color_decompose(): an official Bambu Lab basic preset is
// "PLA Basic" or "PETG Basic", any other its filament type, "PLA" without one.
std::string filament_type_for_color_decompose(const Slic3r::Preset* preset)
{
    if (preset == nullptr) {
        return kDecomposePlaShortType;
    }
    // get_filament_type() is not const; the bundle's preset stays as it is.
    Slic3r::DynamicPrintConfig config = preset->config;
    std::string display_type;
    std::string ft = config.get_filament_type(display_type);
    const std::string basic = official_basic_type_from_preset_name(preset->name);
    if (!basic.empty()) {
        ft = basic;
    }
    if (ft.empty()) {
        ft = kDecomposePlaShortType;
    }
    return ft;
}

// find_existing_decompose_component(): the filament (from 1 among all) of the
// project that already is the base colour, -1 for none.
int find_existing_decompose_component(const Slic3r::PresetBundle& bundle, const DecomposeOfficialComponent& component,
                                      const std::vector<std::string>& physical_colors, const std::vector<std::size_t>& physical_config_indices,
                                      const std::size_t source_config_idx)
{
    const auto* filament_id_opt = project_strings(bundle, "filament_id");
    const auto* type_opt = project_strings(bundle, "filament_type");
    const std::size_t num_physical = physical_colors.size();
    const std::string& printer_filament_id = component.filament_id;
    const std::string expected_basic_type = printer_filament_id == kDecomposePetgFilamentId ? kDecomposePetgBasicType
        : printer_filament_id == kDecomposePlaFilamentId                                     ? kDecomposePlaBasicType
                                                                                            : "";
    const std::string expected_short_type = expected_basic_type == kDecomposePetgBasicType ? kDecomposePetgShortType
        : expected_basic_type == kDecomposePlaBasicType                                     ? kDecomposePlaShortType
                                                                                            : "";
    const std::string expected_preset_part = expected_basic_type.empty() ? "" : std::string(kDecomposeBambuPresetPrefix) + expected_basic_type;
    for (std::size_t i = 0; i < num_physical && i < physical_config_indices.size(); ++i) {
        const std::size_t config_idx = physical_config_indices[i];
        const std::string slot_color = decompose_normalize_color_hex(physical_colors[i]);
        const std::string slot_filament_id =
            filament_id_opt != nullptr && config_idx < filament_id_opt->values.size() ? filament_id_opt->values[config_idx] : "";
        const std::string slot_type = type_opt != nullptr && config_idx < type_opt->values.size() ? type_opt->values[config_idx] : "";
        const std::string preset_name = config_idx < bundle.filament_presets.size() ? bundle.filament_presets[config_idx] : "";
        if (config_idx == source_config_idx || slot_color != component.color_hex) {
            continue;
        }
        if (!component.filament_id.empty() && slot_filament_id == component.filament_id) {
            return static_cast<int>(config_idx + 1);
        }
        if (!expected_basic_type.empty() && (slot_type == expected_basic_type || slot_type == expected_short_type)) {
            return static_cast<int>(config_idx + 1);
        }
        if (!expected_preset_part.empty() && preset_name.find(expected_preset_part) != std::string::npos) {
            return static_cast<int>(config_idx + 1);
        }
        const bool has_material_hint = !slot_filament_id.empty() || !slot_type.empty() || !preset_name.empty();
        if (!expected_basic_type.empty() && has_material_hint) {
            continue;
        }
        return static_cast<int>(config_idx + 1);
    }
    return -1;
}

// The inputs of Sidebar::decompose_filament_color()
struct DecomposeSource {
    std::vector<std::string> colors;
    std::vector<std::string> types;
    std::vector<std::size_t> config_indices;
    std::size_t source_config_idx{std::size_t(-1)};
    std::size_t source_physical_idx{std::size_t(-1)};
};

// prepare_decompose_mixed_result(): the mix of a result, each base colour the
// project lacks a component of 0 that the sidebar's OK fills.
void prepare_decompose_mixed_result(const Slic3r::PresetBundle& bundle, const DecomposeSource& source, ColorDecomposeResult& result)
{
    result.mixable = false;
    result.mix = {};
    result.missing.clear();
    if (result.components.size() < 2) {
        return;
    }
    const bool standard_mode = result.mode == ColorDecomposeMode::cmyw || result.mode == ColorDecomposeMode::rybw;
    std::string basic_type;
    std::string preset_name;
    if (standard_mode) {
        basic_type = decompose_basic_type_from_source(bundle, source.source_config_idx, source.source_physical_idx, source.types);
        preset_name = find_decompose_standard_preset_name(bundle, source.source_config_idx, basic_type);
    }
    MixedFilament mix;
    std::vector<DecomposeMissingComponent> missing;
    for (const DecomposeComponent& comp : result.components) {
        mix.ratios.push_back(comp.ratio);
        if (!standard_mode) {
            if (comp.filament <= 0) {
                return;
            }
            const std::size_t physical_idx = static_cast<std::size_t>(comp.filament - 1);
            if (physical_idx >= source.config_indices.size()) {
                return;
            }
            mix.components.push_back(static_cast<int>(source.config_indices[physical_idx] + 1));
            continue;
        }
        if (comp.base == DecomposeBaseColor::none) {
            return;
        }
        const DecomposeOfficialComponent official = lookup_decompose_official_component(basic_type, comp.base, comp.color);
        const int existing_idx = find_existing_decompose_component(bundle, official, source.colors, source.config_indices, source.source_config_idx);
        if (existing_idx > 0) {
            mix.components.push_back(existing_idx);
            continue;
        }
        DecomposeMissingComponent missing_comp;
        missing_comp.component = mix.components.size();
        missing_comp.color = official.color_hex;
        missing_comp.preset = preset_name;
        missing_comp.base = comp.base;
        missing_comp.basic_type = basic_type;
        missing.push_back(std::move(missing_comp));
        mix.components.push_back(0);
    }
    if (mix.components.size() == mix.ratios.size() && mix.components.size() >= 2) {
        result.mixable = true;
        result.mix = std::move(mix);
        result.missing = std::move(missing);
    }
}

// count_decompose_new_physical_filaments()
std::size_t count_decompose_new_physical_filaments(const Slic3r::PresetBundle& bundle, const DecomposeSource& source,
                                                   const ColorDecomposeResult& result)
{
    if (result.mode != ColorDecomposeMode::cmyw && result.mode != ColorDecomposeMode::rybw) {
        return 0;
    }
    const std::string basic_type = decompose_basic_type_from_source(bundle, source.source_config_idx, source.source_physical_idx, source.types);
    std::size_t missing_count = 0;
    for (const DecomposeComponent& comp : result.components) {
        if (comp.base == DecomposeBaseColor::none) {
            continue;
        }
        const DecomposeOfficialComponent official = lookup_decompose_official_component(basic_type, comp.base, comp.color);
        if (find_existing_decompose_component(bundle, official, source.colors, source.config_indices, source.source_config_idx) <= 0) {
            ++missing_count;
        }
    }
    return missing_count;
}

// material_type_matches() of ColorDecomposeDialog.cpp
bool material_type_matches(const std::string& a, const std::string& b)
{
    if (a.empty() || b.empty()) {
        return false;
    }
    return a == b || a == b + " Basic" || b == a + " Basic";
}

// The ColorDecomposeDialog constructor's m_preferred_type, then the type
// create_filament_selector() selects: the first of the project's types, then
// "PLA Basic" of the standard recommendations, that is the preferred one, or
// else the first one the list offers.
std::string default_preferred_type(const std::vector<std::string>& types, const int source)
{
    std::vector<std::string> project_types;
    for (const std::string& t : types) {
        if (std::find(project_types.begin(), project_types.end(), t) == project_types.end()) {
            project_types.push_back(t);
        }
    }
    std::string preferred;
    if (source >= 0 && static_cast<std::size_t>(source) < types.size()) {
        preferred = types[std::size_t(source)];
    } else if (!project_types.empty()) {
        preferred = project_types.front();
    }
    if (std::find(project_types.begin(), project_types.end(), preferred) != project_types.end() || preferred == kDecomposePlaBasicType) {
        return preferred;
    }
    return project_types.empty() ? std::string(kDecomposePlaBasicType) : project_types.front();
}

// try_build_single_base_result(): a target that is one of PLA Basic's
// standard base colours is that base colour alone.
bool try_build_single_base_result(const ColorDecomposeMode mode, const std::string& preferred_type, const std::string& target,
                                  ColorDecomposeResult& out)
{
    if (mode != ColorDecomposeMode::cmyw && mode != ColorDecomposeMode::rybw) {
        return false;
    }
    if (preferred_type != kDecomposePlaBasicType) {
        return false;
    }
    static const DecomposeBaseColor cmyw_bases[] = {DecomposeBaseColor::cyan, DecomposeBaseColor::magenta, DecomposeBaseColor::yellow,
                                                     DecomposeBaseColor::white};
    static const DecomposeBaseColor rybw_bases[] = {DecomposeBaseColor::red, DecomposeBaseColor::yellow, DecomposeBaseColor::blue,
                                                     DecomposeBaseColor::white};
    const DecomposeBaseColor* bases = mode == ColorDecomposeMode::cmyw ? cmyw_bases : rybw_bases;
    const std::string target_hex = decompose_normalize_color_hex(target);
    for (std::size_t i = 0; i < 4; ++i) {
        const DecomposeBaseColor base = bases[i];
        const DecomposeOfficialComponent official = lookup_decompose_official_component(preferred_type, base, hex_of(pure_color_for_base(base)));
        if (decompose_normalize_color_hex(official.color_hex) != target_hex) {
            continue;
        }
        out = ColorDecomposeResult{};
        out.mode = mode;
        out.matched_color = colour_or(official.color_hex, target);
        DecomposeComponent comp;
        comp.color = out.matched_color;
        comp.ratio = 100;
        comp.filament = -1;
        comp.base = base;
        out.components.push_back(comp);
        return true;
    }
    return false;
}

// compute_decomposition(): the result of each mode for the preferred type.
std::vector<ColorDecomposeResult> compute_decomposition(const ColorDecomposition& dialog)
{
    const std::string& target = dialog.target;
    const std::string& preferred = dialog.preferred_type;
    std::vector<ColorDecomposeResult> results(3);

    std::vector<Slic3r::ColorDecomposePhysicalFilament> physical_filaments;
    physical_filaments.reserve(dialog.colors.size());
    for (std::size_t i = 0; i < dialog.colors.size(); ++i) {
        if (dialog.source >= 0 && i == static_cast<std::size_t>(dialog.source)) {
            continue;
        }
        Slic3r::ColorDecomposePhysicalFilament filament;
        filament.color_hex = dialog.colors[i];
        filament.name = i < dialog.names.size() ? dialog.names[i] : "";
        filament.type = i < dialog.types.size() ? dialog.types[i] : "";
        filament.filament_index = static_cast<unsigned int>(i + 1);
        physical_filaments.push_back(std::move(filament));
    }
    const ColorDecomposeRgb target_rgb = rgb_of(target);

    const auto material_recipe = Slic3r::recommend_from_physical_filaments(target_rgb, physical_filaments, preferred);
    if (material_recipe.valid) {
        results[0] = to_dialog_result(material_recipe, target);
    } else {
        std::vector<DecomposeComponent> components;
        for (std::size_t i = 0; i < std::min<std::size_t>(2, physical_filaments.size()); ++i) {
            DecomposeComponent comp;
            comp.color = colour_or(physical_filaments[i].color_hex, hex_of(BLACK));
            comp.ratio = 50;
            comp.filament = static_cast<int>(physical_filaments[i].filament_index);
            components.push_back(comp);
        }
        if (components.empty()) {
            components.push_back({target, 100, -1, DecomposeBaseColor::none});
        } else if (components.size() == 1) {
            components.front().ratio = 100;
        }
        results[0] = fallback_result(ColorDecomposeMode::material_list, std::move(components), target);
    }

    const auto standard = [&](const ColorDecomposeMode mode, const ColorDecomposeRecipeMode recipe_mode, const ColorDecomposeRgb& first,
                              const DecomposeBaseColor first_base, const ColorDecomposeRgb& second, const DecomposeBaseColor second_base) {
        ColorDecomposeResult single_base;
        if (try_build_single_base_result(mode, preferred, target, single_base)) {
            return single_base;
        }
        const auto recipe = Slic3r::lookup_standard_recipe(target_rgb, recipe_mode, preferred);
        if (recipe.valid) {
            return to_dialog_result(recipe, target);
        }
        return fallback_result(mode, {{hex_of(first), 50, -1, first_base}, {hex_of(second), 50, -1, second_base}}, target);
    };
    results[1] = standard(ColorDecomposeMode::cmyw, ColorDecomposeRecipeMode::CMYW, CMYW_YELLOW, DecomposeBaseColor::yellow, CMYW_CYAN,
                          DecomposeBaseColor::cyan);
    results[2] = standard(ColorDecomposeMode::rybw, ColorDecomposeRecipeMode::RYBW, RYBW_YELLOW, DecomposeBaseColor::yellow, RYBW_BLUE,
                          DecomposeBaseColor::blue);
    return results;
}

} // namespace

ColorDecomposition decompose_color(const std::int64_t slot, const std::string& target, const std::string& preferred_type)
{
    ColorDecomposition dialog;
    const std::lock_guard<std::mutex> engine_lock(detail::engine().mutex);
    if (detail::engine().bundle == nullptr) {
        dialog.message = "OrcaSlicer profiles are not loaded";
        return dialog;
    }
    try {
        Slic3r::PresetBundle& bundle = *detail::engine().bundle;
        detail::follow_config(detail::engine());
        // Sidebar::decompose_filament_color(): the slot's colour, the physical
        // filaments, and the types the dialog goes by.
        const auto* colours_opt = bundle.project_config.option<Slic3r::ConfigOptionStrings>("filament_colour");
        std::string colour = target;
        if (colour.empty()) {
            if (slot < 0 || colours_opt == nullptr || std::size_t(slot) >= colours_opt->values.size()) {
                dialog.status = SceneStatus::profile_not_found;
                dialog.message = "No such filament";
                return dialog;
            }
            colour = colours_opt->values[std::size_t(slot)];
        }
        dialog.target = colour_or(decompose_normalize_color_hex(colour), "#000000");

        const detail::PhysicalFilaments physical = detail::physical_filaments(bundle);
        DecomposeSource source;
        source.colors = physical.colors;
        source.config_indices = physical.slots;
        dialog.colors = physical.colors;
        dialog.names = physical.names;
        for (const std::size_t ci : physical.slots) {
            const Slic3r::Preset* preset = ci < bundle.filament_presets.size() ? bundle.filaments.find_preset(bundle.filament_presets[ci]) : nullptr;
            dialog.types.push_back(filament_type_for_color_decompose(preset));
            dialog.official.push_back(ci < bundle.filament_presets.size() &&
                                      !official_basic_type_from_preset_name(bundle.filament_presets[ci]).empty());
        }
        source.types = dialog.types;
        if (slot >= 0) {
            source.source_config_idx = std::size_t(slot);
            for (std::size_t i = 0; i < physical.slots.size(); ++i) {
                if (physical.slots[i] == std::size_t(slot)) {
                    source.source_physical_idx = i;
                    dialog.source = int(i);
                    break;
                }
            }
        }
        dialog.filament_count = bundle.filament_presets.size();
        dialog.preferred_type = preferred_type.empty() ? default_preferred_type(dialog.types, dialog.source) : preferred_type;
        dialog.results = compute_decomposition(dialog);
        for (ColorDecomposeResult& result : dialog.results) {
            result.new_physical = count_decompose_new_physical_filaments(bundle, source, result);
            prepare_decompose_mixed_result(bundle, source, result);
        }
        dialog.status = SceneStatus::success;
        return dialog;
    } catch (const std::exception& error) {
        dialog.status = SceneStatus::profile_not_found;
        dialog.message = error.what();
        return dialog;
    }
}

std::vector<StandardRecipe> standard_recipes(const std::vector<std::string>& colors, const ColorDecomposeMode mode)
{
    // apply_auto_standard_mix(): texture_recipe_mode() and DEFAULT_VIRTUAL_FILAMENT_BASIC_TYPE.
    const ColorDecomposeRecipeMode recipe_mode = mode == ColorDecomposeMode::cmyw ? ColorDecomposeRecipeMode::CMYW : ColorDecomposeRecipeMode::RYBW;
    std::vector<StandardRecipe> recipes;
    recipes.reserve(colors.size());
    for (const std::string& color : colors) {
        StandardRecipe recipe;
        ColorDecomposeRgb target_rgb;
        if (Slic3r::color_decompose_hex_to_rgb(color, target_rgb)) {
            const auto found = Slic3r::lookup_standard_recipe(target_rgb, recipe_mode, kDecomposePlaBasicType);
            recipe.valid = found.valid;
            recipe.matched_color = found.matched_color_hex;
            for (const auto& comp : found.components) {
                recipe.colors.push_back(comp.color_hex);
                recipe.ratios.push_back(comp.ratio);
            }
        }
        recipes.push_back(std::move(recipe));
    }
    return recipes;
}

} // namespace orcinus::orca

// Bambu Lab's official filament colours, which FilamentPickerDialog offers for
// the filament of a sidebar slot: EncodedFilament.cpp/.hpp of OrcaSlicer's GUI
// (FilamentColor, FilamentColorCodeQuery, FilamentColorCodes) without
// wxWidgets, and what PlaterPresetComboBox's clr_picker hands the dialog.

#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <exception>
#include <fstream>
#include <map>
#include <mutex>
#include <set>
#include <string>
#include <unordered_map>
#include <utility>
#include <vector>

#include <boost/algorithm/string/predicate.hpp>
#include <boost/filesystem/operations.hpp>

#include "engine_context.hpp"
#include "nlohmann/json.hpp"
#include "orca_engine_adapter.hpp"

#include "libslic3r/Preset.hpp"
#include "libslic3r/PresetBundle.hpp"
#include "libslic3r/Utils.hpp"

namespace orcinus::orca {

namespace {

// wxColour as EncodedFilament uses it: the bytes of a colour.
struct Colour {
    int red{0};
    int green{0};
    int blue{0};
    int alpha{255};

    bool operator==(const Colour& other) const { return red == other.red && green == other.green && blue == other.blue && alpha == other.alpha; }
};

// wxColour(const wxString&) of "#RRGGBB" (opaque) or "#RRGGBBAA"; IsOk() is false for anything else.
bool parse_colour(const std::string& text, Colour& colour)
{
    if ((text.size() != 7 && text.size() != 9) || text[0] != '#' ||
        !std::all_of(text.begin() + 1, text.end(), [](const char c) { return std::isxdigit(static_cast<unsigned char>(c)) != 0; })) {
        return false;
    }
    const auto byte = [&text](const std::size_t offset) { return std::stoi(text.substr(offset, 2), nullptr, 16); };
    colour = {byte(1), byte(3), byte(5), text.size() == 9 ? byte(7) : 255};
    return true;
}

// _ColourToString() of EncodedFilament.cpp: "#RRGGBBAA".
std::string colour_string(const Colour& colour)
{
    char text[10];
    std::snprintf(text, sizeof(text), "#%02X%02X%02X%02X", colour.red, colour.green, colour.blue, colour.alpha);
    return text;
}

// ColourHSV
struct ColourHSV {
    double h, s, v;
};

ColourHSV wxColourToHSV(const Colour& c)
{
    double r = c.red / 255.0;
    double g = c.green / 255.0;
    double b = c.blue / 255.0;

    double maxc = std::max({ r, g, b });
    double minc = std::min({ r, g, b });
    double delta = maxc - minc;

    double h = 0, s = 0, v = maxc;
    if (delta > 0.00001) {
        if (maxc == r) {
            h = 60.0 * (fmod(((g - b) / delta), 6.0));
        } else if (maxc == g) {
            h = 60.0 * (((b - r) / delta) + 2.0);
        } else {
            h = 60.0 * (((r - g) / delta) + 4.0);
        }

        if (h < 0) h += 360.0;
        s = delta / maxc;
    } else {
        h = 0;
        s = 0;
    }
    return { h, s, v };
}

// FilamentColorSorter
struct wxColorSorter {
    bool operator()(const Colour& lhs_it, const Colour& rhs_it) const noexcept {
        ColourHSV ha = wxColourToHSV(lhs_it);
        ColourHSV hb = wxColourToHSV(rhs_it);
        if (ha.h != hb.h) return ha.h < hb.h;
        if (ha.s != hb.s) return ha.s < hb.s;
        if (ha.v != hb.v) return ha.v < hb.v;
        if (lhs_it.alpha != rhs_it.alpha) return lhs_it.alpha < rhs_it.alpha;
        return false;
    }
};

struct FilamentColor {
    enum class ColorType : char {
        SINGLE_CLR = 0, // single color filament
        MULTI_CLR,  // multi-color filament
        GRADIENT_CLR,    // gradient filament
    };

    ColorType m_color_type = ColorType::SINGLE_CLR; // default to single color
    std::set<Colour, wxColorSorter> m_colors;

    std::size_t ColorCount() const noexcept { return m_colors.size(); }

    void EndSet(int ctype)
    {
        if (m_colors.size() < 2) {
            m_color_type = ColorType::SINGLE_CLR;
        } else {
            if (ctype == 0) {
                m_color_type = ColorType::GRADIENT_CLR;
            } else {
                m_color_type = ColorType::MULTI_CLR;
            }
        }
    }

    bool operator<(const FilamentColor& other) const {
        if (ColorCount() != other.ColorCount()) { return ColorCount() < other.ColorCount(); };
        if (m_color_type != other.m_color_type) { return m_color_type < other.m_color_type; }
        if (m_colors == other.m_colors) { return false;}

        // Compare colors in HSV format
        auto lhs_it = m_colors.begin();
        auto rhs_it = other.m_colors.begin();
        while ((lhs_it != m_colors.end())) {
            ColourHSV ha = wxColourToHSV(*lhs_it);
            ColourHSV hb = wxColourToHSV(*rhs_it);
            if (ha.h != hb.h) return ha.h < hb.h;
            if (ha.s != hb.s) return ha.s < hb.s;
            if (ha.v != hb.v) return ha.v < hb.v;

            int lhs_alpha = lhs_it->alpha;
            int rhs_alpha = rhs_it->alpha;
            if (lhs_alpha != rhs_alpha) return lhs_alpha < rhs_alpha;

            lhs_it++;
            rhs_it++;
        }

        return false;
    }

    std::vector<std::string> colour_strings() const
    {
        std::vector<std::string> colours;
        for (const Colour& colour : m_colors) {
            colours.push_back(colour_string(colour));
        }
        return colours;
    }
};

// A colour of the catalogue (FilamentColorCode): its code and names.
struct CatalogueEntry {
    std::string code;
    std::vector<std::pair<std::string, std::string>> names;
};

// Compare function for EncodedFilaColor
struct EncodedFilaColorEqual {
    bool operator()(const FilamentColor& lhs, const FilamentColor& rhs) const noexcept { return lhs < rhs; }
};
using FilamentColor2CodeMap = std::map<FilamentColor, CatalogueEntry, EncodedFilaColorEqual>;

// filament_color_codes_path(): a vendor installed from its preset cache
// (<vendor>.opc) has no system/BBL directory in the data dir, so fall back to
// the copy shipped with the app.
std::string filament_color_codes_path()
{
    const std::string relative_path = "/BBL/filament/filaments_color_codes.json";
    const std::string installed = Slic3r::data_dir() + "/system" + relative_path;
    return boost::filesystem::exists(installed) ? installed : Slic3r::resources_dir() + "/profiles" + relative_path;
}

// BBLPrinterAgent::bambu_filament_id(): Bambu's own catalogue id of an
// Orca filament id (resources/printers/bambu_filament_ids.json), the id
// itself when it has none.
std::string bambu_filament_id(const std::string& orca_filament_id)
{
    static const std::unordered_map<std::string, std::string> to_bambu = [] {
        std::unordered_map<std::string, std::string> map;
        try {
            std::ifstream file(Slic3r::resources_dir() + "/printers/bambu_filament_ids.json");
            if (!file.is_open()) {
                return map;
            }
            nlohmann::json doc;
            file >> doc;
            for (const auto& [orca_id, row] : doc.at("filaments").items()) {
                map.emplace(orca_id, row.at("bambu_id").get<std::string>());
            }
        } catch (const std::exception&) {
            map.clear();
        }
        return map;
    }();
    const auto it = to_bambu.find(orca_filament_id);
    return it != to_bambu.end() ? it->second : orca_filament_id;
}

// FilamentColorCodeQuery::LoadFromLocal() and GetFilaInfoMap() for one id: the
// colours of the catalogue whose fila_id is fila_id, or failing that its
// Bambu id; an entry whose colours equal an earlier one's is left out, as
// std::map::emplace() leaves it.
FilamentColor2CodeMap load_color_codes(const std::string& fila_id)
{
    std::map<std::string, FilamentColor2CodeMap> fila_id2colors_map;
    std::ifstream json_file(filament_color_codes_path());
    try {
        if (json_file.is_open()) {
            const nlohmann::json json_content = nlohmann::json::parse(json_file);
            if (!json_content.contains("data")) {
                return {};
            }
            for (const auto& json_data_item : json_content["data"]) {
                const std::string fila_id_item = json_data_item.contains("fila_id") ? json_data_item["fila_id"].get<std::string>() : std::string();
                const std::string fila_color_code = json_data_item.contains("fila_color_code") ? json_data_item["fila_color_code"].get<std::string>() : std::string();

                FilamentColor fila_color;
                if (json_data_item.contains("fila_color")) {
                    for (const auto& color_str : json_data_item["fila_color"].get<std::vector<std::string>>()) {
                        Colour colour;
                        if (color_str.size() > 3 /* Skip the value like "#0"*/ && parse_colour(color_str, colour)) {
                            fila_color.m_colors.insert(colour);
                        }
                    }
                }
                if (fila_color.m_colors.empty()) {
                    continue; // Skip if no colors are defined
                }

                const std::string fila_color_type = json_data_item.contains("fila_color_type") ? json_data_item["fila_color_type"].get<std::string>() : std::string();
                if (fila_color_type == "\xE5\x8D\x95\xE8\x89\xB2") { // 单色
                    fila_color.m_color_type = FilamentColor::ColorType::SINGLE_CLR;
                } else if (fila_color_type == "\xE5\xA4\x9A\xE6\x8B\xBC\xE8\x89\xB2") { // 多拼色
                    fila_color.m_color_type = FilamentColor::ColorType::MULTI_CLR;
                } else if (fila_color_type == "\xE6\xB8\x90\xE5\x8F\x98\xE8\x89\xB2") { // 渐变色
                    fila_color.m_color_type = FilamentColor::ColorType::GRADIENT_CLR;
                }

                CatalogueEntry entry;
                entry.code = fila_color_code;
                if (json_data_item.contains("fila_color_name")) {
                    for (const auto& color_name_item : json_data_item["fila_color_name"].items()) {
                        entry.names.emplace_back(color_name_item.key(), color_name_item.value().get<std::string>());
                    }
                }
                // CreateFilaCode() and FilamentColorCodes::AddColorCode()
                fila_id2colors_map[fila_id_item].emplace(std::move(fila_color), std::move(entry));
            }
        }
    } catch (const std::exception&) {
        return {};
    }
    // The color codes are keyed by Bambu's filament ids. Callers holding Orca's id only get it
    // translated when the Bambu agent is live, so translate here for every other agent.
    auto iter = fila_id2colors_map.find(fila_id);
    if (iter == fila_id2colors_map.end()) {
        iter = fila_id2colors_map.find(bambu_filament_id(fila_id));
    }
    return iter != fila_id2colors_map.end() ? std::move(iter->second) : FilamentColor2CodeMap{};
}

// PlaterPresetComboBox::get_cur_color_info(): the slot's colours of
// filament_multi_colour and whether filament_colour_type makes them a gradient.
FilamentColor current_color_info(const Slic3r::DynamicPrintConfig& config, const std::size_t index)
{
    const auto* multi_colour = config.option<Slic3r::ConfigOptionStrings>("filament_multi_colour");
    const auto* colour_type = config.option<Slic3r::ConfigOptionStrings>("filament_colour_type");
    if (multi_colour == nullptr || colour_type == nullptr || index >= multi_colour->values.size() || index >= colour_type->values.size()) {
        return FilamentColor();
    }
    FilamentColor fila_color;
    for (const std::string& color_str : Slic3r::split_string(multi_colour->values[index], ' ')) {
        Colour colour;
        if (!color_str.empty() && parse_colour(color_str, colour)) {
            fila_color.m_colors.insert(colour);
        }
    }
    fila_color.EndSet(colour_type->values[index] == "0" ? 0 : 1);
    return fila_color;
}

}  // namespace

FilamentColorCodes filament_color_codes(const std::int64_t filament_index)
{
    FilamentColorCodes result;
    const std::lock_guard<std::mutex> engine_lock(detail::engine().mutex);
    if (detail::engine().bundle == nullptr) {
        result.message = "OrcaSlicer profiles are not loaded";
        return result;
    }
    try {
        Slic3r::PresetBundle& bundle = *detail::engine().bundle;
        detail::follow_config(detail::engine());
        if (filament_index < 0 || std::size_t(filament_index) >= bundle.filament_presets.size()) {
            result.status = SceneStatus::profile_not_found;
            result.message = "No filament " + std::to_string(filament_index);
            return result;
        }
        const std::size_t index = std::size_t(filament_index);
        // The combo box's value, PlaterPresetComboBox::get_preset_name(), without
        // the modified mark: the preset's alias, or its name.
        const std::string& preset_name = bundle.filament_presets[index];
        const Slic3r::Preset* selected_preset = bundle.filaments.find_preset(preset_name);
        result.filament_type = Slic3r::Preset::remove_suffix_modified(selected_preset != nullptr ? selected_preset->label(false) : preset_name);
        // Check if it's an official filament
        result.official = boost::algorithm::starts_with(result.filament_type, "Bambu");

        const FilamentColor fila_color = current_color_info(bundle.project_config, index);
        result.current_colors = fila_color.colour_strings();
        result.current_type = int(fila_color.m_color_type);
        if (!result.official) {
            result.status = SceneStatus::success;
            return result;
        }

        // Get filament_id from filament_presets: the "GFA00" fallback is already Bambu's.
        const std::string fila_id = selected_preset != nullptr ? bambu_filament_id(selected_preset->filament_id) : "GFA00";
        const FilamentColor2CodeMap color_map = load_color_codes(fila_id);
        for (const auto& [color, entry] : color_map) {
            FilamentColorCode& code = result.codes.emplace_back();
            code.code = entry.code;
            code.colors = color.colour_strings();
            code.type = int(color.m_color_type);
            for (const auto& [language, name] : entry.names) {
                code.name_languages.push_back(language);
                code.names.push_back(name);
            }
            // FilamentColorCodes::GetColorCode() of the slot's colours.
            if (!(color < fila_color) && !(fila_color < color)) {
                result.current_code = std::int64_t(result.codes.size() - 1);
            }
        }
        result.status = SceneStatus::success;
    } catch (const std::exception& error) {
        result.status = SceneStatus::profile_not_found;
        result.message = error.what();
    }
    return result;
}

}  // namespace orcinus::orca

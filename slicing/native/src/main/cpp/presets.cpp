#include "orca_engine_adapter.hpp"

// The presets of OrcaSlicer's sidebar and its Setup Wizard.

#include <algorithm>
#include <cctype>
#include <functional>
#include <iomanip>
#include <map>
#include <set>
#include <sstream>
#include <unordered_set>
#include <boost/algorithm/string/join.hpp>
#include <boost/algorithm/string/predicate.hpp>
#include <boost/algorithm/string/split.hpp>
#include <boost/algorithm/string/classification.hpp>
#include <boost/filesystem.hpp>
#include <boost/nowide/fstream.hpp>
#include <nlohmann/json.hpp>

#include "engine_context.hpp"
#include "libslic3r/AppConfig.hpp"
#include "libslic3r/FilamentMixer.hpp"
#include "libslic3r/LocalesUtils.hpp"
#include "libslic3r/Preset.hpp"
#include "libslic3r/PresetBundle.hpp"
#include "libslic3r/Utils.hpp"
#include "mixed_filaments.hpp"
#include "settings_tab.hpp"
#include "setup_catalog.hpp"
#include "tab_printer.hpp"

namespace orcinus::orca {

using detail::engine;
using detail::follow_config;
using detail::save_config;

namespace {

using VendorMap = Slic3r::AppConfig::VendorMap;

// The Setup Wizard's printers and filaments, read once per process.
std::unique_ptr<setup::Catalog> catalog;

const setup::Catalog& setup_catalog()
{
    if (catalog == nullptr) {
        catalog = std::make_unique<setup::Catalog>(setup::load(Slic3r::data_dir(), Slic3r::resources_dir()));
    }
    return *catalog;
}

const setup::Model* find_setup_model(const setup::Catalog& data, const std::string& model_id)
{
    const auto model = std::find_if(data.models.begin(), data.models.end(), [&model_id](const setup::Model& candidate) {
        return candidate.model == model_id;
    });
    return model == data.models.end() ? nullptr : &*model;
}

// get_diameter_string() of the sidebar (Plater.cpp): "0.4", "0.25".
std::string diameter_string(const float diameter)
{
    std::ostringstream stream;
    stream << std::fixed << std::setprecision(2) << diameter;
    std::string text = stream.str();
    if (text.find('.') != std::string::npos) {
        text.erase(text.find_last_not_of('0') + 1);
        if (text.back() == '.') {
            text += '0';
        }
    }
    return text;
}

std::string bundle_name(Slic3r::PresetBundle& bundle, const Slic3r::Preset& preset)
{
    bundle.bundles.ReadLock();
    const auto found = bundle.bundles.m_bundles.find(preset.bundle_id);
    std::string name = found == bundle.bundles.m_bundles.end() ? std::string() : found->second.name;
    bundle.bundles.ReadUnlock();
    return name;
}

std::string lower(std::string text)
{
    std::transform(text.begin(), text.end(), text.begin(), [](const unsigned char c) { return static_cast<char>(std::tolower(c)); });
    return text;
}

struct ComboEntry {
    std::string label;
    std::string vendor;
    std::string type;
    std::string bundle;
    std::string color;
    // What choosing the entry selects when it is not the entry's own name: the
    // printer model of a system printer listed as "* <model>".
    std::string choice;
};

// PresetComboBox::get_bmp(preset): the colour square of a filament preset,
// which shows the edited preset for the selected one.
std::string filament_color(Slic3r::PresetCollection& collection, const Slic3r::Preset& preset)
{
    const Slic3r::Preset& preset2 = &collection.get_selected_preset() == &preset ? collection.get_edited_preset() : preset;
    const auto* color = preset2.config.option<Slic3r::ConfigOptionStrings>("default_filament_colour");
    return color == nullptr || color->values.empty() ? std::string() : color->values.front();
}

using ComboEntries = std::map<std::string, ComboEntry>;

// The order of "add_presets" in PlaterPresetComboBox::update(): sorted by the
// key, a non-empty key before an empty one, then by the name.
std::vector<ComboEntries::const_iterator> sorted_by(const ComboEntries& entries, const std::function<std::string(const ComboEntry&)>& key)
{
    std::vector<ComboEntries::const_iterator> list;
    for (auto entry = entries.begin(); entry != entries.end(); ++entry) {
        list.push_back(entry);
    }
    std::stable_sort(list.begin(), list.end(), [&key](const auto l, const auto r) {
        const std::string l_key = lower(key(l->second));
        const std::string r_key = lower(key(r->second));
        if (l_key.empty() != r_key.empty()) {
            return !l_key.empty();
        }
        return l_key != r_key ? l_key < r_key : l->first < r->first;
    });
    return list;
}

// The submenu of an entry: its text, and whether that is a msgid.
struct Subgroup {
    std::string text;
    bool msgid{false};
};

void append_items(std::vector<PresetItem>& items, const std::vector<ComboEntries::const_iterator>& list, const PresetGroup group,
                  const std::string& selected, const std::function<Subgroup(const ComboEntry&)>& subgroup)
{
    for (const auto entry : list) {
        PresetItem& item = items.emplace_back();
        item.name = entry->second.choice.empty() ? entry->first : entry->second.choice;
        item.label = entry->second.label;
        item.group = group;
        const Subgroup of = subgroup(entry->second);
        item.subgroup = of.text;
        item.subgroup_msgid = of.msgid;
        item.selected = entry->first == selected;
        item.color = entry->second.color;
    }
}

std::vector<ComboEntries::const_iterator> in_order(const ComboEntries& entries)
{
    std::vector<ComboEntries::const_iterator> list;
    for (auto entry = entries.begin(); entry != entries.end(); ++entry) {
        list.push_back(entry);
    }
    return list;
}

// add_presets() of PlaterPresetComboBox::update(): the filaments of "System
// presets" and "Unsupported presets" in the order of Bambu's own first, then
// by vendor and type.
void sort_filaments(std::vector<ComboEntries::const_iterator>& list)
{
    static const std::vector<std::string> filament_orders = {"Bambu PLA Basic", "Bambu PLA Matte", "Bambu PETG HF", "Bambu ABS", "Bambu PLA Silk", "Bambu PLA-CF",
                                                             "Bambu PLA Galaxy", "Bambu PLA Metal", "Bambu PLA Marble", "Bambu PETG-CF", "Bambu PETG Translucent", "Bambu ABS-GF"};
    static const std::vector<std::string> first_vendors = {"", "Bambu", "Generic"};
    static const std::vector<std::string> first_types = {"PLA", "PETG", "ABS", "TPU"};
    const auto position = [](const std::vector<std::string>& order, const std::string& value) {
        return std::find(order.begin(), order.end(), value) - order.begin();
    };
    std::stable_sort(list.begin(), list.end(), [&position](const auto l, const auto r) {
        if (const auto l_order = position(filament_orders, l->first), r_order = position(filament_orders, r->first); l_order != r_order) {
            return l_order < r_order;
        }
        if (const auto l_vendor = position(first_vendors, l->second.vendor), r_vendor = position(first_vendors, r->second.vendor); l_vendor != r_vendor) {
            return l_vendor < r_vendor;
        }
        if (const auto l_type = position(first_types, l->second.type), r_type = position(first_types, r->second.type); l_type != r_type) {
            return l_type < r_type;
        }
        return l->first < r->first;
    });
}

// PlaterPresetComboBox::update() for the printer or the first filament, with
// the Preferences' "Group user filament presets" (group_filament_presets) and
// "Show unsupported presets" (show_unsupported_presets).
std::vector<PresetItem> plater_combo_items(Slic3r::PresetBundle& bundle, const Slic3r::Preset::Type type)
{
    const bool is_filament = type == Slic3r::Preset::TYPE_FILAMENT;
    Slic3r::PresetCollection& collection = is_filament ? bundle.filaments : static_cast<Slic3r::PresetCollection&>(bundle.printers);
    if (is_filament && bundle.filament_presets.empty()) {
        return {};
    }

    ComboEntries project_presets;
    ComboEntries user_presets;
    ComboEntries bundle_presets;
    ComboEntries system_presets;
    ComboEntries unsupported_presets;
    std::unordered_set<std::string> system_printer_models;
    std::string selected_user_preset;
    std::string selected_bundle_preset;
    std::string selected_system_preset;

    const std::deque<Slic3r::Preset>& presets = collection.get_presets();
    for (size_t i = presets.front().is_visible ? 0 : collection.num_default_presets(); i < presets.size(); ++i) {
        Slic3r::Preset& preset = collection.preset(i, true);
        const bool is_selected = is_filament ? bundle.filament_presets.front() == preset.name : i == collection.get_selected_idx();
        if (!is_selected && !preset.is_visible) {
            continue;
        }
        if (is_selected && !preset.is_visible) {
            preset.is_visible = true;
        }

        std::string name = preset.name;
        ComboEntry entry{preset.label(false)};
        if (preset.is_from_bundle()) {
            entry.bundle = bundle_name(bundle, preset);
        }
        if (is_filament) {
            if (const auto* vendor = preset.config.option<Slic3r::ConfigOptionStrings>("filament_vendor"); vendor != nullptr && !vendor->values.empty()) {
                entry.vendor = vendor->values.front() == "Bambu Lab" ? "Bambu" : vendor->values.front();
            }
            if (const auto* filament_type = preset.config.option<Slic3r::ConfigOptionStrings>("filament_type"); filament_type != nullptr && !filament_type->values.empty()) {
                entry.type = filament_type->values.front();
            }
            entry.color = filament_color(collection, preset);
        }

        if (!preset.is_compatible) {
            // Unsupported presets, but not the templates.
            if (!boost::algorithm::ends_with(name, " template")) {
                unsupported_presets.emplace(name, entry);
            }
            continue;
        }
        if (preset.is_default || preset.is_system) {
            if (!is_filament) {
                // A system printer is listed once per printer model, which
                // choosing it selects.
                const std::string printer_model = preset.config.opt_string("printer_model");
                // ORCA: Make system printer presets display the dirty "*" prefix when edited.
                name = is_selected && preset.is_dirty ? Slic3r::Preset::suffix_modified() + printer_model : printer_model;
                entry.label = name;
                entry.choice = printer_model;
                if (system_printer_models.insert(printer_model).second) {
                    system_presets.emplace(name, entry);
                } else if (is_selected) {
                    const std::string alternate_name = preset.is_dirty ? printer_model : Slic3r::Preset::suffix_modified() + printer_model;
                    // Remove the old preset name if exists, and add the new one with the same name but with modified suffix if needed.
                    if (system_presets.erase(alternate_name)) {
                        system_presets.emplace(name, entry);
                    }
                }
            } else {
                system_presets.emplace(name, entry);
            }
            if (is_selected) {
                selected_system_preset = name;
            }
        } else if (preset.is_project_embedded) {
            project_presets.emplace(name, entry);
            if (is_selected) {
                selected_user_preset = name;
            }
        } else if (preset.is_from_bundle()) {
            bundle_presets.emplace(name, entry);
            if (is_selected) {
                selected_bundle_preset = name;
            }
        } else {
            user_presets.emplace(name, entry);
            if (is_selected) {
                selected_user_preset = name;
            }
        }
    }

    std::vector<PresetItem> items;
    const auto msgid = [](const std::string& text) { return [text](const ComboEntry&) { return Subgroup{text, true}; }; };
    // "Project-inside presets" in a "Project" submenu, as the map orders them.
    append_items(items, in_order(project_presets), PresetGroup::project, selected_user_preset, msgid("Project"));

    // "User presets": the user filaments grouped as the Preferences choose
    // ("0" all under "Custom", "2" by type, "3" by vendor, "Unspecified" for a
    // filament without one), the printers and ungrouped filaments by their label.
    const std::string grouping = is_filament ? engine().config->get("group_filament_presets") : std::string();
    if (grouping == "0") {
        append_items(items, in_order(user_presets), PresetGroup::user, selected_user_preset, msgid("Custom"));
    } else if (grouping == "2" || grouping == "3") {
        const auto key = [grouping](const ComboEntry& entry) { return grouping == "2" ? entry.type : entry.vendor; };
        append_items(items, sorted_by(user_presets, key), PresetGroup::user, selected_user_preset, [key](const ComboEntry& entry) {
            const std::string text = key(entry);
            return text.empty() ? Subgroup{"Unspecified", true} : Subgroup{text};
        });
    } else {
        append_items(items, sorted_by(user_presets, [](const ComboEntry& entry) { return entry.label; }), PresetGroup::user, selected_user_preset,
                     [](const ComboEntry&) { return Subgroup{}; });
    }
    append_items(items, sorted_by(bundle_presets, [](const ComboEntry& entry) { return entry.bundle; }), PresetGroup::bundle, selected_bundle_preset,
                 [](const ComboEntry& entry) { return Subgroup{entry.bundle}; });

    std::vector<ComboEntries::const_iterator> system_list = in_order(system_presets);
    if (is_filament) {
        sort_filaments(system_list);
    }
    append_items(items, system_list, PresetGroup::system, selected_system_preset, [](const ComboEntry& entry) { return Subgroup{entry.vendor}; });

    // "Unsupported presets" in an "Unsupported" submenu, which nothing is selected from.
    if (engine().config->get_bool("show_unsupported_presets")) {
        std::vector<ComboEntries::const_iterator> unsupported_list = in_order(unsupported_presets);
        if (is_filament) {
            sort_filaments(unsupported_list);
        }
        append_items(items, unsupported_list, PresetGroup::unsupported, {}, msgid("Unsupported"));
    }
    return items;
}

// TabPresetComboBox::update() of a tab: the visible presets compatible with
// the printer, and the selected one; the presets inside the project come
// first ("Project-inside presets").
std::vector<PresetItem> tab_combo_items(Slic3r::PresetBundle& bundle, Slic3r::PresetCollection& collection)
{
    ComboEntries project_presets;
    ComboEntries user_presets;
    ComboEntries bundle_presets;
    ComboEntries system_presets;
    std::string selected;

    const std::deque<Slic3r::Preset>& presets = collection.get_presets();
    const size_t idx_selected = collection.get_selected_idx();
    for (size_t i = presets.front().is_visible ? 0 : collection.num_default_presets(); i < presets.size(); ++i) {
        const Slic3r::Preset& preset = presets[i];
        if (!preset.is_visible || (!preset.is_compatible && i != idx_selected)) {
            continue;
        }
        if (i == idx_selected) {
            selected = preset.name;
        }
        // TabPresetComboBox::get_preset_name() with the label update_dirty() gives the selected preset.
        const Slic3r::Preset& shown = i == idx_selected ? collection.get_edited_preset() : preset;
        ComboEntry entry{shown.label(true)};
        if (collection.type() == Slic3r::Preset::TYPE_FILAMENT) {
            entry.color = filament_color(collection, preset);
        }
        if (preset.is_default || preset.is_system) {
            system_presets.emplace(preset.name, entry);
        } else if (preset.is_project_embedded) {
            project_presets.emplace(preset.name, entry);
        } else if (preset.is_from_bundle()) {
            entry.label = shown.label(false);
            entry.bundle = bundle_name(bundle, preset);
            bundle_presets.emplace(preset.name, entry);
        } else {
            user_presets.emplace(preset.name, entry);
        }
    }

    std::vector<PresetItem> items;
    const auto no_subgroup = [](const ComboEntry&) { return Subgroup{}; };
    append_items(items, in_order(project_presets), PresetGroup::project, selected, no_subgroup);
    append_items(items, in_order(user_presets), PresetGroup::user, selected, no_subgroup);
    append_items(items, in_order(bundle_presets), PresetGroup::bundle, selected, [](const ComboEntry& entry) { return Subgroup{entry.bundle}; });
    append_items(items, in_order(system_presets), PresetGroup::system, selected, no_subgroup);
    return items;
}

// Plater::get_curr_printer_model(): the system model of the selected printer,
// or of the preset it inherits from.
const Slic3r::VendorProfile::PrinterModel* current_printer_model(Slic3r::PresetBundle& bundle)
{
    const Slic3r::VendorProfile::PrinterModel* model = Slic3r::PresetUtils::system_printer_model(bundle.printers.get_selected_preset());
    if (model == nullptr) {
        if (const Slic3r::Preset* parent = bundle.printers.get_selected_preset_parent(); parent != nullptr) {
            model = Slic3r::PresetUtils::system_printer_model(*parent);
        }
    }
    return model;
}

// Sidebar::reset_bed_type_combox_choices(): the plate types of curr_bed_type
// the printer model supports, every one for a printer without a system model.
std::vector<Slic3r::BedType> printer_bed_types(Slic3r::PresetBundle& bundle)
{
    std::vector<Slic3r::BedType> types;
    const Slic3r::VendorProfile::PrinterModel* pm = current_printer_model(bundle);
    const Slic3r::ConfigOptionDef* bed_type_def = Slic3r::print_config_def.get("curr_bed_type");
    int index = 0;
    for (const std::string& item : bed_type_def->enum_labels) {
        index++;
        if (pm != nullptr && std::find(pm->not_support_bed_types.begin(), pm->not_support_bed_types.end(), item) != pm->not_support_bed_types.end()) {
            continue;
        }
        types.emplace_back(Slic3r::BedType(index));  // BedType //btPC =1
    }
    return types;
}

// Plater::priv::on_select_bed_type(): the project prints on new_bed_type, which
// the app configuration remembers, also for the selected printer.
bool set_bed_type(Slic3r::PresetBundle& bundle, const Slic3r::BedType new_bed_type)
{
    Slic3r::DynamicPrintConfig& proj_config = bundle.project_config;
    const Slic3r::BedType old_bed_type = proj_config.opt_enum<Slic3r::BedType>("curr_bed_type");
    if (old_bed_type == new_bed_type) {
        return false;
    }
    proj_config.set_key_value("curr_bed_type", new Slic3r::ConfigOptionEnum<Slic3r::BedType>(new_bed_type));
    engine().config->set("curr_bed_type", std::to_string(int(new_bed_type)));
    const std::string printer = bundle.printers.get_selected_preset_name();
    // PresetBundle::export_selections() names the printer of its entry
    // ("machine"), by which AppConfig::load() reads the entry back. The bed type
    // of a printer whose selections were never exported yet (right after the
    // first-run wizard) would make an entry without it, and the next load would
    // throw and leave the whole configuration at its defaults.
    if (!engine().config->has_printer_setting(printer, PRESET_PRINTER_NAME)) {
        engine().config->set_printer_setting(printer, PRESET_PRINTER_NAME, printer);
    }
    engine().config->set_printer_setting(printer, "curr_bed_type", std::to_string(int(new_bed_type)));
    return true;
}

// Sidebar::update_all_preset_comboboxes() for another printer: a Bambu Lab
// printer, or one that supports several plate types, takes the plate type the
// app configuration remembers for it, or its default one; any other printer
// takes its default. set_bed_type_accord_combox() selects the first type of
// the combo box when the printer lacks that one.
void update_bed_type(Slic3r::PresetBundle& bundle)
{
    Slic3r::Preset& printer = bundle.printers.get_edited_preset();
    const Slic3r::DynamicPrintConfig& cfg = printer.config;
    Slic3r::BedType bed_type = printer.get_default_bed_type(&bundle);
    if (bundle.is_bbl_vendor() || cfg.opt_bool("support_multi_bed_types")) {
        const std::string str_bed_type = engine().config->get_printer_setting(bundle.printers.get_selected_preset_name(), "curr_bed_type");
        if (!str_bed_type.empty()) {
            int bed_type_value = atoi(str_bed_type.c_str());
            if (bed_type_value <= 0 || bed_type_value >= Slic3r::btCount) {
                bed_type_value = printer.get_default_bed_type(&bundle);
            }
            bed_type = Slic3r::BedType(bed_type_value);
        }
    }
    const std::vector<Slic3r::BedType> types = printer_bed_types(bundle);
    if (!types.empty() && std::find(types.begin(), types.end(), bed_type) == types.end()) {
        bed_type = types.front();
    }
    if (set_bed_type(bundle, bed_type)) {
        save_config(engine());
    }
}

// PresetBundle::export_selections(), after what the sidebar does first: a
// printer it shows anew takes its plate type (update_all_preset_comboboxes()
// runs from on_presets_changed()), so that the entry exported for the printer
// keeps the plate type remembered for it instead of the last printer's.
void export_selections(Slic3r::PresetBundle& bundle)
{
    const std::string printer = bundle.printers.get_selected_preset_name();
    if (engine().bed_type_printer != printer) {
        engine().bed_type_printer = printer;
        update_bed_type(bundle);
    }
    bundle.export_selections(*engine().config);
}

// MAIN_EXTRUDER_ID and DEPUTY_EXTRUDER_ID of DeviceCore/DevDefs.h: the roles
// a printer type's file names its tool heads by.
constexpr int MAIN_EXTRUDER_ID = 0;
constexpr int DEPUTY_EXTRUDER_ID = 1;

}  // namespace

namespace detail {

// DevPrinterConfigUtil::get_toolhead_display_name() of a nozzle: the name
// tool_head_display_names of the printer type's file
// (resources/printers/<type>.json, DevPrinterConfigUtil::get_value_from_config())
// gives the role in name_case, or the "Left Nozzle" / "Right Nozzle" Orca falls back to.
std::string toolhead_nozzle_name(const std::string& type_str, const int ext_id, const int name_case)
{
    std::string result;
    const std::string config_file = Slic3r::resources_dir() + "/printers/" + type_str + ".json";
    boost::nowide::ifstream json_file(config_file.c_str());
    try {
        nlohmann::json jj;
        if (json_file.is_open()) {
            json_file >> jj;
            if (jj.contains("00.00.00.00") && jj["00.00.00.00"].contains("tool_head_display_names")) {
                const nlohmann::json& names_json = jj["00.00.00.00"]["tool_head_display_names"];
                const std::string role_key = std::to_string(ext_id); // "0" or "1"
                // ToolHeadComponent::Nozzle
                if (names_json.contains(role_key) && names_json[role_key].contains("nozzle")) {
                    const nlohmann::json& arr = names_json[role_key]["nozzle"];
                    if (arr.is_array() && name_case < static_cast<int>(arr.size())) {
                        result = arr[name_case].get<std::string>();
                    }
                }
            }
        }
    } catch (...) {
        // there are file errors
    }
    // Orca: models that ship no tool_head_display_names (e.g. H2D/H2S) must still get distinct
    // per-extruder labels, so fall back to the previous programmatic Left/Right construction.
    if (result.empty()) {
        const std::string side = ext_id == DEPUTY_EXTRUDER_ID ? "Left" : "Right";
        result = side + " Nozzle";
        // ToolHeadNameCase::SentenceCase and LowerCase
        if (name_case == 1)
            result[side.size() + 1] = static_cast<char>(std::tolower(static_cast<unsigned char>(result[side.size() + 1])));
        else if (name_case == 2)
            std::transform(result.begin(), result.end(), result.begin(), [](unsigned char c) { return static_cast<char>(std::tolower(c)); });
    }
    return result;
}

}  // namespace detail

namespace {

// is_skip_high_flow_printer() of Plater.cpp
bool is_skip_high_flow_printer(const std::string& printer)
{
    static const std::set<std::string> invalidate_list = {
        "Bambu Lab X1E"
    };
    return invalidate_list.count(printer);
}

// Sidebar::priv::layout_printer() and Sidebar::update_presets() of the printer:
// the extruder cards the sidebar shows, as it fills them.
std::vector<ExtruderCard> extruder_cards(Slic3r::PresetBundle& preset_bundle)
{
    using namespace Slic3r;
    std::vector<ExtruderCard> cards;
    Preset& printer_preset = preset_bundle.printers.get_edited_preset();
    if (printer_preset.printer_technology() != ptFFF) {
        return cards;
    }

    // Update dual extrudes
    auto* nozzle_diameter = dynamic_cast<const ConfigOptionFloats*>(printer_preset.config.option("nozzle_diameter"));
    auto extruder_variants = printer_preset.config.option<ConfigOptionStrings>("extruder_variant_list");
    auto extruders_def = printer_preset.config.def()->get("extruder_type");
    auto extruders = printer_preset.config.option<ConfigOptionEnumsGeneric>("extruder_type");
    auto nozzle_volumes_def = preset_bundle.project_config.def()->get("nozzle_volume_type");
    auto nozzle_volumes = preset_bundle.project_config.option<ConfigOptionEnumsGeneric>("nozzle_volume_type");
    auto extruder_max_nozzle_count = printer_preset.config.option<ConfigOptionIntsNullable>("extruder_max_nozzle_count");
    if (nozzle_diameter == nullptr || extruder_variants == nullptr || extruders_def == nullptr || extruders == nullptr ||
        nozzle_volumes_def == nullptr || nozzle_volumes == nullptr) {
        return cards;
    }
    std::string printer_model = printer_preset.config.opt_string("printer_model");

    bool isBBL = preset_bundle.is_bbl_vendor();
    bool is_dual_extruder = extruder_variants->size() == 2;
    // layout_printer(..., isBBL && is_dual_extruder): the left and right cards.
    const bool isDual = isBBL && is_dual_extruder;

    auto diameters = preset_bundle.printers.diameters_of_selected_printer();
    auto diameter = printer_preset.config.opt_string("printer_variant");
    const bool has_flow_variant = preset_bundle.support_different_extruders();
    auto update_extruder_variant = [&](ExtruderCard& extruder, int index) {
        extruder.flow_types.clear();
        extruder.flow_labels.clear();
        extruder.flow_type = -1;
        // A profile may leave the per-extruder lists shorter than the nozzle count (they are
        // padded when the printer is loaded, but a hand-written preset need not be).
        if (index >= int(extruder_variants->values.size()) || index >= int(extruders->values.size()) ||
            index >= int(nozzle_volumes->values.size())) {
            extruder.flow_shown = false;
            return;
        }
        auto type = extruders_def->enum_labels[extruders->values[index]];
        int select = -1;
        for (size_t i = 0; i < nozzle_volumes_def->enum_labels.size(); ++i) {
            const int max_nozzle_count = extruder_max_nozzle_count == nullptr ? 1 : extruder_max_nozzle_count->get_at(index);
            // get_at falls back to the first entry when a profile defines no per-extruder value,
            // so extruders without an explicit sub-nozzle count never offer Hybrid. A nullable-int
            // nil is INT_MAX (> 1) and would otherwise falsely pass the gate, so exclude it too.
            if (boost::algorithm::contains(extruder_variants->values[index], type + " " + nozzle_volumes_def->enum_labels[i]) ||
                (max_nozzle_count > 1 && max_nozzle_count != ConfigOptionIntsNullable::nil_value() &&
                 nozzle_volumes_def->enum_keys_map->at(nozzle_volumes_def->enum_values[i]) == nvtHybrid)) {
                auto cur_volume_type = NozzleVolumeType(nozzle_volumes_def->enum_keys_map->at(nozzle_volumes_def->enum_values[i]));
                // Defensive: profiles restrict E3D to 0.4 / 0.6; keep it out elsewhere.
                if (cur_volume_type == NozzleVolumeType::nvtE3DHighFlow && diameter != "0.4" && diameter != "0.6")
                    continue;
                if (cur_volume_type == NozzleVolumeType::nvtHighFlow && (diameter == "0.2" ||
                    is_skip_high_flow_printer(printer_model)))
                    continue;
                // The client data is the enum value, not the label position: E3D High Flow is 5
                // but sits at position 4, and a position would write an invalid type.
                if (nozzle_volumes->values[index] == cur_volume_type)
                    select = int(extruder.flow_types.size());
                extruder.flow_types.push_back(int(cur_volume_type));
                extruder.flow_labels.push_back(nozzle_volumes_def->enum_labels[i]);
            }
        }
        if (select == -1)
            select = int(extruder.flow_types.size()) - 1;
        extruder.flow_type = select >= 0 ? extruder.flow_types[std::size_t(select)] : -1;
        // No flow variant for this printer or extruder: the diameter keeps the whole row.
        extruder.flow_shown = has_flow_variant && !extruder.flow_types.empty();
    };

    auto update_extruder_diameter = [&diameters, &nozzle_diameter, &diameter](int extruder_index, ExtruderCard& extruder) {
        extruder.diameters.clear();
        extruder.diameter.clear();
        if (extruder_index >= int(nozzle_diameter->values.size()))
            return;
        int select = -1;
        // ORCA get the actual nozzle diameter from printer config
        auto nozzle_dia = diameter_string(float(nozzle_diameter->values[extruder_index]));
        // Named variants such as "0.4HS" and "0.4 High Flow" share a physical diameter.
        // Retain the variant selection unless the diameter was customized.
        const bool keep_variant = diameter.substr(0, diameter.find_first_not_of("0123456789.")) == nozzle_dia &&
                                  std::find(diameters.begin(), diameters.end(), diameter) != diameters.end();
        const std::string& selected_variant = keep_variant ? diameter : nozzle_dia;
        // ORCA try to add nozzle diameter from config if list is empty. fixes blank nozzle combo box when preset has no alias
        if (!diameters.empty() && diameters[0].empty() && !nozzle_dia.empty()) {
            diameters[0] = nozzle_dia;
        }
        // Orca: Check if the actual nozzle diameter exists in the list, if not add it as a custom option
        if (std::find(diameters.begin(), diameters.end(), nozzle_dia) == diameters.end() && !nozzle_dia.empty()) {
            diameters.push_back(nozzle_dia);
        }
        for (size_t i = 0; i < diameters.size(); ++i) {
            if (diameters[i] == selected_variant)
                select = int(extruder.diameters.size());
            extruder.diameters.push_back(diameters[i]);
        }
        extruder.diameter = select >= 0 ? extruder.diameters[std::size_t(select)] : std::string();
    };

    // AMSCountPopupWindow::UpdateAMSCount(): a count the bundle has not set is none.
    const auto ams_count = [&preset_bundle](ExtruderCard& extruder, const std::size_t index) {
        if (index < preset_bundle.extruder_ams_counts.size()) {
            const std::map<int, int>& ams_map = preset_bundle.extruder_ams_counts[index];
            extruder.ams4 = ams_map.count(4) > 0 ? ams_map.at(4) : 0;
            extruder.ams1 = ams_map.count(1) > 0 ? ams_map.at(1) : 0;
        }
    };

    if (isDual) {
        // Update nozzle titles from printer config (e.g. "Main Nozzle" / "Auxiliary Nozzle" for N6)
        // UI left = DEPUTY_EXTRUDER_ID(1), UI right = MAIN_EXTRUDER_ID(0)
        std::string printer_type = printer_preset.get_printer_type(&preset_bundle);
        ExtruderCard& left_extruder = cards.emplace_back();
        left_extruder.extruder = 0;
        left_extruder.title = detail::toolhead_nozzle_name(printer_type, DEPUTY_EXTRUDER_ID);
        ExtruderCard& right_extruder = cards.emplace_back();
        right_extruder.extruder = 1;
        right_extruder.title = detail::toolhead_nozzle_name(printer_type, MAIN_EXTRUDER_ID);
        for (ExtruderCard& extruder : cards) {
            ams_count(extruder, std::size_t(extruder.extruder));
            update_extruder_variant(extruder, extruder.extruder);
            update_extruder_diameter(extruder.extruder, extruder);
        }
        return cards;
    }

    // Single nozzle & non ams: the card is shown when there are flow variants
    // to choose; with them, or with extruders of different diameters, a
    // printer that is not a Bambu Lab one and has several extruders lists one
    // row per tool, which the app does not show yet.
    int extruder_count = 0;
    const bool has_flow = printer_preset.config.support_different_extruders(extruder_count);
    const bool multi_extruder_rows = !isBBL && extruder_count > 1;
    if (!has_flow || multi_extruder_rows) {
        return cards;
    }
    // The card reads the nozzle out (label_nozzle_type's row of the app), and
    // its flow combo edits extruder 0.
    ExtruderCard& single_extruder = cards.emplace_back();
    single_extruder.title = "Nozzle";
    update_extruder_variant(single_extruder, 0);
    return cards;
}

PresetState preset_state(Slic3r::PresetBundle& bundle)
{
    PresetState state;
    state.status = SceneStatus::success;
    state.setup_required = !engine().config_existed || bundle.printers.only_default_printers();
    state.selection.printer = bundle.printers.get_selected_preset_name();
    state.selection.process = bundle.prints.get_selected_preset_name();
    state.selection.filament = bundle.filament_presets.empty() ? std::string() : bundle.filament_presets.front();
    // PresetBundle::filament_presets: every filament of the plate, as the
    // sidebar lists them, with the colour project_config keeps for each.
    state.selection.filaments = bundle.filament_presets;
    if (const auto* colors = bundle.project_config.option<Slic3r::ConfigOptionStrings>("filament_colour"); colors != nullptr) {
        state.filament_colors = colors->values;
    }
    state.filament_colors.resize(bundle.filament_presets.size());
    if (const auto* multi = bundle.project_config.option<Slic3r::ConfigOptionStrings>("filament_multi_colour"); multi != nullptr) {
        state.filament_multi_colors = multi->values;
    }
    if (const auto* types = bundle.project_config.option<Slic3r::ConfigOptionStrings>("filament_colour_type"); types != nullptr) {
        state.filament_colour_types = types->values;
    }
    for (const std::string& name : bundle.filament_presets) {
        const Slic3r::Preset* const filament = bundle.filaments.find_preset(name, false);
        const auto* const types = filament == nullptr ? nullptr : filament->config.option<Slic3r::ConfigOptionStrings>("filament_type");
        state.filament_types.push_back(types == nullptr || types->values.empty() ? std::string() : types->values.front());
        std::string displayed;
        if (filament != nullptr) {
            Slic3r::DynamicPrintConfig config = filament->config;
            config.get_filament_type(displayed);
        }
        state.filament_display_types.push_back(displayed);
    }
    state.physical_filaments = bundle.physical_filament_config_indices().size();
    state.mixed_filaments = detail::describe_mixed_filaments(bundle);
    state.printers = plater_combo_items(bundle, Slic3r::Preset::TYPE_PRINTER);
    state.filaments = plater_combo_items(bundle, Slic3r::Preset::TYPE_FILAMENT);
    state.processes = tab_combo_items(bundle, bundle.prints);
    state.tab_printers = tab_combo_items(bundle, bundle.printers);
    state.tab_filaments = tab_combo_items(bundle, bundle.filaments);

    // Sidebar::update_presets() for a printer with one extruder.
    const auto* nozzle_diameter = bundle.printers.get_edited_preset().config.option<Slic3r::ConfigOptionFloats>("nozzle_diameter");
    std::vector<std::string> diameters = bundle.printers.diameters_of_selected_printer();
    const std::string nozzle = nozzle_diameter == nullptr || nozzle_diameter->values.empty() ? std::string() : diameter_string(float(nozzle_diameter->values.front()));
    if (!diameters.empty() && diameters.front().empty() && !nozzle.empty()) {
        diameters.front() = nozzle;
    }
    if (!nozzle.empty() && std::find(diameters.begin(), diameters.end(), nozzle) == diameters.end()) {
        diameters.push_back(nozzle);
    }
    state.nozzle_diameters = std::move(diameters);
    state.nozzle_diameter = nozzle;

    // Sidebar::update_all_preset_comboboxes(): the project takes the plate type
    // of a printer the sidebar shows anew; a loaded project keeps its own.
    if (engine().bed_type_printer != state.selection.printer) {
        engine().bed_type_printer = state.selection.printer;
        update_bed_type(bundle);
    }
    // The plate types of the sidebar's combo box and PlateSettingsDialog, which
    // the sidebar shows for a Bambu Lab printer or one that supports several
    // (panel_printer_bed), and the dialog lets a Bambu Lab printer choose.
    const Slic3r::ConfigOptionDef* bed_type_def = Slic3r::print_config_def.get("curr_bed_type");
    const auto value_of = [bed_type_def](const Slic3r::BedType type) {
        const std::size_t index = std::size_t(type) - 1;
        return index < bed_type_def->enum_values.size() ? bed_type_def->enum_values[index] : std::string();
    };
    for (const Slic3r::BedType type : printer_bed_types(bundle)) {
        state.bed_type_values.push_back(value_of(type));
        state.bed_type_labels.push_back(bed_type_def->enum_labels[std::size_t(type) - 1]);
    }
    state.bed_type = value_of(bundle.project_config.opt_enum<Slic3r::BedType>("curr_bed_type"));
    state.bed_type_selectable = bundle.is_bbl_vendor() || bundle.printers.get_edited_preset().config.opt_bool("support_multi_bed_types");
    state.plate_bed_type_selectable = bundle.is_bbl_vendor();
    state.multi_material_buttons = bundle.printers.get_edited_preset().config.opt_bool("single_extruder_multi_material") || bundle.is_bbl_vendor();
    const auto* structure = bundle.printers.get_edited_preset().config.option<Slic3r::ConfigOptionEnum<Slic3r::PrinterStructure>>("printer_structure");
    state.i3_structure = structure != nullptr && structure->value == Slic3r::PrinterStructure::psI3;
    const auto* sequence = bundle.prints.get_edited_preset().config.option<Slic3r::ConfigOptionEnum<Slic3r::PrintSequence>>("print_sequence");
    state.sequential_print = sequence != nullptr && sequence->value == Slic3r::PrintSequence::ByObject;
    if (const auto* min_layer_height = bundle.printers.get_edited_preset().config.option<Slic3r::ConfigOptionFloats>("min_layer_height")) {
        state.min_layer_heights = min_layer_height->values;
    }
    const Slic3r::DynamicPrintConfig& printer = bundle.printers.get_edited_preset().config;
    // Sidebar::update_printer_thumbnail(): the cover of the model the printer
    // names, in the profiles of the vendor that has it.
    const std::string model_name = printer.opt_string("printer_model");
    for (const auto& [id, vendor] : bundle.vendors) {
        const bool has_model = std::any_of(vendor.models.begin(), vendor.models.end(), [&](const auto& model) { return model.name == model_name; });
        const boost::filesystem::path cover = boost::filesystem::path(Slic3r::resources_dir()) / "profiles" / vendor.id / (model_name + "_cover.png");
        if (has_model && boost::filesystem::exists(cover)) {
            state.printer_cover = cover.string();
            break;
        }
    }
    // Sidebar::update_presets(): label_nozzle_type of the first extruder.
    state.nozzle_type = "-";
    if (const auto* nozzle_type = printer.option<Slic3r::ConfigOptionEnumsGenericNullable>("nozzle_type"); nozzle_type != nullptr && !nozzle_type->values.empty()) {
        switch (static_cast<Slic3r::NozzleType>(nozzle_type->values.front())) {
        case Slic3r::ntHardenedSteel: state.nozzle_type = "Hardened Steel"; break;
        case Slic3r::ntStainlessSteel: state.nozzle_type = "Stainless Steel"; break;
        case Slic3r::ntTungstenCarbide: state.nozzle_type = "Tungsten Carbide"; break;
        case Slic3r::ntBrass: state.nozzle_type = "Brass"; break;
        default: break;
        }
    }
    state.extruder_count = bundle.get_printer_extruder_count();
    state.pellet_printer = printer.opt_bool("pellet_modded_printer");
    // The IDEX/IQEX mode icon of the plates and the process preset's mode.
    detail::describe_imex_modes(bundle, state);
    state.extruder_cards = extruder_cards(bundle);
    return state;
}

// Sidebar::priv::switch_diameter_to(): whether the edited printer already is
// the one of diameter, which it then keeps.
bool keeps_printer_for_diameter(Slic3r::PresetBundle& bundle, const std::string& diameter)
{
    // ORCA: Check if the selected diameter matches the current nozzle diameter in the config
    Slic3r::Preset& printer_preset = bundle.printers.get_edited_preset();
    auto* nozzle_diameter = dynamic_cast<const Slic3r::ConfigOptionFloats*>(printer_preset.config.option("nozzle_diameter"));
    // ORCA: the left/right combos of a BBL multi-nozzle printer set the nozzles apart without leaving
    // the preset (see switch_diameter), so there the preset is only kept while every nozzle matches.
    const bool nozzles_apart = nozzle_diameter && nozzle_diameter->size() > 1 && bundle.is_bbl_vendor() &&
        std::any_of(nozzle_diameter->values.begin(), nozzle_diameter->values.end(),
                    [&diameter](double value) { return diameter_string(float(value)) != diameter; });
    // The combo lists printer variants, and the variant of a mixed-nozzle machine ("0.4+0.6") is no
    // single extruder's diameter, so the preset's own variant answers first.
    const auto* variant_option = printer_preset.config.option<Slic3r::ConfigOptionString>("printer_variant");
    const std::string printer_variant = variant_option == nullptr ? std::string() : variant_option->value;
    if (printer_variant == diameter && !nozzles_apart) {
        return true;
    }
    // A named variant ("0.4 High Flow") shares its diameter with the standard profile, which selecting
    // the plain diameter switches back to, so only a preset naming no variant is kept by its diameter.
    if (printer_variant.empty() && nozzle_diameter && nozzle_diameter->size() > 0) {
        auto current_nozzle_dia = diameter_string(float(nozzle_diameter->values[0]));
        // If the selected diameter is the same as current nozzle, don't switch profiles
        if (current_nozzle_dia == diameter) {
            return true;
        }
    }
    return false;
}

// wxString::ToCDouble() of a combo box's text: the whole text is a number.
bool diameter_value(const std::string& text, double& value)
{
    if (text.empty()) {
        return false;
    }
    std::size_t end = 0;
    try {
        value = Slic3r::string_to_double_decimal_point(text, &end);
    } catch (...) {
        return false;
    }
    return end == text.size();
}

// Tab::select_preset() of the printer tab with the default preferences, whose
// "Remember printer configuration" selects the process and filament the
// printer last used (PresetBundle::update_selections) once the values the
// change moved are in the printer (apply_config_from_cache()).
void select_printer(Slic3r::PresetBundle& bundle, const std::string& name)
{
    bundle.printers.select_preset_by_name(name, false);
    bundle.update_compatible(Slic3r::PresetSelectCompatibleType::Always, Slic3r::PresetSelectCompatibleType::Always);
    detail::apply_tab_cache(PresetKind::printer);
    if (engine().config->get_bool("remember_printer_config")) {
        bundle.update_selections(*engine().config);
    }
}

// get_preferred_printer_model in GuideFrame::apply_config(): the first model of
// the vendor the wizard installs, or installs another nozzle diameter of, with
// that nozzle diameter. Reads the vendor profile without inserting an empty one.
std::string preferred_printer_model(const Slic3r::PresetBundle& bundle, const VendorMap& enabled_vendors, const VendorMap& old_enabled_vendors,
                                    const std::string& bundle_name, std::string& variant)
{
    const auto config = enabled_vendors.find(bundle_name);
    if (config == enabled_vendors.end()) {
        return {};
    }
    const auto printer_profile = bundle.vendors.find(bundle_name);
    for (const auto& [model_id, variants] : config->second) {
        if (variants.empty()) {
            continue;
        }
        variant = *variants.begin();
        if (variants.size() > 1) {
            if (printer_profile != bundle.vendors.end() && !printer_profile->second.models.empty()) {
                const auto& models = printer_profile->second.models;
                const auto printer_model = std::find_if(models.begin(), models.end(), [&id = model_id](const auto& model) { return model.id == id; });
                if (printer_model != models.end()) {
                    for (const auto& printer_variant : printer_model->variants) {
                        if (variants.count(printer_variant.name) > 0) {
                            variant = printer_variant.name;
                            break;
                        }
                    }
                }
            } else if (variant != Slic3r::PresetBundle::ORCA_DEFAULT_PRINTER_VARIANT
                       && variants.count(Slic3r::PresetBundle::ORCA_DEFAULT_PRINTER_VARIANT) > 0) {
                variant = Slic3r::PresetBundle::ORCA_DEFAULT_PRINTER_VARIANT;
            }
        }

        const auto config_old = old_enabled_vendors.find(bundle_name);
        if (config_old == old_enabled_vendors.end()) {
            return model_id;
        }
        const auto model_old = config_old->second.find(model_id);
        if (model_old == config_old->second.end()) {
            return model_id;
        }
        if (model_old->second != variants) {
            for (const std::string& added : variants) {
                if (model_old->second.count(added) == 0) {
                    variant = added;
                    return model_id;
                }
            }
        }
    }
    variant.clear();
    return {};
}

PresetState preset_failure(const SceneStatus status, std::string message)
{
    PresetState result;
    result.status = status;
    result.message = std::move(message);
    return result;
}

}  // namespace

PresetState describe_presets()
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        follow_config(engine());
        return preset_state(*engine().bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

namespace {

// The presets a tab edits.
Slic3r::PresetCollection& preset_collection(Slic3r::PresetBundle& bundle, const PresetKind kind)
{
    switch (kind) {
    case PresetKind::filament:
        return bundle.filaments;
    case PresetKind::printer:
        return bundle.printers;
    case PresetKind::print:
    default:
        return bundle.prints;
    }
}

// Tab::select_preset(): which tab's preset the choice changes.
PresetKind choice_kind(const PresetChoice choice)
{
    switch (choice) {
    case PresetChoice::filament:
    case PresetChoice::slot_filament:
    case PresetChoice::edit_filament:
        return PresetKind::filament;
    case PresetChoice::process:
        return PresetKind::print;
    case PresetChoice::printer:
    case PresetChoice::printer_model:
    case PresetChoice::nozzle_diameter:
    case PresetChoice::extruder_diameters:
    default:
        return PresetKind::printer;
    }
}

// PresetComboBox::update_ams_color() of a slot that takes a preset: the
// slot's colour is the preset's default colour, when it has one.
void take_default_colour(Slic3r::PresetBundle& bundle, const std::size_t index, const std::string& name)
{
    const Slic3r::Preset* preset = bundle.filaments.find_preset(name, false);
    const auto* defaults = preset == nullptr ? nullptr : preset->config.option<Slic3r::ConfigOptionStrings>("default_filament_colour");
    const std::string color = defaults == nullptr || defaults->values.empty() ? std::string() : defaults->values.front();
    if (color.empty()) {
        return;
    }
    auto* color_head = bundle.project_config.option<Slic3r::ConfigOptionStrings>("filament_colour", true);
    auto* color_type = bundle.project_config.option<Slic3r::ConfigOptionStrings>("filament_colour_type", true);
    auto* color_pack = bundle.project_config.option<Slic3r::ConfigOptionStrings>("filament_multi_colour", true);
    for (Slic3r::ConfigOptionStrings* option : {color_head, color_type, color_pack}) {
        if (option->values.size() <= index) {
            option->values.resize(index + 1);
        }
    }
    color_head->values[index] = color;
    color_type->values[index] = std::string();
    color_pack->values[index] = color;
}

// Sidebar::update_presets() of the filament tab's preset: the slot being
// edited takes it, or else the only slot, when the preset suits the printer.
void update_filament_slots(Slic3r::PresetBundle& bundle)
{
    const std::string& name = bundle.filaments.get_selected_preset_name();
    const int editing = engine().editing_filament;
    if (editing >= 0 && std::size_t(editing) < bundle.filament_presets.size()) {
        bundle.set_filament_preset(std::size_t(editing), name);
    } else if (bundle.filament_presets.size() == 1) {
        const Slic3r::Preset* preset = bundle.filaments.find_preset(name, false);
        if (preset != nullptr && preset->is_compatible) {
            bundle.set_filament_preset(0, name);
        }
    }
}

// Tab::select_preset(): the changes of a printer are never moved, and neither
// are the ones of a filament of another type (no_transfer).
bool no_transfer(Slic3r::PresetBundle& bundle, const PresetKind kind, const std::string& preset_name)
{
    if (kind == PresetKind::printer) {
        return true;
    }
    if (kind != PresetKind::filament || preset_name.empty()) {
        return false;
    }
    const Slic3r::Preset* to_be_selected = bundle.filaments.find_preset(preset_name, false, true);
    if (to_be_selected == nullptr) {
        return false;
    }
    const auto* cur_opt = dynamic_cast<const Slic3r::ConfigOptionStrings*>(bundle.filaments.get_edited_preset().config.option("filament_type"));
    const auto* to_select_opt = dynamic_cast<const Slic3r::ConfigOptionStrings*>(to_be_selected->config.option("filament_type"));
    std::string current_type, to_select_type;
    if (cur_opt && (cur_opt->values.size() > 0)) {
        current_type = cur_opt->values[0];
    }
    if (to_select_opt && (to_select_opt->values.size() > 0)) {
        to_select_type = to_select_opt->values[0];
    }
    return current_type != to_select_type;
}

// A dialog of Tab::select_preset(): may_discard_current_dirty_preset() for the
// preset being left, or for one that depends on it (the dependent collection).
struct ChangesQuestion {
    PresetKind kind{PresetKind::print};
    bool dependent{false};
    // is_compatible_with_printer() or is_compatible_with_print() of a
    // dependent preset with the one that is selected: it keeps its changes.
    bool new_preset_compatible{true};
    // UnsavedChangesDialog's Transfer button.
    bool can_transfer{false};
    // The printer that is selected has other extruder variants
    // (no_transfer_variant), whose values a Transfer leaves behind.
    bool no_transfer_variant{false};
};

// Tab::select_preset(): the presets whose unsaved changes the user is asked
// about, in the order of the dialogs: the edited preset (current_dirty), then
// for a process the filament, for a printer the process and the filament,
// whether the new preset suits them or not.
std::vector<ChangesQuestion> changes_questions(Slic3r::PresetBundle& bundle, const PresetKind kind, const std::string& preset_name)
{
    std::vector<ChangesQuestion> questions;
    if (preset_collection(bundle, kind).current_is_dirty()) {
        ChangesQuestion& current = questions.emplace_back();
        current.kind = kind;
        current.can_transfer = !no_transfer(bundle, kind, preset_name);
    }
    if (kind == PresetKind::print) {
        // Before switching the print profile to a new one, verify, whether the currently active filament
        // are compatible with the new print.
        const Slic3r::PresetWithVendorProfile printer_profile = bundle.printers.get_edited_preset_with_vendor_profile();
        Slic3r::PresetCollection& dependent = bundle.filaments;
        if (dependent.current_is_dirty()) {
            ChangesQuestion& question = questions.emplace_back();
            question.kind = PresetKind::filament;
            question.dependent = true;
            question.new_preset_compatible = Slic3r::is_compatible_with_print(
                dependent.get_edited_preset_with_vendor_profile(), bundle.prints.get_preset_with_vendor_profile(*bundle.prints.find_preset(preset_name, true)),
                printer_profile);
            question.can_transfer = true;
        }
    } else if (kind == PresetKind::printer) {
        // Before switching the printer to a new one, verify, whether the currently active print and filament
        // are compatible with the new printer.
        const Slic3r::Preset& new_printer_preset = *bundle.printers.find_preset(preset_name, true);
        const Slic3r::PresetWithVendorProfile new_printer_preset_with_vendor_profile = bundle.printers.get_preset_with_vendor_profile(new_printer_preset);
        const auto* cur_opt2 = bundle.printers.get_edited_preset().config.option<Slic3r::ConfigOptionStrings>("printer_extruder_variant");
        const auto* to_select_opt2 = new_printer_preset.config.option<Slic3r::ConfigOptionStrings>("printer_extruder_variant");
        const bool no_transfer_variant = cur_opt2 != nullptr && to_select_opt2 != nullptr && cur_opt2->values != to_select_opt2->values;
        const std::pair<PresetKind, Slic3r::PresetCollection*> updates[] = {{PresetKind::print, &bundle.prints}, {PresetKind::filament, &bundle.filaments}};
        for (const auto& [tab_type, presets] : updates) {
            if (!presets->current_is_dirty()) {
                continue;
            }
            ChangesQuestion& question = questions.emplace_back();
            question.kind = tab_type;
            question.dependent = true;
            question.new_preset_compatible = Slic3r::is_compatible_with_printer(presets->get_edited_preset_with_vendor_profile(),
                                                                                new_printer_preset_with_vendor_profile);
            question.can_transfer = true;
            question.no_transfer_variant = no_transfer_variant;
        }
    }
    return questions;
}

// UnsavedChangesDialog for a question: nothing is selected while it waits.
PresetState ask_about_changes(Slic3r::PresetBundle& bundle, const ChangesQuestion& question)
{
    Slic3r::PresetCollection& asked_presets = preset_collection(bundle, question.kind);
    PresetState result = preset_state(bundle);
    result.asks_unsaved_changes = true;
    result.changed_kind = question.kind;
    result.changed_preset = asked_presets.get_edited_preset().name;
    result.unsaved_changes = detail::preset_changes(question.kind);
    result.can_transfer = question.can_transfer;
    if (question.can_transfer && question.no_transfer_variant) {
        result.transfer_dropped = detail::transfer_dropped(question.kind);
    }
    result.cancel_selects = question.dependent && question.new_preset_compatible;
    result.save_name = detail::save_preset_name(asked_presets.get_selected_preset(), result.save_name_copy_suffix);
    result.save_can_overwrite = asked_presets.get_edited_preset().can_overwrite();
    if (result.save_can_overwrite) {
        result.save_name = asked_presets.get_edited_preset().name;
        result.save_name_copy_suffix = false;
    }
    return result;
}

}  // namespace

PresetState select_preset(const PresetChoice choice, const std::string& value, const std::vector<PresetChangeAnswer>& answers)
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        // The preset to select: an edited filament slot's own.
        std::string target = value;
        if (choice == PresetChoice::edit_filament) {
            const int slot = std::stoi(value);
            if (slot < 0 || std::size_t(slot) >= bundle.filament_presets.size()) {
                return preset_failure(SceneStatus::profile_not_found, "No such filament slot");
            }
            target = bundle.filament_presets[std::size_t(slot)];
            engine().editing_filament = -1;
            // PlaterPresetComboBox::switch_to_tab(): "Call select_preset() only if
            // there is new preset and not just modified".
            if (bundle.filaments.get_edited_preset().name == target) {
                engine().editing_filament = slot;
                return preset_state(bundle);
            }
        }
        // The preset Tab::select_preset() is given.
        std::string preset_name = target;
        switch (choice) {
        case PresetChoice::printer:
            if (bundle.printers.find_preset(value, false) == nullptr) {
                return preset_failure(SceneStatus::profile_not_found, "Unknown printer profile: " + value);
            }
            break;
        case PresetChoice::printer_model: {
            // Plater::priv::on_select_preset() for a printer model.
            Slic3r::Preset* preset = bundle.get_similar_printer_preset(value, {});
            if (preset == nullptr) {
                return preset_failure(SceneStatus::profile_not_found, "Unknown printer model: " + value);
            }
            preset->is_visible = true; // force visible
            preset_name = preset->name;
            break;
        }
        case PresetChoice::nozzle_diameter:
        case PresetChoice::extruder_diameters: {
            std::string diameter = value;
            if (choice == PresetChoice::extruder_diameters) {
                // Sidebar::priv::switch_diameter(false): the values of the left
                // and right combo boxes.
                std::vector<std::string> values;
                boost::algorithm::split(values, value, boost::algorithm::is_any_of(","));
                if (values.size() != 2) {
                    return preset_failure(SceneStatus::profile_not_found, "Two nozzle diameters expected: " + value);
                }
                const std::string& diameter_left = values[0];
                const std::string& diameter_right = values[1];
                if (diameter_left != diameter_right) {
                    double left_value = 0.0, right_value = 0.0;
                    if (!diameter_value(diameter_left, left_value) || !diameter_value(diameter_right, right_value))
                        return preset_state(bundle);

                    Slic3r::DynamicPrintConfig new_conf = bundle.printers.get_edited_preset().config;
                    auto* nozzle_diameter_opt = new_conf.option<Slic3r::ConfigOptionFloats>("nozzle_diameter");
                    if (nozzle_diameter_opt == nullptr || nozzle_diameter_opt->size() < 2)
                        return preset_state(bundle);

                    nozzle_diameter_opt->values[0] = left_value;
                    nozzle_diameter_opt->values[1] = right_value;
                    // printer_tab->load_config(new_conf): the edited printer has
                    // the nozzles as an unsaved change.
                    detail::run_on_tab(PresetKind::printer, [&new_conf](detail::Tab& printer_tab) { printer_tab.load_config(new_conf); });
                    return preset_state(bundle);
                }
                diameter = diameter_left;
            }
            // Sidebar::priv::switch_diameter_to(): the printer that offers the
            // diameter, unless the edited one already is it.
            if (keeps_printer_for_diameter(bundle, diameter)) {
                return preset_state(bundle);
            }
            Slic3r::Preset* preset = bundle.get_similar_printer_preset({}, diameter);
            if (preset == nullptr) {
                return preset_failure(SceneStatus::profile_not_found, "Configuration incompatible");
            }
            preset->is_visible = true; // force visible
            preset_name = preset->name;
            break;
        }
        case PresetChoice::filament:
        case PresetChoice::slot_filament:
        case PresetChoice::edit_filament:
            if (bundle.filaments.find_preset(target, false) == nullptr) {
                return preset_failure(SceneStatus::profile_not_found, "Unknown filament profile: " + target);
            }
            break;
        case PresetChoice::process:
            if (bundle.prints.find_preset(value, false) == nullptr) {
                return preset_failure(SceneStatus::profile_not_found, "Unknown process profile: " + value);
            }
            break;
        default:
            return preset_failure(SceneStatus::profile_not_found, "Unknown preset choice");
        }

        // Tab::select_preset(): the user says what happens to the unsaved
        // changes of the edited preset, then of the presets that depend on it.
        const PresetKind kind = choice_kind(choice);
        const std::vector<ChangesQuestion> questions = changes_questions(bundle, kind, preset_name);
        for (std::size_t i = 0; i < questions.size(); ++i) {
            const PresetChangeAction answer = i < answers.size() ? answers[i].action : PresetChangeAction::ask;
            if (answer == PresetChangeAction::ask) {
                return ask_about_changes(bundle, questions[i]);
            }
            // canceled = old_preset_dirty && !may_discard_current_dirty_preset() && !new_preset_compatible:
            // a Cancel stops the selection, unless a dependent preset the new one suits was asked about.
            if (answer == PresetChangeAction::cancel && !(questions[i].dependent && questions[i].new_preset_compatible)) {
                return preset_state(bundle);
            }
        }
        // may_discard_current_dirty_preset(): the changes a Transfer moves are
        // kept for the preset each tab selects (cache_config_diff()).
        bool current_dirty = false;
        for (std::size_t i = 0; i < questions.size(); ++i) {
            const ChangesQuestion& question = questions[i];
            current_dirty = current_dirty || !question.dependent;
            // dlg.transfer_changes(): the changes whose box is ticked (get_selected_options()).
            if (answers[i].action == PresetChangeAction::transfer) {
                detail::cache_preset_changes(question.kind, question.dependent && question.no_transfer_variant, answers[i].unselected);
            }
        }
        // The preset will be switched to a different, compatible preset, or the '-- default --'.
        std::vector<PresetKind> dependent_tabs;
        if (kind == PresetKind::print) {
            dependent_tabs = {PresetKind::filament};
        } else if (kind == PresetKind::printer) {
            dependent_tabs = {PresetKind::print, PresetKind::filament};
        }
        for (const ChangesQuestion& question : questions) {
            if (question.dependent && !question.new_preset_compatible) {
                preset_collection(bundle, question.kind).discard_current_changes();
            }
        }
        if (current_dirty) {
            preset_collection(bundle, kind).discard_current_changes();
        }

        switch (choice) {
        case PresetChoice::printer:
        case PresetChoice::printer_model:
        case PresetChoice::nozzle_diameter:
        case PresetChoice::extruder_diameters:
            select_printer(bundle, preset_name);
            break;
        case PresetChoice::filament:
        case PresetChoice::slot_filament:
        case PresetChoice::edit_filament:
            if (choice == PresetChoice::slot_filament) {
                take_default_colour(bundle, 0, target);
            }
            // Tab::select_preset() of the filament tab, and Sidebar::update_presets().
            bundle.filaments.select_preset_by_name(target, false);
            if (current_dirty) {
                bundle.update_compatible(Slic3r::PresetSelectCompatibleType::Always, Slic3r::PresetSelectCompatibleType::Always);
            }
            update_filament_slots(bundle);
            if (choice == PresetChoice::edit_filament) {
                engine().editing_filament = std::stoi(value);
            }
            break;
        case PresetChoice::process:
        default:
            // Tab::select_preset() of the process tab.
            bundle.prints.select_preset_by_name(preset_name, false);
            bundle.update_compatible(Slic3r::PresetSelectCompatibleType::Never, Slic3r::PresetSelectCompatibleType::Always);
            break;
        }
        // Tab::select_preset(): the values the change moved go into the preset
        // that was selected, and on_presets_changed() into the ones the
        // dependent tabs show.
        detail::reload_tab_after_selection(kind);
        for (const PresetKind dependent : dependent_tabs) {
            detail::reload_tab_after_selection(dependent);
        }
        export_selections(bundle);
        save_config(engine());
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

PresetState select_preset(const PresetChoice choice, const std::string& value, const std::vector<PresetChangeAction>& actions)
{
    std::vector<PresetChangeAnswer> answers;
    for (const PresetChangeAction action : actions) {
        answers.push_back({action, {}});
    }
    return select_preset(choice, value, answers);
}

PresetState select_preset(const PresetChoice choice, const std::string& value, const PresetChangeAction action)
{
    std::vector<PresetChangeAnswer> answers;
    if (action != PresetChangeAction::ask) {
        answers.push_back({action, {}});
    }
    return select_preset(choice, value, answers);
}

PresetState select_bed_type(const std::string& value)
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        const Slic3r::t_config_enum_values* keys_map = Slic3r::print_config_def.get("curr_bed_type")->enum_keys_map;
        const auto found = keys_map->find(value);
        if (found == keys_map->end()) {
            return preset_failure(SceneStatus::profile_not_found, "Unknown plate type: " + value);
        }
        if (set_bed_type(bundle, Slic3r::BedType(found->second))) {
            save_config(engine());
        }
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

PresetState select_nozzle_volume_type(const int extruder, const int volume_type)
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        const auto& volume_types = Slic3r::ConfigOptionEnum<Slic3r::NozzleVolumeType>::get_enum_values();
        if (std::none_of(volume_types.begin(), volume_types.end(), [volume_type](const auto& entry) { return entry.second == volume_type; })) {
            return preset_failure(SceneStatus::profile_not_found, "Unknown nozzle volume type: " + std::to_string(volume_type));
        }
        // ExtruderGroup::create_nozzle_row()'s combo_flow: the printer tab sets
        // the type. Plater::update_filament_volume_map() then rewrites the
        // plates' filament volume maps of the extruder, which the app's plates
        // do not keep; update_machine_sync_status() follows a connected printer.
        detail::run_on_tab(PresetKind::printer, [extruder, volume_type](detail::Tab& printer_tab) {
            static_cast<detail::TabPrinter&>(printer_tab).set_extruder_volume_type(extruder, Slic3r::NozzleVolumeType(volume_type));
        });
        save_config(engine());
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

PresetState set_extruder_ams_count(const int extruder, const int ams4, const int ams1)
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& preset_bundle = *engine().bundle;
        follow_config(engine());
        if (extruder < 0 || extruder > 1 || ams4 < 0 || ams1 < 0) {
            return preset_failure(SceneStatus::profile_not_found, "No AMS count for extruder " + std::to_string(extruder));
        }
        // AMSCountPopupWindow::SetAMSCount()
        preset_bundle.extruder_ams_counts.resize(2);
        auto& ams_map = preset_bundle.extruder_ams_counts[std::size_t(extruder)];
        ams_map[4] = ams4;
        ams_map[1] = ams1;

        std::vector<std::string> extruder_ams_count = Slic3r::save_extruder_ams_count_to_string(preset_bundle.extruder_ams_counts);
        std::string extruder_ams_count_str = boost::algorithm::join(extruder_ams_count, ",");
        engine().config->set("presets", "extruder_ams_count", extruder_ams_count_str);
        // wxGetApp().plater()->update() slices again, which the app does once
        // the sidebar has the count. The desktop app writes the count of the
        // printer into its configuration with the selections it exports next
        // (Sidebar::update_presets(), closing); the app may be stopped any time.
        export_selections(preset_bundle);
        save_config(engine());
        return preset_state(preset_bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

namespace {

// GUI_App::check_and_keep_current_preset_changes()'s Transfer, with
// postponed_apply_of_keeped_changes as both its callers here pass it: the tab
// of every preset with unsaved changes (dlg.get_names_and_types()) keeps those
// whose box was ticked, all but unselected's of its kind, for the preset it
// shows next; nothing is discarded. The kinds that kept changes.
std::vector<PresetKind> keep_dirty_preset_changes(Slic3r::PresetBundle& bundle, const UnselectedOptions& unselected)
{
    std::vector<PresetKind> kept;
    for (const PresetKind kind : {PresetKind::print, PresetKind::filament, PresetKind::printer}) {
        if (!preset_collection(bundle, kind).current_is_dirty()) {
            continue;
        }
        const auto options = unselected.find(kind);
        detail::keep_preset_changes(kind, options != unselected.end() ? options->second : std::vector<std::string>{});
        kept.push_back(kind);
    }
    return kept;
}

}  // namespace

DirtyPresets dirty_presets()
{
    DirtyPresets result;
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        result.message = "OrcaSlicer profiles are not loaded";
        return result;
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        for (const PresetKind kind : {PresetKind::print, PresetKind::filament, PresetKind::printer}) {
            Slic3r::PresetCollection& presets = preset_collection(bundle, kind);
            if (!presets.current_is_dirty()) {
                continue;
            }
            DirtyPreset& dirty = result.presets.emplace_back();
            dirty.kind = kind;
            dirty.name = presets.get_edited_preset().name;
            dirty.can_overwrite = presets.get_edited_preset().can_overwrite();
            dirty.save_name = detail::save_preset_name(presets.get_selected_preset(), dirty.save_name_copy_suffix);
            dirty.changes = detail::preset_changes(kind);
        }
        result.status = SceneStatus::success;
    } catch (const std::exception& error) {
        result.status = SceneStatus::profile_not_found;
        result.message = error.what();
    }
    return result;
}

PresetState discard_preset_changes()
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        for (const PresetKind kind : {PresetKind::print, PresetKind::filament, PresetKind::printer}) {
            Slic3r::PresetCollection& presets = preset_collection(bundle, kind);
            if (presets.current_is_dirty()) {
                presets.discard_current_changes();
                // load_current_presets()
                detail::reload_tab(kind);
            }
        }
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

PresetState reset_project_presets(const UnselectedOptions* kept)
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        // GUI_App::check_and_keep_current_preset_changes() of Plater::new_project() with
        // "Transfer", whose changes Plater::priv::reset(apply_presets_change) applies.
        if (kept != nullptr) {
            keep_dirty_preset_changes(bundle, *kept);
        }
        //BBS: reset all project embedded presets
        bundle.reset_project_embedded_presets();
        // apply_keeped_preset_modifications(), or load_current_presets()
        for (const PresetKind kind : {PresetKind::print, PresetKind::filament, PresetKind::printer}) {
            detail::reload_tab(kind);
        }
        export_selections(bundle);
        save_config(engine());
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

void update_saved_presets()
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return;
    }
    Slic3r::PresetBundle& bundle = *engine().bundle;
    for (const PresetKind kind : {PresetKind::print, PresetKind::filament, PresetKind::printer}) {
        preset_collection(bundle, kind).update_saved_preset_from_current_preset();
    }
}

PresetState transfer_preset_options(const PresetKind kind, const std::string& from, const std::string& to, const std::vector<std::string>& options)
{
    PresetChoice choice = PresetChoice::process;
    switch (kind) {
    case PresetKind::printer:
        choice = PresetChoice::printer;
        break;
    case PresetKind::filament:
        choice = PresetChoice::filament;
        break;
    case PresetKind::print:
        break;
    default:
        return preset_failure(SceneStatus::profile_not_found, "Only presets transfer their values");
    }
    {
        const std::lock_guard<std::mutex> engine_lock(engine().mutex);
        if (engine().bundle == nullptr) {
            return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
        }
        try {
            Slic3r::PresetBundle& bundle = *engine().bundle;
            follow_config(engine());
            Slic3r::PresetCollection& presets = preset_collection(bundle, kind);
            const Slic3r::Preset* preset_from = presets.find_preset(from, false);
            const Slic3r::Preset* preset_to = presets.find_preset(to, false);
            if (preset_from == nullptr || preset_to == nullptr) {
                return preset_failure(SceneStatus::profile_not_found, "One of the presets does not exist");
            }
            if (options.empty()) {
                return preset_state(bundle);
            }
            // enable_transfer() of the dialog's Transfer button: a preset with
            // unsaved changes is not left behind.
            const Slic3r::Preset& main_edited_preset = presets.get_edited_preset();
            if (main_edited_preset.is_dirty && main_edited_preset.name != to) {
                return preset_failure(SceneStatus::profile_not_found, "You can only transfer to current active profile because it has been modified.");
            }
            detail::cache_transfer(kind, preset_from->config, options);
            if (to == main_edited_preset.name) {
                // apply_config_from_cache(); load_current_preset();
                detail::reload_tab(kind);
                return preset_state(bundle);
            }
        } catch (const std::exception& error) {
            return preset_failure(SceneStatus::profile_not_found, error.what());
        }
    }
    // select_preset(preset_to->name): the values go into it once it is selected.
    return select_preset(choice, to, PresetChangeAction::ask);
}

// Plater::get_next_color_for_filament(): OrcaSlicer's palette, in its order.
const std::vector<std::string>& filament_palette()
{
    static const std::vector<std::string> colors = {"#00C1AE", "#F4E2C1", "#ED1C24", "#00FF7F", "#F26722", "#FFEB31", "#7841CE", "#115877",
                                                    "#ED1E79", "#2EBDEF", "#345B2F", "#800080", "#FA8173", "#800000", "#F7B763", "#A4C41E"};
    return colors;
}

PresetState add_filament(const std::string& custom_color, const std::string& preset_name)
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        // Sidebar::add_filament()
        if (bundle.filament_presets.size() >= MAXIMUM_EXTRUDER_NUMBER) {
            return preset_failure(SceneStatus::profile_not_found, "A plate prints with at most 64 filaments");
        }
        const std::string color =
            custom_color.empty() ? filament_palette()[engine().next_filament_color++ % filament_palette().size()] : custom_color;
        // Sidebar::add_custom_filament(): mixed-color slots are kept at the tail of the
        // filament arrays, so a new physical filament goes just after the last physical
        // one rather than at the end. The app moves the objects and painting of the
        // mixed slots up by one (PlateFilamentRenumbering).
        const std::size_t insert_pos = bundle.num_physical_filaments();
        const std::size_t total = insert_pos + bundle.num_mixed_filaments();
        bundle.set_num_filaments(unsigned(total + 1), color);
        if (insert_pos < total) {
            auto& presets = bundle.filament_presets;
            std::rotate(presets.begin() + insert_pos, presets.begin() + total, presets.end());
            Slic3r::DynamicPrintConfig& project_config = bundle.project_config;
            const auto rotate = [&](auto* opt) {
                if (opt != nullptr && opt->values.size() > total) {
                    std::rotate(opt->values.begin() + insert_pos, opt->values.begin() + total, opt->values.end());
                }
            };
            for (const char* key : {"filament_colour", "filament_multi_colour", "filament_colour_type", "filament_mixed_components",
                                    "filament_mixed_sublayer_ratios", "filament_mixed_gradient_range", "filament_mixed_gradient_curve"}) {
                rotate(project_config.option<Slic3r::ConfigOptionStrings>(key));
            }
            for (const char* key : {"filament_map", "filament_nozzle_map", "filament_volume_map"}) {
                rotate(project_config.option<Slic3r::ConfigOptionInts>(key));
            }
            for (const char* key : {"filament_is_mixed", "filament_mixed_gradient", "filament_mixed_gradient_per_part"}) {
                rotate(project_config.option<Slic3r::ConfigOptionBools>(key));
            }
            auto& ams_mc = bundle.ams_multi_color_filment;
            if (ams_mc.size() > total) {
                std::rotate(ams_mc.begin() + insert_pos, ams_mc.begin() + total, ams_mc.end());
            }
        }
        // The preset TextureImportDialog chose for a filament it adds.
        if (!preset_name.empty() && bundle.filaments.find_preset(preset_name, false) != nullptr && insert_pos < bundle.filament_presets.size()) {
            bundle.filament_presets[insert_pos] = preset_name;
        }
        detail::reload_tab_after_selection(PresetKind::print);
        export_selections(bundle);
        save_config(engine());
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

PresetState remove_filament(const std::int64_t index)
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        // Sidebar::delete_filament(): the plate keeps at least one filament.
        if (index < 0 || std::size_t(index) >= bundle.filament_presets.size() || bundle.filament_presets.size() <= 1) {
            return preset_failure(SceneStatus::profile_not_found, "A plate prints with at least one filament");
        }
        // The slot being edited leaves with it. Orca keeps the number of a later
        // one, which then names the slot after it; here it comes one lower.
        int& editing = engine().editing_filament;
        if (editing == int(index)) {
            editing = -1;
        } else if (editing > int(index)) {
            --editing;
        }
        bundle.update_num_filaments(unsigned(index));
        detail::reload_tab_after_selection(PresetKind::print);
        export_selections(bundle);
        save_config(engine());
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

PresetState add_mixed_filament(const MixedFilament& mix)
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        // create_mixed_filament_from_result()
        const detail::PhysicalFilaments physical = detail::physical_filaments(bundle);
        if (physical.slots.size() < 2 || !detail::valid_mix(mix, physical.slots.size())) {
            return preset_failure(SceneStatus::profile_not_found, "A mixed filament takes two or three of the physical filaments");
        }
        if (bundle.filament_presets.size() >= std::size_t(Slic3r::EnforcerBlockerType::ExtruderMax)) {
            return preset_failure(SceneStatus::profile_not_found, "A plate prints with at most 64 filaments");
        }
        const std::size_t new_idx = bundle.filament_presets.size();
        bundle.set_num_filaments(unsigned(new_idx + 1), detail::blend_mixed_color(mix.components, mix.ratios, physical.colors));
        detail::write_mixed_filament(bundle.project_config, new_idx, mix, physical.colors);
        // The slot prints with its first component's preset.
        const std::size_t first = physical.slots[std::size_t(mix.components.front()) - 1];
        if (first < bundle.filament_presets.size() && new_idx < bundle.filament_presets.size()) {
            bundle.filament_presets[new_idx] = bundle.filament_presets[first];
        }
        detail::reload_tab_after_selection(PresetKind::print);
        export_selections(bundle);
        save_config(engine());
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

PresetState edit_mixed_filament(const std::int64_t slot, const MixedFilament& mix)
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        // Sidebar::edit_mixed_filament() after the dialog's OK
        if (slot < 0 || !bundle.is_mixed_filament(std::size_t(slot))) {
            return preset_failure(SceneStatus::profile_not_found, "No such mixed filament");
        }
        const detail::PhysicalFilaments physical = detail::physical_filaments(bundle);
        if (!detail::valid_mix(mix, physical.slots.size())) {
            return preset_failure(SceneStatus::profile_not_found, "A mixed filament takes two or three of the physical filaments");
        }
        detail::write_mixed_filament(bundle.project_config, std::size_t(slot), mix, physical.colors);
        export_selections(bundle);
        save_config(engine());
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

MixedFilamentPreview preview_mixed_filament(const MixedFilament& mix)
{
    MixedFilamentPreview preview;
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        preview.message = "OrcaSlicer profiles are not loaded";
        return preview;
    }
    try {
        return detail::preview_mixed_filament(*engine().bundle, mix);
    } catch (const std::exception& error) {
        preview.status = SceneStatus::profile_not_found;
        preview.message = error.what();
        return preview;
    }
}

PresetState select_filament(const std::int64_t index, const std::string& name, const PresetChangeAction action)
{
    bool only = false;
    {
        const std::lock_guard<std::mutex> engine_lock(engine().mutex);
        only = engine().bundle != nullptr && engine().bundle->filament_presets.size() <= 1;
    }
    if (only && index == 0) {
        // The only filament goes through the filament tab, which asks about
        // unsaved changes as any other preset choice does.
        return select_preset(PresetChoice::slot_filament, name, action);
    }
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        if (index < 0 || std::size_t(index) >= bundle.filament_presets.size()) {
            return preset_failure(SceneStatus::profile_not_found, "No such filament slot");
        }
        if (bundle.filaments.find_preset(name, false) == nullptr) {
            return preset_failure(SceneStatus::profile_not_found, "Unknown filament profile: " + name);
        }
        // PlaterPresetComboBox of that slot: update_ams_color(), then
        // Plater::priv::on_select_preset() of a plate with several filaments,
        // which leaves the filament tab as it is.
        take_default_colour(bundle, std::size_t(index), name);
        bundle.set_filament_preset(std::size_t(index), name);
        bundle.update_multi_material_filament_presets();
        export_selections(bundle);
        save_config(engine());
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

void finish_filament_edit()
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    engine().editing_filament = -1;
}

PresetState set_filament_color(const std::int64_t index, const std::vector<std::string>& colors, const bool gradient)
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        auto* colour_opt = bundle.project_config.option<Slic3r::ConfigOptionStrings>("filament_colour");
        if (colour_opt == nullptr || colors.empty() || index < 0 || std::size_t(index) >= bundle.filament_presets.size()) {
            return preset_failure(SceneStatus::profile_not_found, "No such filament slot");
        }
        // PlaterPresetComboBox::sync_colour_config(): the slot's colours, space
        // separated, its first colour, and "0" for a gradient, "1" otherwise.
        auto* multi_colour_opt = bundle.project_config.option<Slic3r::ConfigOptionStrings>("filament_multi_colour", true);
        auto* colour_type_opt = bundle.project_config.option<Slic3r::ConfigOptionStrings>("filament_colour_type", true);
        const std::size_t slot = std::size_t(index);
        for (Slic3r::ConfigOptionStrings* option : {multi_colour_opt, colour_type_opt, colour_opt}) {
            if (slot >= option->values.size()) {
                option->values.resize(slot + 1);
            }
        }
        std::string clr_str;
        for (const std::string& clr : colors) {
            clr_str += clr + " ";
        }
        clr_str.pop_back();
        multi_colour_opt->values[slot] = clr_str;
        colour_opt->values[slot] = colors.front();
        colour_type_opt->values[slot] = gradient ? "0" : "1";
        export_selections(bundle);
        save_config(engine());
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

SetupPrinters describe_setup_printers()
{
    SetupPrinters result;
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        result.message = "OrcaSlicer profiles are not loaded";
        return result;
    }
    try {
        for (const setup::Model& model : setup_catalog().models) {
            SetupPrinterModel& item = result.models.emplace_back();
            item.vendor = model.vendor;
            item.model = model.model;
            item.name = model.name;
            item.nozzle_diameters = model.nozzle_diameters;
            item.default_materials = model.materials;
            item.cover = model.cover;
            item.installed_nozzles = setup::installed_nozzles(model, *engine().config);
        }
        result.status = SceneStatus::success;
    } catch (const std::exception& error) {
        result.status = SceneStatus::profile_not_found;
        result.message = error.what();
        result.models.clear();
    }
    return result;
}

SetupFilaments describe_setup_filaments(const std::vector<std::string>& models)
{
    SetupFilaments result;
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        result.message = "OrcaSlicer profiles are not loaded";
        return result;
    }
    try {
        const setup::Catalog& data = setup_catalog();
        std::vector<const setup::Model*> chosen;
        std::set<std::string> default_materials;
        for (const std::string& model_id : models) {
            const setup::Model* model = find_setup_model(data, model_id);
            if (model == nullptr) {
                result.status = SceneStatus::profile_not_found;
                result.message = "Unknown printer model: " + model_id;
                return result;
            }
            chosen.push_back(model);
            // GuideFrame::OnScriptMessage("save_userguide_models"): the default materials of a chosen model are selected.
            default_materials.insert(model->materials.begin(), model->materials.end());
        }

        // GuideFrame::LoadProfile(): the installed filaments are selected.
        const std::map<std::string, std::string> installed = engine().config->has_section(Slic3r::AppConfig::SECTION_FILAMENTS)
            ? engine().config->get_section(Slic3r::AppConfig::SECTION_FILAMENTS)
            : std::map<std::string, std::string>();
        for (const auto& [name, filament] : data.filaments) {
            SetupFilament item;
            for (std::size_t index = 0; index < chosen.size(); ++index) {
                const bool compatible = std::any_of(chosen[index]->nozzle_diameters.begin(), chosen[index]->nozzle_diameters.end(),
                    [&filament = filament, model = chosen[index]](const std::string& nozzle) {
                        return filament.models.count({model->model, nozzle}) > 0;
                    });
                if (compatible) {
                    item.models.push_back(static_cast<std::int32_t>(index));
                }
            }
            // The filament page lists a filament for the chosen printers, or for every printer.
            if (!filament.models.empty() && item.models.empty()) {
                continue;
            }
            item.name = name;
            item.vendor = filament.vendor;
            item.type = filament.type;
            item.selected = installed.count(name) > 0 || default_materials.count(name) > 0;
            result.filaments.push_back(std::move(item));
        }
        result.status = SceneStatus::success;
    } catch (const std::exception& error) {
        result.status = SceneStatus::profile_not_found;
        result.message = error.what();
        result.filaments.clear();
    }
    return result;
}

namespace {

// GuideFrame::SaveProfile(): the vendors, models and nozzles of the printer
// models the wizard installs, and the filaments it enables.
bool setup_selection(const std::vector<std::string>& models, const std::vector<std::string>& filaments, VendorMap& vendors,
                     std::map<std::string, std::string>& enabled_filaments, std::string& unknown)
{
    const setup::Catalog& data = setup_catalog();
    for (const std::string& model_id : models) {
        const setup::Model* model = find_setup_model(data, model_id);
        if (model == nullptr) {
            unknown = model_id;
            return false;
        }
        vendors[model->vendor][model->model].insert(model->nozzle_diameters.begin(), model->nozzle_diameters.end());
    }
    for (const std::string& filament : filaments) {
        enabled_filaments[filament] = "true";
    }
    return true;
}

}  // namespace

bool setup_changes_installation(const std::vector<std::string>& models, const std::vector<std::string>& filaments)
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return false;
    }
    follow_config(engine());
    VendorMap vendors;
    std::map<std::string, std::string> enabled_filaments;
    std::string unknown;
    if (!setup_selection(models, filaments, vendors, enabled_filaments, unknown)) {
        return false;
    }
    // check_unsaved_preset_changes = (enabled_vendors != old_enabled_vendors) || (enabled_filaments != old_enabled_filaments)
    const VendorMap old_vendors = engine().config->vendors();
    const std::map<std::string, std::string> old_filaments = engine().config->has_section(Slic3r::AppConfig::SECTION_FILAMENTS) ?
                                                                 engine().config->get_section(Slic3r::AppConfig::SECTION_FILAMENTS) :
                                                                 std::map<std::string, std::string>();
    return vendors != old_vendors || enabled_filaments != old_filaments;
}

PresetState apply_setup(const std::vector<std::string>& models, const std::vector<std::string>& filaments, const bool keep_changes,
                        const UnselectedOptions& unselected)
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    if (models.empty() || filaments.empty()) {
        return preset_failure(SceneStatus::profile_not_found, "The Setup Wizard installs at least one printer and one filament");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());

        // GuideFrame::SaveProfile()
        VendorMap vendors;
        std::map<std::string, std::string> enabled_filaments;
        std::string unknown;
        if (!setup_selection(models, filaments, vendors, enabled_filaments, unknown)) {
            return preset_failure(SceneStatus::profile_not_found, "Unknown printer model: " + unknown);
        }
        engine().config->set("firstguide", "finish", "1");

        // GUI_App::check_and_keep_current_preset_changes() of the wizard with
        // "Transfer": every tab caches the ticked changes (Tab::cache_config_diff()).
        std::vector<PresetKind> kept;
        if (keep_changes) {
            kept = keep_dirty_preset_changes(bundle, unselected);
        }

        // GuideFrame::apply_config(): Orca's "custom" printers are considered first, then 3rd party.
        const VendorMap old_vendors = engine().config->vendors();
        std::string preferred_variant;
        std::string preferred_model = preferred_printer_model(bundle, vendors, old_vendors, Slic3r::PresetBundle::ORCA_DEFAULT_BUNDLE, preferred_variant);
        if (preferred_model.empty()) {
            for (const auto& vendor : vendors) {
                if (vendor.first == Slic3r::PresetBundle::ORCA_DEFAULT_BUNDLE) {
                    continue;
                }
                preferred_model = preferred_printer_model(bundle, vendors, old_vendors, vendor.first, preferred_variant);
                if (!preferred_model.empty()) {
                    break;
                }
            }
        }
        if (!bundle.apply_vendor_config(vendors, enabled_filaments, engine().config.get(), true, preferred_model, preferred_variant)) {
            return preset_failure(SceneStatus::write_failed, "Unable to install the vendor bundles");
        }
        // GUI_App::apply_keeped_preset_modifications(): the presets the wizard
        // left selected take the changes (Tab::apply_config_from_cache()).
        for (const PresetKind kind : kept) {
            detail::reload_tab(kind);
        }
        save_config(engine());
        engine().config_existed = true;
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

PresetState reload_system_presets()
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        // Reload global configuration
        // System profiles should not trigger any substitutions, user profiles may trigger substitutions, but these substitutions
        // were already presented to the user on application start up. Just do substitutions now and keep quiet about it.
        // However throw on substitutions in system profiles, those shall never happen with system profiles installed over the air.
        bundle.load_presets(*engine().config, Slic3r::ForwardCompatibilitySubstitutionRule::EnableSilentDisableSystem);
        // GUI_App::load_current_presets()
        for (const PresetKind kind : {PresetKind::print, PresetKind::filament, PresetKind::printer}) {
            detail::reload_tab(kind);
        }
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

PresetState apply_default_setup()
{
    const std::lock_guard<std::mutex> engine_lock(engine().mutex);
    if (engine().bundle == nullptr) {
        return preset_failure(SceneStatus::engine_not_ready, "OrcaSlicer profiles are not loaded");
    }
    try {
        Slic3r::PresetBundle& bundle = *engine().bundle;
        follow_config(engine());
        if (bundle.printers.only_default_printers()) {
            // GuideFrame::run() for a cancelled wizard: install the default printer, clear the
            // filament section and use the default materials. ORCA_DEFAULT_PRINTER_MODEL names
            // the preset "MyKlipper 0.4 nozzle", not its printer model "Generic Klipper Printer",
            // so the desktop app installs no printer here; the model of that preset is installed.
            std::string model = Slic3r::PresetBundle::ORCA_DEFAULT_PRINTER_MODEL;
            std::string variant = Slic3r::PresetBundle::ORCA_DEFAULT_PRINTER_VARIANT;
            if (const Slic3r::Preset* printer = bundle.printers.find_preset(model, false); printer != nullptr && printer->is_system) {
                model = printer->config.opt_string("printer_model");
                variant = printer->config.opt_string("printer_variant");
            }
            engine().config->set_variant(Slic3r::PresetBundle::ORCA_DEFAULT_BUNDLE, model, variant, true);
            engine().config->clear_section(Slic3r::AppConfig::SECTION_FILAMENTS);
            bundle.load_selections(*engine().config, {model, variant, Slic3r::PresetBundle::ORCA_DEFAULT_FILAMENT, std::string()});
        }
        export_selections(bundle);
        save_config(engine());
        engine().config_existed = true;
        return preset_state(bundle);
    } catch (const std::exception& error) {
        return preset_failure(SceneStatus::profile_not_found, error.what());
    }
}

}  // namespace orcinus::orca

#pragma once

#include "settings_tab.hpp"

namespace orcinus::orca::detail {

// input_shaper_types_for_flavor() of Tab.cpp: the input shapers the firmware
// knows, Disable last.
std::vector<Slic3r::InputShaperType> input_shaper_types_for_flavor(Slic3r::GCodeFlavor flavor);

// TabPrinter of Tab.hpp: the printer tab. Its pages depend on the printer:
// one Extruder page for the extruder the switch selects, and the motion
// ability of a Marlin-like firmware.
class TabPrinter : public Tab {
public:
    TabPrinter(Slic3r::PresetBundle& bundle, Slic3r::AppConfig& app_config, TabState& state, SettingsDialogs& dialogs)
        : Tab(Slic3r::Preset::TYPE_PRINTER, bundle, app_config, state, dialogs)
    {
    }

    void build() override;
    void build_fff();
    void reload_config() override;
    PresetSettings describe() override;
    void toggle_options() override;
    void update() override;
    void update_fff();
    void on_gcode_flavor_changed() override;
    void extruders_count_changed(std::size_t extruders_count);
    PageShp build_kinematics_page();
    void build_unregular_pages(bool from_initial_build = false);
    void on_preset_loaded() override;
    void init_options_list() override;
    bool supports_printer_technology(Slic3r::PrinterTechnology /* tech */) const override { return true; }

    // The single "Extruder" page, which edits the extruder the switch selects.
    Page* extruder_page() const;
    // The printer's variant column of an extruder (its index when it has none).
    int extruder_variant_index(int extruder);

    void cache_extruder_cnt(const Slic3r::DynamicPrintConfig* config = nullptr);
    bool apply_extruder_cnt_from_cache() override;
    // The flow combo of the sidebar's extruder cards: the extruder, -1 for the
    // card of a single extruder, takes the nozzle volume type.
    void set_extruder_volume_type(int extruder_id, Slic3r::NozzleVolumeType type);

    std::size_t m_extruders_count{0};
    std::size_t m_extruders_count_old{0};

private:
    void append_option_line(const ConfigOptionsGroupShp& optgroup, const std::string& opt_key, const std::string& label_path = "");
    void update_input_shaper_menu(Slic3r::GCodeFlavor flavor);

    std::vector<std::string> m_extruder_variant_list;
};

}  // namespace orcinus::orca::detail

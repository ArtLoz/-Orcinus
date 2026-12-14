#include "tab_filament.hpp"

#include <algorithm>

#include "settings_fields.hpp"

// TabFilament of the desktop app (Tab.cpp): the pages of the filament tab, its
// overrides of the printer and process settings, and the checks a change
// brings. The layout is the upstream build() with its statements in order.

namespace orcinus::orca::detail {

using namespace Slic3r;

const std::string& TabFilament::get_custom_gcode(const std::string& opt_key)
{
    return m_config->opt_string(opt_key, unsigned(0));
}

void TabFilament::set_custom_gcode(const std::string& opt_key, const std::string& value)
{
    std::vector<std::string> gcodes = static_cast<const ConfigOptionStrings*>(m_config->option(opt_key))->values;
    gcodes[0] = value;

    DynamicPrintConfig new_conf = *m_config;
    new_conf.set_key_value(opt_key, new ConfigOptionStrings(gcodes));
    load_config(new_conf);
}

void TabFilament::add_filament_overrides_page()
{
    //BBS
    PageShp page = add_options_page("Setting Overrides", "custom-gcode_setting_override"); // ORCA: icon only visible on placeholders

    const int extruder_idx = 0; // #ys_FIXME

    // The check box before the label switches the override on (near_label_widget).
    auto append_override_option = [](const ConfigOptionsGroupShp& optgroup, const std::string& opt_key, const int opt_index) {
        Line line = optgroup->create_single_option_line(optgroup->get_option(opt_key, opt_index));
        line.near_label_widget = true;
        optgroup->append_line(line);
    };

    ConfigOptionsGroupShp retraction_optgroup = page->new_optgroup("Retraction", "param_retraction");

    for (const std::string opt_key : {  "filament_retraction_length",
                                        "filament_z_hop",
                                        "filament_z_hop_types",
                                        "filament_retract_lift_above",
                                        "filament_retract_lift_below",
                                        "filament_retract_lift_enforce",
                                        "filament_retraction_speed",
                                        "filament_deretraction_speed",
                                        "filament_retract_restart_extra",
                                        "filament_retraction_minimum_travel",
                                        "filament_retract_when_changing_layer",
                                        "filament_wipe",
                                        //BBS
                                        "filament_wipe_distance",
                                        "filament_retract_before_wipe",
                                        // Orca
                                        "filament_retract_after_wipe",
                                        // BBS
                                        "filament_long_retractions_when_cut",
                                        "filament_retraction_distances_when_cut"
                                        //SoftFever
                                        // "filament_seam_gap"
                                     })
        append_override_option(retraction_optgroup, opt_key, extruder_idx);

    ConfigOptionsGroupShp toolchange_optgroup = page->new_optgroup("Retraction when switching material", "param_retraction_material_change");
    for (const std::string opt_key : {  "filament_retract_length_toolchange",
                                        "filament_retract_restart_extra_toolchange"
                                     })
        append_override_option(toolchange_optgroup, opt_key, extruder_idx);

    ConfigOptionsGroupShp ironing_optgroup = page->new_optgroup("Ironing", "param_ironing");

    for (const std::string opt_key : {  "filament_ironing_flow",
                                        "filament_ironing_spacing",
                                        "filament_ironing_inset",
                                        "filament_ironing_speed"
                                     })
        append_override_option(ironing_optgroup, opt_key, extruder_idx);
}

void TabFilament::update_filament_overrides_page(const DynamicPrintConfig* printers_config)
{
    if (m_active_page == nullptr || m_active_page->title() != "Setting Overrides")
        return;

    Page* page = m_active_page;

    ConfigOptionsGroupShp optgroup = page->get_optgroup("Retraction");
    if (optgroup == nullptr)
        return;

    std::vector<std::string> opt_keys = {   "filament_retraction_length",
                                            "filament_z_hop",
                                            "filament_z_hop_types",
                                            "filament_retract_lift_above",
                                            "filament_retract_lift_below",
                                            "filament_retract_lift_enforce",
                                            "filament_retraction_speed",
                                            "filament_deretraction_speed",
                                            "filament_retract_restart_extra",
                                            "filament_retract_length_toolchange",
                                            "filament_retract_restart_extra_toolchange",
                                            "filament_retraction_minimum_travel",
                                            "filament_retract_when_changing_layer",
                                            "filament_wipe",
                                            // BBS
                                            "filament_wipe_distance",
                                            "filament_retract_before_wipe",
                                            // Orca
                                            "filament_retract_after_wipe",
                                            // BBS
                                            "filament_long_retractions_when_cut",
                                            "filament_retraction_distances_when_cut"
                                            //SoftFever
                                            // "filament_seam_gap"
                                        };

    const int selection = m_state.variant;
    const auto* opt = dynamic_cast<const ConfigOptionVectorBase*>(m_config->option("filament_retraction_length"));
    const int extruder_idx = selection < 0 || selection >= int(opt->size()) ? 0 : selection;

    const bool have_retract_length = dynamic_cast<const ConfigOptionVectorBase*>(m_config->option("filament_retraction_length"))->is_nil(extruder_idx)
        || m_config->opt_float("filament_retraction_length", extruder_idx) > 0;
    const UiText retraction_reason = ui_text("Set the filament retraction length above zero, or use the printer's value, to edit this setting.");

    for (const std::string& opt_key : opt_keys) {
        const bool dependency_enabled = opt_key == "filament_retraction_length" || have_retract_length;
        bool is_checked = dependency_enabled;
        // The check box can be used while the override may be set at all.
        m_overrides[opt_key + "#0"] = is_checked;

        is_checked &= !dynamic_cast<const ConfigOptionVectorBase*>(m_config->option(opt_key))->is_nil(extruder_idx);
        // An unchecked override is intentional; only dependency restrictions need an explanation.
        const UiText reason = dependency_enabled ? UiText{} : retraction_reason;

        if (opt_key == "filament_long_retractions_when_cut") {
            const int machine_enabled_level = printers_config->option<ConfigOptionInt>("enable_long_retraction_when_cut")->value;
            const bool machine_enabled = machine_enabled_level == LongRectrationLevel::EnableFilament;
            toggle_line(opt_key, machine_enabled, extruder_idx + 256,
                ui_text("The printer profile must allow filament overrides for long retraction when cutting."));
            toggle_option(opt_key, is_checked && machine_enabled, extruder_idx + 256, reason);
        } else if (opt_key == "filament_retraction_distances_when_cut") {
            const int machine_enabled_level = printers_config->option<ConfigOptionInt>("enable_long_retraction_when_cut")->value;
            const bool machine_enabled = machine_enabled_level == LongRectrationLevel::EnableFilament;
            const bool filament_enabled = m_config->option<ConfigOptionBools>("filament_long_retractions_when_cut")->values[extruder_idx] == 1;
            toggle_line(opt_key, filament_enabled && machine_enabled, extruder_idx + 256,
                ui_text("Allow long retraction when cutting in the printer profile and enable it in the filament profile to use this setting."));
            toggle_option(opt_key, is_checked && filament_enabled && machine_enabled, extruder_idx + 256, reason);
        } else {
            toggle_option(opt_key, is_checked, extruder_idx + 256, reason);
        }
    }

    // Handle ironing overrides
    if (ConfigOptionsGroupShp ironing_optgroup = page->get_optgroup("Ironing")) {
        std::vector<std::string> ironing_opt_keys = {
            "filament_ironing_flow",
            "filament_ironing_spacing",
            "filament_ironing_inset",
            "filament_ironing_speed"
        };

        for (const std::string& opt_key : ironing_opt_keys) {
            const bool is_checked = !dynamic_cast<const ConfigOptionVectorBase*>(m_config->option(opt_key))->is_nil(extruder_idx);
            m_overrides[opt_key + "#0"] = true;
            toggle_option(opt_key, is_checked, extruder_idx + 256);
        }
    }
}

void TabFilament::build()
{
    m_presets = &m_preset_bundle->filaments;
    load_initial_data();

    auto page = add_options_page("Filament", "custom-gcode_filament"); // ORCA: icon only visible on placeholders
        //BBS
        auto optgroup = page->new_optgroup("Basic information", "param_information");
        optgroup->append_single_option_line("filament_type", "material_basic_information#type"); // ORCA use same width with other elements
        optgroup->append_single_option_line("filament_vendor", "material_basic_information#vendor");
        optgroup->append_single_option_line("filament_soluble", "material_basic_information#soluble-material");
        // BBS
        optgroup->append_single_option_line("filament_is_support", "material_basic_information#support-material");
        optgroup->append_single_option_line("filament_change_length", "material_basic_information#filament-ramming-length");

        //optgroup->append_single_option_line("filament_colour");
        optgroup->append_single_option_line("required_nozzle_HRC", "material_basic_information#required-nozzle-hrc");
        optgroup->append_single_option_line("default_filament_colour", "material_basic_information#default-color");
        optgroup->append_single_option_line("filament_diameter", "material_basic_information#diameter");
        optgroup->append_single_option_line("filament_adhesiveness_category", "material_basic_information#adhesiveness-category");

        optgroup->append_single_option_line("filament_density", "material_basic_information#density");
        optgroup->append_single_option_line("filament_shrink", "material_basic_information#shrinkage-xy");
        optgroup->append_single_option_line("filament_shrinkage_compensation_z", "material_basic_information#shrinkage-z");
        optgroup->append_single_option_line("filament_cost", "material_basic_information#price");
        //BBS
        optgroup->append_single_option_line("temperature_vitrification", "material_basic_information#softening-temperature");
        optgroup->append_single_option_line("idle_temperature", "material_basic_information#idle-temperature");
        Line line = { "Recommended nozzle temperature", "Recommended nozzle temperature range of this filament. 0 means not set" };
        line.append_option(optgroup->get_option("nozzle_temperature_range_low", 0));
        line.append_option(optgroup->get_option("nozzle_temperature_range_high", 0));
        optgroup->append_line(line);

        optgroup->m_on_change = [this](const std::string& opt_key, const boost::any& value) {
            DynamicPrintConfig& filament_config = m_preset_bundle->filaments.get_edited_preset().config;

            update_dirty();
            const std::string opt_key_without_idx = opt_key.substr(0, opt_key.find('#'));
            if (!m_postpone_update_ui && (opt_key_without_idx == "nozzle_temperature_range_low" || opt_key_without_idx == "nozzle_temperature_range_high")) {
                m_config_manipulation.check_nozzle_recommended_temperature_range(&filament_config, selected_variant_index());
            }
            on_value_change(opt_key, value);
        };

        // Orca: New section to focus on flow rate and PA to declutter general section
        optgroup = page->new_optgroup("Flow ratio and Pressure Advance", "param_flow_ratio_and_pressure_advance");
        optgroup->append_single_option_line("pellet_flow_coefficient", "printer_basic_information_advanced#pellet-modded-printer");
        optgroup->append_single_option_line("filament_flow_ratio", "material_flow_ratio_and_pressure_advance#flow-ratio", 0);

        optgroup->append_single_option_line("enable_pressure_advance", "material_flow_ratio_and_pressure_advance#pressure-advance", 0);
        optgroup->append_single_option_line("pressure_advance", "material_flow_ratio_and_pressure_advance#pressure-advance", 0);

        // Orca: adaptive pressure advance and calibration model
        optgroup->append_single_option_line("adaptive_pressure_advance", "material_flow_ratio_and_pressure_advance#enable-adaptive-pressure-advance-beta", 0);
        optgroup->append_single_option_line("adaptive_pressure_advance_overhangs", "material_flow_ratio_and_pressure_advance#enable-adaptive-pressure-advance-for-overhangs-beta", 0);
        optgroup->append_single_option_line("adaptive_pressure_advance_bridges", "material_flow_ratio_and_pressure_advance#pressure-advance-for-bridges", 0);

        Option option = optgroup->get_option("adaptive_pressure_advance_model", 0);
        option.opt.full_width = true;
        option.opt.is_code = true;
        option.opt.height = 15;
        optgroup->append_single_option_line(option);
        optgroup->m_on_change = [this](const t_config_option_key& opt_key, const boost::any& value) {
            DynamicPrintConfig& filament_config = m_preset_bundle->filaments.get_edited_preset().config;

            update_dirty();
            if (opt_key.substr(0, opt_key.find('#')) == "adaptive_pressure_advance_model")
                m_config_manipulation.check_adaptive_pressure_advance_model(&filament_config, selected_variant_index());

            on_value_change(opt_key, value);
        };
        //

        optgroup = page->new_optgroup("Print chamber temperature", "param_chamber_temp");
        optgroup->append_single_option_line("activate_chamber_temp_control", "material_temperatures#print-chamber-temperature");
        line = { "Chamber temperature", "Target chamber temperature, and the minimal chamber temperature at which printing should start" };
        line.label_path = "material_temperatures#print-chamber-temperature";
        Option chamber_temp_target_opt = optgroup->get_option("chamber_temperature");
        chamber_temp_target_opt.opt.label = "Target";
        line.append_option(chamber_temp_target_opt);
        Option chamber_min_temp_opt = optgroup->get_option("chamber_minimal_temperature");
        chamber_min_temp_opt.opt.label = "Minimal";
        line.append_option(chamber_min_temp_opt);
        optgroup->append_line(line);
        optgroup->m_on_change = [this](const std::string& opt_key, const boost::any& value) {
            DynamicPrintConfig& filament_config = m_preset_bundle->filaments.get_edited_preset().config;

            update_dirty();
            if (opt_key == "chamber_temperature") {
                m_config_manipulation.check_chamber_temperature(&filament_config);
                m_config_manipulation.check_chamber_minimal_temperature(&filament_config);
            }
            else if (opt_key == "chamber_minimal_temperature") {
                m_config_manipulation.check_chamber_minimal_temperature(&filament_config);
            }

            on_value_change(opt_key, value);
        };

        optgroup = page->new_optgroup("Print temperature", "param_extruder_temp");
        line = { "Nozzle", "Nozzle temperature when printing" };
        line.label_path = "material_temperatures#nozzle";
        line.append_option(optgroup->get_option("nozzle_temperature_initial_layer", 0));
        line.append_option(optgroup->get_option("nozzle_temperature", 0));
        optgroup->append_line(line);

        optgroup = page->new_optgroup("Bed temperature", "param_bed_temp");
        line = { "Cool Plate (SuperTack)",
                 "Bed temperature when the Cool Plate SuperTack is installed. A value of 0 means the filament does not support printing on the Cool Plate SuperTack." };
        line.label_path = "material_temperatures#bed";
        line.append_option(optgroup->get_option("supertack_plate_temp_initial_layer"));
        line.append_option(optgroup->get_option("supertack_plate_temp"));
        optgroup->append_line(line);

        line = { "Cool Plate",
                 "This is the bed temperature when the Cool Plate is installed. A value of 0 means the filament does not support printing on the Cool Plate." };
        line.label_path = "material_temperatures#bed";
        line.append_option(optgroup->get_option("cool_plate_temp_initial_layer"));
        line.append_option(optgroup->get_option("cool_plate_temp"));
        optgroup->append_line(line);

        line = { "Textured Cool Plate",
                 "This is the bed temperature when the Textured Cool Plate is installed. A value of 0 means the filament does not support printing on the Textured Cool Plate." };
        line.label_path = "material_temperatures#bed";
        line.append_option(optgroup->get_option("textured_cool_plate_temp_initial_layer"));
        line.append_option(optgroup->get_option("textured_cool_plate_temp"));
        optgroup->append_line(line);

        line = { "Engineering Plate",
                 "This is the bed temperature when the engineering plate is installed. A value of 0 means the filament does not support printing on the Engineering Plate." };
        line.label_path = "material_temperatures#bed";
        line.append_option(optgroup->get_option("eng_plate_temp_initial_layer"));
        line.append_option(optgroup->get_option("eng_plate_temp"));
        optgroup->append_line(line);

        line = { "Smooth PEI Plate / High Temp Plate",
                 "This is the bed temperature when the Smooth PEI Plate/High Temperature Plate is installed. A value of 0 means the filament does not support printing on the Smooth PEI Plate/High Temp Plate." };
        line.label_path = "material_temperatures#bed";
        line.append_option(optgroup->get_option("hot_plate_temp_initial_layer"));
        line.append_option(optgroup->get_option("hot_plate_temp"));
        optgroup->append_line(line);

        line = { "Textured PEI Plate",
                 "This is the bed temperature when the Textured PEI Plate is installed. A value of 0 means the filament does not support printing on the Textured PEI Plate." };
        line.label_path = "material_temperatures#bed";
        line.append_option(optgroup->get_option("textured_plate_temp_initial_layer"));
        line.append_option(optgroup->get_option("textured_plate_temp"));
        optgroup->append_line(line);

        optgroup->m_on_change = [this](const std::string& opt_key, const boost::any& value)
        {
            DynamicPrintConfig& filament_config = m_preset_bundle->filaments.get_edited_preset().config;

            update_dirty();
            const std::string opt_key_without_idx = opt_key.substr(0, opt_key.find('#'));
            if (opt_key_without_idx == "nozzle_temperature") {
                m_config_manipulation.check_nozzle_temperature_range(&filament_config, selected_variant_index());
            }
            else if (opt_key_without_idx == "nozzle_temperature_initial_layer") {
                m_config_manipulation.check_nozzle_temperature_initial_layer_range(&filament_config, selected_variant_index());
            }

            on_value_change(opt_key, value);
        };

        //BBS
        optgroup = page->new_optgroup("Volumetric speed limitation", "param_volumetric_speed");
        optgroup->append_single_option_line("filament_adaptive_volumetric_speed", "material_volumetric_speed_limitation#adaptive-volumetric-speed", 0);
        optgroup->append_single_option_line("filament_max_volumetric_speed", "material_volumetric_speed_limitation#max-volumetric-speed", 0);

    page = add_options_page("Cooling", "custom-gcode_cooling_fan"); // ORCA: icon only visible on placeholders

        optgroup = page->new_optgroup("Cooling for specific layer", "param_cooling_specific_layer");
        optgroup->append_single_option_line("close_fan_the_first_x_layers", "material_cooling#no-cooling-for-the-first");
        // ORCA: explicit override for the part cooling fan on layer 0; also anchors the ramp when "Full fan speed at layer" is set.
        optgroup->append_single_option_line("initial_layer_fan_speed", "material_cooling#first-layer-fan-speed");
        optgroup->append_single_option_line("full_fan_speed_layer", "material_cooling#full-fan-speed-at-layer");

        optgroup = page->new_optgroup("Part cooling fan", "param_cooling_part_fan");
        line = { "Min fan speed threshold", "The part cooling fan will run at the minimum fan speed when the estimated layer time is longer than the threshold value. When the layer time is shorter than the threshold, the fan speed will be interpolated between the minimum and maximum fan speed according to layer printing time." };
        line.label_path = "material_cooling#material-part-cooling-fan";
        line.append_option(optgroup->get_option("fan_min_speed", 0));
        line.append_option(optgroup->get_option("fan_cooling_layer_time"));
        optgroup->append_line(line);
        line = { "Max fan speed threshold", "The part cooling fan will run at maximum speed when the estimated layer time is shorter than the threshold value." };
        line.label_path = "material_cooling#material-part-cooling-fan";
        line.append_option(optgroup->get_option("fan_max_speed", 0));
        line.append_option(optgroup->get_option("slow_down_layer_time"));
        optgroup->append_line(line);
        optgroup->append_single_option_line("reduce_fan_stop_start_freq", "material_cooling#keep-fan-always-on");
        optgroup->append_single_option_line("slow_down_for_layer_cooling", "material_cooling#slow-printing-down-for-better-layer-cooling");
        optgroup->append_single_option_line("dont_slow_down_outer_wall", "material_cooling#dont-slow-down-outer-walls");
        optgroup->append_single_option_line("slow_down_min_speed", "material_cooling#min-print-speed");

        optgroup->append_single_option_line("enable_overhang_bridge_fan", "material_cooling#force-cooling-for-overhangs-and-bridges");
        optgroup->append_single_option_line("overhang_fan_threshold", "material_cooling#overhang-cooling-activation-threshold");
        optgroup->append_single_option_line("overhang_fan_speed", "material_cooling#overhangs-and-external-bridges-fan-speed");
        optgroup->append_single_option_line("internal_bridge_fan_speed", "material_cooling#internal-bridges-fan-speed"); // ORCA: Add support for separate internal bridge fan speed control
        optgroup->append_single_option_line("support_material_interface_fan_speed", "material_cooling#support-interface-fan-speed");
        optgroup->append_single_option_line("ironing_fan_speed", "material_cooling#ironing-fan-speed"); // ORCA: Add support for ironing fan speed control

        optgroup = page->new_optgroup("Auxiliary part cooling fan", "param_cooling_aux_fan");
        optgroup->append_single_option_line("additional_cooling_fan_speed", "material_cooling#auxiliary-part-cooling-fan", 0);

        optgroup = page->new_optgroup("Exhaust fan", "param_cooling_exhaust");

        optgroup->append_single_option_line("activate_air_filtration", "material_cooling#activate-air-filtration");

        line = {"During print", ""};
        line.append_option(optgroup->get_option("activate_air_filtration_during_print"));
        line.append_option(optgroup->get_option("during_print_exhaust_fan_speed"));
        line.label_path = "material_cooling#during-print";
        optgroup->append_line(line);


        line = {"Complete print", ""};
        line.append_option(optgroup->get_option("activate_air_filtration_on_completion"));
        line.append_option(optgroup->get_option("complete_print_exhaust_fan_speed"));
        line.label_path = "material_cooling#complete-print";
        optgroup->append_line(line);
        //BBS
        add_filament_overrides_page();
        const int gcode_field_height = 15; // 150
        const int notes_field_height = 25; // 250

    page = add_options_page("Advanced", "custom-gcode_advanced"); // ORCA: icon only visible on placeholders
        optgroup = page->new_optgroup("Filament start G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option = optgroup->get_option("filament_start_gcode");
        option.opt.full_width = true;
        option.opt.is_code = true;
        option.opt.height = gcode_field_height;// 150;
        optgroup->append_single_option_line(option);

        optgroup = page->new_optgroup("Change extrusion role G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option = optgroup->get_option("filament_change_extrusion_role_gcode");
        option.opt.full_width = true;
        option.opt.is_code = true;
        option.opt.height = gcode_field_height;// 150;
        optgroup->append_single_option_line(option);

        optgroup = page->new_optgroup("Filament end G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option = optgroup->get_option("filament_end_gcode");
        option.opt.full_width = true;
        option.opt.is_code = true;
        option.opt.height = gcode_field_height;// 150;
        optgroup->append_single_option_line(option);

    page = add_options_page("Multimaterial", "custom-gcode_multi_material"); // ORCA: icon only visible on placeholders
        optgroup = page->new_optgroup("Wipe tower parameters", "param_tower");
        optgroup->append_single_option_line("filament_minimal_purge_on_wipe_tower", "material_multimaterial#multimaterial-wipe-tower-parameters", 0);
        optgroup->append_single_option_line("filament_tower_interface_pre_extrusion_dist", "material_multimaterial#multimaterial-wipe-tower-parameters");
        optgroup->append_single_option_line("filament_tower_interface_pre_extrusion_length", "material_multimaterial#multimaterial-wipe-tower-parameters");
        optgroup->append_single_option_line("filament_tower_ironing_area", "material_multimaterial#multimaterial-wipe-tower-parameters");
        optgroup->append_single_option_line("filament_tower_interface_purge_volume", "material_multimaterial#multimaterial-wipe-tower-parameters");
        optgroup->append_single_option_line("filament_tower_interface_print_temp", "material_multimaterial#multimaterial-wipe-tower-parameters");

        // Orca: the Type 1 prime tower takes its prime volume from each filament, not from the process.
        optgroup = page->new_optgroup("Prime volume", "param_tower");
        optgroup->append_single_option_line("filament_prime_volume", "material_multimaterial#multimaterial-wipe-tower-parameters");
        optgroup->append_single_option_line("filament_prime_volume_nc", "material_multimaterial#multimaterial-wipe-tower-parameters");

        optgroup = page->new_optgroup("Multi Filament");
        optgroup->append_single_option_line("long_retractions_when_ec", "material_multimaterial#multi-filament" , 0);
        optgroup->append_single_option_line("retraction_distances_when_ec", "material_multimaterial#multi-filament" , 0);

        optgroup = page->new_optgroup("Tool change parameters with single extruder MM printers", "param_toolchange");
        optgroup->append_single_option_line("filament_loading_speed_start", "material_multimaterial#loading-speed-at-the-start");
        optgroup->append_single_option_line("filament_loading_speed", "material_multimaterial#loading-speed");
        optgroup->append_single_option_line("filament_unloading_speed_start", "material_multimaterial#unloading-speed-at-the-start");
        optgroup->append_single_option_line("filament_unloading_speed", "material_multimaterial#unloading-speed");
        optgroup->append_single_option_line("filament_toolchange_delay", "material_multimaterial#delay-after-unloading");
        optgroup->append_single_option_line("filament_cooling_moves", "material_multimaterial#number-of-cooling-moves");
        optgroup->append_single_option_line("filament_cooling_initial_speed", "material_multimaterial#speed-of-the-first-cooling-move");
        optgroup->append_single_option_line("filament_cooling_final_speed", "material_multimaterial#speed-of-the-last-cooling-move");
        optgroup->append_single_option_line("filament_stamping_loading_speed", "material_multimaterial#stamping-loading-speed");
        optgroup->append_single_option_line("filament_stamping_distance", "material_multimaterial#stamping-distance");
        create_line_with_widget(optgroup.get(), "filament_ramming_parameters", "material_multimaterial#ramming-parameters", SettingWidget::ramming);

        optgroup = page->new_optgroup("Tool change parameters with multi extruder MM printers", "param_toolchange_multi_extruder");
        optgroup->append_single_option_line("filament_multitool_ramming", "material_multimaterial#tool-change-parameters-with-multi-extruder", 0);
        optgroup->append_single_option_line("filament_multitool_ramming_volume", "material_multimaterial#multi-tool-ramming-volume", 0);
        optgroup->append_single_option_line("filament_multitool_ramming_flow", "material_multimaterial#multi-tool-ramming-flow", 0);

    page = add_options_page("Dependencies", "advanced");
        optgroup = page->new_optgroup("Compatible printers", "param_dependencies_printers");
        create_line_with_widget(optgroup.get(), "compatible_printers", "", SettingWidget::compatible_printers);

        option = optgroup->get_option("compatible_printers_condition");
        option.opt.full_width = true;
        optgroup->append_single_option_line(option, "material_dependencies#printer-condition");

        optgroup = page->new_optgroup("Compatible process profiles", "param_dependencies_presets");
        create_line_with_widget(optgroup.get(), "compatible_prints", "", SettingWidget::compatible_prints);

        option = optgroup->get_option("compatible_prints_condition");
        option.opt.full_width = true;
        optgroup->append_single_option_line(option, "material_dependencies#process-condition");

    page = add_options_page("Notes", "custom-gcode_note"); // ORCA: icon only visible on placeholders
        optgroup = page->new_optgroup("Notes", "note", 0);
        optgroup->label_width = 0;
        option = optgroup->get_option("filament_notes");
        option.opt.full_width = true;
        option.opt.height = notes_field_height;// 250;
        optgroup->append_single_option_line(option);
}

// Reload current config (aka presets->edited_preset->config) into the UI fields.
void TabFilament::reload_config()
{
    this->compatible_widget_reload("compatible_printers_condition", "compatible_printers");
    this->compatible_widget_reload("compatible_prints_condition", "compatible_prints");
    Tab::reload_config();

    // Recompute derived override UI from the newly loaded config
    update_filament_overrides_page(&m_preset_bundle->printers.get_edited_preset().config);
}

void TabFilament::toggle_options()
{
    const unsigned int variant_index = selected_variant_index();
    if (!m_active_page)
        return;
    bool is_BBL_printer = false;
    if (m_preset_bundle != nullptr) {
        is_BBL_printer = m_preset_bundle->is_bbl_vendor();
    }

    const DynamicPrintConfig& printer_cfg = m_preset_bundle->printers.get_edited_preset().config;

    if (m_active_page->title() == "Cooling") {
        const bool has_enable_overhang_bridge_fan = m_config->opt_bool("enable_overhang_bridge_fan", 0);
        for (auto el : {"overhang_fan_speed", "overhang_fan_threshold", "internal_bridge_fan_speed"}) // ORCA: Add support for separate internal bridge fan speed control
            toggle_option(el, has_enable_overhang_bridge_fan, -1, ui_text("Enable cooling for overhangs and bridges to edit this setting."));

        // Orca: toggle dont slow down for external perimeters if
        bool has_slow_down_for_layer_cooling = m_config->opt_bool("slow_down_for_layer_cooling", 0);
        toggle_option("dont_slow_down_outer_wall", has_slow_down_for_layer_cooling, -1, ui_text("Enable slowing down for layer cooling to use this setting."));

        // ORCA: First layer fan speed override only makes sense when no layers are gated off ("No cooling for
        // the first" == 0). Otherwise the override would set layer 0 to a non-zero value while the gate forces
        // layers 1..N-1 to zero, producing a confusing non-monotonic profile. When the gate is active we both
        // grey out the UI line and force the underlying value to -1 so the cooling buffer never enters the
        // override branch.
        const int close_fan_first_n = m_config->opt_int("close_fan_the_first_x_layers", 0);
        const bool initial_layer_fan_speed_enabled = close_fan_first_n <= 0;
        toggle_line("initial_layer_fan_speed", initial_layer_fan_speed_enabled, -1,
            ui_text("Set the number of initial layers without cooling to zero to override the first layer fan speed."));
        if (!initial_layer_fan_speed_enabled) {
            if (auto* opt = dynamic_cast<const ConfigOptionInts*>(m_config->option("initial_layer_fan_speed"))) {
                bool needs_reset = false;
                for (int v : opt->values) {
                    if (v != -1) { needs_reset = true; break; }
                }
                if (needs_reset) {
                    std::vector<int> reset_values(opt->values.size(), -1);
                    m_config->set_key_value("initial_layer_fan_speed", new ConfigOptionInts(reset_values));
                    update_dirty();
                    reload_config();
                }
            }
        }

        toggle_line("additional_cooling_fan_speed", printer_cfg.opt_bool("auxiliary_fan"), 256 + variant_index,
            ui_text("Enable the auxiliary fan in the printer profile to use this setting."));

        const bool support_air_filtration = printer_cfg.opt_bool("support_air_filtration");
        for (auto el : {"activate_air_filtration", "during_print_exhaust_fan_speed", "complete_print_exhaust_fan_speed"})
            toggle_line(el, support_air_filtration, -1, ui_text("The selected printer does not support air filtration."));

        if (support_air_filtration) {
            bool activate_air_filtration = m_config->opt_bool("activate_air_filtration", 0);
            const UiText air_filtration_reason = ui_text("Activate air filtration to edit this setting.");
            toggle_option("activate_air_filtration_during_print", activate_air_filtration, -1, air_filtration_reason);
            toggle_option("during_print_exhaust_fan_speed", activate_air_filtration && m_config->opt_bool("activate_air_filtration_during_print", 0), -1,
                ui_text("Activate air filtration and enable it during printing to edit the exhaust fan speed."));
            toggle_option("activate_air_filtration_on_completion", activate_air_filtration, -1, air_filtration_reason);
            toggle_option("complete_print_exhaust_fan_speed", activate_air_filtration && m_config->opt_bool("activate_air_filtration_on_completion", 0), -1,
                ui_text("Activate air filtration and enable it on completion to edit the exhaust fan speed."));
        }
    }
    if (m_active_page->title() == "Filament")
    {
        bool pa = m_config->opt_bool("enable_pressure_advance", variant_index);
        const UiText pressure_advance_reason = ui_text("Enable pressure advance to use this setting.");
        toggle_option("pressure_advance", pa, 256 + variant_index, pressure_advance_reason);

        //Orca: Enable the plates that should be visible when multi bed support is enabled or a BBL printer is selected; otherwise, enable only the plate visible for the selected bed type.
        DynamicConfig& proj_cfg = m_preset_bundle->project_config;
        std::string bed_temp_1st_layer_key = "";
        if (proj_cfg.has("curr_bed_type"))
        {
            bed_temp_1st_layer_key = get_bed_temp_1st_layer_key(proj_cfg.opt_enum<BedType>("curr_bed_type"));
        }

        const std::vector<std::string> bed_temp_keys = {"supertack_plate_temp_initial_layer", "cool_plate_temp_initial_layer",
                                                        "textured_cool_plate_temp_initial_layer", "eng_plate_temp_initial_layer",
                                                        "textured_plate_temp_initial_layer", "hot_plate_temp_initial_layer"};

        const bool support_multi_bed_types = std::find(bed_temp_keys.begin(), bed_temp_keys.end(), bed_temp_1st_layer_key) == bed_temp_keys.end()
            || is_BBL_printer || printer_cfg.opt_bool("support_multi_bed_types");

        for (const auto& key : bed_temp_keys)
        {
            toggle_line(key, support_multi_bed_types || bed_temp_1st_layer_key == key, -1,
                ui_text("Select this bed type or enable support for multiple bed types in the printer profile to show its temperature settings."));
        }

        // Orca: adaptive pressure advance and calibration model
        // If PA is not enabled, disable adaptive pressure advance and hide the model section
        // If adaptive PA is not enabled, hide the adaptive PA model section
        toggle_option("adaptive_pressure_advance", pa, 0, pressure_advance_reason);
        toggle_option("adaptive_pressure_advance_overhangs", pa, 0, pressure_advance_reason);
        bool has_adaptive_pa = m_config->opt_bool("adaptive_pressure_advance", variant_index);
        const UiText adaptive_pressure_advance_reason = ui_text("Enable pressure advance and adaptive pressure advance to use this setting.");
        toggle_line("adaptive_pressure_advance_overhangs", has_adaptive_pa && pa, 0, adaptive_pressure_advance_reason);
        toggle_line("adaptive_pressure_advance_model", has_adaptive_pa && pa, 0, adaptive_pressure_advance_reason);
        toggle_line("adaptive_pressure_advance_bridges", has_adaptive_pa && pa, 0, adaptive_pressure_advance_reason);

        bool is_pellet_printer = printer_cfg.opt_bool("pellet_modded_printer");
        toggle_line("pellet_flow_coefficient", is_pellet_printer, -1, ui_text("Enable the pellet printer option in the printer profile to use this setting."));
        toggle_line("filament_diameter", !is_pellet_printer, -1, ui_text("Filament diameter is unavailable for pellet printers."));

        toggle_line("activate_chamber_temp_control", printer_cfg.opt_bool("support_chamber_temp_control"), -1,
            ui_text("The selected printer does not support chamber temperature control."));

        std::string volumetric_speed_cos = m_config->opt_string("volumetric_speed_coefficients", variant_index);
        bool enable_fit = volumetric_speed_cos != "0 0 0 0 0 0";
        toggle_option("filament_adaptive_volumetric_speed", enable_fit, 256 + variant_index,
            ui_text("Set nonzero volumetric speed coefficients before enabling adaptive volumetric speed."));
    }

    if (m_active_page->title() == "Setting Overrides")
        update_filament_overrides_page(&printer_cfg);

    if (m_active_page->title() == "Multimaterial") {
        // Orca: hide specific settings for BBL printers
        const UiText bambu_printer_reason = ui_text("This setting is unavailable for Bambu Lab printers.");
        toggle_option("filament_minimal_purge_on_wipe_tower", !is_BBL_printer, 256 + variant_index, bambu_printer_reason);

        // Orca: only the Type 1 prime tower reads these. Bambu Lab printers always use the Type 1 tower. The tower
        // takes the hotend change volume only when two filaments share an extruder but not a nozzle, so only on a
        // printer whose extruder holds several nozzles, as has_multiple_nozzle tells in TabPrinter::on_preset_loaded().
        const bool  type1_tower        = is_BBL_printer || printer_cfg.opt_enum<WipeTowerType>("wipe_tower_type") == WipeTowerType::Type1;
        const auto *max_nozzle_counts  = printer_cfg.option<ConfigOptionIntsNullable>("extruder_max_nozzle_count");
        const bool  has_multiple_nozzle = max_nozzle_counts != nullptr &&
            std::any_of(max_nozzle_counts->values.begin(), max_nozzle_counts->values.end(),
                        [](int v) { return v > 1 && v != ConfigOptionIntsNullable::nil_value(); });
        toggle_line("filament_prime_volume", type1_tower, -1, ui_text("Select wipe tower Type 1 in the printer settings to use this setting."));
        toggle_line("filament_prime_volume_nc", type1_tower && has_multiple_nozzle, -1,
                    ui_text("Select wipe tower Type 1 on a printer whose extruder holds more than one nozzle to use this setting."));
        for (auto el : {"filament_loading_speed_start", "filament_loading_speed",
                        "filament_unloading_speed_start", "filament_unloading_speed", "filament_toolchange_delay", "filament_cooling_moves",
                        "filament_cooling_initial_speed", "filament_cooling_final_speed"})
            toggle_option(el, !is_BBL_printer, -1, bambu_printer_reason);

        bool multitool_ramming = m_config->opt_bool("filament_multitool_ramming", variant_index);
        const UiText multitool_ramming_reason = ui_text("Enable multitool ramming to edit this setting.");
        toggle_option("filament_multitool_ramming_volume", multitool_ramming, 256 + variant_index, multitool_ramming_reason);
        toggle_option("filament_multitool_ramming_flow", multitool_ramming, 256 + variant_index, multitool_ramming_reason);

        bool is_BBL_multi_extruder = is_BBL_printer && printer_cfg.option<ConfigOptionFloats>("nozzle_diameter")->size() > 1;
        toggle_line("long_retractions_when_ec", is_BBL_multi_extruder, 256 + variant_index,
            ui_text("This setting requires a Bambu Lab printer with multiple extruders."));
        toggle_line("retraction_distances_when_ec", is_BBL_multi_extruder && m_config->opt_bool("long_retractions_when_ec", variant_index), 256 + variant_index,
            ui_text("Use a Bambu Lab printer with multiple extruders and enable long retraction when the extruder changes."));
    }
}

void TabFilament::update()
{
    if (m_preset_bundle->printers.get_selected_preset().printer_technology() == ptSLA)
        return; // ys_FIXME

    m_config_manipulation.check_filament_max_volumetric_speed(m_config);
    m_config_manipulation.check_filament_ironing_spacing(m_config);

    m_update_cnt++;

    toggle_options();

    m_update_cnt--;

    if (m_update_cnt == 0) {
        // MainFrame::on_config_changed(): the plater takes the settings.
        m_plater_config.apply(*m_config);
    }
}

void TabFilament::init_options_list()
{
    if (!m_options_list.empty())
        m_options_list.clear();

    for (const std::string& opt_key : m_config->keys()) {
        if (filament_options_with_variant.find(opt_key) == filament_options_with_variant.end())
            m_options_list.emplace(opt_key, m_opt_status_value);
        else
            m_options_list.emplace(opt_key + "#0", m_opt_status_value);
    }
}

}  // namespace orcinus::orca::detail

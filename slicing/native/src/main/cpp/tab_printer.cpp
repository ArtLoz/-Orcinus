#include "tab_printer.hpp"

#include <algorithm>

#include <boost/algorithm/string/predicate.hpp>

#include "config_manipulation.hpp"
#include "libslic3r/BeltTransform.hpp"
#include "libslic3r/GCode/Thumbnails.hpp"
#include "libslic3r/ParameterUtils.hpp"
#include "libslic3r/PublishSettings.hpp"
#include "settings_fields.hpp"

// TabPrinter of the desktop app (Tab.cpp): the pages of the printer tab, the
// pages it builds for the extruders and the motion ability, and the fields it
// enables. The layout is the upstream build_fff() with its statements in order.

namespace orcinus::orca::detail {

using namespace Slic3r;

std::vector<InputShaperType> input_shaper_types_for_flavor(const GCodeFlavor flavor)
{
    switch (flavor) {
    case GCodeFlavor::gcfKlipper:
        return {
            InputShaperType::Default,
            InputShaperType::ZV,
            InputShaperType::MZV,
            InputShaperType::ZVD,
            InputShaperType::EI,
            InputShaperType::TwoHumpEI,
            InputShaperType::ThreeHumpEI,
            InputShaperType::Disable
        };
    case GCodeFlavor::gcfRepRapFirmware:
        return {
            InputShaperType::Default,
            InputShaperType::MZV,
            InputShaperType::ZVD,
            InputShaperType::ZVDD,
            InputShaperType::ZVDDD,
            InputShaperType::EI2,
            InputShaperType::EI3,
            InputShaperType::DAA,
            InputShaperType::Disable
        };
    case GCodeFlavor::gcfMarlinFirmware:
        return {
            InputShaperType::ZV,
            InputShaperType::Disable
        };
    default:
        return {
            InputShaperType::Default,
            InputShaperType::Disable
        };
    }
}

void TabPrinter::build()
{
    m_presets = &m_preset_bundle->printers;

    // The engine prints with FFF printers only; the desktop app would build the
    // pages of the other technology here as well.
    load_initial_data();
    build_fff();
}

void TabPrinter::build_fff()
{
    if (!m_pages.empty())
        m_pages.resize(0);

    const auto* nozzle_diameter = dynamic_cast<const ConfigOptionFloats*>(m_config->option("nozzle_diameter"));
    m_extruders_count = nozzle_diameter->values.size();
    m_extruder_variant_list = m_config->option<ConfigOptionStrings>("printer_extruder_variant")->values;

    const Preset* parent_preset = m_presets->get_selected_preset_parent();
    m_state.sys_extruders_count = parent_preset == nullptr
        ? 0
        : static_cast<const ConfigOptionFloats*>(parent_preset->config.option("nozzle_diameter"))->values.size();

    auto page = add_options_page("Basic information", "custom-gcode_object-info"); // ORCA: icon only visible on placeholders
    auto optgroup = page->new_optgroup("Printable space", "param_printable_space");

        create_line_with_widget(optgroup.get(), "printable_area", "custom-svg-and-png-bed-textures_124612", SettingWidget::bed_shape);
        optgroup->append_single_option_line("parallel_printheads_count");
        Option option = optgroup->get_option("bed_exclude_area");
        option.opt.full_width = true;
        optgroup->append_single_option_line(option, "printer_basic_information_printable_space#excluded-bed-area");

        option = optgroup->get_option("bed_exclude_volumes");
        option.opt.full_width = true;
        optgroup->append_single_option_line(option, "printer_basic_information_printable_space#toolhead-collision-volumes");
        optgroup->append_single_option_line("bed_exclude_volume_mode", "printer_basic_information_printable_space#toolhead-collision-volumes");

        optgroup->append_single_option_line("printable_height", "printer_basic_information_printable_space#printable-height");
        optgroup->append_single_option_line("support_multi_bed_types", "printer_basic_information_printable_space#support-multi-bed-types");
        optgroup->append_single_option_line("best_object_pos", "printer_basic_information_printable_space#best-object-position");
        optgroup->append_single_option_line("z_offset", "printer_basic_information_printable_space#z-offset");
        optgroup->append_single_option_line("preferred_orientation", "printer_basic_information_printable_space#preferred-orientation");

        optgroup = page->new_optgroup("Advanced", "param_advanced");

        optgroup->append_single_option_line("printer_structure", "printer_basic_information_advanced#printer-structure");
        optgroup->append_single_option_line("gcode_flavor", "printer_basic_information_advanced#g-code-flavor");
        optgroup->append_single_option_line("gcode_skip_config_block", "printer_basic_information_advanced#skip-g-code-config-block");
        optgroup->append_single_option_line("pellet_modded_printer", "printer_basic_information_advanced#pellet-modded-printer");
        optgroup->append_single_option_line("bbl_use_printhost", "printer_basic_information_advanced#use-3rd-party-print-host");

        // The "Printer Agent" dropdown is left out: the app has none of OrcaSlicer's network
        // agents (NetworkAgentFactory), which its rows come from.

        optgroup->append_single_option_line("use_3mf");
        optgroup->append_single_option_line("scan_first_layer" , "printer_basic_information_advanced#scan-first-layer");
        optgroup->append_single_option_line("enable_power_loss_recovery", "printer_basic_information_advanced#power-loss-recovery");
        optgroup->append_single_option_line("disable_m73", "printer_basic_information_advanced#disable-set-remaining-print-time");

        // Belt printer: dedicated section. Everything except the "Enable belt printing"
        // checkbox is hidden when belt_printer is off (see TabPrinter::toggle_options).
        auto belt_og = page->new_optgroup("Belt printer", "param_advanced");
        belt_og->append_single_option_line("belt_printer", "printer_basic_information_belt_printer#enable-belt-printing");
        belt_og->append_single_option_line("belt_printer_infinite_y", "printer_basic_information_belt_printer#infinite-y-axis");
        // Belt tilt: the sole mesh-side transform and the single source of truth for
        // the physical tilt (drives bed rendering and support gravity tilt too).
        // Isometric rotation, no distortion; the back-transform inverts it before the
        // machine-frame remap.  The angle is what a user checks against the machine;
        // the axis is a profile-level kinematics choice, so it is Develop-only.  They
        // are separate rows because a shared line is shown by its first option's mode.
        belt_og->append_single_option_line("belt_slice_rotation_angle", "printer_basic_information_belt_printer#tilt-angle");
        belt_og->append_single_option_line("belt_slice_rotation", "printer_basic_information_belt_printer#tilt-axis");
        belt_og->append_single_option_line("belt_support_floor_offset", "printer_basic_information_belt_printer#support-floor-z-offset");

        // Machine-frame transform: the shear (cot) + scale (1/sin) that map
        // Cartesian G-code into the printer's physical machine frame are derived
        // from the belt tilt angle.  Only the post-slice axis remap and the expert
        // decouple override are exposed here, one option per row.
        {
            auto mf = page->new_optgroup("Machine frame transforms", "param_advanced");
            mf->append_single_option_line("gcode_remap_x", "printer_basic_information_machine_frame_transforms#g-code-axis-remap");
            mf->append_single_option_line("gcode_remap_y", "printer_basic_information_machine_frame_transforms#g-code-axis-remap");
            mf->append_single_option_line("gcode_remap_z", "printer_basic_information_machine_frame_transforms#g-code-axis-remap");
            mf->append_single_option_line("belt_frame_tilt_decouple", "printer_basic_information_machine_frame_transforms#machine-frame-tilt");
            mf->append_single_option_line("belt_frame_tilt_angle", "printer_basic_information_machine_frame_transforms#machine-frame-tilt");
        }

        option = optgroup->get_option("thumbnails");
        option.opt.full_width = true;
        optgroup->append_single_option_line(option, "printer_basic_information_advanced#g-code-thumbnails");
        // optgroup->append_single_option_line("thumbnails_format");
        optgroup->m_on_change = [this](const std::string& opt_key, const boost::any& value) {
            // wxTheApp->CallAfter(): the request runs the change to its end anyway.
            if (opt_key == "thumbnails" && m_config->has("thumbnails_format")) {
                // to backward compatibility we need to update "thumbnails_format" from new "thumbnails"
                const std::string val = boost::any_cast<std::string>(value);
                if (!value.empty()) {
                    auto [thumbnails_list, errors] = GCodeThumbnails::make_and_check_thumbnail_list(val);

                    if (errors != enum_bitmask<ThumbnailError>()) {
                        // TRN: The first argument is the parameter's name; the second argument is its value.
                        std::vector<UiText> error_str = {ui_text("Invalid value provided for parameter %1%: %2%", {"thumbnails", val})};
                        error_str.push_back(ui_text(GCodeThumbnails::get_error_string(errors)));
                        m_dialogs.inform("thumbnails_invalid", error_str, {ui_text("G-code flavor is switched")}, DialogIcon::info);
                    }

                    if (!thumbnails_list.empty()) {
                        GCodeThumbnailsFormat old_format = GCodeThumbnailsFormat(m_config->option("thumbnails_format")->getInt());
                        GCodeThumbnailsFormat new_format = thumbnails_list.begin()->first;
                        if (old_format != new_format) {
                            DynamicPrintConfig new_conf = *m_config;

                            auto* opt = m_config->option("thumbnails_format")->clone();
                            opt->setInt(int(new_format));
                            new_conf.set_key_value("thumbnails_format", opt);

                            load_config(new_conf);
                        }
                    }
                }
            }

            update_dirty();
            on_value_change(opt_key, value);
        };

        optgroup->append_single_option_line("use_relative_e_distances", "printer_basic_information_advanced#use-relative-e-distances");
        optgroup->append_single_option_line("use_firmware_retraction", "printer_basic_information_advanced#use-firmware-retraction");
        // optgroup->append_single_option_line("spaghetti_detector");
        optgroup->append_single_option_line("time_cost", "printer_basic_information_advanced#time-cost");
        optgroup->append_single_option_line("build_plate_tilt_x", "printer_basic_information_advanced#build-plate-tilt");
        optgroup->append_single_option_line("build_plate_tilt_y", "printer_basic_information_advanced#build-plate-tilt");

        // The "Plugin Configuration" group is left out: the app runs no Python plugins.

        optgroup  = page->new_optgroup("Cooling Fan", "param_cooling_fan");
        Line line = Line{ "Fan speed-up time", optgroup->get_option("fan_speedup_time").opt.tooltip };
        line.label_path = "printer_basic_information_cooling_fan#fan-speed-up-time";
        line.append_option(optgroup->get_option("fan_speedup_time"));
        line.append_option(optgroup->get_option("fan_speedup_overhangs"));
        optgroup->append_line(line);
        optgroup->append_single_option_line("fan_kickstart", "printer_basic_information_cooling_fan#fan-kick-start-time");
        // ORCA: PWM floor for fans that won't spool at low duty cycles.
        optgroup->append_single_option_line("part_cooling_fan_min_pwm", "printer_basic_information_cooling_fan#minimum-non-zero-part-cooling-fan-speed");

        optgroup = page->new_optgroup("Extruder Clearance", "param_extruder_clearance");
        optgroup->append_single_option_line("extruder_clearance_radius", "printer_basic_information_extruder_clearance#radius");
        optgroup->append_single_option_line("extruder_clearance_dist_to_rod", "printer_basic_information_extruder_clearance#distance-to-rod");
        optgroup->append_single_option_line("extruder_clearance_height_to_rod", "printer_basic_information_extruder_clearance#height-to-rod");
        optgroup->append_single_option_line("extruder_clearance_height_to_lid", "printer_basic_information_extruder_clearance#height-to-lid");

        optgroup = page->new_optgroup("Adaptive bed mesh", "param_adaptive_mesh");
        optgroup->append_single_option_line("bed_mesh_min", "printer_basic_information_adaptive_bed_mesh#bed-mesh");
        optgroup->append_single_option_line("bed_mesh_max", "printer_basic_information_adaptive_bed_mesh#bed-mesh");
        optgroup->append_single_option_line("bed_mesh_probe_distance", "printer_basic_information_adaptive_bed_mesh#probe-point-distance");
        optgroup->append_single_option_line("adaptive_bed_mesh_margin", "printer_basic_information_adaptive_bed_mesh#mesh-margin");

        optgroup = page->new_optgroup("Accessory", "param_accessory");
        optgroup->append_single_option_line("nozzle_hrc", "printer_basic_information_accessory#nozzle-hrc");
        optgroup->append_single_option_line("auxiliary_fan", "printer_basic_information_accessory#auxiliary-part-cooling-fan");
        optgroup->append_single_option_line("fan_direction");
        optgroup->append_single_option_line("support_chamber_temp_control", "printer_basic_information_accessory#support-controlling-chamber-temperature");
        optgroup->append_single_option_line("support_air_filtration", "printer_basic_information_accessory#support-air-filtration");
        optgroup->append_single_option_line("cooling_filter_enabled");

    const int gcode_field_height = 15; // 150
    const int notes_field_height = 25; // 250
    page = add_options_page("Machine G-code", "custom-gcode_gcode"); // ORCA: icon only visible on placeholders
        optgroup = page->new_optgroup("File header G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option = optgroup->get_option("file_start_gcode");
        option.opt.full_width = true;
        option.opt.is_code = true;
        option.opt.height = 8;
        optgroup->append_single_option_line(option);

        optgroup = page->new_optgroup("Machine start G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option = optgroup->get_option("machine_start_gcode");
        option.opt.full_width = true;
        option.opt.is_code = true;
        option.opt.height = gcode_field_height;//150;
        optgroup->append_single_option_line(option, "printer_machine_gcode#machine-start-g-code");

        optgroup = page->new_optgroup("Machine end G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option = optgroup->get_option("machine_end_gcode");
        option.opt.full_width = true;
        option.opt.is_code = true;
        option.opt.height = gcode_field_height;//150;
        optgroup->append_single_option_line(option, "printer_machine_gcode#machine-end-g-code");

        optgroup              = page->new_optgroup("Printing by object G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option                = optgroup->get_option("printing_by_object_gcode");
        option.opt.full_width = true;
        option.opt.is_code    = true;
        option.opt.height     = gcode_field_height; // 150;
        optgroup->append_single_option_line(option, "printer_machine_gcode#printing-by-object-g-code");

        optgroup = page->new_optgroup("Before layer change G-code","param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option = optgroup->get_option("before_layer_change_gcode");
        option.opt.full_width = true;
        option.opt.is_code = true;
        option.opt.height = gcode_field_height;//150;
        optgroup->append_single_option_line(option, "printer_machine_gcode#before-layer-change-g-code");

        optgroup = page->new_optgroup("Layer change G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option = optgroup->get_option("layer_change_gcode");
        option.opt.full_width = true;
        option.opt.is_code = true;
        option.opt.height = gcode_field_height;//150;
        optgroup->append_single_option_line(option, "printer_machine_gcode#layer-change-g-code");

        optgroup = page->new_optgroup("Timelapse G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option = optgroup->get_option("time_lapse_gcode");
        option.opt.full_width = true;
        option.opt.is_code = true;
        option.opt.height = gcode_field_height;//150;
        optgroup->append_single_option_line(option, "printer_machine_gcode#timelapse-g-code");

        optgroup              = page->new_optgroup("Clumping Detection G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option                = optgroup->get_option("wrapping_detection_gcode");
        option.opt.full_width = true;
        option.opt.is_code    = true;
        option.opt.height     = gcode_field_height; // 150;
        optgroup->append_single_option_line(option, "printer_machine_gcode#clumping-detection-g-code");

        optgroup = page->new_optgroup("Change filament G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option = optgroup->get_option("change_filament_gcode");
        option.opt.full_width = true;
        option.opt.is_code = true;
        option.opt.height = gcode_field_height;//150;
        optgroup->append_single_option_line(option, "printer_machine_gcode#change-filament-g-code");

        optgroup = page->new_optgroup("Change extrusion role G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option = optgroup->get_option("change_extrusion_role_gcode");
        option.opt.full_width = true;
        option.opt.is_code = true;
        option.opt.height = gcode_field_height;//150;
        optgroup->append_single_option_line(option, "printer_machine_gcode#change-extrusion-role-g-code");

        optgroup = page->new_optgroup("Pause G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option = optgroup->get_option("machine_pause_gcode");
        option.opt.is_code = true;
        option.opt.height = gcode_field_height;//150;
        optgroup->append_single_option_line(option, "printer_machine_gcode#pause-g-code");

        optgroup = page->new_optgroup("Template Custom G-code", "param_gcode", 0);
        optgroup->m_on_change = [this, optgroup_title = optgroup->title](const std::string& opt_key, const boost::any& value) {
            validate_custom_gcode_cb(this, optgroup_title, opt_key, value);
        };
        optgroup->edit_custom_gcode = true;
        option = optgroup->get_option("template_custom_gcode");
        option.opt.is_code = true;
        option.opt.height = gcode_field_height;//150;
        optgroup->append_single_option_line(option, "printer_machine_gcode#template-custom-g-code");

    page = add_options_page("Notes", "custom-gcode_note"); // ORCA: icon only visible on placeholders
        optgroup = page->new_optgroup("Notes", "note", 0);
        option = optgroup->get_option("printer_notes");
        option.opt.full_width = true;
        option.opt.height = notes_field_height;//250;
        optgroup->append_single_option_line(option);

    build_unregular_pages(true);
}
namespace {

// add_selected_process_columns_for_new_tools() of Tab.cpp. Orca: gives the process columns for tools its profile
// lacks, e.g. after the extruder count was raised. Every copy the edited process is compared with gets the same
// columns, so they do not show as changes.
void add_selected_process_columns_for_new_tools(PresetBundle& bundle)
{
    PresetCollection& prints = bundle.prints;
    const DynamicPrintConfig& printer = bundle.printers.get_edited_preset().config;
    const bool saved = !prints.saved_is_dirty();
    add_process_columns_for_new_tools(prints.get_selected_preset().config, printer);
    if (const Preset* parent = prints.get_selected_preset_parent())
        if (Preset* preset = prints.find_preset(parent->name))
            add_process_columns_for_new_tools(preset->config, printer);
    if (add_process_columns_for_new_tools(prints.get_edited_preset().config, printer) && saved)
        prints.update_saved_preset_from_current_preset();
}

}  // namespace

void TabPrinter::extruders_count_changed(const std::size_t extruders_count)
{
    bool is_count_changed = false;
    if (m_extruders_count != extruders_count) {
        m_extruders_count = extruders_count;
        m_preset_bundle->on_extruders_count_changed(int(extruders_count));
        add_selected_process_columns_for_new_tools(*m_preset_bundle);
        is_count_changed = true;
    }
    // Orca: support multi tool
    else if (m_extruders_count == 1 && m_preset_bundle->project_config.option<ConfigOptionFloats>("flush_volumes_matrix")->values.size() > 1)
        m_preset_bundle->update_multi_material_filament_presets();

    /* This function should be call in any case because of correct updating/rebuilding
     * of unregular pages of a Printer Settings
     */
    build_unregular_pages();

    if (is_count_changed) {
        on_value_change("extruders_count", extruders_count);
    }
}

void TabPrinter::append_option_line(const ConfigOptionsGroupShp& optgroup, const std::string& opt_key, const std::string& label_path)
{
    auto option = optgroup->get_option(opt_key, 0);
    auto line = Line{option.opt.full_label, ""};
    line.label_path = label_path;
    line.append_option(option);
    optgroup->append_line(line);
}

PageShp TabPrinter::build_kinematics_page()
{
    auto page = add_options_page("Motion ability", "custom-gcode_motion", true); // ORCA: icon only visible on placeholders

    auto optgroup = page->new_optgroup("Advanced", "param_advanced");
    optgroup->append_single_option_line("emit_machine_limits_to_gcode", "printer_motion_ability#emit-limits-to-g-code");

    // resonance avoidance ported over from qidi slicer
    optgroup = page->new_optgroup("Resonance Compensation", "param_resonance_avoidance");
    optgroup->append_single_option_line("resonance_avoidance", "printer_motion_ability#resonance-avoidance");
    // Resonance-avoidance speed inputs
    {
        Line resonance_line = {"Resonance Avoidance Speed", ""};
        resonance_line.label_path = "printer_motion_ability#resonance-avoidance";
        resonance_line.append_option(optgroup->get_option("min_resonance_avoidance_speed"));
        resonance_line.append_option(optgroup->get_option("max_resonance_avoidance_speed"));
        optgroup->append_line(resonance_line);
    }
    optgroup->append_single_option_line("input_shaping_emit", "printer_motion_ability#input-shaping");
    optgroup->append_single_option_line("input_shaping_type", "printer_motion_ability#input-shaping-type");
    {
        Line freq_line = {"Frequency", "The frequency of the anti-vibration signal will correspond to the natural frequency of the frame."};
        freq_line.label_path = "printer_motion_ability#input-shaping";
        freq_line.append_option(optgroup->get_option("input_shaping_freq_x"));
        freq_line.append_option(optgroup->get_option("input_shaping_freq_y"));
        optgroup->append_line(freq_line);
    }
    {
        Line damping_line = {"Damping", "Damping ratio for the input shaping filter."};
        damping_line.label_path = "printer_motion_ability#input-shaping";
        damping_line.append_option(optgroup->get_option("input_shaping_damp_x"));
        damping_line.append_option(optgroup->get_option("input_shaping_damp_y"));
        optgroup->append_line(damping_line);
    }

    const std::vector<std::string> speed_axes{
        "machine_max_speed_x",
        "machine_max_speed_y",
        "machine_max_speed_z",
        "machine_max_speed_e"
    };
    optgroup = page->new_optgroup("Speed limitation", "param_speed");
        for (const std::string& speed_axis : speed_axes) {
            append_option_line(optgroup, speed_axis, "printer_motion_ability#speed-limitation");
        }

    const std::vector<std::string> axes{ "x", "y", "z", "e" };
    optgroup = page->new_optgroup("Acceleration limitation", "param_acceleration");
        for (const std::string& axis : axes) {
            append_option_line(optgroup, "machine_max_acceleration_" + axis, "printer_motion_ability#acceleration-limitation");
        }
        append_option_line(optgroup, "machine_max_acceleration_extruding", "printer_motion_ability#acceleration-limitation");
        append_option_line(optgroup, "machine_max_acceleration_retracting", "printer_motion_ability#acceleration-limitation");
        append_option_line(optgroup, "machine_max_acceleration_travel", "printer_motion_ability#acceleration-limitation");

        optgroup = page->new_optgroup("Jerk limitation", "param_jerk");
        // machine max junction deviation
        append_option_line(optgroup, "machine_max_junction_deviation", "printer_motion_ability#maximum-junction-deviation");
        for (const std::string& axis : axes) {
            append_option_line(optgroup, "machine_max_jerk_" + axis, "printer_motion_ability#maximum-jerk");
        }

    return page;
}

/* Previous name build_extruder_pages().
 *
 * This function was renamed because of now it implements not just an extruder pages building,
 * but "Motion ability" and "Single extruder MM setup" too
 * (These pages can changes according to the another values of a current preset)
 * */
void TabPrinter::build_unregular_pages(const bool from_initial_build)
{
    std::size_t n_before_extruders = 2;         //	Count of pages before Extruder pages
    const auto flavor = m_config->option<ConfigOptionEnum<GCodeFlavor>>("gcode_flavor")->value;
    const bool is_marlin_flavor = (flavor == gcfMarlinLegacy || flavor == gcfMarlinFirmware || flavor == gcfKlipper || flavor == gcfRepRapFirmware
                                   || flavor == gcfRepetier);

    // Add/delete Kinematics page according to is_marlin_flavor
    std::size_t existed_page = 0;
    for (std::size_t i = n_before_extruders; i < m_pages.size(); ++i) // first make sure it's not there already
        if (m_pages[i]->title().find("Motion ability") != std::string::npos) {
            existed_page = i;
            break;
        }

    if (existed_page < n_before_extruders && (is_marlin_flavor || from_initial_build)) {
        auto page = build_kinematics_page();
        if (!(from_initial_build && !is_marlin_flavor))
            m_pages.insert(m_pages.begin() + n_before_extruders, page);
    }

if (is_marlin_flavor)
    n_before_extruders++;
    const std::size_t n_after_single_extruder_MM = 2; //	Count of pages after single_extruder_multi_material page

    if (from_initial_build) {
        // create a page, but pretend it's an extruder page, so we can add it to m_pages ourselves
        auto page     = add_options_page("Multimaterial", "custom-gcode_multi_material", true); // ORCA: icon only visible on placeholders
        auto optgroup = page->new_optgroup("Single extruder multi-material setup", "param_multi_material");
        optgroup->append_single_option_line("single_extruder_multi_material", "printer_multimaterial_setup#single-extruder-multi-material");
        ConfigOptionDef def;
        def.type    = coInt, def.set_default_value(new ConfigOptionInt((int) m_extruders_count));
        def.label   = "Extruders";
        def.tooltip = "Number of extruders of the printer.";
        def.min     = 1;
        def.max     = MAXIMUM_EXTRUDER_NUMBER;
        def.mode    = comAdvanced;
        def.opt_key = "extruders_count";
        Option option(def, "extruders_count");
        optgroup->append_single_option_line(option, "printer_multimaterial_setup#extruders");

        // Orca: rebuild missed extruder pages
        optgroup->m_on_change = [this](const std::string& opt_key, const boost::any& value) {
            if (opt_key == "extruders_count" || opt_key == "single_extruder_multi_material") {
                const std::size_t extruders_count = opt_key == "extruders_count" ? std::size_t(boost::any_cast<int>(value)) : m_extruders_count;
                const std::size_t old_extruders_count = m_extruders_count;
                extruders_count_changed(extruders_count);
                init_options_list(); // m_options_list should be updated before UI updating
                update_dirty();
                // Orca: the variant switches (here, Process in the sidebar, ...) list one option per extruder.
                if (m_extruders_count != old_extruders_count)
                    update_all_extruder_variants();
                if (opt_key == "single_extruder_multi_material") { // the single_extruder_multimaterial was added to force pages
                    on_value_change(opt_key, value);               // rebuild - let's make sure the on_value_change is not skipped

                    if (boost::any_cast<bool>(value) && m_extruders_count > 1) {
                        // Orca: we use a different logic here. If SEMM is enabled, we set extruder count to 1.
                        extruders_count_changed(1);
                        update_all_extruder_variants();
                    }

                    m_preset_bundle->update_compatible(PresetSelectCompatibleType::Never);
                }
            }
            else {
                update_dirty();
                on_value_change(opt_key, value);
            }
        };
        optgroup->append_single_option_line("manual_filament_change", "printer_multimaterial_setup#manual-filament-change");
        optgroup->append_single_option_line("bed_temperature_formula", "printer_basic_information_advanced#bed-temperature-type");

        optgroup = page->new_optgroup("Wipe tower", "param_tower");
        optgroup->append_single_option_line("wipe_tower_type", "printer_multimaterial_wipe_tower");
        optgroup->append_single_option_line("purge_in_prime_tower", "printer_multimaterial_wipe_tower#purge-in-prime-tower");
        optgroup->append_single_option_line("enable_filament_ramming", "printer_multimaterial_wipe_tower#enable-filament-ramming");
        optgroup->append_single_option_line("tool_change_on_wipe_tower", "printer_multimaterial_wipe_tower#tool-change-on-wipe-tower");
        optgroup->append_single_option_line("wait_for_temp_on_wipe_tower", "printer_multimaterial_wipe_tower#wait-for-temperature-on-wipe-tower");

        // Orca-Belt: belt printers replace the classic wipe tower with an
        // auto-generated purge prism; this is its enable (gated to belt printers
        // in toggle_options()).
        optgroup = page->new_optgroup("Belt purge tower", "param_tower");
        optgroup->append_single_option_line("enable_belt_purge_tower", "printer_multimaterial_wipe_tower#belt-purge-tower");


        optgroup = page->new_optgroup("Single extruder multi-material parameters", "param_settings");
        optgroup->append_single_option_line("cooling_tube_retraction", "printer_multimaterial_semm_parameters#cooling-tube-position");
        optgroup->append_single_option_line("cooling_tube_length", "printer_multimaterial_semm_parameters#cooling-tube-length");
        optgroup->append_single_option_line("parking_pos_retraction", "printer_multimaterial_semm_parameters#filament-parking-position");
        optgroup->append_single_option_line("extra_loading_move", "printer_multimaterial_semm_parameters#extra-loading-distance");
        optgroup->append_single_option_line("high_current_on_filament_swap", "printer_multimaterial_semm_parameters#high-extruder-current-on-filament-swap");

        optgroup = page->new_optgroup("Advanced", "param_advanced");
        optgroup->append_single_option_line("machine_load_filament_time", "printer_multimaterial_advanced#filament-load-time");
        optgroup->append_single_option_line("machine_unload_filament_time", "printer_multimaterial_advanced#filament-unload-time");
        optgroup->append_single_option_line("machine_tool_change_time", "printer_multimaterial_advanced#tool-change-time");

        // IDEX/IQEX (IMEX) parallel printing configuration
        optgroup = page->new_optgroup("IDEX/IQEX Configuration", "param_advanced");
        optgroup->append_single_option_line("is_imex", "printer_multimaterial_idex_iqex#idexiqex-printer");
        optgroup->append_single_option_line("imex_firmware_managed_zones", "printer_multimaterial_idex_iqex#firmware-managed-zones");
        optgroup->append_single_option_line("imex_gantry_count", "printer_multimaterial_idex_iqex#gantry-count");
        optgroup->append_single_option_line("imex_tools_per_gantry", "printer_multimaterial_idex_iqex#tools-per-gantry");
        optgroup->append_single_option_line("imex_tool_layout", "printer_multimaterial_idex_iqex#tool-1-position");
        optgroup->append_single_option_line("imex_nozzle_clearance_x", "printer_multimaterial_idex_iqex#nozzle-clearance-x");
        optgroup->append_single_option_line("imex_nozzle_clearance_y", "printer_multimaterial_idex_iqex#nozzle-clearance-y");
        optgroup->append_single_option_line("imex_carriage_margin", "printer_multimaterial_idex_iqex#safety-margin");
        {
            // Toggle for pre-slice IMEX safety warnings (stored in app_config, not printer profile):
            // a line of no option whose widget is the check box, which the app draws.
            Line line = Line{ "Pre-slice warnings",
                              "Show a warning dialog before slicing if IDEX/IQEX parallel mode "
                              "concerns are detected (bed temperature conflicts, filament type "
                              "mismatches, multi-material conflicts). Can be suppressed from the "
                              "dialog itself. Re-enable here if suppressed accidentally." };
            line.label_path = "printer_multimaterial_idex_iqex#pre-slice-warnings";
            line.widget = SettingWidget::imex_pre_slice_warnings;
            optgroup->append_line(line);
        }
        optgroup->append_single_option_line("imex_viz_theme", "printer_multimaterial_idex_iqex#visualization-theme");
        {
            // In the configuration group rather than a group of its own: a full-width widget line
            // records no mode, so a group holding only this line would show in every mode.
            // The widget is IMEXModesCtrl, which the app draws from the line's options: the
            // three vectors it loads from the config (load_from_config()) and writes back
            // (on_change, set_imex_modes()).
            Line line = Line{ "Modes", "" };
            line.full_width = 1;
            line.widget = SettingWidget::imex_modes;
            for (const char* key : {"imex_mode_names", "imex_mode_active_tools", "imex_mode_gcodes"})
                line.append_option(optgroup->get_option(key));
            optgroup->append_line(line);
        }

        m_pages.insert(m_pages.end() - n_after_single_extruder_MM, page);
    }

    // Orca: a single "Extruder" page serves all extruders. Its controls are created once for extruder 0;
    // switch_excluder() re-targets them to the extruder selected on the variant switch (m_extruder_switch),
    // which the printer tab shows on this page too.
    if (extruder_page() == nullptr && m_extruders_count > 0) {
        const int extruder_idx = 0;
        auto page = add_options_page("Extruder", "custom-gcode_extruder", true); // ORCA: icon only visible on placeholders
        m_pages.insert(m_pages.begin() + n_before_extruders, page);

        auto optgroup = page->new_optgroup("Basic information", "param_information", -1, true);
            optgroup->append_single_option_line("nozzle_diameter", "printer_extruder_basic_information#nozzle-diameter", extruder_idx);
            optgroup->append_single_option_line("nozzle_type", "printer_basic_information_accessory#nozzle-type", extruder_idx);

            optgroup->append_single_option_line("nozzle_volume", "printer_extruder_basic_information#nozzle-volume", extruder_idx);
            optgroup->append_single_option_line("extruder_printable_height", "printer_extruder_basic_information#extruder-layer-height-limits", extruder_idx);
            Option option         = optgroup->get_option("extruder_printable_area", extruder_idx);
            option.opt.full_width = true;
            optgroup->append_single_option_line(option, "printer_extruder_basic_information#extruder-printable-area");

            Option exclusion_option = optgroup->get_option("extruder_bed_exclude_volumes", extruder_idx);
            exclusion_option.opt.full_width = true;
            optgroup->append_single_option_line(exclusion_option, "printer_basic_information_printable_space#toolhead-collision-volumes");

            optgroup->m_on_change = [this](const std::string& opt_key, const boost::any& value)
            {
                // The page edits the extruder selected on the variant switch.
                const std::size_t extruder_idx = std::size_t(get_current_active_extruder());
                const bool is_SEMM = m_config->opt_bool("single_extruder_multi_material");
                const bool independent_nozzles = m_preset_bundle && m_preset_bundle->is_bbl_vendor() && m_extruders_count > 1;
                if (is_SEMM && m_extruders_count > 1 && !independent_nozzles && boost::starts_with(opt_key, "nozzle_diameter"))
                {
                    const double new_nd = boost::any_cast<double>(value);
                    std::vector<double> nozzle_diameters = static_cast<const ConfigOptionFloats*>(m_config->option("nozzle_diameter"))->values;

                    // if value was changed
                    if (fabs(nozzle_diameters[extruder_idx == 0 ? 1 : 0] - new_nd) > EPSILON)
                    {
                        DynamicPrintConfig new_conf = *m_config;
                        if (m_dialogs.ask("nozzle_diameter_semm",
                                          {ui_text("This is a single extruder multi-material printer, diameters of all extruders will be set to the "
                                                   "new value. Do you want to proceed?")},
                                          {ui_text("Nozzle diameter")})) {
                            for (std::size_t i = 0; i < nozzle_diameters.size(); i++) {
                                if (i == extruder_idx)
                                    continue;
                                nozzle_diameters[i] = new_nd;
                            }
                        }
                        else
                            nozzle_diameters[extruder_idx] = nozzle_diameters[extruder_idx == 0 ? 1 : 0];

                        new_conf.set_key_value("nozzle_diameter", new ConfigOptionFloats(nozzle_diameters));
                        load_config(new_conf);
                    }
                }

                update_dirty();
                on_value_change(opt_key, value);
                update();
            };

            optgroup = page->new_optgroup("Layer height limits", "param_layer_height");
            optgroup->append_single_option_line("min_layer_height", "printer_extruder_basic_information#extruder-layer-height-limits", extruder_idx);
            optgroup->append_single_option_line("max_layer_height", "printer_extruder_basic_information#extruder-layer-height-limits", extruder_idx);

            optgroup = page->new_optgroup("Position", "param_position");
            optgroup->append_single_option_line("extruder_offset", "printer_extruder_basic_information#extruder-offset-position", extruder_idx);

            //BBS: don't show retract related config menu in machine page
            // These optgroups are built from publishable_printer_retraction/z_hop_options() so the
            // published-3MF printer allowlist (their union in libslic3r/PublishSettings.hpp) can
            // never drift from what the machine page actually shows.
            optgroup = page->new_optgroup("Retraction", "param_retraction");
            for (const PublishablePrinterOption& opt : publishable_printer_retraction_options())
                optgroup->append_single_option_line(opt.key, opt.icon, extruder_idx);

            optgroup = page->new_optgroup("Z-Hop", "param_extruder_lift_enforcement");
            for (const PublishablePrinterOption& opt : publishable_printer_z_hop_options())
                optgroup->append_single_option_line(opt.key, opt.icon, extruder_idx);

            optgroup = page->new_optgroup("Retraction when switching material", "param_retraction_material_change");
            optgroup->append_single_option_line("retract_length_toolchange", "printer_extruder_retraction#retraction-when-switching-materials", extruder_idx);
            optgroup->append_single_option_line("retract_restart_extra_toolchange", "printer_extruder_retraction#retraction-when-switching-materials", extruder_idx);
            // do not display this params now
            optgroup->append_single_option_line("long_retractions_when_cut", "printer_extruder_retraction#long-retraction-when-cut-beta", extruder_idx);
            optgroup->append_single_option_line("retraction_distances_when_cut", "printer_extruder_retraction#long-retraction-when-cut-beta", extruder_idx);
    }

    m_extruders_count_old = m_extruders_count;

    // Reload preset pages with current configuration values
    reload_config();
}

// this gets executed after preset is loaded and before GUI fields are updated
void TabPrinter::on_preset_loaded()
{
    // R8: reset the belt-tilt transition tracking to reflect the freshly loaded preset WITHOUT
    // running update_fff()'s reset logic: a preset switch (belt preset -> non-belt preset)
    // enters update_fff() with was_belt_printer false, so the belt->off clear branch is skipped and
    // the newly loaded preset's manual tilt is preserved. An in-place belt toggle does NOT go through
    // here (only through on_value_change->update), so was_belt_printer stays true there and the clear
    // still fires. Seed belt_synced_tilt from the loaded tilt as a safeguard.
    m_state.was_belt_printer = m_config->opt_bool("belt_printer");
    m_state.belt_synced_tilt_x = m_config->opt_float("build_plate_tilt_x");
    m_state.belt_synced_tilt_y = m_config->opt_float("build_plate_tilt_y");

    // Orca
    //update nozzle_volume_type
    const Preset& current_printer = m_preset_bundle->printers.get_selected_preset();
    const Preset* base_printer = m_preset_bundle->printers.get_preset_base(current_printer);
    if (base_printer == nullptr)
        base_printer = &current_printer;
    const std::string base_name = base_printer->name;
    // update the extruders count field
    const auto* nozzle_diameter = dynamic_cast<const ConfigOptionFloats*>(m_config->option("nozzle_diameter"));
    const std::size_t extruders_count = nozzle_diameter->values.size();
    // update the GUI field according to the number of nozzle diameters supplied
    if (m_extruders_count != extruders_count)
        extruders_count_changed(extruders_count);

    m_extruder_variant_list = m_config->option<ConfigOptionStrings>("printer_extruder_variant")->values;

    if (base_name != m_state.base_preset_name) {
        bool use_default_nozzle_volume_type = true;
        m_state.base_preset_name = base_name;
        const std::string prev_nozzle_volume_type = m_app_config.get_nozzle_volume_types_from_config(base_name);
        if (!prev_nozzle_volume_type.empty()) {
            auto* nozzle_volume_type_option = m_preset_bundle->project_config.option<ConfigOptionEnumsGeneric>("nozzle_volume_type");
            if (nozzle_volume_type_option->deserialize(prev_nozzle_volume_type)) {
                use_default_nozzle_volume_type = false;
            }
        }
        if (use_default_nozzle_volume_type) {
            m_preset_bundle->project_config.option<ConfigOptionEnumsGeneric>("nozzle_volume_type")->values =
                current_printer.config.option<ConfigOptionEnumsGeneric>("default_nozzle_volume_type")->values;
        }

        // Changing printer model drops any Filament Track Switch context from the previous
        // printer; clear both device-derived flags so a switch-less printer never inherits a
        // stale installed/active state (re-derived by device sync when a printer is connected).
        if (auto* has_switcher = m_preset_bundle->project_config.opt<ConfigOptionBool>("has_filament_switcher"))
            has_switcher->value = false;
        if (auto* dynamic_map = m_preset_bundle->project_config.opt<ConfigOptionBool>("enable_filament_dynamic_map"))
            dynamic_map->value = false;
    }

    // Purge mode selection is only meaningful for printers with multiple sub-nozzles per
    // extruder (prime saving) or fast-purge support; reset stale project values that the
    // current printer cannot honor. (The sidebar's purge mode button and its nozzle-count
    // badges, which the desktop app updates here, are not in the app yet.)
    auto extruder_max_nozzle_count = current_printer.config.option<ConfigOptionIntsNullable>("extruder_max_nozzle_count");
    bool has_multiple_nozzle = extruder_max_nozzle_count &&
        std::any_of(extruder_max_nozzle_count->values.begin(), extruder_max_nozzle_count->values.end(),
                    [](int v) { return v > 1 && v != ConfigOptionIntsNullable::nil_value(); });
    auto support_fast_purge_opt = current_printer.config.option<ConfigOptionBool>("support_fast_purge_mode");
    bool support_fast_purge     = support_fast_purge_opt ? support_fast_purge_opt->value : false;
    bool show_purge_mode        = has_multiple_nozzle || support_fast_purge;
    if (auto *prime_volume_mode = m_preset_bundle->project_config.option<ConfigOptionEnum<PrimeVolumeMode>>("prime_volume_mode")) {
        if (!show_purge_mode)
            prime_volume_mode->value = PrimeVolumeMode::pvmDefault;
        else if (!has_multiple_nozzle && prime_volume_mode->value == PrimeVolumeMode::pvmSaving)
            prime_volume_mode->value = PrimeVolumeMode::pvmDefault;
        else if (!support_fast_purge && prime_volume_mode->value == PrimeVolumeMode::pvmFast)
            prime_volume_mode->value = PrimeVolumeMode::pvmDefault;
    }
}

void TabPrinter::reload_config()
{
    Tab::reload_config();
}

PresetSettings TabPrinter::describe()
{
    PresetSettings result = Tab::describe();
    // "extruders_count" is no setting of the preset, so it has no value of its
    // own to show; the desktop app pushes the count into the field itself
    // (TabPrinter::reload_config and activate_selected_page).
    for (SettingState& state : result.settings) {
        if (state.key == "extruders_count") {
            state.value = std::to_string(m_extruders_count);
        }
    }
    return result;
}

void TabPrinter::update_input_shaper_menu(const GCodeFlavor flavor)
{
    if (m_presets->get_edited_preset().printer_technology() != ptFFF)
        return;

    const std::vector<InputShaperType> allowed = input_shaper_types_for_flavor(flavor);
    if (allowed.empty())
        return;

    const InputShaperType current = m_config->opt_enum<InputShaperType>("input_shaping_type");
    const bool needs_reset = std::find(allowed.begin(), allowed.end(), current) == allowed.end();
    const InputShaperType desired = needs_reset ? allowed.front() : current;

    if (needs_reset && current != desired) {
        DynamicPrintConfig new_conf = *m_config;
        new_conf.set_key_value("input_shaping_type", new ConfigOptionEnum<InputShaperType>(desired));
        m_config_manipulation.apply(m_config, &new_conf);
    }

    if (m_active_page == nullptr)
        return;
    const std::string field = m_active_page->get_field("input_shaping_type");
    if (field.empty())
        return;

    std::vector<int> set;
    set.reserve(allowed.size());
    for (const InputShaperType type : allowed)
        set.push_back(int(type));
    set_choices(field, "input_shaping_type", set);
}

void TabPrinter::on_gcode_flavor_changed()
{
    const auto* flavor_option = m_config->option<ConfigOptionEnum<GCodeFlavor>>("gcode_flavor");
    if (flavor_option == nullptr)
        return;
    update_input_shaper_menu(flavor_option->value);
}

void TabPrinter::toggle_options()
{
    if (m_active_page == nullptr || m_presets->get_edited_preset().printer_technology() == ptSLA)
        return;

    //BBS: whether the preset is Bambu Lab printer
    bool is_BBL_printer = false;
    if (m_preset_bundle != nullptr) {
       is_BBL_printer = m_preset_bundle->is_bbl_vendor();
    }

    const bool have_multiple_extruders = true;
    if (m_active_page->title() == "Basic information") {
        const auto& printer_cfg = m_preset_bundle->printers.get_edited_preset().config;

        // SoftFever: hide BBL specific settings
        for (auto el : {"scan_first_layer", "bbl_calib_mark_logo", "bbl_use_printhost"})
            toggle_line(el, is_BBL_printer, -1, ui_text("This setting requires a Bambu Lab printer."));

        // SoftFever: hide non-BBL settings
        for (auto el : {"use_firmware_retraction", "use_relative_e_distances", "support_multi_bed_types", "pellet_modded_printer", "bed_mesh_max", "bed_mesh_min", "bed_mesh_probe_distance", "adaptive_bed_mesh_margin", "thumbnails"})
          toggle_line(el, !is_BBL_printer, -1, ui_text("This setting is unavailable for Bambu Lab printers."));

        const bool gcf_is_marlin_firmware = m_config->option<ConfigOptionEnum<GCodeFlavor>>("gcode_flavor")->value == GCodeFlavor::gcfMarlinFirmware;
        toggle_line("enable_power_loss_recovery", is_BBL_printer || gcf_is_marlin_firmware, -1,
            ui_text("Power loss recovery requires a Bambu Lab printer or the Marlin firmware G-code flavor."));

        // Belt printer: show belt-specific settings only when belt_printer is enabled.
        const bool is_belt = m_config->opt_bool("belt_printer");
        const UiText belt_plate_tilt_reason = ui_text("Build plate tilt is derived from the belt tilt on belt printers.");
        // update_fff() derives build_plate_tilt_{x,y} from the belt tilt on a belt
        // printer, so an edit here would be overwritten; keep them read-only there.
        toggle_option("build_plate_tilt_x", !is_belt, -1, belt_plate_tilt_reason);
        toggle_option("build_plate_tilt_y", !is_belt, -1, belt_plate_tilt_reason);
        const bool expert_or_above = (m_mode >= comExpert);
        const UiText belt_printer_reason = ui_text("Enable belt printer mode to use this setting.");
        toggle_line("belt_printer_infinite_y", is_belt, -1, belt_printer_reason);
        // Belt tilt: the sole mesh-side belt transform (visible by default in belt mode).
        toggle_line("belt_slice_rotation_angle", is_belt, -1, belt_printer_reason);
        toggle_line("belt_slice_rotation", is_belt, -1, belt_printer_reason);

        // Remap, back-transform, and global mesh-transforms toggles are gated by belt
        // mode here; finer mode-based visibility is handled by each option's
        // ConfigOptionMode in PrintConfig.cpp. The axis remap is Develop-only: a
        // printer profile sets it once for its kinematics, and a wrong value sends
        // the gantry outside the machine.
        for (auto el : {"gcode_remap_x", "gcode_remap_y", "gcode_remap_z"})
            toggle_line(el, is_belt, -1, belt_printer_reason);

        // Rotation is the only mesh-side belt transform.  Gray out its angle when no
        // rotation axis is selected.
        const auto rot_axis = m_config->option<ConfigOptionEnum<BeltRotationAxis>>("belt_slice_rotation")->value;
        toggle_option("belt_slice_rotation_angle",  is_belt && rot_axis != BeltRotationAxis::None, -1,
            ui_text("Enable belt printer mode and select a belt rotation axis to edit its angle."));

        // Machine-frame transform: derived from the belt tilt.  Only the expert
        // decouple override is exposed; its angle is shown only when decoupled.
        toggle_line("belt_frame_tilt_decouple", is_belt && expert_or_above, -1,
            ui_text("Enable belt printer mode and select Expert or Developer settings visibility to use this setting."));
        toggle_line("belt_frame_tilt_angle",
                    is_belt && expert_or_above && m_config->opt_bool("belt_frame_tilt_decouple"), -1,
            ui_text("Enable belt printer mode, select Expert or Developer settings visibility, and decouple the machine frame tilt to edit its angle."));


        toggle_line("belt_support_floor_offset", is_belt, -1, belt_printer_reason);
        const bool support_parallel_printheads = printer_cfg.opt_bool("support_parallel_printheads");
        toggle_line("parallel_printheads_count", support_parallel_printheads, -1, ui_text("Enable support for parallel printheads to edit their count."));

        const std::size_t exclusion_extruder_count = m_preset_bundle->get_printer_extruder_count();
        // UI visibility follows the selected mode even before any volumes are
        // entered. The runtime resolver still ignores empty configurations.
        const BedExcludeVolumeMode exclusion_mode = m_config->opt_enum<BedExcludeVolumeMode>("bed_exclude_volume_mode");
        // Legacy areas and collision volumes are additive. Keep the established
        // material keep-out editable while the opt-in motion constraints exist.
        toggle_option("bed_exclude_area", true);
        toggle_line("bed_exclude_volume_mode", exclusion_extruder_count > 1, -1,
            ui_text("Collision volume mode selection requires multiple extruders."));
        toggle_line("bed_exclude_volumes", exclusion_extruder_count <= 1 || exclusion_mode != BedExcludeVolumeMode::PerExtruder, -1,
            ui_text("Select a shared collision volume mode or use a single-extruder printer to edit this setting."));

        toggle_line("fan_direction", m_config->opt_bool("auxiliary_fan"), -1, ui_text("Enable the auxiliary fan to edit its direction."));

        // The cooling filter and air filtration are alternative accessories: show only the one the printer supports.
        toggle_line("support_air_filtration", !m_config->opt_bool("support_cooling_filter"), -1,
            ui_text("Air filtration and the cooling filter are alternative accessories; disable cooling filter support to use air filtration."));
        toggle_line("cooling_filter_enabled", m_config->opt_bool("support_cooling_filter"), -1,
            ui_text("Enable cooling filter support in the printer profile to use this setting."));
    }


    if (m_active_page->title() == "Machine G-code") {
        const std::string printer_type = m_preset_bundle->printers.get_edited_preset().get_printer_type(m_preset_bundle);
        toggle_line("wrapping_detection_gcode", support_wrapping_detection(printer_type), -1,
            ui_text("The selected printer does not support wrapping detection."));
    }

    if (m_active_page->title() == "Multimaterial") {
        // Orca-Belt: belt printers use the belt purge tower instead of the classic
        // wipe tower — show its enable only on belt printers, and hide the classic
        // wipe-tower fields there (the classic tower's G-code bypasses the belt transform).
        const bool is_belt_printer = m_config->opt_bool("belt_printer");
        toggle_line("enable_belt_purge_tower", is_belt_printer, -1, ui_text("Enable belt printer mode to use the belt purge tower."));

        const bool supports_wipe_tower_2 = !is_BBL_printer && m_config->opt_enum<WipeTowerType>("wipe_tower_type") == WipeTowerType::Type2;
        toggle_line("wipe_tower_type", !is_BBL_printer && !is_belt_printer, -1,
            ui_text("Wipe tower type selection is unavailable for Bambu Lab printers and belt printers."));
        // SoftFever: hide specific settings for BBL printer
        for (auto el : {
                 "enable_filament_ramming",
                 "cooling_tube_retraction",
                 "cooling_tube_length",
                 "parking_pos_retraction",
                 "extra_loading_move",
                 "high_current_on_filament_swap",
             })
            toggle_option(el, supports_wipe_tower_2, -1, ui_text("Select wipe tower Type 2 on a non-Bambu printer to use this setting."));

        const auto bSEMM = m_config->opt_bool("single_extruder_multi_material");
        if (!bSEMM && m_config->opt_bool("manual_filament_change")) {
            DynamicPrintConfig new_conf = *m_config;
            new_conf.set_key_value("manual_filament_change", new ConfigOptionBool(false));
            load_config(new_conf);
        }
        toggle_option("extruders_count", !bSEMM, -1, ui_text("Extruder count cannot be edited in single extruder multimaterial mode."));
        toggle_option("manual_filament_change", bSEMM, -1, ui_text("Enable single extruder multimaterial mode to use manual filament changes."));
        toggle_option("purge_in_prime_tower", bSEMM && supports_wipe_tower_2, -1,
            ui_text("Enable single extruder multimaterial mode with wipe tower Type 2 on a non-Bambu printer to use this setting."));

        // IDEX/IQEX: show carriage config options only when is_imex is enabled
        const bool is_imex = m_config->opt_bool("is_imex");
        const UiText imex_reason = ui_text("Enable IDEX/IQEX printer mode to use this setting.");
        for (auto el : {"imex_gantry_count", "imex_tools_per_gantry",
                        "imex_nozzle_clearance_x", "imex_nozzle_clearance_y",
                        "imex_carriage_margin"})
            toggle_option(el, is_imex, -1, imex_reason);
        toggle_option("imex_tool_layout", is_imex, -1, imex_reason);
        toggle_option("imex_viz_theme",   is_imex, -1, imex_reason);
        toggle_option("imex_firmware_managed_zones", is_imex, -1, imex_reason);
        // m_imex_modes_ctrl->set_applicable(is_imex): the modes table hides on another printer.
        toggle_line("imex_mode_names", is_imex, -1, imex_reason);

        // IDEX/IQEX: the tool_layout dropdown carries 4 corner values
        // (front-left / front-right / rear-left / rear-right) in storage, but front/rear
        // is meaningless on single-gantry setups. Collapse the dropdown to just two
        // items ("Left" / "Right") when imex_gantry_count == 1 — mapped to front-left
        // and front-right internally — and normalize any stored rear-* selection to its
        // front-* equivalent so the displayed selection always matches the stored value.
        if (is_imex) {
            if (const std::string layout_field = m_active_page->get_field("imex_tool_layout"); !layout_field.empty()) {
                const int gantry_count = std::max(1, m_config->opt_int("imex_gantry_count"));
                const int current_val = static_cast<int>(m_config->opt_enum<ImexToolLayout>("imex_tool_layout"));

                // Normalize rear-* → front-* when collapsing to 1 gantry.
                if (gantry_count == 1 && (current_val == static_cast<int>(ImexToolLayout::RearLeft)
                                       || current_val == static_cast<int>(ImexToolLayout::RearRight))) {
                    const ImexToolLayout normalized = (current_val == static_cast<int>(ImexToolLayout::RearLeft))
                                                    ? ImexToolLayout::FrontLeft
                                                    : ImexToolLayout::FrontRight;
                    DynamicPrintConfig new_conf = *m_config;
                    new_conf.set_key_value("imex_tool_layout", new ConfigOptionEnum<ImexToolLayout>(normalized));
                    load_config(new_conf);
                }

                const ConfigOptionDef* def = print_config_def.get("imex_tool_layout");
                SettingChoices choices;
                if (gantry_count >= 2) {
                    choices.values = {def->enum_values[0], def->enum_values[1], def->enum_values[2], def->enum_values[3]};
                    choices.labels = {"Front-left", "Front-right", "Rear-left", "Rear-right"};
                } else {
                    choices.values = {def->enum_values[0], def->enum_values[1]};
                    choices.labels = {"Left", "Right"};
                }
                m_choices[layout_field] = std::move(choices);
            }
        }

        // Orca: "Tool change on wipe tower" only makes sense for multi-extruder (multi-toolhead) printers
        // using a Type 2 wipe tower. SEMM already always travels to the tower as part of the purge,
        // so the option is irrelevant there.
        const std::size_t extruders_count = m_config->option<ConfigOptionFloats>("nozzle_diameter")->size();
        const UiText tool_change_tower_reason = ui_text("Use multiple extruders with wipe tower Type 2 on a non-Bambu printer and disable single extruder multimaterial mode.");
        toggle_option("tool_change_on_wipe_tower", !bSEMM && supports_wipe_tower_2 && extruders_count > 1, -1, tool_change_tower_reason);
        toggle_option("wait_for_temp_on_wipe_tower", !bSEMM && supports_wipe_tower_2 && extruders_count > 1, -1, tool_change_tower_reason);
    }
    if (m_active_page->title() == "Extruder" && m_extruders_count > 0)
    {
        // Orca: the single Extruder page edits the extruder selected on the variant switch; its
        // controls carry field index 0 (i), the values are read for `extruder`.
        const int i = 0;
        const std::size_t extruder = std::min<std::size_t>(std::size_t(get_current_active_extruder()), m_extruders_count - 1);
        const int variant_index = extruder_variant_index(int(extruder));
        const bool have_retract_length = m_config->opt_float("retraction_length", variant_index) > 0;
        const UiText retraction_reason = ui_text("Set retraction length above zero or enable firmware retraction to use this setting.");

        const UiText extruder_geometry_reason = ui_text("The extruder printable area and height are fixed by the printer profile.");
        toggle_option("extruder_printable_area", false, i, extruder_geometry_reason);          // disable
        const UiText dual_extruder_reason = ui_text("This setting is shown for printers with exactly two extruders.");
        toggle_line("extruder_printable_area", m_preset_bundle->get_printer_extruder_count() == 2, i,
            dual_extruder_reason);  //hide
        const bool per_extruder_exclusions =
            m_config->opt_enum<BedExcludeVolumeMode>("bed_exclude_volume_mode") == BedExcludeVolumeMode::PerExtruder;
        toggle_line("extruder_bed_exclude_volumes", m_preset_bundle->get_printer_extruder_count() > 1 && per_extruder_exclusions, i,
            ui_text("Select per-extruder collision volumes on a printer with multiple extruders to edit this setting."));
        toggle_option("extruder_printable_height", false, i, extruder_geometry_reason);
        toggle_line("extruder_printable_height", m_preset_bundle->get_printer_extruder_count() == 2, i, dual_extruder_reason);

        // when using firmware retraction, firmware decides retraction length
        const bool use_firmware_retraction = m_config->opt_bool("use_firmware_retraction");
        toggle_option("retract_length", !use_firmware_retraction, i, ui_text("Retraction length is controlled by the firmware while firmware retraction is enabled."));

        // user can customize travel length if we have retraction length or we"re using
        // firmware retraction
        toggle_option("retraction_minimum_travel", have_retract_length || use_firmware_retraction, i, retraction_reason);

        // user can customize other retraction options if retraction is enabled
        //BBS
        const bool retraction = have_retract_length || use_firmware_retraction;
        std::vector<std::string> vec = {"z_hop", "retract_when_changing_layer"};
        for (auto el : vec)
            toggle_option(el, retraction, i, retraction_reason);

        // retract lift above / below + enforce only applies if using retract lift
        vec.resize(0);
        vec = {"retract_lift_above", "retract_lift_below", "retract_lift_enforce"};
        for (auto el : vec)
          toggle_option(el, retraction && (m_config->opt_float("z_hop", variant_index) > 0), i,
              ui_text("Enable retraction and set Z hop above zero to use this setting."));

        // some options only apply when not using firmware retraction
        vec.resize(0);
        vec = {"retraction_speed", "deretraction_speed", "retract_before_wipe", "retract_after_wipe",
               "retract_length", "retract_restart_extra", "wipe_distance"};
        for (auto el : vec)
            //BBS
            toggle_option(el, retraction && !use_firmware_retraction, i,
                ui_text("Set retraction length above zero and disable firmware retraction to edit this setting."));

        const bool wipe = retraction && m_config->opt_bool("wipe", variant_index);

        // Orca:
        const double retract_before_wipe = m_config->option<ConfigOptionPercents>("retract_before_wipe")->get_at(variant_index);
        const double retract_after_wipe  = m_config->option<ConfigOptionPercents>("retract_after_wipe")->get_at(variant_index);

        toggle_option("retract_before_wipe", wipe && !is_approx(retract_after_wipe, 100.), i,
            // xgettext:no-c-format, no-boost-format
            ui_text("Enable retraction and wiping, and set retract after wipe below 100% to edit retract before wipe."));
        toggle_option("retract_after_wipe", wipe && !is_approx(retract_before_wipe, 100.), i,
            // xgettext:no-c-format, no-boost-format
            ui_text("Enable retraction and wiping, and set retract before wipe below 100% to edit retract after wipe."));

        if (use_firmware_retraction && wipe && retract_before_wipe < 100.0) {
            DynamicPrintConfig new_conf = *m_config;
            if (m_dialogs.ask("firmware_retraction_wipe",
                              {ui_text("The Retract before wipe option could be only 100% when using the Firmware Retraction mode.\n"
                                       "\nShall I set it to 100% in order to enable Firmware Retraction?")},
                              {ui_text("Firmware Retraction")})) {
                auto* wipe_option = static_cast<ConfigOptionBools*>(m_config->option("wipe")->clone());
                auto* retract_before_wipe_option = static_cast<ConfigOptionPercents*>(m_config->option("retract_before_wipe")->clone());
                for (std::size_t w = 0; w < wipe_option->values.size(); w++) {
                    wipe_option->values[w] = false;
                    retract_before_wipe_option->values[w] = 100.0;
                }
                new_conf.set_key_value("wipe", wipe_option);
                new_conf.set_key_value("retract_before_wipe", retract_before_wipe_option);
            }
            else {
                new_conf.set_key_value("use_firmware_retraction", new ConfigOptionBool(false));
            }
            load_config(new_conf);
        }
        // BBS
        toggle_option("wipe_distance", wipe, i, ui_text("Enable retraction and wiping to edit wipe distance."));

        toggle_option("retract_length_toolchange", have_multiple_extruders, i, ui_text("This setting requires multiple extruders."));

        const bool toolchange_retraction = m_config->opt_float("retract_length_toolchange", variant_index) > 0;
        toggle_option("retract_restart_extra_toolchange", have_multiple_extruders && toolchange_retraction, i,
            ui_text("Use multiple extruders and set tool change retraction length above zero to edit this setting."));

        toggle_option("long_retractions_when_cut", !use_firmware_retraction && m_config->opt_int("enable_long_retraction_when_cut"), i,
            ui_text("Disable firmware retraction and allow long retraction when cutting to use this setting."));
        toggle_line("retraction_distances_when_cut", m_config->opt_bool("long_retractions_when_cut", variant_index), i,
            ui_text("Enable long retraction when cutting to edit the retraction distance."));

        toggle_option("travel_slope", ZHopType(m_config->opt_enum("z_hop_types", (unsigned int) variant_index)) != ZHopType::zhtNormal, i,
            ui_text("Select a Z hop type other than Normal to edit travel slope."));
    }

    if (m_active_page->title() == "Motion ability") {
        const auto gcf = m_config->option<ConfigOptionEnum<GCodeFlavor>>("gcode_flavor")->value;
        update_input_shaper_menu(gcf);

        // Orca: use booleans to avoid repeated comparisons with enum values
        const bool gcf_is_marlin_legacy = gcf == GCodeFlavor::gcfMarlinLegacy;
        const bool gcf_is_marlin_firmware = gcf == GCodeFlavor::gcfMarlinFirmware;
        const UiText marlin_firmware_reason = ui_text("This setting requires the Marlin firmware G-code flavor.");
        const bool gcf_is_klipper = gcf == GCodeFlavor::gcfKlipper;
        const bool gcf_is_reprap_firmware = gcf == GCodeFlavor::gcfRepRapFirmware;

        const UiText travel_acceleration_reason = ui_text("Travel acceleration limits are unavailable for the Marlin legacy and Klipper G-code flavors.");
        // Keep unsupported motion limits visible so their disabled tooltips explain the firmware requirement.
        toggle_option("machine_max_acceleration_travel", !gcf_is_marlin_legacy && !gcf_is_klipper, 0, travel_acceleration_reason);
        toggle_option("machine_max_junction_deviation", gcf_is_marlin_firmware, 0, marlin_firmware_reason);

        // Check if junction deviation value is non-zero and firmware is Marlin
        bool enable_jerk = !gcf_is_marlin_firmware;
        const UiText junction_deviation_jerk_reason = ui_text("Jerk limits are unavailable while Marlin uses nonzero junction deviation.");
        if (gcf_is_marlin_firmware) {
            const auto* junction_deviation = m_config->option<ConfigOptionFloats>("machine_max_junction_deviation");
            if (junction_deviation != nullptr) {
                const auto& values = junction_deviation->values;
                enable_jerk = std::all_of(values.begin(), values.end(), [](const double val) { return val == 0.0; });
            } else {
                enable_jerk = true;
            }
        }
        toggle_option("machine_max_jerk_x", enable_jerk, 0, junction_deviation_jerk_reason);
        toggle_option("machine_max_jerk_y", enable_jerk, 0, junction_deviation_jerk_reason);
        toggle_option("machine_max_jerk_z", enable_jerk, 0, junction_deviation_jerk_reason);
        toggle_option("machine_max_jerk_e", enable_jerk, 0, junction_deviation_jerk_reason);

        const bool emittable_limits = gcf_is_marlin_legacy || gcf_is_marlin_firmware || gcf_is_reprap_firmware;
        toggle_option("emit_machine_limits_to_gcode", emittable_limits, -1,
            ui_text("Emitting machine limits requires the Marlin legacy, Marlin or RepRapFirmware G-code flavor."));

        const bool resonance_avoidance = m_config->opt_bool("resonance_avoidance");
        const UiText resonance_avoidance_reason = ui_text("Enable resonance avoidance to edit its speed range.");
        toggle_option("min_resonance_avoidance_speed", resonance_avoidance, -1, resonance_avoidance_reason);
        toggle_option("max_resonance_avoidance_speed", resonance_avoidance, -1, resonance_avoidance_reason);

        const bool input_shaping_compatible = gcf_is_marlin_firmware || gcf_is_reprap_firmware;

        for (auto is : {"input_shaping_emit", "input_shaping_type", "input_shaping_freq_x", "input_shaping_freq_y",
                            "input_shaping_damp_x", "input_shaping_damp_y"})
                toggle_line(is, input_shaping_compatible, -1, ui_text("This input shaping setting requires the Marlin or RepRapFirmware G-code flavor."));

        if (input_shaping_compatible) {
            const bool emit_machine_limits_to_gcode = m_config->opt_bool("emit_machine_limits_to_gcode");
            toggle_option("input_shaping_emit", emit_machine_limits_to_gcode, -1, ui_text("Enable emitting machine limits to G-code to emit input shaping settings."));
            const bool input_shaping_emit = emit_machine_limits_to_gcode && m_config->opt_bool("input_shaping_emit");
            const UiText input_shaping_reason = ui_text("Enable emitting machine limits and input shaping to G-code to edit this setting.");
            toggle_option("input_shaping_type", input_shaping_emit, -1, input_shaping_reason);
            toggle_option("input_shaping_freq_x", input_shaping_emit, -1, input_shaping_reason);
            const UiText input_shaping_y_reason = ui_text("Enable emitting machine limits and input shaping to G-code with the Marlin firmware G-code flavor to edit separate Y-axis values.");
            toggle_option("input_shaping_freq_y", input_shaping_emit && !gcf_is_reprap_firmware, -1, input_shaping_y_reason);
            toggle_option("input_shaping_damp_x", input_shaping_emit, -1, input_shaping_reason);
            toggle_option("input_shaping_damp_y", input_shaping_emit && !gcf_is_reprap_firmware, -1, input_shaping_y_reason);
        }
    }
}

void TabPrinter::update()
{
    m_update_cnt++;
    if (m_presets->get_edited_preset().printer_technology() == ptFFF)
        update_fff();
    m_update_cnt--;

    if (m_update_cnt == 0) {
        // MainFrame::on_config_changed(): the plater takes the settings.
        m_plater_config.apply(*m_config);
    }
}

void TabPrinter::update_fff()
{
    // Belt printer: auto-sync build_plate_tilt_{x,y} (which drives support gravity tilt)
    // from the belt slicing rotation, the single source of truth for the physical tilt.
    // Tilt about X drives tilt_x, tilt about Y drives tilt_y.
    //
    // R8: value-guessing (zeroing any tilt matching the dormant belt-derived tilt) wiped a
    // legitimate manual build_plate_tilt on a non-belt tilted-bed printer, because the belt
    // defaults (rotation=X, angle=45) make a manual tilt of 45 look belt-derived. Instead we
    // track the belt->non-belt transition and the exact values belt-sync wrote, and clear the
    // tilt only on a genuine in-place belt-off toggle, and only if the value is still what
    // belt-sync last wrote. Preset switches reset the tracking in on_preset_loaded(), so they
    // never trip the reset.
    if (m_config->opt_bool("belt_printer")) {
        const auto rot_axis = m_config->option<ConfigOptionEnum<BeltRotationAxis>>("belt_slice_rotation")->value;
        const auto tilt = BeltTransformPipeline::physical_tilt(rot_axis, m_config->opt_float("belt_slice_rotation_angle"));
        if (m_config->opt_float("build_plate_tilt_x") != tilt.tilt_x_deg)
            m_config->set_key_value("build_plate_tilt_x", new ConfigOptionFloat(tilt.tilt_x_deg));
        if (m_config->opt_float("build_plate_tilt_y") != tilt.tilt_y_deg)
            m_config->set_key_value("build_plate_tilt_y", new ConfigOptionFloat(tilt.tilt_y_deg));
        // Remember exactly what belt-sync wrote, so an in-place belt-off toggle can distinguish
        // a still-belt-derived tilt (safe to clear) from a since-edited manual one (keep).
        m_state.belt_synced_tilt_x = tilt.tilt_x_deg;
        m_state.belt_synced_tilt_y = tilt.tilt_y_deg;
    } else if (m_state.was_belt_printer) {
        // Genuine in-place belt->off toggle on the same preset (on_preset_loaded() was not called
        // since the last update, so was_belt_printer still reflects belt mode). Clear each axis
        // only if it still holds the value belt-sync last wrote; a manual override is preserved.
        if (m_config->opt_float("build_plate_tilt_x") == m_state.belt_synced_tilt_x)
            m_config->set_key_value("build_plate_tilt_x", new ConfigOptionFloat(0.));
        if (m_config->opt_float("build_plate_tilt_y") == m_state.belt_synced_tilt_y)
            m_config->set_key_value("build_plate_tilt_y", new ConfigOptionFloat(0.));
    }
    m_state.was_belt_printer = m_config->opt_bool("belt_printer");

    toggle_options();
}

void TabPrinter::init_options_list()
{
    Tab::init_options_list();
    if (m_presets->get_edited_preset().printer_technology() == ptFFF)
        m_options_list.emplace("extruders_count", m_opt_status_value);
}

void TabPrinter::cache_extruder_cnt(const DynamicPrintConfig* config)
{
    const DynamicPrintConfig& cached_config = config != nullptr ? *config : m_presets->get_edited_preset().config;
    if (Preset::printer_technology(cached_config) == ptSLA)
        return;

    // get extruders count
    const auto* nozzle_diameter = dynamic_cast<const ConfigOptionFloats*>(cached_config.option("nozzle_diameter"));
    m_state.cache_extruder_count = nozzle_diameter->values.size(); //m_extruders_count;
}

bool TabPrinter::apply_extruder_cnt_from_cache()
{
    if (m_presets->get_edited_preset().printer_technology() == ptSLA)
        return false;

    if (m_state.cache_extruder_count > 0) {
        m_presets->get_edited_preset().set_num_extruders(m_state.cache_extruder_count);
        m_state.cache_extruder_count = 0;
        return true;
    }
    return false;
}

void TabPrinter::set_extruder_volume_type(int extruder_id, NozzleVolumeType type)
{
    // -1 means single extruder, so we should default use extruder id 0
    if (extruder_id == -1)
        extruder_id = 0;
    auto nozzle_volumes = m_preset_bundle->project_config.option<ConfigOptionEnumsGeneric>("nozzle_volume_type");
    if (nozzle_volumes == nullptr || nozzle_volumes->values.size() <= std::size_t(extruder_id))
        return;
    nozzle_volumes->values[extruder_id] = type;

    // onNozzleVolumeTypeSwitch() and updateNozzleCountDisplay() carry the
    // extruder's nozzle count over to the new flow type and refresh the
    // sidebar's nozzle-count badge. The extruder_nozzle_stats they edit
    // (MultiNozzleSync.cpp, seeded in on_preset_loaded()) and the badge are not
    // in the app yet.

    on_value_change("nozzle_volume_type#" + std::to_string(extruder_id), int(type));

    //save to app config
    if (!m_state.base_preset_name.empty()) {
        // do not save hybrid flow status to config: it depends on the nozzles currently installed
        // on the connected printer, so it must not be restored in a later session
        ConfigOptionEnumsGeneric nozzle_volume_type_option = *m_preset_bundle->project_config.option<ConfigOptionEnumsGeneric>("nozzle_volume_type");
        for (size_t i = 0; i < nozzle_volume_type_option.values.size(); i++) {
            if (nozzle_volume_type_option.values[i] == (int) nvtHybrid)
                nozzle_volume_type_option.values[i] = (int) nvtStandard;
        }
        std::string nozzle_volume_type_str = nozzle_volume_type_option.serialize();
        m_app_config.save_nozzle_volume_types_to_config(m_state.base_preset_name, nozzle_volume_type_str);
    }
}

Page* TabPrinter::extruder_page() const
{
    for (const PageShp& page : m_pages)
        if (page->title() == "Extruder")
            return page.get();
    return nullptr;
}

int TabPrinter::extruder_variant_index(int extruder)
{
    const auto* extruders = m_config->option<ConfigOptionEnumsGeneric>("extruder_type");
    const int index = extruder < int(extruders->size()) ?
                          m_config->get_index_for_extruder(extruder + 1, "printer_extruder_id", ExtruderType(extruders->values[extruder]),
                                                           get_actual_nozzle_volume_type(extruder), "printer_extruder_variant") :
                          -1;
    return index < 0 ? extruder : index;
}

}  // namespace orcinus::orca::detail

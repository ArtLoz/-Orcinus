import com.android.ide.common.vectordrawable.Svg2Vector

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.compiler)
}

/**
 * Converts OrcaSlicer's SVG icons from the pinned submodule into vector
 * drawables named orca_<icon> (a '-', which resource names cannot hold, becomes
 * '_'), with the converter Android Studio uses for SVG
 * import. A night variant is the icon's own <icon>_dark.svg where OrcaSlicer
 * has one, as its toolbars load it in dark mode; otherwise it applies the
 * colour replacements OrcaSlicer applies when it loads an icon in dark mode.
 * Icons follow upstream updates without copies in this repository.
 */
abstract class ConvertOrcaIcons : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val icons: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val darkIcons: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun convert() {
        val root = outputDirectory.get().asFile
        root.deleteRecursively()
        val scratch = temporaryDir
        val darkFiles = darkIcons.files.associateBy { it.nameWithoutExtension.removeSuffix("_dark") }
        for ((folder, dark) in listOf("drawable" to false, "drawable-night" to true)) {
            val drawables = root.resolve(folder).apply { mkdirs() }
            icons.files.sortedBy { it.name }.forEach { light ->
                val ownDark = darkFiles[light.nameWithoutExtension].takeIf { dark }
                val svg = ownDark ?: light
                val replacements = when {
                    ownDark != null -> emptyMap()
                    dark -> darkReplacements
                    else -> lightReplacements
                }
                val recoloured = scratch.resolve(svg.name)
                recoloured.writeText(replacements.entries.fold(svg.readText()) { text, (from, to) -> text.replace(from, to) })
                val target = drawables.resolve("orca_${light.nameWithoutExtension.replace('-', '_')}.xml")
                val errors = target.outputStream().use { Svg2Vector.parseSvgToXml(recoloured.toPath(), it) }
                check(target.length() > 0) { "Unable to convert ${svg.name}: $errors" }
            }
        }
    }

    private companion object {
        // BitmapCache::load_svg in OrcaSlicer's src/slic3r/GUI/BitmapCache.cpp.
        val commonReplacements = mapOf("\"#0x00AE42\"" to "\"#009688\"")
        val lightReplacements = commonReplacements + mapOf(
            "\"#00FF00\"" to "\"#52c7b8\"",
            "#949494" to "#7C8282",
        )
        val darkReplacements = commonReplacements + mapOf(
            "\"#262E30\"" to "\"#EFEFF0\"",
            "\"#323A3D\"" to "\"#B3B3B5\"",
            "\"#808080\"" to "\"#818183\"",
            "\"#CECECE\"" to "\"#54545B\"",
            "\"#6B6B6B\"" to "\"#818182\"",
            "\"#909090\"" to "\"#FFFFFF\"",
            "\"#00FF00\"" to "\"#FF0000\"",
            "\"#009688\"" to "\"#00675b\"",
            "\"#F1F1F1\"" to "\"#36363B\"",
            "#DBDBDB" to "#4A4A51",
            "#F0F0F1" to "#333337",
            "#262E30" to "#EFEFF0",
        )
    }
}

val orcaImages = rootProject.layout.projectDirectory.dir("upstream/OrcaSlicer/resources/images")
// Icons used by the app, named as in OrcaSlicer.
val orcaIconNames = listOf(
    "add", "cali_page_caption_prev", "canvas_menu", "canvas_zoom", "check_half", "checked",
    // GLCanvas3D::_render_canvas_toolbar(): IC_CANVAS_SECTION and IC_CANVAS_SECTION_ACTIVE.
    "canvas_section", "canvas_section_active",
    "check_half_disabled", "check_off", "check_off_disabled", "check_on", "check_on_disabled",
    "advanced", "cog", "collapse", "cross", "delete", "drop_down", "edit", "filament", "fuzzy_skin", "help", "hms_arrow",
    "im_hidden", "im_visible", "instance_add", "instance_remove", "monitor_item_cost", "monitor_item_prediction", "note",
    // The project row of the sidebar (the desktop app's File menu).
    "open_project",
    // The sidebar's "Preset Bundle", whose item in the top menu has no icon: the menus' preset icon.
    "menu_edit_preset",
    // The sidebar's filaments: the buttons that add one and remove the last, and a slot's menu.
    "add_filament", "delete_filament", "delete_all_filaments", "menu_filament",
    // MainFrame's slice button: the arrow of its drop-down.
    "sidebutton_dropdown",
    // The Calibration menu of the top bar (BBLTopbar).
    "calib_sf",
    // FlowRateCalibrationDialog: the top surface patterns it offers.
    "param_archimedeanchords", "param_monotonic",
    // The option groups of the settings tabs (Tab.cpp).
    "compare",
    // Tab::m_extruder_sync: the copy button beside the extruder switch.
    "extruder_sync",
    // DiffPresetDialog: the button between the two presets of a kind.
    "equal", "not_equal", "question",
    // Plater's printer title: the Connection button of PhysicalPrinterDialog.
    "monitor_signal_strong",
    // PhysicalPrinterDialog: its Browse and Test buttons.
    "printer_host_browser", "printer_host_test",
    // ExportConfigsDialog: what it writes (Widgets/RadioBox).
    "radio_on", "radio_off", "radio_disabled",
    "height_range_layer", "height_range_modifier",
    // ObjectDataViewModel: the object's variable layer height (colHeight).
    "obj_variable_layer_height",
    // GLGizmoEmboss and GLGizmoSVG: their windows' icons, and the icons of
    // text and SVG volumes in the object list and the menus.
    // Its warning is obj_warning, which OrcaSlicer draws in place of exclamation.
    "make_bold", "make_italic", "make_unbold", "make_unitalic", "obj_warning", "edit_button", "refresh", "reflection_x", "reflection_y",
    "align_horizontal_left", "align_horizontal_center", "align_horizontal_right",
    "align_vertical_top", "align_vertical_center", "align_vertical_bottom",
    "add_text_part", "add_text_negative", "add_text_modifier", "svg_part", "svg_negative", "svg_modifier",
    "menu_obj_text", "menu_obj_svg",
    // GLGizmoMeasure: the reset buttons of its selections and the copy buttons of its measurements.
    "revert_btn", "copy_menu",
    // GLGizmoTextureDisplacement: its paint tools, layer buttons and views.
    "texture_displacement_add", "texture_displacement_add_negative", "texture_displacement_brush", "texture_displacement_face",
    "texture_displacement_connected_area", "texture_displacement_erase_all", "texture_displacement_select_all",
    "texture_displacement_move_up", "texture_displacement_move_down", "texture_displacement_real_preview",
    // GLCanvas3D::_render_return_toolbar(): the assembly view's "Return".
    "assemble_return",
    // GCodeViewer::render_legend(): the button of the G-code window; Marker::render_position_window()'s fold button.
    "im_code", "im_fold", "im_unfold",
    "param_acceleration", "param_adhension", "param_advanced", "param_bridge", "param_cooling", "param_filament_for_features",
    "param_flush", "param_gcode", "param_infill", "param_ironing", "param_jerk", "param_junction_deviation",
    "param_layer_height", "param_line_width", "param_ooze_prevention", "param_overhang", "param_overhang_speed",
    "param_precision", "param_raft", "param_retraction", "param_seam", "param_shell", "param_skirt", "param_special",
    "param_speed", "param_speed_first", "param_support", "param_support_filament", "param_support_tree", "param_tower",
    "param_travel_speed", "param_wall", "param_wall_generator", "param_wall_surface",
    "mmu_segmentation",
    // MenuFactory::append_menu_items_mirror()
    "menu_mirror_x", "menu_mirror_y", "menu_mirror_z", "menu_split_objects", "menu_split_parts",

    // EditGCodeDialog: its add button and the icons of its groups and placeholders.
    "add_copies", "lock_closed", "lock_open", "topbar_close", "im_text_search_close",
    "custom-gcode_advanced", "custom-gcode_cooling_fan", "custom-gcode_extruder", "custom-gcode_filament",
    "custom-gcode_gcode", "custom-gcode_measure", "custom-gcode_motion", "custom-gcode_multi_material",
    "custom-gcode_note", "custom-gcode_object-info", "custom-gcode_other", "custom-gcode_quality",
    "custom-gcode_setting_override", "custom-gcode_single", "custom-gcode_slicing-state",
    "custom-gcode_slicing-state_global", "custom-gcode_speed", "custom-gcode_stats", "custom-gcode_strength",
    "custom-gcode_support", "custom-gcode_temperature", "custom-gcode_time", "custom-gcode_vector",
    "custom-gcode_vector-index",
    // PartPlate's icons (PartPlateList::generate_icon_textures).
    "plate_close", "plate_orient", "plate_arrange", "plate_locked", "plate_unlocked", "plate_move_front", "plate_name_edit",
    "plate_settings_changed",
    // The IDEX/IQEX mode icon of a plate, one per ImexModeKind (m_imex_mode_textures).
    "plate_imex_normal_mode", "plate_imex_copy_mode", "plate_imex_mirror_mode", "plate_imex_custom_mode",
    "plate_settings", "printer", "process", "save", "search", "seperator",
    "spin_dec", "spin_inc", "split_objects", "split_parts", "tab_3d_active", "tab_home_active", "tab_monitor_active",
    "tab_preview_active", "toolbar_add_plate", "toolbar_arrange", "toolbar_assemble",
    "toolbar_assembly", "toolbar_brimears", "toolbar_cut", "toolbar_flatten",
    "toolbar_fuzzy_skin_paint", "toolbar_measure", "toolbar_meshboolean", "toolbar_move",
    "toolbar_open", "toolbar_orient", "toolbar_reset", "toolbar_reset_zero", "toolbar_rotate", "toolbar_scale", "toolbar_seam",
    "toolbar_support", "toolbar_text", "toolbar_texture_displacement", "toolbar_variable_layer_height", "undo",
    // BBLTopbar: Undo and Redo.
    "topbar_undo", "topbar_redo",
    // ObjectDataViewModel: the lock of a part of a cut (LockIcon) and its connectors' info item.
    "cut_", "cut_connectors",
    // MainFrame's Project tab and AuxiliaryPanel: its files' placeholders, the add button and the delete button.
    "tab_auxiliary_active", "placeholder_excel", "placeholder_pdf", "placeholder_txt", "auxiliary_add_file", "auxiliary_delete",
    // CreatePrinterPresetDialog's steps, and CreatePresetSuccessfulDialog.
    "step_1", "step_2", "step_2_ready", "step_is_ok", "create_success",
    // SlicingProgressNotification's complete icon and the notifications' close button.
    "notification_slicing_complete", "notification_close",
    // PopNotification's minimize button, and the close button of the error and serious warning blocks.
    "notification_minimalize", "block_notification_close",
    // DailyTipsPanel's arrows.
    "notification_collapse", "notification_expand", "notification_arrow_left", "notification_arrow_right",
    // ParamsPanel's button of the Parameter Table, and the table's reset icon (ObjectTablePanel::init_bitmap()).
    "table", "lock_normal",
    // ObjectDataViewModel: the paint and sinking columns of an object, and the volumes' icons by type (get_volume_bitmaps()).
    "objlist_support_painting", "objlist_color_painting", "objlist_sinking",
    "menu_add_part", "menu_add_negative", "menu_add_modifier", "menu_support_blocker", "menu_support_enforcer",
    "menu_precise_seam_center", "menu_precise_seam_left", "menu_precise_seam_right",
    "menu_precise_seam_enforced", "menu_precise_seam_blocked", "menu_precise_seam_neutral",
    // Sidebar::update_presets(): the filament section of a pellet printer; ParamsPanel's arrow at the mode switch.
    "pellets", "tips_arrow",
    // The sidebar's extruder cards: AMSCountPopupWindow's AMS of four slots and of one slot.
    "ams_4_tray", "ams_1_tray",
    // The Speed Dial's tiles (NativeCommands' icons), and its placeholder for an action without one (DEFAULT_ICON).
    "media_play", "menu_open", "menu_save", "param_temperature", "param_volumetric_speed",
    "param_flow_ratio_and_pressure_advance", "param_resonance_avoidance",
    "menu_obj_cube", "menu_obj_cylinder", "menu_obj_sphere", "menu_obj_cone", "menu_obj_disc", "menu_obj_torus",
    "menu_copy", "go_next_plate", "info", "link_wiki_img", "action_default",
)
// Toolbar icons, whose dark variant OrcaSlicer loads from <icon>_dark.svg
// (GLCanvas3D::_init_main_toolbar, GLGizmosManager::init).
val orcaDarkIconNames = listOf(
    "plate_close", "plate_orient", "plate_arrange", "plate_locked", "plate_unlocked", "plate_move_front", "plate_name_edit",
    "plate_settings", "plate_settings_changed",
    "plate_imex_normal_mode", "plate_imex_copy_mode", "plate_imex_mirror_mode", "plate_imex_custom_mode",
    "toolbar_open", "toolbar_add_plate", "toolbar_orient", "toolbar_arrange", "instance_add",
    "instance_remove", "split_objects", "split_parts", "toolbar_variable_layer_height",
    "toolbar_move", "toolbar_rotate", "toolbar_scale", "toolbar_flatten", "toolbar_cut",
    "toolbar_meshboolean", "toolbar_support", "toolbar_seam", "toolbar_fuzzy_skin_paint",
    "toolbar_text", "toolbar_measure", "toolbar_assembly", "toolbar_brimears", "toolbar_assemble",
    "mmu_segmentation",
    // GLCanvas3D::_render_canvas_toolbar(): IC_CANVAS_MENU_DARK, IC_CANVAS_ZOOM_DARK and the section's.
    "canvas_menu", "canvas_zoom", "canvas_section", "canvas_section_active",
    // GLGizmoMeasure: ImGui::ClipboardBtnDarkIcon.
    "copy_menu",
    // PopNotification::render_close_button() and render_minimize_button(): ImGui::CloseNotifDarkButton and MinimalizeDarkButton.
    "notification_close", "notification_minimalize",
)

/**
 * The drawables of the converted icons by OrcaSlicer's icon names, for icons
 * that OrcaSlicer's data names, such as the option groups of the settings tabs.
 */
abstract class GenerateOrcaIconLookup : DefaultTask() {
    @get:Input
    abstract val names: ListProperty<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val file = outputDirectory.get().asFile.resolve("app/orcinus/shadow/core/designsystem/icon/OrcaIconLookup.kt")
        file.parentFile.mkdirs()
        file.writeText(
            buildString {
                appendLine("// Generated by the Gradle task generateOrcaIconLookup. Do not edit.")
                appendLine("package app.orcinus.shadow.core.designsystem.icon")
                appendLine()
                appendLine("import app.orcinus.shadow.core.designsystem.R")
                appendLine()
                appendLine("/** The drawable of an OrcaSlicer icon the app packages, by its name in OrcaSlicer's resources/images. */")
                appendLine("fun orcaIcon(name: String): Int? = when (name) {")
                names.get().sorted().forEach { appendLine("    \"$it\" -> R.drawable.orca_${it.replace('-', '_')}") }
                appendLine("    else -> null")
                appendLine("}")
            },
        )
    }
}

val generateOrcaIconLookup = tasks.register<GenerateOrcaIconLookup>("generateOrcaIconLookup") {
    names.set(orcaIconNames)
    outputDirectory.set(layout.buildDirectory.dir("generated/orcaIconLookup"))
}

val convertOrcaIcons = tasks.register<ConvertOrcaIcons>("convertOrcaIcons") {
    icons.from(orcaIconNames.map { orcaImages.file("$it.svg") })
    darkIcons.from(orcaDarkIconNames.map { orcaImages.file("${it}_dark.svg") })
    outputDirectory.set(layout.buildDirectory.dir("generated/orcaIcons/res"))
}

/**
 * Copies OrcaSlicer's PNG pictures from the pinned submodule as drawables named
 * orca_<image>, which OrcaSlicer draws at any scale as they are.
 */
abstract class CopyOrcaImages : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val images: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun copy() {
        val drawables = outputDirectory.get().asFile.apply { deleteRecursively() }.resolve("drawable-nodpi").apply { mkdirs() }
        images.files.forEach { image -> image.copyTo(drawables.resolve("orca_${image.nameWithoutExtension.replace('-', '_')}.png"), overwrite = true) }
    }
}

// Sidebar::update_printer_thumbnail()'s placeholder and the plate types' pictures (bed_type_thumbnails).
val orcaImageNames = listOf(
    "printer_placeholder", "bed_cool", "bed_engineering", "bed_high_templ", "bed_pei", "bed_pei_cool", "bed_cool_supertack",
)

val copyOrcaImages = tasks.register<CopyOrcaImages>("copyOrcaImages") {
    images.from(orcaImageNames.map { orcaImages.file("$it.png") })
    outputDirectory.set(layout.buildDirectory.dir("generated/orcaImages/res"))
}

android {
    namespace = "app.orcinus.shadow.core.designsystem"
    compileSdk = 37

    defaultConfig {
        minSdk = 29
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

androidComponents {
    onVariants(selector().all()) { variant ->
        variant.sources.res?.addGeneratedSourceDirectory(convertOrcaIcons, ConvertOrcaIcons::outputDirectory)
        variant.sources.res?.addGeneratedSourceDirectory(copyOrcaImages, CopyOrcaImages::outputDirectory)
        variant.sources.kotlin?.addGeneratedSourceDirectory(generateOrcaIconLookup, GenerateOrcaIconLookup::outputDirectory)
    }
}

dependencies {
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.ui)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

package app.orcinus.shadow.core.model

/** Values of OrcaSlicer's app configuration ("app" section) by key, or why they could not be read or written. */
sealed interface AppConfigOutcome {
    data class Success(val values: Map<String, String>) : AppConfigOutcome

    data class Failure(val message: String) : AppConfigOutcome
}

/** What OrcaSlicer's Preferences change on the 3D canvas and the dialogs over it. */
data class CanvasPreferences(
    /** camera_orbit_mult: how far a finger's motion turns the camera. */
    val orbitSpeed: Double = 1.0,
    /** opengl_antialiasing_samples, as the canvas was created with them. */
    val antialiasingSamples: Int = 4,
    /** auto_arrange: CloneDialog's "Auto arrange plate after cloning" when it opens. */
    val autoArrange: Boolean = true,
    /**
     * use_inches: the canvas's panels (the object manipulation, the object's
     * info, the cut and the G-code legend) show lengths in inches and weights
     * in ounces.
     */
    val imperialUnits: Boolean = false,
    /** use_free_camera: the view turns freely, not about the vertical. */
    val freeCamera: Boolean = false,
    /** zoom_to_mouse: a pinch zooms towards the fingers rather than the view's centre. */
    val zoomToMouse: Boolean = false,
    /** opengl_fxaa_enabled: the frame goes through FXAA. */
    val fxaa: Boolean = false,
    /** opengl_fps_cap: at most this many frames a second; 0 for no limit. */
    val fpsCap: Int = 0,
    /** opengl_show_fps_overlay: the frames per second in a corner of the view. */
    val fpsOverlay: Boolean = false,
    /** use_perspective_camera: the perspective projection; the orthographic one otherwise. */
    val perspective: Boolean = true,
    /** auto_perspective: the side views look orthographically, the others in perspective (Camera::auto_type()). */
    val autoPerspective: Boolean = false,
    /** show_3d_navigator: the cube of the camera's views in the view's corner (GLCanvas3D::_render_3d_navigator()). */
    val navigator: Boolean = true,
    /** show_canvas_zoom_button: the button that fits the plate or the selection to the view. */
    val zoomButton: Boolean = true,
    /** show_overhang: the 3D view of the Prepare page tints the overhangs its supports would hold up. */
    val overhang: Boolean = false,
    /** show_outline: the selected objects are drawn with their silhouettes outlined. */
    val outline: Boolean = false,
    /** show_labels: the Prepare page's 3D view labels every object on the plate with its name. */
    val labels: Boolean = false,
    /** opengl_realistic_mode: the canvas's "Realistic View". */
    val realistic: Boolean = false,
    /** show_hints: DailyTipsPanel is expanded. */
    val showHints: Boolean = false,
    /** opengl_realistic_phong: the realistic view shades the objects with Phong's model. */
    val phong: Boolean = true,
    /** opengl_phong_ssao: the realistic view darkens the frame's hollows (screen-space ambient occlusion). */
    val ssao: Boolean = false,
    /** opengl_phong_smooth_normals: the meshes are shaded with smooth normals (GLModel::init_from()). */
    val smoothNormals: Boolean = false,
    /** opengl_realistic_shadows: the shadows of the realistic view. */
    val shadows: ShadowMode = ShadowMode.OFF,
    /** opengl_realistic_preview: the Preview page shows the realistic view too, not just the Prepare page. */
    val realisticPreview: Boolean = false,
    /** opengl_realistic_gloss: the realistic view gives the toolpaths a glossy highlight. */
    val realisticGloss: Boolean = true,
    /** show_axes: the coordinate axes at the origin of the plates (Bed3D::render_axes()). */
    val axes: Boolean = true,
    /** show_plate_gridlines: the plates' grids. */
    val gridlines: Boolean = true,
    /** show_gcode_window: the preview's G-code window, which the legend's button toggles. */
    val gcodeWindow: Boolean = true,
    /** preview_default_view_type: the view type the preview opens with, "auto", "last" or a view type's name. */
    val previewDefaultViewType: String = "auto",
    /** preview_last_view_type: the view type picked last in the legend, which "last" opens with. */
    val previewLastViewType: String = "",
    /** preview_dim_previous_layers: the layers below the slider's top one are darkened. */
    val dimPreviousLayers: Boolean = false,
    /** preview_dim_previous_layers_brightness: how bright they stay, in percent (0..99). */
    val dimPreviousLayersBrightness: Int = 40,
    /** preview_translucent_filaments: the toolpaths of a partly transparent filament are see-through. */
    val translucentFilaments: Boolean = true,
    /**
     * show_imex_toolhead_boxes: the preview shows the IDEX/IQEX toolhead boxes
     * around each active nozzle (the View menu's "Show IDEX/IQEX Toolhead");
     * on unless it is "false".
     */
    val imexToolheadBoxes: Boolean = true,
    /**
     * show_collision_volumes: the plates show every collision volume of the
     * printer at its full height, on an empty bed too (the View menu's "Show
     * all collision volumes"); off by default (AppConfig::set_defaults()).
     */
    val collisionVolumes: Boolean = false,
    /**
     * show_center_of_mass: the canvases mark the centers of mass of the
     * plates, the objects and the parts of an assembly (the canvas menu's
     * "Center of mass"); off by default (AppConfig::set_defaults()).
     */
    val centerOfMass: Boolean = false,
)

/**
 * GLCanvas3D::EShadowMode: the values of opengl_realistic_shadows, no shadows,
 * a light fixed in the world, or a light turning with the camera.
 */
enum class ShadowMode(val value: String) {
    OFF("off"),
    STATIC("static"),
    ORBIT("orbit"),
    ;

    companion object {
        /** GLCanvas3D::_shadow_mode(): Off for any other value. */
        fun of(value: String?): ShadowMode = entries.firstOrNull { it.value == value } ?: OFF
    }
}

/** GizmoObjectManipulation's conversions, with which the canvas shows imperial units. */
object ImperialUnits {
    const val IN_TO_MM = 25.4
    const val MM_TO_IN = 0.0393700787
    const val OZ_TO_G = 28.34952
}

/**
 * The keys of the app configuration's "app" section that OrcaSlicer's
 * Preferences dialog edits and the app reads; AppConfig::set_defaults() gives
 * their defaults.
 */
object AppConfigKeys {
    /** wxLanguageInfo::CanonicalName of the app's language, which the Language combo box writes. */
    const val LANGUAGE = "language"

    /** "Default page": the page opened on startup, "0" Home and "1" Prepare (AppConfig's default "0"). */
    const val DEFAULT_PAGE = "default_page"

    /** "Maximum recent files" (AppConfig's default "18"). */
    const val MAX_RECENT_COUNT = "max_recent_count"

    /** "Add STL/STEP files to recent files list": the models added join the recent files while it is "true". */
    const val RECENT_MODELS = "recent_models"
    const val USE_INCHES = "use_inches"
    const val NO_WARN_WHEN_MODIFIED_GCODES = "no_warn_when_modified_gcodes"
    const val DRC_BITS = "drc_bits"
    const val EXPORT_SOURCES_FULL_PATHNAMES = "export_sources_full_pathnames"
    const val REMEMBER_PRINTER_CONFIG = "remember_printer_config"
    const val AUTO_CALCULATE_FLUSH = "auto_calculate_flush"
    const val AUTO_ARRANGE = "auto_arrange"
    /** "Show options when adding a primitive": PrimitiveSizeDialog asks for the size of a shape before it is added. */
    const val ENABLE_PRIMITIVE_SIZE_DIALOG = "enable_primitive_size_dialog"
    /**
     * The printer tab's "Pre-slice warnings": the slice button warns first of a
     * parallel IDEX/IQEX mode's concerns unless it is "false" (no AppConfig default).
     */
    const val IMEX_PRE_SLICE_WARNINGS = "imex_pre_slice_warnings"
    const val ENABLE_HIGH_LOW_TEMP_MIXED_PRINTING = "enable_high_low_temp_mixed_printing"
    const val AUTO_SLICE_AFTER_CHANGE = "auto_slice_after_change"
    const val AUTO_SLICE_CHANGE_DELAY_SECONDS = "auto_slice_change_delay_seconds"
    const val CAMERA_ORBIT_MULT = "camera_orbit_mult"
    const val ZOOM_TO_MOUSE = "zoom_to_mouse"
    const val USE_PERSPECTIVE_CAMERA = "use_perspective_camera"
    const val AUTO_PERSPECTIVE = "auto_perspective"
    const val SHOW_3D_NAVIGATOR = "show_3d_navigator"
    const val SHOW_CANVAS_ZOOM_BUTTON = "show_canvas_zoom_button"
    const val SHOW_OVERHANG = "show_overhang"
    const val SHOW_OUTLINE = "show_outline"
    const val SHOW_LABELS = "show_labels"
    const val SHOW_AXES = "show_axes"
    const val SHOW_PLATE_GRIDLINES = "show_plate_gridlines"
    /** The View menu's "Show IDEX/IQEX Toolhead": the preview's toolhead boxes, on unless "false" (no AppConfig default). */
    const val SHOW_IMEX_TOOLHEAD_BOXES = "show_imex_toolhead_boxes"
    /** The View menu's "Show all collision volumes" (Plater::are_collision_volumes_shown()). */
    const val SHOW_COLLISION_VOLUMES = "show_collision_volumes"
    /** The canvas menu's "Center of mass" (GUI_App::show_center_of_mass()). */
    const val SHOW_CENTER_OF_MASS = "show_center_of_mass"
    const val SHOW_GCODE_WINDOW = "show_gcode_window"
    const val PREVIEW_DEFAULT_VIEW_TYPE = "preview_default_view_type"
    const val PREVIEW_LAST_VIEW_TYPE = "preview_last_view_type"
    const val PREVIEW_DIM_PREVIOUS_LAYERS = "preview_dim_previous_layers"
    const val PREVIEW_DIM_PREVIOUS_LAYERS_BRIGHTNESS = "preview_dim_previous_layers_brightness"
    const val PREVIEW_TRANSLUCENT_FILAMENTS = "preview_translucent_filaments"

    /** DailyTipsPanel's expanded state (AppConfig::set_defaults(): false). */
    const val SHOW_HINTS = "show_hints"

    /** PrintHostSendDialog's "Switch to Device tab after upload.", which the send dialog keeps. */
    const val OPEN_DEVICE_TAB_POST_UPLOAD = "open_device_tab_post_upload"
    const val USE_FREE_CAMERA = "use_free_camera"
    const val OPENGL_ANTIALIASING_SAMPLES = "opengl_antialiasing_samples"
    const val OPENGL_FXAA_ENABLED = "opengl_fxaa_enabled"
    const val OPENGL_FPS_CAP = "opengl_fps_cap"
    const val OPENGL_SHOW_FPS_OVERLAY = "opengl_show_fps_overlay"
    const val OPENGL_REALISTIC_MODE = "opengl_realistic_mode"
    const val OPENGL_REALISTIC_PHONG = "opengl_realistic_phong"

    /**
     * ShadowMode's value; AppConfig::set_defaults() gives it "orbit" where
     * opengl_phong_basic_plate_shadows, which it replaces, was on, "off" otherwise.
     */
    const val OPENGL_REALISTIC_SHADOWS = "opengl_realistic_shadows"
    const val OPENGL_REALISTIC_PREVIEW = "opengl_realistic_preview"
    const val OPENGL_REALISTIC_GLOSS = "opengl_realistic_gloss"
    const val OPENGL_PHONG_SSAO = "opengl_phong_ssao"
    const val OPENGL_PHONG_SMOOTH_NORMALS = "opengl_phong_smooth_normals"
    const val DEVELOPER_MODE = "developer_mode"
    const val KEEP_PAINTING = "keep_painting"
    const val LOG_SEVERITY_LEVEL = "log_severity_level"

    /** get_string_logging_level() of libslic3r, in its order: the values of [LOG_SEVERITY_LEVEL]. */
    val LOG_SEVERITY_LEVELS = listOf("fatal", "error", "warning", "info", "debug", "trace")
    const val PROJECT_LOAD_BEHAVIOUR = "project_load_behaviour"
    const val GROUP_FILAMENT_PRESETS = "group_filament_presets"
    const val SHOW_UNSUPPORTED_PRESETS = "show_unsupported_presets"
    const val SAVE_PROJECT_CHOISE = "save_project_choise"
    const val SAVE_PRESET_CHOISE = "save_preset_choise"
    const val ENABLE_STEP_MESH_SETTING = "enable_step_mesh_setting"
    const val BACKUP_SWITCH = "backup_switch"
    const val BACKUP_INTERVAL = "backup_interval"

    /** The "Add Modifier" tip turned off ("Don't show again"); empty while it shows. */
    const val DO_NOT_SHOW_MODIFIER_TIPS = "do_not_show_modifer_tips"

    /** The "Edit Process Settings" tip of ObjectList::switch_to_object_process() turned off; empty while it shows. */
    const val DO_NOT_SHOW_OBJECT_PROCESS_TIPS = "do_not_show_object_process_tips"

    /** confirm_create_decompose_missing_components()'s "Don't show again": "1" once the tip is turned off. */
    const val NOT_SHOW_COLOR_DECOMPOSE_MISSING_COMPONENT_TIP = "not_show_color_decompose_missing_component_tip"

    /**
     * "Optimize filaments area height for...": the filament count up to which
     * the sidebar's filament list leaves out its counter (AppConfig's default "10").
     */
    const val FILAMENTS_AREA_PREFERRED_COUNT = "filaments_area_preferred_count"

    /** The warning about a STEP file whose names are not UTF-8, with "Remember my choice." ticked. */
    const val STEP_NOT_UTF8_NO_WARN = "step_not_utf8_no_warn"

    /** "Stealth mode": no online request at all (AppConfig's default "false"). */
    const val STEALTH_MODE = "stealth_mode"

    /** "Show splash screen": the splash screen shows while the app starts (AppConfig's default "true"). */
    const val SHOW_SPLASH_SCREEN = "show_splash_screen"

    /** "Update built-in presets automatically.": the system profiles' updates are checked (AppConfig's default "true"). */
    const val SYNC_SYSTEM_PRESET = "sync_system_preset"

    /**
     * "Open the Speed Dial from the keyboard": Space opens the Speed Dial;
     * GUI_App::on_init_inner() writes "true" while it is empty.
     */
    const val ENABLE_SPEED_DIAL = "enable_speed_dial"

    /** SETTING_SPEED_DIAL_RECENT_COUNT, "Recent actions": the recents the Speed Dial shows (SpeedDialModel.recentCount()). */
    const val SPEED_DIAL_RECENT_COUNT = "speed_dial_recent_count"

    /** StepMeshDialog's values, which its OK writes (the desktop app's spelling). */
    const val IS_SPLIT_COMPOUND = "is_split_compound"
    const val LINEAR_DEFLETION = "linear_defletion"
    const val ANGLE_DEFLETION = "angle_defletion"

    /** SETTING_PROJECT_LOAD_BEHAVIOUR's values (AppConfig.hpp). */
    const val LOAD_ALL = "load_all"
    const val ASK_WHEN_RELEVANT = "ask_when_relevant"
    const val ALWAYS_ASK = "always_ask"
    const val LOAD_GEOMETRY_ONLY = "load_geometry_only"

    /** Every key the app reads once the engine has started. */
    val ALL = listOf(
        USE_INCHES,
        OPEN_DEVICE_TAB_POST_UPLOAD,
        SHOW_HINTS,
        NO_WARN_WHEN_MODIFIED_GCODES,
        DRC_BITS,
        EXPORT_SOURCES_FULL_PATHNAMES,
        REMEMBER_PRINTER_CONFIG,
        AUTO_CALCULATE_FLUSH,
        AUTO_ARRANGE,
        ENABLE_PRIMITIVE_SIZE_DIALOG,
        IMEX_PRE_SLICE_WARNINGS,
        SHOW_IMEX_TOOLHEAD_BOXES,
        SHOW_COLLISION_VOLUMES,
        SHOW_CENTER_OF_MASS,
        ENABLE_HIGH_LOW_TEMP_MIXED_PRINTING,
        AUTO_SLICE_AFTER_CHANGE,
        AUTO_SLICE_CHANGE_DELAY_SECONDS,
        CAMERA_ORBIT_MULT,
        ZOOM_TO_MOUSE,
        USE_PERSPECTIVE_CAMERA,
        AUTO_PERSPECTIVE,
        SHOW_3D_NAVIGATOR,
        SHOW_CANVAS_ZOOM_BUTTON,
        SHOW_OVERHANG,
        SHOW_OUTLINE,
        SHOW_LABELS,
        SHOW_AXES,
        SHOW_PLATE_GRIDLINES,
        SHOW_GCODE_WINDOW,
        PREVIEW_DEFAULT_VIEW_TYPE,
        PREVIEW_LAST_VIEW_TYPE,
        PREVIEW_DIM_PREVIOUS_LAYERS,
        PREVIEW_DIM_PREVIOUS_LAYERS_BRIGHTNESS,
        PREVIEW_TRANSLUCENT_FILAMENTS,
        USE_FREE_CAMERA,
        OPENGL_ANTIALIASING_SAMPLES,
        OPENGL_FXAA_ENABLED,
        OPENGL_FPS_CAP,
        OPENGL_SHOW_FPS_OVERLAY,
        OPENGL_REALISTIC_MODE,
        OPENGL_REALISTIC_PHONG,
        OPENGL_REALISTIC_SHADOWS,
        OPENGL_REALISTIC_PREVIEW,
        OPENGL_REALISTIC_GLOSS,
        OPENGL_PHONG_SSAO,
        OPENGL_PHONG_SMOOTH_NORMALS,
        DEVELOPER_MODE,
        KEEP_PAINTING,
        LOG_SEVERITY_LEVEL,
        PROJECT_LOAD_BEHAVIOUR,
        GROUP_FILAMENT_PRESETS,
        SHOW_UNSUPPORTED_PRESETS,
        SAVE_PROJECT_CHOISE,
        SAVE_PRESET_CHOISE,
        ENABLE_STEP_MESH_SETTING,
        BACKUP_SWITCH,
        BACKUP_INTERVAL,
        STEALTH_MODE,
        SHOW_SPLASH_SCREEN,
        SYNC_SYSTEM_PRESET,
        ENABLE_SPEED_DIAL,
        SPEED_DIAL_RECENT_COUNT,
        DO_NOT_SHOW_MODIFIER_TIPS,
        DO_NOT_SHOW_OBJECT_PROCESS_TIPS,
        NOT_SHOW_COLOR_DECOMPOSE_MISSING_COMPONENT_TIP,
        FILAMENTS_AREA_PREFERRED_COUNT,
        DEFAULT_PAGE,
        MAX_RECENT_COUNT,
        RECENT_MODELS,
    )

    /**
     * MainFrame's max_recent_count: the number the value reads (ToLong()), 18
     * when it reads none, kept between 0 and 999 (set_max_recent_count()).
     */
    fun maxRecentCount(value: String?): Int = (value?.trim()?.toLongOrNull() ?: 18L).coerceIn(0L, 999L).toInt()

    /** Sidebar::update_filaments_counter()'s std::stoi() of [FILAMENTS_AREA_PREFERRED_COUNT], whose default is 10. */
    fun filamentsAreaPreferredCount(value: String?): Int = value?.trim()?.toIntOrNull() ?: 10

    /**
     * MainFrame's set_backup_interval(): the seconds between backups while
     * backup_switch is "true"; 0, no backups, otherwise or for a value that is
     * not a number.
     */
    fun backupInterval(switch: String?, interval: String?): Long =
        if (switch == "true") interval?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L else 0L

    /** GLCanvas3D::_get_effective_fps_cap(): std::stoi() of the value within 0 and 240, 0 for none. */
    fun fpsCap(value: String?): Int {
        val cap = STOL.find(value.orEmpty())?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return cap.coerceIn(0, MAX_FPS_CAP)
    }

    const val MAX_FPS_CAP = 240

    /** get("use_inches") == "1", as the canvas asks; the Units combo box writes its index. */
    fun imperialUnits(value: String?): Boolean = value == "1"

    /** AppConfig::get_bool(): "true" or "1". */
    fun bool(value: String?): Boolean = value == "true" || value == "1"

    /** GLCanvas3D::on_mouse(): the orbit speed multiplier, 1 while none is set. */
    fun orbitSpeed(value: String?): Double = value?.takeIf { it.isNotEmpty() }?.toDoubleOrNull() ?: 1.0

    /** OpenGLManager::create_wxglcanvas(): 0, 2, 4, 8 or 16 samples, 4 for anything else. */
    fun antialiasingSamples(value: String?): Int = value?.takeIf { it in setOf("0", "2", "4", "8", "16") }?.toInt() ?: 4

    /**
     * Plater::priv::auto_slice_delay_seconds(): std::stol() of the value (leading
     * blanks, a sign and the digits after them), 0 for none or one out of range,
     * kept within 0 and the seconds a timer of int milliseconds can wait.
     */
    fun autoSliceDelaySeconds(value: String?): Int {
        val seconds = STOL.find(value.orEmpty())?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        return seconds.coerceIn(0L, Int.MAX_VALUE / 1000L).toInt()
    }

    private val STOL = Regex("""^\s*([+-]?\d+)""")
}

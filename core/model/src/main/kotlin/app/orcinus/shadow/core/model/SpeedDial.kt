package app.orcinus.shadow.core.model

import java.text.Normalizer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** MainFrame's CalibKind: the Calibration menu's wizards, which the Speed Dial runs too (MainFrame::run_calibration()). */
enum class CalibrationKind {
    TEMPERATURE,
    MAX_VOLUMETRIC,
    PRESSURE_ADVANCE,
    FLOW_RATIO,
    RETRACTION,
    CORNERING,
    INPUT_SHAPING_FREQUENCY,
    INPUT_SHAPING_DAMPING,
    VFA,
}

/** AppAction::input: the second phase a command asks for before it runs ("percent", "tab"); null runs it at once. */
enum class SpeedDialInput { PERCENT, TAB }

/**
 * A built-in Speed Dial command (NativeCommand of NativeCommands.hpp): its
 * stable catalog [key], the untranslated English msgids of its [title] and
 * [group], the second phase it asks for, and the SVG base name of its tile
 * ([icon], "" for the placeholder).
 */
data class SpeedDialCommand(
    val key: String,
    val title: String,
    val group: String,
    val input: SpeedDialInput? = null,
    val icon: String = "",
)

/**
 * NativeCommands::build_command_catalog() with the commands the app has, in
 * its order. Left out, as the desktop app leaves out what it cannot run:
 * reset_window_layout (a desktop window's panes), obj_fit_volume (the app has
 * no "Scale to Fit Print Volume"), add_handy_orca_badge (the app has no Orca
 * Badge), sync_ams (BambuLab's device manager), sync_presets (Orca's cloud),
 * help_open_config_folder, help_migrate_filament_presets,
 * help_benchmark_3d_scene and help_check_updates (desktop-only), and the
 * Plugins group (the app runs no plugins).
 */
object SpeedDialCatalog {
    /** kOrcaSourceKey and kOrcaSourceName: every built-in action's source. */
    const val SOURCE_KEY = "orca"
    const val SOURCE_NAME = "OrcaSlicer"

    /** kCommandPrefix, kSettingPrefix, kPlateGotoPrefix and kRecentProjectPrefix. */
    const val COMMAND_PREFIX = "orca_command"
    const val SETTING_PREFIX = "orca_setting"
    const val PLATE_GOTO_PREFIX = "orca_plate_goto"
    const val RECENT_PROJECT_PREFIX = "orca_recent_project"

    /** The group of the dynamic plate actions (PlateAction) and of the recent projects (RecentProjectAction). */
    const val PLATE_GROUP = "Plate"
    const val RECENT_PROJECTS_GROUP = "Recent Projects"

    /** materialize_plate_actions(): "Go to Plate" with the plate's number and name. */
    const val GO_TO_PLATE = "Go to Plate"

    /** The handy models' keys (MenuFactory::handy_models()), which their command keys carry. */
    fun handyKey(model: HandyModel): String = when (model) {
        HandyModel.ORCA_CUBE -> "orca_cube"
        HandyModel.ORCASLICED_COMBO -> "orcasliced_combo"
        HandyModel.ORCA_TOLERANCE_TEST -> "orca_tolerance_test"
        HandyModel.BENCHY -> "3dbenchy"
        HandyModel.CALI_CAT -> "cali_cat"
        HandyModel.AUTODESK_FDM_TEST -> "autodesk_fdm_test"
        HandyModel.VORON_CUBE -> "voron_cube"
        HandyModel.STANFORD_BUNNY -> "stanford_bunny"
        HandyModel.ORCA_STRING_HELL -> "orca_string_hell"
    }

    /** CommandAction's id, keyed by the catalog key: AppAction::compose_id(kCommandPrefix, key, kOrcaSourceKey). */
    fun commandId(key: String): String = composeId(COMMAND_PREFIX, key, SOURCE_KEY)

    /** SettingAction::id_for(): the option key (with "#index" of a vector) and its Preset::Type. */
    fun settingId(optionKey: String, kind: PresetKind): String = "$SETTING_PREFIX:$optionKey:${presetType(kind)}"

    /** PlateAction::id_for(): keyed by the plate's index. */
    fun plateId(index: Int): String = composeId(PLATE_GOTO_PREFIX, index.toString(), SOURCE_KEY)

    /** RecentProjectAction::id_for(): keyed by the project's path. */
    fun recentProjectId(path: String): String = composeId(RECENT_PROJECT_PREFIX, path, SOURCE_KEY)

    /** AppAction::compose_id(): "<prefix>:<title>:<source_key>". */
    fun composeId(prefix: String, title: String, sourceKey: String): String = "$prefix:$title:$sourceKey"

    /** Preset::Type of a tab: TYPE_PRINT 1, TYPE_FILAMENT 3, TYPE_PRINTER 5, TYPE_PLATE 8 and TYPE_MODEL 9. */
    private fun presetType(kind: PresetKind): Int = when (kind) {
        PresetKind.PRINT -> 1
        PresetKind.FILAMENT -> 3
        PresetKind.PRINTER -> 5
        PresetKind.PLATE -> 8
        PresetKind.OBJECT, PresetKind.PART, PresetKind.LAYER -> 9
    }

    /** setting_type_context(): the tab a setting's breadcrumb starts with. */
    fun settingTypeContext(kind: PresetKind): String = when (kind) {
        PresetKind.FILAMENT -> "Filament"
        PresetKind.PRINTER -> "Printer"
        else -> "Process"
    }

    private fun command(key: String, title: String, group: String, icon: String = "", input: SpeedDialInput? = null) =
        SpeedDialCommand(key, title, group, input, icon)

    /** The Add Primitive submenu's shapes and their tiles. */
    private val PRIMITIVES = listOf(
        "Cube" to "menu_obj_cube",
        "Cylinder" to "menu_obj_cylinder",
        "Sphere" to "menu_obj_sphere",
        "Cone" to "menu_obj_cone",
        "Disc" to "menu_obj_disc",
        "Torus" to "menu_obj_torus",
    )

    val commands: List<SpeedDialCommand> = buildList {
        // ---- Slice & Export ----
        add(command("slice_and_preview", "Slice and Preview", "Slice & Export", "media_play"))
        add(command("go_to_layer", "Go to layer (percent)", "Commands", "height_range_layer", SpeedDialInput.PERCENT))
        add(command("go_to_tab", "Go to tab...", "Commands", input = SpeedDialInput.TAB))
        add(command("load_project", "Load Project", "Commands", "menu_open"))
        add(command("save_project", "Save Project", "Commands", "menu_save"))
        add(command("save_project_as", "Save Project As", "Commands", "menu_save"))
        add(command("open_preferences", "Preferences", "Commands", "cog"))
        // ---- Mode ----
        add(command("mode_simple", "Mode: Simple", "Mode", "advanced"))
        add(command("mode_advanced", "Mode: Advanced", "Mode", "advanced"))
        add(command("mode_expert", "Mode: Expert", "Mode", "advanced"))
        add(command("toggle_developer_mode", "Toggle Developer Mode", "Mode", "advanced"))
        // ---- Export pipeline ----
        add(command("export_gcode", "Export G-code", "Slice & Export", "custom-gcode_gcode"))
        add(command("export_stl", "Export STL", "Slice & Export", "save"))
        add(command("export_3mf", "Export 3MF", "Slice & Export", "menu_save"))
        add(command("export_sliced_file", "Export Sliced File", "Slice & Export", "save"))
        add(command("export_all_sliced_file", "Export All Sliced Files", "Slice & Export", "save"))
        // ---- Calibration ----
        add(command("calib_temperature", "Temperature Calibration", "Calibration", "param_temperature"))
        add(command("calib_max_volumetric", "Max Volumetric Speed Calibration", "Calibration", "param_volumetric_speed"))
        add(command("calib_pressure_advance", "Pressure Advance Calibration", "Calibration", "param_flow_ratio_and_pressure_advance"))
        add(command("calib_flow_ratio", "Flow Ratio Calibration", "Calibration", "param_flow_ratio_and_pressure_advance"))
        add(command("calib_retraction", "Retraction Calibration", "Calibration", "param_retraction"))
        add(command("calib_cornering", "Cornering Calibration", "Calibration", "param_precision"))
        add(command("calib_input_shaping_freq", "Input Shaping Frequency Calibration", "Calibration", "param_resonance_avoidance"))
        add(command("calib_input_shaping_damp", "Input Shaping Damping Calibration", "Calibration", "param_resonance_avoidance"))
        add(command("calib_vfa", "VFA Calibration", "Calibration", "param_speed"))
        // ---- View ----
        add(command("view_top", "View: Top", "View"))
        add(command("view_bottom", "View: Bottom", "View"))
        add(command("view_front", "View: Front", "View"))
        add(command("view_rear", "View: Rear", "View"))
        add(command("view_left", "View: Left", "View"))
        add(command("view_right", "View: Right", "View"))
        add(command("view_iso", "View: Isometric", "View"))
        add(command("view_default", "View: Default", "View"))
        add(command("view_fit_bed", "Fit Bed to View", "View"))
        add(command("view_toggle_perspective", "Toggle Perspective", "View"))
        // ---- Object ----
        add(command("obj_delete", "Delete Selected", "Object", "delete"))
        add(command("obj_delete_all", "Delete All Objects", "Object", "delete"))
        add(command("obj_mirror_x", "Mirror X", "Object", "menu_mirror_x"))
        add(command("obj_mirror_y", "Mirror Y", "Object", "menu_mirror_y"))
        add(command("obj_mirror_z", "Mirror Z", "Object", "menu_mirror_z"))
        add(command("obj_split_objects", "Split to Objects", "Object", "menu_split_objects"))
        add(command("obj_split_parts", "Split to Parts", "Object", "menu_split_parts"))
        add(command("obj_center", "Center Selected on Plate", "Object"))
        add(command("obj_drop", "Drop to Bed", "Object", "toolbar_flatten"))
        add(command("obj_instances_up", "Increase Instances", "Object", "instance_add"))
        add(command("obj_instances_down", "Decrease Instances", "Object", "instance_remove"))
        add(command("obj_arrange", "Auto-Arrange", "Object", "toolbar_arrange"))
        add(command("obj_orient", "Auto-Orient", "Object", "toolbar_orient"))
        // ---- Add Primitive ----
        for ((shape, icon) in PRIMITIVES) add(command("add_primitive_${shape.lowercase()}", shape, "Add Primitive", icon))
        add(command("add_primitive_text", "Text", "Add Primitive", "menu_obj_text"))
        add(command("add_primitive_svg", "SVG", "Add Primitive", "menu_obj_svg"))
        // ---- Add Handy models ----
        for (model in HandyModel.entries) add(command("add_handy_${handyKey(model)}", model.label, "Add Handy models"))
        // ---- Plate ----
        add(command("plate_add", "Add Plate", "Plate", "toolbar_add_plate"))
        add(command("plate_duplicate", "Duplicate Plate", "Plate", "menu_copy"))
        add(command("plate_delete", "Delete Plate", "Plate", "delete"))
        add(command("plate_rename", "Rename Plate", "Plate", "plate_name_edit"))
        add(command("plate_toggle_lock", "Toggle Plate Lock", "Plate", "lock_normal"))
        add(command("plate_goto", GO_TO_PLATE, "Plate", "go_next_plate"))
        // ---- Presets ----
        add(command("preset_bundle", "Open Preset Bundle", "Presets", "menu_edit_preset"))
        // ---- Import ----
        add(command("import_file", "Import 3MF/STL/STEP/SVG/OBJ/AMF", "Import", "menu_open"))
        add(command("import_zip_archive", "Import ZIP Archive", "Import", "menu_open"))
        add(command("import_configs", "Import Configs", "Import", "menu_open"))
        // ---- Export extras ----
        add(command("export_stl_multi", "Export All Objects as STLs", "Export", "save"))
        add(command("export_drc_single", "Export All Objects as DRC (one file)", "Export", "save"))
        add(command("export_drc_multi", "Export All Objects as DRCs", "Export", "save"))
        add(command("export_toolpaths_obj", "Export Toolpaths as OBJ", "Export", "custom-gcode_gcode"))
        add(command("export_config", "Export Preset Bundle", "Export", "save"))
        // ---- Help ----
        add(command("help_keyboard_shortcuts", "Keyboard Shortcuts", "Help"))
        add(command("help_setup_wizard", "Setup Wizard", "Help"))
        add(command("help_troubleshoot", "Troubleshoot Center", "Help"))
        add(command("help_network_test", "Open Network Test", "Help"))
        add(command("help_tip_of_the_day", "Show Tip of the Day", "Help", "info"))
        add(command("help_about", "About OrcaSlicer", "Help"))
        add(command("open_wiki", "Open Wiki", "Help", "link_wiki_img"))
        add(command("open_youtube", "Open YouTube Channel", "Help"))
    }

    /** The URLs of open_wiki and open_youtube. */
    const val WIKI_URL = "https://www.orcaslicer.com/wiki/"
    const val YOUTUBE_URL = "https://www.youtube.com/@OfficialOrcaSlicer/videos"
}

/**
 * An action of the Speed Dial's pool as the app has it, before its texts are
 * translated: a command of the catalog, or one of the families the registry
 * materialises at every snapshot (materialize_setting_actions(),
 * materialize_plate_actions() and materialize_recent_project_actions()).
 */
sealed interface SpeedDialEntry {
    val id: String

    data class Command(val command: SpeedDialCommand) : SpeedDialEntry {
        override val id: String get() = SpeedDialCatalog.commandId(command.key)
    }

    /** SettingAction: selecting it jumps to the setting on its tab. */
    data class Setting(val option: SearchOption) : SpeedDialEntry {
        override val id: String get() = SpeedDialCatalog.settingId(option.id, option.kind)
    }

    /** PlateAction: "Go to Plate N", with the plate's [name] when it has one. */
    data class Plate(val index: Int, val name: String) : SpeedDialEntry {
        override val id: String get() = SpeedDialCatalog.plateId(index)
    }

    /** RecentProjectAction: a recent project by its [path], titled with its file [name]. */
    data class RecentProject(val path: String, val name: String) : SpeedDialEntry {
        override val id: String get() = SpeedDialCatalog.recentProjectId(path)
    }
}

/**
 * One action as the Speed Dial page receives it (action_json()): its id, its
 * texts in the app's language, the English counterparts of the translated ones
 * (sent only when they differ, so an English UI searches exactly what it
 * shows), the second phase it asks for, the tile's icon, the settings mode it
 * needs, and the footer's description and wiki link ("" for none).
 */
data class SpeedDialAction(
    val id: String,
    val title: String,
    val source: String,
    val group: String = "",
    val input: SpeedDialInput? = null,
    val icon: String = "",
    val mode: SettingsMode = SettingsMode.SIMPLE,
    val desc: String = "",
    val wiki: String = "",
    val fullLabel: String = "",
    val titleEn: String = "",
    val groupEn: String = "",
    val sourceEn: String = "",
    val fullLabelEn: String = "",
) {
    companion object {
        /** action_json()'s add_alias(): an English text only when it is there and differs from what is shown. */
        fun alias(english: String, local: String): String = if (english.isNotEmpty() && english != local) english else ""
    }
}

/** A notebook page of the "Go to tab..." phase (ActionRegistry::tab_options()); [titleEn] only for a translated id-less name. */
data class SpeedDialTab(val id: String, val title: String, val titleEn: String = "")

/** An action's run history in the "stats" blob: how often and when it last ran (epoch seconds). */
data class SpeedDialStats(val count: Int, val last: Long)

/** ActionRegistry::snapshot(): the frecency-sorted pool, the live favourites in their order, and the recents. */
data class SpeedDialSnapshot(
    val actions: List<SpeedDialAction>,
    val favourites: List<String>,
    val recent: List<SpeedDialAction>,
    /** The persisted favourites held ids with no live action, which snapshot() writes back pruned. */
    val favouritesPruned: Boolean,
)

/** The fields a search match is highlighted in (matchIndex's range keys). */
enum class SpeedDialField { TITLE, GROUP, SOURCE, TITLE_EN, GROUP_EN, SOURCE_EN, FULL_LABEL_EN }

/** matchIndex[id]: whether the eyebrow shows the group, and the ranges matched in each highlighted field. */
data class SpeedDialMatch(val useEyebrowGroup: Boolean, val ranges: Map<SpeedDialField, List<IntRange>>)

/** The active list of the commands phase with the matches its rows highlight. */
data class SpeedDialList(val actions: List<SpeedDialAction>, val matches: Map<String, SpeedDialMatch> = emptyMap())

/** The muted English text a row shows beside a translated one, with its highlighted ranges. */
data class SpeedDialHint(val text: String, val ranges: List<IntRange>?)

/** The inline completion of the last word typed: what follows the typed part, the word, and the action it comes from. */
data class SpeedDialCompletion(val suffix: String, val word: String, val id: String)

/** The selection cursor {zone, i}: the favourites bar or the list. */
data class SpeedDialSelection(val favourites: Boolean = false, val index: Int = 0)

/** The arrow keys the selection follows (nextSel()). */
enum class SpeedDialArrow { UP, DOWN, LEFT, RIGHT }

/**
 * The Speed Dial's model: ActionRegistry's persistence and ordering
 * (ActionRegistry.cpp) and the page's DOM-free helpers (speeddial.js and the
 * shared fuzzy matcher, fuzzy-search.js), ported function by function.
 */
object SpeedDialModel {
    /** ActionRegistry::kFavLimit and K_FAV_LIMIT: the numbered quick-launch slots (Alt+1..9, 0). */
    const val FAV_LIMIT = 10

    /** SPEED_DIAL_RECENT_COUNT_MIN/_DEFAULT/_MAX of AppConfig.hpp. */
    const val RECENT_COUNT_MIN = 0
    const val RECENT_COUNT_DEFAULT = 5
    const val RECENT_COUNT_MAX = 10

    // Search ranking weights: every contiguous match outranks every fuzzy one, and a whole-query
    // match in one field outranks any multi-token match spread over several (speeddial.js).
    private const val SCORE_CONTIGUOUS = 100_000
    private const val SCORE_TITLE = 2000
    private const val SCORE_GROUP = 1000
    private const val SCORE_PHRASE = 10_000_000

    /** HALF_LIFE_DAYS of frecency_score(). */
    private const val HALF_LIFE_DAYS = 30.0

    // ---- ActionRegistry ---------------------------------------------------------

    /** cap_favourites(): at most [limit], each id once, in first-occurrence order. */
    fun capFavourites(ids: List<String>, limit: Int = FAV_LIMIT): List<String> {
        val out = ArrayList<String>(min(ids.size, limit))
        for (id in ids) {
            if (out.size >= limit) break
            if (id !in out) out += id
        }
        return out
    }

    /** frecency_score(): frequency + recency, halving every 30 idle days. */
    fun frecencyScore(count: Int, last: Long, now: Long): Double {
        if (count <= 0) return 0.0
        val age = max(0.0, (now - last).toDouble() / 86_400.0)
        return count * 2.0.pow(-age / HALF_LIFE_DAYS)
    }

    /**
     * snapshot(): the pool sorted by frecency, then title, source and id; the
     * favourites as stored, capped, with the pins that have no live action
     * dropped; and the last [recentLimit] actions launched, newest first.
     */
    fun snapshot(
        actions: List<SpeedDialAction>,
        stats: Map<String, SpeedDialStats>,
        favourites: List<String>,
        recentLimit: Int,
        now: Long,
    ): SpeedDialSnapshot {
        fun score(action: SpeedDialAction) = stats[action.id]?.let { frecencyScore(it.count, it.last, now) } ?: 0.0
        val sorted = actions.sortedWith(
            compareByDescending<SpeedDialAction> { score(it) }.thenBy { it.title }.thenBy { it.source }.thenBy { it.id },
        )
        val ids = actions.mapTo(HashSet()) { it.id }
        val capped = capFavourites(favourites)
        val live = capped.filter { it in ids }
        val recent = actions.filter { (stats[it.id]?.last ?: 0L) > 0L }
            .sortedWith(compareByDescending<SpeedDialAction> { stats[it.id]?.last ?: 0L }.thenBy { it.id })
            .take(recentLimit.coerceAtLeast(0))
        return SpeedDialSnapshot(sorted, live, recent, live.size != capped.size)
    }

    /** set_favourite(): the list with [id] pinned or unpinned; null when pinning would pass [FAV_LIMIT]. */
    fun setFavourite(favourites: List<String>, id: String, on: Boolean): List<String>? {
        val favs = capFavourites(favourites).toMutableList()
        val present = id in favs
        if (on && !present) {
            if (favs.size >= FAV_LIMIT) return null
            favs += id
        }
        if (!on && present) favs -= id
        return favs
    }

    /**
     * reorder_favourites(): the requested order of the ids that are pinned,
     * then the pins the page left out, never more than [FAV_LIMIT].
     */
    fun reorderFavourites(current: List<String>, ids: List<String>): List<String> {
        val next = ArrayList<String>()
        for (id in ids) if (id in current && id !in next) next += id
        for (id in current) if (id !in next) next += id
        return capFavourites(next)
    }

    /** run()'s write-through: the count goes up and the last run is [now]. */
    fun bumpStats(stats: Map<String, SpeedDialStats>, id: String, now: Long): Map<String, SpeedDialStats> =
        stats + (id to SpeedDialStats((stats[id]?.count ?: 0) + 1, now))

    /** AppConfig::get_speed_dial_recent_count(): the number stored, 5 without one, within 0..10. */
    fun recentCount(value: String?): Int {
        val text = value.orEmpty()
        if (text.isEmpty()) return RECENT_COUNT_DEFAULT
        val count = STOI.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: return RECENT_COUNT_DEFAULT
        return count.coerceIn(RECENT_COUNT_MIN, RECENT_COUNT_MAX)
    }

    private val STOI = Regex("""^\s*([+-]?\d+)""")

    /** requires_mode_switch() and needsModeSwitch(): the action needs a mode above the user's. */
    fun needsModeSwitch(mode: SettingsMode, userMode: SettingsMode): Boolean = mode.ordinal > userMode.ordinal

    // ---- fuzzy-search.js ----------------------------------------------------------

    /** FoldChar(): ASCII as it is; otherwise its NFD form without its diacritics. */
    private fun foldChar(ch: Char): String {
        if (ch.code < 0x80) return ch.toString()
        return DIACRITICS.replace(Normalizer.normalize(ch.toString(), Normalizer.Form.NFD), "")
    }

    private val DIACRITICS = Regex("\\p{M}")

    /** NormStable(): the fold, lower-cased, kept to one code unit so offsets stay those of the original. */
    private fun normStable(ch: Char): Char {
        val folded = foldChar(ch)
        val stable = if (folded.length == 1) folded else ch.toString()
        val lower = stable.lowercase()
        return (if (lower.length == 1) lower else stable)[0]
    }

    /** NormText(): every UTF-16 unit folded and lower-cased, one for one. */
    fun normText(text: String): String {
        val out = StringBuilder(text.length)
        for (ch in text) out.append(normStable(ch))
        return out.toString()
    }

    /** Norm() for FuzzyRanges(): the fold lower-cased, which may change the length. */
    private fun norm(ch: Char): String = foldChar(ch).lowercase()

    /**
     * FuzzyRangesNorm(): the most contiguous run of [needle] as an ordered
     * subsequence of [haystack], both normalized; ranges of the original text.
     */
    fun fuzzyRangesNorm(haystack: String, needle: String): List<IntRange>? {
        if (needle.isEmpty()) return null
        val n = haystack.length
        val nl = needle.length
        var best: List<IntRange>? = null
        var bestSpan = 0
        var bestStart = 0
        for (start in 0 until n) {
            if (haystack[start] != needle[0]) continue
            var qi = 0
            val ranges = ArrayList<IntArray>()
            var lastEnd = start
            var i = start
            while (i < n && qi < nl) {
                if (haystack[i] == needle[qi]) {
                    val last = ranges.lastOrNull()
                    if (last != null && last[1] == i) last[1] = i + 1 else ranges += intArrayOf(i, i + 1)
                    lastEnd = i + 1
                    qi++
                }
                i++
            }
            if (qi != nl) continue
            val span = lastEnd - start
            if (best == null || span < bestSpan || (span == bestSpan && start < bestStart)) {
                best = ranges.map { it[0] until it[1] }
                bestSpan = span
                bestStart = start
                if (span == nl) return best
            }
        }
        return best
    }

    /** FuzzyRanges(): [query] as an ordered subsequence of [text], leftmost-greedy. */
    fun fuzzyRanges(text: String, query: String): List<IntRange>? {
        val needle = query.map(::norm).joinToString("")
        if (needle.isEmpty()) return null
        val ranges = ArrayList<IntArray>()
        var qi = 0
        var i = 0
        while (i < text.length && qi < needle.length) {
            if (norm(text[i]) == needle[qi].toString()) {
                val last = ranges.lastOrNull()
                if (last != null && last[1] == i) last[1] = i + 1 else ranges += intArrayOf(i, i + 1)
                qi++
            }
            i++
        }
        return if (qi == needle.length) ranges.map { it[0] until it[1] } else null
    }

    /** A word character of a JavaScript RegExp without the u flag: \w is [A-Za-z0-9_]. */
    private fun isWord(ch: Char): Boolean = ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '_'

    /** \b at [at] of [text]: a word character on one side and none on the other. */
    private fun isBoundary(text: String, at: Int): Boolean {
        val before = at > 0 && isWord(text[at - 1])
        val after = at < text.length && isWord(text[at])
        return before != after
    }

    /** new RegExp("\\b" + EscapeRegExp(needle) + "\\b").exec(): the first whole-word occurrence, or -1. */
    private fun wholeWordIndex(text: String, needle: String): Int {
        var from = 0
        while (true) {
            val at = text.indexOf(needle, from)
            if (at < 0) return -1
            if (isBoundary(text, at) && isBoundary(text, at + needle.length)) return at
            from = at + 1
        }
    }

    // ---- speeddial.js: search ---------------------------------------------------

    private class FieldMatch(val score: Int, val ranges: List<IntRange>, val contiguous: Boolean)

    /** fieldMatchScore(): a whole-word hit first, else the most contiguous fuzzy run; null when absent. */
    private fun fieldMatchScore(norm: String, needle: String, wholeWord: Boolean): FieldMatch? {
        if (needle.isEmpty()) return null
        if (wholeWord) {
            val at = wholeWordIndex(norm, needle)
            if (at >= 0) return FieldMatch(1000 - at * 10, listOf(at until at + needle.length), contiguous = true)
        }
        val ranges = fuzzyRangesNorm(norm, needle) ?: return null
        var gaps = 0
        var length = 0
        ranges.forEachIndexed { i, range ->
            if (i > 0) gaps += range.first - (ranges[i - 1].last + 1)
            length += range.last + 1 - range.first
        }
        return FieldMatch(1000 - ranges[0].first * 10 - gaps * 10, ranges, ranges.size == 1 && length == needle.length)
    }

    /** SEARCH_FIELDS: each searchable text with its weight and the field its ranges highlight (null: search only). */
    private class SearchField(val text: (SpeedDialAction) -> String, val weight: Int, val range: SpeedDialField?)

    private val SEARCH_FIELDS = listOf(
        SearchField({ it.title }, SCORE_TITLE, SpeedDialField.TITLE),
        SearchField({ it.group }, SCORE_GROUP, SpeedDialField.GROUP),
        SearchField({ it.source }, 0, SpeedDialField.SOURCE),
        SearchField({ it.fullLabel }, 0, null),
        SearchField({ it.titleEn }, SCORE_TITLE, SpeedDialField.TITLE_EN),
        SearchField({ it.groupEn }, SCORE_GROUP, SpeedDialField.GROUP_EN),
        SearchField({ it.sourceEn }, 0, SpeedDialField.SOURCE_EN),
        SearchField({ it.fullLabelEn }, 0, SpeedDialField.FULL_LABEL_EN),
    )

    private class Haystack(val norm: String, val weight: Int, val range: SpeedDialField?)

    /** searchFields(): an action's non-empty fields, normalized once for the pool. */
    private fun haystacks(action: SpeedDialAction, cache: MutableMap<String, List<Haystack>>): List<Haystack> =
        cache.getOrPut(action.id) {
            SEARCH_FIELDS.mapNotNull { field -> normText(field.text(action)).takeIf { it.isNotEmpty() }?.let { Haystack(it, field.weight, field.range) } }
        }

    private class FieldsMatch(val score: Int, val ranges: Map<SpeedDialField, List<IntRange>>)

    /** matchFields(): one needle against every field: the best weighted score and each highlighted field's ranges. */
    private fun matchFields(fields: List<Haystack>, needle: String): FieldsMatch? {
        var best: Int? = null
        var ranges: MutableMap<SpeedDialField, List<IntRange>>? = null
        for (field in fields) {
            val match = fieldMatchScore(field.norm, needle, wholeWord = true) ?: continue
            val value = (if (match.contiguous) SCORE_CONTIGUOUS else 0) + field.weight + match.score
            if (best == null || value > best) best = value
            if (field.range != null) (ranges ?: HashMap<SpeedDialField, List<IntRange>>().also { ranges = it })[field.range] = match.ranges
        }
        return best?.let { FieldsMatch(it, ranges.orEmpty()) }
    }

    /** mergeRanges(): the ranges of several tokens in one field, sorted and coalesced. */
    fun mergeRanges(ranges: List<List<IntRange>>): List<IntRange>? {
        val flat = ranges.flatten().sortedWith(compareBy<IntRange> { it.first }.thenBy { it.last })
        if (flat.isEmpty()) return null
        val out = ArrayList<IntArray>()
        out += intArrayOf(flat[0].first, flat[0].last + 1)
        for (range in flat.drop(1)) {
            val last = out.last()
            if (range.first <= last[1]) last[1] = max(last[1], range.last + 1) else out += intArrayOf(range.first, range.last + 1)
        }
        return out.map { it[0] until it[1] }
    }

    /** queryTokens(): the query's whitespace-separated words, normalized. */
    fun queryTokens(query: String): List<String> {
        val norm = normText(query.trim())
        return if (norm.isEmpty()) emptyList() else norm.split(WHITESPACE).filter(String::isNotEmpty)
    }

    private val WHITESPACE = Regex("\\s+")

    /** MODE_WORDS: the words that name a settings mode; Simple is left out so it never floods the list. */
    private val MODE_WORDS = mapOf(
        "advanced" to SettingsMode.ADVANCED,
        "expert" to SettingsMode.EXPERT,
        "developer" to SettingsMode.DEVELOP,
        "develop" to SettingsMode.DEVELOP,
    )

    /** modeFilterFromQuery(): the modes named as whole words in [query], once each. */
    fun modeFilterFromQuery(query: String): List<SettingsMode> {
        val found = ArrayList<SettingsMode>()
        normText(query.trim()).split(NON_ALNUM).forEach { word -> MODE_WORDS[word]?.let { if (it !in found) found += it } }
        return found
    }

    private val NON_ALNUM = Regex("[^a-z0-9]+")

    /**
     * searchActions(): every action matching [query], ranked by relevance. The
     * whole query in one field (a phrase) outranks a match whose words lie in
     * different fields; a mode keyword appends every setting needing that mode.
     */
    fun searchActions(actions: List<SpeedDialAction>, query: String): SpeedDialList {
        val q = query.trim()
        if (q.isEmpty()) return SpeedDialList(actions)
        val needle = normText(q)
        val tokens = queryTokens(q)
        val modes = modeFilterFromQuery(q)
        // A one-word query's only token is the needle itself: its token pass would repeat the phrase's.
        val tokenPass = tokens.size != 1 || tokens[0] != needle
        val cache = HashMap<String, List<Haystack>>()
        val scored = ArrayList<Pair<SpeedDialAction, Int>>()
        val matches = HashMap<String, SpeedDialMatch>()
        for (action in actions) {
            val fields = haystacks(action, cache)
            val phrase = matchFields(fields, needle)
            val score: Int
            val ranges: Map<SpeedDialField, List<IntRange>>
            if (phrase != null) {
                score = phrase.score + SCORE_PHRASE
                ranges = phrase.ranges
            } else {
                if (!tokenPass) continue
                var sum = 0
                val perField = HashMap<SpeedDialField, MutableList<List<IntRange>>>()
                var all = true
                for (token in tokens) {
                    val match = matchFields(fields, token)
                    if (match == null) {
                        all = false
                        break
                    }
                    sum += match.score
                    match.ranges.forEach { (field, fieldRanges) -> perField.getOrPut(field) { ArrayList() } += fieldRanges }
                }
                if (!all) continue
                score = sum
                ranges = perField.mapNotNull { (field, list) -> mergeRanges(list)?.let { field to it } }.toMap()
            }
            matches[action.id] = SpeedDialMatch(useEyebrowGroup = action.group.isNotEmpty(), ranges = ranges)
            scored += action to score
        }
        val ranked = scored.sortedWith(
            compareByDescending<Pair<SpeedDialAction, Int>> { it.second }.thenBy { it.first.title }.thenBy { it.first.id },
        ).map { it.first }
        if (modes.isEmpty()) return SpeedDialList(ranked, matches)
        val seen = ranked.mapTo(HashSet()) { it.id }
        val extras = actions.filter { it.id !in seen && it.mode in modes }.sortedWith(compareBy<SpeedDialAction> { it.title }.thenBy { it.id })
        return SpeedDialList(ranked + extras, matches)
    }

    /** completionWords(): the words of a text, split at blanks and the breadcrumb's colons. */
    private fun completionWords(text: String): List<String> = text.split(COMPLETION_SPLIT).filter(String::isNotEmpty)

    private val COMPLETION_SPLIT = Regex("[\\s:]+")
    private val LAST_TOKEN = Regex("(\\S+)\\s*$")

    /**
     * completionFor(): the first word of the ten best results (their name,
     * then breadcrumb, then their English aliases) that the last word typed
     * begins; null for none.
     */
    fun completionFor(query: String, list: List<SpeedDialAction>): SpeedDialCompletion? {
        val token = LAST_TOKEN.find(query)?.groupValues?.get(1) ?: return null
        val prefix = normText(token)
        if (prefix.isEmpty()) return null
        for (action in list.take(10)) {
            val fields = listOf(action.title, action.group, action.source, action.fullLabel, action.titleEn, action.groupEn, action.sourceEn, action.fullLabelEn)
            for (field in fields) {
                for (word in completionWords(field)) {
                    val norm = normText(word)
                    if (norm.length > prefix.length && norm.startsWith(prefix)) return SpeedDialCompletion(word.substring(prefix.length), word, action.id)
                }
            }
        }
        return null
    }

    /** englishHint(): the English name a row found only through an English alias shows; null otherwise. */
    fun englishHint(action: SpeedDialAction, match: SpeedDialMatch?, visibleMatch: Boolean): SpeedDialHint? {
        if (match == null || visibleMatch) return null
        val fields = listOf(
            SpeedDialField.TITLE_EN to action.titleEn,
            SpeedDialField.GROUP_EN to action.groupEn,
            SpeedDialField.SOURCE_EN to action.sourceEn,
            SpeedDialField.FULL_LABEL_EN to action.fullLabelEn,
        )
        val matched = fields.firstOrNull { (field, _) -> match.ranges[field] != null } ?: return null
        if (action.titleEn.isNotEmpty()) return SpeedDialHint(action.titleEn, match.ranges[SpeedDialField.TITLE_EN])
        return matched.second.takeIf { it.isNotEmpty() }?.let { SpeedDialHint(it, match.ranges[matched.first]) }
    }

    /** englishBreadcrumb(): the English group or source path a row matched through; null when neither did. */
    fun englishBreadcrumb(action: SpeedDialAction, match: SpeedDialMatch?): SpeedDialHint? {
        if (match == null) return null
        match.ranges[SpeedDialField.GROUP_EN]?.let { if (action.groupEn.isNotEmpty()) return SpeedDialHint(action.groupEn, it) }
        match.ranges[SpeedDialField.SOURCE_EN]?.let { if (action.sourceEn.isNotEmpty()) return SpeedDialHint(action.sourceEn, it) }
        return null
    }

    // ---- speeddial.js: lists ----------------------------------------------------

    /** actionCategory(): the group, or the first segment of the source breadcrumb, or [other]. */
    fun actionCategory(action: SpeedDialAction, other: String): String {
        if (action.group.isNotEmpty()) return action.group
        val source = action.source
        val at = source.indexOf(" : ")
        val category = if (at == -1) source else source.substring(0, at)
        return category.ifEmpty { other }
    }

    /** actionEyebrow(): the group, else the source. */
    fun actionEyebrow(action: SpeedDialAction): String = action.group.ifEmpty { action.source }

    /** groupActions(): stable buckets by category, the categories in case-insensitive order. */
    fun groupActions(list: List<SpeedDialAction>, other: String): List<SpeedDialAction> {
        val buckets = LinkedHashMap<String, MutableList<SpeedDialAction>>()
        for (action in list) buckets.getOrPut(actionCategory(action, other)) { ArrayList() } += action
        return buckets.keys.sortedBy { it.lowercase() }.flatMap { buckets.getValue(it) }
    }

    /**
     * commandList(): a typed query ranks the whole pool; an empty one shows the
     * recents, then every other action grouped under its category.
     */
    fun commandList(actions: List<SpeedDialAction>, recents: List<SpeedDialAction>, query: String, other: String): SpeedDialList {
        if (query.trim().isNotEmpty()) return searchActions(actions, query)
        val recentIds = recents.mapTo(HashSet()) { it.id }
        return SpeedDialList(recents + groupActions(actions.filter { it.id !in recentIds }, other))
    }

    /** commandSections(): the header above each list index of the empty-query list, "Recent" first. */
    fun commandSections(list: List<SpeedDialAction>, recentCount: Int, query: String, recent: String, other: String): Map<Int, String> {
        if (query.trim().isNotEmpty() || list.isEmpty()) return emptyMap()
        val sections = LinkedHashMap<Int, String>()
        if (recentCount > 0) sections[0] = recent
        var previous: String? = null
        for (i in recentCount until list.size) {
            val category = actionCategory(list[i], other)
            if (i == recentCount || category != previous) sections[i] = category
            previous = category
        }
        return sections
    }

    /** visibleFavourites(): the pins with a live action, each once, in their order. */
    fun visibleFavourites(favourites: List<String>, actions: List<SpeedDialAction>): List<String> {
        val live = actions.mapTo(HashSet()) { it.id }
        return favourites.filterIndexed { i, id -> id in live && favourites.indexOf(id) == i }
    }

    /** favSlotForIndex(): the badge of a bar index, "1".."9" then "0" for the tenth. */
    fun favSlotForIndex(index: Int): String? = when {
        index < 0 || index >= FAV_LIMIT -> null
        index < 9 -> (index + 1).toString()
        else -> "0"
    }

    /** favIndexForDigit(): 1..9 to 0..8, 0 to 9, -1 for anything else. */
    fun favIndexForDigit(digit: Int?): Int = when (digit) {
        null -> -1
        0 -> 9
        in 1..9 -> digit - 1
        else -> -1
    }

    /** nextSel(): Down from the bar to the list, wrapping at its end; Up wraps, or rises to the bar; Left and Right move in the bar. */
    fun nextSelection(selection: SpeedDialSelection, arrow: SpeedDialArrow, listSize: Int, favouriteCount: Int): SpeedDialSelection {
        val last = max(0, listSize - 1)
        val i = selection.index
        return when (arrow) {
            SpeedDialArrow.DOWN -> if (selection.favourites) SpeedDialSelection(false, 0) else SpeedDialSelection(false, if (i >= last) 0 else i + 1)
            SpeedDialArrow.UP -> when {
                selection.favourites -> selection
                i <= 0 -> if (favouriteCount > 0) SpeedDialSelection(true, 0) else SpeedDialSelection(false, last)
                else -> SpeedDialSelection(false, i - 1)
            }
            SpeedDialArrow.LEFT -> if (selection.favourites) SpeedDialSelection(true, max(0, i - 1)) else selection
            SpeedDialArrow.RIGHT -> if (selection.favourites) SpeedDialSelection(true, min(favouriteCount - 1, i + 1)) else selection
        }
    }

    /** selectedActionId(): the id the cursor stands on in the bar or the active list. */
    fun selectedActionId(selection: SpeedDialSelection, list: List<SpeedDialAction>, favourites: List<String>): String? =
        if (selection.favourites) favourites.getOrNull(selection.index) else list.getOrNull(selection.index)?.id

    /** actionHasDetail(): a description or a wiki page for the footer to show. */
    fun hasDetail(action: SpeedDialAction?): Boolean = action != null && (action.desc.isNotEmpty() || action.wiki.isNotEmpty())

    // ---- speeddial.js: tabs -----------------------------------------------------

    /** prettySource(): every word's first letter upper-cased, the rest lower. */
    fun prettySource(source: String): String {
        val lower = source.lowercase()
        val out = StringBuilder(lower.length)
        lower.forEachIndexed { i, ch -> out.append(if (isWord(ch) && (i == 0 || !isWord(lower[i - 1]))) ch.uppercaseChar() else ch) }
        return out.toString()
    }

    /** tabTitle(): the page's label, or for one added without a label its title-cased id ("home" is "Home"). */
    fun tabTitle(tab: SpeedDialTab): String = tab.title.trim().ifEmpty { prettySource(tab.id) }

    /** filterTabs(): the pages whose title, id or English title the query fuzzily matches. */
    fun filterTabs(tabs: List<SpeedDialTab>, query: String): List<SpeedDialTab> {
        val q = query.trim()
        if (q.isEmpty()) return tabs
        return tabs.filter { fuzzyRanges(tabTitle(it), q) != null || fuzzyRanges(it.id, q) != null || (it.titleEn.isNotEmpty() && fuzzyRanges(it.titleEn, q) != null) }
    }

    /** tabAliasHint(): the English title of a page matched only through it, with its ranges. */
    fun tabAliasHint(tab: SpeedDialTab, query: String): SpeedDialHint? {
        val q = query.trim()
        if (q.isEmpty() || tab.titleEn.isEmpty()) return null
        if (fuzzyRanges(tabTitle(tab), q) != null || fuzzyRanges(tab.id, q) != null) return null
        return fuzzyRanges(tab.titleEn, q)?.let { SpeedDialHint(tab.titleEn, it) }
    }

    /** runJumpToLayer(): the percentage typed, 0 to 100; null for anything else. */
    fun layerPercent(text: String): Double? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        // parseFloat(): the longest number the text starts with.
        val value = PARSE_FLOAT.find(trimmed)?.value?.toDoubleOrNull() ?: return null
        return value.takeIf { it.isFinite() && it in 0.0..100.0 }
    }

    private val PARSE_FLOAT = Regex("""^[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?""")
}

package app.orcinus.shadow.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.orcinus.shadow.core.designsystem.component.OrcaNotification
import app.orcinus.shadow.core.designsystem.component.OrcaNotificationLevel
import app.orcinus.shadow.core.designsystem.component.OrcaNotificationText
import app.orcinus.shadow.core.model.AppConfigKeys
import app.orcinus.shadow.core.model.Axis
import app.orcinus.shadow.core.model.CalibrationKind
import app.orcinus.shadow.core.model.CameraView
import app.orcinus.shadow.core.model.DialogIcon
import app.orcinus.shadow.core.model.ExternalDocumentReference
import app.orcinus.shadow.core.model.HandyModel
import app.orcinus.shadow.core.model.MeshFormat
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.PlateState
import app.orcinus.shadow.core.model.PresetKind
import app.orcinus.shadow.core.model.SearchCatalogOutcome
import app.orcinus.shadow.core.model.SearchOption
import app.orcinus.shadow.core.model.SettingsDialog
import app.orcinus.shadow.core.model.SettingsMode
import app.orcinus.shadow.core.model.SettingsRequest
import app.orcinus.shadow.core.model.ShortcutAction
import app.orcinus.shadow.core.model.SpeedDialAction
import app.orcinus.shadow.core.model.SpeedDialCatalog
import app.orcinus.shadow.core.model.SpeedDialEntry
import app.orcinus.shadow.core.model.SpeedDialModel
import app.orcinus.shadow.core.model.SpeedDialStats
import app.orcinus.shadow.core.model.SpeedDialTab
import app.orcinus.shadow.core.ui.orca.LocalOrcaCatalog
import app.orcinus.shadow.core.ui.orca.orcaText
import app.orcinus.shadow.core.ui.settings.SettingsQuestionDialog
import app.orcinus.shadow.core.ui.shortcuts.KeyboardShortcuts
import app.orcinus.shadow.core.ui.shortcuts.LocalKeyboardShortcuts
import app.orcinus.shadow.core.ui.shortcuts.ShortcutOutcome
import app.orcinus.shadow.core.ui.shortcuts.ShortcutReport
import app.orcinus.shadow.core.ui.speeddial.SETTINGS_MODE_CONTEXT
import app.orcinus.shadow.core.ui.speeddial.SpeedDialSheet
import app.orcinus.shadow.core.ui.speeddial.SpeedDialSheetActions
import app.orcinus.shadow.core.ui.speeddial.speedDialAction
import app.orcinus.shadow.domain.plate.AddModelToPlateUseCase
import app.orcinus.shadow.domain.plate.ObservePlateUseCase
import app.orcinus.shadow.domain.plate.PresetSettingsTabs
import app.orcinus.shadow.domain.plate.RecentProjectsUseCase
import app.orcinus.shadow.domain.preferences.AppPreferences
import app.orcinus.shadow.domain.preferences.SetPreferenceUseCase
import app.orcinus.shadow.domain.preferences.SpeedDialPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the open Speed Dial lists: the pool's entries (the catalog's commands,
 * the plates and the recent projects at once, the settings once the engine
 * listed them, [complete]), and the state OrcaSlicer.conf keeps for it.
 */
data class SpeedDialData(
    val entries: List<SpeedDialEntry>,
    val favourites: List<String>,
    val stats: Map<String, SpeedDialStats>,
    val tooltipExpanded: Boolean,
    /** The opening's time (epoch seconds), which the frecency counts from. */
    val now: Long,
    val complete: Boolean = false,
)

/**
 * ActionRegistry and the parts of SpeedDialWebDialog that are no page:
 * request_show() materialises the pool (snapshot()), and the page's commands
 * pin, reorder, collapse the footer and record each run (run()'s write-through),
 * with the mode switches and the recent projects the commands run.
 */
class SpeedDialViewModel(
    private val preferences: SpeedDialPreferences,
    private val appPreferences: AppPreferences,
    private val setPreference: SetPreferenceUseCase,
    private val settingsTabs: PresetSettingsTabs,
    private val recentProjects: RecentProjectsUseCase,
    private val addModelToPlate: AddModelToPlateUseCase,
    observePlate: ObservePlateUseCase,
) : ViewModel() {
    private val plate: StateFlow<PlateState> = observePlate()
    private val state = MutableStateFlow<SpeedDialData?>(null)

    /** The open dial's pool; null while it is closed. */
    val data: StateFlow<SpeedDialData?> = state.asStateFlow()

    /** "Open the Speed Dial from the keyboard" (enable_speed_dial). */
    val keyboardEnabled: StateFlow<Boolean> = appPreferences.values.map { AppConfigKeys.bool(it[AppConfigKeys.ENABLE_SPEED_DIAL]) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** get_speed_dial_recent_count() */
    fun recentLimit(): Int = SpeedDialModel.recentCount(appPreferences[AppConfigKeys.SPEED_DIAL_RECENT_COUNT])

    /** GUI_App::get_mode(): the developer-mode override, else the mode the settings show. */
    fun userMode(): SettingsMode = plate.value.settingsTabs[PresetKind.PRINT]?.settings?.mode ?: SettingsMode.SIMPLE

    /** request_show(): the pool, materialised as it is now; the settings follow as the engine lists them. */
    fun open() {
        if (state.value != null) return
        viewModelScope.launch {
            val saved = preferences.load()
            val now = System.currentTimeMillis() / 1000
            val current = plate.value
            val commands = SpeedDialCatalog.commands.map { SpeedDialEntry.Command(it) }
            // materialize_plate_actions(): a plate per "Go to Plate N", not in the preview-only mode of a G-code.
            val plates = if (current.previewOnly == null) current.plates.mapIndexed { index, plate -> SpeedDialEntry.Plate(index, plate.name) } else emptyList()
            // materialize_recent_project_actions(): the recent projects that are still there.
            recentProjects.load()
            val recents = recentProjects.recent.value.map { recentProjects.describe(it) }
                .filterNot { it.missing }
                .map { SpeedDialEntry.RecentProject(it.document.value, it.name) }
            state.value = SpeedDialData(commands + plates + recents, saved.favourites, saved.stats, saved.tooltipExpanded, now)
            // materialize_setting_actions(): every setting the tabs show, in every mode.
            val settings = (settingsTabs.searchCatalog() as? SearchCatalogOutcome.Success)?.options.orEmpty()
                .distinctBy { SpeedDialCatalog.settingId(it.id, it.kind) }
                .map { SpeedDialEntry.Setting(it) }
            state.update { it?.copy(entries = it.entries + settings, complete = true) }
        }
    }

    /** Hide(): the dial closes. */
    fun close() {
        state.value = null
    }

    /** The entry the page's action stands for. */
    fun entry(id: String): SpeedDialEntry? = state.value?.entries?.firstOrNull { it.id == id }

    /** toggle_favourite: false when the bar is full, which the page says. */
    suspend fun setFavourite(id: String, on: Boolean): Boolean {
        if (!preferences.setFavourite(id, on)) return false
        state.update { data -> data?.copy(favourites = SpeedDialModel.setFavourite(data.favourites, id, on) ?: data.favourites) }
        return true
    }

    /** reorder_favourites */
    fun reorderFavourites(ids: List<String>) {
        state.update { data -> data?.copy(favourites = SpeedDialModel.reorderFavourites(data.favourites, ids)) }
        viewModelScope.launch { preferences.reorderFavourites(ids) }
    }

    /** snapshot(): the pins without a live action are dropped from what is kept, once the whole pool is there. */
    fun pruneFavourites(live: List<String>) {
        state.update { it?.copy(favourites = live) }
        viewModelScope.launch { preferences.saveFavourites(live) }
    }

    /** set_tooltip_expanded */
    fun setTooltipExpanded(expanded: Boolean) {
        state.update { it?.copy(tooltipExpanded = expanded) }
        viewModelScope.launch { preferences.setTooltipExpanded(expanded) }
    }

    /** ActionRegistry::run()'s write-through of the action that ran. */
    fun recordRun(id: String) {
        viewModelScope.launch { preferences.recordRun(id, System.currentTimeMillis() / 1000) }
    }

    /**
     * GUI_App::set_mode(): a developer-mode override is cleared first, then
     * the mode is saved (save_mode()), as the process tab's mode switch saves it.
     */
    fun setMode(mode: SettingsMode) {
        if (appPreferences.bool(AppConfigKeys.DEVELOPER_MODE)) setPreference(AppConfigKeys.DEVELOPER_MODE, "false")
        settingsTabs.request(PresetKind.PRINT, SettingsRequest.SetMode(mode))
    }

    /** toggle_developer_mode: Preferences > Developer > Developer mode flipped; true when it is now on. */
    fun toggleDeveloperMode(): Boolean {
        val on = !appPreferences.bool(AppConfigKeys.DEVELOPER_MODE)
        setPreference(AppConfigKeys.DEVELOPER_MODE, on.toString())
        return on
    }

    /** GUI_App::enable_developer_mode(), before a jump to a Developer setting. */
    fun enableDeveloperMode() = setPreference(AppConfigKeys.DEVELOPER_MODE, "true")

    /**
     * RecentProjectAction::run(): MainFrame::open_recent_project(), which
     * refuses while the plate slices and says so of a file that is gone.
     */
    suspend fun openRecent(path: String): OrcaText? {
        if (plate.value.slicing != null) return OrcaText("new or open project file is not allowed during the slicing process!")
        val document = ExternalDocumentReference(path)
        if (!recentProjects.exists(document)) return OrcaText("The project is no longer available.")
        addModelToPlate.openRecent(document)
        return null
    }

    /** is_fff_plater(): the plates' commands are refused in the preview-only mode of a G-code. */
    fun platesAvailable(): Boolean = plate.value.previewOnly == null
}

/**
 * The workspace's side of the Speed Dial: the dial while it is open, the
 * commands it runs, each through what the menu, the toolbar or the page that
 * has it runs (NativeCommands' runners), and their results as notifications
 * (push_notification(CustomNotification)). [shownTab] is the notebook page
 * shown, by its id; [onShowTab] selects one as the tab bar does.
 */
@Composable
internal fun SpeedDialHost(
    viewModel: SpeedDialViewModel,
    shownTab: String,
    tabs: List<SpeedDialTab>,
    onShowTab: (String) -> Unit,
    onShowSidebar: () -> Unit,
    onOpenSetting: (SearchOption) -> Unit,
    onOpenPreferences: () -> Unit,
    onOpenSetupWizard: () -> Unit,
    onOpenTroubleshoot: () -> Unit,
    onOpenNetworkTest: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val shortcuts = LocalKeyboardShortcuts.current
    val catalog = LocalOrcaCatalog.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val data = viewModel.data.collectAsStateWithLifecycle().value
    var notice by remember { mutableStateOf<ShortcutReport?>(null) }
    var modePrompt by remember { mutableStateOf<Pair<SpeedDialAction, SearchOption>?>(null) }
    val currentTab by rememberUpdatedState(shownTab)

    /**
     * The command done by the page shown that has it; or, with [ensureTab],
     * by that tab's page once it shows (ensure_3d_view()); with [fallbackTab],
     * by that page when the one shown has none; with [sidebar], by the
     * sidebar once it shows. Null when no page took it.
     */
    suspend fun perform(action: ShortcutAction, ensureTab: String? = null, fallbackTab: String? = null, sidebar: Boolean = false): ShortcutOutcome? {
        val keys = shortcuts ?: return null
        val wait = if (sidebar) TAB_WAIT_MILLIS else PAGE_WAIT_MILLIS
        if (ensureTab != null && currentTab != ensureTab) {
            onShowTab(ensureTab)
            keys.performWithin(action, wait)?.let { return it }
        } else {
            keys.performReporting(action)?.let { return it }
            if (fallbackTab != null && currentTab != fallbackTab) {
                onShowTab(fallbackTab)
                keys.performWithin(action, wait)?.let { return it }
            }
        }
        if (!sidebar) return null
        onShowSidebar()
        return keys.performWithin(action, PAGE_WAIT_MILLIS)
    }

    fun show(report: ShortcutReport?) {
        if (report != null) notice = report
    }

    /** The plate commands, refused in the preview-only mode of a G-code (plate_unavailable()). */
    suspend fun plateCommand(action: ShortcutAction) {
        if (!viewModel.platesAvailable()) {
            show(ShortcutReport(OrcaText("Plates are a filament (FFF) feature.")))
            return
        }
        show(perform(action, fallbackTab = TAB_PREPARE)?.report)
    }

    /** NativeCommands::run(): what the command of [key] runs, with the second phase's [param]. */
    suspend fun command(key: String, param: String) {
        val object3D: suspend (ShortcutAction) -> Unit = { show(perform(it, ensureTab = TAB_PREPARE)?.report) }
        val sidebar: suspend (ShortcutAction) -> Unit = { show(perform(it, sidebar = true)?.report) }
        val page: suspend (ShortcutAction) -> Unit = { show(perform(it)?.report) }
        when (key) {
            "slice_and_preview" -> {
                page(ShortcutAction.SlicePlate)
                onShowTab(TAB_PREVIEW)
            }
            "go_to_layer" -> show(perform(ShortcutAction.GoToLayerPercent(param.toDoubleOrNull() ?: 50.0), ensureTab = TAB_PREVIEW)?.report)
            "go_to_tab" -> if (param.isNotEmpty()) onShowTab(param)
            "load_project" -> page(ShortcutAction.OpenProject)
            "save_project" -> page(ShortcutAction.SaveProject)
            "save_project_as" -> page(ShortcutAction.SaveProjectAs)
            "open_preferences" -> onOpenPreferences()
            "mode_simple" -> viewModel.setMode(SettingsMode.SIMPLE)
            "mode_advanced" -> viewModel.setMode(SettingsMode.ADVANCED)
            "mode_expert" -> viewModel.setMode(SettingsMode.EXPERT)
            "toggle_developer_mode" ->
                show(ShortcutReport(OrcaText(if (viewModel.toggleDeveloperMode()) "Developer mode enabled." else "Developer mode disabled.")))
            "export_gcode" -> sidebar(ShortcutAction.ExportGcode)
            "export_stl" -> sidebar(ShortcutAction.ExportMeshes(MeshFormat.STL, multi = false))
            "export_3mf" -> sidebar(ShortcutAction.ExportGeneric3mf)
            "export_sliced_file" -> page(ShortcutAction.ExportSlicedFile)
            "export_all_sliced_file" -> sidebar(ShortcutAction.ExportAllSlicedFiles)
            "calib_temperature" -> show(perform(ShortcutAction.Calibrate(CalibrationKind.TEMPERATURE), ensureTab = TAB_PREPARE, sidebar = true)?.report)
            "calib_max_volumetric" -> show(perform(ShortcutAction.Calibrate(CalibrationKind.MAX_VOLUMETRIC), ensureTab = TAB_PREPARE, sidebar = true)?.report)
            "calib_pressure_advance" -> show(perform(ShortcutAction.Calibrate(CalibrationKind.PRESSURE_ADVANCE), ensureTab = TAB_PREPARE, sidebar = true)?.report)
            "calib_flow_ratio" -> show(perform(ShortcutAction.Calibrate(CalibrationKind.FLOW_RATIO), ensureTab = TAB_PREPARE, sidebar = true)?.report)
            "calib_retraction" -> show(perform(ShortcutAction.Calibrate(CalibrationKind.RETRACTION), ensureTab = TAB_PREPARE, sidebar = true)?.report)
            "calib_cornering" -> show(perform(ShortcutAction.Calibrate(CalibrationKind.CORNERING), ensureTab = TAB_PREPARE, sidebar = true)?.report)
            "calib_input_shaping_freq" ->
                show(perform(ShortcutAction.Calibrate(CalibrationKind.INPUT_SHAPING_FREQUENCY), ensureTab = TAB_PREPARE, sidebar = true)?.report)
            "calib_input_shaping_damp" ->
                show(perform(ShortcutAction.Calibrate(CalibrationKind.INPUT_SHAPING_DAMPING), ensureTab = TAB_PREPARE, sidebar = true)?.report)
            "calib_vfa" -> show(perform(ShortcutAction.Calibrate(CalibrationKind.VFA), ensureTab = TAB_PREPARE, sidebar = true)?.report)
            // view_command(): Plater::select_view() of the panel shown.
            "view_top" -> page(ShortcutAction.SelectView(CameraView.TOP))
            "view_bottom" -> page(ShortcutAction.SelectView(CameraView.BOTTOM))
            "view_front" -> page(ShortcutAction.SelectView(CameraView.FRONT))
            "view_rear" -> page(ShortcutAction.SelectView(CameraView.REAR))
            "view_left" -> page(ShortcutAction.SelectView(CameraView.LEFT))
            "view_right" -> page(ShortcutAction.SelectView(CameraView.RIGHT))
            "view_iso" -> page(ShortcutAction.SelectView(CameraView.ISO))
            "view_default" -> page(ShortcutAction.SelectView(null))
            "view_fit_bed" -> page(ShortcutAction.FitBedToView)
            "view_toggle_perspective" -> page(ShortcutAction.TogglePerspective)
            "obj_delete" -> object3D(ShortcutAction.DeleteSelected)
            "obj_delete_all" -> object3D(ShortcutAction.DeleteAll)
            "obj_mirror_x" -> object3D(ShortcutAction.MirrorSelection(Axis.X))
            "obj_mirror_y" -> object3D(ShortcutAction.MirrorSelection(Axis.Y))
            "obj_mirror_z" -> object3D(ShortcutAction.MirrorSelection(Axis.Z))
            "obj_split_objects" -> object3D(ShortcutAction.SplitSelection(toObjects = true))
            "obj_split_parts" -> object3D(ShortcutAction.SplitSelection(toObjects = false))
            "obj_center" -> object3D(ShortcutAction.CenterSelection)
            "obj_drop" -> object3D(ShortcutAction.DropSelection)
            "obj_instances_up" -> object3D(ShortcutAction.IncreaseInstances)
            "obj_instances_down" -> object3D(ShortcutAction.DecreaseInstances)
            "obj_arrange" -> object3D(ShortcutAction.Arrange)
            "obj_orient" -> object3D(ShortcutAction.Orient)
            "add_primitive_text" -> object3D(ShortcutAction.AddText)
            "add_primitive_svg" -> object3D(ShortcutAction.AddSvg)
            "plate_add" -> plateCommand(ShortcutAction.AddPlate)
            "plate_duplicate" -> plateCommand(ShortcutAction.DuplicatePlate)
            "plate_delete" -> plateCommand(ShortcutAction.DeletePlate)
            "plate_rename" -> plateCommand(ShortcutAction.RenamePlate)
            "plate_toggle_lock" -> plateCommand(ShortcutAction.TogglePlateLock)
            // std::stoi() of the plate's index, the first plate without one.
            "plate_goto" -> plateCommand(ShortcutAction.SelectPlate(param.toIntOrNull() ?: 0))
            "preset_bundle" -> sidebar(ShortcutAction.OpenPresetBundles)
            "import_file" -> page(ShortcutAction.ImportModels)
            "import_zip_archive" -> object3D(ShortcutAction.ImportZipArchive)
            "import_configs" -> sidebar(ShortcutAction.ImportConfigs)
            "export_stl_multi" -> sidebar(ShortcutAction.ExportMeshes(MeshFormat.STL, multi = true))
            "export_drc_single" -> sidebar(ShortcutAction.ExportMeshes(MeshFormat.DRC, multi = false))
            "export_drc_multi" -> sidebar(ShortcutAction.ExportMeshes(MeshFormat.DRC, multi = true))
            "export_toolpaths_obj" -> sidebar(ShortcutAction.ExportToolpaths)
            "export_config" -> sidebar(ShortcutAction.ExportPresetBundle)
            "help_keyboard_shortcuts" -> page(ShortcutAction.ShowShortcuts)
            "help_setup_wizard" -> onOpenSetupWizard()
            "help_troubleshoot" -> onOpenTroubleshoot()
            "help_network_test" -> onOpenNetworkTest()
            "help_tip_of_the_day" -> sidebar(ShortcutAction.ShowTipOfTheDay)
            "help_about" -> onOpenAbout()
            "open_wiki" -> uriHandler.openUri(SpeedDialCatalog.WIKI_URL)
            "open_youtube" -> uriHandler.openUri(SpeedDialCatalog.YOUTUBE_URL)
            else -> when {
                key.startsWith(PRIMITIVE_PREFIX) ->
                    SpeedDialCatalog.commands.firstOrNull { it.key == key }?.let { object3D(ShortcutAction.AddPrimitive(it.title)) }
                key.startsWith(HANDY_PREFIX) ->
                    HandyModel.entries.firstOrNull { HANDY_PREFIX + SpeedDialCatalog.handyKey(it) == key }?.let { object3D(ShortcutAction.AddHandyModel(it)) }
                else -> show(ShortcutReport(OrcaText("Unknown command.")))
            }
        }
    }

    /** ActionRegistry::run(): the action's own run, then its stats. */
    fun run(action: SpeedDialAction, param: String) {
        val entry = viewModel.entry(action.id) ?: return
        // A setting the current mode hides asks for the switch first, while the dial is still up.
        if (entry is SpeedDialEntry.Setting && SpeedDialModel.needsModeSwitch(entry.option.mode, viewModel.userMode())) {
            viewModel.close()
            modePrompt = action to entry.option
            return
        }
        viewModel.close()
        scope.launch {
            when (entry) {
                is SpeedDialEntry.Command -> command(entry.command.key, param)
                is SpeedDialEntry.Setting -> onOpenSetting(entry.option)
                is SpeedDialEntry.Plate -> plateCommand(ShortcutAction.SelectPlate(entry.index))
                is SpeedDialEntry.RecentProject -> viewModel.openRecent(entry.path)?.let { show(ShortcutReport(it, error = true)) }
            }
            viewModel.recordRun(action.id)
        }
    }

    data?.let { open ->
        val actions = remember(open.entries, catalog) { open.entries.map(catalog::speedDialAction) }
        val recentLimit = viewModel.recentLimit()
        val snapshot = remember(actions, open.stats, open.favourites, recentLimit) {
            SpeedDialModel.snapshot(actions, open.stats, open.favourites, recentLimit, open.now)
        }
        // snapshot() writes back the pins left without a live action, once every action is there.
        LaunchedEffect(snapshot.favouritesPruned, open.complete) {
            if (open.complete && snapshot.favouritesPruned) viewModel.pruneFavourites(snapshot.favourites)
        }
        SpeedDialSheet(
            snapshot = snapshot,
            userMode = viewModel.userMode(),
            tooltipExpanded = open.tooltipExpanded,
            tabs = tabs,
            actions = SpeedDialSheetActions(
                run = ::run,
                setFavourite = viewModel::setFavourite,
                reorderFavourites = viewModel::reorderFavourites,
                setTooltipExpanded = viewModel::setTooltipExpanded,
                openWiki = { action ->
                    viewModel.close()
                    if (action.wiki.isNotEmpty()) uriHandler.openUri(action.wiki)
                },
            ),
            onDismiss = viewModel::close,
        )
    }

    // run_action()'s prompt before a setting above the current mode: switch, then jump to it.
    modePrompt?.let { (action, option) ->
        val current = viewModel.userMode()
        fun label(mode: SettingsMode) = catalog.translate(
            when (mode) {
                SettingsMode.SIMPLE -> "Simple"
                SettingsMode.ADVANCED -> "Advanced"
                SettingsMode.EXPERT -> "Expert"
                SettingsMode.DEVELOP -> "Developer"
            },
            SETTINGS_MODE_CONTEXT,
        )
        val developer = option.mode == SettingsMode.DEVELOP
        SettingsQuestionDialog(
            SettingsDialog(
                id = "speed_dial_mode_switch",
                icon = DialogIcon.QUESTION,
                title = listOf(OrcaText(if (developer) "Developer setting" else "Switch settings mode")),
                text = listOf(
                    if (developer) {
                        OrcaText("\"%s\" is a Developer setting. Enable Developer mode to edit it?", listOf(action.title))
                    } else {
                        OrcaText("\"%s\" is a %s setting. Switch from %s mode to %s mode to edit it?", listOf(action.title, label(option.mode), label(current), label(option.mode)))
                    },
                ),
                question = true,
                yes = OrcaText("OK"),
                no = OrcaText("Cancel"),
            ),
            onAnswer = { yes ->
                modePrompt = null
                if (yes) {
                    if (developer) viewModel.enableDeveloperMode() else viewModel.setMode(option.mode)
                    onOpenSetting(option)
                    viewModel.recordRun(action.id)
                }
            },
        )
    }

    // push_notification(CustomNotification): an error stays until it is closed, the rest fade after ten seconds.
    notice?.let { report ->
        LaunchedEffect(report) {
            if (!report.error) {
                delay(NOTICE_MILLIS)
                if (notice == report) notice = null
            }
        }
        Popup(alignment = Alignment.BottomEnd) {
            Box(
                Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.End))
                    .padding(12.dp)
                    // Prepare's notifications stand over its slice button, as this one does there.
                    .padding(bottom = if (currentTab == TAB_PREPARE) SLICE_BUTTON_CLEARANCE else 0.dp),
            ) {
                OrcaNotification(
                    level = if (report.error) OrcaNotificationLevel.Error else OrcaNotificationLevel.Regular,
                    onClose = { notice = null },
                ) {
                    OrcaNotificationText(orcaText(report.text))
                }
            }
        }
    }
}

/** [KeyboardShortcuts.performReporting] each frame until a page takes [action], for at most [millis]. */
private suspend fun KeyboardShortcuts.performWithin(action: ShortcutAction, millis: Long): ShortcutOutcome? {
    val end = SystemClock.uptimeMillis() + millis
    while (SystemClock.uptimeMillis() < end) {
        withFrameNanos {}
        performReporting(action)?.let { return it }
    }
    return null
}

/** The notebook's page ids (TAB_ID_*), by which "Go to tab..." names them. */
internal const val TAB_HOME = "home"
internal const val TAB_PREPARE = "prepare"
internal const val TAB_PREVIEW = "preview"
internal const val TAB_MONITOR = "monitor"
internal const val TAB_PROJECT = "project"

private const val PRIMITIVE_PREFIX = "add_primitive_"
private const val HANDY_PREFIX = "add_handy_"

/** How long a command waits for the page a tab switch or the sidebar shows, as the preview loads its toolpaths. */
private const val PAGE_WAIT_MILLIS = 5_000L

/** How long a command of the sidebar waits for the tab before it opens the sidebar, which a docked panel may hide. */
private const val TAB_WAIT_MILLIS = 1_000L

/** NotificationManager::get_standard_duration(): a regular notification fades after ten seconds. */
private const val NOTICE_MILLIS = 10_000L

/** The slice button's touch height and the gap Prepare keeps over it for its notifications. */
private val SLICE_BUTTON_CLEARANCE = 56.dp

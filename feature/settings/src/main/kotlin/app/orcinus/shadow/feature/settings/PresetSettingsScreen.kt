package app.orcinus.shadow.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.orcinus.shadow.core.designsystem.component.OrcaIconButton
import app.orcinus.shadow.core.model.AppConfigKeys
import app.orcinus.shadow.core.model.ExtruderSyncOutcome
import app.orcinus.shadow.core.model.FilamentTemperatureWarning
import app.orcinus.shadow.core.model.PresetSave
import app.orcinus.shadow.core.model.SearchCatalogOutcome
import app.orcinus.shadow.core.model.SearchOption
import app.orcinus.shadow.core.model.SettingsMode
import app.orcinus.shadow.core.ui.settings.BedShapeFileActions
import app.orcinus.shadow.core.ui.settings.SettingsSearchSheet
import app.orcinus.shadow.core.designsystem.R as DesignR
import app.orcinus.shadow.core.ui.R as UiR
import app.orcinus.shadow.core.designsystem.component.OrcaComboField
import app.orcinus.shadow.core.designsystem.component.OrcaPageTopBar
import app.orcinus.shadow.core.designsystem.component.OrcaSidebarSection
import app.orcinus.shadow.core.designsystem.component.orcaPickerAnchor
import app.orcinus.shadow.core.designsystem.component.rememberOrcaPickerAnchor
import app.orcinus.shadow.core.designsystem.layout.OrcaCentredContent
import app.orcinus.shadow.core.designsystem.layout.OrcaListDetailPanes
import app.orcinus.shadow.core.designsystem.layout.OrcaPageWidth
import app.orcinus.shadow.core.designsystem.layout.OrcaWindowLayout
import app.orcinus.shadow.core.designsystem.layout.currentOrcaWindowLayout
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.ui.settings.SettingsPageList
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.PlateState
import app.orcinus.shadow.core.model.PendingPresetChange
import app.orcinus.shadow.core.model.PresetChangeAction
import app.orcinus.shadow.core.model.PresetChoice
import app.orcinus.shadow.core.model.BedShape
import app.orcinus.shadow.core.model.BedShapeOutcome
import app.orcinus.shadow.core.model.GcodePlaceholderInfo
import app.orcinus.shadow.core.model.GcodePlaceholdersOutcome
import app.orcinus.shadow.core.model.ModelPath
import app.orcinus.shadow.core.model.PresetKind
import app.orcinus.shadow.core.model.PresetListItem
import app.orcinus.shadow.core.model.PresetNameOutcome
import app.orcinus.shadow.core.model.PresetNamesOutcome
import app.orcinus.shadow.core.model.Presets
import app.orcinus.shadow.core.model.ProfileId
import app.orcinus.shadow.core.model.SettingsRequest
import app.orcinus.shadow.core.model.SettingsTabState
import app.orcinus.shadow.core.ui.orca.orcaString
import app.orcinus.shadow.core.ui.preset.PresetListSheet
import app.orcinus.shadow.core.ui.settings.PresetChangeActions
import app.orcinus.shadow.core.ui.settings.PresetChangeDialog
import app.orcinus.shadow.core.ui.settings.SettingsActions
import app.orcinus.shadow.core.ui.settings.SettingsModeSwitch
import app.orcinus.shadow.core.ui.settings.SettingsPresetButtons
import app.orcinus.shadow.core.ui.settings.SettingsTabDialogs
import app.orcinus.shadow.core.ui.settings.TemperatureSafetyDialog
import app.orcinus.shadow.core.ui.settings.rememberSettingsTab
import app.orcinus.shadow.core.ui.settings.settingsTabItems
import app.orcinus.shadow.core.ui.settings.tabTitle
import app.orcinus.shadow.domain.plate.BedShapeFilesUseCase
import app.orcinus.shadow.domain.plate.ObservePlateUseCase
import app.orcinus.shadow.domain.plate.PresetSettingsTabs
import app.orcinus.shadow.domain.plate.SetBedShapeUseCase
import app.orcinus.shadow.domain.plate.SelectPresetUseCase
import app.orcinus.shadow.domain.preferences.AppPreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the settings page of one preset kind shows. */
data class PresetSettingsUiState(
    val kind: PresetKind,
    /** Null until the engine reported the presets. */
    val presets: Presets? = null,
    /** The preset can be chosen and edited: the plate is not busy. */
    val enabled: Boolean = false,
    val tab: SettingsTabState = SettingsTabState(PresetKind.PRINT),
    /** A preset choice that waits for what happens to the unsaved changes. */
    val presetChange: PendingPresetChange? = null,
)

class PresetSettingsViewModel(
    private val kind: PresetKind,
    observePlate: ObservePlateUseCase,
    private val selectPreset: SelectPresetUseCase,
    private val settingsTabs: PresetSettingsTabs,
    private val setBedShape: SetBedShapeUseCase,
    private val bedShapeFiles: BedShapeFilesUseCase? = null,
    /** The app configuration, whose imex_pre_slice_warnings the printer tab's check box shows and sets. */
    private val preferences: AppPreferences? = null,
) : ViewModel() {
    private val plate: StateFlow<PlateState> = observePlate()

    val state: StateFlow<PresetSettingsUiState> = plate
        .map { it.toUiState(kind) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), plate.value.toUiState(kind))

    init {
        // The page is the first to open this tab; the engine describes it once,
        // and the plate keeps it for the next time the page opens.
        if (state.value.tab.settings == null) {
            settingsTabs.request(kind, SettingsRequest.Describe)
        }
    }

    fun choose(choice: PresetChoice) = selectPreset(choice)

    private var editedPreset: String? = null

    /**
     * Plater::priv::on_modify_filament(): the tab selects [preset] of
     * EditFilamentPresetDialog, and once more when the printer does not suit
     * it, as a filament of unsaved changes left behind makes the selection go
     * to another one (Tab::select_preset()).
     */
    fun editPreset(preset: String) {
        if (editedPreset == preset) return
        editedPreset = preset
        val choice = PresetChoice.Filament(ProfileId(preset))
        selectPreset(choice)
        viewModelScope.launch {
            val settled = plate.first { !it.changingPresets && it.presetChange == null }
            // The tab lists an incompatible preset only while it is selected.
            val filaments = settled.presets?.tabFilaments ?: return@launch
            if (filaments.none { it.name == preset }) selectPreset(choice)
        }
    }

    suspend fun filamentTemperatureWarning(): FilamentTemperatureWarning? = settingsTabs.filamentTemperatureWarning()

    fun suppressFilamentTemperatureWarning(preset: String) {
        viewModelScope.launch { settingsTabs.suppressFilamentTemperatureWarning(preset) }
    }

    // ParamsDialog closing: Sidebar::finish_param_edit().
    override fun onCleared() {
        if (kind == PresetKind.FILAMENT) selectPreset.finishFilamentEdit()
    }

    fun resolvePresetChange(action: PresetChangeAction, unticked: List<String>) = selectPreset.resolve(action, unticked)

    fun savePresetChange(save: PresetSave, unticked: List<String>) = selectPreset.save(save, unticked)

    fun cancelPresetChange() = selectPreset.cancelPresetChange()

    fun requestSettings(kind: PresetKind, request: SettingsRequest) = settingsTabs.request(kind, request)

    fun answerSettingsQuestion(kind: PresetKind, yes: Boolean) = settingsTabs.answer(kind, yes)

    fun dismissSettingsNotice(kind: PresetKind) = settingsTabs.dismissNotice(kind)

    suspend fun settingTooltip(kind: PresetKind, id: String): List<OrcaText> = settingsTabs.tooltip(kind, id)

    suspend fun checkPresetName(kind: PresetKind, name: String): PresetNameOutcome = settingsTabs.checkPresetName(kind, name)

    suspend fun compatiblePresetChoices(kind: PresetKind, key: String): PresetNamesOutcome = settingsTabs.compatiblePresetChoices(kind, key)

    /** Search::OptionsSearcher: every setting the preset tabs show. */
    suspend fun searchCatalog(): SearchCatalogOutcome = settingsTabs.searchCatalog()

    /** EditGCodeDialog: the G-code of a setting with the placeholders, and what a placeholder is. */
    suspend fun gcodePlaceholders(kind: PresetKind, key: String): GcodePlaceholdersOutcome = settingsTabs.gcodePlaceholders(kind, key)

    suspend fun gcodePlaceholder(key: String, presets: Boolean): GcodePlaceholderInfo = settingsTabs.gcodePlaceholder(key, presets)

    /** BedShapeDialog: the printable area of the edited printer, and the shape it is set to. */
    suspend fun bedShape(): BedShapeOutcome = settingsTabs.bedShape()

    /** Tab::m_extruder_sync's button: what its dialog offers. */
    suspend fun extruderSync(kind: PresetKind): ExtruderSyncOutcome = settingsTabs.extruderSync(kind)

    suspend fun setBedShape(shape: BedShape) = setBedShape.invoke(shape)

    /** TabPrinter's "Pre-slice warnings": on unless the app configuration says "false". */
    fun imexPreSliceWarnings(): Boolean = preferences?.values?.value?.get(AppConfigKeys.IMEX_PRE_SLICE_WARNINGS) != "false"

    fun setImexPreSliceWarnings(enabled: Boolean) {
        val preferences = preferences ?: return
        viewModelScope.launch { preferences.set(AppConfigKeys.IMEX_PRE_SLICE_WARNINGS, if (enabled) "true" else "false") }
    }

    /** BedShapeDialog's files and drawing. */
    val bedFiles: BedShapeFileActions = bedShapeFiles?.let { use ->
        BedShapeFileActions(
            loadShape = use::loadShape,
            keep = use::keep,
            preview = use::preview,
            exists = use::exists,
        )
    } ?: BedShapeFileActions.NONE

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

private fun PlateState.toUiState(kind: PresetKind) = PresetSettingsUiState(
    kind = kind,
    presets = presets,
    enabled = profiles != null && !busy,
    tab = settingsTabs[kind] ?: SettingsTabState(kind),
    presetChange = presetChange,
)

/**
 * The settings of one preset kind, as OrcaSlicer shows them in the dialog its
 * sidebar opens (ParamsDialog with the filament or the printer tab): the preset
 * of the plate, the buttons that save, delete or undo it, and the pages of the
 * tab.
 */
@Composable
fun PresetSettingsRoute(
    viewModel: PresetSettingsViewModel,
    onBack: () -> Unit,
    onOpenTab: (SearchOption) -> Unit = {},
    openOption: String? = null,
    openPage: String? = null,
    /** EditFilamentPresetDialog's preset, which the tab edits alone (Tab::set_just_edit()). */
    editedPreset: String? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(editedPreset) {
        editedPreset?.let(viewModel::editPreset)
    }
    PresetSettingsScreen(
        state = state,
        onChoose = viewModel::choose,
        onBack = onBack,
        onOpenTab = onOpenTab,
        openOption = openOption,
        openPage = openPage,
        justEdit = editedPreset != null,
        searchCatalog = viewModel::searchCatalog,
        actions = SettingsActions(
            request = viewModel::requestSettings,
            answer = viewModel::answerSettingsQuestion,
            dismissNotice = viewModel::dismissSettingsNotice,
            tooltip = viewModel::settingTooltip,
            checkPresetName = viewModel::checkPresetName,
            compatibleChoices = viewModel::compatiblePresetChoices,
            bedShape = viewModel::bedShape,
            setBedShape = viewModel::setBedShape,
            bedShapeFiles = viewModel.bedFiles,
            gcodePlaceholders = viewModel::gcodePlaceholders,
            gcodePlaceholder = viewModel::gcodePlaceholder,
            extruderSync = viewModel::extruderSync,
            filamentTemperatureWarning = viewModel::filamentTemperatureWarning,
            suppressFilamentTemperatureWarning = viewModel::suppressFilamentTemperatureWarning,
            imexPreSliceWarnings = viewModel::imexPreSliceWarnings,
            setImexPreSliceWarnings = viewModel::setImexPreSliceWarnings,
        ),
        presetChange = PresetChangeActions(
            resolve = viewModel::resolvePresetChange,
            save = viewModel::savePresetChange,
            cancel = viewModel::cancelPresetChange,
        ),
    )
}

@Composable
internal fun PresetSettingsScreen(
    state: PresetSettingsUiState,
    onChoose: (PresetChoice) -> Unit,
    onBack: () -> Unit,
    actions: SettingsActions,
    presetChange: PresetChangeActions,
    /** A setting the search found on another tab opens that tab. */
    onOpenTab: (SearchOption) -> Unit = {},
    /** The setting the search found before the page opened, and its page. */
    openOption: String? = null,
    openPage: String? = null,
    /** Tab::set_just_edit(): the preset list and Delete are off, and Save keeps the preset's name. */
    justEdit: Boolean = false,
    searchCatalog: suspend () -> SearchCatalogOutcome = { SearchCatalogOutcome.Failure("") },
) {
    var choosingPreset by rememberSaveable { mutableStateOf(false) }
    // TabPresetComboBox, which its list drops down from on a large window.
    val presetAnchor = rememberOrcaPickerAnchor()
    // The search button, which Search::SearchDialog pops up under.
    val searchAnchor = rememberOrcaPickerAnchor()
    var searching by rememberSaveable { mutableStateOf(false) }
    // ParamsDialog closing: the Temperature Safety Check of a filament's
    // changes, whose "Back" keeps the page open.
    var leavingWarning by remember { mutableStateOf<FilamentTemperatureWarning?>(null) }
    val scope = rememberCoroutineScope()
    val leave: () -> Unit = {
        if (state.kind == PresetKind.FILAMENT) {
            scope.launch {
                val warning = actions.filamentTemperatureWarning()
                if (warning == null) onBack() else leavingWarning = warning
            }
        } else {
            onBack()
        }
    }
    BackHandler(enabled = state.kind == PresetKind.FILAMENT, onBack = leave)
    leavingWarning?.let { warning ->
        TemperatureSafetyDialog(warning) { proceed, dontWarn ->
            leavingWarning = null
            if (dontWarn) actions.suppressFilamentTemperatureWarning(warning.preset)
            if (proceed) onBack()
        }
    }
    val presets = state.presets
    // TabPresetComboBox: the tab names the preset it edits, which for a
    // filament is the one of the slot it was opened on, not always the first.
    val tabItems = presets?.items(state.kind)
    val enabled = state.enabled && presets != null
    val tab = rememberSettingsTab(state.tab, actions, enabled)
    val rows = rememberLazyListState()
    // A large window lists the pages beside the page, as the desktop tab does;
    // a smaller one keeps them as tabs over it.
    val panes = currentOrcaWindowLayout() == OrcaWindowLayout.Expanded
    // The setting the search found on another tab, which opened this page.
    LaunchedEffect(openOption) {
        if (openOption == null) return@LaunchedEffect
        tab.highlighted = openOption
        actions.request(state.kind, SettingsRequest.SelectPage(openPage.orEmpty()))
    }
    // Tab::activate_option(): the tab scrolls to the setting the search found
    // once its page is shown, and marks it there.
    LaunchedEffect(tab.highlighted, tab.page?.title, panes) {
        val id = tab.highlighted ?: return@LaunchedEffect
        val index = tab.indexOf(id, leading = 1, pageTabs = !panes) ?: return@LaunchedEffect
        rows.animateScrollToItem(index)
    }
    // The preset of the tab, its buttons and mode switch, then the page.
    val page: @Composable (Modifier) -> Unit = { modifier ->
        // ParamsDialog keeps the label and the field of a line close together:
        // the rows stay at most as wide as a settings page needs.
        OrcaCentredContent(OrcaPageWidth.Settings, modifier) { padding ->
            LazyColumn(state = rows, contentPadding = padding) {
                item(key = "preset") {
                    OrcaSidebarSection {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OrcaComboField(
                                text = tabItems?.selectedLabel().orEmpty(),
                                enabled = enabled && !justEdit,
                                onClick = { choosingPreset = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .orcaPickerAnchor(presetAnchor),
                            )
                            state.tab.settings?.let { SettingsPresetButtons(state.kind, it, enabled, actions, justEdit) }
                        }
                        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = orcaString("Settings"),
                                color = OrcaTheme.colors.textLabel,
                                style = OrcaTheme.typography.body14,
                                modifier = Modifier.weight(1f),
                            )
                            state.tab.settings?.let { SettingsModeSwitch(state.kind, it, enabled, actions) }
                        }
                    }
                }

                settingsTabItems(tab, pageTabs = !panes)
            }
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(OrcaTheme.colors.window),
    ) {
        OrcaPageTopBar(
            title = orcaString(state.kind.tabTitle),
            backDescription = stringResource(R.string.settings_back),
            onBack = leave,
        ) {
            // The search of the desktop app's sidebar, which finds a setting on
            // any of the tabs (Search::SearchDialog).
            OrcaIconButton(
                icon = DesignR.drawable.orca_search,
                contentDescription = stringResource(UiR.string.settings_search),
                onClick = { searching = true },
                enabled = enabled,
                tint = OrcaTheme.colors.onTabBar,
                modifier = Modifier.orcaPickerAnchor(searchAnchor),
            )
        }
        val insets = Modifier
            .weight(1f)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        if (panes) {
            OrcaListDetailPanes(list = { SettingsPageList(tab) }, modifier = insets) {
                page(Modifier.weight(1f))
            }
        } else {
            page(insets)
        }
        SettingsTabDialogs(tab)
    }

    if (searching) {
        SettingsSearchSheet(
            mode = state.tab.settings?.mode ?: SettingsMode.SIMPLE,
            loadCatalog = searchCatalog,
            kind = state.kind,
            onChoose = { option ->
                searching = false
                // Tab::activate_option(): the setting's own tab and page open.
                if (option.kind == state.kind) {
                    tab.highlighted = option.id
                    actions.request(state.kind, SettingsRequest.SelectPage(option.page.firstOrNull()?.msgid.orEmpty()))
                } else {
                    onOpenTab(option)
                }
            },
            onDismiss = { searching = false },
            anchor = searchAnchor,
        )
    }

    if (choosingPreset && presets != null) {
        PresetListSheet(
            title = orcaString(state.kind.tabTitle),
            anchor = presetAnchor,
            items = tabItems.orEmpty(),
            onDismiss = { choosingPreset = false },
            onChoose = { item ->
                choosingPreset = false
                onChoose(state.kind.choiceOf(item))
            },
        )
    }

    PresetChangeDialog(state.presetChange, presets, presetChange, actions)
}

/** TabPresetComboBox::update() of the tab: the presets by their own names, every nozzle of a printer model too. */
private fun Presets.items(kind: PresetKind): List<PresetListItem> = when (kind) {
    PresetKind.FILAMENT -> tabFilaments
    PresetKind.PRINTER -> tabPrinters
    // The settings of an object and of the plate override the process preset.
    else -> processes
}

private fun PresetKind.choiceOf(item: PresetListItem): PresetChoice = when (this) {
    PresetKind.FILAMENT -> PresetChoice.Filament(ProfileId(item.name))
    PresetKind.PRINTER -> PresetChoice.Printer(ProfileId(item.name))
    else -> PresetChoice.Process(ProfileId(item.name))
}

/** The label the combo box shows for its selected entry. */
private fun List<PresetListItem>.selectedLabel(): String = firstOrNull(PresetListItem::selected)?.label.orEmpty()

package app.orcinus.shadow.feature.preview

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.orcinus.shadow.core.designsystem.R as DesignR
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaCanvas
import app.orcinus.shadow.core.designsystem.component.OrcaIconButton
import app.orcinus.shadow.core.designsystem.component.OrcaInfoItem
import app.orcinus.shadow.core.designsystem.component.OrcaInfoPanel
import app.orcinus.shadow.core.designsystem.component.OrcaSplitButton
import app.orcinus.shadow.core.designsystem.component.OrcaMenuCheckItem
import app.orcinus.shadow.core.designsystem.component.OrcaNotificationLevel
import app.orcinus.shadow.core.designsystem.layout.OrcaSidebarToggleSpace
import app.orcinus.shadow.core.designsystem.layout.OrcaWindowLayout
import app.orcinus.shadow.core.designsystem.layout.currentOrcaWindowLayout
import app.orcinus.shadow.core.designsystem.layout.currentOrcaWindowTall
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.designsystem.theme.OrcinusTheme
import app.orcinus.shadow.core.model.AppConfigKeys
import app.orcinus.shadow.core.model.BoundingSphere
import app.orcinus.shadow.core.model.BuildVolumeFit
import app.orcinus.shadow.core.model.CanvasPreferences
import app.orcinus.shadow.core.model.ClippingPlane
import app.orcinus.shadow.core.model.DialogIcon
import app.orcinus.shadow.core.model.ExternalDocumentReference
import app.orcinus.shadow.core.model.GcodeCenterOfMass
import app.orcinus.shadow.core.model.HostStorageOutcome
import app.orcinus.shadow.core.model.ImexMarkers
import app.orcinus.shadow.core.model.imexMarkerColors
import app.orcinus.shadow.core.model.ModelDimensions
import app.orcinus.shadow.core.model.ModelInspection
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.OutputPath
import app.orcinus.shadow.core.model.FlashforgeSlotsOutcome
import app.orcinus.shadow.core.model.PhysicalPrinter
import app.orcinus.shadow.core.model.PreviewOnlyKind
import app.orcinus.shadow.core.model.Printer3dOsListsOutcome
import app.orcinus.shadow.core.model.ProfileUpdate
import app.orcinus.shadow.core.model.SearchOption
import app.orcinus.shadow.core.model.SectionView
import app.orcinus.shadow.core.model.SentFilament
import app.orcinus.shadow.core.model.PlateInstance
import app.orcinus.shadow.core.model.PlateObject
import app.orcinus.shadow.core.model.SettingsDialog
import app.orcinus.shadow.core.model.ShortcutPage
import app.orcinus.shadow.core.model.mesh
import app.orcinus.shadow.core.model.PlateSliceResult
import app.orcinus.shadow.core.model.PrintHostJob
import app.orcinus.shadow.core.model.PrintOptions
import app.orcinus.shadow.core.model.PrinterConnectionOutcome
import app.orcinus.shadow.core.model.PrinterSlotsOutcome
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.SliceJobId
import app.orcinus.shadow.core.model.SliceMode
import app.orcinus.shadow.core.model.SliceStatistics
import app.orcinus.shadow.core.model.Transform3
import app.orcinus.shadow.core.model.Vector3
import app.orcinus.shadow.core.model.parseFilamentColor
import app.orcinus.shadow.core.ui.ExportResultDialog
import app.orcinus.shadow.core.ui.LocalToolpathsExport
import app.orcinus.shadow.core.ui.R as UiR
import app.orcinus.shadow.core.ui.displayName
import app.orcinus.shadow.core.ui.filamentLength
import app.orcinus.shadow.core.ui.network.rememberLocalNetworkAccess
import app.orcinus.shadow.core.ui.orca.orcaString
import app.orcinus.shadow.core.ui.orca.orcaText
import app.orcinus.shadow.core.ui.plate.CanvasViewButtons
import app.orcinus.shadow.core.ui.plate.CenterOfMassDetailsPanel
import app.orcinus.shadow.core.ui.plate.DailyTipsPanel
import app.orcinus.shadow.core.ui.plate.ExportFinishedNotification
import app.orcinus.shadow.core.ui.plate.NameErrorDialog
import app.orcinus.shadow.core.ui.plate.ObjectClashedNotification
import app.orcinus.shadow.core.ui.plate.PlateNoticeNotification
import app.orcinus.shadow.core.ui.plate.PlateProblemNotification
import app.orcinus.shadow.core.ui.plate.PlateStrip
import app.orcinus.shadow.core.ui.plate.PostProcessSkippedNotification
import app.orcinus.shadow.core.ui.plate.ProfileUpdateAvailableNotification
import app.orcinus.shadow.core.ui.plate.ProfileUpdateFinishedNotification
import app.orcinus.shadow.core.ui.plate.SectionViewActions
import app.orcinus.shadow.core.ui.plate.SimplifySuggestionNotification
import app.orcinus.shadow.core.ui.plate.SliceButton
import app.orcinus.shadow.core.ui.plate.SliceCancelledNotification
import app.orcinus.shadow.core.ui.plate.SliceCompletedNotification
import app.orcinus.shadow.core.ui.plate.SliceNoticeNotification
import app.orcinus.shadow.core.ui.plate.SlicingNotification
import app.orcinus.shadow.core.ui.plate.ValidationNotification
import app.orcinus.shadow.core.ui.plate.navigatorFaceLabels
import app.orcinus.shadow.core.ui.printTime
import app.orcinus.shadow.core.ui.settings.PrintHostJobsReport
import app.orcinus.shadow.core.ui.settings.PrintHostQueueButton
import app.orcinus.shadow.core.ui.settings.PrintHostQueueSheet
import app.orcinus.shadow.core.ui.settings.SendToPrinterSheet
import app.orcinus.shadow.core.ui.settings.SettingsNoticeDialog
import app.orcinus.shadow.core.ui.settings.openInBrowser
import app.orcinus.shadow.core.ui.shareDocument
import app.orcinus.shadow.core.ui.shortcuts.rememberShortcutCanvas
import app.orcinus.shadow.core.ui.shortcuts.shortcutCanvas
import app.orcinus.shadow.domain.plate.PlateSliceState
import app.orcinus.shadow.render.gcode.GcodeLines
import app.orcinus.shadow.render.gcode.ToolpathsDisplay
import app.orcinus.shadow.render.gcode.ToolpathsLayer
import app.orcinus.shadow.render.gcode.ToolpathsMemory
import app.orcinus.shadow.render.gcode.ToolpathsMoveType
import app.orcinus.shadow.render.gcode.ToolpathsTimeMode
import app.orcinus.shadow.render.gcode.ToolpathsViewType
import app.orcinus.shadow.render.gcode.configName
import app.orcinus.shadow.render.scene.LayerBounds
import app.orcinus.shadow.render.scene.PlateExclusion
import app.orcinus.shadow.render.scene.PlateGraphics
import app.orcinus.shadow.render.scene.PlateNavigator
import app.orcinus.shadow.render.scene.PlateShells
import app.orcinus.shadow.render.scene.PlateView
import app.orcinus.shadow.render.scene.PlateViewOptions
import app.orcinus.shadow.render.scene.rememberPlateViewCamera
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PreviewRoute(
    viewModel: PreviewViewModel,
    onSliceRequested: () -> Unit,
    onOpenDevice: () -> Unit = {},
    onOpenPrepare: () -> Unit = {},
    /** The page of a setting a validation error's "Jump to" opens. */
    onOpenSetting: (SearchOption) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val canvas by viewModel.canvas.collectAsStateWithLifecycle()
    val xray by viewModel.xray.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.settingToOpen.collect(onOpenSetting) }
    PreviewScreen(
        state = state,
        layout = currentOrcaWindowLayout(),
        tall = currentOrcaWindowTall(),
        canvas = canvas,
        xray = xray,
        onSetCanvas = viewModel::setCanvasOption,
        onSelectPlate = viewModel::selectPlate,
        onJumpTo = { mesh, instance ->
            viewModel.jumpTo(mesh, instance)
            onOpenPrepare()
        },
        notifications = PreviewNotificationActions(
            jumpToObjects = { meshes ->
                viewModel.jumpToObjects(meshes)
                onOpenPrepare()
            },
            jumpToValidation = { error -> viewModel.jumpToValidation(error, onEditor = onOpenPrepare) },
            closeProblem = viewModel::dismissProblem,
        ),
        slicedExport = SlicedExport(name = viewModel::slicedName, nameError = viewModel::slicedNameError, export = viewModel::exportSliced),
        onSimplifySuggested = { mesh ->
            viewModel.simplifySuggested(mesh)
            onOpenPrepare()
        },
        onCloseSimplifySuggestion = viewModel::dismissSimplifySuggestion,
        onProfileUpdates = viewModel::closeProfileUpdates,
        onCloseProfileUpdateInstalled = viewModel::dismissProfileUpdateInstalled,
        onSlice = {
            onSliceRequested()
            viewModel.slice()
        },
        onSliceModeChange = viewModel::chooseSliceMode,
        onShowAllPlates = viewModel::showAllPlates,
        printers = PrinterActions(
            load = viewModel::printerHost,
            send = viewModel::send,
            jobs = viewModel.uploadJobs,
            cancelUpload = viewModel::cancelUpload,
            acknowledgeUpload = viewModel::acknowledgeUpload,
            slots = viewModel::printerSlots,
            filaments = viewModel::sentFilaments,
            flashforgeSlots = viewModel::flashforgeSlots,
            plateBedType = viewModel::plateBedType,
            printer3dOsLists = viewModel::printer3dOsLists,
            recentChoices = viewModel::recentSendChoices,
            keepChoices = viewModel::keepSendChoices,
            groups = viewModel::hostGroups,
            storage = viewModel::hostStorage,
            switchToDeviceTab = viewModel::switchToDeviceTab,
            keepSwitchToDeviceTab = viewModel::keepSwitchToDeviceTab,
            openDevice = onOpenDevice,
        ),
        gcodeName = viewModel::gcodeName,
        gcodeNameError = viewModel::gcodeNameError,
        onCancelSlicing = viewModel::cancelSlicing,
        onExportGcode = viewModel::exportGcode,
        onCloseExportFinished = viewModel::dismissExportFinished,
        onShareGcode = viewModel::shareGcode,
        layerGcodeActions = LayerGcodeActions(
            addPause = viewModel::addPause,
            addTemplate = viewModel::addTemplate,
            changeFilament = viewModel::changeFilament,
            setCustom = viewModel::setCustomGcode,
            delete = viewModel::deleteLayerGcode,
        ),
        sectionActions = SectionViewActions(
            setRatio = viewModel::setSectionRatio,
            toggle = viewModel::toggleSection,
            alignToCamera = viewModel::alignSectionToCamera,
        ),
        onSectionAimed = viewModel::sectionAimed,
    )
}

/** What the send sheet needs of the app: the printer preset's host, and what to do with it. */
internal class PrinterActions(
    val load: suspend () -> PrinterConnectionOutcome,
    /** The upload joins the queue (PrintHostJobQueue), which sends it behind the screen. */
    val send: (PhysicalPrinter, Boolean, PrintOptions) -> Unit,
    /** PrintHostQueueDialog's jobs, its cancel, and how the screen notes that it showed a job's end. */
    val jobs: StateFlow<List<PrintHostJob>> = MutableStateFlow(emptyList()),
    val cancelUpload: (Int) -> Unit = {},
    val acknowledgeUpload: (Int) -> Unit = {},
    /** The slots of a printer's material boxes, and the plate's filaments they are matched to. */
    val slots: suspend (PhysicalPrinter) -> PrinterSlotsOutcome = { PrinterSlotsOutcome.Success(emptyList()) },
    val filaments: () -> List<SentFilament> = { emptyList() },
    /** The slots of a Flashforge printer's material station. */
    val flashforgeSlots: suspend (PhysicalPrinter) -> FlashforgeSlotsOutcome = { FlashforgeSlotsOutcome.Failure("") },
    /** The plate's type as a BedType value, which the Elegoo dialog checks its plate side against. */
    val plateBedType: () -> Int = { 1 },
    /** 3DPrinterOS's session check and the cloud's projects and printer types. */
    val printer3dOsLists: suspend (PhysicalPrinter) -> Printer3dOsListsOutcome = { Printer3dOsListsOutcome.Failure("") },
    /** The send dialogs' last choices, which OrcaSlicer.conf keeps in "recent". */
    val recentChoices: suspend (List<String>) -> Map<String, String> = { emptyMap() },
    val keepChoices: (Map<String, String>) -> Unit = {},
    /** The groups and the storages the dialog offers (get_groups(), get_storage()). */
    val groups: suspend (PhysicalPrinter) -> List<String> = { emptyList() },
    val storage: suspend (PhysicalPrinter) -> HostStorageOutcome = { HostStorageOutcome.Success(emptyList(), emptyList()) },
    /** open_device_tab_post_upload, which the dialog's check box shows and keeps. */
    val switchToDeviceTab: () -> Boolean = { false },
    val keepSwitchToDeviceTab: (Boolean) -> Unit = {},
    /** The Device tab, which an upload with the check box shows. */
    val openDevice: () -> Unit = {},
) {
    companion object {
        val NONE = PrinterActions(
            load = { PrinterConnectionOutcome.Failure("") },
            send = { _, _, _ -> },
        )
    }
}

/** What the links and the close buttons of the notifications NotificationManager keeps on the preview do. */
internal class PreviewNotificationActions(
    /** "Jump to" of a slicing error: the objects it names, on the 3D editor. */
    val jumpToObjects: (List<ScenePath>) -> Unit = {},
    /** "Jump to" of a validation error: its copy, and the setting it names. */
    val jumpToValidation: (PreviewValidationError) -> Unit = {},
    /** The close button of the plate's problem. */
    val closeProblem: () -> Unit = {},
) {
    companion object {
        val NONE = PreviewNotificationActions()
    }
}

/** "Export plate sliced file" (Plater::export_gcode_3mf()): the name it offers, the template's error that stops it, and the export. */
internal class SlicedExport(
    val name: () -> String,
    val nameError: () -> String?,
    val export: suspend (ExternalDocumentReference) -> Boolean,
) {
    companion object {
        val NONE = SlicedExport(name = { "plate.gcode.3mf" }, nameError = { null }, export = { false })
    }
}

/**
 * What the preview keeps from one G-code to the next, as the desktop app's one
 * GCodeViewer does while it runs.
 */
private val PreviewToolpathsMemory = ToolpathsMemory()

/** _get_section_view_plane() of the toolpaths' box, about its centre with the radius of its sphere. */
private fun SectionView.plane(box: LayerBounds): ClippingPlane? {
    val center = Vector3((box.min.x + box.max.x) / 2, (box.min.y + box.max.y) / 2, (box.min.z + box.max.z) / 2)
    val dx = box.max.x - box.min.x
    val dy = box.max.y - box.min.y
    val dz = box.max.z - box.min.z
    return plane(center, 0.5 * sqrt(dx * dx + dy * dy + dz * dz))
}

/** GCodeViewer::load_shells()' alpha, and GLCanvas3D::set_shell_transparence()'s once the G-code is loaded. */
private const val SHELL_ALPHA = 0.5f
private const val SHELL_ALPHA_GCODE = 0.2f

/**
 * OrcaSlicer's Preview page. The canvas fills the window edge to edge with the
 * plate and the sliced toolpaths. The legend is a bottom sheet whose collapsed
 * part sums the print up, or on a wide canvas a panel at its side that folds
 * up to that sum, and the layer and move controls float over the canvas.
 * Until the toolpaths are read, the slicing result sits at the bottom, as the
 * "Sliced Info" box at the bottom of OrcaSlicer's sidebar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PreviewScreen(
    state: PreviewUiState,
    layout: OrcaWindowLayout,
    onSlice: () -> Unit,
    printers: PrinterActions = PrinterActions.NONE,
    /** Export G-code: the name the file is offered under, and the save itself. */
    gcodeName: () -> String = { "plate.gcode" },
    /** The message that stops Export and Send when filename_format could not name the G-code. */
    gcodeNameError: () -> String? = { null },
    /** SlicingProgressNotification's Cancel. */
    onCancelSlicing: () -> Unit = {},
    onExportGcode: suspend (ExternalDocumentReference) -> Boolean = { false },
    /** The export's notification closes. */
    onCloseExportFinished: () -> Unit = {},
    /** "Simplify model", and the close button, of the advice to simplify an object. */
    onSimplifySuggested: (ScenePath) -> Unit = {},
    onCloseSimplifySuggestion: (ScenePath) -> Unit = {},
    /** "Detail." (true), and the close button, of "Configuration can update now."; the close button of a forced update's. */
    onProfileUpdates: (detail: Boolean) -> Unit = {},
    onCloseProfileUpdateInstalled: (ProfileUpdate) -> Unit = {},
    /** The G-code as Android's share sheet takes it; null when there is none. */
    onShareGcode: suspend () -> ExternalDocumentReference? = { null },
    layerGcodeActions: LayerGcodeActions = LayerGcodeActions.NONE,
    onSelectPlate: (Int) -> Unit = {},
    /** "Jump to" of a slicing notification: the copy of the object on the 3D editor. */
    onJumpTo: (ScenePath, Int) -> Unit = { _, _ -> },
    onSliceModeChange: (SliceMode) -> Unit = {},
    onShowAllPlates: () -> Unit = {},
    canvas: CanvasPreferences = CanvasPreferences(),
    /** Plater::is_show_xray(): the canvas menu's "X-Ray", which the preview's menu shows but does not draw with. */
    xray: Boolean = false,
    /** An item of the canvas's View menu, which OrcaSlicer.conf keeps. */
    onSetCanvas: (key: String, value: String) -> Unit = { _, _ -> },
    notifications: PreviewNotificationActions = PreviewNotificationActions.NONE,
    slicedExport: SlicedExport = SlicedExport.NONE,
    /** The window has the height for the legend beside the canvas; a phone in landscape keeps the sheet. */
    tall: Boolean = true,
    /** The canvas section view's button and window, and the direction the view aimed its plane along. */
    sectionActions: SectionViewActions = SectionViewActions.NONE,
    onSectionAimed: (Vector3) -> Unit = {},
) {
    val result = state.result
    val viewCamera = rememberPlateViewCamera()
    // GLCanvas3D's wxGLCanvas, which holds the keyboard focus as the page shows and as it is pressed.
    val shortcutCanvas = rememberShortcutCanvas(ShortcutPage.PREVIEW)
    val untitled = orcaString("Untitled")
    var sending by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    // A printer on Wi-Fi is a device of the local network, so the sheet opens
    // once Android 17 has asked the user for it.
    var localNetworkDenied by rememberSaveable { mutableStateOf(false) }
    val openSending = rememberLocalNetworkAccess { denied ->
        localNetworkDenied = denied
        sending = true
    }
    // Plater::priv::warnings_dialog(): once an export or an upload begins, the
    // warnings of the slice's steps, the first line of each.
    var warningsShown by remember { mutableStateOf(false) }
    val stepWarnings = result?.notices.orEmpty().filter { it.stepWarning }
    val beginExport = { if (stepWarnings.isNotEmpty()) warningsShown = true }
    // MainFrame::get_enable_print_status(): exporting, sending and uploading the
    // G-code need a valid slice of the current plate, exporting its sliced file
    // one that is ready for export; none while all plates are selected.
    val allPlatesSelected = state.allPlates?.selected == true
    val sliceValid = result != null && !allPlatesSelected
    val slicedFileReady = state.readyForExport && !allPlatesSelected
    // "Print" (eSendGcode) uploads to the printer's host, which it needs; a Bambu
    // Lab printer's "Print plate" (ePrintPlate) wants a slice ready for print.
    val printPlateEnabled = if (state.bambuVendor) result?.printReady == true && !allPlatesSelected else sliceValid && state.canSendGcode
    // MainFrame's m_print_select between "Print plate" and "Print all", and what the sheet sends.
    var printSelectAll by rememberSaveable { mutableStateOf(false) }
    var sendingAll by rememberSaveable { mutableStateOf(false) }
    // Plater::export_gcode() and Plater::send_gcode(): a template that could
    // not name the file shows its error, and nothing is saved or sent.
    var nameError by remember { mutableStateOf<String?>(null) }
    val send = { gcodeNameError()?.let { nameError = it } ?: openSending() }
    // GCodeViewer::m_belt_show_designed, which the one viewer keeps while the app runs.
    var beltShowDesigned by remember { mutableStateOf(PreviewToolpathsMemory.beltShowDesigned) }
    // GCodeViewer::toggle_belt_show_designed() of belt G-code (is_belt_view()), and
    // Preview::refresh_belt_view(): the toolpaths load again in the other view.
    val toggleBeltRawGcode = {
        if (PreviewToolpathsMemory.beltView) {
            beltShowDesigned = !beltShowDesigned
            PreviewToolpathsMemory.beltShowDesigned = beltShowDesigned
        }
    }
    PreviewShortcuts(
        camera = viewCamera,
        canvas = canvas,
        onSetCanvas = onSetCanvas,
        printPlate = {
            sendingAll = false
            send()
        }.takeIf { printPlateEnabled },
        toggleBeltRawGcode = toggleBeltRawGcode,
        plateCount = state.plateOrigins.size,
        onSelectPlate = onSelectPlate,
    )
    // PrintHostQueueDialog: the uploads, which go on behind the screen, and the sheet that lists them.
    val uploadJobs by printers.jobs.collectAsStateWithLifecycle()
    var queueShown by rememberSaveable { mutableStateOf(false) }
    var saved by remember { mutableStateOf<Boolean?>(null) }
    val scope = rememberCoroutineScope()
    // Export G-code: the file goes into a document of the user's own.
    val gcodePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(GCODE_MIME_TYPE)) { uri ->
        uri?.let {
            scope.launch {
                val document = ExternalDocumentReference(it.toString())
                beginExport()
                // Plater::export_gcode(): a notification says where the file went; a failure keeps its message box.
                if (!onExportGcode(document)) saved = false
            }
        }
    }
    // Plater::export_gcode_3mf()'s file dialog for the current plate, whose message boxes the export shows itself.
    val slicedPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(SLICED_FILE_MIME_TYPE)) { uri ->
        uri?.let { scope.launch { slicedExport.export(ExternalDocumentReference(it.toString())) } }
    }
    val inspection = LocalInspectionMode.current
    val toolpaths = result?.toolpaths
    // render_position_window()'s properties_shown, kept while the app runs.
    var propertiesShown by rememberSaveable { mutableStateOf(false) }
    var profileShown by rememberSaveable { mutableStateOf(false) }
    // GCodeWindow::load_gcode(): the G-code of the slice, with where its lines end.
    val gcodePath = result?.gcode?.value
    val gcodeLines by produceState<GcodeLines?>(null, gcodePath) {
        value = if (inspection) null else gcodePath?.let { GcodeLines.open(it) }
    }
    // The G-code Preview preferences: the view type the next G-code opens with,
    // and what the loaded one shows at once (translucent filaments, dimmed layers).
    val display = ToolpathsDisplay(
        defaultViewType = canvas.previewDefaultViewType,
        lastViewType = canvas.previewLastViewType,
        translucentFilaments = canvas.translucentFilaments,
        dimPreviousLayers = canvas.dimPreviousLayers,
        dimBrightness = canvas.dimPreviousLayersBrightness,
    )
    val loadDisplay by rememberUpdatedState(display)
    // The plate view owns the layer once it has it; it starts from what the G-code before left.
    val layer by produceState<ToolpathsLayer?>(null, toolpaths, beltShowDesigned) {
        value = if (inspection) null else toolpaths?.let { ToolpathsLayer.load(it, PreviewToolpathsMemory, loadDisplay, beltShowDesigned) }?.also {
            it.keepTimeMode(it.statistics.keepsTimeMode())
        }
    }
    val shown = layer
    LaunchedEffect(shown, display) { shown?.setDisplay(display) }
    // The legend's view type combo: GCodeViewer remembers the pick for the "Last used" default (preview_last_view_type).
    val onViewTypeChange: (ToolpathsViewType) -> Unit = { type ->
        shown?.setViewType(type)
        type.configName?.let { onSetCanvas(AppConfigKeys.PREVIEW_LAST_VIEW_TYPE, it) }
    }
    val view = shown?.view?.collectAsStateWithLifecycle()?.value
    // The File menu's "Export toolpaths as OBJ" writes what the preview shows, while it shows
    // an extrusion (MainFrame::can_export_toolpaths()).
    val toolpathsExport = LocalToolpathsExport.current
    val exportable = shown?.takeIf { view?.canExportToolpaths == true }
    DisposableEffect(exportable) {
        toolpathsExport.value = exportable?.let { layer -> { path: String -> withContext(Dispatchers.IO) { layer.exportToObj(path) } } }
        onDispose { toolpathsExport.value = null }
    }
    // GLCanvas3D::_render() of the preview: m_gcode_viewer.set_clipping_plane(_get_section_view_plane()),
    // the plane of the Prepare page's objects, or of the toolpaths' box for a G-code without objects.
    val section = state.section
    val sectionPlane = state.sectionPlane ?: section?.let { cut -> shown?.bounds?.let { cut.plane(it) } }
    LaunchedEffect(shown, sectionPlane) { shown?.setClippingPlane(sectionPlane) }
    // set_section_view_ratio() and align_section_view_to_camera(): the plane faces this view's
    // camera (-get_dir_forward()) on the first cut, and again on "Set viewing angle".
    var aimsSeen by remember { mutableIntStateOf(section?.aims ?: 0) }
    val aimDue = section != null && (section.aims != aimsSeen || section.active && section.normal == null)
    LaunchedEffect(aimDue, section?.aims) {
        val aims = section?.aims?.takeIf { aimDue } ?: return@LaunchedEffect
        // The camera is the plate view's, once it shows.
        val forward = snapshotFlow { viewCamera.eye() }.filterNotNull().first().forward
        aimsSeen = aims
        onSectionAimed(Vector3(-forward.x, -forward.y, -forward.z))
    }
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // GLCanvas3D::_render_imgui_select_plate_toolbar(): the statistics of all
    // plates show instead of the plate once they are all sliced.
    val allPlates = state.allPlates
    val allPlatesShown = allPlates != null && allPlates.selected && allPlates.state == PlateSliceState.SLICED
    // The collapsed sheet shows the print actions over the summary, whatever their height.
    var printActionsHeight by remember { mutableStateOf(0.dp) }
    val peek = if (shown != null && view != null && !allPlatesShown) SheetPeekHeight + printActionsHeight + navigationBar else 0.dp

    // The print button's exports, the upload and the share sheet, or the slice button while the codes on the
    // layers wait for a new slice: the top of the legend's sheet, or of its panel on a wide canvas, as the
    // print and export buttons stand at the top of the desktop window.
    val printActions: @Composable () -> Unit = {
        // PrintHost::upload: the sliced plate goes to a printer of the
        // user, which the desktop app sends from its sidebar.
        // A code changed on the slider makes the slice invalid
        // (PartPlate::update_slice_result_valid_state): the plate is sliced again first.
        if (state.outdated) {
            Text(
                text = stringResource(R.string.layer_codes_outdated),
                color = OrcaTheme.colors.textSide,
                style = OrcaTheme.typography.body13,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
            )
        }
        if (state.outdated) {
            // MainFrame::update_slice_print_status(): the slice button is back, printing waits for it.
            val progress = state.slicingProgress
            SliceButton(
                mode = state.sliceMode,
                enabled = state.sliceEnabled,
                onSlice = onSlice,
                onModeChange = onSliceModeChange,
                text = progress?.let { stringResource(R.string.slicing_progress, (it * 100).roundToInt()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        } else {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                // The print button's exports: "Export G-code file", or "Export plate sliced file"
                // by default for a printer that takes a .gcode.3mf and has no host.
                if (state.exportsSlicedFile) {
                    OrcaButton(
                        text = orcaString("Export plate sliced file"),
                        onClick = { slicedExport.nameError()?.let { nameError = it } ?: slicedPicker.launch(slicedExport.name()) },
                        enabled = slicedFileReady,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    OrcaButton(
                        text = stringResource(UiR.string.gcode_save),
                        onClick = { gcodeNameError()?.let { nameError = it } ?: gcodePicker.launch(gcodeName()) },
                        enabled = sliceValid,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (state.printAllSupported) {
                    // A Bambu Lab printer sent to SimplyPrint: "Print plate" or "Print all", as the drop-down chose.
                    OrcaSplitButton(
                        text = orcaString(if (printSelectAll) "Print all" else "Print plate"),
                        onClick = {
                            sendingAll = printSelectAll
                            send()
                        },
                        menuDescription = orcaString("Print plate") + ", " + orcaString("Print all"),
                        enabled = if (printSelectAll) state.allReadyForPrint else printPlateEnabled,
                        menu = { dismiss ->
                            listOf(false, true).forEach { all ->
                                OrcaMenuCheckItem(
                                    text = orcaString(if (all) "Print all" else "Print plate"),
                                    checked = all == printSelectAll,
                                    onClick = {
                                        dismiss()
                                        printSelectAll = all
                                    },
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp),
                    )
                } else {
                    OrcaButton(
                        text = stringResource(UiR.string.printer_host_send),
                        onClick = {
                            sendingAll = false
                            send()
                        },
                        enabled = printPlateEnabled,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp),
                    )
                }
                if (uploadJobs.isNotEmpty()) {
                    PrintHostQueueButton(uploadJobs, onClick = { queueShown = true }, modifier = Modifier.padding(start = 4.dp))
                }
                // Android's share sheet, the phone's way of handing the file to another app.
                OrcaIconButton(
                    icon = DesignR.drawable.app_share,
                    contentDescription = stringResource(UiR.string.share),
                    onClick = { scope.launch { onShareGcode()?.let { context.shareDocument(it, GCODE_MIME_TYPE) } } },
                    enabled = sliceValid,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
    // A wide canvas: the size of the navigator and its buttons in the top right corner, which
    // the layer slider and the notifications keep clear of, where the plate bar ends, under
    // which the legend stands, and whether the legend is folded away.
    var navigatorSize by remember { mutableStateOf(IntSize.Zero) }
    var plateBarBottom by remember { mutableIntStateOf(0) }
    var legendExpanded by rememberSaveable { mutableStateOf(true) }
    val density = LocalDensity.current
    val navigatorWidth = with(density) { navigatorSize.width.toDp() }
    val navigatorHeight = with(density) { navigatorSize.height.toDp() }
    // A wide canvas with the height for it: the legend at its side instead of the sheet.
    val legendBeside = layout.wide && tall
    val canvasContent: @Composable () -> Unit = {
        OrcaCanvas(Modifier.fillMaxSize().shortcutCanvas(shortcutCanvas)) {
            // Previews have no OpenGL; they show the canvas colour.
            if (!inspection) {
                PlateView(
                    plate = state.plate,
                    objects = emptyList(),
                    selectedObject = null,
                    gizmo = null,
                    flatteningPlanes = emptyList(),
                    editable = false,
                    onSelectObject = {},
                    onPlaceObject = { _, _, _ -> },
                    onOpenObjectMenu = { _, _ -> },
                    contentDescription = stringResource(R.string.preview_view),
                    modifier = Modifier.fillMaxSize(),
                    layer = shown,
                    // Preview::load_print_as_fff(): the shells, more see-through once the G-code shows.
                    shells = PlateShells(state.shells, if (view != null) SHELL_ALPHA_GCODE else SHELL_ALPHA),
                    toolMarker = view?.marker,
                    // GLCanvas3D::CenterOfMass::render() of the preview while "Center of mass" is on: the G-code's
                    // masses, of the finished print and of what is printed up to the slider's top layer.
                    gcodeCenterOfMass = view?.takeIf { canvas.centerOfMass }?.let { toolpaths ->
                        shown?.masses?.takeIf { it.isNotEmpty() }?.let { GcodeCenterOfMass(it, toolpaths.upperLayer, toolpaths.layerZs.size) }
                    },
                    centerOfMassDetails = { details, close -> CenterOfMassDetailsPanel(details, close) },
                    // ORCA Tilt the marker to the layer normal of the designed belt view.
                    toolMarkerAxis = shown?.belt?.takeIf { it.designedShown }?.nozzleAxis,
                    // GCodeViewer::render_markers(): the secondary carriages of the plate's parallel mode, coloured by
                    // filament in the Filament view (EViewType::ColorPrint) and by carriage elsewhere.
                    imexMarkers = state.imexMarkerPlan?.let { plan ->
                        ImexMarkers(
                            plan = plan,
                            colors = imexMarkerColors(
                                plan,
                                state.imexPhysicalExtruderMap,
                                state.imexHeadFilamentMap,
                                state.filamentColors,
                                byFilament = view?.viewType == ToolpathsViewType.ColorPrint,
                            ),
                            toolheadBoxes = canvas.imexToolheadBoxes,
                        )
                    },
                    filamentColors = state.filamentColors.mapNotNull(::parseFilamentColor),
                    // The toolpaths stand where the current plate does (GCodeProcessor::set_xy_offset).
                    plateOrigins = state.plateOrigins,
                    currentPlate = state.currentPlate,
                    // PartPlate::render_logo() of a Bambu Lab plate, without the calibration lines (render_cali).
                    bedType = state.bedType,
                    followCurrentPlate = true,
                    plateNames = state.plateNames.map { it.ifEmpty { untitled } },
                    plateImexModes = state.plateImexModes,
                    // PartPlate::render_exclusion_volume_previews() of every plate, whole with
                    // Plater::are_collision_volumes_shown(); the intersections are the 3D view's.
                    exclusion = PlateExclusion(state.exclusionHeights, canvas.collisionVolumes, state.exclusionColors),
                    orbitSpeed = canvas.orbitSpeed,
                    freeCamera = canvas.freeCamera,
                    zoomToFingers = canvas.zoomToMouse,
                    // The FPS overlay beside the sidebar button; the layer slider takes the top right corner.
                    graphics = PlateGraphics(canvas.fxaa, canvas.fpsCap, canvas.fpsOverlay, Alignment.TopStart, PaddingValues(start = 58.dp, top = 19.dp)),
                    antialiasingSamples = canvas.antialiasingSamples,
                    options = PlateViewOptions(
                        perspective = canvas.perspective,
                        autoPerspective = canvas.autoPerspective,
                        axes = canvas.axes,
                        gridlines = canvas.gridlines,
                        // GLCanvas3D::_is_realistic_view_enabled(): Preview needs its own opt-in.
                        realistic = canvas.realistic && canvas.realisticPreview,
                        phong = canvas.phong,
                        shadows = canvas.shadows,
                        ssao = canvas.ssao,
                        gloss = canvas.realisticGloss,
                    ),
                    onPerspectiveChange = { onSetCanvas(AppConfigKeys.USE_PERSPECTIVE_CAMERA, it.toString()) },
                    camera = viewCamera,
                    smoothNormals = canvas.smoothNormals,
                    onPress = shortcutCanvas::requestFocus,
                )
                // The 3D navigator and the canvas toolbar (View menu and zoom button) under it; the layer
                // slider takes the right side and the legend and the move slider the bottom, so they stand
                // under the sidebar's button. A wide canvas has the legend at the left, and them in the
                // top right corner as on the Prepare page, the buttons beside the navigator as OrcaSlicer
                // sets them (GLCanvas3D::_render_canvas_toolbar() at m_canvas_toolbar_pos), the layer
                // slider under them.
                val navigator: @Composable () -> Unit = { if (canvas.navigator) PlateNavigator(viewCamera, navigatorFaceLabels()) }
                val viewButtons: @Composable () -> Unit = {
                    CanvasViewButtons(
                        canvas = canvas,
                        onView = { view -> if (view == null) viewCamera.defaultView() else viewCamera.selectView(view) },
                        onSet = { key, value ->
                            onSetCanvas(key, value)
                            // MainFrame's camera menu items run update_ui_from_settings().
                            if (key == AppConfigKeys.USE_PERSPECTIVE_CAMERA) viewCamera.applyFreeCameraCorrection()
                        },
                        onZoom = viewCamera::zoomToFit,
                        preview = true,
                        section = section,
                        sectionActions = sectionActions,
                        imex = state.imexPrinter,
                        // Belt printers: the raw machine-frame G-code instead of the designed view.
                        beltRawGcode = shown?.belt?.let { !beltShowDesigned },
                        onToggleBeltRawGcode = toggleBeltRawGcode,
                        xray = xray,
                    )
                }
                if (legendBeside) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(end = 12.dp, top = 12.dp)
                            .onSizeChanged { navigatorSize = it },
                    ) {
                        viewButtons()
                        navigator()
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(start = 12.dp, top = 56.dp),
                    ) {
                        navigator()
                        viewButtons()
                    }
                }
            }
            if (allPlatesShown) {
                AllPlatesStatsPanel(
                    statistics = allPlates.statistics,
                    imperial = canvas.imperialUnits,
                    filamentColors = state.filamentColors.map { value -> parseFilamentColor(value)?.let { Color(it.red, it.green, it.blue, it.alpha) } ?: OrcaTheme.colors.accent },
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    stealth = view?.timeMode == ToolpathsTimeMode.Stealth,
                )
            }
            // The notifications of the preview's canvas, under the plate bar, beside the
            // navigator and clear of the layer slider and of the label of its top layer.
            // A wide canvas has them beside the navigator in the top right corner, over the
            // legend where the canvas is too narrow for both.
            Column(
                horizontalAlignment = if (legendBeside) Alignment.End else Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = if (legendBeside) {
                    Modifier
                        .align(Alignment.TopEnd)
                        .zIndex(1f)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(start = OrcaSidebarToggleSpace, end = navigatorWidth + 24.dp, top = 12.dp)
                } else {
                    Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(start = 96.dp, end = 72.dp, top = 112.dp)
                },
            ) {
                val showHints = canvas.showHints
                val keepHints = { on: Boolean -> onSetCanvas(AppConfigKeys.SHOW_HINTS, on.toString()) }
                // The slicing progress Orca shows on the preview's canvas once Slice moved there.
                val progress = state.slicingProgress
                val job = state.slicingJob
                SliceCompletedNotification(state.slicesCompleted, sliceRunning = progress != null && job != null) { DailyTipsPanel(showHints, keepHints) }
                SliceCancelledNotification(state.slicesCancelled, sliceRunning = progress != null && job != null) { DailyTipsPanel(showHints, keepHints) }
                if (progress != null && job != null) {
                    SlicingNotification(
                        job = job,
                        title = if (state.slicingCancelling) {
                            stringResource(R.string.slicing_cancelling)
                        } else {
                            stringResource(R.string.slicing_progress, (progress * 100).roundToInt())
                        },
                        detail = state.slicingDetail,
                        progress = progress,
                        cancelLabel = orcaString("Cancel"),
                        onCancel = onCancelSlicing,
                        showHints = showHints,
                        onShowHints = keepHints,
                    )
                }
                state.exportFinished?.let { name -> ExportFinishedNotification(name, onClose = onCloseExportFinished) }
                state.simplifySuggestions.forEach { target ->
                    SimplifySuggestionNotification(
                        target.displayName(),
                        onSimplify = { onSimplifySuggested(target.mesh) },
                        onClose = { onCloseSimplifySuggestion(target.mesh) },
                    )
                }
                if (state.profileUpdates?.notified == true) {
                    ProfileUpdateAvailableNotification(onDetail = { onProfileUpdates(true) }, onClose = { onProfileUpdates(false) })
                }
                state.profileUpdatesInstalled.forEach { update ->
                    ProfileUpdateFinishedNotification(update.vendor, update.version, onClose = { onCloseProfileUpdateInstalled(update) })
                }
                // The notifications that stay on the preview (NotificationManager::set_in_preview()):
                // the validation error, the objects laid over the plate, the slicing notifications,
                // the warnings of the plate's filaments and the plate's problem.
                state.validationError?.let { error ->
                    ValidationNotification(
                        OrcaNotificationLevel.Error,
                        orcaString("Error:"),
                        error.text,
                        error.targetObject?.displayName(),
                        error.option,
                        onJumpTo = { notifications.jumpToValidation(error) },
                    )
                }
                if (state.clashedObjects.isNotEmpty()) ObjectClashedNotification(state.clashedObjects.map { it.displayName() })
                state.result?.let { sliced ->
                    sliced.notices.forEach { notice ->
                        val target: PlateObject? = sliced.objects.getOrNull(notice.objectIndex)
                        SliceNoticeNotification(
                            notice,
                            target?.displayName(),
                            onJumpTo = { if (target != null) onJumpTo(target.mesh, notice.instanceIndex.coerceAtLeast(0)) },
                        )
                    }
                    if (sliced.postProcessSkipped) PostProcessSkippedNotification()
                }
                state.plateNotices.forEach { PlateNoticeNotification(it) }
                state.problem?.let { problem ->
                    PlateProblemNotification(
                        problem,
                        state.problemObjects.map { it.displayName() },
                        onJumpTo = { notifications.jumpToObjects(problem.objects) },
                        onClose = notifications.closeProblem,
                    )
                }
            }
            // The preview's plate bar (GLCanvas3D::_render_imgui_select_plate_toolbar), with how far each plate is sliced.
            if (state.plateBar) {
                PlateStrip(
                    count = state.plateOrigins.size,
                    // No plate is picked while the statistics of all of them are.
                    current = if (allPlates?.selected == true) -1 else state.currentPlate,
                    onSelect = onSelectPlate,
                    enabled = state.canSelectPlate,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(start = OrcaSidebarToggleSpace, top = 12.dp)
                        .onGloballyPositioned { plateBarBottom = it.boundsInParent().bottom.roundToInt() },
                    leading = allPlates?.let { stats ->
                        { AllPlatesItem(stats, enabled = state.canSliceAll, onClick = onShowAllPlates) }
                    },
                    itemBackground = { index -> state.plateSlices.getOrNull(index)?.let { PlateSliceMark(it) } },
                )
            }
            val controls = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
            when {
                allPlatesShown -> Unit

                // Plater::load_gcode()'s wxBusyCursor while the G-code is read.
                result == null && state.gcodeLoading != null -> Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .windowInsetsPadding(controls),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = OrcaTheme.colors.accent)
                    Text(
                        orcaText(OrcaText("Loading file: %s", listOf(state.gcodeLoading.orEmpty()))),
                        color = OrcaTheme.colors.textSide,
                        style = OrcaTheme.typography.body14,
                    )
                }

                result == null -> Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .windowInsetsPadding(controls),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.preview_empty), color = OrcaTheme.colors.textSide, style = OrcaTheme.typography.body14)
                    if (state.sliceEnabled) {
                        SliceButton(mode = state.sliceMode, enabled = true, onSlice = onSlice, onModeChange = onSliceModeChange)
                    }
                }

                shown != null && view != null -> ToolpathsControls(
                    layer = shown,
                    view = view,
                    // A wide canvas has no sheet: the controls keep clear of the navigation bar alone.
                    bottomInset = if (legendBeside) navigationBar else peek,
                    wide = layout.wide,
                    topInset = if (legendBeside && navigatorSize.height > 0) navigatorHeight + 12.dp else 0.dp,
                    // The legend at the left under the plate bar, or under the sidebar's button.
                    legend = if (legendBeside) {
                        { legendModifier ->
                            ToolpathsLegendPanel(
                                view = view,
                                statistics = shown.statistics,
                                imperial = canvas.imperialUnits,
                                onViewTypeChange = onViewTypeChange,
                                onRoleVisibleChange = shown::setRoleVisible,
                                onOptionVisibleChange = shown::setOptionVisible,
                                expanded = legendExpanded,
                                onExpandedChange = { legendExpanded = it },
                                modifier = legendModifier,
                                gcodeWindow = canvas.gcodeWindow,
                                onGcodeWindowChange = { onSetCanvas(AppConfigKeys.SHOW_GCODE_WINDOW, it.toString()) },
                                layerGcodes = state.layerGcodes,
                                onTimeModeChange = shown::setTimeMode,
                                // m_only_gcode_in_preview: the presets the G-code names.
                                gcodeSettings = result.settingsIds?.takeIf { state.previewOnly == PreviewOnlyKind.GCODE },
                                actions = printActions,
                            )
                        }
                    } else {
                        null
                    },
                    legendTop = if (state.plateBar) with(density) { plateBarBottom.toDp() } + 8.dp else OrcaSidebarToggleSpace,
                    layerGcodes = LayerGcodeUi(
                        codes = state.layerGcodes,
                        rules = result.layerGcodeRules,
                        filamentColors = state.filamentColors.map { value -> parseFilamentColor(value)?.let { Color(it.red, it.green, it.blue, it.alpha) } ?: OrcaTheme.colors.accent },
                        actions = layerGcodeActions,
                        // GCodeViewer::load_as_gcode(): no menu on the slider of a G-code file or an exported file.
                        menuEnabled = state.previewOnly == null,
                    ),
                    // GCodeViewer::SequentialView::render(): the window while it is on and the move has a line.
                    gcodeWindow = gcodeLines?.takeIf { canvas.gcodeWindow && view.currentLine > 0 }?.let { lines ->
                        { windowModifier -> GcodeWindow(lines, view.currentLine, windowModifier) }
                    },
                    // SequentialView::render(): the marker's position window while the marker shows.
                    positionWindow = view.vertex?.let { vertex ->
                        { windowModifier ->
                            ToolPositionWindow(vertex, view.viewType, propertiesShown, { propertiesShown = it }, windowModifier)
                        }
                    },
                    positionDetails = view.vertex?.takeIf { propertiesShown }?.let { vertex ->
                        {
                            // The profile's window by the properties (ToolPositionTableWnd), above them here.
                            val profileExists = vertex.extrusion || vertex.type == ToolpathsMoveType.Travel || vertex.type == ToolpathsMoveType.Wipe
                            view.speedProfile?.takeIf { profileShown && profileExists }?.let { ActualSpeedWindow(it, Modifier.fillMaxWidth()) }
                            ToolPropertiesWindow(vertex, profileShown, { profileShown = it }, Modifier.fillMaxWidth())
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                )

                shown == null -> Column(
                    modifier = Modifier
                        .align(if (layout.wide) Alignment.BottomStart else Alignment.BottomCenter)
                        .then(if (layout.wide) Modifier.widthIn(max = 480.dp) else Modifier),
                ) {
                    SlicedInfo(result = result)
                    // PrintHost::upload: the G-code goes to a printer of the user.
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OrcaButton(
                            text = stringResource(UiR.string.printer_host_send),
                            onClick = {
                                sendingAll = false
                                send()
                            },
                            enabled = printPlateEnabled,
                            modifier = Modifier.weight(1f),
                        )
                        if (uploadJobs.isNotEmpty()) {
                            PrintHostQueueButton(uploadJobs, onClick = { queueShown = true }, modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }
        }
    }

    if (legendBeside) {
        canvasContent()
    } else {
        BottomSheetScaffold(
            sheetContent = {
                if (shown != null && view != null) {
                    val density = LocalDensity.current
                    ToolpathsSheet(
                        header = {
                            Box(Modifier.onSizeChanged { printActionsHeight = with(density) { it.height.toDp() } }) { printActions() }
                        },
                        view = view,
                        statistics = shown.statistics,
                        imperial = canvas.imperialUnits,
                        onViewTypeChange = onViewTypeChange,
                        onRoleVisibleChange = shown::setRoleVisible,
                        onOptionVisibleChange = shown::setOptionVisible,
                        gcodeWindow = canvas.gcodeWindow,
                        onGcodeWindowChange = { onSetCanvas(AppConfigKeys.SHOW_GCODE_WINDOW, it.toString()) },
                        layerGcodes = state.layerGcodes,
                        onTimeModeChange = shown::setTimeMode,
                        // m_only_gcode_in_preview: the presets the G-code names.
                        gcodeSettings = result?.settingsIds?.takeIf { state.previewOnly == PreviewOnlyKind.GCODE },
                    )
                }
            },
            sheetPeekHeight = peek,
            sheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            sheetContainerColor = OrcaTheme.colors.window,
            sheetContentColor = OrcaTheme.colors.text,
            sheetShadowElevation = 8.dp,
            sheetDragHandle = null,
            containerColor = Color.Transparent,
        ) {
            canvasContent()
        }
    }

    if (warningsShown) {
        SettingsNoticeDialog(
            SettingsDialog(
                id = "warnings_dialog",
                icon = DialogIcon.INFO,
                title = listOf(OrcaText("warnings")),
                text = listOf(OrcaText("There are warnings after slicing models:"), OrcaText("\n")) +
                    stepWarnings.map { warning -> OrcaText("\n" + warning.text.firstOrNull()?.msgid.orEmpty().substringBefore('\n')) },
                question = false,
                yes = null,
                no = null,
            ),
            onDismiss = { warningsShown = false },
        )
    }

    if (sending) {
        SendToPrinterSheet(
            load = printers.load,
            onSend = { printer, startPrint, options ->
                sending = false
                beginExport()
                // send_gcode_legacy(): a .gcode.3mf names the plate it carries, 1-based, the
                // current one for "Print all" too, whose file carries every plate.
                printers.send(printer, startPrint, if (options.use3mf) options.copy(plateIndex = state.currentPlate + 1, allPlates = sendingAll) else options)
            },
            onDismiss = { sending = false },
            loadSlots = printers.slots,
            loadFlashforgeSlots = printers.flashforgeSlots,
            loadPrinter3dOsLists = printers.printer3dOsLists,
            loadRecent = printers.recentChoices,
            keepRecent = printers.keepChoices,
            uploadName = gcodeName(),
            loadGroups = printers.groups,
            loadStorage = printers.storage,
            switchToDeviceTab = printers.switchToDeviceTab(),
            keepSwitchToDeviceTab = printers.keepSwitchToDeviceTab,
            plateBedType = printers.plateBedType(),
            filaments = printers.filaments(),
            notice = if (localNetworkDenied) stringResource(UiR.string.printer_host_local_network) else null,
        )
    }
    if (queueShown && uploadJobs.isNotEmpty()) {
        PrintHostQueueSheet(uploadJobs, onCancel = printers.cancelUpload, onDismiss = { queueShown = false })
    }
    PrintHostJobsReport(
        jobs = uploadJobs,
        onAcknowledge = printers.acknowledgeUpload,
        onCompleted = { job ->
            // PrintHostJobQueue::priv::perform_job(): the Device tab once the upload went through.
            if (job.switchToDeviceTab) printers.openDevice()
            // A host that opens a page after the upload (SimplyPrint's import, 3DPrinterOS's quick print):
            // the desktop opens it in the browser.
            job.openUrl?.let { openInBrowser(context, it) }
        },
    )
    saved?.let { written ->
        ExportResultDialog(orcaString("Export G-code"), written, stringResource(UiR.string.gcode_saved), onDismiss = { saved = null })
    }
    nameError?.let { message ->
        NameErrorDialog(message, onDismiss = { nameError = null })
    }
}

@Composable
private fun SlicedInfo(result: PlateSliceResult, modifier: Modifier = Modifier) {
    OrcaInfoPanel(
        title = stringResource(R.string.sliced_info),
        items = listOf(
            OrcaInfoItem(stringResource(R.string.estimated_time), printTime(result.statistics.estimatedPrintTimeSeconds)),
            OrcaInfoItem(stringResource(R.string.used_filament), filamentLength(result.statistics.filamentMillimeters)),
            OrcaInfoItem(stringResource(R.string.layers), result.statistics.layerCount.toString()),
            // The objects the plate printed: a copy inside its build volume when it was sliced.
            OrcaInfoItem(
                stringResource(R.string.model),
                result.objects.filter { plateObject -> plateObject.instances.any { it.printable && it.inspection.fit == BuildVolumeFit.INSIDE } }
                    .map { it.displayName() }.joinToString(),
            ),
        ),
        modifier = modifier,
    )
}

/** The type a G-code file is offered under, as OrcaSlicer writes .gcode. */
private const val GCODE_MIME_TYPE = "text/x-gcode"

/** The type a plate's sliced file (.gcode.3mf) is offered under, a 3MF project's. */
private const val SLICED_FILE_MIME_TYPE = "model/3mf"

private val PreviewResult = PlateSliceResult(
    jobId = SliceJobId("preview"),
    objects = listOf(
        PlateObject.CalibrationCube(
            listOf(
                PlateInstance(
                            ModelInspection(
                        facetCount = 12,
                        dimensions = ModelDimensions(20.0, 20.0, 20.0),
                        boxCenter = Vector3(0.0, 0.0, 10.0),
                        mesh = ScenePath("preview.mesh"),
                        placement = Transform3(List(16) { if (it % 5 == 0) 1.0 else 0.0 }),
                        fit = BuildVolumeFit.INSIDE,
                        boundingSphere = BoundingSphere(Vector3(0.0, 0.0, 10.0), 17.32),
                        rotationDegrees = Vector3(0.0, 0.0, 0.0),
                        unscaledDimensions = ModelDimensions(20.0, 20.0, 20.0),
                    ),
                ),
            ),
        ),
    ),
    gcode = OutputPath("/files/gcode/calibration-cube-20mm.gcode"),
    statistics = SliceStatistics(100, 731, 1209.0),
)

@Preview(name = "Compact", widthDp = 400, heightDp = 800)
@Preview(name = "Compact dark", widthDp = 400, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PreviewCompactPreview() = OrcinusTheme {
    Box(Modifier.fillMaxSize()) {
        PreviewScreen(PreviewUiState(plate = null, result = PreviewResult, canSlice = true), OrcaWindowLayout.Compact, onSlice = {})
    }
}

@Preview(name = "Expanded", widthDp = 1000, heightDp = 640)
@Composable
private fun PreviewWidePreview() = OrcinusTheme {
    PreviewScreen(PreviewUiState(plate = null, result = PreviewResult, canSlice = true), OrcaWindowLayout.Expanded, onSlice = {})
}


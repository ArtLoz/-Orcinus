package app.orcinus.shadow.feature.prepare

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.orcinus.shadow.core.model.AppConfigKeys
import app.orcinus.shadow.core.model.ArrangeSettings
import app.orcinus.shadow.core.model.AssemblyAction
import app.orcinus.shadow.core.model.AssemblyMode
import app.orcinus.shadow.core.model.Axis
import app.orcinus.shadow.core.model.BoundingSphere
import app.orcinus.shadow.core.model.BrimEarsOutcome
import app.orcinus.shadow.core.model.BrimPoint
import app.orcinus.shadow.core.model.CanvasPreferences
import app.orcinus.shadow.core.model.ClippingPlane
import app.orcinus.shadow.core.model.CoordinateSystem
import app.orcinus.shadow.core.model.CutConnector
import app.orcinus.shadow.core.model.CutConnectorShape
import app.orcinus.shadow.core.model.CutConnectorStyle
import app.orcinus.shadow.core.model.CutConnectorType
import app.orcinus.shadow.core.model.CutGroove
import app.orcinus.shadow.core.model.CutObjectOutcome
import app.orcinus.shadow.core.model.CutPartSelection
import app.orcinus.shadow.core.model.CutPartsOutcome
import app.orcinus.shadow.core.model.CutPlaneOutcome
import app.orcinus.shadow.core.model.EmbossKind
import app.orcinus.shadow.core.model.EmbossPlacement
import app.orcinus.shadow.core.model.EmbossRequest
import app.orcinus.shadow.core.model.EmbossVolumeOutcome
import app.orcinus.shadow.core.model.ExternalDocumentReference
import app.orcinus.shadow.core.model.FlatteningPlanesOutcome
import app.orcinus.shadow.core.model.FlushOption
import app.orcinus.shadow.core.model.HandyModel
import app.orcinus.shadow.core.model.LayerEditing
import app.orcinus.shadow.core.model.LayerEditingOutcome
import app.orcinus.shadow.core.model.LayerHeightEdit
import app.orcinus.shadow.core.model.Manipulation
import app.orcinus.shadow.core.model.MeasureHover
import app.orcinus.shadow.core.model.MeasureHoverOutcome
import app.orcinus.shadow.core.model.MeasureOutcome
import app.orcinus.shadow.core.model.MeasureRay
import app.orcinus.shadow.core.model.MeasureReset
import app.orcinus.shadow.core.model.Measurement
import app.orcinus.shadow.core.model.MeshBooleanOperation
import app.orcinus.shadow.core.model.MeshBooleanPicks
import app.orcinus.shadow.core.model.MeshFormat
import app.orcinus.shadow.core.model.ModelDimensions
import app.orcinus.shadow.core.model.ModelInspection
import app.orcinus.shadow.core.model.ModelPath
import app.orcinus.shadow.core.model.ModelSettings
import app.orcinus.shadow.core.model.ObjectCut
import app.orcinus.shadow.core.model.ObjectEdit
import app.orcinus.shadow.core.model.ObjectPartId
import app.orcinus.shadow.core.model.PaintKind
import app.orcinus.shadow.core.model.PaintPlacement
import app.orcinus.shadow.core.model.PaintRay
import app.orcinus.shadow.core.model.PaintStroke
import app.orcinus.shadow.core.model.PaintTool
import app.orcinus.shadow.core.model.PaintingOutcome
import app.orcinus.shadow.core.model.PlateInstance
import app.orcinus.shadow.core.model.PlateInstanceId
import app.orcinus.shadow.core.model.PlateManipulation
import app.orcinus.shadow.core.model.PlateObject
import app.orcinus.shadow.core.model.PlateProblemKind
import app.orcinus.shadow.core.model.PlateSettingsChoice
import app.orcinus.shadow.core.model.PlateState
import app.orcinus.shadow.core.model.Point2
import app.orcinus.shadow.core.model.PresetKind
import app.orcinus.shadow.core.model.PresetSettings
import app.orcinus.shadow.core.model.Presets
import app.orcinus.shadow.core.model.ProfileUpdate
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.SearchOption
import app.orcinus.shadow.core.model.SettingsDialog
import app.orcinus.shadow.core.model.SettingsItem
import app.orcinus.shadow.core.model.SettingsScope
import app.orcinus.shadow.core.model.SimplifyConfig
import app.orcinus.shadow.core.model.SliceMode
import app.orcinus.shadow.core.model.SlicingProfileSelection
import app.orcinus.shadow.core.model.SvgFileEdit
import app.orcinus.shadow.core.model.SvgPreviewOutcome
import app.orcinus.shadow.core.model.TextFontFamily
import app.orcinus.shadow.core.model.TextStyle
import app.orcinus.shadow.core.model.EmbossTransform
import app.orcinus.shadow.core.model.TextureDisplacementOutcome
import app.orcinus.shadow.core.model.TextureDisplacementPreviewOutcome
import app.orcinus.shadow.core.model.TextureCamera
import app.orcinus.shadow.core.model.TextureDisplacementState
import app.orcinus.shadow.core.model.TextureImageAdjust
import app.orcinus.shadow.core.model.TextureImportOutcome
import app.orcinus.shadow.core.model.TextureJob
import app.orcinus.shadow.core.model.TextureLayerEdit
import app.orcinus.shadow.core.model.TextureLayerSettings
import app.orcinus.shadow.core.model.TextureProjection
import app.orcinus.shadow.core.model.TextureStackOptions
import app.orcinus.shadow.core.model.TextureUvCommand
import app.orcinus.shadow.core.model.TextureViewKind
import app.orcinus.shadow.core.model.Transform3
import app.orcinus.shadow.core.model.Vector3
import app.orcinus.shadow.core.model.VolumeDescriptionOutcome
import app.orcinus.shadow.core.model.VolumeManipulation
import app.orcinus.shadow.core.model.VolumeType
import app.orcinus.shadow.core.model.currentArrangeSettings
import app.orcinus.shadow.core.model.isCut
import app.orcinus.shadow.core.model.mesh
import app.orcinus.shadow.core.model.selectedCopies
import app.orcinus.shadow.core.model.times
import app.orcinus.shadow.core.model.translationTransform
import app.orcinus.shadow.domain.DescribeFlatteningPlanesUseCase
import app.orcinus.shadow.domain.DescribeVolumeUseCase
import app.orcinus.shadow.domain.plate.AddCalibrationCubeToPlateUseCase
import app.orcinus.shadow.domain.plate.AddLayerRangeUseCase
import app.orcinus.shadow.domain.plate.AddModelToPlateUseCase
import app.orcinus.shadow.domain.plate.AddObjectPartUseCase
import app.orcinus.shadow.domain.plate.AddPlateInstanceUseCase
import app.orcinus.shadow.domain.plate.AddPlateUseCase
import app.orcinus.shadow.domain.plate.AddPrimitiveUseCase
import app.orcinus.shadow.domain.plate.ApplySimplifyUseCase
import app.orcinus.shadow.domain.plate.AssemblySectionUseCase
import app.orcinus.shadow.domain.plate.BrimEarsTarget
import app.orcinus.shadow.domain.plate.CancelPlateSlicingUseCase
import app.orcinus.shadow.domain.plate.ChangeVolumeTypeUseCase
import app.orcinus.shadow.domain.plate.ClonePlateObjectsUseCase
import app.orcinus.shadow.domain.plate.CopyProcessSettingsUseCase
import app.orcinus.shadow.domain.plate.CopyToClipboardUseCase
import app.orcinus.shadow.domain.plate.CutObjectUseCase
import app.orcinus.shadow.domain.plate.DeletePlateObjectUseCase
import app.orcinus.shadow.domain.plate.DeletePlateUseCase
import app.orcinus.shadow.domain.plate.DismissPlateProblemUseCase
import app.orcinus.shadow.domain.plate.DuplicatePlateUseCase
import app.orcinus.shadow.domain.plate.EditBrimEarsUseCase
import app.orcinus.shadow.domain.plate.EditLayerHeightsUseCase
import app.orcinus.shadow.domain.plate.EditPlateObjectUseCase
import app.orcinus.shadow.domain.plate.EmbossUseCase
import app.orcinus.shadow.domain.plate.EnablePaintedBrimUseCase
import app.orcinus.shadow.domain.plate.EnablePaintedFuzzySkinUseCase
import app.orcinus.shadow.domain.plate.ExportObjectMeshUseCase
import app.orcinus.shadow.domain.plate.ExportPlateMeshesUseCase
import app.orcinus.shadow.domain.plate.FillBedWithInstancesUseCase
import app.orcinus.shadow.domain.plate.FindValidationSettingUseCase
import app.orcinus.shadow.domain.plate.InvalidateCutInfoUseCase
import app.orcinus.shadow.domain.plate.LoadObjectVolumesUseCase
import app.orcinus.shadow.domain.plate.LockPlateUseCase
import app.orcinus.shadow.domain.plate.MeasureTarget
import app.orcinus.shadow.domain.plate.MeasureUseCase
import app.orcinus.shadow.domain.plate.MeshBooleanUseCase
import app.orcinus.shadow.domain.plate.MovePlateToFrontUseCase
import app.orcinus.shadow.domain.plate.MoveWipeTowerUseCase
import app.orcinus.shadow.domain.plate.ObservePlateUseCase
import app.orcinus.shadow.domain.plate.OpenFilesUseCase
import app.orcinus.shadow.domain.plate.OpenSimplifyUseCase
import app.orcinus.shadow.domain.plate.PaintObjectUseCase
import app.orcinus.shadow.domain.plate.PaintingSectionUseCase
import app.orcinus.shadow.domain.plate.PasteFromClipboardUseCase
import app.orcinus.shadow.domain.plate.PasteProcessSettingsUseCase
import app.orcinus.shadow.domain.plate.PlaceInAssemblyUseCase
import app.orcinus.shadow.domain.plate.PlaceObjectVolumeUseCase
import app.orcinus.shadow.domain.plate.PlacePlateObjectUseCase
import app.orcinus.shadow.domain.plate.PlacePlateObjectsUseCase
import app.orcinus.shadow.domain.plate.PlateJobsUseCase
import app.orcinus.shadow.domain.plate.PlateObjectsUseCase
import app.orcinus.shadow.domain.plate.PreviewSimplifyUseCase
import app.orcinus.shadow.domain.plate.PrimitiveSizePrompt
import app.orcinus.shadow.domain.plate.ReloadFromDiskUseCase
import app.orcinus.shadow.domain.plate.RemoveLastPlateInstancesUseCase
import app.orcinus.shadow.domain.plate.RemoveObjectPartUseCase
import app.orcinus.shadow.domain.plate.RemovePlateInstanceUseCase
import app.orcinus.shadow.domain.plate.RenamePlateItemUseCase
import app.orcinus.shadow.domain.plate.RenamePlateUseCase
import app.orcinus.shadow.domain.plate.ReplaceAllVolumesUseCase
import app.orcinus.shadow.domain.plate.ReplaceObjectVolumeUseCase
import app.orcinus.shadow.domain.plate.RequestEmbossUseCase
import app.orcinus.shadow.domain.plate.CanvasRequestsUseCase
import app.orcinus.shadow.domain.plate.SectionViewCutUseCase
import app.orcinus.shadow.domain.plate.SectionViewStore
import app.orcinus.shadow.domain.plate.XrayViewStore
import app.orcinus.shadow.domain.plate.SelectLayerRangeUseCase
import app.orcinus.shadow.domain.plate.SelectObjectPartUseCase
import app.orcinus.shadow.domain.plate.SelectPlateObjectUseCase
import app.orcinus.shadow.domain.plate.SelectPlateUseCase
import app.orcinus.shadow.domain.plate.SelectionMenuUseCase
import app.orcinus.shadow.domain.plate.SeparatePlateInstancesUseCase
import app.orcinus.shadow.domain.plate.SetArrangeSettingsUseCase
import app.orcinus.shadow.domain.plate.SetExtruderUseCase
import app.orcinus.shadow.domain.plate.SetFlushOptionUseCase
import app.orcinus.shadow.domain.plate.SetGizmoOpenUseCase
import app.orcinus.shadow.domain.plate.SetNumberOfInstancesUseCase
import app.orcinus.shadow.domain.plate.SetPlateObjectAutoDropUseCase
import app.orcinus.shadow.domain.plate.SetPlateObjectPrintableUseCase
import app.orcinus.shadow.domain.plate.SetImexHeadFilamentUseCase
import app.orcinus.shadow.domain.plate.SetPlateImexModeUseCase
import app.orcinus.shadow.domain.plate.SetPlateSettingsUseCase
import app.orcinus.shadow.domain.plate.SetSettingsScopeUseCase
import app.orcinus.shadow.domain.plate.SetSliceModeUseCase
import app.orcinus.shadow.domain.plate.SimplifyPreview
import app.orcinus.shadow.domain.plate.SliceActionUseCase
import app.orcinus.shadow.domain.plate.TakePlateSnapshotUseCase
import app.orcinus.shadow.domain.plate.TextFontsUseCase
import app.orcinus.shadow.domain.plate.TextStyleList
import app.orcinus.shadow.domain.plate.TextStylesUseCase
import app.orcinus.shadow.domain.plate.TextureDisplacementUseCase
import app.orcinus.shadow.domain.plate.UndoRedoPlateUseCase
import app.orcinus.shadow.domain.plate.VolumeMenuUseCase
import app.orcinus.shadow.domain.plate.embossKindOf
import app.orcinus.shadow.domain.plate.hasAssembleView
import app.orcinus.shadow.domain.plate.isTextVolume
import app.orcinus.shadow.domain.plate.layerEditingObject
import app.orcinus.shadow.domain.plate.makeUniqueName
import app.orcinus.shadow.domain.plate.measuredVolumes
import app.orcinus.shadow.domain.plate.selectedEmbossVolume
import app.orcinus.shadow.domain.plate.supportThresholdAngle
import app.orcinus.shadow.domain.plate.toggledBold
import app.orcinus.shadow.domain.plate.toggledItalic
import app.orcinus.shadow.domain.plate.withFamily
import app.orcinus.shadow.domain.preferences.AppPreferences
import app.orcinus.shadow.domain.preferences.SetPreferenceUseCase
import app.orcinus.shadow.render.scene.AssemblyTransforms
import app.orcinus.shadow.render.scene.BrimEarsTouch
import app.orcinus.shadow.render.scene.CameraEye
import app.orcinus.shadow.render.scene.CutConnectorEvent
import app.orcinus.shadow.render.scene.CutLineEvent
import app.orcinus.shadow.render.scene.CutPlanes
import app.orcinus.shadow.render.scene.MeasureTouch
import app.orcinus.shadow.render.scene.ObjectTransforms
import app.orcinus.shadow.render.scene.PlateGizmo
import app.orcinus.shadow.render.scene.SurfaceHit
import app.orcinus.shadow.render.scene.TextureAdjustTouch
import app.orcinus.shadow.render.scene.TextureUvFile
import app.orcinus.shadow.render.scene.TextureUvGeometry
import app.orcinus.shadow.render.scene.WIPE_TOWER_INDEX
import java.io.File
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class PrepareViewModel(
    observePlate: ObservePlateUseCase,
    private val addModelToPlate: AddModelToPlateUseCase,
    private val openFiles: OpenFilesUseCase,
    private val addPrimitive: AddPrimitiveUseCase,
    private val addCalibrationCubeToPlate: AddCalibrationCubeToPlateUseCase,
    private val placePlateObject: PlacePlateObjectUseCase,
    private val placePlateObjects: PlacePlateObjectsUseCase,
    private val setPlateObjectAutoDrop: SetPlateObjectAutoDropUseCase,
    private val addPlateInstance: AddPlateInstanceUseCase,
    private val removePlateInstance: RemovePlateInstanceUseCase,
    private val removeLastPlateInstances: RemoveLastPlateInstancesUseCase,
    private val setNumberOfInstances: SetNumberOfInstancesUseCase,
    private val addObjectPart: AddObjectPartUseCase,
    private val loadObjectVolumes: LoadObjectVolumesUseCase,
    private val addLayerRange: AddLayerRangeUseCase,
    private val selectLayerRange: SelectLayerRangeUseCase,
    private val setSettingsScope: SetSettingsScopeUseCase,
    private val setGizmoOpen: SetGizmoOpenUseCase,
    private val editPlateObject: EditPlateObjectUseCase,
    private val invalidateCutInfo: InvalidateCutInfoUseCase,
    private val clonePlateObjects: ClonePlateObjectsUseCase,
    private val plateObjects: PlateObjectsUseCase,
    private val duplicatePlateUseCase: DuplicatePlateUseCase,
    private val separatePlateInstances: SeparatePlateInstancesUseCase,
    private val fillBedWithInstances: FillBedWithInstancesUseCase,
    private val setArrangeSettings: SetArrangeSettingsUseCase,
    private val copyToClipboard: CopyToClipboardUseCase,
    private val pasteFromClipboard: PasteFromClipboardUseCase,
    private val undoRedoPlate: UndoRedoPlateUseCase,
    private val deletePlateObject: DeletePlateObjectUseCase,
    private val describeFlatteningPlanes: DescribeFlatteningPlanesUseCase,
    private val selectPlateObject: SelectPlateObjectUseCase,
    private val selectObjectPart: SelectObjectPartUseCase,
    private val moveTower: MoveWipeTowerUseCase,
    private val paintObject: PaintObjectUseCase,
    private val sliceAction: SliceActionUseCase,
    private val setSliceMode: SetSliceModeUseCase,
    private val cancelPlateSlicing: CancelPlateSlicingUseCase,
    private val dismissPlateProblem: DismissPlateProblemUseCase,
    private val meshBooleans: MeshBooleanUseCase,
    private val placeObjectVolume: PlaceObjectVolumeUseCase,
    private val paintingSection: PaintingSectionUseCase,
    private val describeVolume: DescribeVolumeUseCase,
    private val setPlateObjectPrintable: SetPlateObjectPrintableUseCase,
    private val setExtruder: SetExtruderUseCase,
    private val setFlushOption: SetFlushOptionUseCase,
    private val enablePaintedFuzzySkin: EnablePaintedFuzzySkinUseCase,
    private val cutObject: CutObjectUseCase,
    private val copyProcessSettings: CopyProcessSettingsUseCase,
    private val pasteProcessSettings: PasteProcessSettingsUseCase,
    private val exportObjectMesh: ExportObjectMeshUseCase,
    private val replaceObjectVolume: ReplaceObjectVolumeUseCase,
    private val openSimplify: OpenSimplifyUseCase,
    private val previewSimplify: PreviewSimplifyUseCase,
    private val applySimplifyUseCase: ApplySimplifyUseCase,
    private val replaceAllVolumesUseCase: ReplaceAllVolumesUseCase,
    private val reloadFromDisk: ReloadFromDiskUseCase,
    private val selectPlate: SelectPlateUseCase,
    private val addPlate: AddPlateUseCase,
    private val deletePlate: DeletePlateUseCase,
    private val lockPlate: LockPlateUseCase,
    private val renamePlate: RenamePlateUseCase,
    private val movePlateToFront: MovePlateToFrontUseCase,
    private val plateJobs: PlateJobsUseCase,
    private val setPlateSettings: SetPlateSettingsUseCase,
    private val editLayerHeights: EditLayerHeightsUseCase,
    private val emboss: EmbossUseCase,
    private val textFonts: TextFontsUseCase,
    private val textStyles: TextStylesUseCase,
    private val requestEmboss: RequestEmbossUseCase,
    /** The object list's paint columns and activated rows. */
    private val canvasRequests: CanvasRequestsUseCase,
    private val removeObjectPart: RemoveObjectPartUseCase,
    private val measureFeatures: MeasureUseCase,
    private val brimEarsTool: EditBrimEarsUseCase,
    private val enablePaintedBrim: EnablePaintedBrimUseCase,
    private val takeSnapshot: TakePlateSnapshotUseCase,
    private val placeInAssembly: PlaceInAssemblyUseCase,
    private val assemblySection: AssemblySectionUseCase,
    /** The part menu's Center, Drop and Mirror of a volume, its "Change type" and its Rename. */
    private val volumeMenu: VolumeMenuUseCase,
    private val changeVolumeType: ChangeVolumeTypeUseCase,
    private val renamePlateItem: RenamePlateItemUseCase,
    preferences: AppPreferences,
    private val setPreference: SetPreferenceUseCase,
    private val findValidationSetting: FindValidationSettingUseCase? = null,
    /** MenuFactory::multi_selection_menu()'s items over the selected objects. */
    private val selectionMenu: SelectionMenuUseCase? = null,
    private val exportPlateMeshes: ExportPlateMeshesUseCase? = null,
    private val textureDisplacement: TextureDisplacementUseCase? = null,
    /** The canvas section view the Prepare and Preview pages share. */
    sectionView: SectionViewStore? = null,
    /** _render_section_view_caps(): the cut faces of the plate's objects. */
    private val sectionViewCut: SectionViewCutUseCase? = null,
    /** PrimitiveSizeDialog before a shape is added. */
    private val primitiveSize: PrimitiveSizePrompt? = null,
    /** The IDEX/IQEX mode of the current plate (PLATE_IMEX_MODE_ID). */
    private val plateImexMode: SetPlateImexModeUseCase? = null,
    /** The filament picker of a ghost of the current plate (Plater::on_imex_ghost_click()). */
    private val imexHeadFilament: SetImexHeadFilamentUseCase? = null,
    /** The canvas menu's "X-Ray", which the Preview page's menu shows. */
    xrayView: XrayViewStore? = null,
) : ViewModel() {
    private val plate = observePlate()

    /** The canvas section view shared with Preview, and the assembly view canvas's own. */
    private val sectionViews = sectionView ?: SectionViewStore()
    private val assemblySectionViews = SectionViewStore()

    /** Plater::priv::show_xray, shared with Preview. */
    private val xrayViews = xrayView ?: XrayViewStore()

    /** What the Preferences change on the canvas and the clone dialog. */
    val canvas: StateFlow<CanvasPreferences> = preferences.canvas

    /** An item of the canvas's View menu, which OrcaSlicer.conf keeps. */
    fun setCanvasOption(key: String, value: String) = setPreference(key, value)

    /** A stroke is being painted; the next one waits for the engine to answer. */
    private var painting = false

    /** A stroke began with a touch that was dropped: the next touch sent starts it. */
    private var strokeStarts = false

    /** The rays of the touches dropped since the last one sent, the latest first, which the next one paints along. */
    private var droppedPath: List<PaintRay> = emptyList()

    /** The painting tool closing, which the next one waits for. */
    private var closingPainting: Job? = null

    /**
     * The gap areas the gap fill shows the painting with, null leaving it;
     * a slider sends many, so only the last one waiting is shown.
     */
    private val gapAreas = Channel<Double?>(Channel.CONFLATED)

    /** The planes the cut gizmo asks the engine about, with its connectors; a drag sends many, so only the last one waiting is described. */
    private val cutPlanes = Channel<CutMode>(Channel.CONFLATED)

    /** The cut gizmo as it was left, which it opens with again (the gizmo's members outlive it). */
    private var lastCut: CutMode? = null

    /** ModelObject::cut_connectors of the objects the gizmo left, by their mesh, where they stand from the copy. */
    private val cutConnectors = HashMap<ScenePath, List<CutConnector>>()

    /** A connector is being dragged, its snapshot taken ("Move connector"). */
    private var cutConnectorMoving = false

    /** The "Rotation" slider of the connectors' window is being changed, its snapshot taken. */
    private var editingCutConnectorAngle = false

    /** GLGizmoBase::INV_ZOOM of the 3D view: millimetres per desktop pixel at its target. */
    private var viewPixel = 0.1
    private var openingCut: Job? = null
    private var closingCut: Job? = null

    /**
     * The text and style the text tool's window asks to be embossed; a typist
     * sends many, so only the last one waiting is embossed (the job of
     * GLGizmoEmboss::process() cancels the one before).
     */
    private val textEdits = Channel<TextMode>(Channel.CONFLATED)

    /** StyleManager's styles and the last one loaded, read when the text tool first needs them. */
    private var styleList: TextStyleList? = null

    /**
     * StyleManager's m_style_cache.style_index: the stored style the tool's
     * style comes from, which a new text takes without the window's changes
     * (discard_style_changes()); null for a temporary style.
     */
    private var styleIndex: Int? = null

    /** One change of the text's volume at a time: the window's edits and the renaming of a style. */
    private val textLock = Mutex()

    /** GLGizmoEmboss::m_keep_up: the text's up is kept as it faces the camera; on from the start. */
    private var textKeepUp = true

    /** Translates the names of OrcaSlicer's default text styles (_u8L("NORMAL"), ...). */
    var styleNames: (String) -> String = { it }

    /** The fonts of the phone, by family, which the text tool offers once loaded. */
    private val fontFamilies = MutableStateFlow<List<TextFontFamily>>(emptyList())
    val textFamilies: StateFlow<List<TextFontFamily>> = fontFamilies.asStateFlow()

    /** The height under the finger on the variable layer height bar; null once it let go. */
    private val layerPress = MutableStateFlow<Double?>(null)

    /** The presses on the bar the engine works through, then accept_changes(). */
    private var layerPresses: Job? = null

    /** What each painting tool was left with, which it opens with again, as the desktop gizmos keep it. */
    private val paintingTools = mutableMapOf<PaintKind, PaintingMode>()

    /** The measuring tool's touches and resets, which the engine works through in their order. */
    private val measureCommands = Channel<MeasureCommand>(Channel.UNLIMITED)

    /**
     * The planes of the assembly view's "Section View" the engine cuts the
     * volumes at; a slider sends many, so only the last one waiting is cut.
     */
    private val sectionPlanes = Channel<Pair<Vector3, Double>>(Channel.CONFLATED)
    private var sectionPlane: Pair<Vector3, Double>? = null

    /** The brim ears tool's touches, which the engine works through in their order. */
    private val brimEarsTouches = Channel<BrimEarsTouch>(Channel.UNLIMITED)

    /** The brim ears tool as it was left, whose parameters it opens with again (the gizmo's members outlive it). */
    private var brimEarsLeft: BrimEarsMode? = null

    /** GLGizmoAssembly's m_assembly_mode and m_flip_volume_2, which the gizmo keeps from one opening to the next. */
    private var assemblyMode = AssemblyMode.FACE_FACE
    private var assemblyFlip = false

    /** The selection the tools were refreshed by last (GLGizmosManager::refresh_on_off_state()). */
    private var refreshedTools: ToolActivity? = null
    private val view = MutableStateFlow(PrepareViewState())

    /**
     * GLGizmoSimplify::m_configuration and the slider's static reduction,
     * which the gizmo keeps from one opening to the next; "Show wireframe" too.
     */
    private var simplifyConfig = SimplifyConfig()
    private var simplifyReduction = DEFAULT_REDUCTION
    private var simplifyWireframe = false

    /** What the gizmo asks the engine to work out; a newer request drops the older one (GLGizmoSimplify::process()). */
    private val simplifyRequests = MutableStateFlow<Pair<ObjectPartId, SimplifyConfig>?>(null)

    val state: StateFlow<PrepareUiState> = combine(plate, view, PlateState::toPrepareUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), plate.value.toPrepareUiState(PrepareViewState()))

    /** GLGizmosManager::m_restore_realistic_view_after_paint */
    private var restoreRealisticView = false

    init {
        // GLGizmosManager::open_gizmo(): the support, seam and fuzzy skin painting turn the realistic
        // view off while they are open, and it comes back once no gizmo is open after them.
        viewModelScope.launch {
            view.map { it.painting?.kind ?: it.gizmo ?: it.cut ?: it.simplify }.distinctUntilChanged().collect { gizmo ->
                when {
                    gizmo == null -> if (restoreRealisticView) {
                        setPreference(AppConfigKeys.OPENGL_REALISTIC_MODE, "true")
                        restoreRealisticView = false
                    }
                    gizmo in REALISTIC_OFF_PAINTING -> if (canvas.value.realistic) {
                        restoreRealisticView = true
                        setPreference(AppConfigKeys.OPENGL_REALISTIC_MODE, "false")
                    }
                    else -> restoreRealisticView = false
                }
            }
        }
        // GLGizmosManager::get_current_type(): the plate knows while a tool is open.
        viewModelScope.launch { view.map { it.gizmoOpen }.distinctUntilChanged().collect { setGizmoOpen(it) } }
        // GizmoObjectManipulation::m_coordinates_type stays as the move, rotation and scale windows leave it.
        viewModelScope.launch {
            combine(plate, view, PlateState::windowCoordinates).filterNotNull().distinctUntilChanged().collect { coordinates ->
                view.update { if (it.coordinates == coordinates) it else it.copy(coordinates = coordinates) }
            }
        }
        // GLGizmosManager::refresh_on_off_state() whenever the selection changes.
        viewModelScope.launch { combine(plate, view, PlateState::toolActivity).distinctUntilChanged().collect(::refreshTools) }
        // GLGizmoMeshBoolean::on_save(): the snapshots keep the mesh boolean tool's picks ...
        viewModelScope.launch { view.map { it.meshBooleanPicks() }.distinctUntilChanged().collect { setGizmoOpen.meshBoolean(it) } }
        // ... and on_load() after Undo or Redo opens it again with them, or closes it.
        viewModelScope.launch {
            plate.map { it.gizmoRestores }.distinctUntilChanged().drop(1).collect { restoreMeshBoolean(plate.value.meshBooleanTool) }
        }
        viewModelScope.launch {
            for (asked in cutPlanes) {
                val plane = asked.plane ?: continue
                if (view.value.cut == null) continue
                val groove = asked.groove.takeIf { asked.kind == CutKind.DOVETAIL }
                val parts = asked.partSelection.takeIf { asked.kind == CutKind.PLANAR }
                // reset_cut_by_contours(): the dovetail's parts once nothing is dragged.
                val outcome = cutObject.describe(plane, asked.connectors, asked.snapSpace, asked.snapBulge, groove, preview = groove != null && !asked.shaping, parts = parts)
                if (outcome !is CutPlaneOutcome.Success) continue
                view.update { state ->
                    state.cut?.let {
                        state.copy(
                            cut = it.copy(
                                described = outcome.plane,
                                describedPlane = plane,
                                describedConnectors = asked.connectors,
                                describedGroove = groove,
                                describedParts = parts?.selected,
                            ),
                        )
                    } ?: state
                }
            }
        }
        // GLGizmoEmboss::process(): the latest text and style the window asks
        // for, embossed anew; the volume the engine wrote is the one edited next.
        viewModelScope.launch {
            for (asked in textEdits) {
                textLock.withLock {
                    val open = view.value.text ?: return@withLock
                    if (open.volume != asked.volume || asked.blank || asked.unknownFont) return@withLock
                    view.update { it.copy(text = it.text?.copy(busy = true)) }
                    val edited = emboss.update(asked.volume, asked.text, asked.style)
                    view.update { state ->
                        val now = state.text ?: return@update state
                        state.copy(text = now.copy(volume = edited?.takeIf { now.volume == asked.volume } ?: now.volume, busy = false))
                    }
                }
            }
        }
        // GLGizmoEmboss::data_changed() and on_mouse_change_selection(): the
        // tool follows the selection to another text, and closes on anything else.
        viewModelScope.launch {
            plate.map { it.selectedInstances to it.selectedPart }.distinctUntilChanged().collect {
                if (textLock.isLocked) return@collect
                view.value.text?.takeUnless { it.busy }?.let { open ->
                    val selected = plate.value.selectedEmbossVolume(EmbossKind.TEXT)
                    when {
                        selected == null -> leaveText()
                        selected != open.volume -> openText(selected)
                    }
                }
                view.value.svg?.takeUnless { it.busy }?.let { open ->
                    val selected = plate.value.selectedEmbossVolume(EmbossKind.SVG)
                    when {
                        selected == null -> closeSvg()
                        selected != open.volume -> openSvg(selected)
                    }
                }
            }
        }
        // ObjectList::list_manipulation() of a paint column: the tool of its
        // kind opens on the object the click selected, or closes while it is
        // open; colour painting is not offered in the assembly view.
        viewModelScope.launch {
            plate.map { it.paintingRequest }.distinctUntilChanged().collect { kind ->
                if (kind == null) return@collect
                canvasRequests.paintingTaken()
                // The canvas's state takes the selection the click made first.
                val selected = plate.value.selectedInstance
                withTimeoutOrNull(SELECTION_WAIT_MILLIS) { state.first { it.selectedCopy?.id == selected } } ?: return@collect
                if (kind != PaintKind.COLOR || !view.value.assemblyView) togglePainting(kind)
            }
        }
        // The object list's "Edit text": the tool opens on the volume.
        viewModelScope.launch {
            plate.map { it.embossRequest }.distinctUntilChanged().collect { request ->
                if (request is EmbossRequest.Edit) {
                    requestEmboss.done()
                    when (plate.value.embossKindOf(request.volume)) {
                        EmbossKind.TEXT -> openText(request.volume)
                        EmbossKind.SVG -> openSvg(request.volume)
                        null -> Unit
                    }
                }
            }
        }
        // Plater::priv::reset(): a project started afresh puts the assembly view's
        // explosion ratio back (reset_explosion_ratio()) and its volumes show
        // again; New Project returns to the 3D view (select_view_3D("3D")),
        // which a plate with no place in the assembly view does too.
        viewModelScope.launch {
            plate.map { it.projectResets }.distinctUntilChanged().drop(1).collect {
                view.update {
                    it.copy(
                        explosionRatio = 1.0,
                        assemblyHidden = emptySet(),
                        assemblyView = it.assemblyView && plate.value.hasAssembleView(),
                        assemblySection = null,
                    )
                }
            }
        }
        // The section views as their stores have them, and the cut faces of the plate's
        // objects at the plane the section view puts over them.
        viewModelScope.launch { sectionViews.section.collect { section -> view.update { it.copy(canvasSection = section) } } }
        viewModelScope.launch { assemblySectionViews.section.collect { section -> view.update { it.copy(assemblySectionView = section) } } }
        viewModelScope.launch { xrayViews.shown.collect { shown -> view.update { it.copy(xray = shown) } } }
        viewModelScope.launch {
            combine(state.map { it.canvasSection?.takeIf { section -> !section.assembly }?.plane }, plate.map { it.objects }) { plane, _ -> plane }
                .distinctUntilChanged()
                .collectLatest { plane ->
                    val tool = sectionViewCut ?: return@collectLatest
                    if (plane == null) {
                        tool.clear()
                        view.update { it.copy(canvasSectionCut = null) }
                        return@collectLatest
                    }
                    // A slider sends many planes: the last one is cut once it rests a moment.
                    delay(SECTION_CUT_DELAY_MS)
                    val cut = tool.cut(plane)
                    view.update { it.copy(canvasSectionCut = cut) }
                }
        }
        // ModelObjectsClipper::render_cut(): the engine cuts the volumes at the section's plane.
        viewModelScope.launch {
            for ((normal, offset) in sectionPlanes) {
                val shown = view.value
                if (!shown.assemblyView || !shown.assemblySectionView.active) continue
                // The volumes stand spread already, where the view placed the plane.
                val cut = assemblySection.section(normal, offset, shown.explosionRatio)
                view.update { if (it.assemblyView && it.assemblySectionView.active) it.copy(assemblySection = cut) else it }
            }
        }
        // Plater::priv::selection_changed(): the variable layer height closes once
        // the selection is no object it can edit.
        viewModelScope.launch {
            plate.map { it.layerEditing && it.layerEditingObject() == null }.distinctUntilChanged().collect { lost ->
                if (lost) editLayerHeights.enable(false)
            }
        }
        // Plater::priv::on_action_layersediting(): the bar opens over the other
        // tools of the canvas, which close (GLGizmosManager::reset_all_states()).
        viewModelScope.launch {
            plate.map { it.layerEditing }.distinctUntilChanged().collect { on ->
                if (!on) return@collect
                closeCut()
                closePainting()
                closeEmbossTools()
                openSimplify.close()
                view.update { it.copy(gizmo = null, arrangeOptionsOpen = false) }
            }
        }
        // LayersEditing::select_object(): the engine opens on the object the bar
        // edits, and anew once it changed otherwise than the bar changed it.
        viewModelScope.launch {
            plate.map(editLayerHeights::targetOf).distinctUntilChanged().collectLatest { target ->
                if (target == null) {
                    layerPress.value = null
                    editLayerHeights.end()
                    view.update { it.copy(layerDescription = null, layerCursor = null) }
                    return@collectLatest
                }
                // A page made anew has not seen what the engine opened before it.
                val seen = view.value.layerDescription?.first == target.mesh
                when (val outcome = editLayerHeights.open(target, again = !seen)) {
                    is LayerEditingOutcome.Success -> showLayers(target.mesh, outcome.editing)
                    is LayerEditingOutcome.Failure -> view.update { it.copy(layerDescription = null) }
                    null -> Unit
                }
            }
        }
        // GLGizmoMeasure::data_changed(): while the tool is open the engine
        // measures the selected volumes, registered anew with the selections
        // reset whenever the selection or the plate changes; the tool closes
        // once nothing is selected (GLGizmosManager::refresh_on_off_state()).
        viewModelScope.launch {
            combine(plate, view.map { (it.measure != null) to it.assemblyView }.distinctUntilChanged()) { state, (open, assemblyView) ->
                when {
                    !open -> MeasureChange.Closed
                    state.measuredVolumes().isEmpty() -> MeasureChange.Lost
                    else -> measureFeatures.targetOf(state, assemblyView)?.let(MeasureChange::Open) ?: MeasureChange.Waiting
                }
            }.distinctUntilChanged().collectLatest { change ->
                when (change) {
                    MeasureChange.Closed -> measureFeatures.end()
                    MeasureChange.Lost -> closeMeasure()
                    MeasureChange.Waiting -> Unit
                    is MeasureChange.Open -> when (val outcome = measureFeatures.open(change.target)) {
                        is MeasureOutcome.Success -> showMeasurement(outcome.measurement)
                        is MeasureOutcome.Failure -> closeMeasure()
                        null -> Unit
                    }
                }
            }
        }
        viewModelScope.launch {
            while (true) {
                var command = measureCommands.receive()
                // A finger moving faster than the engine answers: only its latest place is explored.
                while (command is MeasureCommand.Touch && command.touch is MeasureTouch.Explore) {
                    command = measureCommands.tryReceive().getOrNull() ?: break
                }
                val open = view.value.measure ?: continue
                val pointSelection = open.pointSelection
                val assembly = open.assembly
                when (command) {
                    is MeasureCommand.Reset -> (measureFeatures.reset(command.reset) as? MeasureOutcome.Success)?.let { showMeasurement(it.measurement) }
                    is MeasureCommand.Scale -> (measureFeatures.scale(command.ratio) as? MeasureOutcome.Success)?.let { showMeasurement(it.measurement) }
                    is MeasureCommand.Assemble ->
                        (measureFeatures.assemble(command.action, command.values) as? MeasureOutcome.Success)?.let { showMeasurement(it.measurement) }
                    is MeasureCommand.Touch -> when (val touch = command.touch) {
                        is MeasureTouch.Explore ->
                            (measureFeatures.hover(touch.ray(pointSelection, assembly)) as? MeasureHoverOutcome.Success)?.let { showMeasureHover(it.hover) }
                        // on_mouse() for a left press, and the finger is gone: nothing is under it any more.
                        is MeasureTouch.Select ->
                            (measureFeatures.select(touch.ray(pointSelection, assembly)) as? MeasureOutcome.Success)?.let { showMeasurement(it.measurement) }
                        MeasureTouch.Leave -> view.update { state -> state.measure?.let { state.copy(measure = it.copy(hover = null)) } ?: state }
                    }
                }
            }
        }
        // ObjectList::fix_cut_selection(): while the scale gizmo is open, a part of a
        // cut in the selection takes every part of that cut with it, whatever
        // changed the selection or opened the gizmo.
        viewModelScope.launch {
            combine(
                plate.map { it.selectedInstances to it.selectedPart }.distinctUntilChanged(),
                view.map { it.gizmo }.distinctUntilChanged(),
            ) { _, gizmo -> gizmo }.collect { gizmo -> if (gizmo == PlateGizmo.SCALE) selectPlateObject.withCutParts() }
        }
        // GLGizmoBrimEars: the engine keeps the first layer of the copy the tool
        // is open on, sliced anew once the copy changed otherwise than by its
        // ears; the tool closes once the selection is another
        // (EVT_GLCANVAS_RESETGIZMOS of on_render()).
        viewModelScope.launch {
            combine(plate, view.map { it.brimEars?.copy }.distinctUntilChanged()) { state, copy ->
                when {
                    copy == null -> BrimEarsChange.Closed
                    brimEarsTool.copyOf(state) != copy -> BrimEarsChange.Lost
                    else -> brimEarsTool.targetOf(state, copy)?.let(BrimEarsChange::Open) ?: BrimEarsChange.Waiting
                }
            }.distinctUntilChanged().collectLatest { change ->
                when (change) {
                    BrimEarsChange.Closed -> brimEarsTool.end()
                    BrimEarsChange.Lost -> closeBrimEars()
                    BrimEarsChange.Waiting -> Unit
                    is BrimEarsChange.Open -> when (val outcome = brimEarsTool.open(change.target)) {
                        is BrimEarsOutcome.Success -> view.update { state ->
                            state.brimEars?.let { mode ->
                                state.copy(
                                    // m_detection_radius stays as it was left; its slider and box keep to the object's maximum.
                                    brimEars = mode.copy(setup = outcome.setup, headRadius = mode.headRadius ?: outcome.setup.defaultHeadRadius),
                                )
                            } ?: state
                        }
                        is BrimEarsOutcome.Failure -> closeBrimEars()
                        null -> Unit
                    }
                }
            }
        }
        // find_single() whenever the ears change: the ones that touch nothing.
        viewModelScope.launch {
            combine(plate, view) { state, current -> current.brimEars?.takeIf { it.setup != null }?.let { mode -> brimEarsOf(state, mode) } }
                .distinctUntilChanged()
                .collectLatest { points ->
                    if (points == null) return@collectLatest
                    val invalid = brimEarsTool.invalid(points).toSet()
                    view.update { state -> state.brimEars?.let { state.copy(brimEars = it.copy(invalid = invalid)) } ?: state }
                }
        }
        viewModelScope.launch {
            while (true) {
                var touch = brimEarsTouches.receive()
                // A finger faster than the engine: only its latest place is explored, and a dragged ear goes to the last.
                while (true) {
                    val next = brimEarsTouches.tryReceive().getOrNull() ?: break
                    if (touch !is BrimEarsTouch.Explore && !(touch is BrimEarsTouch.Drag && next is BrimEarsTouch.Drag)) handleBrimEarsTouch(touch)
                    touch = next
                }
                handleBrimEarsTouch(touch)
            }
        }
        viewModelScope.launch {
            for (area in gapAreas) {
                if (view.value.painting != null) paintObject.setGapFill(area).also(::showStrokes)
            }
        }
        // GLGizmoFuzzySkin warns while fuzzy skin is disabled for the object it
        // paints, as the object's settings and the process preset have it now.
        viewModelScope.launch {
            val fuzzySkinPainting = view.map { it.painting?.takeIf { mode -> mode.kind == PaintKind.FUZZY_SKIN }?.mesh }.distinctUntilChanged()
            combine(plate, fuzzySkinPainting) { state, mesh -> mesh?.let { FuzzySkinSettings.of(state, it) } }
                .distinctUntilChanged()
                .collectLatest { settings ->
                    val disabled = settings != null && paintObject.fuzzySkinDisabled(settings.mesh)
                    view.update { state ->
                        state.painting?.takeIf { it.kind == PaintKind.FUZZY_SKIN }?.let { state.copy(painting = it.copy(fuzzySkinDisabled = disabled)) } ?: state
                    }
                }
        }
        // "Simplify Model" opens the gizmo from the canvas and from the object
        // list; it closes once the plate no longer has the volume.
        viewModelScope.launch {
            plate.map { state -> state.simplifyTarget?.takeIf { target -> state.objects.any { it.mesh == target.mesh } } to state.simplifyTarget }
                .distinctUntilChanged()
                .collect { (target, requested) ->
                    when {
                        requested != null && target == null -> openSimplify.close()
                        target == null -> endSimplify()
                        view.value.simplify?.volume != target -> startSimplify(target)
                    }
                }
        }
        viewModelScope.launch {
            simplifyRequests.collectLatest { request ->
                val (volume, config) = request ?: return@collectLatest
                view.update { it.copy(simplify = it.simplify?.copy(running = true)) }
                val preview = previewSimplify(volume, config)
                val mode = view.value.simplify
                if (preview == null || mode == null || mode.volume != volume) {
                    preview?.let(previewSimplify::discard)
                    view.update { it.copy(simplify = it.simplify?.copy(running = false)) }
                    return@collectLatest
                }
                mode.preview?.let(previewSimplify::discard)
                view.update { it.copy(simplify = mode.shown(preview)) }
            }
        }
        // The objects a load or an edit added come selected; the rotation
        // window then starts from the one the tools work on.
        viewModelScope.launch {
            var known: Set<ScenePath>? = null
            plate.collect { state ->
                val added = known?.let { before -> state.objects.any { it.mesh !in before } } ?: false
                known = state.objects.mapTo(HashSet(), PlateObject::mesh)
                if (added) view.update { it.copy(rotationStart = state.selectedCopy?.inspection?.placement) }
            }
        }
        // Selection::add_instance() and the like replace the selection: copies the
        // list, a load or an edit selected take it off the wipe tower.
        viewModelScope.launch {
            plate.map { it.selectedInstances }.distinctUntilChanged().collect { copies ->
                if (copies.isNotEmpty()) view.update { if (it.wipeTowerSelected) it.copy(wipeTowerSelected = false) else it }
            }
        }
        // GLGizmoRotate3D::data_changed(): another volume selected starts the rotation window from where it stands.
        viewModelScope.launch {
            combine(plate, view) { plate, view -> plate.selectedVolume(view) }
                .distinctUntilChanged { old, new -> old?.index == new?.index }
                .collect { volume -> view.update { it.copy(volumeRotationStart = volume?.matrix) } }
        }
        // Selection::get_bounding_sphere() and the boxes of a volume selected alone, which the rotation and the scale
        // gizmo work with, and its size, volume and triangles, which the info notification shows (Plater::show_object_info()).
        viewModelScope.launch {
            combine(plate, view) { plate, view ->
                val volume = plate.selectedVolume(view)
                val target = plate.selected
                val copy = plate.selectedCopy
                val profiles = plate.profiles
                if (volume == null || target == null || copy == null || profiles == null) null else VolumeKey(volume.index, target, copy, profiles)
            }
                .distinctUntilChanged()
                .collectLatest { key ->
                    view.update { view -> view.copy(volumeDescription = view.volumeDescription?.takeIf { key != null && it.index == key.index }) }
                    if (key == null) return@collectLatest
                    val outcome = describeVolume(key.plateObject, key.instance, key.index.volume, key.profiles)
                    if (outcome is VolumeDescriptionOutcome.Success) view.update { it.copy(volumeDescription = DescribedVolume(key.index, outcome.description)) }
                }
        }
        // GLGizmoFlatten::is_plane_update_necessary(): the faces follow the object and its scale.
        viewModelScope.launch {
            combine(plate, view) { plate, view ->
                val target = plate.selected?.takeIf { view.gizmo == PlateGizmo.LAY_ON_FACE }
                val copy = plate.selectedCopy
                val profiles = plate.profiles
                if (target == null || copy == null || profiles == null) {
                    null
                } else {
                    FlatteningKey(target, copy, profiles, copy.inspection.dimensions, copy.inspection.unscaledDimensions)
                }
            }
                .distinctUntilChanged { old, new -> old?.sameFaces(new) ?: (new == null) }
                .collectLatest { key ->
                    view.update { it.copy(flatteningPlanes = emptyList()) }
                    if (key == null) return@collectLatest
                    val outcome = describeFlatteningPlanes(key.plateObject, key.instance, key.profiles)
                    if (outcome is FlatteningPlanesOutcome.Success) view.update { it.copy(flatteningPlanes = outcome.planes) }
                }
        }
    }

    /** What a volume's description depends on: the volume, its object and copy as they stand, and the presets. */
    private data class VolumeKey(
        val index: VolumeIndex,
        val plateObject: PlateObject,
        val instance: PlateInstance,
        val profiles: SlicingProfileSelection,
    )

    private class FlatteningKey(
        val plateObject: PlateObject,
        val instance: PlateInstance,
        val profiles: SlicingProfileSelection,
        val dimensions: ModelDimensions,
        val unscaledDimensions: ModelDimensions,
    ) {
        fun sameFaces(other: FlatteningKey?) = other != null && other.plateObject.mesh == plateObject.mesh &&
            other.dimensions == dimensions && other.unscaledDimensions == unscaledDimensions && other.profiles == profiles
    }

    /** The documents the user picked at once (Plater::add_file()). */
    fun addModels(references: List<String>) = openFiles.addModels(references.map(::ExternalDocumentReference))

    /** "Import Zip Archive": Plater::import_zip_archive() of the archive the user picked. */
    fun importZip(reference: String) = openFiles.importZip(ExternalDocumentReference(reference))

    /**
     * PlaterDropTarget::OnDropFiles() on the 3D view, which leaves the
     * assembly view: one SVG alone becomes a part where it landed on the copy
     * at [copy] ([hit]), or an object at [bedPoint] off the objects
     * (emboss_svg(), GLGizmoSVG::create_volume()); other files load as
     * load_files() loads them.
     */
    fun dropFiles(documents: List<String>, copy: Int?, hit: SurfaceHit?, bedPoint: Point2?) {
        val references = documents.map(::ExternalDocumentReference)
        returnFromAssemblyView()
        viewModelScope.launch {
            if (openFiles.isSingleSvg(references)) {
                chooseSvg(copy, VolumeType.PART, hit, bedPoint)
                svgPicked(documents.single())
            } else {
                openFiles.open(references)
            }
        }
    }

    fun addCalibrationCube() = addCalibrationCubeToPlate()

    /** The setting a validation notification's "Jump to" opens, for the page to show. */
    private val settingJumps = Channel<SearchOption>(Channel.CONFLATED)
    val settingToOpen: Flow<SearchOption> = settingJumps.receiveAsFlow()

    /**
     * "Jump to" of a validation notification: the object or the copy it is
     * about is selected (ObjectList::select_items()), and the setting it names
     * opens on its tab (Sidebar::jump_to_option()).
     */
    fun jumpTo(notice: ValidationNotice) {
        notice.target?.let { selectPlateObject(it) }
        val find = findValidationSetting ?: return
        if (notice.option.isEmpty()) return
        viewModelScope.launch { find(notice.option)?.let { settingJumps.trySend(it) } }
    }

    /** "Jump to" of a slicing error (push_slicing_error_notification()): the objects it names are selected. */
    fun jumpToObjects(meshes: List<ScenePath>) = selectPlateObject.objects(meshes)

    /** Clearing the selection closes the gizmo, as GLGizmosManager does when it is no longer activable. */
    fun selectObject(index: Int?) {
        // The wipe tower is no object of the plate: picking it takes the
        // selection off the objects, as the desktop canvas does.
        if (index == WIPE_TOWER_INDEX) {
            view.update { it.copy(wipeTowerSelected = true) }
            select(null, null)
            return
        }
        view.update { if (it.wipeTowerSelected) it.copy(wipeTowerSelected = false) else it }
        val copy = index?.let { state.value.sceneCopies.getOrNull(it) }
        select(copy?.id, copy?.instance?.inspection)
    }

    /** A Ctrl click of the selection mode on the copy at [index]: it joins the selection, or leaves it. */
    fun toggleSelected(index: Int) {
        val copy = state.value.sceneCopies.getOrNull(index) ?: return
        view.update { if (it.wipeTowerSelected) it.copy(wipeTowerSelected = false) else it }
        selectPlateObject(copy.id, add = true)
    }

    /** The selection mode's rectangle let go: the copies at [indexes] join the selection. */
    fun addToSelection(indexes: Set<Int>) {
        val copies = indexes.mapNotNullTo(LinkedHashSet()) { state.value.sceneCopies.getOrNull(it)?.id }
        if (copies.isEmpty()) return
        view.update { if (it.wipeTowerSelected) it.copy(wipeTowerSelected = false) else it }
        selectPlateObject.add(copies)
    }

    /** GLCanvas3D::WipeTowerInfo::apply_wipe_tower(): the tower was dragged across the plate. */
    fun moveWipeTower(x: Double, y: Double) = moveTower(x, y)

    /** A tap on a plate or its number: it becomes the current plate. */
    fun selectPlate(index: Int) = selectPlate.invoke(index)

    /** The toolbar's "Add plate". */
    fun addPlate() = addPlate.invoke()

    /** The plate's "Remove current plate (if not last one)". */
    fun deletePlate(index: Int) = deletePlate.invoke(index)

    /** The plate's lock icon. */
    fun lockPlate(index: Int) = lockPlate.invoke(index)

    /** PlateNameEditDialog's OK. */
    fun renamePlate(index: Int, name: String) = renamePlate.invoke(index, name)

    /** The plate's "Move plate to the front". */
    fun movePlateToFront(index: Int) = movePlateToFront.invoke(index)

    /** The plate's "Auto orient objects on current plate" and "Arrange objects on current plate". */
    fun orientPlate(index: Int) = plateJobs.orient(index)

    fun arrangePlate(index: Int) = plateJobs.arrange(index)

    /** PlateSettingsDialog's OK for the current plate. */
    fun setPlateSettings(choice: PlateSettingsChoice, vaseSettingsAgreed: Boolean) = setPlateSettings.invoke(choice, vaseSettingsAgreed)

    /** PlateSettingsDialog closed without OK. */
    fun cancelPlateSettings() = setPlateSettings.cancel()

    /** The current plate's IDEX/IQEX mode, as the plate settings sheet chose it. */
    fun setPlateImexMode(mode: String) {
        plateImexMode?.invoke(mode)
    }

    /** A tap on the plate's IDEX/IQEX mode icon: the next mode of the plate at [index], once it is current. */
    fun cycleImexMode(index: Int) {
        selectPlate(index)
        plateImexMode?.cycle(index)
    }

    /** IMEXFilamentPickerPopover's choice for a ghost: the current plate's physical [head] prints filament [slot] (from 1). */
    fun setImexHeadFilament(head: Int, slot: Int) {
        imexHeadFilament?.invoke(head, slot)
    }

    /**
     * The painting gizmos (GLGizmoPainterBase): the tool of [kind] opens on
     * the selected object, paints while a finger moves over it, and keeps the
     * paint when it closes; the tool of another kind closes first, as
     * GLGizmosManager opens one gizmo at a time. A stroke is dropped while the
     * engine is still painting the one before, so a fast finger does not pile
     * up work.
     */
    fun togglePainting(kind: PaintKind = PaintKind.COLOR) {
        // open_gizmo(): a tool the selection can't take does not open.
        if (view.value.painting?.kind != kind && !(if (kind == PaintKind.COLOR) state.value.canPaint else state.value.canPaintFacets)) return
        closeCut()
        closeMeshBoolean()
        closeEmbossTools()
        editLayerHeights.enable(false)
        val open = view.value.painting
        if (open != null) {
            closePainting()
            if (open.kind == kind) return
        }
        val copy = state.value.selectedCopy ?: return
        val mesh = copy.plateObject.mesh
        // GLGizmoPainterBase paints the selected copy, in the assembly view where it stands there.
        val placement = PaintPlacement(copy.id.instance, view.value.assemblyView, view.value.explosionRatio)
        openSimplify.close()
        // GLGizmoFdmSupports::on_render_input_window() of a tool just opened (m_support_threshold_angle
        // is -1): the highlight starts from the auto supports' threshold angle; the others' stays at 0.
        val highlight = if (kind == PaintKind.SUPPORTS) plate.value.supportThresholdAngle(copy.plateObject).toDouble() else 0.0
        val texture = if (kind == PaintKind.TEXTURE_DISPLACEMENT) TextureToolMode() else null
        val mode = paintingTools[kind]?.copy(mesh = mesh, painted = false, canUndo = false, canRedo = false, highlightAngle = highlight, texture = texture)
            ?: PaintingMode(mesh = mesh, kind = kind, highlightAngle = highlight, texture = texture)
        view.update { it.copy(painting = mode, gizmo = null) }
        val closing = closingPainting
        viewModelScope.launch {
            closing?.join()
            if (kind == PaintKind.TEXTURE_DISPLACEMENT) return@launch openTexture(mesh, placement)
            paintObject.begin(mesh, kind, placement = placement).also(::showStrokes)
            if (mode.tool == PaintTool.GAP_FILL) paintObject.setGapFill(mode.gapArea).also(::showStrokes)
        }
    }

    /** The object menu's "Simplify Model" over the copy at [index] (ObjectList::simplify). */
    fun simplifyAt(index: Int) = copyAt(index)?.let { openSimplify.ofObject(it, wholeObject = false) }

    /** check_gizmos_closed_except(): the gizmo opens once no other tool of the canvas is. */
    private fun startSimplify(volume: ObjectPartId) {
        val current = view.value
        if (current.copy(simplify = null).gizmoOpen) {
            openSimplify.refuse()
            return
        }
        current.simplify?.preview?.let(previewSimplify::discard)
        closeEmbossTools()
        // A gizmo running closes the variable layer height (_deactivate_layersediting_menu()).
        editLayerHeights.enable(false)
        // A volume selected anew: half the triangles taken away, and the detail level kept.
        val config = simplifyConfig.copy(decimateRatio = DEFAULT_DECIMATE_RATIO, wantedCount = -1)
        view.update { it.copy(simplify = SimplifyMode(volume, config, simplifyReduction, simplifyWireframe), arrangeOptionsOpen = false) }
        simplifyRequests.value = volume to config
    }

    private fun endSimplify() {
        val mode = view.value.simplify ?: return
        simplifyConfig = mode.config
        simplifyReduction = mode.reduction
        simplifyWireframe = mode.wireframe
        simplifyRequests.value = null
        mode.preview?.let(previewSimplify::discard)
        view.update { it.copy(simplify = null) }
    }

    /** The radio buttons: the detail level, or the decimate ratio. */
    fun setSimplifyUseCount(useCount: Boolean) = updateSimplify { it.copy(config = it.config.copy(useCount = useCount)) }

    /** The detail level's step slider: the largest error a collapsed edge may have. */
    fun setSimplifyReduction(reduction: Int) = updateSimplify { mode ->
        val level = reduction.coerceIn(0, MAX_ERRORS.lastIndex)
        mode.copy(reduction = level, config = mode.config.copy(maxError = MAX_ERRORS[level]))
    }

    /** The decimate ratio's slider and field: the share of the triangles taken away. */
    fun setSimplifyDecimateRatio(ratio: Float) = updateSimplify { mode ->
        val clamped = when {
            ratio < 0f -> 0.01f
            ratio > 100f -> 100f
            else -> ratio
        }
        val original = mode.preview?.original ?: return@updateSimplify mode.copy(config = mode.config.copy(decimateRatio = clamped, wantedCount = -1))
        mode.copy(config = mode.config.copy(decimateRatio = clamped).withCountByRatio(original))
    }

    fun setSimplifyWireframe(wireframe: Boolean) {
        view.update { it.copy(simplify = it.simplify?.copy(wireframe = wireframe)) }
    }

    /** Apply: the volume takes the mesh the gizmo shows. */
    fun applySimplify() {
        val mode = view.value.simplify?.takeIf { it.canApply } ?: return
        applySimplifyUseCase(mode.volume, mode.config)
    }

    /** Cancel (GLGizmoSimplify::close()). */
    fun closeSimplify() = openSimplify.close()

    override fun onCleared() {
        // The gizmo's mesh file goes with the screen that showed it.
        view.value.simplify?.preview?.let(previewSimplify::discard)
        // The tools' stacks go with the screen: the main stack is the active one again.
        if (view.value.brimEars != null) brimEarsTool.leave()
        measureFeatures.leave()
        setGizmoOpen(false)
    }

    /** A change of the configuration: the engine works the mesh out again. */
    private fun updateSimplify(change: (SimplifyMode) -> SimplifyMode) {
        val mode = view.value.simplify ?: return
        val changed = change(mode)
        view.update { it.copy(simplify = changed) }
        if (changed.config.request() != mode.config.request()) simplifyRequests.value = changed.volume to changed.config
    }

    fun closePainting() {
        val open = view.value.painting ?: return
        // ObjectClipper::on_release(): the section goes with the tool; GLGizmoMmuSegmentation::on_set_state()
        // leaves the gap fill for the circle.
        val tool = if (open.kind == PaintKind.COLOR && open.tool == PaintTool.GAP_FILL) PaintTool.CIRCLE else open.tool
        paintingTools[open.kind] = open.copy(tool = tool, sectionPlane = null, section = null)
        paintingSectionJob?.cancel()
        paintingSection.clear()
        view.update { it.copy(painting = null) }
        // The texture tool's view or bake stops with it.
        if (open.kind == PaintKind.TEXTURE_DISPLACEMENT) textureDisplacement?.cancel()
        val textureJob = textureJob
        closingPainting = viewModelScope.launch {
            textureJob?.join()
            paintObject.end()
        }
    }

    private var paintingSectionJob: Job? = null

    /** The ratio of the section view of the canvas that shows, which the tools' clippers follow. */
    private fun sectionRatio(): Double = view.value.let { if (it.assemblyView) it.assemblySectionView else it.canvasSection }.ratio

    /** set_section_view_ratio() of the canvas that shows. */
    fun setSectionRatio(ratio: Double) {
        if (view.value.assemblyView) assemblySectionViews.setRatio(ratio) else sectionViews.setRatio(ratio)
    }

    /** toggle_section_view() of the canvas that shows. */
    fun toggleSection() {
        if (view.value.assemblyView) assemblySectionViews.toggle() else sectionViews.toggle()
    }

    /** "Set viewing angle" of the canvas that shows. */
    fun alignSectionToCamera() {
        if (view.value.assemblyView) assemblySectionViews.alignToCamera() else sectionViews.alignToCamera()
    }

    /** The 3D view aimed the section along its camera. */
    fun sectionAimed(normal: Vector3) {
        if (view.value.assemblyView) assemblySectionViews.aimed(normal) else sectionViews.aimed(normal)
    }

    /** The canvas menu's "X-Ray" (Plater::toggle_show_xray()). */
    fun toggleXray() = xrayViews.toggle()

    /**
     * The 3D view placed the section's plane: strokes keep to its near side
     * while the section is past 0, and the engine cuts the copy there. With
     * the brim ears tool open, it is that tool's section.
     */
    fun setPaintingSectionPlane(normal: Vector3, offset: Double) {
        val plane = ClippingPlane(normal, offset)
        if (view.value.painting == null) return setBrimEarsSectionPlane(plane)
        view.update { state -> state.painting?.let { state.copy(painting = it.copy(sectionPlane = plane)) } ?: state }
        paintingSectionJob?.cancel()
        if (view.value.painting == null) return
        if (sectionRatio() <= 0.0) {
            paintingSection.clear()
            view.update { state -> state.painting?.let { state.copy(painting = it.copy(section = null)) } ?: state }
            return
        }
        val copy = state.value.selectedCopy?.id ?: return
        paintingSectionJob = viewModelScope.launch {
            val cut = paintingSection.section(copy, plane)
            view.update { state -> state.painting?.takeIf { it.sectionPlane == plane }?.let { state.copy(painting = it.copy(section = cut)) } ?: state }
        }
    }

    /** The state the finger paints: a filament, enforcing or blocking, or the eraser ([PaintState.NONE]). */
    fun paintWith(state: Int) {
        view.update { view -> view.painting?.let { view.copy(painting = it.copy(state = state)) } ?: view }
    }

    fun setFillAngle(angle: Double) {
        view.update { state -> state.painting?.let { state.copy(painting = it.copy(fillAngle = angle)) } ?: state }
    }

    /** "Erase all" of the painting tool, which its Undo brings back. */
    fun clearPainting() {
        if (view.value.painting == null) return
        viewModelScope.launch { paintObject.clear().also(::showStrokes) }
    }

    fun setBrushRadius(radius: Double) {
        view.update { state -> state.painting?.let { state.copy(painting = it.copy(radius = radius)) } ?: state }
    }

    /**
     * GLGizmoFdmSupports::tool_changed(): the gap fill shows the painting as
     * it would leave it while it is chosen (the selectors' filter state).
     */
    fun setPaintTool(tool: PaintTool) {
        val before = view.value.painting ?: return
        view.update { state -> state.painting?.let { state.copy(painting = it.copy(tool = tool)) } ?: state }
        when {
            tool == PaintTool.GAP_FILL && before.tool != PaintTool.GAP_FILL -> gapAreas.trySend(before.gapArea)
            tool != PaintTool.GAP_FILL && before.tool == PaintTool.GAP_FILL -> gapAreas.trySend(null)
        }
    }

    /** "Gap area" of the gap fill, which the painting shows the gap fill with at once. */
    fun setGapArea(area: Double) {
        val mode = view.value.painting ?: return
        view.update { state -> state.painting?.let { state.copy(painting = it.copy(gapArea = area)) } ?: state }
        if (mode.tool == PaintTool.GAP_FILL) gapAreas.trySend(area)
    }

    /** "Perform" of the gap fill, which the tool's Undo brings back. */
    fun fillGaps() {
        if (view.value.painting?.tool != PaintTool.GAP_FILL) return
        viewModelScope.launch { paintObject.fillGaps().also(::showStrokes) }
    }

    /**
     * The toolbar's Cut (GLGizmoCut3D): the gizmo opens on the selected copy,
     * the other tools closing first, or closes. Its plane starts at the centre
     * of the copy's bounding box, not rotated, unless the gizmo was left on
     * that very box (update_bb()); "After cut" stays as it was left.
     */
    fun toggleCut() {
        if (view.value.cut != null) return closeCut()
        val state = state.value
        val copy = state.sceneCopies.getOrNull(state.selectedObject ?: -1) ?: return
        if (!state.canCut) return
        closePainting()
        closeMeshBoolean()
        openSimplify.close()
        closeEmbossTools()
        editLayerHeights.enable(false)
        val left = lastCut
        val placement = copy.instance.inspection.placement.columns
        val mode = CutMode(
            mesh = copy.id.mesh,
            instance = copy.id.instance,
            instanceOffset = Vector3(placement[12], placement[13], placement[14]),
            keepUpper = left?.keepUpper ?: true,
            keepLower = left?.keepLower ?: true,
            keepAsParts = left?.keepAsParts ?: false,
            placeOnCutUpper = left?.placeOnCutUpper ?: true,
            placeOnCutLower = left?.placeOnCutLower ?: false,
            flipUpper = left?.flipUpper ?: false,
            flipLower = left?.flipLower ?: false,
        )
        view.update { it.copy(cut = mode, gizmo = null, arrangeOptionsOpen = false) }
        val closing = closingCut
        openingCut = viewModelScope.launch {
            closing?.join()
            val outcome = cutObject.begin(mode.mesh, mode.instance)
            if (outcome !is CutObjectOutcome.Success) {
                view.update { state -> if (state.cut?.mesh == mode.mesh) state.copy(cut = null) else state }
                return@launch
            }
            val kept = left?.takeIf { it.mesh == mode.mesh && it.instance == mode.instance && it.boundsMin == outcome.min && it.boundsMax == outcome.max }
            // ModelObject::cut_connectors: the object keeps its connectors while the gizmo is closed, where
            // they stand from its copy (CutConnector::pos with the instance's offset).
            val connectors = cutConnectors[mode.mesh].orEmpty().map { connector ->
                val at = connector.position
                connector.copy(position = Vector3(at.x + mode.instanceOffset.x, at.y + mode.instanceOffset.y, at.z + mode.instanceOffset.z))
            }
            // update_bb(): a new box gives the grooves their first size, half the
            // mean grabber size (32 desktop pixels) deep and four times as wide.
            val depth = maxOf(1.0, 0.5 * 32.0 * viewPixel)
            val grooveInit = CutGroove(depth = depth, width = 4.0 * depth, flapsAngle = Math.PI / 3.0, angle = 0.0)
            val groove = kept?.groove ?: (left?.groove ?: CutGroove()).copy(
                depth = grooveInit.depth,
                width = grooveInit.width,
                flapsAngle = grooveInit.flapsAngle,
                angle = grooveInit.angle,
            )
            val bounds = mode.copy(
                boundsMin = outcome.min,
                boundsMax = outcome.max,
                // update_bb(): a new box of an object with connectors takes the planar cut.
                kind = if (kept == null && connectors.isNotEmpty()) CutKind.PLANAR else left?.kind ?: CutKind.PLANAR,
                groove = groove,
                grooveInit = kept?.grooveInit ?: grooveInit,
            )
            val plane = kept?.plane ?: CutPlanes.at(bounds.boundsCenter ?: return@launch)
            val opened = bounds.copy(
                plane = plane,
                archivedPlane = plane,
                // update_clipper(): put_connectors_on_cut_plane().
                connectors = onPlane(connectors, plane),
                // on_set_state(): m_connectors_editing = !m_selected.empty(), which update_bb() of a new box
                // sized to the object's connectors and the gizmo's closing cleared otherwise.
                editingConnectors = kept == null && connectors.isNotEmpty(),
                // The gizmo keeps what its connectors' window adds, and the snaps' proportions, from one opening to the next.
                connectorSettings = left?.connectorSettings?.validated() ?: CutConnectorSettings(),
                snapSpace = left?.snapSpace ?: CutMode.SNAP_SPACE,
                snapBulge = left?.snapBulge ?: CutMode.SNAP_BULGE,
            )
            view.update { state -> if (state.cut?.mesh == mode.mesh && state.cut.instance == mode.instance) state.copy(cut = opened) else state }
            cutPlanes.trySend(opened)
        }
    }

    /** "Cancel" (reset_all_gizmos()): the gizmo closes, and the engine lets its object go. */
    fun closeCut() {
        val open = view.value.cut ?: return
        cutConnectorMoving = false
        editingCutConnectorAngle = false
        if (open.plane != null) {
            lastCut = open
            cutConnectors[open.mesh] = open.connectors.map { connector ->
                val at = connector.position
                connector.copy(position = Vector3(at.x - open.instanceOffset.x, at.y - open.instanceOffset.y, at.z - open.instanceOffset.z))
            }
        }
        view.update { it.copy(cut = null) }
        val opening = openingCut
        closingCut = viewModelScope.launch {
            opening?.join()
            cutObject.end()
        }
    }

    /**
     * The plane a grabber of the 3D view moved or turned the cut to
     * (on_dragging()); the plane keeps within reach of the object as
     * set_center_pos() keeps it. [finished] once the finger let go, which takes
     * the gizmo's snapshot ("Move cut plane", "Rotate cut plane") of the plane
     * as the drag found it (on_stop_dragging()).
     */
    fun setCutPlane(plane: Transform3, finished: Boolean) {
        val mode = view.value.cut ?: return
        val current = mode.plane ?: return
        val placed = if (CutPlanes.sameRotation(plane, current)) movedCut(mode, CutPlanes.center(plane)) ?: current else plane
        updateCut(snapshot = finished, archive = finished) { it.copy(plane = placed, shaping = !finished) }
    }

    /** A tap on the plane outside the section: flip_cut_plane(), which turns the pieces over too (turn_over_selection()). */
    fun flipCutPlane() {
        val plane = view.value.cut?.plane ?: return
        updateCut(snapshot = true) { it.copy(plane = CutPlanes.flipped(plane), parts = it.parts?.map { part -> part.copy(upper = !part.upper) }) }
    }

    /**
     * A long press on the object (a right click, GLGizmoCut3D::on_mouse()): the
     * object is split into its pieces at the plane the first time
     * (process_contours()), and the piece the finger's ray from [origin] along
     * [direction] meets first goes to the other part.
     */
    fun selectCutPart(origin: Vector3, direction: Vector3) {
        val mode = view.value.cut?.takeIf { it.kind == CutKind.PLANAR && !it.editingConnectors } ?: return
        val plane = mode.plane ?: return
        val selection = mode.partSelection ?: CutPartSelection(plane, emptyList())
        viewModelScope.launch {
            val outcome = cutObject.selectPart(selection, origin, direction)
            if (outcome !is CutPartsOutcome.Success) return@launch
            // The plane moved meanwhile: its pieces are gone with it.
            updateCut(snapshot = false) { cut ->
                if (cut.plane != plane || cut.kind != CutKind.PLANAR) cut else cut.copy(parts = outcome.parts, partsPlane = selection.plane, keepAsParts = false)
            }
        }
    }

    /** "Draw cut line" (Shift + drag on the desktop): the next drag of a finger draws it. */
    fun setCutLineDrawing(drawing: Boolean) = updateCut(snapshot = false) { it.copy(drawingLine = drawing) }

    /**
     * process_cut_line(): a finger draws the line and, once it lets go, the
     * plane is laid across it ("Cut by line") where its centre still lies in
     * the object's box; drawing it takes the pieces away and holds the
     * dovetail's parts back (m_groove_editing).
     */
    fun cutLineEvent(event: CutLineEvent) {
        val mode = view.value.cut ?: return
        when (event) {
            CutLineEvent.Start -> updateCut(snapshot = false) { it.copy(parts = null, partsPlane = null, shaping = it.kind == CutKind.DOVETAIL) }
            is CutLineEvent.Drawn -> {
                val boundsCenter = mode.boundsCenter
                val candidate = boundsCenter?.let { CutPlanes.byLine(event.start, event.end, event.direction, it) }
                if (candidate == null) {
                    updateCut(snapshot = false) { it.copy(drawingLine = false, shaping = false) }
                    return
                }
                viewModelScope.launch {
                    val outcome = cutObject.describe(candidate, emptyList(), mode.snapSpace, mode.snapBulge)
                    val fits = outcome is CutPlaneOutcome.Success &&
                        CutPlanes.lineCutFits(candidate, mode.instanceOffset, outcome.plane.min, outcome.plane.max)
                    updateCut(snapshot = fits) { cut ->
                        val done = cut.copy(drawingLine = false, shaping = false)
                        if (fits) done.copy(plane = candidate) else done
                    }
                }
            }
        }
    }

    /** "Cut position": the height of the plane's centre (render_move_center_input(Z)). */
    fun setCutPosition(z: Double) {
        val mode = view.value.cut ?: return
        val plane = mode.plane ?: return
        val center = CutPlanes.center(plane)
        val moved = movedCut(mode, Vector3(center.x, center.y, z)) ?: return
        updateCut(snapshot = true) { it.copy(plane = moved) }
    }

    /** GLGizmoCut3D::shift_cut(): Up and Down move the plane by [delta] millimetres along its normal, as one step of Undo. */
    fun shiftCutPlane(delta: Double) {
        val mode = view.value.cut ?: return
        val plane = mode.plane ?: return
        val center = CutPlanes.center(plane)
        val normal = CutPlanes.normal(plane)
        val moved = movedCut(mode, Vector3(center.x + normal.x * delta, center.y + normal.y * delta, center.z + normal.z * delta)) ?: return
        updateCut(snapshot = true) { it.copy(plane = moved) }
    }

    /** "Reset cutting plane": reset_cut_plane(). */
    fun resetCutPlane() {
        val center = view.value.cut?.boundsCenter ?: return
        updateCut(snapshot = true) { it.copy(plane = CutPlanes.at(center)) }
    }

    /** "Reset" of the planar cut ("Reset Cut"): reset_cut_plane() and reset_connectors(), one step of Undo. */
    fun resetCut() {
        val center = view.value.cut?.boundsCenter ?: return
        updateCut(snapshot = true) { it.copy(plane = CutPlanes.at(center), connectors = emptyList()).withSelection(emptySet()) }
    }

    /** "Keep" of the upper part and of the lower part. */
    fun setCutKeep(upper: Boolean, keep: Boolean) = updateCut(snapshot = false) {
        if (it.keepAsParts) it else if (upper) it.copy(keepUpper = keep) else it.copy(keepLower = keep)
    }

    /** "Place on cut", which clears "Flip" of the part. */
    fun setCutPlaceOnCut(upper: Boolean, place: Boolean) = updateCut(snapshot = false) {
        when {
            it.keepAsParts -> it
            upper -> if (it.keepUpper) it.copy(placeOnCutUpper = place, flipUpper = if (place) false else it.flipUpper) else it
            else -> if (it.keepLower) it.copy(placeOnCutLower = place, flipLower = if (place) false else it.flipLower) else it
        }
    }

    /** "Flip", which clears "Place on cut" of the part. */
    fun setCutFlip(upper: Boolean, flip: Boolean) = updateCut(snapshot = false) {
        when {
            it.keepAsParts -> it
            upper -> if (it.keepUpper) it.copy(flipUpper = flip, placeOnCutUpper = if (flip) false else it.placeOnCutUpper) else it
            else -> if (it.keepLower) it.copy(flipLower = flip, placeOnCutLower = if (flip) false else it.placeOnCutLower) else it
        }
    }

    /** "Cut to parts": both halves kept as the parts of one object, neither placed on the cut nor flipped; not with pieces. */
    fun setCutToParts(parts: Boolean) = updateCut(snapshot = false) {
        if (it.parts != null) {
            it
        } else if (parts) {
            it.copy(
                keepAsParts = true,
                keepUpper = true,
                keepLower = true,
                placeOnCutUpper = false,
                placeOnCutLower = false,
                flipUpper = false,
                flipLower = false,
            )
        } else {
            it.copy(keepAsParts = false)
        }
    }

    /** "Perform cut": the gizmo closes, then the object is cut (perform_cut()); the connectors' volumes are named after [connectorName]. */
    fun performCut(connectorName: String = "Connector") {
        val mode = view.value.cut?.takeIf { it.canPerform } ?: return
        val plane = mode.plane ?: return
        closeCut()
        editPlateObject.cut(
            mode.mesh,
            ObjectCut(
                instance = mode.instance,
                plane = plane,
                keepUpper = mode.keepUpper,
                keepLower = mode.keepLower,
                keepAsParts = mode.keepAsParts,
                placeOnCutUpper = mode.placeOnCutUpper,
                placeOnCutLower = mode.placeOnCutLower,
                flipUpper = mode.flipUpper,
                flipLower = mode.flipLower,
                connectors = mode.connectors,
                snapSpace = mode.snapSpace,
                snapBulge = mode.snapBulge,
                connectorName = connectorName,
                dovetail = mode.kind == CutKind.DOVETAIL,
                groove = mode.groove,
                radius = mode.radius,
                parts = mode.partSelection.takeIf { mode.kind == CutKind.PLANAR },
            ),
        )
    }

    /** The 3D view's millimetres per desktop pixel, which the grooves take their first size from. */
    fun setViewPixel(pixel: Double) {
        viewPixel = pixel
    }

    /** "Mode": "Planar" or "Dovetail" ("Change cut mode"). */
    fun setCutKind(kind: CutKind) = updateCut(snapshot = true) {
        // switch_to_mode(): the pieces go (reset_cut_by_contours()).
        if (it.connectors.isEmpty() && it.kind != kind) it.copy(kind = kind, shaping = false, parts = null, partsPlane = null) else it
    }

    /**
     * The groove's inputs: its depth and width with their tolerances, the flap
     * and groove angles, the count and the gap; [finished] once a slider is let
     * go, which works the parts out again (m_is_slider_editing_done). A slider
     * takes its snapshot as it begins to change ("Groove change: <label>",
     * "Edited: <label>"); the count's field takes none.
     */
    fun setCutGroove(finished: Boolean, change: (CutGroove) -> CutGroove) = updateCut(snapshot = !finished && view.value.cut?.shaping == false) { cut ->
        val groove = change(cut.groove).let { it.copy(count = it.count.coerceIn(1, 100)) }
        cut.copy(groove = groove, shaping = !finished)
    }

    /** A reset of the groove's inputs, which brings back what the gizmo started with ("Reset: <label>"). */
    fun resetCutGroove(change: (current: CutGroove, init: CutGroove) -> CutGroove) = updateCut(snapshot = true) { cut ->
        cut.copy(groove = change(cut.groove, cut.grooveInit), shaping = false)
    }

    /** "Add connectors" or "Edit connectors": the connectors' window opens (set_connectors_editing(true)). */
    fun editCutConnectors() = updateCut(snapshot = false) { if (it.canEditConnectors) it.copy(editingConnectors = true) else it }

    /** "Confirm connectors": the window closes with the connectors unselected. */
    fun confirmCutConnectors() = updateCut(snapshot = false) { it.withSelection(emptySet()).copy(editingConnectors = false) }

    /** "Cancel" of the connectors' window: the connectors are gone (reset_connectors()) and the window closes. */
    fun cancelCutConnectors() = updateCut(snapshot = false) { it.copy(connectors = emptyList()).withSelection(emptySet()).copy(editingConnectors = false) }

    /** "Remove connectors" */
    fun removeCutConnectors() = updateCut(snapshot = true) { it.copy(connectors = emptyList()).withSelection(emptySet()) }

    /** "Flip cut plane" of the connectors' window. */
    fun flipCutPlaneForConnectors() = flipCutPlane()

    /**
     * The 3D view's connector events while the connectors' window is open
     * (gizmo_event()): a touch on the section adds one ("Add connector"), a
     * touch on a connector selects it alone, a long press adds it to the
     * selection or takes it out, a drag moves it ("Move connector"), and a
     * touch elsewhere unselects them all.
     */
    fun cutConnectorEvent(event: CutConnectorEvent) {
        val mode = view.value.cut?.takeIf { it.editingConnectors } ?: return
        if (event !is CutConnectorEvent.Move) cutConnectorMoving = false
        when (event) {
            is CutConnectorEvent.Add -> updateCut(snapshot = true) { cut ->
                val settings = cut.withSelection(emptySet()).connectorSettings
                val added = CutConnector(
                    position = event.position,
                    radius = (settings.size ?: 2.5) * 0.5,
                    height = settings.depth ?: 3.0,
                    radiusTolerance = (settings.sizeTolerance ?: 0.0) * 0.5,
                    heightTolerance = settings.depthTolerance ?: 0.1,
                    zAngle = settings.angle ?: 0.0,
                    type = settings.type ?: CutConnectorType.PLUG,
                    style = settings.style ?: CutConnectorStyle.PRISM,
                    shape = settings.shape ?: CutConnectorShape.CIRCLE,
                )
                cut.copy(connectors = cut.connectors + added).withSelection(setOf(cut.connectors.size))
            }
            is CutConnectorEvent.Select -> updateCut(snapshot = false) { cut ->
                val selected = when {
                    !event.toggle -> setOf(event.index)
                    event.index in cut.selectedConnectors -> cut.selectedConnectors - event.index
                    else -> cut.selectedConnectors + event.index
                }
                cut.withSelection(selected)
            }
            is CutConnectorEvent.Move -> dragCutConnector(event.finished) { cut ->
                if (event.index !in cut.connectors.indices) return@dragCutConnector cut
                val moved = cut.connectors.toMutableList().also { it[event.index] = it[event.index].copy(position = event.position) }
                cut.copy(connectors = moved).let { if (event.finished) it.withSelection(setOf(event.index)) else it }
            }
            CutConnectorEvent.Deselect -> if (mode.selectedConnectors.isNotEmpty()) updateCut(snapshot = false) { it.withSelection(emptySet()) }
        }
    }

    /** A connector dragged: the snapshot "Move connector" as the drag begins (on_start_dragging()). */
    private fun dragCutConnector(finished: Boolean, change: (CutMode) -> CutMode) {
        val first = !finished && !cutConnectorMoving
        cutConnectorMoving = !finished
        updateCut(snapshot = first, change = change)
    }

    /** Ctrl+A of the desktop: "Select all connectors". */
    fun selectAllCutConnectors() = updateCut(snapshot = false) { it.withSelection(it.connectors.indices.toSet()) }

    /** Delete of the desktop, and its right click: the selected connectors go ("Delete connector"). */
    fun deleteCutConnectors() {
        val mode = view.value.cut ?: return
        if (mode.connectors.isEmpty()) return
        updateCut(snapshot = true) { cut ->
            cut.copy(connectors = cut.connectors.filterIndexed { index, _ -> index !in cut.selectedConnectors }).withSelection(emptySet())
        }
    }

    /**
     * The connectors' window sets what it adds, and the selected connectors
     * with it (apply_selected_connectors()): a dowel is a prism, a snap round.
     */
    fun setCutConnectorSettings(change: (CutConnectorSettings) -> CutConnectorSettings) = updateCut(snapshot = false) { cut -> withConnectorSettings(cut, change) }

    /**
     * render_angle_input() of "Rotation": its slider takes the snapshot
     * "Edited: Rotation" as it begins to change; its reset takes "Reset: Rotation".
     */
    fun setCutConnectorAngle(angle: Double) {
        val first = !editingCutConnectorAngle
        editingCutConnectorAngle = true
        updateCut(snapshot = first) { cut -> withConnectorSettings(cut) { it.copy(angle = angle) } }
    }

    fun resetCutConnectorAngle() = updateCut(snapshot = true) { cut -> withConnectorSettings(cut) { it.copy(angle = 0.0) } }

    /** A slider of the connectors' window let go. */
    fun finishCutConnectorEdit() {
        editingCutConnectorAngle = false
    }

    /** The connectors' window sets what it adds, and the selected connectors with it. */
    private fun withConnectorSettings(cut: CutMode, change: (CutConnectorSettings) -> CutConnectorSettings): CutMode {
        val before = cut.connectorSettings
        var settings = change(before)
        if (settings.type != before.type && settings.type == CutConnectorType.DOWEL) settings = settings.copy(style = CutConnectorStyle.PRISM)
        if (settings.type != before.type && settings.type == CutConnectorType.SNAP) settings = settings.copy(shape = CutConnectorShape.CIRCLE)
        val connectors = cut.connectors.mapIndexed { index, connector ->
            if (index !in cut.selectedConnectors) return@mapIndexed connector
            connector.copy(
                type = settings.type ?: connector.type,
                style = settings.style ?: connector.style,
                shape = settings.shape ?: connector.shape,
                height = settings.depth?.takeIf { it > 0.0 } ?: connector.height,
                heightTolerance = settings.depthTolerance?.takeIf { it >= 0.0 } ?: connector.heightTolerance,
                radius = settings.size?.takeIf { it > 0.0 }?.let { it * 0.5 } ?: connector.radius,
                radiusTolerance = settings.sizeTolerance?.takeIf { it >= 0.0 }?.let { it * 0.5 } ?: connector.radiusTolerance,
                zAngle = settings.angle ?: connector.zAngle,
            )
        }
        return cut.copy(connectorSettings = settings, connectors = connectors)
    }

    /** "Bulge" and "Space" of the snaps, proportions of their radius, and their resets (render_snap_specific_input()), which take no snapshot. */
    fun setCutSnap(space: Double, bulge: Double) = updateCut(snapshot = false) { it.copy(snapSpace = space, snapBulge = bulge) }

    /** set_center_pos(center, true): the plane at [center], or null where it would leave the object behind. */
    private fun movedCut(mode: CutMode, center: Vector3): Transform3? {
        val plane = mode.plane ?: return null
        val described = mode.described
        val describedPlane = mode.describedPlane
        val boundsCenter = mode.boundsCenter
        if (described != null && describedPlane != null && boundsCenter != null &&
            !CutPlanes.mayMoveTo(plane, center, describedPlane, described.min, described.max, boundsCenter)
        ) {
            return null
        }
        return CutPlanes.withCenter(plane, center)
    }

    /**
     * A change of the cut gizmo; [snapshot] takes the gizmo's snapshot before
     * it (Plater::TakeSnapshot), and unless the change is still being dragged
     * ([archive] off) the plane it leaves is the one the next snapshot keeps.
     * A plane moved takes the connectors along onto it
     * (put_connectors_on_cut_plane()), and a plane or connectors changed are
     * described anew.
     */
    private fun updateCut(snapshot: Boolean, archive: Boolean = true, change: (CutMode) -> CutMode) {
        val before = view.value.cut ?: return
        view.update { state ->
            state.cut?.let { mode ->
                change(if (snapshot) mode.snapshotted() else mode)
                    .let { changed -> if (changed.plane != mode.plane) changed.copy(connectors = onPlane(changed.connectors, changed.plane)) else changed }
                    // A plane moved or turned takes the pieces away (reset_cut_by_contours()); a flip turns them over itself.
                    .let { changed -> if (changed.plane != mode.plane && changed.parts === mode.parts) changed.copy(parts = null, partsPlane = null) else changed }
                    .let { if (archive) it.copy(archivedPlane = it.plane) else it }
            }?.let { state.copy(cut = it) } ?: state
        }
        describeCut(before)
    }

    /** Undo and Redo while the cut gizmo is open, on its own snapshots. */
    private fun restoreCut(restore: (CutMode) -> CutMode) {
        val before = view.value.cut ?: return
        view.update { state -> state.cut?.let { state.copy(cut = restore(it)) } ?: state }
        describeCut(before)
    }

    /** The engine describes the plane anew once it, the connectors or the snaps changed from [before]. */
    private fun describeCut(before: CutMode) {
        val after = view.value.cut ?: return
        if (after.plane != null &&
            (after.plane != before.plane || after.connectors != before.connectors || after.snapSpace != before.snapSpace || after.snapBulge != before.snapBulge ||
                after.kind != before.kind || after.groove != before.groove || after.shaping != before.shaping || after.parts != before.parts)
        ) {
            cutPlanes.trySend(after)
        }
    }

    /** put_connectors_on_cut_plane(): every connector moved along the normal of [plane] onto it. */
    private fun onPlane(connectors: List<CutConnector>, plane: Transform3?): List<CutConnector> {
        if (plane == null || connectors.isEmpty()) return connectors
        val normal = CutPlanes.normal(plane)
        val center = CutPlanes.center(plane)
        val offset = normal.x * center.x + normal.y * center.y + normal.z * center.z
        return connectors.map { connector ->
            val p = connector.position
            val distance = offset - (normal.x * p.x + normal.y * p.y + normal.z * p.z)
            connector.copy(position = Vector3(p.x + normal.x * distance, p.y + normal.y * distance, p.z + normal.z * distance))
        }
    }

    /** "Enable painted fuzzy skin for this object" of the fuzzy skin tool's warning. */
    fun enablePaintedFuzzySkin() {
        val mode = view.value.painting?.takeIf { it.kind == PaintKind.FUZZY_SKIN } ?: return
        enablePaintedFuzzySkin(mode.mesh)
    }

    /** "Highlight overhang areas", which the 3D view tints the object with. */
    fun setHighlightAngle(angle: Double) {
        view.update { state -> state.painting?.let { state.copy(painting = it.copy(highlightAngle = angle)) } ?: state }
    }

    /** "On highlighted overhangs only". */
    fun setOverhangsOnly(only: Boolean) {
        view.update { state -> state.painting?.let { state.copy(painting = it.copy(overhangsOnly = only)) } ?: state }
    }

    /** "Vertical", which takes "Horizontal" off. */
    fun setVerticalOnly(vertical: Boolean) {
        view.update { state ->
            state.painting?.let { state.copy(painting = it.copy(verticalOnly = vertical, horizontalOnly = it.horizontalOnly && !vertical)) } ?: state
        }
    }

    /** The colour tool's "Horizontal", which takes "Vertical" off. */
    fun setHorizontalOnly(horizontal: Boolean) {
        view.update { state ->
            state.painting?.let { state.copy(painting = it.copy(horizontalOnly = horizontal, verticalOnly = it.verticalOnly && !horizontal)) } ?: state
        }
    }

    /** The colour tool's "Edge detection" of its fill. */
    fun setEdgeDetection(detect: Boolean) {
        view.update { state -> state.painting?.let { state.copy(painting = it.copy(edgeDetection = detect)) } ?: state }
    }

    /** "Remap filaments": filament [source] (0-based) is to become [target]. */
    fun setRemap(source: Int, target: Int) {
        view.update { state ->
            state.painting?.let { mode ->
                val count = maxOf(mode.remap.size, source + 1)
                val remap = List(count) { index -> if (index == source) target else mode.remap.getOrElse(index) { index } }
                state.copy(painting = mode.copy(remap = remap))
            } ?: state
        }
    }

    /** "Reset" of "Remap filaments": every filament stays itself. */
    fun resetRemap() {
        view.update { state -> state.painting?.let { state.copy(painting = it.copy(remap = emptyList())) } ?: state }
    }

    /** "Remap": the mapping applies, and every filament stays itself again. */
    fun remapFilaments() {
        val remap = view.value.painting?.remap ?: return
        resetRemap()
        viewModelScope.launch { paintObject.remap(remap).also(::showStrokes) }
    }

    /** The height range's height. */
    fun setCursorHeight(height: Double) {
        view.update { state -> state.painting?.let { state.copy(painting = it.copy(cursorHeight = height)) } ?: state }
    }

    /**
     * A touch of the finger: [rays] are where it is, then its path on the
     * screen back to its last touch (get_projected_mouse_positions());
     * [starts] marks the first of a stroke. A touch that arrives while the
     * last one is still painted is dropped, but its path is carried to the
     * next touch sent, so the stroke follows the finger's whole path, and so
     * is the start of a stroke, so the tool keeps what its Undo returns to.
     */
    fun paint(rays: List<PaintRay>, starts: Boolean = false) {
        val mode = view.value.painting ?: return
        // The gap fill paints no strokes.
        if (mode.tool == PaintTool.GAP_FILL) return
        // The texture tool paints its active layer's mask, while nothing else has the painting closed;
        // a stroke puts the "Normal" view and the Fast, Checker or Distortion view away, as they no longer show
        // the paint. While the UV editor marks seams (on_mouse_seam()), a finger marks one instead.
        mode.texture?.let { texture ->
            if (texture.uvEditor?.markSeams == true && texture.unwrapLayer) {
                if (starts) rays.firstOrNull()?.let(::markTextureSeam)
                return
            }
            if (texture.busy || texture.active == null || texture.adjustPlacement) return
            if (texture.preview != null || texture.viewFile != null) updateTexture { it.copy(preview = null, previewColors = emptyList(), viewFile = null) }
        }
        val touch = rays.firstOrNull() ?: return
        if (starts) {
            strokeStarts = true
            droppedPath = emptyList()
        }
        if (painting) {
            droppedPath = rays + droppedPath
            return
        }
        painting = true
        val first = strokeStarts
        strokeStarts = false
        val joined = rays.drop(1) + droppedPath
        droppedPath = emptyList()
        val path = joined.filterIndexed { index, ray -> index == 0 || ray != joined[index - 1] }
        strokeJob = viewModelScope.launch {
            try {
                paintObject.stroke(
                    PaintStroke(
                        origin = touch.origin,
                        direction = touch.direction,
                        path = path,
                        state = mode.state,
                        radius = mode.radius,
                        tool = mode.tool,
                        // The colour tool's fill without "Edge detection" takes no angle (m_smart_fill_angle = -1).
                        angle = if (mode.tool == PaintTool.BUCKET && !mode.edgeDetection) -1.0 else mode.fillAngle,
                        cursorHeight = mode.cursorHeight,
                        overhangAngle = if (mode.overhangsOnly) mode.highlightAngle else 0.0,
                        startsStroke = first,
                        clipping = mode.sectionPlane.takeIf { sectionRatio() > 0.0 },
                        sinkingLimit = !view.value.assemblyView,
                    ),
                ).also(::showStrokes)
            } finally {
                painting = false
            }
        }
    }

    /** What the painting tool carries and can undo and redo after [outcome]. */
    // GLGizmoTextureDisplacement ------------------------------------------------------------

    /** The texture tool's edit, view or bake, which closes the mask's painting while it runs. */
    private var textureJob: Job? = null

    /** The stroke being painted, which the end of the stroke waits for. */
    private var strokeJob: Job? = null

    /**
     * m_preview_generation: raised by every build of the "Normal" view, so a
     * view that finishes after a later one was asked for is not shown.
     */
    private var textureViewGeneration = 0L

    /** queue_preview_job()'s one run in flight with "Auto", and whether another was asked for meanwhile. */
    private var liveTextureJob: Job? = null
    private var liveTexturePending = false

    private fun updateTexture(change: (TextureToolMode) -> TextureToolMode) = view.update { state ->
        val open = state.painting?.takeIf { it.kind == PaintKind.TEXTURE_DISPLACEMENT } ?: return@update state
        state.copy(painting = open.copy(texture = change(open.texture ?: TextureToolMode())))
    }

    private fun textureOpen(): PaintingMode? = view.value.painting?.takeIf { it.kind == PaintKind.TEXTURE_DISPLACEMENT && it.texture != null }

    /** The stack the engine answered with; the active layer stays when it is still there, else [active], else the first. */
    private fun showTexture(state: TextureDisplacementState, active: Int? = null) = updateTexture { mode ->
        val slots = state.layers.map { it.settings.slot }
        val slot = active?.takeIf { it in slots } ?: mode.activeSlot.takeIf { it in slots } ?: slots.firstOrNull() ?: -1
        // "Adjust placement" has a handle only while the active layer has paint to anchor it on.
        val anchored = state.layers.firstOrNull { it.settings.slot == slot }?.anchor != null
        mode.copy(
            layers = state.layers,
            activeSlot = slot,
            refineMm = state.refineMm,
            budgetK = state.budgetK,
            recommendedRefineMm = state.recommendedRefineMm,
            recommendedBudgetK = state.recommendedBudgetK,
            baseTriangles = state.baseTriangles,
            options = state.options,
            meanEdgeMm = state.meanEdgeMm,
            paintedAreaMm2 = state.paintedAreaMm2,
            hasModelUv = state.hasModelUv,
            // The adjustment panel goes with its layer (render_image_adjust_window()).
            adjusting = mode.adjusting?.takeIf { it.slot in slots },
            colors = state.colors,
            printableColors = state.printableColors,
            colorFilaments = state.colorFilaments,
            maxMixes = state.maxMixes,
            ownerVolume = state.ownerVolume,
            handleHalf = state.handleHalf,
            adjustPlacement = mode.adjustPlacement && anchored,
            adjustNeedsPaint = false,
        ).seeded()
    }

    /**
     * on_render_input_window()'s seeding of Pro mode's targets: the subdivision
     * at half the mesh's mean edge, the remesh at the mean edge itself.
     */
    private fun TextureToolMode.seeded(): TextureToolMode {
        if (meanEdgeMm <= 0.0) return this
        val target = if (mesh.targetMm <= 0.0) (meanEdgeMm * 0.5).coerceIn(0.001, 20.0) else mesh.targetMm
        val remesh = if (mesh.remeshEdgeMm <= 0.0) meanEdgeMm.coerceIn(0.1, 20.0) else mesh.remeshEdgeMm
        return copy(mesh = mesh.copy(targetMm = target, remeshEdgeMm = remesh))
    }

    private fun textureFailed(message: String) {
        textureDisplacement?.report(message)
    }

    /** The tool opens: the object's stack and the library are read, and the active layer's mask painted. */
    private suspend fun openTexture(mesh: ScenePath, placement: PaintPlacement) {
        val tool = textureDisplacement ?: return
        val library = tool.library()
        updateTexture { it.copy(library = library) }
        when (val outcome = tool.state(mesh)) {
            is TextureDisplacementOutcome.Success -> {
                // update_from_model_object(true): the panel goes back to the mode and the layer it was left on;
                // Standard pins the mesh preparation to its recipe.
                val options = outcome.state.options
                updateTexture { it.copy(mesh = if (options.pro) TextureMeshControls() else TextureMeshControls.standard()) }
                showTexture(outcome.state, options.activeSlot)
                // A never-textured volume starts with one layer already in place.
                if (outcome.state.layers.isEmpty()) {
                    editTexture(mesh, TextureLayerEdit.Add()) { state -> state.layers.firstOrNull()?.settings?.slot }
                }
            }
            is TextureDisplacementOutcome.Failure -> textureFailed(outcome.message)
        }
        // An Unwrap layer shows its seams on the model from the start (render_seam_overlay()).
        refreshTextureUv(mesh)
        reopenTexturePainting(mesh, placement)
    }

    /** store_panel_state(): where the panel was left goes with the object, without a step of Undo. */
    private suspend fun storeTexturePanel(mesh: ScenePath) {
        val texture = textureOpen()?.texture ?: return
        val options = texture.options.copy(activeSlot = texture.activeSlot)
        if (options == texture.options) return
        editTexture(mesh, TextureLayerEdit.SetOptions(options), record = false)
    }

    /** The painting of the active layer's mask opens anew, while the tool is still open and has a layer. */
    private suspend fun reopenTexturePainting(mesh: ScenePath, placement: PaintPlacement = texturePlacement()) {
        val open = textureOpen()
        val slot = open?.texture?.activeSlot ?: -1
        if (open != null && open.mesh == mesh && slot >= 0) {
            paintObject.begin(mesh, PaintKind.TEXTURE_DISPLACEMENT, placement = placement.copy(textureSlot = slot)).also(::showStrokes)
        }
        updateTexture { it.copy(busy = false) }
    }

    private fun texturePlacement(): PaintPlacement {
        val copy = state.value.selectedCopy
        return PaintPlacement(copy?.id?.instance ?: 0, view.value.assemblyView, view.value.explosionRatio)
    }

    /**
     * Runs [action] with the mask's painting closed, its strokes kept with the
     * object first (update_model_object()), and opens it again on the active
     * layer after, on the object [action] answers (a bake writes it anew).
     */
    private fun withTexturePaintingClosed(action: suspend (mesh: ScenePath) -> ScenePath?) {
        val open = textureOpen() ?: return
        if (open.texture?.busy == true) return
        updateTexture { it.copy(busy = true) }
        val closing = closingPainting
        textureJob = viewModelScope.launch {
            closing?.join()
            paintObject.end()
            val mesh = action(open.mesh) ?: open.mesh
            view.update { state -> state.painting?.takeIf { it.kind == PaintKind.TEXTURE_DISPLACEMENT }?.let { state.copy(painting = it.copy(mesh = mesh)) } ?: state }
            reopenTexturePainting(mesh)
        }
    }

    /**
     * The [edit] of the stack; with the "Normal" view shown, the view is built
     * anew from what it left ([refresh]: rebuild_preview(), which the panel's
     * own place needs not).
     */
    private suspend fun editTexture(
        mesh: ScenePath,
        edit: TextureLayerEdit,
        record: Boolean = true,
        refresh: Boolean = record,
        active: (TextureDisplacementState) -> Int? = { null },
    ): ScenePath? {
        val tool = textureDisplacement ?: return null
        when (val outcome = tool.edit(mesh, edit, record)) {
            is TextureDisplacementOutcome.Success -> {
                showTexture(outcome.state, active(outcome.state))
                // update_uv_editor() follows every edit: the pane its layer, the seams their layer.
                if (refresh) buildTextureViews(mesh) else refreshTextureUv(mesh)
            }
            is TextureDisplacementOutcome.Failure -> textureFailed(outcome.message)
        }
        return null
    }

    /** add_texture_layer() on [texture], or the library's first; the new layer is the active one. */
    fun addTextureLayer(texture: String? = null) {
        val before = textureOpen()?.texture?.layers?.map { it.settings.slot }.orEmpty()
        updateTexture { it.copy(picking = null) }
        withTexturePaintingClosed { mesh ->
            editTexture(mesh, TextureLayerEdit.Add(texture)) { state -> state.layers.map { it.settings.slot }.firstOrNull { it !in before } }
            storeTexturePanel(mesh)
            null
        }
    }

    /** remove_texture_layer() */
    fun removeTextureLayer(slot: Int) = withTexturePaintingClosed { mesh -> editTexture(mesh, TextureLayerEdit.Remove(slot)) }

    /** "Move up" (applied earlier) and "Move down": move_to the place before its neighbour above, or after the one below. */
    fun moveTextureLayer(slot: Int, up: Boolean) {
        val slots = textureOpen()?.texture?.layers?.map { it.settings.slot } ?: return
        val at = slots.indexOf(slot)
        if (at < 0) return
        moveTextureLayerTo(slot, if (up) at - 1 else at + 2)
    }

    /**
     * move_texture_layer(): the layer at [slot] goes to the place [to] in the
     * stack's order (an insertion index, so a layer dropped on one below it
     * lands after it), as the arrows and a drag in the list move it; the
     * active layer follows its mask from slot to slot.
     */
    fun moveTextureLayerTo(slot: Int, to: Int) {
        val texture = textureOpen()?.texture ?: return
        val slots = texture.layers.map { it.settings.slot }.sorted()
        val from = slots.indexOf(slot)
        if (from < 0) return
        val target = (if (to > from) to - 1 else to).coerceIn(0, slots.lastIndex)
        if (target == from) return
        // swap_layer_slots() walked one neighbour at a time: the active slot goes where its layer goes.
        var active = texture.activeSlot
        val step = if (target > from) 1 else -1
        var i = from
        while (i != target) {
            val a = slots[i]
            val b = slots[i + step]
            if (active == a) active = b else if (active == b) active = a
            i += step
        }
        val follows = active
        withTexturePaintingClosed { mesh -> editTexture(mesh, TextureLayerEdit.Move(slot, to)) { follows } }
    }

    /** The layer whose mask the finger paints. */
    fun selectTextureLayer(slot: Int) {
        val open = textureOpen() ?: return
        if (open.texture?.activeSlot == slot || open.texture?.busy == true) return
        // The painting still open on the layer before keeps its strokes for it as it closes;
        // "Adjust placement" goes on with the layer's own anchor (update_adjust_anchor()).
        updateTexture { mode ->
            mode.copy(activeSlot = slot, adjustPlacement = mode.adjustPlacement && mode.layers.any { it.settings.slot == slot && it.anchor != null })
        }
        withTexturePaintingClosed { mesh ->
            storeTexturePanel(mesh)
            // The Fast, Checker and Distortion views and the UV editor show the active layer.
            buildTextureShadedView(mesh)
            refreshTextureUv(mesh)
            null
        }
    }

    /** The library sheet opens for the layer at [slot], or for a new layer (-1); null closes it. */
    fun pickTexture(slot: Int?) = updateTexture { it.copy(picking = slot) }

    /** set_layer_texture() of the layer the sheet was opened for, or a new layer on it. */
    fun textureChosen(path: String) {
        val slot = textureOpen()?.texture?.picking ?: return
        if (slot < 0) return addTextureLayer(path)
        updateTexture { it.copy(picking = null) }
        withTexturePaintingClosed { mesh -> editTexture(mesh, TextureLayerEdit.SetTexture(slot, path)) }
    }

    /** "Import" of the library sheet: the picked image joins the user's own textures. */
    fun importTexture(document: String?) {
        val tool = textureDisplacement ?: return
        document ?: return
        viewModelScope.launch {
            when (val outcome = tool.import(ExternalDocumentReference(document))) {
                is TextureImportOutcome.Success -> {
                    val library = tool.library()
                    updateTexture { it.copy(library = library) }
                    textureChosen(outcome.entry.path)
                }
                is TextureImportOutcome.Failure -> textureFailed(outcome.message)
            }
        }
    }

    /** "Remove from My textures" */
    fun removeUserTexture(path: String) {
        val tool = textureDisplacement ?: return
        viewModelScope.launch {
            tool.remove(path)?.let(::textureFailed)
            val library = tool.library()
            updateTexture { it.copy(library = library) }
        }
    }

    /**
     * A layer's settings: shown at once, and kept with the object once [commit]
     * (a slider let go, a switch flipped), as the gizmo applies them.
     */
    fun setTextureLayer(settings: TextureLayerSettings, commit: Boolean = true) {
        updateTexture { mode -> mode.copy(layers = mode.layers.map { if (it.settings.slot == settings.slot) it.copy(settings = settings) else it }) }
        if (!commit) return refreshTextureLive()
        withTexturePaintingClosed { mesh -> editTexture(mesh, TextureLayerEdit.SetSettings(settings)) }
    }

    /** A slider let go: the layer's settings as the state has them now. */
    fun commitTextureLayer(slot: Int) {
        val settings = textureOpen()?.texture?.layers?.firstOrNull { it.settings.slot == slot }?.settings ?: return
        withTexturePaintingClosed { mesh -> editTexture(mesh, TextureLayerEdit.SetSettings(settings)) }
    }

    /** A quality slider let go: the quality as the state has it now. */
    fun commitTextureQuality() {
        val texture = textureOpen()?.texture ?: return
        withTexturePaintingClosed { mesh -> editTexture(mesh, TextureLayerEdit.SetQuality(texture.refineMm, texture.budgetK)) }
    }

    /** "Quality": the resolution (0 automatic) and the budget (-1 automatic). */
    fun setTextureQuality(refineMm: Double, budgetK: Int, commit: Boolean = true) {
        updateTexture { it.copy(refineMm = refineMm, budgetK = budgetK) }
        if (!commit) return refreshTextureLive()
        withTexturePaintingClosed { mesh -> editTexture(mesh, TextureLayerEdit.SetQuality(refineMm, budgetK)) }
    }

    /** The "Normal" view, shown or put away; once shown, every change builds it anew. */
    fun toggleTexturePreview() {
        val open = textureOpen() ?: return
        if (open.texture?.normalView == true) return updateTexture { it.copy(normalView = false, preview = null, previewColors = emptyList()) }
        // The subdivision's preview and the Normal view stand in for the same part: one at a time; so do the
        // Fast, Checker and Distortion views. IslandViewFollow::picked(): Normal picked while islands are
        // highlighted stays.
        updateTexture { it.copy(normalView = true, subdivision = null, shadedView = null, viewFile = null, islandSwitched = false, keepNormal = it.islandsHighlighted) }
        showTextureNormalView()
    }

    /** The "Normal" view built anew, the painting's strokes kept with the object first. */
    private fun showTextureNormalView() = withTexturePaintingClosed { mesh ->
        buildTextureNormalView(mesh)
        null
    }

    /**
     * rebuild_preview() while the "Normal" view is on: every painted model part
     * displaced as Bake would, in its colours; with the image-adjustment panel
     * open, its layer shows the adjustment (preview_adjust).
     */
    private suspend fun buildTextureNormalView(mesh: ScenePath) {
        val tool = textureDisplacement ?: return
        val texture = textureOpen()?.texture?.takeIf { it.normalView } ?: return
        val generation = ++textureViewGeneration
        val adjusting = texture.adjusting
        val job = adjusting?.let { TextureJob.Bake(it.slot, it.adjust) } ?: TextureJob.Bake()
        updateTexture { it.copy(progress = 0) }
        when (val outcome = tool.preview(mesh, { percent -> updateTexture { it.copy(progress = percent) } }, job)) {
            is TextureDisplacementPreviewOutcome.Success -> updateTexture {
                if (generation != textureViewGeneration || !it.normalView) {
                    it.copy(progress = null)
                } else {
                    it.copy(preview = outcome.volumes.zip(outcome.meshes).toMap(), previewColors = outcome.colors, progress = null)
                }
            }
            TextureDisplacementPreviewOutcome.Cancelled -> updateTexture { it.copy(progress = null) }
            is TextureDisplacementPreviewOutcome.Failure -> {
                updateTexture { it.copy(progress = null) }
                textureFailed(outcome.message)
            }
        }
    }

    /**
     * "Auto": with the "Normal" view on, a slider being dragged (or the
     * placement handle) rebuilds the view from the values it shows before they
     * are kept. One run at a time; whatever changes meanwhile collapses into
     * one more run once it is done (queue_preview_job()). An edit, the view or
     * a bake that has the painting closed builds the view itself.
     */
    private fun refreshTextureLive() {
        val texture = textureOpen()?.texture ?: return
        if (!texture.normalView || !texture.autoUpdate) return
        if (liveTextureJob?.isActive == true) {
            liveTexturePending = true
            return
        }
        val tool = textureDisplacement ?: return
        liveTextureJob = viewModelScope.launch {
            do {
                liveTexturePending = false
                val open = textureOpen() ?: return@launch
                val mode = open.texture?.takeIf { it.normalView && it.autoUpdate && !it.busy } ?: return@launch
                val generation = ++textureViewGeneration
                val job = TextureJob.Bake(
                    adjustSlot = mode.adjusting?.slot ?: -1,
                    adjust = mode.adjusting?.adjust ?: TextureImageAdjust(),
                    layer = mode.active?.settings,
                    options = mode.options,
                    refineMm = mode.refineMm,
                    budgetK = mode.budgetK,
                )
                val outcome = tool.preview(open.mesh, job = job)
                if (outcome is TextureDisplacementPreviewOutcome.Success) {
                    updateTexture {
                        if (generation != textureViewGeneration || !it.normalView || it.busy) it
                        else it.copy(preview = outcome.volumes.zip(outcome.meshes).toMap(), previewColors = outcome.colors)
                    }
                }
            } while (liveTexturePending)
        }
    }

    /**
     * The finger that painted let go: with the "Normal" view on, it is built
     * anew from the stroke (rebuild_preview() on a stroke's end).
     */
    fun endTextureStroke() {
        if (textureOpen()?.texture?.followsStrokes != true) return
        val stroke = strokeJob
        viewModelScope.launch {
            stroke?.join()
            if (textureOpen()?.texture?.followsStrokes == true) showTextureViews()
        }
    }

    /** The View row's "Auto": turned on, the view catches up on what changed while it was off. */
    fun setTextureAutoUpdate(on: Boolean) {
        updateTexture { it.copy(autoUpdate = on) }
        if (on && textureOpen()?.texture?.normalView == true) showTextureNormalView()
    }

    /** The View row's "Wireframe": the edges over the mesh on screen, whatever the view (refresh_wireframe()). */
    fun toggleTextureWireframe() = updateTexture { it.copy(wireframe = !it.wireframe) }

    /** m_preview_generation of the Fast, Checker and Distortion views. */
    private var textureShadedGeneration = 0L

    /**
     * The View row's "Fast", "Checker" or "Distortion" (apply_view_mode()),
     * or picked again, put away: they stand in for the "Normal" view and the
     * subdivision's preview. Checker and Distortion draw the unwrap, so they
     * take a layer mapped with Unwrap and open the UV editor.
     */
    fun setTextureView(kind: TextureViewKind) {
        val texture = textureOpen()?.texture ?: return
        if (kind != TextureViewKind.FAST && !texture.unwrapLayer) return
        val next = kind.takeIf { texture.shadedView != kind }
        val opens = next != null && next != TextureViewKind.FAST
        updateTexture { mode ->
            mode.copy(
                shadedView = next,
                viewFile = null,
                normalView = if (next != null) false else mode.normalView,
                preview = if (next != null) null else mode.preview,
                previewColors = if (next != null) emptyList() else mode.previewColors,
                subdivision = if (next != null) null else mode.subdivision,
                uvEditor = if (opens) mode.uvEditor ?: TextureUvEditorMode() else mode.uvEditor,
                // IslandViewFollow::picked(): the user's view is theirs.
                islandSwitched = false,
                keepNormal = false,
            )
        }
        showTextureViews()
    }

    /** rebuild_preview(): every view the tool shows built anew, with the painting's strokes kept with the object first. */
    private fun showTextureViews() = withTexturePaintingClosed { mesh ->
        buildTextureViews(mesh)
        null
    }

    /** rebuild_preview(): the "Normal" view, the Fast, Checker or Distortion view, and the UV editor with the seams. */
    private suspend fun buildTextureViews(mesh: ScenePath) {
        // Either view of the unwrap over a layer that stopped being one shows nothing at all: back to none.
        textureOpen()?.texture?.let { texture ->
            if (texture.shadedView != null && texture.shadedView != TextureViewKind.FAST && !texture.unwrapLayer) {
                updateTexture { it.copy(shadedView = null, viewFile = null) }
            }
        }
        buildTextureNormalView(mesh)
        buildTextureShadedView(mesh)
        refreshTextureUv(mesh)
    }

    /**
     * rebuild_shaded_preview_mesh() and rebuild_uvcheck_mesh(): the engine's
     * file of the Fast, Checker or Distortion view of the active layer; none
     * while nothing is painted with it, and the part shows as it is.
     */
    private suspend fun buildTextureShadedView(mesh: ScenePath) {
        val tool = textureDisplacement ?: return
        val texture = textureOpen()?.texture ?: return
        val kind = texture.shadedView ?: return
        val slot = texture.active?.settings?.slot ?: return updateTexture { it.copy(viewFile = null) }
        val generation = ++textureShadedGeneration
        when (val outcome = tool.preview(mesh, job = TextureJob.View(kind, slot))) {
            is TextureDisplacementPreviewOutcome.Success -> updateTexture {
                if (generation != textureShadedGeneration || it.shadedView != kind) it else it.copy(viewFile = outcome.meshes.firstOrNull())
            }
            TextureDisplacementPreviewOutcome.Cancelled -> Unit
            is TextureDisplacementPreviewOutcome.Failure -> textureFailed(outcome.message)
        }
    }

    /**
     * update_uv_editor() and push_uv_pane_state(): the pane of the active
     * layer while it is open - its islands, their placement and the height
     * map under them - and the layer's seams on the model while it is mapped
     * with Unwrap. A finger's [pick] finds the mesh vertex under it, which
     * this answers (-1 for none). The highlight follows the selection, which
     * a new unwrap of other islands drops (set_islands()).
     */
    private suspend fun refreshTextureUv(mesh: ScenePath, pick: PaintRay? = null): Int {
        val tool = textureDisplacement ?: return -1
        val texture = textureOpen()?.texture ?: return -1
        val editor = texture.uvEditor
        if (!texture.unwrapLayer) {
            updateTexture { it.copy(uvSeams = null, uvIslands = -1) }
            return -1
        }
        val slot = texture.active?.settings?.slot ?: return -1
        val held = editor?.takeIf { it.geometry != null }?.pane?.generation ?: 0L
        val job = TextureJob.UvEditor(slot, pane = editor != null, generation = held, pick = pick, instance = textureInstance(), anchor = editor?.anchor ?: -1)
        val outcome = tool.preview(mesh, job = job)
        if (outcome is TextureDisplacementPreviewOutcome.Failure) textureFailed(outcome.message)
        val success = outcome as? TextureDisplacementPreviewOutcome.Success ?: return -1
        val path = success.meshes.firstOrNull() ?: return -1
        val file = withContext(Dispatchers.IO) { runCatching { TextureUvFile.read(File(path.value)) }.getOrNull() } ?: return -1
        updateTexture { mode ->
            mode.copy(
                uvSeams = file.seams.takeIf { file.hasLayer && it.isNotEmpty() },
                uvInObject = file.inObject,
                uvIslands = if (file.unwrapped) file.islandCount else -1,
                uvEditor = mode.uvEditor?.withPane(file, success.image),
            )
        }
        followTextureIslands(mesh)
        return file.picked
    }

    /** set_islands() and set_pane_state(): the pane takes the engine's file, keeping the islands it holds while none come anew. */
    private fun TextureUvEditorMode.withPane(file: TextureUvFile, image: ScenePath?): TextureUvEditorMode {
        val islands = when {
            !file.unwrapped -> null
            file.geometry != null -> file.geometry
            pane?.generation == file.generation -> geometry
            else -> null
        }
        // Re-uploads that keep the island and vertex counts keep the selection; another structure renumbers the islands.
        val held = geometry
        val same = held != null && islands != null && held.vertexCount == islands.vertexCount && pane?.islandCount == file.islandCount
        val picked = primary.takeIf { it < file.islandCount } ?: -1
        val kept = if (same) selection.filter { it < file.islandCount } else listOfNotNull(picked.takeIf { it >= 0 })
        return copy(
            pane = file,
            geometry = islands,
            background = image ?: background,
            selection = kept,
            primary = picked,
            ring = file.ring.takeIf { it.isNotEmpty() },
            highlight = islandHighlight(islands, kept),
            drag = null,
        )
    }

    /** rebuild_island_overlay(): the selected islands' triangles where they lie on the part, nine floats each. */
    private fun islandHighlight(geometry: TextureUvGeometry?, selection: List<Int>): FloatArray? {
        if (geometry == null || selection.isEmpty()) return null
        val chosen = selection.toSet()
        val triangles = geometry.triangles
        val count = (0 until triangles.size / 3).count { geometry.islands.getOrElse(triangles[it * 3]) { -1 } in chosen }
        if (count == 0) return null
        val out = FloatArray(count * 9)
        var at = 0
        for (t in 0 until triangles.size / 3) {
            if (geometry.islands.getOrElse(triangles[t * 3]) { -1 } !in chosen) continue
            for (k in 0 until 3) {
                val v = triangles[t * 3 + k]
                for (axis in 0 until 3) out[at++] = geometry.positions[v * 3 + axis]
            }
        }
        return out
    }

    /**
     * follow_island_highlight(): the highlight lies on the undisplaced
     * surface, so the "Normal" view gives way to Fast while islands are
     * selected, and comes back once none are - unless the user picked Normal
     * meanwhile. [mesh] is given while the painting is closed already.
     */
    private suspend fun followTextureIslands(mesh: ScenePath?) {
        val texture = textureOpen()?.texture ?: return
        if (!texture.islandsHighlighted) {
            val restore = texture.islandSwitched && texture.shadedView == TextureViewKind.FAST
            if (texture.islandSwitched || texture.keepNormal) updateTexture { it.copy(islandSwitched = false, keepNormal = false) }
            if (!restore) return
            updateTexture { it.copy(shadedView = null, viewFile = null, normalView = true) }
        } else {
            if (!texture.normalView || texture.shadedView != null || texture.keepNormal) return
            updateTexture { it.copy(islandSwitched = true, shadedView = TextureViewKind.FAST, normalView = false, preview = null, previewColors = emptyList()) }
        }
        if (mesh != null) {
            buildTextureNormalView(mesh)
            buildTextureShadedView(mesh)
        } else {
            withTexturePaintingClosed { closed ->
                buildTextureNormalView(closed)
                buildTextureShadedView(closed)
                null
            }
        }
    }

    /** "Open UV editor" (m_show_uv_editor): the pane over the view, the unwrap made at once when there is paint. */
    fun openTextureUvEditor() {
        if (textureOpen()?.texture == null) return
        updateTexture { it.copy(uvEditor = it.uvEditor ?: TextureUvEditorMode()) }
        withTexturePaintingClosed { mesh ->
            refreshTextureUv(mesh)
            null
        }
    }

    /** The pane's close button (Command::PaneClosed): seams are no longer marked, and the highlight goes. */
    fun closeTextureUvEditor() {
        updateTexture { it.copy(uvEditor = null) }
        viewModelScope.launch { followTextureIslands(null) }
    }

    /** The pane over the lower part of the view, or over all of it. */
    fun expandTextureUvEditor() = updateTexture { mode -> mode.copy(uvEditor = mode.uvEditor?.let { it.copy(expanded = !it.expanded) }) }

    /** Command::SetSelectMode */
    fun setTextureUvSelectMode(mode: Int) = updateTexture { texture -> texture.copy(uvEditor = texture.uvEditor?.copy(selectMode = mode.coerceIn(0, 2))) }

    /** Command::ToggleSnap */
    fun toggleTextureUvSnap() = updateTexture { mode -> mode.copy(uvEditor = mode.uvEditor?.let { it.copy(snap = !it.snap) }) }

    /** Command::SetMarkSeams: a finger on the model marks seams instead of painting; "Adjust placement" goes, the two being exclusive. */
    fun setTextureUvMarkSeams(on: Boolean) = updateTexture { mode ->
        mode.copy(
            adjustPlacement = if (on) false else mode.adjustPlacement,
            uvEditor = mode.uvEditor?.let { it.copy(markSeams = on, anchor = -1, ring = null) },
        )
    }

    /** Command::SetSeamPath: two taps mark the shortest path between them; the start is picked anew. */
    fun setTextureUvSeamPath(on: Boolean) = updateTexture { mode -> mode.copy(uvEditor = mode.uvEditor?.let { it.copy(seamPath = on, anchor = -1, ring = null) }) }

    /**
     * Command::SetBackground: the height map goes back to whichever of
     * Normal and Fast was showing; the checker and the distortion are views
     * of their own.
     */
    fun setTextureUvBackground(background: Int) {
        val texture = textureOpen()?.texture ?: return
        val kind = when (background) {
            1 -> TextureViewKind.CHECKER
            2 -> TextureViewKind.DISTORTION
            else -> TextureViewKind.FAST.takeIf { texture.shadedView == TextureViewKind.FAST }
        }
        if (kind == texture.shadedView) return
        updateTexture { mode ->
            mode.copy(
                shadedView = kind,
                viewFile = null,
                normalView = if (kind != null) false else mode.normalView,
                preview = if (kind != null) null else mode.preview,
                previewColors = if (kind != null) emptyList() else mode.previewColors,
                subdivision = if (kind != null) null else mode.subdivision,
            )
        }
        showTextureViews()
    }

    /** Command::SelectionChanged: the selected islands, shown on the model. */
    fun selectTextureIslands(selection: List<Int>, primary: Int) {
        updateTexture { mode ->
            mode.copy(uvEditor = mode.uvEditor?.let { it.copy(selection = selection, primary = primary, highlight = islandHighlight(it.geometry, selection)) })
        }
        viewModelScope.launch { followTextureIslands(null) }
    }

    /**
     * on_island_edited(): an island gesture moves the islands in the pane
     * and their relief in the Fast view as it goes, and is kept once the
     * fingers let go (one step of Undo, "Move texture island").
     */
    fun dragTextureIslands(drag: TextureUvDrag, finished: Boolean) {
        val texture = textureOpen()?.texture ?: return
        val slot = texture.active?.settings?.slot ?: return
        if (!finished) return updateTexture { mode -> mode.copy(uvEditor = mode.uvEditor?.copy(drag = drag)) }
        if (texture.busy) return updateTexture { mode -> mode.copy(uvEditor = mode.uvEditor?.copy(drag = null)) }
        updateTexture { mode -> mode.copy(uvEditor = mode.uvEditor?.copy(drag = drag)) }
        runTextureUvEdit(
            TextureLayerEdit.Uv(
                slot,
                TextureUvCommand.MOVE_ISLANDS,
                island = drag.island,
                selection = drag.selection,
                offsetU = drag.offsetU,
                offsetV = drag.offsetV,
                rotation = drag.rotation,
                scale = drag.scale,
            ),
        )
    }

    /** on_uv_vertex_edited(): vertices or edges moved by hand, kept as the layer's UV edits ("Edit texture UV"). */
    fun editTextureUvVertices(vertices: List<Int>, uvs: List<Double>) {
        val slot = textureOpen()?.texture?.active?.settings?.slot ?: return
        runTextureUvEdit(TextureLayerEdit.Uv(slot, TextureUvCommand.EDIT_VERTICES, vertices = vertices, vertexUvs = uvs))
    }

    /**
     * run_uv_command(): Unwrap, Average scale, Cut, Join and Unjoin of the
     * island picked last, Clear seams, Clear UV edits, the seam angle and
     * "Connect islands" ([value]).
     */
    fun textureUvCommand(command: TextureUvCommand, value: Double = 0.0) {
        val texture = textureOpen()?.texture ?: return
        val slot = texture.active?.settings?.slot ?: return
        val editor = texture.uvEditor
        runTextureUvEdit(TextureLayerEdit.Uv(slot, command, island = editor?.primary ?: -1, selection = editor?.selection.orEmpty(), value = value))
    }

    /**
     * A UV editor command on the object, the views and the pane built anew
     * after it; each is a step of Undo as the gizmo's TakeSnapshot makes it,
     * but Unwrap, the seam angle and "Connect islands", which take none.
     */
    private fun runTextureUvEdit(edit: TextureLayerEdit.Uv, after: suspend (ScenePath) -> Unit = {}) = withTexturePaintingClosed { mesh ->
        val record = edit.command != TextureUvCommand.UNWRAP && edit.command != TextureUvCommand.SEAM_ANGLE && edit.command != TextureUvCommand.CONNECT_ISLANDS
        editTexture(mesh, edit, record = record, refresh = true)
        after(mesh)
        null
    }

    /**
     * on_mouse_seam(): a finger on the model while marking seams toggles the
     * edge under it (toggle_seam_at()); with Path, the first marks where the
     * path starts and each next one seams the shortest path to it and starts
     * the next from there (mark_seam_path()).
     */
    private fun markTextureSeam(ray: PaintRay) {
        val texture = textureOpen()?.texture ?: return
        val editor = texture.uvEditor ?: return
        val slot = texture.active?.settings?.slot ?: return
        if (!editor.seamPath) {
            return runTextureUvEdit(TextureLayerEdit.Uv(slot, TextureUvCommand.TOGGLE_SEAM, ray = ray, instance = textureInstance()))
        }
        val pickStart: suspend (ScenePath) -> Unit = { mesh ->
            val picked = refreshTextureUv(mesh, ray)
            if (picked >= 0) updateTexture { mode -> mode.copy(uvEditor = mode.uvEditor?.copy(anchor = picked)) }
        }
        if (editor.anchor < 0) {
            withTexturePaintingClosed { mesh ->
                pickStart(mesh)
                null
            }
        } else {
            runTextureUvEdit(TextureLayerEdit.Uv(slot, TextureUvCommand.SEAM_PATH, ray = ray, instance = textureInstance(), anchor = editor.anchor), pickStart)
        }
    }

    /**
     * "Adjust placement": turned on, the strokes are kept with the object and
     * the handle anchored on the active layer's paint (update_adjust_anchor());
     * with nothing painted with it, it stays off and says so.
     */
    fun toggleTextureAdjust() {
        val texture = textureOpen()?.texture ?: return
        if (texture.adjustPlacement) return updateTexture { it.copy(adjustPlacement = false, adjustNeedsPaint = false) }
        val tool = textureDisplacement ?: return
        withTexturePaintingClosed { mesh ->
            when (val outcome = tool.state(mesh)) {
                is TextureDisplacementOutcome.Success -> showTexture(outcome.state)
                is TextureDisplacementOutcome.Failure -> textureFailed(outcome.message)
            }
            val anchored = textureOpen()?.texture?.active?.anchor != null
            updateTexture { it.copy(adjustPlacement = anchored, adjustNeedsPaint = !anchored) }
            null
        }
    }

    /**
     * The handle dragged, pinched or twisted: the active layer takes the
     * placement at once, and keeps it once the fingers let go
     * (on_mouse_adjust_texture()'s LeftUp).
     */
    fun adjustTexture(touch: TextureAdjustTouch) {
        val layer = textureOpen()?.texture?.active ?: return
        val settings = layer.settings.copy(offsetU = touch.offsetU, offsetV = touch.offsetV, tileSize = touch.tileSize, rotation = touch.rotation)
        setTextureLayer(settings, commit = touch.finished)
    }

    /** Bake: the relief becomes the object's geometry, and the tool goes on on the baked object. */
    fun bakeTexture() {
        if (textureOpen()?.texture?.painted != true) return
        runTextureJob(TextureJob.Bake())
    }

    /**
     * Bake, or one of Pro mode's mesh buttons (queue_prepare(), subdivide_model(),
     * smooth_model()): the object takes the new meshes as one step of Undo, and
     * the tool goes on on it, the subdivision's preview made anew when it shows.
     */
    private fun runTextureJob(job: TextureJob, after: (TextureToolMode) -> TextureToolMode = { it }) {
        val tool = textureDisplacement ?: return
        val subdividing = textureOpen()?.texture?.subdivision != null
        withTexturePaintingClosed { mesh ->
            updateTexture { it.copy(baking = job is TextureJob.Bake, progress = 0, preview = null, previewColors = emptyList()) }
            val changed = tool.bake(mesh, { percent -> updateTexture { it.copy(progress = percent) } }, job)
            updateTexture { after(it.copy(baking = false, progress = null)) }
            val now = changed ?: mesh
            when (val outcome = tool.state(now)) {
                is TextureDisplacementOutcome.Success -> showTexture(outcome.state)
                is TextureDisplacementOutcome.Failure -> textureFailed(outcome.message)
            }
            if (subdividing) previewSubdivision(now)
            // The post-bake refresh of the "Normal" view, the other views and the UV editor.
            buildTextureViews(now)
            changed
        }
    }

    /** The header's Standard / Pro: Standard pins the mesh preparation to its recipe and closes the subdivision's preview. */
    fun setTexturePro(pro: Boolean) {
        val texture = textureOpen()?.texture ?: return
        if (texture.busy || texture.options.pro == pro) return
        val options = texture.options.copy(panelMode = if (pro) 1 else 0, activeSlot = texture.activeSlot)
        updateTexture { mode ->
            mode.copy(
                options = options,
                mesh = if (pro) mode.mesh else mode.mesh.pinned(),
                subdivision = if (pro) mode.subdivision else null,
            ).seeded()
        }
        // apply_standard_mode_presets() changes what the view shows.
        withTexturePaintingClosed { mesh -> editTexture(mesh, TextureLayerEdit.SetOptions(options), record = false, refresh = true) }
    }

    /** Pro mode's "Result" and the colour card: the stack's options, kept with the object once [commit]. */
    fun setTextureOptions(options: TextureStackOptions, commit: Boolean = true) {
        updateTexture { it.copy(options = options) }
        if (!commit) return refreshTextureLive()
        withTexturePaintingClosed { mesh -> editTexture(mesh, TextureLayerEdit.SetOptions(options)) }
    }

    /** A "Result" slider let go: the options as the state has them now. */
    fun commitTextureOptions() {
        val options = textureOpen()?.texture?.options ?: return
        withTexturePaintingClosed { mesh -> editTexture(mesh, TextureLayerEdit.SetOptions(options)) }
    }

    /** Pro mode's subdivision and remesh controls; with the subdivision's preview shown, it follows them once [commit]. */
    fun setTextureMesh(controls: TextureMeshControls, commit: Boolean = true) {
        val texture = textureOpen()?.texture ?: return
        updateTexture { it.copy(mesh = controls).seeded() }
        if (commit && texture.subdivision != null) rebuildSubdivisionPreview()
    }

    /** A subdivision slider let go. */
    fun commitTextureMesh() {
        if (textureOpen()?.texture?.subdivision != null) rebuildSubdivisionPreview()
    }

    /** "Preview subdivision" / "Hide preview". */
    fun toggleSubdivisionPreview() {
        val texture = textureOpen()?.texture ?: return
        if (texture.subdivision != null) return updateTexture { it.copy(subdivision = null) }
        updateTexture { it.copy(subdivision = TextureSubdivision(), normalView = false, preview = null, previewColors = emptyList()) }
        rebuildSubdivisionPreview()
    }

    private fun rebuildSubdivisionPreview() = withTexturePaintingClosed { mesh ->
        previewSubdivision(mesh)
        null
    }

    /** rebuild_subdivide_preview(): what Subdivide would make of the first model part, drawn as a wireframe. */
    private suspend fun previewSubdivision(mesh: ScenePath) {
        val tool = textureDisplacement ?: return
        val texture = textureOpen()?.texture ?: return
        val outcome = tool.preview(mesh, job = texture.mesh.subdivisionJob())
        updateTexture { mode ->
            if (mode.subdivision == null) return@updateTexture mode
            val shown = (outcome as? TextureDisplacementPreviewOutcome.Success)?.let { preview ->
                TextureSubdivision(preview.volumes.firstOrNull() ?: -1, preview.meshes.firstOrNull(), preview.triangles)
            }
            mode.copy(subdivision = shown ?: TextureSubdivision())
        }
        if (outcome is TextureDisplacementPreviewOutcome.Failure) textureFailed(outcome.message)
    }

    /** "Subdivide": the painted area refined, or every part split [TextureMeshControls.count] times, which then goes back to 0. */
    fun subdivideTexture() {
        val controls = textureOpen()?.texture?.mesh ?: return
        if (controls.adaptive) {
            runTextureJob(controls.subdivisionJob())
        } else {
            runTextureJob(controls.subdivisionJob()) { it.copy(mesh = it.mesh.copy(count = 0)) }
        }
    }

    /** "Remesh" */
    fun remeshTexture() {
        val controls = textureOpen()?.texture?.mesh ?: return
        runTextureJob(TextureJob.Remesh(controls.remeshEdgeMm, if (controls.keepSharpEdges) controls.sharpAngleDeg else 0.0))
    }

    /** "Smooth baked mesh now" */
    fun smoothTextureMesh() = runTextureJob(TextureJob.Smooth)

    /** "Select whole model": every face of the model painted with the active layer. */
    fun selectWholeTextureModel() {
        val slot = textureOpen()?.texture?.active?.settings?.slot ?: return
        withTexturePaintingClosed { mesh -> editTexture(mesh, TextureLayerEdit.SelectWholeModel(slot)) }
    }

    /** The copy the tool paints, whose placement a view projection is seen from. */
    private fun textureInstance(): Int = state.value.selectedCopy?.id?.instance ?: 0

    /**
     * The active layer's Mapping. Choosing "From view" captures the view the
     * moment it is chosen (capture_view_projection()), from [camera].
     */
    fun setTextureMapping(projection: TextureProjection, camera: TextureCamera?) {
        val layer = textureOpen()?.texture?.active ?: return
        val settings = layer.settings.copy(projection = projection)
        // Unwrap and its tools live in the UV editor's pane, so picking it opens the pane.
        if (projection == TextureProjection.LSCM) updateTexture { it.copy(uvEditor = it.uvEditor ?: TextureUvEditorMode()) }
        if (projection != TextureProjection.VIEW_PROJECTED || camera == null) return setTextureLayer(settings)
        updateTexture { mode -> mode.copy(layers = mode.layers.map { if (it.settings.slot == settings.slot) it.copy(settings = settings) else it }, preview = null) }
        withTexturePaintingClosed { mesh ->
            editTexture(mesh, TextureLayerEdit.ProjectView(settings.slot, camera, textureInstance(), settings = settings, capture = true))
        }
    }

    /** "Capture current view": the projector re-laid from [camera], the visible faces painted with "Project only on visible". */
    fun captureTextureView(camera: TextureCamera) {
        val texture = textureOpen()?.texture ?: return
        val slot = texture.active?.settings?.slot ?: return
        updateTexture { it.copy(preview = null) }
        withTexturePaintingClosed { mesh ->
            editTexture(mesh, TextureLayerEdit.ProjectView(slot, camera, textureInstance(), capture = true, visibleOnly = texture.projectOnlyVisible))
        }
    }

    /** "Project only on visible": turned on, the faces visible from [camera] replace the layer's paint. */
    fun setTextureProjectOnlyVisible(on: Boolean, camera: TextureCamera?) {
        val slot = textureOpen()?.texture?.active?.settings?.slot ?: return
        updateTexture { it.copy(projectOnlyVisible = on) }
        if (!on || camera == null) return
        updateTexture { it.copy(preview = null) }
        withTexturePaintingClosed { mesh -> editTexture(mesh, TextureLayerEdit.ProjectView(slot, camera, textureInstance(), visibleOnly = true)) }
    }

    /** "Projection frame": the frame shown over the 3D view, or put away. */
    fun toggleTextureFrame() = updateTexture { it.copy(frame = if (it.frame == null) TextureProjectionFrame() else null) }

    /** The frame dragged, resized or made more or less solid. */
    fun setTextureFrame(frame: TextureProjectionFrame) = updateTexture { if (it.frame == null) it else it.copy(frame = frame) }

    /** "Apply projection frame": the texture projected through the frame from [camera], the faces inside it painted. */
    fun applyTextureFrame(camera: TextureCamera) {
        val texture = textureOpen()?.texture ?: return
        val slot = texture.active?.settings?.slot ?: return
        val rect = texture.frame?.rect ?: return
        updateTexture { it.copy(preview = null) }
        withTexturePaintingClosed { mesh -> editTexture(mesh, TextureLayerEdit.ProjectView(slot, camera, textureInstance(), frameRect = rect)) }
    }

    /** The frame's "Clear": back to the plain projection from the view's axes, tiled again. */
    fun clearTextureFrame() {
        val layer = textureOpen()?.texture?.active ?: return
        setTextureLayer(layer.settings.copy(viewProjective = false, tile = true))
    }

    /** The image-adjustment panel's picture being made, one at a time. */
    private var textureAdjustJob: Job? = null

    /** "Adjust image" (open_image_adjust()) of the layer at [slot]. */
    fun openTextureAdjust(slot: Int) {
        val texture = textureOpen()?.texture ?: return
        if (texture.layers.none { it.settings.slot == slot && it.image != null }) return
        updateTexture { it.copy(adjusting = TextureImageAdjusting(slot)) }
        refreshTextureAdjustImage()
    }

    /** The panel's sliders: the picture follows them; once [commit], so does a shown "Normal" view. */
    fun setTextureAdjust(adjust: TextureImageAdjust, commit: Boolean = true) {
        val texture = textureOpen()?.texture ?: return
        if (texture.adjusting == null) return
        updateTexture { mode -> mode.copy(adjusting = mode.adjusting?.copy(adjust = adjust)) }
        refreshTextureAdjustImage()
        if (commit && texture.normalView) showTextureNormalView() else if (!commit) refreshTextureLive()
    }

    /** A panel slider let go: the model follows when its "Normal" view shows. */
    fun commitTextureAdjust() {
        if (textureOpen()?.texture?.normalView == true) showTextureNormalView()
    }

    /** Cancel, or the panel closed: the layer is as it was (close_image_adjust()). */
    fun closeTextureAdjust() {
        val texture = textureOpen()?.texture ?: return
        val adjusted = texture.adjusting?.adjust?.identity == false
        updateTexture { it.copy(adjusting = null) }
        if (adjusted && texture.normalView) showTextureNormalView()
    }

    /** "Save as copy" (commit_image_adjust()): the adjusted image joins the user's textures and the layer takes it. */
    fun saveTextureAdjust() {
        val texture = textureOpen()?.texture ?: return
        val adjusting = texture.adjusting ?: return
        if (adjusting.adjust.identity) return closeTextureAdjust()
        val tool = textureDisplacement ?: return
        updateTexture { it.copy(adjusting = null) }
        withTexturePaintingClosed { mesh ->
            editTexture(mesh, TextureLayerEdit.AdjustImage(adjusting.slot, adjusting.adjust))
            val library = tool.library()
            updateTexture { it.copy(library = library) }
            null
        }
    }

    /** update_image_adjust_preview(): one picture at a time, the last sliders' values once it is done. */
    private fun refreshTextureAdjustImage() {
        if (textureAdjustJob?.isActive == true) return
        val tool = textureDisplacement ?: return
        textureAdjustJob = viewModelScope.launch {
            while (true) {
                val open = textureOpen() ?: return@launch
                val adjusting = open.texture?.adjusting ?: return@launch
                val outcome = tool.preview(open.mesh, job = TextureJob.AdjustImage(adjusting.slot, adjusting.adjust))
                val image = (outcome as? TextureDisplacementPreviewOutcome.Success)?.image
                val now = textureOpen()?.texture?.adjusting
                updateTexture { mode ->
                    mode.copy(adjusting = mode.adjusting?.let { shown -> if (shown.slot == adjusting.slot) shown.copy(image = image ?: shown.image) else shown })
                }
                if (now == null || now.adjust == adjusting.adjust || now.slot != adjusting.slot) return@launch
            }
        }
    }

    /** "Stop" of the view or the bake. */
    fun stopTexture() {
        textureDisplacement?.cancel()
    }

    private fun showStrokes(outcome: PaintingOutcome) {
        val surface = (outcome as? PaintingOutcome.Success)?.surface ?: return
        view.update { state ->
            state.painting?.let {
                val painted = surface.states.isNotEmpty()
                // The active layer's mask is the one painted: its row and Bake follow the stroke at once.
                val texture = it.texture?.let { texture ->
                    texture.copy(layers = texture.layers.map { layer -> if (layer.settings.slot == texture.activeSlot) layer.copy(painted = painted) else layer })
                }
                state.copy(painting = it.copy(painted = painted, canUndo = surface.canUndo, canRedo = surface.canRedo, texture = texture))
            } ?: state
        }
    }

    private fun select(id: PlateInstanceId?, selected: ModelInspection?) {
        val before = plate.value.selectedInstance
        selectPlateObject(id)
        view.update { view ->
            view.copy(rotationStart = if (id != before) (if (view.assemblyView) id?.let(::assembleOf) else selected?.placement) else view.rotationStart)
        }
    }

    /**
     * GLGizmosManager::refresh_on_off_state() and the open gizmo's
     * data_changed(): a tool the selection no longer takes closes, and the
     * painting tools, the cut and the mesh boolean go over to the copy
     * selected now (update_from_model_object(), update_bb()).
     */
    private fun refreshTools(tools: ToolActivity) {
        val moved = refreshedTools?.let { it.copy != tools.copy } ?: false
        refreshedTools = tools
        val current = view.value
        current.gizmo?.let { open -> if (!tools.allows(open)) view.update { it.copy(gizmo = null) } }
        current.painting?.let { open ->
            when {
                !(if (open.kind == PaintKind.COLOR) tools.colorPainting else tools.singleFullInstance) -> closePainting()
                moved -> {
                    closePainting()
                    reopenOn(tools) { togglePainting(open.kind) }
                }
            }
        }
        current.cut?.let { open ->
            when {
                !tools.cut -> closeCut()
                tools.copy != PlateInstanceId(open.mesh, open.instance) -> {
                    closeCut()
                    reopenOn(tools) { toggleCut() }
                }
            }
        }
        current.meshBoolean?.let { open ->
            val copy = tools.copy
            when {
                !tools.meshBoolean || copy == null -> closeMeshBoolean()
                // GLGizmoMeshBoolean::on_render(): another object starts the picks over.
                copy.mesh != open.copy.mesh -> view.update { it.copy(meshBoolean = MeshBooleanMode(copy)) }
                copy != open.copy -> view.update { state -> state.copy(meshBoolean = state.meshBoolean?.copy(copy = copy)) }
            }
        }
        current.measure?.let { open -> if (!(if (open.assembly != null) tools.assembly else tools.measure)) closeMeasure() }
    }

    /** [open] a tool again once the page's state has the selection [tools] are of, unless it changed again meanwhile. */
    private fun reopenOn(tools: ToolActivity, open: () -> Unit) {
        viewModelScope.launch {
            state.first { it.tools == tools }
            if (refreshedTools == tools) open()
        }
    }

    /** A gizmo's toolbar icon opens the gizmo, or closes it when it is open. */
    fun toggleGizmo(type: PlateGizmo) {
        val state = state.value
        if (!state.canOpen(type)) return
        // GLGizmosManager::activate_gizmo(): the gizmo open before closes.
        openSimplify.close()
        closeCut()
        closePainting()
        closeMeshBoolean()
        closeEmbossTools()
        editLayerHeights.enable(false)
        view.update { view ->
            view.copy(
                gizmo = if (state.gizmo == type) null else type,
                rotationStart = state.selectedCopy?.let { copy -> if (view.assemblyView) assembleOf(copy.id) else copy.instance.inspection.placement },
                volumeRotationStart = state.selectedVolume?.matrix,
                // on_set_state(): a gizmo that opens takes the coordinates of the selection anew (change_cs_by_selection()).
                moveObjectCoordinatesCopy = null,
                moveWorldVolume = null,
                volumeScaleCoordinates = null,
                // Another toolbar item closes the arrange options.
                arrangeOptionsOpen = false,
            )
        }
    }

    /** The Arrange toolbar item opens its options window, or closes it; a gizmo closes. */
    fun toggleArrangeOptions() {
        if (!state.value.canArrange) return
        editLayerHeights.enable(false)
        view.update { it.copy(arrangeOptionsOpen = !it.arrangeOptionsOpen, gizmo = null) }
    }

    /**
     * The toolbar's Text (GLGizmoEmboss::on_shortcut_key()): the tool closes
     * when open; it opens on the selected text volume, or a text is added to
     * the selected object where [hit] says, or the plate gets an object of a
     * text standing at [bedPoint] when nothing is selected.
     */
    fun toggleText(hit: SurfaceHit?, bedPoint: Point2?, defaultText: String) {
        if (view.value.text != null) return closeText()
        val state = plate.value
        state.selectedEmbossVolume(EmbossKind.TEXT)?.let { return openText(it) }
        val copy = this.state.value.selectedCopy
        if (copy == null) {
            createText(EmbossPlacement.onBed(bedPoint), VolumeType.PART, defaultText)
        } else {
            createText(placementOn(copy.id, hit), VolumeType.PART, defaultText)
        }
    }

    /**
     * MenuFactory's "Text" of "Add part", "Add negative part" or "Add
     * modifier" over the copy at [copy]: the text joins it where [hit] says,
     * beside it without a hit; over empty space ([copy] null), an object of a
     * text stands at [bedPoint].
     */
    fun addText(copy: Int?, type: VolumeType, hit: SurfaceHit?, bedPoint: Point2?, defaultText: String) {
        val id = copy?.let { state.value.sceneCopies.getOrNull(it)?.id }
        createText(if (id == null) EmbossPlacement.onBed(bedPoint) else placementOn(id, hit), type, defaultText)
    }

    /** The object list's "Add part" > "Text": the canvas places it as [addText] without a position. */
    fun addRequestedText(request: EmbossRequest.Add, hit: SurfaceHit?, bedPoint: Point2?, defaultText: String) {
        requestEmboss.done()
        if (request.kind != EmbossKind.TEXT) return
        val mesh = request.mesh
        createText(if (mesh == null) EmbossPlacement.onBed(bedPoint) else placementOn(PlateInstanceId(mesh, 0), hit), request.type, defaultText)
    }

    /** The menus' "Edit text" over a volume. */
    fun editText(volume: ObjectPartId) = openText(volume)

    private fun placementOn(copy: PlateInstanceId, hit: SurfaceHit?): EmbossPlacement {
        val index = plate.value.objects.indexOfFirst { it.mesh == copy.mesh }
        return EmbossPlacement(index, copy.instance, hit?.position, hit?.normal)
    }

    /**
     * GLGizmoEmboss::create_volume(): init_create() makes no text on a part of
     * a cut, and takes the stored style without the window's changes.
     */
    private fun createText(placement: EmbossPlacement, type: VolumeType, defaultText: String) {
        if (!state.value.canEditPlate) return
        if (placement.objectIndex >= 0 && plate.value.objects.getOrNull(placement.objectIndex)?.isCut == true) return
        viewModelScope.launch {
            loadFamilies()
            val style = discardStyleChanges() ?: return@launch
            // The tool leaves the text it was open on for the new one.
            closeText()
            closeOtherTools()
            val created = emboss.create(placement, type, defaultText, style) ?: return@launch
            openText(created, style)
        }
    }

    /**
     * The tool opens on the text [volume] (GLGizmoEmboss::set_volume_by_selection()):
     * its text and style as the engine reads them, the font the phone's own
     * when it has it, by its file or else its face name, or unknown.
     */
    private fun openText(volume: ObjectPartId, created: TextStyle? = null) {
        closeSvg()
        closeOtherTools()
        view.update { it.copy(text = TextMode(volume, text = "", style = created ?: TextStyle("", ""), busy = true)) }
        viewModelScope.launch {
            val described = (emboss.describe(volume) as? EmbossVolumeOutcome.Success)?.volume
            if (described == null || described.kind != EmbossKind.TEXT) {
                view.update { if (it.text?.volume == volume) it.copy(text = null) else it }
                return@launch
            }
            val families = loadFamilies()
            val faces = families.flatMap(TextFontFamily::faces)
            var style = described.style
            var unknown = false
            if (faces.none { it.path == style.fontPath && it.index == (style.collectionNumber ?: 0) }) {
                // get_installed_face_name(): another computer's font, found by its face name.
                val installed = families.firstOrNull { it.name.equals(style.faceName, ignoreCase = true) }?.faces?.firstOrNull()
                if (installed != null) {
                    style = style.copy(fontPath = installed.path, collectionNumber = installed.index.takeIf { it > 0 })
                } else {
                    unknown = true
                }
            }
            // Find style in stored styles
            val stored = ensureStyles()?.styles.orEmpty()
            val found = stored.indexOfFirst { it.name == style.name }
            if (found < 0) {
                // style was not found
                styleIndex = null
            } else if (loadStyle(found) == null) {
                // can`t load stored style
                eraseStyle(found)
                styleIndex = null
            }
            view.update { state ->
                val open = state.text?.takeIf { it.volume == volume } ?: return@update state
                state.copy(
                    text = open.copy(
                        text = described.text,
                        style = style,
                        described = described,
                        styles = styleList?.styles.orEmpty(),
                        styleIndex = styleIndex,
                        unknownFont = unknown,
                        keepUp = textKeepUp,
                        busy = false,
                    ),
                )
            }
        }
    }

    /**
     * The tool turned off (on_set_state()): "Done" (reset_all_gizmos()), the
     * toolbar's Text, or another tool; an empty text stays as it is.
     */
    fun closeText() {
        if (view.value.text == null) return
        view.update { it.copy(text = null) }
        // on_set_state(): the styles' order and the active one go into the app configuration.
        viewModelScope.launch { storeStyles() }
    }

    /**
     * GLGizmoEmboss::close(), as the selection leaves the text
     * (data_changed(), on_mouse_change_selection()): an empty text goes, its
     * object with it when it is the object's only part, and the tool closes.
     */
    private fun leaveText() {
        val open = view.value.text ?: return
        closeText()
        if (open.blank) {
            if (open.onlyPart) deletePlateObject(open.volume.mesh) else removeObjectPart(open.volume)
        }
    }

    /** The window's text input: the volume is embossed anew (when the text is not blank). */
    fun setText(text: String) = editText { it.copy(text = text) }

    /** A change of the style the window edits. */
    fun setTextStyle(change: (TextStyle) -> TextStyle) = editText { it.copy(style = change(it.style)) }

    /** GLGizmoEmboss::select_facename(): the [family]'s face of normal style and weight. */
    fun setTextFont(family: TextFontFamily) {
        val open = view.value.text ?: return
        val style = open.style.withFamily(family) ?: return
        editText { it.copy(unknownFont = false, style = style) }
    }

    /** draw_italic_button() */
    fun toggleTextItalic() = editText { mode -> mode.copy(style = mode.style.toggledItalic(fontFamilies.value)) }

    /** draw_bold_button() */
    fun toggleTextBold() = editText { mode -> mode.copy(style = mode.style.toggledBold(fontFamilies.value)) }

    /**
     * The window's style list (draw_style_list()): the stored style at
     * [index] becomes the tool's, with the text's turn and distance kept,
     * which fix_transformation() would change; a style whose font does not
     * load goes from the list, as the desktop app tells.
     */
    fun selectTextStyle(index: Int) {
        if (view.value.text == null) return
        viewModelScope.launch {
            val list = styleList ?: return@launch
            val style = loadStyle(index)
            if (style == null) {
                val name = list.styles.getOrNull(index)?.name ?: return@launch
                eraseStyle(index)
                view.update { it.copy(text = it.text?.copy(styles = styleList?.styles.orEmpty(), styleIndex = styleIndex, notice = TextNotice.InvalidStyle(name))) }
                return@launch
            }
            val open = view.value.text ?: return@launch
            val changed = open.copy(unknownFont = false, style = style, styles = styleList?.styles.orEmpty(), styleIndex = styleIndex)
            // fix_transformation(): the text turns and moves to the style's angle and distance.
            val turn = (style.angle ?: 0.0) - (open.style.angle ?: 0.0)
            val move = (style.distance ?: 0.0) - (open.style.distance ?: 0.0)
            if (sameOptional(open.style.angle, style.angle) && sameOptional(open.style.distance, style.distance)) {
                editText { changed }
            } else {
                view.update { it.copy(text = changed) }
                transformEmboss(EmbossTransform(rotate = turn, move = move), reEmboss = true, angleFromVolume = false)
            }
        }
    }

    /**
     * The Rotation slider let go: the text turns about its own Z axis to
     * [degrees] clockwise (do_local_z_rotate()), and its angle is measured
     * anew (calc_angle()).
     */
    fun rotateText(degrees: Double) {
        val open = view.value.text ?: return
        // convert back to radians and CCW
        var angle = -Math.toRadians(degrees)
        // Geometry::to_range_pi_pi()
        angle = atan2(sin(angle), cos(angle))
        val turn = angle - (open.style.angle ?: 0.0)
        if (abs(turn) < ANGLE_EPSILON) return
        transformEmboss(EmbossTransform(rotate = turn), reEmboss = false, angleFromVolume = true)
    }

    /**
     * The rotation ring let go (on_stop_dragging()): the text turns by [turn]
     * radians about its own Z axis, as the Rotation slider turns it, after the
     * snapshot "Text rotate", and its angle is measured anew
     * (volume_transformation_changed()).
     */
    fun turnText(turn: Double) {
        if (view.value.text == null || abs(turn) < ANGLE_EPSILON) return
        transformEmboss(EmbossTransform(rotate = turn), reEmboss = false, angleFromVolume = true)
    }

    /**
     * The From surface slider let go: the text moves along its own Z axis to
     * [distance] millimetres from the surface (do_local_z_move()); unset
     * moves it back onto it.
     */
    fun moveText(distance: Double?) {
        val open = view.value.text ?: return
        val move = (distance ?: 0.0) - (open.style.distance ?: 0.0)
        view.update { it.copy(text = it.text?.copy(style = open.style.copy(distance = distance))) }
        if (move == 0.0) return
        transformEmboss(EmbossTransform(move = move), reEmboss = false, angleFromVolume = false)
    }

    /** The lock beside Rotation: whether the text's up is kept as it faces the camera. */
    fun setTextKeepUp(keepUp: Boolean) {
        textKeepUp = keepUp
        view.update { it.copy(text = it.text?.copy(keepUp = keepUp)) }
    }

    /** "Set text to face camera" (face_selected_volume_to_camera()) with the camera at [eye]. */
    fun faceTextToCamera(eye: CameraEye?) {
        val camera = eye ?: return
        transformEmboss(
            EmbossTransform(cameraPosition = camera.position, cameraForward = camera.forward, perspective = camera.perspective, keepUp = textKeepUp),
            reEmboss = false,
            angleFromVolume = !textKeepUp,
        )
    }

    /** SurfaceDrag let go: the text takes [placement] in its object, and is embossed anew there (volume_transformation_changed()). */
    fun dragText(placement: Transform3) {
        val open = view.value.text ?: return
        viewModelScope.launch {
            textLock.withLock {
                view.update { it.copy(text = it.text?.copy(busy = true)) }
                val moved = emboss.update(open.volume, open.text, open.style, placement)
                finishTransform(open.volume, moved, angleFromVolume = !textKeepUp)
            }
        }
    }

    /**
     * The text turned and moved as [transform] says, embossed anew with the
     * window's text and style when [reEmboss] is set; its angle measured
     * anew from the volume when [angleFromVolume] is set.
     */
    private fun transformEmboss(transform: EmbossTransform, reEmboss: Boolean, angleFromVolume: Boolean) {
        val open = view.value.text ?: return
        val instance = plate.value.selectedInstances.firstOrNull { it.mesh == open.volume.mesh }?.instance ?: 0
        viewModelScope.launch {
            textLock.withLock {
                view.update { it.copy(text = it.text?.copy(busy = true)) }
                val now = view.value.text ?: return@withLock
                val moved = emboss.transform(open.volume, instance, transform, now.text, now.style, reEmboss)
                finishTransform(open.volume, moved, angleFromVolume)
            }
        }
    }

    /** The volume the text became, with its angle as the engine measures it when [angleFromVolume] is set. */
    private suspend fun finishTransform(volume: ObjectPartId, moved: ObjectPartId?, angleFromVolume: Boolean) {
        val described = moved?.takeIf { angleFromVolume }?.let { (emboss.describe(it) as? EmbossVolumeOutcome.Success)?.volume }
        view.update { state ->
            val now = state.text?.takeIf { it.volume == volume } ?: return@update state.copy(text = state.text?.copy(busy = false))
            state.copy(
                text = now.copy(
                    volume = moved ?: now.volume,
                    style = if (described != null) now.style.copy(angle = described.style.angle) else now.style,
                    described = described ?: now.described,
                    busy = false,
                ),
            )
        }
    }

    /** GLGizmoSVG::m_keep_up and m_keep_ratio, kept from one opening to the next. */
    private var svgKeepUp = true
    private var svgKeepRatio = true

    /** What the SVG document the picker gives next is for: a new SVG placed so, or another file of the open one. */
    private sealed interface SvgPick {
        data class Create(val placement: EmbossPlacement, val type: VolumeType) : SvgPick

        data class Change(val volume: ObjectPartId) : SvgPick
    }

    private var svgPick: SvgPick? = null

    /**
     * MenuFactory's "SVG" of "Add Primitive", "Add part", "Add negative part"
     * or "Add modifier": the SVG goes over the copy at [copy] where [hit] says,
     * beside it without a hit, or as an object at [bedPoint], once the picker
     * gives its file (choose_svg_file()).
     */
    fun chooseSvg(copy: Int?, type: VolumeType, hit: SurfaceHit?, bedPoint: Point2?) {
        val id = copy?.let { state.value.sceneCopies.getOrNull(it)?.id }
        svgPick = SvgPick.Create(if (id == null) EmbossPlacement.onBed(bedPoint) else placementOn(id, hit), type)
    }

    /** The object list's "Add part" > "SVG", which the canvas places as without a position. */
    fun chooseRequestedSvg(request: EmbossRequest.Add, hit: SurfaceHit?, bedPoint: Point2?) {
        requestEmboss.done()
        if (request.kind != EmbossKind.SVG) return
        val mesh = request.mesh
        svgPick = SvgPick.Create(if (mesh == null) EmbossPlacement.onBed(bedPoint) else placementOn(PlateInstanceId(mesh, 0), hit), request.type)
    }

    /** "Change file" of the SVG window: the picker's file replaces the open SVG's. */
    fun chooseSvgFile() {
        val open = view.value.svg ?: return
        svgPick = SvgPick.Change(open.volume)
    }

    /** The SVG document the picker gave, or none when it was cancelled. */
    fun svgPicked(document: String?) {
        val pick = svgPick ?: return
        svgPick = null
        if (document == null) return
        viewModelScope.launch {
            val file = emboss.importSvg(ExternalDocumentReference(document)) ?: return@launch
            when (pick) {
                is SvgPick.Create -> {
                    if (!state.value.canEditPlate) return@launch
                    closeText()
                    closeSvg()
                    closeOtherTools()
                    val created = emboss.createSvg(pick.placement, pick.type, file) ?: return@launch
                    openSvg(created)
                }
                is SvgPick.Change -> svgOperation { open -> emboss.updateSvg(open.volume, open.depth, open.useSurface, file.path) }
            }
        }
    }

    /** "Edit SVG" of the menus. */
    fun editSvg(volume: ObjectPartId) = openSvg(volume)

    /**
     * GLCanvas3D::on_mouse()'s double click on the volume drawn as the mesh
     * [key] of the copy at [index]: while no tool is open but moving,
     * rotating, scaling, the text's or the SVG's, a text is selected alone
     * and the text tool opens on it, an SVG the SVG tool; the open one follows
     * the selection itself.
     */
    fun doubleTapVolume(index: Int, key: String) {
        val current = view.value
        val manipulating = current.gizmo == PlateGizmo.MOVE || current.gizmo == PlateGizmo.ROTATE || current.gizmo == PlateGizmo.SCALE
        if (current.assemblyView || current.copy(gizmo = current.gizmo.takeUnless { manipulating }, text = null, svg = null).gizmoOpen) return
        val copy = state.value.sceneCopies.getOrNull(index) ?: return
        val plateObject = copy.plateObject
        val volume = when (key) {
            plateObject.mesh.value, copy.instance.inspection.mesh.value -> 0
            else -> plateObject.parts.indexOfFirst { it.mesh.value == key }.takeIf { it >= 0 }?.plus(1)
        } ?: return
        val part = ObjectPartId(copy.id.mesh, volume)
        val kind = plate.value.embossKindOf(part) ?: return
        // m_selection.add_volumes(Selection::Volume, { hover_volume_id })
        selectAssemblyVolume(index, key)
        when (kind) {
            EmbossKind.TEXT -> if (view.value.text == null) openText(part)
            EmbossKind.SVG -> if (view.value.svg == null) openSvg(part)
        }
    }

    /** GLGizmoSVG::set_volume_by_selection(): the window opens on the SVG [volume]. */
    private fun openSvg(volume: ObjectPartId) {
        closeText()
        closeOtherTools()
        view.update { it.copy(svg = SvgMode(volume, keepUp = svgKeepUp, keepRatio = svgKeepRatio)) }
        viewModelScope.launch { refreshSvg(volume, volume) }
    }

    /** The window closes (GLGizmoSVG::close()). */
    fun closeSvg() {
        if (view.value.svg == null) return
        view.update { it.copy(svg = null) }
    }

    /** The text and SVG tools close, as another gizmo opens; the measuring and brim ears tools too. */
    private fun closeEmbossTools() {
        closeText()
        closeSvg()
        closeMeasure()
        closeBrimEars()
    }

    /** What the engine tells of the SVG [volume] and its picture, for the window open on [open]. */
    private suspend fun refreshSvg(open: ObjectPartId, volume: ObjectPartId) {
        val described = (emboss.describe(volume) as? EmbossVolumeOutcome.Success)?.volume
        if (described == null || described.kind != EmbossKind.SVG) {
            view.update { if (it.svg?.volume == open) it.copy(svg = null) else it }
            return
        }
        val preview = (emboss.previewSvg(volume, SVG_PREVIEW_SIZE) as? SvgPreviewOutcome.Success)?.preview
        view.update { state ->
            val now = state.svg?.takeIf { it.volume == open } ?: return@update state
            state.copy(svg = now.copy(volume = volume, described = described, preview = preview, previewVersion = now.previewVersion + 1, busy = false))
        }
    }

    /** An edit of the open SVG by the engine; the window tells what the SVG became. */
    private fun svgOperation(edit: suspend (SvgMode) -> ObjectPartId?) {
        val open = view.value.svg ?: return
        viewModelScope.launch {
            textLock.withLock {
                view.update { it.copy(svg = it.svg?.copy(busy = true)) }
                val edited = edit(open) ?: open.volume
                refreshSvg(open.volume, edited)
            }
        }
    }

    /** The SVG turned, moved, sized or mirrored as [transform] says. */
    private fun transformSvg(transform: EmbossTransform) = svgOperation { open ->
        val instance = plate.value.selectedInstances.firstOrNull { it.mesh == open.volume.mesh }?.instance ?: 0
        emboss.transform(open.volume, instance, transform, "", TextStyle("", ""), reEmboss = false)
    }

    /** draw_depth() */
    fun setSvgDepth(depth: Double) {
        val open = view.value.svg ?: return
        val value = depth.coerceIn(SVG_DEPTH_MIN, SVG_DEPTH_MAX)
        if (abs(value - open.depth) < 1e-4) return
        svgOperation { emboss.updateSvg(it.volume, value, it.useSurface) }
    }

    /** draw_use_surface() */
    fun setSvgUseSurface(use: Boolean) = svgOperation { emboss.updateSvg(it.volume, it.depth, use) }

    /**
     * draw_size(): the SVG [width] or [height] millimetres, the other with it
     * while the ratio is locked; a change too small or too big is no change.
     */
    fun setSvgSize(width: Double?, height: Double?) {
        val open = view.value.svg ?: return
        val described = open.described ?: return
        val scale = when {
            width != null && described.width > 0.0 -> (width / described.width).let { ratio ->
                if (open.keepRatio) Vector3(ratio, ratio, 1.0) else Vector3(ratio, 1.0, 1.0)
            }
            height != null && described.height > 0.0 -> Vector3(1.0, height / described.height, 1.0)
            else -> return
        }
        if (!isValidScaleRatio(if (width != null) scale.x else scale.y)) return
        transformSvg(EmbossTransform(scale = scale))
    }

    /** The size's reset: the SVG unscaled again. */
    fun resetSvgSize() {
        val described = view.value.svg?.described ?: return
        transformSvg(EmbossTransform(scale = Vector3(1.0 / described.scaleWidth, 1.0 / described.scaleHeight, 1.0)))
    }

    /** The lock of the size: the ratio of width and height kept. */
    fun setSvgKeepRatio(keep: Boolean) {
        svgKeepRatio = keep
        view.update { it.copy(svg = it.svg?.copy(keepRatio = keep)) }
    }

    /** draw_distance(): the SVG [distance] millimetres from the surface; none moves it back onto it. */
    fun moveSvg(distance: Double?) {
        val open = view.value.svg ?: return
        val move = (distance ?: 0.0) - (open.distance ?: 0.0)
        if (move == 0.0) return
        transformSvg(EmbossTransform(move = move))
    }

    /** draw_rotation(): the SVG turned to [degrees] clockwise. */
    fun rotateSvg(degrees: Double) {
        val open = view.value.svg ?: return
        var angle = -Math.toRadians(degrees)
        angle = atan2(sin(angle), cos(angle))
        val turn = angle - (open.angle ?: 0.0)
        if (abs(turn) < ANGLE_EPSILON) return
        transformSvg(EmbossTransform(rotate = turn))
    }

    /** The rotation ring let go (on_stop_dragging()): the SVG turned by [turn] radians about its own Z axis, after "SVG rotate". */
    fun turnSvg(turn: Double) {
        if (view.value.svg == null || abs(turn) < ANGLE_EPSILON) return
        transformSvg(EmbossTransform(rotate = turn))
    }

    /** The rotation's reset. */
    fun resetSvgRotation() {
        val angle = view.value.svg?.angle ?: return
        transformSvg(EmbossTransform(rotate = -angle))
    }

    /** The lock beside Rotation: the SVG's up kept as it is dragged and faced to the camera. */
    fun setSvgKeepUp(keep: Boolean) {
        svgKeepUp = keep
        view.update { it.copy(svg = it.svg?.copy(keepUp = keep)) }
    }

    /** draw_mirroring() */
    fun mirrorSvg(axis: Axis) = transformSvg(EmbossTransform(mirror = axis))

    /** draw_face_the_camera() with the camera at [eye]. */
    fun faceSvgToCamera(eye: CameraEye?) {
        val camera = eye ?: return
        transformSvg(EmbossTransform(cameraPosition = camera.position, cameraForward = camera.forward, perspective = camera.perspective, keepUp = svgKeepUp))
    }

    /** SurfaceDrag let go: the SVG takes [placement] in its object, embossed anew on the surface. */
    fun dragSvg(placement: Transform3) = svgOperation { emboss.updateSvg(it.volume, it.depth, it.useSurface, placement = placement) }

    /** draw_model_type(): Join, Cut or Modifier; the last solid part keeps its type. */
    fun setSvgType(type: VolumeType) {
        val open = view.value.svg ?: return
        if (open.onlyPart || open.described?.type == type) return
        svgOperation { emboss.changeSvgType(it.volume, type, it.depth, it.useSurface) }
    }

    /** The reload button: the SVG from its file anew, or its path forgotten when the file is gone. */
    fun reloadSvg() {
        val path = view.value.svg?.preview?.svgPath?.takeIf(String::isNotEmpty) ?: return
        if (File(path).exists()) {
            svgOperation { emboss.updateSvg(it.volume, it.depth, it.useSurface, ModelPath(path)) }
        } else {
            forgetSvgPath()
        }
    }

    /** "Forget the file path" */
    fun forgetSvgPath() = svgOperation { emboss.editSvgFile(it.volume, SvgFileEdit.FORGET_PATH) }

    /** "Bake": the SVG becomes a part of no SVG, and the window closes. */
    fun bakeSvg() {
        val open = view.value.svg ?: return
        viewModelScope.launch {
            textLock.withLock {
                view.update { it.copy(svg = it.svg?.copy(busy = true)) }
                emboss.editSvgFile(open.volume, SvgFileEdit.BAKE)
                closeSvg()
            }
        }
    }

    /** The name "Save as" offers: the file's name, ".svg" after it. */
    fun svgSaveName(): String? = view.value.svg?.described?.svgName?.let { "$it.svg" }

    /** "Save as" into the [document] the user created. */
    fun saveSvgAs(document: String) {
        val name = svgSaveName() ?: return
        svgOperation { emboss.saveSvgAs(it.volume, name, ExternalDocumentReference(document)) }
    }

    /** "Collection" of a font file of several faces: the face at [index]. */
    fun setTextCollection(index: Int) = editText { it.copy(style = it.style.copy(collectionNumber = index.takeIf { at -> at > 0 })) }

    /** Reset (reset_to_default_style()): the first stored style. */
    fun resetTextStyle() = selectTextStyle(0)

    /**
     * draw_style_save_button() and draw_style_add_button() of a temporary
     * style (store_styles_to_app_config()): the stored style takes the
     * window's, or it joins the list under a name of its own; then the
     * styles are kept.
     */
    fun saveTextStyle() {
        val open = view.value.text ?: return
        viewModelScope.launch {
            val list = styleList ?: return@launch
            val index = styleIndex
            var current = open.style
            val styles = list.styles.toMutableList()
            if (index != null && index in styles.indices) {
                // update stored item
                styles[index] = current
            } else {
                // add new into stored list
                current = current.copy(name = makeUniqueName(styles, current.name))
                styleIndex = styles.size
                styles += current
            }
            styleList = list.copy(styles = styles)
            storeStyles()
            view.update { state -> state.copy(text = state.text?.copy(style = current, styles = styles, styleIndex = styleIndex)) }
        }
    }

    /**
     * draw_style_save_as_popup(): the window's style joins the list as [name]
     * (add_style()) and the styles are kept; the text takes the name, which
     * the popup edits in the volume's text configuration.
     */
    fun addTextStyle(name: String) {
        val open = view.value.text ?: return
        viewModelScope.launch {
            val list = styleList ?: return@launch
            val current = open.style.copy(name = makeUniqueName(list.styles, name))
            styleIndex = list.styles.size
            styleList = list.copy(styles = list.styles + current)
            storeStyles()
            editText { it.copy(style = current, styles = styleList?.styles.orEmpty(), styleIndex = styleIndex) }
        }
    }

    /**
     * draw_style_rename_popup(): the stored style and every text of the
     * plate in it take [name], and the styles are kept.
     */
    fun renameTextStyle(name: String) {
        if (view.value.text == null) return
        val index = styleIndex ?: return
        val old = styleList?.styles?.getOrNull(index)?.name ?: return
        viewModelScope.launch {
            textLock.withLock {
                view.update { it.copy(text = it.text?.copy(busy = true)) }
                val renamed = textStyles.renameInVolumes(old, name)
                styleList = styleList?.let { list ->
                    list.copy(styles = list.styles.mapIndexed { at, style -> if (at == index) style.copy(name = name) else style })
                }
                storeStyles()
                view.update { state ->
                    val now = state.text ?: return@update state
                    val volume = renamed[now.volume.mesh]?.let { mesh -> ObjectPartId(mesh, now.volume.index) } ?: now.volume
                    state.copy(text = now.copy(volume = volume, style = now.style.copy(name = name), styles = styleList?.styles.orEmpty(), busy = false))
                }
            }
        }
    }

    /**
     * draw_delete_style_button(): the style beside the tool's must load, or it
     * goes and the next one is tried; then the question, or the message that
     * the last style can't go.
     */
    fun askDeleteTextStyle() {
        if (view.value.text == null) return
        viewModelScope.launch {
            var changed = false
            var notice: TextNotice? = null
            var asked: String? = null
            while (true) {
                val list = styleList ?: break
                // NOTE: can't use previous loaded activ index -> erase could change index
                val active = styleIndex ?: break
                val next = if (active > 0) active - 1 else active + 1
                if (next >= list.styles.size) {
                    notice = TextNotice.LastStyle
                    break
                }
                // clean unactivable styles
                if (!textStyles.canLoad(list.styles[next])) {
                    eraseStyle(next)
                    changed = true
                    continue
                }
                asked = list.styles[active].name
                break
            }
            if (changed) storeStyles()
            view.update { state ->
                state.copy(text = state.text?.copy(styles = styleList?.styles.orEmpty(), styleIndex = styleIndex, notice = notice, deleting = asked))
            }
        }
    }

    /** The answer to draw_delete_style_button()'s question: Yes erases the style, and the text takes the one beside it. */
    fun deleteTextStyle(confirmed: Boolean) {
        view.update { it.copy(text = it.text?.copy(deleting = null)) }
        if (!confirmed) return
        viewModelScope.launch {
            val active = styleIndex ?: return@launch
            val next = if (active > 0) active - 1 else active + 1
            val style = loadStyle(next) ?: return@launch
            // delete style
            eraseStyle(active)
            storeStyles()
            editText { it.copy(unknownFont = false, style = style, styles = styleList?.styles.orEmpty(), styleIndex = styleIndex) }
        }
    }

    /** The window's message box closes. */
    fun dismissTextNotice() = view.update { it.copy(text = it.text?.copy(notice = null)) }

    /**
     * StyleManager::swap(), as dragging a style of the list over its
     * neighbour does; the order is kept when the tool closes.
     */
    fun swapTextStyles(first: Int, second: Int) {
        val list = styleList ?: return
        if (first !in list.styles.indices || second !in list.styles.indices) return
        val styles = list.styles.toMutableList()
        styles[first] = list.styles[second]
        styles[second] = list.styles[first]
        styleList = list.copy(styles = styles)
        // fix selected index
        styleIndex = when (styleIndex) {
            first -> second
            second -> first
            else -> styleIndex
        }
        view.update { it.copy(text = it.text?.copy(styles = styles, styleIndex = styleIndex)) }
    }

    /** "Advanced" opens or closes. */
    fun setTextAdvanced(open: Boolean) = view.update { it.copy(text = it.text?.copy(advanced = open)) }

    /** draw_model_type(): Join, Cut or Modifier; the last solid part keeps its type. */
    fun setTextType(type: VolumeType) {
        val open = view.value.text ?: return
        if (open.onlyPart || open.described?.type == type) return
        viewModelScope.launch {
            view.update { it.copy(text = it.text?.copy(busy = true)) }
            val changed = emboss.changeType(open.volume, type, open.text, open.style)
            view.update { state ->
                val now = state.text ?: return@update state
                state.copy(
                    text = now.copy(
                        volume = changed ?: now.volume,
                        described = now.described?.copy(type = if (changed != null) type else now.described.type),
                        busy = false,
                    ),
                )
            }
        }
    }

    private fun editText(change: (TextMode) -> TextMode) {
        val open = view.value.text ?: return
        val changed = change(open)
        view.update { it.copy(text = changed) }
        textEdits.trySend(changed)
    }

    private suspend fun loadFamilies(): List<TextFontFamily> =
        fontFamilies.value.ifEmpty { textFonts.families().also { fontFamilies.value = it } }

    /** StyleManager::init(), once: the styles, and the active one the tool's. */
    private suspend fun ensureStyles(): TextStyleList? {
        styleList?.let { return it }
        loadFamilies()
        val list = textStyles.init(styleNames) ?: return null
        styleList = list
        styleIndex = list.lastIndex
        return list
    }

    /** StyleManager::load_style(index): the stored style, the tool's and the last loaded; null when its font does not load. */
    private suspend fun loadStyle(index: Int): TextStyle? {
        val list = styleList ?: return null
        val style = list.styles.getOrNull(index) ?: return null
        if (!textStyles.canLoad(style)) return null
        styleIndex = index
        styleList = list.copy(lastIndex = index)
        return style
    }

    /**
     * StyleManager::discard_style_changes(): the stored style the tool's
     * came from, or else the last loaded; when it does not load, the first
     * style that does (load_valid_style()).
     */
    private suspend fun discardStyleChanges(): TextStyle? {
        val list = ensureStyles() ?: return null
        val index = styleIndex
        val loaded = if (index != null) loadStyle(index) else loadStyle(list.lastIndex)
        if (loaded != null) return loaded
        // try to save situation by load some font
        val valid = textStyles.loadValidStyle(list.styles, styleNames) ?: return null
        styleList = valid
        styleIndex = valid.lastIndex
        return valid.styles[valid.lastIndex]
    }

    /** StyleManager::erase(): the style leaves the list; the tool's index follows, or goes with it. */
    private fun eraseStyle(index: Int) {
        val list = styleList ?: return
        if (index !in list.styles.indices) return
        // fix selected index
        styleIndex = styleIndex?.let { at ->
            when {
                index < at -> at - 1
                index == at -> null
                else -> at
            }
        }
        styleList = list.copy(styles = list.styles.filterIndexed { at, _ -> at != index })
    }

    /** store_styles_to_app_config(false): the styles and the active one's index, the tool's or else the last loaded. */
    private suspend fun storeStyles() {
        val list = styleList ?: return
        textStyles.store(list.styles, styleIndex ?: list.lastIndex)
    }

    /** The text tool and the other tools of the canvas close each other, as GLGizmosManager opens one gizmo. */
    private fun closeOtherTools() {
        closeCut()
        closePainting()
        closeMeasure()
        closeBrimEars()
        closeMeshBoolean()
        openSimplify.close()
        editLayerHeights.enable(false)
        view.update { it.copy(gizmo = null, arrangeOptionsOpen = false) }
    }

    /**
     * The toolbar's Measure (GLGizmoMeasure): the tool opens on the selected
     * volumes, the other tools of the canvas closing first, or closes.
     */
    fun toggleMeasure() {
        val open = view.value.measure
        if (open != null && open.assembly == null) return closeMeasure()
        if (!state.value.canMeasure) return
        openMeasure(MeasureMode())
    }

    /**
     * The toolbar's Assemble (GLGizmoAssembly): the measuring tool's
     * selections in face to face mode, which assemble the selected volumes;
     * it opens on two volumes or more, or closes.
     */
    fun toggleAssembly() {
        val open = view.value.measure
        if (open?.assembly != null) return closeMeasure()
        if (!state.value.canAssemble) return
        // The gizmo's m_assembly_mode and m_flip_volume_2 are as it was left.
        openMeasure(MeasureMode(assembly = assemblyMode, flipVolume2 = assemblyFlip))
    }

    /**
     * One of the two tools opens, the other tools of the canvas closing; the
     * other of the two starts over. Each takes its entering and leaving
     * snapshots (GLGizmosManager::activate_gizmo()).
     */
    private fun openMeasure(mode: MeasureMode) {
        val switching = view.value.measure != null
        if (!switching) {
            closeOtherTools()
            closeEmbossTools()
        } else {
            measureFeatures.leave()
        }
        view.update { it.copy(measure = mode) }
        measureFeatures.enter()
        if (switching) measureCommands.trySend(MeasureCommand.Reset(MeasureReset.ALL))
    }

    /** "Mode" (switch_to_mode()): face to face or point to point, the selections starting over. */
    fun setAssemblyMode(mode: AssemblyMode) {
        val open = view.value.measure ?: return
        if (open.assembly == null || open.assembly == mode) return
        assemblyMode = mode
        view.update { state -> state.measure?.let { state.copy(measure = it.copy(assembly = mode, pointSelection = false)) } ?: state }
        measureCommands.trySend(MeasureCommand.Reset(MeasureReset.ALL))
    }

    /** The assembly tool's buttons and boxes: [action] on the second volume with its [values]. */
    fun assemble(action: AssemblyAction, values: List<Double> = emptyList()) {
        if (view.value.measure?.assembly != null) measureCommands.trySend(MeasureCommand.Assemble(action, values))
    }

    /** "Flip by Face 2": the box changes, and the second volume turns over (set_to_reverse_rotation()). */
    fun flipByFace2() {
        val open = view.value.measure?.takeIf { it.assembly != null } ?: return
        assemblyFlip = !open.flipVolume2
        view.update { state -> state.measure?.let { state.copy(measure = it.copy(flipVolume2 = !open.flipVolume2)) } ?: state }
        assemble(AssemblyAction.REVERSE_ROTATION, listOf(1.0))
    }

    /**
     * The toolbar's "Assembly View" (Plater::select_view_3D("Assemble")): the
     * assembly view shows in the 3D view's place with the selection, the tools
     * of the 3D view closing, as they are reset once it shows again.
     */
    fun openAssemblyView() {
        if (view.value.assemblyView || !state.value.canOpenAssemblyView) return
        closeCanvasTools()
        view.update { it.copy(assemblyView = true) }
    }

    /**
     * "Return" (_render_return_toolbar()): the 3D view shows again, every tool
     * reset (reset_all_states()), and the section with the clipper the view
     * releases.
     */
    fun returnFromAssemblyView() {
        if (!view.value.assemblyView) return
        closeCanvasTools()
        sectionPlane = null
        view.update { it.copy(assemblyView = false, assemblySection = null) }
    }

    /** "Explosion Ratio" (bbl_slider_float_style("##ratio_slider", ..., 1.0f, 3.0f)); the section's cut follows the volumes. */
    fun setExplosionRatio(ratio: Double) {
        view.update { it.copy(explosionRatio = ratio.coerceIn(MIN_EXPLOSION_RATIO, MAX_EXPLOSION_RATIO)) }
    }

    /** The plane the 3D view puts the assembly view's section at, which the engine cuts the spread volumes at. */
    fun setSectionPlane(normal: Vector3, offset: Double) {
        sectionPlane = normal to offset
        sectionPlanes.trySend(normal to offset)
    }

    /**
     * The assembly view's "Hide" or "Show" (Plater::set_selected_visible()):
     * the selected copies are drawn faint, or as they are again; a snapshot
     * marks it.
     */
    fun setAssemblyVisible(visible: Boolean) {
        val selected = plate.value.selectedInstances
        if (selected.isEmpty() || !view.value.assemblyView) return
        takeSnapshot()
        view.update { it.copy(assemblyHidden = if (visible) it.assemblyHidden - selected else it.assemblyHidden + selected) }
    }

    /** The assembly view's filament buttons (Plater::fill_color()): the selection prints with [filament]. */
    fun fillColor(filament: Int) {
        if (view.value.assemblyView) setExtruder.selected(filament)
    }

    /**
     * GLGizmosManager::reset_all_states() of the canvas the view leaves; the
     * variable layer height is the 3D view's and no gizmo, and stays.
     */
    private fun closeCanvasTools() {
        closeCut()
        closePainting()
        closeEmbossTools()
        openSimplify.close()
        view.update { it.copy(gizmo = null, arrangeOptionsOpen = false) }
    }

    /**
     * "Done" (reset_all_gizmos()): the tool closes, its steps one step of Undo
     * (reduce_noisy_snapshots()), and the engine lets the volumes go.
     */
    fun closeMeasure() {
        if (view.value.measure == null) return
        view.update { it.copy(measure = null) }
        measureFeatures.leave()
    }

    /** What a finger does on the 3D view while the tool is open. */
    fun measureTouch(touch: MeasureTouch) {
        if (view.value.measure != null) measureCommands.trySend(MeasureCommand.Touch(touch))
    }

    /** The window's reset buttons (reset_feature1(), reset_feature2()), and Delete's "Restart selection" (reset_all_feature()). */
    fun resetMeasure(reset: MeasureReset) {
        if (view.value.measure != null) measureCommands.trySend(MeasureCommand.Reset(reset))
    }

    /**
     * Esc (gizmo_event(SLAGizmoEventType::Escape)): the second selection
     * goes, or else the first; with none, the tool closes.
     */
    fun escapeMeasure() {
        val mode = view.value.measure ?: return
        when {
            mode.measurement.first == null -> closeMeasure()
            mode.measurement.second != null -> resetMeasure(MeasureReset.SECOND)
            else -> resetMeasure(MeasureReset.FIRST)
        }
    }

    /** The distance label's "Edit to scale": the box asks for the distance it read, [distance] millimetres. */
    fun editMeasureDistance(distance: Double) {
        view.update { state -> state.measure?.let { state.copy(measure = it.copy(editingDistance = distance)) } ?: state }
    }

    /** The box's Cancel. */
    fun cancelMeasureScale() {
        view.update { state -> state.measure?.let { state.copy(measure = it.copy(editingDistance = null)) } ?: state }
    }

    /**
     * "Scale all" (perform_scale()): the selection scaled so the distance
     * reads [value] where it read [current], both in the label's units; the
     * same value, or none above zero, scales nothing.
     */
    fun scaleMeasure(value: Double, current: Double) {
        cancelMeasureScale()
        if (value == current || value <= 0.0 || current <= 0.0) return
        if (view.value.measure != null) measureCommands.trySend(MeasureCommand.Scale(value / current))
    }

    /** Shift held or let go: a finger selects points on the features (EMode::PointSelection), or the features. */
    fun setMeasurePointSelection(on: Boolean) {
        view.update { state -> state.measure?.let { state.copy(measure = it.copy(pointSelection = on)) } ?: state }
    }

    /** The selections and what they measure; nothing is under the finger once it let go. */
    private fun showMeasurement(measurement: Measurement) {
        view.update { state -> state.measure?.let { state.copy(measure = it.copy(measurement = measurement, hover = null)) } ?: state }
    }

    /**
     * What the finger is on. A plane the engine told before comes without its
     * triangles, which the tool still has from the hover, the selection or
     * the measurement that told it.
     */
    private fun showMeasureHover(hover: MeasureHover) {
        view.update { state ->
            val mode = state.measure ?: return@update state
            val feature = hover.feature
            val shown = if (hover.unchanged && feature != null && feature.planeMesh == null) {
                val known = listOfNotNull(
                    mode.hover?.feature,
                    mode.measurement.hovered,
                    mode.measurement.first?.feature,
                    mode.measurement.first?.source,
                    mode.measurement.second?.feature,
                    mode.measurement.second?.source,
                ).firstOrNull { it.planeMesh != null && it.sameAs(feature) }
                hover.copy(feature = feature.copy(planeMesh = known?.planeMesh))
            } else {
                hover
            }
            state.copy(measure = mode.copy(hover = shown))
        }
    }

    /**
     * The toolbar's "Mesh Boolean" (GLGizmoMeshBoolean): the tool opens on the
     * selected copy, picking the source first (on_set_state()), the other
     * tools of the canvas closing first, or closes.
     */
    fun toggleMeshBoolean() {
        if (view.value.meshBoolean != null) return closeMeshBoolean()
        if (!state.value.canMeshBoolean) return
        val copy = plate.value.selectedInstances.singleOrNull() ?: return
        closeOtherTools()
        closeEmbossTools()
        view.update { it.copy(meshBoolean = MeshBooleanMode(copy)) }
    }

    /** GLGizmosManager::load() of the mesh boolean tool: open with the snapshot's picks, or closed. */
    private fun restoreMeshBoolean(picks: MeshBooleanPicks?) {
        if (picks == null) {
            if (view.value.meshBoolean != null) closeMeshBoolean()
            return
        }
        if (view.value.meshBoolean == null) {
            closeOtherTools()
            closeEmbossTools()
        }
        view.update {
            it.copy(
                meshBoolean = MeshBooleanMode(picks.copy, picks.operation, picks.selectingTool, picks.source, picks.tool),
                meshBooleanDeleteDifference = picks.deleteDifference,
                meshBooleanDeleteIntersection = picks.deleteIntersection,
            )
        }
    }

    /** "Done": the tool closes, and with it its warning (close_plater_warning_notification()). */
    fun closeMeshBoolean() {
        if (view.value.meshBoolean == null) return
        view.update { it.copy(meshBoolean = null) }
        if (plate.value.problem?.kind == PlateProblemKind.MESH_BOOLEAN_FAILED) dismissPlateProblem()
    }

    /**
     * gizmo_event(): the volume a finger picked becomes the source, after
     * which the tool is picked, or the tool; one volume is not both
     * (set_src_volume(), set_tool_volume()).
     */
    fun pickMeshBooleanVolume(key: String) {
        val mode = view.value.meshBoolean ?: return
        val target = plate.value.objects.firstOrNull { it.mesh == mode.copy.mesh } ?: return
        val index = if (target.mesh.value == key) 0 else target.parts.indexOfFirst { it.mesh.value == key }.takeIf { it >= 0 }?.plus(1) ?: return
        view.update { state ->
            val open = state.meshBoolean ?: return@update state
            state.copy(
                meshBoolean = if (open.selectingTool) {
                    open.copy(tool = index, source = open.source.takeUnless { it == index })
                } else {
                    open.copy(source = index, tool = open.tool.takeUnless { it == index }, selectingTool = true)
                },
            )
        }
    }

    fun setMeshBooleanOperation(operation: MeshBooleanOperation) =
        view.update { state -> state.copy(meshBoolean = state.meshBoolean?.copy(operation = operation)) }

    /** The "Select" of the source's row or of the tool's. */
    fun selectMeshBooleanTool(tool: Boolean) = view.update { state -> state.copy(meshBoolean = state.meshBoolean?.copy(selectingTool = tool)) }

    /** The "×" beside the source or the tool (VolumeInfo::reset()). */
    fun clearMeshBooleanVolume(tool: Boolean) = view.update { state ->
        state.copy(meshBoolean = state.meshBoolean?.let { if (tool) it.copy(tool = null) else it.copy(source = null) })
    }

    fun setMeshBooleanDeleteInput(delete: Boolean) = view.update { state ->
        when (state.meshBoolean?.operation) {
            MeshBooleanOperation.DIFFERENCE -> state.copy(meshBooleanDeleteDifference = delete)
            MeshBooleanOperation.INTERSECTION -> state.copy(meshBooleanDeleteIntersection = delete)
            else -> state
        }
    }

    /**
     * The operation's button. Once the volumes changed the list selects the
     * new one, which leaves no whole copy selected, and the tool closes
     * (GLGizmosManager::refresh_on_off_state()).
     */
    fun applyMeshBoolean() {
        val mode = state.value.meshBoolean ?: return
        val source = mode.source ?: return
        val tool = mode.tool ?: return
        viewModelScope.launch {
            if (meshBooleans(mode.copy, source, tool, mode.operation, mode.deleteInput).await()) {
                view.update { it.copy(meshBoolean = null) }
            }
        }
    }

    /**
     * The toolbar's "Brim Ears" (GLGizmoBrimEars): the tool opens on the
     * selected copy, the other tools of the canvas closing first, or closes.
     */
    fun toggleBrimEars() {
        if (view.value.brimEars != null) return closeBrimEars()
        val copy = brimEarsTool.copyOf(plate.value)?.takeIf { state.value.canEditBrimEars } ?: return
        closeOtherTools()
        closeEmbossTools()
        // The gizmo's brim ear radius, max angle and detection radius are as it was left.
        val left = brimEarsLeft
        view.update {
            it.copy(
                brimEars = BrimEarsMode(
                    copy,
                    headRadius = left?.headRadius,
                    maxAngle = left?.maxAngle ?: BrimEarsMode.MAX_ANGLE,
                    detectionRadius = left?.detectionRadius ?: BrimEarsMode.DETECTION_RADIUS,
                ),
            )
        }
        brimEarsTool.enter()
    }

    /**
     * "Done" (reset_all_gizmos()): the tool closes; the object keeps its ears
     * as one step of Undo, and the section goes (ObjectClipper::on_release()).
     */
    fun closeBrimEars() {
        val open = view.value.brimEars ?: return
        brimEarsLeft = open
        paintingSectionJob?.cancel()
        paintingSection.clear()
        view.update { it.copy(brimEars = null) }
        brimEarsTool.leave()
    }

    /** The 3D view placed the section's level plane: presses pass by what it clips, and the engine cuts the copy there. */
    private fun setBrimEarsSectionPlane(plane: ClippingPlane) {
        updateBrimEars { it.copy(sectionPlane = plane) }
        paintingSectionJob?.cancel()
        val mode = view.value.brimEars ?: return
        if (sectionRatio() <= 0.0) {
            paintingSection.clear()
            updateBrimEars { it.copy(section = null) }
            return
        }
        paintingSectionJob = viewModelScope.launch {
            val cut = paintingSection.section(mode.copy, plane)
            view.update { state -> state.brimEars?.takeIf { it.sectionPlane == plane }?.let { state.copy(brimEars = it.copy(section = cut)) } ?: state }
        }
    }

    /** What a finger does on the 3D view while the tool is open. */
    fun brimEarsTouch(touch: BrimEarsTouch) {
        if (view.value.brimEars != null) brimEarsTouches.trySend(touch)
    }

    /**
     * "Brim ear radius" let go (apply_radius_change()): new ears take it, and
     * the selected ears too, after the snapshot "Change brim ear radius".
     */
    fun setBrimEarRadius(radius: Double) {
        val mode = view.value.brimEars ?: return
        view.update { state -> state.brimEars?.let { state.copy(brimEars = it.copy(headRadius = radius)) } ?: state }
        if (mode.selected.isEmpty()) return
        val points = brimEarsOf(plate.value, mode) ?: return
        brimEarsTool.commit(mode.copy.mesh, points.mapIndexed { index, point -> if (index in mode.selected) point.copy(radius = radius) else point })
    }

    /** The brim ear radius's box (BBLDragFloat): the radius new ears take, the selected ones keeping theirs. */
    fun typeBrimEarRadius(radius: Double) {
        view.update { state -> state.brimEars?.let { state.copy(brimEars = it.copy(headRadius = radius)) } ?: state }
    }

    fun setBrimEarMaxAngle(angle: Double) {
        view.update { state -> state.brimEars?.let { state.copy(brimEars = it.copy(maxAngle = angle)) } ?: state }
    }

    fun setBrimEarDetectionRadius(radius: Double) {
        view.update { state -> state.brimEars?.let { state.copy(brimEars = it.copy(detectionRadius = radius)) } ?: state }
    }

    /** "Auto-generate" (auto_generate()): ears along the first layer's corners, after the snapshot "Auto generate brim ear". */
    fun generateBrimEars() {
        val mode = view.value.brimEars ?: return
        val radius = mode.headRadius ?: return
        val points = brimEarsOf(plate.value, mode) ?: return
        viewModelScope.launch {
            brimEarsTool.commit(mode.copy.mesh, brimEarsTool.generate(points, mode.maxAngle, mode.detectionRadius, radius))
        }
    }

    /** "Remove" > "Selected" (delete_selected_points()), after the snapshot "Delete brim ear". */
    fun removeSelectedBrimEars() {
        val mode = view.value.brimEars ?: return
        val points = brimEarsOf(plate.value, mode) ?: return
        brimEarsTool.commit(mode.copy.mesh, points.filterIndexed { index, _ -> index !in mode.selected })
        view.update { state -> state.brimEars?.let { state.copy(brimEars = it.copy(selected = emptySet())) } ?: state }
    }

    /** "Remove" > "All": every ear selected and removed. */
    fun removeAllBrimEars() {
        val mode = view.value.brimEars ?: return
        brimEarsTool.commit(mode.copy.mesh, emptyList())
        view.update { state -> state.brimEars?.let { state.copy(brimEars = it.copy(selected = emptySet())) } ?: state }
    }

    /** The warning's link: the object's brim becomes "painted". */
    fun setPaintedBrim() {
        view.value.brimEars?.let { enablePaintedBrim(it.copy.mesh) }
    }

    /** The ears the tool works on: the dragged ones, or the object's. */
    private fun brimEarsOf(state: PlateState, mode: BrimEarsMode): List<BrimPoint>? =
        mode.draft ?: state.objects.firstOrNull { it.mesh == mode.copy.mesh }?.brimPoints

    private fun updateBrimEars(change: (BrimEarsMode) -> BrimEarsMode) {
        view.update { state -> state.brimEars?.let { state.copy(brimEars = change(it)) } ?: state }
    }

    /** gizmo_event() and the grabbers' dragging, for a finger on the 3D view. */
    private suspend fun handleBrimEarsTouch(touch: BrimEarsTouch) {
        val mode = view.value.brimEars ?: return
        val points = brimEarsOf(plate.value, mode) ?: return
        when (touch) {
            // Moving: the ear the mouse would place, on the copy under it.
            is BrimEarsTouch.Explore -> brimEarsTool.hit(touch.origin, touch.direction, mode.clipping(sectionRatio())).let { hit -> updateBrimEars { it.copy(hover = hit?.position) } }
            BrimEarsTouch.Leave -> updateBrimEars { it.copy(hover = null) }
            is BrimEarsTouch.Place -> {
                updateBrimEars { it.copy(hover = null) }
                // If there is some selection, don't add new point and deselect everything instead.
                if (mode.selected.isNotEmpty()) return updateBrimEars { it.copy(selected = emptySet()) }
                val radius = mode.headRadius ?: return
                val hit = brimEarsTool.hit(touch.origin, touch.direction, mode.clipping(sectionRatio())) ?: return
                val ear = BrimPoint(hit.ear, radius)
                // add_point_to_cache(): an ear there already is is not added again.
                if (ear !in points) brimEarsTool.commit(mode.copy.mesh, points + ear)
            }
            is BrimEarsTouch.Select -> points.getOrNull(touch.index)?.let { ear ->
                updateBrimEars { it.copy(selected = setOf(touch.index), headRadius = ear.radius, held = null) }
            }
            is BrimEarsTouch.Drag -> {
                val ear = points.getOrNull(touch.index) ?: return
                // on_start_dragging() selects the ear alone; on_dragging() moves it in X and Y to the copy under the finger.
                val hit = brimEarsTool.hit(touch.origin, touch.direction, mode.clipping(sectionRatio()))
                val moved = hit?.let { ear.copy(position = Vector3(it.position.x, it.position.y, ear.position.z)) } ?: ear
                updateBrimEars {
                    it.copy(
                        draft = points.mapIndexed { index, point -> if (index == touch.index) moved else point },
                        selected = setOf(touch.index),
                        headRadius = ear.radius,
                        held = touch.index,
                    )
                }
            }
            is BrimEarsTouch.Dropped -> {
                updateBrimEars { it.copy(draft = null, held = null) }
                // on_stop_dragging(): the snapshot "Move support point" when the ear moved.
                mode.draft?.let { draft -> brimEarsTool.commit(mode.copy.mesh, draft) }
            }
            is BrimEarsTouch.Delete -> {
                if (touch.index !in points.indices) return
                brimEarsTool.commit(mode.copy.mesh, points.filterIndexed { index, _ -> index != touch.index })
                updateBrimEars { it.copy(selected = emptySet(), held = null) }
            }
        }
    }

    /** The toolbar's "Variable layer height": the bar opens on the selected object, or closes. */
    fun toggleLayerEditing() {
        if (plate.value.layerEditing) return editLayerHeights.enable(false)
        if (!state.value.canEditLayers) return
        editLayerHeights.enable(true)
    }

    /** The window's Done: the bar closes. */
    fun closeLayerEditing() = editLayerHeights.enable(false)

    /** The object list's variable layer height mark: the bar opens on that object. */
    fun editLayersOf(mesh: ScenePath) = editLayerHeights.enableFor(mesh)

    /**
     * A finger on the bar at [z] (GLCanvas3D::_perform_layer_editing_action()):
     * the band around it changes as the window's action says, again every
     * 100 ms while the finger stays (on_timer()) and at once where it slides,
     * and the object takes the profile once it lets go (accept_changes()).
     */
    fun pressLayerBar(z: Double) {
        if (state.value.layerEditing?.editing == null) return
        layerPress.value = z
        view.update { it.copy(layerCursor = z) }
        if (layerPresses?.isActive == true) return
        layerPresses = viewModelScope.launch {
            while (layerPress.value != null) {
                while (true) {
                    val at = layerPress.value ?: break
                    val mode = state.value.layerEditing ?: break
                    val outcome = editLayerHeights.edit(mode.tools.action, at, LAYER_EDIT_STRENGTH, mode.tools.bandWidth)
                    if (outcome is LayerEditingOutcome.Success) showLayers(mode.mesh, outcome.editing)
                    withTimeoutOrNull(LAYER_EDIT_INTERVAL_MILLIS) { layerPress.first { it != at } }
                }
                val mesh = state.value.layerEditing?.mesh ?: break
                val accepted = editLayerHeights.accept()
                if (accepted is LayerEditingOutcome.Success) {
                    editLayerHeights.commit(mesh, accepted.editing.profile)
                    showLayers(mesh, accepted.editing)
                }
            }
        }
    }

    /** The finger slides along the bar. */
    fun moveLayerBar(z: Double) {
        if (layerPress.value == null) return
        layerPress.value = z
        view.update { it.copy(layerCursor = z) }
    }

    /** The finger lets go of the bar. */
    fun releaseLayerBar() {
        layerPress.value = null
        view.update { it.copy(layerCursor = null) }
    }

    /** What a press on the bar does. */
    fun setLayerEditAction(action: LayerHeightEdit) = updateLayerTools { it.copy(action = action) }

    /** The band a press edits: the mouse wheel over the bar, between 1.5 and 10 mm. */
    fun setLayerBandWidth(width: Double) = updateLayerTools {
        it.copy(bandWidth = width.coerceIn(LayerEditingTools.MIN_BAND_WIDTH, LayerEditingTools.MAX_BAND_WIDTH))
    }

    fun setAdaptiveQuality(quality: Double) = updateLayerTools { it.copy(adaptiveQuality = quality.coerceIn(0.0, 1.0)) }

    fun setSmoothRadius(radius: Int) = updateLayerTools {
        it.copy(smoothRadius = radius.coerceIn(LayerEditingTools.MIN_SMOOTH_RADIUS, LayerEditingTools.MAX_SMOOTH_RADIUS))
    }

    fun setKeepMin(keepMin: Boolean) = updateLayerTools { it.copy(keepMin = keepMin) }

    /** Adaptive: the profile the object's shape asks for at the window's quality (GLCanvas3D::adaptive_layer_height_profile()). */
    fun adaptiveLayers() = changeLayers { mode -> editLayerHeights.adaptive(mode.tools.adaptiveQuality) }

    /** Smooth (GLCanvas3D::smooth_layer_height_profile()). */
    fun smoothLayers() = changeLayers { mode -> editLayerHeights.smooth(mode.tools.smoothRadius, mode.tools.keepMin) }

    /** Reset (GLCanvas3D::reset_layer_height_profile()): the object has no profile of its own. */
    fun resetLayers() = changeLayers(own = { emptyList() }) { editLayerHeights.reset() }

    /** A button of the window: the engine changes the profile, and the object takes it with its snapshot. */
    private fun changeLayers(own: (LayerEditing) -> List<Double> = LayerEditing::profile, change: suspend (LayerEditingMode) -> LayerEditingOutcome) {
        val mode = state.value.layerEditing?.takeIf { it.editing != null } ?: return
        if (layerPress.value != null) return
        viewModelScope.launch {
            val outcome = change(mode)
            if (outcome !is LayerEditingOutcome.Success) return@launch
            editLayerHeights.commit(mode.mesh, own(outcome.editing))
            showLayers(mode.mesh, outcome.editing)
        }
    }

    private fun updateLayerTools(change: (LayerEditingTools) -> LayerEditingTools) = view.update { it.copy(layerTools = change(it.layerTools)) }

    private fun showLayers(mesh: ScenePath, editing: LayerEditing) = view.update { it.copy(layerDescription = mesh to editing) }

    fun changeArrangeSettings(settings: ArrangeSettings) = setArrangeSettings(settings)

    /** _render_arrange_menu()'s Reset: OrcaSlicer's default arrange settings. */
    fun resetArrangeSettings() = setArrangeSettings.reset()

    /** _render_arrange_menu() over a printer without the lidar: "Avoid extrusion calibration region" is off. */
    fun clearCalibrationRegion() = setArrangeSettings.withoutCalibrationRegion()

    /** The Cancel of the progress notification of an arrangement, an orientation or a bed fill (Worker::cancel()). */
    fun cancelPlateJob() = placePlateObjects.cancel()

    /** _render_arrange_menu()'s Arrange: ArrangeJob for every object on the plate. */
    fun arrange() = placePlateObjects(PlateManipulation.Arrange(plate.value.currentArrangeSettings))

    /**
     * The toolbar's OrientJob (prepare_selected()): every copy of the objects
     * the selection holds a copy of, or every object when none is selected.
     */
    fun autoOrient() = placePlateObjects(PlateManipulation.AutoOrient(plate.value.selectedInstances.mapTo(LinkedHashSet()) { it.mesh }))

    /** The toolbar's "Add instance": another copy of the selected one (Plater::increase_instances). */
    fun addInstance() {
        if (!state.value.canCopy) return
        selectedId()?.let { addPlateInstance(it.mesh) }
    }

    /** The toolbar's "Remove instance" (Plater::decrease_instances): the object's last copy goes. */
    fun removeInstance() {
        if (!state.value.canRemoveCopy) return
        selectedId()?.let { removeLastPlateInstances(it.mesh) }
    }

    /** The object menu of the copy at [index] of the 3D view (MenuFactory::object_menu). */
    fun addInstanceOf(index: Int) = copyAt(index)?.let { addPlateInstance(it.mesh) }

    fun removeInstanceOf(index: Int) = copyAt(index)?.let { removeLastPlateInstances(it.mesh) }

    fun setInstancesOf(index: Int, number: Int) = copyAt(index)?.let { setNumberOfInstances(it.mesh, number) }

    /** Center, Drop and Mirror of the copy where it stands. */
    fun manipulate(index: Int, manipulation: Manipulation) = copyAt(index)?.let { placePlateObject(it, manipulation) }

    /** ObjectList::load_generic_subobject(): the shape at the size asked for, none when the dialog is cancelled. */
    fun addPartTo(index: Int, shape: String, type: VolumeType, name: String) {
        val id = copyAt(index) ?: return
        viewModelScope.launch {
            val size = primitiveSize?.let { it.size(shape) ?: return@launch }.orEmpty()
            addObjectPart(id.mesh, shape, type, name, size = size)
        }
    }

    /** ObjectList::load_subobject() of the documents the file picker gave. */
    fun loadVolumes(mesh: ScenePath, type: VolumeType, documents: List<String>) =
        loadObjectVolumes(mesh, type, documents.map(::ExternalDocumentReference))

    /** ObjectList::layers_editing() and params_panel()->switch_to_object(): the object's ranges are shown with their settings. */
    fun addHeightRangeTo(index: Int) {
        val id = copyAt(index) ?: return
        viewModelScope.launch {
            val added = addLayerRange.layersEditing(id.mesh) ?: return@launch
            selectLayerRange(added)
            setSettingsScope(SettingsScope.OBJECT)
        }
    }

    /** The object menu's commands that change the meshes of the object of the copy at [index]. */
    fun editObjectAt(index: Int, edit: ObjectEdit) = copyAt(index)?.let { editPlateObject(it.mesh, edit) }

    /**
     * The info notification's " (Repair)" (Plater::priv::on_repair_model()):
     * ObjectList::fix_through_cgal() of the volume selected alone, or of the
     * selected object.
     */
    fun repairSelected() {
        val state = plate.value
        val volume = state.selectedVolume(view.value)
        when {
            volume != null -> editPlateObject(volume.id.mesh, ObjectEdit.FIX, volume.id.index)
            else -> state.selected?.let { editPlateObject(it.mesh, ObjectEdit.FIX) }
        }
    }

    /** "Invalidate cut info" over a copy of a part of a cut. */
    fun invalidateCutInfoAt(index: Int) = copyAt(index)?.let { invalidateCutInfo(it.mesh) }

    /** "Fill bed with instances" over a copy, which the new copies are modelled on. */
    fun fillBedWith(index: Int) = copyAt(index)?.let { copy ->
        // FillBedJob::prepare(): Plater::get_selected_object_idx() is none for several objects.
        if (plate.value.selectedInstances.map { it.mesh }.distinct().size > 1) return@let
        fillBedWithInstances(copy.mesh, copy.instance)
    }

    /** "Set as an individual object" over a copy: the selected copies of its object, or that copy alone. */
    fun setAsIndividualObject(index: Int) = copyAt(index)?.let(separatePlateInstances::overCopy)

    /** Cut, Copy and Paste over a copy, which the canvas selects alone. */
    fun cutObjectAt(index: Int) = copyAt(index)?.let { copyToClipboard.objects(setOf(it), cut = true) }

    fun copyObjectAt(index: Int) = copyAt(index)?.let { copyToClipboard.objects(setOf(it)) }

    fun pasteInto(index: Int) = copyAt(index)?.let { pasteFromClipboard(it) }

    /** The multi-selection menu: Cut, Copy and Paste over the selected objects. */
    fun cutSelection() = plate.value.selectedCopies().takeIf { it.isNotEmpty() }?.let { copyToClipboard.objects(it.toSet(), cut = true) }

    fun copySelection() = plate.value.selectedCopies().takeIf { it.isNotEmpty() }?.let { copyToClipboard.objects(it.toSet()) }

    fun pasteIntoSelection() = plate.value.selectedCopies().firstOrNull()?.let { pasteFromClipboard(it) }

    fun centerSelection() = selectionMenu?.center()

    fun dropSelection() = selectionMenu?.drop()

    fun deleteSelection() = selectionMenu?.delete()

    fun setSelectionPrintable(printable: Boolean) = selectionMenu?.setPrintable(printable)

    fun setSelectionAutoDrop(enabled: Boolean) = selectionMenu?.setAutoDrop(enabled)

    /** ObjectList::switch_to_object_process() over the selection: the settings of the selected objects. */
    fun editSelectionProcessSettings() = setSettingsScope.objectProcess()

    fun pasteSelectionProcessSettings() = pasteProcessSettings.selected()

    fun setSelectionFilament(filament: Int) = setExtruder.selected(filament)

    /** "Assemble", "Fix model" and the conversions of units over the selected objects. */
    fun editSelection(edit: ObjectEdit) = editPlateObject.selected(edit)

    /** "Replace all with 3D files" of the selected objects, from [folder]. */
    fun replaceAllInSelection(folder: String) {
        // Several volumes of one object: those volumes alone (Selection::get_volume_idxs()).
        val parts = plate.value.selectedParts().takeIf { it.size > 1 }
        if (parts != null) {
            replaceAllVolumesUseCase.volumes(parts.first().mesh, parts.map(ObjectPartId::index), ExternalDocumentReference(folder))
        } else {
            replaceAllVolumesUseCase.selected(ExternalDocumentReference(folder))
        }
    }

    /** export_stl(false, true, multi): the selected objects into [document], one file, or a file each into the folder. */
    fun exportSelection(format: MeshFormat, multi: Boolean, document: String) {
        val reference = ExternalDocumentReference(document)
        viewModelScope.launch {
            if (multi) exportPlateMeshes?.toFolder(format, reference, selection = true) else exportPlateMeshes?.toDocument(format, reference, selection = true)
        }
    }

    /** The name "Export as one STL" of the selection offers. */
    fun selectionExportName(format: MeshFormat, untitled: String): String =
        exportPlateMeshes?.suggestedName(format, untitled) ?: "$untitled.${format.extension}"

    /** The canvas menu's "Add Primitive" and "Add Handy models". */
    /** ObjectList::load_shape_object(): the shape at the size asked for, none when the dialog is cancelled. */
    fun addPrimitiveShape(shape: String, name: String) {
        viewModelScope.launch {
            val size = primitiveSize?.let { it.size(shape) ?: return@launch }.orEmpty()
            addPrimitive(shape, name, size = size)
        }
    }

    fun addHandyModel(model: HandyModel) = addModelToPlate.handy(model)

    /** Paste over empty space: the objects the clipboard holds. */
    fun paste() = pasteFromClipboard(null)

    /**
     * The top bar's Undo and Redo (Plater::undo, Plater::redo); while the
     * painting tool is open they undo and redo its strokes, as the desktop
     * app switches to the gizmo's stack.
     */
    fun undo() {
        view.value.cut?.let { mode ->
            if (mode.canUndo) restoreCut(CutMode::undone)
            return
        }
        if (view.value.painting == null) return undoRedoPlate.undo(assemblyView = view.value.assemblyView)
        viewModelScope.launch { paintObject.undo().also(::showStrokes) }
    }

    fun redo() {
        view.value.cut?.let { mode ->
            if (mode.canRedo) restoreCut(CutMode::redone)
            return
        }
        if (view.value.painting == null) return undoRedoPlate.redo()
        viewModelScope.launch { paintObject.redo().also(::showStrokes) }
    }

    /** The clone dialog's OK over a copy, which the canvas selects alone. */
    /** The clone dialog over a copy: of the selection it is part of (Selection::clone()), or of the copy alone. */
    fun clone(index: Int, count: Int, arrange: Boolean) = copyAt(index)?.let { copy ->
        val selected = plate.value.selectedInstances
        clonePlateObjects(if (copy in selected && selected.size > 1) selected else setOf(copy), count, arrange)
    }

    /** The Edit menu's "Delete all". */
    fun deleteAllObjects() = plateObjects.deleteAll()

    /** The plate menu of a plate the finger held (MenuFactory::plate_menu()), on the current plate. */
    fun selectPlateObjects() = plateObjects.selectCurrentPlate()

    fun selectAllPlates() = plateObjects.selectAll()

    fun deletePlateObjects() = plateObjects.deleteCurrentPlate()

    /** Its "Reload All" (Plater::reload_all_from_disk()). */
    fun reloadAll() = reloadFromDisk.all()

    /** Its "Replace all with 3D files": the objects on the plate at [index], from the files of [folder]. */
    fun replaceAllOnPlate(index: Int, folder: String) = replaceAllVolumesUseCase.onPlate(index, ExternalDocumentReference(folder))

    /**
     * GLCanvas3D::on_mouse()'s double click: EVT_GLCANVAS_SWITCH_TO_OBJECT
     * while the selection holds one object (Selection::get_object_idx(), the
     * wipe tower too), EVT_GLCANVAS_SWITCH_TO_GLOBAL otherwise.
     */
    fun switchSettingsScope() {
        val oneObject = plate.value.selectedInstances.mapTo(HashSet()) { it.mesh }.size == 1 || view.value.wipeTowerSelected
        setSettingsScope(if (oneObject) SettingsScope.OBJECT else SettingsScope.GLOBAL)
    }

    /** The Edit menu's "Duplicate Current Plate". */
    fun duplicatePlate() = duplicatePlateUseCase()

    /** The object menu's Printable: the copy the menu was opened over. */
    fun setPrintableAt(index: Int, printable: Boolean) = copyAt(index)?.let { setPlateObjectPrintable(it, printable) }

    /** "Change Filament" of the object. */
    fun setFilamentAt(index: Int, filament: Int) = copyAt(index)?.let { setExtruder(it.mesh, filament) }

    fun toggleFlushOptionAt(index: Int, option: FlushOption) = copyAt(index)?.let { setFlushOption(it.mesh, option) }

    /**
     * ObjectList::switch_to_object_process(): the copy is selected and the
     * settings show the object's own; the sidebar that holds them opens.
     */
    fun editProcessSettingsAt(index: Int) {
        val id = copyAt(index) ?: return
        selectPlateObject(id)
        setSettingsScope.objectProcess()
    }

    fun copyProcessSettingsAt(index: Int) = copyAt(index)?.let { copyProcessSettings(SettingsItem.Object(it.mesh)) }

    fun pasteProcessSettingsAt(index: Int) = copyAt(index)?.let { pasteProcessSettings(SettingsItem.Object(it.mesh)) }

    /** The copy the object menu was opened over, which the document pickers act on once they answer. */
    fun copyOf(index: Int): PlateInstanceId? = copyAt(index)

    /** "Export as one STL/DRC" of the object into the document the user picked. */
    fun exportMesh(mesh: ScenePath, format: MeshFormat, document: String) {
        viewModelScope.launch { exportObjectMesh(mesh, format, ExternalDocumentReference(document)) }
    }

    /** "Replace all with 3D files" from the folder the user picked. */
    fun replaceAllVolumes(copy: PlateInstanceId, folder: String) = replaceAllVolumesUseCase(copy, ExternalDocumentReference(folder))

    /**
     * replace_with_stl() and replace_all_with_stl() before their dialogs
     * open: check_gizmos_closed_except(Undefined), which says so otherwise.
     */
    fun toolsClosedForReplace(): Boolean = replaceObjectVolume.toolsClosed()

    /** Plater::reload_from_disk() of the object's volumes. */
    fun reloadFromDiskAt(index: Int) = copyAt(index)?.let { reloadFromDisk(it.mesh) }

    /**
     * "Replace 3D file": the volume [volume] of the object, its own mesh for the
     * object menu, takes the one of the document the user picked.
     */
    fun replaceMesh(copy: PlateInstanceId, volume: Int, document: String) = replaceObjectVolume(copy, volume, ExternalDocumentReference(document))

    /**
     * The part menu (MenuFactory::create_bbl_part_menu()) of the volume
     * [volume] the canvas selected alone on the copy at [index]: Cut and Copy
     * of the volume over that copy.
     */
    fun copyVolumeAt(index: Int, volume: Int, cut: Boolean) = copyAt(index)?.let { copyToClipboard.volumes(it, setOf(volume), cut) }

    /** ObjectList::simplify(): the gizmo opens on the volume, which stays selected on that copy. */
    fun simplifyVolumeAt(index: Int, volume: Int) = copyAt(index)?.let { openSimplify.ofVolume(ObjectPartId(it.mesh, volume), it.instance) }

    /** Center, Drop and Mirror of the volume in the world, by its box over that copy. */
    fun centerVolumeAt(index: Int, volume: Int) = copyAt(index)?.let { volumeMenu.center(it, volume) }

    fun dropVolumeAt(index: Int, volume: Int) = copyAt(index)?.let { volumeMenu.drop(it, volume) }

    fun mirrorVolumeAt(index: Int, volume: Int, axis: Axis) = copyAt(index)?.let { volumeMenu.mirror(it, volume, axis) }

    /** Selection::center() and drop() of the box of the volumes selected together, over the copy at [index]. */
    fun centerVolumesAt(index: Int) = copyAt(index)?.let { volumeMenu.centerAll(it, plate.value.selectedParts().map(ObjectPartId::index)) }

    fun dropVolumesAt(index: Int) = copyAt(index)?.let { volumeMenu.dropAll(it, plate.value.selectedParts().map(ObjectPartId::index)) }

    /** Plater::remove_selected() of the volumes: the object's own mesh goes in the same step of Undo. */
    fun removeSelectedVolumes() {
        val parts = plate.value.selectedParts()
        val removed = removeObjectPart.all(parts)
        if (removed.ownVolume) editPlateObject.deleteOwnVolume(parts.first().mesh, joined = removed.recorded)
    }

    /** "Fix model" and the conversions of units of the volumes selected together. */
    fun editSelectedVolumes(edit: ObjectEdit) {
        val parts = plate.value.selectedParts()
        parts.firstOrNull()?.let { editPlateObject.volumes(it.mesh, edit, parts.map(ObjectPartId::index)) }
    }

    /** ObjectList::switch_to_object_process() of the volumes selected together. */
    fun editSelectedVolumesProcessSettings() = setSettingsScope.objectProcess()

    fun pasteSelectedProcessSettings() = pasteProcessSettings.selected()

    /** ObjectList::set_volume_type() and set_extruder_for_selected_items() of the volumes selected together. */
    fun setSelectedVolumesType(type: VolumeType) = changeVolumeType.all(plate.value.selectedParts(), type)

    /** The "Precise Seam Type" submenu of Precise Seam modifiers selected together: the subtype as picked. */
    fun setSelectedPreciseSeamType(type: VolumeType) = changeVolumeType.all(plate.value.selectedParts(), type, preserveSubtype = false)

    fun setSelectedFilament(filament: Int) = setExtruder.selected(filament)

    /**
     * ObjectList::switch_to_object_process() of the volume: it stays selected
     * on that copy, and the settings show its own.
     */
    fun editVolumeProcessSettingsAt(index: Int, volume: Int) {
        val id = copyAt(index) ?: return
        selectObjectPart(ObjectPartId(id.mesh, volume), id.instance)
        setSettingsScope.objectProcess()
    }

    fun copyVolumeProcessSettings(volume: ObjectPartId) = copyProcessSettings(SettingsItem.Volume(volume))

    fun pasteVolumeProcessSettings(volume: ObjectPartId) = pasteProcessSettings(SettingsItem.Volume(volume))

    /** ObjectList::rename_item() of the volume. */
    fun renameVolume(volume: ObjectPartId, name: String) = renamePlateItem(volume, name)

    /** ObjectList::del_subobject_item() of the volume: the object's own mesh goes through the engine. */
    fun removeVolume(volume: ObjectPartId) = if (volume.index == 0) editPlateObject.deleteOwnVolume(volume.mesh) else removeObjectPart(volume)

    /** The part menu's commands that change the volume's mesh. */
    fun editVolume(volume: ObjectPartId, edit: ObjectEdit) = editPlateObject(volume.mesh, edit, volume.index)

    /** "Change type" of the volume (ObjectList::set_volume_type). */
    fun setVolumeType(volume: ObjectPartId, type: VolumeType) = changeVolumeType(volume, type)

    /** "Precise Seam Type" of a Precise Seam modifier: the subtype as picked (set_volume_type(type, false)). */
    fun setPreciseSeamType(volume: ObjectPartId, type: VolumeType) = changeVolumeType(volume, type, preserveSubtype = false)

    /** Plater::reload_from_disk() of the volume. */
    fun reloadVolumeFromDisk(volume: ObjectPartId) = reloadFromDisk(volume.mesh, volume.index)

    /** "Change Filament" of the volume: 0 leaves a modifier to its object's. */
    fun setVolumeFilament(volume: ObjectPartId, filament: Int) = setExtruder(volume, filament)

    private fun copyAt(index: Int): PlateInstanceId? = state.value.sceneCopies.getOrNull(index)?.id

    /**
     * The mesh the gizmo shows: without the count to keep, the count and
     * ratio the window then shows are those of the mesh
     * (GLGizmoSimplify::on_render_input_window()); a count still to be worked
     * out from the ratio is now known.
     */
    private fun SimplifyMode.shown(preview: SimplifyPreview): SimplifyMode {
        val shownConfig = when {
            !config.useCount -> config.copy(
                wantedCount = preview.triangles.toInt(),
                decimateRatio = (1f - preview.triangles.toFloat() / preview.original.coerceAtLeast(1)) * 100f,
            )
            config.wantedCount < 0 -> config.withCountByRatio(preview.original)
            else -> config
        }
        return copy(config = shownConfig, preview = preview, running = false)
    }

    /** What the engine decimates by: the count kept or the largest error, whichever the window picked. */
    private fun SimplifyConfig.request(): Any = if (useCount) Triple(true, wantedCount, decimateRatio) else Pair(false, maxError)

    /**
     * GizmoObjectManipulation::change_rotation_value(): the selected object turns
     * by [degrees] about the world [axis] through its bounding sphere's centre.
     */
    fun rotateBy(axis: Int, degrees: Double) {
        if (degrees == 0.0) return
        state.value.group?.let { group ->
            // Selection::rotate() of a group in world coordinates: about its sphere's centre.
            val pivot = group.sphere?.center ?: return
            placeGroup(groupPlacements(group).map { (id, placement) -> id to ObjectTransforms.rotated(placement, axis, degrees, pivot) }, Manipulation.Rotate, gizmoAction = true)
            return
        }
        state.value.selectedVolume?.let { volume ->
            // Selection::rotate() of a volume in world coordinates: about the world axis through its sphere's centre.
            val pivot = state.value.volumeSphere?.center ?: return
            val copy = selectedId() ?: return
            placeObjectVolume.changedInWorld(
                copy,
                volume.id.index,
                ObjectTransforms.rotated(Transform3.IDENTITY, axis, degrees, pivot),
                VolumeManipulation.ROTATE,
                volumeFrame(copy),
                gizmoAction = true,
            )
            return
        }
        val target = selected() ?: return
        if (view.value.assemblyView) {
            // In the assembly view, about the copy's sphere where it stands there (do_rotate("Set Orientation")).
            val copy = state.value.selectedCopy ?: return
            val assemble = assembleOf(copy.id) ?: return
            val own = (copy.plateObject as? PlateObject.ImportedModel)?.frame ?: Transform3.IDENTITY
            val pivot = AssemblyTransforms.pivot(copy.instance, own, target.boundingSphere.center, view.value.explosionRatio)
            placeInAssembly(copy.id, ObjectTransforms.rotated(assemble, axis, degrees, pivot), Manipulation.Rotate, gizmoAction = true)
            return
        }
        placePlateObject(
            selectedId() ?: return,
            ObjectTransforms.rotated(target.placement, axis, degrees, target.boundingSphere.center),
            Manipulation.Rotate,
            gizmoAction = true,
        )
    }

    /** GizmoObjectManipulation::change_absolute_rotation_value(): turns by the difference to the rotation shown. */
    fun setRotation(axis: Int, degrees: Double) {
        val shown = state.value.selectedRotation ?: return
        rotateBy(axis, degrees - shown[axis])
    }

    /** GizmoObjectManipulation::reset_rotation_value(true): the rotation from when the tool opened. */
    fun resetRotation() {
        state.value.selectedVolume?.let { volume ->
            val start = view.value.volumeRotationStart ?: return
            val copy = selectedId() ?: return
            placeObjectVolume(copy, volume.id.index, ObjectTransforms.withLinearPartOf(volume.matrix, start), VolumeManipulation.ROTATE, volumeFrame(copy) != null)
            return
        }
        val target = selected() ?: return
        val start = view.value.rotationStart ?: return
        val id = selectedId() ?: return
        if (view.value.assemblyView) {
            placeInAssembly(id, ObjectTransforms.withLinearPartOf(assembleOf(id) ?: return, start), Manipulation.Rotate)
            return
        }
        placePlateObject(id, ObjectTransforms.withLinearPartOf(target.placement, start), Manipulation.Rotate)
    }

    /** GizmoObjectManipulation::reset_rotation_value(false): no rotation (Transformation::reset_rotation()). */
    fun resetRotationToZero() {
        state.value.selectedVolume?.let { volume ->
            val copy = selectedId() ?: return
            placeObjectVolume(copy, volume.id.index, AssemblyTransforms.withoutRotation(volume.matrix), VolumeManipulation.ROTATE, volumeFrame(copy) != null)
            return
        }
        val target = selected() ?: return
        val id = selectedId() ?: return
        if (view.value.assemblyView) {
            placeInAssembly(id, AssemblyTransforms.withoutRotation(assembleOf(id) ?: return), Manipulation.Rotate)
            return
        }
        placePlateObject(id, target.placement, Manipulation.ResetRotation)
    }

    fun setUniformScale(uniform: Boolean) {
        view.update { it.copy(uniformScale = uniform) }
    }

    /** The scale window's "World coordinates", "Object coordinates" and "Part coordinates" for the selected volume. */
    fun setScaleCoordinates(coordinates: CoordinateSystem) {
        val volume = state.value.selectedVolume ?: return
        view.update { it.copy(volumeScaleCoordinates = VolumeCoordinates(volume.index, coordinates)) }
    }

    /** change_scale_value() and change_size_value() of a volume: the ratio of the value typed to the one shown on [axis]. */
    private fun scaleVolume(volume: SelectedVolume, axis: Int, ratio: Double) {
        scaleVolumeBy(volume, if (view.value.uniformScale) Vector3(ratio, ratio, ratio) else Vector3(1.0, 1.0, 1.0).with(axis, ratio))
    }

    /** do_scale() of a volume: Selection::scale() by [factors] in the window's coordinates. */
    private fun scaleVolumeBy(volume: SelectedVolume, factors: Vector3) {
        val state = state.value
        val coordinates = state.scaleCoordinates ?: return
        val size = state.selectedSize ?: return
        val placement = selected()?.placement ?: return
        // limit_scaling_ratio(): no side beyond MAX_NUM.
        val limited = Vector3(
            factors.x.coerceAtMost(MAX_NUM / size.x),
            factors.y.coerceAtMost(MAX_NUM / size.y),
            factors.z.coerceAtMost(MAX_NUM / size.z),
        )
        placeObjectVolume(selectedId() ?: return, volume.id.index, ObjectTransforms.volumeScaled(volume.matrix, placement, limited, coordinates), VolumeManipulation.SCALE)
    }

    /** GizmoObjectManipulation::change_scale_value(): [percent] of the unscaled size on [axis], or on every axis when uniform. */
    fun setScale(axis: Int, percent: Double) {
        state.value.group?.let { group ->
            if (percent <= 0.0) return
            val ratio = percent / 100.0
            scaleGroup(group, if (view.value.uniformScale) Vector3(ratio, ratio, ratio) else Vector3(1.0, 1.0, 1.0).with(axis, ratio))
            return
        }
        state.value.selectedVolume?.let { volume ->
            val shown = state.value.selectedScale ?: return
            if (percent > 0.0) scaleVolume(volume, axis, percent / shown[axis])
            return
        }
        val current = state.value.selectedScale ?: return
        if (percent <= 0.0) return
        if (state.value.moveObjectCoordinates) {
            val ratio = percent / current[axis]
            return scaleInObject(if (view.value.uniformScale) Vector3(ratio, ratio, ratio) else Vector3(1.0, 1.0, 1.0).with(axis, ratio))
        }
        val factors = if (view.value.uniformScale) {
            Vector3(percent / 100.0, percent / 100.0, percent / 100.0)
        } else {
            current.with(axis, percent).let { Vector3(it.x / 100.0, it.y / 100.0, it.z / 100.0) }
        }
        scaleTo(factors)
    }

    /** GizmoObjectManipulation::change_size_value(): [millimeters] on [axis], as a scale of the unscaled size. */
    fun setSize(axis: Int, millimeters: Double) {
        state.value.group?.let { group ->
            if (millimeters <= 0.0) return
            val ratio = millimeters.coerceAtMost(MAX_NUM) / group.size[axis]
            scaleGroup(group, if (view.value.uniformScale) Vector3(ratio, ratio, ratio) else Vector3(1.0, 1.0, 1.0).with(axis, ratio))
            return
        }
        state.value.selectedVolume?.let { volume ->
            val size = state.value.selectedSize ?: return
            if (millimeters > 0.0) scaleVolume(volume, axis, millimeters.coerceAtMost(MAX_NUM) / size[axis])
            return
        }
        val target = selected() ?: return
        if (millimeters <= 0.0) return
        if (state.value.moveObjectCoordinates) {
            val size = state.value.selectedSize ?: return
            val ratio = millimeters.coerceAtMost(MAX_NUM) / size[axis]
            return scaleInObject(if (view.value.uniformScale) Vector3(ratio, ratio, ratio) else Vector3(1.0, 1.0, 1.0).with(axis, ratio))
        }
        val unscaled = target.unscaledDimensions.vector()
        val size = target.dimensions.vector().with(axis, millimeters.coerceAtMost(MAX_NUM))
        val factors = Vector3(size.x / unscaled.x, size.y / unscaled.y, size.z / unscaled.z)
        scaleTo(if (view.value.uniformScale) factors[axis].let { Vector3(it, it, it) } else factors)
    }

    /** GizmoObjectManipulation::reset_scale_value(): the unscaled size, or 100 % on every axis of a volume. */
    fun resetScale() {
        // A group shows 100 % from where it stands.
        if (state.value.group != null) return
        state.value.selectedVolume?.let { volume ->
            val shown = state.value.selectedScale ?: return
            scaleVolumeBy(volume, Vector3(100.0 / shown.x, 100.0 / shown.y, 100.0 / shown.z))
            return
        }
        if (state.value.moveObjectCoordinates) {
            val shown = state.value.selectedScale ?: return
            return scaleInObject(Vector3(100.0 / shown.x, 100.0 / shown.y, 100.0 / shown.z))
        }
        scaleTo(Vector3(1.0, 1.0, 1.0))
    }

    /** do_scale() of a copy in object coordinates: Selection::scale() by [factors] along its own axes. */
    private fun scaleInObject(factors: Vector3) {
        val target = selected() ?: return
        val size = state.value.selectedSize ?: return
        // limit_scaling_ratio(): no side beyond MAX_NUM.
        val limited = Vector3(
            factors.x.coerceAtMost(MAX_NUM / size.x),
            factors.y.coerceAtMost(MAX_NUM / size.y),
            factors.z.coerceAtMost(MAX_NUM / size.z),
        )
        placePlateObject(selectedId() ?: return, ObjectTransforms.scaledInObject(target.placement, limited, target.boxCenter), Manipulation.Scale)
    }

    private fun scaleTo(factors: Vector3) {
        val target = selected() ?: return
        val unscaled = target.unscaledDimensions.vector()
        // limit_scaling_ratio(): no side beyond MAX_NUM.
        val limited = Vector3(
            factors.x.coerceAtMost(MAX_NUM / unscaled.x),
            factors.y.coerceAtMost(MAX_NUM / unscaled.y),
            factors.z.coerceAtMost(MAX_NUM / unscaled.z),
        )
        val placement = ObjectTransforms.scaled(target.placement, limited, unscaled, target.dimensions.vector(), target.boxCenter)
        placePlateObject(selectedId() ?: return, placement, Manipulation.Scale)
    }

    private fun ModelDimensions.vector() = Vector3(widthMillimeters, depthMillimeters, heightMillimeters)

    private fun Vector3.with(axis: Int, value: Double) = when (axis) {
        0 -> copy(x = value)
        1 -> copy(y = value)
        else -> copy(z = value)
    }

    private fun selected() = state.value.selectedCopy?.instance?.inspection

    /** The copy the tools work on, as the plate names it. */
    private fun selectedId() = state.value.selectedCopy?.id

    fun closeGizmo() {
        view.update { it.copy(gizmo = null) }
    }

    /**
     * GizmoObjectManipulation::change_position_value(): the object moves so its
     * position on [axis] is [value]; in the assembly view, its place there.
     */
    fun setPosition(axis: Int, value: Double) {
        val state = state.value
        if (state.wipeTowerSelected) {
            // change_position_value() of the wipe tower: Selection::translate() by what was typed, and
            // do_move(), which writes its corner on the plate; the tower stands on the plate.
            val center = state.selectedPosition ?: return
            val tower = state.wipeTower ?: return
            if (axis == 2) return
            val change = value.coerceIn(-MAX_NUM, MAX_NUM) - if (axis == 0) center.x else center.y
            if (abs(change) < POSITION_EPSILON) return
            moveTower(tower.x + if (axis == 0) change else 0.0, tower.y + if (axis == 1) change else 0.0)
            return
        }
        state.group?.let { group ->
            // change_position_value() of a group: Selection::translate() of every copy by what was typed.
            val clamped = value.coerceIn(-MAX_NUM, MAX_NUM)
            if (abs(clamped) < POSITION_EPSILON) return
            placeGroup(
                groupPlacements(group).map { (id, placement) -> id to Transform3(placement.columns.toMutableList().also { it[12 + axis] += clamped }) },
                Manipulation.Move,
                gizmoAction = true,
            )
            return
        }
        val index = state.selectedObject ?: return
        val copy = state.sceneCopies[index]
        state.selectedVolume?.let { volume ->
            setVolumePosition(copy.id, volume, state, axis, value)
            return
        }
        val assembly = view.value.assemblyView
        val current = (if (assembly) assembleOf(copy.id) ?: return else copy.instance.inspection.placement).columns
        val clamped = value.coerceIn(-MAX_NUM, MAX_NUM)
        if (abs(current[12 + axis] - clamped) < POSITION_EPSILON) return
        val placement = Transform3(current.toMutableList().also { it[12 + axis] = clamped })
        // take_snapshot("Set Position", UndoRedo::SnapshotType::GizmoAction).
        if (assembly) placeInAssembly(copy.id, placement, Manipulation.Move, gizmoAction = true) else placeObject(index, placement, Manipulation.Move, gizmoAction = true)
    }

    /**
     * The move window's "World coordinates" / "Object coordinates"
     * (GizmoObjectManipulation::set_coordinates_type()), which holds for the
     * selected copy.
     */
    fun setMoveObjectCoordinates(objectCoordinates: Boolean) {
        state.value.selectedVolume?.let { volume ->
            view.update { it.copy(moveWorldVolume = volume.index.takeUnless { objectCoordinates }) }
            return
        }
        val copy = state.value.selectedObject?.let(::copyAt)
        view.update { it.copy(moveObjectCoordinatesCopy = copy?.takeIf { objectCoordinates }) }
    }

    /**
     * change_position_value() of a volume: its offset in the object, or in the
     * world, takes [value] along [axis] (Selection::translate() relative to the
     * instance, or to the world).
     */
    private fun setVolumePosition(copy: PlateInstanceId, volume: SelectedVolume, state: PrepareUiState, axis: Int, value: Double) {
        val position = state.selectedPosition ?: return
        val current = listOf(position.x, position.y, position.z)[axis]
        val clamped = value.coerceIn(-MAX_NUM, MAX_NUM)
        if (abs(current - clamped) < POSITION_EPSILON) return
        val displacement = translationTransform(Vector3(if (axis == 0) clamped - current else 0.0, if (axis == 1) clamped - current else 0.0, if (axis == 2) clamped - current else 0.0))
        if (state.moveObjectCoordinates) {
            placeObjectVolume(copy, volume.id.index, displacement * volume.matrix, VolumeManipulation.MOVE, volumeFrame(copy) != null, gizmoAction = true)
        } else {
            placeObjectVolume.changedInWorld(copy, volume.id.index, displacement, VolumeManipulation.MOVE, volumeFrame(copy), gizmoAction = true)
        }
    }

    /** The move gizmo or a finger moved the selected volume of the copy at [index] by [change] in the world. */
    fun placeVolume(index: Int, change: Transform3, manipulation: VolumeManipulation) {
        val volume = state.value.selectedVolume ?: return
        val copy = copyAt(index)?.takeIf { it.mesh == volume.id.mesh } ?: return
        placeObjectVolume.changedInWorld(copy, volume.id.index, change, manipulation, volumeFrame(copy))
    }

    /**
     * "Translate(Relative)" in object coordinates (change_position_value()):
     * the copy moves by [value] along its own axis [axis], its rotation
     * turning the distance into the world's (Selection::translate()).
     */
    fun translateInObject(axis: Int, value: Double) {
        val state = state.value
        val index = state.selectedObject ?: return
        val copy = state.sceneCopies[index]
        val assembly = view.value.assemblyView
        val frame = if (assembly) assembleOf(copy.id) ?: return else copy.instance.inspection.placement
        val clamped = value.coerceIn(-MAX_NUM, MAX_NUM)
        if (abs(clamped) < POSITION_EPSILON) return
        val rotation = AssemblyTransforms.rotation(frame).columns
        val columns = frame.columns.toMutableList()
        for (row in 0 until 3) columns[12 + row] += rotation[axis * 4 + row] * clamped
        val placement = Transform3(columns)
        if (assembly) placeInAssembly(copy.id, placement, Manipulation.Move, gizmoAction = true) else placeObject(index, placement, Manipulation.Move, gizmoAction = true)
    }

    /**
     * The assembly view's "Selection Mode" (set_volume_selection_mode() with
     * lock_volume_selection_mode() for "Part").
     */
    fun setAssemblyPartSelection(part: Boolean) {
        view.update { it.copy(assemblyPartSelection = part) }
    }

    /**
     * A tap in "Part" mode (Selection::add() of a volume): the volume drawn as
     * [key] of the copy at [index] alone, which the object list selects
     * (update_selections()); an object of one volume, which the list shows
     * without parts, is selected whole.
     */
    fun selectAssemblyVolume(index: Int, key: String) {
        val copy = state.value.sceneCopies.getOrNull(index) ?: return
        val plateObject = copy.plateObject
        if (plateObject.parts.isEmpty()) return selectObject(index)
        val volume = when (key) {
            plateObject.mesh.value, copy.instance.inspection.mesh.value -> 0
            else -> plateObject.parts.indexOfFirst { it.mesh.value == key }.takeIf { it >= 0 }?.plus(1)
        } ?: return
        view.update { if (it.wipeTowerSelected) it.copy(wipeTowerSelected = false) else it }
        selectObjectPart(ObjectPartId(copy.id.mesh, volume), copy.id.instance)
    }

    /** The assemble transformation a volume's change in the world is measured against while the assembly view shows. */
    private fun volumeFrame(copy: PlateInstanceId): Transform3? = if (view.value.assemblyView) assembleOf(copy) else null

    /** A gizmo of the assembly view placed the copy at [index] there. */
    fun placeObjectInAssembly(index: Int, assemble: Transform3, manipulation: Manipulation) {
        copyAt(index)?.let { placeInAssembly(it, assemble, manipulation) }
    }

    /** ModelInstance::get_assemble_transformation() of the copy [id], the identity while it has none. */
    private fun assembleOf(id: PlateInstanceId): Transform3? =
        plate.value.objects.firstOrNull { it.mesh == id.mesh }?.instances?.getOrNull(id.instance)?.let { it.assemble ?: Transform3.IDENTITY }

    fun placeObject(index: Int, placement: Transform3, manipulation: Manipulation, gizmoAction: Boolean = false) {
        state.value.sceneCopies.getOrNull(index)?.let { placePlateObject(it.id, placement, manipulation, gizmoAction = gizmoAction) }
    }

    /** GLCanvas3D::do_move() of a selection the finger dragged: every copy placed, as one step of Undo ("Move Object"). */
    fun placeObjects(placements: List<Pair<Int, Transform3>>, manipulation: Manipulation) {
        val copies = state.value.sceneCopies
        placeGroup(placements.mapNotNull { (index, placement) -> copies.getOrNull(index)?.let { it.id to placement } }, manipulation)
    }

    /** do_move(), do_rotate() and do_scale() of a selection of copies: all of them, as one step of Undo. */
    private fun placeGroup(placements: List<Pair<PlateInstanceId, Transform3>>, manipulation: Manipulation, gizmoAction: Boolean = false) {
        placements.forEachIndexed { step, (id, placement) -> placePlateObject(id, placement, manipulation, record = step == 0, gizmoAction = gizmoAction) }
    }

    /** The copies of the group and where they stand. */
    private fun groupPlacements(group: GroupSelection): List<Pair<PlateInstanceId, Transform3>> =
        group.copies.mapNotNull { id -> state.value.sceneCopies.firstOrNull { it.id == id }?.let { id to it.instance.inspection.placement } }

    /** The 3D view found the smallest sphere around the group, which its rotation window turns it about. */
    fun setGroupSphere(sphere: BoundingSphere?) {
        view.update { if (it.groupSphere == sphere) it else it.copy(groupSphere = sphere) }
    }

    /** change_scale_value() and change_size_value() of a group: Selection::scale() of every copy about the group's centre. */
    private fun scaleGroup(group: GroupSelection, factors: Vector3) {
        // limit_scaling_ratio(): no side beyond MAX_NUM.
        val limited = Vector3(
            factors.x.coerceAtMost(MAX_NUM / group.size.x),
            factors.y.coerceAtMost(MAX_NUM / group.size.y),
            factors.z.coerceAtMost(MAX_NUM / group.size.z),
        )
        if (limited == Vector3(1.0, 1.0, 1.0)) return
        placeGroup(groupPlacements(group).map { (id, placement) -> id to ObjectTransforms.scaledInWorld(placement, limited, group.center) }, Manipulation.Scale)
    }

    /** The object menu's "Auto Drop": ObjectList::toggle_auto_drop() for the object [index]. */
    fun setAutoDrop(index: Int, enabled: Boolean) {
        state.value.sceneCopies.getOrNull(index)?.let { setPlateObjectAutoDrop(it.id, enabled) }
    }

    /** The object menu's "Delete": Plater::remove_selected() for the object [index]. */
    /**
     * Selection::erase() over the copy at [index]: that copy of an object that
     * has several, or the object with its only one.
     */
    fun deleteObject(index: Int) {
        copyAt(index)?.let(removePlateInstance::invoke)
    }

    /** The slice button: the plate or all plates, as its drop-down chose. */
    fun slice() = sliceAction()

    fun chooseSliceMode(mode: SliceMode) = setSliceMode(mode)

    fun cancelSlicing() = cancelPlateSlicing()

    fun dismissProblem() = dismissPlateProblem()

    /** "Arranging..." of the job numbered [job] closes. */
    fun dismissArrangeOngoing(job: Long) = dismissPlateProblem.arrangeOngoing(job)

    /** The warning of the object without area at [index] among them closes. */
    fun dismissZeroSizeObject(index: Int) = dismissPlateProblem.zeroSizeObject(index)

    fun dismissSeqPrintInfo() = dismissPlateProblem.seqPrintInfo()

    fun dismissExportFinished() = dismissPlateProblem.exportFinished()

    fun dismissNoticeNotification(notice: SettingsDialog) = dismissPlateProblem.notice(notice)

    fun dismissSimplifySuggestion(mesh: ScenePath) = dismissPlateProblem.simplifySuggestion(mesh)

    /** "Detail." ([detail]), or the close button, of "Configuration can update now.". */
    fun closeProfileUpdates(detail: Boolean) = dismissPlateProblem.profileUpdates(detail)

    fun dismissProfileUpdateInstalled(update: ProfileUpdate) = dismissPlateProblem.profileUpdateInstalled(update)

    /** "Simplify model" of the advice to simplify an object. */
    fun simplifySuggested(mesh: ScenePath) = openSimplify.suggested(mesh)

    /** is_valid_scale_ratio() of draw_size(): a ratio of effect, not too big, and positive. */
    private fun isValidScaleRatio(ratio: Double): Boolean = abs(ratio - 1.0) >= SVG_SCALE_RATIO_MIN && ratio <= SVG_SCALE_RATIO_MAX && ratio >= 1e-4

    /** is_approx() of two optional values: both unset, or both set and alike. */
    private fun sameOptional(a: Double?, b: Double?): Boolean = if (a == null || b == null) a == b else abs(a - b) < ANGLE_EPSILON

    private companion object {
        /** libslic3r's EPSILON, which is_approx() compares the text's angles and distances by. */
        const val ANGLE_EPSILON = 1e-4

        /** The longer side of the SVG window's picture (GuiCfg::texture_max_size_px), in pixels. */
        const val SVG_PREVIEW_SIZE = 512

        /** GLGizmoSVG's limits: depth, and the relative scale ratio of a change of size. */
        const val SVG_DEPTH_MIN = 0.01
        const val SVG_DEPTH_MAX = 1e4
        const val SVG_SCALE_RATIO_MIN = 1e-5
        const val SVG_SCALE_RATIO_MAX = 1e4

        /** The gizmos that turn the realistic view off while they are open: Seam, FdmSupports and FuzzySkin. */
        val REALISTIC_OFF_PAINTING = setOf(PaintKind.SEAM, PaintKind.SUPPORTS, PaintKind.FUZZY_SKIN)

        /** GLGizmoSimplify's "static int reduction = 2": Medium. */
        const val DEFAULT_REDUCTION = 2

        /** The assembly view's "Explosion Ratio" goes from 1 to 3. */
        /** How long the section view's plane rests before the engine cuts the objects there. */
        const val SECTION_CUT_DELAY_MS = 120L
        const val MIN_EXPLOSION_RATIO = 1.0
        const val MAX_EXPLOSION_RATIO = 3.0

        /** Configuration::decimate_ratio when a volume is selected. */
        const val DEFAULT_DECIMATE_RATIO = 50f

        /** The detail levels' max_error, from Extra high to Extra low. */
        val MAX_ERRORS = listOf(1e-3f, 1e-2f, 0.1f, 0.5f, 1f)

        // Keeps the upstream flow through configuration changes.
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** How long the object list's paint column waits for the canvas to show the object it selected. */
        const val SELECTION_WAIT_MILLIS = 1_000L

        /** LayersEditing::strength, and the timer that repeats a press held on the bar (GLCanvas3D::_start_timer()). */
        const val LAYER_EDIT_STRENGTH = 0.005
        const val LAYER_EDIT_INTERVAL_MILLIS = 100L

        // GizmoObjectManipulation.cpp: MAX_NUM, and the change it ignores (EPSILON).
        const val MAX_NUM = 9999.99
        const val POSITION_EPSILON = 1e-4
    }
}

/** What the measuring tool's engine session follows: the volumes to measure, or none. */
private sealed interface MeasureChange {
    /** The tool is closed. */
    data object Closed : MeasureChange

    /** Nothing is selected any more, which closes the tool. */
    data object Lost : MeasureChange

    /** The plate cannot change for now: the session stays as it is. */
    data object Waiting : MeasureChange

    data class Open(val target: MeasureTarget) : MeasureChange
}

/** What the brim ears tool's engine session follows: the copy to work on, or none. */
private sealed interface BrimEarsChange {
    /** The tool is closed. */
    data object Closed : BrimEarsChange

    /** The selection is another, which closes the tool. */
    data object Lost : BrimEarsChange

    /** The plate cannot change for now: the session stays as it is. */
    data object Waiting : BrimEarsChange

    data class Open(val target: BrimEarsTarget) : BrimEarsChange
}

/** What the measuring tool asks the engine, in order. */
private sealed interface MeasureCommand {
    data class Touch(val touch: MeasureTouch) : MeasureCommand

    data class Reset(val reset: MeasureReset) : MeasureCommand

    data class Scale(val ratio: Double) : MeasureCommand

    data class Assemble(val action: AssemblyAction, val values: List<Double>) : MeasureCommand
}

// m_only_select_plane: face to face, the features are the planes.
private fun MeasureTouch.Explore.ray(pointSelection: Boolean, assembly: AssemblyMode?) =
    MeasureRay(origin, direction, pointSelection, assembly == AssemblyMode.FACE_FACE, sphereRadius, assembly)

private fun MeasureTouch.Select.ray(pointSelection: Boolean, assembly: AssemblyMode?) =
    MeasureRay(origin, direction, pointSelection, assembly == AssemblyMode.FACE_FACE, sphereRadius, assembly)

/**
 * What fuzzy skin of the object painted with it comes from: the object's own
 * settings, the presets chosen and the process preset's values as edited.
 */
private data class FuzzySkinSettings(
    val mesh: ScenePath,
    val settings: ModelSettings?,
    val presets: Presets?,
    val process: PresetSettings?,
) {
    companion object {
        fun of(state: PlateState, mesh: ScenePath) = FuzzySkinSettings(
            mesh = mesh,
            settings = state.objects.firstOrNull { it.mesh == mesh }?.settings,
            presets = state.presets,
            process = state.settingsTabs[PresetKind.PRINT]?.settings,
        )
    }
}

package app.orcinus.shadow.slicing.nativebridge

/** Called by the native bridge, possibly from an Orca worker thread. */
internal fun interface NativeProgressListener {
    fun onProgress(percent: Int, message: String)
}

/**
 * Called by the native bridge on the thread of a load, as load_files() updates
 * its ProgressDialog; false cancels the load.
 */
internal fun interface NativeLoadProgressListener {
    fun onProgress(percent: Int, file: String): Boolean
}

/**
 * Called by the native bridge, possibly from an Orca worker thread, as a job
 * that places objects updates its status: the job (PlateJob in
 * orca_engine_adapter.hpp), its percent and the object it got to.
 */
internal fun interface NativePlacementProgressListener {
    fun onProgress(job: Int, percent: Int, name: String)
}

/** Constructed by the native bridge; field order matches native_bridge.cpp. */
internal class NativeSliceResult(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val layerCount: Long,
    @JvmField val estimatedPrintTimeSeconds: Long,
    @JvmField val filamentMicrometers: Long,
    @JvmField val toolpathsWritten: Boolean,
    @JvmField val wipeTowerWritten: Boolean,
    /** What the layer slider's menu offers for the print (SliceResult in orca_engine_adapter.hpp). */
    @JvmField val sequential: Boolean,
    @JvmField val canChangeFilament: Boolean,
    @JvmField val hasTemplate: Boolean,
    @JvmField val totalCost: Double,
    /** The plate's filaments, from 1, with eight amounts each in [filamentAmounts]: metres and grams for the model, support, flushing and wipe tower. */
    @JvmField val filaments: IntArray,
    @JvmField val filamentAmounts: DoubleArray,
    @JvmField val sliceInfoWritten: Boolean,
    /** Print::output_filename(), and the template's error when there is none. */
    @JvmField val outputName: String,
    @JvmField val outputNameError: String,
    @JvmField val notices: Array<NativeSliceNotice>,
    @JvmField val printReady: Boolean,
    @JvmField val postProcessSkipped: Boolean,
    @JvmField val primeTowerOutside: Boolean,
    @JvmField val spiralVase: Boolean,
    @JvmField val topZ: Double,
    @JvmField val addLineNumber: Boolean,
    /** The plate's codes once the PA pattern's took them, when [patternGcodesSet]: height, LayerGcodeType, filament, colour and G-code of each. */
    @JvmField val patternGcodesSet: Boolean,
    @JvmField val patternGcodeHeights: DoubleArray,
    @JvmField val patternGcodeTypes: LongArray,
    @JvmField val patternGcodeExtruders: IntArray,
    @JvmField val patternGcodeColors: Array<String>,
    @JvmField val patternGcodeExtras: Array<String>,
    /** The print's time in the stealth mode, 0 for a printer without it. */
    @JvmField val stealthPrintTimeSeconds: Long,
    /** The plate's objects, by index, a [SLICING_ERROR] names. */
    @JvmField val errorObjects: IntArray,
) {
    companion object {
        const val SUCCESS = 0L
        const val CANCELLED = 1L
        const val BUSY = 2L
        const val OUTPUT_WRITE_FAILED = 3L
        const val SLICING_FAILED = 4L
        const val PROFILE_NOT_FOUND = 5L
        const val MODEL_READ_FAILED = 6L
        const val ENGINE_NOT_READY = 7L
        const val INVALID_PRINT = 8L
        const val SLICING_ERROR = 9L
    }
}

/** Constructed by the native bridge; see PlateDescription in orca_engine_adapter.hpp. */
internal class NativePlateDescription(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val printableArea: DoubleArray,
    @JvmField val printableHeight: Double,
    @JvmField val plateTriangles: FloatArray,
    @JvmField val excludeTriangles: FloatArray,
    @JvmField val thinGridLines: FloatArray,
    @JvmField val boldGridLines: FloatArray,
    @JvmField val bedModelMesh: String,
    @JvmField val bedTexture: String,
    @JvmField val filamentColour: String,
    /** BuildVolume_Type, and the circle of a circular bed: x, y, radius. */
    @JvmField val buildVolumeType: Int,
    @JvmField val circle: DoubleArray,
    @JvmField val hotendModelMesh: String,
    @JvmField val defaultBed: Boolean,
    @JvmField val bedTypeLogo: Boolean,
    /** What every picture of the plate shows (BedLogoKind), its plate type, its rectangle (x, y, width, height) and its PNG. */
    @JvmField val logoKinds: IntArray,
    @JvmField val logoBedTypes: Array<String>,
    @JvmField val logoRects: DoubleArray,
    @JvmField val logoTextures: Array<String>,
    /** Every IDEX/IQEX zone: its mode, its ImexZoneKind, its corner count; the corners, x and y; and imex_viz_theme. */
    @JvmField val imexZoneModes: Array<String>,
    @JvmField val imexZoneKinds: IntArray,
    @JvmField val imexZoneCounts: IntArray,
    @JvmField val imexZoneTriangles: FloatArray,
    @JvmField val imexVizTheme: Int,
    /**
     * resolve_imex_marker_plan() of every mode with carriages: its name, primary head, box
     * (four values) and carriage count; every carriage's head and six values.
     */
    @JvmField val imexMarkerModes: Array<String>,
    @JvmField val imexMarkerPrimaryHeads: IntArray,
    @JvmField val imexMarkerBoxes: FloatArray,
    @JvmField val imexMarkerCounts: IntArray,
    @JvmField val imexMarkerHeads: IntArray,
    @JvmField val imexMarkerCarriages: FloatArray,
    /** calc_imex_ghosts(): every ghost head's mode, head and transform (16 values, column-major). */
    @JvmField val imexGhostModes: Array<String>,
    @JvmField val imexGhostHeads: IntArray,
    @JvmField val imexGhostTransforms: DoubleArray,
    /**
     * Every collision volume of the preview: its extruder, its z range, the
     * corner counts of its outline, cap, ribbon and owner border, the corners
     * x and y one after another; and every extruder's border colour, r, g, b, a.
     */
    @JvmField val exclusionVolumeExtruders: IntArray,
    @JvmField val exclusionVolumeRanges: DoubleArray,
    @JvmField val exclusionVolumeCounts: IntArray,
    @JvmField val exclusionVolumePoints: FloatArray,
    @JvmField val exclusionExtruderColors: FloatArray,
    /** PartPlate::belt_open_y(): the plates are open along Y for the containment tests. */
    @JvmField val beltOpenY: Boolean,
    /** build_plate_tilt_up_direction() of a tilted plate, x, y, z; empty for none. */
    @JvmField val gravityUp: DoubleArray,
)

/** Constructed by the native bridge; see WipeTowerState in orca_engine_adapter.hpp. */
internal class NativeWipeTower(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val shown: Boolean,
    @JvmField val x: Double,
    @JvmField val y: Double,
    @JvmField val width: Double,
    @JvmField val depth: Double,
    @JvmField val height: Double,
    @JvmField val rotation: Double,
    @JvmField val brimWidth: Double,
    /** The filaments printed on the plate, 1-based. */
    @JvmField val filaments: DoubleArray,
    @JvmField val primeTower: Boolean,
    @JvmField val flushIntoInfill: Boolean,
    @JvmField val flushIntoObjects: Boolean,
    @JvmField val flushIntoSupport: Boolean,
)

/** Constructed by the native bridge; see BeltPurgeTowers in orca_engine_adapter.hpp. */
internal class NativeBeltPurgeTowers(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val removed: IntArray,
    @JvmField val added: NativeImportedModels,
    @JvmField val signatures: LongArray,
)

/** Constructed by the native bridge; see FlushVolumes in orca_engine_adapter.hpp. */
internal class NativeFlushVolumes(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val filaments: Long,
    @JvmField val nozzles: Long,
    @JvmField val matrix: DoubleArray,
    @JvmField val automatic: DoubleArray,
    @JvmField val multipliers: DoubleArray,
    @JvmField val modified: Boolean,
    /** update_flush_volumes(): the project's volumes changed. */
    @JvmField val updated: Boolean,
)

/** Constructed by the native bridge; see PaintingState in orca_engine_adapter.hpp. */
internal class NativePainting(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val hit: Boolean,
    /** The states the model is painted with (EnforcerBlockerType; the filaments for colour). */
    @JvmField val states: DoubleArray,
    /** The mesh of the triangles painted in each of them, and the volume it lies on. */
    @JvmField val meshes: Array<String>,
    @JvmField val volumes: IntArray,
    /** The painted facets of the object's own mesh and of each part. */
    @JvmField val facets: String,
    @JvmField val partFacets: Array<String>,
    /** Whether the tool can undo or redo a stroke. */
    @JvmField val canUndo: Boolean,
    @JvmField val canRedo: Boolean,
)

/** Constructed by the native bridge; see ModelInspection in orca_engine_adapter.hpp. */
internal class NativeModelInspection(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val facetCount: Long,
    @JvmField val openEdges: Long,
    @JvmField val volume: Double,
    @JvmField val sizeX: Double,
    @JvmField val sizeY: Double,
    @JvmField val sizeZ: Double,
    @JvmField val instanceMatrix: DoubleArray,
    /** NativeVolumeState. */
    @JvmField val volumeState: Long,
    @JvmField val sphereCenter: DoubleArray,
    @JvmField val sphereRadius: Double,
    @JvmField val rotationDegrees: DoubleArray,
    @JvmField val unscaledSize: DoubleArray,
    @JvmField val boxCenter: DoubleArray,
    /** The size of its volumes in its own coordinates. */
    @JvmField val localSize: DoubleArray,
)

/** Constructed by the native bridge; see PlateInspection in orca_engine_adapter.hpp. */
internal class NativePlateInspection(
    @JvmField val status: Long,
    @JvmField val message: String,
    /** The copies of every object of the plate as placed, in the plate's order. */
    @JvmField val objects: Array<Array<NativeModelInspection>>,
    /** The number of plates afterwards. */
    @JvmField val plates: Int,
    /** After arranging, the plate's indexes in the objects' new order; empty when it stays. */
    @JvmField val objectOrder: IntArray,
    /** The job was cancelled and placed nothing; [objects] is empty. */
    @JvmField val cancelled: Boolean,
    /** The objects without area the arrangement told of (ArrangeJob::check_unprintable()). */
    @JvmField val zeroSizeObjects: Array<String>,
)

/** Constructed by the native bridge: place_instance(). */
internal class NativeInstancePlacement(
    @JvmField val inspection: NativeModelInspection,
    /** The indexes of the copies that followed the placed one, among the object's. */
    @JvmField val synchronizedIndexes: IntArray,
    @JvmField val synchronized: Array<NativeModelInspection>,
)

/** Constructed by the native bridge: describe_volume(), its numbers as VolumeDescription.values(). */
internal class NativeVolumeDescription(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val values: DoubleArray,
)

internal class NativeFlatteningPlanes(
    @JvmField val status: Long,
    @JvmField val message: String,
    /** x, y, z per plane. */
    @JvmField val normals: DoubleArray,
    /** Points per plane. */
    @JvmField val vertexCounts: IntArray,
    /** x, y, z per point of every plane in turn. */
    @JvmField val vertices: FloatArray,
)

/** Constructed by the native bridge; see PresetItem in orca_engine_adapter.hpp. */
internal class NativePresetItem(
    @JvmField val name: String,
    @JvmField val label: String,
    /** PresetGroup. */
    @JvmField val group: Long,
    @JvmField val subgroup: String,
    @JvmField val subgroupMsgid: Boolean,
    @JvmField val selected: Boolean,
    @JvmField val color: String,
)

/** Constructed by the native bridge; see SliceNotice in orca_engine_adapter.hpp. */
internal class NativeSliceNotice(
    @JvmField val level: Long,
    @JvmField val text: Array<NativeUiText>,
    @JvmField val objectIndex: Int,
    @JvmField val instanceIndex: Int,
    @JvmField val stepWarning: Boolean,
)

/** Constructed by the native bridge; see PresetState in orca_engine_adapter.hpp. */
internal class NativePresetState(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val setupRequired: Boolean,
    @JvmField val printer: String,
    @JvmField val filament: String,
    @JvmField val process: String,
    @JvmField val filamentSlots: Array<String>,
    @JvmField val filamentColors: Array<String>,
    @JvmField val filamentTypes: Array<String>,
    @JvmField val filamentDisplayTypes: Array<String>,
    @JvmField val bedTypeValues: Array<String>,
    @JvmField val bedTypeLabels: Array<String>,
    @JvmField val bedType: String,
    @JvmField val bedTypeSelectable: Boolean,
    @JvmField val plateBedTypeSelectable: Boolean,
    @JvmField val multiMaterialButtons: Boolean,
    @JvmField val i3Structure: Boolean,
    @JvmField val sequentialPrint: Boolean,
    @JvmField val minLayerHeights: DoubleArray,
    @JvmField val printers: Array<NativePresetItem>,
    @JvmField val filaments: Array<NativePresetItem>,
    @JvmField val processes: Array<NativePresetItem>,
    @JvmField val nozzleDiameters: Array<String>,
    @JvmField val nozzleDiameter: String,
    @JvmField val asksUnsavedChanges: Boolean,
    @JvmField val changedKind: Long,
    @JvmField val unsavedChanges: Array<NativePresetChange>,
    @JvmField val canTransfer: Boolean,
    @JvmField val saveName: String,
    @JvmField val saveNameCopySuffix: Boolean,
    @JvmField val saveCanOverwrite: Boolean,
    @JvmField val changedPreset: String,
    /** The changes a Transfer leaves behind: the values of the extruder variants (transfer_dropped). */
    @JvmField val transferDropped: Array<String>,
    @JvmField val cancelSelects: Boolean,
    @JvmField val tabPrinters: Array<NativePresetItem>,
    @JvmField val tabFilaments: Array<NativePresetItem>,
    @JvmField val printerCover: String,
    @JvmField val nozzleType: String,
    @JvmField val extruderCount: Int,
    @JvmField val pelletPrinter: Boolean,
    @JvmField val physicalFilaments: Int,
    @JvmField val mixedFilaments: Array<NativeMixedFilamentSlot>,
    /** An IDEX/IQEX printer's plate modes and the icon of each (ImexModeKind), and the process preset's mode. */
    @JvmField val imexModes: Array<String>,
    @JvmField val imexModeKinds: IntArray,
    @JvmField val imexProcessMode: String,
    /** effective_physical_extruder_map() of an IDEX/IQEX printer. */
    @JvmField val imexPhysicalExtruderMap: IntArray,
    /** project_config's filament_multi_colour and filament_colour_type, as they are. */
    @JvmField val filamentMultiColors: Array<String>,
    @JvmField val filamentColorTypes: Array<String>,
    /** The sidebar's extruder cards (ExtruderCard). */
    @JvmField val extruderCards: Array<NativeExtruderCard>,
)

/** Constructed by the native bridge; see ExtruderCard in orca_engine_adapter.hpp. */
internal class NativeExtruderCard(
    @JvmField val extruder: Int,
    @JvmField val title: String,
    @JvmField val diameters: Array<String>,
    @JvmField val diameter: String,
    @JvmField val flowTypes: IntArray,
    @JvmField val flowLabels: Array<String>,
    @JvmField val flowType: Int,
    @JvmField val flowShown: Boolean,
    @JvmField val ams4: Int,
    @JvmField val ams1: Int,
)

/** MixedFilament of orca_engine_adapter.hpp; the curve flattened to x, y and the two tangents of each point. */
internal class NativeMixedFilament(
    @JvmField val components: IntArray,
    @JvmField val ratios: IntArray,
    @JvmField val gradient: Boolean,
    @JvmField val gradientDirection: Int,
    @JvmField val perPartGradient: Boolean,
    @JvmField val curve: DoubleArray,
)

/** Constructed by the native bridge; see MixedFilamentSlot in orca_engine_adapter.hpp. */
internal class NativeMixedFilamentSlot(
    @JvmField val slot: Int,
    @JvmField val mix: NativeMixedFilament,
    @JvmField val broken: Boolean,
    @JvmField val ramp: Array<String>,
)

/** Constructed by the native bridge; see MixedFilamentPreview, its recommendations as parallel arrays. */
internal class NativeMixedFilamentPreview(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val color: String,
    @JvmField val ramp: Array<String>,
    @JvmField val hasUnselected: Boolean,
    @JvmField val mismatchedTypes: Array<String>,
    @JvmField val mismatchedSlots: Array<IntArray>,
    @JvmField val recommendationComponents: Array<IntArray>,
    @JvmField val recommendationRatios: Array<IntArray>,
    @JvmField val recommendationColors: Array<String>,
    @JvmField val recommendationNames: Array<String>,
)

/** Constructed by the native bridge; see ColorDecomposeResult in orca_engine_adapter.hpp. */
internal class NativeColorDecomposeResult(
    @JvmField val mode: Int,
    @JvmField val matchedColor: String,
    @JvmField val componentColors: Array<String>,
    @JvmField val componentRatios: IntArray,
    @JvmField val componentFilaments: IntArray,
    @JvmField val componentBases: IntArray,
    @JvmField val newPhysical: Int,
    @JvmField val mixable: Boolean,
    @JvmField val mix: NativeMixedFilament,
    @JvmField val missingComponents: IntArray,
    @JvmField val missingColors: Array<String>,
    @JvmField val missingPresets: Array<String>,
    @JvmField val missingBases: IntArray,
    @JvmField val missingTypes: Array<String>,
)

/** Constructed by the native bridge; see ColorDecomposition in orca_engine_adapter.hpp. */
internal class NativeColorDecomposition(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val target: String,
    @JvmField val colors: Array<String>,
    @JvmField val names: Array<String>,
    @JvmField val types: Array<String>,
    @JvmField val official: BooleanArray,
    @JvmField val source: Int,
    @JvmField val filamentCount: Int,
    @JvmField val preferredType: String,
    @JvmField val results: Array<NativeColorDecomposeResult>,
)

/** Constructed by the native bridge; see StandardRecipe in orca_engine_adapter.hpp. */
internal class NativeStandardRecipe(
    @JvmField val valid: Boolean,
    @JvmField val matchedColor: String,
    @JvmField val colors: Array<String>,
    @JvmField val ratios: IntArray,
)

/** Constructed by the native bridge; see DirtyPreset in orca_engine_adapter.hpp. */
internal class NativeDirtyPreset(
    @JvmField val kind: Long,
    @JvmField val name: String,
    @JvmField val canOverwrite: Boolean,
    @JvmField val saveName: String,
    @JvmField val saveNameCopySuffix: Boolean,
    @JvmField val changes: Array<NativePresetChange>,
)

internal class NativeDirtyPresets(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val presets: Array<NativeDirtyPreset>,
)

/** Constructed by the native bridge; see FilamentColorCode in orca_engine_adapter.hpp. */
internal class NativeFilamentColorCode(
    @JvmField val code: String,
    @JvmField val colors: Array<String>,
    @JvmField val type: Int,
    @JvmField val nameLanguages: Array<String>,
    @JvmField val names: Array<String>,
)

/** Constructed by the native bridge; see FilamentColorCodes in orca_engine_adapter.hpp. */
internal class NativeFilamentColorCodes(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val filamentType: String,
    @JvmField val official: Boolean,
    @JvmField val currentColors: Array<String>,
    @JvmField val currentType: Int,
    @JvmField val codes: Array<NativeFilamentColorCode>,
    @JvmField val currentCode: Long,
)

/** Constructed by the native bridge; see PresetChange in orca_engine_adapter.hpp. */
internal class NativePresetChange(
    @JvmField val id: String,
    @JvmField val category: Array<NativeUiText>,
    @JvmField val group: Array<NativeUiText>,
    @JvmField val label: Array<NativeUiText>,
    @JvmField val oldValue: Array<NativeUiText>,
    @JvmField val newValue: Array<NativeUiText>,
)

/** Constructed by the native bridge; see SetupPrinterModel in orca_engine_adapter.hpp. */
internal class NativeSetupPrinterModel(
    @JvmField val vendor: String,
    @JvmField val model: String,
    @JvmField val name: String,
    @JvmField val nozzleDiameters: Array<String>,
    @JvmField val defaultMaterials: Array<String>,
    @JvmField val cover: String,
    @JvmField val installedNozzles: Array<String>,
)

internal class NativeSetupPrinters(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val models: Array<NativeSetupPrinterModel>,
)

/** Constructed by the native bridge; see SetupFilament in orca_engine_adapter.hpp. */
internal class NativeSetupFilament(
    @JvmField val name: String,
    @JvmField val vendor: String,
    @JvmField val type: String,
    @JvmField val models: IntArray,
    @JvmField val selected: Boolean,
)

internal class NativeSetupFilaments(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val filaments: Array<NativeSetupFilament>,
)

/** Constructed by the native bridge; see UiText in orca_engine_adapter.hpp. */
internal class NativeUiText(
    @JvmField val context: String,
    @JvmField val msgid: String,
    @JvmField val msgidPlural: String,
    @JvmField val count: Long,
    @JvmField val args: Array<String>,
    @JvmField val translateArgs: Boolean,
)

/** Constructed by the native bridge; see SettingDefinition in orca_engine_adapter.hpp. */
internal class NativeSettingDefinition(
    @JvmField val key: String,
    /** ConfigOptionType. */
    @JvmField val type: Long,
    @JvmField val label: String,
    @JvmField val sidetext: String,
    /** The page of the tab the setting belongs to, which the object list names its settings by. */
    @JvmField val category: String,
    /** ConfigOptionMode. */
    @JvmField val mode: Long,
    /** ConfigOptionDef::GUIType. */
    @JvmField val guiType: Long,
    @JvmField val enumValues: Array<String>,
    @JvmField val enumLabels: Array<String>,
    @JvmField val multiline: Boolean,
    @JvmField val fullWidth: Boolean,
    @JvmField val isCode: Boolean,
    @JvmField val height: Int,
)

internal class NativeSettingDefinitions(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val settings: Array<NativeSettingDefinition>,
)

/** Constructed by the native bridge; see SettingsDialog in orca_engine_adapter.hpp. */
internal class NativeSettingsDialog(
    @JvmField val id: String,
    /** DialogIcon. */
    @JvmField val icon: Long,
    @JvmField val title: Array<NativeUiText>,
    @JvmField val text: Array<NativeUiText>,
    @JvmField val question: Boolean,
    @JvmField val yes: NativeUiText,
    @JvmField val no: NativeUiText,
    /** RichMessageDialog's check box: its label (empty for none), and whether it starts checked. */
    @JvmField val checkbox: NativeUiText,
    @JvmField val checked: Boolean,
)

/** Constructed by the native bridge; see SettingsLineOption in orca_engine_adapter.hpp. */
internal class NativeSettingsLineOption(
    @JvmField val id: String,
    @JvmField val key: String,
    @JvmField val index: Int,
    @JvmField val label: String,
    @JvmField val fullWidth: Boolean,
    @JvmField val isCode: Boolean,
    @JvmField val multiline: Boolean,
    @JvmField val height: Int,
    @JvmField val editCustomGcode: Boolean,
)

/** Constructed by the native bridge; see SettingsLine in orca_engine_adapter.hpp. */
internal class NativeSettingsLine(
    @JvmField val label: String,
    @JvmField val tooltip: String,
    @JvmField val separator: Boolean,
    /** SettingWidget. */
    @JvmField val widget: Long,
    @JvmField val hasOverride: Boolean,
    @JvmField val options: Array<NativeSettingsLineOption>,
    @JvmField val labelPath: String,
)

/** Constructed by the native bridge; see SettingsGroup in orca_engine_adapter.hpp. */
internal class NativeSettingsGroup(
    @JvmField val title: String,
    @JvmField val icon: String,
    @JvmField val lines: Array<NativeSettingsLine>,
)

/** Constructed by the native bridge; see SettingsPage in orca_engine_adapter.hpp. */
internal class NativeSettingsPage(
    @JvmField val title: String,
    @JvmField val label: Array<NativeUiText>,
    @JvmField val icon: String,
    @JvmField val groups: Array<NativeSettingsGroup>,
    @JvmField val modified: Boolean,
)

/** Constructed by the native bridge; see SettingState in orca_engine_adapter.hpp. */
internal class NativeSettingState(
    @JvmField val id: String,
    @JvmField val key: String,
    @JvmField val value: String,
    @JvmField val modified: Boolean,
    @JvmField val system: Boolean,
    @JvmField val enabled: Boolean,
    @JvmField val visible: Boolean,
    @JvmField val hasChoices: Boolean,
    @JvmField val choiceValues: Array<String>,
    @JvmField val choiceLabels: Array<String>,
    @JvmField val nullable: Boolean,
    @JvmField val isNil: Boolean,
    /** The selected objects disagree on the value. */
    @JvmField val mixed: Boolean,
    @JvmField val overrideEnabled: Boolean,
    @JvmField val listValues: Array<String>,
    /** Why the field is disabled or its line hidden; empty when the tab gave no reason. */
    @JvmField val disabledReason: Array<NativeUiText>,
    /** The values of a row of the IDEX/IQEX modes table in the saved preset. */
    @JvmField val savedListValues: Array<String>,
)

/** Constructed by the native bridge; see PresetSettings in orca_engine_adapter.hpp. */
internal class NativePresetSettings(
    @JvmField val status: Long,
    @JvmField val message: String,
    /** PresetKind. */
    @JvmField val kind: Long,
    @JvmField val preset: String,
    @JvmField val label: String,
    @JvmField val dirty: Boolean,
    @JvmField val savedDirty: Boolean,
    @JvmField val isDefault: Boolean,
    @JvmField val isSystem: Boolean,
    @JvmField val hasParent: Boolean,
    @JvmField val canDelete: Boolean,
    /** SettingsMode. */
    @JvmField val mode: Long,
    @JvmField val pages: Array<NativeSettingsPage>,
    @JvmField val activePage: String,
    /** Tab::m_variant_combo: the extruder variants of the filament tab, and the shown one. */
    @JvmField val variants: Array<String>,
    @JvmField val variant: Long,
    /** Tab::m_extruder_sync beside the switch: whether it is enabled. */
    @JvmField val extruderSync: Boolean,
    @JvmField val settings: Array<NativeSettingState>,
    @JvmField val saveName: String,
    @JvmField val saveNameCopySuffix: Boolean,
    @JvmField val notices: Array<NativeSettingsDialog>,
    @JvmField val hasQuestion: Boolean,
    @JvmField val question: NativeSettingsDialog,
    @JvmField val questionLoadsSelection: Boolean,
    /** The settings of every selected object, or of the plate, after the request. */
    @JvmField val hasModelSettings: Boolean,
    @JvmField val modelSettingKeys: Array<Array<String>>,
    @JvmField val modelSettingValues: Array<Array<String>>,
)

/** Constructed by the native bridge; see ExtruderSyncCell in orca_engine_adapter.hpp. */
internal class NativeExtruderSyncCell(
    @JvmField val index: Int,
    @JvmField val copies: Boolean,
    @JvmField val value: Array<NativeUiText>,
)

/** Constructed by the native bridge; see ExtruderSyncRow in orca_engine_adapter.hpp. */
internal class NativeExtruderSyncRow(
    @JvmField val key: String,
    @JvmField val category: Array<NativeUiText>,
    @JvmField val group: Array<NativeUiText>,
    @JvmField val label: Array<NativeUiText>,
    @JvmField val cells: Array<NativeExtruderSyncCell>,
)

/** Constructed by the native bridge; see ExtruderSync in orca_engine_adapter.hpp. */
internal class NativeExtruderSync(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val columns: Array<String>,
    @JvmField val source: Int,
    @JvmField val title: Array<NativeUiText>,
    @JvmField val header: Array<NativeUiText>,
    @JvmField val rows: Array<NativeExtruderSyncRow>,
)

/** Constructed by the native bridge; see PresetNames in orca_engine_adapter.hpp. */
/** Constructed by the native bridge; see PrinterConnection in orca_engine_adapter.hpp. */
internal class NativePrinterConnection(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val keys: Array<String>,
    @JvmField val values: Array<String>,
    @JvmField val saveName: String,
    @JvmField val saveNameCopySuffix: Boolean,
    @JvmField val webUi: String,
    @JvmField val apiKey: String,
    @JvmField val bambuDeviceTab: Boolean,
    @JvmField val printerType: String,
    @JvmField val use3mf: Boolean,
)

/** Constructed by the native bridge; see CreateFilamentOptions in orca_engine_adapter.hpp. */
internal class NativeCreateFilamentOptions(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val vendors: Array<String>,
    @JvmField val types: Array<String>,
    @JvmField val baseFilaments: Array<String>,
    /** The presets of the chosen filament: the printer of each, and its name. */
    @JvmField val presetPrinters: Array<String>,
    @JvmField val presetNames: Array<String>,
    /** Every preset of the chosen type, the same way. */
    @JvmField val copyPrinters: Array<String>,
    @JvmField val copyNames: Array<String>,
)

/** Constructed by the native bridge; see CreatePrinterOptions in orca_engine_adapter.hpp. */
internal class NativeCreatePrinterOptions(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val vendors: Array<String>,
    @JvmField val models: Array<String>,
    @JvmField val nozzleDiameters: Array<String>,
    @JvmField val existingPrinters: Array<String>,
    @JvmField val presetVendors: Array<String>,
    @JvmField val printerPresets: Array<String>,
    @JvmField val filamentPresets: Array<String>,
    @JvmField val processPresets: Array<String>,
    @JvmField val templateAllowed: Boolean,
)

/** Read by the native bridge; see CreatePrinterRequest in orca_engine_adapter.hpp. */
internal class NativeCreatePrinterRequest(
    @JvmField val createNozzle: Boolean,
    @JvmField val customPrinter: Boolean,
    @JvmField val vendor: String,
    @JvmField val model: String,
    @JvmField val existingPrinter: String,
    @JvmField val nozzle: String,
    @JvmField val customNozzle: Boolean,
    @JvmField val customNozzleDiameter: String,
    @JvmField val sizeX: Double,
    @JvmField val sizeY: Double,
    @JvmField val originX: Double,
    @JvmField val originY: Double,
    @JvmField val maxPrintHeight: Double,
    @JvmField val customTexture: String,
    @JvmField val customModel: String,
    @JvmField val presetVendor: String,
    @JvmField val printerPreset: String,
    @JvmField val fromTemplate: Boolean,
    @JvmField val filamentPresets: Array<String>,
    @JvmField val processPresets: Array<String>,
)

/** Constructed by the native bridge; see PresetCreation in orca_engine_adapter.hpp. */
internal class NativePresetCreation(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val hasQuestion: Boolean,
    @JvmField val question: NativeSettingsDialog,
    @JvmField val name: String,
)

/** Constructed by the native bridge; see CustomFilaments in orca_engine_adapter.hpp. */
internal class NativeCustomFilaments(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val ids: Array<String>,
    @JvmField val names: Array<String>,
)

/** Constructed by the native bridge; see FilamentPresetList in orca_engine_adapter.hpp. */
internal class NativeFilamentPresets(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val name: String,
    @JvmField val vendor: String,
    @JvmField val type: String,
    @JvmField val serial: String,
    @JvmField val printers: Array<String>,
    @JvmField val presets: Array<String>,
)

/** Constructed by the native bridge; see ConfigExportOptions in orca_engine_adapter.hpp. */
internal class NativeConfigExportOptions(
    @JvmField val status: Long,
    @JvmField val message: String,
    /** The name of every entry, with how many presets it carries. */
    @JvmField val names: Array<String>,
    @JvmField val counts: LongArray,
    @JvmField val note: String,
)

/** Constructed by the native bridge; see PresetBundleEntry in orca_engine_adapter.hpp. */
internal class NativePresetBundle(
    @JvmField val id: String,
    @JvmField val name: String,
    /** PresetBundleType. */
    @JvmField val type: Long,
    @JvmField val version: String,
    @JvmField val printers: Array<String>,
    @JvmField val filaments: Array<String>,
    @JvmField val processes: Array<String>,
    @JvmField val updateAvailable: Boolean,
    @JvmField val unauthorized: Boolean,
)

/** Constructed by the native bridge; see PresetBundles in orca_engine_adapter.hpp. */
internal class NativePresetBundles(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val bundles: Array<NativePresetBundle>,
)

/** Constructed by the native bridge; see ConfigTransfer in orca_engine_adapter.hpp. */
internal class NativeConfigTransfer(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val names: Array<String>,
    /** The preset the import waits for an answer about; empty when it does not. */
    @JvmField val overwritePreset: String,
)

/** Constructed by the native bridge; see PresetKindComparison in orca_engine_adapter.hpp. */
internal class NativePresetKindComparison(
    /** PresetKind. */
    @JvmField val kind: Long,
    @JvmField val leftPresets: Array<NativePresetItem>,
    @JvmField val rightPresets: Array<NativePresetItem>,
    @JvmField val left: String,
    @JvmField val right: String,
    @JvmField val problem: String,
    @JvmField val changes: Array<NativePresetChange>,
    @JvmField val edited: String,
    @JvmField val editedDirty: Boolean,
)

/** Constructed by the native bridge; see PresetComparison in orca_engine_adapter.hpp. */
internal class NativePresetComparison(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val kinds: Array<NativePresetKindComparison>,
)

/** Constructed by the native bridge; see SearchOption in orca_engine_adapter.hpp. */
internal class NativeSearchOption(
    @JvmField val kind: Long,
    @JvmField val key: String,
    @JvmField val id: String,
    @JvmField val page: Array<NativeUiText>,
    @JvmField val group: Array<NativeUiText>,
    @JvmField val label: Array<NativeUiText>,
    @JvmField val mode: Long,
    @JvmField val tooltip: Array<NativeUiText>,
    @JvmField val labelPath: String,
)

internal class NativeSearchCatalog(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val options: Array<NativeSearchOption>,
)

/** Constructed by the native bridge; see ThumbnailSizes in orca_engine_adapter.hpp. */
/** Constructed by the native bridge; see PlateValidation in orca_engine_adapter.hpp. */
internal class NativePlateValidation(
    @JvmField val read: Boolean,
    @JvmField val errorText: String,
    @JvmField val errorObject: Int,
    @JvmField val errorInstance: Int,
    @JvmField val errorOption: String,
    /** Every warning: its text, object and copy indexes, and setting. */
    @JvmField val warningTexts: Array<String>,
    @JvmField val warningObjects: IntArray,
    @JvmField val warningInstances: IntArray,
    @JvmField val warningOptions: Array<String>,
    @JvmField val clearanceCounts: IntArray,
    @JvmField val clearance: DoubleArray,
    @JvmField val clearanceFill: DoubleArray,
    @JvmField val heightFill: DoubleArray,
    @JvmField val sequence: IntArray,
    @JvmField val printObjects: IntArray,
    @JvmField val printZMin: DoubleArray,
    /** PlateNoticeKind of every warning of the plate's filaments, and its text. */
    @JvmField val noticeKinds: IntArray,
    @JvmField val noticeTexts: Array<String>,
    /** Every copy's outline about its offset (point counts, then x and y), and its top. */
    @JvmField val copyHullCounts: IntArray,
    @JvmField val copyHulls: DoubleArray,
    @JvmField val copyTops: DoubleArray,
    /** PartPlate::has_imex_multimaterial_conflict(). */
    @JvmField val imexConflict: Boolean,
    /**
     * The collision volumes' prism height of every plate, the copies' parts
     * inside them (x, y, z of every corner), the copies they turn Colliding
     * (object and copy indexes), and every extruder's border colour (r, g, b, a).
     */
    @JvmField val exclusionHeights: DoubleArray,
    @JvmField val exclusionIntersections: FloatArray,
    @JvmField val exclusionCollidingObjects: IntArray,
    @JvmField val exclusionCollidingInstances: IntArray,
    @JvmField val exclusionExtruderColors: FloatArray,
)

/** Constructed by the native bridge; see ObjectMasses in orca_engine_adapter.hpp. */
internal class NativeObjectMasses(
    @JvmField val read: Boolean,
    /** Per object: 1 for an assembly, and its solid count. */
    @JvmField val assembly: IntArray,
    @JvmField val solidCounts: IntArray,
    /** Per solid: mass, volume, center x, y, z and the spread row by row. */
    @JvmField val solids: DoubleArray,
    /** Per solid: its hull's point count, the points' x and y, and its z range. */
    @JvmField val hullCounts: IntArray,
    @JvmField val hulls: DoubleArray,
    @JvmField val zRanges: DoubleArray,
)

internal class NativeThumbnailSizes(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val sizes: IntArray,
)

/** Constructed by the native bridge; see GcodePlaceholder in orca_engine_adapter.hpp. */
internal class NativeGcodePlaceholder(
    @JvmField val parent: Int,
    /** GcodePlaceholderType. */
    @JvmField val type: Long,
    @JvmField val label: Array<NativeUiText>,
    @JvmField val key: String,
    @JvmField val text: String,
    @JvmField val icon: String,
    @JvmField val expanded: Boolean,
)

internal class NativeGcodePlaceholders(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val value: String,
    @JvmField val placeholders: Array<NativeGcodePlaceholder>,
)

/** Constructed by the native bridge; see GcodePlaceholderInfo in orca_engine_adapter.hpp. */
internal class NativeGcodePlaceholderInfo(
    @JvmField val label: Array<NativeUiText>,
    @JvmField val type: String,
    @JvmField val description: Array<NativeUiText>,
    @JvmField val undefined: Boolean,
)

/** Constructed by the native bridge; see BedShapeState in orca_engine_adapter.hpp. */
internal class NativeBedShape(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val kind: Long,
    @JvmField val sizeX: Double,
    @JvmField val sizeY: Double,
    @JvmField val originX: Double,
    @JvmField val originY: Double,
    @JvmField val diameter: Double,
    @JvmField val texture: String,
    @JvmField val model: String,
    @JvmField val points: DoubleArray,
)

internal class NativePresetNames(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val names: Array<String>,
)

/** Constructed by the native bridge; see PresetNameValidation in orca_engine_adapter.hpp. */
internal class NativePresetNameValidation(
    @JvmField val status: Long,
    @JvmField val message: String,
    /** PresetNameCheck. */
    @JvmField val check: Long,
    @JvmField val info: Array<NativeUiText>,
    @JvmField val existing: Boolean,
    @JvmField val existingInProject: Boolean,
    @JvmField val editedInProject: Boolean,
)

/**
 * The objects of a plate as the bridge reads them (to_plate() in
 * native_bridge.cpp), by field name: parallel arrays with an entry per object,
 * per copy, per part or per height range, in the plate's order.
 */
internal class NativePlate(
    /** The model file of every object; empty for the built-in 20 mm calibration cube. */
    @JvmField val modelPaths: Array<String>,
    /** How many copies every object has, whose placements follow in turn, column-major 4 x 4. */
    @JvmField val instanceCounts: IntArray,
    @JvmField val placements: DoubleArray,
    @JvmField val autoDrops: BooleanArray,
    @JvmField val printable: BooleanArray,
    @JvmField val settingKeys: Array<Array<String>>,
    @JvmField val settingValues: Array<Array<String>>,
    /** How many parts every object has, then their shapes, types and transformations. */
    @JvmField val partCounts: IntArray,
    @JvmField val partShapes: Array<String>,
    @JvmField val partTypes: LongArray,
    @JvmField val partMatrices: DoubleArray,
    @JvmField val partSettingKeys: Array<Array<String>>,
    @JvmField val partSettingValues: Array<Array<String>>,
    /** The facets painted with the filaments of the plate, per object and per part. */
    @JvmField val painted: Array<String>,
    @JvmField val partPainted: Array<String>,
    @JvmField val rangeCounts: IntArray,
    @JvmField val rangeHeights: DoubleArray,
    @JvmField val rangeSettingKeys: Array<Array<String>>,
    @JvmField val rangeSettingValues: Array<Array<String>>,
    /** Where every object's own mesh stands in it, 16 each; all zero centres it around the origin. */
    @JvmField val objectMatrices: DoubleArray,
    /** The mesh file of every part; empty for a generated shape. */
    @JvmField val partSources: Array<String>,
    @JvmField val partNames: Array<String>,
    /** The settings of every object's own mesh (its first ModelVolume). */
    @JvmField val volumeSettingKeys: Array<Array<String>>,
    @JvmField val volumeSettingValues: Array<Array<String>>,
    /** The units every object's own mesh and every part were converted from (ModelVolume::source). */
    @JvmField val volumeFromInches: BooleanArray,
    @JvmField val volumeFromMeters: BooleanArray,
    @JvmField val partFromInches: BooleanArray,
    @JvmField val partFromMeters: BooleanArray,
    /** ModelObject::name of every object and the name of its own mesh; empty keeps the file's. */
    @JvmField val names: Array<String>,
    @JvmField val volumeNames: Array<String>,
    /** The files every object's own mesh and every part were read from (ModelVolume::source.input_file). */
    @JvmField val volumeInputFiles: Array<String>,
    @JvmField val partInputFiles: Array<String>,
    /** The cut every object is a part of, three each (CutId.values), and the cut info of every own mesh and part, six each (CutInfo.values). */
    @JvmField val cutIds: LongArray,
    @JvmField val volumeCutInfo: DoubleArray,
    @JvmField val partCutInfo: DoubleArray,
    /** The dimensions of every generated part (ObjectPart.shapeSize); empty for its default size. */
    @JvmField val partShapeSizes: Array<DoubleArray>,
    /** The variable layer height of every object (ModelObject::layer_height_profile); empty for none. */
    @JvmField val layerHeightProfiles: Array<DoubleArray>,
    /** The brim ears of every object (ModelObject::brim_points): x, y, z and the radius of each. */
    @JvmField val brimPoints: Array<DoubleArray>,
    /**
     * Every copy's place in the assembly view (ModelInstance::m_assemble_transformation),
     * 16 each in the copies' order, which counts only where [assembled]; and
     * its offset to the assembly (m_offset_to_assembly), 3 each.
     */
    @JvmField val assembleMatrices: DoubleArray,
    @JvmField val assembled: BooleanArray,
    @JvmField val offsetsToAssembly: DoubleArray,
    /** The text or the SVG every object's own mesh and every part was embossed from; empty for none. */
    @JvmField val volumeEmboss: Array<String>,
    @JvmField val partEmboss: Array<String>,
    /** Where every own mesh and every part was in its file, five each (VolumeOrigin.values). */
    @JvmField val volumeOrigins: DoubleArray,
    @JvmField val partOrigins: DoubleArray,
    /** The mesh stats of every own mesh and every part, six each (MeshErrors.values). */
    @JvmField val volumeMeshErrors: LongArray,
    @JvmField val partMeshErrors: LongArray,
    /** ModelObject::origin_translation of every object, three each. */
    @JvmField val originTranslations: DoubleArray,
)

/** Constructed by the native bridge; see ImportedObject in orca_engine_adapter.hpp. */
internal class NativeImportedObject(
    @JvmField val name: String,
    @JvmField val modelPath: String,
    @JvmField val matrix: DoubleArray,
    @JvmField val meshPath: String,
    /** Every copy as it stands. */
    @JvmField val instances: Array<NativeModelInspection>,
    /** ModelVolume::name and config of its own mesh. */
    @JvmField val volumeName: String,
    @JvmField val volumeSettingKeys: Array<String>,
    @JvmField val volumeSettingValues: Array<String>,
    @JvmField val partNames: Array<String>,
    /** VolumeType. */
    @JvmField val partTypes: LongArray,
    @JvmField val partPaths: Array<String>,
    @JvmField val partMatrices: DoubleArray,
    @JvmField val settingKeys: Array<String>,
    @JvmField val settingValues: Array<String>,
    @JvmField val partSettingKeys: Array<Array<String>>,
    @JvmField val partSettingValues: Array<Array<String>>,
    /** The painted facets of its own mesh, whether it can be split, and its units. */
    @JvmField val painted: String,
    @JvmField val volumeSplittable: Boolean,
    @JvmField val volumeFromInches: Boolean,
    @JvmField val volumeFromMeters: Boolean,
    @JvmField val partPainted: Array<String>,
    @JvmField val partSplittable: BooleanArray,
    @JvmField val partFromInches: BooleanArray,
    @JvmField val partFromMeters: BooleanArray,
    /** Its height ranges: bottom and top of each, then their settings. */
    @JvmField val rangeHeights: DoubleArray,
    @JvmField val rangeSettingKeys: Array<Array<String>>,
    @JvmField val rangeSettingValues: Array<Array<String>>,
    /** ModelInstance::auto_drop and printable of every copy. */
    @JvmField val autoDrops: BooleanArray,
    @JvmField val printables: BooleanArray,
    /** ModelVolume::source.input_file of its own mesh and of every part. */
    @JvmField val volumeInputFile: String,
    @JvmField val partInputFiles: Array<String>,
    /** ModelObject::cut_id (CutId.values), and the cut info of its own mesh and of every part (CutInfo.values). */
    @JvmField val cutId: LongArray,
    @JvmField val volumeCutInfo: DoubleArray,
    @JvmField val partCutInfo: DoubleArray,
    /** The name of the file it came from, when the load read several; empty otherwise. */
    @JvmField val inputFile: String,
    /** ModelObject::layer_height_profile */
    @JvmField val layerHeightProfile: DoubleArray,
    /** The text or the SVG its own mesh and its parts were embossed from, and which of them (EmbossKind). */
    @JvmField val volumeEmboss: String,
    @JvmField val volumeEmbossKind: Long,
    @JvmField val partEmboss: Array<String>,
    @JvmField val partEmbossKinds: LongArray,
    /** ModelObject::brim_points: x, y, z and the radius of each. */
    @JvmField val brimPoints: DoubleArray,
    /** Every copy's place in the assembly view and offset to it, as in [NativePlate]. */
    @JvmField val assembleMatrices: DoubleArray,
    @JvmField val assembled: BooleanArray,
    @JvmField val offsetsToAssembly: DoubleArray,
    /** Where its own mesh and every part was in its file (VolumeOrigin.values). */
    @JvmField val volumeOrigin: DoubleArray,
    @JvmField val partOrigins: DoubleArray,
    /** The mesh stats of its own mesh and of every part (MeshErrors.values). */
    @JvmField val volumeMeshErrors: LongArray,
    @JvmField val partMeshErrors: LongArray,
    /** ModelObject::origin_translation: x, y and z. */
    @JvmField val originTranslation: DoubleArray,
)

/** Constructed by the native bridge; see SvgWarning in orca_engine_adapter.hpp. */
internal class NativeSvgWarning(
    @JvmField val text: NativeUiText,
    @JvmField val unsupported: Array<NativeUiText>,
)

/** Constructed by the native bridge; see SvgPreview in orca_engine_adapter.hpp. */
internal class NativeSvgPreview(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val svgPath: String,
    @JvmField val width: Int,
    @JvmField val height: Int,
    @JvmField val warnings: Array<NativeSvgWarning>,
    @JvmField val points: Long,
)

/** Constructed by the native bridge; see TextStyles in orca_engine_adapter.hpp. */
internal class NativeTextStyles(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val styles: Array<NativeTextStyle>,
    @JvmField val active: Long,
)

/** Constructed by the native bridge; see FontFace in orca_engine_adapter.hpp. */
internal class NativeFontFace(
    @JvmField val path: String,
    @JvmField val index: Int,
    @JvmField val family: String,
    @JvmField val subfamily: String,
    @JvmField val weight: Int,
    @JvmField val italic: Boolean,
    @JvmField val ascent: Int,
)

/** TextStyle of orca_engine_adapter.hpp; NaN stands for an unset value. */
internal class NativeTextStyle(
    @JvmField val name: String,
    @JvmField val fontPath: String,
    @JvmField val sizeInMm: Double,
    @JvmField val perGlyph: Boolean,
    @JvmField val horizontalAlign: Int,
    @JvmField val verticalAlign: Int,
    @JvmField val charGap: Double,
    @JvmField val lineGap: Double,
    @JvmField val boldness: Double,
    @JvmField val skew: Double,
    @JvmField val collectionNumber: Double,
    @JvmField val family: String,
    @JvmField val faceName: String,
    @JvmField val style: String,
    @JvmField val weight: String,
    @JvmField val depth: Double,
    @JvmField val useSurface: Boolean,
    @JvmField val angle: Double,
    @JvmField val distance: Double,
)

/** Constructed by the native bridge; see EmbossVolume in orca_engine_adapter.hpp. */
internal class NativeEmbossVolume(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val kind: Long,
    @JvmField val text: String,
    @JvmField val style: NativeTextStyle,
    @JvmField val svgName: String,
    @JvmField val svgReloadable: Boolean,
    @JvmField val width: Double,
    @JvmField val height: Double,
    @JvmField val type: Long,
    @JvmField val onlyPart: Boolean,
    @JvmField val scaleHeight: Double,
    @JvmField val scaleDepth: Double,
    /** EmbossShape::fix_3mf_tr, column-major; empty for none. */
    @JvmField val fix: DoubleArray,
    @JvmField val scaleWidth: Double,
)

/** Constructed by the native bridge; see LayerEditing in orca_engine_adapter.hpp. */
internal class NativeLayerEditing(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val profile: DoubleArray,
    @JvmField val layers: DoubleArray,
    @JvmField val objectMaxZ: Double,
    @JvmField val layerHeight: Double,
    @JvmField val minLayerHeight: Double,
    @JvmField val maxLayerHeight: Double,
    @JvmField val objectPrintZHeight: Double,
    @JvmField val fixed: Boolean,
)

/** Constructed by the native bridge; see MeasureFeature in orca_engine_adapter.hpp; [type] 0 is none. */
internal class NativeMeasureFeature(
    @JvmField val type: Int,
    @JvmField val pt1: DoubleArray,
    @JvmField val pt2: DoubleArray,
    /** Empty for none. */
    @JvmField val pt3: DoubleArray,
    @JvmField val value: Double,
    @JvmField val planeTriangles: FloatArray,
)

/** Constructed by the native bridge; see MeasureItem in orca_engine_adapter.hpp. */
internal class NativeMeasureItem(
    @JvmField val selected: Boolean,
    @JvmField val isCenter: Boolean,
    @JvmField val source: NativeMeasureFeature,
    @JvmField val feature: NativeMeasureFeature,
    @JvmField val objectIndex: Int,
    @JvmField val volumeIndex: Int,
)

/** Constructed by the native bridge; see MeasureState in orca_engine_adapter.hpp. */
internal class NativeMeasureState(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val hovered: NativeMeasureFeature,
    /** Empty for none. */
    @JvmField val hoveredPoint: DoubleArray,
    @JvmField val hoveredSphere: Int,
    @JvmField val first: NativeMeasureItem,
    @JvmField val second: NativeMeasureItem,
    /** The angle, its radius, 1 when coplanar, its centre and the two edges' ends; empty for none. */
    @JvmField val angle: DoubleArray,
    /** The distance and its ends; empty for none. */
    @JvmField val distanceInfinite: DoubleArray,
    @JvmField val distanceStrict: DoubleArray,
    /** Empty for none. */
    @JvmField val distanceXyz: DoubleArray,
    @JvmField val canSetXyzDistance: Boolean,
    @JvmField val canSetToParallel: Boolean,
    @JvmField val canSetToCenterCoincidence: Boolean,
    @JvmField val canSetFeature1ReverseRotation: Boolean,
    @JvmField val canSetFeature2ReverseRotation: Boolean,
    @JvmField val canAroundCenterOfFaces: Boolean,
    @JvmField val hasParallelDistance: Boolean,
    @JvmField val parallelDistance: Double,
    @JvmField val hitVolumes: Int,
    @JvmField val sameObject: Boolean,
    @JvmField val showResetFirstTip: Boolean,
    @JvmField val hoverOnly: Boolean,
    @JvmField val hoveredUnchanged: Boolean,
    @JvmField val wrongFeatureTip: Boolean,
)

/** Constructed by the native bridge; see BrimEars in orca_engine_adapter.hpp. */
internal class NativeBrimEars(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val detectionRadiusMax: Double,
    @JvmField val defaultHeadRadius: Double,
    @JvmField val painted: Boolean,
)

/** Constructed by the native bridge; see MeasureEdit in orca_engine_adapter.hpp. */
internal class NativeMeasureEdit(
    @JvmField val measure: NativeMeasureState,
    @JvmField val edit: NativeImportedModels,
    @JvmField val objectIndexes: IntArray,
)

/** Constructed by the native bridge; see ImportedModels in orca_engine_adapter.hpp. */
internal class NativeImportedModels(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val notices: Array<NativeSettingsDialog>,
    @JvmField val hasQuestion: Boolean,
    @JvmField val question: NativeSettingsDialog,
    @JvmField val objects: Array<NativeImportedObject>,
    @JvmField val appended: Boolean,
    /** The volume of the edited object the object list selects; -1 for none. */
    @JvmField val selectedVolume: Int,
    /** A 3MF file opened as a project, with its plates. */
    @JvmField val project: Boolean,
    @JvmField val plates: Array<NativeProjectPlate>,
    @JvmField val presetsChanged: Boolean,
    /** Where the load kept the project's information and auxiliary files; empty for none. */
    @JvmField val projectInfo: String,
    /** A calibration's load: what the plate's print is told; null for any other load. */
    @JvmField val calibration: NativeCalibration?,
    /** A calibration's load: the plates its objects stand on; 0 for any other load. */
    @JvmField val plateCount: Int,
    /** A STEP file waits for StepMeshDialog, which opens with these values. */
    @JvmField val stepMesh: Boolean,
    @JvmField val stepLinearDeflection: Double,
    @JvmField val stepAngleDeflection: Double,
    @JvmField val stepSplitCompound: Boolean,
    /** The STEP file that waits, by its place among the files of the load. */
    @JvmField val stepFile: Int,
    /** The files loaded as one object, which is to be split into objects that keep their places. */
    @JvmField val splitToObjects: Boolean,
    /** reload_volumes(): the files or names of the volumes the file had nothing for. */
    @JvmField val failed: Array<String>,
    /** A file with a texture or colours waits for TextureImportDialog, which opens on the question. */
    @JvmField val texture: Boolean,
    @JvmField val textureQuestion: NativeTextureImportQuestion,
    /** The file that waits, by its place among the files of the load. */
    @JvmField val textureFile: Int,
    /** The user cancelled the load in its progress dialog; nothing was added. */
    @JvmField val cancelled: Boolean,
    /** A calibration's load: the codes it puts on the current plate's layers, as a plate of them. */
    @JvmField val layerGcodes: NativeProjectPlate,
    /** The texture displacement bake: the mixes its colours print in that the plate has no slot for yet. */
    @JvmField val mixedFilaments: Array<NativeMixedFilament>,
)

/** Constructed by the native bridge; see TextureFilamentEntry in orca_engine_adapter.hpp. */
internal class NativeTextureFilament(
    /** TextureFilamentKind in orca_engine_adapter.hpp. */
    @JvmField val kind: Long,
    @JvmField val projectIndex: Int,
    @JvmField val color: String,
    @JvmField val name: String,
    @JvmField val type: String,
    @JvmField val presetName: String,
    @JvmField val mixedComponents: IntArray,
    @JvmField val mixedRatios: IntArray,
)

/** Constructed by the native bridge; see TextureImportQuestion in orca_engine_adapter.hpp. */
internal class NativeTextureImportQuestion(
    @JvmField val filaments: Array<NativeTextureFilament>,
    @JvmField val defaultPreset: String,
    @JvmField val originalMesh: String,
    @JvmField val originalColors: String,
    @JvmField val originalTexture: String,
)

/** Constructed by the native bridge; see TexturePainting in orca_engine_adapter.hpp. */
internal class NativeTexturePainting(
    @JvmField val ok: Boolean,
    @JvmField val repairRequired: Boolean,
    @JvmField val cancelled: Boolean,
    @JvmField val clusterColors: Array<String>,
    @JvmField val paintedMesh: String,
    @JvmField val paintedColors: String,
)

/**
 * Constructed by the native bridge and read by it; see TextureLayerSettings
 * in orca_engine_adapter.hpp. The tile method, projection and blend are
 * TextureTileMethod, TextureProjectionMethod and TextureBlendMode by their order.
 */
internal class NativeTextureLayerSettings(
    @JvmField val slot: Int,
    @JvmField val name: String,
    @JvmField val depth: Double,
    @JvmField val tileSize: Double,
    @JvmField val rotation: Double,
    @JvmField val midlevel: Double,
    @JvmField val smoothing: Double,
    @JvmField val edgeFade: Boolean,
    @JvmField val edgeFadeAmount: Double,
    @JvmField val invert: Boolean,
    @JvmField val tile: Boolean,
    @JvmField val tileMethod: Int,
    @JvmField val projection: Int,
    @JvmField val blend: Int,
    @JvmField val viewProjective: Boolean = false,
    @JvmField val color: Boolean = false,
    @JvmField val offsetU: Double = 0.0,
    @JvmField val offsetV: Double = 0.0,
)

/** Constructed by the native bridge and read by it; see TextureStackOptions in orca_engine_adapter.hpp. */
internal class NativeTextureStackOptions(
    @JvmField val displaceBorder: Boolean = true,
    @JvmField val smoothEnabled: Boolean = false,
    @JvmField val smoothStrength: Double = 0.3,
    @JvmField val smoothIterations: Int = 2,
    @JvmField val smoothSkipBorder: Boolean = true,
    @JvmField val pipelineV2: Boolean = true,
    @JvmField val panelMode: Int = 0,
    @JvmField val activeSlot: Int = 0,
    @JvmField val colorMix: Boolean = true,
    @JvmField val colorMixCount: Int = 8,
    @JvmField val colorDespeckle: Int = 2,
)

/**
 * Read by the native bridge; see TextureJob in orca_engine_adapter.hpp. [kind]
 * is TextureJobKind; [adjust] the five values of TextureImageAdjust; [layer]
 * the settings a bake's view shows a layer with, null for those kept.
 */
internal class NativeTextureJob(
    @JvmField val kind: Long = BAKE,
    @JvmField val remeshEdgeMm: Double = 0.0,
    @JvmField val remeshSharpDeg: Double = 0.0,
    @JvmField val subdivideCount: Int = 1,
    @JvmField val subdivTargetMm: Double = 0.0,
    @JvmField val subdivDetailMm: Double = 0.0,
    @JvmField val subdivMinEdgeMm: Double = 0.0,
    @JvmField val subdivBorderMm: Double = 0.0,
    @JvmField val subdivFeature: Boolean = false,
    @JvmField val subdivBudgetK: Int = 750,
    @JvmField val adjustSlot: Int = -1,
    @JvmField val adjust: DoubleArray = DoubleArray(0),
    @JvmField val subdivColorMm: Double = 0.0,
    @JvmField val layer: NativeTextureLayerSettings? = null,
    /** The stack's options and the quality a bake's view shows, null and false for those kept. */
    @JvmField val options: NativeTextureStackOptions? = null,
    @JvmField val hasQuality: Boolean = false,
    @JvmField val refineMm: Double = 0.0,
    @JvmField val budgetK: Int = -1,
    /** The layer a view or the UV editor shows; the UV editor's pane, its unwrap, a finger's ray and the seam path's start. */
    @JvmField val slot: Int = -1,
    @JvmField val uvPane: Boolean = false,
    @JvmField val uvGeneration: Long = 0L,
    @JvmField val uvRay: DoubleArray = DoubleArray(0),
    @JvmField val uvInstance: Int = 0,
    @JvmField val uvAnchor: Int = -1,
) {
    /** TextureJobKind in orca_engine_adapter.hpp. */
    companion object {
        const val BAKE = 0L
        const val REMESH = 1L
        const val SUBDIVIDE = 2L
        const val SUBDIVIDE_ADAPTIVE = 3L
        const val SMOOTH = 4L
        const val ADJUST_IMAGE = 5L
        const val FAST = 6L
        const val CHECKER = 7L
        const val DISTORTION = 8L
        const val UV_EDITOR = 9L
    }
}

/**
 * Constructed by the native bridge; see TextureLayerState in orca_engine_adapter.hpp.
 * The image is empty for none; the anchor is its plane point, u, v and normal, empty for none.
 */
internal class NativeTextureLayerState(
    @JvmField val settings: NativeTextureLayerSettings,
    @JvmField val image: String,
    @JvmField val painted: Boolean,
    @JvmField val hasColor: Boolean,
    @JvmField val anchor: DoubleArray,
    @JvmField val aspect: Double,
)

/** Constructed by the native bridge; see TextureDisplacementState in orca_engine_adapter.hpp. */
internal class NativeTextureDisplacementState(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val layers: Array<NativeTextureLayerState>,
    @JvmField val refineMm: Double,
    @JvmField val budgetK: Int,
    @JvmField val recommendedRefineMm: Double,
    @JvmField val recommendedBudgetK: Int,
    @JvmField val baseTriangles: Int,
    @JvmField val facets: String,
    @JvmField val partFacets: Array<String>,
    @JvmField val options: NativeTextureStackOptions,
    @JvmField val meanEdgeMm: Double,
    @JvmField val paintedAreaMm2: Double,
    @JvmField val hasModelUv: Boolean,
    @JvmField val notices: Array<NativeSettingsDialog>,
    @JvmField val colors: Boolean,
    @JvmField val printableColors: Int,
    @JvmField val colorFilaments: Int,
    @JvmField val maxMixes: Int,
    @JvmField val ownerVolume: Int,
    @JvmField val handleHalf: Double,
)

/**
 * Read by the native bridge; see TextureLayerEdit in orca_engine_adapter.hpp.
 * [kind] is TextureLayerEditKind; the settings are those of a set_settings edit.
 */
internal class NativeTextureLayerEdit(
    @JvmField val kind: Long,
    @JvmField val slot: Int = -1,
    @JvmField val otherSlot: Int = -1,
    @JvmField val texture: String = "",
    @JvmField val settings: NativeTextureLayerSettings? = null,
    @JvmField val refineMm: Double = 0.0,
    @JvmField val budgetK: Int = -1,
    @JvmField val options: NativeTextureStackOptions? = null,
    /** TextureViewProjection: the camera's matrices (column-major), its viewport and the frame's rectangle. */
    @JvmField val viewMatrix: DoubleArray = DoubleArray(0),
    @JvmField val projectionMatrix: DoubleArray = DoubleArray(0),
    @JvmField val viewport: DoubleArray = DoubleArray(0),
    @JvmField val frameRect: DoubleArray = DoubleArray(0),
    @JvmField val capture: Boolean = false,
    @JvmField val visibleOnly: Boolean = false,
    @JvmField val frame: Boolean = false,
    /** TextureImageAdjust: brightness, contrast, sharpness, blur, hue. */
    @JvmField val adjust: DoubleArray = DoubleArray(0),
    @JvmField val instance: Int = 0,
    /** TextureUvEdit: its command (TextureUvCommand), island, selection, gesture, vertices, value, ray and anchor. */
    @JvmField val uvCommand: Long = 0L,
    @JvmField val uvIsland: Int = -1,
    @JvmField val uvSelection: IntArray = IntArray(0),
    @JvmField val uvOffsetU: Double = 0.0,
    @JvmField val uvOffsetV: Double = 0.0,
    @JvmField val uvRotation: Double = 0.0,
    @JvmField val uvScale: Double = 1.0,
    @JvmField val uvVertices: IntArray = IntArray(0),
    @JvmField val uvVertexUvs: DoubleArray = DoubleArray(0),
    @JvmField val uvValue: Double = 0.0,
    @JvmField val uvRay: DoubleArray = DoubleArray(0),
    @JvmField val uvAnchor: Int = -1,
) {
    /** TextureLayerEditKind in orca_engine_adapter.hpp. */
    companion object {
        const val ADD = 0L
        const val REMOVE = 1L
        const val SWAP = 2L
        const val SET_TEXTURE = 3L
        const val SET_SETTINGS = 4L
        const val SET_QUALITY = 5L
        const val SET_OPTIONS = 6L
        const val SELECT_WHOLE_MODEL = 7L
        const val PROJECT_VIEW = 8L
        const val ADJUST_IMAGE = 9L
        const val MOVE = 10L
        const val UV = 11L
    }
}

/** Constructed by the native bridge; see TextureDisplacementPreview in orca_engine_adapter.hpp. */
internal class NativeTextureDisplacementPreview(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val cancelled: Boolean,
    @JvmField val meshes: Array<String>,
    @JvmField val volumes: IntArray,
    @JvmField val triangles: Int,
    @JvmField val image: String,
    /** group_preview_by_color(): the colour runs' mesh files, volumes and colours. */
    @JvmField val colorMeshes: Array<String>,
    @JvmField val colorVolumes: IntArray,
    @JvmField val colorValues: Array<String>,
)

/** Constructed by the native bridge; see TextureLibraryEntry in orca_engine_adapter.hpp. */
internal class NativeTextureLibraryEntry(
    @JvmField val name: String,
    @JvmField val path: String,
    @JvmField val user: Boolean,
)

/** Constructed by the native bridge: import_texture_to_library()'s entry, or its error when the entry has no path. */
internal class NativeTextureImport(
    @JvmField val entry: NativeTextureLibraryEntry,
    @JvmField val error: String,
)

/**
 * Constructed by the native bridge and read by it; see ProjectPlate in
 * orca_engine_adapter.hpp. The codes on the layers are parallel arrays, their
 * types by LayerGcodeType's order; the picture has no path when there is none.
 */
internal class NativeProjectPlate(
    @JvmField val name: String,
    @JvmField val locked: Boolean,
    @JvmField val settingKeys: Array<String>,
    @JvmField val settingValues: Array<String>,
    @JvmField val layerGcodeHeights: DoubleArray,
    @JvmField val layerGcodeTypes: LongArray,
    @JvmField val layerGcodeExtruders: IntArray,
    @JvmField val layerGcodeColors: Array<String>,
    @JvmField val layerGcodeExtras: Array<String>,
    @JvmField val thumbnailWidth: Int,
    @JvmField val thumbnailHeight: Int,
    @JvmField val thumbnailPath: String,
    /** The plate's other pictures, as large as its picture: without light, from the top, and its pick picture. */
    @JvmField val noLightThumbnailPath: String,
    @JvmField val topThumbnailPath: String,
    @JvmField val pickThumbnailPath: String,
    /** While the plate's slice result is valid: its slice info and its G-code; empty otherwise. */
    @JvmField val sliceInfoPath: String,
    @JvmField val gcodePath: String,
)

/** Constructed by the native bridge; see CalibrationPrinter in orca_engine_adapter.hpp. */
internal class NativeCalibrationPrinter(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val gcodeFlavor: String,
    @JvmField val junctionDeviation: Boolean,
    @JvmField val shaperTypes: Array<String>,
    @JvmField val beltPrinter: Boolean,
    @JvmField val beltTilted: Boolean,
    /** The belt provini towers' start and end temperatures, in pairs. */
    @JvmField val beltTempTowers: IntArray,
)

/** Constructed by the native bridge; see CutObject in orca_engine_adapter.hpp. */
internal class NativeCutObject(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val min: DoubleArray,
    @JvmField val max: DoubleArray,
)

/** Constructed by the native bridge; see CutPlane in orca_engine_adapter.hpp. */
internal class NativeCutPlane(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val min: DoubleArray,
    @JvmField val max: DoubleArray,
    @JvmField val validContour: Boolean,
    @JvmField val contour: String,
    @JvmField val section: String,
    @JvmField val invalidConnectors: IntArray,
    @JvmField val outsideCutContour: Int,
    @JvmField val outsideBoundingBox: Int,
    @JvmField val overlap: Boolean,
    @JvmField val connectorMeshes: Array<String>,
    @JvmField val groovePlane: String,
    @JvmField val validGroove: Boolean,
    @JvmField val previewMeshes: Array<String>,
    @JvmField val previewUpper: BooleanArray,
    @JvmField val previewModifiers: BooleanArray,
)

/** Constructed by the native bridge; see CutParts in orca_engine_adapter.hpp. */
internal class NativeCutParts(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val meshes: Array<String>,
    @JvmField val upper: BooleanArray,
    @JvmField val modifiers: BooleanArray,
)

/** Read and constructed by the native bridge; see CalibrationParams in orca_engine_adapter.hpp. */
internal class NativeCalibration(
    /** CalibrationMode's order. */
    @JvmField val mode: Long,
    @JvmField val extruderId: Int,
    @JvmField val start: Double,
    @JvmField val end: Double,
    @JvmField val step: Double,
    @JvmField val printNumbers: Boolean,
    @JvmField val freqStartX: Double,
    @JvmField val freqEndX: Double,
    @JvmField val freqStartY: Double,
    @JvmField val freqEndY: Double,
    @JvmField val testModel: Int,
    @JvmField val shaperType: String,
    @JvmField val accelerations: DoubleArray,
    @JvmField val speeds: DoubleArray,
    @JvmField val vfaLayerHeight: Double,
    @JvmField val nozzleBasedResize: Boolean,
)

/** SceneStatus in orca_engine_adapter.hpp. */
internal object NativeSceneStatus {
    const val SUCCESS = 0L
}

/** PresetGroup in orca_engine_adapter.hpp. */
internal object NativePresetGroup {
    const val USER = 0L
    const val BUNDLE = 1L
    const val PROJECT = 3L
    const val UNSUPPORTED = 4L
}

/** PresetChoice in orca_engine_adapter.hpp. */
internal object NativePresetChoice {
    const val PRINTER = 0L
    const val PRINTER_MODEL = 1L
    const val NOZZLE_DIAMETER = 2L
    const val FILAMENT = 3L
    const val PROCESS = 4L
    const val SLOT_FILAMENT = 5L
    const val EDIT_FILAMENT = 6L
    const val EXTRUDER_DIAMETERS = 7L
}

/** PresetChangeAction in orca_engine_adapter.hpp. */
internal object NativePresetChangeAction {
    const val ASK = 0L
    const val TRANSFER = 1L
    const val DISCARD = 2L
    const val CANCEL = 3L
}

/** Constructed by the native bridge; see GcodeLoad in orca_engine_adapter.hpp. */
internal class NativeGcodeLoad(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val valid: Boolean,
    @JvmField val layerCount: Long,
    @JvmField val estimatedPrintTimeSeconds: Long,
    @JvmField val filamentMicrometers: Long,
    @JvmField val totalCost: Double,
    /** The filaments the G-code prints with, from 1, with eight amounts each in [filamentAmounts], as NativeSliceResult's. */
    @JvmField val filaments: IntArray,
    @JvmField val filamentAmounts: DoubleArray,
    @JvmField val toolpathsWritten: Boolean,
    @JvmField val sliceInfoWritten: Boolean,
    @JvmField val printerSettings: String,
    @JvmField val printSettings: String,
    @JvmField val filamentSettings: Array<String>,
    @JvmField val bedTypeChanged: Boolean,
)

/** VolumeState in orca_engine_adapter.hpp. */
internal object NativeVolumeState {
    const val INSIDE = 0L
    const val PARTLY_OUTSIDE = 1L
}

internal object NativeBindings {
    init {
        System.loadLibrary("orcinus_engine")
    }

    external fun engineVersion(): String

    /** Returns null when the engine is ready, otherwise the reason it is not. */
    external fun initialize(dataDir: String, resourcesDir: String, temporaryDir: String): String?

    /** Slices the objects of the [plate]. */
    external fun slice(
        jobId: String,
        plate: NativePlate,
        plateSettingKeys: Array<String>,
        plateSettingValues: Array<String>,
        outputPath: String,
        /** Where the toolpaths for libvgcode go; null writes none. */
        toolpathsPath: String?,
        /** Where the wipe tower the slice builds goes for the 3D view; null writes none. */
        wipeTowerPath: String?,
        /** The thumbnails the app rendered: width and height of each, and its file. */
        thumbnailSizes: IntArray,
        thumbnailPaths: Array<String>,
        printerProfile: String,
        filamentProfile: String,
        /** Every filament of the plate, in the order the sidebar lists them. */
        filamentProfiles: Array<String>,
        processProfile: String,
        progressListener: NativeProgressListener,
        /** The codes on the layers: height, LayerGcodeType, filament, colour and G-code of each. */
        layerGcodeHeights: DoubleArray,
        layerGcodeTypes: LongArray,
        layerGcodeExtruders: IntArray,
        layerGcodeColors: Array<String>,
        layerGcodeExtras: Array<String>,
        /** The calibration the plate prints; null for none. */
        calibration: NativeCalibration?,
        /** The PA pattern the plate's handles print; null for none. */
        paPattern: NativeCalibration?,
        /** Where what the plate keeps of its slice for its 3MF files goes; null writes none. */
        sliceInfoPath: String?,
        /** What the G-code's name is made of (OutputNaming in orca_engine_adapter.hpp). */
        outputFilenameBase: String,
        outputPlateName: String,
        outputModelName: String,
    ): NativeSliceResult

    /**
     * load_gcode(): the G-code file processed with its moves on the plate at
     * [plateIndex] of [plateCount], its toolpaths written to [toolpathsPath]
     * and its slice info to [sliceInfoPath] (null writes none);
     * [applyBedType] makes its plate type the project's.
     */
    external fun loadGcode(
        gcodePath: String,
        toolpathsPath: String,
        sliceInfoPath: String?,
        plateIndex: Int,
        plateCount: Int,
        applyBedType: Boolean,
    ): NativeGcodeLoad

    /** prepare_calibration(): the calibration's model set up on the empty plate, and the presets changed. */
    external fun prepareCalibration(
        calibration: NativeCalibration,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** describe_calibration_printer(): what the dialogs of Input Shaping and Cornering read of the printer. */
    external fun describeCalibrationPrinter(
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
    ): NativeCalibrationPrinter

    /** prepare_flow_rate_calibration(): the flow ratio test set up on the empty plate, and the presets changed. */
    external fun prepareFlowRateCalibration(
        linear: Boolean,
        pass: Int,
        topSurfacePattern: String,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** The thumbnails the G-code of the printer holds: width and height of each. */
    external fun thumbnailSizes(
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
    ): NativeThumbnailSizes

    /** libslic3r's own messages in the language of the gettext catalogue [po]; empty for English. */
    external fun setTranslations(po: String)

    /** Plater::priv::update_background_process()'s validation of the current plate; see PlateValidation in orca_engine_adapter.hpp. */
    external fun validatePlate(
        plate: NativePlate,
        plateSettingKeys: Array<String>,
        plateSettingValues: Array<String>,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
    ): NativePlateValidation

    /**
     * collect_imex_warnings() of the plates at [plates] among the plates whose
     * settings follow one another ([plateSettingCounts] of each); see
     * imex_pre_slice_warnings in orca_engine_adapter.hpp.
     */
    external fun imexPreSliceWarnings(
        plate: NativePlate,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        plateSettingKeys: Array<String>,
        plateSettingValues: Array<String>,
        plateSettingCounts: IntArray,
        plates: IntArray,
    ): Array<Array<String>>

    /** GLVolumeCollection::get_selection_support_normal_z(): the canvas's overhang highlight; NaN without presets. */
    external fun overhangNormalZ(
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
    ): Double

    /** GLCanvas3D::CenterOfMass::model_markers() of every object; see describe_object_masses in orca_engine_adapter.hpp. */
    external fun describeObjectMasses(
        plate: NativePlate,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
    ): NativeObjectMasses

    /** The wipe tower of the plate, as the desktop canvas draws it. */
    external fun describeWipeTower(
        plate: NativePlate,
        plateSettingKeys: Array<String>,
        plateSettingValues: Array<String>,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
    ): NativeWipeTower

    /** ensure_belt_purge_tower(): the belt purge prisms kept in sync; see orca_engine_adapter.hpp. */
    external fun ensureBeltPurgeTower(
        plate: NativePlate,
        plateSettingKeys: Array<String>,
        plateSettingValues: Array<String>,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        signatures: LongArray,
        outputPrefix: String,
    ): NativeBeltPurgeTowers

    /** The project's flushing volumes after a change of the filaments; [change] is FlushVolumesChange. */
    external fun updateFlushVolumes(
        plate: NativePlate,
        plateSettingKeys: Array<String>,
        plateSettingValues: Array<String>,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        change: Long,
        index: Long,
    ): NativeFlushVolumes

    /** The flushing volumes of the plate (WipingDialog). */
    external fun describeFlushVolumes(
        plate: NativePlate,
        plateSettingKeys: Array<String>,
        plateSettingValues: Array<String>,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
    ): NativeFlushVolumes

    /** painted_colors(): the colours painted on the object, outside the painting tools. */
    external fun paintedColors(
        plateObject: NativePlate,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        meshPrefix: String,
    ): NativePainting

    /** renumber_painted_filaments(): the colours painted on the object once a filament left or the filaments became fewer. */
    external fun renumberPaintedFilaments(
        plateObject: NativePlate,
        filamentCount: Int,
        deletedFilament: Int,
        replaceFilament: Int,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativePainting

    /** shift_painted_filaments(): the colours painted from firstFilament on, one up after a physical filament went in before them. */
    external fun shiftPaintedFilaments(
        plateObject: NativePlate,
        firstFilament: Int,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativePainting

    /** GLGizmoPainterBase: opens the painting tool of a kind on an object or one of its parts. */
    external fun beginPainting(
        /** The object alone, as a plate of one. */
        plateObject: NativePlate,
        /** PaintKind's ordinal. */
        kind: Long,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        meshPrefix: String,
        /** PaintPlacement: the copy painted, the assembly view with its explosion ratio, and the texture layer painted. */
        instance: Int,
        assemblyView: Boolean,
        explosionRatio: Double,
        textureSlot: Int,
    ): NativePainting

    /** GLGizmoFuzzySkin's warning: fuzzy skin is disabled for the object, by its settings or the process preset. */
    external fun fuzzySkinDisabled(
        /** The object alone, as a plate of one. */
        plateObject: NativePlate,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
    ): Boolean

    /** assembly_section(): [plane] is the normal and the offset; the mesh written, empty for none. */
    external fun assemblySection(
        plate: NativePlate,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        plane: DoubleArray,
        explosionRatio: Double,
        meshPath: String,
    ): String

    /** One touch of the finger on the model being painted. */
    external fun paintStroke(
        origin: DoubleArray,
        direction: DoubleArray,
        path: DoubleArray,
        state: Int,
        radius: Double,
        tool: Long,
        angle: Double,
        overhangAngle: Double,
        starts: Boolean,
        cursorHeight: Double,
        clippingPlane: DoubleArray,
        sinkingLimit: Boolean,
        meshPrefix: String,
    ): NativePainting

    /** painting_section(): the mesh written, empty while the plane meets nothing. */
    external fun paintingSection(
        plateObject: NativePlate,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        placement: DoubleArray,
        plane: DoubleArray,
        meshPath: String,
    ): String

    /** section_view_cut(): [plane] is the normal and the offset; the mesh written, empty for none. */
    external fun sectionViewCut(
        plate: NativePlate,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        plane: DoubleArray,
        meshPath: String,
    ): String

    /** The painting tool's own Undo and Redo of a stroke. */
    external fun undoPainting(meshPrefix: String): NativePainting

    external fun redoPainting(meshPrefix: String): NativePainting

    /** "Erase all" of the painting tool. */
    external fun clearPainting(meshPrefix: String): NativePainting

    /** remap_painting(): [remap] gives each filament, 0-based, the one it becomes. */
    external fun remapPainting(remap: IntArray, meshPrefix: String): NativePainting

    /** The gap fill tool with its gap area; a negative area leaves it. */
    external fun setGapFill(gapArea: Double, meshPrefix: String): NativePainting

    /** "Perform" of the gap fill. */
    external fun fillGaps(meshPrefix: String): NativePainting

    external fun endPainting(): NativePainting

    external fun cancel(jobId: String): Boolean

    external fun describePlate(
        printerProfile: String,
        filamentProfile: String,
        /** Every filament of the plate, in the order the sidebar lists them. */
        filamentProfiles: Array<String>,
        processProfile: String,
        outputDirectory: String,
    ): NativePlateDescription

    /** An empty [modelPath] inspects the built-in 20 mm calibration cube, placed beside the objects of [plate]. */
    external fun inspectModel(
        modelPath: String,
        printerProfile: String,
        filamentProfile: String,
        /** Every filament of the plate, in the order the sidebar lists them. */
        filamentProfiles: Array<String>,
        processProfile: String,
        meshPath: String,
        plate: NativePlate,
    ): NativeModelInspection

    /**
     * import_models(): the objects of the model files [sourcePaths], placed
     * beside the objects of [plate], with their meshes written into files
     * named after [outputPrefix]; [answerIds] and [answers] answer the
     * questions it asked.
     */
    external fun importModel(
        sourcePaths: Array<String>,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        plate: NativePlate,
        outputPrefix: String,
        answerIds: Array<String>,
        answers: BooleanArray,
        /** ModelLoad in orca_engine_adapter.hpp, and whether ProjectDropDialog chose it. */
        load: Long,
        chosen: Boolean,
        /** StepMeshChoice in orca_engine_adapter.hpp, for every file. */
        stepChosen: BooleanArray,
        stepLinear: DoubleArray,
        stepAngle: DoubleArray,
        stepSplit: BooleanArray,
        /** Plater::add_file() of several model files: asks whether they make one object. */
        askMulti: Boolean,
        /** TextureImportChoice in orca_engine_adapter.hpp, for every file: its TextureImportAnswer and filaments. */
        textureAnswers: LongArray,
        textureFilaments: Array<IntArray>,
        progressListener: NativeLoadProgressListener,
    ): NativeImportedModels

    /**
     * save_project(): the objects of [plate] and the [plates] written to
     * [path] as a project; answers the status and the message.
     */
    external fun saveProject(
        path: String,
        plate: NativePlate,
        plates: Array<NativeProjectPlate>,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        projectInfo: String,
        /** PartPlateList::get_curr_plate_index() */
        currentPlate: Int,
        /** SlicedPlates in orca_engine_adapter.hpp. */
        sliced: Long,
    ): Array<String>

    /**
     * export_object_mesh(): the object at [objectIndex] of [plate] written to
     * [path] in [format] (MeshFormat in orca_engine_adapter.hpp); answers the
     * status, the message and the warning.
     */
    external fun exportObjectMesh(
        plate: NativePlate,
        objectIndex: Int,
        format: Long,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        path: String,
    ): Array<String>

    /**
     * export_meshes(): the copies, by object and copy index, or every object
     * for none, into [path]; answers the status, the message and the warning,
     * then the name and the path of every file written with [multi].
     */
    external fun exportMeshes(
        plate: NativePlate,
        objects: IntArray,
        instances: IntArray,
        multi: Boolean,
        format: Long,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        path: String,
    ): Array<String>

    /**
     * paste_model_settings(): the settings of an item once [clipboardKeys] are
     * pasted into them; answers the status, the message, then every key with
     * its value.
     */
    external fun pasteModelSettings(
        clipboardKeys: Array<String>,
        clipboardValues: Array<String>,
        targetKeys: Array<String>,
        targetValues: Array<String>,
        part: Boolean,
        objectKeys: Array<String>,
        objectValues: Array<String>,
    ): Array<String>

    /**
     * default_layer_config(): the settings a new height range of the object
     * with [objectKeys] starts with; answers the status, the message, then
     * every key with its value.
     */
    external fun defaultLayerConfig(objectKeys: Array<String>, objectValues: Array<String>): Array<String>

    /**
     * simplify_volume(): answers the status, the message, the triangles of the
     * decimated mesh and those of the volume.
     */
    external fun simplifyVolume(
        plate: NativePlate,
        objectIndex: Int,
        volume: Int,
        useCount: Boolean,
        wantedCount: Int,
        decimateRatio: Float,
        maxError: Float,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        path: String,
    ): Array<String>

    /** set_volume_type(): the volume at [volume] takes the type [type] (VolumeType in orca_engine_adapter.hpp). */
    external fun setVolumeType(
        plate: NativePlate,
        objectIndex: Int,
        volume: Int,
        type: Long,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** apply_simplify(): the volume takes its decimated mesh. */
    external fun applySimplify(
        plate: NativePlate,
        objectIndex: Int,
        volume: Int,
        useCount: Boolean,
        wantedCount: Int,
        decimateRatio: Float,
        maxError: Float,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** replace_volume(): the volume at [volume] of the object at [objectIndex] takes the mesh of [sourcePath]. */
    external fun replaceVolume(
        plate: NativePlate,
        objectIndex: Int,
        volume: Int,
        sourcePath: String,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
        stepChosen: Boolean,
        stepLinear: Double,
        stepAngle: Double,
        stepSplit: Boolean,
    ): NativeImportedModels

    /** place_volume(): [manipulation] is Manipulation in orca_engine_adapter.hpp. */
    external fun placeVolume(
        plate: NativePlate,
        objectIndex: Int,
        volume: Int,
        matrix: DoubleArray,
        manipulation: Long,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
        inAssembly: Boolean,
    ): NativeImportedModels

    /** mesh_boolean(): [operation] is MeshBooleanOperation's ordinal. */
    external fun meshBoolean(
        plate: NativePlate,
        objectIndex: Int,
        source: Int,
        tool: Int,
        operation: Long,
        deleteInput: Boolean,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** move_volume(): [from] and [to] index the object's volumes (ModelObject::volumes). */
    external fun moveVolume(
        plate: NativePlate,
        objectIndex: Int,
        from: Int,
        to: Int,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** reload_volumes(): [volumes] index the object's volumes (ModelObject::volumes). */
    external fun reloadVolumes(
        plate: NativePlate,
        objectIndex: Int,
        volumes: IntArray,
        sourcePath: String,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** load_volume(): [type] is VolumeType, the step values a StepMeshChoice. */
    external fun loadVolume(
        plate: NativePlate,
        objectIndex: Int,
        sourcePath: String,
        name: String,
        type: Long,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
        stepChosen: Boolean,
        stepLinear: Double,
        stepAngle: Double,
        stepSplit: Boolean,
    ): NativeImportedModels

    /** step_triangle_count(): the triangles of the STEP file StepMeshDialog asks about. */
    external fun stepTriangleCount(path: String, linear: Double, angle: Double): Long

    external fun stopStepTriangleCount()

    external fun releaseStepFile()

    /**
     * texture_painting(): TextureImportDialog's computation for the file at
     * [path]; [repair] is TextureMeshRepair in orca_engine_adapter.hpp. The
     * listener is told the percentage done and its false cancels it.
     */
    external fun texturePainting(
        path: String,
        colorCount: Int,
        smooth: Int,
        repair: Long,
        outputPrefix: String,
        progressListener: NativeLoadProgressListener,
    ): NativeTexturePainting

    external fun cancelTexturePainting()

    external fun releaseTextures()

    /** texture_displacement_state(): the layer stack of the object, a plate of one. */
    external fun textureDisplacement(
        plateObject: NativePlate,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeTextureDisplacementState

    /** edit_texture_displacement(): the edit applied to the stack of the object, a plate of one. */
    external fun editTextureDisplacement(
        plateObject: NativePlate,
        edit: NativeTextureLayerEdit,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeTextureDisplacementState

    /**
     * preview_texture_displacement() of the object, a plate of one. The
     * listener is told the percentage done and its false cancels it.
     */
    external fun previewTextureDisplacement(
        plateObject: NativePlate,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
        progressListener: NativeLoadProgressListener,
        job: NativeTextureJob,
    ): NativeTextureDisplacementPreview

    /**
     * bake_texture_displacement() of the object at [objectIndex] of [plate]. The
     * listener is told the percentage done and its false cancels it.
     */
    external fun bakeTextureDisplacement(
        plate: NativePlate,
        objectIndex: Int,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
        progressListener: NativeLoadProgressListener,
        job: NativeTextureJob,
    ): NativeImportedModels

    external fun cancelTextureDisplacement()

    external fun textureLibrary(): Array<NativeTextureLibraryEntry>

    external fun importTextureToLibrary(source: String, name: String): NativeTextureImport

    /** remove_user_texture(): null once removed, else why not. */
    external fun removeUserTexture(path: String): String?

    /**
     * add_primitive(): a shape of create_mesh() of [size] (primitive_size_fields()
     * order; empty for the default size) joins [plate] as an object named [name].
     */
    external fun addPrimitive(
        plate: NativePlate,
        shape: String,
        size: DoubleArray,
        name: String,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /**
     * paste_volumes(): the [volumes] of [source], a plate of the one object the
     * clipboard copied them from, join the object at [objectIndex] of [plate]
     * over its copy [instance].
     */
    external fun pasteVolumes(
        plate: NativePlate,
        objectIndex: Int,
        instance: Int,
        source: NativePlate,
        volumes: IntArray,
        sameInputFile: Boolean,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /**
     * copy_objects(): new objects copied from [sources] onto [plate], [count]
     * rounds of them, placed as [placement] (CopyPlacement in orca_engine_adapter.hpp) says.
     */
    external fun copyObjects(
        plate: NativePlate,
        sources: NativePlate,
        count: Int,
        placement: Long,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /**
     * edit_objects(): [edit] (ObjectEdit in orca_engine_adapter.hpp) of the
     * objects at [objects] of [plate], or of the [volumes] of the one object.
     */
    external fun editObjects(
        plate: NativePlate,
        objects: IntArray,
        edit: Long,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
        answerIds: Array<String>,
        answers: BooleanArray,
        volumes: IntArray,
    ): NativeImportedModels

    /**
     * edit_object(): [edit] (ObjectEdit in orca_engine_adapter.hpp) of the
     * object at [objectIndex] of [plate], or of its volume at [volume] (-1 for
     * the whole object).
     */
    external fun editObject(
        plate: NativePlate,
        objectIndex: Int,
        edit: Long,
        volume: Int,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
        answerIds: Array<String>,
        answers: BooleanArray,
        /** ObjectCut of ObjectEdit::cut: the copy, the plane column by column, and its seven flags in order. */
        cutInstance: Int,
        cutPlane: DoubleArray,
        cutFlags: BooleanArray,
        /** ObjectCut::connectors flattened (connectorValues and connectorKinds of :core:model). */
        connectorValues: DoubleArray,
        connectorKinds: IntArray,
        snapSpace: Double,
        snapBulge: Double,
        connectorName: String,
        /** The dovetail cut: its grooves flattened (CutGroove.values) and m_radius. */
        dovetail: Boolean,
        groove: DoubleArray,
        radius: Double,
        /** The pieces of a right click: the plane they were split at, empty for none, and where each goes. */
        partsPlane: DoubleArray,
        parts: BooleanArray,
    ): NativeImportedModels

    /** begin_cut(): the cut gizmo opened on the copy at [instance] of the object, a plate of one. */
    external fun beginCut(
        plateObject: NativePlate,
        instance: Int,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
    ): NativeCutObject

    /** describe_cut_plane() of the plane, column-major 4 x 4. */
    external fun describeCutPlane(
        plane: DoubleArray,
        connectorValues: DoubleArray,
        connectorKinds: IntArray,
        snapSpace: Double,
        snapBulge: Double,
        dovetail: Boolean,
        groove: DoubleArray,
        preview: Boolean,
        meshPrefix: String,
        partsPlane: DoubleArray,
        parts: BooleanArray,
    ): NativeCutPlane

    /** select_cut_part(): the ray from [origin] along [direction] turns a piece over. */
    external fun selectCutPart(
        partsPlane: DoubleArray,
        selected: BooleanArray,
        origin: DoubleArray,
        direction: DoubleArray,
        meshPrefix: String,
    ): NativeCutParts

    /** end_cut() */
    external fun endCut()

    /** describe_fonts() */
    external fun describeFonts(paths: Array<String>): Array<NativeFontFace>

    /** create_text(): [position], [normal] and [bedPoint] are empty for none (EmbossPlacement). */
    external fun createText(
        plate: NativePlate,
        objectIndex: Int,
        instanceIndex: Int,
        position: DoubleArray,
        normal: DoubleArray,
        bedPoint: DoubleArray,
        type: Long,
        text: String,
        style: NativeTextStyle,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** update_text(): [matrix] is empty to keep the volume where it stands. */
    external fun updateText(
        plate: NativePlate,
        objectIndex: Int,
        volumeIndex: Int,
        text: String,
        style: NativeTextStyle,
        matrix: DoubleArray,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** create_svg() */
    external fun createSvg(
        plate: NativePlate,
        objectIndex: Int,
        instanceIndex: Int,
        position: DoubleArray,
        normal: DoubleArray,
        bedPoint: DoubleArray,
        type: Long,
        svgPath: String,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** update_svg(): an empty [svgPath] keeps the volume's file. */
    external fun updateSvg(
        plate: NativePlate,
        objectIndex: Int,
        volumeIndex: Int,
        depth: Double,
        useSurface: Boolean,
        svgPath: String,
        matrix: DoubleArray,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** describe_emboss() */
    external fun describeEmboss(
        plate: NativePlate,
        objectIndex: Int,
        volumeIndex: Int,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
    ): NativeEmbossVolume

    /** load_text_styles() */
    external fun textStyles(): NativeTextStyles

    /** transform_emboss(); [cameraPosition] and [cameraForward] are empty for none (EmbossTransform). */
    external fun transformEmboss(
        plate: NativePlate,
        objectIndex: Int,
        instanceIndex: Int,
        volumeIndex: Int,
        rotate: Double,
        move: Double,
        cameraPosition: DoubleArray,
        cameraForward: DoubleArray,
        perspective: Boolean,
        keepUp: Boolean,
        scale: DoubleArray,
        mirror: Int,
        text: String,
        style: NativeTextStyle,
        reEmboss: Boolean,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** preview_svg() */
    external fun previewSvg(
        plate: NativePlate,
        objectIndex: Int,
        volumeIndex: Int,
        pngPath: String,
        maxSize: Int,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
    ): NativeSvgPreview

    /** edit_svg_file(); [edit] is SvgFileEdit's value. */
    external fun editSvgFile(
        plate: NativePlate,
        objectIndex: Int,
        volumeIndex: Int,
        edit: Long,
        path: String,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** rename_text_style() */
    external fun renameTextStyle(
        plate: NativePlate,
        objectIndex: Int,
        oldName: String,
        newName: String,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeImportedModels

    /** store_text_styles(); [active] is -1 for none. */
    external fun storeTextStyles(styles: Array<NativeTextStyle>, active: Long): NativeTextStyles

    /** begin_layer_editing() */
    external fun beginLayerEditing(
        plate: NativePlate,
        objectIndex: Int,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        plateSettingKeys: Array<String>,
        plateSettingValues: Array<String>,
    ): NativeLayerEditing

    /** edit_layer_heights(): [action] is the LayerHeightEdit in orca_engine_adapter.hpp. */
    external fun editLayerHeights(action: Long, z: Double, strength: Double, bandWidth: Double): NativeLayerEditing

    external fun adaptiveLayerHeights(quality: Double): NativeLayerEditing

    external fun smoothLayerHeights(radius: Int, keepMin: Boolean): NativeLayerEditing

    external fun resetLayerHeights(): NativeLayerEditing

    external fun acceptLayerHeights(): NativeLayerEditing

    external fun endLayerEditing()

    /** begin_measure(): [selection] holds triples of an object's, a copy's and a volume's index, the volume -1 for all. */
    external fun beginMeasure(
        plate: NativePlate,
        selection: IntArray,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        assemblyView: Boolean,
    ): NativeMeasureState

    /** hover_measure(): [assemblyMode] 0 for the measuring tool, 1 face to face, 2 point to point. */
    external fun hoverMeasure(
        origin: DoubleArray,
        direction: DoubleArray,
        pointSelection: Boolean,
        onlySelectPlane: Boolean,
        sphereRadius: Double,
        assemblyMode: Int,
    ): NativeMeasureState

    external fun selectMeasure(
        origin: DoubleArray,
        direction: DoubleArray,
        pointSelection: Boolean,
        onlySelectPlane: Boolean,
        sphereRadius: Double,
        assemblyMode: Int,
    ): NativeMeasureState

    /** reset_measure(): 1 the first selection, 2 the second, 0 both. */
    external fun resetMeasure(selection: Int): NativeMeasureState

    /** scale_measure() */
    external fun scaleMeasure(
        plate: NativePlate,
        ratio: Double,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeMeasureEdit

    /** assemble_measure(): [action] is the AssemblyAction in orca_engine_adapter.hpp. */
    external fun assembleMeasure(
        plate: NativePlate,
        action: Long,
        values: DoubleArray,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        outputPrefix: String,
    ): NativeMeasureEdit

    external fun endMeasure()

    /** begin_brim_ears() */
    external fun beginBrimEars(
        plate: NativePlate,
        objectIndex: Int,
        instanceIndex: Int,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
    ): NativeBrimEars

    /**
     * hit_brim_ears(): the hit's position and the ear's, one after the other;
     * empty without a hit. The ray passes by what the section's plane (normal and
     * offset) clips.
     */
    external fun hitBrimEars(origin: DoubleArray, direction: DoubleArray, clippingPlane: DoubleArray): DoubleArray

    /** generate_brim_ears(): x, y, z and the radius of every ear. */
    external fun generateBrimEars(points: DoubleArray, maxAngle: Double, detectionRadius: Double, headRadius: Double): DoubleArray

    external fun checkBrimEars(points: DoubleArray): IntArray

    external fun endBrimEars()

    /**
     * Commits [manipulation] (Manipulation in orca_engine_adapter.hpp) of the
     * copy [instance] of the object, a plate of one, from [previousPlacement]
     * to [placement], column-major 4 x 4 (place_instance()).
     */
    external fun placeInstance(
        plateObject: NativePlate,
        instance: Int,
        printerProfile: String,
        filamentProfile: String,
        /** Every filament of the plate, in the order the sidebar lists them. */
        filamentProfiles: Array<String>,
        processProfile: String,
        previousPlacement: DoubleArray,
        placement: DoubleArray,
        autoDrop: Boolean,
        manipulation: Long,
        /** For lay_on_face: x, y, z in object coordinates. */
        faceNormal: DoubleArray?,
    ): NativeInstancePlacement

    /**
     * Commits [manipulation] (PlateManipulation in orca_engine_adapter.hpp) of
     * the objects of the plate, given as for [slice], with a [selected] flag per
     * object for auto orient and fill bed, and the object's [selectedInstance]
     * for fill bed (-1 for the whole object).
     */
    external fun placeObjects(
        plate: NativePlate,
        selected: BooleanArray,
        printerProfile: String,
        filamentProfile: String,
        filamentProfiles: Array<String>,
        processProfile: String,
        manipulation: Long,
        /** ArrangeSettings for arrange. */
        arrangeDistance: Double,
        arrangeEnableRotation: Boolean,
        arrangeAllowMultiMaterials: Boolean,
        arrangeAlignToYAxis: Boolean,
        arrangeAvoidExtrusionCaliRegion: Boolean,
        selectedInstance: Int,
        /** One flag per plate, set for a locked one. */
        lockedPlates: BooleanArray,
        /** Every plate's settings, one after another: [plateSettingCounts] entries each. */
        plateSettingKeys: Array<String>,
        plateSettingValues: Array<String>,
        plateSettingCounts: IntArray,
        /** Told of the job's progress; null for none. */
        progressListener: NativePlacementProgressListener?,
        /** The job's number for [cancelPlacement], 0 for one that cannot be cancelled. */
        job: Long,
    ): NativePlateInspection

    /** Worker::cancel() of the placing job numbered [job], which may not have started yet; returns at once. */
    external fun cancelPlacement(job: Long)

    /**
     * ObjectList::load_generic_subobject(): a shape of [size] (primitive_size_fields()
     * order; empty for the default size) added to the object as a part.
     */
    external fun addObjectPart(
        plateObject: NativePlate,
        shape: String,
        size: DoubleArray,
        type: Long,
        printerProfile: String,
        filamentProfile: String,
        /** Every filament of the plate, in the order the sidebar lists them. */
        filamentProfiles: Array<String>,
        processProfile: String,
        meshPath: String,
    ): NativeModelInspection

    external fun describeFlatteningPlanes(
        plateObject: NativePlate,
        printerProfile: String,
        filamentProfile: String,
        /** Every filament of the plate, in the order the sidebar lists them. */
        filamentProfiles: Array<String>,
        processProfile: String,
        placement: DoubleArray,
    ): NativeFlatteningPlanes

    external fun describeVolume(
        plateObject: NativePlate,
        printerProfile: String,
        filamentProfile: String,
        /** Every filament of the plate, in the order the sidebar lists them. */
        filamentProfiles: Array<String>,
        processProfile: String,
        placement: DoubleArray,
        volume: Int,
    ): NativeVolumeDescription

    /** select_plate(): the plate the next requests are for, among [count] plates. */
    external fun selectPlate(index: Int, count: Int)

    external fun describePresets(): NativePresetState

    /**
     * [choice]: NativePresetChoice; [answers]: NativePresetChangeAction of every question answered so far.
     * The changes left unticked in the dialog: [unselectedIds], each of the answer [unselectedAnswers] holds for it.
     */
    external fun selectPreset(
        choice: Long,
        value: String,
        answers: LongArray,
        unselectedAnswers: LongArray,
        unselectedIds: Array<String>,
    ): NativePresetState

    /** dirty_presets(), discard_preset_changes() and reset_project_presets(). */
    external fun dirtyPresets(): NativeDirtyPresets

    external fun discardPresetChanges(): NativePresetState

    /** filament_color_codes() of the filament at [index]. */
    external fun filamentColorCodes(index: Long): NativeFilamentColorCodes

    /** profile_update_request(): enabled ("1" or empty), the vendor and the address its check asks. */
    external fun profileUpdateRequest(startup: Boolean): Array<String>

    /** profile_update_answer(): the newer bundle's address and the file it goes into, both empty for none. */
    external fun profileUpdateAnswer(vendor: String, status: Int, body: String, error: String): Array<String>

    external fun cacheProfileUpdate(vendor: String): Boolean

    /** profile_updates(): the vendor, version, changelog and forced ("1" or empty) of each update, one after another. */
    external fun profileUpdates(): Array<String>

    external fun performProfileUpdates(): Boolean

    external fun reloadSystemPresets(): NativePresetState

    /** select_bed_type(): the project's plate type, one of curr_bed_type's values. */
    external fun selectBedType(value: String): NativePresetState

    /** select_nozzle_volume_type(): the extruder, -1 for a single one, takes the NozzleVolumeType. */
    external fun selectNozzleVolumeType(extruder: Int, volumeType: Int): NativePresetState

    /** set_extruder_ams_count(): the AMS of four slots and of one slot on the extruder. */
    external fun setExtruderAmsCount(extruder: Int, ams4: Int, ams1: Int): NativePresetState

    /** reset_project_presets(): with [keep], the changes [unselectedIds] each of the PresetKind [unselectedKinds] holds for it stay behind. */
    external fun resetProjectPresets(keep: Boolean, unselectedKinds: LongArray, unselectedIds: Array<String>): NativePresetState

    /** update_saved_presets() */
    external fun updateSavedPresets()

    /** Sidebar::add_custom_filament() with the colour ("#RRGGBB", or empty for the palette's), delete_filament() and the combo box of a slot. */
    external fun addFilament(color: String, preset: String): NativePresetState

    external fun removeFilament(index: Long): NativePresetState

    external fun selectFilament(index: Long, name: String, action: Long): NativePresetState

    external fun setFilamentColor(index: Long, colors: Array<String>, gradient: Boolean): NativePresetState

    /** add_mixed_filament() */
    external fun addMixedFilament(mix: NativeMixedFilament): NativePresetState

    /** edit_mixed_filament() */
    external fun editMixedFilament(slot: Int, mix: NativeMixedFilament): NativePresetState

    /** preview_mixed_filament() */
    external fun previewMixedFilament(mix: NativeMixedFilament): NativeMixedFilamentPreview

    /** decompose_color(): ColorDecomposeDialog of the filament at slot, or of target with slot -1. */
    external fun decomposeColor(slot: Long, target: String, preferredType: String): NativeColorDecomposition

    /** standard_recipes(): lookup_standard_recipe() of each colour for PLA Basic. */
    external fun standardRecipes(colors: Array<String>, mode: Long): Array<NativeStandardRecipe>

    /** finish_filament_edit(): ParamsDialog closing, Sidebar::finish_param_edit(). */
    external fun finishFilamentEdit()

    /** take_config_corrupted(): OrcaSlicer.conf was made anew at start-up; true once. */
    external fun takeConfigCorrupted(): Boolean

    /**
     * profiles_overview(): the JSON, whether the system profiles were cleaned
     * ("1" or empty), then Active, System and User of the printers, filaments
     * and processes; empty while the engine is not ready.
     */
    external fun profilesOverview(): Array<String>

    /** clean_system_profiles() */
    external fun cleanSystemProfiles(): Boolean

    external fun describeSetupPrinters(): NativeSetupPrinters

    /** For the printer model ids [models]. */
    external fun describeSetupFilaments(models: Array<String>): NativeSetupFilaments

    external fun applySetup(
        models: Array<String>,
        filaments: Array<String>,
        keepChanges: Boolean,
        unselectedKinds: LongArray,
        unselectedIds: Array<String>,
    ): NativePresetState

    external fun setupChangesInstallation(models: Array<String>, filaments: Array<String>): Boolean

    external fun applyDefaultSetup(): NativePresetState

    /** [kind]: PresetKind in orca_engine_adapter.hpp. */
    external fun describeSettingDefinitions(kind: Long): NativeSettingDefinitions

    /**
     * The tab with [page] shown; the page it shows already when [page] is
     * empty. The answers to a change's questions come as parallel arrays of
     * dialog ids and Yes flags.
     */
    /**
     * The settings tab of [kind]. For the settings of an object or of the plate
     * the request carries their overrides, since the engine holds no plate:
     * [modelKeys] and [modelValues] are the ones the tab edits, [plateKeys] and
     * [plateValues] the ones of the plate, and [parentKeys] and [parentValues] the
     * ones of the object a part belongs to. A preset tab passes empty arrays.
     */
    external fun describeSettings(
        kind: Long,
        page: String,
        answerIds: Array<String>,
        answers: BooleanArray,
        modelKeys: Array<Array<String>>,
        modelValues: Array<Array<String>>,
        plateKeys: Array<String>,
        plateValues: Array<String>,
        parentKeys: Array<String>,
        parentValues: Array<String>,
    ): NativePresetSettings

    external fun changeSetting(
        kind: Long,
        page: String,
        id: String,
        text: String,
        answerIds: Array<String>,
        answers: BooleanArray,
        modelKeys: Array<Array<String>>,
        modelValues: Array<Array<String>>,
        plateKeys: Array<String>,
        plateValues: Array<String>,
        parentKeys: Array<String>,
        parentValues: Array<String>,
    ): NativePresetSettings

    /** Every modified setting when [ids] is empty. */
    external fun resetSettings(
        kind: Long,
        page: String,
        ids: Array<String>,
        answerIds: Array<String>,
        answers: BooleanArray,
        modelKeys: Array<Array<String>>,
        modelValues: Array<Array<String>>,
        plateKeys: Array<String>,
        plateValues: Array<String>,
        parentKeys: Array<String>,
        parentValues: Array<String>,
    ): NativePresetSettings

    /** The check box of a filament override. */
    external fun setSettingOverride(
        kind: Long,
        page: String,
        id: String,
        enabled: Boolean,
        answerIds: Array<String>,
        answers: BooleanArray,
    ): NativePresetSettings

    /** The presets a preset is compatible with; none for every preset. */
    external fun setCompatiblePresets(
        kind: Long,
        page: String,
        key: String,
        presets: Array<String>,
        answerIds: Array<String>,
        answers: BooleanArray,
    ): NativePresetSettings

    /** printer_connection() */
    external fun printerConnection(): NativePrinterConnection

    /** save_printer_connection() */
    external fun savePrinterConnection(keys: Array<String>, values: Array<String>, name: String): NativePresetSettings

    /**
     * PresetBundle::import_presets(): the user presets the files hold, with
     * what the user answered about every preset it would replace.
     */
    external fun importPresets(paths: Array<String>, answerPresets: Array<String>, answers: LongArray): NativeConfigTransfer

    /** CreateFilamentPresetDialog: the vendors, types and presets it offers. */
    external fun createFilamentOptions(type: String, baseFilament: String): NativeCreateFilamentOptions

    /** Its Create button: a filament of the user's own for every chosen preset. */
    external fun createFilament(
        vendor: String,
        customVendor: Boolean,
        type: String,
        serial: String,
        printers: Array<String>,
        presets: Array<String>,
        answerIds: Array<String>,
        answers: BooleanArray,
    ): NativePresetCreation

    /** CreatePrinterPresetDialog: what its two pages offer for what they are filled in with. */
    external fun createPrinterOptions(request: NativeCreatePrinterRequest): NativeCreatePrinterOptions

    /** Its first page's OK. */
    external fun checkPrinterPage(request: NativeCreatePrinterRequest, answerIds: Array<String>, answers: BooleanArray): NativePresetCreation

    /** Its Create button: a printer of the user's own with the presets it prints with. */
    external fun createPrinter(request: NativeCreatePrinterRequest, answerIds: Array<String>, answers: BooleanArray): NativePresetCreation

    /** The filaments of the user's own, which the app lists to edit. */
    external fun customFilaments(): NativeCustomFilaments

    /** EditFilamentPresetDialog: what it shows for one of them. */
    external fun filamentPresets(filamentId: String): NativeFilamentPresets

    /** Its Delete button. */
    external fun deleteFilamentPreset(preset: String, answerIds: Array<String>, answers: BooleanArray): NativePresetCreation

    /** Its "Delete" button: every preset of the filament. */
    external fun deleteFilament(filamentId: String, answerIds: Array<String>, answers: BooleanArray): NativePresetCreation

    /** CreatePresetForPrinterDialog: the printers and the presets each of them can copy. */
    external fun filamentPresetSources(filamentId: String): NativeFilamentPresets

    /** Its OK. */
    external fun addFilamentPreset(
        filamentId: String,
        printer: String,
        preset: String,
        answerIds: Array<String>,
        answers: BooleanArray,
    ): NativePresetCreation

    /** ExportConfigsDialog: what it offers for an export kind. */
    external fun configExportOptions(kind: Long): NativeConfigExportOptions

    /** Its OK: the chosen entries are written into [directory]. */
    external fun exportConfigs(kind: Long, names: Array<String>, directory: String): NativeConfigTransfer

    /** PresetBundleDialog::ListBundles(): the preset bundles the user has. */
    external fun presetBundles(): NativePresetBundles

    /** Its "Delete bundle": the bundles left. */
    external fun deletePresetBundle(id: String): NativePresetBundles

    /**
     * DiffPresetDialog: the presets each side selects (the printer, the process
     * and the filament, in that order), and what they differ in.
     */
    external fun comparePresets(left: Array<String>, right: Array<String>, showAll: Boolean): NativePresetComparison

    /** Tab::transfer_options(): the values of [options] move from one preset to another. */
    external fun transferPresetOptions(kind: Long, from: String, to: String, options: Array<String>): NativePresetState

    /** Search::OptionsSearcher: every setting the preset tabs show. */
    external fun searchCatalog(): NativeSearchCatalog

    /** EditGCodeDialog: the G-code of [key] on the tab of [kind], and the placeholders it lists. */
    external fun describeGcodePlaceholders(kind: Long, key: String): NativeGcodePlaceholders

    /** EditGCodeDialog::selection_changed(): what the dialog says about a placeholder. */
    external fun describeGcodePlaceholder(key: String, presets: Boolean): NativeGcodePlaceholderInfo

    /** Tab::edit_custom_gcode() once the dialog is closed with OK. */
    external fun editCustomGcode(
        kind: Long,
        page: String,
        key: String,
        value: String,
        answerIds: Array<String>,
        answers: BooleanArray,
    ): NativePresetSettings

    /** RammingDialog closed with OK: filament_ramming_parameters becomes [parameters]. */
    external fun setRammingParameters(
        kind: Long,
        page: String,
        parameters: String,
        answerIds: Array<String>,
        answers: BooleanArray,
    ): NativePresetSettings

    /** IMEXModesCtrl::on_change: the printer's IDEX/IQEX mode table, one entry of each per row. */
    external fun setImexModes(
        kind: Long,
        page: String,
        names: Array<String>,
        tools: Array<String>,
        gcodes: Array<String>,
        answerIds: Array<String>,
        answers: BooleanArray,
    ): NativePresetSettings

    /** BedShapeDialog: the shape of the printable area of the edited printer. */
    external fun describeBedShape(): NativeBedShape

    /** [kind]: BedShapeKind in orca_engine_adapter.hpp. */
    external fun setBedShape(
        kind: Long,
        sizeX: Double,
        sizeY: Double,
        originX: Double,
        originY: Double,
        diameter: Double,
        /** A custom shape's points, x and y per point. */
        customPoints: DoubleArray,
        texture: String?,
        model: String?,
        answerIds: Array<String>,
        answers: BooleanArray,
    ): NativePresetSettings

    /** load_bed_shape(): BedShapePanel::load_stl(). */
    external fun loadBedShape(path: String): NativeBedShape

    /** bed_preview_grid(): the step, then the thin and bold polylines, each a count of polylines, then a count of points and their x and y. */
    external fun bedPreviewGrid(points: DoubleArray): DoubleArray

    /** The names the list of compatible presets offers. */
    external fun compatiblePresetChoices(kind: Long, key: String): NativePresetNames

    /** [mode]: SettingsMode in orca_engine_adapter.hpp. */
    external fun setSettingsMode(
        kind: Long,
        mode: Long,
        modelKeys: Array<Array<String>>,
        modelValues: Array<Array<String>>,
        plateKeys: Array<String>,
        plateValues: Array<String>,
        parentKeys: Array<String>,
        parentValues: Array<String>,
    ): NativePresetSettings

    /** Tab::m_variant_combo: the tab shows the values of another extruder variant. */
    external fun setSettingsVariant(
        kind: Long,
        page: String,
        variant: Long,
        answerIds: Array<String>,
        answers: BooleanArray,
        modelKeys: Array<Array<String>>,
        modelValues: Array<Array<String>>,
        plateKeys: Array<String>,
        plateValues: Array<String>,
        parentKeys: Array<String>,
        parentValues: Array<String>,
    ): NativePresetSettings

    external fun settingTooltip(kind: Long, id: String): Array<NativeUiText>

    external fun checkPresetName(kind: Long, name: String): NativePresetNameValidation

    /** [unselected]: the changes UnsavedChangesDialog's Save left unticked, reverted first. */
    external fun savePreset(kind: Long, name: String, detach: Boolean, saveToProject: Boolean, unselected: Array<String>): NativePresetSettings

    /** extruder_sync(): what the copy button's dialog offers on [page]. */
    external fun extruderSync(kind: Long, page: String): NativeExtruderSync

    /** sync_extruders(): the dialog's Yes, with the ticked boxes as [keys] and [indexes] side by side. */
    external fun syncExtruders(
        kind: Long,
        page: String,
        keys: Array<String>,
        indexes: IntArray,
        answerIds: Array<String>,
        answers: BooleanArray,
    ): NativePresetSettings

    /** filament_temperature_warning(): the preset and the message, or nothing. */
    external fun filamentTemperatureWarning(): Array<String>

    external fun suppressFilamentTemperatureWarning(preset: String)

    external fun deletePreset(kind: Long, answerIds: Array<String>, answers: BooleanArray): NativePresetSettings

    external fun appConfigValues(keys: Array<String>, section: String): NativeAppConfigValues

    external fun setAppConfigValue(key: String, value: String, section: String): NativeAppConfigValues

    /** recent_projects(): the values are the documents, the most recent first. */
    external fun recentProjects(): NativeAppConfigValues

    external fun setRecentProjects(projects: Array<String>): NativeAppConfigValues
}

/** Constructed by the native bridge; see AppConfigValues in orca_engine_adapter.hpp. */
internal class NativeAppConfigValues(
    @JvmField val status: Long,
    @JvmField val message: String,
    @JvmField val values: Array<String>,
)

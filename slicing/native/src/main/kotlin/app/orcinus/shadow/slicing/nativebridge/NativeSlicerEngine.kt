package app.orcinus.shadow.slicing.nativebridge

import android.content.Context
import app.orcinus.shadow.core.model.AppConfigOutcome
import app.orcinus.shadow.core.model.ArrangeSettings
import app.orcinus.shadow.core.model.AssemblyAction
import app.orcinus.shadow.core.model.BedLogo
import app.orcinus.shadow.core.model.BedLogoKind
import app.orcinus.shadow.core.model.BedPreview
import app.orcinus.shadow.core.model.BedShape
import app.orcinus.shadow.core.model.BedShapeOutcome
import app.orcinus.shadow.core.model.BedTypeChoice
import app.orcinus.shadow.core.model.BeltPurgeTowerOutcome
import app.orcinus.shadow.core.model.BoundingSphere
import app.orcinus.shadow.core.model.BrimEarHit
import app.orcinus.shadow.core.model.BrimEarsOutcome
import app.orcinus.shadow.core.model.BrimEarsSetup
import app.orcinus.shadow.core.model.BrimPoint
import app.orcinus.shadow.core.model.BuildVolumeFit
import app.orcinus.shadow.core.model.BuildVolumeShape
import app.orcinus.shadow.core.model.CalibrationMode
import app.orcinus.shadow.core.model.CalibrationParams
import app.orcinus.shadow.core.model.CalibrationPrinter
import app.orcinus.shadow.core.model.CalibrationPrinterOutcome
import app.orcinus.shadow.core.model.ClippingPlane
import app.orcinus.shadow.core.model.ColorDecomposeMode
import app.orcinus.shadow.core.model.ColorDecomposeResult
import app.orcinus.shadow.core.model.ColorDecomposition
import app.orcinus.shadow.core.model.ColorRgba
import app.orcinus.shadow.core.model.ComparedPresets
import app.orcinus.shadow.core.model.ConfigExportEntry
import app.orcinus.shadow.core.model.ConfigExportKind
import app.orcinus.shadow.core.model.ConfigExportOptionsOutcome
import app.orcinus.shadow.core.model.ConfigOverwriteAnswer
import app.orcinus.shadow.core.model.ConfigTransferOutcome
import app.orcinus.shadow.core.model.CopyClearance
import app.orcinus.shadow.core.model.CopyIndex
import app.orcinus.shadow.core.model.DecomposeBaseColor
import app.orcinus.shadow.core.model.DecomposeComponent
import app.orcinus.shadow.core.model.DecomposeMissingComponent
import app.orcinus.shadow.core.model.ExtruderCopy
import app.orcinus.shadow.core.model.ExtruderSyncOutcome
import app.orcinus.shadow.core.model.PresetChangeAnswer
import app.orcinus.shadow.core.model.StandardRecipe
import app.orcinus.shadow.core.model.colorsOf
import app.orcinus.shadow.core.model.exclusionVolumesOf
import app.orcinus.shadow.core.model.CopyPlacement
import app.orcinus.shadow.core.model.CreateFilamentOptionsOutcome
import app.orcinus.shadow.core.model.CreateFilamentRequest
import app.orcinus.shadow.core.model.CreatePrinterOptionsOutcome
import app.orcinus.shadow.core.model.CreatePrinterRequest
import app.orcinus.shadow.core.model.CustomFilament
import app.orcinus.shadow.core.model.CustomFilamentsOutcome
import app.orcinus.shadow.core.model.CutConnector
import app.orcinus.shadow.core.model.CutGroove
import app.orcinus.shadow.core.model.CutId
import app.orcinus.shadow.core.model.CutInfo
import app.orcinus.shadow.core.model.CutObjectOutcome
import app.orcinus.shadow.core.model.CutPartSelection
import app.orcinus.shadow.core.model.CutPartsOutcome
import app.orcinus.shadow.core.model.CutPlaneDescription
import app.orcinus.shadow.core.model.CutPlaneOutcome
import app.orcinus.shadow.core.model.CutPreviewPart
import app.orcinus.shadow.core.model.DirtyPreset
import app.orcinus.shadow.core.model.DirtyPresetsOutcome
import app.orcinus.shadow.core.model.EmbossData
import app.orcinus.shadow.core.model.EmbossKind
import app.orcinus.shadow.core.model.EmbossPlacement
import app.orcinus.shadow.core.model.EmbossTransform
import app.orcinus.shadow.core.model.EmbossVolume
import app.orcinus.shadow.core.model.EmbossVolumeOutcome
import app.orcinus.shadow.core.model.EngineStatus
import app.orcinus.shadow.core.model.EngineVersion
import app.orcinus.shadow.core.model.ExportedMesh
import app.orcinus.shadow.core.model.FilamentPresetChoice
import app.orcinus.shadow.core.model.FilamentPresetList
import app.orcinus.shadow.core.model.FilamentColorCode
import app.orcinus.shadow.core.model.FilamentColorCodes
import app.orcinus.shadow.core.model.FilamentColorCodesOutcome
import app.orcinus.shadow.core.model.FilamentColorType
import app.orcinus.shadow.core.model.FilamentPresetsOutcome
import app.orcinus.shadow.core.model.FilamentTemperatureWarning
import app.orcinus.shadow.core.model.FlatteningPlane
import app.orcinus.shadow.core.model.FlatteningPlanesOutcome
import app.orcinus.shadow.core.model.FlowRateCalibration
import app.orcinus.shadow.core.model.FlushOption
import app.orcinus.shadow.core.model.FlushVolumes
import app.orcinus.shadow.core.model.FlushVolumesChange
import app.orcinus.shadow.core.model.FlushVolumesOutcome
import app.orcinus.shadow.core.model.FontFace
import app.orcinus.shadow.core.model.GcodeLoadOutcome
import app.orcinus.shadow.core.model.GcodePlaceholderInfo
import app.orcinus.shadow.core.model.GcodePlaceholdersOutcome
import app.orcinus.shadow.core.model.GcodeSettingsIds
import app.orcinus.shadow.core.model.GradientPoint
import app.orcinus.shadow.core.model.LayerEditing
import app.orcinus.shadow.core.model.LayerEditingOutcome
import app.orcinus.shadow.core.model.LayerGcode
import app.orcinus.shadow.core.model.LayerGcodeRules
import app.orcinus.shadow.core.model.LayerGcodeType
import app.orcinus.shadow.core.model.LayerHeightEdit
import app.orcinus.shadow.core.model.LayerRange
import app.orcinus.shadow.core.model.LoadedObject
import app.orcinus.shadow.core.model.LoadedProject
import app.orcinus.shadow.core.model.Manipulation
import app.orcinus.shadow.core.model.MeasureEdit
import app.orcinus.shadow.core.model.MeasureEditOutcome
import app.orcinus.shadow.core.model.MeasureHoverOutcome
import app.orcinus.shadow.core.model.MeasureOutcome
import app.orcinus.shadow.core.model.MeasureRay
import app.orcinus.shadow.core.model.MeasureReset
import app.orcinus.shadow.core.model.MeasuredVolume
import app.orcinus.shadow.core.model.MeshBooleanOperation
import app.orcinus.shadow.core.model.MeshErrors
import app.orcinus.shadow.core.model.MeshExportOutcome
import app.orcinus.shadow.core.model.MeshFormat
import app.orcinus.shadow.core.model.MixedFilament
import app.orcinus.shadow.core.model.MixedFilamentPreview
import app.orcinus.shadow.core.model.MixedFilamentRecommendation
import app.orcinus.shadow.core.model.MixedFilamentSlot
import app.orcinus.shadow.core.model.ExtruderCard
import app.orcinus.shadow.core.model.NozzleFlowType
import app.orcinus.shadow.core.model.ModelDimensions
import app.orcinus.shadow.core.model.ModelInspection
import app.orcinus.shadow.core.model.ModelInspectionOutcome
import app.orcinus.shadow.core.model.ModelLoad
import app.orcinus.shadow.core.model.ModelLoadOutcome
import app.orcinus.shadow.core.model.ModelPath
import app.orcinus.shadow.core.model.ImexCarriage
import app.orcinus.shadow.core.model.ImexGhostHead
import app.orcinus.shadow.core.model.ImexMarkerPlan
import app.orcinus.shadow.core.model.ImexModeChoice
import app.orcinus.shadow.core.model.ImexModeKind
import app.orcinus.shadow.core.model.ImexVizTheme
import app.orcinus.shadow.core.model.ImexZone
import app.orcinus.shadow.core.model.ImexZoneKind
import app.orcinus.shadow.core.model.ModelSettings
import app.orcinus.shadow.core.model.ModelSettingsOutcome
import app.orcinus.shadow.core.model.ModelSettingsRequest
import app.orcinus.shadow.core.model.ModelSource
import app.orcinus.shadow.core.model.ObjectCut
import app.orcinus.shadow.core.model.ObjectEdit
import app.orcinus.shadow.core.model.ObjectMass
import app.orcinus.shadow.core.model.ObjectPart
import app.orcinus.shadow.core.model.ObjectVolume
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.OutputPath
import app.orcinus.shadow.core.model.PaintKind
import app.orcinus.shadow.core.model.PaintPlacement
import app.orcinus.shadow.core.model.PaintRay
import app.orcinus.shadow.core.model.PaintStroke
import app.orcinus.shadow.core.model.PaintedFacets
import app.orcinus.shadow.core.model.PaintedSurface
import app.orcinus.shadow.core.model.PaintingOutcome
import app.orcinus.shadow.core.model.PlacedModel
import app.orcinus.shadow.core.model.PlateCircle
import app.orcinus.shadow.core.model.PlateDescription
import app.orcinus.shadow.core.model.PlateDescriptionOutcome
import app.orcinus.shadow.core.model.PlateGeometry
import app.orcinus.shadow.core.model.PlateInspectionOutcome
import app.orcinus.shadow.core.model.PlateInstance
import app.orcinus.shadow.core.model.PlateJob
import app.orcinus.shadow.core.model.PlateJobProgress
import app.orcinus.shadow.core.model.PlateManipulation
import app.orcinus.shadow.core.model.PlateNotice
import app.orcinus.shadow.core.model.PlateNoticeKind
import app.orcinus.shadow.core.model.PlateValidation
import app.orcinus.shadow.core.model.PlateValidationMessage
import app.orcinus.shadow.core.model.Point2
import app.orcinus.shadow.core.model.PresetBundleInfo
import app.orcinus.shadow.core.model.PresetBundleType
import app.orcinus.shadow.core.model.PresetBundlesOutcome
import app.orcinus.shadow.core.model.PresetChange
import app.orcinus.shadow.core.model.PresetChangeAction
import app.orcinus.shadow.core.model.PresetChoice
import app.orcinus.shadow.core.model.PresetComparisonOutcome
import app.orcinus.shadow.core.model.PresetCreationOutcome
import app.orcinus.shadow.core.model.PresetGroup
import app.orcinus.shadow.core.model.PresetKind
import app.orcinus.shadow.core.model.PresetKindComparison
import app.orcinus.shadow.core.model.PresetListItem
import app.orcinus.shadow.core.model.PresetNameOutcome
import app.orcinus.shadow.core.model.PresetNamesOutcome
import app.orcinus.shadow.core.model.PresetSettingsOutcome
import app.orcinus.shadow.core.model.Presets
import app.orcinus.shadow.core.model.PresetsOutcome
import app.orcinus.shadow.core.model.PrintedObject
import app.orcinus.shadow.core.model.PrinterConnectionOutcome
import app.orcinus.shadow.core.model.ProfileCheckAnswer
import app.orcinus.shadow.core.model.ProfileDownload
import app.orcinus.shadow.core.model.ProfileId
import app.orcinus.shadow.core.model.ProfileUpdate
import app.orcinus.shadow.core.model.ProfileUpdateRequest
import app.orcinus.shadow.core.model.ProfilesOverview
import app.orcinus.shadow.core.model.ProjectPlate
import app.orcinus.shadow.core.model.ProjectSaveOutcome
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.SearchCatalogOutcome
import app.orcinus.shadow.core.model.SelectedCopy
import app.orcinus.shadow.core.model.SettingsMode
import app.orcinus.shadow.core.model.SettingsTabOutcome
import app.orcinus.shadow.core.model.SetupFilament
import app.orcinus.shadow.core.model.SetupFilamentsOutcome
import app.orcinus.shadow.core.model.SetupPrinterModel
import app.orcinus.shadow.core.model.SetupPrintersOutcome
import app.orcinus.shadow.core.model.SimplifyConfig
import app.orcinus.shadow.core.model.SimplifyOutcome
import app.orcinus.shadow.core.model.SliceFailureCode
import app.orcinus.shadow.core.model.SliceJobId
import app.orcinus.shadow.core.model.SliceNotice
import app.orcinus.shadow.core.model.SliceNoticeLevel
import app.orcinus.shadow.core.model.SliceOutcome
import app.orcinus.shadow.core.model.SliceProgress
import app.orcinus.shadow.core.model.SliceRequest
import app.orcinus.shadow.core.model.SliceStage
import app.orcinus.shadow.core.model.SliceStatistics
import app.orcinus.shadow.core.model.SlicedPlates
import app.orcinus.shadow.core.model.SlicingProfileSelection
import app.orcinus.shadow.core.model.SolidMass
import app.orcinus.shadow.core.model.StepMeshOptions
import app.orcinus.shadow.core.model.StoredTextStyles
import app.orcinus.shadow.core.model.SvgFileEdit
import app.orcinus.shadow.core.model.SvgPreview
import app.orcinus.shadow.core.model.SvgPreviewOutcome
import app.orcinus.shadow.core.model.SvgWarning
import app.orcinus.shadow.core.model.TextHorizontalAlign
import app.orcinus.shadow.core.model.TextStyle
import app.orcinus.shadow.core.model.TextStylesOutcome
import app.orcinus.shadow.core.model.TextVerticalAlign
import app.orcinus.shadow.core.model.TextureAnchor
import app.orcinus.shadow.core.model.TextureBlend
import app.orcinus.shadow.core.model.TextureDisplacementOutcome
import app.orcinus.shadow.core.model.TextureDisplacementPreviewOutcome
import app.orcinus.shadow.core.model.TextureDisplacementState
import app.orcinus.shadow.core.model.TextureFilamentEntry
import app.orcinus.shadow.core.model.TextureFilamentKind
import app.orcinus.shadow.core.model.TextureImportChoice
import app.orcinus.shadow.core.model.TextureImportOutcome
import app.orcinus.shadow.core.model.TextureImageAdjust
import app.orcinus.shadow.core.model.TextureImportQuestion
import app.orcinus.shadow.core.model.TextureJob
import app.orcinus.shadow.core.model.TextureLayerEdit
import app.orcinus.shadow.core.model.TextureLayerSettings
import app.orcinus.shadow.core.model.TextureLayerState
import app.orcinus.shadow.core.model.TextureLibraryEntry
import app.orcinus.shadow.core.model.TexturePaintingOutcome
import app.orcinus.shadow.core.model.TexturePaintingRequest
import app.orcinus.shadow.core.model.TexturePreviewColor
import app.orcinus.shadow.core.model.TextureProjection
import app.orcinus.shadow.core.model.TextureStackOptions
import app.orcinus.shadow.core.model.TextureTileMethod
import app.orcinus.shadow.core.model.TextureViewKind
import app.orcinus.shadow.core.model.ThumbnailImage
import app.orcinus.shadow.core.model.ThumbnailSize
import app.orcinus.shadow.core.model.ThumbnailSizesOutcome
import app.orcinus.shadow.core.model.Transform3
import app.orcinus.shadow.core.model.Vector3
import app.orcinus.shadow.core.model.VolumeDescription
import app.orcinus.shadow.core.model.VolumeDescriptionOutcome
import app.orcinus.shadow.core.model.VolumeManipulation
import app.orcinus.shadow.core.model.VolumeOrigin
import app.orcinus.shadow.core.model.VolumeType
import app.orcinus.shadow.core.model.WipeTower
import app.orcinus.shadow.core.model.WipeTowerOutcome
import app.orcinus.shadow.core.model.bedPreviewOf
import app.orcinus.shadow.core.model.connectorKinds
import app.orcinus.shadow.core.model.connectorValues
import app.orcinus.shadow.core.model.filamentUsagesOf
import app.orcinus.shadow.core.model.pathValues
import app.orcinus.shadow.core.model.values
import app.orcinus.shadow.slicing.api.AppConfigStore
import app.orcinus.shadow.slicing.api.BrimEarsEditor
import app.orcinus.shadow.slicing.api.EmbossEditor
import app.orcinus.shadow.slicing.api.LayerHeightEditor
import app.orcinus.shadow.slicing.api.PlateInspector
import app.orcinus.shadow.slicing.api.PlateMeasurer
import app.orcinus.shadow.slicing.api.PresetManager
import app.orcinus.shadow.slicing.api.PresetSettingsEditor
import app.orcinus.shadow.slicing.api.ProfileUpdater
import app.orcinus.shadow.slicing.api.SliceProgressListener
import app.orcinus.shadow.slicing.api.SlicerEngine
import app.orcinus.shadow.slicing.api.TextureDisplacementEditor
import app.orcinus.shadow.slicing.api.Troubleshooting
import app.orcinus.shadow.slicing.api.profilesOverviewOf
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** OrcaSlicer engine running in this process through the JNI bridge. */
class NativeSlicerEngine(context: Context) :
    SlicerEngine,
    PlateInspector,
    PresetManager,
    PresetSettingsEditor,
    AppConfigStore,
    LayerHeightEditor,
    EmbossEditor,
    PlateMeasurer,
    BrimEarsEditor,
    TextureDisplacementEditor,
    ProfileUpdater,
    Troubleshooting {
    private val applicationContext = context.applicationContext
    private val statusLock = Mutex()
    private var status: EngineStatus? = null

    /** The Cancel of the progress dialog of the load that runs, until the next load starts. */
    @Volatile
    private var loadCancelled = false

    override suspend fun status(): EngineStatus = statusLock.withLock {
        status ?: withContext(Dispatchers.IO) { start() }.also { status = it }
    }

    override suspend fun slice(
        request: SliceRequest,
        progressListener: SliceProgressListener,
    ): SliceOutcome {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return failure(
                request,
                SliceFailureCode.ENGINE_UNAVAILABLE,
                engineStatus.message ?: "OrcaSlicer engine is not ready",
                recoverable = false,
            )
        }
        val plate = nativePlate(request.objects)

        progressListener.onProgress(SliceProgress(request.jobId, 0f, SliceStage.PREPARING))
        val result = coroutineScope {
            val nativeJob = async(Dispatchers.Default) {
                NativeBindings.slice(
                    jobId = request.jobId.value,
                    plate = plate,
                    plateSettingKeys = request.plateSettings.keys(),
                    plateSettingValues = request.plateSettings.values(),
                    outputPath = request.output.value,
                    toolpathsPath = request.toolpaths?.value,
                    wipeTowerPath = request.wipeTower?.value,
                    thumbnailSizes = request.thumbnails.flatMap { listOf(it.size.width, it.size.height) }.toIntArray(),
                    thumbnailPaths = request.thumbnails.map { it.path.value }.toTypedArray(),
                    printerProfile = request.printerProfile.value,
                    filamentProfile = request.filamentProfile.value,
                    filamentProfiles = request.filamentProfiles.map(ProfileId::value).toTypedArray(),
                    processProfile = request.processProfile.value,
                    progressListener = { percent, message -> progressListener.onProgress(progress(request.jobId, percent, message)) },
                    layerGcodeHeights = request.layerGcodes.map(LayerGcode::printZ).toDoubleArray(),
                    layerGcodeTypes = request.layerGcodes.map { it.type.ordinal.toLong() }.toLongArray(),
                    layerGcodeExtruders = request.layerGcodes.map(LayerGcode::extruder).toIntArray(),
                    layerGcodeColors = request.layerGcodes.map(LayerGcode::color).toTypedArray(),
                    layerGcodeExtras = request.layerGcodes.map(LayerGcode::extra).toTypedArray(),
                    calibration = request.calibration?.toNative(),
                    paPattern = request.paPattern?.toNative(),
                    sliceInfoPath = request.sliceInfo?.value,
                    outputFilenameBase = request.naming.filenameBase,
                    outputPlateName = request.naming.plateName,
                    outputModelName = request.naming.modelName,
                )
            }
            try {
                nativeJob.await()
            } catch (cancellation: CancellationException) {
                // The JNI call cannot be interrupted; Orca stops at its next
                // cancellation check and coroutineScope waits for it.
                NativeBindings.cancel(request.jobId.value)
                throw cancellation
            }
        }
        return outcome(request, result)
    }

    override suspend fun cancel(jobId: SliceJobId): Boolean = NativeBindings.cancel(jobId.value)

    override suspend fun describePlate(
        profiles: SlicingProfileSelection,
        directory: ScenePath,
    ): PlateDescriptionOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext PlateDescriptionOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        val plate = NativeBindings.describePlate(
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputDirectory = directory.value,
        )
        if (plate.status != NativeSceneStatus.SUCCESS) {
            return@withContext PlateDescriptionOutcome.Failure(plate.message.ifBlank { "OrcaSlicer could not describe the plate" })
        }
        PlateDescriptionOutcome.Success(
            PlateDescription(
                geometry = PlateGeometry(
                    printableArea = plate.printableArea.toPoints(),
                    printableHeight = plate.printableHeight,
                    plateTriangles = plate.plateTriangles.toPoints(),
                    excludeTriangles = plate.excludeTriangles.toPoints(),
                    thinGridLines = plate.thinGridLines.toPoints(),
                    boldGridLines = plate.boldGridLines.toPoints(),
                    bedModel = plate.bedModelMesh.ifBlank { null }?.let(::ScenePath),
                    bedTexture = plate.bedTexture.ifBlank { null }?.let(::ScenePath),
                    buildVolumeShape = BuildVolumeShape.entries.getOrElse(plate.buildVolumeType) { BuildVolumeShape.CUSTOM },
                    circle = plate.circle.takeIf { plate.buildVolumeType == BuildVolumeShape.CIRCLE.ordinal }
                        ?.let { PlateCircle(Point2(it[0], it[1]), it[2]) },
                    defaultBed = plate.defaultBed,
                    bedTypeLogo = plate.bedTypeLogo,
                    bedLogos = plate.logoKinds.indices.mapNotNull { index ->
                        BedLogoKind.entries.getOrNull(plate.logoKinds[index])?.let { kind ->
                            BedLogo(
                                kind = kind,
                                bedType = plate.logoBedTypes[index],
                                texture = ScenePath(plate.logoTextures[index]),
                                x = plate.logoRects[index * 4],
                                y = plate.logoRects[index * 4 + 1],
                                width = plate.logoRects[index * 4 + 2],
                                height = plate.logoRects[index * 4 + 3],
                            )
                        }
                    },
                    imexZones = imexZones(plate),
                    imexTheme = ImexVizTheme.entries.getOrElse(plate.imexVizTheme) { ImexVizTheme.STANDARD },
                    imexMarkerPlans = imexMarkerPlans(plate),
                    imexGhostHeads = plate.imexGhostHeads.indices.map { index ->
                        ImexGhostHead(
                            mode = plate.imexGhostModes[index],
                            head = plate.imexGhostHeads[index],
                            transform = Transform3(List(16) { plate.imexGhostTransforms[index * 16 + it] }),
                        )
                    },
                    exclusionVolumes = exclusionVolumesOf(
                        plate.exclusionVolumeExtruders,
                        plate.exclusionVolumeRanges,
                        plate.exclusionVolumeCounts,
                        List(plate.exclusionVolumePoints.size / 2) {
                            Point2(plate.exclusionVolumePoints[it * 2].toDouble(), plate.exclusionVolumePoints[it * 2 + 1].toDouble())
                        },
                    ),
                    exclusionColors = colorsOf(plate.exclusionExtruderColors),
                    beltOpenY = plate.beltOpenY,
                    gravityUp = plate.gravityUp.takeIf { it.size == 3 }?.let { Vector3(it[0], it[1], it[2]) },
                ),
                filamentColor = decodeColor(plate.filamentColour),
                hotendModel = plate.hotendModelMesh.ifBlank { null }?.let(::ScenePath),
            ),
        )
    }

    /** GCodeViewer::resolve_imex_marker_plan() of the plate's modes, each its carriages from the carriages one after another. */
    private fun imexMarkerPlans(plate: NativePlateDescription): List<ImexMarkerPlan> {
        var at = 0
        return plate.imexMarkerModes.indices.map { index ->
            val count = plate.imexMarkerCounts[index]
            val carriages = List(count) { carriage ->
                val values = plate.imexMarkerCarriages
                val base = (at + carriage) * 6
                ImexCarriage(
                    head = plate.imexMarkerHeads[at + carriage],
                    mirrorX = values[base] != 0f,
                    mirrorY = values[base + 1] != 0f,
                    xTerm = values[base + 2].toDouble(),
                    yTerm = values[base + 3].toDouble(),
                    boxOffsetX = values[base + 4].toDouble(),
                    boxOffsetY = values[base + 5].toDouble(),
                )
            }
            at += count
            ImexMarkerPlan(
                mode = plate.imexMarkerModes[index],
                primaryHead = plate.imexMarkerPrimaryHeads[index],
                primaryBoxOffsetX = plate.imexMarkerBoxes[index * 4].toDouble(),
                primaryBoxOffsetY = plate.imexMarkerBoxes[index * 4 + 1].toDouble(),
                boxWidthX = plate.imexMarkerBoxes[index * 4 + 2].toDouble(),
                boxWidthY = plate.imexMarkerBoxes[index * 4 + 3].toDouble(),
                carriages = carriages,
            )
        }
    }

    /** The IDEX/IQEX zones of the plate's modes, each its corners from the triangles one after another. */
    private fun imexZones(plate: NativePlateDescription): List<ImexZone> {
        var at = 0
        return plate.imexZoneCounts.indices.mapNotNull { index ->
            val count = plate.imexZoneCounts[index]
            val corners = List(count) { corner ->
                Point2(plate.imexZoneTriangles[(at + corner) * 2].toDouble(), plate.imexZoneTriangles[(at + corner) * 2 + 1].toDouble())
            }
            at += count
            ImexZoneKind.entries.getOrNull(plate.imexZoneKinds[index])?.let { ImexZone(plate.imexZoneModes[index], it, corners) }
        }
    }

    override suspend fun inspect(
        model: ModelSource,
        profiles: SlicingProfileSelection,
        mesh: ScenePath,
        plate: List<PlacedModel>,
    ): ModelInspectionOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelInspectionOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.inspectModel(
            modelPath = model.nativePath(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            meshPath = mesh.value,
            plate = nativePlate(plate),
        ).toOutcome(mesh)
    }

    override suspend fun load(
        sources: List<ModelPath>,
        profiles: SlicingProfileSelection,
        plate: List<PlacedModel>,
        prefix: ScenePath,
        answers: Map<String, Boolean>,
        load: ModelLoad,
        chosen: Boolean,
        stepMeshes: Map<Int, StepMeshOptions>,
        askMulti: Boolean,
        textures: Map<Int, TextureImportChoice>,
        progress: (percent: Int, file: String) -> Unit,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        val stepMesh = sources.indices.map { stepMeshes[it] }
        val texture = sources.indices.map { textures[it] }
        loadCancelled = false
        // The dialog changes only when what it shows does.
        var shown: Pair<Int, String>? = null
        NativeBindings.importModel(
            sourcePaths = sources.map(ModelPath::value).toTypedArray(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            plate = nativePlate(plate),
            outputPrefix = prefix.value,
            answerIds = answers.keys.toTypedArray(),
            answers = answers.values.toBooleanArray(),
            load = load.ordinal.toLong(),
            chosen = chosen,
            stepChosen = stepMesh.map { it != null }.toBooleanArray(),
            stepLinear = stepMesh.map { it?.linearDeflection ?: 0.0 }.toDoubleArray(),
            stepAngle = stepMesh.map { it?.angleDeflection ?: 0.0 }.toDoubleArray(),
            stepSplit = stepMesh.map { it?.splitCompound ?: false }.toBooleanArray(),
            askMulti = askMulti,
            // TextureImportAnswer in orca_engine_adapter.hpp: none for a file not answered.
            textureAnswers = texture.map { (it?.answer?.ordinal?.plus(1) ?: 0).toLong() }.toLongArray(),
            textureFilaments = texture.map { it?.clusterFilaments.orEmpty().toIntArray() }.toTypedArray(),
            progressListener = { percent, file ->
                if (shown != percent to file) {
                    shown = percent to file
                    progress(percent, file)
                }
                !loadCancelled
            },
        ).toOutcome()
    }

    override fun cancelLoad() {
        loadCancelled = true
    }

    override suspend fun loadGcode(
        gcode: OutputPath,
        toolpaths: ScenePath,
        sliceInfo: ScenePath?,
        plateIndex: Int,
        plateCount: Int,
        applyBedType: Boolean,
    ): GcodeLoadOutcome =
        whenReady(GcodeLoadOutcome::Failure) {
            val result = NativeBindings.loadGcode(gcode.value, toolpaths.value, sliceInfo?.value, plateIndex, plateCount, applyBedType)
            if (result.status != NativeSliceResult.SUCCESS) {
                GcodeLoadOutcome.Failure(result.message)
            } else {
                GcodeLoadOutcome.Success(
                    statistics = SliceStatistics(
                        layerCount = result.layerCount.toInt(),
                        estimatedPrintTimeSeconds = result.estimatedPrintTimeSeconds,
                        filamentMillimeters = result.filamentMicrometers / 1_000.0,
                        cost = result.totalCost,
                        filaments = filamentUsagesOf(result.filaments, result.filamentAmounts),
                    ),
                    toolpaths = toolpaths.takeIf { result.toolpathsWritten },
                    sliceInfo = sliceInfo?.takeIf { result.sliceInfoWritten },
                    settingsIds = GcodeSettingsIds(result.printerSettings, result.printSettings, result.filamentSettings.toList()),
                    valid = result.valid,
                    bedTypeChanged = result.bedTypeChanged,
                )
            }
        }

    override suspend fun editObjects(
        plate: List<PlacedModel>,
        indexes: List<Int>,
        edit: ObjectEdit,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
        answers: Map<String, Boolean>,
        volumes: List<Int>,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.editObjects(
            plate = nativePlate(plate),
            objects = indexes.toIntArray(),
            edit = edit.ordinal.toLong(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
            answerIds = answers.keys.toTypedArray(),
            answers = answers.values.toBooleanArray(),
            volumes = volumes.toIntArray(),
        ).toOutcome()
    }

    override suspend fun edit(
        plate: List<PlacedModel>,
        index: Int,
        edit: ObjectEdit,
        volume: Int?,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
        answers: Map<String, Boolean>,
        cut: ObjectCut?,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.editObject(
            plate = nativePlate(plate),
            objectIndex = index,
            edit = edit.ordinal.toLong(),
            volume = volume ?: -1,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
            answerIds = answers.keys.toTypedArray(),
            answers = answers.values.toBooleanArray(),
            cutInstance = cut?.instance ?: 0,
            cutPlane = cut?.plane?.columns?.toDoubleArray() ?: DoubleArray(0),
            cutFlags = cut?.flags() ?: BooleanArray(0),
            connectorValues = cut?.connectors.orEmpty().connectorValues(),
            connectorKinds = cut?.connectors.orEmpty().connectorKinds(),
            snapSpace = cut?.snapSpace ?: 0.3,
            snapBulge = cut?.snapBulge ?: 0.15,
            connectorName = cut?.connectorName ?: "Connector",
            dovetail = cut?.dovetail == true,
            groove = (cut?.groove ?: CutGroove()).values(),
            radius = cut?.radius ?: 0.0,
            partsPlane = cut?.parts?.plane?.columns?.toDoubleArray() ?: DoubleArray(0),
            parts = cut?.parts?.selected?.toBooleanArray() ?: BooleanArray(0),
        ).toOutcome()
    }

    override suspend fun beginCut(plateObject: PlacedModel, instance: Int, profiles: SlicingProfileSelection): CutObjectOutcome =
        withContext(Dispatchers.IO) {
            val engineStatus = status()
            if (!engineStatus.ready) {
                return@withContext CutObjectOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
            }
            val cut = NativeBindings.beginCut(
                plateObject = nativePlate(listOf(plateObject)),
                instance = instance,
                printerProfile = profiles.printer.value,
                filamentProfile = profiles.filament.value,
                filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
                processProfile = profiles.process.value,
            )
            if (cut.status != NativeSceneStatus.SUCCESS) {
                CutObjectOutcome.Failure(cut.message)
            } else {
                CutObjectOutcome.Success(cut.min.toVector(), cut.max.toVector())
            }
        }

    override suspend fun describeCutPlane(
        plane: Transform3,
        connectors: List<CutConnector>,
        snapSpace: Double,
        snapBulge: Double,
        groove: CutGroove?,
        preview: Boolean,
        parts: CutPartSelection?,
        meshPrefix: ScenePath,
    ): CutPlaneOutcome = withContext(Dispatchers.IO) {
        val described = NativeBindings.describeCutPlane(
            plane.columns.toDoubleArray(),
            connectors.connectorValues(),
            connectors.connectorKinds(),
            snapSpace,
            snapBulge,
            groove != null,
            (groove ?: CutGroove()).values(),
            preview,
            meshPrefix.value,
            parts?.plane?.columns?.toDoubleArray() ?: DoubleArray(0),
            parts?.selected?.toBooleanArray() ?: BooleanArray(0),
        )
        if (described.status != NativeSceneStatus.SUCCESS) {
            CutPlaneOutcome.Failure(described.message)
        } else {
            CutPlaneOutcome.Success(
                CutPlaneDescription(
                    min = described.min.toVector(),
                    max = described.max.toVector(),
                    validContour = described.validContour,
                    contour = described.contour.takeIf(String::isNotEmpty)?.let(::ScenePath),
                    section = described.section.takeIf(String::isNotEmpty)?.let(::ScenePath),
                    invalidConnectors = described.invalidConnectors.toList(),
                    outsideCutContour = described.outsideCutContour,
                    outsideBoundingBox = described.outsideBoundingBox,
                    overlap = described.overlap,
                    connectorMeshes = described.connectorMeshes.map(::ScenePath),
                    groovePlane = described.groovePlane.takeIf(String::isNotEmpty)?.let(::ScenePath),
                    validGroove = described.validGroove,
                    previewParts = described.previewMeshes.indices.map { index ->
                        CutPreviewPart(ScenePath(described.previewMeshes[index]), described.previewUpper[index], described.previewModifiers[index])
                    },
                ),
            )
        }
    }

    override suspend fun selectCutPart(parts: CutPartSelection, origin: Vector3, direction: Vector3, meshPrefix: ScenePath): CutPartsOutcome =
        withContext(Dispatchers.IO) {
            val selection = NativeBindings.selectCutPart(
                parts.plane.columns.toDoubleArray(),
                parts.selected.toBooleanArray(),
                doubleArrayOf(origin.x, origin.y, origin.z),
                doubleArrayOf(direction.x, direction.y, direction.z),
                meshPrefix.value,
            )
            if (selection.status != NativeSceneStatus.SUCCESS) {
                CutPartsOutcome.Failure(selection.message)
            } else {
                CutPartsOutcome.Success(selection.meshes.indices.map { index -> CutPreviewPart(ScenePath(selection.meshes[index]), selection.upper[index], selection.modifiers[index]) })
            }
        }

    override suspend fun endCut() = withContext(Dispatchers.IO) { NativeBindings.endCut() }

    override suspend fun describeFonts(paths: List<String>): List<FontFace> = withContext(Dispatchers.IO) {
        NativeBindings.describeFonts(paths.toTypedArray()).map { face ->
            FontFace(face.path, face.index, face.family, face.subfamily, face.weight, face.italic, face.ascent)
        }
    }

    override suspend fun createText(
        plate: List<PlacedModel>,
        placement: EmbossPlacement,
        type: VolumeType,
        text: String,
        style: TextStyle,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = emboss {
        NativeBindings.createText(
            plate = nativePlate(plate),
            objectIndex = placement.objectIndex,
            instanceIndex = placement.instanceIndex,
            position = placement.position.toNative(),
            normal = placement.normal.toNative(),
            bedPoint = placement.bedPoint.toNative(),
            type = type.ordinal.toLong(),
            text = text,
            style = style.toNative(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        )
    }

    override suspend fun updateText(
        plate: List<PlacedModel>,
        index: Int,
        volume: Int,
        text: String,
        style: TextStyle,
        placement: Transform3?,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = emboss {
        NativeBindings.updateText(
            plate = nativePlate(plate),
            objectIndex = index,
            volumeIndex = volume,
            text = text,
            style = style.toNative(),
            matrix = placement?.columns?.toDoubleArray() ?: DoubleArray(0),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        )
    }

    override suspend fun createSvg(
        plate: List<PlacedModel>,
        placement: EmbossPlacement,
        type: VolumeType,
        svg: ModelPath,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = emboss {
        NativeBindings.createSvg(
            plate = nativePlate(plate),
            objectIndex = placement.objectIndex,
            instanceIndex = placement.instanceIndex,
            position = placement.position.toNative(),
            normal = placement.normal.toNative(),
            bedPoint = placement.bedPoint.toNative(),
            type = type.ordinal.toLong(),
            svgPath = svg.value,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        )
    }

    override suspend fun updateSvg(
        plate: List<PlacedModel>,
        index: Int,
        volume: Int,
        depth: Double,
        useSurface: Boolean,
        svg: ModelPath?,
        placement: Transform3?,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = emboss {
        NativeBindings.updateSvg(
            plate = nativePlate(plate),
            objectIndex = index,
            volumeIndex = volume,
            depth = depth,
            useSurface = useSurface,
            svgPath = svg?.value.orEmpty(),
            matrix = placement?.columns?.toDoubleArray() ?: DoubleArray(0),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        )
    }

    override suspend fun transformEmboss(
        plate: List<PlacedModel>,
        index: Int,
        instance: Int,
        volume: Int,
        transform: EmbossTransform,
        text: String,
        style: TextStyle,
        reEmboss: Boolean,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = emboss {
        NativeBindings.transformEmboss(
            plate = nativePlate(plate),
            objectIndex = index,
            instanceIndex = instance,
            volumeIndex = volume,
            rotate = transform.rotate,
            move = transform.move,
            cameraPosition = transform.cameraPosition?.let { doubleArrayOf(it.x, it.y, it.z) } ?: DoubleArray(0),
            cameraForward = transform.cameraForward?.let { doubleArrayOf(it.x, it.y, it.z) } ?: DoubleArray(0),
            perspective = transform.perspective,
            keepUp = transform.keepUp,
            scale = transform.scale?.let { doubleArrayOf(it.x, it.y, it.z) } ?: DoubleArray(0),
            mirror = transform.mirror?.ordinal ?: -1,
            text = text,
            style = style.toNative(),
            reEmboss = reEmboss,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        )
    }

    override suspend fun previewSvg(
        plate: List<PlacedModel>,
        index: Int,
        volume: Int,
        picture: ScenePath,
        maxSize: Int,
        profiles: SlicingProfileSelection,
    ): SvgPreviewOutcome = whenReady(SvgPreviewOutcome::Failure) {
        val preview = NativeBindings.previewSvg(
            plate = nativePlate(plate),
            objectIndex = index,
            volumeIndex = volume,
            pngPath = picture.value,
            maxSize = maxSize,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
        )
        if (preview.status != NativeSceneStatus.SUCCESS) {
            SvgPreviewOutcome.Failure(preview.message.ifBlank { "The SVG can't be shown" })
        } else {
            SvgPreviewOutcome.Success(
                SvgPreview(
                    picture = picture,
                    width = preview.width,
                    height = preview.height,
                    svgPath = preview.svgPath,
                    warnings = preview.warnings.map { SvgWarning(it.text.toText(), it.unsupported.map(NativeUiText::toText)) },
                    points = preview.points,
                ),
            )
        }
    }

    override suspend fun editSvgFile(
        plate: List<PlacedModel>,
        index: Int,
        volume: Int,
        edit: SvgFileEdit,
        path: String,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = emboss {
        NativeBindings.editSvgFile(
            plate = nativePlate(plate),
            objectIndex = index,
            volumeIndex = volume,
            edit = edit.ordinal.toLong(),
            path = path,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        )
    }

    override suspend fun renameTextStyle(
        plate: List<PlacedModel>,
        index: Int,
        oldName: String,
        newName: String,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = emboss {
        NativeBindings.renameTextStyle(
            plate = nativePlate(plate),
            objectIndex = index,
            oldName = oldName,
            newName = newName,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        )
    }

    override suspend fun textStyles(): TextStylesOutcome = whenReady(TextStylesOutcome::Failure) {
        NativeBindings.textStyles().toOutcome()
    }

    override suspend fun storeTextStyles(styles: List<TextStyle>, active: Int?): TextStylesOutcome = whenReady(TextStylesOutcome::Failure) {
        NativeBindings.storeTextStyles(styles.map { it.toNative() }.toTypedArray(), active?.toLong() ?: -1L).toOutcome()
    }

    private fun NativeTextStyles.toOutcome(): TextStylesOutcome {
        if (status != NativeSceneStatus.SUCCESS) return TextStylesOutcome.Failure(message.ifBlank { "OrcaSlicer could not keep the text styles" })
        return TextStylesOutcome.Success(StoredTextStyles(styles.map { it.toStyle() }, active.toInt().takeIf { it >= 0 }))
    }

    override suspend fun describeEmboss(plate: List<PlacedModel>, index: Int, volume: Int, profiles: SlicingProfileSelection) =
        withContext(Dispatchers.IO) {
            val engineStatus = status()
            if (!engineStatus.ready) return@withContext EmbossVolumeOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
            val described = NativeBindings.describeEmboss(
                plate = nativePlate(plate),
                objectIndex = index,
                volumeIndex = volume,
                printerProfile = profiles.printer.value,
                filamentProfile = profiles.filament.value,
                filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
                processProfile = profiles.process.value,
            )
            val kind = when (described.kind) {
                EMBOSS_TEXT -> EmbossKind.TEXT
                EMBOSS_SVG -> EmbossKind.SVG
                else -> null
            }
            if (described.status != NativeSceneStatus.SUCCESS || kind == null) {
                EmbossVolumeOutcome.Failure(described.message.ifBlank { "The volume is neither text nor SVG" })
            } else {
                EmbossVolumeOutcome.Success(
                    EmbossVolume(
                        kind = kind,
                        text = described.text,
                        style = described.style.toStyle(),
                        svgName = described.svgName,
                        svgReloadable = described.svgReloadable,
                        width = described.width,
                        height = described.height,
                        type = VolumeType.entries[described.type.toInt()],
                        onlyPart = described.onlyPart,
                        scaleHeight = described.scaleHeight,
                        scaleDepth = described.scaleDepth,
                        scaleWidth = described.scaleWidth,
                        fix = described.fix.takeIf { it.size == 16 }?.let { Transform3(it.toList()) },
                    ),
                )
            }
        }

    /** A text or SVG edit, once the engine is ready. */
    private suspend fun emboss(call: () -> NativeImportedModels): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        call().toOutcome()
    }

    override suspend fun begin(plate: List<PlacedModel>, index: Int, profiles: SlicingProfileSelection, plateSettings: ModelSettings) =
        layerEditing {
            NativeBindings.beginLayerEditing(
                plate = nativePlate(plate),
                objectIndex = index,
                printerProfile = profiles.printer.value,
                filamentProfile = profiles.filament.value,
                filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
                processProfile = profiles.process.value,
                plateSettingKeys = plateSettings.keys(),
                plateSettingValues = plateSettings.values(),
            )
        }

    override suspend fun edit(action: LayerHeightEdit, z: Double, strength: Double, bandWidth: Double) =
        layerEditing { NativeBindings.editLayerHeights(action.ordinal.toLong(), z, strength, bandWidth) }

    override suspend fun adaptive(quality: Double) = layerEditing { NativeBindings.adaptiveLayerHeights(quality) }

    override suspend fun smooth(radius: Int, keepMin: Boolean) = layerEditing { NativeBindings.smoothLayerHeights(radius, keepMin) }

    override suspend fun reset() = layerEditing { NativeBindings.resetLayerHeights() }

    override suspend fun accept() = layerEditing { NativeBindings.acceptLayerHeights() }

    override suspend fun end() = withContext(Dispatchers.IO) { NativeBindings.endLayerEditing() }

    override suspend fun beginMeasure(plate: List<PlacedModel>, volumes: List<MeasuredVolume>, profiles: SlicingProfileSelection, assemblyView: Boolean): MeasureOutcome =
        withContext(Dispatchers.IO) {
            val engineStatus = status()
            if (!engineStatus.ready) return@withContext MeasureOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
            NativeBindings.beginMeasure(
                plate = nativePlate(plate),
                selection = volumes.flatMap { listOf(it.objectIndex, it.instanceIndex, it.volumeIndex ?: -1) }.toIntArray(),
                printerProfile = profiles.printer.value,
                filamentProfile = profiles.filament.value,
                filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
                processProfile = profiles.process.value,
                assemblyView = assemblyView,
            ).toMeasureOutcome()
        }

    override suspend fun hoverMeasure(ray: MeasureRay): MeasureHoverOutcome = withContext(Dispatchers.IO) {
        NativeBindings.hoverMeasure(ray.origin.values(), ray.direction.values(), ray.pointSelection, ray.onlySelectPlane, ray.sphereRadius, ray.assemblyModeValue())
            .toMeasureHoverOutcome()
    }

    override suspend fun selectMeasure(ray: MeasureRay): MeasureOutcome = withContext(Dispatchers.IO) {
        NativeBindings.selectMeasure(ray.origin.values(), ray.direction.values(), ray.pointSelection, ray.onlySelectPlane, ray.sphereRadius, ray.assemblyModeValue())
            .toMeasureOutcome()
    }

    override suspend fun resetMeasure(reset: MeasureReset): MeasureOutcome = withContext(Dispatchers.IO) {
        NativeBindings.resetMeasure(
            when (reset) {
                MeasureReset.ALL -> 0
                MeasureReset.FIRST -> 1
                MeasureReset.SECOND -> 2
            },
        ).toMeasureOutcome()
    }

    override suspend fun scaleMeasure(plate: List<PlacedModel>, ratio: Double, profiles: SlicingProfileSelection, prefix: ScenePath): MeasureEditOutcome =
        measureEdit {
            NativeBindings.scaleMeasure(
                plate = nativePlate(plate),
                ratio = ratio,
                printerProfile = profiles.printer.value,
                filamentProfile = profiles.filament.value,
                filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
                processProfile = profiles.process.value,
                outputPrefix = prefix.value,
            )
        }

    override suspend fun assembleMeasure(
        plate: List<PlacedModel>,
        action: AssemblyAction,
        values: List<Double>,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): MeasureEditOutcome = measureEdit {
        NativeBindings.assembleMeasure(
            plate = nativePlate(plate),
            action = action.ordinal.toLong(),
            values = values.toDoubleArray(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        )
    }

    private suspend fun measureEdit(call: () -> NativeMeasureEdit): MeasureEditOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) return@withContext MeasureEditOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        val edited = call()
        when (val measured = edited.measure.toMeasureOutcome()) {
            is MeasureOutcome.Failure -> MeasureEditOutcome.Failure(measured.message)
            is MeasureOutcome.Success -> MeasureEditOutcome.Success(MeasureEdit(measured.measurement, edited.edit.toOutcome(), edited.objectIndexes.toList()))
        }
    }

    override suspend fun endMeasure() = withContext(Dispatchers.IO) { NativeBindings.endMeasure() }

    override suspend fun beginBrimEars(plate: List<PlacedModel>, index: Int, instance: Int, profiles: SlicingProfileSelection): BrimEarsOutcome =
        withContext(Dispatchers.IO) {
            val engineStatus = status()
            if (!engineStatus.ready) return@withContext BrimEarsOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
            val ears = NativeBindings.beginBrimEars(
                plate = nativePlate(plate),
                objectIndex = index,
                instanceIndex = instance,
                printerProfile = profiles.printer.value,
                filamentProfile = profiles.filament.value,
                filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
                processProfile = profiles.process.value,
            )
            if (ears.status != NativeSceneStatus.SUCCESS) {
                BrimEarsOutcome.Failure(ears.message.ifBlank { "OrcaSlicer could not open the brim ears" })
            } else {
                BrimEarsOutcome.Success(BrimEarsSetup(ears.detectionRadiusMax, ears.defaultHeadRadius, ears.painted))
            }
        }

    override suspend fun hitBrimEars(origin: Vector3, direction: Vector3, clipping: ClippingPlane?): BrimEarHit? = withContext(Dispatchers.IO) {
        NativeBindings.hitBrimEars(origin.values(), direction.values(), clipping.values()).takeIf { it.size >= 6 }?.let { values ->
            BrimEarHit(Vector3(values[0], values[1], values[2]), Vector3(values[3], values[4], values[5]))
        }
    }

    override suspend fun generateBrimEars(points: List<BrimPoint>, maxAngle: Double, detectionRadius: Double, headRadius: Double): List<BrimPoint> =
        withContext(Dispatchers.IO) {
            BrimPoint.of(NativeBindings.generateBrimEars(with(BrimPoint) { points.values() }, maxAngle, detectionRadius, headRadius))
        }

    override suspend fun checkBrimEars(points: List<BrimPoint>): List<Int> = withContext(Dispatchers.IO) {
        NativeBindings.checkBrimEars(with(BrimPoint) { points.values() }).toList()
    }

    override suspend fun endBrimEars() = withContext(Dispatchers.IO) { NativeBindings.endBrimEars() }

    override suspend fun textureDisplacement(plateObject: PlacedModel, profiles: SlicingProfileSelection, prefix: ScenePath): TextureDisplacementOutcome =
        withContext(Dispatchers.IO) {
            val engineStatus = status()
            if (!engineStatus.ready) return@withContext TextureDisplacementOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
            NativeBindings.textureDisplacement(
                plateObject = nativePlate(listOf(plateObject)),
                printerProfile = profiles.printer.value,
                filamentProfile = profiles.filament.value,
                filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
                processProfile = profiles.process.value,
                outputPrefix = prefix.value,
            ).toOutcome()
        }

    override suspend fun editTextureDisplacement(
        plateObject: PlacedModel,
        edit: TextureLayerEdit,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): TextureDisplacementOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) return@withContext TextureDisplacementOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        NativeBindings.editTextureDisplacement(
            plateObject = nativePlate(listOf(plateObject)),
            edit = edit.toNative(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        ).toOutcome()
    }

    override suspend fun previewTextureDisplacement(
        plateObject: PlacedModel,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
        progress: (percent: Int) -> Unit,
        job: TextureJob,
    ): TextureDisplacementPreviewOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) return@withContext TextureDisplacementPreviewOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        val preview = NativeBindings.previewTextureDisplacement(
            plateObject = nativePlate(listOf(plateObject)),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
            progressListener = { percent, _ ->
                progress(percent)
                true
            },
            job = job.toNative(),
        )
        when {
            preview.status != NativeSceneStatus.SUCCESS ->
                TextureDisplacementPreviewOutcome.Failure(preview.message.ifBlank { "OrcaSlicer could not preview the texture displacement" })
            preview.cancelled -> TextureDisplacementPreviewOutcome.Cancelled
            else -> TextureDisplacementPreviewOutcome.Success(
                meshes = preview.meshes.map(::ScenePath),
                volumes = preview.volumes.toList(),
                triangles = preview.triangles,
                image = preview.image.takeIf(String::isNotEmpty)?.let(::ScenePath),
                colors = preview.colorMeshes.indices.map { index ->
                    TexturePreviewColor(preview.colorVolumes[index], ScenePath(preview.colorMeshes[index]), preview.colorValues[index])
                },
            )
        }
    }

    override suspend fun bakeTextureDisplacement(
        plate: List<PlacedModel>,
        index: Int,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
        progress: (percent: Int) -> Unit,
        job: TextureJob,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        NativeBindings.bakeTextureDisplacement(
            plate = nativePlate(plate),
            objectIndex = index,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
            progressListener = { percent, _ ->
                progress(percent)
                true
            },
            job = job.toNative(),
        ).toOutcome()
    }

    override fun cancelTextureDisplacement() = NativeBindings.cancelTextureDisplacement()

    override suspend fun textureLibrary(): List<TextureLibraryEntry> = whenReady({ emptyList() }) {
        NativeBindings.textureLibrary().map { it.toEntry() }
    }

    override suspend fun importTexture(source: String, name: String): TextureImportOutcome = whenReady(TextureImportOutcome::Failure) {
        val imported = NativeBindings.importTextureToLibrary(source, name)
        if (imported.error.isNotEmpty() || imported.entry.path.isEmpty()) {
            TextureImportOutcome.Failure(imported.error.ifBlank { "Failed to save the imported texture." })
        } else {
            TextureImportOutcome.Success(imported.entry.toEntry())
        }
    }

    override suspend fun removeUserTexture(path: String): String? = whenReady({ it }) {
        NativeBindings.removeUserTexture(path)?.ifBlank { "Could not remove the texture." }
    }

    /** TextureDisplacementState in orca_engine_adapter.hpp. */
    private fun NativeTextureDisplacementState.toOutcome(): TextureDisplacementOutcome =
        if (status != NativeSceneStatus.SUCCESS) {
            TextureDisplacementOutcome.Failure(message.ifBlank { "OrcaSlicer could not read the texture displacement" })
        } else {
            TextureDisplacementOutcome.Success(
                TextureDisplacementState(
                    layers = layers.map { layer ->
                        TextureLayerState(
                            settings = layer.settings.toSettings(),
                            image = layer.image.takeIf(String::isNotEmpty)?.let(::ScenePath),
                            painted = layer.painted,
                            hasColor = layer.hasColor,
                            anchor = layer.anchor.toTextureAnchor(),
                            aspect = layer.aspect,
                        )
                    },
                    refineMm = refineMm,
                    budgetK = budgetK,
                    recommendedRefineMm = recommendedRefineMm,
                    recommendedBudgetK = recommendedBudgetK,
                    baseTriangles = baseTriangles,
                    facets = PaintedFacets(facets),
                    partFacets = partFacets.map(::PaintedFacets),
                    options = options.toOptions(),
                    meanEdgeMm = meanEdgeMm,
                    paintedAreaMm2 = paintedAreaMm2,
                    hasModelUv = hasModelUv,
                    notices = notices.map { it.toDialog() },
                    colors = colors,
                    printableColors = printableColors,
                    colorFilaments = colorFilaments,
                    maxMixes = maxMixes,
                    ownerVolume = ownerVolume,
                    handleHalf = handleHalf,
                ),
            )
        }

    private fun TextureLayerEdit.toNative(): NativeTextureLayerEdit = when (this) {
        is TextureLayerEdit.Add -> NativeTextureLayerEdit(NativeTextureLayerEdit.ADD, texture = texture.orEmpty())
        is TextureLayerEdit.Remove -> NativeTextureLayerEdit(NativeTextureLayerEdit.REMOVE, slot = slot)
        is TextureLayerEdit.Swap -> NativeTextureLayerEdit(NativeTextureLayerEdit.SWAP, slot = slot, otherSlot = otherSlot)
        is TextureLayerEdit.SetTexture -> NativeTextureLayerEdit(NativeTextureLayerEdit.SET_TEXTURE, slot = slot, texture = texture)
        is TextureLayerEdit.SetSettings ->
            NativeTextureLayerEdit(NativeTextureLayerEdit.SET_SETTINGS, slot = settings.slot, settings = settings.toNative())
        is TextureLayerEdit.SetQuality -> NativeTextureLayerEdit(NativeTextureLayerEdit.SET_QUALITY, refineMm = refineMm, budgetK = budgetK)
        is TextureLayerEdit.SetOptions -> NativeTextureLayerEdit(NativeTextureLayerEdit.SET_OPTIONS, options = options.toNative())
        is TextureLayerEdit.SelectWholeModel -> NativeTextureLayerEdit(NativeTextureLayerEdit.SELECT_WHOLE_MODEL, slot = slot)
        is TextureLayerEdit.ProjectView -> NativeTextureLayerEdit(
            NativeTextureLayerEdit.PROJECT_VIEW,
            slot = slot,
            settings = settings?.toNative(),
            viewMatrix = camera.view.toDoubleArray(),
            projectionMatrix = camera.projection.toDoubleArray(),
            viewport = camera.viewport.toDoubleArray(),
            frameRect = frameRect?.toDoubleArray() ?: DoubleArray(0),
            capture = capture,
            visibleOnly = visibleOnly,
            frame = frameRect != null,
            instance = instance,
        )
        is TextureLayerEdit.AdjustImage -> NativeTextureLayerEdit(NativeTextureLayerEdit.ADJUST_IMAGE, slot = slot, adjust = adjust.toNative())
        is TextureLayerEdit.Move -> NativeTextureLayerEdit(NativeTextureLayerEdit.MOVE, slot = slot, otherSlot = to)
        is TextureLayerEdit.Uv -> NativeTextureLayerEdit(
            NativeTextureLayerEdit.UV,
            slot = slot,
            instance = instance,
            uvCommand = command.ordinal.toLong(),
            uvIsland = island,
            uvSelection = selection.toIntArray(),
            uvOffsetU = offsetU,
            uvOffsetV = offsetV,
            uvRotation = rotation,
            uvScale = scale,
            uvVertices = vertices.toIntArray(),
            uvVertexUvs = vertexUvs.toDoubleArray(),
            uvValue = value,
            uvRay = ray?.toNative() ?: DoubleArray(0),
            uvAnchor = anchor,
        )
    }

    private suspend fun layerEditing(call: () -> NativeLayerEditing): LayerEditingOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) return@withContext LayerEditingOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        val result = call()
        if (result.status != NativeSceneStatus.SUCCESS) {
            LayerEditingOutcome.Failure(result.message.ifBlank { "OrcaSlicer could not edit the layer heights" })
        } else {
            LayerEditingOutcome.Success(
                LayerEditing(
                    profile = result.profile.toList(),
                    layers = result.layers.toList(),
                    objectMaxZ = result.objectMaxZ,
                    layerHeight = result.layerHeight,
                    minLayerHeight = result.minLayerHeight,
                    maxLayerHeight = result.maxLayerHeight,
                    objectPrintZHeight = result.objectPrintZHeight,
                    fixed = result.fixed,
                ),
            )
        }
    }

    override suspend fun saveProject(
        path: ScenePath,
        plate: List<PlacedModel>,
        profiles: SlicingProfileSelection,
        plates: List<ProjectPlate>,
        projectInfo: ScenePath?,
        currentPlate: Int,
        sliced: SlicedPlates,
    ): ProjectSaveOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ProjectSaveOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        val (saveStatus, message) = NativeBindings.saveProject(
            path = path.value,
            plate = nativePlate(plate),
            plates = plates.map { it.toNative() }.toTypedArray(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            projectInfo = projectInfo?.value.orEmpty(),
            currentPlate = currentPlate,
            sliced = sliced.ordinal.toLong(),
        )
        if (saveStatus.toLong() == NativeSceneStatus.SUCCESS) {
            ProjectSaveOutcome.Success
        } else {
            ProjectSaveOutcome.Failure(message.ifBlank { "OrcaSlicer could not save the project" })
        }
    }

    override suspend fun exportMesh(
        plate: List<PlacedModel>,
        index: Int,
        format: MeshFormat,
        profiles: SlicingProfileSelection,
        path: ScenePath,
    ): MeshExportOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext MeshExportOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        val (exportStatus, message, warning) = NativeBindings.exportObjectMesh(
            plate = nativePlate(plate),
            objectIndex = index,
            format = format.ordinal.toLong(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            path = path.value,
        )
        if (exportStatus.toLong() != NativeSceneStatus.SUCCESS) {
            MeshExportOutcome.Failure(message.ifBlank { "OrcaSlicer could not export the object" })
        } else {
            MeshExportOutcome.Success(warning.ifBlank { null })
        }
    }

    override suspend fun exportMeshes(
        plate: List<PlacedModel>,
        copies: List<SelectedCopy>,
        multi: Boolean,
        format: MeshFormat,
        profiles: SlicingProfileSelection,
        path: ScenePath,
    ): MeshExportOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext MeshExportOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        val answer = NativeBindings.exportMeshes(
            plate = nativePlate(plate),
            objects = copies.map(SelectedCopy::objectIndex).toIntArray(),
            instances = copies.map(SelectedCopy::instanceIndex).toIntArray(),
            multi = multi,
            format = format.ordinal.toLong(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            path = path.value,
        )
        if (answer[0].toLong() != NativeSceneStatus.SUCCESS) {
            MeshExportOutcome.Failure(answer[1].ifBlank { "OrcaSlicer could not export the objects" })
        } else {
            val files = (3 until answer.size - 1 step 2).map { ExportedMesh(answer[it], ScenePath(answer[it + 1])) }
            MeshExportOutcome.Success(answer[2].ifBlank { null }, files)
        }
    }

    override suspend fun simplifyVolume(
        plate: List<PlacedModel>,
        index: Int,
        volume: Int,
        config: SimplifyConfig,
        profiles: SlicingProfileSelection,
        path: ScenePath,
    ): SimplifyOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext SimplifyOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        val (simplifyStatus, message, triangles, original) = NativeBindings.simplifyVolume(
            plate = nativePlate(plate),
            objectIndex = index,
            volume = volume,
            useCount = config.useCount,
            wantedCount = config.wantedCount,
            decimateRatio = config.decimateRatio,
            maxError = config.maxError,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            path = path.value,
        )
        if (simplifyStatus.toLong() != NativeSceneStatus.SUCCESS) {
            SimplifyOutcome.Failure(message.ifBlank { "OrcaSlicer could not simplify the model" })
        } else {
            SimplifyOutcome.Success(triangles.toLong(), original.toLong())
        }
    }

    override suspend fun setVolumeType(
        plate: List<PlacedModel>,
        index: Int,
        volume: Int,
        type: VolumeType,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.setVolumeType(
            plate = nativePlate(plate),
            objectIndex = index,
            volume = volume,
            type = type.ordinal.toLong(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        ).toOutcome()
    }

    override suspend fun applySimplify(
        plate: List<PlacedModel>,
        index: Int,
        volume: Int,
        config: SimplifyConfig,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.applySimplify(
            plate = nativePlate(plate),
            objectIndex = index,
            volume = volume,
            useCount = config.useCount,
            wantedCount = config.wantedCount,
            decimateRatio = config.decimateRatio,
            maxError = config.maxError,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        ).toOutcome()
    }

    override suspend fun replaceVolume(
        plate: List<PlacedModel>,
        index: Int,
        volume: Int,
        source: ModelPath,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
        stepMesh: StepMeshOptions?,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.replaceVolume(
            plate = nativePlate(plate),
            objectIndex = index,
            volume = volume,
            sourcePath = source.value,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
            stepChosen = stepMesh != null,
            stepLinear = stepMesh?.linearDeflection ?: 0.0,
            stepAngle = stepMesh?.angleDeflection ?: 0.0,
            stepSplit = stepMesh?.splitCompound ?: false,
        ).toOutcome()
    }

    override suspend fun placeVolume(
        plate: List<PlacedModel>,
        index: Int,
        volume: Int,
        matrix: Transform3,
        manipulation: VolumeManipulation,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
        inAssembly: Boolean,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.placeVolume(
            plate = nativePlate(plate),
            objectIndex = index,
            volume = volume,
            matrix = matrix.columns.toDoubleArray(),
            // Manipulation::move, rotate and scale of orca_engine_adapter.hpp.
            manipulation = manipulation.ordinal.toLong(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
            inAssembly = inAssembly,
        ).toOutcome()
    }

    override suspend fun meshBoolean(
        plate: List<PlacedModel>,
        index: Int,
        source: Int,
        tool: Int,
        operation: MeshBooleanOperation,
        deleteInput: Boolean,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.meshBoolean(
            plate = nativePlate(plate),
            objectIndex = index,
            source = source,
            tool = tool,
            operation = operation.ordinal.toLong(),
            deleteInput = deleteInput,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        ).toOutcome()
    }

    override suspend fun moveVolume(
        plate: List<PlacedModel>,
        index: Int,
        from: Int,
        to: Int,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.moveVolume(
            plate = nativePlate(plate),
            objectIndex = index,
            from = from,
            to = to,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        ).toOutcome()
    }

    override suspend fun reloadVolumes(
        plate: List<PlacedModel>,
        index: Int,
        volumes: List<Int>,
        source: ModelPath,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.reloadVolumes(
            plate = nativePlate(plate),
            objectIndex = index,
            volumes = volumes.toIntArray(),
            sourcePath = source.value,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        ).toOutcome()
    }

    override suspend fun loadVolume(
        plate: List<PlacedModel>,
        index: Int,
        source: ModelPath,
        name: String,
        type: VolumeType,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
        stepMesh: StepMeshOptions?,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.loadVolume(
            plate = nativePlate(plate),
            objectIndex = index,
            sourcePath = source.value,
            name = name,
            type = type.ordinal.toLong(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
            stepChosen = stepMesh != null,
            stepLinear = stepMesh?.linearDeflection ?: 0.0,
            stepAngle = stepMesh?.angleDeflection ?: 0.0,
            stepSplit = stepMesh?.splitCompound ?: false,
        ).toOutcome()
    }

    override suspend fun stepTriangleCount(source: ModelPath, linearDeflection: Double, angleDeflection: Double): Long =
        withContext(Dispatchers.IO) { NativeBindings.stepTriangleCount(source.value, linearDeflection, angleDeflection) }

    // Not on the IO dispatcher's queue behind the count it stops.
    override suspend fun stopStepTriangleCount() = NativeBindings.stopStepTriangleCount()

    override suspend fun releaseStepFile() = withContext(Dispatchers.IO) { NativeBindings.releaseStepFile() }

    override suspend fun texturePainting(
        source: ModelPath,
        request: TexturePaintingRequest,
        prefix: ScenePath,
        progress: (percent: Int) -> Unit,
    ): TexturePaintingOutcome = withContext(Dispatchers.IO) {
        val painting = NativeBindings.texturePainting(
            path = source.value,
            colorCount = request.colorCount,
            smooth = request.smooth,
            repair = request.repair.ordinal.toLong(),
            outputPrefix = prefix.value,
            progressListener = { percent, _ ->
                progress(percent)
                true
            },
        )
        when {
            painting.cancelled -> TexturePaintingOutcome.Cancelled
            painting.repairRequired -> TexturePaintingOutcome.RepairRequired
            !painting.ok -> TexturePaintingOutcome.Failed
            else -> TexturePaintingOutcome.Painted(painting.clusterColors.toList(), ScenePath(painting.paintedMesh), ScenePath(painting.paintedColors))
        }
    }

    override fun cancelTexturePainting() = NativeBindings.cancelTexturePainting()

    override suspend fun releaseTextures() = withContext(Dispatchers.IO) { NativeBindings.releaseTextures() }

    override suspend fun addPrimitive(
        plate: List<PlacedModel>,
        shape: String,
        name: String,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
        size: List<Double>,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.addPrimitive(
            plate = nativePlate(plate),
            shape = shape,
            size = size.toDoubleArray(),
            name = name,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        ).toOutcome()
    }

    override suspend fun prepareCalibration(
        params: CalibrationParams,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.prepareCalibration(
            calibration = params.toNative(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        ).toOutcome()
    }

    override suspend fun describeCalibrationPrinter(profiles: SlicingProfileSelection): CalibrationPrinterOutcome =
        withContext(Dispatchers.IO) {
            val engineStatus = status()
            if (!engineStatus.ready) {
                return@withContext CalibrationPrinterOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
            }
            val printer = NativeBindings.describeCalibrationPrinter(
                printerProfile = profiles.printer.value,
                filamentProfile = profiles.filament.value,
                filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
                processProfile = profiles.process.value,
            )
            if (printer.status != NativeSceneStatus.SUCCESS) {
                CalibrationPrinterOutcome.Failure(printer.message)
            } else {
                CalibrationPrinterOutcome.Success(
                    CalibrationPrinter(
                        printer.gcodeFlavor,
                        printer.junctionDeviation,
                        printer.shaperTypes.toList(),
                        beltPrinter = printer.beltPrinter,
                        beltTilted = printer.beltTilted,
                        beltTempTowers = printer.beltTempTowers.toList().chunked(2) { it[0] to it[1] },
                    ),
                )
            }
        }

    override suspend fun prepareFlowRateCalibration(
        test: FlowRateCalibration,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.prepareFlowRateCalibration(
            linear = test.linear,
            pass = test.pass,
            topSurfacePattern = test.topSurfacePattern,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        ).toOutcome()
    }

    /** CalibrationParams in orca_engine_adapter.hpp. */
    private fun CalibrationParams.toNative() = NativeCalibration(
        mode = mode.ordinal.toLong(),
        extruderId = extruderId,
        start = start,
        end = end,
        step = step,
        printNumbers = printNumbers,
        freqStartX = freqStartX,
        freqEndX = freqEndX,
        freqStartY = freqStartY,
        freqEndY = freqEndY,
        testModel = testModel,
        shaperType = shaperType,
        accelerations = accelerations.toDoubleArray(),
        speeds = speeds.toDoubleArray(),
        vfaLayerHeight = vfaLayerHeight,
        nozzleBasedResize = nozzleBasedResize,
    )

    override suspend fun handyModel(file: String): ModelPath? = withContext(Dispatchers.IO) {
        // resources/handy_models, which the app packs with the profiles.
        File(OrcaAssets.materialize(applicationContext).resources, "$HANDY_MODELS/$file")
            .takeIf { it.isFile && it.parentFile?.name == HANDY_MODELS }
            ?.let { ModelPath(it.absolutePath) }
    }

    override suspend fun pasteVolumes(
        plate: List<PlacedModel>,
        index: Int,
        instance: Int,
        source: PlacedModel,
        volumes: List<Int>,
        sameInputFile: Boolean,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.pasteVolumes(
            plate = nativePlate(plate),
            objectIndex = index,
            instance = instance,
            source = nativePlate(listOf(source)),
            volumes = volumes.toIntArray(),
            sameInputFile = sameInputFile,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        ).toOutcome()
    }

    override suspend fun copy(
        plate: List<PlacedModel>,
        sources: List<PlacedModel>,
        count: Int,
        placement: CopyPlacement,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): ModelLoadOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelLoadOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.copyObjects(
            plate = nativePlate(plate),
            sources = nativePlate(sources),
            count = count,
            placement = placement.ordinal.toLong(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            outputPrefix = prefix.value,
        ).toOutcome()
    }

    override suspend fun place(
        plateObject: PlacedModel,
        profiles: SlicingProfileSelection,
        previous: Transform3,
        placement: Transform3,
        autoDrop: Boolean,
        manipulation: Manipulation,
        instance: Int,
    ): ModelInspectionOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelInspectionOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        val placed = NativeBindings.placeInstance(
            plateObject = nativePlate(listOf(plateObject)),
            instance = instance,
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            previousPlacement = previous.columns.toDoubleArray(),
            placement = placement.columns.toDoubleArray(),
            autoDrop = autoDrop,
            manipulation = when (manipulation) {
                Manipulation.Move -> 0L
                Manipulation.Rotate -> 1L
                Manipulation.Scale -> 2L
                Manipulation.ResetRotation -> 3L
                is Manipulation.LayOnFace -> 4L
                Manipulation.EnsureOnBed -> 5L
                is Manipulation.Mirror -> 6L + manipulation.axis.ordinal
                Manipulation.Center -> 9L
                Manipulation.Drop -> 10L
                Manipulation.ObjectChanged -> 11L
            },
            faceNormal = (manipulation as? Manipulation.LayOnFace)?.normal?.let { doubleArrayOf(it.x, it.y, it.z) },
        )
        when (val outcome = placed.inspection.toOutcome(plateObject.mesh)) {
            is ModelInspectionOutcome.Failure -> outcome
            is ModelInspectionOutcome.Success -> outcome.copy(
                synchronized = placed.synchronizedIndexes.indices.associate { placed.synchronizedIndexes[it] to placed.synchronized[it].toInspection(plateObject.mesh) },
            )
        }
    }

    override suspend fun describeWipeTower(
        plate: List<PlacedModel>,
        profiles: SlicingProfileSelection,
        plateSettings: ModelSettings,
    ): WipeTowerOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext WipeTowerOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        val tower = NativeBindings.describeWipeTower(
            plate = nativePlate(plate),
            plateSettingKeys = plateSettings.keys(),
            plateSettingValues = plateSettings.values(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
        )
        if (tower.status != NativeSliceResult.SUCCESS) {
            return@withContext WipeTowerOutcome.Failure(tower.message)
        }
        WipeTowerOutcome.Success(
            WipeTower(
                shown = tower.shown,
                x = tower.x,
                y = tower.y,
                width = tower.width,
                depth = tower.depth,
                height = tower.height,
                rotation = tower.rotation,
                brimWidth = tower.brimWidth,
                filaments = tower.filaments.map { it.toInt() },
                primeTower = tower.primeTower,
                flushInto = buildSet {
                    if (tower.flushIntoInfill) add(FlushOption.INFILL)
                    if (tower.flushIntoObjects) add(FlushOption.OBJECTS)
                    if (tower.flushIntoSupport) add(FlushOption.SUPPORT)
                },
            ),
        )
    }

    override suspend fun ensureBeltPurgeTower(
        plate: List<PlacedModel>,
        profiles: SlicingProfileSelection,
        plateSettings: ModelSettings,
        signatures: List<Long>,
        prefix: ScenePath,
    ): BeltPurgeTowerOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext BeltPurgeTowerOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        val towers = NativeBindings.ensureBeltPurgeTower(
            plate = nativePlate(plate),
            plateSettingKeys = plateSettings.keys(),
            plateSettingValues = plateSettings.values(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            signatures = signatures.toLongArray(),
            outputPrefix = prefix.value,
        )
        if (towers.status != NativeSliceResult.SUCCESS) {
            return@withContext BeltPurgeTowerOutcome.Failure(towers.message)
        }
        when (val added = towers.added.toOutcome()) {
            is ModelLoadOutcome.Success -> BeltPurgeTowerOutcome.Success(towers.removed.toList(), added.objects, towers.signatures.toList())
            else -> BeltPurgeTowerOutcome.Failure(towers.message)
        }
    }

    override suspend fun describeFlushVolumes(
        plate: List<PlacedModel>,
        profiles: SlicingProfileSelection,
        plateSettings: ModelSettings,
    ): FlushVolumesOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext FlushVolumesOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        val volumes = NativeBindings.describeFlushVolumes(
            plate = nativePlate(plate),
            plateSettingKeys = plateSettings.keys(),
            plateSettingValues = plateSettings.values(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
        )
        volumes.toOutcome()
    }

    override suspend fun updateFlushVolumes(
        plate: List<PlacedModel>,
        profiles: SlicingProfileSelection,
        plateSettings: ModelSettings,
        change: FlushVolumesChange,
        index: Int,
    ): FlushVolumesOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext FlushVolumesOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.updateFlushVolumes(
            plate = nativePlate(plate),
            plateSettingKeys = plateSettings.keys(),
            plateSettingValues = plateSettings.values(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            change = change.ordinal.toLong(),
            index = index.toLong(),
        ).toOutcome()
    }

    /** FlushVolumes and FlushVolumesUpdate in orca_engine_adapter.hpp. */
    private fun NativeFlushVolumes.toOutcome(): FlushVolumesOutcome {
        if (status != NativeSliceResult.SUCCESS) {
            return FlushVolumesOutcome.Failure(message)
        }
        return FlushVolumesOutcome.Success(
            FlushVolumes(
                filaments = filaments.toInt(),
                nozzles = nozzles.toInt(),
                matrix = matrix.toList(),
                automatic = automatic.toList(),
                multipliers = multipliers.toList(),
                modified = modified,
            ),
            updated = updated,
        )
    }

    override suspend fun paintedColors(plateObject: PlacedModel, profiles: SlicingProfileSelection, meshPrefix: ScenePath): PaintingOutcome =
        withContext(Dispatchers.IO) {
            val engineStatus = status()
            if (!engineStatus.ready) {
                return@withContext PaintingOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
            }
            painting(
                NativeBindings.paintedColors(
                    plateObject = nativePlate(listOf(plateObject)),
                    printerProfile = profiles.printer.value,
                    filamentProfile = profiles.filament.value,
                    filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
                    processProfile = profiles.process.value,
                    meshPrefix = meshPrefix.value,
                ),
            )
        }

    override suspend fun shiftPaintedFilaments(
        plateObject: PlacedModel,
        firstFilament: Int,
        profiles: SlicingProfileSelection,
        outputPrefix: ScenePath,
    ): PaintingOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext PaintingOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        painting(
            NativeBindings.shiftPaintedFilaments(
                plateObject = nativePlate(listOf(plateObject)),
                firstFilament = firstFilament,
                printerProfile = profiles.printer.value,
                filamentProfile = profiles.filament.value,
                filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
                processProfile = profiles.process.value,
                outputPrefix = outputPrefix.value,
            ),
        )
    }

    override suspend fun renumberPaintedFilaments(
        plateObject: PlacedModel,
        filamentCount: Int,
        deletedFilament: Int,
        replaceFilament: Int,
        profiles: SlicingProfileSelection,
        outputPrefix: ScenePath,
    ): PaintingOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext PaintingOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        painting(
            NativeBindings.renumberPaintedFilaments(
                plateObject = nativePlate(listOf(plateObject)),
                filamentCount = filamentCount,
                deletedFilament = deletedFilament,
                replaceFilament = replaceFilament,
                printerProfile = profiles.printer.value,
                filamentProfile = profiles.filament.value,
                filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
                processProfile = profiles.process.value,
                outputPrefix = outputPrefix.value,
            ),
        )
    }

    override suspend fun beginPainting(
        plateObject: PlacedModel,
        kind: PaintKind,
        profiles: SlicingProfileSelection,
        meshPrefix: ScenePath,
        placement: PaintPlacement,
    ): PaintingOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext PaintingOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        painting(
            NativeBindings.beginPainting(
                plateObject = nativePlate(listOf(plateObject)),
                kind = kind.ordinal.toLong(),
                printerProfile = profiles.printer.value,
                filamentProfile = profiles.filament.value,
                filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
                processProfile = profiles.process.value,
                meshPrefix = meshPrefix.value,
                instance = placement.instance,
                assemblyView = placement.assemblyView,
                explosionRatio = placement.explosionRatio,
                textureSlot = placement.textureSlot,
            ),
        )
    }

    override suspend fun assemblySection(
        plate: List<PlacedModel>,
        profiles: SlicingProfileSelection,
        normal: Vector3,
        offset: Double,
        explosionRatio: Double,
        meshPath: ScenePath,
    ): ScenePath? = withContext(Dispatchers.IO) {
        if (!status().ready) return@withContext null
        NativeBindings.assemblySection(
            plate = nativePlate(plate),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            plane = doubleArrayOf(normal.x, normal.y, normal.z, offset),
            explosionRatio = explosionRatio,
            meshPath = meshPath.value,
        ).takeIf { it.isNotEmpty() }?.let(::ScenePath)
    }

    override suspend fun fuzzySkinDisabled(plateObject: PlacedModel, profiles: SlicingProfileSelection): Boolean = withContext(Dispatchers.IO) {
        status().ready &&
            NativeBindings.fuzzySkinDisabled(
                plateObject = nativePlate(listOf(plateObject)),
                printerProfile = profiles.printer.value,
                filamentProfile = profiles.filament.value,
                filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
                processProfile = profiles.process.value,
            )
    }

    override suspend fun paint(stroke: PaintStroke, meshPrefix: ScenePath): PaintingOutcome = withContext(Dispatchers.IO) {
        painting(
            NativeBindings.paintStroke(
                origin = doubleArrayOf(stroke.origin.x, stroke.origin.y, stroke.origin.z),
                direction = doubleArrayOf(stroke.direction.x, stroke.direction.y, stroke.direction.z),
                path = stroke.pathValues(),
                state = stroke.state,
                radius = stroke.radius,
                tool = stroke.tool.ordinal.toLong(),
                angle = stroke.angle,
                overhangAngle = stroke.overhangAngle,
                starts = stroke.startsStroke,
                cursorHeight = stroke.cursorHeight,
                clippingPlane = stroke.clipping.values(),
                sinkingLimit = stroke.sinkingLimit,
                meshPrefix = meshPrefix.value,
            ),
        )
    }

    override suspend fun paintingSection(
        plateObject: PlacedModel,
        profiles: SlicingProfileSelection,
        placement: Transform3,
        plane: ClippingPlane,
        meshPath: ScenePath,
    ): ScenePath? = withContext(Dispatchers.IO) {
        if (!status().ready) return@withContext null
        NativeBindings.paintingSection(
            plateObject = nativePlate(listOf(plateObject)),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            placement = placement.columns.toDoubleArray(),
            plane = plane.values(),
            meshPath = meshPath.value,
        ).takeIf { it.isNotEmpty() }?.let(::ScenePath)
    }

    override suspend fun sectionViewCut(
        plate: List<PlacedModel>,
        profiles: SlicingProfileSelection,
        plane: ClippingPlane,
        meshPath: ScenePath,
    ): ScenePath? = withContext(Dispatchers.IO) {
        if (!status().ready) return@withContext null
        NativeBindings.sectionViewCut(
            plate = nativePlate(plate),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            plane = plane.values(),
            meshPath = meshPath.value,
        ).takeIf { it.isNotEmpty() }?.let(::ScenePath)
    }

    override suspend fun undoPainting(meshPrefix: ScenePath): PaintingOutcome = withContext(Dispatchers.IO) {
        painting(NativeBindings.undoPainting(meshPrefix.value))
    }

    override suspend fun redoPainting(meshPrefix: ScenePath): PaintingOutcome = withContext(Dispatchers.IO) {
        painting(NativeBindings.redoPainting(meshPrefix.value))
    }

    override suspend fun clearPainting(meshPrefix: ScenePath): PaintingOutcome = withContext(Dispatchers.IO) {
        painting(NativeBindings.clearPainting(meshPrefix.value))
    }

    override suspend fun remapPainting(remap: List<Int>, meshPrefix: ScenePath): PaintingOutcome = withContext(Dispatchers.IO) {
        painting(NativeBindings.remapPainting(remap.toIntArray(), meshPrefix.value))
    }

    override suspend fun setGapFill(gapArea: Double?, meshPrefix: ScenePath): PaintingOutcome = withContext(Dispatchers.IO) {
        painting(NativeBindings.setGapFill(gapArea ?: -1.0, meshPrefix.value))
    }

    override suspend fun fillGaps(meshPrefix: ScenePath): PaintingOutcome = withContext(Dispatchers.IO) {
        painting(NativeBindings.fillGaps(meshPrefix.value))
    }

    override suspend fun endPainting(): PaintingOutcome = withContext(Dispatchers.IO) {
        painting(NativeBindings.endPainting())
    }

    private fun painting(state: NativePainting): PaintingOutcome = if (state.status != NativeSliceResult.SUCCESS) {
        PaintingOutcome.Failure(state.message)
    } else {
        PaintingOutcome.Success(
            PaintedSurface(
                hit = state.hit,
                states = state.states.map { it.toInt() },
                meshes = state.meshes.map(::ScenePath),
                volumes = state.volumes.toList(),
                facets = PaintedFacets(state.facets),
                partFacets = state.partFacets.map(::PaintedFacets),
                canUndo = state.canUndo,
                canRedo = state.canRedo,
            ),
        )
    }

    override suspend fun placeObjects(
        plate: List<PlacedModel>,
        profiles: SlicingProfileSelection,
        manipulation: PlateManipulation,
    ): PlateInspectionOutcome = placeJob(plate, profiles, manipulation, job = 0L, progress = null)

    override suspend fun placeObjects(
        plate: List<PlacedModel>,
        profiles: SlicingProfileSelection,
        manipulation: PlateManipulation,
        job: Long,
        progress: (PlateJobProgress) -> Unit,
    ): PlateInspectionOutcome = placeJob(plate, profiles, manipulation, job, progress)

    override fun cancelPlacement(job: Long) = NativeBindings.cancelPlacement(job)

    private suspend fun placeJob(
        plate: List<PlacedModel>,
        profiles: SlicingProfileSelection,
        manipulation: PlateManipulation,
        job: Long,
        progress: ((PlateJobProgress) -> Unit)?,
    ): PlateInspectionOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext PlateInspectionOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        val selected = when (manipulation) {
            is PlateManipulation.AutoOrient -> manipulation.selected
            is PlateManipulation.FillBed -> setOf(manipulation.mesh)
            else -> emptySet()
        }
        val arrange = when (manipulation) {
            is PlateManipulation.Arrange -> manipulation.settings
            is PlateManipulation.ArrangePlate -> manipulation.settings
            is PlateManipulation.FillBed -> manipulation.settings
            else -> ArrangeSettings()
        }
        val result = NativeBindings.placeObjects(
            plate = nativePlate(plate),
            selected = BooleanArray(plate.size) { plate[it].mesh in selected },
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            manipulation = when (manipulation) {
                is PlateManipulation.AutoOrient -> 0L
                is PlateManipulation.Arrange -> 1L
                PlateManipulation.UpdatePrintVolume -> 2L
                is PlateManipulation.ArrangePlate -> 3L
                is PlateManipulation.FillBed -> 4L
            },
            arrangeDistance = arrange.distance,
            arrangeEnableRotation = arrange.enableRotation,
            arrangeAllowMultiMaterials = arrange.allowMultiMaterialsOnSamePlate,
            arrangeAlignToYAxis = arrange.alignToYAxis,
            arrangeAvoidExtrusionCaliRegion = arrange.avoidExtrusionCaliRegion,
            selectedInstance = (manipulation as? PlateManipulation.FillBed)?.instance ?: -1,
            lockedPlates = manipulation.lockedPlates.let { locked -> BooleanArray((locked.maxOrNull() ?: -1) + 1) { it in locked } },
            plateSettingKeys = manipulation.plateSettings.flatMap { it.values.keys }.toTypedArray(),
            plateSettingValues = manipulation.plateSettings.flatMap { it.values.values }.toTypedArray(),
            plateSettingCounts = manipulation.plateSettings.map { it.values.size }.toIntArray(),
            progressListener = progress?.let { tell ->
                NativePlacementProgressListener { kind, percent, name -> tell(PlateJobProgress(PlateJob.entries[kind], percent, name)) }
            },
            job = job,
        )
        if (result.status == NativeSceneStatus.SUCCESS && result.cancelled) {
            return@withContext PlateInspectionOutcome.Cancelled
        }
        if (result.status != NativeSceneStatus.SUCCESS || result.objects.size != plate.size) {
            return@withContext PlateInspectionOutcome.Failure(result.message.ifBlank { "OrcaSlicer could not place the objects" })
        }
        PlateInspectionOutcome.Success(
            result.objects.mapIndexed { index, copies -> copies.map { it.toInspection(plate[index].mesh) } },
            plates = result.plates,
            objectOrder = result.objectOrder.toList(),
            zeroSizeObjects = result.zeroSizeObjects.toList(),
        )
    }

    override suspend fun addPart(
        plateObject: PlacedModel,
        shape: String,
        type: VolumeType,
        profiles: SlicingProfileSelection,
        mesh: ScenePath,
        size: List<Double>,
    ): ModelInspectionOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext ModelInspectionOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        NativeBindings.addObjectPart(
            plateObject = nativePlate(listOf(plateObject)),
            shape = shape,
            size = size.toDoubleArray(),
            type = type.ordinal.toLong(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            meshPath = mesh.value,
        ).toOutcome(mesh)
    }

    override suspend fun flatteningPlanes(
        plateObject: PlacedModel,
        profiles: SlicingProfileSelection,
        placement: Transform3,
    ): FlatteningPlanesOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext FlatteningPlanesOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        val result = NativeBindings.describeFlatteningPlanes(
            plateObject = nativePlate(listOf(plateObject)),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            placement = placement.columns.toDoubleArray(),
        )
        if (result.status != NativeSceneStatus.SUCCESS) {
            return@withContext FlatteningPlanesOutcome.Failure(result.message.ifBlank { "OrcaSlicer could not find the faces" })
        }
        var offset = 0
        FlatteningPlanesOutcome.Success(
            result.vertexCounts.indices.map { plane ->
                val count = result.vertexCounts[plane]
                val polygon = (0 until count).map { point ->
                    val index = (offset + point) * 3
                    Vector3(result.vertices[index].toDouble(), result.vertices[index + 1].toDouble(), result.vertices[index + 2].toDouble())
                }
                offset += count
                FlatteningPlane(Vector3(result.normals[plane * 3], result.normals[plane * 3 + 1], result.normals[plane * 3 + 2]), polygon)
            },
        )
    }

    override suspend fun describeVolume(
        plateObject: PlacedModel,
        profiles: SlicingProfileSelection,
        placement: Transform3,
        volume: Int,
    ): VolumeDescriptionOutcome = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (!engineStatus.ready) {
            return@withContext VolumeDescriptionOutcome.Failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
        }
        val result = NativeBindings.describeVolume(
            plateObject = nativePlate(listOf(plateObject)),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            placement = placement.columns.toDoubleArray(),
            volume = volume,
        )
        if (result.status != NativeSceneStatus.SUCCESS) {
            return@withContext VolumeDescriptionOutcome.Failure(result.message.ifBlank { "OrcaSlicer could not describe the volume" })
        }
        VolumeDescriptionOutcome.Success(VolumeDescription.of(result.values))
    }

    override suspend fun presets(): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        NativeBindings.describePresets().toOutcome()
    }

    override suspend fun dirtyPresets(): DirtyPresetsOutcome = whenReady(DirtyPresetsOutcome::Failure) {
        val dirty = NativeBindings.dirtyPresets()
        if (dirty.status != NativeSceneStatus.SUCCESS) {
            DirtyPresetsOutcome.Failure(dirty.message.ifBlank { "OrcaSlicer could not list the modified presets" })
        } else {
            DirtyPresetsOutcome.Success(
                dirty.presets.map { preset ->
                    DirtyPreset(
                        kind = PresetKind.entries.getOrElse(preset.kind.toInt()) { PresetKind.PRINT },
                        name = preset.name,
                        canOverwrite = preset.canOverwrite,
                        saveName = preset.saveName,
                        saveNameCopySuffix = preset.saveNameCopySuffix,
                        changes = preset.changes.map(NativePresetChange::toChange),
                    )
                },
            )
        }
    }

    override suspend fun discardPresetChanges(): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        NativeBindings.discardPresetChanges().toOutcome()
    }

    override suspend fun profileUpdateRequest(startup: Boolean): ProfileUpdateRequest =
        whenReady({ ProfileUpdateRequest(enabled = false, vendor = "", url = "") }) {
            val values = NativeBindings.profileUpdateRequest(startup)
            ProfileUpdateRequest(enabled = values[0].isNotEmpty(), vendor = values[1], url = values[2])
        }

    override suspend fun profileUpdateAnswer(vendor: String, answer: ProfileCheckAnswer): ProfileDownload? = whenReady({ null }) {
        val values = NativeBindings.profileUpdateAnswer(vendor, answer.status, answer.body, answer.error)
        ProfileDownload(url = values[0], path = values[1]).takeIf { it.url.isNotEmpty() && it.path.isNotEmpty() }
    }

    override suspend fun cacheProfileUpdate(vendor: String): Boolean = whenReady({ false }) { NativeBindings.cacheProfileUpdate(vendor) }

    override suspend fun profileUpdates(): List<ProfileUpdate> = whenReady({ emptyList() }) {
        NativeBindings.profileUpdates().toList().chunked(PROFILE_UPDATE_FIELDS).map { ProfileUpdate(it[0], it[1], it[2], forced = it[3].isNotEmpty()) }
    }

    override suspend fun performProfileUpdates(): Boolean = whenReady({ false }) { NativeBindings.performProfileUpdates() }

    override suspend fun reloadSystemPresets(): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        NativeBindings.reloadSystemPresets().toOutcome()
    }

    override suspend fun selectBedType(value: String): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        NativeBindings.selectBedType(value).toOutcome()
    }

    override suspend fun selectNozzleVolumeType(extruder: Int, volumeType: Int): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        NativeBindings.selectNozzleVolumeType(extruder, volumeType).toOutcome()
    }

    override suspend fun setExtruderAmsCount(extruder: Int, ams4: Int, ams1: Int): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        NativeBindings.setExtruderAmsCount(extruder, ams4, ams1).toOutcome()
    }

    override suspend fun updateSavedPresets() = whenReady({ }) { NativeBindings.updateSavedPresets() }

    override suspend fun resetProjectPresets(kept: Map<PresetKind, List<String>>?): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        val unselected = kept.orEmpty().entries.flatMap { (kind, ids) -> ids.map { kind to it } }
        NativeBindings.resetProjectPresets(
            kept != null,
            unselected.map { it.first.native }.toLongArray(),
            unselected.map { it.second }.toTypedArray(),
        ).toOutcome()
    }

    /** PresetChangeAction in orca_engine_adapter.hpp. */
    private val PresetChangeAction.native: Long
        get() = when (this) {
            PresetChangeAction.ASK -> NativePresetChangeAction.ASK
            PresetChangeAction.TRANSFER -> NativePresetChangeAction.TRANSFER
            PresetChangeAction.DISCARD -> NativePresetChangeAction.DISCARD
            PresetChangeAction.CANCEL -> NativePresetChangeAction.CANCEL
        }

    override suspend fun selectPreset(choice: PresetChoice, answers: List<PresetChangeAnswer>): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        val selection = answers.map { it.action.native }.toLongArray()
        // The unticked changes side by side with the answer each belongs to.
        val untickedOf = answers.flatMapIndexed { index, answer -> answer.unticked.map { index.toLong() } }.toLongArray()
        val untickedIds = answers.flatMap { it.unticked }.toTypedArray()
        val select = { native: Long, value: String -> NativeBindings.selectPreset(native, value, selection, untickedOf, untickedIds) }
        when (choice) {
            is PresetChoice.Printer -> select(NativePresetChoice.PRINTER, choice.preset.value)
            is PresetChoice.PrinterModel -> select(NativePresetChoice.PRINTER_MODEL, choice.model)
            is PresetChoice.NozzleDiameter -> select(NativePresetChoice.NOZZLE_DIAMETER, choice.diameter)
            // EXTRUDER_DIAMETERS: the left and right diameters, separated by commas.
            is PresetChoice.ExtruderDiameters -> select(NativePresetChoice.EXTRUDER_DIAMETERS, choice.diameters.joinToString(","))
            is PresetChoice.Filament -> select(NativePresetChoice.FILAMENT, choice.preset.value)
            is PresetChoice.Process -> select(NativePresetChoice.PROCESS, choice.preset.value)
            is PresetChoice.SlotFilament -> select(NativePresetChoice.SLOT_FILAMENT, choice.preset.value)
            is PresetChoice.EditFilament -> select(NativePresetChoice.EDIT_FILAMENT, choice.slot.toString())
        }.toOutcome()
    }

    override suspend fun setupPrinters(): SetupPrintersOutcome = whenReady(SetupPrintersOutcome::Failure) {
        val result = NativeBindings.describeSetupPrinters()
        if (result.status != NativeSceneStatus.SUCCESS) {
            SetupPrintersOutcome.Failure(result.message.ifBlank { "OrcaSlicer could not list the printers" })
        } else {
            SetupPrintersOutcome.Success(
                result.models.map { model ->
                    SetupPrinterModel(
                        vendor = model.vendor,
                        id = model.model,
                        name = model.name,
                        nozzleDiameters = model.nozzleDiameters.toList(),
                        defaultMaterials = model.defaultMaterials.toList(),
                        cover = model.cover,
                        installedNozzles = model.installedNozzles.toList(),
                    )
                },
            )
        }
    }

    override suspend fun setupFilaments(models: List<String>): SetupFilamentsOutcome = whenReady(SetupFilamentsOutcome::Failure) {
        val result = NativeBindings.describeSetupFilaments(models.toTypedArray())
        if (result.status != NativeSceneStatus.SUCCESS) {
            SetupFilamentsOutcome.Failure(result.message.ifBlank { "OrcaSlicer could not list the filaments" })
        } else {
            SetupFilamentsOutcome.Success(
                result.filaments.map { filament ->
                    SetupFilament(filament.name, filament.vendor, filament.type, filament.models.toList(), filament.selected)
                },
            )
        }
    }

    override suspend fun setupChangesInstallation(models: List<String>, filaments: List<String>): Boolean = whenReady({ false }) {
        NativeBindings.setupChangesInstallation(models.toTypedArray(), filaments.toTypedArray())
    }

    override suspend fun applySetup(
        models: List<String>,
        filaments: List<String>,
        keepChanges: Boolean,
        unticked: Map<PresetKind, List<String>>,
    ): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        val unselected = unticked.entries.flatMap { (kind, ids) -> ids.map { kind to it } }
        NativeBindings.applySetup(
            models.toTypedArray(),
            filaments.toTypedArray(),
            keepChanges,
            unselected.map { it.first.native }.toLongArray(),
            unselected.map { it.second }.toTypedArray(),
        ).toOutcome()
    }

    override suspend fun applyDefaultSetup(): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        NativeBindings.applyDefaultSetup().toOutcome()
    }

    override suspend fun settingsTab(kind: PresetKind): SettingsTabOutcome = whenReady(SettingsTabOutcome::Failure) {
        NativeBindings.describeSettingDefinitions(kind.native).toTabOutcome(kind)
    }

    override suspend fun settings(
        kind: PresetKind,
        page: String,
        answers: Map<String, Boolean>,
        model: ModelSettingsRequest,
    ): PresetSettingsOutcome = whenReady(PresetSettingsOutcome::Failure) {
        NativeBindings.describeSettings(
            kind.native,
            page,
            answers.answerIds(),
            answers.answerFlags(),
            model.settings.keys(),
            model.settings.values(),
            model.plate.keys(),
            model.plate.values(),
            model.parent.keys(),
            model.parent.values(),
        ).toOutcome()
    }

    override suspend fun changeSetting(
        kind: PresetKind,
        page: String,
        id: String,
        text: String,
        answers: Map<String, Boolean>,
        model: ModelSettingsRequest,
    ): PresetSettingsOutcome = whenReady(PresetSettingsOutcome::Failure) {
        NativeBindings.changeSetting(
            kind.native,
            page,
            id,
            text,
            answers.answerIds(),
            answers.answerFlags(),
            model.settings.keys(),
            model.settings.values(),
            model.plate.keys(),
            model.plate.values(),
            model.parent.keys(),
            model.parent.values(),
        ).toOutcome()
    }

    override suspend fun resetSettings(
        kind: PresetKind,
        page: String,
        ids: List<String>,
        answers: Map<String, Boolean>,
        model: ModelSettingsRequest,
    ): PresetSettingsOutcome = whenReady(PresetSettingsOutcome::Failure) {
        NativeBindings.resetSettings(
            kind.native,
            page,
            ids.toTypedArray(),
            answers.answerIds(),
            answers.answerFlags(),
            model.settings.keys(),
            model.settings.values(),
            model.plate.keys(),
            model.plate.values(),
            model.parent.keys(),
            model.parent.values(),
        ).toOutcome()
    }

    override suspend fun pasteModelSettings(
        clipboard: ModelSettings,
        target: ModelSettings,
        parent: ModelSettings?,
    ): ModelSettingsOutcome = whenReady(ModelSettingsOutcome::Failure) {
        val answer = NativeBindings.pasteModelSettings(
            clipboard.keys(),
            clipboard.values(),
            target.keys(),
            target.values(),
            parent != null,
            (parent ?: ModelSettings()).keys(),
            (parent ?: ModelSettings()).values(),
        )
        if (answer[0].toLong() != NativeSceneStatus.SUCCESS) {
            ModelSettingsOutcome.Failure(answer[1].ifBlank { "OrcaSlicer could not paste the settings" })
        } else {
            ModelSettingsOutcome.Success(ModelSettings(answer.drop(2).chunked(2).associate { (key, value) -> key to value }))
        }
    }

    override suspend fun defaultLayerConfig(objectSettings: ModelSettings): ModelSettingsOutcome = whenReady(ModelSettingsOutcome::Failure) {
        val answer = NativeBindings.defaultLayerConfig(objectSettings.keys(), objectSettings.values())
        if (answer[0].toLong() != NativeSceneStatus.SUCCESS) {
            ModelSettingsOutcome.Failure(answer[1].ifBlank { "OrcaSlicer could not describe a height range" })
        } else {
            ModelSettingsOutcome.Success(ModelSettings(answer.drop(2).chunked(2).associate { (key, value) -> key to value }))
        }
    }

    override suspend fun setSettingOverride(
        kind: PresetKind,
        page: String,
        id: String,
        enabled: Boolean,
        answers: Map<String, Boolean>,
    ): PresetSettingsOutcome = whenReady(PresetSettingsOutcome::Failure) {
        NativeBindings.setSettingOverride(kind.native, page, id, enabled, answers.answerIds(), answers.answerFlags()).toOutcome()
    }

    override suspend fun setCompatiblePresets(
        kind: PresetKind,
        page: String,
        key: String,
        presets: List<String>,
        answers: Map<String, Boolean>,
    ): PresetSettingsOutcome = whenReady(PresetSettingsOutcome::Failure) {
        NativeBindings.setCompatiblePresets(kind.native, page, key, presets.toTypedArray(), answers.answerIds(), answers.answerFlags()).toOutcome()
    }

    override suspend fun transferPresetOptions(kind: PresetKind, from: String, to: String, options: List<String>): PresetsOutcome =
        whenReady(PresetsOutcome::Failure) {
            NativeBindings.transferPresetOptions(kind.native, from, to, options.toTypedArray()).toOutcome()
        }

    override suspend fun createFilamentOptions(type: String, baseFilament: String): CreateFilamentOptionsOutcome =
        whenReady(CreateFilamentOptionsOutcome::Failure) {
            val result = NativeBindings.createFilamentOptions(type, baseFilament)
            if (result.status != NativeSceneStatus.SUCCESS) {
                CreateFilamentOptionsOutcome.Failure(result.message.ifBlank { "OrcaSlicer could not list the filaments" })
            } else {
                CreateFilamentOptionsOutcome.Success(
                    vendors = result.vendors.toList(),
                    types = result.types.toList(),
                    baseFilaments = result.baseFilaments.toList(),
                    presets = choices(result.presetPrinters, result.presetNames),
                    copyPresets = choices(result.copyPrinters, result.copyNames),
                )
            }
        }

    /** The printers and presets the check boxes of a filament dialog stand for. */
    private fun choices(printers: Array<String>, presets: Array<String>): List<FilamentPresetChoice> =
        printers.mapIndexedNotNull { index, printer ->
            presets.getOrNull(index)?.let { FilamentPresetChoice(printer, it) }
        }

    override suspend fun createFilament(request: CreateFilamentRequest, answers: Map<String, Boolean>): PresetCreationOutcome =
        whenReady(PresetCreationOutcome::Failure) {
            NativeBindings.createFilament(
                request.vendor,
                request.customVendor,
                request.type,
                request.serial,
                request.presets.map(FilamentPresetChoice::printer).toTypedArray(),
                request.presets.map(FilamentPresetChoice::preset).toTypedArray(),
                answers.answerIds(),
                answers.answerFlags(),
            ).toOutcome()
        }

    override suspend fun createPrinterOptions(request: CreatePrinterRequest): CreatePrinterOptionsOutcome =
        whenReady(CreatePrinterOptionsOutcome::Failure) {
            val result = NativeBindings.createPrinterOptions(request.toNative())
            if (result.status != NativeSceneStatus.SUCCESS) {
                CreatePrinterOptionsOutcome.Failure(result.message.ifBlank { "OrcaSlicer could not list the printers" })
            } else {
                CreatePrinterOptionsOutcome.Success(
                    vendors = result.vendors.toList(),
                    models = result.models.toList(),
                    nozzleDiameters = result.nozzleDiameters.toList(),
                    existingPrinters = result.existingPrinters.toList(),
                    presetVendors = result.presetVendors.toList(),
                    printerPresets = result.printerPresets.toList(),
                    filamentPresets = result.filamentPresets.toList(),
                    processPresets = result.processPresets.toList(),
                    templateAllowed = result.templateAllowed,
                    message = result.message,
                )
            }
        }

    override suspend fun checkPrinterPage(request: CreatePrinterRequest, answers: Map<String, Boolean>): PresetCreationOutcome =
        whenReady(PresetCreationOutcome::Failure) {
            NativeBindings.checkPrinterPage(request.toNative(), answers.answerIds(), answers.answerFlags()).toOutcome()
        }

    override suspend fun createPrinter(request: CreatePrinterRequest, answers: Map<String, Boolean>): PresetCreationOutcome =
        whenReady(PresetCreationOutcome::Failure) {
            NativeBindings.createPrinter(request.toNative(), answers.answerIds(), answers.answerFlags()).toOutcome()
        }

    private fun CreatePrinterRequest.toNative() = NativeCreatePrinterRequest(
        createNozzle = createNozzle,
        customPrinter = customPrinter,
        vendor = vendor,
        model = model,
        existingPrinter = existingPrinter,
        nozzle = nozzle,
        customNozzle = customNozzle,
        customNozzleDiameter = customNozzleDiameter,
        sizeX = sizeX,
        sizeY = sizeY,
        originX = originX,
        originY = originY,
        maxPrintHeight = maxPrintHeight,
        customTexture = customTexture,
        customModel = customModel,
        presetVendor = presetVendor,
        printerPreset = printerPreset,
        fromTemplate = fromTemplate,
        filamentPresets = filamentPresets.toTypedArray(),
        processPresets = processPresets.toTypedArray(),
    )

    override suspend fun customFilaments(): CustomFilamentsOutcome = whenReady(CustomFilamentsOutcome::Failure) {
        val result = NativeBindings.customFilaments()
        if (result.status != NativeSceneStatus.SUCCESS) {
            CustomFilamentsOutcome.Failure(result.message.ifBlank { "OrcaSlicer could not list the filaments" })
        } else {
            CustomFilamentsOutcome.Success(
                result.ids.mapIndexedNotNull { index, id -> result.names.getOrNull(index)?.let { CustomFilament(id, it) } },
            )
        }
    }

    override suspend fun filamentPresets(filamentId: String): FilamentPresetsOutcome = whenReady(FilamentPresetsOutcome::Failure) {
        NativeBindings.filamentPresets(filamentId).toOutcome()
    }

    override suspend fun filamentPresetSources(filamentId: String): FilamentPresetsOutcome = whenReady(FilamentPresetsOutcome::Failure) {
        NativeBindings.filamentPresetSources(filamentId).toOutcome()
    }

    private fun NativeFilamentPresets.toOutcome(): FilamentPresetsOutcome =
        if (status != NativeSceneStatus.SUCCESS) {
            FilamentPresetsOutcome.Failure(message.ifBlank { "OrcaSlicer could not list the presets" })
        } else {
            FilamentPresetsOutcome.Success(
                FilamentPresetList(name = name, vendor = vendor, type = type, serial = serial, presets = choices(printers, presets)),
            )
        }

    override suspend fun deleteFilamentPreset(preset: String, answers: Map<String, Boolean>): PresetCreationOutcome =
        whenReady(PresetCreationOutcome::Failure) {
            NativeBindings.deleteFilamentPreset(preset, answers.answerIds(), answers.answerFlags()).toOutcome()
        }

    override suspend fun deleteFilament(filamentId: String, answers: Map<String, Boolean>): PresetCreationOutcome =
        whenReady(PresetCreationOutcome::Failure) {
            NativeBindings.deleteFilament(filamentId, answers.answerIds(), answers.answerFlags()).toOutcome()
        }

    override suspend fun addFilamentPreset(filamentId: String, printer: String, preset: String, answers: Map<String, Boolean>): PresetCreationOutcome =
        whenReady(PresetCreationOutcome::Failure) {
            NativeBindings.addFilamentPreset(filamentId, printer, preset, answers.answerIds(), answers.answerFlags()).toOutcome()
        }

    override suspend fun addFilament(color: String?, preset: String?): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        NativeBindings.addFilament(color.orEmpty(), preset.orEmpty()).toOutcome()
    }

    override suspend fun removeFilament(index: Int): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        NativeBindings.removeFilament(index.toLong()).toOutcome()
    }

    override suspend fun selectFilament(index: Int, name: ProfileId, action: PresetChangeAction): PresetsOutcome =
        whenReady(PresetsOutcome::Failure) {
            NativeBindings.selectFilament(index.toLong(), name.value, action.native).toOutcome()
        }

    override suspend fun finishFilamentEdit() {
        whenReady({ }) { NativeBindings.finishFilamentEdit() }
    }

    override suspend fun takeConfigCorrupted(): Boolean = whenReady({ false }) { NativeBindings.takeConfigCorrupted() }

    override suspend fun profilesOverview(): ProfilesOverview? = whenReady({ null }) { profilesOverviewOf(NativeBindings.profilesOverview().toList()) }

    override suspend fun cleanSystemProfiles(): Boolean = whenReady({ false }) { NativeBindings.cleanSystemProfiles() }

    override suspend fun addMixedFilament(mix: MixedFilament): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        NativeBindings.addMixedFilament(mix.toNative()).toOutcome()
    }

    override suspend fun editMixedFilament(slot: Int, mix: MixedFilament): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        NativeBindings.editMixedFilament(slot, mix.toNative()).toOutcome()
    }

    override suspend fun previewMixedFilament(mix: MixedFilament): MixedFilamentPreview? = withContext(Dispatchers.IO) {
        if (!status().ready) return@withContext null
        val preview = NativeBindings.previewMixedFilament(mix.toNative())
        if (preview.status != NativeSceneStatus.SUCCESS) return@withContext null
        MixedFilamentPreview(
            color = preview.color,
            ramp = preview.ramp.toList(),
            hasUnselected = preview.hasUnselected,
            mismatchedTypes = preview.mismatchedTypes.toList(),
            mismatchedSlots = preview.mismatchedSlots.map(IntArray::toList),
            recommendations = preview.recommendationColors.indices.map { index ->
                MixedFilamentRecommendation(
                    components = preview.recommendationComponents[index].toList(),
                    ratios = preview.recommendationRatios[index].toList(),
                    color = preview.recommendationColors[index],
                    names = preview.recommendationNames[index],
                )
            },
        )
    }

    override suspend fun filamentColorCodes(index: Int): FilamentColorCodesOutcome = whenReady(FilamentColorCodesOutcome::Failure) {
        val result = NativeBindings.filamentColorCodes(index.toLong())
        if (result.status != NativeSceneStatus.SUCCESS) {
            FilamentColorCodesOutcome.Failure(result.message.ifBlank { "OrcaSlicer could not read the official colours" })
        } else {
            FilamentColorCodesOutcome.Success(
                FilamentColorCodes(
                    filamentType = result.filamentType,
                    official = result.official,
                    currentColors = result.currentColors.toList(),
                    currentType = FilamentColorType.entries.getOrElse(result.currentType) { FilamentColorType.SINGLE },
                    codes = result.codes.map { code ->
                        FilamentColorCode(
                            code = code.code,
                            colors = code.colors.toList(),
                            type = FilamentColorType.entries.getOrElse(code.type) { FilamentColorType.SINGLE },
                            names = code.nameLanguages.zip(code.names).toMap(),
                        )
                    },
                    currentCode = result.currentCode.toInt(),
                ),
            )
        }
    }

    override suspend fun decomposeColor(slot: Int, target: String, preferredType: String): ColorDecomposition? = withContext(Dispatchers.IO) {
        if (!status().ready) return@withContext null
        val dialog = NativeBindings.decomposeColor(slot.toLong(), target, preferredType)
        if (dialog.status != NativeSceneStatus.SUCCESS) return@withContext null
        ColorDecomposition(
            target = dialog.target,
            colors = dialog.colors.toList(),
            names = dialog.names.toList(),
            types = dialog.types.toList(),
            official = dialog.official.toList(),
            source = dialog.source,
            filamentCount = dialog.filamentCount,
            preferredType = dialog.preferredType,
            results = dialog.results.map { result ->
                ColorDecomposeResult(
                    mode = ColorDecomposeMode.entries.getOrElse(result.mode) { ColorDecomposeMode.MATERIAL_LIST },
                    matchedColor = result.matchedColor,
                    components = result.componentColors.indices.map { index ->
                        DecomposeComponent(
                            color = result.componentColors[index],
                            ratio = result.componentRatios[index],
                            filament = result.componentFilaments[index],
                            base = DecomposeBaseColor.entries.getOrElse(result.componentBases[index]) { DecomposeBaseColor.NONE },
                        )
                    },
                    newPhysical = result.newPhysical,
                    mix = if (result.mixable) result.mix.toMix() else null,
                    missing = result.missingComponents.indices.map { index ->
                        DecomposeMissingComponent(
                            component = result.missingComponents[index],
                            color = result.missingColors[index],
                            preset = result.missingPresets[index],
                            base = DecomposeBaseColor.entries.getOrElse(result.missingBases[index]) { DecomposeBaseColor.NONE },
                            basicType = result.missingTypes[index],
                        )
                    },
                )
            },
        )
    }

    override suspend fun standardRecipes(colors: List<String>, mode: ColorDecomposeMode): List<StandardRecipe?>? = withContext(Dispatchers.IO) {
        if (!status().ready) return@withContext null
        NativeBindings.standardRecipes(colors.toTypedArray(), mode.ordinal.toLong()).map { recipe ->
            if (recipe.valid) StandardRecipe(recipe.matchedColor, recipe.colors.toList(), recipe.ratios.toList()) else null
        }
    }

    override suspend fun setFilamentColor(index: Int, colors: List<String>, gradient: Boolean): PresetsOutcome = whenReady(PresetsOutcome::Failure) {
        NativeBindings.setFilamentColor(index.toLong(), colors.toTypedArray(), gradient).toOutcome()
    }

    override suspend fun printerConnection(): PrinterConnectionOutcome = whenReady(PrinterConnectionOutcome::Failure) {
        NativeBindings.printerConnection().toOutcome()
    }

    override suspend fun savePrinterConnection(settings: ModelSettings, name: String): PresetSettingsOutcome =
        whenReady(PresetSettingsOutcome::Failure) {
            NativeBindings.savePrinterConnection(settings.keys(), settings.values(), name).toOutcome()
        }

    override suspend fun importPresets(paths: List<String>, answers: Map<String, ConfigOverwriteAnswer>): ConfigTransferOutcome =
        whenReady(ConfigTransferOutcome::Failure) {
            NativeBindings.importPresets(
                paths.toTypedArray(),
                answers.keys.toTypedArray(),
                answers.values.map { it.ordinal.toLong() }.toLongArray(),
            ).toOutcome()
        }

    override suspend fun configExportOptions(kind: ConfigExportKind): ConfigExportOptionsOutcome =
        whenReady(ConfigExportOptionsOutcome::Failure) {
            val result = NativeBindings.configExportOptions(kind.ordinal.toLong())
            if (result.status != NativeSceneStatus.SUCCESS) {
                ConfigExportOptionsOutcome.Failure(result.message.ifBlank { "OrcaSlicer could not list the presets" })
            } else {
                ConfigExportOptionsOutcome.Success(
                    entries = result.names.mapIndexed { index, name ->
                        ConfigExportEntry(name, result.counts.getOrElse(index) { 0 }.toInt())
                    },
                    note = result.note,
                )
            }
        }

    override suspend fun exportConfigs(kind: ConfigExportKind, names: List<String>, directory: String): ConfigTransferOutcome =
        whenReady(ConfigTransferOutcome::Failure) {
            NativeBindings.exportConfigs(kind.ordinal.toLong(), names.toTypedArray(), directory).toOutcome()
        }

    override suspend fun presetBundles(): PresetBundlesOutcome =
        whenReady(PresetBundlesOutcome::Failure) { NativeBindings.presetBundles().toOutcome("OrcaSlicer could not list the preset bundles") }

    override suspend fun deletePresetBundle(id: String): PresetBundlesOutcome =
        whenReady(PresetBundlesOutcome::Failure) { NativeBindings.deletePresetBundle(id).toOutcome("Failed to remove bundle.") }

    private fun NativePresetBundles.toOutcome(failure: String): PresetBundlesOutcome =
        if (status != NativeSceneStatus.SUCCESS) {
            PresetBundlesOutcome.Failure(message.ifBlank { failure })
        } else {
            PresetBundlesOutcome.Success(
                bundles.map { bundle ->
                    PresetBundleInfo(
                        id = bundle.id,
                        name = bundle.name,
                        type = PresetBundleType.entries.getOrElse(bundle.type.toInt()) { PresetBundleType.DEFAULT },
                        version = bundle.version,
                        printers = bundle.printers.toList(),
                        filaments = bundle.filaments.toList(),
                        processes = bundle.processes.toList(),
                        updateAvailable = bundle.updateAvailable,
                        unauthorized = bundle.unauthorized,
                    )
                },
            )
        }

    override suspend fun comparePresets(left: ComparedPresets, right: ComparedPresets, showAll: Boolean): PresetComparisonOutcome =
        whenReady(PresetComparisonOutcome::Failure) {
            NativeBindings.comparePresets(left.names(), right.names(), showAll).toComparison()
        }

    /** The order the bridge passes the presets of a side in. */
    private fun ComparedPresets.names() = arrayOf(printer, print, filament)

    /** PresetComparison in orca_engine_adapter.hpp. */
    private fun NativePresetComparison.toComparison(): PresetComparisonOutcome {
        if (status != NativeSceneStatus.SUCCESS) {
            return PresetComparisonOutcome.Failure(message.ifBlank { "OrcaSlicer could not compare the presets" })
        }
        return PresetComparisonOutcome.Success(
            kinds.map { compared ->
                PresetKindComparison(
                    kind = PresetKind.entries.getOrElse(compared.kind.toInt()) { PresetKind.PRINT },
                    leftPresets = compared.leftPresets.map { it.toItem() },
                    rightPresets = compared.rightPresets.map { it.toItem() },
                    left = compared.left,
                    right = compared.right,
                    problem = compared.problem,
                    changes = compared.changes.map(NativePresetChange::toChange),
                    edited = compared.edited,
                    editedDirty = compared.editedDirty,
                )
            },
        )
    }

    override suspend fun searchCatalog(): SearchCatalogOutcome = whenReady(SearchCatalogOutcome::Failure) {
        NativeBindings.searchCatalog().toOutcome()
    }

    // The plate is the engine's to remember whether or not it has loaded yet.
    override suspend fun selectPlate(index: Int, count: Int) = withContext(Dispatchers.IO) {
        NativeBindings.selectPlate(index, count)
    }

    /**
     * GUI_App::load_language(): libslic3r translates its own messages with the
     * catalogue the app packages as orca/i18n/<catalog>.po (core/ui); English
     * and a language without one leave them as they are.
     */
    override suspend fun setLanguage(catalog: String) = withContext(Dispatchers.IO) {
        val po = if (catalog == ENGLISH_CATALOG) {
            ""
        } else {
            try {
                applicationContext.assets.open("orca/i18n/$catalog.po").use { it.readBytes().decodeToString() }
            } catch (_: FileNotFoundException) {
                ""
            }
        }
        NativeBindings.setTranslations(po)
    }

    override suspend fun validatePlate(
        plate: List<PlacedModel>,
        profiles: SlicingProfileSelection,
        plateSettings: ModelSettings,
    ): PlateValidation? = withContext(Dispatchers.IO) {
        if (!status().ready) return@withContext null
        val result = NativeBindings.validatePlate(
            plate = nativePlate(plate),
            plateSettingKeys = plateSettings.keys(),
            plateSettingValues = plateSettings.values(),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
        )
        if (!result.read) return@withContext null
        PlateValidation(
            error = validationMessage(result.errorText, result.errorObject, result.errorInstance, result.errorOption),
            warnings = result.warningTexts.indices.mapNotNull { index ->
                validationMessage(result.warningTexts[index], result.warningObjects[index], result.warningInstances[index], result.warningOptions[index])
            },
            clearance = outlines(result.clearanceCounts, result.clearance),
            clearanceFill = List(result.clearanceFill.size / 2) { Point2(result.clearanceFill[it * 2], result.clearanceFill[it * 2 + 1]) },
            heightLimitFill = List(result.heightFill.size / 3) {
                Vector3(result.heightFill[it * 3], result.heightFill[it * 3 + 1], result.heightFill[it * 3 + 2])
            },
            sequence = result.sequence.toList(),
            printObjects = result.printObjects.indices.map { PrintedObject(result.printObjects[it], result.printZMin[it]) },
            notices = result.noticeKinds.indices.mapNotNull { index ->
                PlateNoticeKind.entries.getOrNull(result.noticeKinds[index])?.let { PlateNotice(it, result.noticeTexts[index]) }
            },
            copyClearances = outlines(result.copyHullCounts, result.copyHulls).mapIndexed { index, outline ->
                CopyClearance(outline, result.copyTops.getOrElse(index) { 0.0 })
            },
            imexConflict = result.imexConflict,
            exclusionHeights = result.exclusionHeights.toList(),
            exclusionIntersections = List(result.exclusionIntersections.size / 3) {
                Vector3(
                    result.exclusionIntersections[it * 3].toDouble(),
                    result.exclusionIntersections[it * 3 + 1].toDouble(),
                    result.exclusionIntersections[it * 3 + 2].toDouble(),
                )
            },
            exclusionColliding = result.exclusionCollidingObjects.indices.map { CopyIndex(result.exclusionCollidingObjects[it], result.exclusionCollidingInstances[it]) },
            exclusionColors = colorsOf(result.exclusionExtruderColors),
        )
    }

    override suspend fun imexPreSliceWarnings(
        plate: List<PlacedModel>,
        profiles: SlicingProfileSelection,
        plateSettings: List<ModelSettings>,
        plates: List<Int>,
    ): List<List<String>> = withContext(Dispatchers.IO) {
        if (!status().ready) return@withContext plates.map { emptyList() }
        NativeBindings.imexPreSliceWarnings(
            plate = nativePlate(plate),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
            plateSettingKeys = plateSettings.flatMap { it.values.keys }.toTypedArray(),
            plateSettingValues = plateSettings.flatMap { it.values.values }.toTypedArray(),
            plateSettingCounts = plateSettings.map { it.values.size }.toIntArray(),
            plates = plates.toIntArray(),
        ).map { it.toList() }
    }

    private fun validationMessage(text: String, objectIndex: Int, instanceIndex: Int, option: String) =
        text.takeIf { it.isNotEmpty() }?.let { PlateValidationMessage(it, objectIndex, instanceIndex, option) }

    /** Outlines given as their point counts and the points' x and y, one after another. */
    private fun outlines(counts: IntArray, points: DoubleArray): List<List<Point2>> {
        var at = 0
        return counts.map { count ->
            List(count) { point -> Point2(points[(at + point) * 2], points[(at + point) * 2 + 1]) }.also { at += count }
        }
    }

    override suspend fun overhangNormalZ(profiles: SlicingProfileSelection): Float? = withContext(Dispatchers.IO) {
        if (!status().ready) return@withContext null
        NativeBindings.overhangNormalZ(
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
        ).takeUnless(Double::isNaN)?.toFloat()
    }

    override suspend fun objectMasses(plate: List<PlacedModel>, profiles: SlicingProfileSelection): List<ObjectMass>? = withContext(Dispatchers.IO) {
        if (!status().ready) return@withContext null
        val result = NativeBindings.describeObjectMasses(
            plate = nativePlate(plate),
            printerProfile = profiles.printer.value,
            filamentProfile = profiles.filament.value,
            filamentProfiles = profiles.allFilaments.map(ProfileId::value).toTypedArray(),
            processProfile = profiles.process.value,
        )
        if (!result.read) return@withContext null
        var solid = 0
        var hullPoint = 0
        result.solidCounts.mapIndexed { index, count ->
            ObjectMass(
                assembly = result.assembly[index] != 0,
                solids = List(count) {
                    val at = solid * OBJECT_MASS_VALUES
                    val hull = List(result.hullCounts[solid]) { point ->
                        Point2(result.hulls[(hullPoint + point) * 2], result.hulls[(hullPoint + point) * 2 + 1])
                    }
                    hullPoint += hull.size
                    SolidMass(
                        mass = result.solids[at],
                        volume = result.solids[at + 1],
                        center = Vector3(result.solids[at + 2], result.solids[at + 3], result.solids[at + 4]),
                        spread = List(9) { result.solids[at + 5 + it] },
                        hull = hull,
                        zMin = result.zRanges[solid * 2],
                        zMax = result.zRanges[solid * 2 + 1],
                    ).also { solid++ }
                },
            )
        }
    }

    override suspend fun thumbnailSizes(profiles: SlicingProfileSelection): ThumbnailSizesOutcome =
        whenReady(ThumbnailSizesOutcome::Failure) {
            val result = NativeBindings.thumbnailSizes(
                printerProfile = profiles.printer.value,
                filamentProfile = profiles.filament.value,
                filamentProfiles = profiles.filaments.map(ProfileId::value).toTypedArray(),
                processProfile = profiles.process.value,
            )
            if (result.status != NativeSceneStatus.SUCCESS) {
                ThumbnailSizesOutcome.Failure(result.message.ifBlank { "OrcaSlicer could not read the thumbnails of the printer" })
            } else {
                ThumbnailSizesOutcome.Success(result.sizes.toList().chunked(2).filter { it.size == 2 }.map { ThumbnailSize(it[0], it[1]) })
            }
        }

    override suspend fun gcodePlaceholders(kind: PresetKind, key: String): GcodePlaceholdersOutcome =
        whenReady(GcodePlaceholdersOutcome::Failure) {
            NativeBindings.describeGcodePlaceholders(kind.native, key).toOutcome()
        }

    override suspend fun gcodePlaceholder(key: String, presets: Boolean): GcodePlaceholderInfo =
        whenReady({ GcodePlaceholderInfo(emptyList(), "", emptyList(), undefined = true) }) {
            NativeBindings.describeGcodePlaceholder(key, presets).toInfo()
        }

    override suspend fun editCustomGcode(
        kind: PresetKind,
        page: String,
        key: String,
        value: String,
        answers: Map<String, Boolean>,
    ): PresetSettingsOutcome = whenReady(PresetSettingsOutcome::Failure) {
        NativeBindings.editCustomGcode(kind.native, page, key, value, answers.answerIds(), answers.answerFlags()).toOutcome()
    }

    override suspend fun setRammingParameters(
        kind: PresetKind,
        page: String,
        parameters: String,
        answers: Map<String, Boolean>,
    ): PresetSettingsOutcome = whenReady(PresetSettingsOutcome::Failure) {
        NativeBindings.setRammingParameters(kind.native, page, parameters, answers.answerIds(), answers.answerFlags()).toOutcome()
    }

    override suspend fun setImexModes(
        kind: PresetKind,
        page: String,
        names: List<String>,
        tools: List<String>,
        gcodes: List<String>,
        answers: Map<String, Boolean>,
    ): PresetSettingsOutcome = whenReady(PresetSettingsOutcome::Failure) {
        NativeBindings.setImexModes(
            kind.native, page, names.toTypedArray(), tools.toTypedArray(), gcodes.toTypedArray(), answers.answerIds(), answers.answerFlags(),
        ).toOutcome()
    }

    override suspend fun bedShape(): BedShapeOutcome = whenReady(BedShapeOutcome::Failure) {
        NativeBindings.describeBedShape().toOutcome()
    }

    override suspend fun loadBedShape(path: ModelPath): BedShapeOutcome = whenReady(BedShapeOutcome::Failure) {
        NativeBindings.loadBedShape(path.value).toOutcome()
    }

    override suspend fun bedPreview(points: List<Point2>): BedPreview = withContext(Dispatchers.IO) {
        bedPreviewOf(NativeBindings.bedPreviewGrid(points.flatMap { listOf(it.x, it.y) }.toDoubleArray()))
    }

    override suspend fun setBedShape(shape: BedShape, answers: Map<String, Boolean>): PresetSettingsOutcome =
        whenReady(PresetSettingsOutcome::Failure) {
            NativeBindings.setBedShape(
                kind = shape.kind.ordinal.toLong(),
                sizeX = shape.sizeX,
                sizeY = shape.sizeY,
                originX = shape.originX,
                originY = shape.originY,
                diameter = shape.diameter,
                customPoints = shape.points.flatMap { listOf(it.x, it.y) }.toDoubleArray(),
                texture = shape.texture,
                model = shape.model,
                answerIds = answers.answerIds(),
                answers = answers.answerFlags(),
            ).toOutcome()
        }

    override suspend fun compatiblePresetChoices(kind: PresetKind, key: String): PresetNamesOutcome =
        whenReady(PresetNamesOutcome::Failure) {
            NativeBindings.compatiblePresetChoices(kind.native, key).toOutcome()
        }

    override suspend fun setSettingsMode(kind: PresetKind, mode: SettingsMode, model: ModelSettingsRequest): PresetSettingsOutcome =
        whenReady(PresetSettingsOutcome::Failure) {
            NativeBindings.setSettingsMode(
                kind.native,
                mode.native,
                model.settings.keys(),
                model.settings.values(),
                model.plate.keys(),
                model.plate.values(),
                model.parent.keys(),
                model.parent.values(),
            ).toOutcome()
        }

    override suspend fun setSettingsVariant(
        kind: PresetKind,
        page: String,
        variant: Int,
        answers: Map<String, Boolean>,
        model: ModelSettingsRequest,
    ): PresetSettingsOutcome =
        whenReady(PresetSettingsOutcome::Failure) {
            NativeBindings.setSettingsVariant(
                kind.native,
                page,
                variant.toLong(),
                answers.answerIds(),
                answers.answerFlags(),
                model.settings.keys(),
                model.settings.values(),
                model.plate.keys(),
                model.plate.values(),
                model.parent.keys(),
                model.parent.values(),
            ).toOutcome()
        }

    override suspend fun extruderSync(kind: PresetKind, page: String): ExtruderSyncOutcome = whenReady(ExtruderSyncOutcome::Failure) {
        NativeBindings.extruderSync(kind.native, page).toOutcome()
    }

    override suspend fun syncExtruders(
        kind: PresetKind,
        page: String,
        copies: List<ExtruderCopy>,
        answers: Map<String, Boolean>,
    ): PresetSettingsOutcome =
        whenReady(PresetSettingsOutcome::Failure) {
            NativeBindings.syncExtruders(
                kind.native,
                page,
                copies.map(ExtruderCopy::key).toTypedArray(),
                copies.map(ExtruderCopy::index).toIntArray(),
                answers.answerIds(),
                answers.answerFlags(),
            ).toOutcome()
        }

    override suspend fun settingTooltip(kind: PresetKind, id: String): List<OrcaText> = whenReady({ emptyList() }) {
        NativeBindings.settingTooltip(kind.native, id).map { it.toText() }
    }

    override suspend fun checkPresetName(kind: PresetKind, name: String): PresetNameOutcome = whenReady(PresetNameOutcome::Failure) {
        NativeBindings.checkPresetName(kind.native, name).toOutcome()
    }

    override suspend fun savePreset(
        kind: PresetKind,
        name: String,
        detach: Boolean,
        saveToProject: Boolean,
        unticked: List<String>,
    ): PresetSettingsOutcome =
        whenReady(PresetSettingsOutcome::Failure) {
        NativeBindings.savePreset(kind.native, name, detach, saveToProject, unticked.toTypedArray()).toOutcome()
    }

    override suspend fun filamentTemperatureWarning(): FilamentTemperatureWarning? = whenReady({ null }) {
        NativeBindings.filamentTemperatureWarning().takeIf { it.size == 2 }?.let { FilamentTemperatureWarning(it[0], it[1]) }
    }

    override suspend fun suppressFilamentTemperatureWarning(preset: String) {
        whenReady({ }) { NativeBindings.suppressFilamentTemperatureWarning(preset) }
    }

    override suspend fun deletePreset(kind: PresetKind, answers: Map<String, Boolean>): PresetSettingsOutcome =
        whenReady(PresetSettingsOutcome::Failure) {
            NativeBindings.deletePreset(kind.native, answers.answerIds(), answers.answerFlags()).toOutcome()
        }

    override suspend fun appConfigValues(keys: List<String>, section: String): AppConfigOutcome = whenReady(AppConfigOutcome::Failure) {
        NativeBindings.appConfigValues(keys.toTypedArray(), section).toOutcome(keys)
    }

    override suspend fun setAppConfigValue(key: String, value: String, section: String): AppConfigOutcome = whenReady(AppConfigOutcome::Failure) {
        NativeBindings.setAppConfigValue(key, value, section).toOutcome(listOf(key))
    }

    override suspend fun recentProjects(): List<String>? = whenReady({ null }) {
        NativeBindings.recentProjects().takeIf { it.status == NativeSceneStatus.SUCCESS }?.values?.toList()
    }

    override suspend fun setRecentProjects(projects: List<String>): List<String>? = whenReady({ null }) {
        NativeBindings.setRecentProjects(projects.toTypedArray()).takeIf { it.status == NativeSceneStatus.SUCCESS }?.values?.toList()
    }

    /** Runs [block] on the IO dispatcher once the engine is ready, or reports why it is not. */
    private suspend fun <T> whenReady(failure: (String) -> T, block: () -> T): T = withContext(Dispatchers.IO) {
        val engineStatus = status()
        if (engineStatus.ready) block() else failure(engineStatus.message ?: "OrcaSlicer engine is not ready")
    }

    private fun NativePresetState.toOutcome(): PresetsOutcome {
        if (status != NativeSceneStatus.SUCCESS) {
            return PresetsOutcome.Failure(message.ifBlank { "OrcaSlicer could not select the presets" })
        }
        if (asksUnsavedChanges) {
            return PresetsOutcome.UnsavedChanges(
                presets = toPresets(),
                kind = PresetKind.entries.getOrElse(changedKind.toInt()) { PresetKind.PRINT },
                changes = unsavedChanges.map(NativePresetChange::toChange),
                canTransfer = canTransfer,
                saveName = saveName,
                saveNameCopySuffix = saveNameCopySuffix,
                saveCanOverwrite = saveCanOverwrite,
                presetName = changedPreset,
                transferDropped = transferDropped.toList(),
                cancelSelects = cancelSelects,
            )
        }
        return PresetsOutcome.Success(toPresets())
    }

    private fun NativePresetState.toPresets(): Presets = Presets(
        selection = SlicingProfileSelection(
            printer = ProfileId(printer),
            filament = ProfileId(filament),
            process = ProfileId(process),
            filaments = filamentSlots.map(::ProfileId),
        ),
        setupRequired = setupRequired,
        printers = printers.map { it.toItem() },
        filaments = filaments.map { it.toItem() },
        processes = processes.map { it.toItem() },
        tabPrinters = tabPrinters.map { it.toItem() },
        tabFilaments = tabFilaments.map { it.toItem() },
        filamentColors = filamentColors.toList(),
        filamentMultiColors = filamentMultiColors.toList(),
        filamentColorTypes = filamentColorTypes.toList(),
        filamentTypes = filamentTypes.toList(),
        filamentDisplayTypes = filamentDisplayTypes.toList(),
        nozzleDiameters = nozzleDiameters.toList(),
        nozzleDiameter = nozzleDiameter,
        bedTypes = bedTypeValues.zip(bedTypeLabels, ::BedTypeChoice),
        bedType = bedType,
        bedTypeSelectable = bedTypeSelectable,
        plateBedTypeSelectable = plateBedTypeSelectable,
        multiMaterialButtons = multiMaterialButtons,
        i3Structure = i3Structure,
        sequentialPrint = sequentialPrint,
        minLayerHeights = minLayerHeights.toList(),
        printerCover = printerCover,
        nozzleType = nozzleType,
        extruderCount = extruderCount,
        pelletPrinter = pelletPrinter,
        physicalFilaments = physicalFilaments,
        mixedFilaments = mixedFilaments.map { slot ->
            MixedFilamentSlot(slot = slot.slot, mix = slot.mix.toMix(), broken = slot.broken, ramp = slot.ramp.toList())
        },
        imexModes = imexModes.indices.map { index ->
            ImexModeChoice(imexModes[index], ImexModeKind.entries.getOrElse(imexModeKinds.getOrElse(index) { 0 }) { ImexModeKind.PRIMARY })
        },
        imexProcessMode = imexProcessMode,
        imexPhysicalExtruderMap = imexPhysicalExtruderMap.toList(),
        extruderCards = extruderCards.map { card ->
            ExtruderCard(
                extruder = card.extruder,
                title = card.title,
                diameters = card.diameters.toList(),
                diameter = card.diameter,
                flowTypes = card.flowTypes.indices.map { NozzleFlowType(card.flowTypes[it], card.flowLabels.getOrElse(it) { "" }) },
                flowType = card.flowType,
                flowShown = card.flowShown,
                ams4 = card.ams4,
                ams1 = card.ams1,
            )
        },
    )

    private fun MixedFilament.toNative() = NativeMixedFilament(
        components = components.toIntArray(),
        ratios = ratios.toIntArray(),
        gradient = gradient,
        gradientDirection = gradientDirection,
        perPartGradient = perPartGradient,
        curve = gradientCurve.flatMap { listOf(it.x, it.y, it.tangentIn, it.tangentOut) }.toDoubleArray(),
    )

    private fun NativeMixedFilament.toMix() = MixedFilament(
        components = components.toList(),
        ratios = ratios.toList(),
        gradient = gradient,
        gradientDirection = gradientDirection,
        perPartGradient = perPartGradient,
        gradientCurve = curve.toList().chunked(4).filter { it.size == 4 }.map { GradientPoint(it[0], it[1], it[2], it[3]) },
    )

    private fun NativePresetItem.toItem() = PresetListItem(
        name = name,
        label = label,
        group = when (group) {
            NativePresetGroup.USER -> PresetGroup.USER
            NativePresetGroup.BUNDLE -> PresetGroup.BUNDLE
            NativePresetGroup.PROJECT -> PresetGroup.PROJECT
            NativePresetGroup.UNSUPPORTED -> PresetGroup.UNSUPPORTED
            else -> PresetGroup.SYSTEM
        },
        subgroup = subgroup,
        subgroupMsgid = subgroupMsgid,
        selected = selected,
        color = color,
    )

    private fun NativeModelInspection.toOutcome(mesh: ScenePath): ModelInspectionOutcome {
        if (status != NativeSceneStatus.SUCCESS) {
            return ModelInspectionOutcome.Failure(message.ifBlank { "OrcaSlicer could not read the model" })
        }
        return ModelInspectionOutcome.Success(toInspection(mesh))
    }

    private fun NativeModelInspection.toInspection(mesh: ScenePath) = ModelInspection(
        facetCount = facetCount,
        openEdges = openEdges,
        volume = volume,
        dimensions = ModelDimensions(sizeX, sizeY, sizeZ),
        boxCenter = boxCenter.toVector(),
        mesh = mesh,
        placement = Transform3(instanceMatrix.toList()),
        fit = when (volumeState) {
            NativeVolumeState.INSIDE -> BuildVolumeFit.INSIDE
            NativeVolumeState.PARTLY_OUTSIDE -> BuildVolumeFit.PARTLY_OUTSIDE
            else -> BuildVolumeFit.OUTSIDE
        },
        boundingSphere = BoundingSphere(sphereCenter.toVector(), sphereRadius),
        rotationDegrees = rotationDegrees.toVector(),
        unscaledDimensions = ModelDimensions(unscaledSize[0], unscaledSize[1], unscaledSize[2]),
        localDimensions = ModelDimensions(localSize[0], localSize[1], localSize[2]),
    )

    /** TextureImportQuestion in orca_engine_adapter.hpp. */
    private fun NativeTextureImportQuestion.toQuestion() = TextureImportQuestion(
        filaments = filaments.map { entry ->
            TextureFilamentEntry(
                kind = TextureFilamentKind.entries.getOrElse(entry.kind.toInt()) { TextureFilamentKind.EXISTING_PHYSICAL },
                projectIndex = entry.projectIndex,
                color = entry.color,
                name = entry.name,
                type = entry.type,
                presetName = entry.presetName,
                mixedComponents = entry.mixedComponents.toList(),
                mixedRatios = entry.mixedRatios.toList(),
            )
        },
        defaultPreset = defaultPreset,
        originalMesh = originalMesh.takeIf(String::isNotEmpty)?.let(::ScenePath),
        originalColors = originalColors.takeIf(String::isNotEmpty)?.let(::ScenePath),
        originalTexture = originalTexture.takeIf(String::isNotEmpty)?.let(::ScenePath),
    )

    /** ImportedModels in orca_engine_adapter.hpp. */
    private fun NativeImportedModels.toOutcome(): ModelLoadOutcome {
        val shown = notices.map { it.toDialog() }
        return when {
            status != NativeSceneStatus.SUCCESS ->
                ModelLoadOutcome.Failure(message.ifBlank { "OrcaSlicer could not load the file" }, shown)
            cancelled -> ModelLoadOutcome.Cancelled(shown)
            hasQuestion -> ModelLoadOutcome.Question(question.toDialog(), shown)
            stepMesh -> ModelLoadOutcome.StepMesh(StepMeshOptions(stepLinearDeflection, stepAngleDeflection, stepSplitCompound), shown, stepFile)
            texture -> ModelLoadOutcome.Texture(textureQuestion.toQuestion(), shown, textureFile)
            else -> ModelLoadOutcome.Success(
                objects = objects.map { it.toLoadedObject() },
                notices = shown,
                appended = appended,
                selectedVolume = selectedVolume.takeIf { it >= 0 },
                project = if (!project) {
                    null
                } else {
                    LoadedProject(
                        plates = plates.map { it.toProjectPlate() }.ifEmpty { listOf(ProjectPlate()) },
                        info = projectInfo.takeIf(String::isNotEmpty)?.let(::ScenePath),
                    )
                },
                presetsChanged = presetsChanged,
                calibration = calibration?.toParams(),
                plateCount = plateCount,
                splitToObjects = splitToObjects,
                failed = failed.toList(),
                layerGcodes = layerGcodes.toProjectPlate().layerGcodes,
                mixedFilaments = mixedFilaments.map { it.toMix() },
            )
        }
    }

    private fun NativeCalibration.toParams() = CalibrationParams(
        mode = CalibrationMode.entries[mode.toInt()],
        start = start,
        end = end,
        step = step,
        printNumbers = printNumbers,
        freqStartX = freqStartX,
        freqEndX = freqEndX,
        freqStartY = freqStartY,
        freqEndY = freqEndY,
        testModel = testModel,
        shaperType = shaperType,
        accelerations = accelerations.toList(),
        speeds = speeds.toList(),
        extruderId = extruderId,
        vfaLayerHeight = vfaLayerHeight,
        nozzleBasedResize = nozzleBasedResize,
    )

    /** ProjectPlate in orca_engine_adapter.hpp. */
    private fun ProjectPlate.toNative() = NativeProjectPlate(
        name = name,
        locked = locked,
        settingKeys = settings.keys(),
        settingValues = settings.values(),
        layerGcodeHeights = layerGcodes.map(LayerGcode::printZ).toDoubleArray(),
        layerGcodeTypes = layerGcodes.map { it.type.ordinal.toLong() }.toLongArray(),
        layerGcodeExtruders = layerGcodes.map(LayerGcode::extruder).toIntArray(),
        layerGcodeColors = layerGcodes.map(LayerGcode::color).toTypedArray(),
        layerGcodeExtras = layerGcodes.map(LayerGcode::extra).toTypedArray(),
        thumbnailWidth = thumbnail?.size?.width ?: 0,
        thumbnailHeight = thumbnail?.size?.height ?: 0,
        thumbnailPath = thumbnail?.path?.value.orEmpty(),
        noLightThumbnailPath = noLightThumbnail?.path?.value.orEmpty(),
        topThumbnailPath = topThumbnail?.path?.value.orEmpty(),
        pickThumbnailPath = pickThumbnail?.path?.value.orEmpty(),
        sliceInfoPath = sliceInfo?.value.orEmpty(),
        gcodePath = gcode?.value.orEmpty(),
    )

    private fun NativeProjectPlate.toProjectPlate() = ProjectPlate(
        name = name,
        locked = locked,
        settings = ModelSettings(settingKeys.zip(settingValues).toMap()),
        layerGcodes = layerGcodeHeights.indices.map { index ->
            LayerGcode(
                printZ = layerGcodeHeights[index],
                type = LayerGcodeType.entries[layerGcodeTypes[index].toInt()],
                extruder = layerGcodeExtruders[index],
                color = layerGcodeColors[index],
                extra = layerGcodeExtras[index],
            )
        },
        // A plate of a project of no objects with its G-code (load_gcode_files()).
        gcode = gcodePath.takeIf { it.isNotEmpty() }?.let(::OutputPath),
    )

    private fun NativeImportedObject.toLoadedObject(): LoadedObject {
        val mesh = ScenePath(meshPath)
        return LoadedObject(
            name = name,
            source = ModelPath(modelPath),
            frame = Transform3(matrix.toList()),
            parts = partPaths.indices.map { part ->
                ObjectPart(
                    shape = "",
                    type = VolumeType.entries[partTypes[part].toInt()],
                    mesh = ScenePath(partPaths[part]),
                    placement = Transform3(partMatrices.slice(16 * part until 16 * (part + 1))),
                    settings = ModelSettings(partSettingKeys[part].zip(partSettingValues[part]).toMap()),
                    source = ModelPath(partPaths[part]),
                    name = partNames[part],
                    painted = PaintedFacets(partPainted[part]),
                    splittable = partSplittable[part],
                    convertedFromInches = partFromInches[part],
                    convertedFromMeters = partFromMeters[part],
                    inputFile = partInputFiles[part],
                    cutInfo = CutInfo.of(partCutInfo, CutInfo.SIZE * part),
                    emboss = embossData(partEmboss[part], partEmbossKinds[part]),
                    origin = VolumeOrigin.of(partOrigins, VolumeOrigin.SIZE * part),
                    meshErrors = MeshErrors.of(partMeshErrors, MeshErrors.SIZE * part),
                )
            },
            settings = ModelSettings(settingKeys.zip(settingValues).toMap()),
            volume = ObjectVolume(
                name = volumeName,
                settings = ModelSettings(volumeSettingKeys.zip(volumeSettingValues).toMap()),
                splittable = volumeSplittable,
                convertedFromInches = volumeFromInches,
                convertedFromMeters = volumeFromMeters,
                inputFile = volumeInputFile,
                cutInfo = CutInfo.of(volumeCutInfo),
                emboss = embossData(volumeEmboss, volumeEmbossKind),
                origin = VolumeOrigin.of(volumeOrigin),
                meshErrors = MeshErrors.of(volumeMeshErrors),
            ),
            cutId = CutId.of(cutId),
            instances = instances.mapIndexed { index, instance ->
                PlateInstance(
                    instance.toInspection(mesh),
                    autoDrop = autoDrops[index],
                    printable = printables[index],
                    assemble = assembleMatrices.takeIf { assembled.getOrElse(index) { false } && it.size >= 16 * (index + 1) }
                        ?.let { Transform3(it.copyOfRange(16 * index, 16 * (index + 1)).toList()) },
                    offsetToAssembly = offsetsToAssembly.takeIf { it.size >= 3 * (index + 1) }
                        ?.let { Vector3(it[3 * index], it[3 * index + 1], it[3 * index + 2]) }
                        ?.takeUnless { it == Vector3(0.0, 0.0, 0.0) },
                )
            },
            painted = PaintedFacets(painted),
            layerRanges = rangeSettingKeys.indices.map { range ->
                LayerRange(
                    bottom = rangeHeights[2 * range],
                    top = rangeHeights[2 * range + 1],
                    settings = ModelSettings(rangeSettingKeys[range].zip(rangeSettingValues[range]).toMap()),
                )
            },
            inputFile = inputFile,
            layerHeightProfile = layerHeightProfile.toList(),
            brimPoints = BrimPoint.of(brimPoints),
            originTranslation = originTranslation.takeIf { it.size == 3 }?.let { Vector3(it[0], it[1], it[2]) } ?: Vector3(0.0, 0.0, 0.0),
        )
    }

    private fun start(): EngineStatus {
        val version = EngineVersion(NativeBindings.engineVersion())
        val directories = OrcaAssets.materialize(applicationContext)
        val error = NativeBindings.initialize(
            dataDir = directories.data.absolutePath,
            resourcesDir = directories.resources.absolutePath,
            temporaryDir = directories.temporary.absolutePath,
        )
        return EngineStatus(version = version, ready = error == null, message = error)
    }


    private fun DoubleArray.toVector() = Vector3(this[0], this[1], this[2])

    private fun DoubleArray.toPoints() = (indices step 2).map { Point2(this[it], this[it + 1]) }

    private fun FloatArray.toPoints() = (indices step 2).map { Point2(this[it].toDouble(), this[it + 1].toDouble()) }

    private fun progress(jobId: SliceJobId, percent: Int, message: String): SliceProgress {
        val clamped = percent.coerceIn(0, 100)
        val stage = when {
            clamped >= 100 -> SliceStage.COMPLETED
            clamped >= GCODE_EXPORT_PERCENT -> SliceStage.GENERATING_GCODE
            else -> SliceStage.SLICING
        }
        return SliceProgress(jobId, clamped / 100f, stage, message.ifBlank { null })
    }

    private fun outcome(request: SliceRequest, result: NativeSliceResult): SliceOutcome =
        when (result.status) {
            NativeSliceResult.SUCCESS -> SliceOutcome.Success(
                jobId = request.jobId,
                gcodePath = OutputPath(request.output.value),
                statistics = SliceStatistics(
                    layerCount = result.layerCount.toInt(),
                    estimatedPrintTimeSeconds = result.estimatedPrintTimeSeconds,
                    filamentMillimeters = result.filamentMicrometers / 1_000.0,
                    cost = result.totalCost,
                    filaments = filamentUsagesOf(result.filaments, result.filamentAmounts),
                    stealthPrintTimeSeconds = result.stealthPrintTimeSeconds,
                ),
                toolpaths = request.toolpaths?.takeIf { result.toolpathsWritten },
                wipeTower = request.wipeTower?.takeIf { result.wipeTowerWritten },
                sliceInfo = request.sliceInfo?.takeIf { result.sliceInfoWritten },
                layerGcodeRules = LayerGcodeRules(
                    sequential = result.sequential,
                    canChangeFilament = result.canChangeFilament,
                    hasTemplate = result.hasTemplate,
                    spiralVase = result.spiralVase,
                    topZ = result.topZ,
                ),
                outputName = result.outputName,
                outputNameError = result.outputNameError,
                notices = result.notices.map { notice ->
                    SliceNotice(
                        level = SliceNoticeLevel.entries.getOrElse(notice.level.toInt()) { SliceNoticeLevel.WARNING },
                        text = notice.text.map { it.toText() },
                        objectIndex = notice.objectIndex,
                        instanceIndex = notice.instanceIndex,
                        stepWarning = notice.stepWarning,
                    )
                },
                printReady = result.printReady,
                postProcessSkipped = result.postProcessSkipped,
                primeTowerOutside = result.primeTowerOutside,
                addLineNumber = result.addLineNumber,
                patternGcodes = result.patternGcodeHeights.indices.map { index ->
                    LayerGcode(
                        printZ = result.patternGcodeHeights[index],
                        type = LayerGcodeType.entries[result.patternGcodeTypes[index].toInt()],
                        extruder = result.patternGcodeExtruders[index],
                        color = result.patternGcodeColors[index],
                        extra = result.patternGcodeExtras[index],
                    )
                }.takeIf { result.patternGcodesSet },
            )

            NativeSliceResult.CANCELLED -> SliceOutcome.Cancelled(request.jobId)
            NativeSliceResult.BUSY -> failure(request, SliceFailureCode.ENGINE_BUSY, result.message, recoverable = true)
            NativeSliceResult.OUTPUT_WRITE_FAILED ->
                failure(request, SliceFailureCode.OUTPUT_WRITE_FAILED, result.message, recoverable = true)

            NativeSliceResult.PROFILE_NOT_FOUND ->
                failure(request, SliceFailureCode.PROFILE_NOT_FOUND, result.message, recoverable = true)

            NativeSliceResult.MODEL_READ_FAILED ->
                failure(request, SliceFailureCode.MODEL_READ_FAILED, result.message, recoverable = true)

            NativeSliceResult.INVALID_PRINT ->
                failure(request, SliceFailureCode.INVALID_PRINT, result.message, recoverable = true)

            NativeSliceResult.ENGINE_NOT_READY ->
                failure(request, SliceFailureCode.ENGINE_UNAVAILABLE, result.message, recoverable = false)

            NativeSliceResult.SLICING_ERROR ->
                failure(request, SliceFailureCode.SLICING_ERROR, result.message, recoverable = true, objectIndices = result.errorObjects.toList())

            else -> failure(request, SliceFailureCode.SLICING_FAILED, result.message, recoverable = false)
        }

    private fun failure(
        request: SliceRequest,
        code: SliceFailureCode,
        message: String,
        recoverable: Boolean,
        objectIndices: List<Int> = emptyList(),
    ) = SliceOutcome.Failure(
        jobId = request.jobId,
        code = code,
        message = message.ifBlank { code.name },
        recoverable = recoverable,
        objectIndices = objectIndices,
    )

    companion object {
        /** Print::export_gcode reports 80 % when G-code generation starts. */
        private const val GCODE_EXPORT_PERCENT = 80

        /** Orca's resources/handy_models. */
        private const val HANDY_MODELS = "handy_models"

        /**
         * decode_color() in OrcaSlicer's libslic3r/Color.cpp: "#RRGGBB" or
         * "#RRGGBBAA"; anything else is the default filament colour, #F2754E.
         */
        internal fun decodeColor(hex: String): ColorRgba {
            val digits = hex.removePrefix("#")
            if (!hex.startsWith("#") || (digits.length != 6 && digits.length != 8) || digits.any { Character.digit(it, 16) < 0 }) {
                return decodeColor(DEFAULT_FILAMENT_COLOUR)
            }
            fun channel(index: Int) = digits.substring(index * 2, index * 2 + 2).toInt(16) / 255f
            return ColorRgba(channel(0), channel(1), channel(2), if (digits.length == 8) channel(3) else 1f)
        }

        private const val DEFAULT_FILAMENT_COLOUR = "#F2754E"
    }
}

/** The bridge takes an empty path for the built-in calibration cube. */
private fun ModelSource.nativePath(): String = when (this) {
    is ModelSource.LocalFile -> path.value
    is ModelSource.BuiltIn -> ""
}

/** The objects of a plate as the bridge takes them. */
private fun nativePlate(objects: List<PlacedModel>): NativePlate {
    val instances = objects.flatMap(PlacedModel::instances)
    val parts = objects.flatMap(PlacedModel::parts)
    val ranges = objects.flatMap(PlacedModel::layerRanges)
    return NativePlate(
        modelPaths = Array(objects.size) { objects[it].model.nativePath() },
        instanceCounts = IntArray(objects.size) { objects[it].instances.size },
        placements = instances.flatMap { it.placement.columns }.toDoubleArray(),
        autoDrops = BooleanArray(instances.size) { instances[it].autoDrop },
        printable = BooleanArray(instances.size) { instances[it].printable },
        settingKeys = Array(objects.size) { objects[it].settings.keys() },
        settingValues = Array(objects.size) { objects[it].settings.values() },
        partCounts = IntArray(objects.size) { objects[it].parts.size },
        partShapes = Array(parts.size) { parts[it].shape },
        partTypes = LongArray(parts.size) { parts[it].type.ordinal.toLong() },
        partMatrices = parts.flatMap { it.placement.columns }.toDoubleArray(),
        partSettingKeys = Array(parts.size) { parts[it].settings.keys() },
        partSettingValues = Array(parts.size) { parts[it].settings.values() },
        painted = Array(objects.size) { objects[it].painted.value },
        partPainted = Array(parts.size) { parts[it].painted.value },
        rangeCounts = IntArray(objects.size) { objects[it].layerRanges.size },
        rangeHeights = ranges.flatMap { listOf(it.bottom, it.top) }.toDoubleArray(),
        rangeSettingKeys = Array(ranges.size) { ranges[it].settings.keys() },
        rangeSettingValues = Array(ranges.size) { ranges[it].settings.values() },
        // No transformation has a zero last row, so zeros stand for none.
        objectMatrices = objects.flatMap { it.frame?.columns ?: List(16) { 0.0 } }.toDoubleArray(),
        partSources = Array(parts.size) { parts[it].source?.value.orEmpty() },
        partNames = Array(parts.size) { parts[it].name },
        volumeSettingKeys = Array(objects.size) { objects[it].volume.settings.keys() },
        volumeSettingValues = Array(objects.size) { objects[it].volume.settings.values() },
        volumeFromInches = BooleanArray(objects.size) { objects[it].volume.convertedFromInches },
        volumeFromMeters = BooleanArray(objects.size) { objects[it].volume.convertedFromMeters },
        partFromInches = BooleanArray(parts.size) { parts[it].convertedFromInches },
        partFromMeters = BooleanArray(parts.size) { parts[it].convertedFromMeters },
        names = Array(objects.size) { objects[it].name },
        volumeNames = Array(objects.size) { objects[it].volume.name },
        volumeInputFiles = Array(objects.size) { objects[it].volume.inputFile },
        partInputFiles = Array(parts.size) { parts[it].inputFile },
        cutIds = objects.flatMap { (it.cutId?.values() ?: LongArray(CutId.SIZE)).asList() }.toLongArray(),
        volumeCutInfo = objects.flatMap { it.volume.cutInfo.values().asList() }.toDoubleArray(),
        partCutInfo = parts.flatMap { it.cutInfo.values().asList() }.toDoubleArray(),
        partShapeSizes = Array(parts.size) { parts[it].shapeSize.toDoubleArray() },
        layerHeightProfiles = Array(objects.size) { objects[it].layerHeightProfile.toDoubleArray() },
        brimPoints = Array(objects.size) { with(BrimPoint) { objects[it].brimPoints.values() } },
        assembleMatrices = instances.flatMap { it.assemble?.columns ?: List(16) { 0.0 } }.toDoubleArray(),
        assembled = BooleanArray(instances.size) { instances[it].assemble != null },
        offsetsToAssembly = instances.flatMap { it.offsetToAssembly?.let { offset -> listOf(offset.x, offset.y, offset.z) } ?: listOf(0.0, 0.0, 0.0) }
            .toDoubleArray(),
        volumeEmboss = Array(objects.size) { objects[it].volume.emboss?.file?.value.orEmpty() },
        partEmboss = Array(parts.size) { parts[it].emboss?.file?.value.orEmpty() },
        volumeOrigins = objects.flatMap { it.volume.origin.values().asList() }.toDoubleArray(),
        partOrigins = parts.flatMap { it.origin.values().asList() }.toDoubleArray(),
        volumeMeshErrors = objects.flatMap { it.volume.meshErrors.values().asList() }.toLongArray(),
        partMeshErrors = parts.flatMap { it.meshErrors.values().asList() }.toLongArray(),
        originTranslations = objects.flatMap { listOf(it.originTranslation.x, it.originTranslation.y, it.originTranslation.z) }.toDoubleArray(),
    )
}

/** The text or the SVG a volume was embossed from, as the bridge hands it over (EmbossKind of orca_engine_adapter.hpp). */
private fun embossData(file: String, kind: Long): EmbossData? = when (kind) {
    EMBOSS_TEXT -> EmbossData(ScenePath(file), EmbossKind.TEXT)
    EMBOSS_SVG -> EmbossData(ScenePath(file), EmbossKind.SVG)
    else -> null
}.takeIf { file.isNotEmpty() }

private const val EMBOSS_TEXT = 1L
private const val EMBOSS_SVG = 2L

private fun TextStyle.toNative() = NativeTextStyle(
    name = name,
    fontPath = fontPath,
    sizeInMm = sizeInMm,
    perGlyph = perGlyph,
    horizontalAlign = horizontalAlign.ordinal,
    verticalAlign = verticalAlign.ordinal,
    charGap = charGap?.toDouble() ?: Double.NaN,
    lineGap = lineGap?.toDouble() ?: Double.NaN,
    boldness = boldness ?: Double.NaN,
    skew = skew ?: Double.NaN,
    collectionNumber = collectionNumber?.toDouble() ?: Double.NaN,
    family = family,
    faceName = faceName,
    style = style,
    weight = weight,
    depth = depth,
    useSurface = useSurface,
    angle = angle ?: Double.NaN,
    distance = distance ?: Double.NaN,
)

private fun Double.orNull(): Double? = takeUnless(Double::isNaN)

private fun NativeTextStyle.toStyle() = TextStyle(
    name = name,
    fontPath = fontPath,
    sizeInMm = sizeInMm,
    perGlyph = perGlyph,
    horizontalAlign = TextHorizontalAlign.entries.getOrElse(horizontalAlign) { TextHorizontalAlign.CENTER },
    verticalAlign = TextVerticalAlign.entries.getOrElse(verticalAlign) { TextVerticalAlign.CENTER },
    charGap = charGap.orNull()?.toInt(),
    lineGap = lineGap.orNull()?.toInt(),
    boldness = boldness.orNull(),
    skew = skew.orNull(),
    collectionNumber = collectionNumber.orNull()?.toInt(),
    family = family,
    faceName = faceName,
    style = style,
    weight = weight,
    depth = depth,
    useSurface = useSurface,
    angle = angle.orNull(),
    distance = distance.orNull(),
)

/** EmbossPlacement as the bridge takes it: empty arrays for what it leaves out. */
private fun Vector3?.toNative(): DoubleArray = this?.let { doubleArrayOf(it.x, it.y, it.z) } ?: DoubleArray(0)

private fun Point2?.toNative(): DoubleArray = this?.let { doubleArrayOf(it.x, it.y) } ?: DoubleArray(0)

/** The overrides of an object or of the plate, as parallel arrays for the bridge. */
private fun ModelSettings.keys(): Array<String> = values.keys.toTypedArray()

private fun ModelSettings.values(): Array<String> = values.values.toTypedArray()

/** The overrides of every selected object, one pair of arrays each. */
private fun List<ModelSettings>.keys(): Array<Array<String>> = Array(size) { this[it].keys() }

private fun List<ModelSettings>.values(): Array<Array<String>> = Array(size) { this[it].values() }

/** ObjectCut's flags in the order the native bridge reads them. */
private fun ObjectCut.flags() = booleanArrayOf(keepUpper, keepLower, keepAsParts, placeOnCutUpper, placeOnCutLower, flipUpper, flipLower)

private fun DoubleArray.toVector() = Vector3(this[0], this[1], this[2])

/** TextureLayerSettings as the bridge takes it: the enums by their order, which is the engine's. */
private fun TextureLayerSettings.toNative() = NativeTextureLayerSettings(
    slot = slot,
    name = name,
    depth = depth,
    tileSize = tileSize,
    rotation = rotation,
    midlevel = midlevel,
    smoothing = smoothing,
    edgeFade = edgeFade,
    edgeFadeAmount = edgeFadeAmount,
    invert = invert,
    tile = tile,
    tileMethod = tileMethod.ordinal,
    projection = projection.ordinal,
    blend = blend.ordinal,
    viewProjective = viewProjective,
    color = color,
    offsetU = offsetU,
    offsetV = offsetV,
)

private fun NativeTextureLayerSettings.toSettings() = TextureLayerSettings(
    slot = slot,
    name = name,
    depth = depth,
    tileSize = tileSize,
    rotation = rotation,
    midlevel = midlevel,
    smoothing = smoothing,
    edgeFade = edgeFade,
    edgeFadeAmount = edgeFadeAmount,
    invert = invert,
    tile = tile,
    tileMethod = TextureTileMethod.entries.getOrElse(tileMethod) { TextureTileMethod.REPEAT },
    projection = TextureProjection.entries.getOrElse(projection) { TextureProjection.TRIPLANAR },
    blend = TextureBlend.entries.getOrElse(blend) { TextureBlend.ADD },
    viewProjective = viewProjective,
    color = color,
    offsetU = offsetU,
    offsetV = offsetV,
)

/** TextureLayerState's anchor: its plane point, u, v and normal, three values each; none when it is empty. */
private fun DoubleArray.toTextureAnchor(): TextureAnchor? =
    takeIf { it.size >= 12 }?.let { TextureAnchor(Vector3(it[0], it[1], it[2]), Vector3(it[3], it[4], it[5]), Vector3(it[6], it[7], it[8]), Vector3(it[9], it[10], it[11])) }

private fun TextureStackOptions.toNative() = NativeTextureStackOptions(
    displaceBorder = displaceBorder,
    smoothEnabled = smoothEnabled,
    smoothStrength = smoothStrength,
    smoothIterations = smoothIterations,
    smoothSkipBorder = smoothSkipBorder,
    pipelineV2 = pipelineV2,
    panelMode = panelMode,
    activeSlot = activeSlot,
    colorMix = colorMix,
    colorMixCount = colorMixCount,
    colorDespeckle = colorDespeckle,
)

private fun NativeTextureStackOptions.toOptions() = TextureStackOptions(
    displaceBorder = displaceBorder,
    smoothEnabled = smoothEnabled,
    smoothStrength = smoothStrength,
    smoothIterations = smoothIterations,
    smoothSkipBorder = smoothSkipBorder,
    pipelineV2 = pipelineV2,
    panelMode = panelMode,
    activeSlot = activeSlot,
    colorMix = colorMix,
    colorMixCount = colorMixCount,
    colorDespeckle = colorDespeckle,
)

/** TextureImageAdjust as the bridge takes it: brightness, contrast, sharpness, blur, hue. */
private fun TextureImageAdjust.toNative() = doubleArrayOf(brightness, contrast, sharpness, blur, hue)

/** TextureJob as the bridge takes it (TextureJobKind). */
private fun TextureJob.toNative(): NativeTextureJob = when (this) {
    is TextureJob.Bake -> NativeTextureJob(
        NativeTextureJob.BAKE,
        adjustSlot = adjustSlot,
        adjust = adjust.toNative(),
        layer = layer?.toNative(),
        options = options?.toNative(),
        hasQuality = refineMm != null || budgetK != null,
        refineMm = refineMm ?: 0.0,
        budgetK = budgetK ?: -1,
    )
    is TextureJob.Remesh -> NativeTextureJob(NativeTextureJob.REMESH, remeshEdgeMm = edgeMm, remeshSharpDeg = sharpDeg)
    is TextureJob.Subdivide -> NativeTextureJob(NativeTextureJob.SUBDIVIDE, subdivideCount = count)
    is TextureJob.SubdivideAdaptive -> NativeTextureJob(
        NativeTextureJob.SUBDIVIDE_ADAPTIVE,
        subdivTargetMm = targetMm,
        subdivDetailMm = detailMm,
        subdivMinEdgeMm = minEdgeMm,
        subdivBorderMm = borderMm,
        subdivFeature = feature,
        subdivBudgetK = budgetK,
        subdivColorMm = colorMm,
    )
    TextureJob.Smooth -> NativeTextureJob(NativeTextureJob.SMOOTH)
    is TextureJob.AdjustImage -> NativeTextureJob(NativeTextureJob.ADJUST_IMAGE, adjustSlot = slot, adjust = adjust.toNative())
    is TextureJob.View -> NativeTextureJob(
        when (kind) {
            TextureViewKind.FAST -> NativeTextureJob.FAST
            TextureViewKind.CHECKER -> NativeTextureJob.CHECKER
            TextureViewKind.DISTORTION -> NativeTextureJob.DISTORTION
        },
        layer = layer?.toNative(),
        slot = slot,
    )
    is TextureJob.UvEditor -> NativeTextureJob(
        NativeTextureJob.UV_EDITOR,
        slot = slot,
        uvPane = pane,
        uvGeneration = generation,
        uvRay = pick?.toNative() ?: DoubleArray(0),
        uvInstance = instance,
        uvAnchor = anchor,
    )
}

/** A ray as TextureUvEdit::ray and TextureJob::uv_ray take it: its origin, then its direction. */
private fun PaintRay.toNative() = doubleArrayOf(origin.x, origin.y, origin.z, direction.x, direction.y, direction.z)

private fun NativeTextureLibraryEntry.toEntry() = TextureLibraryEntry(name, path, user)

/** OrcaSlicer's messages are written in English, which has no catalogue. */
private const val ENGLISH_CATALOG = "en"

/** The values NativeBindings.profileUpdates() gives each update. */
private const val PROFILE_UPDATE_FIELDS = 4

/** The values NativeBindings.describeObjectMasses() gives each solid: mass, volume, center and spread. */
private const val OBJECT_MASS_VALUES = 14

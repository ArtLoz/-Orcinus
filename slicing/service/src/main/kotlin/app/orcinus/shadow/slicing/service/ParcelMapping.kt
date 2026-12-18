package app.orcinus.shadow.slicing.service

import app.orcinus.shadow.core.model.ArrangeSettings
import app.orcinus.shadow.core.model.AssemblyMode
import app.orcinus.shadow.core.model.Axis
import app.orcinus.shadow.core.model.BedLogo
import app.orcinus.shadow.core.model.BedLogoKind
import app.orcinus.shadow.core.model.BedTypeChoice
import app.orcinus.shadow.core.model.BeltPurgeTowerOutcome
import app.orcinus.shadow.core.model.BoundingSphere
import app.orcinus.shadow.core.model.BrimEarsOutcome
import app.orcinus.shadow.core.model.BrimEarsSetup
import app.orcinus.shadow.core.model.BrimPoint
import app.orcinus.shadow.core.model.BuildVolumeFit
import app.orcinus.shadow.core.model.BuildVolumeShape
import app.orcinus.shadow.core.model.BuiltInModel
import app.orcinus.shadow.core.model.CalibrationMode
import app.orcinus.shadow.core.model.CalibrationParams
import app.orcinus.shadow.core.model.CalibrationPrinter
import app.orcinus.shadow.core.model.CalibrationPrinterOutcome
import app.orcinus.shadow.core.model.ColorDecomposeMode
import app.orcinus.shadow.core.model.ColorDecomposeResult
import app.orcinus.shadow.core.model.ColorDecomposition
import app.orcinus.shadow.core.model.ColorRgba
import app.orcinus.shadow.core.model.CopyClearance
import app.orcinus.shadow.core.model.CopyIndex
import app.orcinus.shadow.core.model.DecomposeBaseColor
import app.orcinus.shadow.core.model.DecomposeComponent
import app.orcinus.shadow.core.model.DecomposeMissingComponent
import app.orcinus.shadow.core.model.ExclusionVolume
import app.orcinus.shadow.core.model.PaintRay
import app.orcinus.shadow.core.model.StandardRecipe
import app.orcinus.shadow.core.model.colorsOf
import app.orcinus.shadow.core.model.cornerCounts
import app.orcinus.shadow.core.model.corners
import app.orcinus.shadow.core.model.exclusionVolumesOf
import app.orcinus.shadow.core.model.toComponents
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
import app.orcinus.shadow.core.model.FilamentColorCode
import app.orcinus.shadow.core.model.FilamentColorCodes
import app.orcinus.shadow.core.model.FilamentColorCodesOutcome
import app.orcinus.shadow.core.model.FilamentColorType
import app.orcinus.shadow.core.model.EmbossData
import app.orcinus.shadow.core.model.EmbossKind
import app.orcinus.shadow.core.model.EmbossPlacement
import app.orcinus.shadow.core.model.EmbossVolume
import app.orcinus.shadow.core.model.EmbossVolumeOutcome
import app.orcinus.shadow.core.model.EngineStatus
import app.orcinus.shadow.core.model.EngineVersion
import app.orcinus.shadow.core.model.FilamentUsage
import app.orcinus.shadow.core.model.FlatteningPlane
import app.orcinus.shadow.core.model.FlatteningPlanesOutcome
import app.orcinus.shadow.core.model.FlushOption
import app.orcinus.shadow.core.model.FlushVolumes
import app.orcinus.shadow.core.model.FlushVolumesOutcome
import app.orcinus.shadow.core.model.FontFace
import app.orcinus.shadow.core.model.GradientPoint
import app.orcinus.shadow.core.model.LayerEditing
import app.orcinus.shadow.core.model.LayerEditingOutcome
import app.orcinus.shadow.core.model.LayerGcode
import app.orcinus.shadow.core.model.LayerGcodeRules
import app.orcinus.shadow.core.model.LayerGcodeType
import app.orcinus.shadow.core.model.LayerRange
import app.orcinus.shadow.core.model.LoadedObject
import app.orcinus.shadow.core.model.LoadedProject
import app.orcinus.shadow.core.model.Manipulation
import app.orcinus.shadow.core.model.MeasureAngle
import app.orcinus.shadow.core.model.MeasureAssembly
import app.orcinus.shadow.core.model.MeasureDistance
import app.orcinus.shadow.core.model.MeasureEdit
import app.orcinus.shadow.core.model.MeasureEditOutcome
import app.orcinus.shadow.core.model.MeasureFeature
import app.orcinus.shadow.core.model.MeasureFeatureType
import app.orcinus.shadow.core.model.MeasureHover
import app.orcinus.shadow.core.model.MeasureHoverOutcome
import app.orcinus.shadow.core.model.MeasureOutcome
import app.orcinus.shadow.core.model.MeasurePlaneMesh
import app.orcinus.shadow.core.model.MeasureRay
import app.orcinus.shadow.core.model.MeasureResult
import app.orcinus.shadow.core.model.MeasureSelection
import app.orcinus.shadow.core.model.MeasuredVolume
import app.orcinus.shadow.core.model.Measurement
import app.orcinus.shadow.core.model.MeshErrors
import app.orcinus.shadow.core.model.MixedFilament
import app.orcinus.shadow.core.model.MixedFilamentPreview
import app.orcinus.shadow.core.model.MixedFilamentRecommendation
import app.orcinus.shadow.core.model.MixedFilamentSlot
import app.orcinus.shadow.core.model.ExtruderCard
import app.orcinus.shadow.core.model.NozzleFlowType
import app.orcinus.shadow.core.model.ModelDimensions
import app.orcinus.shadow.core.model.ModelInspection
import app.orcinus.shadow.core.model.ModelInspectionOutcome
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
import app.orcinus.shadow.core.model.ModelSource
import app.orcinus.shadow.core.model.ObjectCut
import app.orcinus.shadow.core.model.ObjectMass
import app.orcinus.shadow.core.model.ObjectPart
import app.orcinus.shadow.core.model.ObjectVolume
import app.orcinus.shadow.core.model.OutputPath
import app.orcinus.shadow.core.model.PaintedFacets
import app.orcinus.shadow.core.model.PaintedSurface
import app.orcinus.shadow.core.model.PaintingOutcome
import app.orcinus.shadow.core.model.PlacedInstance
import app.orcinus.shadow.core.model.PlacedModel
import app.orcinus.shadow.core.model.PlateCircle
import app.orcinus.shadow.core.model.PlateDescription
import app.orcinus.shadow.core.model.PlateDescriptionOutcome
import app.orcinus.shadow.core.model.PlateGeometry
import app.orcinus.shadow.core.model.PlateInspectionOutcome
import app.orcinus.shadow.core.model.PlateInstance
import app.orcinus.shadow.core.model.PlateManipulation
import app.orcinus.shadow.core.model.PlateNotice
import app.orcinus.shadow.core.model.PlateNoticeKind
import app.orcinus.shadow.core.model.PlateValidation
import app.orcinus.shadow.core.model.PlateValidationMessage
import app.orcinus.shadow.core.model.Point2
import app.orcinus.shadow.core.model.PresetChange
import app.orcinus.shadow.core.model.PresetChoice
import app.orcinus.shadow.core.model.PresetGroup
import app.orcinus.shadow.core.model.PresetKind
import app.orcinus.shadow.core.model.PresetListItem
import app.orcinus.shadow.core.model.Presets
import app.orcinus.shadow.core.model.PresetsOutcome
import app.orcinus.shadow.core.model.PrintedObject
import app.orcinus.shadow.core.model.ProfileId
import app.orcinus.shadow.core.model.ProjectPlate
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.SetupFilament
import app.orcinus.shadow.core.model.SetupFilamentsOutcome
import app.orcinus.shadow.core.model.SetupPrinterModel
import app.orcinus.shadow.core.model.SetupPrintersOutcome
import app.orcinus.shadow.core.model.SliceFailureCode
import app.orcinus.shadow.core.model.SliceJobId
import app.orcinus.shadow.core.model.SliceNotice
import app.orcinus.shadow.core.model.SliceNoticeLevel
import app.orcinus.shadow.core.model.SliceOutcome
import app.orcinus.shadow.core.model.SliceOutputNaming
import app.orcinus.shadow.core.model.SliceRequest
import app.orcinus.shadow.core.model.SliceStatistics
import app.orcinus.shadow.core.model.SlicingProfileSelection
import app.orcinus.shadow.core.model.SolidMass
import app.orcinus.shadow.core.model.StepMeshOptions
import app.orcinus.shadow.core.model.StoredTextStyles
import app.orcinus.shadow.core.model.SvgPreview
import app.orcinus.shadow.core.model.SvgPreviewOutcome
import app.orcinus.shadow.core.model.SvgWarning
import app.orcinus.shadow.core.model.TextHorizontalAlign
import app.orcinus.shadow.core.model.TextStyle
import app.orcinus.shadow.core.model.TextStylesOutcome
import app.orcinus.shadow.core.model.TextVerticalAlign
import app.orcinus.shadow.core.model.TextureFilamentEntry
import app.orcinus.shadow.core.model.TextureFilamentKind
import app.orcinus.shadow.core.model.TextureImportAnswer
import app.orcinus.shadow.core.model.TextureImportChoice
import app.orcinus.shadow.core.model.TextureImportQuestion
import app.orcinus.shadow.core.model.TextureAnchor
import app.orcinus.shadow.core.model.TextureBlend
import app.orcinus.shadow.core.model.TextureDisplacementOutcome
import app.orcinus.shadow.core.model.TextureDisplacementPreviewOutcome
import app.orcinus.shadow.core.model.TextureDisplacementState
import app.orcinus.shadow.core.model.TextureCamera
import app.orcinus.shadow.core.model.TextureImageAdjust
import app.orcinus.shadow.core.model.TextureImportOutcome
import app.orcinus.shadow.core.model.TextureJob
import app.orcinus.shadow.core.model.TextureLayerEdit
import app.orcinus.shadow.core.model.TextureLayerSettings
import app.orcinus.shadow.core.model.TextureLayerState
import app.orcinus.shadow.core.model.TextureLibraryEntry
import app.orcinus.shadow.core.model.TexturePaintingOutcome
import app.orcinus.shadow.core.model.TexturePreviewColor
import app.orcinus.shadow.core.model.TextureProjection
import app.orcinus.shadow.core.model.TextureStackOptions
import app.orcinus.shadow.core.model.TextureTileMethod
import app.orcinus.shadow.core.model.TextureUvCommand
import app.orcinus.shadow.core.model.TextureViewKind
import app.orcinus.shadow.core.model.ThumbnailImage
import app.orcinus.shadow.core.model.ThumbnailSize
import app.orcinus.shadow.core.model.ThumbnailSizesOutcome
import app.orcinus.shadow.core.model.Transform3
import app.orcinus.shadow.core.model.Vector3
import app.orcinus.shadow.core.model.VolumeDescription
import app.orcinus.shadow.core.model.VolumeDescriptionOutcome
import app.orcinus.shadow.core.model.VolumeOrigin
import app.orcinus.shadow.core.model.VolumeType
import app.orcinus.shadow.core.model.WipeTower
import app.orcinus.shadow.core.model.WipeTowerOutcome
import app.orcinus.shadow.core.model.amounts
import app.orcinus.shadow.core.model.connectorKinds
import app.orcinus.shadow.core.model.connectorValues
import app.orcinus.shadow.core.model.cutConnectors
import app.orcinus.shadow.core.model.filamentUsagesOf

// Both processes run the same APK, so enum names are a safe wire format.

internal fun EngineStatus.toParcel() = EngineStatusParcel().also {
    it.version = version.value
    it.ready = ready
    it.message = message
}

internal fun EngineStatusParcel.toEngineStatus() = EngineStatus(
    version = EngineVersion(version),
    ready = ready,
    message = message,
)

internal fun SliceRequest.toParcel() = SliceRequestParcel().also {
    it.jobId = jobId.value
    it.objects = objects.toParcels()
    it.outputPath = output.value
    it.toolpathsPath = toolpaths?.value
    it.wipeTowerPath = wipeTower?.value
    it.sliceInfoPath = sliceInfo?.value
    it.printerProfile = printerProfile.value
    it.filamentProfile = filamentProfile.value
    it.filamentProfiles = filamentProfiles.map(ProfileId::value).toTypedArray()
    it.processProfile = processProfile.value
    it.plateSettings = plateSettings.toParcel()
    it.thumbnailSizes = thumbnails.flatMap { image -> listOf(image.size.width, image.size.height) }.toIntArray()
    it.thumbnailPaths = thumbnails.map { image -> image.path.value }.toTypedArray()
    it.layerGcodeHeights = layerGcodes.map(LayerGcode::printZ).toDoubleArray()
    it.layerGcodeTypes = layerGcodes.map { code -> code.type.name }.toTypedArray()
    it.layerGcodeExtruders = layerGcodes.map(LayerGcode::extruder).toIntArray()
    it.layerGcodeColors = layerGcodes.map(LayerGcode::color).toTypedArray()
    it.layerGcodeExtras = layerGcodes.map(LayerGcode::extra).toTypedArray()
    it.calibration = calibration?.toParcel()
    it.paPattern = paPattern?.toParcel()
    it.outputFilenameBase = naming.filenameBase
    it.outputPlateName = naming.plateName
    it.outputModelName = naming.modelName
}

internal fun CalibrationParams.toParcel() = CalibrationParcel().also {
    it.mode = mode.name
    it.extruderId = extruderId
    it.start = start
    it.end = end
    it.step = step
    it.printNumbers = printNumbers
    it.freqStartX = freqStartX
    it.freqEndX = freqEndX
    it.freqStartY = freqStartY
    it.freqEndY = freqEndY
    it.testModel = testModel
    it.shaperType = shaperType
    it.accelerations = accelerations.toDoubleArray()
    it.speeds = speeds.toDoubleArray()
    it.vfaLayerHeight = vfaLayerHeight
    it.nozzleBasedResize = nozzleBasedResize
}

internal fun CalibrationParcel.toCalibrationParams() = CalibrationParams(
    mode = CalibrationMode.valueOf(mode),
    start = start,
    end = end,
    step = step,
    printNumbers = printNumbers,
    freqStartX = freqStartX,
    freqEndX = freqEndX,
    freqStartY = freqStartY,
    freqEndY = freqEndY,
    testModel = testModel,
    shaperType = shaperType.orEmpty(),
    accelerations = accelerations?.toList().orEmpty(),
    speeds = speeds?.toList().orEmpty(),
    extruderId = extruderId,
    vfaLayerHeight = vfaLayerHeight,
    nozzleBasedResize = nozzleBasedResize,
)

/** The layer codes of a parcel's parallel arrays; none without heights. */
internal fun layerGcodesOf(
    heights: DoubleArray?,
    types: Array<String>?,
    extruders: IntArray?,
    colors: Array<String>?,
    extras: Array<String>?,
): List<LayerGcode> = heights?.let {
    heights.indices.map { index ->
        LayerGcode(
            printZ = heights[index],
            type = LayerGcodeType.valueOf(checkNotNull(types)[index]),
            extruder = checkNotNull(extruders)[index],
            color = checkNotNull(colors)[index],
            extra = checkNotNull(extras)[index],
        )
    }
}.orEmpty()

internal fun SliceRequestParcel.toSliceRequest() = SliceRequest(
    jobId = SliceJobId(jobId),
    objects = objects.toPlacedModels(),
    output = OutputPath(outputPath),
    toolpaths = toolpathsPath?.let(::ScenePath),
    wipeTower = wipeTowerPath?.let(::ScenePath),
    sliceInfo = sliceInfoPath?.let(::ScenePath),
    printerProfile = ProfileId(printerProfile),
    filamentProfile = ProfileId(filamentProfile),
    filamentProfiles = filamentProfiles.orEmpty().map(::ProfileId),
    processProfile = ProfileId(processProfile),
    plateSettings = plateSettings.toModelSettings(),
    thumbnails = thumbnailPaths.orEmpty().mapIndexedNotNull { index, path ->
        val sizes = thumbnailSizes ?: return@mapIndexedNotNull null
        if (2 * index + 1 >= sizes.size) null else ThumbnailImage(ThumbnailSize(sizes[2 * index], sizes[2 * index + 1]), ScenePath(path))
    },
    layerGcodes = layerGcodesOf(layerGcodeHeights, layerGcodeTypes, layerGcodeExtruders, layerGcodeColors, layerGcodeExtras),
    calibration = calibration?.toCalibrationParams(),
    paPattern = paPattern?.toCalibrationParams(),
    naming = SliceOutputNaming(outputFilenameBase.orEmpty(), outputPlateName.orEmpty(), outputModelName.orEmpty()),
)

internal fun ThumbnailSizesOutcome.toParcel() = ThumbnailSizesParcel().also {
    when (this) {
        is ThumbnailSizesOutcome.Failure -> it.error = message
        is ThumbnailSizesOutcome.Success -> it.sizes = sizes.flatMap { size -> listOf(size.width, size.height) }.toIntArray()
    }
}

internal fun ThumbnailSizesParcel.toThumbnailSizesOutcome(): ThumbnailSizesOutcome {
    error?.let { return ThumbnailSizesOutcome.Failure(it) }
    val widthsAndHeights = sizes ?: IntArray(0)
    return ThumbnailSizesOutcome.Success(widthsAndHeights.toList().chunked(2).filter { it.size == 2 }.map { ThumbnailSize(it[0], it[1]) })
}

internal fun List<PlacedModel>.toParcels(): Array<PlacedModelParcel> = Array(size) { index ->
    val placed = this[index]
    PlacedModelParcel().also { parcel ->
        parcel.model = placed.model.toParcel()
        parcel.meshPath = placed.mesh.value
        parcel.instances = Array(placed.instances.size) { copy ->
            val instance = placed.instances[copy]
            PlacedInstanceParcel().also {
                it.placement = instance.placement.columns.toDoubleArray()
                it.autoDrop = instance.autoDrop
                it.assemble = instance.assemble?.columns?.toDoubleArray()
                it.offsetToAssembly = instance.offsetToAssembly?.let { offset -> doubleArrayOf(offset.x, offset.y, offset.z) }
                it.printable = instance.printable
            }
        }
        parcel.settings = placed.settings.toParcel()
        parcel.parts = Array(placed.parts.size) { placed.parts[it].toParcel() }
        parcel.painted = placed.painted.value.takeUnless(String::isEmpty)
        parcel.frame = placed.frame?.columns?.toDoubleArray()
        parcel.volume = placed.volume.toParcel()
        parcel.name = placed.name
        parcel.layerRanges = placed.layerRanges.toParcels()
        parcel.cutId = placed.cutId?.values()
        parcel.layerHeightProfile = placed.layerHeightProfile.toDoubleArray()
        parcel.brimPoints = with(BrimPoint) { placed.brimPoints.values() }
        parcel.originTranslation = placed.originTranslation.let { doubleArrayOf(it.x, it.y, it.z) }
    }
}

private fun List<LayerRange>.toParcels(): Array<LayerRangeParcel> = Array(size) { at ->
    val range = this[at]
    LayerRangeParcel().also {
        it.bottom = range.bottom
        it.top = range.top
        it.settings = range.settings.toParcel()
    }
}

private fun Array<LayerRangeParcel>?.toLayerRanges(): List<LayerRange> =
    orEmpty().map { LayerRange(bottom = it.bottom, top = it.top, settings = it.settings.toModelSettings()) }

private fun ObjectVolume.toParcel() = ObjectVolumeParcel().also {
    it.name = name
    it.settings = settings.toParcel()
    it.splittable = splittable
    it.convertedFromInches = convertedFromInches
    it.convertedFromMeters = convertedFromMeters
    it.inputFile = inputFile
    it.cutInfo = cutInfo.values()
    it.origin = origin.values()
    it.meshErrors = meshErrors.values()
    it.emboss = emboss?.file?.value
    it.embossKind = emboss?.kind?.name
}

private fun embossOf(file: String?, kind: String?): EmbossData? =
    if (file == null || kind == null) null else EmbossData(ScenePath(file), EmbossKind.valueOf(kind))

private fun ObjectVolumeParcel?.toObjectVolume(): ObjectVolume = this?.let {
    ObjectVolume(
        name = it.name.orEmpty(),
        settings = it.settings.toModelSettings(),
        splittable = it.splittable,
        convertedFromInches = it.convertedFromInches,
        convertedFromMeters = it.convertedFromMeters,
        inputFile = it.inputFile.orEmpty(),
        cutInfo = CutInfo.of(it.cutInfo),
        emboss = embossOf(it.emboss, it.embossKind),
        origin = VolumeOrigin.of(it.origin),
        meshErrors = MeshErrors.of(it.meshErrors),
    )
} ?: ObjectVolume()

internal fun Array<PlacedModelParcel>.toPlacedModels(): List<PlacedModel> = map { parcel ->
    PlacedModel(
        model = checkNotNull(parcel.model) { "A plate object has no model" }.toModelSource(),
        mesh = ScenePath(parcel.meshPath),
        instances = parcel.instances.orEmpty().map {
            PlacedInstance(
                placement = Transform3(it.placement.toList()),
                autoDrop = it.autoDrop,
                printable = it.printable,
                assemble = it.assemble?.takeIf { matrix -> matrix.size == 16 }?.let { matrix -> Transform3(matrix.toList()) },
                offsetToAssembly = it.offsetToAssembly?.takeIf { offset -> offset.size == 3 }?.let { offset -> Vector3(offset[0], offset[1], offset[2]) },
            )
        },
        settings = parcel.settings.toModelSettings(),
        parts = parcel.parts.orEmpty().map { it.toObjectPart() },
        layerRanges = parcel.layerRanges.toLayerRanges(),
        painted = PaintedFacets(parcel.painted.orEmpty()),
        frame = parcel.frame?.let { Transform3(it.toList()) },
        volume = parcel.volume.toObjectVolume(),
        name = parcel.name.orEmpty(),
        cutId = CutId.of(parcel.cutId),
        layerHeightProfile = parcel.layerHeightProfile?.toList().orEmpty(),
        brimPoints = parcel.brimPoints?.let(BrimPoint::of).orEmpty(),
        originTranslation = parcel.originTranslation.toOriginTranslation(),
    )
}

/** ModelObject::origin_translation flattened; none for null. */
private fun DoubleArray?.toOriginTranslation(): Vector3 =
    this?.takeIf { it.size == 3 }?.let { Vector3(it[0], it[1], it[2]) } ?: Vector3(0.0, 0.0, 0.0)

private fun ObjectPart.toParcel() = ObjectPartParcel().also {
    it.shape = shape
    it.shapeSize = shapeSize.toDoubleArray()
    it.type = type.name
    it.meshPath = mesh.value
    it.placement = placement.columns.toDoubleArray()
    it.settings = settings.toParcel()
    it.painted = painted.value.takeUnless(String::isEmpty)
    it.source = source?.value
    it.name = name
    it.splittable = splittable
    it.convertedFromInches = convertedFromInches
    it.convertedFromMeters = convertedFromMeters
    it.inputFile = inputFile
    it.cutInfo = cutInfo.values()
    it.origin = origin.values()
    it.meshErrors = meshErrors.values()
    it.emboss = emboss?.file?.value
    it.embossKind = emboss?.kind?.name
}

private fun ObjectPartParcel.toObjectPart() = ObjectPart(
    shape = shape,
    shapeSize = shapeSize?.toList().orEmpty(),
    type = VolumeType.valueOf(type),
    mesh = ScenePath(meshPath),
    placement = Transform3(placement.toList()),
    settings = settings.toModelSettings(),
    painted = PaintedFacets(painted.orEmpty()),
    source = source?.let(::ModelPath),
    name = name.orEmpty(),
    splittable = splittable,
    convertedFromInches = convertedFromInches,
    convertedFromMeters = convertedFromMeters,
    inputFile = inputFile.orEmpty(),
    cutInfo = CutInfo.of(cutInfo),
    emboss = embossOf(emboss, embossKind),
    origin = VolumeOrigin.of(origin),
    meshErrors = MeshErrors.of(meshErrors),
)

internal fun ProjectPlate.toParcel() = ProjectPlateParcel().also {
    it.name = name
    it.locked = locked
    it.settings = settings.toParcel()
    it.layerGcodeHeights = layerGcodes.map(LayerGcode::printZ).toDoubleArray()
    it.layerGcodeTypes = layerGcodes.map { code -> code.type.name }.toTypedArray()
    it.layerGcodeExtruders = layerGcodes.map(LayerGcode::extruder).toIntArray()
    it.layerGcodeColors = layerGcodes.map(LayerGcode::color).toTypedArray()
    it.layerGcodeExtras = layerGcodes.map(LayerGcode::extra).toTypedArray()
    it.thumbnailWidth = thumbnail?.size?.width ?: 0
    it.thumbnailHeight = thumbnail?.size?.height ?: 0
    it.thumbnailPath = thumbnail?.path?.value
    it.noLightThumbnailPath = noLightThumbnail?.path?.value
    it.topThumbnailPath = topThumbnail?.path?.value
    it.pickThumbnailPath = pickThumbnail?.path?.value
    it.sliceInfoPath = sliceInfo?.value
    it.gcodePath = gcode?.value
}

internal fun ProjectPlateParcel.toProjectPlate() = ProjectPlate(
    name = name.orEmpty(),
    locked = locked,
    settings = settings.toModelSettings(),
    layerGcodes = layerGcodesOf(layerGcodeHeights, layerGcodeTypes, layerGcodeExtruders, layerGcodeColors, layerGcodeExtras),
    thumbnail = thumbnailPath?.let { ThumbnailImage(ThumbnailSize(thumbnailWidth, thumbnailHeight), ScenePath(it)) },
    noLightThumbnail = noLightThumbnailPath?.let { ThumbnailImage(ThumbnailSize(thumbnailWidth, thumbnailHeight), ScenePath(it)) },
    topThumbnail = topThumbnailPath?.let { ThumbnailImage(ThumbnailSize(thumbnailWidth, thumbnailHeight), ScenePath(it)) },
    pickThumbnail = pickThumbnailPath?.let { ThumbnailImage(ThumbnailSize(thumbnailWidth, thumbnailHeight), ScenePath(it)) },
    sliceInfo = sliceInfoPath?.let(::ScenePath),
    gcode = gcodePath?.let(::OutputPath),
)

/** StepMeshOptions as the service passes them: linear and angle deflections, and split as 1 or 0. */
internal fun StepMeshOptions.toArray() = doubleArrayOf(linearDeflection, angleDeflection, if (splitCompound) 1.0 else 0.0)

internal fun DoubleArray.toStepMeshOptions() = StepMeshOptions(this[0], this[1], this[2] != 0.0)

/** StepMeshDialog's answers for [count] files as the service passes them: chosen as 1 or 0, then StepMeshOptions.toArray(). */
internal fun Map<Int, StepMeshOptions>.toArray(count: Int) = (0 until count).flatMap { file ->
    this[file]?.let { listOf(1.0) + it.toArray().toList() } ?: listOf(0.0, 0.0, 0.0, 0.0)
}.toDoubleArray()

internal fun DoubleArray.toStepMeshes(): Map<Int, StepMeshOptions> = (0 until size / 4)
    .filter { this[it * 4] != 0.0 }
    .associateWith { copyOfRange(it * 4 + 1, it * 4 + 4).toStepMeshOptions() }

/**
 * TextureImportDialog's answers for [count] files as the service passes them:
 * the answer's name each ("" for none), the number of its filaments, then the
 * filaments in turn.
 */
internal fun Map<Int, TextureImportChoice>.toAnswers(count: Int) = Array(count) { this[it]?.answer?.name.orEmpty() }

internal fun Map<Int, TextureImportChoice>.toCounts(count: Int) = IntArray(count) { this[it]?.clusterFilaments?.size ?: 0 }

internal fun Map<Int, TextureImportChoice>.toFilaments(count: Int) = (0 until count).flatMap { this[it]?.clusterFilaments.orEmpty() }.toIntArray()

internal fun textureChoices(answers: Array<String>, counts: IntArray, filaments: IntArray): Map<Int, TextureImportChoice> {
    var next = 0
    val choices = mutableMapOf<Int, TextureImportChoice>()
    answers.forEachIndexed { file, answer ->
        val count = counts.getOrElse(file) { 0 }
        val chosen = filaments.copyOfRange(next, next + count).toList()
        next += count
        if (answer.isNotEmpty()) choices[file] = TextureImportChoice(TextureImportAnswer.valueOf(answer), chosen)
    }
    return choices
}

internal fun TextureImportQuestion.toParcel() = TextureImportQuestionParcel().also {
    it.filaments = filaments.map { entry ->
        TextureFilamentParcel().also { parcel ->
            parcel.kind = entry.kind.name
            parcel.projectIndex = entry.projectIndex
            parcel.color = entry.color
            parcel.name = entry.name
            parcel.type = entry.type
            parcel.presetName = entry.presetName
            parcel.mixedComponents = entry.mixedComponents.toIntArray()
            parcel.mixedRatios = entry.mixedRatios.toIntArray()
        }
    }.toTypedArray()
    it.defaultPreset = defaultPreset
    it.originalMesh = originalMesh?.value
    it.originalColors = originalColors?.value
    it.originalTexture = originalTexture?.value
}

internal fun TextureImportQuestionParcel.toQuestion() = TextureImportQuestion(
    filaments = filaments.orEmpty().map { parcel ->
        TextureFilamentEntry(
            kind = TextureFilamentKind.valueOf(parcel.kind),
            projectIndex = parcel.projectIndex,
            color = parcel.color.orEmpty(),
            name = parcel.name.orEmpty(),
            type = parcel.type.orEmpty(),
            presetName = parcel.presetName.orEmpty(),
            mixedComponents = parcel.mixedComponents?.toList().orEmpty(),
            mixedRatios = parcel.mixedRatios?.toList().orEmpty(),
        )
    },
    defaultPreset = defaultPreset.orEmpty(),
    originalMesh = originalMesh?.let(::ScenePath),
    originalColors = originalColors?.let(::ScenePath),
    originalTexture = originalTexture?.let(::ScenePath),
)

internal fun TexturePaintingOutcome.toParcel() = TexturePaintingParcel().also {
    when (this) {
        is TexturePaintingOutcome.Painted -> {
            it.outcome = "PAINTED"
            it.clusterColors = clusterColors.toTypedArray()
            it.mesh = mesh.value
            it.colors = colors.value
        }
        TexturePaintingOutcome.RepairRequired -> it.outcome = "REPAIR_REQUIRED"
        TexturePaintingOutcome.Cancelled -> it.outcome = "CANCELLED"
        TexturePaintingOutcome.Failed -> it.outcome = "FAILED"
    }
}

internal fun TexturePaintingParcel.toOutcome(): TexturePaintingOutcome = when (outcome) {
    "PAINTED" -> TexturePaintingOutcome.Painted(clusterColors.orEmpty().toList(), ScenePath(mesh.orEmpty()), ScenePath(colors.orEmpty()))
    "REPAIR_REQUIRED" -> TexturePaintingOutcome.RepairRequired
    "CANCELLED" -> TexturePaintingOutcome.Cancelled
    else -> TexturePaintingOutcome.Failed
}

internal fun TextureLayerSettings.toParcel() = TextureLayerSettingsParcel().also {
    it.slot = slot
    it.name = name
    it.depth = depth
    it.tileSize = tileSize
    it.rotation = rotation
    it.midlevel = midlevel
    it.smoothing = smoothing
    it.edgeFade = edgeFade
    it.edgeFadeAmount = edgeFadeAmount
    it.invert = invert
    it.tile = tile
    it.tileMethod = tileMethod.name
    it.projection = projection.name
    it.blend = blend.name
    it.viewProjective = viewProjective
    it.color = color
    it.offsetU = offsetU
    it.offsetV = offsetV
}

internal fun TextureLayerSettingsParcel.toSettings() = TextureLayerSettings(
    slot = slot,
    name = name.orEmpty(),
    depth = depth,
    tileSize = tileSize,
    rotation = rotation,
    midlevel = midlevel,
    smoothing = smoothing,
    edgeFade = edgeFade,
    edgeFadeAmount = edgeFadeAmount,
    invert = invert,
    tile = tile,
    tileMethod = TextureTileMethod.valueOf(tileMethod),
    projection = TextureProjection.valueOf(projection),
    blend = TextureBlend.valueOf(blend),
    viewProjective = viewProjective,
    color = color,
    offsetU = offsetU,
    offsetV = offsetV,
)

internal fun TextureStackOptions.toParcel() = TextureStackOptionsParcel().also {
    it.displaceBorder = displaceBorder
    it.smoothEnabled = smoothEnabled
    it.smoothStrength = smoothStrength
    it.smoothIterations = smoothIterations
    it.smoothSkipBorder = smoothSkipBorder
    it.pipelineV2 = pipelineV2
    it.panelMode = panelMode
    it.activeSlot = activeSlot
    it.colorMix = colorMix
    it.colorMixCount = colorMixCount
    it.colorDespeckle = colorDespeckle
}

internal fun TextureStackOptionsParcel.toOptions() = TextureStackOptions(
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

/** TextureImageAdjust as its five values: brightness, contrast, sharpness, blur, hue. */
internal fun TextureImageAdjust.toValues() = doubleArrayOf(brightness, contrast, sharpness, blur, hue)

internal fun DoubleArray?.toTextureImageAdjust(): TextureImageAdjust {
    val values = this ?: DoubleArray(0)
    return TextureImageAdjust(values.getOrElse(0) { 0.0 }, values.getOrElse(1) { 0.0 }, values.getOrElse(2) { 0.0 }, values.getOrElse(3) { 0.0 }, values.getOrElse(4) { 0.0 })
}

internal fun TextureJob.toParcel() = TextureJobParcel().also {
    when (this) {
        is TextureJob.Bake -> {
            it.kind = "BAKE"
            it.adjustSlot = adjustSlot
            it.adjust = adjust.toValues()
            it.layer = layer?.toParcel()
            it.options = options?.toParcel()
            it.hasQuality = refineMm != null || budgetK != null
            it.refineMm = refineMm ?: 0.0
            it.budgetK = budgetK ?: -1
        }
        is TextureJob.Remesh -> {
            it.kind = "REMESH"
            it.remeshEdgeMm = edgeMm
            it.remeshSharpDeg = sharpDeg
        }
        is TextureJob.Subdivide -> {
            it.kind = "SUBDIVIDE"
            it.subdivideCount = count
        }
        is TextureJob.SubdivideAdaptive -> {
            it.kind = "SUBDIVIDE_ADAPTIVE"
            it.subdivTargetMm = targetMm
            it.subdivDetailMm = detailMm
            it.subdivMinEdgeMm = minEdgeMm
            it.subdivBorderMm = borderMm
            it.subdivFeature = feature
            it.subdivBudgetK = budgetK
            it.subdivColorMm = colorMm
        }
        TextureJob.Smooth -> it.kind = "SMOOTH"
        is TextureJob.AdjustImage -> {
            it.kind = "ADJUST_IMAGE"
            it.adjustSlot = slot
            it.adjust = adjust.toValues()
        }
        is TextureJob.View -> {
            it.kind = kind.name
            it.slot = slot
            it.layer = layer?.toParcel()
        }
        is TextureJob.UvEditor -> {
            it.kind = "UV_EDITOR"
            it.slot = slot
            it.uvPane = pane
            it.uvGeneration = generation
            it.uvRay = pick?.toValues()
            it.uvInstance = instance
            it.uvAnchor = anchor
        }
    }
}

/** A ray as its origin, then its direction. */
private fun PaintRay.toValues() = doubleArrayOf(origin.x, origin.y, origin.z, direction.x, direction.y, direction.z)

private fun DoubleArray?.toRay(): PaintRay? =
    this?.takeIf { it.size >= 6 }?.let { PaintRay(Vector3(it[0], it[1], it[2]), Vector3(it[3], it[4], it[5])) }

internal fun TextureJobParcel.toJob(): TextureJob = when (kind) {
    "REMESH" -> TextureJob.Remesh(remeshEdgeMm, remeshSharpDeg)
    "SUBDIVIDE" -> TextureJob.Subdivide(subdivideCount)
    "SUBDIVIDE_ADAPTIVE" -> TextureJob.SubdivideAdaptive(subdivTargetMm, subdivDetailMm, subdivMinEdgeMm, subdivBorderMm, subdivFeature, subdivBudgetK, subdivColorMm)
    "SMOOTH" -> TextureJob.Smooth
    "ADJUST_IMAGE" -> TextureJob.AdjustImage(adjustSlot, adjust.toTextureImageAdjust())
    "FAST", "CHECKER", "DISTORTION" -> TextureJob.View(TextureViewKind.valueOf(kind), slot, layer?.toSettings())
    "UV_EDITOR" -> TextureJob.UvEditor(slot, uvPane, uvGeneration, uvRay.toRay(), uvInstance, uvAnchor)
    else -> TextureJob.Bake(
        adjustSlot,
        adjust.toTextureImageAdjust(),
        layer?.toSettings(),
        options?.toOptions(),
        refineMm.takeIf { hasQuality },
        budgetK.takeIf { hasQuality },
    )
}

internal fun TextureDisplacementOutcome.toParcel() = TextureDisplacementStateParcel().also {
    when (this) {
        is TextureDisplacementOutcome.Failure -> it.error = message
        is TextureDisplacementOutcome.Success -> with(state) {
            it.layers = layers.map { layer ->
                TextureLayerStateParcel().also { parcel ->
                    parcel.settings = layer.settings.toParcel()
                    parcel.image = layer.image?.value
                    parcel.painted = layer.painted
                    parcel.hasColor = layer.hasColor
                    parcel.anchor = layer.anchor?.let { anchor ->
                        listOf(anchor.plane, anchor.u, anchor.v, anchor.normal).flatMap { v -> listOf(v.x, v.y, v.z) }.toDoubleArray()
                    }
                    parcel.aspect = layer.aspect
                }
            }.toTypedArray()
            it.refineMm = refineMm
            it.budgetK = budgetK
            it.recommendedRefineMm = recommendedRefineMm
            it.recommendedBudgetK = recommendedBudgetK
            it.baseTriangles = baseTriangles
            it.facets = facets.value
            it.partFacets = partFacets.map(PaintedFacets::value).toTypedArray()
            it.options = options.toParcel()
            it.meanEdgeMm = meanEdgeMm
            it.paintedAreaMm2 = paintedAreaMm2
            it.hasModelUv = hasModelUv
            it.notices = notices.map { dialog -> dialog.toParcel() }.toTypedArray()
            it.colors = colors
            it.printableColors = printableColors
            it.colorFilaments = colorFilaments
            it.maxMixes = maxMixes
            it.ownerVolume = ownerVolume
            it.handleHalf = handleHalf
        }
    }
}

internal fun TextureDisplacementStateParcel.toTextureDisplacementOutcome(): TextureDisplacementOutcome =
    error?.let(TextureDisplacementOutcome::Failure)
        ?: TextureDisplacementOutcome.Success(
            TextureDisplacementState(
                layers = layers.orEmpty().map { parcel ->
                    TextureLayerState(
                        settings = parcel.settings.toSettings(),
                        image = parcel.image?.let(::ScenePath),
                        painted = parcel.painted,
                        hasColor = parcel.hasColor,
                        anchor = parcel.anchor?.takeIf { it.size >= 12 }?.let { a ->
                            TextureAnchor(Vector3(a[0], a[1], a[2]), Vector3(a[3], a[4], a[5]), Vector3(a[6], a[7], a[8]), Vector3(a[9], a[10], a[11]))
                        },
                        aspect = parcel.aspect,
                    )
                },
                refineMm = refineMm,
                budgetK = budgetK,
                recommendedRefineMm = recommendedRefineMm,
                recommendedBudgetK = recommendedBudgetK,
                baseTriangles = baseTriangles,
                facets = PaintedFacets(facets.orEmpty()),
                partFacets = partFacets?.map(::PaintedFacets).orEmpty(),
                options = options?.toOptions() ?: TextureStackOptions(),
                meanEdgeMm = meanEdgeMm,
                paintedAreaMm2 = paintedAreaMm2,
                hasModelUv = hasModelUv,
                notices = notices.orEmpty().map { it.toDialog() },
                colors = colors,
                printableColors = printableColors,
                colorFilaments = colorFilaments,
                maxMixes = maxMixes,
                ownerVolume = ownerVolume,
                handleHalf = handleHalf,
            ),
        )

internal fun TextureLayerEdit.toParcel() = TextureLayerEditParcel().also {
    when (this) {
        is TextureLayerEdit.Add -> {
            it.kind = "ADD"
            it.texture = texture
        }
        is TextureLayerEdit.Remove -> {
            it.kind = "REMOVE"
            it.slot = slot
        }
        is TextureLayerEdit.Swap -> {
            it.kind = "SWAP"
            it.slot = slot
            it.otherSlot = otherSlot
        }
        is TextureLayerEdit.SetTexture -> {
            it.kind = "SET_TEXTURE"
            it.slot = slot
            it.texture = texture
        }
        is TextureLayerEdit.SetSettings -> {
            it.kind = "SET_SETTINGS"
            it.settings = settings.toParcel()
        }
        is TextureLayerEdit.SetQuality -> {
            it.kind = "SET_QUALITY"
            it.refineMm = refineMm
            it.budgetK = budgetK
        }
        is TextureLayerEdit.SetOptions -> {
            it.kind = "SET_OPTIONS"
            it.options = options.toParcel()
        }
        is TextureLayerEdit.SelectWholeModel -> {
            it.kind = "SELECT_WHOLE_MODEL"
            it.slot = slot
        }
        is TextureLayerEdit.ProjectView -> {
            it.kind = "PROJECT_VIEW"
            it.slot = slot
            it.settings = settings?.toParcel()
            it.viewMatrix = camera.view.toDoubleArray()
            it.projectionMatrix = camera.projection.toDoubleArray()
            it.viewport = camera.viewport.toDoubleArray()
            it.frameRect = frameRect?.toDoubleArray()
            it.capture = capture
            it.visibleOnly = visibleOnly
            it.instance = instance
        }
        is TextureLayerEdit.AdjustImage -> {
            it.kind = "ADJUST_IMAGE"
            it.slot = slot
            it.adjust = adjust.toValues()
        }
        is TextureLayerEdit.Move -> {
            it.kind = "MOVE"
            it.slot = slot
            it.otherSlot = to
        }
        is TextureLayerEdit.Uv -> {
            it.kind = "UV"
            it.slot = slot
            it.instance = instance
            it.uvCommand = command.name
            it.uvIsland = island
            it.uvSelection = selection.toIntArray()
            it.uvOffsetU = offsetU
            it.uvOffsetV = offsetV
            it.uvRotation = rotation
            it.uvScale = scale
            it.uvVertices = vertices.toIntArray()
            it.uvVertexUvs = vertexUvs.toDoubleArray()
            it.uvValue = value
            it.uvRay = ray?.toValues()
            it.uvAnchor = anchor
        }
    }
}

internal fun TextureLayerEditParcel.toEdit(): TextureLayerEdit = when (kind) {
    "ADD" -> TextureLayerEdit.Add(texture)
    "REMOVE" -> TextureLayerEdit.Remove(slot)
    "SWAP" -> TextureLayerEdit.Swap(slot, otherSlot)
    "SET_TEXTURE" -> TextureLayerEdit.SetTexture(slot, texture.orEmpty())
    "SET_SETTINGS" -> TextureLayerEdit.SetSettings(requireNotNull(settings) { "A SET_SETTINGS edit carries its settings" }.toSettings())
    "SET_QUALITY" -> TextureLayerEdit.SetQuality(refineMm, budgetK)
    "SET_OPTIONS" -> TextureLayerEdit.SetOptions(options?.toOptions() ?: TextureStackOptions())
    "SELECT_WHOLE_MODEL" -> TextureLayerEdit.SelectWholeModel(slot)
    "PROJECT_VIEW" -> TextureLayerEdit.ProjectView(
        slot = slot,
        camera = TextureCamera(viewMatrix?.toList().orEmpty(), projectionMatrix?.toList().orEmpty(), viewport?.toList().orEmpty()),
        instance = instance,
        settings = settings?.toSettings(),
        capture = capture,
        visibleOnly = visibleOnly,
        frameRect = frameRect?.toList(),
    )
    "ADJUST_IMAGE" -> TextureLayerEdit.AdjustImage(slot, adjust.toTextureImageAdjust())
    "MOVE" -> TextureLayerEdit.Move(slot, otherSlot)
    "UV" -> TextureLayerEdit.Uv(
        slot = slot,
        command = TextureUvCommand.valueOf(uvCommand.orEmpty()),
        island = uvIsland,
        selection = uvSelection?.toList().orEmpty(),
        offsetU = uvOffsetU,
        offsetV = uvOffsetV,
        rotation = uvRotation,
        scale = uvScale,
        vertices = uvVertices?.toList().orEmpty(),
        vertexUvs = uvVertexUvs?.toList().orEmpty(),
        value = uvValue,
        ray = uvRay.toRay(),
        instance = instance,
        anchor = uvAnchor,
    )
    else -> throw IllegalArgumentException("Unknown texture layer edit $kind")
}

internal fun TextureDisplacementPreviewOutcome.toParcel() = TextureDisplacementPreviewParcel().also {
    when (this) {
        is TextureDisplacementPreviewOutcome.Failure -> it.error = message
        TextureDisplacementPreviewOutcome.Cancelled -> it.cancelled = true
        is TextureDisplacementPreviewOutcome.Success -> {
            it.meshes = meshes.map(ScenePath::value).toTypedArray()
            it.volumes = volumes.toIntArray()
            it.triangles = triangles
            it.image = image?.value
            it.colorMeshes = colors.map { color -> color.mesh.value }.toTypedArray()
            it.colorVolumes = colors.map(TexturePreviewColor::volume).toIntArray()
            it.colorValues = colors.map(TexturePreviewColor::color).toTypedArray()
        }
    }
}

internal fun TextureDisplacementPreviewParcel.toTextureDisplacementPreviewOutcome(): TextureDisplacementPreviewOutcome =
    error?.let(TextureDisplacementPreviewOutcome::Failure) ?: when {
        cancelled -> TextureDisplacementPreviewOutcome.Cancelled
        else -> TextureDisplacementPreviewOutcome.Success(
            meshes?.map(::ScenePath).orEmpty(),
            volumes?.toList().orEmpty(),
            triangles,
            image?.let(::ScenePath),
            colorMeshes.orEmpty().indices.map { index ->
                TexturePreviewColor(colorVolumes?.getOrNull(index) ?: 0, ScenePath(colorMeshes!![index]), colorValues?.getOrNull(index).orEmpty())
            },
        )
    }

internal fun TextureLibraryEntry.toParcel() = TextureLibraryEntryParcel().also {
    it.name = name
    it.path = path
    it.user = user
}

internal fun TextureLibraryEntryParcel.toEntry() = TextureLibraryEntry(name.orEmpty(), path.orEmpty(), user)

internal fun TextureImportOutcome.toParcel() = TextureImportParcel().also {
    when (this) {
        is TextureImportOutcome.Failure -> it.error = message
        is TextureImportOutcome.Success -> it.entry = entry.toParcel()
    }
}

internal fun TextureImportParcel.toTextureImportOutcome(): TextureImportOutcome =
    error?.let(TextureImportOutcome::Failure)
        ?: entry?.let { TextureImportOutcome.Success(it.toEntry()) }
        ?: TextureImportOutcome.Failure("Failed to save the imported texture.")

internal fun ModelLoadOutcome.toParcel() = ModelLoadParcel().also {
    it.notices = notices.map { dialog -> dialog.toParcel() }.toTypedArray()
    it.appended = this is ModelLoadOutcome.Success && appended
    it.selectedVolume = (this as? ModelLoadOutcome.Success)?.selectedVolume ?: -1
    it.presetsChanged = this is ModelLoadOutcome.Success && presetsChanged
    it.calibration = (this as? ModelLoadOutcome.Success)?.calibration?.toParcel()
    it.plateCount = (this as? ModelLoadOutcome.Success)?.plateCount ?: 0
    it.splitToObjects = this is ModelLoadOutcome.Success && splitToObjects
    it.failed = (this as? ModelLoadOutcome.Success)?.failed?.toTypedArray()
    it.mixedFilaments = (this as? ModelLoadOutcome.Success)?.mixedFilaments?.map { mix -> mix.toParcel() }?.toTypedArray()
    it.calibrationPlate = (this as? ModelLoadOutcome.Success)?.layerGcodes?.takeIf { codes -> codes.isNotEmpty() }
        ?.let { codes -> ProjectPlate(layerGcodes = codes).toParcel() }
    (this as? ModelLoadOutcome.Success)?.project?.let { project ->
        it.plates = project.plates.map { plate -> plate.toParcel() }.toTypedArray()
        it.projectInfo = project.info?.value
    }
    when (this) {
        is ModelLoadOutcome.Failure -> it.error = message
        is ModelLoadOutcome.Cancelled -> it.cancelled = true
        is ModelLoadOutcome.Question -> it.question = question.toParcel()
        is ModelLoadOutcome.StepMesh -> {
            it.stepMesh = options.toArray()
            it.stepFile = file
        }
        is ModelLoadOutcome.Texture -> {
            it.textureQuestion = question.toParcel()
            it.textureFile = file
        }
        is ModelLoadOutcome.Success -> it.objects = objects.map { loaded ->
            LoadedObjectParcel().also { parcel ->
                parcel.name = loaded.name
                parcel.source = loaded.source.value
                parcel.frame = loaded.frame.columns.toDoubleArray()
                parcel.parts = loaded.parts.map { part -> part.toParcel() }.toTypedArray()
                parcel.settings = loaded.settings.toParcel()
                parcel.volume = loaded.volume.toParcel()
                parcel.instances = loaded.instances.map { instance -> ModelInspectionOutcome.Success(instance.inspection).toParcel() }.toTypedArray()
                parcel.autoDrops = loaded.instances.map(PlateInstance::autoDrop).toBooleanArray()
                parcel.assembleMatrices = loaded.instances.flatMap { it.assemble?.columns ?: List(16) { 0.0 } }.toDoubleArray()
                parcel.assembled = loaded.instances.map { it.assemble != null }.toBooleanArray()
                parcel.offsetsToAssembly = loaded.instances.flatMap { instance ->
                    instance.offsetToAssembly?.let { listOf(it.x, it.y, it.z) } ?: listOf(0.0, 0.0, 0.0)
                }.toDoubleArray()
                parcel.printables = loaded.instances.map(PlateInstance::printable).toBooleanArray()
                parcel.painted = loaded.painted.value.takeUnless(String::isEmpty)
                parcel.layerRanges = loaded.layerRanges.toParcels()
                parcel.cutId = loaded.cutId?.values()
                parcel.inputFile = loaded.inputFile.takeUnless(String::isEmpty)
                parcel.layerHeightProfile = loaded.layerHeightProfile.toDoubleArray()
                parcel.brimPoints = with(BrimPoint) { loaded.brimPoints.values() }
                parcel.originTranslation = loaded.originTranslation.let { doubleArrayOf(it.x, it.y, it.z) }
            }
        }.toTypedArray()
    }
}

internal fun ModelLoadParcel.toModelLoadOutcome(): ModelLoadOutcome {
    val shown = notices.orEmpty().map { it.toDialog() }
    error?.let { return ModelLoadOutcome.Failure(it, shown) }
    if (cancelled) return ModelLoadOutcome.Cancelled(shown)
    question?.let { return ModelLoadOutcome.Question(it.toDialog(), shown) }
    stepMesh?.let { return ModelLoadOutcome.StepMesh(it.toStepMeshOptions(), shown, stepFile) }
    textureQuestion?.let { return ModelLoadOutcome.Texture(it.toQuestion(), shown, textureFile) }
    return ModelLoadOutcome.Success(
        objects.orEmpty().map { parcel ->
            LoadedObject(
                name = parcel.name,
                source = ModelPath(parcel.source),
                frame = Transform3(parcel.frame.toList()),
                parts = parcel.parts.orEmpty().map { it.toObjectPart() },
                settings = parcel.settings.toModelSettings(),
                volume = parcel.volume.toObjectVolume(),
                instances = parcel.instances.orEmpty().mapIndexed { index, instance ->
                    PlateInstance(
                        instance.toInspection(),
                        autoDrop = parcel.autoDrops?.getOrNull(index) ?: true,
                        assemble = parcel.assembleMatrices?.takeIf { parcel.assembled?.getOrNull(index) == true && it.size >= 16 * (index + 1) }
                            ?.let { Transform3(it.copyOfRange(16 * index, 16 * (index + 1)).toList()) },
                        offsetToAssembly = parcel.offsetsToAssembly?.takeIf { it.size >= 3 * (index + 1) }
                            ?.let { Vector3(it[3 * index], it[3 * index + 1], it[3 * index + 2]) }
                            ?.takeUnless { it == Vector3(0.0, 0.0, 0.0) },
                        printable = parcel.printables?.getOrNull(index) ?: true,
                    )
                },
                painted = PaintedFacets(parcel.painted.orEmpty()),
                layerRanges = parcel.layerRanges.toLayerRanges(),
                cutId = CutId.of(parcel.cutId),
                inputFile = parcel.inputFile.orEmpty(),
                layerHeightProfile = parcel.layerHeightProfile?.toList().orEmpty(),
                brimPoints = parcel.brimPoints?.let(BrimPoint::of).orEmpty(),
                originTranslation = parcel.originTranslation.toOriginTranslation(),
            )
        },
        shown,
        appended,
        selectedVolume.takeIf { it >= 0 },
        project = plates?.let { parcels ->
            LoadedProject(
                plates = parcels.map { it.toProjectPlate() }.ifEmpty { listOf(ProjectPlate()) },
                info = projectInfo?.let(::ScenePath),
            )
        },
        presetsChanged = presetsChanged,
        calibration = calibration?.toCalibrationParams(),
        plateCount = plateCount,
        splitToObjects = splitToObjects,
        failed = failed.orEmpty().toList(),
        layerGcodes = calibrationPlate?.toProjectPlate()?.layerGcodes.orEmpty(),
        mixedFilaments = mixedFilaments.orEmpty().map { it.toMix() },
    )
}

internal fun SliceOutcome.toParcel() = SliceOutcomeParcel().also {
    it.jobId = jobId.value
    when (this) {
        is SliceOutcome.Success -> {
            it.kind = SliceOutcomeParcel.SUCCESS
            it.gcodePath = gcodePath.value
            it.toolpathsPath = toolpaths?.value
            it.wipeTowerPath = wipeTower?.value
            it.sliceInfoPath = sliceInfo?.value
            it.layerCount = statistics.layerCount
            it.estimatedPrintTimeSeconds = statistics.estimatedPrintTimeSeconds
            it.stealthPrintTimeSeconds = statistics.stealthPrintTimeSeconds
            it.filamentMillimeters = statistics.filamentMillimeters
            it.cost = statistics.cost
            it.filaments = statistics.filaments.map(FilamentUsage::filament).toIntArray()
            it.filamentAmounts = statistics.filaments.amounts()
            it.sequential = layerGcodeRules.sequential
            it.canChangeFilament = layerGcodeRules.canChangeFilament
            it.hasTemplate = layerGcodeRules.hasTemplate
            it.outputName = outputName
            it.outputNameError = outputNameError
            it.notices = notices.map { notice ->
                SliceNoticeParcel().also { parcel ->
                    parcel.level = notice.level.name
                    parcel.text = notice.text.toParcels()
                    parcel.objectIndex = notice.objectIndex
                    parcel.instanceIndex = notice.instanceIndex
                    parcel.stepWarning = notice.stepWarning
                }
            }.toTypedArray()
            it.printReady = printReady
            it.postProcessSkipped = postProcessSkipped
            it.primeTowerOutside = primeTowerOutside
            it.spiralVase = layerGcodeRules.spiralVase
            it.topZ = layerGcodeRules.topZ
            it.addLineNumber = addLineNumber
            patternGcodes?.let { codes ->
                it.patternGcodesSet = true
                it.patternGcodeHeights = codes.map(LayerGcode::printZ).toDoubleArray()
                it.patternGcodeTypes = codes.map { code -> code.type.name }.toTypedArray()
                it.patternGcodeExtruders = codes.map(LayerGcode::extruder).toIntArray()
                it.patternGcodeColors = codes.map(LayerGcode::color).toTypedArray()
                it.patternGcodeExtras = codes.map(LayerGcode::extra).toTypedArray()
            }
        }

        is SliceOutcome.Failure -> {
            it.kind = SliceOutcomeParcel.FAILURE
            it.failureCode = code.name
            it.message = message
            it.recoverable = recoverable
            it.objectIndices = objectIndices.toIntArray()
        }

        is SliceOutcome.Cancelled -> it.kind = SliceOutcomeParcel.CANCELLED
    }
}

internal fun SliceOutcomeParcel.toSliceOutcome(): SliceOutcome {
    val id = SliceJobId(jobId)
    return when (kind) {
        SliceOutcomeParcel.SUCCESS -> SliceOutcome.Success(
            jobId = id,
            gcodePath = OutputPath(checkNotNull(gcodePath)),
            statistics = SliceStatistics(
                layerCount,
                estimatedPrintTimeSeconds,
                filamentMillimeters,
                cost,
                filamentUsagesOf(filaments ?: IntArray(0), filamentAmounts ?: DoubleArray(0)),
                stealthPrintTimeSeconds,
            ),
            toolpaths = toolpathsPath?.let(::ScenePath),
            wipeTower = wipeTowerPath?.let(::ScenePath),
            sliceInfo = sliceInfoPath?.let(::ScenePath),
            layerGcodeRules = LayerGcodeRules(sequential, canChangeFilament, hasTemplate, spiralVase, topZ),
            outputName = outputName.orEmpty(),
            outputNameError = outputNameError.orEmpty(),
            notices = notices.orEmpty().map { parcel ->
                SliceNotice(SliceNoticeLevel.valueOf(parcel.level), parcel.text.toTexts(), parcel.objectIndex, parcel.instanceIndex, parcel.stepWarning)
            },
            printReady = printReady,
            postProcessSkipped = postProcessSkipped,
            primeTowerOutside = primeTowerOutside,
            addLineNumber = addLineNumber,
            patternGcodes = if (patternGcodesSet) {
                layerGcodesOf(patternGcodeHeights ?: DoubleArray(0), patternGcodeTypes, patternGcodeExtruders, patternGcodeColors, patternGcodeExtras)
            } else {
                null
            },
        )

        SliceOutcomeParcel.FAILURE -> SliceOutcome.Failure(
            jobId = id,
            code = SliceFailureCode.valueOf(checkNotNull(failureCode)),
            message = message.orEmpty(),
            recoverable = recoverable,
            objectIndices = objectIndices?.toList().orEmpty(),
        )

        SliceOutcomeParcel.CANCELLED -> SliceOutcome.Cancelled(id)
        else -> error("Unknown slice outcome kind: $kind")
    }
}

internal fun SlicingProfileSelection.toParcel() = ProfilesParcel().also {
    it.printer = printer.value
    it.filament = filament.value
    it.process = process.value
    it.filaments = filaments.map(ProfileId::value).toTypedArray()
}

internal fun ProfilesParcel.toProfiles() = SlicingProfileSelection(
    printer = ProfileId(printer),
    filament = ProfileId(filament),
    process = ProfileId(process),
    filaments = filaments.orEmpty().map(::ProfileId),
)

internal fun ModelSource.toParcel() = ModelSourceParcel().also {
    when (this) {
        is ModelSource.LocalFile -> it.modelPath = path.value
        is ModelSource.BuiltIn -> it.builtInModel = model.name
    }
}

internal fun ModelSourceParcel.toModelSource(): ModelSource =
    builtInModel?.let { ModelSource.BuiltIn(BuiltInModel.valueOf(it)) }
        ?: ModelSource.LocalFile(ModelPath(checkNotNull(modelPath) { "Model source has no model" }))

internal fun ModelInspectionOutcome.toParcel() = InspectionParcel().also {
    when (this) {
        is ModelInspectionOutcome.Failure -> it.error = message
        is ModelInspectionOutcome.Success -> {
            it.facetCount = inspection.facetCount
            it.openEdges = inspection.openEdges
            it.volume = inspection.volume
            it.widthMillimeters = inspection.dimensions.widthMillimeters
            it.depthMillimeters = inspection.dimensions.depthMillimeters
            it.heightMillimeters = inspection.dimensions.heightMillimeters
            it.meshPath = inspection.mesh.value
            it.placement = inspection.placement.columns.toDoubleArray()
            it.fit = inspection.fit.name
            with(inspection.boundingSphere) {
                it.sphereCenter = doubleArrayOf(center.x, center.y, center.z)
                it.sphereRadius = radius
            }
            it.rotationDegrees = with(inspection.rotationDegrees) { doubleArrayOf(x, y, z) }
            it.unscaledSize = with(inspection.unscaledDimensions) { doubleArrayOf(widthMillimeters, depthMillimeters, heightMillimeters) }
            it.localSize = with(inspection.localDimensions) { doubleArrayOf(widthMillimeters, depthMillimeters, heightMillimeters) }
            it.boxCenter = with(inspection.boxCenter) { doubleArrayOf(x, y, z) }
        }
    }
}

internal fun InspectionParcel.toInspectionOutcome(): ModelInspectionOutcome {
    error?.let { return ModelInspectionOutcome.Failure(it) }
    return ModelInspectionOutcome.Success(toInspection())
}

/** A placed copy with the copies that followed it. */
internal fun ModelInspectionOutcome.toPlacementParcel() = PlacementParcel().also {
    it.inspection = toParcel()
    val synchronized = (this as? ModelInspectionOutcome.Success)?.synchronized.orEmpty().toList()
    it.synchronizedIndexes = synchronized.map { (index, _) -> index }.toIntArray()
    it.synchronizedCopies = synchronized.map { (_, copy) -> ModelInspectionOutcome.Success(copy).toParcel() }.toTypedArray()
}

internal fun PlacementParcel.toPlacementOutcome(): ModelInspectionOutcome {
    val placed = checkNotNull(inspection).toInspectionOutcome()
    if (placed !is ModelInspectionOutcome.Success) return placed
    val indexes = synchronizedIndexes ?: IntArray(0)
    val copies = synchronizedCopies.orEmpty()
    return placed.copy(synchronized = indexes.indices.associate { indexes[it] to copies[it].toInspection() })
}

private fun InspectionParcel.toInspection() = ModelInspection(
    facetCount = facetCount,
    openEdges = openEdges,
    volume = volume,
    dimensions = ModelDimensions(widthMillimeters, depthMillimeters, heightMillimeters),
    boxCenter = checkNotNull(boxCenter).toVector(),
    mesh = ScenePath(checkNotNull(meshPath)),
    placement = Transform3(checkNotNull(placement).toList()),
    fit = BuildVolumeFit.valueOf(checkNotNull(fit)),
    boundingSphere = BoundingSphere(checkNotNull(sphereCenter).toVector(), sphereRadius),
    rotationDegrees = checkNotNull(rotationDegrees).toVector(),
    unscaledDimensions = checkNotNull(unscaledSize).let { ModelDimensions(it[0], it[1], it[2]) },
    localDimensions = (localSize ?: checkNotNull(unscaledSize)).let { ModelDimensions(it[0], it[1], it[2]) },
)

internal fun PlateInspectionOutcome.toParcel() = PlateInspectionParcel().also {
    when (this) {
        is PlateInspectionOutcome.Failure -> it.error = message
        PlateInspectionOutcome.Cancelled -> it.cancelled = true
        is PlateInspectionOutcome.Success -> {
            it.inspections = Array(inspections.size) { index ->
                PlateObjectInspectionParcel().also { object_ ->
                    object_.instances = Array(inspections[index].size) { copy ->
                        ModelInspectionOutcome.Success(inspections[index][copy]).toParcel()
                    }
                }
            }
            it.plates = plates ?: 0
            it.objectOrder = objectOrder.toIntArray()
            it.zeroSizeObjects = zeroSizeObjects.toTypedArray()
        }
    }
}

internal fun PlateInspectionParcel.toPlateInspectionOutcome(): PlateInspectionOutcome {
    error?.let { return PlateInspectionOutcome.Failure(it) }
    if (cancelled) return PlateInspectionOutcome.Cancelled
    return PlateInspectionOutcome.Success(
        checkNotNull(inspections).map { object_ -> object_.instances.orEmpty().map { it.toInspection() } },
        plates = plates.takeIf { it > 0 },
        objectOrder = objectOrder?.toList().orEmpty(),
        zeroSizeObjects = zeroSizeObjects?.toList().orEmpty(),
    )
}

internal fun FlushVolumesOutcome.toParcel() = FlushVolumesParcel().also {
    when (this) {
        is FlushVolumesOutcome.Failure -> it.error = message
        is FlushVolumesOutcome.Success -> with(volumes) {
            it.filaments = filaments
            it.nozzles = nozzles
            it.matrix = matrix.toDoubleArray()
            it.automatic = automatic.toDoubleArray()
            it.multipliers = multipliers.toDoubleArray()
            it.modified = modified
        }
    }
    it.updated = this is FlushVolumesOutcome.Success && updated
}

internal fun FlushVolumesParcel.toOutcome(): FlushVolumesOutcome = error?.let(FlushVolumesOutcome::Failure)
    ?: FlushVolumesOutcome.Success(
        FlushVolumes(
            filaments = filaments,
            nozzles = nozzles,
            matrix = matrix?.toList().orEmpty(),
            automatic = automatic?.toList().orEmpty(),
            multipliers = multipliers?.toList().orEmpty(),
            modified = modified,
        ),
        updated = updated,
    )

internal fun PaintingOutcome.toParcel() = PaintingParcel().also {
    when (this) {
        is PaintingOutcome.Failure -> it.error = message
        is PaintingOutcome.Success -> with(surface) {
            it.hit = hit
            it.states = states.toIntArray()
            it.meshes = meshes.map(ScenePath::value).toTypedArray()
            it.volumes = volumes.toIntArray()
            it.facets = facets.value
            it.partFacets = partFacets.map(PaintedFacets::value).toTypedArray()
            it.canUndo = canUndo
            it.canRedo = canRedo
        }
    }
}

internal fun PaintingParcel.toOutcome(): PaintingOutcome = error?.let(PaintingOutcome::Failure)
    ?: PaintingOutcome.Success(
        PaintedSurface(
            hit = hit,
            states = states?.toList().orEmpty(),
            meshes = meshes?.map(::ScenePath).orEmpty(),
            volumes = volumes?.toList().orEmpty(),
            facets = PaintedFacets(facets.orEmpty()),
            partFacets = partFacets?.map(::PaintedFacets).orEmpty(),
            canUndo = canUndo,
            canRedo = canRedo,
        ),
    )

internal fun WipeTowerOutcome.toParcel() = WipeTowerParcel().also {
    when (this) {
        is WipeTowerOutcome.Failure -> it.error = message
        is WipeTowerOutcome.Success -> with(tower) {
            it.shown = shown
            it.x = x
            it.y = y
            it.width = width
            it.depth = depth
            it.height = height
            it.rotation = rotation
            it.brimWidth = brimWidth
            it.filaments = filaments.toIntArray()
            it.primeTower = primeTower
            it.flushInto = flushInto.map(FlushOption::name).toTypedArray()
        }
    }
}

internal fun BeltPurgeTowerOutcome.toParcel() = BeltPurgeTowerParcel().also {
    when (this) {
        is BeltPurgeTowerOutcome.Failure -> it.error = message
        is BeltPurgeTowerOutcome.Success -> {
            it.removed = removed.toIntArray()
            it.added = ModelLoadOutcome.Success(added, emptyList(), appended = true).toParcel()
            it.signatures = signatures.toLongArray()
        }
    }
}

internal fun BeltPurgeTowerParcel.toOutcome(): BeltPurgeTowerOutcome {
    error?.let { return BeltPurgeTowerOutcome.Failure(it) }
    val loaded = added?.toModelLoadOutcome() as? ModelLoadOutcome.Success
    return BeltPurgeTowerOutcome.Success(
        removed = removed?.toList().orEmpty(),
        added = loaded?.objects.orEmpty(),
        signatures = signatures?.toList().orEmpty(),
    )
}

internal fun WipeTowerParcel.toOutcome(): WipeTowerOutcome = error?.let(WipeTowerOutcome::Failure)
    ?: WipeTowerOutcome.Success(
        WipeTower(
            shown = shown,
            x = x,
            y = y,
            width = width,
            depth = depth,
            height = height,
            rotation = rotation,
            brimWidth = brimWidth,
            filaments = filaments?.toList().orEmpty(),
            primeTower = primeTower,
            flushInto = flushInto.orEmpty().mapNotNullTo(mutableSetOf()) { name -> FlushOption.entries.firstOrNull { it.name == name } },
        ),
    )

internal fun PlateDescriptionOutcome.toParcel() = PlateDescriptionParcel().also {
    when (this) {
        is PlateDescriptionOutcome.Failure -> it.error = message
        is PlateDescriptionOutcome.Success -> with(description) {
            it.printableArea = geometry.printableArea.toCoordinates()
            it.printableHeight = geometry.printableHeight
            it.plateTriangles = geometry.plateTriangles.toCoordinates()
            it.excludeTriangles = geometry.excludeTriangles.toCoordinates()
            it.thinGridLines = geometry.thinGridLines.toCoordinates()
            it.boldGridLines = geometry.boldGridLines.toCoordinates()
            it.bedModel = geometry.bedModel?.value
            it.bedTexture = geometry.bedTexture?.value
            it.filamentColor = floatArrayOf(filamentColor.red, filamentColor.green, filamentColor.blue, filamentColor.alpha)
            it.buildVolumeShape = geometry.buildVolumeShape.name
            it.circle = geometry.circle?.let { circle -> doubleArrayOf(circle.center.x, circle.center.y, circle.radius) }
            it.hotendModel = hotendModel?.value
            it.defaultBed = geometry.defaultBed
            it.bedTypeLogo = geometry.bedTypeLogo
            it.logoKinds = geometry.bedLogos.map { logo -> logo.kind.name }.toTypedArray()
            it.logoBedTypes = geometry.bedLogos.map(BedLogo::bedType).toTypedArray()
            it.logoRects = geometry.bedLogos.flatMap { logo -> listOf(logo.x, logo.y, logo.width, logo.height) }.toDoubleArray()
            it.logoTextures = geometry.bedLogos.map { logo -> logo.texture.value }.toTypedArray()
            it.imexZoneModes = geometry.imexZones.map(ImexZone::mode).toTypedArray()
            it.imexZoneKinds = geometry.imexZones.map { zone -> zone.kind.name }.toTypedArray()
            it.imexZoneCounts = geometry.imexZones.map { zone -> zone.triangles.size }.toIntArray()
            it.imexZoneTriangles = geometry.imexZones.flatMap(ImexZone::triangles).toCoordinates()
            it.imexTheme = geometry.imexTheme.name
            it.imexMarkerModes = geometry.imexMarkerPlans.map(ImexMarkerPlan::mode).toTypedArray()
            it.imexMarkerPrimaryHeads = geometry.imexMarkerPlans.map(ImexMarkerPlan::primaryHead).toIntArray()
            it.imexMarkerBoxes = geometry.imexMarkerPlans
                .flatMap { plan -> listOf(plan.primaryBoxOffsetX, plan.primaryBoxOffsetY, plan.boxWidthX, plan.boxWidthY) }.toDoubleArray()
            it.imexMarkerCounts = geometry.imexMarkerPlans.map { plan -> plan.carriages.size }.toIntArray()
            it.imexMarkerHeads = geometry.imexMarkerPlans.flatMap { plan -> plan.carriages.map(ImexCarriage::head) }.toIntArray()
            it.imexMarkerCarriages = geometry.imexMarkerPlans.flatMap { plan ->
                plan.carriages.flatMap { carriage ->
                    listOf(
                        if (carriage.mirrorX) 1.0 else 0.0,
                        if (carriage.mirrorY) 1.0 else 0.0,
                        carriage.xTerm,
                        carriage.yTerm,
                        carriage.boxOffsetX,
                        carriage.boxOffsetY,
                    )
                }
            }.toDoubleArray()
            it.imexGhostModes = geometry.imexGhostHeads.map(ImexGhostHead::mode).toTypedArray()
            it.imexGhostHeads = geometry.imexGhostHeads.map(ImexGhostHead::head).toIntArray()
            it.imexGhostTransforms = geometry.imexGhostHeads.flatMap { ghost -> ghost.transform.columns }.toDoubleArray()
            it.exclusionVolumeExtruders = geometry.exclusionVolumes.map(ExclusionVolume::extruder).toIntArray()
            it.exclusionVolumeRanges = geometry.exclusionVolumes.flatMap { volume -> listOf(volume.zMin, volume.zMax) }.toDoubleArray()
            it.exclusionVolumeCounts = geometry.exclusionVolumes.cornerCounts()
            it.exclusionVolumePoints = geometry.exclusionVolumes.corners().toCoordinates()
            it.exclusionColors = geometry.exclusionColors.toComponents()
            it.beltOpenY = geometry.beltOpenY
            it.gravityUp = geometry.gravityUp?.let { up -> doubleArrayOf(up.x, up.y, up.z) }
        }
    }
}

internal fun PlateDescriptionParcel.toPlateDescriptionOutcome(): PlateDescriptionOutcome {
    error?.let { return PlateDescriptionOutcome.Failure(it) }
    val color = checkNotNull(filamentColor)
    return PlateDescriptionOutcome.Success(
        PlateDescription(
            geometry = PlateGeometry(
                printableArea = printableArea.toPoints(),
                printableHeight = printableHeight,
                plateTriangles = plateTriangles.toPoints(),
                excludeTriangles = excludeTriangles.toPoints(),
                thinGridLines = thinGridLines.toPoints(),
                boldGridLines = boldGridLines.toPoints(),
                bedModel = bedModel?.let(::ScenePath),
                bedTexture = bedTexture?.let(::ScenePath),
                buildVolumeShape = buildVolumeShape?.let(BuildVolumeShape::valueOf) ?: BuildVolumeShape.RECTANGLE,
                circle = circle?.let { PlateCircle(Point2(it[0], it[1]), it[2]) },
                defaultBed = defaultBed,
                bedTypeLogo = bedTypeLogo,
                bedLogos = logoKinds.orEmpty().indices.map { index ->
                    val rects = logoRects ?: DoubleArray(0)
                    BedLogo(
                        kind = BedLogoKind.valueOf(logoKinds!![index]),
                        bedType = logoBedTypes?.getOrNull(index).orEmpty(),
                        texture = ScenePath(logoTextures!![index]),
                        x = rects[index * 4],
                        y = rects[index * 4 + 1],
                        width = rects[index * 4 + 2],
                        height = rects[index * 4 + 3],
                    )
                },
                imexZones = imexZones(),
                imexTheme = imexTheme?.let { name -> ImexVizTheme.entries.firstOrNull { it.name == name } } ?: ImexVizTheme.STANDARD,
                imexMarkerPlans = imexMarkerPlans(),
                imexGhostHeads = (imexGhostHeads ?: IntArray(0)).toList().mapIndexed { index, head ->
                    ImexGhostHead(
                        mode = imexGhostModes?.getOrNull(index).orEmpty(),
                        head = head,
                        transform = Transform3(List(16) { imexGhostTransforms!![index * 16 + it] }),
                    )
                },
                exclusionVolumes = exclusionVolumesOf(
                    exclusionVolumeExtruders ?: IntArray(0),
                    exclusionVolumeRanges ?: DoubleArray(0),
                    exclusionVolumeCounts ?: IntArray(0),
                    exclusionVolumePoints.toPoints(),
                ),
                exclusionColors = colorsOf(exclusionColors ?: FloatArray(0)),
                beltOpenY = beltOpenY,
                gravityUp = gravityUp?.takeIf { it.size == 3 }?.let { Vector3(it[0], it[1], it[2]) },
            ),
            filamentColor = ColorRgba(color[0], color[1], color[2], color[3]),
            hotendModel = hotendModel?.let(::ScenePath),
        ),
    )
}

/** The IDEX/IQEX marker plans, each its carriages from the carriages one after another. */
private fun PlateDescriptionParcel.imexMarkerPlans(): List<ImexMarkerPlan> {
    val counts = imexMarkerCounts ?: return emptyList()
    val values = imexMarkerCarriages ?: DoubleArray(0)
    val boxes = imexMarkerBoxes ?: DoubleArray(0)
    var at = 0
    return counts.indices.map { index ->
        val count = counts[index]
        val carriages = List(count) { carriage ->
            val base = (at + carriage) * 6
            ImexCarriage(
                head = imexMarkerHeads!![at + carriage],
                mirrorX = values[base] != 0.0,
                mirrorY = values[base + 1] != 0.0,
                xTerm = values[base + 2],
                yTerm = values[base + 3],
                boxOffsetX = values[base + 4],
                boxOffsetY = values[base + 5],
            )
        }
        at += count
        ImexMarkerPlan(
            mode = imexMarkerModes?.getOrNull(index).orEmpty(),
            primaryHead = imexMarkerPrimaryHeads?.getOrNull(index) ?: -1,
            primaryBoxOffsetX = boxes[index * 4],
            primaryBoxOffsetY = boxes[index * 4 + 1],
            boxWidthX = boxes[index * 4 + 2],
            boxWidthY = boxes[index * 4 + 3],
            carriages = carriages,
        )
    }
}

/** The IDEX/IQEX zones, each its corners from the triangles one after another. */
private fun PlateDescriptionParcel.imexZones(): List<ImexZone> {
    val corners = imexZoneTriangles.toPoints()
    var at = 0
    return (imexZoneCounts?.indices ?: IntRange.EMPTY).map { index: Int ->
        val count = imexZoneCounts!![index]
        ImexZone(
            mode = imexZoneModes?.getOrNull(index).orEmpty(),
            kind = ImexZoneKind.valueOf(imexZoneKinds!![index]),
            triangles = corners.subList(at, at + count),
        ).also { at += count }
    }
}

private fun List<Point2>.toCoordinates() = DoubleArray(size * 2) { index ->
    val point = this[index / 2]
    if (index % 2 == 0) point.x else point.y
}

private fun DoubleArray?.toPoints(): List<Point2> {
    val coordinates = this ?: return emptyList()
    return (coordinates.indices step 2).map { Point2(coordinates[it], coordinates[it + 1]) }
}

private fun DoubleArray.toVector() = Vector3(this[0], this[1], this[2])

internal fun Manipulation.parcelName(): String = when (this) {
    Manipulation.Move -> "Move"
    Manipulation.Rotate -> "Rotate"
    Manipulation.Scale -> "Scale"
    Manipulation.ResetRotation -> "ResetRotation"
    is Manipulation.LayOnFace -> "LayOnFace"
    Manipulation.EnsureOnBed -> "EnsureOnBed"
    is Manipulation.Mirror -> "Mirror${axis.name}"
    Manipulation.Center -> "Center"
    Manipulation.Drop -> "Drop"
    Manipulation.ObjectChanged -> "ObjectChanged"
}

internal fun Manipulation.parcelFaceNormal(): DoubleArray? = (this as? Manipulation.LayOnFace)?.normal?.let { doubleArrayOf(it.x, it.y, it.z) }

internal fun manipulationOf(name: String, faceNormal: DoubleArray?): Manipulation = when (name) {
    "Move" -> Manipulation.Move
    "Rotate" -> Manipulation.Rotate
    "Scale" -> Manipulation.Scale
    "ResetRotation" -> Manipulation.ResetRotation
    "LayOnFace" -> Manipulation.LayOnFace(checkNotNull(faceNormal).toVector())
    "EnsureOnBed" -> Manipulation.EnsureOnBed
    "MirrorX" -> Manipulation.Mirror(Axis.X)
    "MirrorY" -> Manipulation.Mirror(Axis.Y)
    "MirrorZ" -> Manipulation.Mirror(Axis.Z)
    "Center" -> Manipulation.Center
    "Drop" -> Manipulation.Drop
    "ObjectChanged" -> Manipulation.ObjectChanged
    else -> error("Unknown manipulation $name")
}

internal fun PlateManipulation.parcelName(): String = when (this) {
    is PlateManipulation.AutoOrient -> "AutoOrient"
    is PlateManipulation.Arrange -> "Arrange"
    PlateManipulation.UpdatePrintVolume -> "UpdatePrintVolume"
    is PlateManipulation.ArrangePlate -> "ArrangePlate"
    is PlateManipulation.FillBed -> "FillBed"
}

internal fun PlateManipulation.parcelSelected(): Array<String> = when (this) {
    is PlateManipulation.AutoOrient -> selected.map(ScenePath::value).toTypedArray()
    is PlateManipulation.FillBed -> arrayOf(mesh.value)
    else -> emptyArray()
}

internal fun PlateManipulation.parcelInstance(): Int = (this as? PlateManipulation.FillBed)?.instance ?: -1

internal fun PlateManipulation.parcelArrangeSettings(): ArrangeSettingsParcel? = when (this) {
    is PlateManipulation.Arrange -> settings
    is PlateManipulation.ArrangePlate -> settings
    is PlateManipulation.FillBed -> settings
    else -> null
}?.let { settings ->
    ArrangeSettingsParcel().also {
        it.distance = settings.distance
        it.enableRotation = settings.enableRotation
        it.allowMultiMaterialsOnSamePlate = settings.allowMultiMaterialsOnSamePlate
        it.alignToYAxis = settings.alignToYAxis
        it.avoidExtrusionCaliRegion = settings.avoidExtrusionCaliRegion
    }
}

internal fun plateManipulationOf(
    name: String,
    selected: Array<String>,
    arrange: ArrangeSettingsParcel?,
    instance: Int,
    lockedPlates: IntArray,
    plateSettings: List<ModelSettings> = emptyList(),
): PlateManipulation {
    fun settings() = checkNotNull(arrange).let {
        ArrangeSettings(it.distance, it.enableRotation, it.allowMultiMaterialsOnSamePlate, it.alignToYAxis, it.avoidExtrusionCaliRegion)
    }
    val locked = lockedPlates.toSet()
    return when (name) {
        "AutoOrient" -> PlateManipulation.AutoOrient(selected.mapTo(LinkedHashSet(), ::ScenePath), locked)
        "Arrange" -> PlateManipulation.Arrange(settings(), locked, plateSettings)
        "UpdatePrintVolume" -> PlateManipulation.UpdatePrintVolume
        "ArrangePlate" -> PlateManipulation.ArrangePlate(settings(), locked, plateSettings)
        "FillBed" -> PlateManipulation.FillBed(ScenePath(selected.single()), instance.takeIf { it >= 0 }, settings(), locked, plateSettings)
        else -> error("Unknown manipulation $name")
    }
}

internal fun PresetsOutcome.toParcel() = PresetsParcel().also { parcel ->
    when (this) {
        is PresetsOutcome.Failure -> parcel.error = message
        is PresetsOutcome.Success -> parcel.fill(presets)
        is PresetsOutcome.UnsavedChanges -> {
            parcel.fill(presets)
            parcel.asksUnsavedChanges = true
            parcel.changedKind = kind.name
            parcel.canTransfer = canTransfer
            parcel.saveName = saveName
            parcel.saveNameCopySuffix = saveNameCopySuffix
            parcel.saveCanOverwrite = saveCanOverwrite
            parcel.unsavedChanges = changes.map { it.toParcel() }.toTypedArray()
            parcel.changedPreset = presetName
            parcel.transferDropped = transferDropped.toTypedArray()
            parcel.cancelSelects = cancelSelects
        }
    }
}

private fun PresetsParcel.fill(presets: Presets) {
    selection = presets.selection.toParcel()
    setupRequired = presets.setupRequired
    printers = presets.printers.toParcels()
    filaments = presets.filaments.toParcels()
    processes = presets.processes.toParcels()
    tabPrinters = presets.tabPrinters.toParcels()
    tabFilaments = presets.tabFilaments.toParcels()
    filamentColors = presets.filamentColors.toTypedArray()
    filamentMultiColors = presets.filamentMultiColors.toTypedArray()
    filamentColorTypes = presets.filamentColorTypes.toTypedArray()
    filamentTypes = presets.filamentTypes.toTypedArray()
    filamentDisplayTypes = presets.filamentDisplayTypes.toTypedArray()
    nozzleDiameters = presets.nozzleDiameters.toTypedArray()
    nozzleDiameter = presets.nozzleDiameter
    bedTypeValues = presets.bedTypes.map(BedTypeChoice::value).toTypedArray()
    bedTypeLabels = presets.bedTypes.map(BedTypeChoice::label).toTypedArray()
    bedType = presets.bedType
    bedTypeSelectable = presets.bedTypeSelectable
    plateBedTypeSelectable = presets.plateBedTypeSelectable
    multiMaterialButtons = presets.multiMaterialButtons
    i3Structure = presets.i3Structure
    sequentialPrint = presets.sequentialPrint
    minLayerHeights = presets.minLayerHeights.toDoubleArray()
    printerCover = presets.printerCover
    nozzleType = presets.nozzleType
    extruderCount = presets.extruderCount
    pelletPrinter = presets.pelletPrinter
    physicalFilaments = presets.physicalFilaments
    mixedFilaments = presets.mixedFilaments.map { slot ->
        MixedFilamentSlotParcel().also {
            it.slot = slot.slot
            it.mix = slot.mix.toParcel()
            it.broken = slot.broken
            it.ramp = slot.ramp.toTypedArray()
        }
    }.toTypedArray()
    imexModes = presets.imexModes.map(ImexModeChoice::name).toTypedArray()
    imexModeKinds = presets.imexModes.map { it.kind.name }.toTypedArray()
    imexProcessMode = presets.imexProcessMode
    imexPhysicalExtruderMap = presets.imexPhysicalExtruderMap.toIntArray()
    extruderCards = presets.extruderCards.map { card ->
        ExtruderCardParcel().also {
            it.extruder = card.extruder
            it.title = card.title
            it.diameters = card.diameters.toTypedArray()
            it.diameter = card.diameter
            it.flowTypes = card.flowTypes.map(NozzleFlowType::value).toIntArray()
            it.flowLabels = card.flowTypes.map(NozzleFlowType::label).toTypedArray()
            it.flowType = card.flowType
            it.flowShown = card.flowShown
            it.ams4 = card.ams4
            it.ams1 = card.ams1
        }
    }.toTypedArray()
}

internal fun MixedFilament.toParcel() = MixedFilamentParcel().also {
    it.components = components.toIntArray()
    it.ratios = ratios.toIntArray()
    it.gradient = gradient
    it.gradientDirection = gradientDirection
    it.perPartGradient = perPartGradient
    it.curve = gradientCurve.flatMap { point -> listOf(point.x, point.y, point.tangentIn, point.tangentOut) }.toDoubleArray()
}

internal fun MixedFilamentParcel.toMix() = MixedFilament(
    components = components?.toList().orEmpty(),
    ratios = ratios?.toList().orEmpty(),
    gradient = gradient,
    gradientDirection = gradientDirection,
    perPartGradient = perPartGradient,
    gradientCurve = curve?.toList().orEmpty().chunked(4).filter { it.size == 4 }.map { GradientPoint(it[0], it[1], it[2], it[3]) },
)

internal fun MixedFilamentPreview.toParcel() = MixedFilamentPreviewParcel().also {
    it.color = color
    it.ramp = ramp.toTypedArray()
    it.hasUnselected = hasUnselected
    it.mismatched = mismatchedTypes.zip(mismatchedSlots).map { (type, slots) ->
        MixedFilamentRecommendationParcel().also { group ->
            group.names = type
            group.components = slots.toIntArray()
        }
    }.toTypedArray()
    it.recommendations = recommendations.map { recommendation ->
        MixedFilamentRecommendationParcel().also { parcel ->
            parcel.components = recommendation.components.toIntArray()
            parcel.ratios = recommendation.ratios.toIntArray()
            parcel.color = recommendation.color
            parcel.names = recommendation.names
        }
    }.toTypedArray()
}

internal fun ColorDecomposition.toParcel() = ColorDecompositionParcel().also {
    it.target = target
    it.colors = colors.toTypedArray()
    it.names = names.toTypedArray()
    it.types = types.toTypedArray()
    it.official = official.toBooleanArray()
    it.source = source
    it.filamentCount = filamentCount
    it.preferredType = preferredType
    it.results = results.map { result ->
        ColorDecomposeResultParcel().also { parcel ->
            parcel.mode = result.mode.ordinal
            parcel.matchedColor = result.matchedColor
            parcel.componentColors = result.components.map(DecomposeComponent::color).toTypedArray()
            parcel.componentRatios = result.components.map(DecomposeComponent::ratio).toIntArray()
            parcel.componentFilaments = result.components.map(DecomposeComponent::filament).toIntArray()
            parcel.componentBases = result.components.map { component -> component.base.ordinal }.toIntArray()
            parcel.newPhysical = result.newPhysical
            parcel.mix = result.mix?.toParcel()
            parcel.missingComponents = result.missing.map(DecomposeMissingComponent::component).toIntArray()
            parcel.missingColors = result.missing.map(DecomposeMissingComponent::color).toTypedArray()
            parcel.missingPresets = result.missing.map(DecomposeMissingComponent::preset).toTypedArray()
            parcel.missingBases = result.missing.map { missing -> missing.base.ordinal }.toIntArray()
            parcel.missingTypes = result.missing.map(DecomposeMissingComponent::basicType).toTypedArray()
        }
    }.toTypedArray()
}

internal fun ColorDecompositionParcel.toDecomposition() = ColorDecomposition(
    target = target.orEmpty(),
    colors = colors?.toList().orEmpty(),
    names = names?.toList().orEmpty(),
    types = types?.toList().orEmpty(),
    official = official?.toList().orEmpty(),
    source = source,
    filamentCount = filamentCount,
    preferredType = preferredType.orEmpty(),
    results = results.orEmpty().map { result ->
        val colors = result.componentColors.orEmpty()
        val missingComponents = result.missingComponents ?: IntArray(0)
        ColorDecomposeResult(
            mode = ColorDecomposeMode.entries.getOrElse(result.mode) { ColorDecomposeMode.MATERIAL_LIST },
            matchedColor = result.matchedColor.orEmpty(),
            components = colors.indices.map { index ->
                DecomposeComponent(
                    color = colors[index],
                    ratio = result.componentRatios?.getOrNull(index) ?: 0,
                    filament = result.componentFilaments?.getOrNull(index) ?: -1,
                    base = DecomposeBaseColor.entries.getOrElse(result.componentBases?.getOrNull(index) ?: 0) { DecomposeBaseColor.NONE },
                )
            },
            newPhysical = result.newPhysical,
            mix = result.mix?.toMix(),
            missing = missingComponents.indices.map { index ->
                DecomposeMissingComponent(
                    component = missingComponents[index],
                    color = result.missingColors?.getOrNull(index).orEmpty(),
                    preset = result.missingPresets?.getOrNull(index).orEmpty(),
                    base = DecomposeBaseColor.entries.getOrElse(result.missingBases?.getOrNull(index) ?: 0) { DecomposeBaseColor.NONE },
                    basicType = result.missingTypes?.getOrNull(index).orEmpty(),
                )
            },
        )
    },
)

internal fun StandardRecipe?.toParcel() = StandardRecipeParcel().also {
    it.matchedColor = this?.matchedColor
    it.colors = this?.colors?.toTypedArray()
    it.ratios = this?.ratios?.toIntArray()
}

internal fun StandardRecipeParcel.toRecipe(): StandardRecipe? =
    matchedColor?.let { StandardRecipe(it, colors?.toList().orEmpty(), ratios?.toList().orEmpty()) }

internal fun MixedFilamentPreviewParcel.toPreview() = MixedFilamentPreview(
    color = color.orEmpty(),
    ramp = ramp?.toList().orEmpty(),
    hasUnselected = hasUnselected,
    mismatchedTypes = mismatched.orEmpty().map { it.names.orEmpty() },
    mismatchedSlots = mismatched.orEmpty().map { it.components?.toList().orEmpty() },
    recommendations = recommendations.orEmpty().map {
        MixedFilamentRecommendation(
            components = it.components?.toList().orEmpty(),
            ratios = it.ratios?.toList().orEmpty(),
            color = it.color.orEmpty(),
            names = it.names.orEmpty(),
        )
    },
)

internal fun PresetChange.toParcel() = PresetChangeParcel().also {
    it.id = id
    it.category = category.toParcels()
    it.group = group.toParcels()
    it.label = label.toParcels()
    it.oldValue = oldValue.toParcels()
    it.newValue = newValue.toParcels()
}

internal fun PresetChangeParcel.toPresetChange() = PresetChange(
    id = id,
    category = category.toTexts(),
    group = group.toTexts(),
    label = label.toTexts(),
    oldValue = oldValue.toTexts(),
    newValue = newValue.toTexts(),
)

internal fun DirtyPresetsOutcome.toParcel() = DirtyPresetsParcel().also { parcel ->
    when (this) {
        is DirtyPresetsOutcome.Failure -> parcel.error = message
        is DirtyPresetsOutcome.Success -> parcel.presets = presets.map { preset ->
            DirtyPresetParcel().also {
                it.kind = preset.kind.name
                it.name = preset.name
                it.canOverwrite = preset.canOverwrite
                it.saveName = preset.saveName
                it.saveNameCopySuffix = preset.saveNameCopySuffix
                it.changes = preset.changes.map { change -> change.toParcel() }.toTypedArray()
            }
        }.toTypedArray()
    }
}

internal fun FilamentColorCodesOutcome.toParcel() = FilamentColorCodesParcel().also { parcel ->
    when (this) {
        is FilamentColorCodesOutcome.Failure -> parcel.error = message
        is FilamentColorCodesOutcome.Success -> {
            parcel.filamentType = codes.filamentType
            parcel.official = codes.official
            parcel.currentColors = codes.currentColors.toTypedArray()
            parcel.currentType = codes.currentType.name
            parcel.codes = codes.codes.map { code ->
                FilamentColorCodeParcel().also {
                    it.code = code.code
                    it.colors = code.colors.toTypedArray()
                    it.type = code.type.name
                    it.nameLanguages = code.names.keys.toTypedArray()
                    it.names = code.names.values.toTypedArray()
                }
            }.toTypedArray()
            parcel.currentCode = codes.currentCode
        }
    }
}

internal fun FilamentColorCodesParcel.toFilamentColorCodesOutcome(): FilamentColorCodesOutcome {
    error?.let { return FilamentColorCodesOutcome.Failure(it) }
    return FilamentColorCodesOutcome.Success(
        FilamentColorCodes(
            filamentType = filamentType.orEmpty(),
            official = official,
            currentColors = currentColors.orEmpty().toList(),
            currentType = FilamentColorType.valueOf(currentType ?: FilamentColorType.SINGLE.name),
            codes = codes.orEmpty().map { code ->
                FilamentColorCode(
                    code = code.code.orEmpty(),
                    colors = code.colors.orEmpty().toList(),
                    type = FilamentColorType.valueOf(code.type),
                    names = code.nameLanguages.orEmpty().zip(code.names.orEmpty()).toMap(),
                )
            },
            currentCode = currentCode,
        ),
    )
}

internal fun DirtyPresetsParcel.toDirtyPresetsOutcome(): DirtyPresetsOutcome {
    error?.let { return DirtyPresetsOutcome.Failure(it) }
    return DirtyPresetsOutcome.Success(
        presets.orEmpty().map { parcel ->
            DirtyPreset(
                kind = PresetKind.valueOf(parcel.kind),
                name = parcel.name,
                canOverwrite = parcel.canOverwrite,
                saveName = parcel.saveName,
                saveNameCopySuffix = parcel.saveNameCopySuffix,
                changes = parcel.changes.orEmpty().map { it.toPresetChange() },
            )
        },
    )
}

internal fun PresetsParcel.toPresetsOutcome(): PresetsOutcome {
    error?.let { return PresetsOutcome.Failure(it) }
    val presets = Presets(
        selection = checkNotNull(selection).toProfiles(),
        setupRequired = setupRequired,
        printers = printers.toItems(),
        filaments = filaments.toItems(),
        processes = processes.toItems(),
        tabPrinters = tabPrinters.toItems(),
        tabFilaments = tabFilaments.toItems(),
        filamentColors = filamentColors.orEmpty().toList(),
        filamentMultiColors = filamentMultiColors.orEmpty().toList(),
        filamentColorTypes = filamentColorTypes.orEmpty().toList(),
        filamentTypes = filamentTypes.orEmpty().toList(),
        filamentDisplayTypes = filamentDisplayTypes.orEmpty().toList(),
        nozzleDiameters = nozzleDiameters.orEmpty().toList(),
        nozzleDiameter = nozzleDiameter.orEmpty(),
        bedTypes = bedTypeValues.orEmpty().zip(bedTypeLabels.orEmpty(), ::BedTypeChoice),
        bedType = bedType.orEmpty(),
        bedTypeSelectable = bedTypeSelectable,
        plateBedTypeSelectable = plateBedTypeSelectable,
        multiMaterialButtons = multiMaterialButtons,
        i3Structure = i3Structure,
        sequentialPrint = sequentialPrint,
        minLayerHeights = minLayerHeights?.toList().orEmpty(),
        printerCover = printerCover.orEmpty(),
        nozzleType = nozzleType.orEmpty(),
        extruderCount = extruderCount,
        pelletPrinter = pelletPrinter,
        physicalFilaments = physicalFilaments,
        mixedFilaments = mixedFilaments.orEmpty().map { slot ->
            MixedFilamentSlot(
                slot = slot.slot,
                mix = slot.mix?.toMix() ?: MixedFilament(emptyList(), emptyList()),
                broken = slot.broken,
                ramp = slot.ramp?.toList().orEmpty(),
            )
        },
        imexModes = imexModes.orEmpty().mapIndexed { index, name ->
            ImexModeChoice(name, imexModeKinds?.getOrNull(index)?.let { kind -> ImexModeKind.entries.firstOrNull { it.name == kind } } ?: ImexModeKind.PRIMARY)
        },
        imexProcessMode = imexProcessMode.orEmpty(),
        imexPhysicalExtruderMap = imexPhysicalExtruderMap?.toList().orEmpty(),
        extruderCards = extruderCards.orEmpty().map { card ->
            val flowTypes = card.flowTypes ?: IntArray(0)
            ExtruderCard(
                extruder = card.extruder,
                title = card.title.orEmpty(),
                diameters = card.diameters?.toList().orEmpty(),
                diameter = card.diameter.orEmpty(),
                flowTypes = flowTypes.indices.map { NozzleFlowType(flowTypes[it], card.flowLabels?.getOrNull(it).orEmpty()) },
                flowType = card.flowType,
                flowShown = card.flowShown,
                ams4 = card.ams4,
                ams1 = card.ams1,
            )
        },
    )
    if (!asksUnsavedChanges) {
        return PresetsOutcome.Success(presets)
    }
    return PresetsOutcome.UnsavedChanges(
        presets = presets,
        kind = PresetKind.valueOf(changedKind.orEmpty()),
        changes = unsavedChanges.orEmpty().map { it.toPresetChange() },
        canTransfer = canTransfer,
        saveName = saveName.orEmpty(),
        saveNameCopySuffix = saveNameCopySuffix,
        saveCanOverwrite = saveCanOverwrite,
        presetName = changedPreset.orEmpty(),
        transferDropped = transferDropped.orEmpty().toList(),
        cancelSelects = cancelSelects,
    )
}

internal fun List<PresetListItem>.toParcels(): Array<PresetItemParcel> = Array(size) { index ->
    val item = this[index]
    PresetItemParcel().also {
        it.name = item.name
        it.label = item.label
        it.group = item.group.name
        it.subgroup = item.subgroup
        it.subgroupMsgid = item.subgroupMsgid
        it.selected = item.selected
        it.color = item.color
    }
}

internal fun Array<PresetItemParcel>?.toItems(): List<PresetListItem> =
    orEmpty().map { PresetListItem(it.name, it.label, PresetGroup.valueOf(it.group), it.subgroup, it.selected, it.subgroupMsgid, it.color.orEmpty()) }

internal fun PresetChoice.parcelKind(): String = when (this) {
    is PresetChoice.Printer -> "Printer"
    is PresetChoice.PrinterModel -> "PrinterModel"
    is PresetChoice.NozzleDiameter -> "NozzleDiameter"
    is PresetChoice.ExtruderDiameters -> "ExtruderDiameters"
    is PresetChoice.Filament -> "Filament"
    is PresetChoice.Process -> "Process"
    is PresetChoice.SlotFilament -> "SlotFilament"
    is PresetChoice.EditFilament -> "EditFilament"
}

internal fun PresetChoice.parcelValue(): String = when (this) {
    is PresetChoice.Printer -> preset.value
    is PresetChoice.PrinterModel -> model
    is PresetChoice.NozzleDiameter -> diameter
    // The left and right diameters, separated by commas as the engine reads them.
    is PresetChoice.ExtruderDiameters -> diameters.joinToString(",")
    is PresetChoice.Filament -> preset.value
    is PresetChoice.Process -> preset.value
    is PresetChoice.SlotFilament -> preset.value
    is PresetChoice.EditFilament -> slot.toString()
}

internal fun presetChoiceOf(kind: String, value: String): PresetChoice = when (kind) {
    "Printer" -> PresetChoice.Printer(ProfileId(value))
    "PrinterModel" -> PresetChoice.PrinterModel(value)
    "NozzleDiameter" -> PresetChoice.NozzleDiameter(value)
    "ExtruderDiameters" -> PresetChoice.ExtruderDiameters(value.split(","))
    "Filament" -> PresetChoice.Filament(ProfileId(value))
    "Process" -> PresetChoice.Process(ProfileId(value))
    "SlotFilament" -> PresetChoice.SlotFilament(ProfileId(value))
    "EditFilament" -> PresetChoice.EditFilament(value.toInt())
    else -> error("Unknown preset choice $kind")
}

internal fun SetupPrintersOutcome.toParcel() = SetupPrintersParcel().also {
    when (this) {
        is SetupPrintersOutcome.Failure -> it.error = message
        is SetupPrintersOutcome.Success -> it.models = Array(models.size) { index ->
            val model = models[index]
            SetupPrinterModelParcel().also { parcel ->
                parcel.vendor = model.vendor
                parcel.id = model.id
                parcel.name = model.name
                parcel.nozzleDiameters = model.nozzleDiameters.toTypedArray()
                parcel.defaultMaterials = model.defaultMaterials.toTypedArray()
                parcel.cover = model.cover
                parcel.installedNozzles = model.installedNozzles.toTypedArray()
            }
        }
    }
}

internal fun SetupPrintersParcel.toSetupPrintersOutcome(): SetupPrintersOutcome {
    error?.let { return SetupPrintersOutcome.Failure(it) }
    return SetupPrintersOutcome.Success(
        checkNotNull(models).map {
            SetupPrinterModel(
                vendor = it.vendor,
                id = it.id,
                name = it.name,
                nozzleDiameters = it.nozzleDiameters.toList(),
                defaultMaterials = it.defaultMaterials.toList(),
                cover = it.cover,
                installedNozzles = it.installedNozzles.toList(),
            )
        },
    )
}

internal fun SetupFilamentsOutcome.toParcel() = SetupFilamentsParcel().also {
    when (this) {
        is SetupFilamentsOutcome.Failure -> it.error = message
        is SetupFilamentsOutcome.Success -> it.filaments = Array(filaments.size) { index ->
            val filament = filaments[index]
            SetupFilamentParcel().also { parcel ->
                parcel.name = filament.name
                parcel.vendor = filament.vendor
                parcel.type = filament.type
                parcel.models = filament.models.toIntArray()
                parcel.selected = filament.selected
            }
        }
    }
}

internal fun SetupFilamentsParcel.toSetupFilamentsOutcome(): SetupFilamentsOutcome {
    error?.let { return SetupFilamentsOutcome.Failure(it) }
    return SetupFilamentsOutcome.Success(
        checkNotNull(filaments).map { SetupFilament(it.name, it.vendor, it.type, it.models.toList(), it.selected) },
    )
}

internal fun VolumeDescriptionOutcome.toParcel() = VolumeDescriptionParcel().also {
    when (this) {
        is VolumeDescriptionOutcome.Failure -> it.error = message
        is VolumeDescriptionOutcome.Success -> it.values = description.values()
    }
}

internal fun VolumeDescriptionParcel.toOutcome(): VolumeDescriptionOutcome {
    error?.let { return VolumeDescriptionOutcome.Failure(it) }
    return VolumeDescriptionOutcome.Success(VolumeDescription.of(checkNotNull(values)))
}

internal fun FlatteningPlanesOutcome.toParcel() = FlatteningPlanesParcel().also {
    when (this) {
        is FlatteningPlanesOutcome.Failure -> it.error = message
        is FlatteningPlanesOutcome.Success -> {
            it.normals = planes.flatMap { plane -> listOf(plane.normal.x, plane.normal.y, plane.normal.z) }.toDoubleArray()
            it.vertexCounts = planes.map { plane -> plane.polygon.size }.toIntArray()
            it.vertices = planes.flatMap { plane -> plane.polygon.flatMap { point -> listOf(point.x, point.y, point.z) } }.toDoubleArray()
        }
    }
}

internal fun FlatteningPlanesParcel.toOutcome(): FlatteningPlanesOutcome {
    error?.let { return FlatteningPlanesOutcome.Failure(it) }
    val normals = checkNotNull(normals)
    val counts = checkNotNull(vertexCounts)
    val vertices = checkNotNull(vertices)
    var offset = 0
    return FlatteningPlanesOutcome.Success(
        counts.indices.map { plane ->
            val polygon = (0 until counts[plane]).map { point ->
                val index = (offset + point) * 3
                Vector3(vertices[index], vertices[index + 1], vertices[index + 2])
            }
            offset += counts[plane]
            FlatteningPlane(Vector3(normals[plane * 3], normals[plane * 3 + 1], normals[plane * 3 + 2]), polygon)
        },
    )
}

internal fun CalibrationPrinterOutcome.toParcel() = CalibrationPrinterParcel().also {
    when (this) {
        is CalibrationPrinterOutcome.Success -> {
            it.gcodeFlavor = printer.gcodeFlavor
            it.junctionDeviation = printer.junctionDeviation
            it.shaperTypes = printer.shaperTypes.toTypedArray()
            it.beltPrinter = printer.beltPrinter
            it.beltTilted = printer.beltTilted
            it.beltTempTowers = printer.beltTempTowers.flatMap { (start, end) -> listOf(start, end) }.toIntArray()
        }
        is CalibrationPrinterOutcome.Failure -> {
            it.error = message
            it.gcodeFlavor = ""
            it.shaperTypes = emptyArray()
        }
    }
}

internal fun CalibrationPrinterParcel.toOutcome(): CalibrationPrinterOutcome = error?.let { CalibrationPrinterOutcome.Failure(it) }
    ?: CalibrationPrinterOutcome.Success(
        CalibrationPrinter(
            gcodeFlavor,
            junctionDeviation,
            shaperTypes.toList(),
            beltPrinter = beltPrinter,
            beltTilted = beltTilted,
            beltTempTowers = beltTempTowers?.toList().orEmpty().chunked(2) { it[0] to it[1] },
        ),
    )

internal fun ObjectCut.toParcel() = CutParcel().also {
    it.instance = instance
    it.plane = plane.columns.toDoubleArray()
    it.keepUpper = keepUpper
    it.keepLower = keepLower
    it.keepAsParts = keepAsParts
    it.placeOnCutUpper = placeOnCutUpper
    it.placeOnCutLower = placeOnCutLower
    it.flipUpper = flipUpper
    it.flipLower = flipLower
    it.connectorValues = connectors.connectorValues()
    it.connectorKinds = connectors.connectorKinds()
    it.snapSpace = snapSpace
    it.snapBulge = snapBulge
    it.connectorName = connectorName
    it.dovetail = dovetail
    it.groove = groove.values()
    it.radius = radius
    it.partsPlane = parts?.plane?.columns?.toDoubleArray() ?: DoubleArray(0)
    it.parts = parts?.selected?.toBooleanArray() ?: BooleanArray(0)
}

/** CutPartSelection from its plane and flags, none for an empty plane. */
internal fun cutParts(plane: DoubleArray, selected: BooleanArray): CutPartSelection? =
    if (plane.size == 16) CutPartSelection(Transform3(plane.toList()), selected.toList()) else null

internal fun CutParcel.toCut() = ObjectCut(
    instance = instance,
    plane = Transform3(plane.toList()),
    keepUpper = keepUpper,
    keepLower = keepLower,
    keepAsParts = keepAsParts,
    placeOnCutUpper = placeOnCutUpper,
    placeOnCutLower = placeOnCutLower,
    flipUpper = flipUpper,
    flipLower = flipLower,
    connectors = cutConnectors(connectorValues, connectorKinds),
    snapSpace = snapSpace,
    snapBulge = snapBulge,
    connectorName = connectorName,
    dovetail = dovetail,
    groove = CutGroove.of(groove),
    radius = radius,
    parts = cutParts(partsPlane ?: DoubleArray(0), parts ?: BooleanArray(0)),
)

internal fun CutObjectOutcome.toParcel() = CutObjectParcel().also {
    when (this) {
        is CutObjectOutcome.Success -> {
            it.min = doubleArrayOf(min.x, min.y, min.z)
            it.max = doubleArrayOf(max.x, max.y, max.z)
        }
        is CutObjectOutcome.Failure -> {
            it.error = message
            it.min = DoubleArray(3)
            it.max = DoubleArray(3)
        }
    }
}

internal fun CutObjectParcel.toOutcome(): CutObjectOutcome = error?.let { CutObjectOutcome.Failure(it) }
    ?: CutObjectOutcome.Success(Vector3(min[0], min[1], min[2]), Vector3(max[0], max[1], max[2]))

internal fun CutPlaneOutcome.toParcel() = CutPlaneParcel().also {
    when (this) {
        is CutPlaneOutcome.Success -> {
            it.min = doubleArrayOf(plane.min.x, plane.min.y, plane.min.z)
            it.max = doubleArrayOf(plane.max.x, plane.max.y, plane.max.z)
            it.validContour = plane.validContour
            it.contour = plane.contour?.value
            it.section = plane.section?.value
            it.invalidConnectors = plane.invalidConnectors.toIntArray()
            it.outsideCutContour = plane.outsideCutContour
            it.outsideBoundingBox = plane.outsideBoundingBox
            it.overlap = plane.overlap
            it.connectorMeshes = plane.connectorMeshes.map(ScenePath::value).toTypedArray()
            it.groovePlane = plane.groovePlane?.value
            it.validGroove = plane.validGroove
            it.previewMeshes = plane.previewParts.map { part -> part.mesh.value }.toTypedArray()
            it.previewUpper = plane.previewParts.map(CutPreviewPart::upper).toBooleanArray()
            it.previewModifiers = plane.previewParts.map(CutPreviewPart::modifier).toBooleanArray()
        }
        is CutPlaneOutcome.Failure -> {
            it.error = message
            it.min = DoubleArray(3)
            it.max = DoubleArray(3)
            it.invalidConnectors = IntArray(0)
            it.connectorMeshes = emptyArray()
            it.previewMeshes = emptyArray()
            it.previewUpper = BooleanArray(0)
            it.previewModifiers = BooleanArray(0)
        }
    }
}

internal fun CutPartsOutcome.toParcel() = CutPartsParcel().also {
    when (this) {
        is CutPartsOutcome.Success -> {
            it.meshes = parts.map { part -> part.mesh.value }.toTypedArray()
            it.upper = parts.map(CutPreviewPart::upper).toBooleanArray()
            it.modifiers = parts.map(CutPreviewPart::modifier).toBooleanArray()
        }
        is CutPartsOutcome.Failure -> {
            it.error = message
            it.meshes = emptyArray()
            it.upper = BooleanArray(0)
            it.modifiers = BooleanArray(0)
        }
    }
}

internal fun CutPartsParcel.toOutcome(): CutPartsOutcome = error?.let { CutPartsOutcome.Failure(it) }
    ?: CutPartsOutcome.Success(meshes.indices.map { index -> CutPreviewPart(ScenePath(meshes[index]), upper[index], modifiers[index]) })

internal fun CutPlaneParcel.toOutcome(): CutPlaneOutcome = error?.let { CutPlaneOutcome.Failure(it) }
    ?: CutPlaneOutcome.Success(
        CutPlaneDescription(
            min = Vector3(min[0], min[1], min[2]),
            max = Vector3(max[0], max[1], max[2]),
            validContour = validContour,
            contour = contour?.let(::ScenePath),
            section = section?.let(::ScenePath),
            invalidConnectors = invalidConnectors.toList(),
            outsideCutContour = outsideCutContour,
            outsideBoundingBox = outsideBoundingBox,
            overlap = overlap,
            connectorMeshes = connectorMeshes.map(::ScenePath),
            groovePlane = groovePlane?.let(::ScenePath),
            validGroove = validGroove,
            previewParts = previewMeshes.indices.map { index -> CutPreviewPart(ScenePath(previewMeshes[index]), previewUpper[index], previewModifiers[index]) },
        ),
    )

internal fun PlateValidation.toParcel() = PlateValidationParcel().also { parcel ->
    parcel.errorText = error?.text
    parcel.errorObject = error?.objectIndex ?: -1
    parcel.errorInstance = error?.instanceIndex ?: -1
    parcel.errorOption = error?.option
    parcel.warningTexts = warnings.map(PlateValidationMessage::text).toTypedArray()
    parcel.warningObjects = warnings.map(PlateValidationMessage::objectIndex).toIntArray()
    parcel.warningInstances = warnings.map(PlateValidationMessage::instanceIndex).toIntArray()
    parcel.warningOptions = warnings.map(PlateValidationMessage::option).toTypedArray()
    parcel.clearanceCounts = clearance.map { it.size }.toIntArray()
    parcel.clearance = clearance.flatten().flatMap { listOf(it.x, it.y) }.toDoubleArray()
    parcel.clearanceFill = clearanceFill.flatMap { listOf(it.x, it.y) }.toDoubleArray()
    parcel.heightFill = heightLimitFill.flatMap { listOf(it.x, it.y, it.z) }.toDoubleArray()
    parcel.sequence = sequence.toIntArray()
    parcel.printObjects = printObjects.map(PrintedObject::objectIndex).toIntArray()
    parcel.printZMin = printObjects.map(PrintedObject::printZMin).toDoubleArray()
    parcel.noticeKinds = notices.map { it.kind.name }.toTypedArray()
    parcel.noticeTexts = notices.map(PlateNotice::text).toTypedArray()
    parcel.copyHullCounts = copyClearances.map { it.outline.size }.toIntArray()
    parcel.copyHulls = copyClearances.flatMap { copy -> copy.outline.flatMap { listOf(it.x, it.y) } }.toDoubleArray()
    parcel.copyTops = copyClearances.map(CopyClearance::top).toDoubleArray()
    parcel.imexConflict = imexConflict
    parcel.exclusionHeights = exclusionHeights.toDoubleArray()
    parcel.exclusionIntersections = exclusionIntersections.flatMap { listOf(it.x, it.y, it.z) }.toDoubleArray()
    parcel.exclusionCollidingObjects = exclusionColliding.map(CopyIndex::objectIndex).toIntArray()
    parcel.exclusionCollidingInstances = exclusionColliding.map(CopyIndex::instanceIndex).toIntArray()
    parcel.exclusionColors = exclusionColors.toComponents()
}

internal fun List<ObjectMass>.toObjectMassesParcel() = ObjectMassesParcel().also { parcel ->
    val solids = flatMap(ObjectMass::solids)
    parcel.assembly = map { if (it.assembly) 1 else 0 }.toIntArray()
    parcel.solidCounts = map { it.solids.size }.toIntArray()
    parcel.solids = solids.flatMap { solid -> listOf(solid.mass, solid.volume, solid.center.x, solid.center.y, solid.center.z) + solid.spread }.toDoubleArray()
    parcel.hullCounts = solids.map { it.hull.size }.toIntArray()
    parcel.hulls = solids.flatMap { solid -> solid.hull.flatMap { listOf(it.x, it.y) } }.toDoubleArray()
    parcel.zRanges = solids.flatMap { listOf(it.zMin, it.zMax) }.toDoubleArray()
}

internal fun ObjectMassesParcel.toObjectMasses(): List<ObjectMass> {
    val values = solids ?: DoubleArray(0)
    val points = hulls ?: DoubleArray(0)
    val ranges = zRanges ?: DoubleArray(0)
    var solid = 0
    var point = 0
    return (solidCounts ?: IntArray(0)).mapIndexed { index, count ->
        ObjectMass(
            assembly = assembly?.getOrNull(index) == 1,
            solids = List(count) {
                val at = solid * 14
                val hull = List(hullCounts?.getOrNull(solid) ?: 0) { Point2(points[(point + it) * 2], points[(point + it) * 2 + 1]) }
                point += hull.size
                SolidMass(
                    mass = values[at],
                    volume = values[at + 1],
                    center = Vector3(values[at + 2], values[at + 3], values[at + 4]),
                    spread = List(9) { values[at + 5 + it] },
                    hull = hull,
                    zMin = ranges[solid * 2],
                    zMax = ranges[solid * 2 + 1],
                ).also { solid++ }
            },
        )
    }
}

internal fun List<List<String>>.toImexWarningsParcel() = ImexWarningsParcel().also {
    it.counts = map { warnings -> warnings.size }.toIntArray()
    it.texts = flatten().toTypedArray()
}

internal fun ImexWarningsParcel.toImexWarnings(): List<List<String>> {
    val all = texts.orEmpty()
    var at = 0
    return (counts ?: IntArray(0)).map { count -> all.copyOfRange(at, (at + count).coerceAtMost(all.size)).toList().also { at += count } }
}

internal fun PlateValidationParcel.toPlateValidation(): PlateValidation {
    fun message(text: String?, objectIndex: Int, instanceIndex: Int, option: String?) =
        text?.let { PlateValidationMessage(it, objectIndex, instanceIndex, option.orEmpty()) }
    fun outlines(counts: IntArray?, points: DoubleArray?): List<List<Point2>> {
        val values = points ?: DoubleArray(0)
        var at = 0
        return (counts ?: IntArray(0)).map { count ->
            List(count) { point -> Point2(values[(at + point) * 2], values[(at + point) * 2 + 1]) }.also { at += count }
        }
    }
    return PlateValidation(
        error = message(errorText, errorObject, errorInstance, errorOption),
        warnings = warningTexts.orEmpty().indices.mapNotNull { index ->
            message(warningTexts?.get(index), warningObjects?.getOrNull(index) ?: -1, warningInstances?.getOrNull(index) ?: -1, warningOptions?.getOrNull(index))
        },
        clearance = outlines(clearanceCounts, clearance),
        clearanceFill = (clearanceFill ?: DoubleArray(0)).let { fill -> List(fill.size / 2) { Point2(fill[it * 2], fill[it * 2 + 1]) } },
        heightLimitFill = (heightFill ?: DoubleArray(0)).let { fill -> List(fill.size / 3) { Vector3(fill[it * 3], fill[it * 3 + 1], fill[it * 3 + 2]) } },
        sequence = (sequence ?: IntArray(0)).toList(),
        printObjects = (printObjects ?: IntArray(0)).mapIndexed { at, index -> PrintedObject(index, printZMin?.getOrNull(at) ?: 0.0) },
        notices = noticeKinds.orEmpty().zip(noticeTexts.orEmpty()) { kind, text -> PlateNotice(PlateNoticeKind.valueOf(kind), text) },
        copyClearances = outlines(copyHullCounts, copyHulls).mapIndexed { index, outline -> CopyClearance(outline, copyTops?.getOrNull(index) ?: 0.0) },
        imexConflict = imexConflict,
        exclusionHeights = (exclusionHeights ?: DoubleArray(0)).toList(),
        exclusionIntersections = (exclusionIntersections ?: DoubleArray(0)).let { corners ->
            List(corners.size / 3) { Vector3(corners[it * 3], corners[it * 3 + 1], corners[it * 3 + 2]) }
        },
        exclusionColliding = (exclusionCollidingObjects ?: IntArray(0)).mapIndexed { at, objectIndex ->
            CopyIndex(objectIndex, exclusionCollidingInstances?.getOrNull(at) ?: 0)
        },
        exclusionColors = colorsOf(exclusionColors ?: FloatArray(0)),
    )
}

internal fun LayerEditingOutcome.toParcel() = LayerEditingParcel().also {
    when (this) {
        is LayerEditingOutcome.Failure -> it.error = message
        is LayerEditingOutcome.Success -> {
            it.profile = editing.profile.toDoubleArray()
            it.layers = editing.layers.toDoubleArray()
            it.objectMaxZ = editing.objectMaxZ
            it.layerHeight = editing.layerHeight
            it.minLayerHeight = editing.minLayerHeight
            it.maxLayerHeight = editing.maxLayerHeight
            it.objectPrintZHeight = editing.objectPrintZHeight
            it.fixed = editing.fixed
        }
    }
}

internal fun LayerEditingParcel.toLayerEditingOutcome(): LayerEditingOutcome = error?.let(LayerEditingOutcome::Failure)
    ?: LayerEditingOutcome.Success(
        LayerEditing(
            profile = profile?.toList().orEmpty(),
            layers = layers?.toList().orEmpty(),
            objectMaxZ = objectMaxZ,
            layerHeight = layerHeight,
            minLayerHeight = minLayerHeight,
            maxLayerHeight = maxLayerHeight,
            objectPrintZHeight = objectPrintZHeight,
            fixed = fixed,
        ),
    )

internal fun MeasureOutcome.toParcel() = MeasurementParcel().also {
    when (this) {
        is MeasureOutcome.Failure -> it.error = message
        is MeasureOutcome.Success -> {
            it.first = measurement.first?.toParcel()
            it.second = measurement.second?.toParcel()
            it.angle = measurement.result.angle?.let { angle ->
                doubleArrayOf(angle.angle, angle.radius, if (angle.coplanar) 1.0 else 0.0) +
                    listOf(angle.center, angle.edge1.first, angle.edge1.second, angle.edge2.first, angle.edge2.second).values()
            } ?: DoubleArray(0)
            it.distanceInfinite = measurement.result.distanceInfinite.values()
            it.distanceStrict = measurement.result.distanceStrict.values()
            it.distanceXyz = measurement.result.distanceXyz?.let { xyz -> listOf(xyz).values() } ?: DoubleArray(0)
            it.canSetToParallel = measurement.assembly.canSetToParallel
            it.canSetToCenterCoincidence = measurement.assembly.canSetToCenterCoincidence
            it.canSetFeature1ReverseRotation = measurement.assembly.canSetFeature1ReverseRotation
            it.canSetFeature2ReverseRotation = measurement.assembly.canSetFeature2ReverseRotation
            it.canAroundCenterOfFaces = measurement.assembly.canAroundCenterOfFaces
            it.hasParallelDistance = measurement.assembly.hasParallelDistance
            it.parallelDistance = measurement.assembly.parallelDistance
            it.canSetXyzDistance = measurement.canSetXyzDistance
            it.hitVolumes = measurement.hitVolumes
            it.sameObject = measurement.sameObject
            it.showResetFirstTip = measurement.showResetFirstTip
            it.hovered = measurement.hovered?.toParcel()
            it.wrongFeatureTip = measurement.wrongFeatureTip
        }
    }
}

internal fun MeasurementParcel.toMeasureOutcome(): MeasureOutcome = error?.let(MeasureOutcome::Failure)
    ?: MeasureOutcome.Success(
        Measurement(
            first = first?.toSelection(),
            second = second?.toSelection(),
            result = MeasureResult(
                angle = angle?.takeIf { it.size >= 18 }?.let { values ->
                    MeasureAngle(
                        angle = values[0],
                        center = values.vectorAt(3),
                        edge1 = values.vectorAt(6) to values.vectorAt(9),
                        edge2 = values.vectorAt(12) to values.vectorAt(15),
                        radius = values[1],
                        coplanar = values[2] != 0.0,
                    )
                },
                distanceInfinite = distanceInfinite.toMeasureDistance(),
                distanceStrict = distanceStrict.toMeasureDistance(),
                distanceXyz = distanceXyz?.takeIf { it.size >= 3 }?.vectorAt(0),
            ),
            assembly = MeasureAssembly(
                canSetToParallel = canSetToParallel,
                canSetToCenterCoincidence = canSetToCenterCoincidence,
                canSetFeature1ReverseRotation = canSetFeature1ReverseRotation,
                canSetFeature2ReverseRotation = canSetFeature2ReverseRotation,
                canAroundCenterOfFaces = canAroundCenterOfFaces,
                hasParallelDistance = hasParallelDistance,
                parallelDistance = parallelDistance,
            ),
            canSetXyzDistance = canSetXyzDistance,
            hitVolumes = hitVolumes,
            sameObject = sameObject,
            showResetFirstTip = showResetFirstTip,
            hovered = hovered?.toFeature(),
            wrongFeatureTip = wrongFeatureTip,
        ),
    )

internal fun MeasureHoverOutcome.toParcel() = MeasureHoverParcel().also {
    when (this) {
        is MeasureHoverOutcome.Failure -> it.error = message
        is MeasureHoverOutcome.Success -> {
            it.feature = hover.feature?.toParcel()
            it.unchanged = hover.unchanged
            it.point = hover.point?.let { point -> listOf(point).values() } ?: DoubleArray(0)
            it.sphere = hover.sphere
        }
    }
}

internal fun MeasureHoverParcel.toMeasureHoverOutcome(): MeasureHoverOutcome = error?.let(MeasureHoverOutcome::Failure)
    ?: MeasureHoverOutcome.Success(
        MeasureHover(
            feature = feature?.toFeature(),
            unchanged = unchanged,
            point = point?.takeIf { it.size >= 3 }?.vectorAt(0),
            sphere = sphere,
        ),
    )

internal fun MeasureEditOutcome.toParcel() = MeasureEditParcel().also {
    when (this) {
        is MeasureEditOutcome.Failure -> it.error = message
        is MeasureEditOutcome.Success -> {
            it.measurement = MeasureOutcome.Success(edit.measurement).toParcel()
            it.edit = edit.objects.toParcel()
            it.objectIndexes = edit.objectIndexes.toIntArray()
        }
    }
}

internal fun MeasureEditParcel.toMeasureEditOutcome(): MeasureEditOutcome {
    error?.let { return MeasureEditOutcome.Failure(it) }
    val measured = measurement?.toMeasureOutcome() as? MeasureOutcome.Success ?: return MeasureEditOutcome.Failure("The measuring tool sent nothing")
    val written = edit?.toModelLoadOutcome() ?: return MeasureEditOutcome.Failure("The measuring tool sent nothing")
    return MeasureEditOutcome.Success(MeasureEdit(measured.measurement, written, objectIndexes?.toList().orEmpty()))
}

/** The measured volumes as the service takes them: triples of an object's, a copy's and a volume's index, -1 for all. */
internal fun List<MeasuredVolume>.toTriples(): IntArray = flatMap { listOf(it.objectIndex, it.instanceIndex, it.volumeIndex ?: -1) }.toIntArray()

internal fun IntArray.toMeasuredVolumes(): List<MeasuredVolume> =
    List(size / 3) { MeasuredVolume(this[it * 3], this[it * 3 + 1], this[it * 3 + 2].takeIf { volume -> volume >= 0 }) }

private fun MeasureSelection.toParcel() = MeasureSelectionParcel().also {
    it.isCenter = isCenter
    it.source = source.toParcel()
    it.feature = feature.toParcel()
    it.objectIndex = objectIndex
    it.volumeIndex = volumeIndex
}

private fun MeasureSelectionParcel.toSelection(): MeasureSelection? {
    val selected = feature?.toFeature() ?: return null
    return MeasureSelection(
        isCenter = isCenter,
        source = source?.toFeature() ?: selected,
        feature = selected,
        objectIndex = objectIndex,
        volumeIndex = volumeIndex,
    )
}

private fun MeasureFeature.toParcel() = MeasureFeatureParcel().also {
    it.type = type.name
    it.pt1 = listOf(pt1).values()
    it.pt2 = listOf(pt2).values()
    it.pt3 = pt3?.let { point -> listOf(point).values() } ?: DoubleArray(0)
    it.value = value
    it.planeTriangles = planeMesh?.vertices
}

private fun MeasureFeatureParcel.toFeature() = MeasureFeature(
    type = MeasureFeatureType.valueOf(type ?: MeasureFeatureType.POINT.name),
    pt1 = pt1?.takeIf { it.size >= 3 }?.vectorAt(0) ?: Vector3(0.0, 0.0, 0.0),
    pt2 = pt2?.takeIf { it.size >= 3 }?.vectorAt(0) ?: Vector3(0.0, 0.0, 0.0),
    pt3 = pt3?.takeIf { it.size >= 3 }?.vectorAt(0),
    value = value,
    planeMesh = planeTriangles?.takeIf { it.isNotEmpty() }?.let(::MeasurePlaneMesh),
)

private fun MeasureDistance?.values(): DoubleArray = this?.let { doubleArrayOf(distance) + listOf(from, to).values() } ?: DoubleArray(0)

private fun DoubleArray?.toMeasureDistance(): MeasureDistance? = this?.takeIf { it.size >= 7 }?.let { MeasureDistance(it[0], it.vectorAt(1), it.vectorAt(4)) }

private fun List<Vector3>.values(): DoubleArray = flatMap { listOf(it.x, it.y, it.z) }.toDoubleArray()

private fun DoubleArray.vectorAt(at: Int) = Vector3(this[at], this[at + 1], this[at + 2])

internal fun Vector3.toDoubles() = doubleArrayOf(x, y, z)

internal fun DoubleArray.toVector3() = Vector3(getOrElse(0) { 0.0 }, getOrElse(1) { 0.0 }, getOrElse(2) { 0.0 })

internal fun BrimEarsOutcome.toParcel() = BrimEarsParcel().also {
    when (this) {
        is BrimEarsOutcome.Failure -> it.error = message
        is BrimEarsOutcome.Success -> {
            it.detectionRadiusMax = setup.detectionRadiusMax
            it.defaultHeadRadius = setup.defaultHeadRadius
            it.painted = setup.painted
        }
    }
}

internal fun BrimEarsParcel.toBrimEarsOutcome(): BrimEarsOutcome = error?.let(BrimEarsOutcome::Failure)
    ?: BrimEarsOutcome.Success(BrimEarsSetup(detectionRadiusMax, defaultHeadRadius, painted))

/** The ray of a measuring call, as the service takes it; [assemblyMode] is the AssemblyMode's name, or empty. */
internal fun measureRay(origin: DoubleArray, direction: DoubleArray, pointSelection: Boolean, onlySelectPlane: Boolean, sphereRadius: Double, assemblyMode: String?) =
    MeasureRay(
        origin.vectorAt(0),
        direction.vectorAt(0),
        pointSelection,
        onlySelectPlane,
        sphereRadius,
        assemblyMode?.takeIf(String::isNotEmpty)?.let(AssemblyMode::valueOf),
    )

internal fun TextStyle.toParcel() = TextStyleParcel().also {
    it.name = name
    it.fontPath = fontPath
    it.sizeInMm = sizeInMm
    it.perGlyph = perGlyph
    it.horizontalAlign = horizontalAlign.name
    it.verticalAlign = verticalAlign.name
    it.charGap = charGap?.toDouble() ?: Double.NaN
    it.lineGap = lineGap?.toDouble() ?: Double.NaN
    it.boldness = boldness ?: Double.NaN
    it.skew = skew ?: Double.NaN
    it.collectionNumber = collectionNumber?.toDouble() ?: Double.NaN
    it.family = family
    it.faceName = faceName
    it.style = style
    it.weight = weight
    it.depth = depth
    it.useSurface = useSurface
    it.angle = angle ?: Double.NaN
    it.distance = distance ?: Double.NaN
}

private fun Double.unlessNaN(): Double? = takeUnless(Double::isNaN)

internal fun TextStyleParcel.toTextStyle() = TextStyle(
    name = name.orEmpty(),
    fontPath = fontPath.orEmpty(),
    sizeInMm = sizeInMm,
    perGlyph = perGlyph,
    horizontalAlign = TextHorizontalAlign.valueOf(horizontalAlign),
    verticalAlign = TextVerticalAlign.valueOf(verticalAlign),
    charGap = charGap.unlessNaN()?.toInt(),
    lineGap = lineGap.unlessNaN()?.toInt(),
    boldness = boldness.unlessNaN(),
    skew = skew.unlessNaN(),
    collectionNumber = collectionNumber.unlessNaN()?.toInt(),
    family = family.orEmpty(),
    faceName = faceName.orEmpty(),
    style = style.orEmpty(),
    weight = weight.orEmpty(),
    depth = depth,
    useSurface = useSurface,
    angle = angle.unlessNaN(),
    distance = distance.unlessNaN(),
)

internal fun EmbossPlacement.toParcel() = EmbossPlacementParcel().also {
    it.objectIndex = objectIndex
    it.instanceIndex = instanceIndex
    it.position = position?.let { p -> doubleArrayOf(p.x, p.y, p.z) } ?: DoubleArray(0)
    it.normal = normal?.let { n -> doubleArrayOf(n.x, n.y, n.z) } ?: DoubleArray(0)
    it.bedPoint = bedPoint?.let { b -> doubleArrayOf(b.x, b.y) } ?: DoubleArray(0)
}

internal fun EmbossPlacementParcel.toPlacement() = EmbossPlacement(
    objectIndex = objectIndex,
    instanceIndex = instanceIndex,
    position = position?.takeIf { it.size == 3 }?.let { Vector3(it[0], it[1], it[2]) },
    normal = normal?.takeIf { it.size == 3 }?.let { Vector3(it[0], it[1], it[2]) },
    bedPoint = bedPoint?.takeIf { it.size == 2 }?.let { Point2(it[0], it[1]) },
)

internal fun FontFace.toParcel() = FontFaceParcel().also {
    it.path = path
    it.index = index
    it.family = family
    it.subfamily = subfamily
    it.weight = weight
    it.italic = italic
    it.ascent = ascent
}

internal fun FontFaceParcel.toFontFace() = FontFace(path.orEmpty(), index, family.orEmpty(), subfamily.orEmpty(), weight, italic, ascent)

internal fun SvgPreviewOutcome.toParcel() = SvgPreviewParcel().also {
    when (this) {
        is SvgPreviewOutcome.Failure -> it.error = message
        is SvgPreviewOutcome.Success -> {
            it.picture = preview.picture.value
            it.width = preview.width
            it.height = preview.height
            it.svgPath = preview.svgPath
            it.warnings = preview.warnings.map { warning ->
                SvgWarningParcel().also { parcel ->
                    parcel.text = listOf(warning.text).toParcels().single()
                    parcel.unsupported = warning.unsupported.toParcels()
                }
            }.toTypedArray()
            it.points = preview.points
        }
    }
}

internal fun SvgPreviewParcel.toSvgPreviewOutcome(): SvgPreviewOutcome = error?.let(SvgPreviewOutcome::Failure)
    ?: SvgPreviewOutcome.Success(
        SvgPreview(
            picture = ScenePath(picture.orEmpty()),
            width = width,
            height = height,
            svgPath = svgPath.orEmpty(),
            warnings = warnings.orEmpty().map { parcel -> SvgWarning(arrayOf(parcel.text).toTexts().single(), parcel.unsupported.toTexts()) },
            points = points,
        ),
    )

internal fun TextStylesOutcome.toParcel() = TextStylesParcel().also {
    when (this) {
        is TextStylesOutcome.Failure -> it.error = message
        is TextStylesOutcome.Success -> {
            it.styles = stored.styles.map { style -> style.toParcel() }.toTypedArray()
            it.active = stored.active ?: -1
        }
    }
}

internal fun TextStylesParcel.toTextStylesOutcome(): TextStylesOutcome = error?.let(TextStylesOutcome::Failure)
    ?: TextStylesOutcome.Success(StoredTextStyles(styles.orEmpty().map(TextStyleParcel::toTextStyle), active.takeIf { it >= 0 }))

internal fun EmbossVolumeOutcome.toParcel() = EmbossVolumeParcel().also {
    when (this) {
        is EmbossVolumeOutcome.Failure -> it.error = message
        is EmbossVolumeOutcome.Success -> {
            it.kind = volume.kind.name
            it.text = volume.text
            it.style = volume.style.toParcel()
            it.svgName = volume.svgName
            it.svgReloadable = volume.svgReloadable
            it.width = volume.width
            it.height = volume.height
            it.type = volume.type.name
            it.onlyPart = volume.onlyPart
            it.scaleHeight = volume.scaleHeight
            it.scaleDepth = volume.scaleDepth
            it.scaleWidth = volume.scaleWidth
            it.fix = volume.fix?.columns?.toDoubleArray() ?: DoubleArray(0)
        }
    }
}

internal fun EmbossVolumeParcel.toEmbossVolumeOutcome(): EmbossVolumeOutcome = error?.let(EmbossVolumeOutcome::Failure)
    ?: EmbossVolumeOutcome.Success(
        EmbossVolume(
            kind = EmbossKind.valueOf(kind),
            text = text.orEmpty(),
            style = checkNotNull(style) { "An embossed volume has no style" }.toTextStyle(),
            svgName = svgName.orEmpty(),
            svgReloadable = svgReloadable,
            width = width,
            height = height,
            type = VolumeType.valueOf(type),
            onlyPart = onlyPart,
            scaleHeight = scaleHeight,
            scaleDepth = scaleDepth,
            scaleWidth = scaleWidth,
            fix = fix?.takeIf { it.size == 16 }?.let { Transform3(it.toList()) },
        ),
    )


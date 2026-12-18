package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.AppConfigKeys
import app.orcinus.shadow.core.model.AppConfigOutcome
import app.orcinus.shadow.core.model.ArrangeSettings
import app.orcinus.shadow.core.model.BedTypeChoice
import app.orcinus.shadow.core.model.CutId
import app.orcinus.shadow.core.model.CutInfo
import app.orcinus.shadow.core.model.Axis
import app.orcinus.shadow.core.model.BedShape
import app.orcinus.shadow.core.model.BedShapeOutcome
import app.orcinus.shadow.core.model.BoundingSphere
import app.orcinus.shadow.core.model.BuildVolumeFit
import app.orcinus.shadow.core.model.BuiltInModel
import app.orcinus.shadow.core.model.CalibrationMode
import app.orcinus.shadow.core.model.CalibrationParams
import app.orcinus.shadow.core.model.CalibrationPrinterOutcome
import app.orcinus.shadow.core.model.ColorRgba
import app.orcinus.shadow.core.model.ComparedPresets
import app.orcinus.shadow.core.model.ConfigExportKind
import app.orcinus.shadow.core.model.ConfigExportOptionsOutcome
import app.orcinus.shadow.core.model.ConfigOverwriteAnswer
import app.orcinus.shadow.core.model.ConfigTransferOutcome
import app.orcinus.shadow.core.model.CopyPlacement
import app.orcinus.shadow.core.model.CreateFilamentOptionsOutcome
import app.orcinus.shadow.core.model.CreateFilamentRequest
import app.orcinus.shadow.core.model.CreatePrinterOptionsOutcome
import app.orcinus.shadow.core.model.CreatePrinterRequest
import app.orcinus.shadow.core.model.CustomFilamentsOutcome
import app.orcinus.shadow.core.model.CutConnector
import app.orcinus.shadow.core.model.CutGroove
import app.orcinus.shadow.core.model.CutObjectOutcome
import app.orcinus.shadow.core.model.CutPartSelection
import app.orcinus.shadow.core.model.CutPartsOutcome
import app.orcinus.shadow.core.model.CutPlaneDescription
import app.orcinus.shadow.core.model.CutPlaneOutcome
import app.orcinus.shadow.core.model.DialogIcon
import app.orcinus.shadow.core.model.EngineAvailability
import app.orcinus.shadow.core.model.EnginePlate
import app.orcinus.shadow.core.model.DirtyPreset
import app.orcinus.shadow.core.model.DirtyPresetsOutcome
import app.orcinus.shadow.core.model.EngineState
import app.orcinus.shadow.core.model.EngineStatus
import app.orcinus.shadow.core.model.EngineVersion
import app.orcinus.shadow.core.model.ExternalDocumentReference
import app.orcinus.shadow.core.model.FilamentPresetsOutcome
import app.orcinus.shadow.core.model.FlatteningPlanesOutcome
import app.orcinus.shadow.core.model.FlowRateCalibration
import app.orcinus.shadow.core.model.FlushOption
import app.orcinus.shadow.core.model.FlushVolumes
import app.orcinus.shadow.core.model.FlushVolumesChange
import app.orcinus.shadow.core.model.FlushVolumesOutcome
import app.orcinus.shadow.core.model.GcodePlaceholderInfo
import app.orcinus.shadow.core.model.GcodePlaceholdersOutcome
import app.orcinus.shadow.core.model.HandyModel
import app.orcinus.shadow.core.model.ImportBatch
import app.orcinus.shadow.core.model.ImportFiles
import app.orcinus.shadow.core.model.ImportedModelFile
import app.orcinus.shadow.core.model.LayerEditingOutcome
import app.orcinus.shadow.core.model.LayerGcode
import app.orcinus.shadow.core.model.LayerGcodeRules
import app.orcinus.shadow.core.model.LayerGcodeType
import app.orcinus.shadow.core.model.LayerHeightEdit
import app.orcinus.shadow.core.model.LayerRange
import app.orcinus.shadow.core.model.LayerRangeId
import app.orcinus.shadow.core.model.LoadProgress
import app.orcinus.shadow.core.model.LoadedObject
import app.orcinus.shadow.core.model.LoadedProject
import app.orcinus.shadow.core.model.Manipulation
import app.orcinus.shadow.core.model.MeshBooleanOperation
import app.orcinus.shadow.core.model.MeshBooleanPicks
import app.orcinus.shadow.core.model.MeshErrors
import app.orcinus.shadow.core.model.MeshExportOutcome
import app.orcinus.shadow.core.model.MeshFormat
import app.orcinus.shadow.core.model.ModelDimensions
import app.orcinus.shadow.core.model.ModelImportFailureCode
import app.orcinus.shadow.core.model.ModelImportOutcome
import app.orcinus.shadow.core.model.ModelInspection
import app.orcinus.shadow.core.model.ModelInspectionOutcome
import app.orcinus.shadow.core.model.ModelLoad
import app.orcinus.shadow.core.model.ModelLoadOutcome
import app.orcinus.shadow.core.model.ModelPath
import app.orcinus.shadow.core.model.ModelSettings
import app.orcinus.shadow.core.model.ModelSettingsOutcome
import app.orcinus.shadow.core.model.ModelSettingsRequest
import app.orcinus.shadow.core.model.ModelSource
import app.orcinus.shadow.core.model.PresetChangeAnswer
import app.orcinus.shadow.core.model.TextureImportChoice
import app.orcinus.shadow.core.model.ObjectCut
import app.orcinus.shadow.core.model.ObjectEdit
import app.orcinus.shadow.core.model.ObjectPart
import app.orcinus.shadow.core.model.ObjectPartId
import app.orcinus.shadow.core.model.ObjectVolume
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.OutputPath
import app.orcinus.shadow.core.model.PaintKind
import app.orcinus.shadow.core.model.PaintPlacement
import app.orcinus.shadow.core.model.PaintState
import app.orcinus.shadow.core.model.PaintStroke
import app.orcinus.shadow.core.model.PaintedFacets
import app.orcinus.shadow.core.model.PaintedMesh
import app.orcinus.shadow.core.model.PaintedSurface
import app.orcinus.shadow.core.model.PaintingOutcome
import app.orcinus.shadow.core.model.PartPlate
import app.orcinus.shadow.core.model.PresetBundlesOutcome
import app.orcinus.shadow.core.model.PrinterConnectionOutcome
import app.orcinus.shadow.core.model.PlacedInstance
import app.orcinus.shadow.core.model.PlacedModel
import app.orcinus.shadow.core.model.PlateClipboard
import app.orcinus.shadow.core.model.PlateDescription
import app.orcinus.shadow.core.model.PlateDescriptionOutcome
import app.orcinus.shadow.core.model.PlateGeometry
import app.orcinus.shadow.core.model.PlateHistory
import app.orcinus.shadow.core.model.PlateInspectionOutcome
import app.orcinus.shadow.core.model.PlateInstance
import app.orcinus.shadow.core.model.PlateInstanceId
import app.orcinus.shadow.core.model.PlateManipulation
import app.orcinus.shadow.core.model.PlateObject
import app.orcinus.shadow.core.model.PlateProblem
import app.orcinus.shadow.core.model.PlateProblemKind
import app.orcinus.shadow.core.model.PlateProject
import app.orcinus.shadow.core.model.PlateRequest
import app.orcinus.shadow.core.model.PlateSliceResult
import app.orcinus.shadow.core.model.PlateSlicing
import app.orcinus.shadow.core.model.PlateState
import app.orcinus.shadow.core.model.Point2
import app.orcinus.shadow.core.model.PresetChange
import app.orcinus.shadow.core.model.PresetChangeAction
import app.orcinus.shadow.core.model.PresetChangesAnswer
import app.orcinus.shadow.core.model.PresetChoice
import app.orcinus.shadow.core.model.PresetComparisonOutcome
import app.orcinus.shadow.core.model.PresetCreationOutcome
import app.orcinus.shadow.core.model.PresetKind
import app.orcinus.shadow.core.model.PresetNameOutcome
import app.orcinus.shadow.core.model.PresetNamesOutcome
import app.orcinus.shadow.core.model.PresetSettings
import app.orcinus.shadow.core.model.PresetSettingsOutcome
import app.orcinus.shadow.core.model.PresetTransfer
import app.orcinus.shadow.core.model.Presets
import app.orcinus.shadow.core.model.PresetsOutcome
import app.orcinus.shadow.core.model.ProfileId
import app.orcinus.shadow.core.model.ProjectPlate
import app.orcinus.shadow.core.model.ProjectPrompt
import app.orcinus.shadow.core.model.ProjectSaveOutcome
import app.orcinus.shadow.core.model.ReloadPrompt
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.SearchCatalogOutcome
import app.orcinus.shadow.core.model.SettingControl
import app.orcinus.shadow.core.model.SettingDefinition
import app.orcinus.shadow.core.model.SettingState
import app.orcinus.shadow.core.model.SettingType
import app.orcinus.shadow.core.model.SettingsClipboard
import app.orcinus.shadow.core.model.SettingsDialog
import app.orcinus.shadow.core.model.SettingsItem
import app.orcinus.shadow.core.model.SettingsItemKind
import app.orcinus.shadow.core.model.SettingsMode
import app.orcinus.shadow.core.model.SettingsScope
import app.orcinus.shadow.core.model.SettingsTab
import app.orcinus.shadow.core.model.SettingsTabOutcome
import app.orcinus.shadow.core.model.SettingsTabState
import app.orcinus.shadow.core.model.SetupFilamentsOutcome
import app.orcinus.shadow.core.model.SetupPrintersOutcome
import app.orcinus.shadow.core.model.SimplifyConfig
import app.orcinus.shadow.core.model.SimplifyOutcome
import app.orcinus.shadow.core.model.SliceFailureCode
import app.orcinus.shadow.core.model.SliceJobId
import app.orcinus.shadow.core.model.SliceOutcome
import app.orcinus.shadow.core.model.SliceProgress
import app.orcinus.shadow.core.model.SliceRequest
import app.orcinus.shadow.core.model.SliceStage
import app.orcinus.shadow.core.model.SliceStatistics
import app.orcinus.shadow.core.model.SlicedPlates
import app.orcinus.shadow.core.model.SlicingProfileSelection
import app.orcinus.shadow.core.model.StepMeshChoice
import app.orcinus.shadow.core.model.StepMeshOptions
import app.orcinus.shadow.core.model.StepMeshQuestion
import app.orcinus.shadow.core.model.ThumbnailImage
import app.orcinus.shadow.core.model.ThumbnailSize
import app.orcinus.shadow.core.model.ThumbnailSizesOutcome
import app.orcinus.shadow.core.model.Transform3
import app.orcinus.shadow.core.model.Vector3
import app.orcinus.shadow.core.model.VolumeManipulation
import app.orcinus.shadow.core.model.VolumeType
import app.orcinus.shadow.core.model.WipeTower
import app.orcinus.shadow.core.model.WipeTowerOutcome
import app.orcinus.shadow.core.model.extruderNumber
import app.orcinus.shadow.core.model.flushesInto
import app.orcinus.shadow.core.model.hasVariableLayerHeight
import app.orcinus.shadow.core.model.mesh
import app.orcinus.shadow.core.model.meshErrors
import app.orcinus.shadow.core.model.partPlates
import app.orcinus.shadow.core.model.scalingFactor
import app.orcinus.shadow.core.model.selectsMixed
import app.orcinus.shadow.core.model.translation
import app.orcinus.shadow.core.model.translationTransform
import app.orcinus.shadow.core.model.volumeAt
import app.orcinus.shadow.core.model.withInstance
import app.orcinus.shadow.core.model.withInstances
import app.orcinus.shadow.core.model.withPainted
import app.orcinus.shadow.core.model.withParts
import app.orcinus.shadow.core.model.withSettings
import app.orcinus.shadow.core.model.withVolume
import app.orcinus.shadow.domain.CancelSliceUseCase
import app.orcinus.shadow.domain.GetEngineStatusUseCase
import app.orcinus.shadow.domain.ImportModelUseCase
import app.orcinus.shadow.domain.InspectModelUseCase
import app.orcinus.shadow.domain.PlaceModelUseCase
import app.orcinus.shadow.domain.PlaceModelsUseCase
import app.orcinus.shadow.domain.SliceModelUseCase
import app.orcinus.shadow.domain.placed
import app.orcinus.shadow.domain.preferences.AppPreferences
import app.orcinus.shadow.slicing.api.AppConfigStore
import app.orcinus.shadow.slicing.api.LayerHeightEditor
import app.orcinus.shadow.slicing.api.PlateInspector
import app.orcinus.shadow.slicing.api.PresetManager
import app.orcinus.shadow.slicing.api.PresetSettingsEditor
import app.orcinus.shadow.slicing.api.SliceProgressListener
import app.orcinus.shadow.slicing.api.SlicerEngine
import app.orcinus.shadow.storage.api.BackupOrigin
import app.orcinus.shadow.storage.api.CachedPlate
import app.orcinus.shadow.storage.api.ConfigFiles
import app.orcinus.shadow.storage.api.DocumentAccess
import app.orcinus.shadow.storage.api.DocumentDescription
import app.orcinus.shadow.storage.api.DocumentExport
import app.orcinus.shadow.storage.api.DocumentFolders
import app.orcinus.shadow.storage.api.GcodeOutputs
import app.orcinus.shadow.storage.api.ModelFileImporter
import app.orcinus.shadow.storage.api.ModelSources
import app.orcinus.shadow.storage.api.PlateCache
import app.orcinus.shadow.storage.api.ProjectBackup
import app.orcinus.shadow.storage.api.ProjectBackupFiles
import app.orcinus.shadow.storage.api.SceneFiles
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine

class PlateUseCasesTest {
    // Unconfined runs launched work immediately, so each test reads the final state.
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @Test
    fun `slicing the cube sends a built-in model with the plate profiles and stores the result`() {
        val repository = FakeRepository(readyState(CUBE))
        val engine = FakeEngine()

        slicePlate(engine, repository)()

        val request = checkNotNull(engine.request)
        assertEquals(ModelSource.BuiltIn(BuiltInModel.CALIBRATION_CUBE_20_MM), request.objects.single().model)
        assertEquals(OutputPath("/gcode/calibration-cube-20mm.gcode"), request.output)
        assertEquals(PROFILES.process, request.processProfile)
        val state = repository.state.value
        assertNull(state.slicing)
        assertEquals(listOf(CUBE), state.result?.objects)
        assertEquals(STATISTICS, state.result?.statistics)
    }

    @Test
    fun `slice all slices the plates with something to print in turn, passing over an empty one`() {
        val third = PlateObject.CalibrationCube(listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/third.mesh")))))
        val onPlate = mapOf(CUBE.mesh to 0, third.mesh to 2)
        val repository = FakeRepository(
            readyState(CUBE, third).copy(plates = List(3) { PartPlate() }, enginePlate = EnginePlate(0, 3)).judgedOn(0, onPlate),
        )
        // The engine learns every plate that becomes current and judges the copies against it (EnginePlateSync).
        val engineSync = scope.launch {
            repository.state.collect { state ->
                val plate = EnginePlate(state.currentPlate, state.plates.size)
                if (state.enginePlate != plate) repository.update { it.copy(enginePlate = plate).judgedOn(plate.index, onPlate) }
            }
        }

        SliceAllPlatesUseCase(slicePlate(FakeEngine(), repository), repository, scope)()
        engineSync.cancel()

        val state = repository.state.value
        assertFalse(state.slicingAll)
        assertEquals(2, state.currentPlate)
        assertEquals(listOf(true, false, true), state.partPlates().map { it.result != null })
    }

    @Test
    fun `a calibration starts a project of its own, and the plate slices with the test until a file is loaded`() {
        val repository = FakeRepository(readyState())
        val inspector = FakeInspector()
        val params = CalibrationParams(CalibrationMode.TEMP_TOWER, start = 230.0, end = 190.0)
        inspector.calibration = { ModelLoadOutcome.Success(listOf(LOADED), emptyList()) }
        val lifecycle = ProjectLifecycleUseCase(
            repository,
            SaveProjectUseCase(inspector, { _, _, _, _, _, _, _ -> emptyList() }, FakeSceneFiles(), FakeDocuments(), repository, scope) { _, _ -> null },
            FakePresetManager(),
            NoSettingsEditor,
            PresetsApplier { _, _ -> },
            scope,
            preferences(),
        )

        CalibrateUseCase(lifecycle, inspector, FakePresetManager(), PresetsApplier { _, _ -> }, FakeSceneFiles(), repository, scope)(params)

        val state = repository.state.value
        assertEquals("Nozzle temperature test", state.project.name)
        assertEquals(1, state.objects.size)
        assertEquals(params, state.plates.single().calibration)
        // Print::set_calib_params(): the slice of the plate carries the test.
        val engine = FakeEngine()
        slicePlate(engine, repository)()
        assertEquals(params, engine.request?.calibration)

        // Plater::priv::load_files() leaves the calibration behind.
        inspector.load = { ModelLoadOutcome.Success(listOf(LOADED), emptyList()) }
        addModel(repository, ModelImportOutcome.Success(ImportedModelFile(ModelPath("/imports/b.stl"), "b.stl")), inspector, FakeSceneFiles())(REFERENCE)
        assertNull(repository.state.value.plates.single().calibration)
    }

    @Test
    fun `the cornering test takes the model its dialog chose, and the plate prints the test`() {
        val repository = FakeRepository(readyState())
        val inspector = FakeInspector()
        val params = CalibrationParams(CalibrationMode.CORNERING, start = 1.0, end = 15.0, testModel = 2)
        inspector.calibration = { ModelLoadOutcome.Success(listOf(LOADED), emptyList()) }
        val lifecycle = ProjectLifecycleUseCase(
            repository,
            SaveProjectUseCase(inspector, { _, _, _, _, _, _, _ -> emptyList() }, FakeSceneFiles(), FakeDocuments(), repository, scope) { _, _ -> null },
            FakePresetManager(),
            NoSettingsEditor,
            PresetsApplier { _, _ -> },
            scope,
            preferences(),
        )

        CalibrateUseCase(lifecycle, inspector, FakePresetManager(), PresetsApplier { _, _ -> }, FakeSceneFiles(), repository, scope)(params)

        val state = repository.state.value
        assertEquals("Cornering test", state.project.name)
        assertEquals("SCV-V2.drc", (state.objects.single() as PlateObject.ImportedModel).inputName)
        assertEquals(params, state.plates.single().calibration)
    }

    @Test
    fun `the flow ratio test starts a project named after it, and tells the plate's print no calibration`() {
        val repository = FakeRepository(readyState())
        val inspector = FakeInspector()
        val test = FlowRateCalibration(linear = true, pass = 2, topSurfacePattern = "monotonic")
        var asked: FlowRateCalibration? = null
        inspector.flowRate = {
            asked = it
            ModelLoadOutcome.Success(listOf(LOADED.copy(name = "flowrate_0")), emptyList())
        }
        val lifecycle = ProjectLifecycleUseCase(
            repository,
            SaveProjectUseCase(inspector, { _, _, _, _, _, _, _ -> emptyList() }, FakeSceneFiles(), FakeDocuments(), repository, scope) { _, _ -> null },
            FakePresetManager(),
            NoSettingsEditor,
            PresetsApplier { _, _ -> },
            scope,
            preferences(),
        )

        CalibrateUseCase(lifecycle, inspector, FakePresetManager(), PresetsApplier { _, _ -> }, FakeSceneFiles(), repository, scope)(test)

        val state = repository.state.value
        assertEquals(test, asked)
        assertEquals("Orca YOLO Flow Calibration - Perfectionist version", state.project.name)
        assertEquals("Orca-LinearFlow_fine.3mf", (state.objects.single() as PlateObject.ImportedModel).inputName)
        assertNull(state.plates.single().calibration)
        assertNull(state.paPattern)
    }

    @Test
    fun `the PA pattern fills the plates its handles need, and every plate slices its pattern until a new project`() {
        val repository = FakeRepository(readyState())
        val inspector = FakeInspector()
        val params = CalibrationParams(CalibrationMode.PA_PATTERN, start = 0.0, end = 0.08, step = 0.005, speeds = listOf(100.0, 200.0))
        inspector.calibration = { ModelLoadOutcome.Success(listOf(LOADED.copy(name = "pa_pattern_100_5000")), emptyList(), plateCount = 2) }
        val lifecycle = ProjectLifecycleUseCase(
            repository,
            SaveProjectUseCase(inspector, { _, _, _, _, _, _, _ -> emptyList() }, FakeSceneFiles(), FakeDocuments(), repository, scope) { _, _ -> null },
            FakePresetManager(),
            NoSettingsEditor,
            PresetsApplier { _, _ -> },
            scope,
            preferences(),
        )

        CalibrateUseCase(lifecycle, inspector, FakePresetManager(), PresetsApplier { _, _ -> }, FakeSceneFiles(), repository, scope)(params)

        val state = repository.state.value
        assertEquals("Pressure Advance Test", state.project.name)
        // PartPlateList::create_plate(); the print of the current plate alone is told the test.
        assertEquals(listOf(params, null), state.plates.map { it.calibration })
        assertEquals(params, state.paPattern)
        // An object of no file names its G-code after itself.
        assertEquals("pa_pattern_100_5000", (state.objects.single() as PlateObject.ImportedModel).inputName)
        // The engine learns of the second plate (EnginePlateSync).
        repository.update { it.copy(enginePlate = EnginePlate(it.currentPlate, it.plates.size)) }
        val engine = FakeEngine()
        slicePlate(engine, repository)()
        assertEquals(params, engine.request?.paPattern)

        // Plater::new_project() resets Model::calib_pa_pattern.
        lifecycle.newProject()
        lifecycle.answerSaveChanges(false)
        assertNull(repository.state.value.paPattern)
    }

    @Test
    fun `the G-code carries the thumbnails the printer asks for, rendered from the plate`() {
        val repository = FakeRepository(readyState(CUBE).copy(plate = PLATE))
        val sizes = listOf(ThumbnailSize(300, 300), ThumbnailSize(96, 96))
        val engine = FakeEngine(thumbnails = ThumbnailSizesOutcome.Success(sizes))
        var rendered: Triple<List<PlateObject>, List<String>, List<ThumbnailSize>>? = null
        val renderer = PlateThumbnailRenderer { objects, _, _, colors, asked, _, fileFor ->
            rendered = Triple(objects, colors, asked)
            asked.map { ThumbnailImage(it, fileFor(it)) }
        }

        slicePlate(engine, repository, thumbnails = renderer)()

        assertEquals(Triple(listOf(CUBE), PRESETS.filamentColors, sizes), rendered)
        assertEquals(
            listOf(
                ThumbnailImage(ThumbnailSize(300, 300), ScenePath("/scene/toolpaths/0.toolpaths.300x300.rgba")),
                ThumbnailImage(ThumbnailSize(96, 96), ScenePath("/scene/toolpaths/0.toolpaths.96x96.rgba")),
            ),
            engine.request?.thumbnails,
        )
    }

    @Test
    fun `a plate whose thumbnails cannot be rendered is sliced without them`() {
        val repository = FakeRepository(readyState(CUBE).copy(plate = PLATE))
        val engine = FakeEngine(thumbnails = ThumbnailSizesOutcome.Success(listOf(ThumbnailSize(300, 300))))

        slicePlate(engine, repository, thumbnails = PlateThumbnailRenderer { _, _, _, _, _, _, _ -> error("no GL context") })()

        assertEquals(emptyList(), engine.request?.thumbnails)
        assertEquals(STATISTICS, repository.state.value.result?.statistics)
    }

    @Test
    fun `an imported model is sliced from its stored file into a G-code named after the document`() {
        val model = PlateObject.ImportedModel(ImportedModelFile(ModelPath("/imports/benchy.stl"), "benchy.stl"), listOf(PlateInstance(INSPECTION)))
        val repository = FakeRepository(readyState(model))
        val engine = FakeEngine()

        slicePlate(engine, repository)()

        assertEquals(ModelSource.LocalFile(ModelPath("/imports/benchy.stl")), engine.request?.objects?.single()?.model)
        assertEquals(OutputPath("/gcode/benchy.gcode"), engine.request?.output)
    }

    @Test
    fun `every object on the plate is sliced where it stands, and the G-code is named after the first one the plate prints`() {
        val benchy = PlateObject.ImportedModel(
            ImportedModelFile(ModelPath("/imports/benchy.stl"), "benchy.stl"),
            listOf(
                PlateInstance(
                    INSPECTION.copy(
                        mesh = ScenePath("/scene/objects/benchy.mesh"),
                        placement = translated(-100.0, 175.0, 10.0),
                        fit = BuildVolumeFit.OUTSIDE,
                    ),
                    autoDrop = false,
                ),
            ),
        )
        val cube = CUBE.withInspection(INSPECTION.copy(placement = translated(100.0, 120.0, 10.0)))
        val repository = FakeRepository(readyState(benchy, cube))
        val engine = FakeEngine()

        slicePlate(engine, repository)()

        val objects = checkNotNull(engine.request).objects
        assertEquals(
            listOf(
                PlacedModel(
                    ModelSource.LocalFile(ModelPath("/imports/benchy.stl")),
                    benchy.inspection.mesh,
                    listOf(PlacedInstance(translated(-100.0, 175.0, 10.0), autoDrop = false)),
                    name = "benchy.stl",
                ),
                PlacedModel(
                    ModelSource.BuiltIn(BuiltInModel.CALIBRATION_CUBE_20_MM),
                    cube.inspection.mesh,
                    listOf(PlacedInstance(translated(100.0, 120.0, 10.0))),
                ),
            ),
            objects,
        )
        assertEquals(OutputPath("/gcode/calibration-cube-20mm.gcode"), engine.request?.output)
        assertEquals(listOf(benchy, cube), repository.state.value.result?.objects)
    }

    @Test
    fun `a plate is sliced when an object is on it, even with another entirely off it`() {
        val off = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/off.mesh"), fit = BuildVolumeFit.OUTSIDE))

        assertTrue(readyState(CUBE, off).canSlice)
        assertFalse(readyState(off).canSlice)
        assertFalse(readyState().canSlice)
    }

    @Test
    fun `a moved object is placed by OrcaSlicer, sliced where it stands, and its old G-code is dropped`() {
        val moved = translated(100.0, 120.0, 30.0)
        val dropped = translated(100.0, 120.0, 10.0)
        val inspector = FakeInspector(placed = { INSPECTION.copy(placement = dropped, dimensions = ModelDimensions(20.0, 20.0, 20.0)) })
        val repository = FakeRepository(readyState(CUBE).copy(result = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/old.gcode"), STATISTICS)))
        val engine = FakeEngine()

        placePlateObject(inspector, repository)(INSPECTION.mesh, moved)
        slicePlate(engine, repository)()

        assertEquals(moved, inspector.placements.single())
        assertEquals(INSPECTION.placement, inspector.previous)
        assertEquals(Manipulation.Move, inspector.manipulation)
        assertEquals(ModelSource.BuiltIn(BuiltInModel.CALIBRATION_CUBE_20_MM), inspector.inspected.single())
        assertEquals(dropped, engine.request?.objects?.single()?.instances?.single()?.placement)
        assertEquals(dropped, repository.state.value.objects.single().inspection.placement)
        assertFalse(repository.state.value.objects.single().placing)
    }

    @Test
    fun `a manipulation of one object leaves the others as they are`() {
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh"), placement = translated(250.0, 175.0, 10.0)))
        val inspector = FakeInspector()
        val repository = FakeRepository(readyState(CUBE, other))

        placePlateObject(inspector, repository)(INSPECTION.mesh, translated(100.0, 120.0, 10.0))

        assertEquals(translated(100.0, 120.0, 10.0), repository.state.value.objects.first().inspection.placement)
        assertEquals(other, repository.state.value.objects.last())
    }

    @Test
    fun `with auto drop off a lifted object is placed as is, and turning it on rests it on the plate`() {
        val lifted = translated(175.0, 175.0, 40.0)
        val inspector = FakeInspector(placed = { INSPECTION.copy(placement = it) })
        val repository = FakeRepository(readyState(CUBE))
        val place = placePlateObject(inspector, repository)
        val setAutoDrop = SetPlateObjectAutoDropUseCase(repository, place)

        setAutoDrop(INSPECTION.mesh, false)
        place(INSPECTION.mesh, lifted)

        assertEquals(false, inspector.autoDrop)
        assertFalse(repository.state.value.objects.single().autoDrop)

        setAutoDrop(INSPECTION.mesh, true)

        assertEquals(Manipulation.EnsureOnBed, inspector.manipulation)
        assertEquals(true, inspector.autoDrop)
        assertTrue(repository.state.value.objects.single().autoDrop)
    }

    @Test
    fun `a placement that settles where the object stood keeps its G-code`() {
        val result = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/old.gcode"), STATISTICS)
        val inspector = FakeInspector(placed = { INSPECTION })
        val repository = FakeRepository(readyState(CUBE).copy(result = result))

        placePlateObject(inspector, repository)(INSPECTION.mesh, INSPECTION.placement, Manipulation.ResetRotation)

        assertEquals(result, repository.state.value.result)
    }

    @Test
    fun `a move that ends where it began changes nothing`() {
        val inspector = FakeInspector()
        val repository = FakeRepository(readyState(CUBE))

        placePlateObject(inspector, repository)(INSPECTION.mesh, INSPECTION.placement, Manipulation.Rotate)

        assertTrue(inspector.placements.isEmpty())
    }

    @Test
    fun `the plate is not sliced until OrcaSlicer confirms the new placement`() {
        val inspector = FakeInspector(placed = null)
        val repository = FakeRepository(readyState(CUBE).copy(result = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/old.gcode"), STATISTICS)))

        placePlateObject(inspector, repository)(INSPECTION.mesh, translated(100.0, 120.0, 10.0))

        val state = repository.state.value
        assertTrue(state.objects.single().placing)
        assertEquals(translated(100.0, 120.0, 10.0), state.objects.single().inspection.placement)
        assertNull(state.result)
        assertFalse(state.canSlice)
    }

    @Test
    fun `an object across the plate boundary cannot be sliced`() {
        val inspector = FakeInspector(placed = { INSPECTION.copy(placement = it, fit = BuildVolumeFit.PARTLY_OUTSIDE) })
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))
        val repository = FakeRepository(readyState(CUBE, other))
        val engine = FakeEngine()

        placePlateObject(inspector, repository)(INSPECTION.mesh, translated(0.0, 175.0, 10.0))
        slicePlate(engine, repository)()

        assertEquals(BuildVolumeFit.PARTLY_OUTSIDE, repository.state.value.objects.first().inspection.fit)
        assertFalse(repository.state.value.canSlice)
        assertNull(engine.request)
    }

    @Test
    fun `a placement OrcaSlicer rejects is reported and the object can be placed again`() {
        val inspector = FakeInspector(placed = { error("engine gone") })
        val repository = FakeRepository(readyState(CUBE))

        placePlateObject(inspector, repository)(INSPECTION.mesh, translated(100.0, 120.0, 10.0))

        val state = repository.state.value
        assertEquals(PlateProblemKind.PLACEMENT_FAILED, state.problem?.kind)
        assertFalse(state.objects.single().placing)
    }

    @Test
    fun `nothing moves while slicing`() {
        val inspector = FakeInspector()
        val repository = FakeRepository(readyState(CUBE).copy(slicing = PlateSlicing(SliceJobId("job"))))

        placePlateObject(inspector, repository)(INSPECTION.mesh, translated(100.0, 120.0, 10.0))

        assertEquals(listOf(CUBE), repository.state.value.objects)
        assertTrue(inspector.placements.isEmpty())
    }

    @Test
    fun `a placement for an object no longer on the plate changes nothing`() {
        val inspector = FakeInspector()
        val repository = FakeRepository(readyState(CUBE))

        placePlateObject(inspector, repository)(ScenePath("/scene/objects/deleted.mesh"), translated(100.0, 120.0, 10.0))

        assertEquals(listOf(CUBE), repository.state.value.objects)
        assertTrue(inspector.placements.isEmpty())
    }

    @Test
    fun `arranging places every object as OrcaSlicer answers and drops the old G-code`() {
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))
        val settings = ArrangeSettings(distance = 6.0)
        val inspector = FakeInspector(
            placedObjects = { plate ->
                plate.mapIndexed { index, placed ->
                    listOf(INSPECTION.copy(mesh = placed.mesh, placement = translated(150.0 + 50.0 * index, 175.0, 10.0)))
                }
            },
        )
        val repository = FakeRepository(readyState(CUBE, other).copy(result = PlateSliceResult(SliceJobId("old"), listOf(CUBE, other), OutputPath("/gcode/old.gcode"), STATISTICS)))

        placePlateObjects(inspector, repository)(PlateManipulation.Arrange(settings))

        assertEquals(PlateManipulation.Arrange(settings, plateSettings = ONE_PLATE), inspector.plateManipulation)
        assertEquals(listOf(CUBE.inspection.mesh, other.inspection.mesh), inspector.plate.map(PlacedModel::mesh))
        val state = repository.state.value
        assertEquals(listOf(translated(150.0, 175.0, 10.0), translated(200.0, 175.0, 10.0)), state.objects.map { it.inspection.placement })
        assertTrue(state.objects.none(PlateObject::placing))
        assertNull(state.result)
    }

    @Test
    fun `arranging sorts the objects by their first copy's arrange order`() {
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))
        val inspector = FakeInspector(
            placedObjects = null,
            arranged = CompletableDeferred(
                PlateInspectionOutcome.Success(listOf(listOf(INSPECTION), listOf(other.inspection)), objectOrder = listOf(1, 0)),
            ),
        )
        val repository = FakeRepository(readyState(CUBE, other))

        placePlateObjects(inspector, repository)(PlateManipulation.Arrange(ArrangeSettings()))

        assertEquals(listOf(other.mesh, CUBE.mesh), repository.state.value.objects.map { it.mesh })
    }

    @Test
    fun `auto orient with a selected object places only that object`() {
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))
        val inspector = FakeInspector(placedObjects = null)
        val repository = FakeRepository(readyState(CUBE, other))

        placePlateObjects(inspector, repository)(PlateManipulation.AutoOrient(setOf(other.inspection.mesh)))

        assertEquals(listOf(false, true), repository.state.value.objects.map(PlateObject::placing))
        assertEquals(2, inspector.plate.size)
    }

    @Test
    fun `auto orient with nothing selected places every object`() {
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))
        val inspector = FakeInspector(placedObjects = null)
        val repository = FakeRepository(readyState(CUBE, other))

        placePlateObjects(inspector, repository)(PlateManipulation.AutoOrient())

        assertEquals(listOf(true, true), repository.state.value.objects.map(PlateObject::placing))
    }

    @Test
    fun `an object moved while the plate is arranged keeps the placement the user gave it`() {
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))
        val answer = CompletableDeferred<PlateInspectionOutcome>()
        val inspector = FakeInspector(arranged = answer)
        val repository = FakeRepository(readyState(CUBE, other))

        placePlateObjects(inspector, repository)(PlateManipulation.Arrange(ArrangeSettings()))
        placePlateObject(inspector, repository)(INSPECTION.mesh, translated(60.0, 60.0, 10.0))
        answer.complete(
            PlateInspectionOutcome.Success(
                listOf(
                    listOf(INSPECTION.copy(placement = translated(150.0, 175.0, 10.0))),
                    listOf(other.inspection.copy(placement = translated(200.0, 175.0, 10.0))),
                ),
            ),
        )

        val state = repository.state.value
        assertEquals(listOf(translated(60.0, 60.0, 10.0), translated(200.0, 175.0, 10.0)), state.objects.map { it.inspection.placement })
        assertTrue(state.objects.none(PlateObject::placing))
    }

    @Test
    fun `no job places the plate while a placement is unsettled`() {
        val inspector = FakeInspector(placed = null)
        val repository = FakeRepository(readyState(CUBE))

        placePlateObject(inspector, repository)(INSPECTION.mesh, translated(100.0, 120.0, 10.0))
        placePlateObjects(inspector, repository)(PlateManipulation.Arrange(ArrangeSettings()))

        assertNull(inspector.plateManipulation)
    }

    @Test
    fun `a job OrcaSlicer rejects is reported and leaves the objects where they were`() {
        val inspector = FakeInspector(arranged = CompletableDeferred(PlateInspectionOutcome.Failure("no room")))
        val repository = FakeRepository(readyState(CUBE))

        placePlateObjects(inspector, repository)(PlateManipulation.Arrange(ArrangeSettings()))

        val state = repository.state.value
        assertEquals(listOf(CUBE), state.objects)
        assertEquals(PlateProblemKind.PLACEMENT_FAILED, state.problem?.kind)
        assertEquals("no room", state.problem?.detail)
    }

    @Test
    fun `deleting an object takes it off the plate, keeps it for Undo and drops the G-code`() {
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))
        val repository = FakeRepository(readyState(CUBE, other).copy(result = PlateSliceResult(SliceJobId("old"), listOf(CUBE, other), OutputPath("/gcode/old.gcode"), STATISTICS)))

        DeletePlateObjectUseCase(repository)(CUBE.inspection.mesh)

        assertEquals(listOf(other), repository.state.value.objects)
        assertNull(repository.state.value.result)
        assertEquals(listOf(CUBE, other), repository.state.value.history.undo.single().objects)
    }

    @Test
    fun `an object the list marks as not printable stays on the plate, is not sliced, and drops the G-code`() {
        val repository = FakeRepository(
            readyState(CUBE).copy(result = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/old.gcode"), STATISTICS)),
        )

        SetPlateObjectPrintableUseCase(repository)(PlateInstanceId(CUBE.inspection.mesh), printable = false)

        val state = repository.state.value
        assertEquals(1, state.objects.size)
        assertFalse(state.objects.single().printable)
        assertNull(state.result)
        // GLCanvas3D::reload_scene(): nothing printable is nothing to slice.
        assertFalse(state.canSlice)
    }

    @Test
    fun `deleting the selected object leaves the plate selected`() {
        val repository = FakeRepository(readyState(CUBE).copy(selectedInstances = setOf(PlateInstanceId(CUBE.inspection.mesh))))

        DeletePlateObjectUseCase(repository)(CUBE.inspection.mesh)

        assertTrue(repository.state.value.selectedInstances.isEmpty())
    }

    @Test
    fun `nothing is deleted while slicing`() {
        val repository = FakeRepository(readyState(CUBE).copy(slicing = PlateSlicing(SliceJobId("job"))))

        DeletePlateObjectUseCase(repository)(CUBE.inspection.mesh)

        assertEquals(listOf(CUBE), repository.state.value.objects)
        assertTrue(repository.state.value.history.undo.isEmpty())
    }

    @Test
    fun `progress reaches the plate while the job runs`() {
        val repository = FakeRepository(readyState(CUBE))
        val seen = mutableListOf<SliceProgress?>()
        val engine = FakeEngine(onSlice = { request, listener ->
            listener.onProgress(SliceProgress(request.jobId, 0.5f, SliceStage.SLICING, "Generating walls"))
            seen += repository.state.value.slicing?.progress
        })

        slicePlate(engine, repository)()

        assertEquals("Generating walls", seen.single()?.detail)
    }

    @Test
    fun `nothing is sliced before the engine is ready`() {
        val repository = FakeRepository(PlateState(presets = PRESETS, objects = listOf(CUBE)))
        val engine = FakeEngine()

        slicePlate(engine, repository)()

        assertNull(engine.request)
        assertNull(repository.state.value.slicing)
    }

    @Test
    fun `an engine crash is reported as its own problem`() {
        val repository = FakeRepository(readyState(CUBE))
        val engine = FakeEngine(outcome = { SliceOutcome.Failure(it.jobId, SliceFailureCode.ENGINE_CRASHED, "died", recoverable = true) })
        val files = FakeSceneFiles()

        slicePlate(engine, repository, files)()

        assertEquals(PlateProblemKind.ENGINE_CRASHED, repository.state.value.problem?.kind)
        assertNull(repository.state.value.result)
        assertNull(files.keptToolpaths)
    }

    @Test
    fun `a slicing error names its objects, a critical error is a message box, and a cancel is counted`() {
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))
        val repository = FakeRepository(readyState(CUBE, other))
        var outcome: (SliceRequest) -> SliceOutcome = { SliceOutcome.Failure(it.jobId, SliceFailureCode.SLICING_ERROR, "empty first layer", true, listOf(1)) }
        val engine = FakeEngine(outcome = { outcome(it) })

        slicePlate(engine, repository)()
        assertEquals(PlateProblem(PlateProblemKind.SLICING_ERROR, "empty first layer", listOf(other.mesh)), repository.state.value.problem)

        outcome = { SliceOutcome.Failure(it.jobId, SliceFailureCode.SLICING_FAILED, "bad config", false) }
        slicePlate(engine, repository)()
        assertNull(repository.state.value.problem)
        assertEquals("bad config", repository.state.value.plateNotices.single().text.single().args.single())

        outcome = { SliceOutcome.Cancelled(it.jobId) }
        slicePlate(engine, repository)()
        assertEquals(1, repository.state.value.slicesCancelled)
        assertNull(repository.state.value.problem)
    }

    @Test
    fun `a slice keeps its toolpaths for the preview and deletes those of earlier results`() {
        val old = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/old.gcode"), STATISTICS, ScenePath("/scene/toolpaths/old.toolpaths"))
        val repository = FakeRepository(readyState(CUBE).copy(result = old))
        val engine = FakeEngine()
        val files = FakeSceneFiles()

        slicePlate(engine, repository, files)()

        val toolpaths = files.toolpaths.single()
        assertEquals(toolpaths, engine.request?.toolpaths)
        assertEquals(toolpaths, repository.state.value.result?.toolpaths)
        assertEquals(toolpaths, files.keptToolpaths)
    }

    @Test
    fun `cancelling marks the running job`() {
        val job = SliceJobId("job-1")
        val repository = FakeRepository(readyState(CUBE).copy(slicing = PlateSlicing(job)))
        val engine = FakeEngine()

        CancelPlateSlicingUseCase(CancelSliceUseCase(engine), repository, scope)()

        assertEquals(job, engine.cancelled)
        assertTrue(repository.state.value.slicing?.cancelling == true)
    }

    @Test
    fun `a change of the settings slices the plate again while Preview is shown and the item is on`() {
        val repository = FakeRepository(readyState(CUBE))
        val engine = FakeEngine()
        val autoSlice = autoSlice(engine, repository, delay = "0")

        // Prepare is shown.
        autoSlice.onConfigChange()
        assertNull(engine.request)

        // set_current_panel()'s do_reslice(): showing Preview slices the plate.
        autoSlice.setPreviewShown(true)
        assertNotNull(repository.state.value.result)

        // Plater::reslice() restarts nothing whose G-code still applies.
        engine.request = null
        autoSlice.onConfigChange()
        assertNull(engine.request)

        // A change that leaves no G-code slices again.
        repository.update { it.copy(result = null) }
        autoSlice.onConfigChange()
        assertNotNull(engine.request)

        val off = FakeRepository(readyState(CUBE))
        val offEngine = FakeEngine()
        val offSlice = AutoSliceUseCase(preferences(), slicePlate(offEngine, off), CancelPlateSlicingUseCase(CancelSliceUseCase(offEngine), off, scope), off, scope)
            .apply { setPreviewShown(true) }
        offEngine.request = null
        off.update { it.copy(result = null) }
        offSlice.onConfigChange()
        assertNull(offEngine.request)
    }

    @Test
    fun `a running slice is cancelled for a change and the plate sliced again once it stopped`() {
        val job = SliceJobId("job-1")
        val repository = FakeRepository(readyState(CUBE).copy(slicing = PlateSlicing(job)))
        val engine = FakeEngine()
        val autoSlice = autoSlice(engine, repository, delay = "0").apply { setPreviewShown(true) }

        autoSlice.onConfigChange()
        assertEquals(job, engine.cancelled)
        assertNull(engine.request)

        // on_process_completed() of the cancelled slice.
        repository.update { it.copy(slicing = null) }
        assertNotNull(engine.request)
    }

    @Test
    fun `the delay starts again with every change`() {
        val repository = FakeRepository(readyState(CUBE))
        val engine = FakeEngine()
        val autoSlice = autoSlice(engine, repository, delay = "1").apply { setPreviewShown(true) }
        // Leave the slice showing Preview made.
        engine.request = null
        repository.update { it.copy(result = null) }

        autoSlice.onConfigChange()
        Thread.sleep(700)
        autoSlice.onConfigChange()
        Thread.sleep(700)
        assertNull(engine.request)
        Thread.sleep(700)
        assertNotNull(engine.request)
    }

    @Test
    fun `a backup an earlier run left is offered, restored or deleted, and a changed project is backed up until it is saved`() {
        val backup = ProjectBackup(ModelPath("/backup/.3mf"), BackupOrigin(ExternalDocumentReference("content://projects/benchy.3mf"), "benchy"))

        // No: the backup goes.
        val declined = FakeBackupFiles(backup)
        val repository = FakeRepository(readyState())
        val restored = mutableListOf<ProjectBackup>()
        ProjectBackupUseCase(FakeInspector(), declined, preferences(AppConfigKeys.BACKUP_SWITCH to "false"), repository, { restored += it }, scope).apply {
            start()
            assertEquals(ProjectPrompt.RestoreBackup, repository.state.value.projectPrompt)
            answerRestore(false)
        }
        assertNull(repository.state.value.projectPrompt)
        assertTrue(declined.removedAll)
        assertTrue(restored.isEmpty())

        // Yes: the backup opens with its origin.
        val accepted = FakeBackupFiles(backup)
        ProjectBackupUseCase(FakeInspector(), accepted, preferences(AppConfigKeys.BACKUP_SWITCH to "false"), FakeRepository(readyState()), { restored += it }, scope)
            .apply { start() }
            .answerRestore(true)
        assertEquals(listOf(backup), restored)
        assertFalse(accepted.removedAll)

        // Every second a changed project is written as the backup, with its document; saved, it leaves none.
        val files = FakeBackupFiles(null)
        val document = ExternalDocumentReference("content://projects/cube.3mf")
        val changed = FakeRepository(readyState(CUBE).copy(project = PlateProject(name = "cube", document = document)))
        ProjectBackupUseCase(FakeInspector(), files, preferences(AppConfigKeys.BACKUP_SWITCH to "true", AppConfigKeys.BACKUP_INTERVAL to "1"), changed, {}, scope).start()
        assertTrue(files.commits.isEmpty())
        Thread.sleep(1_500)
        assertEquals(listOf(BackupOrigin(document, "cube")), files.commits)
        // Nothing changed since: no second backup.
        Thread.sleep(1_100)
        assertEquals(1, files.commits.size)
        changed.update { it.copy(project = it.projectBaseline()) }
        assertTrue(files.removedProject)
    }

    @Test
    fun `an imported document joins the objects on the plate, placed among them by OrcaSlicer`() {
        val result = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/old.gcode"), STATISTICS)
        val repository = FakeRepository(readyState(CUBE).copy(result = result))
        val file = ImportedModelFile(ModelPath("/imports/a.step"), "a.step")
        val inspector = FakeInspector()
        val files = FakeSceneFiles()

        addModel(repository, ModelImportOutcome.Success(file), inspector, files)(REFERENCE)

        val state = repository.state.value
        assertFalse(state.importing)
        assertEquals(2, state.objects.size)
        assertEquals(CUBE, state.objects.first())
        val placed = state.objects.last() as PlateObject.ImportedModel
        // The object is loaded from the mesh the engine wrote, not from the document.
        assertEquals(ImportedModelFile(LOADED.source, LOADED.name), placed.file)
        assertEquals(LOADED.frame, placed.frame)
        assertEquals(LOADED.parts, placed.parts)
        assertEquals(LOADED.volume, placed.volume)
        assertEquals(LOADED.instances, placed.instances)
        assertEquals(file.path, inspector.loads.single().source)
        assertEquals(files.importPrefixes.single(), inspector.loads.single().prefix)
        assertEquals(PROFILES, inspector.profiles)
        assertEquals(
            listOf(
                PlacedModel(
                    ModelSource.BuiltIn(BuiltInModel.CALIBRATION_CUBE_20_MM),
                    CUBE.inspection.mesh,
                    listOf(PlacedInstance(CUBE.inspection.placement)),
                ),
            ),
            inspector.plate,
        )
        assertTrue(files.deletedImports.isEmpty())
        assertNull(state.result)
    }

    @Test
    fun `an opened project is not dirty once its presets settled the plate, and a part that leaves an object resettles it`() {
        val repository = FakeRepository(readyState())
        val file = ImportedModelFile(ModelPath("/imports/p.3mf"), "p.3mf")
        val inspector = FakeInspector()
        val project = LoadedProject(listOf(ProjectPlate(settings = ModelSettings(mapOf("curr_bed_type" to "Textured PEI Plate")))))
        inspector.load = { ModelLoadOutcome.Success(listOf(LOADED), emptyList(), project = project, presetsChanged = true) }
        // PartPlateList::check_all_plate_local_bed_type(): the project's printer takes no such plate type.
        val dropsPlateType = PresetsApplier { _, _ ->
            repository.update { state -> state.copy(plates = state.plates.map { it.copy(settings = ModelSettings()) }, plateSettings = ModelSettings()) }
        }

        addModel(repository, ModelImportOutcome.Success(file), inspector, FakeSceneFiles(), platePresets = dropsPlateType)(REFERENCE)

        // Plater::load_project() ends with up_to_date(true, ...).
        assertTrue(repository.state.value.plateSettings.values.isEmpty())
        assertFalse(repository.state.value.projectDirty)

        // Plater::changed_object() after a part left the object: the engine places every copy anew.
        val withPart = CUBE.copy(parts = listOf(PART))
        val partRepository = FakeRepository(readyState(withPart))
        val placing = FakeInspector()
        RemoveObjectPartUseCase(partRepository, placePlateObject(placing, partRepository))(ObjectPartId(withPart.mesh, 1))
        assertEquals(Manipulation.ObjectChanged, placing.manipulation)
        assertTrue(partRepository.state.value.objects.single().parts.isEmpty())
        assertEquals(1, partRepository.state.value.history.undo.size)
    }

    @Test
    fun `a 3MF file asks how it opens on a plate with objects, and a project takes the plate's place`() {
        val repository = FakeRepository(readyState(CUBE).let { it.copy(history = PlateHistory(undo = listOf(it.snapshot()))) })
        val file = ImportedModelFile(ModelPath("/imports/p.3mf"), "p.3mf")
        val inspector = FakeInspector()
        val first = ProjectPlate(settings = ModelSettings(mapOf("curr_bed_type" to "Textured PEI Plate")), layerGcodes = listOf(LayerGcode(2.0, LayerGcodeType.PAUSE_PRINT)))
        val second = ProjectPlate(name = "Brackets", locked = true, layerGcodes = listOf(LayerGcode(3.0, LayerGcodeType.PAUSE_PRINT)))
        val project = LoadedProject(listOf(first, second))
        inspector.load = { ModelLoadOutcome.Success(listOf(LOADED), emptyList(), project = project, presetsChanged = true) }
        val addModel = addModel(repository, ModelImportOutcome.Success(file), inspector, FakeSceneFiles())

        addModel(REFERENCE)
        // ProjectDropDialog waits, and the file is not loaded yet.
        assertEquals(file.path, repository.state.value.projectDrop)
        assertTrue(inspector.loads.isEmpty())

        addModel.openAs(ModelLoad.PROJECT)

        val load = inspector.loads.single()
        assertEquals(ModelLoad.PROJECT, load.load)
        assertTrue(load.chosen)
        // Plater::load_project() resets the plate first.
        assertTrue(inspector.plate.isEmpty())
        val state = repository.state.value
        assertNull(state.projectDrop)
        assertFalse(state.importing)
        assertEquals(1, state.objects.size)
        // Its plates, the first one current.
        assertEquals(listOf("", "Brackets"), state.plates.map(PartPlate::name))
        assertEquals(listOf(false, true), state.plates.map(PartPlate::locked))
        assertEquals(0, state.currentPlate)
        assertEquals(first.settings, state.plateSettings)
        assertEquals(first.layerGcodes, state.layerGcodes)
        assertEquals(second.layerGcodes, state.plates[1].layerGcodes)
        assertTrue(state.history.undo.isEmpty())

        // On an empty plate the project opens without the question; Cancel loads nothing.
        val empty = FakeRepository(readyState())
        val emptyInspector = FakeInspector()
        addModel(empty, ModelImportOutcome.Success(file), emptyInspector, FakeSceneFiles())(REFERENCE)
        assertEquals(ModelLoad.PROJECT, emptyInspector.loads.single().load)
        assertFalse(emptyInspector.loads.single().chosen)

        val cancelled = FakeRepository(readyState(CUBE))
        val cancelledInspector = FakeInspector()
        val cancelling = addModel(cancelled, ModelImportOutcome.Success(file), cancelledInspector, FakeSceneFiles())
        cancelling(REFERENCE)
        cancelling.openAs(null)
        assertTrue(cancelledInspector.loads.isEmpty())
        assertFalse(cancelled.state.value.importing)
        assertEquals(listOf(CUBE), cancelled.state.value.objects)
    }

    @Test
    fun `Cancel of the load's progress dialog adds nothing, ends the batch and tells of no error, as load_files() does`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        val file = ImportedModelFile(ModelPath("/imports/first.3mf"), "first.3mf")
        val adding = addModel(repository, ModelImportOutcome.Success(file), inspector, FakeSceneFiles())
        inspector.loadProgress = listOf(LoadProgress(0, "first.3mf"), LoadProgress(35, "first.3mf"))
        var shown: LoadProgress? = null
        inspector.whileLoading = {
            shown = repository.state.value.loadProgress
            adding.cancelLoad()
        }

        adding.loadUnzipped(listOf(ModelPath("/imports/first.3mf"), ModelPath("/imports/second.3mf")), emptyList())

        // The dialog showed how far the load got, and its Cancel reached the engine.
        assertEquals(LoadProgress(35, "first.3mf"), shown)
        assertTrue(inspector.loadCancelled)
        // The second file of the batch never loads, and the plate keeps what it had.
        assertEquals(1, inspector.loads.size)
        val state = repository.state.value
        assertEquals(listOf(CUBE), state.objects)
        assertFalse(state.importing)
        assertNull(state.loadProgress)
        assertNull(state.problem)
    }

    @Test
    fun `a model file of the recent files takes the plate's place, as load_project() opens it`() {
        val file = ImportedModelFile(ModelPath("/imports/part.stl"), "part.stl")
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        val recent = mutableListOf<List<ExternalDocumentReference>>()
        addModel(repository, ModelImportOutcome.Success(file), inspector, FakeSceneFiles(), recentProjects = RecentProjects { recent += it })
            .openRecent(REFERENCE)

        val load = inspector.loads.single()
        assertEquals(ModelLoad.PROJECT, load.load)
        // Not ProjectDropDialog's choice, which the engine would remember.
        assertFalse(load.chosen)
        val state = repository.state.value
        assertFalse(state.importing)
        // The plate was reset: the cube is gone, Undo starts afresh, and Prepare shows.
        assertEquals(1, state.objects.size)
        assertFalse(state.objects.single() is PlateObject.CalibrationCube)
        assertTrue(state.history.undo.isEmpty())
        assertEquals(1, state.projectResets)
        // The project goes by the file's name, unsaved into the model's document, and is not dirty.
        assertEquals("part", state.project.name)
        assertNull(state.project.document)
        assertTrue(state.projectUpToDate)
        // set_project_filename() puts the file on top of the recent files.
        assertEquals(listOf(listOf(REFERENCE)), recent)
    }

    @Test
    fun `the Preferences' load behaviour decides how a 3MF file opens`() {
        val file = ImportedModelFile(ModelPath("/imports/p.3mf"), "p.3mf")
        fun opened(plate: PlateState, behaviour: String): Pair<FakeRepository, FakeInspector> {
            val repository = FakeRepository(plate)
            val inspector = FakeInspector()
            inspector.load = { ModelLoadOutcome.Success(listOf(LOADED), emptyList(), project = LoadedProject(listOf(ProjectPlate()))) }
            addModel(repository, ModelImportOutcome.Success(file), inspector, FakeSceneFiles(), preferences(AppConfigKeys.PROJECT_LOAD_BEHAVIOUR to behaviour))(REFERENCE)
            return repository to inspector
        }

        // Load Geometry Only: the objects join the plate, nothing is asked.
        val (_, geometry) = opened(readyState(CUBE), AppConfigKeys.LOAD_GEOMETRY_ONLY)
        assertEquals(ModelLoad.GEOMETRY, geometry.loads.single().load)
        assertFalse(geometry.loads.single().chosen)

        // Always Ask: ProjectDropDialog even over an empty plate.
        val (asked, askedInspector) = opened(readyState(), AppConfigKeys.ALWAYS_ASK)
        assertEquals(file.path, asked.state.value.projectDrop)
        assertTrue(askedInspector.loads.isEmpty())

        // Load All: the project takes the place of a plate with objects without asking.
        val (all, allInspector) = opened(readyState(CUBE), AppConfigKeys.LOAD_ALL)
        assertEquals(ModelLoad.PROJECT, allInspector.loads.single().load)
        assertNull(all.state.value.projectDrop)
    }

    @Test
    fun `Open Project goes by the load behaviour, and the file takes the plate's place however it loads`() {
        val file = ImportedModelFile(ModelPath("/imports/p.3mf"), "p.3mf")
        fun opening(behaviour: String): Triple<FakeRepository, FakeInspector, AddModelToPlateUseCase> {
            val repository = FakeRepository(readyState(CUBE))
            val inspector = FakeInspector()
            val addModel = addModel(repository, ModelImportOutcome.Success(file), inspector, FakeSceneFiles(), preferences(AppConfigKeys.PROJECT_LOAD_BEHAVIOUR to behaviour))
            addModel.openProject(REFERENCE)
            return Triple(repository, inspector, addModel)
        }

        // Ask When Relevant: load_project() opens a project without asking, over a plate with objects too.
        val (relevant, relevantInspector) = opening(AppConfigKeys.ASK_WHEN_RELEVANT)
        assertEquals(ModelLoad.PROJECT, relevantInspector.loads.single().load)
        assertNull(relevant.state.value.projectDrop)

        // Load Geometry Only: the geometry alone takes the plate's place, and the project goes by the file, saved into it.
        val (geometry, geometryInspector) = opening(AppConfigKeys.LOAD_GEOMETRY_ONLY)
        assertEquals(ModelLoad.GEOMETRY, geometryInspector.loads.single().load)
        val state = geometry.state.value
        assertFalse(state.importing)
        assertFalse(state.objects.single() is PlateObject.CalibrationCube)
        assertEquals(1, state.projectResets)
        assertEquals("p", state.project.name)
        assertEquals(REFERENCE, state.project.document)

        // Always Ask: ProjectDropDialog, whose "Import geometry only" takes the plate's place too.
        val (asked, askedInspector, askedAddModel) = opening(AppConfigKeys.ALWAYS_ASK)
        assertEquals(file.path, asked.state.value.projectDrop)
        assertTrue(askedInspector.loads.isEmpty())
        askedAddModel.openAs(ModelLoad.GEOMETRY)
        assertEquals(ModelLoad.GEOMETRY, askedInspector.loads.single().load)
        assertTrue(askedInspector.loads.single().chosen)
        assertFalse(asked.state.value.objects.single() is PlateObject.CalibrationCube)
        assertEquals(1, asked.state.value.projectResets)
    }

    @Test
    fun `a project whose objects override settings opens on the objects' settings, and its G-code warning can stay away`() {
        val strength = SettingDefinition(
            key = "sparse_infill_density",
            type = SettingType.PERCENT,
            label = "Sparse infill density",
            sidetext = "%",
            category = "Strength",
            mode = SettingsMode.SIMPLE,
            control = SettingControl.DEFAULT,
            enumValues = emptyList(),
            enumLabels = emptyList(),
            multiline = false,
            fullWidth = false,
            isCode = false,
            height = -1,
        )
        val warning = SettingsDialog(
            "modified_gcodes", DialogIcon.WARNING, listOf(OrcaText("Modified G-code")), listOf(OrcaText("modified")), false, null, null,
            checkbox = OrcaText("Don't show again"),
        )
        fun opened(settings: ModelSettings): FakeRepository {
            val ready = readyState()
            val repository = FakeRepository(
                ready.copy(settingsTabs = ready.settingsTabs + (PresetKind.PRINT to SettingsTabState(PresetKind.PRINT, SettingsTab(PresetKind.PRINT, mapOf(strength.key to strength))))),
            )
            val inspector = FakeInspector()
            inspector.load = {
                ModelLoadOutcome.Success(listOf(LOADED.copy(settings = settings)), listOf(warning), project = LoadedProject(listOf(ProjectPlate())))
            }
            addModel(repository, ModelImportOutcome.Success(ImportedModelFile(ModelPath("/imports/p.3mf"), "p.3mf")), inspector, FakeSceneFiles())
                .openProject(REFERENCE)
            return repository
        }

        // ParamsPanel::switch_to_object_if_has_object_configs(): the filament a volume prints with does not count.
        assertEquals(SettingsScope.GLOBAL, opened(ModelSettings()).state.value.settingsScope)
        val repository = opened(ModelSettings(mapOf(strength.key to "20%")))
        assertEquals(SettingsScope.OBJECT, repository.state.value.settingsScope)

        // "Don't show again" left checked sets no_warn_when_modified_gcodes.
        assertEquals(listOf(warning), repository.state.value.plateNotices)
        val preferences = preferences()
        DismissPlateNoticeUseCase(repository, preferences, scope)(checked = true)
        assertTrue(repository.state.value.plateNotices.isEmpty())
        assertEquals("true", preferences[AppConfigKeys.NO_WARN_WHEN_MODIFIED_GCODES])
    }

    @Test
    fun `a STEP file waits for StepMeshDialog, loads with its values and keeps them, and Cancel loads nothing`() {
        val file = ImportedModelFile(ModelPath("/imports/part.step"), "part.step")
        val asked = StepMeshOptions(linearDeflection = 0.003, angleDeflection = 0.5, splitCompound = false)
        val chosen = StepMeshOptions(linearDeflection = 0.01, angleDeflection = 0.25, splitCompound = true)

        val repository = FakeRepository(readyState())
        val inspector = FakeInspector().apply { stepMeshAsked = asked }
        val preferences = preferences()
        val prompt = StepMeshPrompt(inspector, preferences, repository)
        addModel(repository, ModelImportOutcome.Success(file), inspector, FakeSceneFiles(), preferences, prompt)(REFERENCE)
        // The dialog waits with the values the engine gave, and counts the file's triangles.
        assertEquals(StepMeshQuestion(file.path, asked), repository.state.value.stepMesh)
        assertEquals(1234L, kotlinx.coroutines.runBlocking { prompt.triangleCount(0.01, 0.25) })

        prompt.answer(StepMeshChoice(chosen, dontShowAgain = true))
        assertNull(repository.state.value.stepMesh)
        assertEquals(listOf(null, chosen), inspector.stepMeshes)
        assertEquals(1, repository.state.value.objects.size)
        // The dialog's OK keeps its values, and "Don't show again" turns it off.
        assertEquals("false", preferences[AppConfigKeys.ENABLE_STEP_MESH_SETTING])

        val cancelled = FakeRepository(readyState())
        val cancelledInspector = FakeInspector().apply { stepMeshAsked = asked }
        val cancelling = StepMeshPrompt(cancelledInspector, preferences(), cancelled)
        addModel(cancelled, ModelImportOutcome.Success(file), cancelledInspector, FakeSceneFiles(), preferences(), cancelling)(REFERENCE)
        cancelling.answer(null)
        assertTrue(cancelled.state.value.objects.isEmpty())
        assertFalse(cancelled.state.value.importing)
        assertTrue(cancelledInspector.stepFileReleased)
    }

    @Test
    fun `a remembered choice answers the question about an unsaved project, and ticking the box remembers one`() {
        val changed = readyState(CUBE).let { it.copy(history = PlateHistory(undo = listOf(it.snapshot()))) }
        fun lifecycle(repository: FakeRepository, preferences: AppPreferences) = ProjectLifecycleUseCase(
            repository,
            SaveProjectUseCase(FakeInspector(), { _, _, _, _, _, _, _ -> emptyList() }, FakeSceneFiles(), FakeDocuments(), repository, scope) { _, _ -> null },
            FakePresetManager(),
            NoSettingsEditor,
            PresetsApplier { _, _ -> },
            scope,
            preferences,
        )

        // "no" remembered: the new project starts without the question.
        val remembered = FakeRepository(changed)
        lifecycle(remembered, preferences(AppConfigKeys.SAVE_PROJECT_CHOISE to "no")).newProject()
        assertNull(remembered.state.value.projectPrompt)
        assertTrue(remembered.state.value.objects.isEmpty())

        // No with "Remember my choice." ticked keeps "no" for the next time.
        val asking = FakeRepository(changed)
        val preferences = preferences()
        lifecycle(asking, preferences).run {
            newProject()
            answerSaveChanges(false, remember = true)
        }
        assertEquals("no", preferences[AppConfigKeys.SAVE_PROJECT_CHOISE])
        assertTrue(asking.state.value.objects.isEmpty())
    }

    @Test
    fun `a new project keeps only the ticked preset changes, and a project that loads saves the presets without the unticked ones`() {
        val changed = readyState(CUBE).let { it.copy(history = PlateHistory(undo = listOf(it.snapshot()))) }
        fun change(id: String) = PresetChange(id, listOf(OrcaText("Quality")), listOf(OrcaText("Layer height")), listOf(OrcaText(id)), emptyList(), emptyList())
        val dirty = DirtyPreset(PresetKind.PRINT, "My process", canOverwrite = true, saveName = "", saveNameCopySuffix = false, listOf(change("layer_height"), change("wall_loops")))
        val unticked = mapOf(PresetKind.PRINT to listOf("wall_loops"))
        var keptChanges: Map<PresetKind, List<String>>? = null
        val saved = mutableListOf<Pair<String, List<String>>>()
        val presetManager = object : PresetManager by FakePresetManager() {
            override suspend fun dirtyPresets() = DirtyPresetsOutcome.Success(listOf(dirty))

            override suspend fun resetProjectPresets(kept: Map<PresetKind, List<String>>?): PresetsOutcome {
                keptChanges = kept
                return PresetsOutcome.Success(PRESETS)
            }
        }
        val editor = object : PresetSettingsEditor by NoSettingsEditor {
            override suspend fun savePreset(kind: PresetKind, name: String, detach: Boolean, saveToProject: Boolean, unticked: List<String>): PresetSettingsOutcome {
                saved += name to unticked
                return PresetSettingsOutcome.Failure("not used")
            }
        }
        fun lifecycle(repository: FakeRepository) = ProjectLifecycleUseCase(
            repository,
            SaveProjectUseCase(FakeInspector(), { _, _, _, _, _, _, _ -> emptyList() }, FakeSceneFiles(), FakeDocuments(), repository, scope) { _, _ -> null },
            presetManager,
            editor,
            PresetsApplier { _, _ -> },
            scope,
            preferences(AppConfigKeys.SAVE_PROJECT_CHOISE to "no"),
        )

        // check_and_keep_current_preset_changes(): Transfer keeps the ticked changes for the new project.
        val creating = FakeRepository(changed)
        lifecycle(creating).run {
            newProject()
            val prompt = creating.state.value.projectPrompt as ProjectPrompt.PresetChanges
            assertEquals(OrcaText("Creating a new project"), prompt.caption)
            assertTrue(prompt.transfer)
            answerPresetChanges(PresetChangesAnswer.Transfer(unticked))
        }
        assertEquals(unticked, keptChanges)
        assertTrue(creating.state.value.objects.isEmpty())

        // check_and_save_current_preset_changes(): Save reverts the unticked changes, then saves.
        val loading = FakeRepository(changed)
        var confirmed: Boolean? = null
        lifecycle(loading).run {
            scope.launch { confirmed = confirm(newProject = false) }
            val prompt = loading.state.value.projectPrompt as ProjectPrompt.PresetChanges
            assertEquals(OrcaText("Load project"), prompt.caption)
            assertFalse(prompt.transfer)
            answerPresetChanges(PresetChangesAnswer.Save(emptyMap(), unticked))
        }
        assertEquals(true, confirmed)
        assertEquals(listOf("My process" to listOf("wall_loops")), saved)
    }

    @Test
    fun `other presets star a project only once it has a file, and a change of them asks for a save`() {
        val ready = readyState(CUBE)
        val untitled = ready.copy(project = ready.projectBaseline())
        val presets = checkNotNull(untitled.presets)
        val other = untitled.copy(presets = presets.copy(selection = presets.selection.copy(process = ProfileId("other process"))))

        // ProjectDirtyStateManager::update_from_presets() compares the presets only of a project with a file.
        assertFalse(other.projectDirty)
        assertTrue(other.copy(project = other.project.copy(document = ExternalDocumentReference("content://box"))).projectDirty)
        // The colours are the project config's, which counts for any project.
        assertTrue(untitled.copy(presets = presets.copy(filamentColors = listOf("#123456"))).projectDirty)

        // put_other_changes(): the plate with objects is no longer up to date, nor is its backup.
        assertTrue(untitled.projectUpToDate)
        val changed = other.withOtherChanges()
        assertFalse(changed.projectUpToDate)
        assertTrue(changed.project.otherChangesBackup)
        // Saving takes both back (up_to_date(true, false) and up_to_date(true, true)).
        assertTrue(changed.copy(project = changed.projectBaseline()).projectUpToDate)
    }

    @Test
    fun `a saved project goes by its document's name, and Save writes that document again`() {
        val repository = FakeRepository(readyState(CUBE).copy(layerGcodes = listOf(LayerGcode(2.0, LayerGcodeType.PAUSE_PRINT))))
        val inspector = FakeInspector()
        var saved: List<LayerGcode>? = null
        inspector.saveProject = { _, _, plates -> saved = plates.single().layerGcodes; ProjectSaveOutcome.Success }
        val documents = FakeDocuments(name = "Box.3mf")
        val save = SaveProjectUseCase(inspector, { _, _, _, _, _, _, _ -> emptyList() }, FakeSceneFiles(), documents, repository, scope) { _, _ -> null }
        val document = ExternalDocumentReference("content://documents/box")

        assertTrue(save.needsDocument)
        assertTrue(repository.state.value.projectDirty)
        save(document)

        assertEquals("Box", repository.state.value.project.name)
        assertEquals(document, repository.state.value.project.document)
        // What was saved is the project now.
        assertFalse(repository.state.value.projectDirty)
        assertEquals(listOf(LayerGcode(2.0, LayerGcodeType.PAUSE_PRINT)), saved)
        assertFalse(save.needsDocument)
        save()
        assertEquals(listOf(document, document), documents.copied.map { it.second })

        // A document that cannot be written gets OrcaSlicer's message box, and the project keeps its name.
        val failing = SaveProjectUseCase(inspector, { _, _, _, _, _, _, _ -> emptyList() }, FakeSceneFiles(), FakeDocuments(succeeds = false), repository, scope) { _, _ -> null }
        failing(ExternalDocumentReference("content://documents/other"))
        assertEquals("save_project_failed", repository.state.value.plateNotices.single().id)
        assertEquals("Box", repository.state.value.project.name)
        assertEquals(document, repository.state.value.project.document)
    }

    @Test
    fun `a preset changed since the project was saved stars the project until it is saved again`() {
        val process = PresetSettings(
            kind = PresetKind.PRINT,
            preset = "process",
            label = "* process",
            dirty = true,
            savedDirty = true,
            isDefault = false,
            isSystem = true,
            hasParent = true,
            canDelete = false,
            mode = SettingsMode.SIMPLE,
            pages = emptyList(),
            activePage = "",
            settings = emptyList(),
            saveName = "process",
            saveNameCopySuffix = true,
        )
        val ready = readyState()
        val repository = FakeRepository(ready.copy(project = ready.projectBaseline()))
        assertFalse(repository.state.value.projectDirty)
        repository.update { it.copy(settingsTabs = it.settingsTabs + (PresetKind.PRINT to SettingsTabState(PresetKind.PRINT, settings = process))) }
        // GUI_App::has_unsaved_preset_changes()
        assertTrue(repository.state.value.projectDirty)

        var savedPresets = 0
        val presetManager = object : PresetManager by FakePresetManager() {
            override suspend fun updateSavedPresets() {
                savedPresets++
            }
        }
        val save = SaveProjectUseCase(
            FakeInspector(),
            { _, _, _, _, _, _, _ -> emptyList() },
            FakeSceneFiles(),
            FakeDocuments(name = "Box.3mf"),
            repository,
            scope,
            presetManager = presetManager,
        ) { _, _ -> null }
        save(ExternalDocumentReference("content://documents/box"))

        assertEquals(1, savedPresets)
        assertFalse(repository.state.value.projectDirty)
        // The preset keeps its changes; only the project has them now.
        assertTrue(repository.state.value.settingsTabs.getValue(PresetKind.PRINT).settings!!.dirty)
    }

    @Test
    fun `a sliced plate's file carries the plate's G-code and slice info, and the project keeps its name`() {
        val result = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/box.gcode"), STATISTICS, sliceInfo = ScenePath("/scene/box.slice.json"))
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        var plate: ProjectPlate? = null
        inspector.saveProject = { _, _, plates -> plate = plates.single(); ProjectSaveOutcome.Success }
        val documents = FakeDocuments()
        val save = SaveProjectUseCase(inspector, { _, _, _, _, _, _, _ -> emptyList() }, FakeSceneFiles(), documents, repository, scope) { _, _ -> null }
        val document = ExternalDocumentReference("content://documents/box")

        val exported = mutableListOf<Boolean>()
        // MainFrame::can_export_gcode(): nothing to export before the plate is sliced.
        scope.launch { exported += save.exportSliced(document, all = false) }
        repository.update { it.copy(result = result) }
        assertEquals("box.gcode.3mf", save.slicedName())
        scope.launch { exported += save.exportSliced(document, all = false) }

        assertEquals(listOf(false, true), exported)

        assertEquals(listOf(SlicedPlates.CURRENT), inspector.savedSlices)
        assertEquals(OutputPath("/gcode/box.gcode"), plate?.gcode)
        assertEquals(ScenePath("/scene/box.slice.json"), plate?.sliceInfo)
        assertEquals(document, documents.copied.single().second)
        // Silence: the project is not saved by it.
        assertNull(repository.state.value.project.document)
        assertTrue(repository.state.value.projectDirty)
    }

    @Test
    fun `a new project asks to save a changed plate first, and starts afresh unless cancelled`() {
        fun lifecycle(repository: FakeRepository, inspector: FakeInspector, documents: FakeDocuments) = ProjectLifecycleUseCase(
            repository,
            SaveProjectUseCase(inspector, { _, _, _, _, _, _, _ -> emptyList() }, FakeSceneFiles(), documents, repository, scope) { _, _ -> null },
            FakePresetManager(),
            NoSettingsEditor,
            PresetsApplier { _, _ -> },
            scope,
            preferences(),
        )
        val changed = readyState(CUBE).let { it.copy(history = PlateHistory(undo = listOf(it.snapshot()))) }

        // Cancel: the plate stays.
        val cancelled = FakeRepository(changed)
        val cancelling = lifecycle(cancelled, FakeInspector(), FakeDocuments())
        assertTrue(cancelled.state.value.projectDirty)
        cancelling.newProject()
        assertEquals(ProjectPrompt.SaveChanges, cancelled.state.value.projectPrompt)
        cancelling.answerSaveChanges(null)
        assertEquals(listOf(CUBE), cancelled.state.value.objects)
        assertNull(cancelled.state.value.projectPrompt)

        // No: a new, untitled project.
        val dropped = FakeRepository(changed)
        lifecycle(dropped, FakeInspector(), FakeDocuments()).run {
            newProject()
            answerSaveChanges(false)
        }
        val fresh = dropped.state.value
        assertTrue(fresh.objects.isEmpty())
        assertEquals(PlateHistory(), fresh.history)
        assertNull(fresh.project.name)
        assertFalse(fresh.projectDirty)

        // Yes: Save Project asks for a document, saves, and the new project follows.
        val saving = FakeRepository(changed)
        val inspector = FakeInspector()
        var saved = false
        inspector.saveProject = { _, _, _ -> saved = true; ProjectSaveOutcome.Success }
        val documents = FakeDocuments(name = "Box.3mf")
        lifecycle(saving, inspector, documents).run {
            newProject()
            answerSaveChanges(true)
            assertEquals(ProjectPrompt.SaveAs, saving.state.value.projectPrompt)
            saveTo(ExternalDocumentReference("content://documents/box"))
        }
        assertTrue(saved)
        assertEquals(1, documents.copied.size)
        assertTrue(saving.state.value.objects.isEmpty())
    }

    @Test
    fun `a question of the load waits on the plate, and the load goes on with the answer`() {
        val repository = FakeRepository(readyState(CUBE))
        val file = ImportedModelFile(ModelPath("/imports/stacked.amf"), "stacked.amf")
        val inspector = FakeInspector()
        inspector.load = { answers ->
            if ("multipart_object" in answers) {
                ModelLoadOutcome.Success(listOf(LOADED), listOf(NOTICE))
            } else {
                ModelLoadOutcome.Question(QUESTION, listOf(NOTICE))
            }
        }
        val files = FakeSceneFiles()
        val addModel = addModel(repository, ModelImportOutcome.Success(file), inspector, files)

        addModel(REFERENCE)

        val asked = repository.state.value
        assertTrue(asked.importing)
        assertEquals(QUESTION, asked.plateQuestion?.question)
        assertEquals(PlateRequest.Import(ImportFiles(file.path), ImportBatch(document = REFERENCE, displayName = "stacked.amf", namesProject = true)), asked.plateQuestion?.request)
        assertEquals(listOf(NOTICE), asked.plateNotices)
        assertEquals(listOf(CUBE), asked.objects)
        // Nothing the load wrote before it asked stays.
        assertEquals(files.importPrefixes, files.deletedImports)

        DismissPlateNoticeUseCase(repository, preferences(), scope)()
        addModel.answer(true)

        val loaded = repository.state.value
        assertEquals(mapOf("multipart_object" to true), inspector.loads.last().answers)
        assertEquals(file.path, inspector.loads.last().source)
        assertFalse(loaded.importing)
        assertNull(loaded.plateQuestion)
        assertEquals(2, loaded.objects.size)
        // The message box the first load showed does not show again.
        assertTrue(loaded.plateNotices.isEmpty())
    }

    @Test
    fun `model files picked at once load together, and objects that keep their places are split after`() {
        val repository = FakeRepository(readyState(CUBE))
        val body = ImportedModelFile(ModelPath("/imports/body.stl"), "body.stl")
        val lid = ImportedModelFile(ModelPath("/imports/lid.stl"), "lid.stl")
        val references = listOf(ExternalDocumentReference("content://body"), ExternalDocumentReference("content://lid"))
        val question = QUESTION.copy(id = "multiple_files_parts", checkbox = OrcaText("Auto-Drop"), checked = true)
        val inspector = FakeInspector()
        inspector.load = { answers ->
            if ("multiple_files_parts" in answers) {
                ModelLoadOutcome.Success(listOf(LOADED), emptyList(), splitToObjects = true)
            } else {
                ModelLoadOutcome.Question(question, emptyList())
            }
        }
        val addModel = addModel(repository, ModelImportOutcome.Success(body), inspector, FakeSceneFiles()) {
            ModelImportOutcome.Success(if (it == references.first()) body else lid)
        }

        addModel(references)

        // add_file(): one load_files() of both, which asks whether they make one object.
        val asked = inspector.loads.single()
        assertEquals(listOf(body.path, lid.path), asked.sources)
        assertTrue(asked.askMulti)
        assertEquals(question, repository.state.value.plateQuestion?.question)

        addModel.answer(yes = false, checked = false)

        assertEquals(mapOf("multiple_files_parts" to false, "multiple_files_parts#checked" to false), inspector.loads.last().answers)
        // The one object they loaded as is split into objects that keep their places.
        assertEquals(ObjectEdit.SPLIT_TO_OBJECTS_KEEPING_Z, inspector.edits.single().edit)
        // A plate without a name takes the first file's.
        assertEquals("body", repository.state.value.project.name)
    }

    @Test
    fun `a 3MF file among the files picked opens first, and the other files load after it as geometry`() {
        val repository = FakeRepository(readyState(CUBE))
        val project = ImportedModelFile(ModelPath("/imports/box.3mf"), "box.3mf")
        val lid = ImportedModelFile(ModelPath("/imports/lid.stl"), "lid.stl")
        val references = listOf(ExternalDocumentReference("content://lid"), ExternalDocumentReference("content://box"))
        val inspector = FakeInspector()
        val preferences = preferences(AppConfigKeys.PROJECT_LOAD_BEHAVIOUR to AppConfigKeys.LOAD_GEOMETRY_ONLY)
        val addModel = addModel(repository, ModelImportOutcome.Success(lid), inspector, FakeSceneFiles(), preferences) {
            ModelImportOutcome.Success(if (it == references.first()) lid else project)
        }

        addModel(references)

        assertEquals(listOf(listOf(project.path), listOf(lid.path)), inspector.loads.map { it.sources })
        assertTrue(inspector.loads.none { it.askMulti })
        assertFalse(repository.state.value.importing)
        assertEquals(3, repository.state.value.objects.size)
    }

    @Test
    fun `an edited object takes the place of the one it was, and its old meshes go`() {
        val other = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))))
        val repository = FakeRepository(readyState(CUBE, other))
        val inspector = FakeInspector()
        val files = FakeSceneFiles()

        EditPlateObjectUseCase(inspector, files, repository, scope)(CUBE.mesh, ObjectEdit.SPLIT_TO_PARTS)

        val state = repository.state.value
        assertFalse(state.editing)
        assertEquals(FakeInspector.Edit(0, ObjectEdit.SPLIT_TO_PARTS, null, emptyMap()), inspector.edits.single())
        assertEquals(listOf(LOADED.instances.single().inspection.mesh, other.mesh), state.objects.map { it.mesh })
        assertEquals(setOf(PlateInstanceId(LOADED.instances.single().inspection.mesh)), state.selectedInstances)
        // The object before the edit waits for Undo.
        assertEquals(listOf(CUBE, other), state.history.undo.single().objects)
    }

    @Test
    fun `Assemble of the selected objects puts one object at the end of the plate in their place, as one step`() {
        val other = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))))
        val third = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/third.mesh")))))
        val selected = setOf(PlateInstanceId(CUBE.mesh, 0), PlateInstanceId(third.mesh, 0))
        val repository = FakeRepository(readyState(CUBE, other, third).copy(selectedInstances = selected))
        val inspector = FakeInspector()
        inspector.editOutcome = { ModelLoadOutcome.Success(listOf(LOADED), emptyList(), appended = true) }

        EditPlateObjectUseCase(inspector, FakeSceneFiles(), repository, scope).selected(ObjectEdit.ASSEMBLE)

        val state = repository.state.value
        assertEquals(FakeInspector.Edit(-1, ObjectEdit.ASSEMBLE, null, emptyMap()), inspector.edits.single())
        assertEquals(listOf(0, 2), inspector.editedObjects)
        val assembly = LOADED.instances.single().inspection.mesh
        assertEquals(listOf(other.mesh, assembly), state.objects.map { it.mesh })
        assertEquals(setOf(PlateInstanceId(assembly)), state.selectedInstances)
        assertEquals(listOf(CUBE, other, third), state.history.undo.single().objects)
    }

    @Test
    fun `the cut gizmo cuts the object with its plane, and the halves join the end of the plate`() {
        val upper = LOADED.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/cut-0.mesh")))))
        val lower = LOADED.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/cut-1.mesh")))))
        val other = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))))
        val repository = FakeRepository(readyState(CUBE, other))
        val inspector = FakeInspector()
        inspector.editOutcome = { ModelLoadOutcome.Success(listOf(upper, lower), emptyList(), appended = true) }
        val cut = ObjectCut(instance = 0, plane = Transform3.IDENTITY, keepLower = false, flipUpper = true, placeOnCutUpper = false)

        EditPlateObjectUseCase(inspector, FakeSceneFiles(), repository, scope).cut(CUBE.mesh, cut)

        val state = repository.state.value
        assertEquals(FakeInspector.Edit(0, ObjectEdit.CUT, null, emptyMap(), cut), inspector.edits.single())
        assertEquals(listOf(other.mesh, upper.instances.single().inspection.mesh, lower.instances.single().inspection.mesh), state.objects.map { it.mesh })
        // Plater::apply_cut_object_to_model() selects the new objects; "Cut by Plane" is one step of Undo.
        assertEquals(state.objects.drop(1).map { PlateInstanceId(it.mesh) }.toSet(), state.selectedInstances)
        assertEquals(listOf(CUBE, other), state.history.undo.single().objects)
    }

    @Test
    fun `objects an edit loads anew join the end of the plate, and the edited one leaves it`() {
        val first = LOADED.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/split-0.mesh")))))
        val second = LOADED.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/split-1.mesh")))))
        val other = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))))
        val repository = FakeRepository(readyState(CUBE, other))
        val inspector = FakeInspector()
        inspector.editOutcome = { answers ->
            if ("split_auto_drop" in answers) {
                ModelLoadOutcome.Success(listOf(first, second), emptyList(), appended = true)
            } else {
                ModelLoadOutcome.Question(QUESTION.copy(id = "split_auto_drop"), emptyList())
            }
        }

        EditPlateObjectUseCase(inspector, FakeSceneFiles(), repository, scope).let { edit ->
            edit(CUBE.mesh, ObjectEdit.SPLIT_TO_OBJECTS)
            val asked = repository.state.value
            assertTrue(asked.busy)
            assertEquals(PlateRequest.Edit(CUBE.mesh, ObjectEdit.SPLIT_TO_OBJECTS), asked.plateQuestion?.request)

            AnswerPlateQuestionUseCase(
                repository,
                addModel(repository, ModelImportOutcome.Failure(ModelImportFailureCode.EMPTY_FILE, ""), inspector, FakeSceneFiles()),
                edit,
                settingsTabs(repository),
                DeletePlateObjectUseCase(repository),
                CopyToClipboardUseCase(inspector, FakeSceneFiles(), repository, RemoveObjectPartUseCase(repository), EditPlateObjectUseCase(FakeInspector(), FakeSceneFiles(), repository, scope), scope),
                InvalidateCutInfoUseCase(repository),
                CutConnectorsUseCase(repository, InvalidateCutInfoUseCase(repository)),
            )(false)
        }

        val state = repository.state.value
        assertEquals(mapOf("split_auto_drop" to false), inspector.edits.last().answers)
        assertFalse(state.busy)
        assertNull(state.plateQuestion)
        assertEquals(listOf(other.mesh, first.instances.single().inspection.mesh, second.instances.single().inspection.mesh), state.objects.map { it.mesh })
        assertEquals(2, state.selectedInstances.size)
    }

    @Test
    fun `an edit that changes nothing leaves the plate and says why`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        inspector.editOutcome = { ModelLoadOutcome.Success(emptyList(), listOf(NOTICE)) }

        EditPlateObjectUseCase(inspector, FakeSceneFiles(), repository, scope)(CUBE.mesh, ObjectEdit.SPLIT_TO_OBJECTS)

        val state = repository.state.value
        assertFalse(state.editing)
        assertEquals(listOf(CUBE), state.objects)
        assertEquals(listOf(NOTICE), state.plateNotices)
    }

    @Test
    fun `a clone pastes new objects after the plate's, selects the last paste and arranges the plate`() {
        val settings = ArrangeSettings(distance = 4.0)
        val repository = FakeRepository(readyState(CUBE).copy(arrangeSettings = settings))
        val inspector = FakeInspector()

        ClonePlateObjectsUseCase(inspector, FakeSceneFiles(), repository, placePlateObjects(inspector, repository), scope)(
            setOf(PlateInstanceId(CUBE.mesh)),
            count = 2,
            arrange = true,
        )

        val copy = inspector.copies.single()
        assertEquals(listOf(CUBE.mesh), copy.sources.map(PlacedModel::mesh))
        assertEquals(2, copy.count)
        assertEquals(CopyPlacement.PASTE, copy.placement)
        val state = repository.state.value
        assertFalse(state.busy)
        assertEquals(listOf(CUBE.mesh, ScenePath("/scene/objects/copy-0.mesh"), ScenePath("/scene/objects/copy-1.mesh")), state.objects.map { it.mesh })
        assertEquals(setOf(PlateInstanceId(ScenePath("/scene/objects/copy-1.mesh"))), state.selectedInstances)
        // The copies of the cube name their G-code as the cube does.
        assertEquals("calibration-cube-20mm", (state.objects.last() as PlateObject.ImportedModel).inputName)
        assertEquals(PlateManipulation.ArrangePlate(settings, plateSettings = ONE_PLATE), inspector.plateManipulation)
    }

    @Test
    fun `a clone of one copy copies that copy alone and leaves the plate unarranged when asked`() {
        val twoCopies = CUBE.copy(instances = listOf(PlateInstance(INSPECTION), PlateInstance(INSPECTION.copy(placement = translated(40.0, 0.0, 0.0)))))
        val repository = FakeRepository(readyState(twoCopies))
        val inspector = FakeInspector()

        ClonePlateObjectsUseCase(inspector, FakeSceneFiles(), repository, placePlateObjects(inspector, repository), scope)(
            setOf(PlateInstanceId(CUBE.mesh, 1)),
            count = 1,
            arrange = false,
        )

        assertEquals(listOf(translated(40.0, 0.0, 0.0)), inspector.copies.single().sources.single().instances.map { it.placement })
        assertNull(inspector.plateManipulation)
        assertEquals(2, repository.state.value.objects.size)
    }

    @Test
    fun `setting every copy as an object makes an object of each but the first, the last first`() {
        val copies = List(3) { PlateInstance(INSPECTION.copy(placement = translated(40.0 * it, 0.0, 0.0))) }
        val repository = FakeRepository(readyState(CUBE.copy(instances = copies)))
        val inspector = FakeInspector()

        SeparatePlateInstancesUseCase(inspector, FakeSceneFiles(), repository, scope)(CUBE.mesh, setOf(0, 1, 2))

        val copy = inspector.copies.single()
        assertEquals(CopyPlacement.KEEP, copy.placement)
        assertEquals(listOf(listOf(translated(80.0, 0.0, 0.0)), listOf(translated(40.0, 0.0, 0.0))), copy.sources.map { it.instances.map { i -> i.placement } })
        val state = repository.state.value
        assertEquals(listOf(copies.first()), state.objects.first().instances)
        assertEquals(3, state.objects.size)
        assertEquals(setOf(PlateInstanceId(CUBE.mesh)), state.selectedInstances)
    }

    @Test
    fun `setting a copy as an object takes it out of its object`() {
        val copies = List(3) { PlateInstance(INSPECTION.copy(placement = translated(40.0 * it, 0.0, 0.0))) }
        val repository = FakeRepository(readyState(CUBE.copy(instances = copies)))
        val inspector = FakeInspector()

        SeparatePlateInstancesUseCase(inspector, FakeSceneFiles(), repository, scope)(CUBE.mesh, setOf(1))

        assertEquals(listOf(translated(40.0, 0.0, 0.0)), inspector.copies.single().sources.single().instances.map { it.placement })
        val state = repository.state.value
        assertEquals(listOf(copies[0], copies[2]), state.objects.first().instances)
        assertEquals(2, state.objects.size)
    }

    @Test
    fun `setting a copy among the selected copies of its object as an object takes them together`() {
        val copies = List(3) { PlateInstance(INSPECTION.copy(placement = translated(40.0 * it, 0.0, 0.0))) }
        val selected = setOf(PlateInstanceId(CUBE.mesh, 1), PlateInstanceId(CUBE.mesh, 2))
        val repository = FakeRepository(readyState(CUBE.copy(instances = copies)).copy(selectedInstances = selected))
        val inspector = FakeInspector()
        val separate = SeparatePlateInstancesUseCase(inspector, FakeSceneFiles(), repository, scope)

        separate.overCopy(PlateInstanceId(CUBE.mesh, 2))

        assertEquals(
            listOf(listOf(translated(40.0, 0.0, 0.0), translated(80.0, 0.0, 0.0))),
            inspector.copies.single().sources.map { it.instances.map { i -> i.placement } },
        )
        assertEquals(listOf(copies[0]), repository.state.value.objects.first().instances)
        assertEquals(2, repository.state.value.objects.size)
    }

    @Test
    fun `setting a copy the selection does not hold as an object takes it alone`() {
        val copies = List(3) { PlateInstance(INSPECTION.copy(placement = translated(40.0 * it, 0.0, 0.0))) }
        val repository = FakeRepository(readyState(CUBE.copy(instances = copies)).copy(selectedInstances = setOf(PlateInstanceId(CUBE.mesh, 0))))
        val inspector = FakeInspector()

        SeparatePlateInstancesUseCase(inspector, FakeSceneFiles(), repository, scope).overCopy(PlateInstanceId(CUBE.mesh, 1))

        assertEquals(listOf(translated(40.0, 0.0, 0.0)), inspector.copies.single().sources.single().instances.map { it.placement })
    }

    @Test
    fun `an object of one copy is not set apart`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()

        SeparatePlateInstancesUseCase(inspector, FakeSceneFiles(), repository, scope)(CUBE.mesh, setOf(0))

        assertTrue(inspector.copies.isEmpty())
        assertEquals(listOf(CUBE), repository.state.value.objects)
    }

    @Test
    fun `filling the bed adds the copies the job packed onto the plate`() {
        val settings = ArrangeSettings(distance = 2.0)
        val inspector = FakeInspector(
            placedObjects = { plate ->
                plate.map { placed -> List(4) { INSPECTION.copy(mesh = placed.mesh, placement = translated(40.0 * it, 0.0, 0.0)) } }
            },
        )
        val repository = FakeRepository(readyState(CUBE).copy(arrangeSettings = settings))

        FillBedWithInstancesUseCase(repository, placePlateObjects(inspector, repository))(CUBE.mesh, 0)

        assertEquals(PlateManipulation.FillBed(CUBE.mesh, 0, settings, plateSettings = ONE_PLATE), inspector.plateManipulation)
        val instances = repository.state.value.objects.single().instances
        assertEquals(List(4) { translated(40.0 * it, 0.0, 0.0) }, instances.map { it.inspection.placement })
        assertTrue(instances.all { it.printable && it.autoDrop && !it.placing })
    }

    @Test
    fun `a part of a cut warns before it goes, and the rest of its cut is no longer cut`() {
        val cut = CutId(7, checkSum = 2)
        val plug = ObjectPart("", VolumeType.PART, ScenePath("/scene/plug.mesh"), Transform3.IDENTITY, cutInfo = CutInfo(connector = true))
        val upper = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/upper.mesh")))), cutId = cut)
        val lower = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/lower.mesh")))), cutId = cut, parts = listOf(plug))
        val repository = FakeRepository(readyState(upper, lower))
        val delete = DeletePlateObjectUseCase(repository)

        delete(upper.mesh)

        assertEquals(listOf(upper, lower), repository.state.value.objects)
        assertEquals(PlateRequest.DeleteCutObject(upper.mesh), repository.state.value.plateQuestion?.request)

        delete.answer(true)

        val left = repository.state.value.objects.single()
        assertNull(repository.state.value.plateQuestion)
        assertNull(left.cutId)
        assertFalse(left.parts.single().cutInfo.connector)
    }

    @Test
    fun `deleting several objects asks once per cut, last first, as one step of Undo, and Cancel stops there`() {
        val cut = CutId(7, checkSum = 2)
        val upper = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/upper.mesh")))), cutId = cut)
        val lower = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/lower.mesh")))), cutId = cut)
        val plain = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/plain.mesh")))))
        val repository = FakeRepository(readyState(upper, lower, plain))
        val delete = DeletePlateObjectUseCase(repository)

        delete.all(listOf(upper.mesh, lower.mesh, plain.mesh))

        // The plain object went first; the lower part asks.
        assertEquals(listOf(upper, lower), repository.state.value.objects)
        assertEquals(PlateRequest.DeleteCutObject(lower.mesh, listOf(upper.mesh), recorded = true), repository.state.value.plateQuestion?.request)
        delete.answer(true)
        // Its Delete took the cut off the upper part, which went without asking.
        assertTrue(repository.state.value.objects.isEmpty())
        assertNull(repository.state.value.plateQuestion)
        assertEquals(1, repository.state.value.history.undo.size)

        val cancelled = FakeRepository(readyState(upper, lower, plain))
        DeletePlateObjectUseCase(cancelled).apply {
            all(listOf(upper.mesh, lower.mesh, plain.mesh))
            answer(false)
        }
        assertEquals(listOf(upper, lower), cancelled.state.value.objects)
        assertEquals(1, cancelled.state.value.history.undo.size)
    }

    @Test
    fun `the cut connectors item selects them, gives them a filament, and its deletion asks before every connector of the cut goes`() {
        val cut = CutId(7, checkSum = 2)
        val plug = ObjectPart("", VolumeType.PART, ScenePath("/scene/plug.mesh"), Transform3.IDENTITY, cutInfo = CutInfo(connector = true))
        val hole = ObjectPart("", VolumeType.NEGATIVE, ScenePath("/scene/hole.mesh"), Transform3.IDENTITY, cutInfo = CutInfo(connector = true))
        val upper = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/upper.mesh")))), cutId = cut, parts = listOf(plug))
        val lower = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/lower.mesh")))), cutId = cut, parts = listOf(hole))
        val repository = FakeRepository(readyState(upper, lower))
        val connectors = CutConnectorsUseCase(repository, InvalidateCutInfoUseCase(repository))
        val copy = PlateInstanceId(upper.mesh)

        connectors.select(copy)
        assertTrue(repository.state.value.connectorsSelected)
        // Another pick ends it.
        SelectPlateObjectUseCase(repository)(copy)
        assertFalse(repository.state.value.connectorsSelected)

        SetExtruderUseCase(repository).connectors(upper.mesh, 1)
        assertEquals("1", repository.state.value.objects.first().parts.single().settings.values["extruder"])

        connectors.delete(upper.mesh)
        val question = checkNotNull(repository.state.value.plateQuestion)
        assertEquals(PlateRequest.DeleteCutConnectors(upper.mesh), question.request)
        assertEquals(OrcaText("Delete all connectors"), question.question.no)
        assertEquals(OrcaText("Cancel"), question.question.cancel)

        // "Delete all connectors": both halves lose theirs, and keep the cut.
        connectors.answer(false)
        val state = repository.state.value
        assertNull(state.plateQuestion)
        assertEquals(listOf(emptyList<ObjectPart>(), emptyList()), state.objects.map { it.parts })
        assertEquals(listOf(cut, cut), state.objects.map { it.cutId })
    }

    @Test
    fun `a load whose last object is a part of a cut with connectors tells of it, and the next load closes it`() {
        val plug = LOADED.parts.single().copy(cutInfo = CutInfo(connector = true))
        val cutPart = LOADED.copy(cutId = CutId(7, checkSum = 2), parts = listOf(plug))
        val repository = FakeRepository(readyState())
        val inspector = FakeInspector()
        inspector.load = { ModelLoadOutcome.Success(listOf(cutPart), emptyList()) }
        val file = ImportedModelFile(ModelPath("/imports/cut.3mf"), "cut.3mf")
        val preferences = preferences(AppConfigKeys.PROJECT_LOAD_BEHAVIOUR to AppConfigKeys.LOAD_GEOMETRY_ONLY)

        addModel(repository, ModelImportOutcome.Success(file), inspector, FakeSceneFiles(), preferences)(REFERENCE)
        assertEquals(1, repository.state.value.cutPartsLoaded)
        assertEquals(1, repository.state.value.cutPartsLoads)

        inspector.load = { ModelLoadOutcome.Success(listOf(LOADED), emptyList()) }
        addModel(repository, ModelImportOutcome.Success(file), inspector, FakeSceneFiles(), preferences)(REFERENCE)
        assertEquals(0, repository.state.value.cutPartsLoaded)
        assertEquals(1, repository.state.value.cutPartsLoads)
    }

    @Test
    fun `while the scale gizmo is open a part of a cut takes every part of that cut`() {
        val upper = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/upper.mesh")))), cutId = CutId(9))
        val lower = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/lower.mesh")))), cutId = CutId(9, checkSum = 2))
        val other = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/other.mesh")))))
        val selected = setOf(PlateInstanceId(other.mesh), PlateInstanceId(lower.mesh))
        val repository = FakeRepository(readyState(upper, lower, other).copy(selectedInstances = selected))
        val select = SelectPlateObjectUseCase(repository)

        // ObjectList::fix_cut_selection(): the cut's parts in place of the rest.
        select.withCutParts()
        assertEquals(setOf(PlateInstanceId(upper.mesh), PlateInstanceId(lower.mesh)), repository.state.value.selectedInstances)

        // A selection without a part of a cut stays as it is.
        select(PlateInstanceId(other.mesh))
        select.withCutParts()
        assertEquals(setOf(PlateInstanceId(other.mesh)), repository.state.value.selectedInstances)
    }

    @Test
    fun `a solid part of a cut stays until its cut info is invalidated`() {
        val cut = CutId(7)
        val part = ObjectPart("Cube", VolumeType.PART, ScenePath("/scene/part.mesh"), Transform3.IDENTITY)
        val upper = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/upper.mesh")))), cutId = cut, parts = listOf(part))
        val lower = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/lower.mesh")))), cutId = cut)
        val repository = FakeRepository(readyState(upper, lower))

        RemoveObjectPartUseCase(repository)(ObjectPartId(upper.mesh, 1))

        assertEquals(listOf(part), repository.state.value.objects.first().parts)
        assertEquals(PlateRequest.InvalidateCut(upper.mesh), repository.state.value.plateQuestion?.request)

        InvalidateCutInfoUseCase(repository).answer(true)

        assertEquals(listOf(null, null), repository.state.value.objects.map { it.cutId })
        assertTrue(repository.state.value.history.undo.isNotEmpty())
    }

    @Test
    fun `copied objects wait on the clipboard and are pasted beside them`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        val files = FakeSceneFiles()
        val copy = CopyToClipboardUseCase(
            inspector,
            files,
            repository,
            RemoveObjectPartUseCase(repository),
            EditPlateObjectUseCase(FakeInspector(), FakeSceneFiles(), repository, scope),
            scope,
        )

        copy.objects(setOf(PlateInstanceId(CUBE.mesh)))

        assertEquals(CopyPlacement.KEEP, inspector.copies.single().placement)
        val clipboard = repository.state.value.clipboard as PlateClipboard.Objects
        assertEquals(listOf(ScenePath("/scene/objects/copy-0.mesh")), clipboard.objects.map { it.mesh })
        // Copying leaves the plate and its G-code as they are.
        assertEquals(listOf(CUBE), repository.state.value.objects)

        PasteFromClipboardUseCase(inspector, files, repository, scope)()

        val paste = inspector.copies.last()
        assertEquals(CopyPlacement.PASTE, paste.placement)
        assertEquals(listOf(ScenePath("/scene/objects/copy-0.mesh")), paste.sources.map(PlacedModel::mesh))
        val state = repository.state.value
        assertEquals(2, state.objects.size)
        assertEquals(listOf(state.objects.last()).allCopies(), state.selectedInstances)
        // Copying is no step of Undo; pasting is.
        assertEquals(listOf(listOf(CUBE)), state.history.undo.map { it.objects })
    }

    @Test
    fun `cut takes the copies off the plate once the clipboard holds them`() {
        val twoCopies = CUBE.copy(instances = listOf(PlateInstance(INSPECTION), PlateInstance(INSPECTION.copy(placement = translated(40.0, 0.0, 0.0)))))
        val repository = FakeRepository(readyState(twoCopies))
        val files = FakeSceneFiles()
        val copy = CopyToClipboardUseCase(
            FakeInspector(),
            files,
            repository,
            RemoveObjectPartUseCase(repository),
            EditPlateObjectUseCase(FakeInspector(), FakeSceneFiles(), repository, scope),
            scope,
        )

        copy.objects(setOf(PlateInstanceId(CUBE.mesh, 1)), cut = true)

        assertEquals(listOf(PlateInstance(INSPECTION)), repository.state.value.objects.single().instances)

        copy.objects(setOf(PlateInstanceId(CUBE.mesh, 0)), cut = true)

        assertTrue(repository.state.value.objects.isEmpty())
        assertTrue(repository.state.value.clipboard is PlateClipboard.Objects)
    }

    @Test
    fun `cut of the object's own mesh takes it out as Delete does`() {
        val withPart = LOADED.toPlateObject("model.stl")
        val repository = FakeRepository(readyState(withPart))
        val editor = FakeInspector()
        val copy = CopyToClipboardUseCase(
            FakeInspector(),
            FakeSceneFiles(),
            repository,
            RemoveObjectPartUseCase(repository),
            EditPlateObjectUseCase(editor, FakeSceneFiles(), repository, scope),
            scope,
        )

        copy.volumes(PlateInstanceId(withPart.mesh), setOf(0), cut = true)

        assertEquals(listOf(0), (repository.state.value.clipboard as PlateClipboard.Volumes).volumes)
        assertEquals(FakeInspector.Edit(0, ObjectEdit.DELETE_VOLUME, 0, emptyMap()), editor.edits.single())
    }

    @Test
    fun `copied volumes join the object they are pasted into and are selected`() {
        val withPart = LOADED.toPlateObject("model.stl")
        val repository = FakeRepository(readyState(withPart))
        val inspector = FakeInspector()
        val files = FakeSceneFiles()
        val copy = CopyToClipboardUseCase(
            inspector,
            files,
            repository,
            RemoveObjectPartUseCase(repository),
            EditPlateObjectUseCase(FakeInspector(), FakeSceneFiles(), repository, scope),
            scope,
        )
        val target = PlateInstanceId(withPart.mesh)

        copy.volumes(target, setOf(1))
        val clipboard = repository.state.value.clipboard as PlateClipboard.Volumes
        assertEquals(listOf(1), clipboard.volumes)

        PasteFromClipboardUseCase(inspector, files, repository, scope)(target)

        val paste = inspector.pasted!!
        assertEquals(0, paste.index)
        assertEquals(0, paste.instance)
        assertEquals(listOf(1), paste.volumes)
        assertTrue(paste.sameInputFile)
        val state = repository.state.value
        assertEquals(ObjectPartId(LOADED.instances.single().inspection.mesh, 1), state.selectedPart)
        assertFalse(state.editing)
    }

    @Test
    fun `volumes are not pasted without an object to join`() {
        val repository = FakeRepository(readyState(CUBE).copy(clipboard = PlateClipboard.Volumes(CUBE, listOf(0))))
        val inspector = FakeInspector()

        PasteFromClipboardUseCase(inspector, FakeSceneFiles(), repository, scope)()

        assertNull(inspector.pasted)
        assertEquals(listOf(CUBE), repository.state.value.objects)
    }

    @Test
    fun `the calibration cube written anew keeps the name the app gives it`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        inspector.editOutcome = { ModelLoadOutcome.Success(listOf(LOADED.copy(name = "calibration-cube-20mm")), emptyList()) }

        EditPlateObjectUseCase(inspector, FakeSceneFiles(), repository, scope)(CUBE.mesh, ObjectEdit.FIX)

        val fixed = repository.state.value.objects.single() as PlateObject.ImportedModel
        // No name of its own: the app names it as the cube, and the engine keeps calling it its own way.
        assertEquals("", fixed.file.displayName)
        assertEquals("calibration-cube-20mm", fixed.inputName)
        assertEquals("", fixed.placed().name)
    }

    @Test
    fun `Fix model waits for the tools of the 3D view to close, and the errors a repair fixed stay with the volume`() {
        val repository = FakeRepository(readyState(CUBE).copy(gizmoOpen = true))
        val inspector = FakeInspector()
        val repaired = MeshErrors(edgesFixed = 3, facetsReversed = 2)
        inspector.editOutcome = { ModelLoadOutcome.Success(listOf(LOADED.copy(volume = LOADED.volume.copy(meshErrors = repaired))), emptyList()) }
        val edit = EditPlateObjectUseCase(inspector, FakeSceneFiles(), repository, scope)

        edit(CUBE.mesh, ObjectEdit.FIX)

        assertTrue(inspector.edits.isEmpty())
        assertEquals("close_gizmos", repository.state.value.plateNotices.single().id)

        repository.update { it.copy(gizmoOpen = false) }
        edit(CUBE.mesh, ObjectEdit.FIX)

        val fixed = repository.state.value.objects.single()
        assertEquals(5, fixed.meshErrors.repairedCount)
        // The engine is handed them back with the volume.
        assertEquals(repaired, fixed.placed().volume.meshErrors)
    }

    @Test
    fun `undo brings a deleted object back with its selection, and redo takes it away again`() {
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))
        val selected = setOf(PlateInstanceId(CUBE.mesh))
        val repository = FakeRepository(readyState(CUBE, other).copy(selectedInstances = selected))
        val inspector = FakeInspector()
        val history = UndoRedoPlateUseCase(repository, placePlateObjects(inspector, repository), settingsTabs(repository), scope)

        DeletePlateObjectUseCase(repository)(CUBE.mesh)
        assertTrue(repository.state.value.canUndo)
        assertFalse(repository.state.value.canRedo)

        history.undo()

        var state = repository.state.value
        assertEquals(listOf(CUBE.mesh, other.mesh), state.objects.map { it.mesh })
        assertEquals(selected, state.selectedInstances)
        assertFalse(state.canUndo)
        assertTrue(state.canRedo)
        // Plater::priv::undo_redo_to() judges the copies against the build volume again.
        assertEquals(PlateManipulation.UpdatePrintVolume, inspector.plateManipulation)

        history.redo()

        state = repository.state.value
        assertEquals(listOf(other.mesh), state.objects.map { it.mesh })
        assertTrue(state.canUndo)
        assertFalse(state.canRedo)
    }

    @Test
    fun `a variable layer height edit is one step of Undo, which brings back the profile and the bar as they were`() {
        val repository = FakeRepository(readyState(CUBE).copy(selectedInstances = setOf(PlateInstanceId(CUBE.mesh))))
        val history = UndoRedoPlateUseCase(repository, placePlateObjects(FakeInspector(), repository), settingsTabs(repository), scope)
        val layers = EditLayerHeightsUseCase(NO_LAYER_EDITOR, repository)

        layers.enable(true)
        assertTrue(repository.state.value.layerEditing)
        val profile = listOf(0.0, 0.2, 10.0, 0.1, 20.0, 0.2)
        layers.commit(CUBE.mesh, profile)
        assertEquals(profile, repository.state.value.objects.single().layerHeightProfile)
        assertTrue(repository.state.value.objects.single().hasVariableLayerHeight)
        // The same profile again is no step of Undo.
        layers.commit(CUBE.mesh, profile)
        assertEquals(1, repository.state.value.history.undo.size)

        // Closing the bar is no step either; Undo goes back to before the edit, when the bar was on.
        layers.enable(false)
        history.undo()

        val state = repository.state.value
        assertEquals(emptyList(), state.objects.single().layerHeightProfile)
        assertTrue(state.layerEditing)
    }

    @Test
    fun `the variable layer height opens on one selected object standing above the bed`() {
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))
        val repository = FakeRepository(readyState(CUBE, other))
        val layers = EditLayerHeightsUseCase(NO_LAYER_EDITOR, repository)

        // Nothing selected.
        layers.enable(true)
        assertFalse(repository.state.value.layerEditing)
        // Two objects selected.
        repository.update { it.copy(selectedInstances = setOf(PlateInstanceId(CUBE.mesh), PlateInstanceId(other.mesh))) }
        layers.enable(true)
        assertFalse(repository.state.value.layerEditing)
        // ObjectList::enable_layers_editing(): the object's mark selects it and opens the bar.
        layers.enableFor(other.mesh)
        assertEquals(setOf(PlateInstanceId(other.mesh)), repository.state.value.selectedInstances)
        assertTrue(repository.state.value.layerEditing)
        // An object sunk below the bed (max_z under SINKING_Z_THRESHOLD) has no layers to edit.
        val sunk = CUBE.withInspection(INSPECTION.copy(boxCenter = Vector3(0.0, 0.0, -11.0)))
        val sinking = FakeRepository(readyState(sunk).copy(selectedInstances = setOf(PlateInstanceId(sunk.mesh))))
        EditLayerHeightsUseCase(NO_LAYER_EDITOR, sinking).enable(true)
        assertFalse(sinking.state.value.layerEditing)
    }

    @Test
    fun `a new action after Undo drops what Undo left`() {
        val repository = FakeRepository(readyState(CUBE))
        val history = UndoRedoPlateUseCase(repository, placePlateObjects(FakeInspector(), repository), settingsTabs(repository), scope)

        RenamePlateItemUseCase(repository)(CUBE.mesh, "first")
        history.undo()
        assertTrue(repository.state.value.canRedo)

        RenamePlateItemUseCase(repository)(CUBE.mesh, "second")

        val state = repository.state.value
        assertFalse(state.canRedo)
        assertEquals(1, state.history.undo.size)
        assertEquals("second", (state.objects.single() as PlateObject.CalibrationCube).name)
    }

    @Test
    fun `the assembly view's Undo goes back over a tool's action alone, which Redo keeps one`() {
        val repository = FakeRepository(readyState(CUBE))
        val history = UndoRedoPlateUseCase(repository, placePlateObjects(FakeInspector(), repository), settingsTabs(repository), scope)
        val place = PlaceInAssemblyUseCase(repository)
        val id = PlateInstanceId(CUBE.mesh)
        fun shifted(x: Double) = Transform3(Transform3.IDENTITY.columns.toMutableList().also { it[12] = x })
        fun assemble() = repository.state.value.objects.single().instances.single().assemble

        // A gizmo's drag ("Tool-Move", an Action), then the move window's value ("Set Position", a GizmoAction).
        place(id, shifted(5.0), Manipulation.Move)
        place(id, shifted(10.0), Manipulation.Move, gizmoAction = true)

        history.undo(assemblyView = true)
        assertEquals(shifted(5.0), assemble())
        // Plater::priv::undo() stops at the Action.
        history.undo(assemblyView = true)
        assertEquals(shifted(5.0), assemble())
        assertTrue(repository.state.value.canUndo)

        history.redo()
        assertEquals(shifted(10.0), assemble())
        history.undo(assemblyView = true)
        assertEquals(shifted(5.0), assemble())
        // The 3D view undoes any action.
        history.undo()
        assertEquals(null, assemble())
    }

    @Test
    fun `judging the fit for another printer is no step of Undo, arranging is`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()

        placePlateObjects(inspector, repository)(PlateManipulation.UpdatePrintVolume)
        assertTrue(repository.state.value.history.undo.isEmpty())

        placePlateObjects(inspector, repository)(PlateManipulation.Arrange(ArrangeSettings()))
        assertEquals(1, repository.state.value.history.undo.size)
    }

    @Test
    fun `the multi-selection menu centres the selected objects as one box and sets them all at once`() {
        val moved = Transform3(INSPECTION.placement.columns.mapIndexed { index, value -> if (index == 12) 40.0 else value })
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh"), boxCenter = Vector3(40.0, 0.0, 10.0), placement = moved))
        val selected = setOf(PlateInstanceId(CUBE.mesh, 0), PlateInstanceId(other.mesh, 0))
        val repository = FakeRepository(readyState(CUBE, other).copy(plate = PLATE, selectedInstances = selected))
        val inspector = FakeInspector(placed = null)
        val delete = DeletePlateObjectUseCase(repository)
        val menu = SelectionMenuUseCase(repository, PlacePlateObjectUseCase(PlaceModelUseCase(inspector), repository, scope), delete, RemovePlateInstanceUseCase(repository, delete))

        // Selection::center(): the box spans -10..50 by -10..10, its centre (20, 0) goes over the plate's (175, 175).
        menu.center()
        assertEquals(listOf(155.0, 195.0), inspector.placements.map { it.columns[12] })
        assertEquals(listOf(175.0, 175.0), inspector.placements.map { it.columns[13] })
        assertEquals(1, repository.state.value.history.undo.size)

        menu.setPrintable(false)
        assertTrue(repository.state.value.objects.all { plateObject -> plateObject.instances.none { it.printable } })
        menu.delete()
        assertTrue(repository.state.value.objects.isEmpty())
        assertEquals(3, repository.state.value.history.undo.size)
    }

    @Test
    fun `a mixed selection deletes the picked copies and the objects picked whole, as one step of Undo`() {
        val twice = CUBE.withInstances(listOf(CUBE.instances.single(), CUBE.instances.single()))
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))
        val repository = FakeRepository(readyState(twice, other).copy(plate = PLATE, selectedInstances = setOf(PlateInstanceId(CUBE.mesh, 1), PlateInstanceId(other.mesh, 0))))
        val delete = DeletePlateObjectUseCase(repository)
        val menu = SelectionMenuUseCase(repository, PlacePlateObjectUseCase(PlaceModelUseCase(FakeInspector()), repository, scope), delete, RemovePlateInstanceUseCase(repository, delete))
        assertTrue(repository.state.value.selectsMixed())

        menu.delete()

        val state = repository.state.value
        assertEquals(listOf(CUBE.mesh), state.objects.map { it.mesh })
        assertEquals(1, state.objects.single().instances.size)
        assertEquals(1, state.history.undo.size)
    }

    @Test
    fun `a scaled copy's place in the assembly view takes its new scale and keeps its own spot`() {
        // A quarter turn about z, 30 mm along x, in the assembly view.
        val turned = Transform3(listOf(0.0, 1.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 30.0, 0.0, 0.0, 1.0))
        val assembled = CUBE.withInstance(0, CUBE.instances.single().copy(assemble = turned))
        val repository = FakeRepository(readyState(assembled))
        val doubled = Transform3(INSPECTION.placement.columns.mapIndexed { index, value -> if (index == 0 || index == 5 || index == 10) value * 2.0 else value })

        placePlateObject(FakeInspector(), repository)(PlateInstanceId(CUBE.mesh), doubled, Manipulation.Scale)

        val assemble = checkNotNull(repository.state.value.objects.single().instances.single().assemble)
        val factor = assemble.scalingFactor()
        assertEquals(2.0, factor.x, 1e-9)
        assertEquals(2.0, factor.z, 1e-9)
        assertEquals(30.0, assemble.translation.x, 1e-9)
        // The turn stays: x goes to y.
        assertEquals(2.0, assemble.columns[1], 1e-9)

        // A move leaves it as it was.
        placePlateObject(FakeInspector(), repository)(PlateInstanceId(CUBE.mesh), moved(doubled, 10.0), Manipulation.Move)
        assertEquals(assemble, repository.state.value.objects.single().instances.single().assemble)
    }

    @Test
    fun `adding a copy is one step of Undo, the placing of the copy included`() {
        val repository = FakeRepository(readyState(CUBE).copy(plate = PLATE))
        val inspector = FakeInspector()
        val place = PlacePlateObjectUseCase(PlaceModelUseCase(inspector), repository, scope)

        AddPlateInstanceUseCase(repository, place, SelectPlateObjectUseCase(repository))(CUBE.mesh)

        val state = repository.state.value
        assertEquals(2, state.objects.single().instances.size)
        assertEquals(listOf(listOf(CUBE)), state.history.undo.map { it.objects })
    }

    @Test
    fun `undo leaves the flushing volumes of the project as they are`() {
        val repository = FakeRepository(readyState(CUBE))
        val history = UndoRedoPlateUseCase(repository, placePlateObjects(FakeInspector(), repository), settingsTabs(repository), scope)

        RenamePlateItemUseCase(repository)(CUBE.mesh, "renamed")
        SetFlushVolumesUseCase(repository)(listOf(0.0, 100.0, 100.0, 0.0), listOf(1.0))
        history.undo()

        val state = repository.state.value
        assertNull((state.objects.single() as PlateObject.CalibrationCube).name)
        assertEquals("0.00,100.00,100.00,0.00", state.plateSettings.values["flush_volumes_matrix"])
    }

    @Test
    fun `a mesh goes once neither the plate, its history nor the clipboard refers to it`() {
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))
        val repository = FakeRepository(readyState(CUBE, other))
        val files = FakeSceneFiles()
        val job = scope.launch { ObjectMeshRetention(repository, files).run() }
        val history = UndoRedoPlateUseCase(repository, placePlateObjects(FakeInspector(), repository), settingsTabs(repository), scope)

        DeletePlateObjectUseCase(repository)(other.mesh)
        // Undo can still bring it back.
        assertTrue(files.deleted.isEmpty())

        history.undo()
        history.redo()
        assertTrue(files.deleted.isEmpty())

        // The history forgets the deleted object once a new action drops what follows the active state:
        // undo the deletion, then act otherwise.
        history.undo()
        RenamePlateItemUseCase(repository)(CUBE.mesh, "kept")
        assertTrue(files.deleted.isEmpty())
        repository.update { it.copy(history = PlateHistory()) }
        DeletePlateObjectUseCase(repository)(other.mesh)
        repository.update { it.copy(history = PlateHistory()) }

        assertEquals(listOf(other.mesh), files.deleted)
        job.cancel()
    }

    @Test
    fun `the undo stack lets its oldest snapshots go once its meshes outgrow the limit, but keeps the last one`() {
        val meshes = (0..3).map { ScenePath("/scene/objects/mesh-$it.mesh") }
        val snapshots = meshes.map { mesh -> readyState(CUBE.withInspection(INSPECTION.copy(mesh = mesh))).snapshot() }
        val repository = FakeRepository(readyState(CUBE).copy(history = PlateHistory(undo = snapshots)))
        val files = object : SceneFiles by FakeSceneFiles() {
            override fun sizeOf(path: ScenePath) = if (path in meshes) 100L else 0L
        }
        val job = scope.launch { UndoStackMemoryLimit(repository, files, limitBytes = 250).run() }

        // 400 bytes held, 250 allowed: the two oldest go.
        assertEquals(snapshots.drop(2), repository.state.value.history.undo)

        // However large the last snapshot to undo is, it stays.
        repository.update { it.copy(history = PlateHistory(undo = snapshots.take(1))) }
        assertEquals(snapshots.take(1), repository.state.value.history.undo)
        job.cancel()

        assertEquals(1L shl 30, UndoStackMemoryLimit.limitFor(12L shl 30))
        assertEquals(400L shl 20, UndoStackMemoryLimit.limitFor(4000L shl 20))
    }

    @Test
    fun `painting is one step of Undo once the tool closes with the object painted otherwise`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        val paint = PaintObjectUseCase(inspector, FakeSceneFiles(), repository)

        runSuspend { paint.begin(CUBE.mesh) }
        assertFalse(repository.state.value.canUndo)
        runSuspend { paint.stroke(PaintStroke(origin = Vector3(0.0, 0.0, 50.0), direction = Vector3(0.0, 0.0, -1.0), state = 2)) }
        runSuspend { paint.end() }

        val state = repository.state.value
        assertNull(state.history.beforeTool)
        val before = state.history.undo.single().objects.single()
        assertEquals(CUBE.painted, before.painted)
        assertEquals(PaintedFacets("painted"), state.objects.single().painted)
    }

    @Test
    fun `remapping filaments moves the model parts' own filaments too, a step of Undo once the tool closes`() {
        val part = ObjectPart("Cube", VolumeType.PART, ScenePath("/scene/objects/part.mesh"), INSPECTION.placement, ModelSettings(mapOf("extruder" to "2")))
        val cube = CUBE.withParts(listOf(part))
        val repository = FakeRepository(readyState(cube))
        val inspector = FakeInspector()
        inspector.ended = PaintedSurface(facets = cube.painted, partFacets = listOf(part.painted))
        val paint = PaintObjectUseCase(inspector, FakeSceneFiles(), repository)

        runSuspend { paint.begin(cube.mesh) }
        // Filament 1 becomes 3, filament 2 becomes 1.
        runSuspend { paint.remap(listOf(2, 0)) }

        assertEquals(listOf(listOf(2, 0)), inspector.remaps)
        val remapped = repository.state.value.objects.single()
        // The cube's own mesh follows the object (no filament counts as 1), which takes 3; the part's own 2 becomes 1.
        assertEquals(3, remapped.settings.extruderNumber)
        assertEquals(0, remapped.volume.settings.extruderNumber)
        assertEquals(1, remapped.parts.single().settings.extruderNumber)
        runSuspend { paint.end() }
        assertEquals(listOf(cube), repository.state.value.history.undo.map { it.objects.single() })
    }

    @Test
    fun `a painted part keeps its facets, and its paint is drawn on it`() {
        val part = ObjectPart("Cube", VolumeType.PART, ScenePath("/scene/objects/part.mesh"), INSPECTION.placement)
        val cube = CUBE.withParts(listOf(part))
        val repository = FakeRepository(readyState(cube))
        val inspector = FakeInspector()
        inspector.paintedVolume = 1
        inspector.ended = PaintedSurface(facets = cube.painted, partFacets = listOf(PaintedFacets("part painted")))
        val paint = PaintObjectUseCase(inspector, FakeSceneFiles(), repository)

        runSuspend { paint.begin(cube.mesh) }
        runSuspend { paint.stroke(PaintStroke(Vector3(0.0, 0.0, 50.0), Vector3(0.0, 0.0, -1.0), state = 2)) }
        assertEquals(listOf(1), repository.state.value.objects.single().paintedMeshes.map { it.volume })
        runSuspend { paint.end() }

        val painted = repository.state.value.objects.single()
        assertEquals(cube.painted, painted.painted)
        assertEquals(PaintedFacets("part painted"), painted.parts.single().painted)
        assertEquals(listOf(cube), repository.state.value.history.undo.map { it.objects.single() })
    }

    @Test
    fun `support painting shows its paint while it is open and leaves the colours shown once it closes`() {
        val colours = listOf(PaintedMesh(2, ScenePath("/scene/objects/colour-2.mesh")))
        val repository = FakeRepository(readyState(CUBE.withPainted(PaintedFacets("colour"), colours)))
        val inspector = FakeInspector()
        val paint = PaintObjectUseCase(inspector, FakeSceneFiles(), repository)

        runSuspend { paint.begin(CUBE.mesh, PaintKind.SUPPORTS) }
        assertEquals(PaintKind.SUPPORTS, inspector.paintKind)
        // The engine takes the paint of every kind and paints the supports' own.
        assertEquals(PaintedFacets("colour"), inspector.paintedFacets)
        runSuspend { paint.stroke(PaintStroke(Vector3(0.0, 0.0, -50.0), Vector3(0.0, 0.0, 1.0), state = PaintState.BLOCKER)) }
        assertEquals(PaintState.BLOCKER, inspector.stroke?.state)
        assertEquals(listOf(PaintKind.SUPPORTS), repository.state.value.objects.single().paintedMeshes.map { it.kind })
        runSuspend { paint.end() }

        val painted = repository.state.value.objects.single()
        assertEquals(PaintedFacets("painted"), painted.painted)
        assertEquals(colours, painted.paintedMeshes)
        assertNull(repository.state.value.history.beforeTool)
    }

    @Test
    fun `the painting tool undoes a stroke with its own stack and shows what is left`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        val paint = PaintObjectUseCase(inspector, FakeSceneFiles(), repository)

        runSuspend { paint.begin(CUBE.mesh) }
        runSuspend { paint.stroke(PaintStroke(Vector3(0.0, 0.0, 50.0), Vector3(0.0, 0.0, -1.0), state = 2, startsStroke = true)) }
        assertEquals(true, inspector.stroke?.startsStroke)
        val undone = runSuspend { paint.undo() }

        assertEquals(1, inspector.undone)
        assertTrue((undone as PaintingOutcome.Success).surface.canRedo)
        assertTrue(repository.state.value.objects.single().paintedMeshes.isEmpty())
    }

    @Test
    fun `a handy model of two files loads both as one step of Undo, selects both and arranges the plate`() {
        val repository = FakeRepository(readyState())
        val inspector = FakeInspector()
        inspector.load = {
            val mesh = ScenePath("/scene/objects/handy-${inspector.loads.size}.mesh")
            ModelLoadOutcome.Success(listOf(LOADED.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = mesh))))), emptyList())
        }

        addModel(repository, ModelImportOutcome.Failure(ModelImportFailureCode.EMPTY_FILE, ""), inspector, FakeSceneFiles()).handy(HandyModel.ORCA_CUBE)

        val state = repository.state.value
        assertEquals(
            listOf(ModelPath("/resources/handy_models/OrcaCube_v2.drc"), ModelPath("/resources/handy_models/OrcaPlug_v2.drc")),
            inspector.loads.map { it.source },
        )
        assertEquals(2, state.objects.size)
        assertEquals(state.objects.allCopies(), state.selectedInstances)
        // "Import Object" once, then "Arrange".
        assertEquals(listOf(0, 2), state.history.undo.map { it.objects.size })
        assertFalse(state.importing)
        assertEquals(PlateManipulation.ArrangePlate(state.arrangeSettings, plateSettings = ONE_PLATE), inspector.plateManipulation)
        assertEquals("OrcaCube_v2.drc", (state.objects.first() as PlateObject.ImportedModel).inputName)
    }

    @Test
    fun `a handy model's 3MF file loads its geometry alone, as load_files() with LoadModel does`() {
        val repository = FakeRepository(readyState())
        val inspector = FakeInspector()

        addModel(repository, ModelImportOutcome.Failure(ModelImportFailureCode.EMPTY_FILE, ""), inspector, FakeSceneFiles()).handy(HandyModel.ORCASLICED_COMBO)

        assertEquals(ModelPath("/resources/handy_models/OrcaSliced.3mf"), inspector.loads.first().source)
        assertTrue(inspector.loads.all { it.load == ModelLoad.GEOMETRY && !it.chosen })
        assertEquals(3, inspector.loads.size)
        assertFalse(repository.state.value.importing)
    }

    @Test
    fun `Orca String Hell suggests the top surface threshold, and Yes sets it to 0`() {
        val process = PresetSettings(
            kind = PresetKind.PRINT,
            preset = "process",
            label = "process",
            dirty = false,
            isDefault = false,
            isSystem = true,
            hasParent = true,
            canDelete = false,
            mode = SettingsMode.SIMPLE,
            pages = emptyList(),
            activePage = "",
            settings = listOf(
                SettingState("only_one_wall_top", "only_one_wall_top", "1", modified = false, system = true, enabled = true, visible = true),
                SettingState("min_width_top_surface", "min_width_top_surface", "300%", modified = false, system = true, enabled = true, visible = true),
            ),
            saveName = "process",
            saveNameCopySuffix = true,
        )
        val ready = readyState()
        val repository = FakeRepository(ready.copy(settingsTabs = ready.settingsTabs + (PresetKind.PRINT to SettingsTabState(PresetKind.PRINT, tab = SettingsTab(PresetKind.PRINT, emptyMap()), settings = process))))
        val inspector = FakeInspector()
        val editor = ChangeRecordingEditor()
        val add = addModel(repository, ModelImportOutcome.Failure(ModelImportFailureCode.EMPTY_FILE, ""), inspector, FakeSceneFiles())

        add.handy(HandyModel.ORCA_STRING_HELL)

        assertEquals(PlateRequest.TopSurfaceSuggestion, repository.state.value.plateQuestion?.request)
        assertEquals("Suggestion", repository.state.value.plateQuestion?.question?.title?.single()?.msgid)

        val tabs = PresetSettingsTabs(editor, FakePresetManager(), NO_FLUSH_UPDATES, repository, scope)
        AnswerPlateQuestionUseCase(
            repository,
            add,
            EditPlateObjectUseCase(inspector, FakeSceneFiles(), repository, scope),
            tabs,
            DeletePlateObjectUseCase(repository),
            CopyToClipboardUseCase(inspector, FakeSceneFiles(), repository, RemoveObjectPartUseCase(repository), EditPlateObjectUseCase(FakeInspector(), FakeSceneFiles(), repository, scope), scope),
            InvalidateCutInfoUseCase(repository),
            CutConnectorsUseCase(repository, InvalidateCutInfoUseCase(repository)),
        )(true)

        assertNull(repository.state.value.plateQuestion)
        assertEquals(listOf(Triple(PresetKind.PRINT, "min_width_top_surface", "0")), editor.changes)
    }

    @Test
    fun `a primitive joins the plate as an object named as the shape, selected, one step of Undo`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()

        AddPrimitiveUseCase(inspector, FakeSceneFiles(), repository, scope)("Cylinder", "Цилиндр")

        assertEquals(listOf("Cylinder" to "Цилиндр"), inspector.primitives)
        val state = repository.state.value
        assertEquals(2, state.objects.size)
        assertEquals("Цилиндр", (state.objects.last() as PlateObject.ImportedModel).inputName)
        assertEquals(listOf(state.objects.last()).allCopies(), state.selectedInstances)
        assertEquals(listOf(listOf(CUBE)), state.history.undo.map { it.objects })
        assertFalse(state.importing)
    }

    @Test
    fun `a primitive and a part take the size chosen for them, which the part keeps`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        inspector.addedPart = ModelInspectionOutcome.Success(INSPECTION)

        AddPrimitiveUseCase(inspector, FakeSceneFiles(), repository, scope)("Cube", "Cube", listOf(10.0, 20.0, 30.0))
        AddObjectPartUseCase(inspector, FakeSceneFiles(), repository, scope)(INSPECTION.mesh, "Torus", VolumeType.MODIFIER, size = listOf(15.0, 5.0))

        assertEquals(listOf(listOf(10.0, 20.0, 30.0)), inspector.primitiveSizes)
        assertEquals(listOf(listOf(15.0, 5.0)), inspector.partSizes)
        assertEquals(listOf(15.0, 5.0), repository.state.value.objects.first().parts.single().shapeSize)
    }

    @Test
    fun `the calibration cube is loaded by the engine`() {
        val repository = FakeRepository(readyState())
        val inspector = FakeInspector()

        AddCalibrationCubeToPlateUseCase(InspectModelUseCase(inspector), FakeSceneFiles(), repository, scope)()

        assertEquals(ModelSource.BuiltIn(BuiltInModel.CALIBRATION_CUBE_20_MM), inspector.inspected.single())
        assertTrue(inspector.plate.isEmpty())
        assertIsCube(repository.state.value.objects.single())
    }

    @Test
    fun `a failed import keeps the plate and reports the problem`() {
        val repository = FakeRepository(readyState(CUBE))
        val files = FakeSceneFiles()

        addModel(repository, ModelImportOutcome.Failure(ModelImportFailureCode.EMPTY_FILE, "empty"), FakeInspector(), files)(REFERENCE)

        val state = repository.state.value
        assertFalse(state.importing)
        assertEquals(listOf(CUBE), state.objects)
        assertEquals(PlateProblemKind.IMPORT_FAILED, state.problem?.kind)
        assertEquals("empty", state.problem?.detail)
        assertTrue(files.importPrefixes.isEmpty())
    }

    @Test
    fun `a model Orca cannot load keeps the plate and leaves no mesh behind`() {
        val repository = FakeRepository(readyState(CUBE))
        val file = ImportedModelFile(ModelPath("/imports/broken.stl"), "broken.stl")
        val files = FakeSceneFiles()
        val inspector = FakeInspector()
        inspector.load = { ModelLoadOutcome.Failure("no facets") }

        addModel(repository, ModelImportOutcome.Success(file), inspector, files)(REFERENCE)

        val state = repository.state.value
        assertFalse(state.importing)
        assertEquals(listOf(CUBE), state.objects)
        assertEquals("no facets", state.problem?.detail)
        assertEquals(files.importPrefixes, files.deletedImports)
    }

    @Test
    fun `nothing is loaded while the plate is busy`() {
        val repository = FakeRepository(readyState(CUBE).copy(slicing = PlateSlicing(SliceJobId("job"))))
        val inspector = FakeInspector()

        AddCalibrationCubeToPlateUseCase(InspectModelUseCase(inspector), FakeSceneFiles(), repository, scope)()

        assertTrue(inspector.inspected.isEmpty())
    }

    @Test
    fun `a started engine reports the presets it remembers and describes the plate of their printer`() {
        val repository = FakeRepository(PlateState())
        val files = FakeSceneFiles()
        val inspector = FakeInspector()

        runSuspend { startEngine(FakeEngine(), FakePresetManager(), inspector, repository, files)() }

        val state = repository.state.value
        assertEquals(EngineAvailability.READY, state.engine.availability)
        assertEquals(PRESETS, state.presets)
        assertEquals(PROFILES, state.profiles)
        assertEquals(PLATE, state.plate)
        assertEquals(listOf(PROFILES), inspector.described)
        assertTrue(files.clearedObjects)
    }

    @Test
    fun `the plate of the last run is shown while the engine starts, and described again when it is ready`() {
        val repository = FakeRepository(PlateState())
        val inspector = FakeInspector()
        val cache = FakePlateCache(CachedPlate(PROFILES.printer.value, PLATE))

        runSuspend {
            startEngine(
                FakeEngine(),
                FakePresetManager(),
                inspector,
                repository,
                cache = cache,
                onStarting = {
                    // The engine has not answered yet: the view already has a plate.
                    val starting = repository.state.value
                    assertEquals(PLATE, starting.plate)
                    assertTrue(starting.plateFromCache)
                    assertTrue(inspector.described.isEmpty())
                },
            )()
        }

        val state = repository.state.value
        assertEquals(PLATE, state.plate)
        assertFalse(state.plateFromCache)
        // The engine describes the plate of its own presets, and it is kept for the next run.
        assertEquals(listOf(PROFILES), inspector.described)
        assertEquals(PROFILES.printer.value to PLATE, cache.written)
    }

    @Test
    fun `a started engine without a printer set up leaves the plate for the Setup Wizard`() {
        val repository = FakeRepository(PlateState())
        val inspector = FakeInspector()
        val presets = FakePresetManager(presets = PresetsOutcome.Success(PRESETS.copy(setupRequired = true)))

        runSuspend { startEngine(FakeEngine(), presets, inspector, repository)() }

        val state = repository.state.value
        assertTrue(state.presets?.setupRequired == true)
        assertNull(state.profiles)
        assertNull(state.plate)
        assertTrue(inspector.described.isEmpty())
        assertFalse(state.canSlice)
    }

    @Test
    fun `an engine that cannot start is reported as unavailable`() {
        val repository = FakeRepository(PlateState())
        val engine = FakeEngine(status = EngineStatus(EngineVersion("orca"), ready = false, message = "no profiles"))

        runSuspend { startEngine(engine, FakePresetManager(), FakeInspector(), repository)() }

        val state = repository.state.value
        assertEquals(EngineAvailability.UNAVAILABLE, state.engine.availability)
        assertEquals(PlateProblemKind.ENGINE_UNAVAILABLE, state.problem?.kind)
        assertEquals("no profiles", state.problem?.detail)
        assertNull(state.presets)
        assertNull(state.plate)
    }

    @Test
    fun `the questions of a preset choice are answered in turn, and Cancel goes on for a dependent preset the new one keeps`() {
        val repository = FakeRepository(readyState(CUBE))
        val asked = mutableListOf<List<PresetChangeAnswer>>()
        val presets = object : PresetManager by FakePresetManager() {
            override suspend fun selectPreset(choice: PresetChoice, answers: List<PresetChangeAnswer>): PresetsOutcome {
                asked += answers
                // Tab::select_preset(): the process left behind, then the filament that depends on it.
                return when (answers.size) {
                    0 -> PresetsOutcome.UnsavedChanges(PRESETS, PresetKind.PRINT, emptyList(), canTransfer = true, saveName = "process", saveNameCopySuffix = false)
                    1 -> PresetsOutcome.UnsavedChanges(
                        PRESETS, PresetKind.FILAMENT, emptyList(), canTransfer = true, saveName = "filament", saveNameCopySuffix = false,
                        presetName = "filament", cancelSelects = true,
                    )
                    else -> PresetsOutcome.Success(PRESETS)
                }
            }
        }
        val select = SelectPresetUseCase(presets, platePresets(FakeInspector(), repository), NO_FLUSH_UPDATES, settingsTabs(repository), repository, scope)

        select(PresetChoice.Process(ProfileId("other process")))
        assertEquals(PresetKind.PRINT, repository.state.value.presetChange?.kind)
        // UnsavedChangesDialog's Transfer with a change left unticked: only the ticked ones move.
        select.resolve(PresetChangeAction.TRANSFER, listOf("initial_layer_print_height"))
        val transfer = PresetChangeAnswer(PresetChangeAction.TRANSFER, listOf("initial_layer_print_height"))
        val dependent = repository.state.value.presetChange
        assertEquals(PresetKind.FILAMENT, dependent?.kind)
        assertEquals(listOf(transfer), dependent?.answers)
        assertEquals("filament", dependent?.presetName)
        select.cancelPresetChange()

        assertNull(repository.state.value.presetChange)
        assertEquals(
            listOf(emptyList(), listOf(transfer), listOf(transfer, PresetChangeAnswer(PresetChangeAction.CANCEL))),
            asked,
        )
    }

    @Test
    fun `Cancel of the preset that is left behind selects nothing`() {
        val repository = FakeRepository(readyState(CUBE))
        val asked = mutableListOf<List<PresetChangeAnswer>>()
        val presets = object : PresetManager by FakePresetManager() {
            override suspend fun selectPreset(choice: PresetChoice, answers: List<PresetChangeAnswer>): PresetsOutcome {
                asked += answers
                return PresetsOutcome.UnsavedChanges(PRESETS, PresetKind.PRINT, emptyList(), canTransfer = true, saveName = "process", saveNameCopySuffix = false)
            }
        }
        val select = SelectPresetUseCase(presets, platePresets(FakeInspector(), repository), NO_FLUSH_UPDATES, settingsTabs(repository), repository, scope)

        select(PresetChoice.Process(ProfileId("other process")))
        select.cancelPresetChange()

        assertNull(repository.state.value.presetChange)
        assertEquals(listOf(emptyList<PresetChangeAnswer>()), asked)
    }

    @Test
    fun `another printer describes its plate, judges whether the objects fit, and drops the G-code`() {
        val result = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/old.gcode"), STATISTICS)
        val repository = FakeRepository(readyState(CUBE).copy(result = result))
        val inspector = FakeInspector(
            placedObjects = { plate ->
                plate.map { placed -> placed.instances.map { INSPECTION.copy(mesh = placed.mesh, placement = it.placement, fit = BuildVolumeFit.OUTSIDE) } }
            },
        )
        val presets = FakePresetManager(selected = { PresetsOutcome.Success(OTHER_PRINTER) })
        val choice = PresetChoice.PrinterModel("Other Printer")

        SelectPresetUseCase(presets, platePresets(inspector, repository), NO_FLUSH_UPDATES, settingsTabs(repository), repository, scope)(choice)

        val state = repository.state.value
        assertEquals(listOf<PresetChoice>(choice), presets.choices)
        assertEquals(OTHER_PRINTER.selection, state.profiles)
        assertFalse(state.changingPresets)
        assertNull(state.result)
        assertEquals(listOf(OTHER_PRINTER.selection), inspector.described)
        assertEquals(PlateManipulation.UpdatePrintVolume, inspector.plateManipulation)
        assertEquals(BuildVolumeFit.OUTSIDE, state.objects.single().inspection.fit)
        assertFalse(state.objects.single().placing)
    }

    @Test
    fun `another plate type drops the G-code of the plates on the project's, and a printer without a plate's own type drops it`() {
        val result = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/old.gcode"), STATISTICS)
        val types = listOf(BedTypeChoice("Cool Plate", "Smooth Cool Plate"), BedTypeChoice("Textured PEI Plate", "Textured PEI Plate"))
        val pei = PRESETS.copy(bedTypes = types, bedType = "Textured PEI Plate", bedTypeSelectable = true)
        val ownType = PartPlate(settings = ModelSettings(mapOf("curr_bed_type" to "Cool Plate")), result = result)
        val repository = FakeRepository(
            readyState(CUBE).copy(plate = PLATE, presets = pei, result = result, plates = listOf(PartPlate(), ownType), enginePlate = EnginePlate(0, 2)),
        )
        val presets = object : PresetManager by FakePresetManager() {
            override suspend fun selectBedType(value: String) = PresetsOutcome.Success(pei.copy(bedType = value))
        }

        // Plater::priv::on_select_bed_type(): the current plate prints on the
        // project's plate type, the second one on its own.
        SelectPresetUseCase(presets, platePresets(FakeInspector(), repository), NO_FLUSH_UPDATES, settingsTabs(repository), repository, scope)
            .selectBedType("Cool Plate")

        assertEquals("Cool Plate", repository.state.value.presets?.bedType)
        assertNull(repository.state.value.result)
        assertEquals(result, repository.state.value.plates[1].result)

        // PartPlateList::check_all_plate_local_bed_type(): a printer that lacks the second plate's own type.
        val other = OTHER_PRINTER.copy(bedTypes = types.drop(1), bedType = "Textured PEI Plate")
        val printers = FakePresetManager(selected = { PresetsOutcome.Success(other) })
        SelectPresetUseCase(printers, platePresets(FakeInspector(), repository), NO_FLUSH_UPDATES, settingsTabs(repository), repository, scope)(
            PresetChoice.Printer(ProfileId("other printer")),
        )

        assertNull(repository.state.value.plates[1].settings.values["curr_bed_type"])
    }

    @Test
    fun `another process keeps the plate as it is`() {
        val repository = FakeRepository(readyState(CUBE).copy(plate = PLATE))
        val inspector = FakeInspector()
        val otherProcess = PRESETS.copy(selection = PROFILES.copy(process = ProfileId("other process")))
        val presets = FakePresetManager(selected = { PresetsOutcome.Success(otherProcess) })

        SelectPresetUseCase(presets, platePresets(inspector, repository), NO_FLUSH_UPDATES, settingsTabs(repository), repository, scope)(PresetChoice.Process(ProfileId("other process")))

        assertEquals(otherProcess, repository.state.value.presets)
        assertTrue(inspector.described.isEmpty())
        assertNull(inspector.plateManipulation)
    }

    @Test
    fun `the diff dialog moves the chosen values into the right presets, and the G-code goes`() {
        val result = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/old.gcode"), STATISTICS)
        val repository = FakeRepository(readyState(CUBE).copy(plate = PLATE, result = result))
        val otherProcess = PRESETS.copy(selection = PROFILES.copy(process = ProfileId("other process")))
        val presets = FakePresetManager(selected = { PresetsOutcome.Success(otherProcess) })

        SelectPresetUseCase(presets, platePresets(FakeInspector(), repository), NO_FLUSH_UPDATES, settingsTabs(repository), repository, scope).transfer(
            listOf(
                PresetTransfer(PresetKind.PRINTER, "a printer", "a printer", emptyList()),
                PresetTransfer(PresetKind.PRINT, "other process", "a process", listOf("layer_height#0")),
            ),
        )

        // A kind with nothing chosen moves nothing (Tab::transfer_options).
        assertEquals(listOf(PresetTransfer(PresetKind.PRINT, "other process", "a process", listOf("layer_height#0"))), presets.transfers)
        val state = repository.state.value
        assertEquals(otherProcess, state.presets)
        assertFalse(state.changingPresets)
        assertNull(state.result)
    }

    @Test
    fun `a transfer the engine refuses is reported and the presets stay`() {
        val repository = FakeRepository(readyState(CUBE))
        val presets = FakePresetManager(selected = { PresetsOutcome.Failure("You can only transfer to current active profile because it has been modified.") })

        SelectPresetUseCase(presets, platePresets(FakeInspector(), repository), NO_FLUSH_UPDATES, settingsTabs(repository), repository, scope).transfer(
            listOf(PresetTransfer(PresetKind.PRINT, "a process", "other process", listOf("layer_height"))),
        )

        val state = repository.state.value
        assertEquals(PRESETS, state.presets)
        assertFalse(state.changingPresets)
        assertEquals(PlateProblemKind.PRESETS_FAILED, state.problem?.kind)
    }

    @Test
    fun `a preset the engine cannot select is reported and the selection stays`() {
        val repository = FakeRepository(readyState(CUBE))
        val presets = FakePresetManager(selected = { PresetsOutcome.Failure("Configuration incompatible") })

        SelectPresetUseCase(presets, platePresets(FakeInspector(), repository), NO_FLUSH_UPDATES, settingsTabs(repository), repository, scope)(PresetChoice.NozzleDiameter("0.6"))

        val state = repository.state.value
        assertEquals(PRESETS, state.presets)
        assertFalse(state.changingPresets)
        assertEquals(PlateProblemKind.PRESETS_FAILED, state.problem?.kind)
        assertEquals("Configuration incompatible", state.problem?.detail)
    }

    @Test
    fun `no preset is selected while the plate is busy`() {
        val repository = FakeRepository(readyState(CUBE).copy(importing = true))
        val presets = FakePresetManager()

        SelectPresetUseCase(presets, platePresets(FakeInspector(), repository), NO_FLUSH_UPDATES, settingsTabs(repository), repository, scope)(PresetChoice.Filament(ProfileId("PLA")))

        assertTrue(presets.choices.isEmpty())
        assertFalse(repository.state.value.changingPresets)
    }

    @Test
    fun `finishing the Setup Wizard installs the chosen printers and describes the plate of the one selected`() {
        val repository = FakeRepository(readyState().copy(presets = PRESETS.copy(setupRequired = true)))
        val inspector = FakeInspector()
        val presets = FakePresetManager()
        val applySetup = ApplySetupUseCase(presets, platePresets(inspector, repository), repository, scope)

        val outcome = runSuspend { applySetup(listOf("Creality K2 Plus"), listOf("Generic PLA @K2 Plus-all")) }

        assertEquals(PresetsOutcome.Success(PRESETS), outcome)
        assertEquals(listOf("Creality K2 Plus") to listOf("Generic PLA @K2 Plus-all"), presets.appliedSetup)
        assertEquals(PROFILES, repository.state.value.profiles)
        assertEquals(PLATE, repository.state.value.plate)
        assertEquals(listOf(PROFILES), inspector.described)
    }

    @Test
    fun `closing the Setup Wizard installs OrcaSlicer's default printer`() {
        val repository = FakeRepository(readyState().copy(presets = PRESETS.copy(setupRequired = true)))
        val presets = FakePresetManager()

        runSuspend { ApplySetupUseCase(presets, platePresets(FakeInspector(), repository), repository, scope).defaults() }

        assertTrue(presets.appliedDefaults)
        assertEquals(PROFILES, repository.state.value.profiles)
    }

    @Test
    fun `the height ranges of an object are added where the desktop app adds them`() {
        val repository = FakeRepository(readyState(CUBE))
        val add = AddLayerRangeUseCase(repository, RangeDefaultsEditor)

        // ObjectList::layers_editing(): the first range is 0 to 2 mm, with get_default_layer_config().
        val first = runSuspend { add(CUBE.mesh) }

        assertEquals(LayerRangeId(CUBE.mesh, 0), first)
        assertEquals(listOf(0.0 to 2.0), repository.state.value.objects.single().layerRanges.map { it.bottom to it.top })
        assertEquals(RangeDefaultsEditor.DEFAULTS, repository.state.value.objects.single().layerRanges.single().settings)

        // add_layer_range_after_current(): after the last one, 2 mm high.
        runSuspend { add(CUBE.mesh, first) }

        assertEquals(listOf(0.0 to 2.0, 2.0 to 4.0), repository.state.value.objects.single().layerRanges.map { it.bottom to it.top })

        // A range that touches the next one splits it in half.
        runSuspend { add(CUBE.mesh, LayerRangeId(CUBE.mesh, 0)) }

        assertEquals(
            listOf(0.0 to 2.0, 2.0 to 3.0, 3.0 to 4.0),
            repository.state.value.objects.single().layerRanges.map { it.bottom to it.top },
        )
    }

    @Test
    fun `a new range fills the gap up to the next one`() {
        val cube = CUBE.copy(layerRanges = listOf(LayerRange(0.0, 2.0), LayerRange(5.0, 7.0)))
        val repository = FakeRepository(readyState(cube))

        runSuspend { AddLayerRangeUseCase(repository, RangeDefaultsEditor)(cube.mesh, LayerRangeId(cube.mesh, 0)) }

        assertEquals(
            listOf(0.0 to 2.0, 2.0 to 5.0, 5.0 to 7.0),
            repository.state.value.objects.single().layerRanges.map { it.bottom to it.top },
        )
    }

    @Test
    fun `a range spans other heights as the two fields take them and keeps its settings`() {
        val settings = ModelSettings(mapOf("layer_height" to "0.1"))
        val cube = CUBE.copy(layerRanges = listOf(LayerRange(0.0, 2.0, settings), LayerRange(4.0, 6.0)))
        val repository = FakeRepository(readyState(cube).copy(selectedRange = LayerRangeId(cube.mesh, 0)))
        val edit = EditLayerRangeUseCase(repository)

        edit(LayerRangeId(cube.mesh, 0), 1.0, 3.0)

        val moved = repository.state.value.objects.single().layerRanges.first()
        assertEquals(1.0 to 3.0, moved.bottom to moved.top)
        assertEquals(settings, moved.settings)

        // A top below the bottom is refused.
        edit(LayerRangeId(cube.mesh, 0), 1.0, 0.5)
        assertEquals(1.0 to 3.0, repository.state.value.objects.single().layerRanges.first().let { it.bottom to it.top })

        // A bottom past the top lifts the top 0.5 mm above it; the ranges may overlap.
        edit(LayerRangeId(cube.mesh, 0), 4.5, 3.0)
        assertEquals(listOf(4.0 to 6.0, 4.5 to 5.0), repository.state.value.objects.single().layerRanges.map { it.bottom to it.top })
    }

    @Test
    fun `copied ranges join another object, which keeps its own range of the same heights, and copying objects forgets them`() {
        val settings = ModelSettings(mapOf("layer_height" to "0.1"))
        val cube = CUBE.copy(layerRanges = listOf(LayerRange(0.0, 2.0), LayerRange(2.0, 4.0), LayerRange(6.0, 8.0)))
        val other = CUBE.copy(
            instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))),
            layerRanges = listOf(LayerRange(0.0, 2.0, settings)),
        )
        val repository = FakeRepository(readyState(cube, other))
        val copy = CopyLayerRangesUseCase(repository)

        // copy_layers_to_clipboard(): single ranges add up; the "Layers" row takes them all.
        copy(LayerRangeId(cube.mesh, 2))
        copy(LayerRangeId(cube.mesh, 0))
        assertEquals(listOf(0.0 to 2.0, 6.0 to 8.0), repository.state.value.listClipboard?.ranges?.map { it.bottom to it.top })
        copy.all(cube.mesh)
        assertEquals(3, repository.state.value.listClipboard?.ranges?.size)

        PasteFromClipboardUseCase(FakeInspector(), FakeSceneFiles(), repository, scope)(PlateInstanceId(other.mesh))

        val state = repository.state.value
        val pasted = state.objects.last().layerRanges
        assertEquals(listOf(0.0 to 2.0, 2.0 to 4.0, 6.0 to 8.0), pasted.map { it.bottom to it.top })
        assertEquals(settings, pasted.first().settings)
        assertEquals(setOf(PlateInstanceId(other.mesh)), state.selectedInstances)
        assertTrue(state.canUndo)

        // ObjectList::copy_to_clipboard() of objects resets the list's clipboard.
        CopyToClipboardUseCase(FakeInspector(), FakeSceneFiles(), repository, RemoveObjectPartUseCase(repository), EditPlateObjectUseCase(FakeInspector(), FakeSceneFiles(), repository, scope), scope)
            .objects(setOf(PlateInstanceId(cube.mesh)))
        assertNull(repository.state.value.listClipboard)
    }

    @Test
    fun `a row dropped on another of its plate or of its kind takes its place`() {
        fun cubeWith(mesh: String) = CUBE.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/$mesh.mesh")))))
        val other = cubeWith("other")
        val third = cubeWith("third")
        val repository = FakeRepository(readyState(CUBE, other, third))
        val order = ObjectOrderUseCase(FakeInspector(), FakeSceneFiles(), repository, scope)

        // ObjectList::OnDrop() of an object: the objects between move by one.
        order.moveObject(third.mesh, CUBE.mesh)
        assertEquals(listOf(third.mesh, CUBE.mesh, other.mesh), repository.state.value.objects.map { it.mesh })
        assertEquals(setOf(PlateInstanceId(third.mesh)), repository.state.value.selectedInstances)
        assertTrue(repository.state.value.canUndo)

        // can_drop() of volumes: model parts among model parts, modifiers among modifiers.
        val part = ObjectPart(shape = "Cube", type = VolumeType.PART, mesh = ScenePath("/scene/objects/a.mesh"), placement = Transform3.IDENTITY)
        val modifier = part.copy(type = VolumeType.MODIFIER, mesh = ScenePath("/scene/objects/m.mesh"))
        val parts = listOf(part, modifier, part.copy(mesh = ScenePath("/scene/objects/b.mesh")), modifier.copy(mesh = ScenePath("/scene/objects/n.mesh")))
        val built = CUBE.copy(parts = parts)
        assertTrue(built.canMoveVolume(3, 1))
        assertTrue(built.canMoveVolume(4, 2))
        assertFalse(built.canMoveVolume(2, 3))
        assertFalse(CUBE.copy(parts = listOf(modifier)).canMoveVolume(0, 1))

        val volumes = FakeRepository(readyState(built))
        ObjectOrderUseCase(FakeInspector(), FakeSceneFiles(), volumes, scope).moveVolume(built.mesh, 3, 1)
        assertEquals(listOf("b", "a", "m", "n"), volumes.state.value.objects.single().parts.map { it.mesh.value.substringAfterLast('/').substringBefore('.') })
        assertEquals(ObjectPartId(built.mesh, 1), volumes.state.value.selectedPart)
    }

    @Test
    fun `arranging and orienting warn when every copy left is on a locked plate`() {
        val repository = FakeRepository(readyState(CUBE).copy(plates = listOf(PartPlate(locked = true))))
        val inspector = FakeInspector()
        val place = PlacePlateObjectsUseCase(PlaceModelsUseCase(inspector), repository, scope)

        // ArrangeJob::prepare_all() and OrientJob::prepare_selection(): nothing runs, a warning shows.
        place(PlateManipulation.Arrange(ArrangeSettings()))
        assertEquals(PlateProblemKind.SELECTION_LOCKED_ARRANGE, repository.state.value.problem?.kind)
        place(PlateManipulation.AutoOrient(setOf(CUBE.mesh)))
        assertEquals(PlateProblemKind.SELECTION_LOCKED_ORIENT, repository.state.value.problem?.kind)
        assertTrue(repository.state.value.objects.none(PlateObject::placing))
    }

    @Test
    fun `a removed range takes the selection with it and the G-code no longer applies`() {
        val cube = CUBE.copy(layerRanges = listOf(LayerRange(0.0, 2.0), LayerRange(2.0, 4.0)))
        val repository = FakeRepository(
            readyState(cube).copy(
                selectedRange = LayerRangeId(cube.mesh, 1),
                result = PlateSliceResult(SliceJobId("old"), listOf(cube), OutputPath("/gcode/old.gcode"), STATISTICS),
            ),
        )

        RemoveLayerRangeUseCase(repository)(LayerRangeId(cube.mesh, 1))

        assertEquals(listOf(0.0 to 2.0), repository.state.value.objects.single().layerRanges.map { it.bottom to it.top })
        assertNull(repository.state.value.selectedRange)
        assertNull(repository.state.value.result)
    }

    @Test
    fun `the height ranges of an object reach the slicer with it`() {
        val cube = CUBE.copy(layerRanges = listOf(LayerRange(0.0, 2.0, ModelSettings(mapOf("layer_height" to "0.1")))))
        val repository = FakeRepository(readyState(cube))
        val engine = FakeEngine()

        runSuspend { slicePlate(engine, repository)() }

        assertEquals(cube.layerRanges, engine.request?.objects?.single()?.layerRanges)
    }

    @Test
    fun `an object prints with the filament it is given, and its parts follow it`() {
        val cube = CUBE.copy(
            settings = ModelSettings(mapOf("extruder" to "2")),
            parts = listOf(PART, PART.copy(type = VolumeType.MODIFIER, settings = ModelSettings(mapOf("extruder" to "2")))),
        )
        val repository = FakeRepository(twoFilaments(cube).copy(result = PlateSliceResult(SliceJobId("old"), listOf(cube), OutputPath("/gcode/old.gcode"), STATISTICS)))

        SetExtruderUseCase(repository)(cube.mesh, 1)

        val printed = repository.state.value.objects.single()
        assertEquals("1", printed.settings.values["extruder"])
        // set_extruder_for_selected_items(): the parts of the model lose the
        // filament of their own, and a modifier keeps the one it was given.
        assertEquals(0, printed.parts.first().settings.extruderNumber)
        assertEquals(2, printed.parts.last().settings.extruderNumber)
        assertNull(repository.state.value.result)
    }

    @Test
    fun `a part prints with its own filament, and its default is the one of its object`() {
        val cube = CUBE.copy(settings = ModelSettings(mapOf("extruder" to "2")), parts = listOf(PART))
        val repository = FakeRepository(twoFilaments(cube))
        val set = SetExtruderUseCase(repository)
        val part = ObjectPartId(cube.mesh, 1)

        set(part, 1)

        assertEquals(1, repository.state.value.objects.single().parts.single().settings.extruderNumber)

        // "default" on a part of the model is the filament of its object.
        set(part, 0)

        assertEquals(2, repository.state.value.objects.single().parts.single().settings.extruderNumber)
    }

    @Test
    fun `the object's own mesh has a row of its own once the object has parts`() {
        val cube = CUBE.copy(settings = ModelSettings(mapOf("extruder" to "2")), parts = listOf(PART))
        val repository = FakeRepository(twoFilaments(cube))
        val own = ObjectPartId(cube.mesh, 0)

        SelectObjectPartUseCase(repository)(own)

        assertEquals(own, repository.state.value.selectedPart)
        assertEquals(cube.mesh, repository.state.value.selectedObjectPart?.mesh)

        SetExtruderUseCase(repository)(own, 1)

        assertEquals(1, repository.state.value.objects.single().volume.settings.extruderNumber)

        // set_extruder_for_selected_items(): the object's filament takes the
        // one of its own mesh away, as it does the parts'.
        SetExtruderUseCase(repository)(cube.mesh, 2)

        assertEquals(0, repository.state.value.objects.single().volume.settings.extruderNumber)
    }

    @Test
    fun `an object that is its own mesh alone lists no volume`() {
        val repository = FakeRepository(twoFilaments(CUBE))

        SelectObjectPartUseCase(repository)(ObjectPartId(CUBE.mesh, 0))

        assertNull(repository.state.value.selectedPart)
    }

    @Test
    fun `once its last part goes, the settings of the object's own mesh become the object's`() {
        val cube = CUBE.copy(
            parts = listOf(PART),
            volume = ObjectVolume(settings = ModelSettings(mapOf("extruder" to "2", "wall_loops" to "5"))),
        )
        val repository = FakeRepository(twoFilaments(cube).copy(selectedPart = ObjectPartId(cube.mesh, 0)))
        val files = FakeSceneFiles()

        RemoveObjectPartUseCase(repository)(ObjectPartId(cube.mesh, 1))

        val removed = repository.state.value.objects.single()
        assertTrue(removed.parts.isEmpty())
        // ObjectList::del_subobject_from_object()
        assertEquals(mapOf("extruder" to "2", "wall_loops" to "5"), removed.settings.values)
        assertTrue(removed.volume.settings.values.isEmpty())
        // The row it had is gone with the parts.
        assertNull(repository.state.value.selectedPart)
        // Undo can bring the part back, so its mesh stays.
        assertTrue(PART.mesh in repository.state.value.referencedMeshes())
    }

    @Test
    fun `the object's own mesh stays in the object`() {
        val cube = CUBE.copy(parts = listOf(PART))
        val repository = FakeRepository(twoFilaments(cube))

        RemoveObjectPartUseCase(repository)(ObjectPartId(cube.mesh, 0))

        assertEquals(listOf(PART), repository.state.value.objects.single().parts)
    }

    @Test
    fun `more copies are offset from the last one and the last new copy is selected`() {
        val second = PlateInstance(INSPECTION.copy(placement = moved(INSPECTION.placement, 17.5)))
        val cube = CUBE.copy(instances = CUBE.instances + second)
        val repository = FakeRepository(readyState(cube).copy(plate = PLATE))
        val inspector = FakeInspector()
        val place = placePlateObject(inspector, repository)

        AddPlateInstanceUseCase(repository, place, SelectPlateObjectUseCase(repository))(cube.mesh, 2)

        val copies = repository.state.value.objects.single().instances
        assertEquals(4, copies.size)
        // Plater::increase_instances(): 5% of the 350 mm bed, from the last copy.
        val lastX = second.inspection.placement.columns[12]
        assertEquals(listOf(lastX + 17.5, lastX + 35.0), copies.drop(2).map { it.inspection.placement.columns[12] })
        assertEquals(setOf(PlateInstanceId(cube.mesh, 3)), repository.state.value.selectedInstances)
    }

    @Test
    fun `a copy left out of the print keeps the object from getting more`() {
        val cube = CUBE.copy(instances = listOf(CUBE.instances.single().copy(printable = false)))
        val repository = FakeRepository(readyState(cube).copy(plate = PLATE))

        AddPlateInstanceUseCase(repository, placePlateObject(FakeInspector(), repository), SelectPlateObjectUseCase(repository))(cube.mesh)

        assertEquals(1, repository.state.value.objects.single().instances.size)
    }

    @Test
    fun `removing a copy takes the last one, and the number of copies is set as asked`() {
        val copies = (0 until 3).map { PlateInstance(INSPECTION.copy(placement = moved(INSPECTION.placement, 20.0 * it))) }
        val cube = CUBE.copy(instances = copies)
        val repository = FakeRepository(readyState(cube).copy(plate = PLATE))
        val files = FakeSceneFiles()
        val delete = DeletePlateObjectUseCase(repository)
        val removeLast = RemoveLastPlateInstancesUseCase(repository, delete)
        val add = AddPlateInstanceUseCase(repository, placePlateObject(FakeInspector(), repository), SelectPlateObjectUseCase(repository))
        val setNumber = SetNumberOfInstancesUseCase(repository, add, removeLast, delete)

        // Plater::decrease_instances()
        removeLast(cube.mesh)

        assertEquals(copies.take(2), repository.state.value.objects.single().instances)
        assertEquals(setOf(PlateInstanceId(cube.mesh, 1)), repository.state.value.selectedInstances)

        setNumber(cube.mesh, 5)

        assertEquals(5, repository.state.value.objects.single().instances.size)

        setNumber(cube.mesh, 1)

        assertEquals(copies.take(1), repository.state.value.objects.single().instances)

        // None keeps an object of one copy (decrease_instances() needs more than one).
        setNumber(cube.mesh, 0)

        assertEquals(copies.take(1), repository.state.value.objects.single().instances)

        // Of several copies, none takes the object off the plate.
        setNumber(cube.mesh, 3)
        setNumber(cube.mesh, 0)

        assertTrue(repository.state.value.objects.isEmpty())
    }

    @Test
    fun `an object and its volumes take the names the user enters, but not one a file name cannot hold`() {
        val file = ImportedModelFile(ModelPath("/scene/objects/a-source.mesh"), "a.step")
        val imported = PlateObject.ImportedModel(file, listOf(PlateInstance(INSPECTION)), parts = listOf(PART), inputName = "a.step")
        val repository = FakeRepository(readyState(imported))
        val rename = RenamePlateItemUseCase(repository)

        rename(imported.mesh, "bracket")
        rename(imported.mesh, "bad/name")
        rename(ObjectPartId(imported.mesh, 0), "body")
        rename(ObjectPartId(imported.mesh, 1), "insert")

        val renamed = repository.state.value.objects.single() as PlateObject.ImportedModel
        assertEquals("bracket", renamed.file.displayName)
        // The G-code is still named after the file (input_filename_base).
        assertEquals("a.step", renamed.inputName)
        assertEquals("body", renamed.volume.name)
        assertEquals("insert", renamed.parts.single().name)
    }

    @Test
    fun `the object menu manipulates a copy where it stands`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()

        placePlateObject(inspector, repository)(PlateInstanceId(CUBE.mesh), Manipulation.Mirror(Axis.X))

        assertEquals(Manipulation.Mirror(Axis.X), inspector.manipulation)
        assertEquals(CUBE.inspection.placement, inspector.placements.single())
    }

    @Test
    fun `a height range prints with its own filament and a support blocker takes none`() {
        val blocker = PART.copy(type = VolumeType.SUPPORT_BLOCKER)
        val cube = CUBE.copy(layerRanges = listOf(LayerRange(0.0, 2.0)), parts = listOf(blocker))
        val repository = FakeRepository(twoFilaments(cube))
        val set = SetExtruderUseCase(repository)

        set(LayerRangeId(cube.mesh, 0), 2)

        assertEquals(2, repository.state.value.objects.single().layerRanges.single().settings.extruderNumber)

        // The range follows the object again.
        set(LayerRangeId(cube.mesh, 0), 0)

        assertEquals(0, repository.state.value.objects.single().layerRanges.single().settings.extruderNumber)

        // Only a part of the model and a modifier print with a filament of their own.
        set(ObjectPartId(cube.mesh, 1), 2)

        assertEquals(0, repository.state.value.objects.single().parts.single().settings.extruderNumber)
    }

    @Test
    fun `a filament the plate does not have is refused`() {
        val repository = FakeRepository(twoFilaments(CUBE))

        SetExtruderUseCase(repository)(CUBE.mesh, 3)

        assertEquals(0, repository.state.value.objects.single().settings.extruderNumber)
    }

    @Test
    fun `the wipe tower dragged across the plate is kept among the plate's settings`() {
        val tower = WipeTower(shown = true, x = 165.0, y = 250.0, width = 24.0, depth = 24.0, height = 20.0)
        val repository = FakeRepository(
            twoFilaments(CUBE).copy(
                wipeTower = tower,
                result = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/old.gcode"), STATISTICS),
            ),
        )

        MoveWipeTowerUseCase(repository)(40.5, 30.25)

        // apply_wipe_tower(): the corner is written into the project.
        assertEquals("40.500", repository.state.value.plateSettings.values["wipe_tower_x"])
        assertEquals("30.250", repository.state.value.plateSettings.values["wipe_tower_y"])
        // The tower is drawn where it was dropped until the engine answers.
        assertEquals(40.5 to 30.25, repository.state.value.wipeTower?.let { it.x to it.y })
        // The print changes with the tower, so the G-code no longer applies.
        assertNull(repository.state.value.result)
    }

    @Test
    fun `a plate without a wipe tower keeps its settings`() {
        val repository = FakeRepository(twoFilaments(CUBE))

        MoveWipeTowerUseCase(repository)(40.0, 30.0)

        assertTrue(repository.state.value.plateSettings.isEmpty)
    }

    @Test
    fun `the flushing volumes the dialog submits are kept among the plate's settings`() {
        val repository = FakeRepository(
            twoFilaments(CUBE).copy(
                result = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/old.gcode"), STATISTICS),
            ),
        )

        SetFlushVolumesUseCase(repository)(listOf(0.0, 280.0, 140.0, 0.0), listOf(1.0))

        // The project keeps the matrix the way OrcaSlicer writes a vector.
        val settings = repository.state.value.plateSettings.values
        assertEquals("0.00,280.00,140.00,0.00", settings["flush_volumes_matrix"])
        assertEquals("1.00", settings["flush_multiplier"])
        // The print changes with them, so the G-code no longer applies.
        assertNull(repository.state.value.result)
    }

    @Test
    fun `the flushing volumes are described for the plate as it stands`() {
        val inspector = FakeInspector()
        val repository = FakeRepository(twoFilaments(CUBE).copy(plateSettings = ModelSettings(mapOf("flush_multiplier" to "2"))))

        val outcome = runSuspend { DescribeFlushVolumesUseCase(inspector, repository)() }

        assertTrue(outcome is FlushVolumesOutcome.Success)
        assertEquals(listOf(CUBE.placed()), inspector.flushPlate)
        assertEquals("2", inspector.flushSettings?.values?.get("flush_multiplier"))
    }

    @Test
    fun `painting an object keeps its colours and drops the G-code`() {
        val inspector = FakeInspector()
        val sceneFiles = FakeSceneFiles()
        val repository = FakeRepository(
            twoFilaments(CUBE).copy(
                result = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/old.gcode"), STATISTICS),
            ),
        )
        val paint = PaintObjectUseCase(inspector, sceneFiles, repository)

        val opened = runSuspend { paint.begin(CUBE.mesh) }

        assertTrue(opened is PaintingOutcome.Success)
        // The object is opened with the facets it already carries, and the
        // painted triangles are shown as meshes at once.
        assertEquals(CUBE.painted, inspector.paintedFacets)
        assertEquals(listOf(PaintedMesh(2, ScenePath("/scene/objects/painted-2.mesh"))), repository.state.value.objects.single().paintedMeshes)

        val stroke = PaintStroke(origin = Vector3(0.0, 0.0, 50.0), direction = Vector3(0.0, 0.0, -1.0), state = 2)
        runSuspend { paint.stroke(stroke) }

        assertEquals(stroke, inspector.stroke)

        runSuspend { paint.end() }

        // The painted facets stay with the object, so the slicer prints them.
        assertEquals(PaintedFacets("painted"), repository.state.value.objects.single().painted)
        assertNull(repository.state.value.result)
    }

    @Test
    fun `a stroke without an open painting tool is refused`() {
        val repository = FakeRepository(twoFilaments(CUBE))
        val paint = PaintObjectUseCase(FakeInspector(), FakeSceneFiles(), repository)

        val outcome = runSuspend { paint.stroke(PaintStroke(Vector3(0.0, 0.0, 0.0), Vector3(0.0, 0.0, -1.0), state = 1)) }

        assertTrue(outcome is PaintingOutcome.Failure)
    }

    @Test
    fun `a new wipe tower is kept where the plate shows it, so the slicer builds it there`() {
        val tower = WipeTower(shown = true, x = 165.0, y = 250.0, width = 24.0, depth = 24.0, height = 20.0, filaments = listOf(1, 2))
        val inspector = FakeInspector(tower = tower)
        val repository = FakeRepository(twoFilaments(CUBE))

        WipeTowerUpdates(inspector, repository, scope).start()

        // set_default_wipe_tower_pos_for_plate(): the position goes into the project.
        assertEquals(tower, repository.state.value.wipeTower)
        assertEquals("165.000", repository.state.value.plateSettings.values["wipe_tower_x"])
        assertEquals("250.000", repository.state.value.plateSettings.values["wipe_tower_y"])
    }

    @Test
    fun `a wipe tower the user placed keeps its place`() {
        val tower = WipeTower(shown = true, x = 165.0, y = 250.0, width = 24.0, depth = 24.0, height = 20.0, filaments = listOf(1, 2))
        val placed = ModelSettings(mapOf("wipe_tower_x" to "40.000", "wipe_tower_y" to "30.000"))
        val repository = FakeRepository(twoFilaments(CUBE).copy(plateSettings = placed))

        WipeTowerUpdates(FakeInspector(tower = tower), repository, scope).start()

        assertEquals(placed, repository.state.value.plateSettings)
    }

    @Test
    fun `an imported configuration reaches the engine and the presets follow it`() {
        val repository = FakeRepository(readyState())
        val presets = FakePresetManager()
        val files = FakeConfigFiles(copied = "/configs/process.json")
        val editor = RecordingSettingsEditor(imported = ConfigTransferOutcome.Success(listOf("Orcinus process")))

        val outcome = runSuspend {
            ImportConfigUseCase(editor, presets, files, platePresets(FakeInspector(), repository))(listOf(REFERENCE))
        }

        assertEquals(ConfigTransferOutcome.Success(listOf("Orcinus process")), outcome)
        assertEquals(listOf("/configs/process.json"), editor.importedPaths)
        // The installed presets changed, so the plate was brought to them.
        assertEquals(PRESETS, repository.state.value.presets)
    }

    @Test
    fun `an import that met a preset of the same name comes back with it and runs again with the answer`() {
        val repository = FakeRepository(readyState())
        val files = FakeConfigFiles(copied = "/configs/process.json")
        val editor = RecordingSettingsEditor(imported = ConfigTransferOutcome.Overwrite("Orcinus process", emptyList()))
        val importConfig = ImportConfigUseCase(editor, FakePresetManager(), files, platePresets(FakeInspector(), repository))

        val asked = runSuspend { importConfig(listOf(REFERENCE)) }

        assertEquals(ConfigTransferOutcome.Overwrite("Orcinus process", emptyList()), asked)

        val answers = mapOf("Orcinus process" to ConfigOverwriteAnswer.YES)
        runSuspend { importConfig(listOf(REFERENCE), answers) }

        assertEquals(answers, editor.importedAnswers)
    }

    @Test
    fun `a document that cannot be read is reported and nothing is imported`() {
        val files = FakeConfigFiles(copied = null)
        val editor = RecordingSettingsEditor()

        val outcome = runSuspend {
            ImportConfigUseCase(editor, FakePresetManager(), files, platePresets(FakeInspector(), FakeRepository(readyState())))(listOf(REFERENCE))
        }

        assertTrue(outcome is ConfigTransferOutcome.Failure)
        assertTrue(editor.importedPaths.isEmpty())
    }

    @Test
    fun `an export writes the engine's files into the folder the user picked`() {
        val files = FakeConfigFiles(copied = null, written = 2)
        val editor = RecordingSettingsEditor(exported = ConfigTransferOutcome.Success(listOf("/configs/a.json", "/configs/b.json")))

        val outcome = runSuspend {
            ExportConfigUseCase(editor, files)(ConfigExportKind.PRINTER_BUNDLE, listOf("a printer"), REFERENCE)
        }

        assertEquals(ConfigTransferOutcome.Success(listOf("/configs/a.json", "/configs/b.json")), outcome)
        assertEquals("/configs", editor.exportedDirectory)
        assertEquals(ConfigExportKind.PRINTER_BUNDLE to listOf("a printer"), editor.exportedNames)
        assertEquals(listOf("/configs/a.json", "/configs/b.json") to REFERENCE, files.copiedOut)
    }

    @Test
    fun `an export that could not write every file says so`() {
        val files = FakeConfigFiles(copied = null, written = 1)
        val editor = RecordingSettingsEditor(exported = ConfigTransferOutcome.Success(listOf("/configs/a.json", "/configs/b.json")))

        val outcome = runSuspend {
            ExportConfigUseCase(editor, files)(ConfigExportKind.PRINTER_BUNDLE, listOf("a printer"), REFERENCE)
        }

        assertTrue(outcome is ConfigTransferOutcome.Failure)
    }

    private fun startEngine(
        engine: FakeEngine,
        presets: FakePresetManager,
        inspector: FakeInspector,
        repository: FakeRepository,
        files: FakeSceneFiles = FakeSceneFiles(),
        cache: PlateCache = NoPlateCache,
        onStarting: () -> Unit = {},
    ) = StartEngineUseCase(
        GetEngineStatusUseCase(engine),
        object : PresetManager by presets {
            override suspend fun presets(): PresetsOutcome {
                onStarting()
                return presets.presets()
            }
        },
        platePresets(inspector, repository, files, cache),
        files,
        cache,
        repository,
        preferences(),
    )

    /** An app configuration with AppConfig::set_defaults()'s values the app reads, and [values] over them. */
    private class FakeAppConfig(values: Map<String, String>) : AppConfigStore {
        val values = mutableMapOf(AppConfigKeys.PROJECT_LOAD_BEHAVIOUR to AppConfigKeys.ASK_WHEN_RELEVANT) + values

        override suspend fun appConfigValues(keys: List<String>, section: String) = AppConfigOutcome.Success(keys.associateWith { values[it].orEmpty() })

        override suspend fun setAppConfigValue(key: String, value: String, section: String) = AppConfigOutcome.Success(mapOf(key to value))
    }

    /** The Preferences as the engine reports them once it has started. */
    private fun preferences(vararg values: Pair<String, String>) =
        AppPreferences(FakeAppConfig(values.toMap())).also { kotlinx.coroutines.runBlocking { it.load() } }

    private fun settingsTabs(repository: PlateRepository) = PresetSettingsTabs(NoSettingsEditor, FakePresetManager(), NO_FLUSH_UPDATES, repository, scope)

    private fun platePresets(
        inspector: FakeInspector,
        repository: FakeRepository,
        files: FakeSceneFiles = FakeSceneFiles(),
        cache: PlateCache = NoPlateCache,
    ) =
        PlatePresets(
            inspector,
            files,
            cache,
            repository,
            placePlateObjects(inspector, repository),
            PresetSettingsTabs(NoSettingsEditor, FakePresetManager(), NO_FLUSH_UPDATES, repository, scope),
        )

    /** "Auto slice after changes" on, with [delay] seconds. */
    private fun autoSlice(engine: FakeEngine, repository: PlateRepository, delay: String) = AutoSliceUseCase(
        preferences(AppConfigKeys.AUTO_SLICE_AFTER_CHANGE to "true", AppConfigKeys.AUTO_SLICE_CHANGE_DELAY_SECONDS to delay),
        slicePlate(engine, repository),
        CancelPlateSlicingUseCase(CancelSliceUseCase(engine), repository, scope),
        repository,
        scope,
    )

    private fun slicePlate(
        engine: FakeEngine,
        repository: PlateRepository,
        files: FakeSceneFiles = FakeSceneFiles(),
        thumbnails: PlateThumbnailRenderer = PlateThumbnailRenderer { _, _, _, _, _, _, _ -> emptyList() },
    ) = SlicePlateUseCase(
        sliceModel = SliceModelUseCase(engine),
        renderThumbnails = RenderThumbnailsUseCase(engine, thumbnails, files),
        outputs = GcodeOutputs { OutputPath("/gcode/$it.gcode") },
        sceneFiles = files,
        repository = repository,
        applicationScope = scope,
    )

    private fun addModel(
        repository: PlateRepository,
        imported: ModelImportOutcome,
        inspector: FakeInspector,
        files: FakeSceneFiles,
        preferences: AppPreferences = preferences(),
        stepMeshPrompt: StepMeshPrompt = StepMeshPrompt(inspector, preferences, repository),
        recentProjects: RecentProjects? = null,
        platePresets: PresetsApplier = PresetsApplier { _, _ -> },
        /** The file of every document picked; [imported] for all by default. */
        importedBy: ((ExternalDocumentReference) -> ModelImportOutcome)? = null,
    ) =
        AddModelToPlateUseCase(
            importModel = ImportModelUseCase(object : ModelFileImporter {
                override suspend fun importModel(reference: ExternalDocumentReference) = importedBy?.invoke(reference) ?: imported
            }),
            inspector = inspector,
            sceneFiles = files,
            repository = repository,
            placePlateObjects = PlacePlateObjectsUseCase(PlaceModelsUseCase(inspector), repository, scope),
            presetManager = FakePresetManager(),
            platePresets = platePresets,
            confirmClose = ProjectCloseConfirmation { true },
            applicationScope = scope,
            preferences = preferences,
            stepMeshPrompt = stepMeshPrompt,
            editPlateObject = EditPlateObjectUseCase(inspector, files, repository, scope),
            recentProjects = recentProjects,
        )

    private fun assertIsCube(plateObject: PlateObject?) {
        assertTrue(plateObject is PlateObject.CalibrationCube, "Expected the calibration cube, got $plateObject")
    }

    private fun placePlateObject(inspector: FakeInspector, repository: FakeRepository) =
        PlacePlateObjectUseCase(PlaceModelUseCase(inspector), repository, scope)

    private fun placePlateObjects(inspector: FakeInspector, repository: FakeRepository) =
        PlacePlateObjectsUseCase(PlaceModelsUseCase(inspector), repository, scope)

    private fun translated(x: Double, y: Double, z: Double) =
        Transform3(INSPECTION.placement.columns.toMutableList().also { it[12] = x; it[13] = y; it[14] = z })

    /** [placement] shifted along X. */
    private fun moved(placement: Transform3, x: Double) =
        Transform3(placement.columns.mapIndexed { index, value -> if (index == 12) value + x else value })

    private fun readyState(vararg objects: PlateObject) = PlateState(
        presets = PRESETS,
        engine = EngineState(EngineAvailability.READY, EngineVersion("orca")),
        objects = objects.toList(),
    )

    /** The copies judged against the plate at [index]: inside it when [onPlate] puts their object there. */
    private fun PlateState.judgedOn(index: Int, onPlate: Map<ScenePath, Int>) = copy(
        objects = objects.map { plateObject ->
            val fit = if (onPlate[plateObject.mesh] == index) BuildVolumeFit.INSIDE else BuildVolumeFit.OUTSIDE
            plateObject.withInstances(plateObject.instances.map { it.copy(inspection = it.inspection.copy(fit = fit)) })
        },
    )

    /** A plate whose printer prints with two filaments. */
    private fun twoFilaments(vararg objects: PlateObject) = readyState(*objects).copy(presets = TWO_FILAMENTS)

    @Test
    fun `the flushing volumes the engine worked out again are kept with the plate, and an unchanged project is left alone`() {
        val repository = FakeRepository(
            twoFilaments(CUBE).copy(result = PlateSliceResult(SliceJobId("old"), listOf(CUBE), OutputPath("/gcode/old.gcode"), STATISTICS)),
        )
        val inspector = FakeInspector()
        inspector.flushUpdateOutcome = FlushVolumesOutcome.Success(
            FlushVolumes(filaments = 2, matrix = listOf(0.0, 575.0, 352.0, 0.0), multipliers = listOf(0.3)),
            updated = true,
        )

        runSuspend { UpdateFlushVolumesUseCase(inspector, repository).update(FlushVolumesChange.COLOR_CHANGED, 1) }

        assertEquals(FlushVolumesChange.COLOR_CHANGED to 1, inspector.flushUpdate)
        val settings = repository.state.value.plateSettings.values
        assertEquals("0.00,575.00,352.00,0.00", settings["flush_volumes_matrix"])
        assertEquals("0.30", settings["flush_multiplier"])
        // The print changes with them.
        assertNull(repository.state.value.result)

        inspector.flushUpdateOutcome = FlushVolumesOutcome.Success(FlushVolumes(filaments = 2, matrix = listOf(0.0, 1.0, 1.0, 0.0)), updated = false)
        runSuspend { UpdateFlushVolumesUseCase(inspector, repository).update(FlushVolumesChange.FILAMENT_CHANGED, 0) }

        assertEquals("0.00,575.00,352.00,0.00", repository.state.value.plateSettings.values["flush_volumes_matrix"])
    }

    @Test
    fun `another printer works every filament's flushing volumes out again`() {
        val repository = FakeRepository(readyState(CUBE))
        val presets = FakePresetManager(selected = { PresetsOutcome.Success(PRESETS.copy(selection = PROFILES.copy(printer = ProfileId("other printer")))) })
        var updated: Pair<FlushVolumesChange, Int>? = null
        val flush = FlushVolumesUpdater { change, index -> updated = change to index }

        SelectPresetUseCase(presets, platePresets(FakeInspector(), repository), flush, settingsTabs(repository), repository, scope)(
            PresetChoice.Printer(ProfileId("other printer")),
        )

        assertEquals(FlushVolumesChange.PRINTER_CHANGED to -1, updated)
    }

    @Test
    fun `export as one STL writes the object into the document picked, then deletes what the engine wrote`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        val files = FakeSceneFiles()
        val documents = FakeDocuments()

        val exported = runSuspend { ExportObjectMeshUseCase(inspector, files, documents, repository)(CUBE.mesh, MeshFormat.STL, REFERENCE) }

        assertTrue(exported)
        val written = ScenePath("/scene/objects/import-0-export.stl")
        assertEquals(listOf(Triple(0, MeshFormat.STL, written)), inspector.exports)
        assertEquals(listOf(written.value to REFERENCE), documents.copied)
        assertEquals(files.importPrefixes, files.deletedImports)
        assertNull(repository.state.value.problem)
        // Nothing on the plate changes, so there is nothing to undo.
        assertTrue(repository.state.value.history.undo.isEmpty())
    }

    @Test
    fun `an export of the positive parts alone says so, and one that cannot be written fails`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        inspector.export = MeshExportOutcome.Success("negative parts left in")

        runSuspend { ExportObjectMeshUseCase(inspector, FakeSceneFiles(), FakeDocuments(), repository)(CUBE.mesh, MeshFormat.DRC, REFERENCE) }

        assertEquals(PlateProblemKind.EXPORT_WITHOUT_NEGATIVE_VOLUMES, repository.state.value.problem?.kind)

        val failed = runSuspend { ExportObjectMeshUseCase(inspector, FakeSceneFiles(), FakeDocuments(succeeds = false), repository)(CUBE.mesh, MeshFormat.DRC, REFERENCE) }

        assertFalse(failed)
        assertEquals(PlateProblemKind.EXPORT_FAILED, repository.state.value.problem?.kind)
    }

    @Test
    fun `replace 3D file puts the object the engine wrote in place of the old one, selected, as one step of Undo`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        val file = ImportedModelFile(ModelPath("/imports/new.stl"), "new.stl")
        val replace = ReplaceObjectVolumeUseCase(
            ImportModelUseCase(object : ModelFileImporter {
                override suspend fun importModel(reference: ExternalDocumentReference) = ModelImportOutcome.Success(file)
            }),
            inspector,
            FakeSceneFiles(),
            repository,
            scope,
            StepMeshPrompt(inspector, preferences(), repository),
        )

        replace(PlateInstanceId(CUBE.mesh), 0, REFERENCE)

        assertEquals(listOf(FakeInspector.Replacement(0, 0, file.path)), inspector.replacements)
        val state = repository.state.value
        assertFalse(state.editing)
        assertEquals(1, state.objects.size)
        val replaced = state.objects.single()
        assertEquals(LOADED.instances.single().inspection.mesh, replaced.mesh)
        assertEquals(setOf(PlateInstanceId(replaced.mesh)), state.selectedInstances)
        assertEquals(listOf(listOf(CUBE)), state.history.undo.map { it.objects })
    }

    @Test
    fun `Load adds a volume per file into the object the engine wrote before, keeping them when a file fails, as one step of Undo`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        inspector.volumeLoads += ModelLoadOutcome.Success(listOf(LOADED), emptyList(), selectedVolume = 1)
        inspector.volumeLoads += ModelLoadOutcome.Failure("broken")
        val files = listOf(ImportedModelFile(ModelPath("/imports/a.stl"), "a.stl"), ImportedModelFile(ModelPath("/imports/b.stl"), "b.stl"))
        val documents = listOf(ExternalDocumentReference("content://a"), ExternalDocumentReference("content://b"))
        val load = LoadObjectVolumesUseCase(
            ImportModelUseCase(object : ModelFileImporter {
                override suspend fun importModel(reference: ExternalDocumentReference) = ModelImportOutcome.Success(files[documents.indexOf(reference)])
            }),
            inspector,
            FakeSceneFiles(),
            StepMeshPrompt(inspector, preferences(), repository),
            repository,
            scope,
        )

        load(CUBE.mesh, VolumeType.MODIFIER, documents)

        // Each file named after itself, the second into the object the first made.
        assertEquals(listOf("a.stl", "b.stl"), inspector.loadedVolumes.map { it.name })
        assertEquals(listOf(VolumeType.MODIFIER, VolumeType.MODIFIER), inspector.loadedVolumes.map { it.type })
        assertEquals(LOADED.instances.single().inspection.mesh, inspector.loadedVolumes[1].plate.single().mesh)
        val state = repository.state.value
        assertFalse(state.editing)
        val loaded = state.objects.single()
        assertEquals(LOADED.instances.single().inspection.mesh, loaded.mesh)
        // The new volume is selected; the file that failed says why.
        assertEquals(ObjectPartId(loaded.mesh, 1), state.selectedPart)
        assertEquals(PlateProblemKind.IMPORT_FAILED, state.problem?.kind)
        assertEquals(listOf(listOf(CUBE)), state.history.undo.map { it.objects })
    }

    @Test
    fun `Reload from disk reads the document a volume's copy came from again, or the file the user picks for it`() {
        val copy = "/files/imports/a-0/part.stl"
        val model = PlateObject.ImportedModel(
            ImportedModelFile(ModelPath(copy), "part.stl"),
            listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/part.mesh")))),
            volume = ObjectVolume(inputFile = copy),
        )
        val document = ExternalDocumentReference("content://part")
        val reread = ImportedModelFile(ModelPath("/files/imports/b-0/part.stl"), "part.stl")
        fun reloading(readable: Boolean): Triple<FakeRepository, FakeInspector, ReloadFromDiskUseCase> {
            val repository = FakeRepository(readyState(model))
            val inspector = FakeInspector()
            inspector.reload = ModelLoadOutcome.Success(listOf(LOADED), emptyList(), failed = listOf("/files/imports/a-0/lid.stl"))
            val reload = ReloadFromDiskUseCase(
                ImportModelUseCase(object : ModelFileImporter {
                    override suspend fun importModel(reference: ExternalDocumentReference) = ModelImportOutcome.Success(reread)
                }),
                object : ModelSources {
                    override fun documentOf(file: String) = document.takeIf { file == copy }
                    override fun record(file: String, document: ExternalDocumentReference) = Unit
                    override fun isFile(file: String) = false
                },
                object : DocumentAccess {
                    override fun keep(document: ExternalDocumentReference, holder: String) = Unit
                    override fun release(document: ExternalDocumentReference, holder: String) = Unit
                    override fun describe(document: ExternalDocumentReference) =
                        DocumentDescription("part.stl", 0L).takeIf { readable || document.value == "content://picked" }
                    override fun open(document: ExternalDocumentReference) = null
                },
                inspector,
                FakeSceneFiles(),
                repository,
                scope,
            )
            return Triple(repository, inspector, reload)
        }

        // The document is there: its copy anew stands in for the volume's file.
        val (repository, inspector, reload) = reloading(readable = true)
        reload(model.mesh)
        assertEquals(listOf(FakeInspector.Reload(0, listOf(0), reread.path)), inspector.reloads)
        val state = repository.state.value
        assertFalse(state.editing)
        assertEquals(LOADED.instances.single().inspection.mesh, state.objects.single().mesh)
        assertEquals(listOf(listOf(model)), state.history.undo.map { it.objects })
        // "Error during reload" names the volumes the file had nothing for.
        val notice = state.plateNotices.single()
        assertEquals("reload_failed", notice.id)
        assertTrue(notice.text.any { "lid.stl" in it.args.joinToString() })

        // The app can no longer read it: the user picks the file, of the same name.
        val (asking, askedInspector, askingReload) = reloading(readable = false)
        askingReload(model.mesh)
        assertEquals(ReloadPrompt.PickFile("part.stl"), asking.state.value.reloadPrompt)
        assertTrue(askedInspector.reloads.isEmpty())
        askingReload.pick(ExternalDocumentReference("content://picked"))
        assertNull(asking.state.value.reloadPrompt)
        assertEquals(1, askedInspector.reloads.size)

        // Cancel reloads nothing and leaves Undo alone.
        val (cancelled, cancelledInspector, cancelledReload) = reloading(readable = false)
        cancelledReload(model.mesh)
        cancelledReload.pick(null)
        assertTrue(cancelledInspector.reloads.isEmpty())
        assertFalse(cancelled.state.value.editing)
        assertTrue(cancelled.state.value.history.undo.isEmpty())
    }

    @Test
    fun `Mesh Boolean puts the result in the object's place, a step of Undo each for the operation and the deleted tool`() {
        val part = ObjectPart("Cube", VolumeType.PART, ScenePath("/scene/objects/part.mesh"), INSPECTION.placement)
        val cube = CUBE.withParts(listOf(part))
        val repository = FakeRepository(readyState(cube))
        val inspector = FakeInspector()
        val afterOperation = LOADED.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/boolean-a.mesh")))))
        val afterDelete = LOADED.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/boolean-b.mesh")))), parts = emptyList())
        inspector.booleans += ModelLoadOutcome.Success(listOf(afterOperation, afterDelete), emptyList(), selectedVolume = 0)
        inspector.booleans += ModelLoadOutcome.Success(emptyList(), emptyList())
        val boolean = MeshBooleanUseCase(inspector, FakeSceneFiles(), repository, scope)

        assertTrue(runBlocking { boolean(PlateInstanceId(cube.mesh), 0, 1, MeshBooleanOperation.UNION, deleteInput = false).await() })
        assertEquals(listOf(FakeInspector.BooleanCall(0, 0, 1, MeshBooleanOperation.UNION, false)), inspector.booleanCalls)
        val state = repository.state.value
        assertFalse(state.editing)
        val result = state.objects.single()
        assertEquals(ScenePath("/scene/objects/boolean-b.mesh"), result.mesh)
        // "Mesh Boolean" keeps the cube, "Delete part" the object with the tool beside the result.
        assertEquals(listOf(cube.mesh, ScenePath("/scene/objects/boolean-a.mesh")), state.history.undo.map { it.objects.single().mesh })
        assertEquals(ObjectPartId(result.mesh, 0), state.selectedPart)

        // An empty result changes nothing and warns.
        assertFalse(runBlocking { boolean(PlateInstanceId(result.mesh), 0, 1, MeshBooleanOperation.DIFFERENCE, deleteInput = true).await() })
        assertEquals(PlateProblemKind.MESH_BOOLEAN_FAILED, repository.state.value.problem?.kind)
        assertEquals(result, repository.state.value.objects.single())
    }

    @Test
    fun `Undo of a mesh boolean opens the tool again with the volumes it had picked, and Redo closes it`() {
        val part = ObjectPart("Cube", VolumeType.PART, ScenePath("/scene/objects/part.mesh"), INSPECTION.placement)
        val cube = CUBE.withParts(listOf(part))
        val picks = MeshBooleanPicks(PlateInstanceId(cube.mesh), MeshBooleanOperation.DIFFERENCE, true, 0, 1, deleteDifference = false, deleteIntersection = true)
        val repository = FakeRepository(readyState(cube).copy(meshBooleanTool = picks))
        val inspector = FakeInspector()
        val afterOperation = LOADED.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/boolean-a.mesh")))))
        val afterDelete = LOADED.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/boolean-b.mesh")))), parts = emptyList())
        inspector.booleans += ModelLoadOutcome.Success(listOf(afterOperation, afterDelete), emptyList(), selectedVolume = 0)
        val history = UndoRedoPlateUseCase(repository, placePlateObjects(inspector, repository), settingsTabs(repository), scope)

        assertTrue(runBlocking { MeshBooleanUseCase(inspector, FakeSceneFiles(), repository, scope)(picks.copy, 0, 1, MeshBooleanOperation.DIFFERENCE, true).await() })
        // The tool closes once the volumes changed.
        SetGizmoOpenUseCase(repository).meshBoolean(null)

        // "Delete part": the result in the source's place, the tool still beside it, both picked.
        history.undo()
        assertEquals(picks.copy(copy = PlateInstanceId(ScenePath("/scene/objects/boolean-a.mesh"))), repository.state.value.meshBooleanTool)
        assertEquals(1, repository.state.value.gizmoRestores)
        // "Mesh Boolean": the volumes as they were, as picked.
        history.undo()
        assertEquals(picks, repository.state.value.meshBooleanTool)

        history.redo()
        history.redo()
        assertNull(repository.state.value.meshBooleanTool)
        assertEquals(4, repository.state.value.gizmoRestores)
    }

    @Test
    fun `in the assembly view a part's move is measured against the copy's assemble transformation, and nothing drops`() {
        val part = ObjectPart("Cube", VolumeType.PART, ScenePath("/scene/objects/part.mesh"), moved(INSPECTION.placement, 5.0))
        val cube = CUBE.withParts(listOf(part))
        val repository = FakeRepository(readyState(cube).copy(selectedInstances = setOf(PlateInstanceId(cube.mesh)), selectedPart = ObjectPartId(cube.mesh, 1)))
        val inspector = FakeInspector()
        val place = PlaceObjectVolumeUseCase(inspector, FakeSceneFiles(), repository, scope)
        // In the assembly the copy stands turned a quarter about Z: the object's X points along the world's Y.
        val assemble = Transform3(listOf(0.0, 1.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 30.0, 40.0, 50.0, 1.0))

        place.changedInWorld(PlateInstanceId(cube.mesh), 1, translationTransform(Vector3(0.0, 10.0, 0.0)), VolumeManipulation.MOVE, assemble)

        val call = inspector.placeCalls.single()
        assertTrue(call.inAssembly)
        assertEquals(part.placement.columns[12] + 10.0, call.matrix.columns[12], 1e-9)
        assertEquals(part.placement.columns[13], call.matrix.columns[13], 1e-9)
    }

    @Test
    fun `a part moved in the world takes the move in the object's coordinates, and the engine's object keeps it selected`() {
        // The copy turned a quarter about Z: the object's X points along the world's Y.
        val turned = Transform3(listOf(0.0, 1.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 100.0, 120.0, 10.0, 1.0))
        val part = ObjectPart("Cube", VolumeType.PART, ScenePath("/scene/objects/part.mesh"), moved(INSPECTION.placement, 5.0))
        val cube = CUBE.withInspection(INSPECTION.copy(placement = turned)).withParts(listOf(part))
        val repository = FakeRepository(readyState(cube).copy(selectedInstances = setOf(PlateInstanceId(cube.mesh)), selectedPart = ObjectPartId(cube.mesh, 1)))
        val inspector = FakeInspector()
        val placed = LOADED.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/placed.mesh"), placement = turned))))
        inspector.placedVolume = ModelLoadOutcome.Success(listOf(placed), emptyList(), selectedVolume = 1)
        val place = PlaceObjectVolumeUseCase(inspector, FakeSceneFiles(), repository, scope)

        place.changedInWorld(PlateInstanceId(cube.mesh), 1, translationTransform(Vector3(0.0, 10.0, 0.0)), VolumeManipulation.MOVE)

        // 10 mm along the world's Y is 10 mm along the turned object's X.
        val call = inspector.placeCalls.single()
        assertEquals(0 to 1, call.index to call.volume)
        assertEquals(VolumeManipulation.MOVE, call.manipulation)
        assertEquals(15.0, call.matrix.columns[12], 1e-9)
        assertEquals(0.0, call.matrix.columns[13], 1e-9)
        assertEquals(0.0, call.matrix.columns[14], 1e-9)
        val state = repository.state.value
        assertFalse(state.editing)
        assertEquals(ScenePath("/scene/objects/placed.mesh"), state.objects.single().mesh)
        assertEquals(setOf(PlateInstanceId(ScenePath("/scene/objects/placed.mesh"))), state.selectedInstances)
        assertEquals(ObjectPartId(ScenePath("/scene/objects/placed.mesh"), 1), state.selectedPart)
        assertEquals(listOf(cube.mesh), state.history.undo.map { it.objects.single().mesh })

        // A transformation the volume has already asks the engine nothing.
        val placedPart = state.objects.single().volumeAt(1)!!
        place(PlateInstanceId(placed.instances.single().inspection.mesh), 1, placedPart.placement, VolumeManipulation.MOVE)
        assertEquals(1, inspector.placeCalls.size)
    }

    @Test
    fun `copied process settings of an object carry its own, and those of a part carry the object's under them`() {
        val part = ObjectPart("Cube", VolumeType.MODIFIER, ScenePath("/scene/objects/part.mesh"), INSPECTION.placement, ModelSettings(mapOf("wall_loops" to "5")))
        val cube = CUBE.withSettings(ModelSettings(mapOf("layer_height" to "0.1", "wall_loops" to "3"))).withParts(listOf(part))
        val repository = FakeRepository(readyState(cube))
        val copy = CopyProcessSettingsUseCase(repository)

        copy(SettingsItem.Object(cube.mesh))

        assertEquals(
            SettingsClipboard(SettingsItemKind.OBJECT, ModelSettings(mapOf("layer_height" to "0.1", "wall_loops" to "3"))),
            repository.state.value.settingsClipboard,
        )

        copy(SettingsItem.Volume(ObjectPartId(cube.mesh, 1)))

        assertEquals(
            SettingsClipboard(SettingsItemKind.VOLUME, ModelSettings(mapOf("layer_height" to "0.1", "wall_loops" to "5"))),
            repository.state.value.settingsClipboard,
        )
    }

    @Test
    fun `pasted process settings are the engine's, as one step of Undo, and only into an item of the same kind`() {
        val other = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/other.mesh")))
        val clipboard = SettingsClipboard(SettingsItemKind.OBJECT, ModelSettings(mapOf("wall_loops" to "4")))
        val repository = FakeRepository(readyState(CUBE, other).copy(settingsClipboard = clipboard))
        val editor = PastingEditor(ModelSettings(mapOf("wall_loops" to "4", "extruder" to "1")))
        val paste = PasteProcessSettingsUseCase(editor, repository, settingsTabs(repository), scope)

        paste(SettingsItem.Volume(ObjectPartId(other.mesh, 0)))

        assertTrue(editor.pasted.isEmpty())

        paste(SettingsItem.Object(other.mesh))

        assertEquals(listOf(Triple<ModelSettings, ModelSettings, ModelSettings?>(clipboard.settings, ModelSettings(), null)), editor.pasted)
        val state = repository.state.value
        assertEquals(ModelSettings(mapOf("wall_loops" to "4", "extruder" to "1")), state.objects.last().settings)
        assertEquals(ModelSettings(), state.objects.first().settings)
        assertEquals(1, state.history.undo.size)
    }

    @Test
    fun `a flush option starts from the process preset's value and is the object's own once switched, with the prime tower`() {
        val tower = WipeTower(filaments = listOf(1, 2), primeTower = true, flushInto = setOf(FlushOption.SUPPORT))
        val repository = FakeRepository(twoFilaments(CUBE).copy(flushing = tower))
        val flush = SetFlushOptionUseCase(repository, settingsTabs(repository), scope)

        flush(CUBE.mesh, FlushOption.SUPPORT)
        flush(CUBE.mesh, FlushOption.INFILL)

        val settings = repository.state.value.objects.single().settings
        assertEquals(mapOf("flush_into_support" to "0", "flush_into_infill" to "1"), settings.values)
        assertFalse(repository.state.value.objects.single().flushesInto(FlushOption.SUPPORT, tower.flushInto))
        // The desktop app changes the object's config without a snapshot.
        assertTrue(repository.state.value.history.undo.isEmpty())

        val off = FakeRepository(twoFilaments(CUBE).copy(flushing = tower.copy(primeTower = false)))
        SetFlushOptionUseCase(off, settingsTabs(off), scope)(CUBE.mesh, FlushOption.OBJECTS)

        assertEquals(ModelSettings(), off.state.value.objects.single().settings)
    }

    @Test
    fun `the printable check box of an object switches every copy as one step of Undo`() {
        val copies = CUBE.withInstances(listOf(PlateInstance(INSPECTION), PlateInstance(INSPECTION.copy(placement = translated(60.0, 0.0, 10.0)))))
        val repository = FakeRepository(readyState(copies))

        SetPlateObjectPrintableUseCase(repository).all(CUBE.mesh, false)

        val state = repository.state.value
        assertTrue(state.objects.single().instances.none(PlateInstance::printable))
        assertEquals(1, state.history.undo.size)
    }

    @Test
    fun `simplify opens on an object of one volume, and OrcaSlicer refuses an object of several`() {
        val part = ObjectPart("Cube", VolumeType.PART, ScenePath("/scene/objects/part.mesh"), INSPECTION.placement)
        val parted = CUBE.withInspection(INSPECTION.copy(mesh = ScenePath("/scene/objects/parted.mesh"))).withParts(listOf(part))
        val repository = FakeRepository(readyState(CUBE, parted))
        val open = OpenSimplifyUseCase(repository)

        open.ofObject(PlateInstanceId(parted.mesh), wholeObject = false)

        assertNull(repository.state.value.simplifyTarget)
        assertEquals("simplify_single_part", repository.state.value.plateNotices.single().id)

        open.ofObject(PlateInstanceId(CUBE.mesh), wholeObject = false)

        assertEquals(ObjectPartId(CUBE.mesh, 0), repository.state.value.simplifyTarget)
        assertEquals(setOf(PlateInstanceId(CUBE.mesh)), repository.state.value.selectedInstances)

        // A part of the object list's own row.
        open.close()
        open.ofVolume(ObjectPartId(parted.mesh, 1))

        assertEquals(ObjectPartId(parted.mesh, 1), repository.state.value.simplifyTarget)
        assertEquals(ObjectPartId(parted.mesh, 1), repository.state.value.selectedPart)

        open.refuse()

        assertNull(repository.state.value.simplifyTarget)
        assertEquals("gizmos_open", repository.state.value.plateNotices.last().id)
    }

    @Test
    fun `a simplify preview is the engine's mesh in a file of its own, dropped when it fails`() {
        val repository = FakeRepository(readyState(CUBE))
        val inspector = FakeInspector()
        val files = FakeSceneFiles()
        val preview = PreviewSimplifyUseCase(inspector, files, repository)
        val config = SimplifyConfig(useCount = true, decimateRatio = 50f)

        val shown = runSuspend { preview(ObjectPartId(CUBE.mesh, 0), config) }

        assertEquals(SimplifyPreview(ScenePath("/scene/objects/import-0-simplified.mesh"), 6, 12, ScenePath("/scene/objects/import-0")), shown)
        assertEquals(listOf(FakeInspector.Simplification(0, 0, config, ScenePath("/scene/objects/import-0-simplified.mesh"))), inspector.simplifications)
        assertTrue(files.deletedImports.isEmpty())

        inspector.simplified = SimplifyOutcome.Failure("no")
        assertNull(runSuspend { preview(ObjectPartId(CUBE.mesh, 0), config) })
        assertEquals(listOf(ScenePath("/scene/objects/import-1")), files.deletedImports)

        preview.discard(checkNotNull(shown))
        assertEquals(ScenePath("/scene/objects/import-0"), files.deletedImports.last())
    }

    @Test
    fun `applied simplification replaces the object as one step of Undo, keeps it selected and closes the gizmo`() {
        val repository = FakeRepository(readyState(CUBE).copy(simplifyTarget = ObjectPartId(CUBE.mesh, 0), selectedInstances = setOf(PlateInstanceId(CUBE.mesh))))
        val inspector = FakeInspector()
        val config = SimplifyConfig(maxError = 0.1f)

        ApplySimplifyUseCase(inspector, FakeSceneFiles(), repository, scope)(ObjectPartId(CUBE.mesh, 0), config)

        assertEquals(config, inspector.appliedSimplifications.single().config)
        val state = repository.state.value
        assertFalse(state.editing)
        assertNull(state.simplifyTarget)
        val simplified = state.objects.single()
        assertEquals(setOf(PlateInstanceId(simplified.mesh)), state.selectedInstances)
        assertEquals(listOf(listOf(CUBE)), state.history.undo.map { it.objects })
    }

    @Test
    fun `a Ctrl-click adds a volume of the selected one's object, and several go as one step of Undo`() {
        val second = PART.copy(mesh = ScenePath("/scene/objects/second.mesh"))
        val cube = CUBE.copy(parts = listOf(PART, second))
        val repository = FakeRepository(twoFilaments(cube))
        val select = SelectObjectPartUseCase(repository)

        select(ObjectPartId(cube.mesh, 1))
        select.toggle(ObjectPartId(cube.mesh, 2))

        assertEquals(listOf(ObjectPartId(cube.mesh, 1), ObjectPartId(cube.mesh, 2)), repository.state.value.selectedParts())

        // A plain tap selects one volume alone again.
        select(ObjectPartId(cube.mesh, 2))
        assertEquals(listOf(ObjectPartId(cube.mesh, 2)), repository.state.value.selectedParts())

        select.toggle(ObjectPartId(cube.mesh, 1))
        val removed = RemoveObjectPartUseCase(repository).all(repository.state.value.selectedParts())

        assertFalse(removed.ownVolume)
        val state = repository.state.value
        assertTrue(state.objects.single().parts.isEmpty())
        assertEquals(1, state.history.undo.size)
        assertTrue(state.selectedParts().isEmpty())
    }

    @Test
    fun `several volumes keep a solid part of their object, and change type together otherwise`() {
        val modifier = PART.copy(mesh = ScenePath("/scene/objects/modifier.mesh"), type = VolumeType.MODIFIER)
        val cube = CUBE.copy(parts = listOf(PART, modifier))
        val repository = FakeRepository(readyState(cube))
        val inspector = FakeInspector()
        val change = ChangeVolumeTypeUseCase(inspector, FakeSceneFiles(), repository, scope)

        // Volumes 0 and 1 are every solid part of the object.
        change.all(listOf(ObjectPartId(cube.mesh, 0), ObjectPartId(cube.mesh, 1)), VolumeType.NEGATIVE)

        assertTrue(inspector.typeChanges.isEmpty())
        assertEquals("last_solid_part", repository.state.value.plateNotices.single().id)

        change.all(listOf(ObjectPartId(cube.mesh, 1), ObjectPartId(cube.mesh, 2)), VolumeType.NEGATIVE)

        // The part goes before the modifier, which then sorts in after it.
        assertEquals(listOf(Triple(0, 1, VolumeType.NEGATIVE), Triple(0, 2, VolumeType.NEGATIVE)), inspector.typeChanges)
        val state = repository.state.value
        assertEquals(1, state.history.undo.size)
        assertFalse(state.editing)
        // Both are selected where the sorting put them (the fake engine writes its own object).
        assertEquals(2, state.selectedPartGroup.size)
    }

    @Test
    fun `Precise Seam keeps the subtype of its modifiers, and the volumes that join it sort in after them`() {
        val modifier = PART.copy(mesh = ScenePath("/scene/objects/modifier.mesh"), type = VolumeType.MODIFIER)
        val left = PART.copy(mesh = ScenePath("/scene/objects/left.mesh"), type = VolumeType.PRECISE_SEAM_LEFT)
        val enforced = PART.copy(mesh = ScenePath("/scene/objects/enforced.mesh"), type = VolumeType.PRECISE_SEAM_ENFORCED)
        val cube = CUBE.copy(parts = listOf(PART, modifier, left, enforced))
        val inspector = FakeInspector()
        val change = ChangeVolumeTypeUseCase(inspector, FakeSceneFiles(), FakeRepository(readyState(cube)), scope)

        // "Change type" > "Precise Seam" of Precise Seam modifiers alone changes nothing.
        change.all(listOf(ObjectPartId(cube.mesh, 3), ObjectPartId(cube.mesh, 4)), VolumeType.PRECISE_SEAM_CENTER)
        assertTrue(inspector.typeChanges.isEmpty())

        // The part and the modifier become Seam Centers, each moved to the end
        // of the strong group in turn; the Seam Left keeps its subtype.
        change.all((1..3).map { ObjectPartId(cube.mesh, it) }, VolumeType.PRECISE_SEAM_CENTER)
        assertEquals(listOf(Triple(0, 1, VolumeType.PRECISE_SEAM_CENTER), Triple(0, 1, VolumeType.PRECISE_SEAM_CENTER)), inspector.typeChanges)

        // "Precise Seam Type" sets the subtype as picked: the Seam Left becomes a
        // Seam Center; the weak Seam Enforced moves to the end of the strong group.
        val subtypes = FakeInspector()
        ChangeVolumeTypeUseCase(subtypes, FakeSceneFiles(), FakeRepository(readyState(cube)), scope)
            .all(listOf(ObjectPartId(cube.mesh, 3), ObjectPartId(cube.mesh, 4)), VolumeType.PRECISE_SEAM_CENTER, preserveSubtype = false)
        assertEquals(listOf(Triple(0, 3, VolumeType.PRECISE_SEAM_CENTER), Triple(0, 4, VolumeType.PRECISE_SEAM_CENTER)), subtypes.typeChanges)

        // can_drop(): a Precise Seam modifier moves within its strong or weak group alone.
        assertTrue(cube.copy(parts = listOf(PART, left, left.copy(type = VolumeType.PRECISE_SEAM_RIGHT))).canMoveVolume(3, 2))
        assertFalse(cube.canMoveVolume(4, 3))
        assertFalse(cube.canMoveVolume(3, 2))
    }

    @Test
    fun `a volume changes type as one step of Undo, and the list selects it where the sorting put it`() {
        val part = ObjectPart("Cube", VolumeType.PART, ScenePath("/scene/objects/part.mesh"), INSPECTION.placement)
        val parted = CUBE.withParts(listOf(part))
        val repository = FakeRepository(readyState(parted))
        val inspector = FakeInspector()

        ChangeVolumeTypeUseCase(inspector, FakeSceneFiles(), repository, scope)(ObjectPartId(parted.mesh, 1), VolumeType.MODIFIER)

        assertEquals(listOf(Triple(0, 1, VolumeType.MODIFIER)), inspector.typeChanges)
        val state = repository.state.value
        val changed = state.objects.single()
        assertEquals(ObjectPartId(changed.mesh, 2), state.selectedPart)
        assertEquals(1, state.history.undo.size)

        // A volume already of that type is left alone.
        ChangeVolumeTypeUseCase(inspector, FakeSceneFiles(), repository, scope)(ObjectPartId(changed.mesh, 0), VolumeType.PART)
        assertEquals(1, inspector.typeChanges.size)
    }

    @Test
    fun `replace all takes the files of the same names from the folder, a step of Undo each, and says what it did`() {
        val wheel = ObjectPart("", VolumeType.PART, ScenePath("/scene/objects/wheel.mesh"), INSPECTION.placement, name = "wheel", inputFile = "/imports/wheel.stl")
        val body = CUBE.withVolume(ObjectVolume(name = "body", inputFile = "/imports/body.stl")).withParts(listOf(wheel))
        val repository = FakeRepository(readyState(body))
        val inspector = FakeInspector()
        val folders = object : DocumentFolders {
            override suspend fun find(folder: ExternalDocumentReference, name: String) =
                ExternalDocumentReference("content://models/$name").takeIf { name == "wheel.stl" }

            override suspend fun displayName(folder: ExternalDocumentReference) = "Models"
        }
        val file = ImportedModelFile(ModelPath("/imports/wheel.stl"), "wheel.stl")
        val importModel = ImportModelUseCase(object : ModelFileImporter {
            override suspend fun importModel(reference: ExternalDocumentReference) = ModelImportOutcome.Success(file)
        })

        ReplaceAllVolumesUseCase(importModel, folders, inspector, FakeSceneFiles(), repository, scope, StepMeshPrompt(inspector, preferences(), repository))(
            PlateInstanceId(body.mesh),
            ExternalDocumentReference("content://models"),
        )

        assertEquals(listOf(FakeInspector.Replacement(0, 1, file.path)), inspector.replacements)
        val state = repository.state.value
        assertFalse(state.editing)
        assertEquals(1, state.history.undo.size)
        val notice = state.plateNotices.single()
        assertEquals("replaced_volumes", notice.id)
        assertEquals(
            listOf("Replaced with 3D files from directory:\n", "%s", "✖ Skipped %s: file does not exist.\n", "✔ Replaced %s.\n"),
            notice.text.map { it.msgid },
        )
        assertEquals(listOf("body"), notice.text[2].args)
        assertEquals(listOf("wheel"), notice.text[3].args)
    }

    @Test
    fun `the layer slider keeps one code per layer, and G-code of the user's own takes the layer's place`() {
        val result = PlateSliceResult(SliceJobId("done"), listOf(CUBE), OutputPath("/gcode/done.gcode"), STATISTICS, layerGcodeRules = LayerGcodeRules(hasTemplate = false))
        val repository = FakeRepository(readyState(CUBE).copy(result = result))
        val edit = EditLayerGcodesUseCase(repository)

        edit.add(2.0, LayerGcodeType.PAUSE_PRINT)
        // IMSlider::add_code_as_tick(): a layer with a code takes no other one.
        edit.add(2.0, LayerGcodeType.PAUSE_PRINT)
        // No template in the printer, no filament to change to.
        edit.add(4.0, LayerGcodeType.TEMPLATE)
        edit.add(4.0, LayerGcodeType.TOOL_CHANGE, 2)

        assertEquals(listOf(LayerGcode(2.0, LayerGcodeType.PAUSE_PRINT)), repository.state.value.layerGcodes)

        edit.addCustom(2.0, "M117 hi")
        assertEquals(listOf(LayerGcode(2.0, LayerGcodeType.CUSTOM, extra = "M117 hi")), repository.state.value.layerGcodes)

        edit.delete(2.0)
        assertTrue(repository.state.value.layerGcodes.isEmpty())

        // A print by object offers no codes at all.
        val sequential = FakeRepository(readyState(CUBE).copy(result = result.copy(layerGcodeRules = LayerGcodeRules(sequential = true))))
        EditLayerGcodesUseCase(sequential).add(2.0, LayerGcodeType.PAUSE_PRINT)
        assertTrue(sequential.state.value.layerGcodes.isEmpty())
    }

    @Test
    fun `a slice keeps the PA pattern's codes and drops the ones past the top or across a vase change`() = runBlocking {
        val pause = LayerGcode(2.0, LayerGcodeType.PAUSE_PRINT)
        val high = LayerGcode(30.0, LayerGcodeType.PAUSE_PRINT)
        val repository = FakeRepository(readyState(CUBE).copy(layerGcodes = listOf(pause, high)))
        var rules = LayerGcodeRules(topZ = 20.0)
        var pattern: List<LayerGcode>? = null
        val engine = FakeEngine(outcome = {
            SliceOutcome.Success(it.jobId, OutputPath("/gcode/out.gcode"), STATISTICS, layerGcodeRules = rules, patternGcodes = pattern)
        })

        // Preview::check_layers_slider_values()
        slicePlate(engine, repository)()
        assertEquals(listOf(pause), repository.state.value.layerGcodes)

        // IMSlider::SetTicksValues(): a print that became a spiral vase keeps no codes.
        rules = LayerGcodeRules(topZ = 20.0, spiralVase = true)
        slicePlate(engine, repository)()
        assertTrue(repository.state.value.layerGcodes.isEmpty())

        // Plater::_calib_pa_pattern_gen_gcode(): the pattern's codes stay with the plate, and the result matches them.
        val codes = listOf(LayerGcode(0.2, LayerGcodeType.CUSTOM, extra = "G1 X1"), LayerGcode(0.4, LayerGcodeType.CUSTOM, extra = "G1 X2"))
        pattern = codes
        slicePlate(engine, repository)()
        assertEquals(codes, repository.state.value.layerGcodes)
        assertEquals(codes, repository.state.value.result?.layerGcodes)
    }

    /** The document picked for an export, which records what was copied into it. */
    private class FakeDocuments(private val succeeds: Boolean = true, private val name: String? = null) : DocumentExport {
        val copied = mutableListOf<Pair<String, ExternalDocumentReference>>()

        override suspend fun copyTo(path: String, document: ExternalDocumentReference): Boolean {
            copied += path to document
            return succeeds
        }

        override suspend fun copyNumberedTo(path: String, document: ExternalDocumentReference): Boolean = copyTo(path, document)

        override suspend fun displayName(document: ExternalDocumentReference): String? = name
    }

    /** The engine's settings editor, which starts a height range with [DEFAULTS]. */
    private object RangeDefaultsEditor : PresetSettingsEditor by NoSettingsEditor {
        /** get_default_layer_config() of an object printing with layers of 0.2 mm. */
        val DEFAULTS = ModelSettings(mapOf("layer_height" to "0.2", "extruder" to "0"))

        override suspend fun defaultLayerConfig(objectSettings: ModelSettings): ModelSettingsOutcome = ModelSettingsOutcome.Success(DEFAULTS)
    }

    /** The engine's settings editor, which answers a paste with [result]. */
    private class PastingEditor(private val result: ModelSettings) : PresetSettingsEditor by NoSettingsEditor {
        val pasted = mutableListOf<Triple<ModelSettings, ModelSettings, ModelSettings?>>()

        override suspend fun pasteModelSettings(clipboard: ModelSettings, target: ModelSettings, parent: ModelSettings?): ModelSettingsOutcome {
            pasted += Triple(clipboard, target, parent)
            return ModelSettingsOutcome.Success(result)
        }
    }

    /** The flushing volumes stay as they are. */
    private val NO_FLUSH_UPDATES = FlushVolumesUpdater { _, _ -> }

    private fun <T> runSuspend(block: suspend () -> T): T {
        var completion: Result<T>? = null
        block.startCoroutine(object : Continuation<T> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(result: Result<T>) {
                completion = result
            }
        })
        return checkNotNull(completion).getOrThrow()
    }

    private class FakeRepository(initial: PlateState) : PlateRepository {
        private val flow = MutableStateFlow(initial)
        override val state: StateFlow<PlateState> = flow
        override fun update(transform: (PlateState) -> PlateState) = flow.update(transform)
    }

    private class FakeInspector(
        private val outcome: ModelInspectionOutcome? = null,
        /** The wipe tower the engine describes. */
        private val tower: WipeTower = WipeTower(),
        /** The placed object for a placement; null leaves the call suspended. */
        private val placed: ((Transform3) -> ModelInspection)? = { INSPECTION.copy(placement = it) },
        /** The placed objects for a job; null leaves the call suspended. */
        private val placedObjects: ((List<PlacedModel>) -> List<List<ModelInspection>>)? =
            { plate -> plate.map { placed -> placed.instances.map { INSPECTION.copy(mesh = placed.mesh, placement = it.placement) } } },
        /** When set, the answer to a job, once completed. */
        private val arranged: CompletableDeferred<PlateInspectionOutcome>? = null,
    ) : PlateInspector {
        /** What the painting tool was opened and painted with. */
        var paintedFacets: PaintedFacets? = null
        var paintKind: PaintKind? = null
        var stroke: PaintStroke? = null

        override suspend fun beginPainting(
            plateObject: PlacedModel,
            kind: PaintKind,
            profiles: SlicingProfileSelection,
            meshPrefix: ScenePath,
            placement: PaintPlacement,
        ): PaintingOutcome {
            paintedFacets = plateObject.painted
            paintKind = kind
            return PaintingOutcome.Success(painted(meshPrefix))
        }

        override suspend fun paint(stroke: PaintStroke, meshPrefix: ScenePath): PaintingOutcome {
            this.stroke = stroke
            return PaintingOutcome.Success(painted(meshPrefix))
        }

        override suspend fun fuzzySkinDisabled(plateObject: PlacedModel, profiles: SlicingProfileSelection): Boolean = false

        /** What the tool closes with, and the volume a stroke paints. */
        var ended = PaintedSurface(facets = PaintedFacets("painted"))
        var paintedVolume = 0

        /** The filament remaps asked for. */
        val remaps = mutableListOf<List<Int>>()

        override suspend fun remapPainting(remap: List<Int>, meshPrefix: ScenePath): PaintingOutcome {
            remaps += remap
            return PaintingOutcome.Success(painted(meshPrefix))
        }

        override suspend fun endPainting(): PaintingOutcome = PaintingOutcome.Success(ended)

        /** The tool's own Undo, which takes every painted triangle off. */
        var undone = 0

        override suspend fun undoPainting(meshPrefix: ScenePath): PaintingOutcome {
            undone++
            return PaintingOutcome.Success(PaintedSurface(canRedo = true))
        }

        override suspend fun redoPainting(meshPrefix: ScenePath): PaintingOutcome = PaintingOutcome.Success(painted(meshPrefix))

        /** "Erase all", which takes every painted triangle off and can be undone. */
        override suspend fun clearPainting(meshPrefix: ScenePath): PaintingOutcome =
            PaintingOutcome.Success(PaintedSurface(canUndo = true))

        /** The gap fill's areas, null when the tool was left. */
        val gapAreas = mutableListOf<Double?>()

        override suspend fun setGapFill(gapArea: Double?, meshPrefix: ScenePath): PaintingOutcome {
            gapAreas += gapArea
            return PaintingOutcome.Success(painted(meshPrefix))
        }

        override suspend fun fillGaps(meshPrefix: ScenePath): PaintingOutcome =
            PaintingOutcome.Success(PaintedSurface(canUndo = true))

        private fun painted(meshPrefix: ScenePath) = PaintedSurface(
            hit = true,
            states = listOf(2),
            meshes = listOf(ScenePath("${meshPrefix.value}-2.mesh")),
            volumes = listOf(paintedVolume),
        )
        /** What the last flushing volumes request carried. */
        var flushPlate: List<PlacedModel>? = null
        var flushSettings: ModelSettings? = null

        override suspend fun describeFlushVolumes(
            plate: List<PlacedModel>,
            profiles: SlicingProfileSelection,
            plateSettings: ModelSettings,
        ): FlushVolumesOutcome {
            flushPlate = plate
            flushSettings = plateSettings
            return FlushVolumesOutcome.Success(FlushVolumes(filaments = 2))
        }

        /** What the last update of the flushing volumes asked for, and what it answers. */
        var flushUpdate: Pair<FlushVolumesChange, Int>? = null
        var flushUpdateOutcome: FlushVolumesOutcome = FlushVolumesOutcome.Success(FlushVolumes())

        override suspend fun updateFlushVolumes(
            plate: List<PlacedModel>,
            profiles: SlicingProfileSelection,
            plateSettings: ModelSettings,
            change: FlushVolumesChange,
            index: Int,
        ): FlushVolumesOutcome {
            flushUpdate = change to index
            flushSettings = plateSettings
            return flushUpdateOutcome
        }
        override suspend fun describeWipeTower(
            plate: List<PlacedModel>,
            profiles: SlicingProfileSelection,
            plateSettings: ModelSettings,
        ): WipeTowerOutcome = WipeTowerOutcome.Success(tower)
        val inspected = mutableListOf<ModelSource>()
        val placements = mutableListOf<Transform3>()
        var plate: List<PlacedModel> = emptyList()
        var previous: Transform3? = null
        var autoDrop: Boolean? = null
        var manipulation: Manipulation? = null
        var plateManipulation: PlateManipulation? = null
        var profiles: SlicingProfileSelection? = null
        val described = mutableListOf<SlicingProfileSelection>()

        override suspend fun describePlate(profiles: SlicingProfileSelection, directory: ScenePath): PlateDescriptionOutcome {
            described += profiles
            return PlateDescriptionOutcome.Success(PLATE)
        }

        override suspend fun inspect(model: ModelSource, profiles: SlicingProfileSelection, mesh: ScenePath, plate: List<PlacedModel>): ModelInspectionOutcome {
            inspected += model
            this.profiles = profiles
            this.plate = plate
            return outcome ?: ModelInspectionOutcome.Success(INSPECTION.copy(mesh = mesh))
        }

        /** A request to load model files: the first, and all of them. */
        data class Load(
            val source: ModelPath,
            val prefix: ScenePath,
            val answers: Map<String, Boolean>,
            val load: ModelLoad = ModelLoad.GEOMETRY,
            val chosen: Boolean = false,
            val sources: List<ModelPath> = listOf(source),
            val askMulti: Boolean = false,
        )

        val loads = mutableListOf<Load>()

        /** What the load of a model file answers, for the answers it was given; by default one object. */
        var load: (Map<String, Boolean>) -> ModelLoadOutcome = { ModelLoadOutcome.Success(listOf(LOADED), emptyList()) }

        /** What a load tells its progress dialog before it answers, and what it does meanwhile. */
        var loadProgress: List<LoadProgress> = emptyList()
        var whileLoading: () -> Unit = {}

        /** The progress dialog's Cancel reached the engine: the load running answers Cancelled. */
        var loadCancelled = false

        override fun cancelLoad() {
            loadCancelled = true
        }

        /** StepMeshDialog's values a load asks with before it is answered; null for a file that does not ask. */
        var stepMeshAsked: StepMeshOptions? = null
        val stepMeshes = mutableListOf<StepMeshOptions?>()
        var stepFileReleased = false

        override suspend fun stepTriangleCount(source: ModelPath, linearDeflection: Double, angleDeflection: Double): Long = 1234

        override suspend fun stopStepTriangleCount() = Unit

        override suspend fun releaseStepFile() {
            stepFileReleased = true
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
        ): ModelLoadOutcome {
            loads += Load(sources.first(), prefix, answers, load, chosen, sources, askMulti)
            val stepMesh = stepMeshes[0]
            this.stepMeshes += stepMesh
            this.profiles = profiles
            this.plate = plate
            loadCancelled = false
            loadProgress.forEach { progress(it.percent, it.file) }
            whileLoading()
            if (loadCancelled) return ModelLoadOutcome.Cancelled()
            // A STEP file waits for StepMeshDialog until it is answered.
            stepMeshAsked?.let { asked -> if (stepMesh == null) return ModelLoadOutcome.StepMesh(asked, emptyList()) }
            return load(answers)
        }

        /** A request to edit an object of the plate. */
        data class Edit(val index: Int, val edit: ObjectEdit, val volume: Int?, val answers: Map<String, Boolean>, val cut: ObjectCut? = null)

        val edits = mutableListOf<Edit>()

        /** What an edit answers, for the answers it was given; by default the object as LOADED. */
        var editOutcome: (Map<String, Boolean>) -> ModelLoadOutcome = { ModelLoadOutcome.Success(listOf(LOADED), emptyList()) }

        override suspend fun edit(
            plate: List<PlacedModel>,
            index: Int,
            edit: ObjectEdit,
            volume: Int?,
            profiles: SlicingProfileSelection,
            prefix: ScenePath,
            answers: Map<String, Boolean>,
            cut: ObjectCut?,
        ): ModelLoadOutcome {
            edits += Edit(index, edit, volume, answers, cut)
            this.plate = plate
            return editOutcome(answers)
        }

        /** The objects the last edit of several changed (edit_objects()), and the volumes of one. */
        var editedObjects = emptyList<Int>()
        var editedVolumes = emptyList<Int>()

        override suspend fun editObjects(
            plate: List<PlacedModel>,
            indexes: List<Int>,
            edit: ObjectEdit,
            profiles: SlicingProfileSelection,
            prefix: ScenePath,
            answers: Map<String, Boolean>,
            volumes: List<Int>,
        ): ModelLoadOutcome {
            edits += Edit(-1, edit, null, answers)
            editedObjects = indexes
            editedVolumes = volumes
            this.plate = plate
            return editOutcome(answers)
        }

        override suspend fun beginCut(plateObject: PlacedModel, instance: Int, profiles: SlicingProfileSelection): CutObjectOutcome =
            CutObjectOutcome.Success(Vector3(-10.0, -10.0, 0.0), Vector3(10.0, 10.0, 20.0))

        override suspend fun describeCutPlane(
            plane: Transform3,
            connectors: List<CutConnector>,
            snapSpace: Double,
            snapBulge: Double,
            groove: CutGroove?,
            preview: Boolean,
            parts: CutPartSelection?,
            meshPrefix: ScenePath,
        ): CutPlaneOutcome =
            CutPlaneOutcome.Success(CutPlaneDescription(Vector3(-10.0, -10.0, -10.0), Vector3(10.0, 10.0, 10.0), validContour = true, contour = null))

        override suspend fun selectCutPart(parts: CutPartSelection, origin: Vector3, direction: Vector3, meshPrefix: ScenePath): CutPartsOutcome =
            CutPartsOutcome.Failure("not used")

        override suspend fun endCut() = Unit

        data class Copy(val sources: List<PlacedModel>, val count: Int, val placement: CopyPlacement)

        val copies = mutableListOf<Copy>()

        /** A new object per source and round, named after its place in the answer. */
        var copyOutcome: (List<PlacedModel>, Int) -> ModelLoadOutcome = { sources, count ->
            ModelLoadOutcome.Success(
                List(sources.size * count) { LOADED.copy(instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/copy-$it.mesh"))))) },
                emptyList(),
            )
        }

        override suspend fun copy(
            plate: List<PlacedModel>,
            sources: List<PlacedModel>,
            count: Int,
            placement: CopyPlacement,
            profiles: SlicingProfileSelection,
            prefix: ScenePath,
        ): ModelLoadOutcome {
            copies += Copy(sources, count, placement)
            this.plate = plate
            return copyOutcome(sources, count)
        }

        val primitives = mutableListOf<Pair<String, String>>()
        val primitiveSizes = mutableListOf<List<Double>>()

        override suspend fun addPrimitive(
            plate: List<PlacedModel>,
            shape: String,
            name: String,
            profiles: SlicingProfileSelection,
            prefix: ScenePath,
            size: List<Double>,
        ): ModelLoadOutcome {
            primitives += shape to name
            primitiveSizes += size
            return ModelLoadOutcome.Success(listOf(LOADED.copy(name = name)), emptyList())
        }

        override suspend fun handyModel(file: String): ModelPath = ModelPath("/resources/handy_models/$file")

        /** What preparing a calibration answers. */
        var calibration: (CalibrationParams) -> ModelLoadOutcome = { ModelLoadOutcome.Failure("not used") }

        override suspend fun prepareCalibration(params: CalibrationParams, profiles: SlicingProfileSelection, prefix: ScenePath) =
            calibration(params)

        /** What preparing the flow ratio test answers. */
        var flowRate: (FlowRateCalibration) -> ModelLoadOutcome = { ModelLoadOutcome.Failure("not used") }

        override suspend fun prepareFlowRateCalibration(test: FlowRateCalibration, profiles: SlicingProfileSelection, prefix: ScenePath) =
            flowRate(test)

        override suspend fun describeCalibrationPrinter(profiles: SlicingProfileSelection) = CalibrationPrinterOutcome.Failure("not used")

        val exports = mutableListOf<Triple<Int, MeshFormat, ScenePath>>()
        var export: MeshExportOutcome = MeshExportOutcome.Success(null)

        override suspend fun saveProject(
            path: ScenePath,
            plate: List<PlacedModel>,
            profiles: SlicingProfileSelection,
            plates: List<ProjectPlate>,
            projectInfo: ScenePath?,
            currentPlate: Int,
            sliced: SlicedPlates,
        ): ProjectSaveOutcome {
            savedSlices += sliced
            return saveProject(path, plate, plates)
        }

        /** Which plates' G-code every saved file carried. */
        val savedSlices = mutableListOf<SlicedPlates>()

        /** What saving a project answers; by default it is saved. */
        var saveProject: (ScenePath, List<PlacedModel>, List<ProjectPlate>) -> ProjectSaveOutcome =
            { _, _, _ -> ProjectSaveOutcome.Success }

        override suspend fun exportMesh(
            plate: List<PlacedModel>,
            index: Int,
            format: MeshFormat,
            profiles: SlicingProfileSelection,
            path: ScenePath,
        ): MeshExportOutcome {
            exports += Triple(index, format, path)
            return export
        }

        data class Simplification(val index: Int, val volume: Int, val config: SimplifyConfig, val path: ScenePath)

        val simplifications = mutableListOf<Simplification>()
        var simplified: SimplifyOutcome = SimplifyOutcome.Success(6, 12)

        override suspend fun simplifyVolume(
            plate: List<PlacedModel>,
            index: Int,
            volume: Int,
            config: SimplifyConfig,
            profiles: SlicingProfileSelection,
            path: ScenePath,
        ): SimplifyOutcome {
            simplifications += Simplification(index, volume, config, path)
            return simplified
        }

        val appliedSimplifications = mutableListOf<Simplification>()

        val typeChanges = mutableListOf<Triple<Int, Int, VolumeType>>()
        var typeChange: ModelLoadOutcome = ModelLoadOutcome.Success(listOf(LOADED), emptyList(), selectedVolume = 2)

        override suspend fun setVolumeType(
            plate: List<PlacedModel>,
            index: Int,
            volume: Int,
            type: VolumeType,
            profiles: SlicingProfileSelection,
            prefix: ScenePath,
        ): ModelLoadOutcome {
            typeChanges += Triple(index, volume, type)
            return typeChange
        }

        override suspend fun applySimplify(
            plate: List<PlacedModel>,
            index: Int,
            volume: Int,
            config: SimplifyConfig,
            profiles: SlicingProfileSelection,
            prefix: ScenePath,
        ): ModelLoadOutcome {
            appliedSimplifications += Simplification(index, volume, config, prefix)
            return replacement
        }

        data class Replacement(val index: Int, val volume: Int, val source: ModelPath)

        data class VolumeLoad(val plate: List<PlacedModel>, val index: Int, val source: ModelPath, val name: String, val type: VolumeType)

        data class Reload(val index: Int, val volumes: List<Int>, val source: ModelPath)

        data class BooleanCall(val index: Int, val source: Int, val tool: Int, val operation: MeshBooleanOperation, val deleteInput: Boolean)

        val booleanCalls = mutableListOf<BooleanCall>()

        data class PlaceCall(
            val index: Int,
            val volume: Int,
            val matrix: Transform3,
            val manipulation: VolumeManipulation,
            val inAssembly: Boolean = false,
        )

        val placeCalls = mutableListOf<PlaceCall>()

        /** The answer to placeVolume(). */
        var placedVolume: ModelLoadOutcome = ModelLoadOutcome.Success(emptyList(), emptyList())

        override suspend fun placeVolume(
            plate: List<PlacedModel>,
            index: Int,
            volume: Int,
            matrix: Transform3,
            manipulation: VolumeManipulation,
            profiles: SlicingProfileSelection,
            prefix: ScenePath,
            inAssembly: Boolean,
        ): ModelLoadOutcome {
            placeCalls += PlaceCall(index, volume, matrix, manipulation, inAssembly)
            return placedVolume
        }

        /** The answers to meshBoolean(), one per call. */
        val booleans = ArrayDeque<ModelLoadOutcome>()

        override suspend fun meshBoolean(
            plate: List<PlacedModel>,
            index: Int,
            source: Int,
            tool: Int,
            operation: MeshBooleanOperation,
            deleteInput: Boolean,
            profiles: SlicingProfileSelection,
            prefix: ScenePath,
        ): ModelLoadOutcome {
            booleanCalls += BooleanCall(index, source, tool, operation, deleteInput)
            return booleans.removeFirst()
        }

        val reloads = mutableListOf<Reload>()
        var reload: ModelLoadOutcome = ModelLoadOutcome.Success(emptyList(), emptyList())

        override suspend fun reloadVolumes(
            plate: List<PlacedModel>,
            index: Int,
            volumes: List<Int>,
            source: ModelPath,
            profiles: SlicingProfileSelection,
            prefix: ScenePath,
        ): ModelLoadOutcome {
            reloads += Reload(index, volumes, source)
            return reload
        }

        val loadedVolumes = mutableListOf<VolumeLoad>()

        /** The answers to loadVolume(), one per call. */
        val volumeLoads = ArrayDeque<ModelLoadOutcome>()

        override suspend fun loadVolume(
            plate: List<PlacedModel>,
            index: Int,
            source: ModelPath,
            name: String,
            type: VolumeType,
            profiles: SlicingProfileSelection,
            prefix: ScenePath,
            stepMesh: StepMeshOptions?,
        ): ModelLoadOutcome {
            loadedVolumes += VolumeLoad(plate, index, source, name, type)
            return volumeLoads.removeFirst()
        }

        val replacements = mutableListOf<Replacement>()
        var replacement: ModelLoadOutcome = ModelLoadOutcome.Success(listOf(LOADED), emptyList())

        override suspend fun replaceVolume(
            plate: List<PlacedModel>,
            index: Int,
            volume: Int,
            source: ModelPath,
            profiles: SlicingProfileSelection,
            prefix: ScenePath,
            stepMesh: StepMeshOptions?,
        ): ModelLoadOutcome {
            replacements += Replacement(index, volume, source)
            return replacement
        }

        data class Paste(val index: Int, val instance: Int, val source: PlacedModel, val volumes: List<Int>, val sameInputFile: Boolean)

        var pasted: Paste? = null

        override suspend fun pasteVolumes(
            plate: List<PlacedModel>,
            index: Int,
            instance: Int,
            source: PlacedModel,
            volumes: List<Int>,
            sameInputFile: Boolean,
            profiles: SlicingProfileSelection,
            prefix: ScenePath,
        ): ModelLoadOutcome {
            pasted = Paste(index, instance, source, volumes, sameInputFile)
            this.plate = plate
            return ModelLoadOutcome.Success(listOf(LOADED), emptyList(), selectedVolume = 1)
        }

        override suspend fun place(
            plateObject: PlacedModel,
            profiles: SlicingProfileSelection,
            previous: Transform3,
            placement: Transform3,
            autoDrop: Boolean,
            manipulation: Manipulation,
            instance: Int,
        ): ModelInspectionOutcome {
            inspected += plateObject.model
            placements += placement
            this.previous = previous
            this.autoDrop = autoDrop
            this.manipulation = manipulation
            val place = placed ?: return suspendCancellableCoroutine { }
            return ModelInspectionOutcome.Success(place(placement).copy(mesh = plateObject.mesh))
        }

        override suspend fun placeObjects(
            plate: List<PlacedModel>,
            profiles: SlicingProfileSelection,
            manipulation: PlateManipulation,
        ): PlateInspectionOutcome {
            this.plate = plate
            plateManipulation = manipulation
            arranged?.let { return it.await() }
            val place = placedObjects ?: return suspendCancellableCoroutine { }
            return PlateInspectionOutcome.Success(place(plate))
        }

        /** What adding a part answers, and the sizes the parts were asked for. */
        var addedPart: ModelInspectionOutcome = ModelInspectionOutcome.Failure("not used")
        val partSizes = mutableListOf<List<Double>>()

        override suspend fun addPart(
            plateObject: PlacedModel,
            shape: String,
            type: VolumeType,
            profiles: SlicingProfileSelection,
            mesh: ScenePath,
            size: List<Double>,
        ): ModelInspectionOutcome {
            partSizes += size
            return addedPart
        }

        override suspend fun flatteningPlanes(
            plateObject: PlacedModel,
            profiles: SlicingProfileSelection,
            placement: Transform3,
        ) = FlatteningPlanesOutcome.Failure("not used")
    }

    private class FakeSceneFiles : SceneFiles {
        val importPrefixes = mutableListOf<ScenePath>()
        val deletedImports = mutableListOf<ScenePath>()

        override fun newImportPrefix() = ScenePath("/scene/objects/import-${importPrefixes.size}").also(importPrefixes::add)

        override fun deleteImport(prefix: ScenePath) {
            deletedImports += prefix
        }

        override fun newPaintedMeshes(): ScenePath = ScenePath("/scene/objects/painted")
        override fun newCutMeshes(): ScenePath = ScenePath("/scene/objects/cut")
        val created = mutableListOf<ScenePath>()
        val deleted = mutableListOf<ScenePath>()
        var clearedObjects = false

        override fun plateDirectory() = ScenePath("/scene/plate")

        override fun newObjectMesh() = ScenePath("/scene/objects/${created.size}.mesh").also(created::add)

        override fun deleteObjectMesh(mesh: ScenePath) {
            deleted += mesh
        }

        override fun deleteAllObjectMeshes() {
            clearedObjects = true
        }

        val toolpaths = mutableListOf<ScenePath>()
        var keptToolpaths: ScenePath? = ScenePath("never cleaned")

        override fun newToolpaths() = ScenePath("/scene/toolpaths/${toolpaths.size}.toolpaths").also(toolpaths::add)

        override fun wipeTowerMeshOf(toolpaths: ScenePath) = ScenePath(toolpaths.value + ".tower.mesh")

        override fun sliceInfoOf(toolpaths: ScenePath) = ScenePath(toolpaths.value + ".slice.json")

        override fun thumbnailOf(toolpaths: ScenePath, size: ThumbnailSize) = ScenePath("${toolpaths.value}.${size.width}x${size.height}.rgba")

        override fun deleteToolpathsExcept(keep: Collection<ScenePath>) {
            keptToolpaths = keep.singleOrNull()
        }

        override fun svgPreview() = ScenePath("svg-preview.png")

        override fun newSavedSvg(name: String) = ScenePath("saved/$name")
    }

    /** The backup folder: [backup] left by an earlier run, and what the use case did with it. */
    private class FakeBackupFiles(private val backup: ProjectBackup?) : ProjectBackupFiles {
        val commits = mutableListOf<BackupOrigin>()
        var removedProject = false
        var removedAll = false

        override fun pendingFile() = ScenePath("/backup/.3mf.part")

        override fun commit(origin: BackupOrigin): Boolean {
            commits += origin
            return true
        }

        override fun read() = backup

        override fun removeProject() {
            removedProject = true
        }

        override fun removeAll() {
            removedAll = true
        }
    }

    private class FakeEngine(
        private val status: EngineStatus = EngineStatus(EngineVersion("orca"), ready = true),
        private val onSlice: (SliceRequest, SliceProgressListener) -> Unit = { _, _ -> },
        private val outcome: (SliceRequest) -> SliceOutcome = { SliceOutcome.Success(it.jobId, OutputPath("/gcode/out.gcode"), STATISTICS, it.toolpaths) },
        private val thumbnails: ThumbnailSizesOutcome = ThumbnailSizesOutcome.Success(emptyList()),
    ) : SlicerEngine {
        var request: SliceRequest? = null
        var cancelled: SliceJobId? = null

        override suspend fun status() = status

        override suspend fun slice(request: SliceRequest, progressListener: SliceProgressListener): SliceOutcome {
            this.request = request
            onSlice(request, progressListener)
            return outcome(request)
        }

        override suspend fun cancel(jobId: SliceJobId): Boolean {
            cancelled = jobId
            return true
        }

        override suspend fun thumbnailSizes(profiles: SlicingProfileSelection) = thumbnails
    }

    /** The documents of an import and an export, which the app copies. */
    private class FakeConfigFiles(private val copied: String?, private val written: Int = 0) : ConfigFiles {
        var copiedOut: Pair<List<String>, ExternalDocumentReference>? = null

        override suspend fun copyIn(reference: ExternalDocumentReference): String? = copied

        override fun exportDirectory(): String = "/configs"

        override suspend fun copyOut(files: List<String>, folder: ExternalDocumentReference): Int {
            copiedOut = files to folder
            return written
        }
    }

    /** The engine's settings editor, which records the settings changed. */
    private class ChangeRecordingEditor : PresetSettingsEditor by NoSettingsEditor {
        val changes = mutableListOf<Triple<PresetKind, String, String>>()

        override suspend fun changeSetting(
            kind: PresetKind,
            page: String,
            id: String,
            text: String,
            answers: Map<String, Boolean>,
            model: ModelSettingsRequest,
        ): PresetSettingsOutcome {
            changes += Triple(kind, id, text)
            return PresetSettingsOutcome.Failure("recorded")
        }
    }

    /** The engine's settings editor, which records what the transfers asked of it. */
    private class RecordingSettingsEditor(
        private val imported: ConfigTransferOutcome = ConfigTransferOutcome.Failure("no import"),
        private val exported: ConfigTransferOutcome = ConfigTransferOutcome.Failure("no export"),
    ) : PresetSettingsEditor by NoSettingsEditor {
        var importedPaths: List<String> = emptyList()
        var importedAnswers: Map<String, ConfigOverwriteAnswer> = emptyMap()
        var exportedDirectory: String? = null
        var exportedNames: Pair<ConfigExportKind, List<String>>? = null

        override suspend fun importPresets(paths: List<String>, answers: Map<String, ConfigOverwriteAnswer>): ConfigTransferOutcome {
            importedPaths = paths
            importedAnswers = answers
            return imported
        }

        override suspend fun exportConfigs(kind: ConfigExportKind, names: List<String>, directory: String): ConfigTransferOutcome {
            exportedDirectory = directory
            exportedNames = kind to names
            return exported
        }
    }

    /** The process tab is covered by ProcessSettingsTest. */
    /** The plate of the last run. */
    private class FakePlateCache(private val kept: CachedPlate?) : PlateCache {
        var written: Pair<String, PlateDescription>? = null

        override fun read(): CachedPlate? = kept

        override fun write(printer: String, description: PlateDescription) {
            written = printer to description
        }

        override fun clear() = Unit
    }

    /** The plate of the last run, which the tests neither keep nor read. */
    private object NoPlateCache : PlateCache {
        override fun read(): CachedPlate? = null

        override fun write(printer: String, description: PlateDescription) = Unit

        override fun clear() = Unit
    }

    private object NoSettingsEditor : PresetSettingsEditor {
        override suspend fun settingsTab(kind: PresetKind) = SettingsTabOutcome.Failure("not used")

        override suspend fun settings(kind: PresetKind, page: String, answers: Map<String, Boolean>, model: ModelSettingsRequest) =
            PresetSettingsOutcome.Failure("not used")

        override suspend fun changeSetting(
            kind: PresetKind,
            page: String,
            id: String,
            text: String,
            answers: Map<String, Boolean>,
            model: ModelSettingsRequest,
        ) = PresetSettingsOutcome.Failure("not used")

        override suspend fun resetSettings(
            kind: PresetKind,
            page: String,
            ids: List<String>,
            answers: Map<String, Boolean>,
            model: ModelSettingsRequest,
        ) = PresetSettingsOutcome.Failure("not used")

        override suspend fun pasteModelSettings(clipboard: ModelSettings, target: ModelSettings, parent: ModelSettings?): ModelSettingsOutcome =
            ModelSettingsOutcome.Failure("not used")

        override suspend fun defaultLayerConfig(objectSettings: ModelSettings): ModelSettingsOutcome = ModelSettingsOutcome.Failure("not used")

        override suspend fun setSettingOverride(kind: PresetKind, page: String, id: String, enabled: Boolean, answers: Map<String, Boolean>) =
            PresetSettingsOutcome.Failure("not used")

        override suspend fun setCompatiblePresets(kind: PresetKind, page: String, key: String, presets: List<String>, answers: Map<String, Boolean>) =
            PresetSettingsOutcome.Failure("not used")

        override suspend fun compatiblePresetChoices(kind: PresetKind, key: String) = PresetNamesOutcome.Failure("not used")

        override suspend fun searchCatalog() = SearchCatalogOutcome.Failure("no catalogue")

        override suspend fun printerConnection() = PrinterConnectionOutcome.Failure("no printer")

        override suspend fun savePrinterConnection(settings: ModelSettings, name: String) = PresetSettingsOutcome.Failure("no printer")

        override suspend fun importPresets(paths: List<String>, answers: Map<String, ConfigOverwriteAnswer>) =
            ConfigTransferOutcome.Failure("no import")

        override suspend fun configExportOptions(kind: ConfigExportKind) = ConfigExportOptionsOutcome.Failure("no export")

        override suspend fun exportConfigs(kind: ConfigExportKind, names: List<String>, directory: String) =
            ConfigTransferOutcome.Failure("no export")

        override suspend fun presetBundles() = PresetBundlesOutcome.Failure("no bundles")

        override suspend fun deletePresetBundle(id: String) = PresetBundlesOutcome.Failure("no bundles")

        override suspend fun comparePresets(left: ComparedPresets, right: ComparedPresets, showAll: Boolean) =
            PresetComparisonOutcome.Failure("no comparison")

        override suspend fun gcodePlaceholders(kind: PresetKind, key: String) = GcodePlaceholdersOutcome.Failure("no placeholders")

        override suspend fun gcodePlaceholder(key: String, presets: Boolean) = GcodePlaceholderInfo(emptyList(), "", emptyList(), undefined = true)

        override suspend fun editCustomGcode(kind: PresetKind, page: String, key: String, value: String, answers: Map<String, Boolean>) =
            PresetSettingsOutcome.Failure("not used")

        override suspend fun setRammingParameters(kind: PresetKind, page: String, parameters: String, answers: Map<String, Boolean>) =
            PresetSettingsOutcome.Failure("not used")

        override suspend fun bedShape() = BedShapeOutcome.Failure("no bed shape")

        override suspend fun setBedShape(shape: BedShape, answers: Map<String, Boolean>) =
            PresetSettingsOutcome.Failure("no bed shape")

        override suspend fun setSettingsMode(kind: PresetKind, mode: SettingsMode, model: ModelSettingsRequest) =
            PresetSettingsOutcome.Failure("not used")

        override suspend fun setSettingsVariant(
            kind: PresetKind,
            page: String,
            variant: Int,
            answers: Map<String, Boolean>,
            model: ModelSettingsRequest,
        ) = PresetSettingsOutcome.Failure("not used")

        override suspend fun settingTooltip(kind: PresetKind, id: String) = emptyList<OrcaText>()

        override suspend fun checkPresetName(kind: PresetKind, name: String) = PresetNameOutcome.Failure("not used")

        override suspend fun savePreset(kind: PresetKind, name: String, detach: Boolean, saveToProject: Boolean, unticked: List<String>) =
            PresetSettingsOutcome.Failure("not used")

        override suspend fun deletePreset(kind: PresetKind, answers: Map<String, Boolean>) = PresetSettingsOutcome.Failure("not used")
    }

    private class FakePresetManager(
        private val presets: PresetsOutcome = PresetsOutcome.Success(PRESETS),
        private val selected: (PresetChoice) -> PresetsOutcome = { PresetsOutcome.Success(PRESETS) },
        private val setup: PresetsOutcome = PresetsOutcome.Success(PRESETS),
    ) : PresetManager {
        val choices = mutableListOf<PresetChoice>()
        var appliedSetup: Pair<List<String>, List<String>>? = null
        var appliedDefaults = false

        override suspend fun presets() = presets

        /** The filaments of the plate, which these tests do not change. */
        var filamentCalls = mutableListOf<String>()

        override suspend fun createFilamentOptions(type: String, baseFilament: String) =
            CreateFilamentOptionsOutcome.Failure("not used")

        override suspend fun createFilament(request: CreateFilamentRequest, answers: Map<String, Boolean>) =
            PresetCreationOutcome.Failure("not used")

        override suspend fun customFilaments() = CustomFilamentsOutcome.Failure("not used")

        override suspend fun filamentPresets(filamentId: String) = FilamentPresetsOutcome.Failure("not used")

        override suspend fun deleteFilamentPreset(preset: String, answers: Map<String, Boolean>) =
            PresetCreationOutcome.Failure("not used")

        override suspend fun createPrinterOptions(request: CreatePrinterRequest) = CreatePrinterOptionsOutcome.Failure("not used")

        override suspend fun checkPrinterPage(request: CreatePrinterRequest, answers: Map<String, Boolean>) =
            PresetCreationOutcome.Failure("not used")

        override suspend fun createPrinter(request: CreatePrinterRequest, answers: Map<String, Boolean>) =
            PresetCreationOutcome.Failure("not used")

        override suspend fun addFilament(color: String?, preset: String?): PresetsOutcome {
            filamentCalls += "add"
            return presets
        }

        override suspend fun removeFilament(index: Int): PresetsOutcome {
            filamentCalls += "remove:$index"
            return presets
        }

        override suspend fun selectFilament(index: Int, name: ProfileId, action: PresetChangeAction): PresetsOutcome {
            filamentCalls += "select:$index:${name.value}"
            return presets
        }

        override suspend fun setFilamentColor(index: Int, colors: List<String>, gradient: Boolean): PresetsOutcome {
            filamentCalls += "color:$index:${colors.joinToString(" ")}:$gradient"
            return presets
        }

        override suspend fun selectPreset(choice: PresetChoice, answers: List<PresetChangeAnswer>): PresetsOutcome {
            choices += choice
            return selected(choice)
        }

        /** DiffPresetDialog's Transfer: what it moved, in the order it moved it. */
        val transfers = mutableListOf<PresetTransfer>()

        override suspend fun transferPresetOptions(kind: PresetKind, from: String, to: String, options: List<String>): PresetsOutcome {
            val transfer = PresetTransfer(kind, from, to, options)
            transfers += transfer
            return selected(
                when (kind) {
                    PresetKind.PRINTER -> PresetChoice.Printer(ProfileId(to))
                    PresetKind.FILAMENT -> PresetChoice.Filament(ProfileId(to))
                    else -> PresetChoice.Process(ProfileId(to))
                },
            )
        }

        override suspend fun setupPrinters() = SetupPrintersOutcome.Failure("not used")

        override suspend fun setupFilaments(models: List<String>) = SetupFilamentsOutcome.Failure("not used")

        override suspend fun applySetup(models: List<String>, filaments: List<String>, keepChanges: Boolean, unticked: Map<PresetKind, List<String>>): PresetsOutcome {
            appliedSetup = models to filaments
            return setup
        }

        override suspend fun applyDefaultSetup(): PresetsOutcome {
            appliedDefaults = true
            return setup
        }
    }

    private companion object {
        val PROFILES = SlicingProfileSelection(ProfileId("printer"), ProfileId("filament"), ProfileId("process"))
        val PRESETS = Presets(
            selection = PROFILES,
            setupRequired = false,
            printers = emptyList(),
            filaments = emptyList(),
            processes = emptyList(),
            nozzleDiameters = listOf("0.4"),
            nozzleDiameter = "0.4",
        )
        val PART = ObjectPart(
            shape = "Cube",
            type = VolumeType.PART,
            mesh = ScenePath("/scene/objects/part.mesh"),
            placement = Transform3(List(16) { if (it % 5 == 0) 1.0 else 0.0 }),
        )
        val TWO_FILAMENTS = PRESETS.copy(
            selection = PROFILES.copy(filaments = listOf(ProfileId("filament"), ProfileId("other filament"))),
        )
        val OTHER_PRINTER = PRESETS.copy(selection = SlicingProfileSelection(ProfileId("other printer"), ProfileId("filament"), ProfileId("other process")))
        val STATISTICS = SliceStatistics(100, 731, 1209.0)
        val INSPECTION = ModelInspection(
            facetCount = 12,
            dimensions = ModelDimensions(20.0, 20.0, 20.0),
            boxCenter = Vector3(0.0, 0.0, 10.0),
            mesh = ScenePath("/scene/objects/cube.mesh"),
            placement = Transform3(List(16) { if (it % 5 == 0) 1.0 else 0.0 }),
            fit = BuildVolumeFit.INSIDE,
            boundingSphere = BoundingSphere(Vector3(0.0, 0.0, 10.0), 17.32),
            rotationDegrees = Vector3(0.0, 0.0, 0.0),
            unscaledDimensions = ModelDimensions(20.0, 20.0, 20.0),
        )
        val CUBE = PlateObject.CalibrationCube(listOf(PlateInstance(INSPECTION)))

        /** The settings of the one plate of a plate state, as arranging sends them for its wipe tower. */
        val ONE_PLATE = listOf(ModelSettings())

        /** An engine that edits no layer heights; the tests change the plate alone. */
        val NO_LAYER_EDITOR = object : LayerHeightEditor {
            private val none = LayerEditingOutcome.Failure("No engine")

            override suspend fun begin(plate: List<PlacedModel>, index: Int, profiles: SlicingProfileSelection, plateSettings: ModelSettings) = none

            override suspend fun edit(action: LayerHeightEdit, z: Double, strength: Double, bandWidth: Double) = none

            override suspend fun adaptive(quality: Double) = none

            override suspend fun smooth(radius: Int, keepMin: Boolean) = none

            override suspend fun reset() = none

            override suspend fun accept() = none

            override suspend fun end() = Unit
        }
        val PLATE = PlateDescription(
            geometry = PlateGeometry(
                printableArea = listOf(Point2(0.0, 0.0), Point2(350.0, 0.0), Point2(350.0, 350.0), Point2(0.0, 350.0)),
                printableHeight = 350.0,
                plateTriangles = emptyList(),
                excludeTriangles = emptyList(),
                thinGridLines = emptyList(),
                boldGridLines = emptyList(),
                bedModel = null,
                bedTexture = null,
            ),
            filamentColor = ColorRgba(0.95f, 0.46f, 0.31f),
        )
        val REFERENCE = ExternalDocumentReference("content://model")
        val LOADED = LoadedObject(
            name = "a",
            source = ModelPath("/scene/objects/import-0-0-source.mesh"),
            frame = Transform3(List(16) { if (it % 5 == 0) 1.0 else 0.0 }),
            parts = listOf(
                ObjectPart(
                    shape = "",
                    type = VolumeType.PART,
                    mesh = ScenePath("/scene/objects/import-0-0-part-1.mesh"),
                    placement = Transform3(List(16) { if (it % 5 == 0) 1.0 else 0.0 }),
                    source = ModelPath("/scene/objects/import-0-0-part-1.mesh"),
                    name = "b",
                ),
            ),
            settings = ModelSettings(),
            volume = ObjectVolume("a body", ModelSettings(mapOf("extruder" to "2"))),
            instances = listOf(PlateInstance(INSPECTION.copy(mesh = ScenePath("/scene/objects/import-0-0.mesh")))),
        )
        val NOTICE = SettingsDialog("zero_volume", DialogIcon.INFO, emptyList(), listOf(OrcaText("Objects with zero volume removed")), false, null, null)
        val QUESTION = SettingsDialog("multipart_object", DialogIcon.WARNING, emptyList(), listOf(OrcaText("several objects")), true, null, null)
    }
}

/** The one copy of a test object, which every test but the instance ones has. */
private val PlateObject.inspection: ModelInspection get() = instances.first().inspection

private val PlateObject.autoDrop: Boolean get() = instances.first().autoDrop

private val PlateObject.printable: Boolean get() = instances.first().printable

private val PlateObject.placing: Boolean get() = instances.first().placing

/** The object with its one copy placed anew. */
private fun PlateObject.withInspection(inspection: ModelInspection): PlateObject =
    withInstance(0, instances.first().copy(inspection = inspection))

/** The tests name the one copy of an object by its mesh file. */
private operator fun PlacePlateObjectUseCase.invoke(mesh: ScenePath, placement: Transform3, manipulation: Manipulation = Manipulation.Move) =
    this(PlateInstanceId(mesh), placement, manipulation)

private operator fun SetPlateObjectAutoDropUseCase.invoke(mesh: ScenePath, autoDrop: Boolean) = this(PlateInstanceId(mesh), autoDrop)

private operator fun SetPlateObjectPrintableUseCase.invoke(mesh: ScenePath, printable: Boolean) = this(PlateInstanceId(mesh), printable)

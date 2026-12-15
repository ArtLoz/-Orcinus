package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.BoundingSphere
import app.orcinus.shadow.core.model.Imex
import app.orcinus.shadow.core.model.ImexModeChoice
import app.orcinus.shadow.core.model.ImexModeKind
import app.orcinus.shadow.core.model.Presets
import app.orcinus.shadow.core.model.ProfileId
import app.orcinus.shadow.core.model.SlicingProfileSelection
import app.orcinus.shadow.core.model.effectiveImexMode
import app.orcinus.shadow.core.model.imexMode
import app.orcinus.shadow.core.model.ImexModeRow
import app.orcinus.shadow.core.model.ImexModesTable
import app.orcinus.shadow.core.model.ImexRole
import app.orcinus.shadow.core.model.ImexSavedModes
import app.orcinus.shadow.core.model.imexGhostTooltip
import app.orcinus.shadow.core.model.parseImexHeadFilamentMap
import app.orcinus.shadow.core.model.resolveFilamentForHead
import app.orcinus.shadow.core.model.nextImexMode
import app.orcinus.shadow.core.model.withImexMode
import app.orcinus.shadow.core.model.PlateSettingsChoice
import app.orcinus.shadow.core.model.LayerSequence
import app.orcinus.shadow.core.model.WipeTower
import app.orcinus.shadow.core.model.plateSettingsChoice
import app.orcinus.shadow.core.model.withPlateSettingsChoice
import app.orcinus.shadow.core.model.withName
import app.orcinus.shadow.core.model.BuildVolumeFit
import app.orcinus.shadow.core.model.withInstances
import app.orcinus.shadow.core.model.ColorRgba
import app.orcinus.shadow.core.model.EnginePlate
import app.orcinus.shadow.core.model.ModelDimensions
import app.orcinus.shadow.core.model.ModelInspection
import app.orcinus.shadow.core.model.ModelSettings
import app.orcinus.shadow.core.model.OutputPath
import app.orcinus.shadow.core.model.PartPlate
import app.orcinus.shadow.core.model.PlateDescription
import app.orcinus.shadow.core.model.PlateGeometry
import app.orcinus.shadow.core.model.PlateGrid
import app.orcinus.shadow.core.model.PlateInstance
import app.orcinus.shadow.core.model.PlateInstanceId
import app.orcinus.shadow.core.model.listPlateOf
import app.orcinus.shadow.core.model.mesh
import app.orcinus.shadow.core.model.PlateObject
import app.orcinus.shadow.core.model.PlateSliceResult
import app.orcinus.shadow.core.model.PlateSlicing
import app.orcinus.shadow.core.model.PlateState
import app.orcinus.shadow.core.model.Point2
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.SliceJobId
import app.orcinus.shadow.core.model.SliceProgress
import app.orcinus.shadow.core.model.SliceStage
import app.orcinus.shadow.core.model.SliceStatistics
import app.orcinus.shadow.core.model.Transform3
import app.orcinus.shadow.core.model.Vector3
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

class PlatesTest {
    @Test
    fun `the plates stand in rows of the columns OrcaSlicer counts, a fifth of a plate apart`() {
        val grid = PlateGrid(AREA)
        assertEquals(listOf(1, 2, 2, 2, 3, 3, 3, 3, 3, 4), (1..10).map(PlateGrid::columns))
        assertEquals(Point2(420.0, 0.0), grid.originOf(1, 2))
        assertEquals(Point2(420.0, -420.0), grid.originOf(4, 5))
        // compute_origin_for_unprintable(): a full square of plates puts it in a new column.
        assertEquals(Point2(840.0, -420.0), grid.unprintableOrigin(4))
        assertEquals(Point2(0.0, -420.0), grid.unprintableOrigin(2))
    }

    @Test
    fun `a copy sinking below the plate stands on it by its part above the plate`() {
        // PartPlate::check_outside(): 3 mm below the plate, inside it, or over its edge.
        val grid = PlateGrid(AREA)
        val sinking = cubeAt(175.0, 175.0).instances.single().inspection.copy(boxCenter = Vector3(175.0, 175.0, 7.0))
        assertTrue(grid.contains(sinking, Point2(0.0, 0.0), 300.0))
        assertFalse(grid.contains(sinking.copy(boxCenter = Vector3(345.0, 175.0, 7.0)), Point2(0.0, 0.0), 300.0))
    }

    @Test
    fun `a plate that needs another column moves the plates and what stands on them`() {
        // The fourth plate of four stands in the second row; a fifth one makes three columns.
        val cube = cubeAt(420.0 + 175.0, -420.0 + 175.0)
        val repository = FakeRepository(state(listOf(cube), plates = 4, current = 3))

        AddPlateUseCase(repository)()

        val state = repository.state.value
        assertEquals(5, state.plates.size)
        assertEquals(4, state.currentPlate)
        assertEquals(175.0, state.objects.single().instances.single().inspection.placement.columns[12])
        assertEquals(-245.0, state.objects.single().instances.single().inspection.placement.columns[13])
        assertEquals(1, state.history.undo.size)
    }

    @Test
    fun `deleting a plate sends its objects off the plates and the next plate takes its place`() {
        val kept = ModelSettings(mapOf("curr_bed_type" to "High Temp Plate"))
        val cube = cubeAt(175.0, 175.0)
        val repository = FakeRepository(
            state(listOf(cube), plates = 2, current = 0).copy(plates = listOf(PartPlate(), PartPlate(settings = kept))),
        )

        DeletePlateUseCase(repository)(0)

        val state = repository.state.value
        assertEquals(1, state.plates.size)
        assertEquals(0, state.currentPlate)
        assertEquals(kept, state.plateSettings)
        // compute_origin_for_unprintable() of one plate: beside it.
        assertEquals(595.0, state.objects.single().instances.single().inspection.placement.columns[12])
    }

    @Test
    fun `another plate brings its own settings and G-code, and the one left keeps its own`() {
        val own = ModelSettings(mapOf("curr_bed_type" to "Textured PEI Plate"))
        val cube = cubeAt(175.0, 175.0)
        val sliced = PlateSliceResult(SliceJobId("first"), listOf(cube), OutputPath("/gcode/first.gcode"), SliceStatistics(1, 1, 1.0))
        val repository = FakeRepository(
            state(listOf(cube), plates = 2, current = 0).copy(plates = listOf(PartPlate(), PartPlate(settings = own)), result = sliced),
        )

        SelectPlateUseCase(repository)(1)
        val second = repository.state.value
        assertEquals(own, second.plateSettings)
        assertNull(second.result)

        // Once the engine knows the second plate, the first one can be selected again.
        repository.update { it.copy(enginePlate = EnginePlate(1, 2)) }
        SelectPlateUseCase(repository)(0)
        assertEquals(sliced, repository.state.value.result)
        assertEquals(ModelSettings(), repository.state.value.plateSettings)
    }

    @Test
    fun `arranging keeps the plates it needed and recycles the empty ones at the end`() {
        val first = cubeAt(175.0, 175.0)
        val third = cubeAt(175.0, -245.0)
        val arranged = state(listOf(first, third), plates = 1, current = 0).withArrangedPlates(4)

        // The third plate holds a cube, so the fourth goes and the second stays.
        assertEquals(3, arranged.plates.size)
        assertEquals(listOf(first, third), arranged.objects)
        assertEquals(1, state(listOf(first), plates = 1, current = 0).withArrangedPlates(3).plates.size)
    }

    @Test
    fun `a plate moved to the front takes its objects and settings, and the tower positions stay with the places`() {
        val tower = ModelSettings(mapOf("wipe_tower_x" to "10.000", "wipe_tower_y" to "20.000"))
        val named = PartPlate(name = "Brackets", settings = ModelSettings(mapOf("curr_bed_type" to "High Temp Plate")))
        val cube = cubeAt(420.0 + 175.0, 175.0)
        val repository = FakeRepository(
            state(listOf(cube), plates = 2, current = 0).copy(plates = listOf(PartPlate(settings = tower), named), plateSettings = tower),
        )

        MovePlateToFrontUseCase(repository)(1)

        val state = repository.state.value
        assertEquals(listOf("Brackets", ""), state.plates.map(PartPlate::name))
        assertEquals(0, state.currentPlate)
        assertEquals(ModelSettings(mapOf("curr_bed_type" to "High Temp Plate") + tower.values), state.plateSettings)
        assertEquals(175.0, state.objects.single().instances.single().inspection.placement.columns[12])
        assertEquals(1, state.history.undo.size)
    }

    @Test
    fun `the plate settings are written as OrcaSlicer's plate config keeps them, and read back`() {
        val choice = PlateSettingsChoice(
            printSequence = "by object",
            firstLayerSequence = listOf(2, 1),
            otherLayersSequence = listOf(LayerSequence(2, 10, listOf(2, 1)), LayerSequence(11, LayerSequence.END_LAYER, listOf(1, 2))),
        )
        val settings = ModelSettings(mapOf("wipe_tower_x" to "10.000")).withPlateSettingsChoice(choice)

        assertEquals("2,1", settings.values["first_layer_print_sequence"])
        assertEquals("2,10,2,1,11,2147483646,1,2", settings.values["other_layers_print_sequence"])
        assertEquals("2", settings.values["other_layers_print_sequence_nums"])
        assertEquals(choice, settings.plateSettingsChoice())
        assertEquals(ModelSettings(mapOf("wipe_tower_x" to "10.000")), settings.withPlateSettingsChoice(PlateSettingsChoice()))
    }

    @Test
    fun `spiral vase mode needs the user's agreement, which the objects on the plate follow`() {
        val repository = FakeRepository(state(listOf(cubeAt(175.0, 175.0), cubeAt(595.0, 175.0).withName("Other")), plates = 2, current = 0))

        SetPlateSettingsUseCase(repository)(PlateSettingsChoice(spiralMode = true), vaseSettingsAgreed = false)
        assertEquals(null, repository.state.value.plateSettings.plateSettingsChoice().spiralMode)

        SetPlateSettingsUseCase(repository)(PlateSettingsChoice(spiralMode = true), vaseSettingsAgreed = true)
        val state = repository.state.value
        assertEquals(true, state.plateSettings.plateSettingsChoice().spiralMode)
        assertEquals("1", state.objects[0].settings.values["wall_loops"])
        assertEquals("0%", state.objects[0].settings.values["sparse_infill_density"])
        assertEquals(ModelSettings(), state.objects[1].settings)
    }

    @Test
    fun `the plate menu selects the objects standing on the plate whole and deletes every one touching it`() {
        val inside = cubeAt(175.0, 175.0)
        val astride = cubeAt(345.0, 175.0, "astride")
        val other = cubeAt(595.0, 175.0, "other")
        val repository = FakeRepository(state(listOf(inside, astride, other), plates = 2, current = 0))

        // The list shows the cube over the plate's edge under "Outside".
        assertEquals(listOf(0, null, 1), repository.state.value.let { state -> state.objects.map(state::listPlateOf) })

        PlateObjectsUseCase(repository, DeletePlateObjectUseCase(repository)).selectCurrentPlate()
        assertEquals(setOf(PlateInstanceId(inside.mesh, 0)), repository.state.value.selectedInstances)

        PlateObjectsUseCase(repository, DeletePlateObjectUseCase(repository)).deleteCurrentPlate()
        assertEquals(listOf(other), repository.state.value.objects)
        assertEquals(emptySet(), repository.state.value.selectedInstances)
    }

    @Test
    fun `selecting another plate leaves the project as it was saved`() {
        val saved = state(listOf(cubeAt(175.0, 175.0), cubeAt(595.0, 175.0, "other")), plates = 2, current = 0)
            .let { it.copy(project = it.projectBaseline()) }
        val repository = FakeRepository(saved)

        SelectPlateUseCase(repository)(1)
        // The engine judges the copies against the second plate.
        repository.update { state ->
            state.copy(
                objects = state.objects.map { plateObject ->
                    plateObject.withInstances(
                        plateObject.instances.map { copy ->
                            val fit = if (copy.inspection.placement.columns[12] > 400.0) BuildVolumeFit.INSIDE else BuildVolumeFit.OUTSIDE
                            copy.copy(inspection = copy.inspection.copy(fit = fit))
                        },
                    )
                },
            )
        }

        assertFalse(repository.state.value.projectDirty)
    }

    @Test
    fun `the plate bar shows how far each plate is sliced, and the all plates item counts the plates that may be printed`() {
        val first = cubeAt(175.0, 175.0)
        val second = cubeAt(595.0, 175.0, "second")
        fun sliced(id: String, printReady: Boolean = true) =
            PlateSliceResult(SliceJobId(id), emptyList(), OutputPath("/gcode/$id.gcode"), SliceStatistics(10, 60, 100.0), printReady = printReady)
        val half = state(listOf(first, second), plates = 2, current = 0).copy(result = sliced("first"))
        assertEquals(listOf(PlateSliceState.SLICED, PlateSliceState.UNSLICED), half.plateSlices().map(PlateSlice::state))
        assertEquals(PlateSliceState.SLICING, half.allPlatesStats()?.state)
        assertEquals(1, half.allPlatesStats()?.sliced)

        val all = half.copy(plates = listOf(PartPlate(), PartPlate(result = sliced("second"))))
        assertEquals(PlateSliceState.SLICED, all.allPlatesStats()?.state)
        assertEquals(2, all.allPlatesStats()?.statistics?.size)

        // G-code that may not be printed fails its plate and the item, which is then not selected.
        val unprintable = all.copy(result = sliced("first", printReady = false), allPlatesStats = true)
        assertEquals(PlateSliceState.FAILED, unprintable.plateSlices()[0].state)
        assertEquals(PlateSliceState.FAILED, unprintable.allPlatesStats()?.state)
        assertFalse(unprintable.allPlatesStats()!!.selected)

        // A cube over the second plate's edge keeps it from being sliced while a printable cube stands inside it...
        val over = state(listOf(first, second, cubeAt(420.0 + 345.0, 175.0, "over")), plates = 2, current = 0)
        assertEquals(PlateSliceState.FAILED, over.plateSlices()[1].state)
        assertEquals(PlateSliceState.FAILED, over.allPlatesStats()?.state)
        // ...and a plate with nothing printable inside it has nothing to fail.
        val alone = state(listOf(first, cubeAt(420.0 + 345.0, 175.0, "over")), plates = 2, current = 0)
        assertEquals(PlateSliceState.UNSLICED, alone.plateSlices()[1].state)

        // The current plate's slice rises with its progress.
        val job = SliceJobId("job")
        val slicing = state(listOf(first, second), plates = 2, current = 1).copy(slicing = PlateSlicing(job, SliceProgress(job, 0.4f, SliceStage.SLICING)))
        assertEquals(PlateSlice(PlateSliceState.SLICING, 0.4f), slicing.plateSlices()[1])
        // With objects on one plate alone there is no item.
        assertNull(state(listOf(first), plates = 2, current = 0).allPlatesStats())
    }

    @Test
    fun `the plate's IDEX mode is the process preset's on Primary, and its icon cycles the printer's modes`() {
        // set_imex_mode(): Primary erases the key, so the process preset's mode reaches the slicer.
        val copy = ModelSettings(mapOf("wipe_tower_x" to "10.000")).withImexMode("copy")
        assertEquals("copy", copy.values["imex_parallel_mode"])
        assertEquals(ModelSettings(mapOf("wipe_tower_x" to "10.000")), copy.withImexMode(Imex.PRIMARY))
        assertEquals("copy", copy.effectiveImexMode("mirror"))
        assertEquals("mirror", ModelSettings().effectiveImexMode("mirror"))
        assertEquals(Imex.PRIMARY, ModelSettings().effectiveImexMode(""))

        val modes = listOf(ImexModeChoice(Imex.PRIMARY, ImexModeKind.PRIMARY), ImexModeChoice("copy", ImexModeKind.COPY), ImexModeChoice("mirror", ImexModeKind.MIRROR))
        val presets = Presets(
            selection = SlicingProfileSelection(ProfileId("printer"), ProfileId("filament"), ProfileId("process")),
            setupRequired = false,
            printers = emptyList(),
            filaments = emptyList(),
            processes = emptyList(),
            nozzleDiameters = emptyList(),
            nozzleDiameter = "",
            imexModes = modes,
        )
        val repository = FakeRepository(state(listOf(cubeAt(175.0, 175.0)), plates = 2, current = 0).copy(presets = presets))
        val useCase = SetPlateImexModeUseCase(repository)

        // A plate that is not the current one is left alone.
        useCase.cycle(1)
        assertEquals(Imex.PRIMARY, repository.state.value.plateSettings.imexMode())
        useCase.cycle(0)
        assertEquals("copy", repository.state.value.plateSettings.imexMode())
        assertEquals(1, repository.state.value.history.undo.size)
        useCase.cycle(0)
        useCase.cycle(0)
        assertEquals(ModelSettings(), repository.state.value.plateSettings)
        useCase("mirror")
        assertEquals("mirror", repository.state.value.plateSettings.imexMode())
        // A mode the table lost cycles to the first.
        assertEquals(Imex.PRIMARY, modes.nextImexMode("gone"))
    }

    @Test
    fun `the IDEX modes editor cycles roles, names rows and reports a deleted row's names`() {
        // load_from_config(): the Primary row first; a legacy bare index is Primary (roles_for_mode()).
        val table = ImexModesTable.load(
            names = listOf("copy", Imex.PRIMARY, "copy"),
            tools = listOf("0,1", "0:P"),
            gcodes = listOf("COPY"),
            columns = 2,
            gantries = 2,
            layout = 0,
        )
        assertEquals(listOf(Imex.PRIMARY, "copy", "copy"), table.rows.map(ImexModeRow::name))
        assertEquals(mapOf(0 to ImexRole.PRIMARY, 1 to ImexRole.COPY), table.rows[1].roles)
        // A row the tools array is too short for takes tool 1 as Primary.
        assertEquals(mapOf(0 to ImexRole.PRIMARY), table.rows[2].roles)
        assertEquals(Triple(listOf(Imex.PRIMARY, "copy", "copy"), listOf("0:P", "0:P,1:C", "0:P"), listOf("", "COPY", "")), table.modeData())

        // The tile cycle: Copy -> Mirror -> Span (a second gantry, the primary's row) -> Inactive.
        var cycled = table.cycleTile(1, 1)
        assertEquals(ImexRole.MIRROR, cycled.rows[1].roles[1])
        cycled = cycled.cycleTile(1, 1)
        assertEquals(ImexRole.SPAN, cycled.rows[1].roles[1])
        cycled = cycled.cycleTile(1, 1)
        assertNull(cycled.rows[1].roles[1])
        // Span is not offered off the primary's gantry, Primary not while a tile holds it.
        assertEquals(ImexRole.COPY, table.cycleTile(1, 2).rows[1].roles[2])
        assertEquals(ImexRole.MIRROR, table.cycleTile(1, 2).cycleTile(1, 2).rows[1].roles[2])
        assertNull(table.cycleTile(1, 2).cycleTile(1, 2).cycleTile(1, 2).rows[1].roles[2])
        // The Primary row and the tile that holds Primary take no tap.
        assertEquals(table, table.cycleTile(0, 1))
        assertEquals(table, table.cycleTile(1, 0))
        // Rows are laid out rear first, tool 1 at the front left.
        assertEquals(listOf(listOf(2, 3), listOf(0, 1)), table.gridRows())
        assertEquals(listOf(listOf(1, 0), listOf(3, 2)), table.copy(layout = 3).gridRows())

        // fix_row_name(): a duplicate takes the next free number, the reserved name a generated one.
        assertEquals("copy 2", table.fixedRowName(2))
        assertNull(table.fixedRowName(0))
        val renamed = table.copy(rows = table.rows.mapIndexed { at, row -> if (at == 2) row.copy(name = "Primary") else row })
        assertEquals("Mode 2", renamed.fixedRowName(2))
        // suggested_mode_names(): the four-tool grid's names that no other row takes.
        assertEquals(listOf("mirror", "iq-copy", "iq-mirror", "mc-copy", "mc-mirror"), table.suggestedModeNames(skip = 2))
        assertEquals("Mode 2", table.withAddedRow().rows.last().name)

        // remove_row(): both names the row had, less one another row still carries.
        val edited = table.copy(rows = table.rows.mapIndexed { at, row -> if (at == 1) row.copy(name = "mc-copy") else row })
        val (remaining, removed) = edited.withoutRow(1)
        assertEquals(2, remaining.rows.size)
        assertEquals(listOf("mc-copy"), removed)
        assertEquals(table to emptyList<String>(), table.withoutRow(0))

        // row_differs_from_parent() and reset_row_to_parent() against the saved table.
        val saved = ImexSavedModes(listOf(Imex.PRIMARY, "copy"), listOf("0:P", "0:P,1:C"), listOf("", "COPY"))
        assertEquals(false, table.rowDiffersFromSaved(1, saved))
        assertEquals(true, cycled.rowDiffersFromSaved(1, saved))
        assertEquals(false, cycled.rowDiffersFromSaved(2, saved))
        val reset = cycled.withRowReset(1, saved).rows[1]
        assertEquals(table.rows[1].roles, reset.roles)
        assertEquals("COPY", reset.gcode)
        // The saved name yields to the row that carries it now (fix_row_name()).
        assertEquals("copy 2", reset.name)
    }

    @Test
    fun `a ghost's filament picker routes the plate's head, erasing the printer's own routing`() {
        // parse_imex_head_filament_map() and resolve_filament_for_head(): an override outside the
        // nozzle map falls back to the printer's routing.
        assertEquals(mapOf(1 to 3), parseImexHeadFilamentMap(" 1:3, x:2, 2:0"))
        val pem = listOf(0, 1, 1)
        assertEquals(1, resolveFilamentForHead(emptyMap(), pem, 1))
        assertEquals(2, resolveFilamentForHead(mapOf(1 to 3), pem, 1))
        assertEquals(1, resolveFilamentForHead(mapOf(1 to 9), pem, 1))
        assertEquals(-1, resolveFilamentForHead(emptyMap(), pem, 2))
        val tooltip = imexGhostTooltip(1, pem, emptyMap(), listOf("#FF0000", "#00FF00", "#0000FF"))
        assertEquals(2, tooltip.slot)
        assertEquals(listOf(2, 3), tooltip.lanes)
        assertEquals(2, tooltip.selected)
        assertEquals(true, tooltip.picks)
        assertEquals(-1, imexGhostTooltip(2, pem, emptyMap(), emptyList()).slot)

        val presets = Presets(
            selection = SlicingProfileSelection(ProfileId("printer"), ProfileId("filament"), ProfileId("process")),
            setupRequired = false,
            printers = emptyList(),
            filaments = emptyList(),
            processes = emptyList(),
            nozzleDiameters = emptyList(),
            nozzleDiameter = "",
            imexPhysicalExtruderMap = pem,
        )
        val repository = FakeRepository(state(listOf(cubeAt(175.0, 175.0)), plates = 1, current = 0).copy(presets = presets))
        val useCase = SetImexHeadFilamentUseCase(repository)
        useCase(1, 3)
        assertEquals("1:3", repository.state.value.plateSettings.values[Imex.HEAD_FILAMENT_MAP])
        assertEquals(1, repository.state.value.history.undo.size)
        // The printer's own lane for the head leaves no override behind.
        useCase(1, 2)
        assertEquals(ModelSettings(), repository.state.value.plateSettings)
    }

    private class FakeRepository(initial: PlateState) : PlateRepository {
        private val flow = MutableStateFlow(initial)
        override val state: StateFlow<PlateState> = flow
        override fun update(transform: (PlateState) -> PlateState) = flow.update(transform)
    }

    private companion object {
        val AREA = listOf(Point2(0.0, 0.0), Point2(350.0, 0.0), Point2(350.0, 350.0), Point2(0.0, 350.0))

        fun state(objects: List<PlateObject>, plates: Int, current: Int) = PlateState(
            plate = PlateDescription(
                PlateGeometry(AREA, 350.0, emptyList(), emptyList(), emptyList(), emptyList(), null, null),
                ColorRgba(1f, 1f, 1f),
            ),
            objects = objects,
            plates = List(plates) { PartPlate() },
            currentPlate = current,
            enginePlate = EnginePlate(current, plates),
        )

        fun cubeAt(x: Double, y: Double, mesh: String = "cube") = PlateObject.CalibrationCube(
            listOf(
                PlateInstance(
                    ModelInspection(
                        facetCount = 12,
                        dimensions = ModelDimensions(20.0, 20.0, 20.0),
                        boxCenter = Vector3(x, y, 10.0),
                        mesh = ScenePath("/scene/objects/$mesh.mesh"),
                        placement = Transform3(List(16) { if (it % 5 == 0) 1.0 else 0.0 }.toMutableList().also { it[12] = x; it[13] = y }),
                        fit = BuildVolumeFit.INSIDE,
                        boundingSphere = BoundingSphere(Vector3(x, y, 10.0), 17.32),
                        rotationDegrees = Vector3(0.0, 0.0, 0.0),
                        unscaledDimensions = ModelDimensions(20.0, 20.0, 20.0),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `the wipe tower dragged over the edge is pushed back inside the plate by its margin`() {
        val tower = WipeTower(shown = true, width = 30.0, depth = 20.0)
        val area = listOf(Point2(0.0, 0.0), Point2(350.0, 0.0), Point2(350.0, 350.0), Point2(0.0, 350.0))
        // Over the right and back edges: its far corner stops 2.5 mm inside.
        assertEquals(317.5 to 327.5, tower.movedInside(340.0, 345.0, area, 2.5))
        // Over the left and front edges.
        assertEquals(2.5 to 2.5, tower.movedInside(-10.0, -5.0, area, 2.5))
        // Inside, it stays.
        assertEquals(100.0 to 100.0, tower.movedInside(100.0, 100.0, area, 2.5))
        // A tower wider than the plate stays where it was put.
        assertEquals(-10.0 to 5.0, WipeTower(width = 400.0, depth = 20.0).movedInside(-10.0, 5.0, area, 2.5))
    }

    @Test
    fun `another printer with a smaller plate brings each plate's objects to its new centre and its tower to the default`() {
        // Two cubes on the first plate of a 350 mm bed, one on the second; the plates carry tower positions.
        val before = state(listOf(cubeAt(100.0, 100.0), cubeAt(140.0, 100.0, "b"), cubeAt(420.0 + 175.0, 175.0, "c")), plates = 2, current = 0)
            .copy(plateSettings = ModelSettings(mapOf("wipe_tower_x" to "15.000", "wipe_tower_y" to "250.000")))
        val smaller = listOf(Point2(0.0, 0.0), Point2(220.0, 0.0), Point2(220.0, 220.0), Point2(0.0, 220.0))
        val after = before.copy(plate = before.plate!!.copy(geometry = before.plate!!.geometry.copy(printableArea = smaller)))

        val moved = after.withPrinterPlates(before.plate)

        // The first pair spans 90..150 x 90..110: its centre goes to (110, 110).
        assertEquals(listOf(90.0, 130.0), moved.objects.take(2).map { it.instances.single().inspection.boxCenter.x })
        assertEquals(110.0, moved.objects[0].instances.single().inspection.boxCenter.y)
        // The second plate stands 264 mm to the right now: its cube goes to its centre.
        assertEquals(264.0 + 110.0, moved.objects[2].instances.single().inspection.boxCenter.x)
        assertEquals(264.0 + 110.0, moved.objects[2].instances.single().inspection.placement.columns[12])
        assertTrue(moved.plateSettings.values.isEmpty())
        assertEquals(1, moved.history.undo.size)
        // The same plate size moves nothing.
        assertEquals(before.objects, before.withPrinterPlates(before.plate).objects)
    }
}

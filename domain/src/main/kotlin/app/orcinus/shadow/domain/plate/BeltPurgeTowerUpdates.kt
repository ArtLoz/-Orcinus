package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.BeltPurgeTowerOutcome
import app.orcinus.shadow.core.model.EnginePlate
import app.orcinus.shadow.core.model.ModelSettings
import app.orcinus.shadow.core.model.PlacedModel
import app.orcinus.shadow.core.model.PlateObject
import app.orcinus.shadow.core.model.PlateState
import app.orcinus.shadow.core.model.SlicingProfileSelection
import app.orcinus.shadow.core.model.mesh
import app.orcinus.shadow.domain.placed
import app.orcinus.shadow.slicing.api.PlateInspector
import app.orcinus.shadow.storage.api.SceneFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Plater::priv::ensure_belt_purge_tower(), which update_background_process()
 * runs before the plate is applied to its print: a belt printer routes the
 * purge of its filament changes into a prism of its own, a real object of the
 * plate that is sliced through the normal pipeline (BeltPurgeTower.cpp). Every
 * plate whose parts print with more than one filament gets one, kept in sync
 * with the presets, the plate's settings and what stands on the plates; the
 * app asks the engine on the same changes the desktop app updates its print on.
 *
 * The prisms are auto-managed: like the desktop app, which changes its model
 * without an undo snapshot, the change is not a step of Undo, and a project
 * that needed no save still needs none. A prism the user moved stays where it
 * was put until the inputs it was made from change ([signatures]).
 */
class BeltPurgeTowerUpdates(
    private val inspector: PlateInspector,
    private val sceneFiles: SceneFiles,
    private val repository: PlateRepository,
    private val applicationScope: CoroutineScope,
) {
    private data class Input(
        val objects: List<PlacedModel>,
        val profiles: SlicingProfileSelection?,
        val plateSettings: ModelSettings,
        val presetValues: List<List<String>?>,
        /** The plates the engine knows of, every one of which gets its prism. */
        val plate: EnginePlate,
        /** A change of the plate that runs is left to finish; the prisms follow it. */
        val busy: Boolean,
    )

    /** m_belt_purge_sigs: the inputs each plate's prism was last made from, as the engine keeps them. */
    private var signatures: List<Long> = emptyList()

    fun start() {
        applicationScope.launch {
            repository.state
                .map { state ->
                    Input(
                        state.objects.map(PlateObject::placed),
                        state.profiles,
                        state.plateSettings,
                        state.presetValues(),
                        state.enginePlate,
                        state.busy,
                    )
                }
                .distinctUntilChanged()
                .collect { input -> ensure(input) }
        }
    }

    private suspend fun ensure(input: Input) {
        val profiles = input.profiles ?: return
        if (input.busy) return
        if (input.objects.isEmpty()) {
            signatures = emptyList()
            return
        }
        val prefix = sceneFiles.newImportPrefix()
        val outcome = try {
            inspector.ensureBeltPurgeTower(input.objects, profiles, input.plateSettings, signatures, prefix)
        } catch (error: IllegalStateException) {
            BeltPurgeTowerOutcome.Failure(error.message.orEmpty())
        }
        if (outcome !is BeltPurgeTowerOutcome.Success) {
            sceneFiles.deleteImport(prefix)
            return
        }
        if (!outcome.changed) {
            signatures = outcome.signatures
            sceneFiles.deleteImport(prefix)
            return
        }
        var applied = false
        repository.update { state ->
            applied = false
            // The plate changed meanwhile: its own change asks again.
            if (state.busy || state.profiles != profiles || state.objects.map(PlateObject::placed) != input.objects) return@update state
            applied = true
            state.withBeltPurgeTowers(outcome)
        }
        if (applied) signatures = outcome.signatures else sceneFiles.deleteImport(prefix)
    }
}

/**
 * The prisms of [outcome] applied: the removed ones leave the plate (and the
 * selection), the new ones join the end of its list (add_object_to_list()
 * without selecting them), and G-code sliced before no longer applies. A
 * project that needed no save still needs none.
 */
internal fun PlateState.withBeltPurgeTowers(outcome: BeltPurgeTowerOutcome.Success): PlateState {
    val removed = outcome.removed.toSet()
    val gone = objects.filterIndexed { index, _ -> index in removed }.mapTo(HashSet(), PlateObject::mesh)
    // The name is the object's own: no file names its G-code.
    val added = outcome.added.map { it.toPlateObject(it.name) }
    val changed = copy(
        objects = objects.filterIndexed { index, _ -> index !in removed } + added,
        selectedInstances = selectedInstances.filterTo(LinkedHashSet()) { it.mesh !in gone },
        selectedPart = selectedPart?.takeUnless { it.mesh in gone },
        selectedPartGroup = selectedPartGroup.filterTo(LinkedHashSet()) { it.mesh !in gone },
        selectedRange = selectedRange?.takeUnless { it.mesh in gone },
        selectedRangeGroup = selectedRangeGroup.filterTo(LinkedHashSet()) { it.mesh !in gone },
        selectedConnectors = selectedConnectors?.takeUnless { it.mesh in gone },
        result = null,
    )
    return if (projectUpToDate) changed.copy(project = changed.project.copy(baseline = changed.projectContent())) else changed
}

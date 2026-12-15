package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.DialogIcon
import app.orcinus.shadow.core.model.ModelLoadOutcome
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.SettingsDialog
import app.orcinus.shadow.core.model.ObjectPartId
import app.orcinus.shadow.core.model.PlateInstanceId
import app.orcinus.shadow.core.model.PlateProblem
import app.orcinus.shadow.core.model.PlateProblemKind
import app.orcinus.shadow.core.model.SlicingProfileSelection
import app.orcinus.shadow.core.model.VolumeType
import app.orcinus.shadow.core.model.isPreciseSeam
import app.orcinus.shadow.core.model.mesh
import app.orcinus.shadow.core.model.placing
import app.orcinus.shadow.core.model.preciseSeamGroupChanged
import app.orcinus.shadow.core.model.sortRank
import app.orcinus.shadow.core.model.volumeAt
import app.orcinus.shadow.domain.placed
import app.orcinus.shadow.slicing.api.PlateInspector
import app.orcinus.shadow.storage.api.SceneFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The part menu's "Change type" (ObjectList::set_volume_type): the volume
 * takes another type, the object's volumes are sorted by type, and the list
 * selects the volume in its new place, as one step of Undo ("Change part
 * type"). OrcaSlicer refuses to change the object's last solid part; its
 * message box says so. With preserveSubtype, as "Change type" calls it, its
 * "Precise Seam" entry (a Seam Center) leaves a Precise Seam modifier's
 * subtype alone; the "Precise Seam Type" submenu sets the subtype as picked.
 */
class ChangeVolumeTypeUseCase(
    private val inspector: PlateInspector,
    private val sceneFiles: SceneFiles,
    private val repository: PlateRepository,
    private val applicationScope: CoroutineScope,
) {
    operator fun invoke(id: ObjectPartId, type: VolumeType, preserveSubtype: Boolean = true) {
        var profiles: SlicingProfileSelection? = null
        repository.update { state ->
            profiles = null
            val target = state.objects.withMesh(id.mesh)
            val volume = target?.volumeAt(id.index)
            if (state.busy || state.profiles == null || volume == null || target.placing) return@update state
            if (volume.type == effectiveType(volume.type, type, preserveSubtype) || (refusedByEmboss(type) && volume.emboss != null)) return@update state
            profiles = state.profiles
            state.copy(editing = true, problem = null)
        }
        val selection = profiles ?: return
        applicationScope.launch {
            val plate = repository.state.value.objects
            val index = plate.indexOfFirst { it.mesh == id.mesh }
            val old = plate.getOrNull(index)
            val prefix = sceneFiles.newImportPrefix()
            val outcome = if (old == null) {
                ModelLoadOutcome.Failure("The object is not on the plate")
            } else {
                try {
                    inspector.setVolumeType(plate.map { it.placed() }, index, id.index, type, selection, prefix)
                } catch (cancellation: CancellationException) {
                    sceneFiles.deleteImport(prefix)
                    repository.update { it.copy(editing = false) }
                    throw cancellation
                } catch (error: Exception) {
                    ModelLoadOutcome.Failure(error.message.orEmpty())
                }
            }
            val success = outcome as? ModelLoadOutcome.Success
            val changed = old?.let { success?.objects?.singleOrNull()?.toPlateObjectOf(it) }
            if (changed == null) sceneFiles.deleteImport(prefix)
            repository.update { state ->
                val done = state.copy(editing = false, plateNotices = state.plateNotices + outcome.notices)
                when {
                    outcome is ModelLoadOutcome.Failure -> done.copy(problem = PlateProblem(PlateProblemKind.PLACEMENT_FAILED, outcome.message))
                    changed == null || state.objects.withMesh(id.mesh) == null -> done
                    else -> done.recorded().copy(
                        objects = state.objects.map { if (it.mesh == id.mesh) changed else it },
                        selectedInstances = setOf(PlateInstanceId(changed.mesh)),
                        selectedPart = success?.selectedVolume?.takeIf { it >= 0 }?.let { ObjectPartId(changed.mesh, it) },
                        selectedRange = null,
                        result = null,
                    )
                }
            }
        }
    }

    /**
     * ObjectList::set_volume_type() of several volumes of one object: none
     * of them a text or an SVG for a support blocker or enforcer or a Precise
     * Seam modifier, and not every solid part of the object, which OrcaSlicer
     * refuses with its message; they take [type] as one step of Undo ("Change
     * part type"), the volumes are sorted by type, and the list selects them
     * in their new places. The engine changes one volume at a time: those of
     * a lower type from the last on and those of a higher one from the first
     * on, so that each sorting leaves them in the order OrcaSlicer's single
     * sort does; then, in the order of the selection, those that cross into
     * or out of the Precise Seam modifiers or between their strong and weak
     * groups, which OrcaSlicer moves to the end of the volumes before its sort
     * (move_volume_to_end()).
     */
    fun all(ids: List<ObjectPartId>, type: VolumeType, preserveSubtype: Boolean = true) {
        if (ids.size < 2) return ids.firstOrNull()?.let { invoke(it, type, preserveSubtype) } ?: Unit
        val mesh = ids.first().mesh
        var request: Pair<SlicingProfileSelection, List<VolumeType>>? = null
        repository.update { state ->
            request = null
            val target = state.objects.withMesh(mesh)
            val profiles = state.profiles
            if (state.busy || profiles == null || target == null || target.placing || ids.any { it.mesh != mesh }) return@update state
            val types = (0..target.parts.size).map { target.volumeAt(it)?.type ?: VolumeType.PART }
            val parts = ids.mapNotNull { target.volumeAt(it.index) }
            if (parts.size != ids.size || (refusedByEmboss(type) && parts.any { it.emboss != null }) ||
                parts.none { it.type != effectiveType(it.type, type, preserveSubtype) }
            ) {
                return@update state
            }
            if (type != VolumeType.PART && parts.count { it.type == VolumeType.PART } == types.count { it == VolumeType.PART }) {
                return@update state.copy(plateNotices = state.plateNotices + LAST_SOLID_PART)
            }
            request = profiles to types
            state.copy(editing = true, problem = null)
        }
        val (profiles, before) = request ?: return
        val targets = ids.map { it.index }.distinct()
        val after = targets.associateWith { effectiveType(before[it], type, preserveSubtype) }
        val changing = targets.filter { before[it] != after.getValue(it) }
        val crossing = changing.filter { preciseSeamGroupChanged(before[it], after.getValue(it)) }
        val staying = changing - crossing.toSet()
        val lower = staying.filter { before[it].sortRank < after.getValue(it).sortRank }.sortedDescending()
        val higher = staying.filter { before[it].sortRank >= after.getValue(it).sortRank }.sorted()
        applicationScope.launch {
            // Where every volume is, by its place before the change; ModelObject::sort_volumes(true) is a stable sort by type
            // that keeps the order of the Precise Seam modifiers within their strong and weak groups (VolumeType.sortRank).
            val types = before.toMutableList()
            var order = before.indices.toList()
            var current = mesh
            var recorded = false
            try {
                for (volume in lower + higher + crossing) {
                    val plate = repository.state.value.objects
                    val index = plate.indexOfFirst { it.mesh == current }
                    val old = plate.getOrNull(index) ?: break
                    val prefix = sceneFiles.newImportPrefix()
                    val outcome = try {
                        inspector.setVolumeType(plate.map { it.placed() }, index, order.indexOf(volume), after.getValue(volume), profiles, prefix)
                    } catch (cancellation: CancellationException) {
                        sceneFiles.deleteImport(prefix)
                        throw cancellation
                    } catch (error: Exception) {
                        ModelLoadOutcome.Failure(error.message.orEmpty())
                    }
                    val changed = (outcome as? ModelLoadOutcome.Success)?.objects?.singleOrNull()?.toPlateObjectOf(old)
                    if (changed == null) {
                        sceneFiles.deleteImport(prefix)
                        repository.update { state ->
                            val informed = state.copy(plateNotices = state.plateNotices + outcome.notices)
                            if (outcome is ModelLoadOutcome.Failure) informed.copy(problem = PlateProblem(PlateProblemKind.PLACEMENT_FAILED, outcome.message)) else informed
                        }
                        break
                    }
                    types[volume] = after.getValue(volume)
                    if (volume in crossing) order = order - volume + volume
                    order = order.sortedBy { types[it].sortRank }
                    val selected = targets.map { ObjectPartId(changed.mesh, order.indexOf(it)) }
                    repository.update { state ->
                        if (state.objects.withMesh(current) == null) return@update state
                        (if (recorded) state else state.recorded()).copy(
                            objects = state.objects.map { if (it.mesh == current) changed else it },
                            plateNotices = state.plateNotices + outcome.notices,
                            selectedInstances = setOf(PlateInstanceId(changed.mesh)),
                            selectedPart = selected.first(),
                            selectedPartGroup = selected.toSet(),
                            selectedRange = null,
                            result = null,
                        )
                    }
                    recorded = true
                    current = changed.mesh
                }
            } finally {
                repository.update { it.copy(editing = false) }
            }
        }
    }
}

/**
 * set_volume_type()'s effective_new_type(): with preserve_ps_subtype, the
 * "Precise Seam" entry (a Seam Center) keeps the subtype of a volume that is
 * a Precise Seam modifier already.
 */
private fun effectiveType(old: VolumeType, type: VolumeType, preserveSubtype: Boolean): VolumeType =
    if (preserveSubtype && type == VolumeType.PRECISE_SEAM_CENTER && old.isPreciseSeam) old else type

/** A type set_volume_type() refuses a text or an SVG: a support blocker or enforcer, or a Precise Seam modifier. */
private fun refusedByEmboss(type: VolumeType): Boolean =
    type == VolumeType.SUPPORT_BLOCKER || type == VolumeType.SUPPORT_ENFORCER || type.isPreciseSeam

/** set_volume_type()'s show_error() when every solid part of an object would change. */
private val LAST_SOLID_PART = SettingsDialog(
    id = "last_solid_part",
    icon = DialogIcon.ERROR,
    title = emptyList(),
    text = listOf(OrcaText("The type of the last solid object part cannot be changed.")),
    question = false,
    yes = null,
    no = null,
)

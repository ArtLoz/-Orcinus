package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.AppConfigKeys
import app.orcinus.shadow.core.model.Imex
import app.orcinus.shadow.core.model.ImexPlateWarnings
import app.orcinus.shadow.core.model.ImexSliceWarning
import app.orcinus.shadow.core.model.PlateObject
import app.orcinus.shadow.core.model.PlateState
import app.orcinus.shadow.core.model.effectiveImexMode
import app.orcinus.shadow.core.model.firstFilamentForPhysicalHead
import app.orcinus.shadow.core.model.imexHeadFilamentMap
import app.orcinus.shadow.core.model.imexMode
import app.orcinus.shadow.core.model.nextImexMode
import app.orcinus.shadow.core.model.partPlates
import app.orcinus.shadow.core.model.withImexHeadFilamentMap
import app.orcinus.shadow.core.model.withImexMode
import app.orcinus.shadow.domain.placed
import app.orcinus.shadow.domain.preferences.AppPreferences
import app.orcinus.shadow.slicing.api.PlateInspector
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The IDEX/IQEX mode of the current plate (Plater::select_plate_by_hover_id()
 * of PLATE_IMEX_MODE_ID): the menu sets a mode, a tap on the plate's mode icon
 * takes the next one (a left click cycles imex_plate_mode_choices()). The undo
 * stack takes "set imex mode", the project's presets count as changed
 * (update_project_dirty_from_presets()), and the plate's G-code no longer
 * applies (PartPlate::set_imex_mode()).
 */
class SetPlateImexModeUseCase(private val repository: PlateRepository) {
    /** The current plate set to [mode]. */
    operator fun invoke(mode: String) = repository.update { state -> state.withPlateImexMode(mode) }

    /** The plate at [index], once it is the current one, set to the mode after its own. */
    fun cycle(index: Int) = repository.update { state ->
        if (state.currentPlate != index) return@update state
        val next = state.presets?.imexModes.orEmpty().nextImexMode(state.plateSettings.imexMode()) ?: return@update state
        state.withPlateImexMode(next)
    }

    private fun PlateState.withPlateImexMode(mode: String): PlateState {
        if (!canChangePlates) return this
        val settings = plateSettings.withImexMode(mode)
        if (settings == plateSettings) return this
        return recorded().copy(plateSettings = settings, result = null).withOtherChanges()
    }
}

/**
 * IMEXFilamentPickerPopover::on_filament_selected() of a ghost of the current
 * plate (Plater::on_imex_ghost_click()): the plate's physical [head] prints
 * filament [slot] (from 1). Picking the printer's own routing for the head
 * (first_filament_for_physical_head()) erases its override, so the 3MF carries
 * no no-op one (PartPlate::set_imex_head_filament_map()). The undo stack takes
 * "edit imex head filament", the project counts as changed and the plate's
 * G-code no longer applies.
 */
class SetImexHeadFilamentUseCase(private val repository: PlateRepository) {
    operator fun invoke(head: Int, slot: Int) = repository.update { state ->
        if (!state.canChangePlates) return@update state
        val pem = state.presets?.imexPhysicalExtruderMap.orEmpty()
        val map = state.plateSettings.imexHeadFilamentMap().toMutableMap()
        val defaultLogical = firstFilamentForPhysicalHead(pem, head)
        if (defaultLogical >= 0 && slot == defaultLogical + 1) map.remove(head) else map[head] = slot
        val settings = state.plateSettings.withImexHeadFilamentMap(map)
        if (settings == state.plateSettings) return@update state
        state.recorded().copy(plateSettings = settings, result = null).withOtherChanges()
    }
}

/**
 * Plater's on_action_slice_plate() and on_action_slice_all() before they
 * slice: unless the printer tab's "Pre-slice warnings" is off
 * (imex_pre_slice_warnings), the plates in a parallel IDEX/IQEX mode are
 * checked (collect_imex_warnings()) and their concerns asked about
 * ([question]), with "Don't show these warnings again".
 */
class ImexSliceWarnings(
    private val inspector: PlateInspector,
    private val preferences: AppPreferences,
    private val repository: PlateRepository,
) {
    private val state = MutableStateFlow<ImexSliceWarning?>(null)
    val question: StateFlow<ImexSliceWarning?> = state.asStateFlow()

    private var reply: CompletableDeferred<Pair<Boolean, Boolean>?>? = null

    /**
     * Whether the engine is asked before [all] plates, or the current one,
     * slice: the warnings are on and a plate to slice prints in a parallel
     * mode, its own or the process preset's; collect_imex_warnings() returns
     * nothing for the others.
     */
    fun concerns(all: Boolean): Boolean {
        if (preferences.values.value[AppConfigKeys.IMEX_PRE_SLICE_WARNINGS] == "false") return false
        return repository.state.value.parallelPlates(all).isNotEmpty()
    }

    /** Whether slicing goes on: nothing to warn of, or the user said Yes. */
    suspend fun proceed(all: Boolean): Boolean {
        if (!concerns(all)) return true
        val plate = repository.state.value
        val profiles = plate.profiles ?: return true
        val asked = plate.parallelPlates(all)
        val warnings = inspector.imexPreSliceWarnings(plate.objects.map(PlateObject::placed), profiles, plate.partPlates().map { it.settings }, asked)
        val concerns = asked.zip(warnings).filter { (_, texts) -> texts.isNotEmpty() }.map { (index, texts) -> ImexPlateWarnings(index + 1, texts) }
        if (concerns.isEmpty()) return true
        reply?.complete(null)
        val answer = CompletableDeferred<Pair<Boolean, Boolean>?>()
        reply = answer
        state.value = ImexSliceWarning(all, concerns)
        val (yes, dontShowAgain) = try {
            answer.await()
        } finally {
            if (reply === answer) {
                reply = null
                state.value = null
            }
        } ?: return false
        if (dontShowAgain) preferences.set(AppConfigKeys.IMEX_PRE_SLICE_WARNINGS, "false")
        return yes
    }

    /** RichMessageDialog's Yes or No, and its "Don't show these warnings again". */
    fun answer(yes: Boolean, dontShowAgain: Boolean) {
        reply?.complete(yes to dontShowAgain)
    }

    /** The plates to slice that print in a parallel mode, by index. */
    private fun PlateState.parallelPlates(all: Boolean): List<Int> {
        val plates = partPlates()
        val process = presets?.imexProcessMode.orEmpty()
        val slicing = if (all) plates.indices.toList() else listOf(currentPlate)
        return slicing.filter { index -> plates.getOrNull(index)?.settings?.effectiveImexMode(process)?.let { it != Imex.PRIMARY } == true }
    }
}

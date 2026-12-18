package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.ObjectMass
import app.orcinus.shadow.core.model.PlacedModel
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.SlicingProfileSelection
import app.orcinus.shadow.domain.placed
import app.orcinus.shadow.domain.preferences.AppPreferences
import app.orcinus.shadow.slicing.api.PlateInspector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch

/**
 * GLCanvas3D::CenterOfMass::render() weighs the objects for every frame while
 * "Center of mass" is on, from the meshes and the filament densities, which
 * Plater::on_config_change() redraws for when filament_density changes. The
 * app asks the engine whenever the objects, the presets or their values
 * change while the markers show, in the objects' own coordinates, so a copy
 * that only moves keeps what its object weighs; the plate keeps the answer.
 */
class CenterOfMassUpdates(
    private val inspector: PlateInspector,
    private val repository: PlateRepository,
    private val preferences: AppPreferences,
    private val applicationScope: CoroutineScope,
) {
    private data class Input(
        val shown: Boolean,
        val objects: List<PlacedModel>,
        val profiles: SlicingProfileSelection?,
        val presetValues: List<List<String>?>,
    ) {
        /** What the masses depend on: the copies' placements are left out. */
        val weighed get() = copy(objects = objects.map { it.copy(instances = emptyList()) })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start() {
        applicationScope.launch {
            combine(repository.state, preferences.canvas) { state, canvas ->
                Input(canvas.centerOfMass, state.objects.map { it.placed() }, state.profiles, state.presetValues())
            }
                .distinctUntilChangedBy(Input::weighed)
                .mapLatest { input ->
                    val profiles = input.profiles
                    if (!input.shown || profiles == null || input.objects.isEmpty()) {
                        emptyMap()
                    } else {
                        inspector.objectMasses(input.objects, profiles)
                            ?.takeIf { it.size == input.objects.size }
                            ?.let { masses -> input.objects.map(PlacedModel::mesh).zip(masses).toMap() }
                            .orEmpty()
                    }
                }
                .collect { masses: Map<ScenePath, ObjectMass> ->
                    repository.update { state -> if (state.objectMasses == masses) state else state.copy(objectMasses = masses) }
                }
        }
    }
}

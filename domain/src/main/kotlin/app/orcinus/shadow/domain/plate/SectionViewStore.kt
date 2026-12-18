package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.ClippingPlane
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.SectionView
import app.orcinus.shadow.core.model.Vector3
import app.orcinus.shadow.domain.placed
import app.orcinus.shadow.slicing.api.PlateInspector
import app.orcinus.shadow.storage.api.SceneFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The canvas section view (GLCanvas3D::SectionView): one the Prepare and
 * Preview pages share (Plater's share_section_view()), as long as the app
 * runs; the assembly view keeps one of its own.
 */
class SectionViewStore {
    private val state = MutableStateFlow(SectionView())
    val section: StateFlow<SectionView> = state.asStateFlow()

    /** set_section_view_ratio(). */
    fun setRatio(ratio: Double) = state.update { it.withRatio(ratio) }

    /** toggle_section_view(). */
    fun toggle() = state.update(SectionView::toggled)

    /** "Set viewing angle": the view aims the plane along its camera. */
    fun alignToCamera() = state.update(SectionView::aimedAgain)

    /** The camera's direction the view aimed the plane along (-get_dir_forward()). */
    fun aimed(normal: Vector3) = state.update { it.copy(normal = normal) }
}

/**
 * GLCanvas3D::_render_section_view_caps(): the cut faces of every model part
 * of every copy at the canvas section view's [ClippingPlane], kept above the
 * plate, as a mesh named anew each time; the one shown before goes. Null
 * while the plane meets nothing.
 */
class SectionViewCutUseCase(
    private val inspector: PlateInspector,
    private val sceneFiles: SceneFiles,
    private val repository: PlateRepository,
) {
    private var prefix: ScenePath? = null
    private var made = 0
    private var shown: ScenePath? = null

    suspend fun cut(plane: ClippingPlane): ScenePath? {
        val state = repository.state.value
        val profiles = state.profiles ?: return null
        val base = prefix ?: sceneFiles.newCutMeshes().also { prefix = it }
        val path = ScenePath("${base.value}-${made++}-section-view.mesh")
        val cut = inspector.sectionViewCut(state.objects.map { it.placed() }, profiles, plane, path)
        shown?.takeIf { it != cut }?.let(sceneFiles::deleteObjectMesh)
        shown = cut
        return cut
    }

    /** The section view switched off: its cut goes. */
    fun clear() {
        shown?.let(sceneFiles::deleteObjectMesh)
        shown = null
    }
}

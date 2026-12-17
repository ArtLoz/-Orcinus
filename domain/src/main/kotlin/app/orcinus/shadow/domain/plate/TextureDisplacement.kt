package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.ExternalDocumentReference
import app.orcinus.shadow.core.model.ModelImportOutcome
import app.orcinus.shadow.core.model.ModelLoadOutcome
import app.orcinus.shadow.core.model.PlateInstanceId
import app.orcinus.shadow.core.model.PlateObject
import app.orcinus.shadow.core.model.PlateProblem
import app.orcinus.shadow.core.model.PlateProblemKind
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.TextureDisplacementOutcome
import app.orcinus.shadow.core.model.TextureDisplacementPreviewOutcome
import app.orcinus.shadow.core.model.TextureImportOutcome
import app.orcinus.shadow.core.model.TextureJob
import app.orcinus.shadow.core.model.TextureLayerEdit
import app.orcinus.shadow.core.model.TextureLibraryEntry
import app.orcinus.shadow.core.model.mesh
import app.orcinus.shadow.core.model.withPainted
import app.orcinus.shadow.core.model.withParts
import app.orcinus.shadow.domain.ImportModelUseCase
import app.orcinus.shadow.domain.placed
import app.orcinus.shadow.slicing.api.TextureDisplacementEditor
import app.orcinus.shadow.storage.api.SceneFiles

/**
 * OrcaSlicer's texture displacement tool (GLGizmoTextureDisplacement): the
 * layer stack of the object the user picked, edited as the gizmo's controls
 * edit it, each edit one step of Undo kept with the object's painted files;
 * the "Normal" view of the bake; and Bake, which replaces the painted parts'
 * meshes with the relief (TextureDisplacementBakeJob, one step of Undo). The
 * layers' paint masks are painted with the painting tool of
 * PaintKind.TEXTURE_DISPLACEMENT, which is closed while an edit, the view or
 * the bake runs, so they read the paint as the object keeps it.
 */
class TextureDisplacementUseCase(
    private val editor: TextureDisplacementEditor,
    private val sceneFiles: SceneFiles,
    private val repository: PlateRepository,
    private val importModel: ImportModelUseCase? = null,
    /** Sidebar::ensure_mixed_filament(): the mixes a colouring bake prints in join the plate's filaments. */
    private val filaments: ImportedFilaments? = null,
) {
    /** The stack of the object [mesh] names. */
    suspend fun state(mesh: ScenePath): TextureDisplacementOutcome {
        val state = repository.state.value
        val target = state.objects.firstOrNull { it.mesh == mesh } ?: return TextureDisplacementOutcome.Failure("The object is not on the plate")
        val profiles = state.profiles ?: return TextureDisplacementOutcome.Failure("No printer is set up")
        return editor.textureDisplacement(target.placed(), profiles, sceneFiles.newPaintedMeshes())
    }

    /**
     * The [edit] of the stack of the object [mesh] names: the object keeps the
     * painted files it leaves (one step of Undo, as the gizmo's TakeSnapshot,
     * unless not [record]ed, as store_panel_state() writes the panel's place
     * without one); what it told is shown.
     */
    suspend fun edit(mesh: ScenePath, edit: TextureLayerEdit, record: Boolean = true): TextureDisplacementOutcome {
        val state = repository.state.value
        val target = state.objects.firstOrNull { it.mesh == mesh } ?: return TextureDisplacementOutcome.Failure("The object is not on the plate")
        val profiles = state.profiles ?: return TextureDisplacementOutcome.Failure("No printer is set up")
        val outcome = editor.editTextureDisplacement(target.placed(), edit, profiles, sceneFiles.newPaintedMeshes())
        if (outcome !is TextureDisplacementOutcome.Success) return outcome
        repository.update { current ->
            val now = current.objects.firstOrNull { it.mesh == mesh } ?: return@update current
            val parts = now.parts.mapIndexed { index, part -> outcome.state.partFacets.getOrNull(index)?.let { part.copy(painted = it) } ?: part }
            val edited = now.withPainted(outcome.state.facets, now.paintedMeshes).withParts(parts)
            val informed = current.copy(plateNotices = current.plateNotices + outcome.state.notices)
            when {
                edited == now -> informed
                record -> informed.recorded(gizmoAction = true).copy(objects = current.objects.map { if (it.mesh == mesh) edited else it }, result = null)
                else -> informed.copy(objects = current.objects.map { if (it.mesh == mesh) edited else it }, result = null)
            }
        }
        return outcome
    }

    /**
     * The "Normal" view of the object [mesh] names, or what a subdivision
     * [job] would make of it, or an image adjustment's picture; [progress] is
     * told the percentage done.
     */
    suspend fun preview(mesh: ScenePath, progress: (Int) -> Unit = {}, job: TextureJob = TextureJob.Bake()): TextureDisplacementPreviewOutcome {
        val state = repository.state.value
        val target = state.objects.firstOrNull { it.mesh == mesh } ?: return TextureDisplacementPreviewOutcome.Failure("The object is not on the plate")
        val profiles = state.profiles ?: return TextureDisplacementPreviewOutcome.Failure("No printer is set up")
        return editor.previewTextureDisplacement(target.placed(), profiles, sceneFiles.newPaintedMeshes(), progress, job)
    }

    /**
     * Bake: the object [mesh] names takes the relief, as one step of Undo
     * ("Bake texture displacement"); answers the mesh of the object afterwards,
     * null when nothing changed. The notices it left are shown. Pro mode's
     * Remesh, Subdivide and Smooth [job]s replace its meshes the same way.
     * The mixes the bake's colours print in join the plate's filaments first
     * (TextureDisplacementBakeJob's ensure_mixed_filament(), done before
     * anything names them), as the object's paint names their slots.
     */
    suspend fun bake(mesh: ScenePath, progress: (Int) -> Unit = {}, job: TextureJob = TextureJob.Bake()): ScenePath? {
        val state = repository.state.value
        val index = state.objects.indexOfFirst { it.mesh == mesh }
        val profiles = state.profiles ?: return null
        if (index < 0) return null
        val prefix = sceneFiles.newImportPrefix()
        val outcome = editor.bakeTextureDisplacement(state.objects.map { it.placed() }, index, profiles, prefix, progress, job)
        if (outcome !is ModelLoadOutcome.Success || outcome.objects.isEmpty()) sceneFiles.deleteImport(prefix)
        val mixes = (outcome as? ModelLoadOutcome.Success)?.mixedFilaments.orEmpty()
        if (mixes.isNotEmpty() && filaments?.add(emptyList(), mixes) != true) {
            // A mix with no slot prints in no filament at all: the bake is not kept.
            sceneFiles.deleteImport(prefix)
            repository.update { it.copy(problem = PlateProblem(PlateProblemKind.PLACEMENT_FAILED, "The mixed filaments of the texture's colors could not be added")) }
            return null
        }
        var baked: ScenePath? = null
        repository.update { current ->
            val informed = current.copy(plateNotices = current.plateNotices + outcome.notices)
            val old = current.objects.firstOrNull { it.mesh == mesh }
            val loaded = (outcome as? ModelLoadOutcome.Success)?.objects?.singleOrNull()
            if (old == null || loaded == null) {
                if (outcome is ModelLoadOutcome.Failure) informed.copy(problem = PlateProblem(PlateProblemKind.PLACEMENT_FAILED, outcome.message)) else informed
            } else {
                val edited: PlateObject = loaded.toPlateObjectOf(old)
                baked = edited.mesh
                informed.recorded().copy(
                    objects = current.objects.map { if (it.mesh == mesh) edited else it },
                    selectedInstances = setOf(PlateInstanceId(edited.mesh)),
                    selectedPart = null,
                    result = null,
                )
            }
        }
        return baked
    }

    /** show_error() of the tool: what went wrong shows as the plate's problem. */
    fun report(message: String) = repository.update { it.copy(problem = PlateProblem(PlateProblemKind.PLACEMENT_FAILED, message)) }

    /** The view or bake that runs stops (the job's Cancel). */
    fun cancel() = editor.cancelTextureDisplacement()

    suspend fun library(): List<TextureLibraryEntry> = editor.textureLibrary()

    /**
     * import_custom_texture(): the picked image among the user's own textures,
     * named after its document.
     */
    suspend fun import(document: ExternalDocumentReference): TextureImportOutcome {
        val importer = importModel ?: return TextureImportOutcome.Failure("Importing is not supported")
        return when (val copied = importer(document)) {
            is ModelImportOutcome.Success -> editor.importTexture(copied.model.path.value, copied.model.displayName.substringBeforeLast('.'))
            is ModelImportOutcome.Failure -> TextureImportOutcome.Failure(copied.message)
        }
    }

    /** "Remove from My textures": null when it went, else why it did not. */
    suspend fun remove(path: String): String? = editor.removeUserTexture(path)
}

package app.orcinus.shadow.slicing.api

import app.orcinus.shadow.core.model.ModelLoadOutcome
import app.orcinus.shadow.core.model.PlacedModel
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.SlicingProfileSelection
import app.orcinus.shadow.core.model.TextureDisplacementOutcome
import app.orcinus.shadow.core.model.TextureDisplacementPreviewOutcome
import app.orcinus.shadow.core.model.TextureImportOutcome
import app.orcinus.shadow.core.model.TextureJob
import app.orcinus.shadow.core.model.TextureLayerEdit
import app.orcinus.shadow.core.model.TextureLibraryEntry

/**
 * OrcaSlicer's texture displacement tool (GLGizmoTextureDisplacement): the
 * layer stack of an object's first model part and its bake. The object
 * keeps the stack and the layers' paint masks in its painted files; the masks
 * are painted with the painting tool of PaintKind.TEXTURE_DISPLACEMENT.
 */
interface TextureDisplacementEditor {
    /** The stack of [plateObject], its layers' images written into files whose names start with [prefix]. */
    suspend fun textureDisplacement(plateObject: PlacedModel, profiles: SlicingProfileSelection, prefix: ScenePath): TextureDisplacementOutcome

    /** The [edit] applied to [plateObject]'s stack: the state after it, with the object's painted files written anew. */
    suspend fun editTextureDisplacement(
        plateObject: PlacedModel,
        edit: TextureLayerEdit,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
    ): TextureDisplacementOutcome

    /**
     * The "Normal" view: every painted model part of [plateObject] displaced as
     * Bake would; [progress] is told the percentage done, on any thread. A
     * subdivision [job] previews the first model part subdivided as Subdivide
     * would, an image adjustment the adjusted picture of its layer.
     */
    suspend fun previewTextureDisplacement(
        plateObject: PlacedModel,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
        progress: (percent: Int) -> Unit = {},
        job: TextureJob = TextureJob.Bake(),
    ): TextureDisplacementPreviewOutcome

    /**
     * Bake: the painted parts of the object at [index] of [plate] displaced into
     * real geometry, written as a load writes objects; a cancelled bake answers
     * ModelLoadOutcome.Cancelled. Pro mode's Remesh, Subdivide and Smooth [job]s
     * replace the parts' meshes as their buttons do, keeping the paint.
     */
    suspend fun bakeTextureDisplacement(
        plate: List<PlacedModel>,
        index: Int,
        profiles: SlicingProfileSelection,
        prefix: ScenePath,
        progress: (percent: Int) -> Unit = {},
        job: TextureJob = TextureJob.Bake(),
    ): ModelLoadOutcome

    /** The preview or bake that runs stops at its next check; it returns at once, from any thread. */
    fun cancelTextureDisplacement()

    /** TextureLibrary: the shipped height maps, then the user's own. */
    suspend fun textureLibrary(): List<TextureLibraryEntry>

    /** The image at [source] saved among the user's own textures as [name]. */
    suspend fun importTexture(source: String, name: String): TextureImportOutcome

    /** One of the user's own textures deleted; null when it went, else why it did not. */
    suspend fun removeUserTexture(path: String): String?
}

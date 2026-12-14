package app.orcinus.shadow.core.model

/** TextureProjectionMethod: how a layer's texture is mapped onto the mesh, in the engine's order. */
enum class TextureProjection { TRIPLANAR, CYLINDRICAL, SPHERICAL, LSCM, VIEW_PROJECTED, MODEL_UV }

/** TextureTileMethod: how the texture repeats past its tile, in the engine's order. */
enum class TextureTileMethod { REPEAT, MIRRORED_REPEAT }

/** TextureBlendMode: how a layer folds into the relief of the layers before it, in the engine's order. */
enum class TextureBlend { ADD, SUBTRACT, MULTIPLY, DIVIDE, OVERRIDE }

/**
 * GLGizmoTextureDisplacement's settings of one texture layer
 * (TextureDisplacementLayer): the [slot] whose paint mask it displaces (the
 * stack folds the layers in slot order), its name, and how its height map is
 * mapped and how far it moves the surface, in millimetres and degrees.
 */
data class TextureLayerSettings(
    val slot: Int,
    val name: String = "",
    val depth: Double = 0.4,
    val tileSize: Double = 12.5,
    val rotation: Double = 0.0,
    val midlevel: Double = 0.0,
    val smoothing: Double = 0.0,
    val edgeFade: Boolean = false,
    val edgeFadeAmount: Double = 0.5,
    val invert: Boolean = false,
    val tile: Boolean = true,
    val tileMethod: TextureTileMethod = TextureTileMethod.REPEAT,
    val projection: TextureProjection = TextureProjection.TRIPLANAR,
    val blend: TextureBlend = TextureBlend.ADD,
)

/**
 * A texture layer as the tool shows it: its settings, its height map as a
 * PNG file (null when it has none), whether some model part is painted with
 * it, and whether its image has colours.
 */
data class TextureLayerState(
    val settings: TextureLayerSettings,
    val image: ScenePath? = null,
    val painted: Boolean = false,
    val hasColor: Boolean = false,
)

/**
 * The texture displacement of an object: the layer stack of its first model
 * part, in slot order; the default pipeline's resolution ([refineMm], 0 for
 * automatic) and triangle budget ([budgetK] thousands, -1 for automatic) with
 * what the engine recommends; and the triangles of the painted parts (or of
 * every part while nothing is painted). After an edit, [facets] and
 * [partFacets] are the object's painted files written anew.
 */
data class TextureDisplacementState(
    val layers: List<TextureLayerState> = emptyList(),
    val refineMm: Double = 0.0,
    val budgetK: Int = -1,
    val recommendedRefineMm: Double = 0.0,
    val recommendedBudgetK: Int = 0,
    val baseTriangles: Int = 0,
    val facets: PaintedFacets = PaintedFacets(),
    val partFacets: List<PaintedFacets> = emptyList(),
)

sealed interface TextureDisplacementOutcome {
    data class Success(val state: TextureDisplacementState) : TextureDisplacementOutcome

    data class Failure(val message: String) : TextureDisplacementOutcome
}

/** What an edit of the layer stack does, as the gizmo's controls do it. */
sealed interface TextureLayerEdit {
    /** add_texture_layer(): a layer in the first free slot, on [texture] or the library's first. */
    data class Add(val texture: String? = null) : TextureLayerEdit

    /** remove_texture_layer(): the layer and its paint on every part go. */
    data class Remove(val slot: Int) : TextureLayerEdit

    /** swap_layer_slots() (Move up / Move down): two layers and their paint change places. */
    data class Swap(val slot: Int, val otherSlot: Int) : TextureLayerEdit

    /** set_layer_texture(): the layer takes the texture at [texture]. */
    data class SetTexture(val slot: Int, val texture: String) : TextureLayerEdit

    /** A layer's settings, its slot among them. */
    data class SetSettings(val settings: TextureLayerSettings) : TextureLayerEdit

    /** The default pipeline's resolution (0 for automatic) and budget (-1 for automatic). */
    data class SetQuality(val refineMm: Double, val budgetK: Int) : TextureLayerEdit
}

/** The "Normal" view: each painted model part displaced as Bake would, a mesh file per volume (ModelObject::volumes). */
sealed interface TextureDisplacementPreviewOutcome {
    data class Success(val meshes: List<ScenePath>, val volumes: List<Int>) : TextureDisplacementPreviewOutcome

    data object Cancelled : TextureDisplacementPreviewOutcome

    data class Failure(val message: String) : TextureDisplacementPreviewOutcome
}

/** A texture of TextureLibrary: shipped, or the user's own ([user]). */
data class TextureLibraryEntry(val name: String, val path: String, val user: Boolean)

/** import_texture_to_library() */
sealed interface TextureImportOutcome {
    data class Success(val entry: TextureLibraryEntry) : TextureImportOutcome

    data class Failure(val message: String) : TextureImportOutcome
}

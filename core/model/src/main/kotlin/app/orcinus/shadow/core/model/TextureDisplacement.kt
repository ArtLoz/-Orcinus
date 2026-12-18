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
    /** view_project_projective: placed by the projection frame; false goes back to the view's axes ("Clear"). */
    val viewProjective: Boolean = false,
    /** color_enabled ("Colors"): the painted area prints in the image's colours as well as its relief. */
    val color: Boolean = false,
    /** offset: where the texture lies, in uv, as "Adjust placement" drags it. */
    val offsetU: Double = 0.0,
    val offsetV: Double = 0.0,
)

/**
 * TextureDisplacementOptions of the stack: Pro mode's "Result" (whether the
 * relief runs to the border of the paint, the smoothing with its strength in
 * 0..1, its passes and the outer ring), which pipeline bakes, where the panel
 * was left ([panelMode] 0 Standard, 1 Pro, and the [activeSlot]), and the
 * colouring layers' "Mix filaments", "Mixed colors" and "Denoise".
 */
data class TextureStackOptions(
    val displaceBorder: Boolean = true,
    val smoothEnabled: Boolean = false,
    val smoothStrength: Double = 0.3,
    val smoothIterations: Int = 2,
    val smoothSkipBorder: Boolean = true,
    val pipelineV2: Boolean = true,
    val panelMode: Int = 0,
    val activeSlot: Int = 0,
    val colorMix: Boolean = true,
    val colorMixCount: Int = 8,
    val colorDespeckle: Int = 2,
) {
    val pro: Boolean get() = panelMode != 0
}

/**
 * TextureAdjustments of the image-adjustment panel: brightness and contrast
 * in -1..1, sharpness and blur in 0..1, hue in degrees.
 */
data class TextureImageAdjust(
    val brightness: Double = 0.0,
    val contrast: Double = 0.0,
    val sharpness: Double = 0.0,
    val blur: Double = 0.0,
    val hue: Double = 0.0,
) {
    val identity: Boolean get() = this == TextureImageAdjust()
}

/**
 * The camera as the 3D view drew its last frame: its view and projection
 * matrices, column-major, and its viewport (x, y, width, height in pixels).
 */
data class TextureCamera(val view: List<Double>, val projection: List<Double>, val viewport: List<Double>)

/**
 * A texture layer as the tool shows it: its settings, its height map as a
 * PNG file (null when it has none), whether some model part is painted with
 * it, whether its image has colours, where "Adjust placement" anchors its
 * handle (null while nothing is painted with it), and its image's width over
 * its height (layer_texture_aspect()).
 */
data class TextureLayerState(
    val settings: TextureLayerSettings,
    val image: ScenePath? = null,
    val painted: Boolean = false,
    val hasColor: Boolean = false,
    val anchor: TextureAnchor? = null,
    val aspect: Double = 1.0,
)

/**
 * update_adjust_anchor() of a layer, in the first model part's own
 * coordinates: the plane a drag is measured against (adjust_plane_point(),
 * the paint's centroid lifted clear of the surface), the paint's u and v
 * axes (adjust_tangent_basis()) and its mean normal.
 */
data class TextureAnchor(val plane: Vector3, val u: Vector3, val v: Vector3, val normal: Vector3)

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
    val options: TextureStackOptions = TextureStackOptions(),
    /** The mean edge length of the first model part's mesh, which Remesh and Subdivide start from. */
    val meanEdgeMm: Double = 0.0,
    /** painted_area_mm2(): the area the refinement covers. */
    val paintedAreaMm2: Double = 0.0,
    /** The first model part carries a UV channel of its own (Model UV). */
    val hasModelUv: Boolean = false,
    /** What the edit told (show_error()). */
    val notices: List<SettingsDialog> = emptyList(),
    /** any_layer_colors(): some layer colours what it paints. */
    val colors: Boolean = false,
    /** The colour card's printable colours of the palette, the filaments it is made of, and the most "Mixed colors". */
    val printableColors: Int = 0,
    val colorFilaments: Int = 0,
    val maxMixes: Int = 1,
    /** The volume of the first model part (ModelObject::volumes), and the half size of "Adjust placement"'s panel there. */
    val ownerVolume: Int = 0,
    val handleHalf: Double = 1.0,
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

    /** store_panel_state() and Pro mode's "Result"; Standard pins what it hides. */
    data class SetOptions(val options: TextureStackOptions) : TextureLayerEdit

    /** select_whole_model(): every face of every model part painted with the layer at [slot]. */
    data class SelectWholeModel(val slot: Int) : TextureLayerEdit

    /**
     * The view projection of the layer at [slot], seen by [camera] from the
     * copy at [instance]: [settings] of the layer first, when given; [capture]
     * takes the view's axes (capture_view_projection()); [visibleOnly] paints
     * the visible faces (select_visible_faces()); a [frameRect] (x, y, width,
     * height in the viewport's pixels from its top left) is
     * apply_projection_frame().
     */
    data class ProjectView(
        val slot: Int,
        val camera: TextureCamera,
        val instance: Int,
        val settings: TextureLayerSettings? = null,
        val capture: Boolean = false,
        val visibleOnly: Boolean = false,
        val frameRect: List<Double>? = null,
    ) : TextureLayerEdit

    /** commit_image_adjust(): the adjusted image saved among the user's textures, the layer at [slot] on it. */
    data class AdjustImage(val slot: Int, val adjust: TextureImageAdjust) : TextureLayerEdit

    /**
     * move_texture_layer(): the layer at [slot] dragged to the place [to] in
     * the stack's order (an insertion index), the layers between shifting
     * over by one.
     */
    data class Move(val slot: Int, val to: Int) : TextureLayerEdit

    /**
     * One of the UV editor's commands on the layer at [slot], mapped with
     * Unwrap: on the [island] the pane picked last and its [selection]; a
     * gesture's [offsetU] and [offsetV] in unwrap millimetres, [rotation] in
     * degrees and [scale] factor; the unwrapped [vertices] moved to
     * [vertexUvs] (raw uvs, two each); the [value] of the seam angle or of
     * "Connect islands" (1 on); a finger's [ray] on the copy at [instance],
     * with the seam path's start vertex [anchor].
     */
    data class Uv(
        val slot: Int,
        val command: TextureUvCommand,
        val island: Int = -1,
        val selection: List<Int> = emptyList(),
        val offsetU: Double = 0.0,
        val offsetV: Double = 0.0,
        val rotation: Double = 0.0,
        val scale: Double = 1.0,
        val vertices: List<Int> = emptyList(),
        val vertexUvs: List<Double> = emptyList(),
        val value: Double = 0.0,
        val ray: PaintRay? = null,
        val instance: Int = 0,
        val anchor: Int = -1,
    ) : TextureLayerEdit
}

/**
 * The UV editor's commands (UVEditorCanvas::Command and the gizmo's
 * run_uv_command(), on_island_edited(), on_uv_vertex_edited(),
 * toggle_seam_at() and mark_seam_path()), in the engine's order: Unwrap; a
 * finished move, turn or scale of islands; a finished move of vertices or
 * edges; Average scale, Cut, Join and Unjoin; the seam angle and "Connect
 * islands"; Clear seams and Clear UV edits; and a finger on the model while
 * marking seams, edge by edge or along a path.
 */
enum class TextureUvCommand {
    UNWRAP,
    MOVE_ISLANDS,
    EDIT_VERTICES,
    AVERAGE_SCALE,
    CUT,
    JOIN,
    UNJOIN,
    SEAM_ANGLE,
    CONNECT_ISLANDS,
    CLEAR_SEAMS,
    CLEAR_UV_EDITS,
    TOGGLE_SEAM,
    SEAM_PATH,
}

/** The View row's views that are not the "Normal" geometry: the shaded relief, the test grid and the stretch heatmap. */
enum class TextureViewKind { FAST, CHECKER, DISTORTION }

/**
 * What the tool runs in the background: the bake, Pro mode's Remesh,
 * Subdivide (uniform or adaptive) and "Smooth baked mesh now", or the
 * image-adjustment panel's preview of its image. A bake's [adjustSlot], when
 * not -1, is the layer the open image-adjustment panel shows [adjust] on.
 */
sealed interface TextureJob {
    /**
     * [layer], [options], [refineMm] and [budgetK]: the "Normal" view of the
     * active layer, the stack's options and the quality as their sliders show
     * them before they are kept ("Auto"); null for what is kept.
     */
    data class Bake(
        val adjustSlot: Int = -1,
        val adjust: TextureImageAdjust = TextureImageAdjust(),
        val layer: TextureLayerSettings? = null,
        val options: TextureStackOptions? = null,
        val refineMm: Double? = null,
        val budgetK: Int? = null,
    ) : TextureJob

    /** remesh_model(): [sharpDeg] 0 keeps no edge. */
    data class Remesh(val edgeMm: Double, val sharpDeg: Double) : TextureJob

    /** subdivide_model() */
    data class Subdivide(val count: Int) : TextureJob

    /** subdivide_model_adaptive(), its budget in thousands of triangles added; [colorMm] where colours meet, 0 for none. */
    data class SubdivideAdaptive(
        val targetMm: Double,
        val detailMm: Double,
        val minEdgeMm: Double,
        val borderMm: Double,
        val feature: Boolean,
        val budgetK: Int,
        val colorMm: Double = 0.0,
    ) : TextureJob

    /** smooth_model() */
    data object Smooth : TextureJob

    /** The image-adjustment panel's preview of the layer at [slot]. */
    data class AdjustImage(val slot: Int, val adjust: TextureImageAdjust) : TextureJob

    /**
     * rebuild_shaded_preview_mesh() ("Fast") or rebuild_uvcheck_mesh()
     * ("Checker", "Distortion") of the layer at [slot], with [layer] as a
     * slider shows it before it is kept: the view's mesh as its only mesh.
     */
    data class View(val kind: TextureViewKind, val slot: Int, val layer: TextureLayerSettings? = null) : TextureJob

    /**
     * update_uv_editor() of the layer at [slot]: the UV editor's file as the
     * only mesh and the height map under its islands as the image while the
     * [pane] is open, else only the seams on the model. The pane holds the
     * islands of the unwrap [generation]; a finger's [pick] on the copy at
     * [instance] finds the mesh vertex there; the edges of [anchor] are drawn.
     */
    data class UvEditor(
        val slot: Int,
        val pane: Boolean,
        val generation: Long = 0,
        val pick: PaintRay? = null,
        val instance: Int = 0,
        val anchor: Int = -1,
    ) : TextureJob
}

/** The "Normal" view: each painted model part displaced as Bake would, a mesh file per volume (ModelObject::volumes). */
sealed interface TextureDisplacementPreviewOutcome {
    /**
     * [triangles]: of a subdivision's preview; [image]: the image-adjustment
     * panel's picture; [colors]: the triangles of each colour a colouring
     * layer prints in (group_preview_by_color()).
     */
    data class Success(
        val meshes: List<ScenePath>,
        val volumes: List<Int>,
        val triangles: Int = -1,
        val image: ScenePath? = null,
        val colors: List<TexturePreviewColor> = emptyList(),
    ) : TextureDisplacementPreviewOutcome

    data object Cancelled : TextureDisplacementPreviewOutcome

    data class Failure(val message: String) : TextureDisplacementPreviewOutcome
}

/** The triangles of the [volume]'s preview that print in [color] ("#RRGGBB"), as the [mesh] file. */
data class TexturePreviewColor(val volume: Int, val mesh: ScenePath, val color: String)

/** A texture of TextureLibrary: shipped, or the user's own ([user]). */
data class TextureLibraryEntry(val name: String, val path: String, val user: Boolean)

/** import_texture_to_library() */
sealed interface TextureImportOutcome {
    data class Success(val entry: TextureLibraryEntry) : TextureImportOutcome

    data class Failure(val message: String) : TextureImportOutcome
}

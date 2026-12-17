package app.orcinus.shadow.render.scene

import android.content.res.AssetManager
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import androidx.compose.ui.geometry.Rect
import app.orcinus.shadow.core.model.BedLogoKind
import app.orcinus.shadow.core.model.BuildVolumeShape
import app.orcinus.shadow.core.model.CenterOfMassKind
import app.orcinus.shadow.core.model.ColorRgba
import app.orcinus.shadow.core.model.ImexMarkers
import app.orcinus.shadow.core.model.ImexVizTheme
import app.orcinus.shadow.core.model.ImexZoneKind
import app.orcinus.shadow.core.model.Point2
import app.orcinus.shadow.core.model.ShadowMode
import app.orcinus.shadow.render.scene.gl.GlDepthTarget
import app.orcinus.shadow.render.scene.gl.GlOffscreenFrame
import app.orcinus.shadow.render.scene.gl.GlProgram
import app.orcinus.shadow.render.scene.gl.GlTexture
import app.orcinus.shadow.render.scene.gl.GlVertexArray
import app.orcinus.shadow.render.scene.math.Affine3
import app.orcinus.shadow.render.scene.math.Box3
import app.orcinus.shadow.render.scene.math.Matrix4
import app.orcinus.shadow.render.scene.math.Quaternion
import app.orcinus.shadow.render.scene.math.Vec3
import javax.microedition.khronos.egl.EGLConfig
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The rotation that turns [from] onto [to], as Bed3D::render_gravity_arrow()
 * builds it (rotation axis = cross(from, to), angle = acos(dot(from, to))).
 */
private fun rotationBetween(from: Vec3, to: Vec3): Quaternion {
    val target = to.normalized()
    val dot = from.dot(target)
    return when {
        // Nearly opposite -- rotate 180 degrees around X
        dot < -0.9999 -> Quaternion.angleAxis(PI, Vec3.UNIT_X)
        dot < 0.9999 -> Quaternion.angleAxis(acos(dot.coerceIn(-1.0, 1.0)), from.cross(target).normalized())
        else -> Quaternion(1.0, 0.0, 0.0, 0.0)
    }
}

/** What one frame shows from where: computed on the main thread from the camera. */
/** Marker::init()'s colour alpha and m_model_z_offset. */
private const val MARKER_ALPHA = 0.5f
private const val MARKER_Z_OFFSET = 0.5

/** GCodeViewer::render_shells()' emission_factor. */
private const val SHELL_EMISSION = 0.1f

internal class SceneFrame(
    val view: Affine3,
    val projection: FloatArray,
    val nearZ: Float,
    val farZ: Float,
    val lookingDownward: Boolean,
    /** Background RGBA. */
    val background: FloatArray,
    val dark: Boolean,
    /** Device pixels per desktop pixel, which OrcaSlicer's line widths are given in. */
    val pixelScale: Float,
    /** Index of the object the tools work on; null when none or several are selected. */
    val selectedIndex: Int?,
    /** Indexes of every selected object, which the scene draws as selected. */
    val selectedIndexes: Set<Int> = emptySet(),
    /**
     * Selection::Volume: the meshes of the selected copy drawn as selected,
     * its one selected volume; null while whole copies are selected.
     */
    val selectedVolumes: Set<String>? = null,
    /** show_axes and show_plate_gridlines of the View menu. */
    val showAxes: Boolean = true,
    val showGridlines: Boolean = true,
    /** The active gizmo on the selected object. */
    val gizmo: GizmoFrame?,
    /**
     * The support painting tool's overhang highlight (slope.normal_z of
     * GLGizmoPainterBase::render_triangles): facets whose world normal points
     * further down are tinted; null while it is closed.
     */
    val slopeNormalZ: Float? = null,
    /**
     * The canvas's "Overhangs" (GLVolumeCollection::m_slope.isGlobalActive):
     * slope.normal_z of every model part but the wipe tower; null while hidden.
     */
    val overhangNormalZ: Float? = null,
    /** The canvas's "Outline" (show_outline): the selected volumes are drawn with their silhouettes. */
    val outline: Boolean = false,
    /**
     * GLCanvas3D::_is_realistic_view_enabled(): the realistic view, which casts
     * the shadows of [shadows] and lights the scene by their light, and in
     * which a translucent filament catches a highlight (translucent_gloss).
     */
    val realistic: Boolean = false,
    /** The realistic view with "Phong shading" (opengl_realistic_mode and opengl_realistic_phong): the volumes take the phong shader. */
    val phong: Boolean = false,
    /** "Shadows" (opengl_realistic_shadows, GLCanvas3D::_shadow_mode()), which the realistic view alone applies. */
    val shadows: ShadowMode = ShadowMode.OFF,
    /** The sequential printing's clearances while the plate's validation fails (GLCanvas3D::_render_sequential_clearance()). */
    val clearance: SceneClearance? = null,
    /** The height range the object list edits (Selection::render_sidebar_layers_hints()). */
    val layerRangeHint: LayerRangeHint? = null,
    /** The realistic view with "SSAO ambient occlusion" (GLCanvas3D::_is_ssao_enabled()): the frame goes through the SSAO pass. */
    val ssao: Boolean = false,
    /** opengl_phong_ssao as it is, whatever the view: the objects' shaders' enable_ssao. */
    val ssaoSetting: Boolean = false,
    /** The realistic view with "Glossy toolpaths" (opengl_realistic_gloss): GCodeViewer::set_gloss(). */
    val gloss: Boolean = false,
    /**
     * The cut gizmo's colour clip plane (GLVolumeCollection::set_color_clip_plane):
     * -normal and offset; the objects are drawn in the colour of the upper part
     * above it and of the lower part below it. Null while no cut is open.
     */
    val colorClipPlane: FloatArray? = null,
    /** The colours above and below the colour clip plane (set_color_clip_plane_colors()). */
    val colorClipColors: List<FloatArray> = listOf(floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 0f, 1f, 1f)),
    /**
     * The clipping plane of the objects (GLGizmosManager::get_clipping_plane()):
     * -normal and offset, which hide the side the normal points to; null clips nothing.
     */
    val clippingPlane: FloatArray? = null,
    /** The variable layer height while it is on. */
    val layerEditing: SceneLayerEditing? = null,
    /** GLGizmosManager::is_running() for a tool that hides the selection's box: the measuring tool. */
    val selectionHidden: Boolean = false,
    /**
     * The assembly view's canvas (GLCanvas3D::CanvasAssembleView): no bed or
     * plates under the volumes, and the selection's box in yellow (Selection::render()).
     */
    val assembly: Boolean = false,
    /**
     * GLCanvas3D::_render()'s no_partplate: a painting tool is open, so
     * neither the bed nor the plates are drawn under the objects.
     */
    val platesHidden: Boolean = false,
    /**
     * The objects [clippingPlane] clips: those of this index alone (a painting
     * tool's section of the copy it paints); null clips every object.
     */
    val clippedIndex: Int? = null,
    /**
     * The cut of the "Section View" of the assembly view (ModelObjectsClipper)
     * or of a painting tool (ObjectClipper::render_cut()), GL_TRIANGLES corners.
     */
    val section: FloatArray? = null,
    /** Volumes a tool frames as the selection is framed (Selection::render_bounding_box() with its colour). */
    val framedVolumes: List<FramedVolume> = emptyList(),
    /** GLVolumeCollection::m_show_sinking_contours: the outlines where sinking model parts cross the plate. */
    val sinkingContours: Boolean = false,
    /** GLVolume::force_sinking_contours of the selected volumes: their outlines drawn over everything. */
    val forceSinkingContours: Boolean = false,
    /** Selection::render_sidebar_hints() of the field of the move, rotate or scale window being edited. */
    val sidebarHints: List<GizmoMesh> = emptyList(),
    /** Selection::render() and render_synchronized_volumes(): the boxes of the selection; none while a tool runs. */
    val selectionBrackets: List<SelectionBracket> = emptyList(),
    /** PartPlate::render_height_limit() over the current plate while it prints by object; null for none. */
    val heightLimits: ExtruderClearance? = null,
    /** The plate type of the current plate (PartPlate::get_bed_type()), whose pictures a Bambu Lab plate shows. */
    val bedType: String? = null,
    /** _render_platelist()'s render_cali: the 3D view shows the calibration lines, the preview does not. */
    val calibrationLogo: Boolean = false,
    /**
     * GLCanvas3D::_is_xray_view_active(): the canvas menu's "X-Ray" draws the
     * volumes see-through in one pass instead of shaded, outside the preview
     * and while neither a painting tool nor the variable layer height draws them.
     */
    val xray: Boolean = false,
    /** CenterOfMass::render(): the center of mass markers, in the order they are drawn; none while they hide. */
    val centerOfMass: List<SceneMassMarker> = emptyList(),
)

/**
 * A center of mass marker as CenterOfMass::render() draws it: a sphere at
 * [center] of [radius] in the world, as large on the screen whatever the
 * zoom, in the colours of its [kind], [alpha] opaque.
 */
internal class SceneMassMarker(val center: Vec3, val kind: CenterOfMassKind, val radius: Double, val alpha: Float = 1f)

/** Whether [sceneObject] is drawn selected: its copy is, and it is the selected volume when one is selected alone. */
internal fun SceneFrame.selects(sceneObject: SceneObject): Boolean =
    sceneObject.index in selectedIndexes && selectedVolumes?.contains(sceneObject.key) != false

/** A volume's box in the world, framed in [color] (RGB). */
internal class FramedVolume(val box: Box3, val color: FloatArray)

/** GLGizmoMeshBoolean::on_render(): the source's frame, ColorRGB(1, 1, 1). */
internal val MESH_BOOLEAN_SOURCE = floatArrayOf(1f, 1f, 1f)

/** GLGizmoMeshBoolean::on_render(): the tool's frame, ColorRGB(0, 150 / 255, 136 / 255). */
internal val MESH_BOOLEAN_TOOL = floatArrayOf(0f, 150f / 255f, 136f / 255f)

/**
 * GLCanvas3D::m_layers_editing while it is on: what it edits ([view]), the
 * copies of its object by their index in the scene, and where its bar stands,
 * in the view's pixels; null while the page shows none.
 */
internal data class SceneLayerEditing(val view: LayerEditingView, val indexes: Set<Int>, val bar: Rect?) {
    /** Whether the variable layer height shader draws [sceneObject]: a model part of a copy of the object (render_volumes()). */
    fun draws(sceneObject: SceneObject) = sceneObject.index in indexes && !sceneObject.modifier
}

/**
 * Where the plates stand, in their order, and which one is current
 * (PartPlateList): every plate is the printer's plate moved to its origin.
 */
internal class ScenePlates(
    val origins: List<Vec3>,
    val current: Int,
    val names: List<String> = emptyList(),
    /** The IDEX/IQEX mode every plate prints in (PartPlate::get_effective_imex_mode()), whose zones it shows. */
    val imexModes: List<String> = emptyList(),
) {
    val currentOrigin: Vec3 get() = origins.getOrElse(current) { Vec3.ZERO }

    companion object {
        val SINGLE = ScenePlates(listOf(Vec3.ZERO), 0)
    }
}

/**
 * Draws the plates and their objects the way OrcaSlicer's 3D canvas does
 * (GLCanvas3D::render for the 3D view): the bed model under the current plate,
 * every plate's background, excluded area, grid and number, the current one's
 * texture, then the objects, with OrcaSlicer's own shaders and colours. Scene
 * data and frames arrive from the main thread; everything else happens on the
 * GL thread.
 */
/** ModelObjectsClipper::render_cut()'s colour of the assembly view's section. */
private val ASSEMBLY_SECTION_COLOR = ColorRgba(0.25f, 0.25f, 0.25f, 1f)

internal class PlateRenderer(private val assets: AssetManager) : GLSurfaceView.Renderer {
    private val lock = Any()
    private var pendingBed: SceneBed? = null
    private var bedChanged = false
    private var pendingObjects: List<SceneObject> = emptyList()
    private var objectsChanged = false
    private var pendingLayer: PlateLayer? = null
    private var layerChanged = false
    private var layer: PlateLayer? = null

    @Volatile
    private var frame: SceneFrame? = null

    @Volatile
    private var plates: ScenePlates = ScenePlates.SINGLE

    private var programs: Programs? = null
    private var gpuBed: GpuBed? = null
    /** The volumes' meshes on the GPU by key, with the mesh each was made from: a mesh read again goes up again. */
    private val gpuObjects = LinkedHashMap<String, Pair<MeshData, GlVertexArray>>()
    /** The edges of the triangles of the meshes drawn as a wireframe, by mesh. */
    private val gpuWireframes = LinkedHashMap<String, GlVertexArray>()
    private var objects: List<SceneObject> = emptyList()
    /** GCodeViewer::m_shells: their meshes on the GPU by key, as the objects' are. */
    private val gpuShells = LinkedHashMap<String, Pair<MeshData, GlVertexArray>>()
    private var shells: List<SceneObject> = emptyList()
    private var pendingShells: List<SceneObject> = emptyList()
    private var shellsChanged = false
    /** GCodeViewer::SequentialView::Marker: the hotend's mesh, on the GPU, and where it stands. */
    private var pendingMarkerMesh: MeshData? = null
    private var pendingMarkerPosition: Vec3? = null
    private var pendingImexMarkers: ImexMarkers? = null
    private var pendingMarkerAxis: Vec3? = null
    private var markerChanged = false
    private var gpuMarker: Pair<MeshData, GlVertexArray>? = null
    private var markerPosition: Vec3? = null
    /** Marker::m_nozzle_axis: the nozzle's direction, tilted in a belt print's designed view; null for straight down. */
    private var markerAxis: Vec3? = null

    /** The belt purge prism's islands on the current plate (ensure_belt_purge_tower()), and their filament's colour. */
    @Volatile
    private var beltPurgeTower: Pair<List<Box3>, ColorRgba>? = null
    /** GCodeViewer::m_imex_secondary_markers and the toolhead boxes: the carriages of the current plate's mode. */
    private var imexMarkers: ImexMarkers? = null

    /** PartPlate::get_imex_ghost_volumes() of the current plate; null for none. */
    @Volatile
    private var imexGhosts: SceneImexGhosts? = null

    /** The plates' collision volume previews beside their geometry; null for none. */
    @Volatile
    private var exclusion: PlateExclusion? = null
    /** PartPlate::m_exclusion_volume_intersection_triangles of every plate on the GPU, with the triangles they were made of. */
    private var intersectionArray: Pair<List<*>, GlVertexArray>? = null
    /** Selection::m_box of every bracket drawn in the last frame, by its box and auto drop. */
    private val bracketArrays = HashMap<Pair<Box3, Boolean>, GlVertexArray>()
    private var grabberCone: GlVertexArray? = null
    private var grabberCube: GlVertexArray? = null
    private var grabberSphere: GlVertexArray? = null
    /** CenterOfMass::m_octants: the marker's two sets of alternating octants. */
    private var massOctants: List<GlVertexArray>? = null
    /** The cut gizmo's connector shapes, by mesh file. */
    private val gizmoMeshes = HashMap<String, Pair<MeshData, GlVertexArray>>()
    /** The build volume of the current plate while the objects are drawn. */
    private var printVolume: PrintVolume? = null
    /** PartPlateList::m_idx_textures, made as the plates need them. */
    private val labelTextures = HashMap<Int, GlTexture>()
    private val lineWidthRange = FloatArray(2)

    /** opengl_fxaa_enabled: the frame goes through GLCanvas3D::_render_fxaa_pass(). */
    @Volatile
    var fxaa = false

    /** When the last frame started (System.nanoTime), which the FPS cap paces from. */
    @Volatile
    var lastFrameStart = 0L
        private set

    /** GLCanvas3D::m_render_stats: hears the frames per second each time they are measured. */
    @Volatile
    var onFps: ((Int) -> Unit)? = null

    // RenderStats: the start of the second being measured and its frames.
    private var measuringStart = 0L
    private var fpsOut = -1
    private var fpsRunning = 0

    private var viewportWidth = 0
    private var viewportHeight = 0
    /** The samples of the surface's buffer, which the frame drawn for FXAA takes too. */
    private var surfaceSamples = 0
    private var offscreen: GlOffscreenFrame? = null
    /** GLVolume::render_with_outline()'s depth texture, kept for the next frames rather than made for every volume. */
    private var outlineDepth: GlDepthTarget? = null
    /** GLCanvas3D::m_background: the quad over the whole view that the FXAA pass and the shadows draw. */
    private var screenQuad: GlVertexArray? = null
    /** SequentialPrintClearance's models: the perimeter, the fill and the height limits of the clearance they were made of. */
    private var clearanceArrays: Pair<SceneClearance, List<GlVertexArray>>? = null
    /** GLCanvas3D::m_plate_shadow_mask, with the build volume it was made for (m_plate_shadow_mask_key). */
    private var shadowMask: Pair<PrintVolume, GlVertexArray>? = null
    /** GLCanvas3D::m_shadow_map_texture_id, m_shadow_map_fbo and m_shadow_map_size: the realistic view's depth shadow map. */
    private var shadowMapTexture = 0
    private var shadowMapFramebuffer = 0
    private var shadowMapSize = 0
    /** m_shadow_map_valid: the map holds this frame's casters. */
    private var shadowMapValid = false
    /** m_shadow_map_key: the casters and the light's frustum a static light's map was drawn for, 0 for none. */
    private var shadowMapKey = 0L
    /** m_shadow_light_vp: the light's projection times its view, column-major. */
    private var shadowLightVp = IDENTITY
    /** m_shadow_plate_bounds: the plate area a shadow can reach, min x, min y, max x, max y. */
    private val shadowPlateBounds = FloatArray(4)
    /** LayersEditing::m_layers_texture and m_z_texture_id, with what it was generated from. */
    private var layerTexture: LayerHeightTexture? = null
    private var layerTextureId = 0
    private var layerTextureOf: LayerEditingView? = null
    /** LayersEditing::m_profile.background: the bar's quad, with where it stands. */
    private var layerBar: Pair<FloatArray, GlVertexArray>? = null
    /** GLVolume::m_sinking_contours of the volumes by copy and mesh. */
    private val sinkingContours = HashMap<Pair<Int, String>, SinkingContour>()

    /**
     * A volume's sinking contour as it was made from [mesh] ([band] null when
     * it was not sinking), for the linear part and height ([linear]) and the
     * offset ([origin]) the volume then had: moved over the plate alone, it is
     * shifted rather than made again (SinkingContours::update()).
     */
    private class SinkingContour(val mesh: MeshData, val linear: List<Double>, val origin: Vec3, val band: GlVertexArray?)

    fun setBed(bed: SceneBed?) = synchronized(lock) {
        pendingBed = bed
        bedChanged = true
    }

    fun setObjects(objects: List<SceneObject>) = synchronized(lock) {
        pendingObjects = objects
        objectsChanged = true
    }

    fun setLayer(layer: PlateLayer?) = synchronized(lock) {
        pendingLayer = layer
        layerChanged = true
    }

    fun setShells(shells: List<SceneObject>) = synchronized(lock) {
        pendingShells = shells
        shellsChanged = true
    }

    fun setToolMarker(mesh: MeshData?, position: Vec3?, imex: ImexMarkers? = null, axis: Vec3? = null) = synchronized(lock) {
        pendingMarkerMesh = mesh
        pendingMarkerPosition = position
        pendingImexMarkers = imex
        pendingMarkerAxis = axis
        markerChanged = true
    }

    /**
     * GLCanvas3D::reload_scene(): the belt purge prism, an object of its own in
     * OrcaSlicer, drawn like a wipe tower — see-through in its filament's colour.
     */
    fun setBeltPurgeTower(islands: List<Box3>, color: ColorRgba) {
        beltPurgeTower = islands.takeIf { it.isNotEmpty() }?.let { it to color }
    }

    fun setImexGhosts(ghosts: SceneImexGhosts?) {
        imexGhosts = ghosts
    }

    fun setExclusion(exclusion: PlateExclusion?) {
        this.exclusion = exclusion
    }

    /** Frees the layers once the GL thread has ended: the context and its objects went with it. */
    fun releaseLayers() = synchronized(lock) {
        layer?.release()
        if (pendingLayer !== layer) pendingLayer?.release()
    }

    fun setFrame(frame: SceneFrame) {
        this.frame = frame
    }

    fun setPlates(plates: ScenePlates) {
        this.plates = plates
    }

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        // A new context: names from an earlier one are gone. The layer forgets
        // its own before anything here takes their numbers.
        layer?.onContextCreated()
        programs = Programs(assets)
        gpuBed = null
        gpuObjects.clear()
        gpuWireframes.clear()
        gpuShells.clear()
        gpuMarker = null
        bracketArrays.clear()
        grabberCone = null
        grabberCube = null
        grabberSphere = null
        massOctants = null
        gizmoMeshes.clear()
        labelTextures.clear()
        offscreen = null
        outlineDepth = null
        screenQuad = null
        shadowMask = null
        shadowMapTexture = 0
        shadowMapFramebuffer = 0
        shadowMapSize = 0
        shadowMapValid = false
        shadowMapKey = 0L
        clearanceArrays = null
        intersectionArray = null
        layerTextureId = 0
        layerTextureOf = null
        layerBar = null
        sinkingContours.clear()
        val samples = IntArray(2)
        GLES30.glGetIntegerv(GLES30.GL_SAMPLES, samples, 0)
        GLES30.glGetIntegerv(GLES30.GL_MAX_SAMPLES, samples, 1)
        surfaceSamples = minOf(samples[0], samples[1])
        synchronized(lock) {
            bedChanged = true
            objectsChanged = true
            shellsChanged = true
            markerChanged = true
        }
        GLES30.glGetFloatv(GLES30.GL_ALIASED_LINE_WIDTH_RANGE, lineWidthRange, 0)
    }

    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        viewportWidth = width
        viewportHeight = height
    }

    override fun onDrawFrame(unused: GL10?) {
        lastFrameStart = System.nanoTime()
        uploadChanges()
        val frame = frame
        val programs = programs
        if (frame == null || programs == null) {
            GLES30.glClearColor(0f, 0f, 0f, 0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }
        // SSAO and FXAA read the whole frame, so it is drawn off screen first; OpenGL ES
        // cannot copy the surface's multisampled buffer, or its depth, as desktop OpenGL does.
        val target = if (fxaa || frame.ssao) offscreenFrame() else null
        target?.bind()
        frame.layerEditing?.let(::updateLayerTexture)
        renderScene(programs, frame)
        if (target == null) {
            renderTranslucent(programs, frame)
            renderCenterOfMass(programs.gouraudLight, frame)
        }
        if (target != null) {
            // GLCanvas3D::render(): the SSAO pass, then the FXAA pass.
            if (frame.ssao) {
                target.resolve(depth = true)
                target.bind()
                renderSsao(programs, frame, target)
            }
            renderTranslucent(programs, frame)
            // After the occlusion pass, which would shade it as the surface behind it.
            renderCenterOfMass(programs.gouraudLight, frame)
            target.resolve()
            if (fxaa) renderFxaa(programs.fxaa, target) else renderFrame(programs.flatTexture, target)
        }
        // GLCanvas3D::_render_overlays(): the variable layer height's bar.
        frame.layerEditing?.let { renderLayerBar(programs.variableLayerHeight, it) }
        measureFps()
    }

    /**
     * GLCanvas3D::_render_gcode_translucent(), after the SSAO pass: what the
     * layer left see-through, then the tool marker, which renderScene() leaves
     * for after it, as its depth would hide what is behind it
     * (GCodeViewer::render_translucent_toolpaths()), with the shadow map
     * bound as for the opaque toolpaths.
     */
    private fun renderTranslucent(programs: Programs, frame: SceneFrame) {
        val layer = layer?.takeIf { it.hasTranslucent() } ?: return
        bindShadowMap(true)
        layer.drawTranslucent(frame.view.toFloatArray(), frame.projection)
        renderToolMarker(programs.gouraudLight, frame)
        bindShadowMap(false)
    }

    /**
     * GLCanvas3D::CenterOfMass::render(): every marker a sphere of alternating
     * octants in its kind's two colours, seen through the object it lies in;
     * culling keeps the sphere's far half behind its near one.
     */
    private fun renderCenterOfMass(light: GlProgram, frame: SceneFrame) {
        if (frame.centerOfMass.isEmpty()) return
        val octants = massOctants ?: CenterOfMass.octants().map(::meshArray).also { massOctants = it }
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        light.use()
        light.setMatrix4("projection_matrix", frame.projection)
        light.setMatrix3("view_normal_matrix", frame.view.linearToFloatArray())
        light.setFloat("emission_factor", CenterOfMass.EMISSION)
        // The preview's faded markers of the finished print blend over what is behind them.
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        for (marker in frame.centerOfMass) {
            val world = Affine3.assemble(marker.center, Vec3.ZERO, Vec3(marker.radius, marker.radius, marker.radius))
            light.setMatrix4("view_model_matrix", (frame.view * world).toFloatArray())
            octants.forEachIndexed { index, octant ->
                val color = CenterOfMass.COLORS[marker.kind.ordinal][index]
                light.setVec4("uniform_color", color.red, color.green, color.blue, marker.alpha)
                octant.draw()
            }
        }
        light.setFloat("emission_factor", 0f)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
    }

    /** The frame drawn off screen at the view's size, made again when the view changes size. */
    private fun offscreenFrame(): GlOffscreenFrame? {
        val current = offscreen
        if (current != null && current.width == viewportWidth && current.height == viewportHeight) return current.takeIf { it.complete }
        current?.release()
        if (viewportWidth <= 0 || viewportHeight <= 0) return null
        val made = GlOffscreenFrame(viewportWidth, viewportHeight, surfaceSamples)
        offscreen = made
        return made.takeIf { it.complete }
    }

    /** GLCanvas3D::m_background: the quad over the whole view. */
    private fun screenQuad(): GlVertexArray = screenQuad ?: GlVertexArray(
        GlVertexArray.floatBuffer(
            floatArrayOf(
                -1f, -1f, 0f, 0f, 0f, 1f, -1f, 0f, 1f, 0f, 1f, 1f, 0f, 1f, 1f,
                -1f, -1f, 0f, 0f, 0f, 1f, 1f, 0f, 1f, 1f, -1f, 1f, 0f, 0f, 1f,
            ),
        ),
        listOf(GlProgram.POSITION to 3, GlProgram.TEX_COORD to 2),
        GLES30.GL_TRIANGLES,
    ).also { screenQuad = it }

    /**
     * GLCanvas3D::_render_ssao_pass(): the frame's colour and depth as they
     * are, and the frame drawn again through the ssao shader, which finds the
     * surfaces' normals from the depth.
     */
    private fun renderSsao(programs: Programs, frame: SceneFrame, target: GlOffscreenFrame) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)

        val program = programs.ssao
        program.use()
        program.setMatrix4("view_model_matrix", IDENTITY)
        program.setMatrix4("projection_matrix", IDENTITY)
        program.setInt("color_texture", 0)
        program.setInt("depth_texture", 1)
        program.setVec2("inv_tex_size", 1f / target.width, 1f / target.height)
        program.setFloat("z_far", frame.farZ)
        // The shader reconstructs the surface normal from the depth buffer, there being no normal
        // target to read: it unprojects a pixel back into view space, then measures the result
        // against world +Z expressed in view space to tell a top surface from a wall.
        Matrix4.inverse(DoubleArray(16) { frame.projection[it].toDouble() })?.let { inverse ->
            program.setMatrix4("inv_projection_matrix", FloatArray(16) { inverse[it].toFloat() })
        }
        val upView = Vec3(frame.view[0, 2], frame.view[1, 2], frame.view[2, 2]).normalized()
        program.setVec3("up_view", upView.x.toFloat(), upView.y.toFloat(), upView.z.toFloat())
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, target.texture)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, target.depthTexture)
        screenQuad().draw()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    /** The frame drawn off screen, put on the view as it is when no FXAA pass draws it. */
    private fun renderFrame(program: GlProgram, target: GlOffscreenFrame) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        program.use()
        program.setMatrix4("view_model_matrix", IDENTITY)
        program.setMatrix4("projection_matrix", IDENTITY)
        program.setInt("uniform_texture", 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, target.texture)
        screenQuad().draw()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    /**
     * _render_shadows()' mask of the plate (m_plate_shadow_mask, made again
     * for another build volume as m_plate_shadow_mask_key tells): the current
     * plate's build volume at z = 0, its rectangle, or its circle as a fan of
     * 64 triangles; no mask, and so no shadow on the plate, for another shape.
     */
    private fun plateMask(): GlVertexArray? {
        val volume = currentPrintVolume() ?: return null
        shadowMask?.takeIf { it.first == volume }?.let { return it.second }
        shadowMask?.second?.release()
        shadowMask = null
        val triangles = volume.maskTriangles() ?: return null
        return GlVertexArray(GlVertexArray.floatBuffer(triangles), listOf(GlProgram.POSITION to 3), GLES30.GL_TRIANGLES)
            .also { shadowMask = volume to it }
    }

    /**
     * GLCanvas3D::_render_objects()' print volume of the current plate: its
     * rectangle grown by BuildVolume::SceneEpsilon, its circle, or no bounds
     * for another shape.
     */
    private fun currentPrintVolume(): PrintVolume? {
        val scene = gpuBed?.scene ?: return null
        val origin = plates.currentOrigin
        val circle = scene.circle
        return when {
            scene.shape == BuildVolumeShape.RECTANGLE -> PrintVolume(
                0,
                listOf(
                    (scene.buildVolume.min.x + origin.x - SCENE_EPSILON).toFloat(),
                    (scene.buildVolume.min.y + origin.y - SCENE_EPSILON).toFloat(),
                    (scene.buildVolume.max.x + origin.x + SCENE_EPSILON).toFloat(),
                    (scene.buildVolume.max.y + origin.y + SCENE_EPSILON).toFloat(),
                ),
                listOf(0f, scene.buildVolume.max.z.toFloat()),
            )
            scene.shape == BuildVolumeShape.CIRCLE && circle != null -> PrintVolume(
                1,
                listOf((circle.center.x + origin.x).toFloat(), (circle.center.y + origin.y).toFloat(), (circle.radius + SCENE_EPSILON).toFloat(), 0f),
                listOf(0f, (scene.buildVolume.max.z + SCENE_EPSILON).toFloat()),
            )
            else -> PrintVolume(scene.shape.ordinal, listOf(-Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE), listOf(-Float.MAX_VALUE, Float.MAX_VALUE))
        }
    }

    /** GLCanvas3D::_render_fxaa_pass(): the frame drawn over the view through the fxaa shader. */
    private fun renderFxaa(program: GlProgram, target: GlOffscreenFrame) {
        val quad = screenQuad()
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        program.use()
        program.setMatrix4("view_model_matrix", IDENTITY)
        program.setMatrix4("projection_matrix", IDENTITY)
        program.setInt("uniform_texture", 0)
        program.setVec2("inv_tex_size", 1f / target.width, 1f / target.height)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, target.texture)
        quad.draw()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    /** RenderStats::get_fps_and_reset_if_needed() and increment_fps_counter(), in their order. */
    private fun measureFps() {
        val now = System.nanoTime()
        val elapsedMs = (now - measuringStart) / 1_000_000L
        if (elapsedMs > 1_000 || fpsOut == -1) {
            measuringStart = now
            fpsOut = if (elapsedMs > 0) (1_000.0 * fpsRunning / elapsedMs).toInt() else 0
            fpsRunning = 0
            onFps?.invoke(fpsOut)
        }
        ++fpsRunning
    }

    private fun renderScene(programs: Programs, frame: SceneFrame) {

        // GLCanvas3D::_render_background() draws one colour for the 3D view.
        GLES30.glClearColor(frame.background[0], frame.background[1], frame.background[2], frame.background[3])
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        // GLCanvas3D::_render_scene(): the shadow map is invalidated each frame; the 3D view and
        // the preview rebuild it, so the assembly view never samples a stale map.
        shadowMapValid = false
        // The toolpaths the shadow pass casts are those the layer then draws.
        layer?.prepare(frame.view.toFloatArray(), frame.projection)

        val bottom = !frame.lookingDownward
        val plates = plates
        gpuBed?.takeUnless { frame.assembly || frame.platesHidden }?.let { bed ->
            // Bed3D::render_internal(): the axes first.
            if (frame.showAxes) renderAxes(programs.flat, bed, frame)
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            // Bed3D stands under the current plate (Plater::set_bed_position); render_custom()
            // draws the default bed for want of a model.
            if (!bottom) {
                if (bed.model != null) renderBedModel(programs.hotbed, bed, frame, plates.currentOrigin)
                else if (bed.scene.defaultBed) renderDefaultBed(programs.flat, bed, frame, plates.currentOrigin)
            }
            renderGravityArrow(programs.flat, bed, frame)
            // PartPlateList::render()
            plates.origins.forEachIndexed { index, origin ->
                renderPlate(
                    programs, bed, frame, bottom, origin, index,
                    selected = index == plates.current,
                    name = plates.names.getOrNull(index),
                    imexMode = plates.imexModes.getOrNull(index),
                )
            }
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        }
        // GLCanvas3D::_render_scene(): the shadows after the plates, in the 3D view and the preview alone.
        if (!frame.assembly) renderShadows(programs, frame)
        // GLCanvas3D::_render() for the preview: the G-code after the bed,
        // GCodeViewer::render() drawing its shells before the toolpaths.
        renderShells(programs.gouraudLight, frame)
        renderGcode(frame)
        // GCodeViewer::render(): the marker writes depth, which would hide the translucent toolpaths behind it.
        if (layer?.hasTranslucent() != true) renderToolMarker(programs.gouraudLight, frame)
        // GLCanvas3D::_render_objects(): "phong" in the realistic view with Phong shading, "gouraud" otherwise.
        renderObjects(if (frame.phong) programs.phong else programs.gouraud, frame)
        frame.section?.let { section ->
            // render_painter_assemble_view() and ObjectClipper::render_cut(): the cut in dark grey, in the scene's depth.
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            programs.flat.use()
            programs.flat.setMatrix4("view_model_matrix", frame.view.toFloatArray())
            programs.flat.setMatrix4("projection_matrix", frame.projection)
            drawFace(programs.flat, GizmoFace(section, ASSEMBLY_SECTION_COLOR))
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        }
        renderWireframes(programs.flat, frame)
        renderSelection(programs.flat, frame)
        frame.clearance?.let { renderClearance(programs.flat, it, frame) }
        // _render_selection_sidebar_hints(): before the gizmos, which may clear the depth.
        frame.layerRangeHint?.let { renderLayerRangeHint(programs.flat, it, frame) }
        if (frame.sidebarHints.isNotEmpty()) renderSidebarHints(programs.gouraudLight, frame)
        frame.gizmo?.let { renderGizmo(programs, it, frame) }
    }

    /** Selection::render_sidebar_hints(): gouraud_light over the cleared depth. */
    private fun renderSidebarHints(light: GlProgram, frame: SceneFrame) {
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        light.use()
        light.setMatrix4("projection_matrix", frame.projection)
        for (placed in frame.sidebarHints) {
            val array = gizmoMeshes[placed.key]?.takeIf { it.first === placed.mesh }?.second ?: meshArray(placed.mesh).also { made ->
                gizmoMeshes.put(placed.key, placed.mesh to made)?.second?.release()
            }
            light.setFloat("emission_factor", placed.emission ?: 0f)
            light.setVec4("uniform_color", placed.color.red, placed.color.green, placed.color.blue, placed.color.alpha)
            light.setMatrix4("view_model_matrix", (frame.view * placed.world).toFloatArray())
            light.setMatrix3("view_normal_matrix", normalMatrix(frame.view, placed.world))
            array.draw()
        }
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    private fun uploadChanges() {
        val bed: SceneBed?
        val newObjects: List<SceneObject>?
        val newShells: List<SceneObject>?
        var newMarker: MeshData? = null
        val markerMoved: Boolean
        synchronized(lock) {
            newShells = if (shellsChanged) pendingShells else null
            shellsChanged = false
            markerMoved = markerChanged
            if (markerChanged) {
                newMarker = pendingMarkerMesh
                markerPosition = pendingMarkerPosition
                imexMarkers = pendingImexMarkers
                markerAxis = pendingMarkerAxis
                markerChanged = false
            }
            bed = if (bedChanged) pendingBed else null
            val replaceBed = bedChanged
            bedChanged = false
            newObjects = if (objectsChanged) pendingObjects else null
            objectsChanged = false
            if (layerChanged) {
                if (layer !== pendingLayer) layer?.release()
                layer = pendingLayer
                layerChanged = false
            }
            if (replaceBed) {
                gpuBed?.release()
                gpuBed = bed?.let(::GpuBed)
            }
        }
        if (newObjects != null) {
            val keys = newObjects.mapTo(HashSet()) { it.key }
            gpuObjects.keys.filter { it !in keys }.forEach { gpuObjects.remove(it)?.second?.release() }
            newObjects.forEach { sceneObject ->
                val uploaded = gpuObjects[sceneObject.key]
                if (uploaded?.first !== sceneObject.mesh) {
                    uploaded?.second?.release()
                    gpuObjects[sceneObject.key] = sceneObject.mesh to meshArray(sceneObject.mesh)
                }
            }
            val volumes = newObjects.mapTo(HashSet()) { it.index to it.key }
            sinkingContours.keys.filter { it !in volumes }.forEach { sinkingContours.remove(it)?.band?.release() }
            val wired = newObjects.filter(SceneObject::wireframe).associateBy(SceneObject::key)
            gpuWireframes.keys.filter { it !in wired }.forEach { gpuWireframes.remove(it)?.release() }
            wired.forEach { (key, sceneObject) ->
                gpuWireframes.getOrPut(key) {
                    GlVertexArray(triangleEdges(sceneObject.mesh), listOf(GlProgram.POSITION to 3), GLES30.GL_LINES)
                }
            }
            objects = newObjects
        }
        if (newShells != null) {
            val keys = newShells.mapTo(HashSet()) { it.key }
            gpuShells.keys.filter { it !in keys }.forEach { gpuShells.remove(it)?.second?.release() }
            newShells.forEach { shell ->
                val uploaded = gpuShells[shell.key]
                if (uploaded?.first !== shell.mesh) {
                    uploaded?.second?.release()
                    gpuShells[shell.key] = shell.mesh to meshArray(shell.mesh)
                }
            }
            shells = newShells
        }
        if (markerMoved && gpuMarker?.first !== newMarker) {
            gpuMarker?.second?.release()
            gpuMarker = newMarker?.let { it to meshArray(it) }
        }
    }

    /**
     * GCodeViewer::render_markers(): the hotend (SequentialView::Marker::render())
     * in white at half alpha with gouraud_light, blended, turned upside down and
     * lifted by its height and m_model_z_offset over the current vertex. While
     * the current plate prints in a parallel IDEX/IQEX mode the hotend is the
     * primary carriage's, a marker of each secondary carriage stands where the
     * plan puts it, each in its carriage's colour, and the toolhead boxes
     * follow them.
     */
    private fun renderToolMarker(light: GlProgram, frame: SceneFrame) {
        val (mesh, array) = gpuMarker ?: return
        val position = markerPosition ?: return
        val imex = imexMarkers?.takeIf { it.plan.carriages.isNotEmpty() }
        // The carriage positions: the primary at the current vertex, the secondaries from it.
        val origin = plates.currentOrigin
        val carriages = listOf(position) + imex?.plan?.carriages.orEmpty().map { it.positionFrom(position, origin) }
        val height = mesh.bounds.max.z - mesh.bounds.min.z
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        light.use()
        light.setFloat("emission_factor", 0f)
        light.setMatrix4("projection_matrix", frame.projection)
        // ORCA Tilt the model around the nozzle tip: the nozzle axis of a belt print's designed view.
        val tilt = markerAxis?.let { axis -> rotationBetween(Vec3.UNIT_Z, axis) }
        carriages.forEachIndexed { index, at ->
            // Marker::default_color() when no parallel mode is active.
            val color = imex?.colors?.getOrNull(index) ?: ColorRgba(1f, 1f, 1f, MARKER_ALPHA)
            val world = if (tilt == null) {
                Affine3.assemble(Vec3(at.x, at.y, at.z + MARKER_Z_OFFSET + height), Vec3(Math.PI, 0.0, 0.0), Vec3(1.0, 1.0, 1.0))
            } else {
                Affine3.fromPositionOrientation(at, tilt) *
                    Affine3.assemble(Vec3(0.0, 0.0, MARKER_Z_OFFSET + height), Vec3(Math.PI, 0.0, 0.0), Vec3(1.0, 1.0, 1.0))
            }
            light.setVec4("uniform_color", color.red, color.green, color.blue, color.alpha)
            light.setMatrix4("view_model_matrix", (frame.view * world).toFloatArray())
            light.setMatrix3("view_normal_matrix", normalMatrix(frame.view, world))
            array.draw()
        }
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        // The toolhead footprint boxes, imex_nozzle_clearance_x by imex_nozzle_clearance_y and as
        // tall as the larger of the two, from the nozzle tip up, each moved by its box offsets so
        // the nozzle lands at the edge its carriage could collide from; hidden while "Show IDEX/IQEX
        // Toolhead" is off.
        val plan = imex?.plan
        if (imex != null && plan != null && imex.toolheadBoxes && plan.boxWidthX > 0.0 && plan.boxWidthY > 0.0) {
            val boxHeight = max(plan.boxWidthX, plan.boxWidthY)
            val cube = grabberCube ?: meshArray(GrabberMeshes.cube).also { grabberCube = it }
            val offsets = listOf(plan.primaryBoxOffsetX to plan.primaryBoxOffsetY) + plan.carriages.map { it.boxOffsetX to it.boxOffsetY }
            carriages.forEachIndexed { index, at ->
                val (offsetX, offsetY) = offsets[index]
                val color = imex.colors.getOrNull(index) ?: return@forEachIndexed
                // its_make_cube(wx, wy, h) stands from its origin; the grabber's cube is centred on it.
                val world = Affine3().translated(Vec3(at.x + offsetX, at.y + offsetY, at.z)) *
                    Affine3.assemble(Vec3(plan.boxWidthX / 2.0, plan.boxWidthY / 2.0, boxHeight / 2.0), Vec3.ZERO, Vec3(plan.boxWidthX, plan.boxWidthY, boxHeight))
                light.setVec4("uniform_color", color.red, color.green, color.blue, color.alpha)
                light.setMatrix4("view_model_matrix", (frame.view * world).toFloatArray())
                light.setMatrix3("view_normal_matrix", normalMatrix(frame.view, world))
                cube.draw()
            }
        }
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    /**
     * GCodeViewer::render_shells(): gouraud_light with emission 0.1, blended
     * without writing the depth (GLVolumeCollection::render() of the
     * transparent volumes, the farthest first), so the toolpaths drawn after
     * them show through.
     */
    private fun renderShells(light: GlProgram, frame: SceneFrame) {
        if (shells.isEmpty()) return
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        light.use()
        light.setFloat("emission_factor", SHELL_EMISSION)
        light.setMatrix4("projection_matrix", frame.projection)
        // volumes_to_render(): by the top of their boxes in the camera's frame.
        for (shell in shells.sortedBy { it.mesh.bounds.transformed(frame.view * it.world).max.z }) {
            val mesh = gpuShells[shell.key]?.second ?: continue
            light.setVec4("uniform_color", shell.color.red, shell.color.green, shell.color.blue, shell.color.alpha)
            light.setMatrix4("view_model_matrix", (frame.view * shell.world).toFloatArray())
            light.setMatrix3("view_normal_matrix", normalMatrix(frame.view, shell.world))
            val leftHanded = shell.world.isLeftHanded
            if (leftHanded) GLES30.glFrontFace(GLES30.GL_CW)
            mesh.draw()
            if (leftHanded) GLES30.glFrontFace(GLES30.GL_CCW)
        }
        light.setFloat("emission_factor", 0f)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    /** Bed3D::render_model(). */
    private fun renderBedModel(program: GlProgram, bed: GpuBed, frame: SceneFrame, origin: Vec3) {
        val model = bed.model ?: return
        val world = Affine3().translated(bed.scene.modelOffset + origin)
        program.use()
        program.setFloat("emission_factor", 0f)
        program.setMatrix4("volume_world_matrix", world.toFloatArray())
        program.setMatrix4("view_model_matrix", (frame.view * world).toFloatArray())
        program.setMatrix4("projection_matrix", frame.projection)
        program.setMatrix3("view_normal_matrix", normalMatrix(frame.view, world))
        program.setInt("print_volume.type", -1)
        val color = if (frame.dark) BED_MODEL_COLOR_DARK else BED_MODEL_COLOR
        program.setVec4("uniform_color", color[0], color[1], color[2], color[3])
        model.draw()
    }

    /**
     * Bed3D::render_default(): the printable area at the plate's ground in
     * the bed model's colour, blended without writing the depth.
     */
    private fun renderDefaultBed(flat: GlProgram, bed: GpuBed, frame: SceneFrame, origin: Vec3) {
        flat.use()
        flat.setMatrix4("view_model_matrix", (frame.view * Affine3().translated(Vec3(origin.x, origin.y, (GROUND_Z - LOGO_Z).toDouble()))).toFloatArray())
        flat.setMatrix4("projection_matrix", frame.projection)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        val color = if (frame.dark) BED_MODEL_COLOR_DARK else BED_MODEL_COLOR
        // ORCA shift color a darker tone to fix difference between flat / gouraud_light shader
        flat.setVec4("uniform_color", color[0] * 0.8f, color[1] * 0.8f, color[2] * 0.8f, color[3])
        bed.plateTriangles.draw()
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /**
     * PartPlate::render() for the plate at [index], standing at [origin]: the
     * background of a plate other than the current one, the excluded area, the
     * grid, the current plate's texture, and the plate's number.
     */
    private fun renderPlate(
        programs: Programs,
        bed: GpuBed,
        frame: SceneFrame,
        bottom: Boolean,
        origin: Vec3,
        index: Int,
        selected: Boolean,
        name: String?,
        imexMode: String? = null,
    ) {
        val view = (frame.view * Affine3().translated(origin)).toFloatArray()
        val flat = programs.flat
        flat.use()
        flat.setMatrix4("view_model_matrix", view)
        flat.setMatrix4("projection_matrix", frame.projection)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        if (!bottom) {
            GLES30.glDepthMask(false)
            // render_background(): the current plate has none.
            if (!selected) {
                val background = if (frame.dark) UNSELECT_DARK_COLOR else UNSELECT_COLOR
                flat.setVec4("uniform_color", background[0], background[1], background[2], background[3])
                bed.plateTriangles.draw()
            }
            // render_exclude_area()
            val exclude = if (selected) EXCLUDE_AREA_COLOR else EXCLUDE_AREA_UNSELECTED_COLOR
            flat.setVec4("uniform_color", exclude[0], exclude[1], exclude[2], exclude[3])
            bed.excludeTriangles.draw()
            imexMode?.let { renderImexZones(flat, bed, it) }
            renderExclusionVolumePreviews(flat, bed, index, selected)
            GLES30.glDepthMask(true)
        }

        // render_height_limit(), HEIGHT_LIMIT_BOTH for the current plate (PartPlateList::render()).
        val heightLimits = frame.heightLimits
        if (selected && heightLimits != null) {
            val (lower, upper) = bed.heightLimits(heightLimits)
            GLES30.glLineWidth(lineWidth(3f * frame.pixelScale))
            flat.setVec4("uniform_color", HEIGHT_LIMIT_BOTTOM_COLOR[0], HEIGHT_LIMIT_BOTTOM_COLOR[1], HEIGHT_LIMIT_BOTTOM_COLOR[2], HEIGHT_LIMIT_BOTTOM_COLOR[3])
            lower.draw()
            flat.setVec4("uniform_color", HEIGHT_LIMIT_TOP_COLOR[0], HEIGHT_LIMIT_TOP_COLOR[1], HEIGHT_LIMIT_TOP_COLOR[2], HEIGHT_LIMIT_TOP_COLOR[3])
            upper.draw()
            GLES30.glLineWidth(1f)
        }

        // render_grid(), while show_plate_gridlines is on
        if (frame.showGridlines) {
            val lineColor = when {
                bottom -> LINE_BOTTOM_COLOR
                selected && frame.dark -> LINE_TOP_SELECTED_DARK_COLOR
                selected -> LINE_TOP_SELECTED_COLOR
                frame.dark -> LINE_TOP_DARK_COLOR
                else -> LINE_TOP_COLOR
            }
            flat.setVec4("uniform_color", lineColor[0], lineColor[1], lineColor[2], lineColor[3])
            GLES30.glLineWidth(lineWidth(1f * frame.pixelScale))
            bed.thinGridLines.draw()
            GLES30.glLineWidth(lineWidth(2f * frame.pixelScale))
            bed.boldGridLines.draw()
            GLES30.glLineWidth(1f)
        }
        GLES30.glDisable(GLES30.GL_BLEND)

        // render_logo() and render_logo_texture(), for the current plate
        val texture = bed.texture
        if (!bottom && selected && texture != null) {
            val printbed = programs.printbed
            printbed.use()
            printbed.setMatrix4("view_model_matrix", view)
            printbed.setMatrix4("projection_matrix", frame.projection)
            printbed.setBoolean("transparent_background", false)
            printbed.setBoolean("svg_source", false)
            printbed.setInt("in_texture", 0)
            GLES30.glDepthMask(false)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture.id)
            bed.plateTriangles.draw()
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glDepthMask(true)
        }
        // render_logo() of a Bambu Lab plate: the parts of its plate type's picture, the
        // calibration lines in the 3D view, and the extruders' own areas, each by render_logo_texture().
        val logos = if (!bottom && selected) {
            bed.logos.filter { logo ->
                when (logo.kind) {
                    BedLogoKind.BED_TYPE -> logo.bedType == frame.bedType
                    BedLogoKind.CALIBRATION -> frame.calibrationLogo
                    BedLogoKind.EXTRUDER_AREA -> true
                }
            }.sortedBy { LOGO_ORDER.indexOf(it.kind) }
        } else {
            emptyList()
        }
        if (logos.isNotEmpty()) {
            val printbed = programs.printbed
            printbed.use()
            printbed.setMatrix4("view_model_matrix", view)
            printbed.setMatrix4("projection_matrix", frame.projection)
            printbed.setBoolean("transparent_background", false)
            printbed.setBoolean("svg_source", false)
            printbed.setInt("in_texture", 0)
            GLES30.glDepthMask(false)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            for (logo in logos) {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, logo.texture.id)
                logo.triangles.draw()
            }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glDepthMask(true)
        }

        // render_only_numbers()
        if (index < MAX_PLATE_COUNT) {
            val label = labelTextures.getOrPut(index) { PlateLabels.image(index).let { GlTexture(it.width, it.height, it.rgba) } }
            val printbed = programs.printbed
            printbed.use()
            printbed.setMatrix4("view_model_matrix", view)
            printbed.setMatrix4("projection_matrix", frame.projection)
            printbed.setBoolean("transparent_background", bottom)
            printbed.setBoolean("svg_source", false)
            printbed.setInt("in_texture", 0)
            GLES30.glDepthMask(false)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, label.id)
            bed.labelQuad.draw()
            // render_plate_name_texture()
            if (name != null) {
                val (nameTexture, quad) = bed.nameLabel(name)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, nameTexture.id)
                quad.draw()
            }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glDepthMask(true)
        }
    }

    /**
     * Bed3D::Axes::render(): a cylinder along each axis from the origin, in the
     * axis's colour, drawn flat as OrcaSlicer draws them.
     */
    private fun renderAxes(program: GlProgram, bed: GpuBed, frame: SceneFrame) {
        val origin = Vec3(0.0, 0.0, GROUND_Z.toDouble())
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        program.use()
        program.setMatrix4("projection_matrix", frame.projection)
        listOf(
            AXIS_X_COLOR to Vec3(0.0, 0.5 * Math.PI, 0.0),
            AXIS_Y_COLOR to Vec3(-0.5 * Math.PI, 0.0, 0.0),
            AXIS_Z_COLOR to Vec3.ZERO,
        ).forEach { (color, rotation) ->
            val transform = Affine3.assemble(origin, rotation, Vec3(1.0, 1.0, 1.0))
            program.setMatrix4("view_model_matrix", (frame.view * transform).toFloatArray())
            program.setVec4("uniform_color", color[0], color[1], color[2], color[3])
            bed.axis.draw()
        }
    }

    /**
     * Bed3D::render_gravity_arrow(): on a plate the printer tilts, a plain yellow
     * line from the axes' origin along the tilted "up" — the way the layers lean,
     * i.e. the gantry — drawn like the bed axes and shorter than them.
     */
    private fun renderGravityArrow(program: GlProgram, bed: GpuBed, frame: SceneFrame) {
        val up = bed.scene.gravityUp ?: return
        val arrow = bed.gravityArrow ?: return
        // The cylinder model points along +Z: the rotation that aligns it with up.
        val rotation = rotationBetween(Vec3.UNIT_Z, up)
        val world = Affine3.fromPositionOrientation(Vec3(0.0, 0.0, GROUND_Z.toDouble()), rotation)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        program.use()
        program.setMatrix4("projection_matrix", frame.projection)
        program.setMatrix4("view_model_matrix", (frame.view * world).toFloatArray())
        program.setVec4("uniform_color", GRAVITY_ARROW_COLOR[0], GRAVITY_ARROW_COLOR[1], GRAVITY_ARROW_COLOR[2], GRAVITY_ARROW_COLOR[3])
        arrow.draw()
    }

    /**
     * The belt purge prism of the current plate as GLCanvas3D draws its volume:
     * gouraud_light in the filament's colour at alpha 0.66, blended, after the
     * opaque volumes.
     */
    private fun renderBeltPurgeTower(light: GlProgram, frame: SceneFrame) {
        val (islands, color) = beltPurgeTower ?: return
        val cube = grabberCube ?: meshArray(GrabberMeshes.cube).also { grabberCube = it }
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        light.use()
        light.setFloat("emission_factor", 0f)
        light.setMatrix4("projection_matrix", frame.projection)
        light.setVec4("uniform_color", color.red, color.green, color.blue, BELT_PURGE_TOWER_ALPHA)
        for (island in islands) {
            // The grabber's unit cube is centred on its origin.
            val world = Affine3.assemble(island.center(), Vec3.ZERO, island.size())
            light.setMatrix4("view_model_matrix", (frame.view * world).toFloatArray())
            light.setMatrix3("view_normal_matrix", normalMatrix(frame.view, world))
            cube.draw()
        }
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
    }

    /**
     * GLCanvas3D::_render_shadows(): in the realistic view with shadows, the
     * depth of the shadow casters as the light sees them, into a map fitted
     * to them and to their shadow on the plate, which the objects and the
     * toolpaths sample for their own shadows; then the current plate drawn as
     * a receiver of the same map, darkened where the light is occluded. The
     * casters are the printable model parts but the wipe tower or, on the
     * Preview page once sliced, the toolpaths. A static light keeps the map
     * until its frustum or the casters change.
     */
    private fun renderShadows(programs: Programs, frame: SceneFrame) {
        if (!frame.realistic) return
        val mode = frame.shadows
        if (mode == ShadowMode.OFF) return

        // The preview canvas holds no volumes of its own for FFF. Once slicing has run its printed
        // geometry is the G-code toolpaths, which both cast into the map here and sample it back in
        // _render_gcode; before slicing there are only shells, and nothing casts at all. View3D
        // uses the volumes. The shells are deliberately never casters: they are a translucent ghost
        // of the whole object, so they would drop the solid shadow of a print that has not been
        // sliced, and at any layer below the last, one that is not there yet.
        val toolpaths = layer?.shadowCasters()
        if (toolpaths == null && objects.isEmpty()) return
        val casters = if (toolpaths == null) objects.filter(::castsShadow) else emptyList()

        // Orbit: the light used for shading, fixed to the camera. Static: a world light, also used for shading.
        val dirToLight = if (mode == ShadowMode.STATIC) {
            STATIC_LIGHT_DIR
        } else {
            (frame.view.linearRow(0) * LIGHT_DIR_EYE.x + frame.view.linearRow(1) * LIGHT_DIR_EYE.y + frame.view.linearRow(2) * LIGHT_DIR_EYE.z).normalized()
        }

        // Bounding box of the printable objects (the shadow casters).
        var objBox: Box3? = null
        if (toolpaths != null) {
            // Merged corner by corner: BoundingBoxf3(min, max) marks itself undefined at zero
            // Z extent, which a single layer print gives, and the check below would then drop
            // every shadow in the frame.
            val paths = toolpaths.pathsBounds
            if (paths.min.x <= paths.max.x && paths.min.y <= paths.max.y && paths.min.z <= paths.max.z) {
                objBox = Box3(Vec3(paths.min.x, paths.min.y, paths.min.z), Vec3(paths.max.x, paths.max.y, paths.max.z))
            }
            // Only the enabled layers are drawn, so fitting the map to the whole print wastes
            // its depth range and makes contact shadows shift as the slider moves. The z = 0
            // shadow is enclosed separately below, so the plate shadow is unaffected. A belt
            // print's layers are tilted and its layer Zs are print Zs, which bound none of its
            // toolpaths in either view, so it keeps the whole print.
            val layerZs = toolpaths.layerZs
            if (layerZs.isNotEmpty() && objBox != null && !toolpaths.beltView) {
                val top = min(toolpaths.layersRange.getOrElse(1) { layerZs.size - 1 }, layerZs.size - 1)
                val bottom = min(toolpaths.layersRange.getOrElse(0) { 0 }, top)
                // Layer Z drops back down for each object in a by object print, so take the highest enabled layer.
                val maxZ = (bottom..top).maxOf { layerZs[it].toDouble() }
                objBox = objBox.copy(max = objBox.max.copy(z = max(objBox.min.z, min(objBox.max.z, maxZ))))
            }
        } else {
            for (volume in casters) objBox = objBox?.merge(volume.bounds) ?: volume.bounds
        }
        val box = objBox ?: return // no objects to cast shadows

        // Orthographic light-space basis (z points toward the light).
        val up = if (abs(dirToLight.z) > 0.99) Vec3.UNIT_Y else Vec3.UNIT_Z
        val zAxis = dirToLight
        val xAxis = up.cross(zAxis).normalized()
        val yAxis = zAxis.cross(xAxis).normalized()

        // Fit the frustum to the object AABB *and* the object's shadow projected onto the plate
        // (clamped to the plate footprint). This keeps the map tight/high-res for short shadows
        // while still covering long shadows at grazing light angles, which previously fell outside
        // the map and were clipped.
        val rayDir = -dirToLight // direction the shadow travels
        val plateBox = currentPlateBox() ?: box

        var lmin = Vec3(Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE)
        var lmax = Vec3(-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE)
        fun enclose(p: Vec3) {
            val lp = Vec3(xAxis.dot(p), yAxis.dot(p), zAxis.dot(p))
            lmin = Vec3(min(lmin.x, lp.x), min(lmin.y, lp.y), min(lmin.z, lp.z))
            lmax = Vec3(max(lmax.x, lp.x), max(lmax.y, lp.y), max(lmax.z, lp.z))
        }
        // The plate area a shadow can reach: the casters' footprint and where their corners land on z = 0.
        var reachMinX = Double.MAX_VALUE
        var reachMinY = Double.MAX_VALUE
        var reachMaxX = -Double.MAX_VALUE
        var reachMaxY = -Double.MAX_VALUE
        fun reach(p: Vec3) {
            reachMinX = min(reachMinX, p.x)
            reachMinY = min(reachMinY, p.y)
            reachMaxX = max(reachMaxX, p.x)
            reachMaxY = max(reachMaxY, p.y)
        }
        for (i in 0 until 8) {
            val corner = Vec3(
                if (i and 1 != 0) box.max.x else box.min.x,
                if (i and 2 != 0) box.max.y else box.min.y,
                if (i and 4 != 0) box.max.z else box.min.z,
            )
            enclose(corner)
            reach(corner)
            // Where this corner's shadow lands on z = 0, clamped to the plate so a grazing angle
            // (t -> infinity) stays bounded.
            if (rayDir.z < -1e-6) {
                val t = -corner.z / rayDir.z
                val s = corner + rayDir * t
                val landed = Vec3(min(max(s.x, plateBox.min.x), plateBox.max.x), min(max(s.y, plateBox.min.y), plateBox.max.y), 0.0)
                enclose(landed)
                reach(landed)
            }
        }

        // Light "camera" placed just past the nearest enclosed point, looking toward the scene.
        val range = lmax.z - lmin.z
        val margin = max(1.0, 0.05 * range)
        val cx = 0.5 * (lmin.x + lmax.x)
        val cy = 0.5 * (lmin.y + lmax.y)
        val eye = xAxis * cx + yAxis * cy + zAxis * (lmax.z + margin)

        val lightView = Affine3.fromRows(
            doubleArrayOf(xAxis.x, xAxis.y, xAxis.z, -xAxis.dot(eye)),
            doubleArrayOf(yAxis.x, yAxis.y, yAxis.z, -yAxis.dot(eye)),
            doubleArrayOf(zAxis.x, zAxis.y, zAxis.z, -zAxis.dot(eye)),
        )

        // Ortho fit to the light-space extent (symmetric in X/Y around cx,cy; +2% edge padding).
        val halfX = max(0.5 * (lmax.x - lmin.x), 1.0) * 1.02
        val halfY = max(0.5 * (lmax.y - lmin.y), 1.0) * 1.02
        val nearZ = margin * 0.5
        val farZ = range + margin * 1.5
        val lightProjection = Affine3.fromRows(
            doubleArrayOf(1.0 / halfX, 0.0, 0.0, 0.0),
            doubleArrayOf(0.0, 1.0 / halfY, 0.0, 0.0),
            doubleArrayOf(0.0, 0.0, -2.0 / (farZ - nearZ), -(farZ + nearZ) / (farZ - nearZ)),
        )

        val lightVp = lightProjection * lightView
        shadowLightVp = lightVp.toFloatArray()

        // Create / resize the depth texture and FBO
        val size = SHADOW_MAP_SIZE

        // Padded by the filter's 2 texel reach, stretched where the light grazes the plate.
        val reachMargin = 3.0 * 2.0 * max(halfX, halfY) / size / max(0.1, abs(dirToLight.z))
        shadowPlateBounds[0] = (reachMinX - reachMargin).toFloat()
        shadowPlateBounds[1] = (reachMinY - reachMargin).toFloat()
        shadowPlateBounds[2] = (reachMaxX + reachMargin).toFloat()
        shadowPlateBounds[3] = (reachMaxY + reachMargin).toFloat()
        if (shadowMapTexture == 0) {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            shadowMapTexture = ids[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowMapTexture)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
            // OpenGL ES 3.0 has no GL_CLAMP_TO_BORDER with its border of 1: the map's edge, which
            // the padding above keeps clear of the casters, stays at the cleared far depth instead.
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            shadowMapSize = 0
        }
        if (shadowMapSize != size) {
            // Compared in the shaders, which read it through a sampler2D: no compare mode.
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowMapTexture)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, size, size, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null)
            shadowMapSize = size
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        if (shadowMapFramebuffer == 0) {
            val ids = IntArray(1)
            GLES30.glGenFramebuffers(1, ids, 0)
            shadowMapFramebuffer = ids[0]
        }

        // A static light keeps the map until its frustum or the casters change.
        var cacheKey = 0L
        if (mode == ShadowMode.STATIC) {
            cacheKey = toolpaths?.signature ?: shadowCastersSignature(casters, frame)
            for (value in lightVp.elements()) cacheKey = hashCombine(cacheKey, value.toBits())
        }
        if (cacheKey != 0L && cacheKey == shadowMapKey) {
            shadowMapValid = true
        } else {
            shadowMapKey = 0L
            // Save OpenGL state that we will modify: the frame may be drawn off screen (GlOffscreenFrame).
            val previousViewport = IntArray(4)
            GLES30.glGetIntegerv(GLES30.GL_VIEWPORT, previousViewport, 0)
            val previousFramebuffer = IntArray(1)
            GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, previousFramebuffer, 0)
            val previousColorMask = BooleanArray(4)
            GLES30.glGetBooleanv(GLES30.GL_COLOR_WRITEMASK, previousColorMask, 0)
            val previousCull = GLES30.glIsEnabled(GLES30.GL_CULL_FACE)
            val previousDepthFunc = IntArray(1)
            GLES30.glGetIntegerv(GLES30.GL_DEPTH_FUNC, previousDepthFunc, 0)
            val previousDepthMask = BooleanArray(1)
            GLES30.glGetBooleanv(GLES30.GL_DEPTH_WRITEMASK, previousDepthMask, 0)
            // OrcaSlicer's frame keeps the depth test on; this renderer's passes leave it off.
            val previousDepthTest = GLES30.glIsEnabled(GLES30.GL_DEPTH_TEST)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowMapFramebuffer)
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowMapTexture, 0)
            // glDrawBuffer(GL_NONE), which OpenGL ES sets with glDrawBuffers().
            GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
            GLES30.glReadBuffer(GLES30.GL_NONE)

            if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, previousFramebuffer[0])
                shadowMapValid = false
            } else {
                GLES30.glViewport(0, 0, size, size)
                GLES30.glColorMask(false, false, false, false)
                GLES30.glEnable(GLES30.GL_DEPTH_TEST)
                GLES30.glDepthMask(true)
                GLES30.glDepthFunc(GLES30.GL_LESS)
                GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
                GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
                GLES30.glPolygonOffset(4f, 4f)
                GLES30.glDisable(GLES30.GL_CULL_FACE)

                if (toolpaths != null) {
                    layer?.drawShadowCasters(lightView.toFloatArray(), lightProjection.toFloatArray(), floatArrayOf(eye.x.toFloat(), eye.y.toFloat(), eye.z.toFloat()))
                } else {
                    // Only this branch draws through "flat_clip"; the toolpaths bring their own program.
                    val program = programs.flatClip
                    program.use()
                    program.setMatrix4("projection_matrix", lightProjection.toFloatArray())
                    // Clipped as _render_objects() clips them, so a cut away part casts no shadow.
                    program.setVec2("z_range", -Float.MAX_VALUE, Float.MAX_VALUE)
                    for (volume in casters) {
                        val mesh = gpuObjects[volume.key]?.second ?: continue
                        val plane = clippingPlaneOf(frame, volume)
                        program.setVec4("clipping_plane", plane[0], plane[1], plane[2], plane[3])
                        program.setMatrix4("volume_world_matrix", volume.world.toFloatArray())
                        program.setMatrix4("view_model_matrix", (lightView * volume.world).toFloatArray())
                        mesh.draw()
                    }
                }

                // Restore state
                GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
                GLES30.glColorMask(previousColorMask[0], previousColorMask[1], previousColorMask[2], previousColorMask[3])
                if (previousCull) GLES30.glEnable(GLES30.GL_CULL_FACE) else GLES30.glDisable(GLES30.GL_CULL_FACE)
                GLES30.glDepthFunc(previousDepthFunc[0])
                GLES30.glDepthMask(previousDepthMask[0])
                if (!previousDepthTest) GLES30.glDisable(GLES30.GL_DEPTH_TEST)
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, previousFramebuffer[0])
                GLES30.glViewport(previousViewport[0], previousViewport[1], previousViewport[2], previousViewport[3])

                shadowMapValid = true
            }
            if (shadowMapValid) shadowMapKey = cacheKey
        }

        // Unified plate shadow: draw the build-plate footprint and darken it wherever the same
        // depth shadow map (built above) says the light is occluded. This replaces the old planar
        // stencil projection so plate, object and self shadows all come from one technique.
        if (!shadowMapValid) return
        val mask = plateMask() ?: return

        // Blend the shadow over the already-drawn plate. Depth test keeps it behind anything
        // already in front; depth writes are off, and a small negative polygon offset lifts it
        // just above the bed to avoid z-fighting.
        val previousDepthMask = BooleanArray(1)
        GLES30.glGetBooleanv(GLES30.GL_DEPTH_WRITEMASK, previousDepthMask, 0)
        val previousDepthFunc = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_DEPTH_FUNC, previousDepthFunc, 0)
        val previousDepthTest = GLES30.glIsEnabled(GLES30.GL_DEPTH_TEST)

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glPolygonOffset(-1f, -1f)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + SHADOW_MAP_UNIT)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowMapTexture)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)

        val program = programs.printbedShadow
        program.use()
        program.setMatrix4("view_model_matrix", frame.view.toFloatArray())
        program.setMatrix4("projection_matrix", frame.projection)
        program.setInt("shadow_map", SHADOW_MAP_UNIT)
        program.setMatrix4("shadow_light_vp", shadowLightVp)
        program.setFloat("shadow_intensity", SHADOW_INTENSITY)
        program.setFloat("shadow_map_texel", 1f / shadowMapSize)
        program.setVec4("shadow_bounds", shadowPlateBounds[0], shadowPlateBounds[1], shadowPlateBounds[2], shadowPlateBounds[3])
        mask.draw()

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + SHADOW_MAP_UNIT)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)

        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthFunc(previousDepthFunc[0])
        GLES30.glDepthMask(previousDepthMask[0])
        if (!previousDepthTest) GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    /** A shadow caster of _render_shadows(): a printable model part, not a modifier nor the wipe tower. */
    private fun castsShadow(volume: SceneObject): Boolean =
        volume.printable && !volume.modifier && !volume.overlay && volume.index != WIPE_TOWER_INDEX

    /**
     * The plane renderObjects() clips [volume] with: the frame's, which a
     * painting tool's section gives its copy alone (drawVolume()), or
     * ClippingPlane::ClipsNothing().
     */
    private fun clippingPlaneOf(frame: SceneFrame, volume: SceneObject): FloatArray =
        frame.clippingPlane?.takeIf { frame.clippedIndex == null || frame.clippedIndex == volume.index } ?: CLIPS_NOTHING

    /**
     * GLCanvas3D::_shadow_casters_signature() of the model parts: the planes
     * they are clipped with and the Z range they are drawn in, and each
     * caster's mesh, its box and its world matrix.
     */
    private fun shadowCastersSignature(casters: List<SceneObject>, frame: SceneFrame): Long {
        var hash = 1L
        val plane = frame.clippingPlane ?: CLIPS_NOTHING
        for (value in plane) hash = hashCombine(hash, value.toDouble().toBits())
        hash = hashCombine(hash, frame.clippedIndex?.toLong() ?: -1L)
        // volumes_z_range(): the volumes are drawn in no Z range.
        for (value in listOf(-Float.MAX_VALUE, Float.MAX_VALUE)) hash = hashCombine(hash, value.toDouble().toBits())
        for (volume in casters) {
            hash = hashCombine(hash, System.identityHashCode(volume.mesh).toLong())
            hash = hashCombine(hash, volume.mesh.cornerCount.toLong())
            val box = volume.mesh.bounds
            for (value in listOf(box.min.x, box.min.y, box.min.z, box.max.x, box.max.y, box.max.z)) hash = hashCombine(hash, value.toBits())
            for (value in volume.world.elements()) hash = hashCombine(hash, value.toBits())
        }
        return hash
    }

    /** The current plate's build volume, bounding_volume() of the bed's BuildVolume; null without a bed. */
    private fun currentPlateBox(): Box3? {
        val scene = gpuBed?.scene ?: return null
        val origin = plates.currentOrigin
        return Box3(scene.buildVolume.min + origin, scene.buildVolume.max + origin)
    }

    /**
     * GLCanvas3D::_render_gcode(): the toolpaths receive the same depth map
     * they were rendered into by _render_shadows, which is what gives them
     * object-on-object and self shadows, with the tone, the light and the gloss
     * of the view.
     */
    private fun renderGcode(frame: SceneFrame) {
        val layer = layer ?: return
        // Intensity 0 short-circuits the lookup in the shader, so this is inert whenever the map is missing.
        if (bindShadowMap(true)) {
            layer.setShadowMap(SHADOW_MAP_UNIT, shadowLightVp, SHADOW_INTENSITY, 1f / shadowMapSize)
        } else {
            layer.setShadowMap(SHADOW_MAP_UNIT, IDENTITY, 0f, 0f)
        }
        // The lighting term leaves the print dimmer and duller than the legend colours. Saturation
        // pays back the duller half in both modes; brightness only where something takes light off
        // again - realistic view with at least one lossy pass on - else the lift would just clip.
        val lossyPasses = frame.realistic && (frame.shadows != ShadowMode.OFF || frame.ssaoSetting)
        layer.setTone(if (lossyPasses) 1.1f else 1f, 1.15f)
        layer.setLightTopDir(staticLightDirEye(frame)?.let { floatArrayOf(it.x.toFloat(), it.y.toFloat(), it.z.toFloat()) } ?: LIGHT_TOP_DIR)
        layer.setGloss(frame.gloss)
        layer.draw(frame.view.toFloatArray(), frame.projection)
        bindShadowMap(false)
    }

    /** GLCanvas3D::_bind_gcode_shadow_map(): the shadow map bound to its unit, or unbound; false while there is none. */
    private fun bindShadowMap(bind: Boolean): Boolean {
        if (!shadowMapValid || shadowMapTexture == 0 || shadowMapSize == 0) return false
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + SHADOW_MAP_UNIT)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (bind) shadowMapTexture else 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        return true
    }

    /**
     * GLCanvas3D::_static_light_dir_eye(): with static shadows in the realistic
     * view, the scene is lit from their light, STATIC_LIGHT_DIR in eye space.
     */
    private fun staticLightDirEye(frame: SceneFrame): Vec3? =
        if (!frame.realistic || frame.shadows != ShadowMode.STATIC) null else frame.view.transformVector(STATIC_LIGHT_DIR).normalized()

    /** SequentialPrintClearance::render(): with its fill as a failing validation shows it, greyed without it while a drag shows it. */
    private fun renderClearance(program: GlProgram, clearance: SceneClearance, frame: SceneFrame) {
        val arrays = clearanceArrays?.takeIf { it.first === clearance }?.second ?: run {
            clearanceArrays?.second?.forEach(GlVertexArray::release)
            listOf(clearance.lines to GLES30.GL_LINES, clearance.fill to GLES30.GL_TRIANGLES, clearance.heightLimits to GLES30.GL_TRIANGLES)
                .map { (points, mode) -> GlVertexArray(GlVertexArray.floatBuffer(points), listOf(GlProgram.POSITION to 3), mode) }
                .also { clearanceArrays = clearance to it }
        }
        val (perimeter, fill, heightLimit) = arrays
        program.use()
        program.setMatrix4("view_model_matrix", frame.view.toFloatArray())
        program.setMatrix4("projection_matrix", frame.projection)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glLineWidth(lineWidth(frame.pixelScale))
        val color = if (clearance.renderFill) CLEARANCE_FILL_COLOR else CLEARANCE_NO_FILL_COLOR
        program.setVec4("uniform_color", color[0], color[1], color[2], color[3])
        perimeter.draw()
        // The fill keeps the colour set_polygons() gave its geometry.
        program.setVec4("uniform_color", 0.8f, 0.8f, 1f, 0.5f)
        fill.draw()
        program.setVec4("uniform_color", color[0], color[1], color[2], color[3])
        heightLimit.draw()
        GLES30.glLineWidth(1f)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    /** GLCanvas3D::_render_objects() and GLVolumeCollection::render() for opaque volumes. */
    private fun renderObjects(program: GlProgram, frame: SceneFrame) {
        if (objects.isEmpty()) return
        val bed = gpuBed?.scene
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        // GLVolumeCollection::render(): the sinking contours of the volumes not moved, in the scene's depth;
        // those of the moved ones over everything once the volumes are drawn.
        val layerEditing = frame.layerEditing
        val shown = if (layerEditing == null) objects else objects.filterNot(layerEditing::draws)
        val (forcedContours, contours) = shown.filter { frame.sinkingContours && drawsSinkingContour(it) }
            .partition { frame.forceSinkingContours && frame.selects(it) }
        programs?.let { renderSinkingContours(it.flat, frame, contours, over = false) }
        // Orca: X-Ray replaces both shaded passes with a single one; the collision volumes'
        // intersections still follow it, and the IDEX/IQEX ghosts go through its shader.
        if (frame.xray) {
            programs?.let { all ->
                renderXrayVolumes(all.xray, frame, shown)
                if (!frame.assembly && !frame.platesHidden) renderExclusionVolumeIntersections(all.flat, frame)
                if (!frame.assembly) {
                    renderBeltPurgeTower(all.gouraudLight, frame)
                    renderImexGhostsXray(all.xray, frame)
                }
                renderSinkingContours(all.flat, frame, forcedContours, over = true)
            }
            GLES30.glDisable(GLES30.GL_CULL_FACE)
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
            return
        }
        program.use()
        // GLCanvas3D::_render_objects(): opengl_phong_ssao as it is, which the phong shader leaves to the SSAO pass.
        program.setBoolean("enable_ssao", frame.ssaoSetting)
        // Set on every use: the program is shared, so a canvas that leaves it unset would inherit
        // the last canvas's choice (the Design tab's studio lighting is 1).
        program.setInt("lighting_model", 0)
        program.setBoolean("translucent_gloss", frame.realistic)
        // Object-on-object and self shadows: sample the depth map built in _render_shadows().
        // shadow_intensity == 0 disables the effect entirely (unchanged behavior when off / unsupported).
        val shadowed = shadowMapValid && shadowMapTexture != 0
        if (shadowed) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + SHADOW_MAP_UNIT)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowMapTexture)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            program.setInt("shadow_map", SHADOW_MAP_UNIT)
            program.setMatrix4("shadow_light_vp", shadowLightVp)
            program.setFloat("shadow_map_texel", 1f / shadowMapSize)
            program.setFloat("shadow_intensity", SHADOW_INTENSITY)
        } else {
            program.setFloat("shadow_intensity", 0f)
        }
        val staticLight = staticLightDirEye(frame)
        program.setBoolean("use_static_light", staticLight != null)
        if (staticLight != null) program.setVec3("static_light_dir", staticLight.x.toFloat(), staticLight.y.toFloat(), staticLight.z.toFloat())
        program.setFloat("z_far", frame.farZ)
        program.setFloat("z_near", frame.nearZ)
        program.setMatrix4("projection_matrix", frame.projection)
        program.setVec2("z_range", -Float.MAX_VALUE, Float.MAX_VALUE)
        // ClippingPlane::ClipsNothing(), or the plane the cut gizmo shows its section at.
        val clippingPlane = frame.clippingPlane
        if (clippingPlane != null) {
            program.setVec4("clipping_plane", clippingPlane[0], clippingPlane[1], clippingPlane[2], clippingPlane[3])
        } else {
            program.setVec4("clipping_plane", 0f, 0f, 1f, Float.MAX_VALUE)
        }
        // GLGizmoCut3D::apply_color_clip_plane_colors() for the planar cut.
        val colorClipPlane = frame.colorClipPlane
        program.setBoolean("use_color_clip_plane", colorClipPlane != null)
        if (colorClipPlane != null) {
            program.setVec4("color_clip_plane", colorClipPlane[0], colorClipPlane[1], colorClipPlane[2], colorClipPlane[3])
            val (upper, lower) = frame.colorClipColors
            program.setVec4("uniform_color_clip_plane_1", upper[0], upper[1], upper[2], upper[3])
            program.setVec4("uniform_color_clip_plane_2", lower[0], lower[1], lower[2], lower[3])
        }
        program.setBoolean("is_outline", false)
        program.setBoolean("slope.actived", false)
        printVolume = currentPrintVolume()
        // GLCanvas3D::_render_objects() with the variable layer height on:
        // the model parts of its object are drawn by render_volumes().
        // GLVolumeCollection::render(): the opaque volumes first, then the
        // transparent ones blended over them, with the depth buffer kept. A
        // part of a translucent filament is transparent by its render colour.
        fun SceneObject.drawnTransparent() = transparent || VolumeColors.translucentFilament(this)
        for (sceneObject in shown.filterNot(SceneObject::drawnTransparent).filterNot(SceneObject::overlay)) {
            drawVolume(program, frame, sceneObject)
        }
        if (layerEditing != null) {
            programs?.let { renderLayerVolumes(it.variableLayerHeight, frame, layerEditing) }
            program.use()
        }
        // The painted triangles lie on the object's own surface, so they are
        // drawn with a bias that keeps them in front of it.
        val painted = shown.filter { it.overlay && !it.drawnTransparent() }
        if (painted.isNotEmpty()) {
            GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
            GLES30.glPolygonOffset(-1f, -1f)
            for (sceneObject in painted) {
                drawVolume(program, frame, sceneObject)
            }
            GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        }
        // GLCanvas3D::_render(): the collision volumes' intersections after the opaque volumes, as the
        // bed shows (not under a painting tool), in the 3D view alone.
        if (!frame.assembly && !frame.platesHidden) {
            programs?.let { renderExclusionVolumeIntersections(it.flat, frame) }
            program.use()
        }
        // The belt purge prism, translucent like the wipe tower, before the transparent volumes.
        if (!frame.assembly) {
            programs?.let { renderBeltPurgeTower(it.gouraudLight, frame) }
            program.use()
        }
        // The farthest first: sorted by the nearest depth of their boxes in the view.
        val transparent = shown.filter { it.drawnTransparent() }.sortedBy { it.bounds.transformed(frame.view).max.z }
        if (transparent.isNotEmpty()) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(false)
            for (sceneObject in transparent) {
                // The faint paint of a volume the assembly view hides keeps its bias.
                if (sceneObject.overlay) {
                    GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
                    GLES30.glPolygonOffset(-1f, -1f)
                }
                val translucentFilament = VolumeColors.translucentFilament(sceneObject)
                program.setBoolean("translucent_filament", translucentFilament)
                GLES30.glBlendFunc(if (translucentFilament) GLES30.GL_ONE else GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                drawVolume(program, frame, sceneObject)
                if (sceneObject.overlay) GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
            }
            // The program is shared, so it is left as the other users expect.
            program.setBoolean("translucent_filament", false)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
        // The IDEX/IQEX ghosts are transparent and share the same shader and camera state: they
        // follow the main transparent pass while the shader is still bound. The assembly view's
        // canvas shows the volumes where they stand in the assembly, so none there.
        if (!frame.assembly) renderImexGhosts(program, frame)
        if (shadowed) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + SHADOW_MAP_UNIT)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        }
        program.setBoolean("use_static_light", false)
        programs?.let { renderSinkingContours(it.flat, frame, forcedContours, over = true) }
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    /**
     * GLCanvas3D::_render_xray_volumes(): every volume through the "xray"
     * shader, with the depth writes off so every surface along a view ray
     * composites, not just the nearest one, and the back faces kept for the
     * far wall of a hollow part. The low, near-uniform coverage the shader
     * emits saturates towards the volume colour whatever the order, so the
     * volumes are not sorted. The assembly view leaves out its modifiers and
     * the wipe tower; no outline, which only the object shaders draw.
     */
    private fun renderXrayVolumes(xray: GlProgram, frame: SceneFrame, volumes: List<SceneObject>) {
        GLES30.glDepthMask(false)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        xray.use()
        xray.setMatrix4("projection_matrix", frame.projection)
        xray.setVec2("z_range", -Float.MAX_VALUE, Float.MAX_VALUE)
        val clippingPlane = frame.clippingPlane
        if (clippingPlane != null) {
            xray.setVec4("clipping_plane", clippingPlane[0], clippingPlane[1], clippingPlane[2], clippingPlane[3])
        } else {
            xray.setVec4("clipping_plane", 0f, 0f, 1f, Float.MAX_VALUE)
        }
        for (volume in volumes) {
            if (frame.assembly && (volume.modifier || volume.index == WIPE_TOWER_INDEX)) continue
            drawVolume(xray, frame, volume, outline = false)
        }
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthMask(true)
    }

    /**
     * GLCanvas3D::_render_imex_ghosts_xray(): the ghosts are no volumes of the
     * scene, so the X-Ray pass does not reach them on its own; they go through
     * its shader with its blend and depth state and two-sided, which makes a
     * ghost read as one more see-through body.
     */
    private fun renderImexGhostsXray(xray: GlProgram, frame: SceneFrame) {
        xray.use()
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        renderImexGhosts(xray, frame, xrayPass = true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    /**
     * GLCanvas3D::_render_imex_ghosts(): the ghosts of the current plate alone,
     * every model part of a copy on it through each secondary head's
     * transformation, the copy's live one followed during a drag
     * (update_imex_ghost_transforms()), in the colour update_imex_ghost_colors()
     * stamps, blended without writing the depth; outside the build volume's
     * check and without the slope.
     */
    private fun renderImexGhosts(program: GlProgram, frame: SceneFrame, xrayPass: Boolean = false) {
        val ghosts = imexGhosts ?: return
        if (ghosts.heads.isEmpty()) return
        val volumes = objects.filter(ghosts::ghosts)
        if (volumes.isEmpty()) return
        val origin = plates.currentOrigin
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        program.setInt("print_volume.type", -1)
        program.setBoolean("slope.actived", false)
        for (volume in volumes) {
            val mesh = gpuObjects[volume.key]?.second ?: continue
            for (head in ghosts.heads) {
                val world = head.world(origin, volume.world)
                // X-Ray derives its own coverage from the view angle and multiplies the colour's alpha into it,
                // so a ghost carrying its translucency as well would composite fainter than the body it mirrors.
                program.setVec4("uniform_color", head.color.red, head.color.green, head.color.blue, if (xrayPass) 1f else head.color.alpha)
                program.setMatrix4("volume_world_matrix", world.toFloatArray())
                program.setMatrix4("view_model_matrix", (frame.view * world).toFloatArray())
                program.setMatrix3("view_normal_matrix", normalMatrix(frame.view, world))
                program.setMatrix3("slope.volume_world_normal_matrix", normalMatrix(Affine3(), world))
                // GLVolume::render(): a mirror head's ghost is a mirror image, whose faces turn.
                val leftHanded = world.isLeftHanded
                if (leftHanded) GLES30.glFrontFace(GLES30.GL_CW)
                mesh.draw()
                if (leftHanded) GLES30.glFrontFace(GLES30.GL_CCW)
            }
        }
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /** A model part that may be sinking (SinkingContours::update() of a volume of the model). */
    private fun drawsSinkingContour(volume: SceneObject): Boolean =
        !volume.modifier && !volume.overlay && !volume.hidden && volume.index != WIPE_TOWER_INDEX && maySink(volume.bounds)

    /** GLVolume::render_sinking_contours() of [volumes] with the flat shader in white, [over] everything with GL_ALWAYS. */
    private fun renderSinkingContours(flat: GlProgram, frame: SceneFrame, volumes: List<SceneObject>, over: Boolean) {
        val bands = volumes.mapNotNull(::sinkingContour)
        if (bands.isEmpty()) return
        flat.use()
        flat.setMatrix4("projection_matrix", frame.projection)
        flat.setVec4("uniform_color", 1f, 1f, 1f, 1f)
        if (over) GLES30.glDepthFunc(GLES30.GL_ALWAYS)
        for ((band, shift) in bands) {
            flat.setMatrix4("view_model_matrix", frame.view.translated(shift).toFloatArray())
            band.draw()
        }
        if (over) GLES30.glDepthFunc(GLES30.GL_LESS)
    }

    /** SinkingContours::update(): the volume's band and how far it moved since, made again once it turned, scaled or rose. */
    private fun sinkingContour(volume: SceneObject): Pair<GlVertexArray, Vec3>? {
        val key = volume.index to volume.key
        val elements = volume.world.elements()
        val linear = elements.slice(0..11) + elements[14]
        val origin = volume.world.translation()
        val kept = sinkingContours[key]?.takeIf { it.mesh === volume.mesh && it.linear == linear }
        val contour = kept ?: SinkingContour(
            volume.mesh,
            linear,
            origin,
            sinkingContourBand(volume.mesh.vertices, volume.mesh.cornerCount, volume.world).takeIf { it.isNotEmpty() }?.let { band ->
                GlVertexArray(GlVertexArray.floatBuffer(band), listOf(GlProgram.POSITION to 3), GLES30.GL_TRIANGLES)
            },
        ).also { made -> sinkingContours.put(key, made)?.band?.release() }
        val band = contour.band ?: return null
        return band to (origin - contour.origin)
    }

    /**
     * LayersEditing::generate_layer_height_texture(), when the layers changed,
     * and the texture as render_volumes() loads it: both levels of detail.
     */
    private fun updateLayerTexture(editing: SceneLayerEditing) {
        val view = editing.view
        if (layerTextureId != 0 && layerTextureOf == view) return
        val texture = layerTexture ?: LayerHeightTexture().also { layerTexture = it }
        val generated = layerTextureOf?.let {
            it.layers == view.layers && it.layerHeight == view.layerHeight && it.minLayerHeight == view.minLayerHeight &&
                it.maxLayerHeight == view.maxLayerHeight && it.objectPrintZHeight == view.objectPrintZHeight
        } == true
        if (!generated) {
            texture.generate(view.layers, view.layerHeight, view.minLayerHeight, view.maxLayerHeight, view.objectPrintZHeight)
        }
        if (layerTextureId == 0) {
            // LayersEditing::init()
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            layerTextureId = ids[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, layerTextureId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAX_LEVEL, 1)
        } else if (generated) {
            // Only the cursor or the band moved: the texture stays.
            layerTextureOf = view
            return
        }
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, layerTextureId)
        val data = texture.data
        data.position(0)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, texture.width, texture.height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, data)
        data.position(texture.secondLevel)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_RGBA, texture.width / 2, texture.height / 2, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, data)
        data.position(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        layerTextureOf = view
    }

    /** The uniforms of the variable_layer_height shader that the object and the bar share. */
    private fun setLayerUniforms(program: GlProgram, view: LayerEditingView) {
        val texture = layerTexture ?: return
        val maxZ = view.objectMaxZ.toFloat()
        program.setFloat("z_to_texture_row", (texture.cells - 1).toFloat() / (texture.width.toFloat() * maxZ))
        program.setFloat("z_texture_row_to_normalized", 1f / texture.height.toFloat())
        // The finger off the bar puts the cursor far below the object (get_cursor_z_relative()).
        program.setFloat("z_cursor", view.cursorZ?.toFloat() ?: (maxZ * OUTSIDE_BAR))
        program.setFloat("z_cursor_band_width", view.bandWidth.toFloat())
        program.setInt("z_texture", 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, layerTextureId)
    }

    /** LayersEditing::render_volumes(): the object's model parts in the colours of their layers. */
    private fun renderLayerVolumes(program: GlProgram, frame: SceneFrame, editing: SceneLayerEditing) {
        if (layerTextureId == 0) return
        program.use()
        setLayerUniforms(program, editing.view)
        program.setMatrix4("projection_matrix", frame.projection)
        for (sceneObject in objects) {
            if (!editing.draws(sceneObject) || sceneObject.overlay) continue
            val mesh = gpuObjects[sceneObject.key]?.second ?: continue
            program.setMatrix4("volume_world_matrix", sceneObject.world.toFloatArray())
            program.setFloat("object_max_z", 0f)
            program.setMatrix4("view_model_matrix", (frame.view * sceneObject.world).toFloatArray())
            program.setMatrix3("view_normal_matrix", normalMatrix(frame.view, sceneObject.world))
            val leftHanded = sceneObject.world.isLeftHanded
            if (leftHanded) GLES30.glFrontFace(GLES30.GL_CW)
            mesh.draw()
            if (leftHanded) GLES30.glFrontFace(GLES30.GL_CCW)
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    /**
     * LayersEditing::render_active_object_annotations(): the bar where the
     * page placed it, the layers' colours along it from the bed at its bottom
     * to the object's top at its top.
     */
    private fun renderLayerBar(program: GlProgram, editing: SceneLayerEditing) {
        val bar = editing.bar ?: return
        if (layerTextureId == 0 || viewportWidth <= 0 || viewportHeight <= 0 || editing.view.objectMaxZ <= 0.0) return
        val l = 2f * bar.left / viewportWidth - 1f
        val r = 2f * bar.right / viewportWidth - 1f
        val t = 1f - 2f * bar.top / viewportHeight
        val b = 1f - 2f * bar.bottom / viewportHeight
        val corners = floatArrayOf(l, b, r, t)
        val quad = layerBar?.takeIf { it.first.contentEquals(corners) }?.second ?: run {
            layerBar?.second?.release()
            GlVertexArray(
                GlVertexArray.floatBuffer(
                    floatArrayOf(
                        l, b, 0f, 0f, 0f, 1f, 0f, 0f, r, b, 0f, 0f, 0f, 1f, 1f, 0f, r, t, 0f, 0f, 0f, 1f, 1f, 1f,
                        r, t, 0f, 0f, 0f, 1f, 1f, 1f, l, t, 0f, 0f, 0f, 1f, 0f, 1f, l, b, 0f, 0f, 0f, 1f, 0f, 0f,
                    ),
                ),
                listOf(GlProgram.POSITION to 3, GlProgram.NORMAL to 3, GlProgram.TEX_COORD to 2),
                GLES30.GL_TRIANGLES,
            ).also { layerBar = corners to it }
        }
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        program.use()
        setLayerUniforms(program, editing.view)
        program.setFloat("object_max_z", editing.view.objectMaxZ.toFloat())
        program.setMatrix4("view_model_matrix", IDENTITY)
        program.setMatrix4("projection_matrix", IDENTITY)
        program.setMatrix3("view_normal_matrix", IDENTITY3)
        quad.draw()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    /**
     * GLGizmoSimplify::on_render() with "Show wireframe": the edges of the
     * decimated mesh drawn over it in white, where they are not hidden.
     */
    private fun renderWireframes(program: GlProgram, frame: SceneFrame) {
        val wired = objects.filter(SceneObject::wireframe)
        if (wired.isEmpty()) return
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        program.use()
        program.setMatrix4("projection_matrix", frame.projection)
        program.setVec4("uniform_color", 1f, 1f, 1f, 1f)
        GLES30.glLineWidth(lineWidth(1f * frame.pixelScale))
        for (sceneObject in wired) {
            val lines = gpuWireframes[sceneObject.key] ?: continue
            program.setMatrix4("view_model_matrix", (frame.view * sceneObject.world).toFloatArray())
            lines.draw()
        }
        GLES30.glLineWidth(1f)
        GLES30.glDepthFunc(GLES30.GL_LESS)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    /** GLVolume::render(): one volume with the shader's uniforms for it, outlined by a shader that can ([outline]). */
    private fun drawVolume(program: GlProgram, frame: SceneFrame, sceneObject: SceneObject, outline: Boolean = true) {
        val mesh = gpuObjects[sceneObject.key]?.second ?: return
        // GLGizmoPainterBase::render_triangles(): the plane clips the painted copy alone.
        frame.clippedIndex?.let { index ->
            val plane = frame.clippingPlane?.takeIf { sceneObject.index == index }
            if (plane != null) program.setVec4("clipping_plane", plane[0], plane[1], plane[2], plane[3]) else program.setVec4("clipping_plane", 0f, 0f, 1f, Float.MAX_VALUE)
        }
        // GLVolumeCollection::render(): a volume across the current plate's
        // boundary is darkened outside it; the others are drawn as they are.
        val volume = printVolume?.takeIf { sceneObject.partlyInside }
        if (volume != null) {
            program.setInt("print_volume.type", volume.type)
            program.setVec4("print_volume.xy_data", volume.xyData[0], volume.xyData[1], volume.xyData[2], volume.xyData[3])
            program.setVec2("print_volume.z_data", volume.zData[0], volume.zData[1])
        } else {
            program.setInt("print_volume.type", -1)
        }
        // GLVolume::set_render_color(): a volume the assembly view hides is MODEL_HIDDEN_COL whatever else it is.
        val color = if (sceneObject.hidden) {
            VolumeColors.HIDDEN
        } else {
            VolumeColors.render(
                sceneObject.color,
                selected = frame.selects(sceneObject) && !sceneObject.paintedByTool,
                printable = sceneObject.printable,
            )
        }
        // GLGizmoPainterBase::render_triangles(): the slope of the object the
        // support painting tool draws; GLVolumeCollection::render(): the
        // canvas's overhangs on every other model part but the wipe tower.
        val slope = if (sceneObject.paintedByTool) {
            frame.slopeNormalZ
        } else {
            frame.overhangNormalZ?.takeIf { !sceneObject.modifier && sceneObject.index != WIPE_TOWER_INDEX }
        }
        program.setBoolean("slope.actived", slope != null)
        if (slope != null) program.setFloat("slope.normal_z", slope)
        program.setVec4("uniform_color", color.red, color.green, color.blue, color.alpha)
        program.setMatrix4("volume_world_matrix", sceneObject.world.toFloatArray())
        program.setMatrix4("view_model_matrix", (frame.view * sceneObject.world).toFloatArray())
        program.setMatrix3("view_normal_matrix", normalMatrix(frame.view, sceneObject.world))
        program.setMatrix3("slope.volume_world_normal_matrix", normalMatrix(Affine3(), sceneObject.world))
        // GLVolume::render(): a mirrored volume turns its faces.
        val leftHanded = sceneObject.world.isLeftHanded
        if (leftHanded) GLES30.glFrontFace(GLES30.GL_CW)
        // GLVolumeCollection::render(): a selected volume with "Outline" on.
        val depth = if (outline && frame.outline && frame.selects(sceneObject) && !sceneObject.paintedByTool) depthTarget() else null
        if (depth != null) renderWithOutline(program, mesh, depth) else mesh.draw()
        if (leftHanded) GLES30.glFrontFace(GLES30.GL_CCW)
    }

    /**
     * GLVolume::render_with_outline(): the volume drawn into a depth texture
     * alone, then drawn as usual with that texture, where the gouraud shader
     * darkens or lightens its silhouette.
     */
    private fun renderWithOutline(program: GlProgram, mesh: GlVertexArray, depth: GlDepthTarget) {
        // The frame is drawn on the surface, or off screen for FXAA.
        val target = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, target, 0)
        depth.bind()
        mesh.draw()
        depth.unbind(target[0])
        program.setBoolean("is_outline", true)
        program.setVec2("screen_size", depth.width.toFloat(), depth.height.toFloat())
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depth.texture)
        program.setInt("depth_tex", 0)
        mesh.draw()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        program.setBoolean("is_outline", false)
    }

    /** The depth texture of the outline at the view's size, made again when the view changes size; null where it cannot be. */
    private fun depthTarget(): GlDepthTarget? {
        val current = outlineDepth
        if (current != null && current.width == viewportWidth && current.height == viewportHeight) return current.takeIf { it.complete }
        current?.release()
        if (viewportWidth <= 0 || viewportHeight <= 0) return null
        return GlDepthTarget(viewportWidth, viewportHeight).also { outlineDepth = it }.takeIf { it.complete }
    }

    /**
     * Selection::render() and render_synchronized_volumes(): brackets at the
     * corners of the selection's boxes, with arrows under them when auto drop
     * is off; then the frames a tool draws as the selection is framed.
     */
    private fun renderSelection(program: GlProgram, frame: SceneFrame) {
        val drawn = HashSet<Pair<Box3, Boolean>>()
        // GLCanvas3D::_render_selection(): not while a tool runs.
        if (frame.colorClipPlane == null && !frame.selectionHidden) {
            for (bracket in frame.selectionBrackets) {
                val key = bracket.box to bracket.autoDrop
                drawn += key
                renderSelectionOf(program, frame, bracket, bracketArrays.getOrPut(key) {
                    GlVertexArray(GlVertexArray.floatBuffer(boundingBoxBrackets(bracket.box, bracket.autoDrop)), listOf(GlProgram.POSITION to 3), GLES30.GL_LINES)
                })
            }
        }
        bracketArrays.keys.filter { it !in drawn }.forEach { bracketArrays.remove(it)?.release() }
        for (framed in frame.framedVolumes) {
            val lines = GlVertexArray(GlVertexArray.floatBuffer(boundingBoxBrackets(framed.box, true)), listOf(GlProgram.POSITION to 3), GLES30.GL_LINES)
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            program.use()
            program.setMatrix4("view_model_matrix", frame.view.toFloatArray())
            program.setMatrix4("projection_matrix", frame.projection)
            program.setVec4("uniform_color", framed.color[0], framed.color[1], framed.color[2], 1f)
            GLES30.glLineWidth(lineWidth(2f * frame.pixelScale))
            lines.draw()
            GLES30.glLineWidth(1f)
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
            lines.release()
        }
    }

    /** Selection::render_bounding_box(): the box's brackets, drawn through its transformation. */
    private fun renderSelectionOf(program: GlProgram, frame: SceneFrame, bracket: SelectionBracket, lines: GlVertexArray) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        program.use()
        program.setMatrix4("view_model_matrix", (frame.view * bracket.transform).toFloatArray())
        program.setMatrix4("projection_matrix", frame.projection)
        // ColorRGB::YELLOW() or WHITE().
        program.setVec4("uniform_color", 1f, 1f, if (bracket.yellow) 0f else 1f, 1f)
        GLES30.glLineWidth(lineWidth(2f * frame.pixelScale))
        lines.draw()
        GLES30.glLineWidth(1f)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    /**
     * GLGizmosManager::render_current_gizmo(): over the scene, with a cleared
     * depth buffer. Lines use the flat shader, grabbers gouraud_light as
     * GLGizmoBase::render_grabbers() does.
     */
    private fun renderGizmo(programs: Programs, gizmo: GizmoFrame, frame: SceneFrame) {
        val flat = programs.flat
        if (gizmo.sceneMeshes.isNotEmpty()) {
            // GLGizmoCut3D::render_connectors(): in the scene's depth, as render_model() draws them.
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            val light = programs.gouraudLight
            light.use()
            light.setFloat("emission_factor", gizmo.emission)
            light.setMatrix4("projection_matrix", frame.projection)
            for (placed in gizmo.sceneMeshes) {
                val array = gizmoMeshes[placed.key]?.takeIf { it.first === placed.mesh }?.second ?: meshArray(placed.mesh).also { made ->
                    gizmoMeshes.put(placed.key, placed.mesh to made)?.second?.release()
                }
                light.setFloat("emission_factor", placed.emission ?: gizmo.emission)
                light.setVec4("uniform_color", placed.color.red, placed.color.green, placed.color.blue, placed.color.alpha)
                light.setMatrix4("view_model_matrix", (frame.view * placed.world).toFloatArray())
                light.setMatrix3("view_normal_matrix", normalMatrix(frame.view, placed.world))
                // PartSelection::render(): a modifier blended.
                val blend = placed.color.alpha < 1f
                if (blend) {
                    GLES30.glEnable(GLES30.GL_BLEND)
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                }
                array.draw()
                if (blend) GLES30.glDisable(GLES30.GL_BLEND)
            }
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        }
        if (gizmo.overlay.isNotEmpty()) {
            // GLGizmoCut3D::render_clipper_cut(): from both sides, over the scene
            // without depth unless the connectors' window is open.
            if (gizmo.overlayDepth) GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            flat.use()
            flat.setMatrix4("view_model_matrix", frame.view.toFloatArray())
            flat.setMatrix4("projection_matrix", frame.projection)
            for (face in gizmo.overlay) drawFace(flat, face)
            if (gizmo.overlayDepth) GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        }
        if (gizmo.sceneFaces.isNotEmpty()) {
            // GLGizmoCut3D::render_cut_plane(): blended, in the scene's depth, from both sides.
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            flat.use()
            flat.setMatrix4("view_model_matrix", (frame.view * gizmo.sceneFacesWorld).toFloatArray())
            flat.setMatrix4("projection_matrix", frame.projection)
            for (face in gizmo.sceneFaces) drawFace(flat, face)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        }
        if (gizmo.sceneLines.isNotEmpty()) {
            // GLGizmoPainterBase::render_cursor_height_range(): in the scene's depth.
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            flat.use()
            flat.setMatrix4("view_model_matrix", frame.view.toFloatArray())
            flat.setMatrix4("projection_matrix", frame.projection)
            for (lines in gizmo.sceneLines) {
                if (lines.segments.isEmpty()) continue
                val array = GlVertexArray(GlVertexArray.floatBuffer(lines.segments), listOf(GlProgram.POSITION to 3), GLES30.GL_LINES)
                flat.setVec4("uniform_color", lines.color.red, lines.color.green, lines.color.blue, lines.color.alpha)
                GLES30.glLineWidth(lineWidth(lines.width))
                array.draw()
                array.release()
            }
            GLES30.glLineWidth(1f)
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        }
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)

        if (gizmo.meshes.isNotEmpty()) {
            // GLGizmoMeasure::on_render(): gouraud_light over the cleared depth, without culling.
            val light = programs.gouraudLight
            light.use()
            light.setMatrix4("projection_matrix", frame.projection)
            for (placed in gizmo.meshes) {
                val array = gizmoMeshes[placed.key]?.takeIf { it.first === placed.mesh }?.second ?: meshArray(placed.mesh).also { made ->
                    gizmoMeshes.put(placed.key, placed.mesh to made)?.second?.release()
                }
                light.setFloat("emission_factor", placed.emission ?: gizmo.emission)
                light.setVec4("uniform_color", placed.color.red, placed.color.green, placed.color.blue, placed.color.alpha)
                light.setMatrix4("view_model_matrix", (frame.view * placed.world).toFloatArray())
                light.setMatrix3("view_normal_matrix", normalMatrix(frame.view, placed.world))
                array.draw()
            }
        }

        if (gizmo.faces.isNotEmpty()) {
            // GLGizmoFlatten::on_render(): blended faces with the instance matrix, back faces culled.
            flat.use()
            flat.setMatrix4("view_model_matrix", (frame.view * gizmo.facesWorld).toFloatArray())
            flat.setMatrix4("projection_matrix", frame.projection)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glEnable(GLES30.GL_CULL_FACE)
            for (face in gizmo.faces) {
                val array = GlVertexArray(GlVertexArray.floatBuffer(face.triangles), listOf(GlProgram.POSITION to 3), GLES30.GL_TRIANGLES)
                flat.setVec4("uniform_color", face.color.red, face.color.green, face.color.blue, face.color.alpha)
                array.draw()
                array.release()
            }
            GLES30.glDisable(GLES30.GL_CULL_FACE)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
        flat.use()
        flat.setMatrix4("view_model_matrix", frame.view.toFloatArray())
        flat.setMatrix4("projection_matrix", frame.projection)
        for (lines in gizmo.lines) {
            if (lines.segments.isEmpty()) continue
            val array = GlVertexArray(GlVertexArray.floatBuffer(lines.segments), listOf(GlProgram.POSITION to 3), GLES30.GL_LINES)
            flat.setVec4("uniform_color", lines.color.red, lines.color.green, lines.color.blue, lines.color.alpha)
            GLES30.glLineWidth(lineWidth(lines.width))
            array.draw()
            array.release()
        }
        GLES30.glLineWidth(1f)

        val cone = grabberCone ?: meshArray(GrabberMeshes.cone).also { grabberCone = it }
        val cube = grabberCube ?: meshArray(GrabberMeshes.cube).also { grabberCube = it }
        val sphere = grabberSphere ?: meshArray(GrabberMeshes.sphere).also { grabberSphere = it }
        val light = programs.gouraudLight
        light.use()
        light.setFloat("emission_factor", gizmo.emission)
        light.setMatrix4("projection_matrix", frame.projection)
        for (grabber in gizmo.grabbers) {
            light.setVec4("uniform_color", grabber.color.red, grabber.color.green, grabber.color.blue, grabber.color.alpha)
            light.setMatrix4("view_model_matrix", (frame.view * grabber.world).toFloatArray())
            light.setMatrix3("view_normal_matrix", normalMatrix(frame.view, grabber.world))
            when (grabber.shape) {
                GrabberShape.CONE -> cone.draw()
                GrabberShape.CUBE -> cube.draw()
                GrabberShape.SPHERE -> sphere.draw()
            }
        }
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    /** Selection::render_sidebar_layers_hints(): the range's planes around its copies, blended in the scene's depth. */
    private fun renderLayerRangeHint(flat: GlProgram, hint: LayerRangeHint, frame: SceneFrame) {
        val volumes = objects.filter { it.index in hint.indexes }
        if (volumes.isEmpty()) return
        val box = volumes.map(SceneObject::bounds).reduce(Box3::merge)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        flat.use()
        flat.setMatrix4("view_model_matrix", frame.view.toFloatArray())
        flat.setMatrix4("projection_matrix", frame.projection)
        for (face in layerRangePlanes(hint, box, frame.lookingDownward)) drawFace(flat, face)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    /** One face of a gizmo in its colour with the flat shader in use. */
    private fun drawFace(flat: GlProgram, face: GizmoFace) {
        val array = GlVertexArray(GlVertexArray.floatBuffer(face.triangles), listOf(GlProgram.POSITION to 3), GLES30.GL_TRIANGLES)
        flat.setVec4("uniform_color", face.color.red, face.color.green, face.color.blue, face.color.alpha)
        array.draw()
        array.release()
    }

    private fun lineWidth(width: Float) = width.coerceIn(lineWidthRange[0].coerceAtLeast(1f), lineWidthRange[1].coerceAtLeast(1f))

    /**
     * PartPlate::render_exclusion_volume_previews() of the plate at [index]:
     * the floors of the collision volumes from the bed, lighter on the
     * current plate, the ribbons of those above it, every owned volume's
     * border in its extruder's colour, and the prisms up to the height of the
     * copies they meet, or of every volume whole with "Show all collision
     * volumes"; blended without writing the depth.
     */
    private fun renderExclusionVolumePreviews(flat: GlProgram, bed: GpuBed, index: Int, selected: Boolean) {
        val previews = bed.exclusion ?: return
        val exclusion = exclusion
        val floor = if (selected) EXCLUSION_FLOOR_COLOR else EXCLUSION_FLOOR_UNSELECTED_COLOR
        flat.setVec4("uniform_color", floor[0], floor[1], floor[2], floor[3])
        previews.floor.draw()
        flat.setVec4("uniform_color", EXCLUSION_RIBBON_COLOR[0], EXCLUSION_RIBBON_COLOR[1], EXCLUSION_RIBBON_COLOR[2], EXCLUSION_RIBBON_COLOR[3])
        previews.ribbons.draw()
        for ((extruder, border) in previews.owners) {
            val color = exclusion?.colors?.getOrNull(extruder) ?: EXCLUSION_FALLBACK_COLORS[extruder % EXCLUSION_FALLBACK_COLORS.size]
            flat.setVec4("uniform_color", color.red, color.green, color.blue, color.alpha)
            border.draw()
        }
        // Automatic previews stay limited to nearby objects. The View toggle lets
        // profile authors inspect the complete configured height on an empty bed.
        val showAll = exclusion?.showAll == true
        val height = exclusion?.heights?.getOrNull(index) ?: 0.0
        if (!showAll && height <= EXCLUSION_EPSILON) return
        val prisms = bed.exclusionPrisms(if (showAll) null else height) ?: return
        flat.setVec4("uniform_color", EXCLUSION_PRISM_COLOR[0], EXCLUSION_PRISM_COLOR[1], EXCLUSION_PRISM_COLOR[2], EXCLUSION_PRISM_COLOR[3])
        prisms.draw()
    }

    /**
     * PartPlateList::render_exclusion_volume_intersections(): the parts of the
     * copies inside the collision volumes in red, blended over the scene's
     * depth without writing it, pulled in front of the surfaces they lie on.
     */
    private fun renderExclusionVolumeIntersections(flat: GlProgram, frame: SceneFrame) {
        val triangles = exclusion?.intersections?.takeIf { it.isNotEmpty() } ?: return
        val array = intersectionArray?.takeIf { it.first === triangles }?.second ?: run {
            intersectionArray?.second?.release()
            val values = FloatArray(triangles.size * 3)
            triangles.forEachIndexed { at, corner ->
                values[at * 3] = corner.x.toFloat()
                values[at * 3 + 1] = corner.y.toFloat()
                values[at * 3 + 2] = corner.z.toFloat()
            }
            GlVertexArray(GlVertexArray.floatBuffer(values), listOf(GlProgram.POSITION to 3), GLES30.GL_TRIANGLES).also { intersectionArray = triangles to it }
        }
        flat.use()
        flat.setMatrix4("view_model_matrix", frame.view.toFloatArray())
        flat.setMatrix4("projection_matrix", frame.projection)
        val culling = GLES30.glIsEnabled(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glPolygonOffset(-1f, -1f)
        flat.setVec4("uniform_color", EXCLUSION_INTERSECTION_COLOR[0], EXCLUSION_INTERSECTION_COLOR[1], EXCLUSION_INTERSECTION_COLOR[2], EXCLUSION_INTERSECTION_COLOR[3])
        array.draw()
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
        if (culling) GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private class Programs(assets: AssetManager) {
        val flat = GlProgram(assets, "flat")
        val flatClip = GlProgram(assets, "flat_clip")
        val flatTexture = GlProgram(assets, "flat_texture")
        val fxaa = GlProgram(assets, "fxaa")
        val gouraud = GlProgram(assets, "gouraud")
        val gouraudLight = GlProgram(assets, "gouraud_light")
        val hotbed = GlProgram(assets, "hotbed")
        val phong = GlProgram(assets, "phong")
        val ssao = GlProgram(assets, "ssao")
        val printbed = GlProgram(assets, "printbed")
        val printbedShadow = GlProgram(assets, "printbed_shadow")
        val variableLayerHeight = GlProgram(assets, "variable_layer_height")
        val xray = GlProgram(assets, "xray")
    }

    /**
     * PartPlate::render_imex_zones() of a plate in [mode]: the copy and mirror
     * zones, then the carriage collision strips and their margin bands, each
     * in its theme's colour (imex_viz_theme), blended without writing the depth.
     */
    private fun renderImexZones(flat: GlProgram, bed: GpuBed, mode: String) {
        val zones = bed.imexZones.filter { it.mode == mode }
        if (zones.isEmpty()) return
        val theme = IMEX_THEMES.getValue(bed.scene.imexTheme)
        for (kind in ImexZoneKind.entries) {
            val color = theme[kind.ordinal]
            flat.setVec4("uniform_color", color[0], color[1], color[2], color[3])
            zones.filter { it.kind == kind }.forEach { it.triangles.draw() }
        }
    }

    /** A zone of an IDEX/IQEX mode on the GPU. */
    private class GpuImexZone(val mode: String, val kind: ImexZoneKind, val triangles: GlVertexArray)

    /** The collision volume previews of a plate on the GPU (SceneExclusionVolumes). */
    private class GpuExclusion(val floor: GlVertexArray, val ribbons: GlVertexArray, val owners: List<Pair<Int, GlVertexArray>>)

    /** A picture of a Bambu Lab plate on the GPU (PartPlateList::BedTextureInfo::TexturePart). */
    private class GpuLogo(val kind: BedLogoKind, val bedType: String, val texture: GlTexture, val triangles: GlVertexArray)

    private class GpuBed(val scene: SceneBed) {
        val model = scene.model?.let(::meshArray)
        val texture = scene.texture?.let { GlTexture(it.width, it.height, it.rgba) }
        val plateTriangles = GlVertexArray(scene.plateTriangles, listOf(GlProgram.POSITION to 3, GlProgram.TEX_COORD to 2), GLES30.GL_TRIANGLES)
        val excludeTriangles = GlVertexArray(scene.excludeTriangles, listOf(GlProgram.POSITION to 3), GLES30.GL_TRIANGLES)
        val thinGridLines = GlVertexArray(scene.thinGridLines, listOf(GlProgram.POSITION to 3), GLES30.GL_LINES)
        val boldGridLines = GlVertexArray(scene.boldGridLines, listOf(GlProgram.POSITION to 3), GLES30.GL_LINES)
        val labelQuad = GlVertexArray(PlateLabels.quad(scene.buildVolume), listOf(GlProgram.POSITION to 3, GlProgram.TEX_COORD to 2), GLES30.GL_TRIANGLES)

        /** Bed3D::Axes::m_arrow: smooth_cylinder(16, stem length / 75, stem length). */
        val axis = GlVertexArray(
            GlVertexArray.floatBuffer(smoothCylinder(AXIS_RESOLUTION, (scene.axisLength / 75.0).toFloat(), scene.axisLength.toFloat())),
            listOf(GlProgram.POSITION to 3),
            GLES30.GL_TRIANGLES,
        )

        /** Bed3D::m_gravity_arrow: smooth_cylinder(16, length / 75, length), 0.6 of the axes' length. */
        val gravityArrow = scene.gravityUp?.let {
            val length = (0.6 * scene.axisLength).toFloat()
            GlVertexArray(GlVertexArray.floatBuffer(smoothCylinder(AXIS_RESOLUTION, length / 75f, length)), listOf(GlProgram.POSITION to 3), GLES30.GL_TRIANGLES)
        }

        /** The pictures of a Bambu Lab plate, each its texture, which plate types may share, and rectangle. */
        private val logoTextures = scene.logos.map(SceneBedLogo::image).distinct().associateWith { GlTexture(it.width, it.height, it.rgba) }
        val logos = scene.logos.map { logo ->
            GpuLogo(
                logo.kind,
                logo.bedType,
                logoTextures.getValue(logo.image),
                GlVertexArray(logo.triangles, listOf(GlProgram.POSITION to 3, GlProgram.TEX_COORD to 2), GLES30.GL_TRIANGLES),
            )
        }

        /** PartPlate's m_imex_copy_zones, m_imex_mirror_zones, m_imex_collision_overlay and m_imex_margin_overlay of every mode. */
        val imexZones = scene.imexZones.map { zone ->
            GpuImexZone(zone.mode, zone.kind, GlVertexArray(zone.triangles, listOf(GlProgram.POSITION to 3), GLES30.GL_TRIANGLES))
        }

        /** PartPlate's collision volume floors, ribbons and nozzle borders. */
        val exclusion = scene.exclusionVolumes?.let { volumes ->
            GpuExclusion(
                GlVertexArray(volumes.floor, listOf(GlProgram.POSITION to 3), GLES30.GL_TRIANGLES),
                GlVertexArray(volumes.ribbons, listOf(GlProgram.POSITION to 3), GLES30.GL_TRIANGLES),
                volumes.owners.map { (extruder, triangles) -> extruder to GlVertexArray(triangles, listOf(GlProgram.POSITION to 3), GLES30.GL_TRIANGLES) },
            )
        }

        /** PartPlate::m_active_exclusion_volume_prisms, by the height they rise to (null for their full height). */
        private val prismArrays = LinkedHashMap<Double?, GlVertexArray?>()

        fun exclusionPrisms(height: Double?): GlVertexArray? {
            val volumes = scene.exclusionVolumes?.volumes ?: return null
            if (prismArrays.containsKey(height)) return prismArrays[height]
            // A few plates' heights at a time: the oldest go first.
            while (prismArrays.size >= MAX_PRISM_ARRAYS) {
                val oldest = prismArrays.keys.first()
                prismArrays.remove(oldest)?.release()
            }
            val triangles = ExclusionPrisms.triangles(volumes, height)
            return triangles.takeIf { it.isNotEmpty() }
                ?.let { GlVertexArray(GlVertexArray.floatBuffer(it), listOf(GlProgram.POSITION to 3), GLES30.GL_TRIANGLES) }
                .also { prismArrays[height] = it }
        }

        /** PartPlate's m_height_limit_common and m_height_limit_bottom together, and m_height_limit_top, for the heights they were made at. */
        private var heightLimitArrays: Triple<ExtruderClearance, GlVertexArray, GlVertexArray>? = null

        fun heightLimits(clearance: ExtruderClearance): Pair<GlVertexArray, GlVertexArray> {
            heightLimitArrays?.takeIf { it.first == clearance }?.let { return it.second to it.third }
            heightLimitArrays?.let {
                it.second.release()
                it.third.release()
            }
            val (lower, upper) = heightLimitLines(scene.printableArea, clearance)
            val arrays = listOf(lower, upper).map { GlVertexArray(GlVertexArray.floatBuffer(it), listOf(GlProgram.POSITION to 3), GLES30.GL_LINES) }
            heightLimitArrays = Triple(clearance, arrays[0], arrays[1])
            return arrays[0] to arrays[1]
        }

        /** The names written over the plates, with the squares they are drawn on, by name. */
        private val names = HashMap<String, Pair<GlTexture, GlVertexArray>>()

        fun nameLabel(name: String): Pair<GlTexture, GlVertexArray> = names.getOrPut(name) {
            val image = PlateLabels.nameImage(name)
            GlTexture(image.width, image.height, image.rgba) to
                GlVertexArray(PlateLabels.nameQuad(scene.buildVolume, image), listOf(GlProgram.POSITION to 3, GlProgram.TEX_COORD to 2), GLES30.GL_TRIANGLES)
        }

        fun release() {
            model?.release()
            texture?.release()
            gravityArrow?.release()
            logoTextures.values.forEach(GlTexture::release)
            logos.forEach { logo -> logo.triangles.release() }
            imexZones.forEach { zone -> zone.triangles.release() }
            exclusion?.let {
                it.floor.release()
                it.ribbons.release()
                it.owners.forEach { (_, border) -> border.release() }
            }
            prismArrays.values.forEach { it?.release() }
            prismArrays.clear()
            heightLimitArrays?.let {
                it.second.release()
                it.third.release()
            }
            heightLimitArrays = null
            labelQuad.release()
            axis.release()
            names.values.forEach { (nameTexture, quad) ->
                nameTexture.release()
                quad.release()
            }
            names.clear()
            plateTriangles.release()
            excludeTriangles.release()
            thinGridLines.release()
            boldGridLines.release()
        }
    }

    private companion object {
        // SequentialPrintClearance::render(): FILL_COLOR while the clearance is drawn with its fill, NO_FILL_COLOR without.
        val CLEARANCE_FILL_COLOR = floatArrayOf(0.7f, 0.7f, 1f, 0.5f)
        val CLEARANCE_NO_FILL_COLOR = floatArrayOf(0.75f, 0.75f, 0.75f, 0.75f)

        // PartPlate::HEIGHT_LIMIT_BOTTOM_COLOR and HEIGHT_LIMIT_TOP_COLOR
        val HEIGHT_LIMIT_BOTTOM_COLOR = floatArrayOf(0.4f, 0.4f, 1f, 1f)
        val HEIGHT_LIMIT_TOP_COLOR = floatArrayOf(0.6f, 0.6f, 1f, 1f)

        // PartPlate::render_logo(): the plate type's picture, then the calibration lines, then the extruders' own areas.
        val LOGO_ORDER = listOf(BedLogoKind.BED_TYPE, BedLogoKind.CALIBRATION, BedLogoKind.EXTRUDER_AREA)

        // GLCanvas3D::_render_shadows(): the orbiting light, normalized (-0.6, 0.6, 1) in eye space.
        val LIGHT_DIR_EYE = Vec3(-0.4574957, 0.4574957, 0.7624929).normalized()
        // _render_gcode(): the shaders' LIGHT_TOP_DIR, set_light_top_dir()'s value but in static shadows.
        val LIGHT_TOP_DIR = floatArrayOf(-0.4574957f, 0.4574957f, 0.7624929f)
        // STATIC_LIGHT_DIR: above the front left of the plate.
        val STATIC_LIGHT_DIR = Vec3(-0.4, -0.6, 1.0).normalized()
        // _render_shadows(): the shadow map's size and texture unit, and how much light a shadow takes off.
        const val SHADOW_MAP_SIZE = 2048
        const val SHADOW_MAP_UNIT = 4
        const val SHADOW_INTENSITY = 0.35f
        // ClippingPlane::ClipsNothing(), as the shaders take it.
        val CLIPS_NOTHING = floatArrayOf(0f, 0f, 1f, Float.MAX_VALUE)

        /** boost::hash_combine(), which the shadow casters' signature folds its values with. */
        fun hashCombine(seed: Long, value: Long): Long = seed xor (value + 0x9e3779b9L + (seed shl 6) + (seed ushr 2))

        // ColorRGB::X(), Y() and Z(), the colours of Bed3D's axes.
        val AXIS_X_COLOR = floatArrayOf(255 / 255f, 60 / 255f, 91 / 255f, 1f)
        val AXIS_Y_COLOR = floatArrayOf(100 / 255f, 200 / 255f, 24 / 255f, 1f)
        val AXIS_Z_COLOR = floatArrayOf(47 / 255f, 136 / 255f, 233 / 255f, 1f)
        const val AXIS_RESOLUTION = 16

        /** Bed3D::render_gravity_arrow(): yellow. */
        val GRAVITY_ARROW_COLOR = floatArrayOf(1f, 0.85f, 0f, 1f)

        /** GLCanvas3D::reload_scene(): the belt purge prism's alpha. */
        const val BELT_PURGE_TOWER_ALPHA = 0.66f

        // Transform3d::Identity(), column-major.
        val IDENTITY = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
        val IDENTITY3 = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        // LayersEditing::get_cursor_z_relative() off the bar.
        const val OUTSIDE_BAR = -1000f
        // UPPER_PART_COLOR and LOWER_PART_COLOR of GLGizmoCut.cpp: ColorRGBA::CYAN() and MAGENTA().
        val UPPER_PART_COLOR = floatArrayOf(0f, 1f, 1f, 1f)
        val LOWER_PART_COLOR = floatArrayOf(1f, 0f, 1f, 1f)
        // Bed3D::DEFAULT_MODEL_COLOR and DEFAULT_MODEL_COLOR_DARK
        val BED_MODEL_COLOR = floatArrayOf(0.3255f, 0.337f, 0.337f, 1f)
        val BED_MODEL_COLOR_DARK = floatArrayOf(0.255f, 0.255f, 0.283f, 1f)
        // PartPlate::render_imex_zones()'s IMEXTheme of each ImexVizTheme: the copy, mirror,
        // danger and margin fills, in the order of ImexZoneKind.
        val IMEX_THEMES = mapOf(
            // Standard (Okabe-Ito orange + sky blue)
            ImexVizTheme.STANDARD to listOf(
                floatArrayOf(0.337f, 0.706f, 0.914f, 0.22f),
                floatArrayOf(0.902f, 0.624f, 0.000f, 0.22f),
                floatArrayOf(0.850f, 0.100f, 0.100f, 0.40f),
                floatArrayOf(0.300f, 0.900f, 0.200f, 0.20f),
            ),
            // Deuteranopia / Protanopia: avoids red-green confusion.
            ImexVizTheme.DEUTERANOPIA to listOf(
                floatArrayOf(0.000f, 0.447f, 0.698f, 0.50f),
                floatArrayOf(0.941f, 0.894f, 0.259f, 0.50f),
                floatArrayOf(0.200f, 0.100f, 0.800f, 0.65f),
                floatArrayOf(0.800f, 0.475f, 0.655f, 0.45f),
            ),
            // Tritanopia: avoids blue-yellow confusion.
            ImexVizTheme.TRITANOPIA to listOf(
                floatArrayOf(0.835f, 0.369f, 0.000f, 0.50f),
                floatArrayOf(0.800f, 0.475f, 0.655f, 0.50f),
                floatArrayOf(0.850f, 0.100f, 0.100f, 0.55f),
                floatArrayOf(0.000f, 0.700f, 0.600f, 0.45f),
            ),
            // High contrast: saturated, higher alpha for low-vision users.
            ImexVizTheme.HIGH_CONTRAST to listOf(
                floatArrayOf(0.000f, 0.600f, 1.000f, 0.65f),
                floatArrayOf(1.000f, 0.600f, 0.000f, 0.65f),
                floatArrayOf(1.000f, 0.000f, 0.000f, 0.75f),
                floatArrayOf(0.000f, 1.000f, 0.200f, 0.60f),
            ),
        )
        // PartPlate::render_exclusion_volume_previews(): the floor of the selected plate and the
        // others', the ribbon and the prisms; render_exclusion_volume_intersections()'s red.
        val EXCLUSION_FLOOR_COLOR = floatArrayOf(0.86f, 0.86f, 0.86f, 0.70f)
        val EXCLUSION_FLOOR_UNSELECTED_COLOR = floatArrayOf(0.60f, 0.60f, 0.60f, 0.30f)
        val EXCLUSION_RIBBON_COLOR = floatArrayOf(0.60f, 0.60f, 0.60f, 0.70f)
        val EXCLUSION_PRISM_COLOR = floatArrayOf(0.52f, 0.52f, 0.52f, 0.38f)
        val EXCLUSION_INTERSECTION_COLOR = floatArrayOf(0.68f, 0.02f, 0.02f, 0.58f)
        // update_exclusion_volume_preview_models()'s fallback_colors of the nozzles' borders.
        val EXCLUSION_FALLBACK_COLORS = listOf(
            ColorRgba(0.18f, 0.52f, 0.95f, 0.92f), ColorRgba(0.95f, 0.35f, 0.22f, 0.92f),
            ColorRgba(0.25f, 0.72f, 0.38f, 0.92f), ColorRgba(0.72f, 0.34f, 0.88f, 0.92f),
            ColorRgba(0.95f, 0.68f, 0.16f, 0.92f), ColorRgba(0.18f, 0.76f, 0.78f, 0.92f),
        )
        // libslic3r.h EPSILON, above which a plate's prisms have height.
        const val EXCLUSION_EPSILON = 1e-4
        // The prisms of so many heights stay on the GPU.
        const val MAX_PRISM_ARRAYS = 8
        // PartPlate::render_exclude_area() for the selected plate and the others
        val EXCLUDE_AREA_COLOR = floatArrayOf(0.9f, 0.86f, 0.82f, 0.7f)
        val EXCLUDE_AREA_UNSELECTED_COLOR = floatArrayOf(0.6f, 0.6f, 0.6f, 0.3f)
        // PartPlate::UNSELECT_COLOR and UNSELECT_DARK_COLOR
        val UNSELECT_COLOR = floatArrayOf(0.82f, 0.82f, 0.82f, 1f)
        val UNSELECT_DARK_COLOR = floatArrayOf(0.384f, 0.384f, 0.412f, 1f)
        // PartPlate::LINE_TOP_SEL_COLOR, LINE_TOP_SEL_DARK_COLOR, LINE_TOP_COLOR, LINE_TOP_DARK_COLOR, LINE_BOTTOM_COLOR
        val LINE_TOP_SELECTED_COLOR = floatArrayOf(0.5294f, 0.5451f, 0.5333f, 1f)
        val LINE_TOP_SELECTED_DARK_COLOR = floatArrayOf(0.298f, 0.298f, 0.3333f, 1f)
        val LINE_TOP_COLOR = floatArrayOf(0.89f, 0.89f, 0.89f, 1f)
        val LINE_TOP_DARK_COLOR = floatArrayOf(0.431f, 0.431f, 0.463f, 1f)
        val LINE_BOTTOM_COLOR = floatArrayOf(0.8f, 0.8f, 0.8f, 0.4f)
        // MAX_PLATE_COUNT of PartPlate.hpp: the numbers there are textures for
        const val MAX_PLATE_COUNT = 36
        // BuildVolume::SceneEpsilon
        const val SCENE_EPSILON = 1e-4

        // Selection::render_bounding_box(): the auto drop arrows, in millimetres at a scale factor of 1 as on Windows.
        const val ARROW_HEAD = 2.0
        const val ARROW_GAP = 1.0
        const val ARROW_HEIGHT = 5.0

        /**
         * Selection::render_bounding_box(): at every corner, three edges a fifth
         * of the box long. Without [autoDrop], an arrow points down from each
         * bottom corner, its wings towards the middle of the footprint.
         */
        fun boundingBoxBrackets(box: Box3, autoDrop: Boolean): FloatArray {
            val min = box.min
            val max = box.max
            val size = box.size() * 0.2
            val lines = ArrayList<Float>(48 * 3)
            for (corner in box.corners()) {
                val sx = if (corner.x == min.x) size.x else -size.x
                val sy = if (corner.y == min.y) size.y else -size.y
                val sz = if (corner.z == min.z) size.z else -size.z
                for (end in listOf(
                    corner.copy(x = corner.x + sx),
                    corner.copy(y = corner.y + sy),
                    corner.copy(z = corner.z + sz),
                )) {
                    lines += corner.x.toFloat()
                    lines += corner.y.toFloat()
                    lines += corner.z.toFloat()
                    lines += end.x.toFloat()
                    lines += end.y.toFloat()
                    lines += end.z.toFloat()
                }
            }
            if (!autoDrop) {
                for (corner in listOf(min, Vec3(max.x, min.y, min.z), Vec3(max.x, max.y, min.z), Vec3(min.x, max.y, min.z))) {
                    val tip = corner.copy(z = corner.z - ARROW_GAP)
                    val base = tip.copy(z = tip.z - ARROW_HEIGHT)
                    val dirX = if (corner.x == min.x) ARROW_HEAD else -ARROW_HEAD
                    val dirY = if (corner.y == min.y) ARROW_HEAD else -ARROW_HEAD
                    for (point in listOf(
                        base, tip,
                        tip, Vec3(tip.x + dirX, tip.y, tip.z - ARROW_HEAD),
                        tip, Vec3(tip.x, tip.y + dirY, tip.z - ARROW_HEAD),
                    )) {
                        lines += point.x.toFloat()
                        lines += point.y.toFloat()
                        lines += point.z.toFloat()
                    }
                }
            }
            return lines.toFloatArray()
        }

        fun meshArray(mesh: MeshData) = GlVertexArray(
            mesh.vertices,
            listOf(GlProgram.POSITION to 3, GlProgram.NORMAL to 3),
            GLES30.GL_TRIANGLES,
        )
    }
}

/**
 * PartPlate::calc_height_limit() of the plate's contour [shape]: lines from a
 * little over the plate up to the extruder's rod at every corner, and the
 * contour at the rod's height (m_height_limit_common and m_height_limit_bottom,
 * drawn in one colour); the contour at the lid's height, and lines from the
 * rod up to the lid at every corner (m_height_limit_top). x, y and z of both
 * ends of every line.
 */
internal fun heightLimitLines(shape: List<Point2>, clearance: ExtruderClearance): Pair<FloatArray, FloatArray> {
    val firstZ = 0.02
    val lower = ArrayList<Float>()
    val upper = ArrayList<Float>()
    fun ArrayList<Float>.line(a: Point2, az: Double, b: Point2, bz: Double) {
        listOf(a.x, a.y, az, b.x, b.y, bz).mapTo(this, Double::toFloat)
    }
    for (point in shape) lower.line(point, firstZ, point, clearance.heightToRod)
    for (i in shape.indices) lower.line(shape[i], clearance.heightToRod, shape[(i + 1) % shape.size], clearance.heightToRod)
    for (i in shape.indices) upper.line(shape[i], clearance.heightToLid, shape[(i + 1) % shape.size], clearance.heightToLid)
    for (point in shape) upper.line(point, clearance.heightToRod, point, clearance.heightToLid)
    return lower.toFloatArray() to upper.toFloatArray()
}

/** view_normal_matrix: the view's rotation times the inverse transpose of the model's linear part. */
internal fun normalMatrix(view: Affine3, world: Affine3): FloatArray {
    val inverse = world.inverse()
    val linear = view.linearToFloatArray()
    val result = FloatArray(9)
    // (inverse)^T at column c, row r is inverse[c, r].
    for (column in 0 until 3) {
        for (row in 0 until 3) {
            var sum = 0.0
            for (k in 0 until 3) sum += linear[k * 3 + row] * inverse[column, k]
            result[column * 3 + row] = sum.toFloat()
        }
    }
    return result
}

/**
 * GLVolumeCollection::PrintVolume: the shader's print_volume, BuildVolume_Type
 * with its xy_data (a rectangle's corners, or a circle's centre and radius)
 * and z_data (the heights).
 */
internal data class PrintVolume(val type: Int, val xyData: List<Float>, val zData: List<Float>) {
    /** The plate's mask of _render_shadows() (m_plate_shadow_mask), GL_TRIANGLES corners; null for no mask. */
    fun maskTriangles(): FloatArray? = when (type) {
        0 -> {
            // The bounding volume without the epsilon the shader adds.
            val x0 = xyData[0] + EPSILON
            val y0 = xyData[1] + EPSILON
            val x1 = xyData[2] - EPSILON
            val y1 = xyData[3] - EPSILON
            floatArrayOf(x0, y0, 0f, x1, y0, 0f, x1, y1, 0f, x0, y0, 0f, x1, y1, 0f, x0, y1, 0f)
        }
        1 -> {
            val cx = xyData[0]
            val cy = xyData[1]
            val r = xyData[2] - EPSILON
            FloatArray(SEGMENTS * 9).also { out ->
                for (i in 0 until SEGMENTS) {
                    val a1 = 2.0 * PI * i / SEGMENTS
                    val a2 = 2.0 * PI * ((i + 1) % SEGMENTS) / SEGMENTS
                    val base = i * 9
                    out[base] = cx
                    out[base + 1] = cy
                    out[base + 3] = cx + r * cos(a1).toFloat()
                    out[base + 4] = cy + r * sin(a1).toFloat()
                    out[base + 6] = cx + r * cos(a2).toFloat()
                    out[base + 7] = cy + r * sin(a2).toFloat()
                }
            }
        }
        else -> null
    }

    private companion object {
        const val SEGMENTS = 64
        const val EPSILON = 1e-4f
    }
}

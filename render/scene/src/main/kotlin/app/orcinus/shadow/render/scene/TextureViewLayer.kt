package app.orcinus.shadow.render.scene

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.util.Log
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.render.scene.gl.GlProgram
import app.orcinus.shadow.render.scene.gl.GlVertexArray
import app.orcinus.shadow.render.scene.math.Affine3
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI

/**
 * What GLGizmoTextureDisplacement draws on the first model part of the
 * object it is open on (render_painter_gizmo()): the View row's "Fast"
 * (render_shaded_preview_mesh(), in the part's place) or "Checker" and
 * "Distortion" (render_uvcheck_mesh(), over its painted area) of the [view]
 * file; the UV editor's islands selected in its pane
 * (render_island_overlay()); and the layer's seams with the start of a seam
 * path (render_seam_overlay()). The part is the volume drawn from one of
 * [volumeKeys] in every copy. The shaders take the active layer as its
 * controls show it, so a slider moves the fast preview at once.
 */
data class TextureView(
    val volumeKeys: Set<String>,
    /** The view's file (TextureViewFile); null shows the part as it is. */
    val view: ScenePath? = null,
    val depth: Double = 0.4,
    val tileSize: Double = 12.5,
    val rotation: Double = 0.0,
    val offsetU: Double = 0.0,
    val offsetV: Double = 0.0,
    val invert: Boolean = false,
    val midlevel: Double = 0.0,
    val tile: Boolean = true,
    val mirroredRepeat: Boolean = false,
    /**
     * Where the part's own coordinates lie in the frame its volume is drawn in
     * (column-major; the object's own mesh is drawn in the object's), which the
     * seams and the islands below are in; null for the same.
     */
    val inObject: FloatArray? = null,
    /** Segments in the part's own coordinates, six floats each: the seams, and the edges of the seam path's start. */
    val seams: FloatArray? = null,
    val ring: FloatArray? = null,
    /** Marking seams, or with "Wireframe" on: the seams are drawn over everything. */
    val seamsOnTop: Boolean = false,
    /** The islands selected in the UV editor, triangles in the part's own coordinates, nine floats each. */
    val islands: FloatArray? = null,
    /**
     * The islands an island drag in the UV editor moves, and how far: a 2 x 3
     * affine (row-major) the fast preview's uvs of their triangles go through.
     */
    val draggedIslands: Set<Int> = emptySet(),
    val islandDelta: FloatArray? = null,
)

/** A texture view file and its images, read off the GL thread. */
internal class LoadedTextureView(val path: String, val file: TextureViewFile, val height: TextureImage?, val color: TextureImage?) {
    companion object {
        fun load(path: ScenePath): LoadedTextureView? = runCatching {
            val file = TextureViewFile.read(File(path.value))
            LoadedTextureView(path.value, file, readTextureImage(file.heightImage), readTextureImage(file.colorImage))
        }.getOrNull()
    }
}

/** An image file as RGBA bytes, unpremultiplied; null for none. */
internal fun readTextureImage(path: String): TextureImage? {
    if (path.isEmpty()) return null
    val options = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inPremultiplied = false
        inScaled = false
    }
    val bitmap = BitmapFactory.decodeFile(path, options) ?: return null
    val pixels = ByteBuffer.allocateDirect(bitmap.byteCount).order(ByteOrder.nativeOrder())
    bitmap.copyPixelsToBuffer(pixels)
    pixels.flip()
    val image = TextureImage(bitmap.width, bitmap.height, pixels)
    bitmap.recycle()
    return image
}

/**
 * Draws a [TextureView] on the GL thread for PlateRenderer, with OrcaSlicer's
 * texture_displacement_shaded and texture_displacement_uvcheck shaders.
 */
internal class TextureViewRenderer(private val assets: AssetManager) {
    @Volatile
    var view: TextureView? = null

    @Volatile
    var loaded: LoadedTextureView? = null

    private var shaded: GlProgram? = null
    private var uvcheck: GlProgram? = null
    private var programsTried = false

    // What is on the GPU, with what it was made from.
    private var mesh: GlVertexArray? = null
    private var meshOf: LoadedTextureView? = null
    private var meshDragged: Set<Int> = emptySet()
    private var heightTexture = 0
    private var colorTexture = 0
    private var texturesOf: LoadedTextureView? = null
    private var seams: Pair<FloatArray, GlVertexArray>? = null
    private var ring: Pair<FloatArray, GlVertexArray>? = null
    private var islands: Pair<FloatArray, GlVertexArray>? = null

    /** A new context: the names of the old one are gone. */
    fun onContextCreated() {
        shaded = null
        uvcheck = null
        programsTried = false
        mesh = null
        meshOf = null
        heightTexture = 0
        colorTexture = 0
        texturesOf = null
        seams = null
        ring = null
        islands = null
    }

    /** The view shown: its file loaded for the view it names. */
    private fun shown(): Pair<TextureView, LoadedTextureView>? {
        val view = view ?: return null
        val loaded = loaded?.takeIf { it.path == view.view?.value } ?: return null
        return view to loaded
    }

    /** render_painter_gizmo(): the shaded view stands in for the part, which is not drawn under it. */
    fun hides(sceneObject: SceneObject): Boolean {
        val (view, loaded) = shown() ?: return false
        return !sceneObject.overlay && sceneObject.key in view.volumeKeys && loaded.file.view == 0 && fastReady(loaded)
    }

    /** shaded_preview_ready(): the shader and the height texture are there. */
    private fun fastReady(loaded: LoadedTextureView): Boolean = loaded.height != null && programs().first != null

    private fun programs(): Pair<GlProgram?, GlProgram?> {
        if (!programsTried) {
            programsTried = true
            // A driver may refuse the shaded shader's 64-entry palette; the view then shows the part as it is.
            shaded = runCatching { GlProgram(assets, "texture_displacement_shaded") }.onFailure { Log.w(TAG, "texture_displacement_shaded", it) }.getOrNull()
            uvcheck = runCatching { GlProgram(assets, "texture_displacement_uvcheck") }.onFailure { Log.w(TAG, "texture_displacement_uvcheck", it) }.getOrNull()
        }
        return shaded to uvcheck
    }

    /**
     * render_shaded_preview_mesh() or render_uvcheck_mesh() in every copy of
     * the part, after the volumes, then render_island_overlay().
     */
    fun renderSurface(frame: SceneFrame, objects: List<SceneObject>, flat: GlProgram) {
        val view = view ?: return
        val copies = objects.filter { it.key in view.volumeKeys && !it.overlay }
        if (copies.isEmpty()) return
        shown()?.let { (_, loaded) ->
            upload(loaded, view.draggedIslands)
            val array = mesh ?: return@let
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            if (loaded.file.view == 0) {
                val program = programs().first
                if (program != null && heightTexture != 0) renderFast(program, frame, copies, view, loaded.file, loaded.height!!, array)
            } else {
                programs().second?.let { renderCheck(it, frame, copies, view, loaded.file, array) }
            }
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        }
        val islandArray = lines(view.islands, islands, GLES30.GL_TRIANGLES) { islands = it } ?: return
        // Above the paint tint (a larger offset), translucent, no depth writes - a marker, not geometry.
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glPolygonOffset(-2f, -2f)
        GLES30.glDepthMask(false)
        flat.use()
        flat.setMatrix4("projection_matrix", frame.projection)
        flat.setVec4("uniform_color", 0.10f, 0.55f, 0.95f, 0.45f)
        for (copy in copies) {
            flat.setMatrix4("view_model_matrix", (frame.view * partWorld(copy, view.inObject)).toFloatArray())
            islandArray.draw()
        }
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    /**
     * render_seam_overlay(): the marked seams in red and the seam path's
     * start in green, over everything while seams are being marked or the
     * wireframe shows, else on the surface.
     */
    fun renderSeams(frame: SceneFrame, objects: List<SceneObject>, flat: GlProgram, lineWidth: (Float) -> Float) {
        val view = view ?: return
        val seamArray = lines(view.seams, seams, GLES30.GL_LINES) { seams = it }
        val ringArray = lines(view.ring, ring, GLES30.GL_LINES) { ring = it }
        if (seamArray == null && ringArray == null) return
        val copies = objects.filter { it.key in view.volumeKeys && !it.overlay }
        if (view.seamsOnTop) {
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        } else {
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        }
        flat.use()
        flat.setMatrix4("projection_matrix", frame.projection)
        GLES30.glLineWidth(lineWidth(SEAM_WIDTH * frame.pixelScale))
        for (copy in copies) {
            flat.setMatrix4("view_model_matrix", (frame.view * partWorld(copy, view.inObject)).toFloatArray())
            seamArray?.let {
                flat.setVec4("uniform_color", 1f, 0.15f, 0.15f, 1f)
                it.draw()
            }
            ringArray?.let {
                flat.setVec4("uniform_color", 0.2f, 1f, 0.4f, 1f)
                it.draw()
            }
        }
        GLES30.glLineWidth(1f)
        GLES30.glDepthFunc(GLES30.GL_LESS)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    /** A vertex array of positions, made again when its array changes. */
    private fun lines(values: FloatArray?, made: Pair<FloatArray, GlVertexArray>?, mode: Int, keep: (Pair<FloatArray, GlVertexArray>?) -> Unit): GlVertexArray? {
        if (values == null || values.isEmpty()) {
            made?.second?.release()
            keep(null)
            return null
        }
        if (made?.first === values) return made.second
        made?.second?.release()
        val array = GlVertexArray(GlVertexArray.floatBuffer(values), listOf(GlProgram.POSITION to 3), mode)
        keep(values to array)
        return array
    }

    /**
     * rebuild_shaded_preview_mesh() and compute_shaded_active_faces(): the
     * mesh goes up as the file has it, with the dragged islands' triangles
     * flagged in the normal's second channel; the images go up once per file.
     */
    private fun upload(loaded: LoadedTextureView, dragged: Set<Int>) {
        if (meshOf !== loaded || meshDragged != dragged) {
            mesh?.release()
            val vertices = loaded.file.vertices
            val flagged: FloatBuffer = if (loaded.file.view == 0 && dragged.isNotEmpty()) {
                val values = FloatArray(vertices.limit())
                vertices.position(0)
                vertices.get(values)
                vertices.position(0)
                // One value for the whole triangle: the shader moves the triangles whose three corners agree.
                loaded.file.faceCharts.forEachIndexed { face, chart ->
                    if (chart in dragged) for (corner in 0 until 3) values[(face * 3 + corner) * TextureViewFile.FLOATS_PER_VERTEX + 4] = 1f
                }
                GlVertexArray.floatBuffer(values)
            } else {
                vertices
            }
            mesh = GlVertexArray(flagged, listOf(GlProgram.POSITION to 3, GlProgram.NORMAL to 3, GlProgram.TEX_COORD to 2), GLES30.GL_TRIANGLES)
            meshOf = loaded
            meshDragged = dragged
        }
        if (texturesOf !== loaded) {
            releaseTextures()
            heightTexture = loaded.height?.let(::texture) ?: 0
            colorTexture = loaded.color?.let(::texture) ?: 0
            texturesOf = loaded
        }
    }

    /** GLTexture::load_from_raw_data() without mipmaps, as the fast preview's height and colour are uploaded. */
    private fun texture(image: TextureImage): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        image.rgba.position(0)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, image.width, image.height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, image.rgba)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return ids[0]
    }

    private fun releaseTextures() {
        val names = intArrayOf(heightTexture, colorTexture).filter { it != 0 }.toIntArray()
        if (names.isNotEmpty()) GLES30.glDeleteTextures(names.size, names, 0)
        heightTexture = 0
        colorTexture = 0
    }

    /** The part's own coordinates to the world in [copy]: the copy's volume, then the part in it. */
    private fun partWorld(copy: SceneObject, inObject: FloatArray?): Affine3 =
        if (inObject == null || inObject.size != 16) copy.world else copy.world * Affine3(DoubleArray(16) { inObject[it].toDouble() })

    /** The uniforms both shaders share, for one copy of the part. */
    private fun setCommon(program: GlProgram, frame: SceneFrame, copy: SceneObject, view: TextureView, file: TextureViewFile) {
        val world = partWorld(copy, file.inObject)
        program.setMatrix4("view_model_matrix", (frame.view * world).toFloatArray())
        program.setMatrix4("projection_matrix", frame.projection)
        program.setMatrix4("volume_world_matrix", world.toFloatArray())
        val clip = frame.clippingPlane?.takeIf { frame.clippedIndex == null || frame.clippedIndex == copy.index }
        if (clip != null) program.setVec4("clipping_plane", clip[0], clip[1], clip[2], clip[3]) else program.setVec4("clipping_plane", 0f, 0f, 1f, Float.MAX_VALUE)
        program.setVec2("z_range", -Float.MAX_VALUE, Float.MAX_VALUE)
        // The shaders work on world-space normals (they project the texture in world millimetres, as the
        // bake does), so the normal matrix is the view rotation alone - no model part.
        program.setMatrix3("view_normal_matrix", frame.view.linearToFloatArray())
        program.setBoolean("volume_mirrored", world.isLeftHanded)
        // The texture frame is world space anchored at the part's origin (texture_displacement_bake_frame()).
        val anchor = world.translation()
        program.setVec3("tex_anchor", anchor.x.toFloat(), anchor.y.toFloat(), anchor.z.toFloat())
        program.setFloat("tiling_scale", view.tileSize.toFloat())
        program.setFloat("rotation_rad", (view.rotation * PI / 180.0).toFloat())
        program.setVec2("uv_offset", view.offsetU.toFloat(), view.offsetV.toFloat())
        program.setBoolean("use_vertex_uv", file.useVertexUv)
        program.setInt("projection_mode", file.projectionMode)
        program.setVec3("patch_center", file.center[0], file.center[1], file.center[2])
        program.setVec3("patch_axis", file.axis[0], file.axis[1], file.axis[2])
    }

    private fun renderFast(program: GlProgram, frame: SceneFrame, copies: List<SceneObject>, view: TextureView, file: TextureViewFile, height: TextureImage, mesh: GlVertexArray) {
        program.use()
        // GLModel::render() sets "uniform_color" from the model's colour: GLVolume::NEUTRAL_COLOR.
        program.setVec4("uniform_color", 0.9f, 0.9f, 0.9f, 1f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, heightTexture)
        // Match DecodedHeightTexture::sample()'s tiling; on ES the nearest thing to a zero border is CLAMP_TO_EDGE.
        val wrap = when {
            !view.tile -> GLES30.GL_CLAMP_TO_EDGE
            view.mirroredRepeat -> GLES30.GL_MIRRORED_REPEAT
            else -> GLES30.GL_REPEAT
        }
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        program.setInt("height_tex", 0)
        program.setVec2("height_tex_texel", 1f / height.width, 1f / height.height)
        program.setFloat("depth_mm", view.depth.toFloat())
        // The uploaded texture's own aspect, which is what the sampler sees.
        program.setFloat("tex_aspect", height.width.toFloat() / height.height)
        program.setBoolean("invert", view.invert)
        program.setFloat("midlevel", view.midlevel.toFloat())
        // The palette, in RGB for display and in Lab for the match; count 0 keeps the model's own colour.
        val colored = colorTexture != 0
        val count = if (colored) minOf(file.paletteCount, PALETTE_MAX_ENTRIES) else 0
        program.setInt("palette_count", count)
        program.setBoolean("has_color_tex", colored)
        program.setBoolean("pure_only", colored && file.pureOnly)
        program.setFloat("prefer_pure_de", file.preferPureDe)
        for (i in 0 until count) {
            program.setVec3("palette_rgb[$i]", file.paletteRgb[i * 3], file.paletteRgb[i * 3 + 1], file.paletteRgb[i * 3 + 2])
            program.setVec3("palette_lab[$i]", file.paletteLab[i * 3], file.paletteLab[i * 3 + 1], file.paletteLab[i * 3 + 2])
            program.setInt("palette_a[$i]", file.paletteA[i])
            program.setInt("palette_b[$i]", file.paletteB[i])
        }
        if (colored) {
            program.setInt("color_tex", 1)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, colorTexture)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        }
        // The live UV-editor island drag rides this 2x3 affine (identity except mid-drag).
        val d = view.islandDelta?.takeIf { it.size == 6 && view.draggedIslands.isNotEmpty() } ?: IDENTITY_DELTA
        program.setVec4("island_delta_lin", d[0], d[1], d[3], d[4])
        program.setVec2("island_delta_tr", d[2], d[5])
        val eye = frame.view.inverse().translation()
        for (copy in copies) {
            setCommon(program, frame, copy, view, file)
            val anchor = partWorld(copy, file.inObject).translation()
            program.setVec3("eye_model_pos", (eye.x - anchor.x).toFloat(), (eye.y - anchor.y).toFloat(), (eye.z - anchor.z).toFloat())
            mesh.draw()
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    private fun renderCheck(program: GlProgram, frame: SceneFrame, copies: List<SceneObject>, view: TextureView, file: TextureViewFile, mesh: GlVertexArray) {
        program.use()
        program.setInt("mode", if (file.view == 2) 1 else 0)
        program.setFloat("checker_freq", CHECKER_FREQ)
        program.setFloat("tex_aspect", file.aspect)
        // Coincident with the base surface, so pulled toward the camera to win the depth test.
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glPolygonOffset(-1f, -1f)
        for (copy in copies) {
            setCommon(program, frame, copy, view, file)
            mesh.draw()
        }
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
    }

    private companion object {
        const val TAG = "TextureView"
        /** PALETTE_MAX_ENTRIES: the shader's palette arrays. */
        const val PALETTE_MAX_ENTRIES = 64
        /** render_uvcheck_mesh(): squares per texture tile. */
        const val CHECKER_FREQ = 4f
        /** render_seam_overlay()'s 4 px wide lines where the driver draws them. */
        const val SEAM_WIDTH = 4f
        val IDENTITY_DELTA = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f)
    }
}

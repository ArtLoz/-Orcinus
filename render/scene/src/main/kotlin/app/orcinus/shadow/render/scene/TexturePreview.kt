package app.orcinus.shadow.render.scene

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import app.orcinus.shadow.core.model.ScenePath
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * A mesh file of the engine and the colours file of its triangles, with the
 * texture file of its images and UVs when it shows its textures.
 */
data class ColoredMesh(val mesh: ScenePath, val colors: ScenePath, val texture: ScenePath? = null)

/**
 * TexturePreviewCanvas of TextureImportDialog: the textured mesh [original]
 * in its own colours or with its textures (render_textured_original()), or
 * the painted mesh [painted] when [showPainted], each
 * colour of its palette shown as [palette] gives it when set (the filament
 * map), else in its own. Drawn as the dialog's canvas draws it: one light, a
 * perspective camera at the original mesh's centre, turned by dragging,
 * zoomed by pinching and moved by dragging with two fingers; a change of
 * [resets] brings the view back (reset_view()).
 */
@Composable
fun TexturePreview(
    original: ColoredMesh?,
    painted: ColoredMesh?,
    showPainted: Boolean,
    palette: List<String>?,
    resets: Int,
    background: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val surface = remember { TexturePreviewSurface(context) }
    DisposableEffect(surface) { onDispose { surface.release() } }
    AndroidView(
        factory = { surface },
        update = { it.show(original, painted, showPainted, palette, resets, background.toArgb()) },
        modifier = modifier,
    )
}

/** The colours file the engine writes beside a mesh (colors_file_magic of texture_import.cpp). */
internal object MeshColors {
    private val MAGIC = byteArrayOf('O'.code.toByte(), 'C'.code.toByte(), 'L'.code.toByte(), 'R'.code.toByte())
    private const val VERSION = 1
    const val NONE = -1

    /** The palette (0xRRGGBB) and the palette index of every triangle, [NONE] for one without colour. */
    class Data(val palette: IntArray, val faces: IntArray)

    fun read(file: File): Data = RandomAccessFile(file, "r").use { access ->
        val data = access.channel.map(FileChannel.MapMode.READ_ONLY, 0, access.length()).order(ByteOrder.LITTLE_ENDIAN)
        if (data.remaining() < 12) throw IOException("Colours file is truncated")
        val magic = ByteArray(4).also { data.get(it) }
        if (!magic.contentEquals(MAGIC)) throw IOException("Not a colours file")
        if (data.int != VERSION) throw IOException("Unsupported colours file")
        val paletteSize = data.int
        if (paletteSize < 0 || data.remaining() < 4L * paletteSize + 4) throw IOException("Colours file is corrupt")
        val palette = IntArray(paletteSize).also { data.asIntBuffer().get(it) }
        data.position(data.position() + 4 * paletteSize)
        val faceCount = data.int
        if (faceCount < 0 || data.remaining() < 4L * faceCount) throw IOException("Colours file is corrupt")
        val faces = IntArray(faceCount).also { data.asIntBuffer().get(it) }
        Data(palette, faces)
    }
}

/**
 * The texture file the engine writes beside the "Original" view's mesh
 * (texture_file_magic of texture_import.cpp), as set_texture_render_data()
 * takes it: the images as RGB rows, and every triangle's texture and the UVs
 * of its three corners.
 */
internal object MeshTextures {
    private val MAGIC = byteArrayOf('O'.code.toByte(), 'T'.code.toByte(), 'E'.code.toByte(), 'X'.code.toByte())
    private const val VERSION = 1
    private const val FACE_BYTES = 4 + 6 * 4
    private const val FACES_PER_READ = 1 shl 14

    /** An image of [width] x [height] RGB pixels, [pixels] null for one that did not decode. */
    class Image(val width: Int, val height: Int, val pixels: ByteBuffer?)

    /** The triangles of [texture] in one run of the corners in [Data.order]. */
    class Group(val texture: Int, val firstCorner: Int, val cornerCount: Int)

    /**
     * The [images], the UVs of every corner ([uvs], u and v each), and the
     * corners in the order [groups] draw them, the triangles of one texture
     * together, as render_textured_original() groups them (by texture, -1 first).
     */
    class Data(val images: List<Image>, val faceCount: Int, val uvs: FloatBuffer, val order: IntBuffer, val groups: List<Group>)

    fun read(file: File): Data = RandomAccessFile(file, "r").use { access ->
        val data = access.channel.map(FileChannel.MapMode.READ_ONLY, 0, access.length()).order(ByteOrder.LITTLE_ENDIAN)
        if (data.remaining() < 12) throw IOException("Texture file is truncated")
        val magic = ByteArray(4).also { data.get(it) }
        if (!magic.contentEquals(MAGIC)) throw IOException("Not a texture file")
        if (data.int != VERSION) throw IOException("Unsupported texture file")
        val imageCount = data.int
        if (imageCount < 0) throw IOException("Texture file is corrupt")
        val images = List(imageCount) {
            if (data.remaining() < 8) throw IOException("Texture file is truncated")
            val width = data.int
            val height = data.int
            val bytes = 3L * width * height
            if (width < 0 || height < 0 || bytes > data.remaining()) throw IOException("Texture file is corrupt")
            val pixels = if (bytes == 0L) {
                null
            } else {
                // The mapped bytes themselves, which glTexImage2D() reads as they are.
                (data.slice().limit(bytes.toInt()) as ByteBuffer).order(ByteOrder.nativeOrder())
            }
            data.position(data.position() + bytes.toInt())
            Image(width, height, pixels)
        }
        if (data.remaining() < 4) throw IOException("Texture file is truncated")
        val faceCount = data.int
        if (faceCount < 0 || data.remaining().toLong() < FACE_BYTES.toLong() * faceCount) throw IOException("Texture file is corrupt")
        val uvs = nativeBuffer(faceCount * 6 * Float.SIZE_BYTES).asFloatBuffer()
        val textures = IntArray(faceCount)
        val chunk = ByteArray(minOf(faceCount, FACES_PER_READ) * FACE_BYTES)
        val corners = FloatArray(minOf(faceCount, FACES_PER_READ) * 6)
        var first = 0
        while (first < faceCount) {
            val count = minOf(FACES_PER_READ, faceCount - first)
            data.get(chunk, 0, count * FACE_BYTES)
            val faces = ByteBuffer.wrap(chunk, 0, count * FACE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            for (face in 0 until count) {
                textures[first + face] = faces.int
                for (k in 0 until 6) corners[face * 6 + k] = faces.float
            }
            uvs.put(corners, 0, count * 6)
            first += count
        }
        uvs.flip()
        // tex_groups: the faces of each texture in their order, the textures in theirs.
        val counts = sortedMapOf<Int, Int>()
        for (texture in textures) counts[texture] = (counts[texture] ?: 0) + 1
        val groups = mutableListOf<Group>()
        val next = HashMap<Int, Int>()
        var corner = 0
        for ((texture, count) in counts) {
            groups += Group(texture, corner, count * 3)
            next[texture] = corner
            corner += count * 3
        }
        val order = nativeBuffer(faceCount * 3 * Int.SIZE_BYTES).asIntBuffer()
        for (face in 0 until faceCount) {
            val at = next.getValue(textures[face])
            for (k in 0 until 3) order.put(at + k, face * 3 + k)
            next[textures[face]] = at + 3
        }
        Data(images, faceCount, uvs, order, groups)
    }
}

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
internal class TexturePreviewSurface(context: Context) : GLSurfaceView(context) {
    private val renderer = TexturePreviewRenderer()
    private val loader = Executors.newSingleThreadExecutor()
    private val density = context.resources.displayMetrics.density

    private var original: ColoredMesh? = null
    private var painted: ColoredMesh? = null
    private var resets = 0

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 24, 0)
        holder.setFormat(PixelFormat.RGBA_8888)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun show(original: ColoredMesh?, painted: ColoredMesh?, showPainted: Boolean, palette: List<String>?, resets: Int, background: Int) {
        if (original != this.original) {
            this.original = original
            load(original) { renderer.original = it }
        }
        if (painted != this.painted) {
            this.painted = painted
            load(painted) { renderer.painted = it }
        }
        val colors = palette?.map(::parseColor)?.toIntArray()
        queueEvent {
            renderer.showPainted = showPainted
            renderer.palette = colors
            renderer.background = background
        }
        if (resets != this.resets) {
            this.resets = resets
            queueEvent(renderer::resetView)
        }
        requestRender()
    }

    /** The mesh and its colours read off the GL thread, then handed to the renderer. */
    private fun load(mesh: ColoredMesh?, set: (LoadedMesh?) -> Unit) {
        if (mesh == null) {
            queueEvent { set(null) }
            requestRender()
            return
        }
        loader.execute {
            val loaded = runCatching {
                // A texture file that cannot be read leaves the mesh in its colours.
                val texture = mesh.texture?.let { runCatching { MeshTextures.read(File(it.value)) }.getOrNull() }
                LoadedMesh(MeshFiles.read(File(mesh.mesh.value)), MeshColors.read(File(mesh.colors.value)), texture)
            }.getOrNull()
            queueEvent { set(loaded) }
            requestRender()
        }
    }

    fun release() {
        loader.shutdownNow()
    }

    private var lastX = 0f
    private var lastY = 0f
    private var pointers = 0
    private val scale = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val factor = detector.scaleFactor
            queueEvent { renderer.zoom = (renderer.zoom * factor).coerceIn(0.1f, 20f) }
            requestRender()
            return true
        }
    })

    /**
     * TexturePreviewCanvas::on_mouse(): one finger turns the model, half a
     * degree a point; two fingers move it and pinch to zoom.
     */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        scale.onTouchEvent(event)
        val count = event.pointerCount
        var x = 0f
        var y = 0f
        for (index in 0 until count) {
            if (event.actionMasked == MotionEvent.ACTION_POINTER_UP && index == event.actionIndex) continue
            x += event.getX(index)
            y += event.getY(index)
        }
        val active = if (event.actionMasked == MotionEvent.ACTION_POINTER_UP) count - 1 else count
        if (active > 0) {
            x /= active
            y /= active
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                pointers = active
                lastX = x
                lastY = y
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = x - lastX
                val dy = y - lastY
                lastX = x
                lastY = y
                val width = width
                val height = height
                if (pointers == 1) {
                    queueEvent {
                        renderer.rotY += dx / density * 0.5f
                        renderer.rotX = (renderer.rotX + dy / density * 0.5f).coerceIn(-89f, 89f)
                    }
                } else if (pointers >= 2) {
                    queueEvent {
                        if (width > 0) renderer.panX += dx / width * renderer.radius * 2f / renderer.zoom
                        if (height > 0) renderer.panY -= dy / height * renderer.radius * 2f / renderer.zoom
                    }
                }
                requestRender()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> pointers = 0
        }
        return true
    }

    private companion object {
        fun parseColor(color: String): Int = color.removePrefix("#").take(6).toIntOrNull(16) ?: 0x808080
    }
}

/**
 * A mesh with the palette index of each triangle, and its textures when it
 * shows them; a texture file of another count of triangles is left out, as
 * render_textured_original() draws nothing of UVs that do not fit the mesh.
 */
internal class LoadedMesh(val mesh: MeshData, val colors: MeshColors.Data, texture: MeshTextures.Data? = null) {
    val texture: MeshTextures.Data? = texture?.takeIf { it.faceCount * 3 == mesh.cornerCount }
}

internal class TexturePreviewRenderer : GLSurfaceView.Renderer {
    // Set on the GL thread only.
    var original: LoadedMesh? = null
        set(value) {
            field = value
            originalArray?.release()
            originalArray = null
            value?.let(::frame)
        }
    var painted: LoadedMesh? = null
        set(value) {
            field = value
            paintedArray?.release()
            paintedArray = null
            if (original == null) value?.let(::frame)
        }
    var showPainted = false
    var palette: IntArray? = null
    var background = 0xFFEEEEEE.toInt()

    // TexturePreviewCanvas's camera.
    var zoom = 1f
    var rotX = -30f
    var rotY = 30f
    var panX = 0f
    var panY = 0f
    var radius = 1f
    private var center = floatArrayOf(0f, 0f, 0f)

    private var program = 0
    private var width = 1
    private var height = 1
    private var originalArray: ColoredArray? = null
    private var paintedArray: ColoredArray? = null

    // The palette the painted mesh's colours were last uploaded with.
    private var paintedColors: IntArray? = null

    /** reset_view() */
    fun resetView() {
        zoom = 1f
        rotX = -30f
        rotY = 30f
        panX = 0f
        panY = 0f
    }

    /** update_bounding_box(): the camera looks at the mesh's centre from three of its radii. */
    private fun frame(loaded: LoadedMesh) {
        val bounds = loaded.mesh.bounds
        val middle = bounds.center()
        center = floatArrayOf(middle.x.toFloat(), middle.y.toFloat(), middle.z.toFloat())
        val size = bounds.size()
        radius = (sqrt(size.x * size.x + size.y * size.y + size.z * size.z) / 2.0).toFloat().takeIf { it >= 1e-6f } ?: 1f
    }

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        program = compileProgram()
        originalArray = null
        paintedArray = null
        paintedColors = null
    }

    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) {
        this.width = maxOf(width, 1)
        this.height = maxOf(height, 1)
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(unused: GL10?) {
        GLES30.glClearColor(
            ((background shr 16) and 0xFF) / 255f,
            ((background shr 8) and 0xFF) / 255f,
            (background and 0xFF) / 255f,
            1f,
        )
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        val array = (if (showPainted && painted != null) paintedArray() else originalArray()) ?: return
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)

        // TexturePreviewCanvas::render(): a 45 degree perspective at radius * 3 / zoom.
        val aspect = width.toFloat() / height
        val distance = radius * 3f / zoom
        val near = distance * 0.01f
        val far = distance * 10f
        val f = 1f / tan(Math.toRadians(45.0 / 2.0)).toFloat()
        val projection = FloatArray(16)
        projection[0] = f / aspect
        projection[5] = f
        projection[10] = (far + near) / (near - far)
        projection[11] = -1f
        projection[14] = 2f * far * near / (near - far)
        val modelView = FloatArray(16)
        Matrix.setIdentityM(modelView, 0)
        Matrix.translateM(modelView, 0, 0f, 0f, -distance)
        Matrix.translateM(modelView, 0, panX, panY, 0f)
        Matrix.rotateM(modelView, 0, rotX, 1f, 0f, 0f)
        Matrix.rotateM(modelView, 0, rotY, 0f, 1f, 0f)
        Matrix.translateM(modelView, 0, -center[0], -center[1], -center[2])

        GLES30.glUseProgram(program)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(program, "projection_matrix"), 1, false, projection, 0)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(program, "view_model_matrix"), 1, false, modelView, 0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "texture_sampler"), 0)
        array.draw(GLES30.glGetUniformLocation(program, "use_texture"))
        GLES30.glUseProgram(0)
    }

    private fun originalArray(): ColoredArray? {
        val loaded = original ?: return null
        return originalArray ?: ColoredArray(loaded, null).also { originalArray = it }
    }

    private fun paintedArray(): ColoredArray? {
        val loaded = painted ?: return null
        val array = paintedArray ?: ColoredArray(loaded, palette).also {
            paintedArray = it
            paintedColors = palette
        }
        if (!paintedColors.contentEquals(palette)) {
            array.recolor(loaded, palette)
            paintedColors = palette
        }
        return array
    }

    /**
     * The positions and normals of a mesh in one buffer, the colours of its
     * corners in another, and with its textures the UVs of its corners in a
     * third and the corners in the order of their textures in a fourth.
     */
    private class ColoredArray(loaded: LoadedMesh, palette: IntArray?) {
        private val vertexArray = IntArray(1)
        private val buffers = IntArray(4)
        private val cornerCount = loaded.mesh.cornerCount
        private val groups = loaded.texture?.groups
        private val textures = IntArray(loaded.texture?.images?.size ?: 0)

        init {
            GLES30.glGenVertexArrays(1, vertexArray, 0)
            GLES30.glBindVertexArray(vertexArray[0])
            GLES30.glGenBuffers(4, buffers, 0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffers[0])
            val vertices = loaded.mesh.vertices.duplicate().also { it.position(0) }
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, cornerCount * MeshFiles.FLOATS_PER_CORNER * Float.SIZE_BYTES, vertices, GLES30.GL_STATIC_DRAW)
            val stride = MeshFiles.FLOATS_PER_CORNER * Float.SIZE_BYTES
            GLES30.glEnableVertexAttribArray(POSITION)
            GLES30.glVertexAttribPointer(POSITION, 3, GLES30.GL_FLOAT, false, stride, 0)
            GLES30.glEnableVertexAttribArray(NORMAL)
            GLES30.glVertexAttribPointer(NORMAL, 3, GLES30.GL_FLOAT, false, stride, 3 * Float.SIZE_BYTES)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffers[1])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, cornerCount * 4, cornerColors(loaded, palette), GLES30.GL_DYNAMIC_DRAW)
            GLES30.glEnableVertexAttribArray(COLOR)
            GLES30.glVertexAttribPointer(COLOR, 4, GLES30.GL_UNSIGNED_BYTE, true, 4, 0)
            loaded.texture?.let { texture ->
                GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffers[2])
                GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, cornerCount * 2 * Float.SIZE_BYTES, texture.uvs.duplicate().also { it.position(0) }, GLES30.GL_STATIC_DRAW)
                GLES30.glEnableVertexAttribArray(TEX_COORD)
                GLES30.glVertexAttribPointer(TEX_COORD, 2, GLES30.GL_FLOAT, false, 2 * Float.SIZE_BYTES, 0)
                GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, buffers[3])
                GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, cornerCount * Int.SIZE_BYTES, texture.order.duplicate().also { it.position(0) }, GLES30.GL_STATIC_DRAW)
            }
            GLES30.glBindVertexArray(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
            loaded.texture?.let(::upload)
        }

        /**
         * upload_textures(): every image that decoded becomes a texture that
         * repeats and is filtered linearly; the rows are packed as the
         * engine wrote them.
         */
        private fun upload(texture: MeshTextures.Data) {
            if (textures.isEmpty()) return
            GLES30.glGenTextures(textures.size, textures, 0)
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
            texture.images.forEachIndexed { index, image ->
                val pixels = image.pixels
                if (pixels == null || image.width <= 0 || image.height <= 0) {
                    GLES30.glDeleteTextures(1, textures, index)
                    textures[index] = 0
                    return@forEachIndexed
                }
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures[index])
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexImage2D(
                    GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGB, image.width, image.height, 0, GLES30.GL_RGB, GLES30.GL_UNSIGNED_BYTE,
                    pixels.duplicate().also { it.position(0) },
                )
            }
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        }

        fun recolor(loaded: LoadedMesh, palette: IntArray?) {
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffers[1])
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, cornerCount * 4, cornerColors(loaded, palette))
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        }

        /**
         * Large arrays drawn a part at a time, as GlVertexArray draws them;
         * with textures, the triangles of each texture with it bound, those
         * of a texture that did not load in their colours ([useTexture] is
         * the shader's switch), as render_textured_original() draws them.
         */
        fun draw(useTexture: Int) {
            GLES30.glBindVertexArray(vertexArray[0])
            val groups = groups
            if (groups == null) {
                GLES30.glUniform1i(useTexture, 0)
                var first = 0
                while (first < cornerCount) {
                    if (first > 0) GLES30.glFlush()
                    val count = minOf(CORNERS_PER_PASS, cornerCount - first)
                    GLES30.glDrawArrays(GLES30.GL_TRIANGLES, first, count)
                    first += count
                }
            } else {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                var drawn = 0
                for (group in groups) {
                    val texture = textures.getOrElse(group.texture) { 0 }
                    GLES30.glUniform1i(useTexture, if (texture != 0) 1 else 0)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
                    var first = 0
                    while (first < group.cornerCount) {
                        if (drawn > 0) GLES30.glFlush()
                        val count = minOf(CORNERS_PER_PASS, group.cornerCount - first)
                        GLES30.glDrawElements(GLES30.GL_TRIANGLES, count, GLES30.GL_UNSIGNED_INT, (group.firstCorner + first) * Int.SIZE_BYTES)
                        first += count
                        drawn += count
                    }
                }
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            }
            GLES30.glBindVertexArray(0)
        }

        fun release() {
            GLES30.glDeleteBuffers(4, buffers, 0)
            GLES30.glDeleteVertexArrays(1, vertexArray, 0)
            if (textures.isNotEmpty()) GLES30.glDeleteTextures(textures.size, textures, 0)
        }

        /**
         * set_filament_color_map(): each triangle in its palette colour, or in
         * the colour [palette] gives that colour; grey without one (glColor3f(0.7)).
         */
        private fun cornerColors(loaded: LoadedMesh, palette: IntArray?): ByteBuffer {
            val own = loaded.colors.palette
            val faces = loaded.colors.faces
            val triangles = cornerCount / 3
            val bytes = ByteArray(cornerCount * 4)
            for (triangle in 0 until triangles) {
                val index = faces.getOrElse(triangle) { MeshColors.NONE }
                val color = when {
                    index < 0 || index >= own.size -> NO_COLOR
                    palette != null && index < palette.size -> palette[index]
                    else -> own[index]
                }
                for (corner in 0 until 3) {
                    val at = (triangle * 3 + corner) * 4
                    bytes[at] = (color shr 16).toByte()
                    bytes[at + 1] = (color shr 8).toByte()
                    bytes[at + 2] = color.toByte()
                    bytes[at + 3] = 0xFF.toByte()
                }
            }
            return ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.position(0) }
        }
    }

    private companion object {
        const val POSITION = 0
        const val NORMAL = 1
        const val COLOR = 2
        const val TEX_COORD = 3
        const val NO_COLOR = 0xB3B3B3
        const val CORNERS_PER_PASS = 3 * 262_144

        // TexturePreviewCanvas draws with the fixed pipeline: GL_COLOR_MATERIAL
        // takes the colour for ambient and diffuse, the scene's ambient is 0.2,
        // and LIGHT0 adds 0.3 ambient and 0.8 diffuse from (0.5, 1, 1) in eye space.
        // A textured triangle is lit white (glColor3f(1, 1, 1)), and
        // GL_MODULATE multiplies the texture's colour by that light.
        const val VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 v_position;
layout(location = 1) in vec3 v_normal;
layout(location = 2) in vec4 v_color;
layout(location = 3) in vec2 v_tex_coord;
uniform mat4 view_model_matrix;
uniform mat4 projection_matrix;
out vec4 color;
out vec3 light;
out vec2 tex_coord;
void main() {
    vec3 normal = normalize(mat3(view_model_matrix) * v_normal);
    float diffuse = max(dot(normal, normalize(vec3(0.5, 1.0, 1.0))), 0.0);
    color = vec4(min(v_color.rgb * (0.5 + 0.8 * diffuse), vec3(1.0)), 1.0);
    light = min(vec3(0.5 + 0.8 * diffuse), vec3(1.0));
    tex_coord = v_tex_coord;
    gl_Position = projection_matrix * view_model_matrix * vec4(v_position, 1.0);
}
"""
        const val FRAGMENT_SHADER = """#version 300 es
precision mediump float;
uniform bool use_texture;
uniform sampler2D texture_sampler;
in vec4 color;
in vec3 light;
in vec2 tex_coord;
out vec4 out_color;
void main() {
    out_color = use_texture ? vec4(light * texture(texture_sampler, tex_coord).rgb, 1.0) : color;
}
"""

        fun compileProgram(): Int {
            fun compile(type: Int, source: String): Int {
                val shader = GLES30.glCreateShader(type)
                GLES30.glShaderSource(shader, source)
                GLES30.glCompileShader(shader)
                val status = IntArray(1)
                GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
                check(status[0] == GLES30.GL_TRUE) { "Compiling the texture preview shader failed: ${GLES30.glGetShaderInfoLog(shader)}" }
                return shader
            }
            val vertex = compile(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER)
            val fragment = compile(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
            val program = GLES30.glCreateProgram()
            GLES30.glAttachShader(program, vertex)
            GLES30.glAttachShader(program, fragment)
            GLES30.glLinkProgram(program)
            GLES30.glDeleteShader(vertex)
            GLES30.glDeleteShader(fragment)
            return program
        }
    }
}

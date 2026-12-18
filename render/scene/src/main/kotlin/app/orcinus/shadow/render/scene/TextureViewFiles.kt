package app.orcinus.shadow.render.scene

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.channels.FileChannel

/**
 * The texture view file the engine writes for GLGizmoTextureDisplacement's
 * "Fast", "Checker" and "Distortion" views (write_texture_view() of
 * texture_displacement.cpp): what rebuild_shaded_preview_mesh() and
 * rebuild_uvcheck_mesh() hand their shaders, little-endian.
 */
class TextureViewFile(
    /** Where the part's own coordinates, which the vertices are in, lie in the frame the view draws the part in (column-major). */
    val inObject: FloatArray,
    /** 0 Fast, 1 Checker, 2 Distortion. */
    val view: Int,
    /** The uvs ride the vertices (Unwrap, From view, Model UV); else the shader projects them. */
    val useVertexUv: Boolean,
    /** 0 planar, 1 cylindrical, 2 spherical, with the patch's [center] and [axis] the wrapping ones wrap around. */
    val projectionMode: Int,
    val center: FloatArray,
    val axis: FloatArray,
    /** layer_texture_aspect(): the image's width over its height. */
    val aspect: Float,
    /** The printable palette the fast preview quantizes the colour image against: rgb, Lab and the two filaments of each. */
    val paletteRgb: FloatArray,
    val paletteLab: FloatArray,
    val paletteA: IntArray,
    val paletteB: IntArray,
    val pureOnly: Boolean,
    val preferPureDe: Float,
    /** The height (the shader reads its red) and the colour images, empty for none. */
    val heightImage: String,
    val colorImage: String,
    /** Eight floats a vertex: position, the normal's channels and the uv, as the shaders read them. */
    val vertices: FloatBuffer,
    /** Fast: the UV editor's island of each painted triangle, -1 for none; the painted triangles come first. */
    val faceCharts: IntArray,
) {
    val paletteCount: Int get() = paletteA.size

    companion object {
        private val MAGIC = byteArrayOf('O'.code.toByte(), 'T'.code.toByte(), 'D'.code.toByte(), 'V'.code.toByte())
        private const val VERSION = 1
        const val FLOATS_PER_VERTEX = 8

        fun read(file: File): TextureViewFile = TextureFileReader(file).run {
            magic(MAGIC, VERSION)
            val inObject = floats(16)
            val view = int()
            val useVertexUv = int() != 0
            val projectionMode = int()
            val center = floats(3)
            val axis = floats(3)
            val aspect = float()
            val count = int()
            val pureOnly = int() != 0
            val preferPureDe = float()
            val rgb = FloatArray(count * 3)
            val lab = FloatArray(count * 3)
            val a = IntArray(count)
            val b = IntArray(count)
            for (i in 0 until count) {
                floats(3).copyInto(rgb, i * 3)
                floats(3).copyInto(lab, i * 3)
                a[i] = int()
                b[i] = int()
            }
            val height = string()
            val color = string()
            val vertices = floatBuffer()
            val charts = intArray()
            TextureViewFile(inObject, view, useVertexUv, projectionMode, center, axis, aspect, rgb, lab, a, b, pureOnly, preferPureDe, height, color, vertices, charts)
        }
    }
}

/**
 * The UV editor file the engine writes for the UV editor's pane
 * (write_uv_editor() of texture_displacement.cpp): push_uv_pane_state()'s
 * PaneState, every island's placement, the unwrap's geometry when it is new
 * to the pane (UVEditorCanvas::Islands, with each vertex's place on the
 * volume), and the seams and the seam path's start drawn on the model.
 */
class TextureUvFile(
    /** Where the part's own coordinates, which the seams and the islands' positions are in, lie in the frame the view draws the part in. */
    val inObject: FloatArray,
    val hasLayer: Boolean,
    val unwrapped: Boolean,
    val stale: Boolean,
    val hasSeams: Boolean,
    val hasUvEdits: Boolean,
    val connectIslands: Boolean,
    val seamAngle: Float,
    val islandCount: Int,
    val faceCount: Int,
    /** The unwrap these islands are of; the geometry is sent only to a pane holding another. */
    val generation: Long,
    /** The mesh vertex under the finger the job asked about, -1 for none. */
    val picked: Int,
    /** Per island: its centroid in the unwrap (x, y), its offset (x, y), rotation (degrees) and scale (TextureIsland). */
    val placements: FloatArray,
    /** Per island: its join group (island_group_of()). */
    val groups: IntArray,
    /** Per island: its distortion colour, RGBA. */
    val distortion: FloatArray,
    val geometry: TextureUvGeometry?,
    /** Segments in the volume's own coordinates, six floats each: the seams, and the edges of the seam path's start. */
    val seams: FloatArray,
    val ring: FloatArray,
) {
    companion object {
        private val MAGIC = byteArrayOf('O'.code.toByte(), 'T'.code.toByte(), 'D'.code.toByte(), 'U'.code.toByte())
        private const val VERSION = 1
        const val PLACEMENT_FLOATS = 6

        fun read(file: File): TextureUvFile = TextureFileReader(file).run {
            magic(MAGIC, VERSION)
            val inObject = floats(16)
            val flags = BooleanArray(6) { int() != 0 }
            val seamAngle = float()
            val islands = int()
            val faces = int()
            val generation = long()
            val picked = int()
            val placements = FloatArray(islands * PLACEMENT_FLOATS)
            val groups = IntArray(islands)
            val distortion = FloatArray(islands * 4)
            for (i in 0 until islands) {
                floats(PLACEMENT_FLOATS).copyInto(placements, i * PLACEMENT_FLOATS)
                groups[i] = int()
                floats(4).copyInto(distortion, i * 4)
            }
            val geometry = if (int() != 0) {
                TextureUvGeometry(floatArray(), floatArray(), intArray(), intArray(), intArray())
            } else {
                null
            }
            TextureUvFile(
                inObject, flags[0], flags[1], flags[2], flags[3], flags[4], flags[5], seamAngle, islands, faces, generation, picked,
                placements, groups, distortion, geometry, floatArray(), floatArray(),
            )
        }
    }
}

/**
 * UVEditorCanvas::Islands: the unwrap in its own millimetres, two floats an
 * unwrapped vertex ([uvs]), with each vertex's place on the volume
 * ([positions], three floats) and island ([islands]); the triangles, three
 * vertices each, grouped by island; and the islands' outlines, two vertices an edge.
 */
class TextureUvGeometry(val uvs: FloatArray, val positions: FloatArray, val islands: IntArray, val triangles: IntArray, val edges: IntArray) {
    val vertexCount: Int get() = islands.size
}

/** The engine's little-endian files, read through one mapping. */
private class TextureFileReader(file: File) {
    private val data: ByteBuffer = RandomAccessFile(file, "r").use { access ->
        access.channel.map(FileChannel.MapMode.READ_ONLY, 0, access.length()).order(ByteOrder.LITTLE_ENDIAN)
    }

    fun magic(magic: ByteArray, version: Int) {
        val read = ByteArray(magic.size)
        data.get(read)
        if (!read.contentEquals(magic) || data.int != version) throw IOException("Not a texture file of version $version")
    }

    fun int(): Int = data.int

    fun long(): Long = data.long

    fun float(): Float = data.float

    fun floats(count: Int) = FloatArray(count) { data.float }

    fun string(): String {
        val bytes = ByteArray(data.int)
        data.get(bytes)
        return bytes.decodeToString()
    }

    fun floatArray(): FloatArray = FloatArray(data.int).also { data.asFloatBuffer().get(it); data.position(data.position() + it.size * Float.SIZE_BYTES) }

    fun intArray(): IntArray = IntArray(data.int).also { data.asIntBuffer().get(it); data.position(data.position() + it.size * Int.SIZE_BYTES) }

    /** A float array straight into a direct buffer, as a vertex array takes it. */
    fun floatBuffer(): FloatBuffer {
        val count = data.int
        val buffer = ByteBuffer.allocateDirect(count * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
        val slice = data.slice().order(ByteOrder.LITTLE_ENDIAN)
        slice.limit(count * Float.SIZE_BYTES)
        buffer.put(slice)
        buffer.flip()
        data.position(data.position() + count * Float.SIZE_BYTES)
        return buffer.asFloatBuffer()
    }
}

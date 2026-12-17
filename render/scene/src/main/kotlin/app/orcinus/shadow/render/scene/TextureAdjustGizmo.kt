package app.orcinus.shadow.render.scene

import app.orcinus.shadow.core.model.ColorRgba
import app.orcinus.shadow.core.model.Transform3
import app.orcinus.shadow.core.model.Vector3
import app.orcinus.shadow.render.scene.math.Affine3
import app.orcinus.shadow.render.scene.math.Line3
import app.orcinus.shadow.render.scene.math.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * GLGizmoTextureDisplacement's "Adjust placement" while it is on: the handle
 * of the active layer's texture, lying in the tangent plane of its paint
 * patch. [world] places the first model part (the copy's placement, times
 * the part's own); [plane] is adjust_plane_point() and [u], [v], [normal]
 * adjust_tangent_basis() and the patch's normal, all in that part's
 * coordinates; [handleHalf] is the panel's half size (bbox_size * 0.04 + 1).
 * The layer's [tileSize], [rotation] (degrees), [offsetU], [offsetV] and its
 * image's [aspect] say where the handle stands.
 */
data class TextureAdjustView(
    val world: Transform3,
    val plane: Vector3,
    val u: Vector3,
    val v: Vector3,
    val normal: Vector3,
    val handleHalf: Double,
    val tileSize: Double,
    val rotation: Double,
    val offsetU: Double,
    val offsetV: Double,
    val aspect: Double,
)

/**
 * The layer's placement as the handle leaves it: a finger dragging the panel
 * or an arrow moves the offset (on_mouse_adjust_texture()), two fingers
 * pinch the tile size and twist the rotation; [finished] once they let go.
 */
data class TextureAdjustTouch(
    val offsetU: Double,
    val offsetV: Double,
    val tileSize: Double,
    val rotation: Double,
    val finished: Boolean,
)

/** AdjustHandle: the pan panel, or an arrow that keeps the drag to one axis. */
internal enum class TextureAdjustHandle { PAN, AXIS_U, AXIS_V }

/**
 * A drag of the handle: what was grabbed, the offset and the anchor-relative
 * planar point under the finger when it started (m_adjust_drag_start_*),
 * and the placement it has made so far; [pinched] once two fingers scaled or
 * turned it, after which one finger left moves it no more.
 */
internal class TextureAdjustDrag(
    val handle: TextureAdjustHandle,
    val startOffsetU: Double,
    val startOffsetV: Double,
    val startPlanar: Pair<Double, Double>?,
    var touch: TextureAdjustTouch,
) {
    var moved = false
    var pinched = false
}

internal object TextureAdjustGizmo {
    /** The slider ranges of "Tile size" a pinch keeps to. */
    private const val MIN_TILE = 0.2
    private const val MAX_TILE = 200.0

    // render_adjust_texture_gizmo(): ColorRGBA::ORANGE(), and YELLOW() for what is dragged; the panel at 0.45 alpha.
    private val ORANGE = ColorRgba(0.923f, 0.504f, 0.264f, 1f)
    private val YELLOW = ColorRgba(1f, 1f, 0f, 1f)
    private const val PANEL_ALPHA = 0.45f

    fun world(view: TextureAdjustView) = Affine3(view.world.columns.toDoubleArray())

    private fun Vector3.vec3() = Vec3(x, y, z)

    /** arrow_length */
    private fun arrowLength(view: TextureAdjustView) = view.handleHalf * 2.2

    /**
     * adjust_handle_center(): the handle travels with the layer's offset - the
     * offset turned back into millimetres in the patch's plane (the non-square
     * v scaling undone first, then the rotation and the tile size), so it sits
     * on the anchor exactly when the offset is zero and follows a drag 1:1.
     */
    fun handleCenter(view: TextureAdjustView, offsetU: Double = view.offsetU, offsetV: Double = view.offsetV): Vec3 {
        val rad = view.rotation * PI / 180.0
        val cs = cos(rad)
        val sn = sin(rad)
        val ox = offsetU
        val oy = if (view.aspect > 0.0) offsetV / view.aspect else offsetV
        val unrotatedX = ox * cs + oy * sn
        val unrotatedY = -ox * sn + oy * cs
        val planarX = -unrotatedX * view.tileSize
        val planarY = -unrotatedY * view.tileSize
        return view.plane.vec3() + view.u.vec3() * planarX + view.v.vec3() * planarY
    }

    /**
     * ray_plane_hit() and project_planar(): where the ray meets the plane the
     * drag is measured against (fixed at the anchor, so the handle's own motion
     * cannot feed back into it), as a point of the patch's u and v axes; null
     * when it runs along the plane or meets it behind the eye.
     */
    fun planarAt(view: TextureAdjustView, ray: Line3): Pair<Double, Double>? {
        val toLocal = world(view).inverse()
        val origin = toLocal.transformPoint(ray.a)
        val direction = toLocal.transformPoint(ray.b) - origin
        val normal = view.normal.vec3()
        val denominator = direction.dot(normal)
        if (abs(denominator) < 1e-12) return null
        val t = (view.plane.vec3() - origin).dot(normal) / denominator
        if (t < 0.0) return null
        val hit = origin + direction * t
        return Pair(hit.dot(view.u.vec3()), hit.dot(view.v.vec3()))
    }

    /**
     * on_mouse_adjust_texture()'s LeftDown: an arrow within [tolerance] pixels
     * of its shaft first (their tips reach past the panel), then the panel's
     * loose circle; null off the handle. [project] places a world point on the
     * screen.
     */
    fun pick(view: TextureAdjustView, x: Double, y: Double, tolerance: Double, project: (Vec3) -> Pair<Double, Double>?): TextureAdjustHandle? {
        val world = world(view)
        val center = handleCenter(view)
        val centerScreen = project(world.transformPoint(center)) ?: return null
        val uTip = project(world.transformPoint(center + view.u.vec3() * arrowLength(view)))
        val vTip = project(world.transformPoint(center + view.v.vec3() * arrowLength(view)))
        val corner = project(world.transformPoint(center + (view.u.vec3() + view.v.vec3()) * view.handleHalf))
        val toU = uTip?.let { distanceToSegment(x, y, centerScreen, it) } ?: Double.MAX_VALUE
        val toV = vTip?.let { distanceToSegment(x, y, centerScreen, it) } ?: Double.MAX_VALUE
        val panelRadius = corner?.let { hypot(it.first - centerScreen.first, it.second - centerScreen.second) } ?: 0.0
        val toPanel = hypot(x - centerScreen.first, y - centerScreen.second)
        return when {
            toU <= tolerance && toU <= toV -> TextureAdjustHandle.AXIS_U
            toV <= tolerance -> TextureAdjustHandle.AXIS_V
            // A fingertip takes the panel from as far as it takes a grabber.
            toPanel <= maxOf(panelRadius, tolerance) -> TextureAdjustHandle.PAN
            else -> null
        }
    }

    /**
     * on_mouse_adjust_texture()'s Dragging: the planar delta from where the
     * drag started, kept to one axis by an arrow, through the tile size and
     * the rotation and the v scaling apply_uv_transform() applies, taken off
     * the offset the drag started from.
     */
    fun offsetFor(view: TextureAdjustView, drag: TextureAdjustDrag, planar: Pair<Double, Double>): Pair<Double, Double> {
        val start = drag.startPlanar ?: return Pair(drag.startOffsetU, drag.startOffsetV)
        var dx = planar.first - start.first
        var dy = planar.second - start.second
        when (drag.handle) {
            TextureAdjustHandle.AXIS_U -> dy = 0.0
            TextureAdjustHandle.AXIS_V -> dx = 0.0
            TextureAdjustHandle.PAN -> Unit
        }
        val scale = if (view.tileSize > 1e-6) 1.0 / view.tileSize else 1.0
        val sx = dx * scale
        val sy = dy * scale
        val rad = view.rotation * PI / 180.0
        val cs = cos(rad)
        val sn = sin(rad)
        val rotatedX = sx * cs - sy * sn
        val rotatedY = (sx * sn + sy * cs) * view.aspect
        return Pair(drag.startOffsetU - rotatedX, drag.startOffsetV - rotatedY)
    }

    /**
     * Two fingers on the handle: spreading them by [factor] scales the tile
     * as "Tile size" does, within its range, and turning them by [turn]
     * radians on the screen turns the texture with them, as "Rotation" does -
     * a larger rotation turns the pattern the other way on the screen.
     */
    fun pinched(touch: TextureAdjustTouch, factor: Double, turn: Double): TextureAdjustTouch {
        val tile = (touch.tileSize * factor).coerceIn(MIN_TILE, MAX_TILE)
        var rotation = (touch.rotation - turn * 180.0 / PI) % 360.0
        if (rotation < 0.0) rotation += 360.0
        return touch.copy(tileSize = tile, rotation = rotation)
    }

    /**
     * render_adjust_texture_gizmo(): the pan panel, a square in the patch's
     * tangent plane, and the U and V arrows along its axes, drawn over the
     * model, what is dragged in yellow.
     */
    fun frame(view: TextureAdjustView, dragged: TextureAdjustHandle?, pixelScale: Float): GizmoFrame {
        val world = world(view)
        val center = handleCenter(view)
        val u = view.u.vec3()
        val v = view.v.vec3()
        val half = view.handleHalf
        val corners = listOf(-1.0 to -1.0, 1.0 to -1.0, 1.0 to 1.0, -1.0 to 1.0).map { (a, b) -> center + u * (a * half) + v * (b * half) }
        // The panel from both sides: the patch's u, v and normal need not be right-handed.
        val panel = FloatArray(36).also { triangles ->
            var at = 0
            for (index in intArrayOf(0, 1, 2, 0, 2, 3, 0, 2, 1, 0, 3, 2)) {
                val point = corners[index]
                triangles[at++] = point.x.toFloat()
                triangles[at++] = point.y.toFloat()
                triangles[at++] = point.z.toFloat()
            }
        }
        val panelColor = (if (dragged == TextureAdjustHandle.PAN) YELLOW else ORANGE).copy(alpha = PANEL_ALPHA)
        val length = arrowLength(view)
        fun arrow(axis: Vec3, other: Vec3, active: Boolean): GizmoLines {
            // A shaft along local +X and a small V-shaped head: (0,0)-(1,0), (1,0)-(0.82,±0.08).
            val points = listOf(
                Vec3(0.0, 0.0, 0.0) to Vec3(1.0, 0.0, 0.0),
                Vec3(1.0, 0.0, 0.0) to Vec3(0.82, 0.08, 0.0),
                Vec3(1.0, 0.0, 0.0) to Vec3(0.82, -0.08, 0.0),
            )
            val segments = FloatArray(points.size * 6)
            var at = 0
            for ((a, b) in points) {
                for (p in listOf(a, b)) {
                    val local = center + axis * (p.x * length) + other * (p.y * length)
                    val placed = world.transformPoint(local)
                    segments[at++] = placed.x.toFloat()
                    segments[at++] = placed.y.toFloat()
                    segments[at++] = placed.z.toFloat()
                }
            }
            return GizmoLines(segments, if (active) YELLOW else ORANGE, 2f * pixelScale)
        }
        return GizmoFrame(
            lines = listOf(
                arrow(u, v, dragged == TextureAdjustHandle.AXIS_U),
                arrow(v, u, dragged == TextureAdjustHandle.AXIS_V),
            ),
            grabbers = emptyList(),
            faces = listOf(GizmoFace(panel, panelColor)),
            facesWorld = world,
        )
    }

    /** Point-to-segment distance on the screen, for the arrow shafts. */
    private fun distanceToSegment(x: Double, y: Double, a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
        val abx = b.first - a.first
        val aby = b.second - a.second
        val length2 = abx * abx + aby * aby
        val t = if (length2 > 1e-9) (((x - a.first) * abx + (y - a.second) * aby) / length2).coerceIn(0.0, 1.0) else 0.0
        return hypot(x - (a.first + abx * t), y - (a.second + aby * t))
    }
}

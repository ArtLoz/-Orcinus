package app.orcinus.shadow.render.scene

import app.orcinus.shadow.core.model.ColorRgba
import app.orcinus.shadow.core.model.ImexCarriage
import app.orcinus.shadow.render.scene.math.Affine3
import app.orcinus.shadow.render.scene.math.Box3
import app.orcinus.shadow.render.scene.math.Vec3
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * render_markers()' place of a secondary carriage for the primary's [primary]
 * position on the plate standing at [origin]: a tracked axis translates the
 * primary by the gap between the two zone centres (pos + term), a mirrored
 * one reflects it about their midpoint (term - pos). The plan's terms are of
 * the plate at the origin, where a mirrored term is the sum of two zone
 * centres, so another plate adds twice its origin to it.
 */
internal fun ImexCarriage.positionFrom(primary: Vec3, origin: Vec3): Vec3 {
    val x = if (mirrorX) xTerm + 2.0 * origin.x - primary.x else primary.x + xTerm
    val y = if (mirrorY) yTerm + 2.0 * origin.y - primary.y else primary.y + yTerm
    return Vec3(x, y, primary.z)
}

/**
 * The ghosts of the current plate as the renderer draws them
 * (PartPlate::m_imex_ghost_volumes): the secondary heads, and the copies of
 * the plate by their index in the scene.
 */
internal class SceneImexGhosts(val heads: List<SceneImexGhostHead>, val copies: Set<Int>) {
    /** The volumes calc_imex_ghosts() merges into a copy's ghost: its model parts, not the paint over them. */
    fun ghosts(volume: SceneObject): Boolean =
        volume.index in copies && volume.index != WIPE_TOWER_INDEX && !volume.modifier && !volume.overlay && !volume.hidden
}

/** A secondary head's ghosts: imex_head_transform() on the plate at the origin, and their colour. */
internal class SceneImexGhostHead(val head: Int, private val transform: Affine3, val color: ColorRgba) {
    /**
     * update_imex_ghost_transforms(): the ghost of a volume standing at
     * [world] (the live transformation a drag gives it), on the plate at
     * [origin]: the head's transformation, moved to that plate, before the
     * volume's own.
     */
    fun world(origin: Vec3, world: Affine3): Affine3 = Affine3().translated(origin) * transform * Affine3().translated(-origin) * world
}

/**
 * GLCanvas3D::_picking_pass_imex_ghosts()' ray_hits_bbox(): the standard slab
 * test of the ray from [origin] along [direction] against [box]; a hit has its
 * nearest entry before its farthest exit, and the exit in front of the origin.
 */
internal fun rayHitsBox(origin: Vec3, direction: Vec3, box: Box3): Boolean {
    var near = Double.NEGATIVE_INFINITY
    var far = Double.POSITIVE_INFINITY
    val o = doubleArrayOf(origin.x, origin.y, origin.z)
    val d = doubleArrayOf(direction.x, direction.y, direction.z)
    val low = doubleArrayOf(box.min.x, box.min.y, box.min.z)
    val high = doubleArrayOf(box.max.x, box.max.y, box.max.z)
    for (i in 0 until 3) {
        if (abs(d[i]) < 1e-12) {
            if (o[i] < low[i] || o[i] > high[i]) return false
        } else {
            var t1 = (low[i] - o[i]) / d[i]
            var t2 = (high[i] - o[i]) / d[i]
            if (t1 > t2) t1 = t2.also { t2 = t1 }
            near = max(near, t1)
            far = min(far, t2)
            if (near > far) return false
        }
    }
    return far >= 0.0
}

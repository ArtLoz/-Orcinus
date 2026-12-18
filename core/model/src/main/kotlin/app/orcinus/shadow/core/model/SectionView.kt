package app.orcinus.shadow.core.model

import kotlin.math.sqrt

/**
 * GLCanvas3D::SectionView of OrcaSlicer 2.5: the canvas-wide section, which
 * the Prepare and Preview pages share and the assembly view keeps one of its
 * own. [ratio] is how far the plane has swept through the objects' bounding
 * sphere from the camera's side (0 off, 1 the far side), [lastRatio] the
 * ratio it had before it was switched off, and [normal] the plane's normal,
 * null until it is first aimed. The camera is the 3D view's, so aiming asks
 * the view for its direction: [aims] counts "Set viewing angle".
 */
data class SectionView(
    val ratio: Double = 0.0,
    val lastRatio: Double = 0.0,
    val normal: Vector3? = null,
    val aims: Int = 0,
) {
    /** is_section_view_active(). */
    val active: Boolean get() = ratio > 0.0

    /**
     * set_section_view_ratio(): clamped to 0..1; switched off, it keeps the
     * ratio it had. Only the first cut faces the camera (a null [normal],
     * which the view then aims); later ones keep their angle.
     */
    fun withRatio(value: Double): SectionView {
        val clamped = value.coerceIn(0.0, 1.0)
        if (clamped == ratio) return this
        return copy(ratio = clamped, lastRatio = if (clamped == 0.0) ratio else lastRatio)
    }

    /** toggle_section_view(): off, or back at the ratio it had, else halfway. */
    fun toggled(): SectionView = withRatio(if (active) 0.0 else if (lastRatio > 0.0) lastRatio else 0.5)

    /** align_section_view_to_camera(): the view aims the plane along the camera's direction anew. */
    fun aimedAgain(): SectionView = copy(aims = aims + 1)

    /**
     * _get_section_view_plane(): the plane sweeping the sphere about [center]
     * of [radius] from the camera's side (0) to the far side (1), as
     * ObjectClipper does; null while it clips nothing.
     */
    fun plane(center: Vector3, radius: Double): ClippingPlane? {
        val normal = normal?.takeIf { active && radius > 0.0 } ?: return null
        val dot = normal.x * center.x + normal.y * center.y + normal.z * center.z
        return ClippingPlane(normal, dot + radius - 2.0 * radius * ratio)
    }
}

/**
 * volumes_bounding_box(true): the box of the copies on the current plate, as
 * its centre and the radius of its sphere; null on an empty plate.
 */
fun PlateState.sectionViewSphere(): Pair<Vector3, Double>? {
    val boxes = copies().filter { plateOf(it) == currentPlate }.map { copy ->
        val size = copy.inspection.dimensions
        val center = copy.inspection.boxCenter
        Vector3(center.x - size.widthMillimeters / 2, center.y - size.depthMillimeters / 2, center.z - size.heightMillimeters / 2) to
            Vector3(center.x + size.widthMillimeters / 2, center.y + size.depthMillimeters / 2, center.z + size.heightMillimeters / 2)
    }
    if (boxes.isEmpty()) return null
    val min = Vector3(boxes.minOf { it.first.x }, boxes.minOf { it.first.y }, boxes.minOf { it.first.z })
    val max = Vector3(boxes.maxOf { it.second.x }, boxes.maxOf { it.second.y }, boxes.maxOf { it.second.z })
    val center = Vector3((min.x + max.x) / 2, (min.y + max.y) / 2, (min.z + max.z) / 2)
    val dx = max.x - min.x
    val dy = max.y - min.y
    val dz = max.z - min.z
    return center to 0.5 * sqrt(dx * dx + dy * dy + dz * dz)
}

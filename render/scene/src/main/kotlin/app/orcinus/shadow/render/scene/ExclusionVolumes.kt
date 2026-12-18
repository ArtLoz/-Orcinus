package app.orcinus.shadow.render.scene

import app.orcinus.shadow.core.model.ColorRgba
import app.orcinus.shadow.core.model.ExclusionVolume
import app.orcinus.shadow.core.model.Vector3

/**
 * What the plates show of the printer's toolhead collision volumes beside
 * their geometry (PartPlate::render_exclusion_volume_previews() and
 * PartPlateList::render_exclusion_volume_intersections()): the height every
 * plate's prisms rise to, by the plate's index
 * (max_broad_phase_intersecting_object_height(), 0 for none); whether every
 * volume shows at its full height instead (the View menu's "Show all
 * collision volumes"); the colour of every extruder's border; and the parts of
 * the copies inside the volumes as triangles in the scene's coordinates, which
 * the 3D view draws red after the opaque volumes.
 */
data class PlateExclusion(
    val heights: List<Double> = emptyList(),
    val showAll: Boolean = false,
    val colors: List<ColorRgba> = emptyList(),
    val intersections: List<Vector3> = emptyList(),
)

internal object ExclusionPrisms {
    /** libslic3r.h EPSILON, which the prisms' heights are compared with. */
    private const val EPSILON = 1e-4

    /**
     * init_exclusion_volume_prism_model() of the active prisms
     * (update_exclusion_volume_preview_models()): every volume from its base
     * up to its top, or up to [height] when it is not null and lower, the
     * quads of its sides and the triangles of its cap, x, y, z per vertex;
     * a volume left without height is left out.
     */
    fun triangles(volumes: List<ExclusionVolume>, height: Double?): FloatArray {
        val out = ArrayList<Float>()
        for (volume in volumes) {
            val zMin = volume.zMin
            val zMax = if (height == null) volume.zMax else minOf(volume.zMax, height)
            if (zMax <= zMin + EPSILON || volume.outline.size < 3) continue
            val bottom = zMin.toFloat()
            val top = zMax.toFloat()
            for (i in volume.outline.indices) {
                val p0 = volume.outline[i]
                val p1 = volume.outline[(i + 1) % volume.outline.size]
                val corners = listOf(
                    Triple(p0.x.toFloat(), p0.y.toFloat(), bottom),
                    Triple(p1.x.toFloat(), p1.y.toFloat(), bottom),
                    Triple(p1.x.toFloat(), p1.y.toFloat(), top),
                    Triple(p0.x.toFloat(), p0.y.toFloat(), top),
                )
                for (corner in intArrayOf(0, 1, 2, 0, 2, 3)) {
                    out += corners[corner].first
                    out += corners[corner].second
                    out += corners[corner].third
                }
            }
            for (point in volume.cap) {
                out += point.x.toFloat()
                out += point.y.toFloat()
                out += top
            }
        }
        return out.toFloatArray()
    }
}

package app.orcinus.shadow.core.model

/**
 * A toolhead collision volume of the printer (bed_exclude_volumes,
 * extruder_bed_exclude_volumes) as PartPlate::update_exclusion_volume_preview_models()
 * draws it on a plate, from the plate's origin: the [extruder] it belongs to,
 * its height range ([zMin] is 0 for a volume without one), its footprint's
 * [outline] (counter-clockwise) and [cap] (its triangles, the floor of a
 * volume from the bed and the top of its prism), the 1.6 mm border [ribbon]
 * of a volume above the bed, and the 0.55 mm [ownerBorder] drawn in its
 * extruder's colour while the nozzles own their volumes (triangles, empty for
 * none).
 */
data class ExclusionVolume(
    val extruder: Int,
    val zMin: Double,
    val zMax: Double,
    val outline: List<Point2>,
    val cap: List<Point2>,
    val ribbon: List<Point2> = emptyList(),
    val ownerBorder: List<Point2> = emptyList(),
) {
    /**
     * A volume without a height range or standing on the bed lies on it as a
     * floor (!has_z_range || z_min <= EPSILON); one above it shows a ribbon.
     */
    val floor: Boolean get() = zMin <= EPSILON

    private companion object {
        // libslic3r.h EPSILON
        const val EPSILON = 1e-4
    }
}

/**
 * The volumes from the arrays the engine and the service pass them in: each
 * one's extruder, its z range (two values) and four corner counts (outline,
 * cap, ribbon and owner border), with every corner one after another in
 * [points].
 */
fun exclusionVolumesOf(extruders: IntArray, ranges: DoubleArray, counts: IntArray, points: List<Point2>): List<ExclusionVolume> {
    var at = 0
    fun take(count: Int): List<Point2> {
        val from = at.coerceAtMost(points.size)
        at += count
        return points.subList(from, at.coerceAtMost(points.size)).toList()
    }
    return extruders.indices.map { index ->
        ExclusionVolume(
            extruder = extruders[index],
            zMin = ranges[index * 2],
            zMax = ranges[index * 2 + 1],
            outline = take(counts[index * 4]),
            cap = take(counts[index * 4 + 1]),
            ribbon = take(counts[index * 4 + 2]),
            ownerBorder = take(counts[index * 4 + 3]),
        )
    }
}

/** The four corner counts of every volume, as [exclusionVolumesOf] reads them. */
fun List<ExclusionVolume>.cornerCounts(): IntArray =
    flatMap { listOf(it.outline.size, it.cap.size, it.ribbon.size, it.ownerBorder.size) }.toIntArray()

/** The corners of every volume, one after another, as [exclusionVolumesOf] reads them. */
fun List<ExclusionVolume>.corners(): List<Point2> = flatMap { it.outline + it.cap + it.ribbon + it.ownerBorder }

/** Colours of r, g, b, a one after another. */
fun colorsOf(values: FloatArray): List<ColorRgba> = List(values.size / 4) { ColorRgba(values[it * 4], values[it * 4 + 1], values[it * 4 + 2], values[it * 4 + 3]) }

/** ... and back. */
fun List<ColorRgba>.toComponents(): FloatArray = flatMap { listOf(it.red, it.green, it.blue, it.alpha) }.toFloatArray()

/**
 * A copy of the plate by its object's index among the objects validated and
 * its own among the object's copies.
 */
data class CopyIndex(val objectIndex: Int, val instanceIndex: Int)

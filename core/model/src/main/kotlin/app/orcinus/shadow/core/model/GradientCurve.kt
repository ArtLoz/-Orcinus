package app.orcinus.shadow.core.model

import kotlin.math.sqrt

/**
 * The custom gradient curve of a two-colour mixed filament: the first
 * component's share over the height, through [GradientPoint]s sorted by x.
 * The sampler is FilamentMixer's (sample_gradient_curve(), which slicing and
 * the engine's preview use), so the editor draws what prints; the edits are
 * GradientCurveEditor's of OrcaSlicer 2.5.
 */
object GradientCurve {
    /** kGradientMinRatio and kGradientMaxRatio: no component ever reaches 0 % or 100 %. */
    const val MIN_RATIO = 0.1
    const val MAX_RATIO = 0.9

    private fun clampY(value: Double) = value.coerceIn(MIN_RATIO, MAX_RATIO)

    /** reset_to_linear(): a straight line from [y0] at the bottom to [y1] at the top, tangents cleared. */
    fun linear(y0: Double, y1: Double): List<GradientPoint> = listOf(GradientPoint(0.0, clampY(y0)), GradientPoint(1.0, clampY(y1)))

    /**
     * The curve MixedFilamentDialog's editor opens on: the mix's own, or the
     * straight line of [direction] (0 from 90 % down to 10 %, 1 the other way).
     */
    fun of(points: List<GradientPoint>, direction: Int): List<GradientPoint> =
        if (points.isNotEmpty()) normalized(points) else if (direction == 0) linear(0.9, 0.1) else linear(0.1, 0.9)

    /**
     * normalize_points(): x in [0, 1] and y in the blend band, sorted by x, the
     * ends at x 0 and 1; a single point gets a second one at its height.
     */
    fun normalized(points: List<GradientPoint>): List<GradientPoint> {
        if (points.isEmpty()) return linear(MIN_RATIO, MAX_RATIO)
        val sorted = points.map { it.copy(x = it.x.coerceIn(0.0, 1.0), y = clampY(it.y)) }.sortedBy { it.x }.toMutableList()
        if (sorted.size < 2) sorted += GradientPoint(1.0, sorted.first().y)
        sorted[0] = sorted.first().copy(x = 0.0)
        sorted[sorted.lastIndex] = sorted.last().copy(x = 1.0)
        return sorted
    }

    /**
     * reverse(): the curve mirrored top to bottom; the tangents of a bent
     * segment change sign with it, the derived ones stay derived.
     */
    fun reversed(points: List<GradientPoint>): List<GradientPoint> = points.map { point ->
        point.copy(
            y = 1.0 - point.y,
            tangentIn = if (point.tangentIn.isFinite()) -point.tangentIn else point.tangentIn,
            tangentOut = if (point.tangentOut.isFinite()) -point.tangentOut else point.tangentOut,
        )
    }

    /**
     * compute_pchip_default_tangents(): Fritsch-Carlson PCHIP tangents, which
     * never overshoot the anchors around them.
     */
    fun pchipTangents(points: List<GradientPoint>): DoubleArray {
        val n = points.size
        val m = DoubleArray(n)
        if (n < 2) return m
        val d = DoubleArray(n - 1) { i -> (points[i + 1].y - points[i].y) / maxOf(1e-12, points[i + 1].x - points[i].x) }
        m[0] = d[0]
        m[n - 1] = d[n - 2]
        for (i in 1 until n - 1) m[i] = 0.5 * (d[i - 1] + d[i])
        for (i in 0 until n - 1) {
            if (d[i] == 0.0) {
                m[i] = 0.0
                m[i + 1] = 0.0
                continue
            }
            val a = m[i] / d[i]
            val b = m[i + 1] / d[i]
            val s = a * a + b * b
            if (s > 9.0) {
                val tau = 3.0 / sqrt(s)
                m[i] = tau * a * d[i]
                m[i + 1] = tau * b * d[i]
            }
        }
        return m
    }

    /**
     * sample_gradient_curve(): the first component's share at height [t], a
     * cubic Hermite between the anchors with PCHIP tangents unless a point
     * has its own; 0.5 for fewer than two points.
     */
    fun sample(points: List<GradientPoint>, t: Double): Double {
        if (points.size < 2) return 0.5
        if (t <= points.first().x) return points.first().y
        if (t >= points.last().x) return points.last().y
        val defaults = pchipTangents(points)
        for (i in 1 until points.size) {
            val x0 = points[i - 1].x
            val x1 = points[i].x
            if (t > x1) continue
            val y0 = points[i - 1].y
            val y1 = points[i].y
            val h = maxOf(1e-12, x1 - x0)
            val left = if (points[i - 1].tangentOut.isFinite()) points[i - 1].tangentOut else defaults[i - 1]
            val right = if (points[i].tangentIn.isFinite()) points[i].tangentIn else defaults[i]
            val u = (t - x0) / h
            val u2 = u * u
            val u3 = u2 * u
            val h00 = 2.0 * u3 - 3.0 * u2 + 1.0
            val h10 = u3 - 2.0 * u2 + u
            val h01 = -2.0 * u3 + 3.0 * u2
            val h11 = u3 - u2
            return clampY(h00 * y0 + h10 * h * left + h01 * y1 + h11 * h * right)
        }
        return points.last().y
    }

    /**
     * on_left_down() on the curve's line between the anchors at [segment] and
     * after it: a new anchor at height [x] on the curve as it runs, whose
     * index the drag then moves; null at the ends, where none goes.
     */
    fun inserted(points: List<GradientPoint>, segment: Int, x: Double): Pair<List<GradientPoint>, Int>? {
        if (x <= 0.0 || x >= 1.0 || segment < 0 || segment + 1 >= points.size) return null
        val at = segment + 1
        return points.toMutableList().apply { add(at, GradientPoint(x, sample(points, x))) } to at
    }

    /** The segment (its left anchor) that covers height [x], as hit_test_curve() finds it. */
    fun segmentAt(points: List<GradientPoint>, x: Double): Int {
        for (i in 1 until points.size) if (x <= points[i].x) return i - 1
        return points.size - 2
    }

    /**
     * on_left_down() on an anchor: its bent tangents go, so the curve around
     * it takes its derived shape again.
     */
    fun straightened(points: List<GradientPoint>, index: Int): List<GradientPoint> =
        points.mapIndexed { i, point -> if (i == index) point.copy(tangentIn = Double.NaN, tangentOut = Double.NaN) else point }

    /**
     * on_motion() of a dragged anchor to height [x] and share [y] of the
     * curve's first component: the ends keep their height, the others stay
     * between their neighbours; the share stays in the blend band.
     */
    fun moved(points: List<GradientPoint>, index: Int, x: Double, y: Double): List<GradientPoint> {
        if (index !in points.indices) return points
        val interior = index > 0 && index < points.lastIndex
        val eps = 1e-4
        val nx = if (interior) x.coerceIn(points[index - 1].x + eps, points[index + 1].x - eps) else points[index].x
        return points.mapIndexed { i, point -> if (i == index) point.copy(x = nx, y = clampY(y)) else point }
    }

    /** on_right_down() on an inner anchor: it goes; the ends stay. */
    fun removed(points: List<GradientPoint>, index: Int): List<GradientPoint> =
        if (index > 0 && index < points.lastIndex) points.filterIndexed { i, _ -> i != index } else points

    /** to_stored_y() and to_visual_y(): the second component's curve is the first's upside down. */
    fun visual(curve: Int, storedY: Double): Double = if (curve == 0) storedY else 1.0 - storedY
}

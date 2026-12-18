package app.orcinus.shadow.feature.sidebar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.GradientCurve
import app.orcinus.shadow.core.model.GradientPoint
import app.orcinus.shadow.core.ui.orca.orcaString
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * GradientCurveEditor of OrcaSlicer 2.5: the first component's share over the
 * model's height ([curve], whose y is that share) and the second's, the
 * mirror of it, on a 10 % grid with the blend band's limits dashed. The
 * selected curve is drawn thick with its anchors, which a finger drags; a
 * touch on its line puts an anchor there and drags it; a touch on the other
 * curve selects that one; a long press on an inner anchor removes it, as the
 * desktop's right click does. [onChange] gets the curve whenever the desktop
 * editor raises wxEVT_GRADIENT_CURVE_CHANGED: an anchor added, straightened,
 * removed, or released after a drag.
 */
@Composable
internal fun GradientCurveEditor(
    curve: List<GradientPoint>,
    colorLow: Color,
    colorHigh: Color,
    onChange: (List<GradientPoint>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OrcaTheme.colors
    // The curve as the finger edits it; a curve from outside (a turned direction) replaces it.
    var points by remember { mutableStateOf(curve) }
    var emitted by remember { mutableStateOf(curve) }
    LaunchedEffect(curve) {
        if (curve != emitted) {
            points = curve
            emitted = curve
        }
    }
    var selected by remember { mutableIntStateOf(0) }
    val onChanged by rememberUpdatedState(onChange)
    val change = { changed: List<GradientPoint> ->
        emitted = changed
        onChanged(changed)
    }
    val measurer = rememberTextMeasurer()
    val yTitle = orcaString("Material Ratio")
    val xTitle = orcaString("Model Height")
    val labelStyle = TextStyle(color = colors.textSide, fontSize = 11.sp)
    val strongStyle = TextStyle(color = colors.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    val background = colors.window
    val grid = colors.border
    val axis = colors.textSide
    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(260f / 200f)
            .pointerInput(Unit) {
                val anchorRadius = 18.dp.toPx()
                val curveRadius = 14.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val rect = plotRect(size)
                    // 1) An anchor of the selected curve: its bent tangents go, and it follows the finger.
                    var index = hitAnchor(points, selected, rect, down.position, anchorRadius)
                    if (index >= 0) {
                        val anchor = points[index]
                        down.consume()
                        points = GradientCurve.straightened(points, index)
                        if (anchor.tangentIn.isFinite() || anchor.tangentOut.isFinite()) change(points)
                        // on_right_down(): a long press on an inner anchor without moving removes it.
                        // null: held still; true: let go; false: moved off, which drags it.
                        val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            var released = false
                            while (true) {
                                val pointer = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                if (pointer == null || !pointer.pressed) {
                                    released = true
                                    break
                                }
                                if ((pointer.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                            }
                            released
                        }
                        if (held == null) {
                            if (index > 0 && index < points.lastIndex) {
                                points = GradientCurve.removed(points, index)
                                change(points)
                            }
                            do {
                                val event = awaitPointerEvent()
                            } while (event.changes.any { it.pressed })
                            return@awaitEachGesture
                        }
                        if (held == true) return@awaitEachGesture
                    } else {
                        // 2) The line of a curve.
                        val hit = hitCurve(points, selected, rect, down.position, curveRadius) ?: return@awaitEachGesture
                        down.consume()
                        // 3) The other curve becomes the selected one.
                        if (hit.first != selected) {
                            selected = hit.first
                            return@awaitEachGesture
                        }
                        // 4) An anchor on the selected curve where it runs, dragged from there on.
                        val x = pxToData(rect, down.position).x.toDouble()
                        val inserted = GradientCurve.inserted(points, hit.second, x) ?: return@awaitEachGesture
                        points = inserted.first
                        index = inserted.second
                        change(points)
                    }
                    // on_motion() and on_left_up(): the drag, and its curve once released.
                    var moved = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!pointer.pressed) break
                        if (pointer.positionChange() != Offset.Zero) {
                            val at = pxToData(rect, pointer.position)
                            points = GradientCurve.moved(points, index, at.x.toDouble(), GradientCurve.visual(selected, at.y.toDouble()))
                            moved = true
                            pointer.consume()
                        }
                    }
                    if (moved) change(points)
                }
            },
    ) {
        val rect = plotRect(IntSize(size.width.roundToInt(), size.height.roundToInt()))
        // draw_mixed_gradient_plot(): the 10 x 10 grid.
        for (i in 0..GRID_DIVISIONS) {
            val x = rect.left + rect.width * i / GRID_DIVISIONS
            val y = rect.top + rect.height * i / GRID_DIVISIONS
            drawLine(grid, Offset(x, rect.top), Offset(x, rect.bottom), strokeWidth = 1f)
            drawLine(grid, Offset(rect.left, y), Offset(rect.right, y), strokeWidth = 1f)
        }
        val yTitleLayout = measurer.measure(yTitle, labelStyle)
        val xTitleLayout = measurer.measure(xTitle, labelStyle)
        val percent = measurer.measure("100%", strongStyle)
        val arrowHalf = 5.dp.toPx()
        val arrowLen = 10.dp.toPx()
        val axisStroke = 2f
        // The y axis up to its title, with its arrow.
        val yTitleY = max(0f, rect.top - yTitleLayout.size.height - 1.dp.toPx() - percent.size.height - 2.dp.toPx())
        drawLine(axis, Offset(rect.left, yTitleY + arrowLen), Offset(rect.left, rect.bottom), strokeWidth = axisStroke)
        drawPath(triangle(Offset(rect.left, yTitleY), Offset(rect.left - arrowHalf, yTitleY + arrowLen), Offset(rect.left + arrowHalf, yTitleY + arrowLen)), axis)
        // The x axis, its arrow kept clear of its title.
        val xAxisY = rect.bottom
        val arrowMax = size.width - xTitleLayout.size.width - 4.dp.toPx() - 6.dp.toPx() - arrowLen
        val arrowTail = max(rect.right + arrowLen, min(rect.right + 10.dp.toPx(), arrowMax))
        val arrowTip = arrowTail + arrowLen
        drawLine(axis, Offset(rect.left, xAxisY), Offset(arrowTail, xAxisY), strokeWidth = axisStroke)
        drawPath(triangle(Offset(arrowTip, xAxisY), Offset(arrowTail, xAxisY - arrowHalf), Offset(arrowTail, xAxisY + arrowHalf)), axis)
        // "Material Ratio" with "100%" under it, "100%" at the end of the x axis, then "Model Height".
        val labelLeft = rect.left + 10.dp.toPx()
        drawText(yTitleLayout, topLeft = Offset(labelLeft, yTitleY))
        drawText(percent, topLeft = Offset(labelLeft, yTitleY + yTitleLayout.size.height + 1.dp.toPx()))
        drawText(percent, topLeft = Offset(rect.right - percent.size.width, xAxisY))
        drawText(xTitleLayout, topLeft = Offset(arrowTip + 4.dp.toPx(), xAxisY - xTitleLayout.size.height / 2f))
        // The blend band's limits, kGradientMinRatio and kGradientMaxRatio.
        val dash = if (background.luminance() > 0.5f) Color(38, 46, 48) else Color.White
        for (ratio in listOf(GradientCurve.MIN_RATIO, 1.0 - GradientCurve.MIN_RATIO)) {
            val y = rect.top + floor((1.0 - ratio) * rect.height + 1e-6).toFloat()
            dashedLine(dash, Offset(rect.left, y), Offset(rect.right, y))
        }
        // The other curve first, the selected one over it, outlined when it is near the background's colour.
        for (curveIndex in listOf(1 - selected, selected)) {
            val base = if (curveIndex == 0) colorLow else colorHigh
            // A transparent filament would be invisible.
            val color = if (base.alpha == 0f) base.copy(alpha = 150f / 255f) else base
            val stroke = (if (curveIndex == selected) STROKE_SELECTED else STROKE_UNSELECTED).dp.toPx()
            val path = curvePath(points, curveIndex, rect)
            if (distance(color, background) < BACKGROUND_SIMILAR) {
                drawPath(path, axis.copy(alpha = 0.5f), style = Stroke(width = stroke + OUTLINE_EXTRA.dp.toPx(), cap = StrokeCap.Round))
            }
            drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
        }
        // The selected curve's anchors.
        val radius = POINT_RADIUS.dp.toPx()
        for (point in points) {
            val center = dataToPx(rect, point.x, GradientCurve.visual(selected, point.y))
            drawCircle(Color.White, radius, center)
            drawCircle(axis, radius, center, style = Stroke(width = 1.dp.toPx()))
        }
    }
}

/** mixed_gradient_plot_rect(): the square plot, its right and bottom margins holding the axes' arrows and titles. */
private fun plotRect(size: IntSize): Rect {
    val x = size.width * PLOT_LEFT
    val y = size.height * PLOT_TOP
    val side = max(1f, min(size.width * PLOT_RIGHT - x, size.height * PLOT_BOTTOM - y))
    return Rect(x, y, x + side, y + side)
}

/** data_to_px_f(): y up. */
private fun dataToPx(rect: Rect, x: Double, y: Double) = Offset((rect.left + x * rect.width).toFloat(), (rect.top + (1.0 - y) * rect.height).toFloat())

/** px_to_data(), clamped into the plot. */
private fun pxToData(rect: Rect, position: Offset) = Offset(
    ((position.x - rect.left) / max(1f, rect.width)).coerceIn(0f, 1f),
    (1f - (position.y - rect.top) / max(1f, rect.height)).coerceIn(0f, 1f),
)

private fun samples(rect: Rect) = max(128, (rect.width * 2).roundToInt())

/** The curve as on_paint() draws it: the selected component's share, sampled across the plot. */
private fun curvePath(points: List<GradientPoint>, curve: Int, rect: Rect): Path {
    val path = Path()
    if (points.size < 2) return path
    val count = samples(rect)
    for (s in 0..count) {
        val x = s.toDouble() / count
        val p = dataToPx(rect, x, GradientCurve.visual(curve, GradientCurve.sample(points, x)))
        if (s == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    return path
}

/** hit_test(): the anchor of the selected curve nearest the touch within [radius], -1 for none. */
private fun hitAnchor(points: List<GradientPoint>, selected: Int, rect: Rect, at: Offset, radius: Float): Int {
    var best = -1
    var bestDistance = radius
    points.forEachIndexed { index, point ->
        val distance = (dataToPx(rect, point.x, GradientCurve.visual(selected, point.y)) - at).getDistance()
        if (distance <= bestDistance) {
            best = index
            bestDistance = distance
        }
    }
    return best
}

/**
 * hit_test_curve(): the curve whose line passes within [radius] of the
 * touch, the selected one first, with the segment that covers its height.
 */
private fun hitCurve(points: List<GradientPoint>, selected: Int, rect: Rect, at: Offset, radius: Float): Pair<Int, Int>? {
    if (points.size < 2) return null
    fun hits(curve: Int): Boolean {
        val count = samples(rect)
        var previous = Offset.Zero
        for (s in 0..count) {
            val x = s.toDouble() / count
            val current = dataToPx(rect, x, GradientCurve.visual(curve, GradientCurve.sample(points, x)))
            if (s > 0 && distanceToSegment(at, previous, current) <= radius) return true
            previous = current
        }
        return false
    }
    val curve = when {
        hits(selected) -> selected
        hits(1 - selected) -> 1 - selected
        else -> return null
    }
    return curve to GradientCurve.segmentAt(points, pxToData(rect, at).x.toDouble())
}

private fun distanceToSegment(p: Offset, a: Offset, b: Offset): Float {
    val d = b - a
    val l2 = d.x * d.x + d.y * d.y
    if (l2 == 0f) return (p - a).getDistance()
    val t = (((p.x - a.x) * d.x + (p.y - a.y) * d.y) / l2).coerceIn(0f, 1f)
    return (p - Offset(a.x + t * d.x, a.y + t * d.y)).getDistance()
}

private fun triangle(a: Offset, b: Offset, c: Offset) = Path().apply {
    moveTo(a.x, a.y)
    lineTo(b.x, b.y)
    lineTo(c.x, c.y)
    close()
}

/** add_dashes(): 1 dp dashes 2 dp apart, a whole number of them across the line. */
private fun DrawScope.dashedLine(color: Color, a: Offset, b: Offset) {
    val dash = 1.dp.toPx()
    val period = dash + 2.dp.toPx()
    val count = max(1, ((b - a).getDistance() / period).roundToInt())
    for (j in 0 until count) {
        val from = a + (b - a) * (j.toFloat() / count)
        val to = a + (b - a) * ((j + dash / period) / count)
        drawLine(color, from, to, strokeWidth = 1.dp.toPx())
    }
}

private fun Color.luminance(): Float = 0.299f * red + 0.587f * green + 0.114f * blue

/** How far apart two colours look, in RGB units, for the outline of a curve near the background's colour. */
private fun distance(a: Color, b: Color): Float {
    val dr = (a.red - b.red) * 255f
    val dg = (a.green - b.green) * 255f
    val db = (a.blue - b.blue) * 255f
    return sqrt(dr * dr + dg * dg + db * db)
}

// Layout of FilamentBitmapUtils.cpp's gradient plot, and GradientCurveEditor's strokes (DIP).
private const val PLOT_LEFT = 0.0316f
private const val PLOT_RIGHT = 0.6766f
private const val PLOT_TOP = 0.1529f
private const val PLOT_BOTTOM = 0.8474f
private const val GRID_DIVISIONS = 10
private const val STROKE_UNSELECTED = 2
private const val STROKE_SELECTED = 4
private const val POINT_RADIUS = 5
private const val OUTLINE_EXTRA = 2
private const val BACKGROUND_SIMILAR = 24f

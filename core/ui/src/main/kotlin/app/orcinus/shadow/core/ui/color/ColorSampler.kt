package app.orcinus.shadow.core.ui.color

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import kotlin.coroutines.resume
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.suspendCancellableCoroutine

/*
 * ColorSampler of OrcaSlicer 2.5's ColorPickerDialog.cpp for Android. The
 * desktop samples the whole screen (a GDI snapshot under a topmost overlay on
 * Windows); Android lets an app read only its own windows, so the snapshot is
 * the app's windows under the picker: the activity's, the dialog the picker
 * was opened from, and the SurfaceViews in them (the plate's GL canvas), which
 * are layers of their own that a window's pixels leave out.
 */

/**
 * The windows ColorSampler reads, the bottom one first: the activity's, then
 * the dialog's the picker was opened from, if it was.
 */
internal class ColorSamplerHost(private val windows: List<Window>) {
    /**
     * Overlay::take_snapshot(): the windows' pixels in screen coordinates over
     * the activity window's rectangle, black where none is (pixel() past the
     * screen edge); null when the activity window cannot be read.
     */
    suspend fun capture(): ScreenSnapshot? {
        val base = windows.first().peekDecorView()?.takeIf { it.width > 0 && it.height > 0 } ?: return null
        val origin = base.screenLocation()
        val bitmap = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.BLACK)
        windows.forEachIndexed { index, window ->
            val decor = window.peekDecorView()?.takeIf { it.isShown && it.width > 0 && it.height > 0 } ?: return@forEachIndexed
            // A dialog window over the activity darkens it as it did on screen.
            val attributes = window.attributes
            if (index > 0 && attributes.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) {
                canvas.drawColor(android.graphics.Color.argb((attributes.dimAmount * 255).roundToInt(), 0, 0, 0))
            }
            // The SurfaceViews below the window first, then the window, whose holes show them.
            for (surface in surfaceViews(decor)) {
                copy(surface.width, surface.height) { target, done -> PixelCopy.request(surface, target, done, mainHandler) }?.let { copied ->
                    val at = surface.screenLocation()
                    canvas.drawBitmap(copied, (at.x - origin.x).toFloat(), (at.y - origin.y).toFloat(), null)
                    copied.recycle()
                }
            }
            copy(decor.width, decor.height) { target, done -> PixelCopy.request(window, target, done, mainHandler) }?.let { copied ->
                val at = decor.screenLocation()
                canvas.drawBitmap(copied, (at.x - origin.x).toFloat(), (at.y - origin.y).toFloat(), null)
                copied.recycle()
            }
        }
        return ScreenSnapshot(bitmap, origin)
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    /** One PixelCopy into a new bitmap of [width] × [height]; null when it failed, which leaves that part out. */
    private suspend fun copy(width: Int, height: Int, request: (Bitmap, PixelCopy.OnPixelCopyFinishedListener) -> Unit): Bitmap? {
        val target = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val result = suspendCancellableCoroutine { continuation ->
            try {
                request(target) { code -> if (continuation.isActive) continuation.resume(code) }
            } catch (_: IllegalArgumentException) {
                // No surface to read (a window without a view root, a SurfaceView without a valid surface).
                continuation.resume(PixelCopy.ERROR_SOURCE_INVALID)
            }
        }
        if (result == PixelCopy.SUCCESS) return target
        target.recycle()
        return null
    }

    private fun surfaceViews(view: View): List<SurfaceView> = when {
        !view.isShown || view.width <= 0 || view.height <= 0 -> emptyList()
        view is SurfaceView -> listOf(view)
        view is ViewGroup -> (0 until view.childCount).flatMap { surfaceViews(view.getChildAt(it)) }
        else -> emptyList()
    }
}

/** A frozen picture of the app's windows; [origin] is the screen position of its top left pixel. */
internal class ScreenSnapshot(val bitmap: Bitmap, val origin: IntOffset) {
    /** Overlay::pixel(): the colour at the screen pixel [x], [y], opaque; black past the edge. */
    fun pixel(x: Int, y: Int): Int {
        val left = x - origin.x
        val top = y - origin.y
        return if (left in 0 until bitmap.width && top in 0 until bitmap.height) bitmap.getPixel(left, top) or OPAQUE else OPAQUE
    }

    private companion object {
        const val OPAQUE = 0xFF000000.toInt()
    }
}

/**
 * The ColorSampler of the composition that opens the picker: the activity's
 * window, and the dialog's it is in, if any; null without an activity (where
 * the page hides the eyedropper, can_sample_screen).
 */
@Composable
internal fun rememberColorSamplerHost(): ColorSamplerHost? {
    val view = LocalView.current
    return remember(view) {
        val activity = view.context.activity() ?: return@remember null
        var parent: Any? = view
        var dialog: Window? = null
        while (parent is View) {
            if (parent is DialogWindowProvider) {
                dialog = parent.window
                break
            }
            parent = parent.parent
        }
        ColorSamplerHost(listOfNotNull(activity.window, dialog?.takeIf { it != activity.window }))
    }
}

/**
 * ColorSampler::Overlay: the snapshot over the whole screen, frozen, with a
 * loupe (Overlay::update_loupe()) of the pixels round the one under the finger,
 * and that pixel's colour. Lifting the finger picks it, opaque (WM_LBUTTONUP,
 * finish(true)); Back cancels (Escape, finish(false)). One of [onPick] and
 * [onCancel] runs, once. The snapshot's pixels are released with the overlay.
 */
@Composable
internal fun ColorSamplerOverlay(snapshot: ScreenSnapshot, onPick: (red: Int, green: Int, blue: Int) -> Unit, onCancel: () -> Unit) {
    val currentOnPick by rememberUpdatedState(onPick)
    val currentOnCancel by rememberUpdatedState(onCancel)
    // m_finished
    var finished by remember { mutableStateOf(false) }
    val finish = { picked: Int? ->
        if (!finished) {
            finished = true
            if (picked != null) {
                currentOnPick(android.graphics.Color.red(picked), android.graphics.Color.green(picked), android.graphics.Color.blue(picked))
            } else {
                currentOnCancel()
            }
        }
    }
    val image = remember(snapshot) { snapshot.bitmap.asImageBitmap() }
    DisposableEffect(snapshot) { onDispose { snapshot.bitmap.recycle() } }
    Dialog(
        onDismissRequest = { finish(null) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false),
    ) {
        // The overlay covers the whole screen, without a dim or an opening animation over the frozen picture.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(window) {
            window?.apply {
                setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setWindowAnimations(0)
                attributes = attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
            }
            onDispose {}
        }
        // The overlay's own screen position and width, and the target pixel (m_target) on the screen, none before the first touch.
        var origin by remember { mutableStateOf(Offset.Zero) }
        var width by remember { mutableIntStateOf(0) }
        var target by remember { mutableStateOf<IntOffset?>(null) }
        val density = LocalDensity.current
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned {
                    origin = it.positionOnScreen()
                    width = it.size.width
                }
                .pointerInput(snapshot) {
                    fun at(position: Offset) = IntOffset(floor(origin.x + position.x).toInt(), floor(origin.y + position.y).toInt())
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        target = at(down.position)
                        down.consume()
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            target = at(change.position)
                            change.consume()
                        }
                        target?.let { finish(snapshot.pixel(it.x, it.y)) }
                    }
                }
                .drawBehind {
                    drawRect(Color.Black)
                    drawImage(image, topLeft = Offset(snapshot.origin.x - origin.x, snapshot.origin.y - origin.y))
                },
        ) {
            target?.let { pixel ->
                val side = with(density) { LOUPE_SIZE.roundToPx() }
                val gap = with(density) { LOUPE_GAP.roundToPx() }
                val chipHeight = with(density) { CHIP_HEIGHT.roundToPx() }
                val space = with(density) { CHIP_SPACE.roundToPx() }
                val finger = IntOffset(pixel.x - origin.x.roundToInt(), pixel.y - origin.y.roundToInt())
                // Above the finger, so that it does not cover the loupe; below it near the top edge.
                val above = finger.y - gap - side - space - chipHeight >= 0
                val left = (finger.x - side / 2).coerceIn(0, max(0, width - side))
                val top = if (above) finger.y - gap - side else finger.y + gap
                Loupe(
                    snapshot = snapshot,
                    target = pixel,
                    modifier = Modifier
                        .offset { IntOffset(left, top) }
                        .size(LOUPE_SIZE),
                )
                ColorChip(
                    color = snapshot.pixel(pixel.x, pixel.y),
                    modifier = Modifier
                        .offset { IntOffset(left, if (above) top - space - chipHeight else top + side + space) }
                        .height(CHIP_HEIGHT),
                )
            }
        }
    }
}

/**
 * Overlay::update_loupe(): LOUPE_CELLS × LOUPE_CELLS pixels round the target,
 * magnified, with a black outer line, a white inner line, and the same two
 * lines inside the target cell, which sits in the middle.
 */
@Composable
private fun Loupe(snapshot: ScreenSnapshot, target: IntOffset, modifier: Modifier) {
    Box(
        modifier.drawBehind {
            val side = size.width
            // first(): the first pixel of a cell.
            fun first(index: Int) = floor(index * side / LOUPE_CELLS)
            val middle = LOUPE_CELLS / 2
            for (row in 0 until LOUPE_CELLS) {
                for (col in 0 until LOUPE_CELLS) {
                    val x = first(col)
                    val y = first(row)
                    drawRect(
                        Color(snapshot.pixel(target.x + col - middle, target.y + row - middle)),
                        Offset(x, y),
                        Size(first(col + 1) - x, first(row + 1) - y),
                    )
                }
            }
            val line = max(1f, 1.dp.toPx().roundToInt().toFloat())
            frame(Offset(first(middle), first(middle)), Size(first(middle + 1) - first(middle), first(middle + 1) - first(middle)), line)
            frame(Offset.Zero, Size(side, side), line)
        },
    )
}

/** Ring 0 black and ring 1 white inside the rectangle at [topLeft] of [size]. */
private fun DrawScope.frame(topLeft: Offset, size: Size, line: Float) {
    drawRect(Color.Black, topLeft + Offset(line / 2, line / 2), Size(size.width - line, size.height - line), style = Stroke(line))
    drawRect(Color.White, topLeft + Offset(line * 1.5f, line * 1.5f), Size(size.width - 3 * line, size.height - 3 * line), style = Stroke(line))
}

/** The colour under the finger and its hex, beside the loupe. */
@Composable
private fun ColorChip(color: Int, modifier: Modifier) {
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier
            .background(OrcaTheme.colors.window, shape)
            .border(1.dp, OrcaTheme.colors.border, shape)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(CHIP_HEIGHT - 8.dp)
                .background(Color(color), RoundedCornerShape(2.dp))
                .border(1.dp, OrcaTheme.colors.border, RoundedCornerShape(2.dp)),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "#%02X%02X%02X".format(android.graphics.Color.red(color), android.graphics.Color.green(color), android.graphics.Color.blue(color)),
            color = OrcaTheme.colors.text,
            style = OrcaTheme.typography.body13,
        )
    }
}

private fun Context.activity(): Activity? {
    var context: Context? = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

private fun View.screenLocation(): IntOffset {
    val location = IntArray(2)
    getLocationOnScreen(location)
    return IntOffset(location[0], location[1])
}

/** LOUPE_CELLS: screen pixels per side; odd, so one sits in the middle. */
private const val LOUPE_CELLS = 9

/** LOUPE_SIZE, 64 at 96 DPI on the desktop; larger for a finger. */
private val LOUPE_SIZE = 120.dp

/** How far the loupe stands from the finger. */
private val LOUPE_GAP = 40.dp

/** The colour chip beside the loupe, and the space between them. */
private val CHIP_HEIGHT = 28.dp
private val CHIP_SPACE = 6.dp

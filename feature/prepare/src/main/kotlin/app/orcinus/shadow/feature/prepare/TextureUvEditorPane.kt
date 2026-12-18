package app.orcinus.shadow.feature.prepare

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonSize
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaIconButton
import app.orcinus.shadow.core.designsystem.component.textLocale
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.TextureLayerSettings
import app.orcinus.shadow.core.model.TextureTileMethod
import app.orcinus.shadow.core.model.TextureUvCommand
import app.orcinus.shadow.core.model.TextureViewKind
import app.orcinus.shadow.core.ui.orca.orcaString
import app.orcinus.shadow.core.ui.orca.orcaText
import app.orcinus.shadow.render.scene.TextureUvFile
import app.orcinus.shadow.render.scene.TextureUvGeometry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.orcinus.shadow.core.designsystem.R as DesignR

/** What the UV editor's pane does with its controls and gestures (UVEditorCanvas::Command, its gestures and its callbacks). */
internal class TextureUvActions(
    /** The pane's close button (Command::PaneClosed). */
    val close: () -> Unit = {},
    /** The pane over the lower part of the view, or over all of it. */
    val expand: () -> Unit = {},
    /** Unwrap, Average scale, Cut, Join, Unjoin, Clear seams, Clear UV edits, the seam angle and "Connect islands" (value). */
    val command: (TextureUvCommand, value: Double) -> Unit = { _, _ -> },
    /** Command::SetBackground: 0 the height map, 1 the checker, 2 the distortion. */
    val setBackground: (Int) -> Unit = {},
    /** Command::SetSelectMode: 0 islands, 1 vertices, 2 edges. */
    val setSelectMode: (Int) -> Unit = {},
    val setMarkSeams: (Boolean) -> Unit = {},
    val setSeamPath: (Boolean) -> Unit = {},
    val toggleSnap: () -> Unit = {},
    /** Command::SelectionChanged: the selected islands and the one picked last. */
    val select: (selection: List<Int>, primary: Int) -> Unit = { _, _ -> },
    /** An island gesture as it goes ([finished] once the fingers let go). */
    val drag: (TextureUvDrag, finished: Boolean) -> Unit = { _, _ -> },
    /** A vertex or edge move let go: the unwrapped vertices and their raw uvs, two each. */
    val editVertices: (vertices: List<Int>, uvs: List<Double>) -> Unit = { _, _ -> },
    /** Command::PickTexture: the library for the active layer. */
    val pickTexture: () -> Unit = {},
)

// The arithmetic of the pane (UVEditorCanvas and the gizmo's island placement), shared with the model's views.

/** island_group_of(), as the engine resolved it per island. */
private fun TextureUvFile.groupOf(island: Int) = if (island in 0 until islandCount) groups[island] else island

/**
 * build_island_move_set(): what an island gesture moves - for a move, the
 * selection with every island joined to it and the island picked; for a
 * turn or a scale, the island alone.
 */
internal fun textureUvMoveSet(pane: TextureUvFile, primary: Int, selection: List<Int>, move: Boolean): Set<Int> {
    if (!move) return setOf(primary)
    val set = LinkedHashSet<Int>()
    for (seed in selection.ifEmpty { listOf(primary) }) {
        if (seed < 0) continue
        set += seed
        val group = pane.groupOf(seed)
        for (c in 0 until pane.islandCount) if (pane.groupOf(c) == group) set += c
    }
    if (primary >= 0) set += primary
    return set
}

/**
 * uv_editor_island_transforms() of [island]: its hand placement
 * (island_transform_matrix(), with [drag] applied as on_island_edited() would
 * apply it) and then the layer's tiling and rotation and offset, as a 2 x 3
 * affine, row-major (m00 m01 m02 m10 m11 m12).
 */
internal fun textureUvTransform(pane: TextureUvFile, island: Int, settings: TextureLayerSettings, drag: TextureUvDrag?, moved: Set<Int>): FloatArray {
    val p = island * TextureUvFile.PLACEMENT_FLOATS
    val cx = pane.placements[p].toDouble()
    val cy = pane.placements[p + 1].toDouble()
    var ox = pane.placements[p + 2].toDouble()
    var oy = pane.placements[p + 3].toDouble()
    var rotation = pane.placements[p + 4].toDouble()
    var scale = pane.placements[p + 5].toDouble()
    if (drag != null && island in moved) {
        ox += drag.offsetU
        oy += drag.offsetV
        if (island == drag.island) {
            rotation += drag.rotation
            scale = (scale * drag.scale).coerceIn(0.001, 1000.0)
        }
    }
    // uv -> centre + R*S*(uv - centre) + offset.
    val rad = rotation * PI / 180.0
    val cs = cos(rad) * scale
    val sn = sin(rad) * scale
    val tx = cx + ox - (cs * cx - sn * cy)
    val ty = cy + oy - (sn * cx + cs * cy)
    // Then the layer's own scale (1 / tile size) and rotation, and its offset.
    val uvScale = if (settings.tileSize > 1e-6) 1.0 / settings.tileSize else 1.0
    val r = settings.rotation * PI / 180.0
    val ucs = cos(r) * uvScale
    val usn = sin(r) * uvScale
    return floatArrayOf(
        (ucs * cs - usn * sn).toFloat(),
        (-ucs * sn - usn * cs).toFloat(),
        (ucs * tx - usn * ty + settings.offsetU).toFloat(),
        (usn * cs + ucs * sn).toFloat(),
        (-usn * sn + ucs * cs).toFloat(),
        (usn * tx + ucs * ty + settings.offsetV).toFloat(),
    )
}

/**
 * on_island_edited()'s live island delta: the picked island's transform with
 * the gesture over the one the fast view's mesh was made with
 * (F_current * F_baked^-1), row-major.
 */
internal fun textureUvDragDelta(pane: TextureUvFile, settings: TextureLayerSettings, drag: TextureUvDrag): FloatArray? {
    if (drag.island !in 0 until pane.islandCount) return null
    val moved = textureUvMoveSet(pane, drag.island, drag.selection, drag.rotation == 0.0 && drag.scale == 1.0)
    val current = textureUvTransform(pane, drag.island, settings, drag, moved)
    val baked = textureUvTransform(pane, drag.island, settings, null, emptySet())
    val det = baked[0] * baked[4] - baked[1] * baked[3]
    if (abs(det) < 1e-12f) return null
    // The inverse of the baked affine.
    val i00 = baked[4] / det
    val i01 = -baked[1] / det
    val i10 = -baked[3] / det
    val i11 = baked[0] / det
    val i02 = -(i00 * baked[2] + i01 * baked[5])
    val i12 = -(i10 * baked[2] + i11 * baked[5])
    return floatArrayOf(
        current[0] * i00 + current[1] * i10,
        current[0] * i01 + current[1] * i11,
        current[0] * i02 + current[1] * i12 + current[2],
        current[3] * i00 + current[4] * i10,
        current[3] * i01 + current[4] * i11,
        current[3] * i02 + current[4] * i12 + current[5],
    )
}

/** uv_delta_to_unwrap(): a delta in texture uv back into the unwrap's millimetres (unwrap = tiling * R^-1(delta)). */
private fun uvDeltaToUnwrap(du: Float, dv: Float, settings: TextureLayerSettings): Pair<Double, Double> {
    val tiling = if (abs(settings.tileSize) > 1e-6) settings.tileSize else 1.0
    val rad = settings.rotation * PI / 180.0
    val cs = cos(rad)
    val sn = sin(rad)
    return (du * cs + dv * sn) * tiling to (-du * sn + dv * cs) * tiling
}

/** A translated message's lead: the part a phone's pane shows of a desktop line that goes on about keys and the mouse. */
private fun lead(text: String) = text.substringBefore("  |  ")

/** The name of a tool from its desktop tooltip, "Name - what it does". */
private fun toolName(text: String) = text.substringBefore(" - ")

/** UVEditorCanvas::Gesture, as a finger works it. */
private enum class UvGesture { NONE, PAN, MOVE_ISLAND, TURN_ISLAND, MOVE_VERTEX, MOVE_EDGE }

/**
 * UVEditorPanel for a touch screen: a header with the active layer (a tap on
 * it opens the texture library), its tile, Unwrap (marked while out of
 * date), and the pane's size and close; the seam angle and "Connect
 * islands"; a strip of the background (height map, checker, distortion),
 * the selection mode, the seam marking, the island tools, Clear UV edits,
 * Snap and the framing; the canvas (UVEditorCanvas); and the status line
 * with the unwrap's islands and faces. A tool that cannot be used now is
 * faded, and a tap on it says why in the status line.
 */
@Composable
internal fun TextureUvEditorPane(texture: TextureToolMode, actions: TextureUvActions, modifier: Modifier = Modifier) {
    val editor = texture.uvEditor ?: return
    val colors = OrcaTheme.colors
    val pane = editor.pane
    val layer = texture.active?.takeIf { texture.unwrapLayer }
    val hasLayer = pane?.hasLayer == true && layer != null
    val hasIslands = hasLayer && editor.hasIslands
    // Why a faded tool cannot be used, said in the status line once it is tapped.
    var hint by remember { mutableStateOf<String?>(null) }
    var frameRequests by remember { mutableIntStateOf(0) }
    val noLayer = if (hasLayer) {
        null
    } else {
        orcaString("The pane follows the active texture layer, and that layer has to be mapped with Unwrap (LSCM). Add a layer and set its Mapping to Unwrap.")
    }
    val notUnwrapped = noLayer ?: orcaString("Press Unwrap first - there are no islands to work on yet.").takeIf { !hasIslands }
    val noIsland = notUnwrapped ?: orcaString("Click an island on the canvas first, in Island mode.").takeIf { editor.selectMode != 0 || editor.primary < 0 }
    val background = when (texture.shadedView) {
        TextureViewKind.CHECKER -> 1
        TextureViewKind.DISTORTION -> 2
        else -> 0
    }

    @Composable
    fun Tool(label: String, on: Boolean, unavailable: String?, onClick: () -> Unit) {
        OrcaButton(
            text = label,
            size = OrcaButtonSize.Compact,
            style = if (on) OrcaButtonStyle.Confirm else OrcaButtonStyle.Regular,
            onClick = { if (unavailable != null) hint = unavailable else { hint = null; onClick() } },
            modifier = Modifier.alpha(if (unavailable != null) 0.45f else 1f),
        )
    }

    Column(
        modifier
            .background(colors.canvasPanel)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        // ---- header: the layer being edited and Unwrap ----
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Thumbnail(
                layer?.image?.value,
                28.dp,
                Modifier.clickable { if (noLayer != null) hint = noLayer else actions.pickTexture() },
            )
            Text(
                text = if (layer != null) layerName(layer.settings) else orcaString("No layer mapped with Unwrap"),
                color = colors.onCanvasPanel,
                style = OrcaTheme.typography.head12,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable { if (noLayer != null) hint = noLayer else actions.pickTexture() },
            )
            if (layer != null) {
                Text(
                    text = orcaText(OrcaText("%.1f mm tile", listOf(String.format(textLocale(), "%.1f", layer.settings.tileSize)))),
                    color = colors.textDimmed,
                    style = OrcaTheme.typography.body12,
                )
            }
            // The unwrap is out of date: the paint, the seams or the seam angle changed since it was made.
            Tool(orcaString("Unwrap") + if (pane?.stale == true) " •" else "", on = pane?.stale == true, unavailable = noLayer) {
                actions.command(TextureUvCommand.UNWRAP, 0.0)
            }
            OrcaIconButton(
                icon = DesignR.drawable.orca_drop_down,
                contentDescription = stringResource(if (editor.expanded) R.string.painting_collapse else R.string.painting_expand),
                onClick = actions.expand,
                tint = colors.onCanvasPanel,
                modifier = Modifier.rotate(if (editor.expanded) 0f else 180f),
            )
            OrcaIconButton(
                icon = DesignR.drawable.orca_notification_close,
                contentDescription = orcaString("Close"),
                onClick = actions.close,
                tint = Color.Unspecified,
            )
        }
        // ---- settings: what the next Unwrap will do ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            val angle = pane?.seamAngle ?: 40f
            var shown by remember(angle) { mutableFloatStateOf(angle) }
            Box(Modifier.weight(1f)) {
                PaintingSlider(
                    label = orcaString("Seam angle"),
                    value = shown,
                    range = 5f..90f,
                    text = "${shown.roundToInt()}°",
                    onChange = { shown = it.roundToInt().toFloat() },
                    enabled = hasLayer,
                    onFinished = { if (shown.roundToInt() != angle.roundToInt()) actions.command(TextureUvCommand.SEAM_ANGLE, shown.toDouble()) },
                )
            }
            Box(Modifier.width(IntrinsicSizeConnect)) {
                PaintingCheck(orcaString("Connect islands"), pane?.connectIslands ?: true) { on ->
                    if (hasLayer) actions.command(TextureUvCommand.CONNECT_ISLANDS, if (on) 1.0 else 0.0) else hint = noLayer
                }
            }
        }
        // ---- the tool strip ----
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
        ) {
            val backgrounds = listOf(
                "Height map - show the layer's texture under the islands",
                "Checker - a test grid; squares stay square where the unwrap does not stretch",
                "Distortion - color each island by how much the unwrap stretches it",
            )
            backgrounds.forEachIndexed { index, msgid ->
                Tool(toolName(orcaString(msgid)), on = background == index, unavailable = noLayer) { actions.setBackground(index) }
            }
            Divider()
            val modes = listOf(
                "Island - work on whole islands. Click one to select it, then drag to move it, right-drag to rotate it, or press R to rotate and S to scale with the mouse (click or Enter to confirm, Esc to cancel).",
                "Vertex - drag vertices to reshape an island by hand; Shift adds to the selection, Ctrl toggles one in or out of it.",
                "Edge - drag edges to reshape an island by hand; Shift adds to the selection, Ctrl toggles one in or out of it.",
            )
            modes.forEachIndexed { index, msgid ->
                Tool(toolName(orcaString(msgid)), on = editor.selectMode == index, unavailable = notUnwrapped) { actions.setSelectMode(index) }
            }
            Divider()
            Tool(
                toolName(
                    orcaString(
                        "Mark seams - click edges on the model to cut the unwrap along them. The edge under the cursor is highlighted yellow; click to mark it red, click a red edge again to unmark it. Painting is paused while this is on.",
                    ),
                ),
                on = editor.markSeams,
                unavailable = noLayer,
            ) { actions.setMarkSeams(!editor.markSeams) }
            Tool(
                toolName(
                    orcaString(
                        "Path - instead of clicking every edge, click a start point and then an end point: the whole shortest path between them is seamed at once. Available while marking seams.",
                    ),
                ),
                on = editor.seamPath,
                unavailable = noLayer ?: orcaString("Turn Mark seams on first - Path is a quicker way of marking them.").takeIf { !editor.markSeams },
            ) { actions.setSeamPath(!editor.seamPath) }
            Tool(
                toolName(orcaString("Clear seams - remove every seam marked on this layer")),
                on = false,
                unavailable = noLayer ?: orcaString("No seams are marked on this layer.").takeIf { pane?.hasSeams != true },
            ) { actions.command(TextureUvCommand.CLEAR_SEAMS, 0.0) }
            Divider()
            Tool(toolName(orcaString("Average scale - give every island the same texel density")), on = false, unavailable = notUnwrapped) {
                actions.command(TextureUvCommand.AVERAGE_SCALE, 0.0)
            }
            Tool(toolName(orcaString("Cut - split the selected island across its long axis")), on = false, unavailable = noIsland) {
                actions.command(TextureUvCommand.CUT, 0.0)
            }
            Tool(toolName(orcaString("Join - unfold the selected island onto its nearest neighbour along their shared edge")), on = false, unavailable = noIsland) {
                actions.command(TextureUvCommand.JOIN, 0.0)
            }
            Tool(toolName(orcaString("Unjoin - send the selected island back to its own packed position")), on = false, unavailable = noIsland) {
                actions.command(TextureUvCommand.UNJOIN, 0.0)
            }
            Divider()
            Tool(
                toolName(orcaString("Clear UV edits - discard all manual vertex/edge moves and return the unwrap to its automatic shape")),
                on = false,
                unavailable = noLayer ?: orcaString("No islands have been reshaped by hand, so there is nothing to discard.").takeIf { pane?.hasUvEdits != true },
            ) { actions.command(TextureUvCommand.CLEAR_UV_EDITS, 0.0) }
            Tool(toolName(orcaString("Snap - stick islands together when dragging one against another")), on = editor.snap, unavailable = notUnwrapped) {
                actions.toggleSnap()
            }
            Tool(
                orcaString(
                    "Frame all islands, fitting every one of them in view (Home or F).\nElsewhere on the canvas: scroll to zoom around the cursor, and middle-drag - or drag empty space - to pan.",
                ).substringBefore(","),
                on = false,
                unavailable = notUnwrapped,
            ) { frameRequests++ }
        }
        // ---- the canvas and the status line: what the finger does, and the unwrap's summary ----
        val stats = if (pane?.unwrapped == true) {
            orcaText(OrcaText("%d island", listOf(pane.islandCount.toString()), msgidPlural = "%d islands", count = pane.islandCount.toLong())) + ", " +
                orcaText(OrcaText("%s face", listOf(pane.faceCount.toString()), msgidPlural = "%s faces", count = pane.faceCount.toLong()))
        } else {
            null
        }
        val idle = if (hasIslands) null else orcaString(if (hasLayer) "Paint the area on the model, then press Unwrap" else "Pick Unwrap as a texture layer's mapping to edit its UVs here")
        UvCanvas(
            editor = editor,
            pane = pane?.takeIf { hasIslands },
            settings = layer?.settings,
            background = background,
            frameRequests = frameRequests,
            actions = actions,
            note = hint ?: idle,
            stats = stats,
            onInteract = { hint = null },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )
    }
}

/** The room "Connect islands" takes beside the seam angle. */
private val IntrinsicSizeConnect = 150.dp

@Composable
private fun Divider() {
    Box(
        Modifier
            .padding(horizontal = 2.dp)
            .width(1.dp)
            .background(OrcaTheme.colors.border)
            .padding(vertical = 12.dp),
    )
}

/**
 * UVEditorCanvas: the islands over the texture they sample, which a finger
 * picks, moves, and with two fingers turns and scales (an island held under
 * the first finger) or zooms and pans the canvas (elsewhere); in Vertex and
 * Edge mode the finger picks and drags the islands' vertices and outline
 * edges. A tap picks one, holding it a moment adds it to the selection or
 * takes it out (Ctrl click), a tap on empty space clears the selection.
 */
@Composable
private fun UvCanvas(
    editor: TextureUvEditorMode,
    pane: TextureUvFile?,
    settings: TextureLayerSettings?,
    background: Int,
    frameRequests: Int,
    actions: TextureUvActions,
    note: String?,
    stats: String?,
    onInteract: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val geometry = editor.geometry?.takeIf { pane != null }
    val density = LocalDensity.current.density
    // The islands of the unwrap, bucketed for picking and drawing (set_islands()); the uvs a vertex edit moves live.
    val islands = remember(geometry) { geometry?.let { UvIslands(it) } }
    var uvs by remember(geometry) { mutableStateOf(geometry?.uvs?.copyOf()) }
    var redraw by remember { mutableIntStateOf(0) }
    // m_pan and m_zoom: the uv point at the centre and the half extent across the shorter edge.
    var panX by remember { mutableFloatStateOf(0.5f) }
    var panY by remember { mutableFloatStateOf(0.5f) }
    var zoom by remember { mutableFloatStateOf(0.75f) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val selVertices = remember(geometry) { mutableStateListOf<Int>() }
    val selEdges = remember(geometry) { mutableStateListOf<Pair<Int, Int>>() }
    var gesture by remember { mutableStateOf(UvGesture.NONE) }
    var dialDegrees by remember { mutableFloatStateOf(0f) }

    val drag = editor.drag
    val moved = if (pane != null && drag != null) textureUvMoveSet(pane, drag.island, drag.selection, drag.rotation == 0.0 && drag.scale == 1.0) else emptySet()
    val transforms = remember(pane, settings, drag) {
        if (pane == null || settings == null) FloatArray(0) else FloatArray(pane.islandCount * 6).also { out ->
            for (c in 0 until pane.islandCount) textureUvTransform(pane, c, settings, drag, moved).copyInto(out, c * 6)
        }
    }
    val heightImage by produceState<Bitmap?>(null, editor.background) {
        value = editor.background?.value?.let { path -> withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(path) }.getOrNull() } }
    }
    val checker = remember { checkerBitmap() }
    val current by rememberUpdatedState(Snapshot(editor, pane, settings, transforms, uvs, islands))
    // fit_view_to_content(): framed when a patch first appears (not when one is unwrapped anew), and on Frame.
    LaunchedEffect(geometry != null, frameRequests, canvasSize) {
        if (canvasSize == IntSize.Zero) return@LaunchedEffect
        val (lo, hi) = current.framedBounds()
        val aspect = canvasSize.width.toFloat() / max(1, canvasSize.height)
        val halfX = 0.5f * (hi.x - lo.x)
        val halfY = 0.5f * (hi.y - lo.y)
        panX = 0.5f * (lo.x + hi.x)
        panY = 0.5f * (lo.y + hi.y)
        zoom = max(1.1f * max(halfX / max(aspect, 1f), halfY * min(aspect, 1f)), 0.05f)
    }

    // The status line (update_status()), by the gesture and the selection.
    val selected = editor.selection.size
    val status = note ?: (
        when (gesture) {
            UvGesture.MOVE_ISLAND -> lead(orcaString("Moving island  |  release to drop, Esc to cancel"))
            UvGesture.TURN_ISLAND -> lead(
                orcaText(OrcaText("Rotating island: %d°  |  Shift = snap 15°, click to confirm, Esc to cancel", listOf(dialDegrees.roundToInt().toString()))),
            )
            UvGesture.MOVE_VERTEX -> lead(orcaString("Moving vertex  |  release to drop"))
            UvGesture.MOVE_EDGE -> lead(orcaString("Moving edge  |  release to drop"))
            UvGesture.PAN -> orcaString("Panning")
            UvGesture.NONE -> when (editor.selectMode) {
                1 -> if (selVertices.size > 1) {
                    lead(
                        orcaText(
                            OrcaText(
                                "%d vertex selected  |  drag = move together, Shift/Ctrl click = add/remove",
                                listOf(selVertices.size.toString()),
                                msgidPlural = "%d vertices selected  |  drag = move together, Shift/Ctrl click = add/remove",
                                count = selVertices.size.toLong(),
                            ),
                        ),
                    )
                } else {
                    lead(orcaString("Vertex mode: drag a vertex to reshape  |  Shift/Ctrl click = multi-select, wheel = zoom, Home = frame"))
                }
                2 -> if (selEdges.size > 1) {
                    lead(
                        orcaText(
                            OrcaText(
                                "%d edge selected  |  drag = move together, Shift/Ctrl click = add/remove",
                                listOf(selEdges.size.toString()),
                                msgidPlural = "%d edges selected  |  drag = move together, Shift/Ctrl click = add/remove",
                                count = selEdges.size.toLong(),
                            ),
                        ),
                    )
                } else {
                    lead(orcaString("Edge mode: drag an island edge to reshape  |  Shift/Ctrl click = multi-select, wheel = zoom, Home = frame"))
                }
                else -> when {
                    selected > 1 -> lead(
                        orcaText(
                            OrcaText(
                                "%d island selected  |  drag = move together, Shift/Ctrl click = add/remove, R/S = rotate/scale primary",
                                listOf(selected.toString()),
                                msgidPlural = "%d islands selected  |  drag = move together, Shift/Ctrl click = add/remove, R/S = rotate/scale primary",
                                count = selected.toLong(),
                            ),
                        ),
                    )
                    editor.primary >= 0 -> lead(
                        orcaText(
                            OrcaText(
                                "Island %d selected  |  drag = move, R = rotate, S = scale, Shift/Ctrl click = multi-select, Home = frame",
                                listOf((editor.primary + 1).toString()),
                            ),
                        ),
                    )
                    else -> lead(orcaString("Click an island to select  |  Shift/Ctrl click = multi-select, wheel = zoom, middle-drag = pan, Home = frame all"))
                } + if (editor.snap) orcaString("  |  snap ON") else ""
            }
        }
    )

    Column(modifier) {
        Canvas(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .onSizeChanged { canvasSize = it }
                .pointerInput(geometry, editor.selectMode) {
                    val slop = viewConfiguration.touchSlop
                    val holdMillis = viewConfiguration.longPressTimeoutMillis
                    awaitEachGesture {
                        val first = awaitFirstDown(requireUnconsumed = false)
                        onInteract()
                        val view = UvView(size.width.toFloat(), size.height.toFloat(), panX, panY, zoom)
                        val state = current
                        val start = view.toUv(first.position)
                        val mode = state.editor.selectMode
                        // What the finger came down on, picked as island_at(), vertex_at() and edge_at() pick.
                        val hitIsland = if (mode == 0) state.islandAt(start.x, start.y) else -1
                        val hitVertex = if (mode == 1) state.vertexAt(start.x, start.y, view.uvPerPx * SNAP_PX * density) else -1
                        val hitEdge = if (mode == 2) state.edgeAt(start.x, start.y, view.uvPerPx * SNAP_PX * density) else null
                        var lastUv = start
                        var lastTime = first.uptimeMillis
                        var travelled = 0f
                        var islandDrag: TextureUvDrag? = null
                        var vertexMoved = false
                        var twoFingers = false
                        var done = false
                        while (!done) {
                            val event = awaitPointerEvent()
                            event.changes.firstOrNull()?.let { lastTime = it.uptimeMillis }
                            val down = event.changes.filter { it.pressed }
                            if (down.isEmpty()) {
                                done = true
                                break
                            }
                            if (down.size >= 2) {
                                twoFingers = true
                                val turn = event.calculateRotation()
                                val scale = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = event.calculateCentroid()
                                // An island held under the first finger, already selected, turns and scales; elsewhere the canvas zooms.
                                val islandDragNow = islandDrag ?: if (hitIsland >= 0 && hitIsland in state.editor.selection) {
                                    TextureUvDrag(hitIsland, state.editor.selection.ifEmpty { listOf(hitIsland) })
                                } else {
                                    null
                                }
                                if (islandDragNow != null && mode == 0) {
                                    // Turned and scaled about its own centre, the island alone (RotateIsland and ScaleIslandModal).
                                    val next = islandDragNow.copy(rotation = islandDragNow.rotation + turn, scale = islandDragNow.scale * scale)
                                    islandDrag = next
                                    gesture = UvGesture.TURN_ISLAND
                                    dialDegrees = state.rotationOf(next.island) + next.rotation.toFloat()
                                    actions.drag(next, false)
                                } else if (centroid != Offset.Unspecified) {
                                    // Zoom about the fingers, not the view centre; then follow them.
                                    gesture = UvGesture.PAN
                                    val v = UvView(size.width.toFloat(), size.height.toFloat(), panX, panY, zoom)
                                    val before = v.toUv(centroid)
                                    zoom = (zoom / scale).coerceIn(0.001f, 5000f)
                                    val after = UvView(size.width.toFloat(), size.height.toFloat(), panX, panY, zoom).toUv(centroid)
                                    panX += before.x - after.x
                                    panY += before.y - after.y
                                    val k = UvView(size.width.toFloat(), size.height.toFloat(), panX, panY, zoom).uvPerPx
                                    panX -= pan.x * k
                                    panY -= pan.y * k
                                }
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            val change: PointerInputChange = down.first()
                            val delta = change.positionChange()
                            travelled += hypot(delta.x, delta.y)
                            if (twoFingers || travelled < slop && gesture == UvGesture.NONE) continue
                            val v = UvView(size.width.toFloat(), size.height.toFloat(), panX, panY, zoom)
                            val now = v.toUv(change.position)
                            when {
                                mode == 0 && hitIsland >= 0 -> {
                                    if (gesture == UvGesture.NONE) {
                                        // A plain drag keeps the selection when the island is in it, else it is the island alone.
                                        val selection = if (hitIsland in state.editor.selection) state.editor.selection else listOf(hitIsland)
                                        actions.select(selection, hitIsland)
                                        islandDrag = TextureUvDrag(hitIsland, selection)
                                        gesture = UvGesture.MOVE_ISLAND
                                    }
                                    val s = current.settings
                                    val held = islandDrag
                                    if (s != null && held != null) {
                                        val (du, dv) = uvDeltaToUnwrap(now.x - lastUv.x, now.y - lastUv.y, s)
                                        val next = held.copy(offsetU = held.offsetU + du, offsetV = held.offsetV + dv)
                                        islandDrag = next
                                        actions.drag(next, false)
                                    }
                                }
                                mode == 1 && hitVertex >= 0 -> {
                                    if (gesture == UvGesture.NONE) {
                                        if (hitVertex !in selVertices) {
                                            selVertices.clear()
                                            selVertices += hitVertex
                                        }
                                        gesture = UvGesture.MOVE_VERTEX
                                    }
                                    selVertices.forEach { state.moveVertexRaw(it, now.x - lastUv.x, now.y - lastUv.y) }
                                    vertexMoved = true
                                    redraw++
                                }
                                mode == 2 && hitEdge != null -> {
                                    if (gesture == UvGesture.NONE) {
                                        if (hitEdge !in selEdges) {
                                            selEdges.clear()
                                            selEdges += hitEdge
                                        }
                                        gesture = UvGesture.MOVE_EDGE
                                    }
                                    selEdges.flatMap { listOf(it.first, it.second) }.distinct().forEach { state.moveVertexRaw(it, now.x - lastUv.x, now.y - lastUv.y) }
                                    vertexMoved = true
                                    redraw++
                                }
                                else -> {
                                    gesture = UvGesture.PAN
                                    val k = v.uvPerPx
                                    panX -= delta.x * k
                                    panY -= delta.y * k
                                }
                            }
                            lastUv = now
                            change.consume()
                        }
                        when (gesture) {
                            UvGesture.MOVE_ISLAND, UvGesture.TURN_ISLAND -> islandDrag?.let { ended ->
                                // end_gesture(): a move sticks to a neighbour it was dropped against.
                                var result = ended
                                if (gesture == UvGesture.MOVE_ISLAND && current.editor.snap) {
                                    val v = UvView(size.width.toFloat(), size.height.toFloat(), panX, panY, zoom)
                                    current.snapCorrection(ended, v.uvPerPx * SNAP_PX * density)?.let { (du, dv) ->
                                        current.settings?.let { s ->
                                            val (ou, ov) = uvDeltaToUnwrap(du, dv, s)
                                            result = ended.copy(offsetU = ended.offsetU + ou, offsetV = ended.offsetV + ov)
                                        }
                                    }
                                }
                                actions.drag(result, true)
                            }
                            UvGesture.MOVE_VERTEX, UvGesture.MOVE_EDGE -> if (vertexMoved) {
                                val moving = if (gesture == UvGesture.MOVE_VERTEX) selVertices.toList() else selEdges.flatMap { listOf(it.first, it.second) }.distinct()
                                val coords = current.uvs
                                if (coords != null) actions.editVertices(moving, moving.flatMap { listOf(coords[it * 2].toDouble(), coords[it * 2 + 1].toDouble()) })
                            }
                            UvGesture.NONE -> if (!twoFingers) {
                                // A tap: plain replaces, held toggles (Ctrl click); on empty space it clears.
                                val toggle = lastTime - first.uptimeMillis >= holdMillis
                                when (mode) {
                                    0 -> {
                                        val selection = state.editor.selection
                                        when {
                                            hitIsland < 0 -> if (!toggle) actions.select(emptyList(), -1)
                                            toggle && hitIsland in selection -> (selection - hitIsland).let { actions.select(it, it.lastOrNull() ?: -1) }
                                            toggle -> actions.select(selection + hitIsland, hitIsland)
                                            hitIsland in selection -> actions.select(selection, hitIsland)
                                            else -> actions.select(listOf(hitIsland), hitIsland)
                                        }
                                    }
                                    1 -> when {
                                        hitVertex < 0 -> if (!toggle) selVertices.clear()
                                        toggle && hitVertex in selVertices -> selVertices.remove(hitVertex)
                                        toggle -> selVertices += hitVertex
                                        hitVertex !in selVertices -> {
                                            selVertices.clear()
                                            selVertices += hitVertex
                                        }
                                    }
                                    else -> when {
                                        hitEdge == null -> if (!toggle) selEdges.clear()
                                        toggle && hitEdge in selEdges -> selEdges.remove(hitEdge)
                                        toggle -> selEdges += hitEdge
                                        hitEdge !in selEdges -> {
                                            selEdges.clear()
                                            selEdges += hitEdge
                                        }
                                    }
                                }
                            }
                            UvGesture.PAN -> Unit
                        }
                        gesture = UvGesture.NONE
                    }
                },
        ) {
            // A vertex dragged moved the uvs in place.
            check(redraw >= 0)
            val w = size.width
            val h = size.height
            val state = current
            val shownIslands = state.islands
            val view = UvView(w, h, panX, panY, zoom)
            drawIntoCanvas { composeCanvas ->
                val canvas = composeCanvas.nativeCanvas
                canvas.drawColor(UV_COLOR_BG)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                // The texture under the islands, repeated exactly the way the height sampler does.
                val image = if (background == 1) checker else heightImage
                val tile = state.settings?.tile ?: true
                if (image != null) {
                    val (lo, hi) = if (tile) state.framedBounds() else Offset(0f, 0f) to Offset(1f, 1f)
                    val mode = when {
                        !tile -> Shader.TileMode.CLAMP
                        state.settings?.tileMethod == TextureTileMethod.MIRRORED_REPEAT -> Shader.TileMode.MIRROR
                        else -> Shader.TileMode.REPEAT
                    }
                    val shader = BitmapShader(image, mode, mode)
                    shader.setLocalMatrix(
                        Matrix().apply {
                            setScale(1f / image.width, 1f / image.height)
                            postConcat(view.matrix())
                        },
                    )
                    paint.shader = shader
                    paint.isFilterBitmap = true
                    canvas.drawRect(view.rect(lo, hi), paint)
                    paint.shader = null
                }
                val transforms = state.transforms
                if (shownIslands != null && transforms.isNotEmpty()) {
                    // Dim the texture everywhere but inside the islands.
                    val layer = canvas.saveLayer(0f, 0f, w, h, null)
                    paint.color = UV_COLOR_OUTSIDE
                    paint.style = Paint.Style.FILL
                    canvas.drawRect(0f, 0f, w, h, paint)
                    val clear = Paint().apply { blendMode = BlendMode.CLEAR }
                    for (c in 0 until shownIslands.count) state.drawIslandFill(canvas, view, c, clear)
                    canvas.restoreToCount(layer)
                }
                // The grid: a line per tile, subdivided when zoomed in.
                drawGrid(canvas, view, paint, density)
                // The texture's first tile, always - a landmark when the islands are tiles away.
                paint.style = Paint.Style.STROKE
                strokeSegments(canvas, view, floatArrayOf(0f, 0f, 1f, 0f, 1f, 0f, 1f, 1f, 1f, 1f, 0f, 1f, 0f, 1f, 0f, 0f), 1.5f * density, UV_COLOR_TILE_OUTLINE, 1f * density, paint)
                if (shownIslands != null && transforms.isNotEmpty()) {
                    val fill = Paint()
                    for (c in 0 until shownIslands.count) {
                        // Unselected islands get no fill, so the texture shows unaltered; the distortion heatmap
                        // colours them, the selection a teal wash.
                        val color = when {
                            c in state.editor.selection -> UV_COLOR_SEL_FILL
                            background == 2 && state.pane != null -> state.pane.distortionColor(c)
                            else -> 0
                        }
                        if (color != 0) {
                            fill.color = color
                            state.drawIslandFill(canvas, view, c, fill)
                        }
                    }
                    // Interior edges, each with a dark copy one pixel down and right.
                    val wire = Paint().apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 0f
                    }
                    for (c in 0 until shownIslands.count) {
                        wire.color = UV_COLOR_WIRE_SHADOW
                        state.drawIslandWires(canvas, view, c, wire, density, density)
                        wire.color = if (c in state.editor.selection) UV_COLOR_SEL_WIRE else UV_COLOR_WIRE
                        state.drawIslandWires(canvas, view, c, wire, 0f, 0f)
                    }
                    // The outlines: plain, then the selection, so a highlighted outline is never overdrawn.
                    val plain = ArrayList<Float>()
                    val chosen = ArrayList<Float>()
                    for (c in 0 until shownIslands.count) state.outlineOf(c, if (c in state.editor.selection) chosen else plain)
                    strokeSegments(canvas, view, plain.toFloatArray(), 1.5f * density, UV_COLOR_BOUNDARY, 1.25f * density, paint)
                    strokeSegments(canvas, view, chosen.toFloatArray(), 3f * density, UV_COLOR_SEL_BOUNDARY, 1.75f * density, paint)
                    // The rotation protractor while an island turns.
                    if (gesture == UvGesture.TURN_ISLAND && state.editor.primary >= 0) {
                        drawDial(canvas, view, state.centroidOf(state.editor.primary), dialDegrees, density, paint)
                    }
                    // Vertex and Edge mode: the selection as teal handles.
                    if (state.editor.selectMode == 1) {
                        selVertices.forEach { state.drawHandle(canvas, view, it, 8f * density, paint) }
                    } else if (state.editor.selectMode == 2) {
                        val segments = ArrayList<Float>()
                        selEdges.forEach { (a, b) ->
                            val pa = state.uvOf(a)
                            val pb = state.uvOf(b)
                            segments += listOf(pa.x, pa.y, pb.x, pb.y)
                        }
                        strokeSegments(canvas, view, segments.toFloatArray(), 4f * density, UV_COLOR_SEL_BOUNDARY, 2f * density, paint)
                        selEdges.forEach { (a, b) ->
                            state.drawHandle(canvas, view, a, 6f * density, paint)
                            state.drawHandle(canvas, view, b, 6f * density, paint)
                        }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Text(
                text = status,
                color = OrcaTheme.colors.textDimmed,
                style = OrcaTheme.typography.body12,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (stats != null) Text(stats, color = OrcaTheme.colors.textDimmed, style = OrcaTheme.typography.body12, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

/** A gesture's view of the canvas: the map between the pane's pixels and the texture's uv (v down the screen). */
private class UvView(val width: Float, val height: Float, val panX: Float, val panY: Float, val zoom: Float) {
    private val aspect = width / max(1f, height)
    val halfW = zoom * max(aspect, 1f)
    val halfH = zoom * max(1f / aspect, 1f)

    /** uv units per pixel. */
    val uvPerPx: Float = 2f * zoom / max(1f, min(width, height))

    fun toUv(px: Offset) = Offset(panX + (2f * px.x / max(1f, width) - 1f) * halfW, panY + (2f * px.y / max(1f, height) - 1f) * halfH)

    fun x(u: Float) = (u - panX) / halfW * width / 2f + width / 2f

    fun y(v: Float) = (v - panY) / halfH * height / 2f + height / 2f

    fun rect(lo: Offset, hi: Offset) = RectF(x(lo.x), y(lo.y), x(hi.x), y(hi.y))

    /** uv to pixels, as an android Matrix. */
    fun matrix(): Matrix = Matrix().apply {
        val k = width / (2f * halfW)
        setScale(k, k)
        postTranslate(width / 2f - panX * k, height / 2f - panY * k)
    }
}

/** UVEditorCanvas's per-island buckets of an unwrap: its triangles, outline and raw bounds (set_islands()). */
private class UvIslands(val geometry: TextureUvGeometry) {
    val count: Int = (geometry.islands.maxOrNull() ?: -1) + 1
    val triangles: Array<IntArray>
    val outlines: Array<IntArray>
    val boundary: Array<IntArray>

    init {
        val tris = Array(count) { ArrayList<Int>() }
        val t = geometry.triangles
        for (i in 0 until t.size / 3) {
            val c = geometry.islands.getOrElse(t[i * 3]) { -1 }
            if (c in 0 until count) tris[c] += i
        }
        triangles = Array(count) { tris[it].toIntArray() }
        val lines = Array(count) { ArrayList<Int>() }
        val verts = Array(count) { LinkedHashSet<Int>() }
        val e = geometry.edges
        for (i in 0 until e.size / 2) {
            val a = e[i * 2]
            val b = e[i * 2 + 1]
            val c = geometry.islands.getOrElse(a) { -1 }
            if (c !in 0 until count) continue
            lines[c] += a
            lines[c] += b
            verts[c] += a
            verts[c] += b
        }
        outlines = Array(count) { lines[it].toIntArray() }
        boundary = Array(count) { verts[it].toIntArray() }
    }
}

/** What the canvas draws and picks from, as one gesture or frame sees it. */
private class Snapshot(
    val editor: TextureUvEditorMode,
    val pane: TextureUvFile?,
    val settings: TextureLayerSettings?,
    val transforms: FloatArray,
    val uvs: FloatArray?,
    val islands: UvIslands?,
) {
    private fun islandOf(vertex: Int) = islands?.geometry?.islands?.getOrElse(vertex) { -1 } ?: -1

    /** island_uv(): a raw unwrap coordinate through its island's transform. */
    fun uvOf(vertex: Int): Offset {
        val coords = uvs ?: return Offset.Zero
        val c = islandOf(vertex)
        val x = coords[vertex * 2]
        val y = coords[vertex * 2 + 1]
        if (c < 0 || c * 6 + 5 >= transforms.size) return Offset(x, y)
        val m = c * 6
        return Offset(transforms[m] * x + transforms[m + 1] * y + transforms[m + 2], transforms[m + 3] * x + transforms[m + 4] * y + transforms[m + 5])
    }

    /** content_bounds() snapped out to whole tiles while the backdrop tiles (framed_bounds()). */
    fun framedBounds(): Pair<Offset, Offset> {
        var loX = 0f
        var loY = 0f
        var hiX = 1f
        var hiY = 1f
        val count = uvs?.size?.div(2) ?: 0
        if (islands != null) {
            for (i in 0 until count) {
                val p = uvOf(i)
                loX = min(loX, p.x)
                loY = min(loY, p.y)
                hiX = max(hiX, p.x)
                hiY = max(hiY, p.y)
            }
        }
        if (settings?.tile != false) {
            loX = floor(loX)
            loY = floor(loY)
            hiX = ceil(hiX)
            hiY = ceil(hiY)
        }
        return Offset(loX, loY) to Offset(hiX, hiY)
    }

    /** island_at(): the island under the point, the selected one where islands overlap. */
    fun islandAt(u: Float, v: Float): Int {
        val buckets = islands ?: return -1
        var found = -1
        for (c in 0 until buckets.count) {
            val t = buckets.geometry.triangles
            for (i in buckets.triangles[c]) {
                if (!inTriangle(u, v, uvOf(t[i * 3]), uvOf(t[i * 3 + 1]), uvOf(t[i * 3 + 2]))) continue
                if (c in editor.selection) return c
                found = c
                break
            }
        }
        return found
    }

    /** vertex_at(): the nearest unwrapped vertex within [threshold]. */
    fun vertexAt(u: Float, v: Float, threshold: Float): Int {
        val count = uvs?.size?.div(2) ?: return -1
        var best = -1
        var bestD = threshold * threshold
        for (i in 0 until count) {
            val p = uvOf(i)
            val d = (p.x - u) * (p.x - u) + (p.y - v) * (p.y - v)
            if (d < bestD) {
                bestD = d
                best = i
            }
        }
        return best
    }

    /** edge_at(): the nearest island outline edge within [threshold]. */
    fun edgeAt(u: Float, v: Float, threshold: Float): Pair<Int, Int>? {
        val e = islands?.geometry?.edges ?: return null
        var best: Pair<Int, Int>? = null
        var bestD = threshold * threshold
        for (i in 0 until e.size / 2) {
            val a = uvOf(e[i * 2])
            val b = uvOf(e[i * 2 + 1])
            val abx = b.x - a.x
            val aby = b.y - a.y
            val l2 = abx * abx + aby * aby
            val t = if (l2 > 1e-12f) (((u - a.x) * abx + (v - a.y) * aby) / l2).coerceIn(0f, 1f) else 0f
            val dx = u - (a.x + abx * t)
            val dy = v - (a.y + aby * t)
            val d = dx * dx + dy * dy
            if (d < bestD) {
                bestD = d
                best = e[i * 2] to e[i * 2 + 1]
            }
        }
        return best
    }

    /** move_vertex_raw(): a uv delta back into the vertex's raw unwrap through its island's linear map. */
    fun moveVertexRaw(vertex: Int, du: Float, dv: Float) {
        val coords = uvs ?: return
        if (vertex < 0 || vertex * 2 + 1 >= coords.size) return
        val c = islandOf(vertex)
        var rx = du
        var ry = dv
        if (c >= 0 && c * 6 + 5 < transforms.size) {
            val m = c * 6
            val det = transforms[m] * transforms[m + 4] - transforms[m + 1] * transforms[m + 3]
            if (abs(det) > 1e-12f) {
                rx = (transforms[m + 4] * du - transforms[m + 1] * dv) / det
                ry = (-transforms[m + 3] * du + transforms[m] * dv) / det
            }
        }
        coords[vertex * 2] += rx
        coords[vertex * 2 + 1] += ry
    }

    /** The island's centroid on the canvas (island_centroid()). */
    fun centroidOf(island: Int): Offset {
        val count = uvs?.size?.div(2) ?: return Offset.Zero
        var x = 0f
        var y = 0f
        var n = 0
        for (i in 0 until count) {
            if (islandOf(i) != island) continue
            val p = uvOf(i)
            x += p.x
            y += p.y
            n++
        }
        return if (n > 0) Offset(x / n, y / n) else Offset.Zero
    }

    /** island_rotation_deg(): the island's rotation, from its transform's first column. */
    fun rotationOf(island: Int): Float {
        val m = island * 6
        if (m + 3 >= transforms.size) return 0f
        return (atan2(transforms[m + 3], transforms[m]) * 180.0 / PI).toFloat()
    }

    /** snap_correction(): what brings the dragged island's nearest outline vertex onto another island's, in uv. */
    fun snapCorrection(drag: TextureUvDrag, threshold: Float): Pair<Float, Float>? {
        val buckets = islands ?: return null
        val island = drag.island
        if (island !in 0 until buckets.count) return null
        var bestD = threshold * threshold
        var best: Pair<Float, Float>? = null
        for (mine in buckets.boundary[island]) {
            val a = uvOf(mine)
            for (other in 0 until buckets.count) {
                if (other == island) continue
                for (theirs in buckets.boundary[other]) {
                    val p = uvOf(theirs)
                    val d = (p.x - a.x) * (p.x - a.x) + (p.y - a.y) * (p.y - a.y)
                    if (d < bestD) {
                        bestD = d
                        best = (p.x - a.x) to (p.y - a.y)
                    }
                }
            }
        }
        return best
    }

    /** The island's outline edges on the canvas, four uv coordinates each. */
    fun outlineOf(island: Int, out: MutableList<Float>) {
        val lines = islands?.outlines?.getOrNull(island) ?: return
        for (i in 0 until lines.size / 2) {
            val a = uvOf(lines[i * 2])
            val b = uvOf(lines[i * 2 + 1])
            out += a.x
            out += a.y
            out += b.x
            out += b.y
        }
    }

    /** The island's triangles filled, through the canvas's own vertices. */
    fun drawIslandFill(canvas: android.graphics.Canvas, view: UvView, island: Int, paint: Paint) {
        val buckets = islands ?: return
        val t = buckets.geometry.triangles
        val tris = buckets.triangles[island]
        if (tris.isEmpty()) return
        val verts = FloatArray(tris.size * 6)
        tris.forEachIndexed { k, i ->
            for (corner in 0 until 3) {
                val p = uvOf(t[i * 3 + corner])
                verts[k * 6 + corner * 2] = view.x(p.x)
                verts[k * 6 + corner * 2 + 1] = view.y(p.y)
            }
        }
        canvas.drawVertices(android.graphics.Canvas.VertexMode.TRIANGLES, verts.size, verts, 0, null, 0, null, 0, null, 0, 0, paint)
    }

    /** The island's triangle edges as hairlines, shifted by ([dx], [dy]) pixels. */
    fun drawIslandWires(canvas: android.graphics.Canvas, view: UvView, island: Int, paint: Paint, dx: Float, dy: Float) {
        val buckets = islands ?: return
        val t = buckets.geometry.triangles
        val tris = buckets.triangles[island]
        if (tris.isEmpty()) return
        val lines = FloatArray(tris.size * 12)
        tris.forEachIndexed { k, i ->
            for (corner in 0 until 3) {
                val a = uvOf(t[i * 3 + corner])
                val b = uvOf(t[i * 3 + (corner + 1) % 3])
                val o = k * 12 + corner * 4
                lines[o] = view.x(a.x) + dx
                lines[o + 1] = view.y(a.y) + dy
                lines[o + 2] = view.x(b.x) + dx
                lines[o + 3] = view.y(b.y) + dy
            }
        }
        canvas.drawLines(lines, paint)
    }

    /** A vertex's square handle on a dark halo. */
    fun drawHandle(canvas: android.graphics.Canvas, view: UvView, vertex: Int, side: Float, paint: Paint) {
        val p = uvOf(vertex)
        val x = view.x(p.x)
        val y = view.y(p.y)
        paint.style = Paint.Style.FILL
        paint.color = UV_COLOR_HALO
        val halo = side / 2f + 2f
        canvas.drawRect(x - halo, y - halo, x + halo, y + halo, paint)
        paint.color = UV_COLOR_SEL_BOUNDARY
        canvas.drawRect(x - side / 2f, y - side / 2f, x + side / 2f, y + side / 2f, paint)
    }
}

/** The island's distortion colour (compute_uv_editor_distortion_colors()), ARGB. */
private fun TextureUvFile.distortionColor(island: Int): Int {
    val d = island * 4
    if (d + 3 >= distortion.size) return 0
    return android.graphics.Color.argb(distortion[d + 3], distortion[d], distortion[d + 1], distortion[d + 2])
}

/** point_in_triangle() */
private fun inTriangle(u: Float, v: Float, a: Offset, b: Offset, c: Offset): Boolean {
    val d1 = (u - b.x) * (a.y - b.y) - (a.x - b.x) * (v - b.y)
    val d2 = (u - c.x) * (b.y - c.y) - (b.x - c.x) * (v - c.y)
    val d3 = (u - a.x) * (c.y - a.y) - (c.x - a.x) * (v - a.y)
    val negative = d1 < 0f || d2 < 0f || d3 < 0f
    val positive = d1 > 0f || d2 > 0f || d3 > 0f
    return !(negative && positive)
}

/** rebuild_grid(): a line per tile, halved until a few cross the view, doubled while they crowd it. */
private fun drawGrid(canvas: android.graphics.Canvas, view: UvView, paint: Paint, density: Float) {
    val span = 2f * view.zoom
    var step = 1f
    while (step > 0.01f && span / step > 40f) step *= 2f
    while (span / step < 4f) step *= 0.5f
    val loX = view.panX - view.halfW - step
    val hiX = view.panX + view.halfW + step
    val loY = view.panY - view.halfH - step
    val hiY = view.panY + view.halfH + step
    val firstX = floor(loX / step).toInt()
    val lastX = ceil(hiX / step).toInt()
    val firstY = floor(loY / step).toInt()
    val lastY = ceil(hiY / step).toInt()
    if (lastX - firstX > 4000 || lastY - firstY > 4000) return
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = density
    paint.color = UV_COLOR_GRID
    for (i in firstX..lastX) canvas.drawLine(view.x(i * step), view.y(loY), view.x(i * step), view.y(hiY), paint)
    for (i in firstY..lastY) canvas.drawLine(view.x(loX), view.y(i * step), view.x(hiX), view.y(i * step), paint)
}

/** draw_stroke(): segments [width] pixels wide on a dark halo [halo] wider each side, square capped. */
private fun strokeSegments(canvas: android.graphics.Canvas, view: UvView, uv: FloatArray, width: Float, color: Int, halo: Float, paint: Paint) {
    if (uv.isEmpty()) return
    val px = FloatArray(uv.size) { i -> if (i % 2 == 0) view.x(uv[i]) else view.y(uv[i]) }
    paint.style = Paint.Style.STROKE
    paint.strokeCap = Paint.Cap.SQUARE
    paint.strokeWidth = width + 2f * halo
    paint.color = UV_COLOR_HALO
    canvas.drawLines(px, paint)
    paint.strokeWidth = width
    paint.color = color
    canvas.drawLines(px, paint)
    paint.strokeCap = Paint.Cap.BUTT
}

/** rebuild_rotation_dial(): a ring with a tick every 15 degrees and a needle at the island's angle. */
private fun drawDial(canvas: android.graphics.Canvas, view: UvView, centre: Offset, degrees: Float, density: Float, paint: Paint) {
    val cx = view.x(centre.x)
    val cy = view.y(centre.y)
    val radius = 90f * density
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 2f * density
    paint.color = UV_COLOR_DIAL
    canvas.drawCircle(cx, cy, radius, paint)
    for (d in 0 until 360 step 15) {
        val cardinal = d % 90 == 0
        val a = d * PI.toFloat() / 180f
        val r0 = radius * if (cardinal) 0.80f else 0.90f
        val r1 = radius * if (cardinal) 1.08f else 1.0f
        canvas.drawLine(cx + r0 * cos(a), cy + r0 * sin(a), cx + r1 * cos(a), cy + r1 * sin(a), paint)
    }
    val a = degrees * PI.toFloat() / 180f
    canvas.drawLine(cx, cy, cx + radius * 1.12f * cos(a), cy + radius * 1.12f * sin(a), paint)
}

/** update_uv_editor()'s checker background: 8 squares a tile, in softened greys. */
private fun checkerBitmap(): Bitmap {
    val tex = 512
    val cell = tex / 8
    val pixels = IntArray(tex * tex) { i ->
        val g = if ((i % tex / cell + i / tex / cell) and 1 == 1) 205 else 70
        android.graphics.Color.rgb(g, g, g)
    }
    return Bitmap.createBitmap(pixels, tex, tex, Bitmap.Config.ARGB_8888)
}

/** SNAP_PIXELS: how close a vertex, an edge or a neighbour's outline has to come before it is picked or stuck to. */
private const val SNAP_PX = 28f

// UVEditorCanvas's colours.
private val UV_COLOR_BG = android.graphics.Color.argb(1f, 0.16f, 0.16f, 0.16f)
private val UV_COLOR_OUTSIDE = android.graphics.Color.argb(0.72f, 0.16f, 0.16f, 0.16f)
private val UV_COLOR_GRID = android.graphics.Color.argb(0.08f, 1f, 1f, 1f)
private val UV_COLOR_HALO = android.graphics.Color.argb(1f, 0.06f, 0.06f, 0.07f)
private val UV_COLOR_TILE_OUTLINE = android.graphics.Color.argb(1f, 0.70f, 0.70f, 0.72f)
private val UV_COLOR_WIRE = android.graphics.Color.argb(0.30f, 1f, 1f, 1f)
private val UV_COLOR_WIRE_SHADOW = android.graphics.Color.argb(0.35f, 0f, 0f, 0f)
private val UV_COLOR_BOUNDARY = android.graphics.Color.argb(1f, 0.93f, 0.93f, 0.94f)
private val UV_COLOR_SEL_FILL = android.graphics.Color.argb(0.24f, 0.15f, 0.85f, 0.75f)
private val UV_COLOR_SEL_WIRE = android.graphics.Color.argb(0.55f, 0.55f, 1f, 0.92f)
private val UV_COLOR_SEL_BOUNDARY = android.graphics.Color.argb(1f, 0.16f, 0.90f, 0.78f)
private val UV_COLOR_DIAL = android.graphics.Color.argb(0.9f, 1f, 0.85f, 0.2f)

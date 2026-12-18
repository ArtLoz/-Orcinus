package app.orcinus.shadow.feature.prepare

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonSize
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaIconButton
import app.orcinus.shadow.core.designsystem.component.OrcaSheet
import app.orcinus.shadow.core.designsystem.component.textLocale
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.PaintState
import app.orcinus.shadow.core.model.PaintTool
import app.orcinus.shadow.core.model.TextureBlend
import app.orcinus.shadow.core.model.TextureCamera
import app.orcinus.shadow.core.model.TextureImageAdjust
import app.orcinus.shadow.core.model.TextureLayerSettings
import app.orcinus.shadow.core.model.TextureLayerState
import app.orcinus.shadow.core.model.TextureLibraryEntry
import app.orcinus.shadow.core.model.TextureProjection
import app.orcinus.shadow.core.model.TextureStackOptions
import app.orcinus.shadow.core.model.TextureTileMethod
import app.orcinus.shadow.core.model.TextureViewKind
import app.orcinus.shadow.core.ui.orca.orcaString
import app.orcinus.shadow.core.ui.orca.orcaText
import app.orcinus.shadow.render.scene.TextureAdjustTouch
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.orcinus.shadow.core.designsystem.R as DesignR

/** What the texture displacement tool's window does with it (GLGizmoTextureDisplacement). */
internal class TextureActions(
    /** The library sheet for the layer at a slot, -1 for a new layer, null to close it. */
    val pick: (Int?) -> Unit = {},
    val choose: (path: String) -> Unit = {},
    /** "Import": the document picker for an image. */
    val import: () -> Unit = {},
    val removeUserTexture: (path: String) -> Unit = {},
    val select: (slot: Int) -> Unit = {},
    val remove: (slot: Int) -> Unit = {},
    val move: (slot: Int, up: Boolean) -> Unit = { _, _ -> },
    /** A layer's settings, kept with the object once committed. */
    val setLayer: (TextureLayerSettings, commit: Boolean) -> Unit = { _, _ -> },
    /** A slider let go: the layer's settings as they are now, kept with the object. */
    val commitLayer: (slot: Int) -> Unit = {},
    val setQuality: (refineMm: Double, budgetK: Int, commit: Boolean) -> Unit = { _, _, _ -> },
    /** A quality slider let go: the quality as it is now, kept with the object. */
    val commitQuality: () -> Unit = {},
    val togglePreview: () -> Unit = {},
    val bake: () -> Unit = {},
    val stop: () -> Unit = {},
    /** The header's Standard / Pro. */
    val setPro: (Boolean) -> Unit = {},
    /** "Select whole model" */
    val selectWholeModel: () -> Unit = {},
    /** Pro mode's "Result", kept with the object once committed. */
    val setOptions: (TextureStackOptions, commit: Boolean) -> Unit = { _, _ -> },
    val commitOptions: () -> Unit = {},
    /** Pro mode's subdivision and remesh controls; the subdivision's preview follows them once committed. */
    val setMesh: (TextureMeshControls, commit: Boolean) -> Unit = { _, _ -> },
    val commitMesh: () -> Unit = {},
    /** "Preview subdivision" / "Hide preview". */
    val toggleSubdivision: () -> Unit = {},
    val subdivide: () -> Unit = {},
    val remesh: () -> Unit = {},
    /** "Smooth baked mesh now" */
    val smooth: () -> Unit = {},
    /** The active layer's Mapping; "From view" captures the view of the camera as it is chosen. */
    val setMapping: (TextureProjection, TextureCamera?) -> Unit = { _, _ -> },
    /** "Capture current view" */
    val captureView: (TextureCamera) -> Unit = {},
    /** "Project only on visible", which paints what the camera sees once on. */
    val setProjectOnlyVisible: (Boolean, TextureCamera?) -> Unit = { _, _ -> },
    /** "Projection frame", its opacity, "Apply projection frame" and the frame's "Clear". */
    val toggleFrame: () -> Unit = {},
    val setFrame: (TextureProjectionFrame) -> Unit = {},
    val applyFrame: (TextureCamera) -> Unit = {},
    val clearFrame: () -> Unit = {},
    /** The image-adjustment panel of a layer: opened, its sliders, Cancel and "Save as copy". */
    val openAdjust: (slot: Int) -> Unit = {},
    val setAdjust: (TextureImageAdjust, commit: Boolean) -> Unit = { _, _ -> },
    val commitAdjust: () -> Unit = {},
    val closeAdjust: () -> Unit = {},
    val saveAdjust: () -> Unit = {},
    /** A layer dragged in the list to the place [to] in the stack's order (move_texture_layer()). */
    val moveTo: (slot: Int, to: Int) -> Unit = { _, _ -> },
    /** The View row's "Auto" and "Wireframe". */
    val setAutoUpdate: (Boolean) -> Unit = {},
    val toggleWireframe: () -> Unit = {},
    /** "Adjust placement", and the placement its handle on the model leaves the texture in. */
    val toggleAdjustPlacement: () -> Unit = {},
    val adjustPlacement: (TextureAdjustTouch) -> Unit = {},
    /** The finger that painted let go. */
    val endStroke: () -> Unit = {},
    /** The View row's "Fast", "Checker" and "Distortion": picked, or picked again to put away. */
    val setView: (TextureViewKind) -> Unit = {},
    /** "Open UV editor" */
    val openUvEditor: () -> Unit = {},
    /** The UV editor's pane. */
    val uv: TextureUvActions = TextureUvActions(),
) {
    companion object {
        val NONE = TextureActions()
    }
}

/**
 * GLGizmoTextureDisplacement's window: Standard or Pro; whether the finger
 * paints the active layer or erases it, with the brush (circle or sphere),
 * faces or a connected area, "Select whole model" and "Erase whole model";
 * the texture layers, each with its texture, how far it is painted, Move up /
 * Move down and Remove, a long press and drag to put it elsewhere in the
 * stack, and "+ Add layer"; the active layer's settings with its colours,
 * its mapping (the view projection and its frame), "Adjust placement" and
 * "Adjust image"; the View row ("Normal", "Fast", "Checker", "Distortion",
 * "Wireframe" and "Auto"); in Pro
 * mode the mesh preparation (Subdivision, Remeshing)
 * and the stack's Result; the default pipeline's quality; and Bake with its
 * progress, Stop and what it will make. Settings apply once a slider is let
 * go, as the gizmo bakes them. [camera] is the 3D view's, which the view
 * projection is seen from.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TextureDisplacementPanel(
    painting: PaintingMode,
    actions: TextureActions,
    paintingActions: PaintingActions,
    camera: () -> TextureCamera? = { null },
) {
    val texture = painting.texture ?: return
    val colors = OrcaTheme.colors
    val busy = texture.busy
    PaintingPanelFrame(
        orcaString("Texture displacement"),
        orcaString("Done"),
        paintingActions.close,
        // Paint with the window folded, then Bake (or stop it) without unfolding it.
        folded = {
            if (texture.progress != null) {
                OrcaButton(orcaString("Stop"), size = OrcaButtonSize.Compact, style = OrcaButtonStyle.Regular, onClick = actions.stop)
            } else {
                OrcaButton(
                    text = orcaString("Bake", "Texture Displacement"),
                    size = OrcaButtonSize.Compact,
                    style = OrcaButtonStyle.Regular,
                    enabled = !busy && texture.painted,
                    onClick = actions.bake,
                )
            }
        },
    ) {
        // Standard / Pro is a mode, not an option.
        PaintingChoices(
            listOf(false to orcaString("Standard", "Mode"), true to orcaString("Pro")),
            selected = texture.options.pro,
            onSelect = { if (!busy) actions.setPro(it) },
        )
        Heading(orcaString("Paint"))
        val active = texture.active
        if (active == null) {
            Text(orcaString("add a layer to paint"), color = colors.textDimmed, style = OrcaTheme.typography.body12)
        }
        PaintingChoices(
            listOf(PaintState.ENFORCER to orcaString("Paint"), PaintState.NONE to orcaString("Erase")),
            selected = painting.state,
            onSelect = paintingActions.setState,
        )
        PaintingChoices(
            listOf(
                PaintTool.CIRCLE to orcaString("Circle"),
                PaintTool.BRUSH to orcaString("Sphere"),
                PaintTool.TRIANGLE to orcaString("Face"),
                PaintTool.FILL to orcaString("Connected area"),
            ),
            selected = painting.tool,
            onSelect = paintingActions.setTool,
        )
        when (painting.tool) {
            PaintTool.FILL -> PaintingSlider(
                label = orcaString("Smart fill angle"),
                value = painting.fillAngle.toFloat(),
                range = 0f..90f,
                text = String.format(textLocale(), "%.0f°", painting.fillAngle),
                onChange = { paintingActions.setFillAngle(it.toDouble()) },
            )
            PaintTool.TRIANGLE -> Text(orcaString("Click a triangle to paint it"), color = colors.textDimmed, style = OrcaTheme.typography.body12)
            else -> PaintingSlider(
                label = orcaString("Brush size"),
                value = painting.radius.toFloat(),
                range = painting.radiusMin.toFloat()..8f,
                text = String.format(textLocale(), "%.2f", painting.radius),
                onChange = { paintingActions.setRadius(it.toDouble()) },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Whole model: paint every face with the active layer, or clear its paint from all of them.
            OrcaButton(
                text = orcaString("Select whole model"),
                size = OrcaButtonSize.Compact,
                style = OrcaButtonStyle.Regular,
                enabled = !busy && active != null,
                onClick = actions.selectWholeModel,
            )
            OrcaButton(
                text = orcaString("Erase whole model"),
                size = OrcaButtonSize.Compact,
                style = OrcaButtonStyle.Regular,
                enabled = !busy && active?.painted == true,
                onClick = paintingActions.clear,
            )
        }

        Heading(orcaString("Texture layers"))
        LayerList(texture, enabled = !busy, actions = actions)
        OrcaButton(
            text = "+  " + orcaString("Add layer"),
            size = OrcaButtonSize.Compact,
            style = OrcaButtonStyle.Regular,
            enabled = !busy && texture.layers.size < MAX_LAYERS,
            onClick = { actions.pick(-1) },
        )
        if (active != null) {
            LayerSettings(texture, active, base = texture.layers.firstOrNull()?.settings?.slot == active.settings.slot, enabled = !busy, actions = actions, camera = camera)
        }

        // The View row: the real geometry ("Normal"), the relief only shaded on ("Fast"), a test grid
        // through the unwrap ("Checker") and its stretch ("Distortion"), the mesh's edges over what is on
        // screen ("Wireframe", independent of the view), and whether the view follows a slider as it moves ("Auto").
        Heading(orcaString("View"))
        // Checker and Distortion both draw the unwrap, so they mean something only for a layer mapped with
        // Unwrap (LSCM): faded otherwise, and a tap says why rather than showing nothing.
        val uvViewNa = when {
            active == null -> orcaString("Add a layer first.")
            !texture.unwrapLayer -> orcaString("Only for a layer mapped with Unwrap (LSCM) - set the active layer's Mapping to Unwrap to use this view.")
            else -> null
        }
        var viewNote by remember(uvViewNa) { mutableStateOf<String?>(null) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OrcaButton(
                text = orcaString("Normal"),
                size = OrcaButtonSize.Compact,
                style = if (texture.normalView) OrcaButtonStyle.Confirm else OrcaButtonStyle.Regular,
                enabled = (!busy || texture.normalView) && (texture.painted || texture.normalView),
                onClick = actions.togglePreview,
            )
            OrcaButton(
                text = orcaString("Fast"),
                size = OrcaButtonSize.Compact,
                style = if (texture.shadedView == TextureViewKind.FAST) OrcaButtonStyle.Confirm else OrcaButtonStyle.Regular,
                enabled = (!busy || texture.shadedView == TextureViewKind.FAST) && active != null,
                onClick = { actions.setView(TextureViewKind.FAST) },
            )
            for ((kind, label) in listOf(TextureViewKind.CHECKER to orcaString("Checker"), TextureViewKind.DISTORTION to orcaString("Distortion"))) {
                OrcaButton(
                    text = label,
                    size = OrcaButtonSize.Compact,
                    style = if (texture.shadedView == kind) OrcaButtonStyle.Confirm else OrcaButtonStyle.Regular,
                    enabled = !busy || texture.shadedView == kind,
                    onClick = { if (uvViewNa != null) viewNote = uvViewNa else actions.setView(kind) },
                    modifier = Modifier.alpha(if (uvViewNa != null) 0.45f else 1f),
                )
            }
            OrcaButton(
                text = orcaString("Wireframe"),
                size = OrcaButtonSize.Compact,
                style = if (texture.wireframe) OrcaButtonStyle.Confirm else OrcaButtonStyle.Regular,
                onClick = actions.toggleWireframe,
            )
        }
        viewNote?.let { Dimmed(it) }
        PaintingCheck(orcaString("Auto"), texture.autoUpdate) { actions.setAutoUpdate(it) }
        // Mesh preparation: Pro only. Standard pins all of it and runs it from Bake.
        if (texture.options.pro) MeshPreparation(texture, enabled = !busy, actions = actions)
        Quality(texture, enabled = !busy, actions = actions)

        val progress = texture.progress
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                color = colors.accent,
                trackColor = colors.border,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 8.dp),
        ) {
            if (progress != null) {
                Text(
                    text = orcaString(if (texture.baking) "Baking..." else "Preparing..."),
                    color = colors.onCanvasPanel,
                    style = OrcaTheme.typography.body12,
                    modifier = Modifier.weight(1f),
                )
                OrcaButton(orcaString("Stop"), size = OrcaButtonSize.Compact, style = OrcaButtonStyle.Regular, onClick = actions.stop)
            } else {
                if (!texture.painted) {
                    Text(orcaString("Nothing is painted yet."), color = colors.textDimmed, style = OrcaTheme.typography.body12, modifier = Modifier.weight(1f))
                }
                OrcaButton(
                    text = orcaString("Bake", "Texture Displacement"),
                    size = OrcaButtonSize.Compact,
                    enabled = !busy && texture.painted,
                    onClick = actions.bake,
                )
            }
        }
        BakeNote(texture)
    }
    texture.picking?.let { slot -> TextureLibrarySheet(texture.library, slot, actions) }
}

@Composable
private fun Heading(text: String) {
    Text(
        text = text,
        color = OrcaTheme.colors.onCanvasPanel,
        style = OrcaTheme.typography.head12,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun Dimmed(text: String) {
    Text(text, color = OrcaTheme.colors.textDimmed, style = OrcaTheme.typography.body12)
}

/**
 * The layer list: each layer a row. A long press picks a row up and a drag
 * carries it; dropped on another layer it takes that layer's place and the
 * layers between shift over by one (move_texture_layer()), so it lands above
 * the layer when it moves up and below it when it moves down - a line on that
 * side shows where. The arrows move it the same way.
 */
@Composable
private fun LayerList(texture: TextureToolMode, enabled: Boolean, actions: TextureActions) {
    val layers = texture.layers
    val accent = OrcaTheme.colors.accent
    // The row picked up, by its place in the list, and how far the finger has carried it.
    var dragged by remember { mutableStateOf<Int?>(null) }
    var carried by remember { mutableFloatStateOf(0f) }
    // Where each row stands in the list and how tall it is, as laid out.
    val tops = remember { mutableStateMapOf<Int, Float>() }
    val heights = remember { mutableStateMapOf<Int, Int>() }
    val current by rememberUpdatedState(layers)
    val move by rememberUpdatedState(actions.moveTo)
    // The layer under the middle of the row carried, the one it is dropped on.
    fun targetOf(from: Int): Int? {
        val middle = (tops[from] ?: return null) + carried + (heights[from] ?: 0) / 2f
        return current.indices.firstOrNull { index ->
            val top = tops[index] ?: return@firstOrNull false
            middle >= top && middle < top + (heights[index] ?: 0)
        }
    }
    val target = dragged?.let(::targetOf)
    Column(Modifier.fillMaxWidth()) {
        layers.forEachIndexed { index, layer ->
            val lifted = dragged == index
            val from = dragged
            // The line on the side the carried layer lands: below the target when it moves down, above when up.
            val dropLine = if (from != null && target == index && target != from) (if (from < index) 1 else -1) else 0
            LayerRow(
                layer = layer,
                active = layer.settings.slot == texture.activeSlot,
                first = index == 0,
                last = index == layers.lastIndex,
                enabled = enabled,
                actions = actions,
                modifier = Modifier
                    .onGloballyPositioned { coordinates ->
                        if (!lifted) {
                            tops[index] = coordinates.positionInParent().y
                            heights[index] = coordinates.size.height
                        }
                    }
                    .zIndex(if (lifted) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (lifted) carried else 0f
                        alpha = if (lifted) 0.65f else 1f
                    }
                    .drawWithContent {
                        drawContent()
                        if (dropLine != 0) {
                            val y = if (dropLine > 0) size.height + 1.dp.toPx() else -1.dp.toPx()
                            drawLine(accent, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                        }
                    }
                    .pointerInput(enabled, index) {
                        if (!enabled) return@pointerInput
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                dragged = index
                                carried = 0f
                            },
                            onDragEnd = {
                                val to = targetOf(index)
                                val slot = current.getOrNull(index)?.settings?.slot
                                dragged = null
                                carried = 0f
                                // Dropped on another layer: move_to = its index, plus one when moving down.
                                if (to != null && to != index && slot != null) move(slot, to + if (index < to) 1 else 0)
                            },
                            onDragCancel = {
                                dragged = null
                                carried = 0f
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                carried += amount.y
                            },
                        )
                    },
            )
        }
    }
}

/** A layer of the stack: its texture, name and depth (or "not painted"), and its buttons; a tap makes it the one painted. */
@Composable
private fun LayerRow(
    layer: TextureLayerState,
    active: Boolean,
    first: Boolean,
    last: Boolean,
    enabled: Boolean,
    actions: TextureActions,
    modifier: Modifier = Modifier,
) {
    val colors = OrcaTheme.colors
    val slot = layer.settings.slot
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .border(1.dp, if (active) colors.accent else colors.border, OrcaTheme.shapes.control)
            .clickable(enabled = enabled) { actions.select(slot) }
            .padding(4.dp),
    ) {
        Thumbnail(layer.image?.value, 32.dp, Modifier.clickable(enabled = enabled) { actions.pick(slot) })
        Text(
            text = layerName(layer.settings),
            color = colors.onCanvasPanel,
            style = OrcaTheme.typography.body12,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp),
        )
        Text(
            text = if (layer.painted) String.format(textLocale(), "%.3f mm", layer.settings.depth) else orcaString("not painted"),
            color = colors.textDimmed,
            style = OrcaTheme.typography.body12,
        )
        OrcaIconButton(
            icon = DesignR.drawable.orca_texture_displacement_move_up,
            contentDescription = orcaString("Move up"),
            onClick = { actions.move(slot, true) },
            enabled = enabled && !first,
            tint = colors.onCanvasPanel,
        )
        OrcaIconButton(
            icon = DesignR.drawable.orca_texture_displacement_move_down,
            contentDescription = orcaString("Move down"),
            onClick = { actions.move(slot, false) },
            enabled = enabled && !last,
            tint = colors.onCanvasPanel,
        )
        OrcaIconButton(
            icon = DesignR.drawable.orca_cross,
            contentDescription = orcaString("Remove"),
            onClick = { actions.remove(slot) },
            enabled = enabled,
            tint = colors.onCanvasPanel,
        )
    }
}

/** The active layer's card: how the texture is mapped and how far it moves the surface, and its image's adjustment. */
@Composable
private fun LayerSettings(
    texture: TextureToolMode,
    layer: TextureLayerState,
    base: Boolean,
    enabled: Boolean,
    actions: TextureActions,
    camera: () -> TextureCamera?,
) {
    val settings = layer.settings
    val set = { changed: TextureLayerSettings -> actions.setLayer(changed, false) }
    // A tap on a slider sets and lets go in one frame: what is kept is read from the state, not from this frame.
    val commit = { actions.commitLayer(settings.slot) }
    Heading(layerName(settings))
    // "Adjust image": brightness, contrast, sharpness, blur and hue, shown on the image as they are set.
    val adjusting = texture.adjusting?.takeIf { it.slot == settings.slot }
    if (adjusting != null) {
        ImageAdjustment(adjusting, hasColor = layer.hasColor, actions = actions)
    } else {
        OrcaButton(
            text = orcaString("Adjust image"),
            size = OrcaButtonSize.Compact,
            style = OrcaButtonStyle.Regular,
            enabled = enabled && layer.image != null,
            onClick = { actions.openAdjust(settings.slot) },
        )
    }
    LayerSlider(orcaString("Depth"), settings.depth, 0.01..10.0, "%.3f mm", enabled, { set(settings.copy(depth = it)) }, commit)
    // Mapped by the model's own UV layout there is no millimetre scale to set: the layout is the placement.
    LayerSlider(
        orcaString("Tile size"),
        settings.tileSize,
        0.2..200.0,
        "%.2f mm",
        enabled && settings.projection != TextureProjection.MODEL_UV,
        { set(settings.copy(tileSize = it)) },
        commit,
    )
    LayerSlider(orcaString("Rotation"), settings.rotation, 0.0..360.0, "%.0f°", enabled, { set(settings.copy(rotation = it)) }, commit)
    LayerSlider(orcaString("Midlevel"), settings.midlevel, 0.0..10.0, "%.2f", enabled, { set(settings.copy(midlevel = it)) }, commit)
    if (settings.midlevel > 0.0 && settings.depth > 1.0) Warning(orcaString("Deep inward displacement may self-intersect."))
    LayerSlider(orcaString("Smoothing"), settings.smoothing, 0.0..1.0, "%.2f", enabled, { set(settings.copy(smoothing = it)) }, commit)
    PaintingCheck(orcaString("Edge fade"), settings.edgeFade) { actions.setLayer(settings.copy(edgeFade = it), true) }
    if (settings.edgeFade) {
        // The edge fade's reach, a slider of its own without a label ("##edge_amount").
        LayerSlider("", settings.edgeFadeAmount, 0.02..1.0, "%.2f", enabled, { set(settings.copy(edgeFadeAmount = it)) }, commit)
    }
    PaintingCheck(orcaString("Invert"), settings.invert) { actions.setLayer(settings.copy(invert = it), true) }
    // "Colors": only a texture that has colour has any to give - offered, but faded, with the reason, on a grey one.
    Box(Modifier.alpha(if (layer.hasColor) 1f else 0.4f)) {
        PaintingCheck(orcaString("Colors"), settings.color && layer.hasColor) { if (enabled && layer.hasColor) actions.setLayer(settings.copy(color = it), true) }
    }
    if (!layer.hasColor) {
        Dimmed(orcaString("This texture is a grayscale height map, so it has no colors to apply. Import a color image to use this."))
    } else if (settings.color) {
        // The rest of colour belongs to the whole stack, so it shows under the layer that turned colour on.
        ColorMixing(texture, enabled, actions)
    }
    Text(orcaString("Mapping", "Texture Displacement"), color = OrcaTheme.colors.textDimmed, style = OrcaTheme.typography.body12)
    // One choice per TextureProjectionMethod, in the enum's order; only a model with a UV channel can be mapped by it.
    PaintingChoices(
        listOfNotNull(
            TextureProjection.TRIPLANAR to orcaString("Triplanar (blended)"),
            TextureProjection.CYLINDRICAL to orcaString("Cylindrical"),
            TextureProjection.SPHERICAL to orcaString("Spherical"),
            TextureProjection.LSCM to orcaString("Unwrap (LSCM)"),
            TextureProjection.VIEW_PROJECTED to orcaString("From view"),
            (TextureProjection.MODEL_UV to orcaString("Model UV")).takeIf { texture.hasModelUv || settings.projection == TextureProjection.MODEL_UV },
        ),
        selected = settings.projection,
        onSelect = { if (enabled && it != settings.projection) actions.setMapping(it, camera()) },
    )
    if (settings.projection == TextureProjection.LSCM) {
        // Unwrap and everything that edits it live in the UV editor's pane, next to the islands they change.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OrcaButton(
                text = orcaString("Open UV editor"),
                size = OrcaButtonSize.Compact,
                style = OrcaButtonStyle.Regular,
                enabled = enabled,
                onClick = actions.openUvEditor,
            )
            val islands = texture.uvIslands
            Dimmed(
                if (islands < 0) {
                    orcaString("Not unwrapped yet")
                } else {
                    orcaText(OrcaText("%1% island", listOf(islands.toString()), msgidPlural = "%1% islands", count = islands.toLong()))
                },
            )
        }
    }
    if (settings.projection == TextureProjection.VIEW_PROJECTED) ViewProjection(texture, settings, enabled, actions, camera)
    PaintingCheck(orcaString("Tile"), settings.tile) { actions.setLayer(settings.copy(tile = it), true) }
    if (settings.tile) {
        PaintingChoices(
            listOf(TextureTileMethod.REPEAT to orcaString("Repeat"), TextureTileMethod.MIRRORED_REPEAT to orcaString("Mirrored repeat")),
            selected = settings.tileMethod,
            onSelect = { actions.setLayer(settings.copy(tileMethod = it), true) },
        )
    }
    Text(orcaString("Blend"), color = OrcaTheme.colors.textDimmed, style = OrcaTheme.typography.body12)
    if (base) {
        Text(orcaString("The base layer has nothing beneath it to combine with, so it always adds."), color = OrcaTheme.colors.textDimmed, style = OrcaTheme.typography.body12)
    } else {
        PaintingChoices(
            listOf(
                TextureBlend.ADD to orcaString("Add", "Texture Displacement"),
                TextureBlend.OVERRIDE to orcaString("Override", "Texture Displacement"),
                TextureBlend.SUBTRACT to orcaString("Subtract", "Texture Displacement"),
                TextureBlend.MULTIPLY to orcaString("Multiply", "Texture Displacement"),
                TextureBlend.DIVIDE to orcaString("Divide"),
            ),
            selected = settings.blend,
            onSelect = { actions.setLayer(settings.copy(blend = it), true) },
        )
    }
    // Placement on the model: a handle on the active layer's paint moves the texture; two fingers on it scale and turn it.
    OrcaButton(
        text = orcaString("Adjust placement"),
        size = OrcaButtonSize.Compact,
        style = if (texture.adjustPlacement) OrcaButtonStyle.Confirm else OrcaButtonStyle.Regular,
        enabled = enabled || texture.adjustPlacement,
        onClick = actions.toggleAdjustPlacement,
    )
    if (texture.adjustPlacement) Dimmed(orcaString("Adjust placement - drag the handle on the model to move the texture"))
    if (texture.adjustNeedsPaint) Warning(orcaString("Paint something with this layer first."))
}

/**
 * The colour card of a colouring layer: "Mix filaments", how many "Mixed
 * colors" a bake may add (as many as there are filament slots left) with the
 * printable colours they make, and "Denoise". Each is the stack's.
 */
@Composable
private fun ColorMixing(texture: TextureToolMode, enabled: Boolean, actions: TextureActions) {
    val options = texture.options
    PaintingCheck(orcaString("Mix filaments"), options.colorMix) { if (enabled) actions.setOptions(options.copy(colorMix = it), true) }
    if (options.colorMix) {
        val most = texture.maxMixes.coerceAtLeast(1)
        PaintingSlider(
            label = orcaString("Mixed colors"),
            value = options.colorMixCount.coerceIn(1, most).toFloat(),
            range = 1f..max(2, most).toFloat(),
            text = options.colorMixCount.toString(),
            onChange = { actions.setOptions(options.copy(colorMixCount = it.roundToInt().coerceIn(1, most)), false) },
            enabled = enabled,
            onFinished = actions.commitOptions,
        )
        val filaments = texture.colorFilaments
        val printable = texture.printableColors
        // TRN The %2% part of "%1% printable colors %2%"; %1% is the number of filaments.
        val fromFilaments = orcaText(OrcaText("from %1% filament", listOf(filaments.toString()), msgidPlural = "from %1% filaments", count = filaments.toLong()))
        Dimmed(
            orcaText(
                OrcaText("%1% printable color %2%", listOf(printable.toString(), fromFilaments), msgidPlural = "%1% printable colors %2%", count = printable.toLong()),
            ),
        )
    }
    PaintingSlider(
        label = orcaString("Denoise"),
        value = options.colorDespeckle.toFloat(),
        range = 0f..6f,
        text = options.colorDespeckle.toString(),
        onChange = { actions.setOptions(options.copy(colorDespeckle = it.roundToInt()), false) },
        enabled = enabled,
        onFinished = actions.commitOptions,
    )
}

/**
 * The "From view" mapping: "Capture current view", "Project only on
 * visible", the projection frame with its opacity and "Apply projection
 * frame", and the frame's placement with its "Clear".
 */
@Composable
private fun ViewProjection(
    texture: TextureToolMode,
    settings: TextureLayerSettings,
    enabled: Boolean,
    actions: TextureActions,
    camera: () -> TextureCamera?,
) {
    OrcaButton(
        orcaString("Capture current view"),
        size = OrcaButtonSize.Compact,
        style = OrcaButtonStyle.Regular,
        enabled = enabled,
        onClick = { camera()?.let(actions.captureView) },
    )
    PaintingCheck(orcaString("Project only on visible"), texture.projectOnlyVisible) { if (enabled) actions.setProjectOnlyVisible(it, camera()) }
    val frame = texture.frame
    PaintingCheck(orcaString("Projection frame"), frame != null) { actions.toggleFrame() }
    if (frame != null) {
        PaintingSlider(
            label = orcaString("Opacity"),
            value = frame.opacity.toFloat(),
            range = 20f..255f,
            text = frame.opacity.toString(),
            onChange = { actions.setFrame(frame.copy(opacity = it.roundToInt())) },
        )
        OrcaButton(
            orcaString("Apply projection frame"),
            size = OrcaButtonSize.Compact,
            style = OrcaButtonStyle.Regular,
            enabled = enabled && frame.rect != null,
            onClick = { camera()?.let(actions.applyFrame) },
        )
    }
    if (settings.viewProjective) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dimmed(orcaString("Placed by projection frame."))
            OrcaButton(orcaString("Clear"), size = OrcaButtonSize.Compact, style = OrcaButtonStyle.Regular, enabled = enabled, onClick = actions.clearFrame)
        }
    }
}

/**
 * render_image_adjust_window(): the layer's image as the sliders adjust it,
 * the sliders, and Cancel or "Save as copy". The model follows on release
 * while its "Normal" view shows.
 */
@Composable
private fun ImageAdjustment(adjusting: TextureImageAdjusting, hasColor: Boolean, actions: TextureActions) {
    val adjust = adjusting.adjust
    val set = { changed: TextureImageAdjust -> actions.setAdjust(changed, false) }
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, OrcaTheme.colors.border, OrcaTheme.shapes.control)
            .padding(6.dp),
    ) {
        Text(orcaString("Adjust image"), color = OrcaTheme.colors.onCanvasPanel, style = OrcaTheme.typography.head12)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Thumbnail(adjusting.image?.value, 160.dp, contentScale = ContentScale.Fit)
        }
        LayerSlider(orcaString("Brightness"), adjust.brightness, -1.0..1.0, "%.2f", true, { set(adjust.copy(brightness = it)) }, actions.commitAdjust)
        LayerSlider(orcaString("Contrast"), adjust.contrast, -1.0..1.0, "%.2f", true, { set(adjust.copy(contrast = it)) }, actions.commitAdjust)
        LayerSlider(orcaString("Sharpness"), adjust.sharpness, 0.0..1.0, "%.2f", true, { set(adjust.copy(sharpness = it)) }, actions.commitAdjust)
        LayerSlider(orcaString("Blur"), adjust.blur, 0.0..1.0, "%.2f", true, { set(adjust.copy(blur = it)) }, actions.commitAdjust)
        // Grey has no hue to turn: disabled with the reason given.
        LayerSlider(orcaString("Hue"), adjust.hue, -180.0..180.0, "%.0f°", hasColor, { set(adjust.copy(hue = it)) }, actions.commitAdjust)
        if (!hasColor) Dimmed(orcaString("This texture is grayscale, so it has no hue to shift."))
        Dimmed(
            orcaString(
                "The model updates when you release a slider. Save as copy writes the adjusted image to your texture library and points this layer at it.",
            ),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            OrcaButton(orcaString("Reset"), size = OrcaButtonSize.Compact, style = OrcaButtonStyle.Regular, onClick = { actions.setAdjust(TextureImageAdjust(), true) })
            OrcaButton(orcaString("Cancel"), size = OrcaButtonSize.Compact, style = OrcaButtonStyle.Regular, onClick = actions.closeAdjust)
            // Nothing to save until a slider has actually moved.
            OrcaButton(orcaString("Save as copy"), size = OrcaButtonSize.Compact, enabled = !adjust.identity, onClick = actions.saveAdjust)
        }
    }
}

/**
 * Pro mode's mesh preparation: Subdivision (the painted area only, following
 * the texture's detail, or the whole model in steps) with its preview,
 * Remeshing, and the stack's Result.
 */
@Composable
private fun MeshPreparation(texture: TextureToolMode, enabled: Boolean, actions: TextureActions) {
    val mesh = texture.mesh
    val set = { changed: TextureMeshControls -> actions.setMesh(changed, false) }
    Heading(orcaString("Subdivision"))
    PaintingCheck(orcaString("Only painted area (adaptive)"), mesh.adaptive) { actions.setMesh(mesh.copy(adaptive = it), true) }
    if (mesh.adaptive) {
        PaintingCheck(orcaString("Follow texture detail"), mesh.feature) { actions.setMesh(mesh.copy(feature = it), true) }
        // The edge-length target is a baseline in both modes.
        LayerSlider(
            orcaString(if (mesh.feature) "Max edge" else "Target edge"),
            mesh.targetMm,
            0.001..20.0,
            "%.3f mm",
            enabled,
            { set(mesh.copy(targetMm = it)) },
            actions.commitMesh,
            log = true,
        )
        if (mesh.feature) {
            LayerSlider(orcaString("Detail"), mesh.detailMm, 0.001..1.0, "%.3f mm", enabled, { set(mesh.copy(detailMm = it)) }, actions.commitMesh, log = true)
            LayerSlider(orcaString("Min edge"), mesh.minEdgeMm, 0.001..20.0, "%.3f mm", enabled, { set(mesh.copy(minEdgeMm = it)) }, actions.commitMesh, log = true)
        }
        LayerSlider(orcaString("Edge detail"), mesh.borderMm, 0.0..5.0, "%.3f mm", enabled, { set(mesh.copy(borderMm = it)) }, actions.commitMesh)
        // Triangle size where two colours meet: only while a layer colours.
        if (texture.colors) {
            LayerSlider(orcaString("Color detail"), mesh.colorMm, 0.0..5.0, "%.3f mm", enabled, { set(mesh.copy(colorMm = it)) }, actions.commitMesh)
        }
        Dimmed(orcaString("Triangle budget: set with Triangles, below."))
        texture.subdivision?.triangles?.takeIf { it > 0 }?.let { triangles ->
            Text(
                orcaText(OrcaText("Preview: %1% triangle", listOf(triangles.toString()), msgidPlural = "Preview: %1% triangles", count = triangles.toLong())),
                color = OrcaTheme.colors.onCanvasPanel,
                style = OrcaTheme.typography.body12,
            )
        }
    } else {
        PaintingSlider(
            label = orcaString("Steps"),
            value = mesh.count.toFloat(),
            range = 0f..5f,
            text = mesh.count.toString(),
            onChange = { set(mesh.copy(count = it.roundToInt())) },
            enabled = enabled,
            onFinished = actions.commitMesh,
        )
    }
    // Subdivide is a no-op with nothing to commit: 0 uniform passes, or an adaptive target that is not set.
    val ready = if (mesh.adaptive) mesh.targetMm > 0.0 else mesh.count >= 1
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OrcaButton(
            text = orcaString(if (texture.subdivision != null) "Hide preview" else "Preview subdivision"),
            size = OrcaButtonSize.Compact,
            style = if (texture.subdivision != null) OrcaButtonStyle.Confirm else OrcaButtonStyle.Regular,
            enabled = enabled,
            onClick = actions.toggleSubdivision,
        )
        OrcaButton(orcaString("Subdivide"), size = OrcaButtonSize.Compact, style = OrcaButtonStyle.Regular, enabled = enabled && ready, onClick = actions.subdivide)
    }

    // Remesh: even out uneven triangle sizes.
    Heading(orcaString("Remeshing"))
    LayerSlider(orcaString("Target edge"), mesh.remeshEdgeMm, 0.1..20.0, "%.2f mm", enabled, { set(mesh.copy(remeshEdgeMm = it)) }, actions.commitMesh, log = true)
    PaintingCheck(orcaString("Keep sharp edges"), mesh.keepSharpEdges) { actions.setMesh(mesh.copy(keepSharpEdges = it), true) }
    LayerSlider("", mesh.sharpAngleDeg, 5.0..90.0, "%.0f°", enabled && mesh.keepSharpEdges, { set(mesh.copy(sharpAngleDeg = it)) }, actions.commitMesh)
    OrcaButton(orcaString("Remesh"), size = OrcaButtonSize.Compact, style = OrcaButtonStyle.Regular, enabled = enabled, onClick = actions.remesh)

    // Settings for the whole stack rather than one layer.
    val options = texture.options
    Heading(orcaString("Result"))
    PaintingCheck(orcaString("Displace up to the border"), options.displaceBorder) { actions.setOptions(options.copy(displaceBorder = it), true) }
    PaintingCheck(orcaString("Smooth result"), options.smoothEnabled) { actions.setOptions(options.copy(smoothEnabled = it), true) }
    if (options.smoothEnabled) {
        LayerSlider(
            orcaString("Strength", "Texture Displacement"),
            options.smoothStrength * 100.0,
            1.0..100.0,
            "%.0f %%",
            enabled,
            { actions.setOptions(options.copy(smoothStrength = (it / 100.0).coerceIn(0.01, 1.0)), false) },
            actions.commitOptions,
        )
        PaintingSlider(
            label = orcaString("Passes"),
            value = options.smoothIterations.toFloat(),
            range = 1f..10f,
            text = options.smoothIterations.toString(),
            onChange = { actions.setOptions(options.copy(smoothIterations = it.roundToInt()), false) },
            enabled = enabled,
            onFinished = actions.commitOptions,
        )
        PaintingCheck(orcaString("Ignore outer ring"), options.smoothSkipBorder) { actions.setOptions(options.copy(smoothSkipBorder = it), true) }
        // For geometry already baked, where there is no displacement left to fold the smoothing into.
        OrcaButton(orcaString("Smooth baked mesh now"), size = OrcaButtonSize.Compact, style = OrcaButtonStyle.Regular, enabled = enabled, onClick = actions.smooth)
    }
}

@Composable
private fun LayerSlider(
    label: String,
    value: Double,
    range: ClosedFloatingPointRange<Double>,
    format: String,
    enabled: Boolean,
    onChange: (Double) -> Unit,
    onFinished: () -> Unit,
    log: Boolean = false,
) {
    // ImGuiSliderFlags_Logarithmic: both ends of a wide range stay usable.
    val logarithmic = log && range.start > 0.0
    val span = ln(range.endInclusive / range.start)
    val position = if (logarithmic) (ln(value.coerceIn(range.start, range.endInclusive) / range.start) / span).toFloat() else value.toFloat()
    PaintingSlider(
        label = label,
        value = position,
        range = if (logarithmic) 0f..1f else range.start.toFloat()..range.endInclusive.toFloat(),
        text = String.format(textLocale(), format, value),
        onChange = { onChange(if (logarithmic) range.start * (range.endInclusive / range.start).pow(it.toDouble()) else it.toDouble()) },
        enabled = enabled,
        onFinished = onFinished,
    )
}

/**
 * "Quality": automatic, the resolution following the size of the model and
 * the budget left to the engine; else the resolution and the budget set. The
 * classic pipeline sets the triangles the refinement may add instead. A
 * budget clearly too small for the resolution over what is painted is told.
 */
@Composable
private fun Quality(texture: TextureToolMode, enabled: Boolean, actions: TextureActions) {
    val auto = texture.refineMm <= 0.0
    Heading(orcaString("Quality") + if (auto) " (" + orcaString("Auto") + ")" else "")
    if (!texture.options.pipelineV2) {
        val mesh = texture.mesh
        LayerSlider(
            orcaString("Triangles"),
            mesh.budgetK.toDouble(),
            10.0..2000.0,
            "+%.0f k",
            enabled,
            { actions.setMesh(mesh.copy(budgetK = it.roundToInt()), false) },
            actions.commitMesh,
            log = true,
        )
        return
    }
    PaintingCheck(orcaString("Auto"), auto) { on ->
        if (on) {
            actions.setQuality(0.0, -1, true)
        } else {
            val edge = texture.recommendedRefineMm.takeIf { it > 0.0 } ?: 0.3
            val budget = texture.recommendedBudgetK.takeIf { it > 0 } ?: 750
            actions.setQuality(edge, budget, true)
        }
    }
    if (!auto) {
        LayerSlider(orcaString("Resolution"), texture.refineMm, 0.05..5.0, "%.2f mm", enabled, { actions.setQuality(it, texture.budgetK, false) }, actions.commitQuality)
        val budget = if (texture.budgetK < 0) texture.recommendedBudgetK else texture.budgetK
        LayerSlider(orcaString("Budget"), budget.toDouble(), 0.0..4000.0, "%.0f k", enabled, { actions.setQuality(texture.refineMm, it.toInt(), false) }, actions.commitQuality)
    }
    // estimated_refined_triangles(): only when clearly over, as the estimate runs high.
    val edge = if (auto) texture.recommendedRefineMm else texture.refineMm
    val budget = (if (texture.budgetK < 0) texture.recommendedBudgetK else texture.budgetK).coerceAtLeast(0).toLong() * 1000
    val needed = if (edge > 0.0) (4.0 * texture.paintedAreaMm2 / (edge * edge)).toLong() else 0L
    if (budget > 0 && needed > budget * 5 / 4) {
        Warning(
            orcaText(
                OrcaText(
                    "Needs about %1% triangles, budget %2% - the bake will simplify back down and lose detail.",
                    listOf(triangleCount(needed), triangleCount(budget)),
                ),
            ),
        )
    }
}

/** Thousands under a million: a 119 k budget shown as "0.1 M" says nothing. */
private fun triangleCount(n: Long): String =
    if (n >= 1_000_000) String.format(java.util.Locale.ROOT, "%.1f M", n / 1_000_000.0) else "${(n + 500) / 1000} k"

/** What Bake will produce, and which layers it will skip. */
@Composable
private fun BakeNote(texture: TextureToolMode) {
    val baseFacets = texture.baseTriangles.toLong()
    val baseK = (baseFacets + 500) / 1000
    val baseCount = if (baseK > 0) orcaText(OrcaText("%1% k", listOf(baseK.toString()))) else baseFacets.toString()
    val baseN = if (baseK > 0) baseK * 1000 else baseFacets
    val budgetK = texture.mesh.budgetK
    var note = when {
        texture.options.pipelineV2 -> orcaText(
            OrcaText(
                "Model: %1% triangle - the bake refines to the resolution above, up to its budget",
                listOf(baseCount),
                msgidPlural = "Model: %1% triangles - the bake refines to the resolution above, up to its budget",
                count = baseN,
            ),
        )
        texture.options.pro -> orcaText(
            OrcaText(
                "Bake moves existing vertices - the model stays at %1% triangle",
                listOf(baseCount),
                msgidPlural = "Bake moves existing vertices - the model stays at %1% triangles",
                count = baseN,
            ),
        )
        else -> orcaText(
            OrcaText(
                "Bake result up to ~%1% k triangle",
                listOf((baseK + budgetK).toString()),
                msgidPlural = "Bake result up to ~%1% k triangles",
                count = (baseK + budgetK) * 1000,
            ),
        )
    }
    if (texture.painted) {
        val skipped = texture.layers.filterNot(TextureLayerState::painted).map { layerName(it.settings) }
        if (skipped.size > 2) {
            note += ", " + orcaText(
                OrcaText(
                    "%1% layer not painted, skipped",
                    listOf(skipped.size.toString()),
                    msgidPlural = "%1% layers not painted, skipped",
                    count = skipped.size.toLong(),
                ),
            )
        } else if (skipped.isNotEmpty()) {
            note += ", " + orcaText(
                OrcaText(
                    "%1% not painted, skipped",
                    listOf(skipped.joinToString(", ")),
                    msgidPlural = "%1% not painted, skipped",
                    count = skipped.size.toLong(),
                ),
            )
        }
    }
    Dimmed(note)
}

/**
 * render_texture_library_popup(): the shipped textures and the user's own
 * ("My textures"), each by its picture, with "Import" for an image of one's
 * own and "Remove" under each of the user's.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextureLibrarySheet(library: List<TextureLibraryEntry>, slot: Int, actions: TextureActions) {
    val colors = OrcaTheme.colors
    OrcaSheet(onDismissRequest = { actions.pick(null) }, skipPartiallyExpanded = true) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(orcaString("Choose a texture"), color = colors.text, style = OrcaTheme.typography.head16)
            for ((title, user) in listOf(orcaString("Built-in") to false, orcaString("My textures") to true)) {
                val entries = library.filter { it.user == user }
                if (entries.isEmpty() && !user) continue
                Text(title, color = colors.textSide, style = OrcaTheme.typography.body12)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    entries.forEach { entry ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(72.dp)
                                .clickable { actions.choose(entry.path) },
                        ) {
                            Thumbnail(entry.path, 64.dp)
                            Text(entry.name, color = colors.text, style = OrcaTheme.typography.body12, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (entry.user) {
                                Text(
                                    orcaString("Remove"),
                                    color = colors.textSide,
                                    style = OrcaTheme.typography.body12,
                                    modifier = Modifier.clickable { actions.removeUserTexture(entry.path) },
                                )
                            }
                        }
                    }
                }
            }
            Text(
                orcaString("PNG, JPG or BMP - converted to a height map on import. Hover one of yours to remove it."),
                color = colors.textSide,
                style = OrcaTheme.typography.body12,
            )
            OrcaButton(orcaString("Import"), onClick = actions.import, style = OrcaButtonStyle.Regular, modifier = Modifier.padding(bottom = 12.dp))
        }
    }
}

/**
 * TextureProjectorFrame: a see-through window over the 3D view showing the
 * active layer's texture, dragged by its body and sized by its corner. Opened
 * centred over the view at about half its size; its rectangle is in the
 * view's pixels, which is where "Apply projection frame" projects through.
 */
@Composable
internal fun BoxScope.TextureProjectionFrameOverlay(frame: TextureProjectionFrame, image: String?, onChange: (TextureProjectionFrame) -> Unit) {
    val density = LocalDensity.current
    val current by rememberUpdatedState(frame)
    val change by rememberUpdatedState(onChange)
    Box(
        Modifier
            .matchParentSize()
            .onSizeChanged { size ->
                if (current.rect == null && size.width > 0 && size.height > 0) {
                    val width = max(160.0, size.width / 2.0)
                    val height = max(160.0, size.height / 2.0)
                    change(current.copy(rect = listOf((size.width - width) / 2.0, (size.height - height) / 2.0, width, height)))
                }
            },
    ) {
        val rect = frame.rect ?: return@Box
        val (x, y, w, h) = rect
        val handle = with(density) { 28.dp.toPx() }
        Box(
            Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .size(with(density) { w.toFloat().toDp() }, with(density) { h.toFloat().toDp() })
                .border(2.dp, OrcaTheme.colors.accent)
                .pointerInput(Unit) {
                    detectDragGestures { pointer, drag ->
                        pointer.consume()
                        val shown = current.rect ?: return@detectDragGestures
                        change(current.copy(rect = listOf(shown[0] + drag.x, shown[1] + drag.y, shown[2], shown[3])))
                    }
                },
        ) {
            Thumbnail(image, Dp.Unspecified, Modifier.matchParentSize().alpha(frame.opacity / 255f), contentScale = ContentScale.FillBounds)
            // The corner the frame is sized by.
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(with(density) { handle.toDp() })
                    .background(OrcaTheme.colors.accent)
                    .pointerInput(Unit) {
                        detectDragGestures { pointer, drag ->
                            pointer.consume()
                            val shown = current.rect ?: return@detectDragGestures
                            change(current.copy(rect = listOf(shown[0], shown[1], max(handle * 2.0, shown[2] + drag.x), max(handle * 2.0, shown[3] + drag.y))))
                        }
                    },
            )
        }
    }
}

/** A texture's picture, read in the background and scaled down to the thumbnail's size. */
@Composable
internal fun Thumbnail(path: String?, size: Dp, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val image by produceState<ImageBitmap?>(null, path) {
        value = path?.let { file ->
            withContext(Dispatchers.IO) {
                runCatching {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file, bounds)
                    var sample = 1
                    while (bounds.outWidth / (sample * 2) >= THUMBNAIL_PIXELS && bounds.outHeight / (sample * 2) >= THUMBNAIL_PIXELS) sample *= 2
                    BitmapFactory.decodeFile(file, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    val sized = if (size == Dp.Unspecified) modifier else modifier.size(size)
    Box(sized.background(OrcaTheme.colors.border, OrcaTheme.shapes.control)) {
        image?.let { Image(it, contentDescription = null, contentScale = contentScale, modifier = Modifier.fillMaxSize()) }
    }
}

@Composable
internal fun layerName(settings: TextureLayerSettings): String =
    settings.name.ifEmpty { orcaText(OrcaText("Layer %1%", listOf((settings.slot + 1).toString()))) }

/** TEXTURE_DISPLACEMENT_MAX_LAYERS */
private const val MAX_LAYERS = 8

private const val THUMBNAIL_PIXELS = 128

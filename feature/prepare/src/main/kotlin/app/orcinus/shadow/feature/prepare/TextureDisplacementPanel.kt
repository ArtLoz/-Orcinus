package app.orcinus.shadow.feature.prepare

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import app.orcinus.shadow.core.model.TextureLayerSettings
import app.orcinus.shadow.core.model.TextureLayerState
import app.orcinus.shadow.core.model.TextureLibraryEntry
import app.orcinus.shadow.core.model.TextureProjection
import app.orcinus.shadow.core.model.TextureTileMethod
import app.orcinus.shadow.core.ui.orca.orcaString
import app.orcinus.shadow.core.ui.orca.orcaText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.orcinus.shadow.core.designsystem.R as DesignR

/** What the texture displacement tool's window does with it (GLGizmoTextureDisplacement). */
internal class TextureActions(
    /** The library sheet for the layer at a slot, -1 for a new layer, null to close it. */
    val pick: (Int?) -> Unit,
    val choose: (path: String) -> Unit,
    /** "Import": the document picker for an image. */
    val import: () -> Unit,
    val removeUserTexture: (path: String) -> Unit,
    val select: (slot: Int) -> Unit,
    val remove: (slot: Int) -> Unit,
    val move: (slot: Int, up: Boolean) -> Unit,
    /** A layer's settings, kept with the object once committed. */
    val setLayer: (TextureLayerSettings, commit: Boolean) -> Unit,
    /** A slider let go: the layer's settings as they are now, kept with the object. */
    val commitLayer: (slot: Int) -> Unit,
    val setQuality: (refineMm: Double, budgetK: Int, commit: Boolean) -> Unit,
    /** A quality slider let go: the quality as it is now, kept with the object. */
    val commitQuality: () -> Unit,
    val togglePreview: () -> Unit,
    val bake: () -> Unit,
    val stop: () -> Unit,
) {
    companion object {
        val NONE = TextureActions({}, {}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, { _, _, _ -> }, {}, {}, {}, {})
    }
}

/**
 * GLGizmoTextureDisplacement's window in Standard mode: whether the finger
 * paints the active layer or erases it, with the brush (circle or sphere),
 * faces or a connected area, and "Erase whole model"; the texture layers,
 * each with its texture, how far it is painted, Move up / Move down and
 * Remove, and "+ Add layer"; the active layer's settings; the "Normal" view;
 * the default pipeline's quality; and Bake with its progress and Stop.
 * Settings apply once a slider is let go, as the gizmo bakes them.
 */
@Composable
internal fun TextureDisplacementPanel(painting: PaintingMode, actions: TextureActions, paintingActions: PaintingActions) {
    val texture = painting.texture ?: return
    val colors = OrcaTheme.colors
    val busy = texture.busy
    PaintingPanelFrame(orcaString("Texture displacement"), orcaString("Done"), paintingActions.close) {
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
        OrcaButton(
            text = orcaString("Erase whole model"),
            size = OrcaButtonSize.Compact,
            style = OrcaButtonStyle.Regular,
            enabled = !busy && active?.painted == true,
            onClick = paintingActions.clear,
        )

        Heading(orcaString("Texture layers"))
        texture.layers.forEachIndexed { index, layer ->
            LayerRow(
                layer = layer,
                active = layer.settings.slot == texture.activeSlot,
                first = index == 0,
                last = index == texture.layers.lastIndex,
                enabled = !busy,
                actions = actions,
            )
        }
        OrcaButton(
            text = "+  " + orcaString("Add layer"),
            size = OrcaButtonSize.Compact,
            style = OrcaButtonStyle.Regular,
            enabled = !busy && texture.layers.size < MAX_LAYERS,
            onClick = { actions.pick(-1) },
        )
        if (active != null) LayerSettings(active, base = texture.layers.firstOrNull()?.settings?.slot == active.settings.slot, enabled = !busy, actions = actions)

        Heading(orcaString("View"))
        OrcaButton(
            text = orcaString("Normal"),
            size = OrcaButtonSize.Compact,
            style = if (texture.preview != null) OrcaButtonStyle.Confirm else OrcaButtonStyle.Regular,
            enabled = (!busy || texture.preview != null) && texture.painted,
            onClick = actions.togglePreview,
        )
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

/** A layer of the stack: its texture, name and depth (or "not painted"), and its buttons; a tap makes it the one painted. */
@Composable
private fun LayerRow(layer: TextureLayerState, active: Boolean, first: Boolean, last: Boolean, enabled: Boolean, actions: TextureActions) {
    val colors = OrcaTheme.colors
    val slot = layer.settings.slot
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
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

/** The active layer's card: how the texture is mapped and how far it moves the surface. */
@Composable
private fun LayerSettings(layer: TextureLayerState, base: Boolean, enabled: Boolean, actions: TextureActions) {
    val settings = layer.settings
    val set = { changed: TextureLayerSettings -> actions.setLayer(changed, false) }
    // A tap on a slider sets and lets go in one frame: what is kept is read from the state, not from this frame.
    val commit = { actions.commitLayer(settings.slot) }
    Heading(layerName(settings))
    LayerSlider(orcaString("Depth"), settings.depth, 0.01..10.0, "%.3f mm", enabled, { set(settings.copy(depth = it)) }, commit)
    LayerSlider(orcaString("Tile size"), settings.tileSize, 0.2..200.0, "%.2f mm", enabled, { set(settings.copy(tileSize = it)) }, commit)
    LayerSlider(orcaString("Rotation"), settings.rotation, 0.0..360.0, "%.0f°", enabled, { set(settings.copy(rotation = it)) }, commit)
    LayerSlider(orcaString("Midlevel"), settings.midlevel, 0.0..10.0, "%.2f", enabled, { set(settings.copy(midlevel = it)) }, commit)
    LayerSlider(orcaString("Smoothing"), settings.smoothing, 0.0..1.0, "%.2f", enabled, { set(settings.copy(smoothing = it)) }, commit)
    PaintingCheck(orcaString("Edge fade"), settings.edgeFade) { actions.setLayer(settings.copy(edgeFade = it), true) }
    if (settings.edgeFade) {
        // The edge fade's reach, a slider of its own without a label ("##edge_amount").
        LayerSlider("", settings.edgeFadeAmount, 0.02..1.0, "%.2f", enabled, { set(settings.copy(edgeFadeAmount = it)) }, commit)
    }
    PaintingCheck(orcaString("Invert"), settings.invert) { actions.setLayer(settings.copy(invert = it), true) }
    Text(orcaString("Mapping", "Texture Displacement"), color = OrcaTheme.colors.textDimmed, style = OrcaTheme.typography.body12)
    PaintingChoices(
        listOf(
            TextureProjection.TRIPLANAR to orcaString("Triplanar (blended)"),
            TextureProjection.CYLINDRICAL to orcaString("Cylindrical"),
            TextureProjection.SPHERICAL to orcaString("Spherical"),
        ),
        selected = settings.projection,
        onSelect = { actions.setLayer(settings.copy(projection = it), true) },
    )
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
) {
    PaintingSlider(
        label = label,
        value = value.toFloat(),
        range = range.start.toFloat()..range.endInclusive.toFloat(),
        text = String.format(textLocale(), format, value),
        onChange = { onChange(it.toDouble()) },
        enabled = enabled,
        onFinished = onFinished,
    )
}

/**
 * "Quality": automatic, the resolution following the size of the model and
 * the budget left to the engine; else the resolution and the budget set.
 */
@Composable
private fun Quality(texture: TextureToolMode, enabled: Boolean, actions: TextureActions) {
    val auto = texture.refineMm <= 0.0
    Heading(orcaString("Quality") + if (auto) " (" + orcaString("Auto") + ")" else "")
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
}

/**
 * render_texture_library_popup(): the shipped textures and the user's own
 * ("My textures"), each by its picture, with "Import" for an image of one's
 * own and a long-press removing one of the user's.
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

/** A texture's picture, read in the background and scaled down to the thumbnail's size. */
@Composable
private fun Thumbnail(path: String?, size: Dp, modifier: Modifier = Modifier) {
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
    Box(
        modifier
            .size(size)
            .background(OrcaTheme.colors.border, OrcaTheme.shapes.control),
    ) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size)) }
    }
}

@Composable
private fun layerName(settings: TextureLayerSettings): String =
    settings.name.ifEmpty { orcaText(OrcaText("Layer %1%", listOf((settings.slot + 1).toString()))) }

/** TEXTURE_DISPLACEMENT_MAX_LAYERS */
private const val MAX_LAYERS = 8

private const val THUMBNAIL_PIXELS = 128

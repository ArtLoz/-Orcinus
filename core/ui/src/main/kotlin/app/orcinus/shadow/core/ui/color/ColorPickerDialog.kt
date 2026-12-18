package app.orcinus.shadow.core.ui.color

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaComboBox
import app.orcinus.shadow.core.designsystem.component.OrcaIconButton
import app.orcinus.shadow.core.designsystem.component.OrcaSegmentedSwitch
import app.orcinus.shadow.core.designsystem.component.OrcaSheet
import app.orcinus.shadow.core.designsystem.component.OrcaTextField
import app.orcinus.shadow.core.designsystem.component.orcaClickable
import app.orcinus.shadow.core.designsystem.layout.OrcaWindowLayout
import app.orcinus.shadow.core.designsystem.layout.currentOrcaWindowLayout
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.ColorBytes
import app.orcinus.shadow.core.model.ColorPaletteEntry
import app.orcinus.shadow.core.model.ColorPickerModel
import app.orcinus.shadow.core.model.ColorPickerOptions
import app.orcinus.shadow.core.model.ColorPickerPalettes
import app.orcinus.shadow.core.model.ColorPickerSaved
import app.orcinus.shadow.core.model.ColorPickerState
import app.orcinus.shadow.core.model.ColorPickerStore
import app.orcinus.shadow.core.model.ColorSelection
import app.orcinus.shadow.core.model.ColorSelectionType
import app.orcinus.shadow.core.model.COLOR_PICKER_MAX_GRADIENT_COLORS
import app.orcinus.shadow.core.ui.orca.LocalOrcaCatalog
import app.orcinus.shadow.core.ui.orca.orcaString
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import app.orcinus.shadow.core.designsystem.R as DesignR

/** Where ColorPickerDialog keeps its favorites and palette sidebar (OrcaSlicer.conf); the app root provides it. */
val LocalColorPickerStore = staticCompositionLocalOf<ColorPickerStore?> { null }

/**
 * OrcaSlicer 2.5's ColorPickerDialog and its page
 * (resources/web/dialog/ColorPickerDialog), as a sheet: the hue and lightness
 * spectrum at the colour's saturation, the saturation and opacity, the hex,
 * HSL and RGB values, a gradient of up to [ColorPickerOptions.maxGradientColors]
 * colours where [options] allow one, the colour it opened with and the saved
 * favorites, and the palettes (basic, Orca, RAL Classic, gradients) with
 * their filter. [onConfirm] has OK's selection (dialog.selection()), which
 * the caller compares with [initial] itself; [preserveMultiColor] tells that
 * the caller's own colours are more than the picker can show, and stay until
 * another colour is chosen.
 *
 * Its eyedropper (ColorSampler) picks a colour from the app's own windows,
 * as Android lets an app read no other app's pixels: the sheet steps aside
 * for a frozen picture of the screen under it, and comes back with the
 * colour picked.
 */
@Composable
fun ColorPickerDialog(
    initial: ColorSelection,
    onConfirm: (ColorSelection) -> Unit,
    onDismiss: () -> Unit,
    options: ColorPickerOptions = ColorPickerOptions(),
    preserveMultiColor: Boolean = false,
) {
    val store = LocalColorPickerStore.current
    // The constructor reads the sidebar's state and the favorites before the page shows them.
    var saved by remember(store) { mutableStateOf(if (store == null) ColorPickerSaved() else null) }
    if (store != null) LaunchedEffect(store) { saved = store.load() }
    val loaded = saved
    val scope = rememberCoroutineScope()
    val page = remember { PickerPage.open(initial, options, preserveMultiColor) }
    LaunchedEffect(loaded) {
        if (loaded != null) {
            page.favorites = ColorPickerModel.normalizeFavorites(loaded.favorites)
            page.favoritesWritable = store != null && loaded.favoritesWritable
        }
    }
    // init(): the sidebar as it was left; a palette this caller cannot use shows the basic one.
    val paletteIds = ColorPickerPalettes.names.map { it.first }.filter { it != ColorPickerPalettes.GRADIENT || options.allowGradient }
    var sidebarOpen by remember(loaded) { mutableStateOf(loaded?.sidebarOpen == true) }
    var palette by remember(loaded) { mutableStateOf(loaded?.palette?.takeIf { it in paletteIds } ?: ColorPickerPalettes.BASIC) }
    val saveUi = { scope.launch { store?.saveUi(sidebarOpen, palette) } }
    // ColorSampler (can_sample_screen): the windows under the picker; m_sampling while the sheet stands aside for it.
    val sampler = rememberColorSamplerHost()
    var sampling by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf<ScreenSnapshot?>(null) }
    if (sampling) {
        LaunchedEffect(Unit) {
            // The sheet leaves the screen before the windows under it are read.
            withFrameNanos {}
            snapshot = sampler?.capture()
            // Nothing to sample from ends the sampling as a cancel does.
            if (snapshot == null) sampling = false
        }
        snapshot?.let { shot ->
            // ColorPickerDialog::sample_screen()'s callback and the page's sampled_color: setSampling(false),
            // and applySampledRgb() replaces the active colour's RGB, keeping its alpha.
            ColorSamplerOverlay(
                snapshot = shot,
                onPick = { red, green, blue ->
                    snapshot = null
                    sampling = false
                    page.render(page.state.setRgb(listOf(red, green, blue).map(Int::toDouble)), null, reset = true)
                },
                onCancel = {
                    snapshot = null
                    sampling = false
                },
            )
        }
        return
    }

    val wide = currentOrcaWindowLayout() != OrcaWindowLayout.Compact
    val colors = OrcaTheme.colors
    OrcaSheet(onDismissRequest = onDismiss, dialogWidth = if (wide && sidebarOpen) WIDE_WIDTH else NARROW_WIDTH, skipPartiallyExpanded = true) {
        val editors: @Composable () -> Unit = {
            Editors(
                page = page,
                spectrumHeight = if (wide) 180.dp else 160.dp,
                onSaveFavorite = {
                    // The current colour's preview adds it to the favorites, first, as the page does.
                    val selection = page.state.exportSelection()
                    if (selection != null && page.favoritesWritable && page.invalid.isEmpty()) {
                        val favorites = (listOf(selection) + page.favorites.filter { it != selection }).take(ColorPickerModel.FAVORITE_SLOTS)
                        page.favorites = favorites
                        scope.launch { store?.saveFavorites(favorites)?.let { page.favorites = ColorPickerModel.normalizeFavorites(it) } }
                    }
                },
            )
        }
        val actions: @Composable () -> Unit = {
            Actions(
                sidebarOpen = sidebarOpen,
                onToggleSidebar = {
                    sidebarOpen = !sidebarOpen
                    saveUi()
                },
                // sampleScreen(): one sampler at a time.
                onSample = if (sampler != null) ({ if (!sampling) sampling = true }) else null,
                sampling = sampling,
                canConfirm = page.invalid.isEmpty(),
                onConfirm = { ColorPickerModel.normalize(page.state.exportSelection(), options)?.let(onConfirm) },
                onCancel = onDismiss,
            )
        }
        val palettes: @Composable (Modifier, Dp) -> Unit = { modifier, listHeight ->
            PalettePanel(
                page = page,
                paletteIds = paletteIds,
                palette = palette,
                onPalette = {
                    palette = it
                    saveUi()
                },
                listHeight = listHeight,
                modifier = modifier,
            )
        }
        Column(
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Text(orcaString("Color Picker"), color = colors.text, style = OrcaTheme.typography.head16, modifier = Modifier.padding(bottom = 8.dp))
            if (page.preserveNotice) {
                Text(
                    orcaString("The current multi-color selection is kept until you choose a different color."),
                    color = colors.textLabel,
                    style = OrcaTheme.typography.body13,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            if (wide) {
                // The palette sidebar stands left of the picker, as on the desktop.
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (sidebarOpen) palettes(Modifier.width(SIDEBAR_WIDTH), 420.dp)
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        editors()
                        actions()
                    }
                }
            } else {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    editors()
                    if (sidebarOpen) palettes(Modifier.fillMaxWidth(), 260.dp)
                    actions()
                }
            }
        }
    }
}

/**
 * The page's state (colorpicker.js): the model's state, the HSL last shown
 * or set (hslMemory), the editors' invalid values and which of them was
 * typed in last, and the favorites.
 */
@Stable
private class PickerPage(initial: ColorPickerState, val preserveNotice: Boolean) {
    var state by mutableStateOf(initial)
        private set

    /** hslMemory, kept as displayHsl() leaves it after every change. */
    var hsl by mutableStateOf(ColorPickerModel.displayHsl(listOf(0.0, 0.0, 50.0), initial.activeColor))
        private set

    /** The selection the dialog opened with; the original swatch shows it and restores it. */
    val original: ColorSelection = initial.exportSelection()!!

    /** How many times render(true) has given every editor its value again. */
    var reset by mutableIntStateOf(0)
        private set

    /** The editor whose input changed the colour last (render()'s `editing`), whose text stays as typed. */
    var editor by mutableStateOf<String?>(null)

    /** The editors with an invalid or incomplete value, and the message of each; OK waits for none. */
    val invalid = mutableStateMapOf<String, String>()

    var favorites by mutableStateOf<List<ColorSelection>>(emptyList())
    var favoritesWritable by mutableStateOf(false)

    /** render(): the state taken, with the editor that changed it, or every editor reset. */
    fun render(next: ColorPickerState?, editor: String?, reset: Boolean = false, memory: List<Double>? = null): Boolean {
        if (next == null) return false
        state = next
        hsl = ColorPickerModel.displayHsl(memory ?: hsl, next.activeColor)
        this.editor = editor
        if (reset) {
            this.reset++
            invalid.clear()
        }
        return true
    }

    /** setHslChannel(): one of hue, saturation and lightness, the other two as last shown. */
    fun setHslChannel(index: Int, value: Double, editor: String?) {
        val memory = hsl.toMutableList().also { it[index] = value }
        render(state.setRgb(ColorPickerModel.hslToRgb(memory).map(Int::toDouble)), editor, memory = memory)
    }

    /**
     * sampleSpectrum(): the spectrum's x is the hue, its y the lightness, at
     * the saturation shown; [fx] and [fy] from 0 to 1.
     */
    fun sampleSpectrum(fx: Double, fy: Double) {
        val memory = listOf(ColorPickerModel.round1(fx * 360), hsl[1], ColorPickerModel.round1((1 - fy) * 100))
        // A pick replaces every editor's value, so any invalid one typed before goes.
        render(state.setRgb(ColorPickerModel.hslToRgb(memory).map(Int::toDouble)), null, reset = true, memory = memory)
    }

    companion object {
        /**
         * The dialog's constructor and the page's init(): the initial selection
         * normalized with the caller's options; a gradient of more colours than
         * the page allows opens as its first colour, kept like the caller's
         * other multi-colour selections until another colour is chosen.
         */
        fun open(initial: ColorSelection, options: ColorPickerOptions, preserveMultiColor: Boolean): PickerPage {
            val maxGradientColors = min(COLOR_PICKER_MAX_GRADIENT_COLORS, options.gradientColorLimit)
            val pageOptions = options.copy(maxGradientColors = maxGradientColors)
            var selection = ColorPickerModel.normalize(initial, options) ?: ColorSelection.solid("#000000FF")
            var preserve = preserveMultiColor
            if (selection.type == ColorSelectionType.GRADIENT && selection.colors.size > maxGradientColors) {
                selection = ColorSelection.solid(selection.colors[0])
                preserve = true
            }
            val state = ColorPickerState.create(pageOptions, selection) ?: ColorPickerState.create(pageOptions)!!
            return PickerPage(state, preserve)
        }
    }
}

/** The right panel of the page: spectrum, sliders, gradient, values, and the swatches. */
@Composable
private fun Editors(page: PickerPage, spectrumHeight: Dp, onSaveFavorite: () -> Unit) {
    val state = page.state
    val color = state.activeColor
    val hsl = page.hsl
    val allowAlpha = state.options.allowAlpha
    val selection = state.exportSelection()
    Spectrum(page, Modifier.height(spectrumHeight))
    // The saturation slider: the spectrum is drawn at the saturation it sets.
    ValueSlider(
        value = hsl[1],
        onValue = { page.setHslChannel(1, it, SATURATION_SLIDER) },
        description = orcaString("Saturation"),
        thumb = hslColor(hsl[0], hsl[1], hsl[2]),
        tile = null,
        track = Brush.horizontalGradient(listOf(hslColor(hsl[0], 0.0, hsl[2]), hslColor(hsl[0], 100.0, hsl[2]))),
    )
    if (allowAlpha) {
        val rgb = color.toComposeColor()
        ValueSlider(
            value = color.alpha / 255.0 * 100,
            onValue = { page.render(page.state.setAlphaPercent(it), OPACITY_SLIDER) },
            description = orcaString("Opacity"),
            thumb = rgb,
            tile = 8.dp,
            track = Brush.horizontalGradient(listOf(rgb.copy(alpha = 0f), rgb.copy(alpha = 1f))),
        )
    }
    if (state.options.allowGradient) {
        // The mode switch: Solid or Gradient.
        Row(verticalAlignment = Alignment.CenterVertically) {
            OrcaSegmentedSwitch(
                options = listOf(orcaString("Solid", "Color picker"), orcaString("Gradient")),
                selectedIndex = if (state.mode == ColorSelectionType.GRADIENT) 1 else 0,
                onSelect = { page.render(page.state.setMode(if (it == 1) ColorSelectionType.GRADIENT else ColorSelectionType.SOLID), null, reset = true) },
            )
        }
        if (state.mode == ColorSelectionType.GRADIENT && selection != null) GradientBar(page, selection)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        EditorField(
            id = HEX,
            page = page,
            shown = ColorPickerModel.toHex(color).substring(1, if (allowAlpha) 9 else 7),
            label = "#",
            description = orcaString("Hex color"),
            keyboardType = KeyboardType.Ascii,
            modifier = Modifier.weight(1f),
            onInput = { raw ->
                val text = raw.take(if (allowAlpha) 9 else 7)
                val next = page.state.setHex(if (text.startsWith("#")) text else "#$text")
                if (next != null) {
                    page.invalid.remove(HEX)
                    page.render(next, HEX)
                } else {
                    page.invalid[HEX] = HEX_MESSAGE
                }
                text
            },
        )
        if (allowAlpha) {
            NumberField(OPACITY, page, ColorPickerModel.round(color.alpha / 255.0 * 100), 100, null, orcaString("Opacity percent"), Modifier.width(96.dp), unit = "%") {
                page.state.setAlphaPercent(it)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("H" to 360, "S" to 100, "L" to 100).forEachIndexed { index, (label, max) ->
            // Shown in whole numbers; hslMemory keeps the exact values.
            NumberField(HSL_FIELDS[index], page, ColorPickerModel.round(hsl[index]), max, label, label, Modifier.weight(1f)) {
                page.setHslChannel(index, it, HSL_FIELDS[index])
                null
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("R", "G", "B").forEachIndexed { index, label ->
            NumberField(RGB_FIELDS[index], page, color.rgb[index], 255, label, label, Modifier.weight(1f)) { value ->
                page.state.setRgb(page.state.activeColor.rgb.map(Int::toDouble).toMutableList().also { it[index] = value })
            }
        }
    }
    page.invalid.values.firstOrNull()?.let { message ->
        Text(orcaString(message), color = OrcaTheme.colors.error, style = OrcaTheme.typography.body12)
    }
    Swatches(page, selection, onSaveFavorite)
}

/** The spectrum: hue from left to right, lightness from top to bottom, painted at the saturation shown. */
@Composable
private fun Spectrum(page: PickerPage, modifier: Modifier) {
    val hsl = page.hsl
    val onPick by rememberUpdatedState(page::sampleSpectrum)
    val description = orcaString("Color Picker")
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .pointerInput(Unit) {
                // Spectrum position maps straight to hue and lightness, a whole pixel at a time.
                fun pick(position: Offset) {
                    val fraction = { at: Float, pixels: Int -> max(0, min(pixels - 1, floor(at.toDouble()).toInt())).toDouble() / max(1, pixels - 1) }
                    onPick(fraction(position.x, size.width), fraction(position.y, size.height))
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    pick(down.position)
                    down.consume()
                    drag(down.id) { change ->
                        pick(change.position)
                        change.consume()
                    }
                }
            }
            .drawBehind {
                drawRect(Brush.horizontalGradient((0..6).map { hslColor(it * 60.0, 100.0, 50.0) }))
                drawRect(Brush.verticalGradient(0f to Color.White, 0.5f to Color.White.copy(alpha = 0f), 0.5f to Color.Black.copy(alpha = 0f), 1f to Color.Black))
                // HSL desaturation blends each colour toward the grey of its lightness, which only depends on the row.
                if (hsl[1] < 100) drawRect(Brush.verticalGradient(listOf(Color.White, Color.Black)), alpha = (1 - hsl[1] / 100).toFloat())
                val center = Offset((hsl[0] / 360 * (size.width - 1)).toFloat(), ((1 - hsl[2] / 100) * (size.height - 1)).toFloat())
                drawCircle(Color.Black.copy(alpha = 0.6f), radius = 7.dp.toPx(), center = center, style = Stroke(1.dp.toPx()))
                drawCircle(Color.White, radius = 6.dp.toPx(), center = center, style = Stroke(2.dp.toPx()))
            }
            .semantics { contentDescription = description },
    )
}

/**
 * A range input of the page (satSlider, opacitySlider): 0 to 100 in tenths,
 * over its gradient, and over a checkerboard of [tile] where the gradient is
 * translucent.
 */
@Composable
private fun ValueSlider(value: Double, onValue: (Double) -> Unit, description: String, thumb: Color, tile: Dp?, track: Brush) {
    var dragging by remember { mutableStateOf<Double?>(null) }
    val shown = dragging ?: value
    val currentOnValue by rememberUpdatedState(onValue)
    val checker = checkerColors()
    Box(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(shown.toFloat(), 0f..100f)
                setProgress { target ->
                    currentOnValue(ColorPickerModel.round1(target.toDouble().coerceIn(0.0, 100.0)))
                    true
                }
            }
            .pointerInput(Unit) {
                val inset = 10.dp.toPx()
                fun at(x: Float) {
                    val fraction = ((x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f)
                    val next = ColorPickerModel.round1(fraction * 100.0)
                    dragging = next
                    currentOnValue(next)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    at(down.position.x)
                    down.consume()
                    drag(down.id) { change ->
                        at(change.position.x)
                        change.consume()
                    }
                    dragging = null
                }
            }
            .drawBehind {
                val inset = 10.dp.toPx()
                val barHeight = 8.dp.toPx()
                val top = (size.height - barHeight) / 2
                val radius = CornerRadius(barHeight / 2)
                if (tile != null) {
                    clipRect(0f, top, size.width, top + barHeight) { checkerboard(tile.toPx(), checker.first, checker.second) }
                }
                drawRoundRect(track, Offset(0f, top), Size(size.width, barHeight), radius)
                val x = inset + (size.width - 2 * inset) * (shown / 100).toFloat()
                val center = Offset(x, size.height / 2)
                if (tile != null && thumb.alpha < 1f) {
                    clipRect(x - inset, center.y - inset, x + inset, center.y + inset) { checkerboard(tile.toPx(), checker.first, checker.second) }
                }
                drawCircle(thumb, radius = inset - 1.dp.toPx(), center = center)
                drawCircle(Color.White, radius = inset - 1.dp.toPx(), center = center, style = Stroke(2.dp.toPx()))
                drawCircle(Color.Black.copy(alpha = 0.35f), radius = inset, center = center, style = Stroke(1.dp.toPx()))
            },
    )
}

/**
 * The gradient's colours (gradientCtrlBar): a thumb for each, evenly spaced
 * on the gradient, the selected one larger; a tap selects the nearest. With
 * more than two colours allowed, − takes the selected one away and + adds one
 * after it, up to the limit.
 */
@Composable
private fun GradientBar(page: PickerPage, selection: ColorSelection) {
    val count = selection.colors.size
    val last = count - 1
    val limit = page.state.options.maxGradientColors
    val multi = limit > 2
    val full = count >= limit
    val checker = checkerColors()
    val outline = OrcaTheme.colors.text
    val currentActive by rememberUpdatedState(page.state.active)
    val description = orcaString("Gradient")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .weight(1f)
                .height(32.dp)
                .semantics { contentDescription = description }
                .pointerInput(count) {
                    detectTapGestures { position ->
                        val inset = 10.dp.toPx()
                        // Thumbs sit at 10dp + (width - 20dp) * i / last.
                        val fraction = ((position.x - inset) / max(1f, size.width - 2 * inset)).coerceIn(0f, 1f)
                        val index = (fraction * last).roundToInt()
                        if (index != currentActive) page.render(page.state.copy(active = index), null, reset = true)
                    }
                }
                .drawBehind {
                    val inset = 10.dp.toPx()
                    val thumbSize = 20.dp.toPx()
                    val top = (size.height - thumbSize) / 2
                    val radius = CornerRadius(4.dp.toPx())
                    clipRect(0f, top, size.width, top + thumbSize) { checkerboard(8.dp.toPx(), checker.first, checker.second) }
                    drawRoundRect(selectionBrush(selection), Offset(0f, top), Size(size.width, thumbSize), radius)
                    drawRoundRect(outline.copy(alpha = 0.3f), Offset(0f, top), Size(size.width, thumbSize), radius, style = Stroke(1.dp.toPx()))
                    selection.colors.forEachIndexed { index, hex ->
                        val x = inset + (size.width - 2 * inset) * index / max(1, last)
                        val pressed = index == page.state.active
                        val side = if (pressed) thumbSize else 10.dp.toPx()
                        val topLeft = Offset(x - side / 2, size.height / 2 - side / 2)
                        drawRoundRect(hexColor(hex), topLeft, Size(side, side), CornerRadius(if (pressed) 4.dp.toPx() else 1.dp.toPx()))
                        drawRoundRect(
                            Color.White,
                            topLeft,
                            Size(side, side),
                            CornerRadius(if (pressed) 4.dp.toPx() else 1.dp.toPx()),
                            style = Stroke((if (pressed) 2.dp else 1.dp).toPx()),
                        )
                        val ring = (if (pressed) 2.dp else 1.dp).toPx()
                        drawRoundRect(
                            Color.Black.copy(alpha = 0.5f),
                            topLeft - Offset(ring, ring),
                            Size(side + 2 * ring, side + 2 * ring),
                            CornerRadius(if (pressed) 5.dp.toPx() else 2.dp.toPx()),
                            style = Stroke(1.dp.toPx()),
                        )
                    }
                },
        )
        if (multi) {
            if (count > 2) {
                StepButton(MinusIcon, orcaString("Remove color"), enabled = true) {
                    page.render(page.state.removeGradientColor(), null, reset = true)
                }
            }
            // aria-disabled: a full gradient's + stays, dimmed, with the limit as its description.
            StepButton(
                PlusIcon,
                if (full) orcaString("Up to %d colors supported.").replace("%d", limit.toString()) else orcaString("Add color"),
                enabled = !full,
            ) {
                page.render(page.state.addGradientColor(), null, reset = true)
            }
        }
    }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = OrcaTheme.colors
    Box(
        Modifier
            .size(28.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(4.dp))
            .background(colors.buttonBackground)
            .orcaClickable(role = Role.Button, onClickLabel = description) { if (enabled) onClick() }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = colors.textSide, modifier = Modifier.size(10.dp))
    }
}

/**
 * An editor of the page: its label and text, which keeps what is typed while
 * it is the one typed in or holds an invalid value, and takes the colour's
 * value otherwise (render()); leaving it normalizes the text ("05" to "5").
 */
@Composable
private fun EditorField(
    id: String,
    page: PickerPage,
    shown: String,
    label: String?,
    description: String,
    keyboardType: KeyboardType,
    modifier: Modifier,
    unit: String? = null,
    onInput: (String) -> String,
) {
    var text by remember { mutableStateOf(shown) }
    val currentShown by rememberUpdatedState(shown)
    val invalid = id in page.invalid
    val currentInvalid by rememberUpdatedState(invalid)
    LaunchedEffect(page.reset) { text = currentShown }
    LaunchedEffect(shown, page.editor) { if (page.editor != id && !currentInvalid) text = currentShown }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val colors = OrcaTheme.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (label != null) {
            Text(label, color = if (invalid) colors.error else colors.textLabel, style = OrcaTheme.typography.body13, modifier = Modifier.padding(end = 4.dp))
        }
        OrcaTextField(
            value = text,
            onValueChange = { text = onInput(it) },
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focus ->
                    if (focused && !focus.isFocused) {
                        if (!currentInvalid) text = currentShown
                        if (page.editor == id) page.editor = null
                    }
                    focused = focus.isFocused
                }
                .semantics { contentDescription = description },
            unit = unit,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        )
    }
}

/**
 * A number input of the page (bindValue()): a whole number from 0 to [max];
 * a number past either end snaps to it, an empty field or another number is
 * invalid. [apply] changes the state with the value, or does it itself and
 * answers null.
 */
@Composable
private fun NumberField(
    id: String,
    page: PickerPage,
    value: Int,
    max: Int,
    label: String?,
    description: String,
    modifier: Modifier,
    unit: String? = null,
    apply: (Double) -> ColorPickerState?,
) {
    EditorField(id, page, value.toString(), label, description, KeyboardType.Number, modifier, unit) { raw ->
        var text = raw
        val number = text.toDoubleOrNull()?.takeIf { it.isFinite() }
        if (text.isNotEmpty() && number != null) {
            val clamped = number.coerceIn(0.0, max.toDouble())
            if (clamped != number) text = clamped.toInt().toString()
        }
        val typed = text.toDoubleOrNull()?.takeIf { it.isFinite() && it == floor(it) && it in 0.0..max.toDouble() }
        if (typed != null) {
            page.invalid.remove(id)
            val next = apply(typed)
            if (next != null) page.render(next, id) else page.editor = id
        } else {
            page.invalid[id] = INVALID_INPUT
        }
        text
    }
}

/** The bottom row: the original colour, the current one (which a tap saves), and the favorites. */
@Composable
private fun Swatches(page: PickerPage, selection: ColorSelection?, onSaveFavorite: () -> Unit) {
    // Favorites keep every colour, but only those this caller can select are shown.
    val shownOptions = page.state.options.copy(allowAlpha = true)
    val visible = page.favorites.filter { ColorPickerModel.normalize(it, shownOptions) != null }
    val originalLabel = orcaString("Original color")
    val saveLabel = orcaString("Save current color")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .size(PREVIEW_SIZE)
                .orcaClickable(role = Role.Button, onClickLabel = originalLabel) { page.render(page.state.applySelection(page.original), null, reset = true) }
                .semantics { contentDescription = originalLabel + "\n" + page.original.colors.joinToString(" → ") },
        ) {
            Swatch(page.original, Modifier.size(PREVIEW_SIZE), 12.dp)
            Badge(RevertIcon, Modifier.align(Alignment.BottomEnd))
        }
        Box(
            Modifier
                .size(PREVIEW_SIZE)
                .alpha(if (page.favoritesWritable) 1f else 0.6f)
                .orcaClickable(enabled = page.favoritesWritable && page.invalid.isEmpty(), role = Role.Button, onClickLabel = saveLabel, onClick = onSaveFavorite)
                .semantics { contentDescription = saveLabel + "\n" + selection?.colors.orEmpty().joinToString(" → ") },
        ) {
            Swatch(selection, Modifier.size(PREVIEW_SIZE), 12.dp)
            if (page.favoritesWritable) Badge(StarIcon, Modifier.align(Alignment.BottomEnd))
        }
        Column(
            Modifier
                .weight(1f)
                .widthIn(max = 24.dp * FAVORITE_COLUMNS + 4.dp * (FAVORITE_COLUMNS - 1)),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (row in 0 until 2) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (column in 0 until FAVORITE_COLUMNS) {
                        val favorite = visible.getOrNull(row * FAVORITE_COLUMNS + column)
                        val cell = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                        if (favorite != null) {
                            Swatch(
                                favorite,
                                cell
                                    .orcaClickable(role = Role.Button) { page.render(page.state.applySelection(favorite), null, reset = true) }
                                    .semantics { contentDescription = favorite.colors.joinToString(" → ") },
                                12.dp,
                            )
                        } else {
                            Box(
                                cell
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(OrcaTheme.colors.window)
                                    .border(1.dp, OrcaTheme.colors.border, RoundedCornerShape(4.dp)),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The hover icon of a preview, which a touch screen shows in its corner. */
@Composable
private fun Badge(icon: ImageVector, modifier: Modifier) {
    Image(rememberVectorPainter(icon), contentDescription = null, modifier = modifier.padding(2.dp).size(18.dp))
}

/** The palette toggle, the eyedropper where the app can sample ([onSample]), then OK and Cancel. */
@Composable
private fun Actions(
    sidebarOpen: Boolean,
    onToggleSidebar: () -> Unit,
    onSample: (() -> Unit)?,
    sampling: Boolean,
    canConfirm: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = OrcaTheme.colors
    val palettesLabel = orcaString("Palettes")
    val sampleLabel = orcaString("Pick color from screen")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (sidebarOpen) colors.accent else colors.buttonBackground)
                .orcaClickable(role = Role.Button, onClickLabel = palettesLabel, onClick = onToggleSidebar)
                .semantics {
                    contentDescription = palettesLabel
                    selected = sidebarOpen
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(PaletteIcon, contentDescription = null, tint = if (sidebarOpen) colors.onAccent else colors.text, modifier = Modifier.size(16.dp))
        }
        // eyedropperBtn, pressed while sampling (setSampling()).
        if (onSample != null) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (sampling) colors.accent else colors.buttonBackground)
                    .orcaClickable(role = Role.Button, onClickLabel = sampleLabel, onClick = onSample)
                    .semantics {
                        contentDescription = sampleLabel
                        selected = sampling
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(EyedropperIcon, contentDescription = null, tint = if (sampling) colors.onAccent else colors.text, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        OrcaButton(orcaString("OK"), onClick = onConfirm, enabled = canConfirm)
        OrcaButton(orcaString("Cancel"), onClick = onCancel, style = OrcaButtonStyle.Regular)
    }
}

/**
 * The palette sidebar: the palette's combo box, which the search button swaps
 * for a filter (closing it clears the filter), and the palette's colours this
 * caller can select. A solid colour edits the active colour, a gradient
 * replaces the selection.
 */
@Composable
private fun PalettePanel(
    page: PickerPage,
    paletteIds: List<String>,
    palette: String,
    onPalette: (String) -> Unit,
    listHeight: Dp,
    modifier: Modifier,
) {
    val catalog = LocalOrcaCatalog.current
    val colors = OrcaTheme.colors
    var searching by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    val query = if (searching) filter.trim().lowercase() else ""
    val options = page.state.options
    val entries = remember(palette, query, options, catalog) {
        ColorPickerPalettes.of(palette).mapNotNull { entry ->
            val selection = entry.selection()
            if (ColorPickerModel.normalize(selection, options) == null || !paletteMatches(entry, query) { catalog.translate(it) }) {
                null
            } else {
                entry to ColorPickerModel.normalize(selection, ColorPickerModel.FULL_OPTIONS.copy(maxGradientColors = options.maxGradientColors))
            }
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (searching) {
                OrcaTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = catalog.translate("Filter colors") },
                    hint = orcaString("Filter colors"),
                )
                OrcaIconButton(DesignR.drawable.orca_cross, orcaString("Search colors"), onClick = {
                    searching = false
                    filter = ""
                })
            } else {
                OrcaComboBox(
                    items = paletteIds,
                    selected = palette,
                    label = { id -> catalog.translate(ColorPickerPalettes.names.first { it.first == id }.second) },
                    onSelect = onPalette,
                    modifier = Modifier.weight(1f),
                )
                OrcaIconButton(DesignR.drawable.orca_search, orcaString("Search colors"), onClick = { searching = true })
            }
        }
        if (entries.isEmpty()) {
            Text(orcaString("No matching colors"), color = colors.textSide, style = OrcaTheme.typography.body13, modifier = Modifier.padding(vertical = 8.dp))
        } else {
            LazyColumn(Modifier.height(listHeight)) {
                items(entries) { (entry, swatch) ->
                    val name = paletteName(entry.name) { catalog.translate(it) }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .orcaClickable(role = Role.Button) {
                                // Solid palette colours edit the active colour while the gradient mode is on.
                                val next = if (entry.grad != null) page.state.applySelection(entry.selection()) else page.state.setHex(entry.hex!!)
                                page.render(next, null, reset = true)
                            }
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Swatch(swatch, Modifier.size(width = 28.dp, height = 18.dp), 12.dp)
                        Text(
                            name,
                            color = colors.text,
                            style = OrcaTheme.typography.body13,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/** A selection over the page's checkerboard, so that a translucent colour shows it through. */
@Composable
private fun Swatch(selection: ColorSelection?, modifier: Modifier, tile: Dp) {
    val checker = checkerColors()
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier
            .clip(shape)
            .drawBehind {
                checkerboard(tile.toPx(), checker.first, checker.second)
                if (selection != null) drawRect(selectionBrush(selection))
            }
            .border(1.dp, OrcaTheme.colors.border, shape),
    )
}

/** The palette entry as a selection: a gradient of its colours, or its colour. */
private fun ColorPaletteEntry.selection(): ColorSelection =
    grad?.let { ColorSelection(ColorSelectionType.GRADIENT, it.split("-")) } ?: ColorSelection.solid(hex.orEmpty())

/** paletteName(): a RAL entry's code and its translated name, a grey's percentage as it is, any other translated. */
private fun paletteName(name: String, translate: (String) -> String): String {
    RAL_NAME.matchEntire(name)?.let { return "${it.groupValues[1]} ${translate(it.groupValues[2])}" }
    return if (GREY_NAME.matches(name)) name else translate(name)
}

/** paletteMatches(): every word of the filter in the shown name, the English one, or the hex digits. */
private fun paletteMatches(entry: ColorPaletteEntry, query: String, translate: (String) -> String): Boolean {
    if (query.isEmpty()) return true
    val haystack = listOf(paletteName(entry.name, translate), entry.name, entry.hex.orEmpty(), entry.grad.orEmpty()).joinToString(" ").lowercase()
    return query.split(Regex("\\s+")).all { word -> haystack.contains(word.removePrefix("#")) }
}

/** selectionBackground(): a gradient from left to right, or the colour. */
private fun selectionBrush(selection: ColorSelection): Brush =
    if (selection.type == ColorSelectionType.GRADIENT) Brush.horizontalGradient(selection.colors.map(::hexColor)) else SolidColor(hexColor(selection.colors[0]))

/** --checker-light and --checker-dark of the dialogs' theme.css. */
@Composable
private fun checkerColors(): Pair<Color, Color> =
    if (OrcaTheme.colors.isDark) Color(0xFF68686F) to Color(0xFF414148) else Color(0xFFEEEEEE) to Color(0xFFAAAAAA)

/** --checkerboard: a conic gradient of [tile] squares, dark at the top left and the bottom right of each. */
private fun DrawScope.checkerboard(tile: Float, light: Color, dark: Color) {
    drawRect(light)
    val half = tile / 2
    var y = 0f
    var row = 0
    while (y < size.height) {
        var x = 0f
        var column = 0
        while (x < size.width) {
            if ((row + column) % 2 == 0) drawRect(dark, Offset(x, y), Size(min(half, size.width - x), min(half, size.height - y)))
            x += half
            column++
        }
        y += half
        row++
    }
}

private fun hexColor(hex: String): Color = ColorPickerModel.parseHex(hex)?.toComposeColor() ?: Color.Transparent

private fun ColorBytes.toComposeColor() = Color(red, green, blue, alpha)

private fun hslColor(hue: Double, saturation: Double, lightness: Double): Color =
    ColorPickerModel.hslToRgb(hue, saturation, lightness).let { Color(it[0], it[1], it[2]) }

/** An icon of the page from its SVG paths, on a [viewport] grid. */
private fun pageIcon(name: String, viewport: Float, vararg paths: IconPath): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = viewport.dp, defaultHeight = viewport.dp, viewportWidth = viewport, viewportHeight = viewport).apply {
        for (path in paths) {
            addPath(
                pathData = addPathNodes(path.data),
                fill = path.fill?.let { SolidColor(it) },
                stroke = path.stroke?.let { SolidColor(it) },
                strokeLineWidth = path.strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private class IconPath(val data: String, val fill: Color? = null, val stroke: Color? = null, val strokeWidth: Float = 1f)

/** index.html's paletteToggle icon. */
private val PaletteIcon = pageIcon(
    "palettes",
    16f,
    IconPath("M2.5,1.5h11a2,2 0 0 1 2,2v9a2,2 0 0 1 -2,2h-11a2,2 0 0 1 -2,-2v-9a2,2 0 0 1 2,-2z M4.5,1.5v13", stroke = Color.Black),
)

/** index.html's eyedropperBtn icon. */
private val EyedropperIcon = pageIcon(
    "eyedropper",
    16f,
    IconPath("M7.5,2.5L13.5,8.5 M3.5,9.5H9.5", stroke = Color.Black),
    IconPath("M10.5,3.5h-1l-7,7-.72,2.86c-.13.52.34.98.85.85l2.86-.72,7-7v-1", stroke = Color.Black),
    IconPath("M10.5,3.5c0-1.1.9-2,2-2s2,.9,2,2-.9,2-2,2", stroke = Color.Black, strokeWidth = 1.1f),
)

/** gradientAdd and gradientRemove. */
private val PlusIcon = pageIcon("add_color", 10f, IconPath("M0,4h10v2h-10z M4,0h2v10h-2z", fill = Color.Black))
private val MinusIcon = pageIcon("remove_color", 10f, IconPath("M0,4h10v2h-10z", fill = Color.Black))

/** originalPreview's revert icon. */
private val RevertIcon = pageIcon(
    "original_color",
    24f,
    IconPath("M23,11.5a11.5,11.5 0 1 1 -23,0a11.5,11.5 0 1 1 23,0z", fill = Color(0xFFFF6F00)),
    IconPath("M5.5,5.5V9.5H9.5", stroke = Color.White),
    IconPath("M5.84,9.5c.82-2.33,3.05-4,5.66-4,3.31,0,6,2.69,6,6s-2.69,6-6,6c-2.95,0-5.41-2.13-5.91-4.94", stroke = Color.White),
)

/** colorPreview's star, which saves the colour. */
private val StarIcon = pageIcon(
    "save_color",
    24f,
    IconPath("M23,11.5a11.5,11.5 0 1 1 -23,0a11.5,11.5 0 1 1 23,0z", fill = Color(0xFF009688)),
    IconPath(
        "M11.85,5.11l1.43,4.39h4.61c.35,0,.5.45.22.66l-3.73,2.71,1.43,4.39c.11.34-.28.62-.56.41l-3.73-2.71-3.73,2.71c-.29.21-.67-.07-.56-.41l1.43-4.39-3.73-2.71c-.29-.21-.14-.66.22-.66h4.61s1.43-4.39,1.43-4.39c.11-.34.59-.34.7,0Z",
        stroke = Color.White,
    ),
)

private val RAL_NAME = Regex("^(\\d{4}) (.+)$")
private val GREY_NAME = Regex("^%\\d+$")

/** The editors' ids. */
private const val HEX = "hex"
private const val OPACITY = "opacity"
private val HSL_FIELDS = listOf("h", "s", "l")
private val RGB_FIELDS = listOf("r", "g", "b")
private const val SATURATION_SLIDER = "saturation_slider"
private const val OPACITY_SLIDER = "opacity_slider"

/** The messages of an invalid editor (msgids). */
private const val HEX_MESSAGE = "Enter a complete hexadecimal color"
private const val INVALID_INPUT = "Invalid input"

/** --preview-size and the favorites' grid of 8 × 2 (saved-grid). */
private val PREVIEW_SIZE = 52.dp
private const val FAVORITE_COLUMNS = 8

/** The dialog's width on a large window: the picker, and the palette sidebar beside it. */
private val NARROW_WIDTH = 420.dp
private val SIDEBAR_WIDTH = 220.dp
private val WIDE_WIDTH = NARROW_WIDTH + SIDEBAR_WIDTH + 12.dp

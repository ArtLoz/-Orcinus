package app.orcinus.shadow.core.ui.color

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaFilamentSwatch
import app.orcinus.shadow.core.designsystem.component.OrcaSheet
import app.orcinus.shadow.core.designsystem.component.orcaClickable
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.ColorPickerModel
import app.orcinus.shadow.core.model.ColorSelection
import app.orcinus.shadow.core.model.FilamentColorCode
import app.orcinus.shadow.core.model.FilamentColorCodes
import app.orcinus.shadow.core.model.FilamentColorPicker
import app.orcinus.shadow.core.model.FilamentColorPickerValue
import app.orcinus.shadow.core.model.FilamentColorType
import app.orcinus.shadow.core.ui.orca.orcaLanguageOf
import app.orcinus.shadow.core.ui.orca.orcaString

/**
 * OrcaSlicer 2.5's FilamentPickerDialog, which the swatch of a sidebar slot
 * opens instead of ColorPickerDialog for a Bambu Lab filament whose official
 * colours are known ([FilamentColorCodes.dataLoaded]): the slot's colour with
 * its name and code, the official colours of the filament in a grid of nine
 * columns, and "More Colors", which opens ColorPickerDialog for any other
 * colour. [ordered] is the slot's colours in their order
 * (filament_color_picker_value()). OK hands [onConfirm] the colours chosen and
 * whether they fade, as sync_colour_config() takes them, once a colour was
 * chosen (HasSelectionChanged()).
 */
@Composable
fun FilamentPickerDialog(
    codes: FilamentColorCodes,
    ordered: FilamentColorPickerValue,
    onConfirm: (colors: List<String>, gradient: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    // FilamentColorCode::GetFilaColorName() goes by the app's language.
    val language = orcaLanguageOf(LocalConfiguration.current.locales[0]).catalog
    val unknown = orcaString("Unknown")
    val nameOf = { code: FilamentColorCode -> code.name(language) ?: unknown }
    val page = remember(codes) { FilamentPickerState.open(codes, ordered, nameOf) }
    var choosingMore by remember { mutableStateOf(false) }

    if (choosingMore) {
        // The "More Colors" button: ColorPickerDialog with the colours as they
        // stand, in their order where the slot's are still the ones shown.
        val current = page.ordered ?: FilamentColorPickerValue(page.colors.map(::htmlSyntax), page.type == FilamentColorType.GRADIENT)
        val initial = FilamentColorPicker.initial(current)
        ColorPickerDialog(
            initial = initial,
            options = FilamentColorPicker.OPTIONS,
            preserveMultiColor = FilamentColorPicker.selection(current) == null,
            onConfirm = { selection ->
                choosingMore = false
                if (FilamentColorPicker.changed(initial, selection)) page.chooseCustom(selection)
            },
            onDismiss = { choosingMore = false },
        )
        return
    }

    val colors = OrcaTheme.colors
    OrcaSheet(onDismissRequest = onDismiss, skipPartiallyExpanded = true) {
        Column(
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Text(orcaString("Select Filament"), color = colors.text, style = OrcaTheme.typography.head16, modifier = Modifier.padding(bottom = 12.dp))
            // CreatePreviewPanel(): the colour, its name and code, and the filament.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Swatch(page.previewColors, page.previewGradient, Modifier.size(50.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            page.label.text(),
                            color = colors.text,
                            style = OrcaTheme.typography.body14,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (page.code.isNotEmpty()) {
                            Text("(${page.code})", color = colors.text, style = OrcaTheme.typography.body14, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp))
                        }
                    }
                    Text(codes.filamentType, color = colors.textSide, style = OrcaTheme.typography.body13, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // CreateSeparatorLine()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                Text(orcaString("Official Filament"), color = colors.textSide, style = OrcaTheme.typography.body13)
                HorizontalDivider(color = colors.separator, thickness = 1.dp, modifier = Modifier.padding(start = 8.dp).weight(1f))
            }
            // CreateColorGrid(): COLS columns, a scroll past MAX_VISIBLE_ROWS rows.
            LazyVerticalGrid(
                columns = GridCells.Fixed(COLS),
                horizontalArrangement = Arrangement.spacedBy(GRID_GAP),
                verticalArrangement = Arrangement.spacedBy(GRID_GAP),
                modifier = Modifier
                    // On a short screen (a phone held sideways) the grid gives up rows, not the buttons under it.
                    .weight(1f, fill = false)
                    .padding(vertical = 8.dp)
                    .heightIn(max = (CELL * MAX_VISIBLE_ROWS) + GRID_GAP * (MAX_VISIBLE_ROWS - 1)),
            ) {
                itemsIndexed(codes.codes) { index, code ->
                    val name = nameOf(code)
                    val chosen = index in page.highlighted
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(2.dp))
                            // OnButtonPaint(): the selected colour's green border.
                            .then(if (chosen) Modifier.border(2.dp, SELECTED_BORDER, RoundedCornerShape(2.dp)) else Modifier)
                            .orcaClickable(role = Role.Button, onClickLabel = name) { page.chooseCode(index, code, name) }
                            .semantics {
                                contentDescription = name
                                selected = chosen
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Swatch(code.colors, code.type == FilamentColorType.GRADIENT, Modifier.fillMaxWidth(0.8f).aspectRatio(1f))
                    }
                }
            }
            // CreateMoreInfoButton()
            OrcaButton("+ " + orcaString("More Colors"), onClick = { choosingMore = true }, style = OrcaButtonStyle.Regular, modifier = Modifier.fillMaxWidth())
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                OrcaButton(
                    orcaString("OK"),
                    onClick = {
                        val result = page.result()
                        if (result != null) onConfirm(result.colors, result.gradient) else onDismiss()
                    },
                )
                OrcaButton(orcaString("Cancel"), onClick = onDismiss, style = OrcaButtonStyle.Regular)
            }
        }
    }
}

/** What the preview's first label holds: a colour's name or colours, or one of the dialog's own texts. */
private sealed interface PreviewLabel {
    data class Plain(val text: String) : PreviewLabel

    data class Msgid(val msgid: String) : PreviewLabel
}

@Composable
private fun PreviewLabel.text(): String = when (this) {
    is PreviewLabel.Plain -> text
    is PreviewLabel.Msgid -> orcaString(msgid)
}

/**
 * The dialog's state: m_cur_filament_color (its colours, in the order its set
 * keeps them, and type), m_ordered_color, m_custom_selection,
 * m_selection_changed, the preview and the grid's selected colours.
 */
private class FilamentPickerState(
    colors: List<String>,
    type: FilamentColorType,
    ordered: FilamentColorPickerValue?,
    label: PreviewLabel,
    code: String,
    highlighted: Set<Int>,
) {
    var colors by mutableStateOf(colors)
        private set
    var type by mutableStateOf(type)
        private set
    var ordered by mutableStateOf(ordered)
        private set
    var custom by mutableStateOf<ColorSelection?>(null)
        private set
    var changed by mutableStateOf(false)
        private set
    var previewColors by mutableStateOf(colors)
        private set
    var previewGradient by mutableStateOf(type == FilamentColorType.GRADIENT)
        private set
    var label by mutableStateOf(label)
        private set
    var code by mutableStateOf(code)
        private set
    var highlighted by mutableStateOf(highlighted)
        private set

    /** A button of the grid: its colour becomes the one chosen (UpdatePreview(), UpdateButtonStates()). */
    fun chooseCode(index: Int, code: FilamentColorCode, name: String) {
        changed = true
        ordered = null
        custom = null
        colors = code.colors
        type = code.type
        preview(code, name)
        highlighted = setOf(index)
    }

    /** ColorPickerDialog's OK of "More Colors": a colour of the user's own (UpdateCustomColorPreview()). */
    fun chooseCustom(selection: ColorSelection) {
        val value = FilamentColorPicker.result(selection)
        custom = selection
        ordered = value
        changed = true
        colors = value.colors.mapNotNull { ColorPickerModel.parseHex(it)?.let(ColorPickerModel::toHex) }
            .distinct()
            .sortedWith(HSV_ORDER)
        type = if (value.gradient) FilamentColorType.GRADIENT else FilamentColorType.SINGLE
        previewColors = value.colors
        previewGradient = value.gradient
        label = PreviewLabel.Plain(value.colors.joinToString(" / ") { htmlSyntax(it) })
        code = ""
        highlighted = emptySet()
    }

    /**
     * OK: the custom selection as filament_color_picker_result() writes it, or
     * the chosen colour's colours in HTML syntax and whether they fade; null
     * when nothing was chosen.
     */
    fun result(): FilamentColorPickerValue? {
        if (!changed) return null
        custom?.let { return FilamentColorPicker.result(it) }
        if (colors.isEmpty()) return null
        return FilamentColorPickerValue(colors.map(::htmlSyntax), type == FilamentColorType.GRADIENT)
    }

    private fun preview(code: FilamentColorCode, name: String) {
        previewColors = code.colors
        previewGradient = code.type == FilamentColorType.GRADIENT
        label = PreviewLabel.Plain(name)
        this.code = code.code
    }

    companion object {
        /**
         * The constructor: the slot's colours and their name in the catalogue
         * (m_cur_color_name), SetupLabelsContent(), and CreateColorGrid(),
         * which takes the colour of a button named so as the one chosen.
         */
        fun open(codes: FilamentColorCodes, ordered: FilamentColorPickerValue, nameOf: (FilamentColorCode) -> String): FilamentPickerState {
            val current = codes.codes.getOrNull(codes.currentCode)
            val currentName = current?.let(nameOf).orEmpty()
            val label = when {
                currentName.isNotEmpty() -> PreviewLabel.Plain(currentName)
                codes.currentColors.isEmpty() -> PreviewLabel.Msgid("Null Color")
                codes.currentColors.size == 1 -> PreviewLabel.Plain(htmlSyntax(codes.currentColors[0]))
                else -> PreviewLabel.Msgid("Multiple Color")
            }
            val state = FilamentPickerState(
                colors = codes.currentColors,
                type = codes.currentType,
                ordered = ordered,
                label = label,
                code = if (currentName.isNotEmpty()) current?.code.orEmpty() else "",
                highlighted = emptySet(),
            )
            if (currentName.isNotEmpty()) {
                val matching = codes.codes.indices.filter { nameOf(codes.codes[it]) == currentName }
                matching.lastOrNull()?.let { last ->
                    val code = codes.codes[last]
                    state.colors = code.colors
                    state.type = code.type
                    state.preview(code, currentName)
                }
                state.highlighted = matching.toSet()
            }
            return state
        }
    }
}

/** create_filament_bitmap() of colours given as hex. */
@Composable
private fun Swatch(hexes: List<String>, gradient: Boolean, modifier: Modifier) {
    val colors = hexes.mapNotNull { hex -> ColorPickerModel.parseHex(hex)?.let { Color(it.red, it.green, it.blue, it.alpha) } }
    OrcaFilamentSwatch(colors, gradient, modifier.border(1.dp, OrcaTheme.colors.border))
}

/**
 * wxColour::GetAsString(wxC2S_HTML_SYNTAX): "#RRGGBB" in capitals for an
 * opaque colour, "#RRGGBBAA" for a translucent one.
 */
private fun htmlSyntax(hex: String): String {
    val color = ColorPickerModel.parseHex(hex) ?: return hex
    val full = ColorPickerModel.toHex(color)
    return if (color.alpha == 255) full.substring(0, 7) else full
}

/** wxColorSorter: by hue, saturation, value, then alpha (wxColourToHSV()). */
private val HSV_ORDER = Comparator<String> { left, right ->
    val a = ColorPickerModel.parseHex(left)!!
    val b = ColorPickerModel.parseHex(right)!!
    val ha = hsv(a.red, a.green, a.blue)
    val hb = hsv(b.red, b.green, b.blue)
    when {
        ha[0] != hb[0] -> ha[0].compareTo(hb[0])
        ha[1] != hb[1] -> ha[1].compareTo(hb[1])
        ha[2] != hb[2] -> ha[2].compareTo(hb[2])
        else -> a.alpha.compareTo(b.alpha)
    }
}

/** wxColourToHSV() */
private fun hsv(red: Int, green: Int, blue: Int): DoubleArray {
    val r = red / 255.0
    val g = green / 255.0
    val b = blue / 255.0
    val maxc = maxOf(r, g, b)
    val minc = minOf(r, g, b)
    val delta = maxc - minc
    var h = 0.0
    var s = 0.0
    if (delta > 0.00001) {
        h = when (maxc) {
            r -> 60.0 * (((g - b) / delta) % 6.0)
            g -> 60.0 * (((b - r) / delta) + 2.0)
            else -> 60.0 * (((r - g) / delta) + 4.0)
        }
        if (h < 0) h += 360.0
        s = delta / maxc
    }
    return doubleArrayOf(h, s, maxc)
}

/** COLS and MAX_VISIBLE_ROWS of FilamentPickerDialog.cpp. */
private const val COLS = 9
private const val MAX_VISIBLE_ROWS = 7

/** COLOR_BTN_SIZE and GRID_GAP, a finger's size on a phone. */
private val CELL = 34.dp
private val GRID_GAP = 2.dp

/** OnButtonPaint()'s pen, "#009688". */
private val SELECTED_BORDER = Color(0xFF009688)

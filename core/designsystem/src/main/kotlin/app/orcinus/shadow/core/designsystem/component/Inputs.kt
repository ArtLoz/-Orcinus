package app.orcinus.shadow.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.orcinus.shadow.core.designsystem.R
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * OrcaSlicer's parameter input (Widgets/TextInput): a thin bordered box with an
 * optional unit on the right, then [trailing] content at the edge of the box,
 * such as the drop-down arrow of an editable combo box (Widgets/ComboBox). The
 * border turns to the accent colour on focus. [hint] shows while the box is
 * empty, as a search control's descriptive text does.
 */
@Composable
fun OrcaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    unit: String? = null,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    textStyle: TextStyle = OrcaTheme.typography.body14,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    hint: String? = null,
) {
    val colors = OrcaTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.height(OrcaTheme.dimensions.parameterControlHeight),
        enabled = enabled,
        singleLine = true,
        textStyle = textStyle.copy(color = if (enabled) colors.text else colors.textDisabled),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        cursorBrush = SolidColor(colors.accent),
        interactionSource = interaction,
        decorationBox = { field ->
            Row(
                modifier = Modifier
                    .clip(OrcaTheme.shapes.control)
                    .background(if (enabled) colors.window else colors.controlDisabledBackground)
                    .border(1.dp, if (focused) colors.accent else colors.border, OrcaTheme.shapes.control)
                    .padding(start = 8.dp, end = if (trailing == null) 8.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (hint != null && value.isEmpty()) {
                        Text(hint, color = colors.textSide, style = textStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    field()
                }
                unit?.let { Text(it, color = colors.textSide, style = OrcaTheme.typography.body12, modifier = Modifier.padding(start = 6.dp)) }
                trailing?.invoke(this)
            }
        },
    )
}

/**
 * The closed state of OrcaSlicer's combo box: bordered field, selected text, and
 * its drop_down arrow. [leading] holds content such as a filament colour slot.
 */
@Composable
fun OrcaComboField(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    leading: @Composable RowScope.() -> Unit = {},
) {
    val colors = OrcaTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(OrcaTheme.dimensions.controlHeight)
            .clip(OrcaTheme.shapes.control)
            .background(if (enabled) colors.window else colors.controlDisabledBackground)
            .border(1.dp, colors.border, OrcaTheme.shapes.control)
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, role = Role.DropdownList, onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Text(
            text = text,
            color = if (enabled) colors.text else colors.textDisabled,
            style = OrcaTheme.typography.body14,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onClick != null) {
            Icon(painterResource(R.drawable.orca_drop_down), contentDescription = null, tint = colors.textSide, modifier = Modifier.size(OrcaTheme.dimensions.iconSmall))
        }
    }
}

/** OrcaSlicer's combo box: [OrcaComboField] with a drop-down list, the checked item tinted with the accent. */
@Composable
fun <T> OrcaComboBox(
    items: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: @Composable RowScope.() -> Unit = {},
    /** What stands before every item of the list, as OrcaSlicer's BitmapComboBox draws an icon. */
    itemLeading: (@Composable (T) -> Unit)? = null,
) {
    val colors = OrcaTheme.colors
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OrcaComboField(label(selected), enabled = enabled, onClick = { expanded = true }, leading = leading)
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.window,
            shape = OrcaTheme.shapes.control,
        ) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(label(item), color = colors.text, style = OrcaTheme.typography.body14) },
                    onClick = {
                        expanded = false
                        onSelect(item)
                    },
                    leadingIcon = itemLeading?.let { leadingOf -> { leadingOf(item) } },
                    modifier = if (item == selected) Modifier.background(colors.accentSelected) else Modifier,
                )
            }
        }
    }
}

/** The numbered square of a filament slot, filled with the filament colour. */
@Composable
fun OrcaFilamentSlot(
    number: Int,
    modifier: Modifier = Modifier,
    color: Color = OrcaTheme.colors.accent,
) {
    Box(
        modifier = modifier
            .size(22.dp)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        // A pale filament needs dark text over it, as OrcaSlicer's own colour
        // fields pick the ink for the swatch they stand on.
        Text(
            number.toString(),
            color = if (color.luminance() > LIGHT_SWATCH) Color.Black else Color.White,
            style = OrcaTheme.typography.body13,
        )
    }
}

/** Above this a swatch is pale enough to take dark text. */
private const val LIGHT_SWATCH = 0.45f

/**
 * The numbered swatch of a filament with its colours, as OrcaSlicer's
 * sidebar draws it (get_extruder_color_icons()): an opaque colour as
 * [OrcaFilamentSlot] does, a translucent one over a checkerboard; two colours
 * halve it, three and four split it into thirds and quarters, and more, or a
 * [gradient], fade from left to right (create_filament_bitmap()). The number
 * over several colours is white with a dark outline.
 */
@Composable
fun OrcaFilamentSlot(
    number: Int,
    colors: List<Color>,
    gradient: Boolean,
    modifier: Modifier = Modifier,
) {
    val single = colors.singleOrNull()
    if (single != null && single.alpha >= 1f) {
        OrcaFilamentSlot(number = number, modifier = modifier, color = single)
        return
    }
    Box(
        modifier = modifier
            .size(22.dp)
            .drawBehind { drawFilamentColors(colors.ifEmpty { listOf(DEFAULT_FILAMENT_COLOR) }, gradient) },
        contentAlignment = Alignment.Center,
    ) {
        if (single != null) {
            // get_extruder_color_icon(): the ink suits the colour over the checkerboard's average shade.
            val composite = { channel: Float -> (channel * 255 * single.alpha + 236 * (1 - single.alpha)) / 255 }
            val luminance = 0.299f * composite(single.red) + 0.587f * composite(single.green) + 0.114f * composite(single.blue)
            Text(number.toString(), color = if (luminance < 0.51f) Color.White else Color.Black, style = OrcaTheme.typography.body13)
        } else {
            // A thin dark outline in four directions, then the white number over it.
            for ((x, y) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
                Text(
                    number.toString(),
                    color = NUMBER_OUTLINE,
                    style = OrcaTheme.typography.body13,
                    modifier = Modifier.offset(x = (x * 0.75f).dp, y = (y * 0.75f).dp),
                )
            }
            Text(number.toString(), color = Color.White, style = OrcaTheme.typography.body13)
        }
    }
}

/**
 * A filament's colours without a number, as create_filament_bitmap() draws
 * them for FilamentPickerDialog; no colours leave it empty (wxNullColour).
 */
@Composable
fun OrcaFilamentSwatch(colors: List<Color>, gradient: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.drawBehind { if (colors.isNotEmpty()) drawFilamentColors(colors, gradient) })
}

/** create_filament_bitmap(), over BitmapDC's checkerboard where a colour is translucent. */
private fun DrawScope.drawFilamentColors(colors: List<Color>, gradient: Boolean) {
    if (colors.any { it.alpha < 1f }) {
        // checkerboard_brush(): squares of a fifth of the height, white and (217, 217, 217).
        val square = max(1f, size.height / 5)
        drawRect(Color.White)
        var y = 0f
        var row = 0
        while (y < size.height) {
            var x = if (row % 2 == 0) square else 0f
            while (x < size.width) {
                drawRect(CHECKER_GREY, Offset(x, y), Size(min(square, size.width - x), min(square, size.height - y)))
                x += 2 * square
            }
            y += square
            row++
        }
    }
    val width = size.width
    val height = size.height
    when {
        colors.size == 1 -> drawRect(colors[0])
        gradient || colors.size > 4 -> drawRect(Brush.horizontalGradient(colors))
        colors.size == 2 -> {
            val half = floor(width / 2)
            drawRect(colors[0], Offset.Zero, Size(half, height))
            drawRect(colors[1], Offset(half, 0f), Size(width - half, height))
        }
        colors.size == 3 -> {
            val third = floor(width / 3)
            drawRect(colors[0], Offset.Zero, Size(third, height))
            drawRect(colors[1], Offset(third, 0f), Size(third, height))
            drawRect(colors[2], Offset(2 * third, 0f), Size(width - 2 * third, height))
        }
        else -> {
            val halfWidth = ceil(width / 2)
            val halfHeight = ceil(height / 2)
            drawRect(colors[0], Offset.Zero, Size(halfWidth, halfHeight))
            drawRect(colors[1], Offset(halfWidth, 0f), Size(width - halfWidth, halfHeight))
            drawRect(colors[2], Offset(0f, halfHeight), Size(halfWidth, height - halfHeight))
            drawRect(colors[3], Offset(halfWidth, halfHeight), Size(width - halfWidth, height - halfHeight))
        }
    }
}

/** get_extruder_color_icon()'s colour for a filament without colours. */
private val DEFAULT_FILAMENT_COLOR = Color(0xFF636363)

/** The outline of a multi-colour swatch's number, "#262E30". */
private val NUMBER_OUTLINE = Color(0xFF262E30)

/** BitmapCache's checkerboard grey, (217, 217, 217). */
private val CHECKER_GREY = Color(0xFFD9D9D9)

/** A leading icon for combo fields, spaced like OrcaSlicer's preset icons. */
@Composable
fun RowScope.OrcaFieldIcon(@DrawableRes icon: Int) {
    Icon(painterResource(icon), contentDescription = null, tint = OrcaTheme.colors.textSide, modifier = Modifier.size(OrcaTheme.dimensions.iconSmall))
    Spacer(Modifier.width(8.dp))
}

/**
 * OrcaSlicer's SpinInput (Widgets/SpinInput): a whole number with its unit
 * between the decrease and increase arrows, kept within [range] and moved by
 * [step]. A disabled one only shows its value.
 */
@Composable
fun OrcaSpinInput(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    decreaseDescription: String,
    increaseDescription: String,
    modifier: Modifier = Modifier,
    step: Int = 1,
    unit: String? = null,
    enabled: Boolean = true,
) {
    val colors = OrcaTheme.colors
    Row(
        modifier = modifier
            .height(OrcaTheme.dimensions.parameterControlHeight)
            .clip(OrcaTheme.shapes.control)
            .background(if (enabled) colors.window else colors.controlDisabledBackground)
            .border(1.dp, colors.border, OrcaTheme.shapes.control),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpinArrow(R.drawable.orca_spin_dec, decreaseDescription, enabled && value > range.first) {
            onValueChange((value - step).coerceIn(range))
        }
        Text(
            text = if (unit == null) value.toString() else "$value $unit",
            color = if (enabled) colors.text else colors.textDisabled,
            style = OrcaTheme.typography.body14,
            maxLines = 1,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
        )
        SpinArrow(R.drawable.orca_spin_inc, increaseDescription, enabled && value < range.last) {
            onValueChange((value + step).coerceIn(range))
        }
    }
}

@Composable
private fun SpinArrow(@DrawableRes icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = OrcaTheme.colors
    Box(
        modifier = Modifier
            .size(OrcaTheme.dimensions.parameterControlHeight)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = description,
            tint = if (enabled) colors.textSide else colors.textDisabled,
            modifier = Modifier.size(OrcaTheme.dimensions.iconSmall),
        )
    }
}

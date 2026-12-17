package app.orcinus.shadow.core.ui.plate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaCheckBox
import app.orcinus.shadow.core.designsystem.component.OrcaComboField
import app.orcinus.shadow.core.designsystem.component.OrcaSheet
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.ColorDecomposeDialogState
import app.orcinus.shadow.core.model.ColorDecomposeMode
import app.orcinus.shadow.core.model.ColorDecomposeResult
import app.orcinus.shadow.core.model.ColorDecomposition
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.parseFilamentColor
import app.orcinus.shadow.core.ui.orca.orcaString
import app.orcinus.shadow.core.ui.orca.orcaText
import app.orcinus.shadow.core.designsystem.R as DesignR

/**
 * ColorDecomposeDialog of OrcaSlicer 2.5 ("Decompose Color"): the target
 * colour and the one the chosen recipe gives; the type the recipes go by,
 * among the project's filaments and the standard recommendations; and a card
 * per mode that has one (the material list of the project, CMYW, RYBW), each
 * with its components and their shares, the chosen one checked. OK waits for
 * a card, and the filament limit can stop it with its warning.
 *
 * [load] gives the dialog's results for a type, empty for the one it opens
 * with; [filamentCount] counts the filaments there are (the plate's when
 * null) and [newPhysical] the base colours a result adds (the engine's count
 * when null), against [maxFilaments]. [onConfirm] gets the dialog's results
 * and the chosen one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorDecomposeDialog(
    load: suspend (preferredType: String) -> ColorDecomposition?,
    maxFilaments: Int,
    onConfirm: (ColorDecomposition, ColorDecomposeResult) -> Unit,
    onDismiss: () -> Unit,
    filamentCount: Int? = null,
    newPhysical: ((ColorDecomposition, ColorDecomposeResult) -> Int)? = null,
) {
    val colors = OrcaTheme.colors
    var requested by remember { mutableStateOf("") }
    var state by remember { mutableStateOf<ColorDecomposeDialogState?>(null) }
    LaunchedEffect(requested) {
        val decomposition = load(requested)
        if (decomposition == null) {
            if (state == null) onDismiss()
            return@LaunchedEffect
        }
        // The type combo's event: update_card_visibility(), then compute_decomposition().
        state = state?.copy(decomposition = decomposition)?.shown() ?: ColorDecomposeDialogState.opened(decomposition)
    }
    OrcaSheet(onDismissRequest = onDismiss, skipPartiallyExpanded = true) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(orcaString("Decompose Color"), color = colors.text, style = OrcaTheme.typography.head16, modifier = Modifier.padding(top = 4.dp))
            val current = state
            if (current == null) {
                CircularProgressIndicator(color = colors.accent, modifier = Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
                return@Column
            }
            val decomposition = current.decomposition
            // create_filament_selector()
            TypeSelector(decomposition, onSelect = { requested = it })
            // create_target_color_section() and update_matched_color_display()
            Text(orcaString("Target Color"), color = colors.text, style = OrcaTheme.typography.head14)
            val result = current.result
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Swatch(decomposition.target, 28)
                Text(rgbText(decomposition.target), color = colors.text, style = OrcaTheme.typography.body13)
                Text("→", color = colors.text, style = OrcaTheme.typography.body13)
                val matched = result?.matchedColor?.ifEmpty { null } ?: decomposition.target
                Swatch(matched, 28)
                Text(rgbText(matched), color = colors.text, style = OrcaTheme.typography.head13)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.border))
            // create_mode_selection_section()
            Text(orcaString("Select Color Decomposition"), color = colors.text, style = OrcaTheme.typography.head14)
            val visible = current.visible
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (ColorDecomposeMode.MATERIAL_LIST in visible) {
                    ModeColumn(orcaString("Arbitrary Mode")) {
                        ModeCard(current, ColorDecomposeMode.MATERIAL_LIST, orcaString("Material List")) { state = current.select(it) }
                    }
                }
                if (ColorDecomposeMode.CMYW in visible || ColorDecomposeMode.RYBW in visible) {
                    ModeColumn(orcaString("Standard Mode")) {
                        // The two cards side by side while they fit, the second under the first on a narrow screen.
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ModeCard(current, ColorDecomposeMode.CMYW, "CMYW") { state = current.select(it) }
                            ModeCard(current, ColorDecomposeMode.RYBW, "RYBW") { state = current.select(it) }
                        }
                    }
                }
            }
            if (visible.isEmpty()) {
                Text(
                    orcaString("At least two filaments of the same material type are required for decomposition"),
                    color = colors.textSide,
                    style = OrcaTheme.typography.body13,
                )
            }
            // update_filament_limit_warning()
            val count = filamentCount ?: decomposition.filamentCount
            val added = result?.let { newPhysical?.invoke(decomposition, it) ?: it.newPhysical } ?: 0
            if (current.limitExceeded(count, maxFilaments, added)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(painterResource(DesignR.drawable.orca_obj_warning), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(16.dp))
                    Text(limitWarning(current.selected, maxFilaments), color = colors.error, style = OrcaTheme.typography.body13)
                }
            }
            // create_button_panel()
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                OrcaButton(orcaString("Cancel"), onClick = onDismiss, style = OrcaButtonStyle.Regular)
                OrcaButton(
                    orcaString("OK"),
                    onClick = { result?.let { onConfirm(decomposition, it) } },
                    enabled = result != null && current.canConfirm(count, maxFilaments, added),
                )
            }
        }
    }
}

/**
 * The type combo box: the project's filaments by type and the standard
 * recommendations, under their titles, which cannot be chosen.
 */
@Composable
private fun TypeSelector(decomposition: ColorDecomposition, onSelect: (String) -> Unit) {
    val colors = OrcaTheme.colors
    val items = ColorDecomposeDialogState.typeItems(decomposition.names, decomposition.types)
    val selected = items.firstOrNull { !it.title && it.type == decomposition.preferredType }
    var expanded by remember { mutableStateOf(false) }
    Box {
        OrcaComboField(selected?.label.orEmpty(), onClick = { expanded = true })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, containerColor = colors.window, shape = OrcaTheme.shapes.control) {
            items.forEach { item ->
                if (item.title) {
                    Text(
                        orcaString(item.label),
                        color = colors.textSide,
                        style = OrcaTheme.typography.body12,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text(item.label, color = colors.text, style = OrcaTheme.typography.body14) },
                        onClick = {
                            expanded = false
                            if (item.type != decomposition.preferredType) onSelect(item.type)
                        },
                        modifier = if (item == selected) Modifier.background(colors.accentSelected) else Modifier,
                    )
                }
            }
        }
    }
}

/** A group of mode cards under its label ("Arbitrary Mode", "Standard Mode"). */
@Composable
private fun ModeColumn(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = OrcaTheme.colors.textSide, style = OrcaTheme.typography.body12)
        content()
    }
}

/**
 * create_mode_card() and update_mode_card_content(): the mode's title and
 * check box, and its components with their shares joined by "+"; a tap
 * anywhere chooses it (select_mode()).
 */
@Composable
private fun ModeCard(state: ColorDecomposeDialogState, mode: ColorDecomposeMode, title: String, onSelect: (ColorDecomposeMode) -> Unit) {
    if (mode !in state.visible) return
    val colors = OrcaTheme.colors
    val selected = state.selected == mode
    val shape = RoundedCornerShape(8.dp)
    Column(
        Modifier
            .widthIn(min = 128.dp)
            // As wide as its swatches: the divider under the title fills the card, not the row.
            .width(IntrinsicSize.Max)
            .background(colors.buttonBackground, shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.accent else colors.border, shape)
            .clickable(role = Role.RadioButton) { onSelect(mode) }
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = colors.textSide, style = OrcaTheme.typography.body14, modifier = Modifier.padding(end = 8.dp))
            OrcaCheckBox(checked = selected, onCheckedChange = { onSelect(mode) })
        }
        Box(
            Modifier
                .padding(vertical = 8.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.border),
        )
        val components = state.decomposition.result(mode)?.components.orEmpty()
        Row(verticalAlignment = Alignment.Top) {
            components.forEachIndexed { index, component ->
                if (index > 0) {
                    Text("+", color = colors.text, style = OrcaTheme.typography.body13, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Swatch(component.color, 24)
                    Text("${component.ratio}%", color = colors.text, style = OrcaTheme.typography.body13, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

/** create_color_swatch(): the colour, with a border that keeps a white or black one in sight. */
@Composable
private fun Swatch(hex: String, size: Int) {
    val color = parseFilamentColor(hex)?.let { Color(it.red, it.green, it.blue) } ?: Color.Black
    Box(
        Modifier
            .size(size.dp)
            .background(color)
            .border(1.dp, OrcaTheme.colors.border),
    )
}

/** "RGB: %d, %d, %d" of a "#RRGGBB" colour. */
private fun rgbText(hex: String): String {
    val channel = { at: Int -> hex.removePrefix("#").substring(at, at + 2).toIntOrNull(radix = 16) ?: 0 }
    return if (hex.removePrefix("#").length >= 6) "RGB: ${channel(0)}, ${channel(2)}, ${channel(4)}" else "RGB: 0, 0, 0"
}

/** update_filament_limit_warning()'s text for the chosen mode. */
@Composable
private fun limitWarning(mode: ColorDecomposeMode, maxFilaments: Int): String = orcaText(
    if (mode == ColorDecomposeMode.MATERIAL_LIST) {
        OrcaText(
            "The material list supports at most %1% color. After Material List decomposition, the material count would exceed %1%. " +
                "Please delete unused filaments on the main screen before decomposing.",
            listOf(maxFilaments.toString()),
            msgidPlural = "The material list supports at most %1% colors. After Material List decomposition, the material count would exceed %1%. " +
                "Please delete unused filaments on the main screen before decomposing.",
            count = maxFilaments.toLong(),
        )
    } else {
        OrcaText(
            "The material list supports at most %1% color. After %2% decomposition, the material count would exceed %1%. " +
                "Please delete unused filaments on the main screen before decomposing.",
            listOf(maxFilaments.toString(), if (mode == ColorDecomposeMode.CMYW) "CMYW" else "RYBW"),
            msgidPlural = "The material list supports at most %1% colors. After %2% decomposition, the material count would exceed %1%. " +
                "Please delete unused filaments on the main screen before decomposing.",
            count = maxFilaments.toLong(),
        )
    },
)

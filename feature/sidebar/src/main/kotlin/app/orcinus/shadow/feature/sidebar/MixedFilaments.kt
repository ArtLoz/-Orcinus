package app.orcinus.shadow.feature.sidebar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaCheckBox
import app.orcinus.shadow.core.designsystem.component.OrcaComboBox
import app.orcinus.shadow.core.designsystem.component.OrcaContextMenu
import app.orcinus.shadow.core.designsystem.component.OrcaFilamentSlot
import app.orcinus.shadow.core.designsystem.component.OrcaIconButton
import app.orcinus.shadow.core.designsystem.component.OrcaMenuItem
import app.orcinus.shadow.core.designsystem.component.OrcaOutlinedButton
import app.orcinus.shadow.core.designsystem.component.OrcaSheet
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.ColorDecomposeResult
import app.orcinus.shadow.core.model.GradientCurve
import app.orcinus.shadow.core.model.MixedFilament
import app.orcinus.shadow.core.model.MixedFilamentPreview
import app.orcinus.shadow.core.model.MixedFilamentSlot
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.Presets
import app.orcinus.shadow.core.ui.orca.LocalOrcaCatalog
import app.orcinus.shadow.core.ui.orca.orcaString
import app.orcinus.shadow.core.ui.orca.orcaText
import app.orcinus.shadow.domain.plate.MixedFilamentEditing
import kotlin.math.roundToInt
import app.orcinus.shadow.core.designsystem.R as DesignR

/**
 * The mixed filaments of OrcaSlicer 2.5's sidebar (Sidebar::update_mixed_filament_list()):
 * "Add Mixed Filament" while there are none and two physical filaments or more,
 * then a title with its buttons and a row per mix, which a tap edits and a long
 * press offers to edit or delete.
 */
@Composable
internal fun MixedFilamentSection(
    presets: Presets,
    colorOf: (Int) -> Color,
    enabled: Boolean,
    onAdd: () -> Unit,
    onEdit: (MixedFilamentSlot) -> Unit,
    onRemove: (slot: Int) -> Unit,
    onRemoveAll: () -> Unit,
) {
    val mixed = presets.mixedFilaments
    val physical = if (mixed.isEmpty()) presets.selection.allFilaments.size else presets.physicalFilaments
    val canMix = physical >= 2
    // EnforcerBlockerType::ExtruderMax: a plate prints with at most 64 filaments.
    val atLimit = presets.selection.allFilaments.size >= MAX_FILAMENTS
    if (!canMix) return
    if (mixed.isEmpty()) {
        if (atLimit) return
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .clip(OrcaTheme.shapes.control)
                .background(OrcaTheme.colors.buttonBackground)
                .combinedClickable(enabled = enabled, role = Role.Button, onClick = onAdd)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            OrcaIconButton(icon = DesignR.drawable.orca_add_filament, contentDescription = orcaString("Add Mixed Filament"), onClick = onAdd, enabled = enabled)
            Text(orcaString("Add Mixed Filament"), color = OrcaTheme.colors.text, style = OrcaTheme.typography.body14)
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
        Text(orcaString("Mixed Filament"), color = OrcaTheme.colors.text, style = OrcaTheme.typography.head14, modifier = Modifier.weight(1f))
        OrcaIconButton(
            icon = DesignR.drawable.orca_delete_filament,
            contentDescription = orcaString("Remove last mixed filament"),
            onClick = { onRemove(mixed.last().slot) },
            enabled = enabled,
        )
        OrcaIconButton(
            icon = DesignR.drawable.orca_delete_all_filaments,
            contentDescription = orcaString("Remove all mixed filaments"),
            onClick = onRemoveAll,
            enabled = enabled,
        )
        OrcaIconButton(
            icon = DesignR.drawable.orca_add_filament,
            contentDescription = orcaString("Add mixed filament"),
            onClick = onAdd,
            enabled = enabled && !atLimit,
        )
    }
    if (mixed.any(MixedFilamentSlot::broken)) {
        // The desktop app's BBLMixedFilamentBroken notification.
        Text(
            orcaString("Mixed filament has invalid or mismatched components. Please re-edit affected entries."),
            color = OrcaTheme.colors.error,
            style = OrcaTheme.typography.body13,
            modifier = Modifier.padding(vertical = 4.dp),
        )
    }
    mixed.forEach { slot -> MixedFilamentRow(slot, presets, colorOf, enabled, onEdit = { onEdit(slot) }, onRemove = { onRemove(slot.slot) }) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MixedFilamentRow(
    slot: MixedFilamentSlot,
    presets: Presets,
    colorOf: (Int) -> Color,
    enabled: Boolean,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val colors = OrcaTheme.colors
    val gradient = slot.ramp.isNotEmpty()
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(OrcaTheme.shapes.control)
                .border(1.dp, colors.border, OrcaTheme.shapes.control)
                .combinedClickable(enabled = enabled, role = Role.Button, onClick = onEdit, onLongClick = { menu = true })
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            // The slot's swatch, its gradient from the bottom up when it fades.
            MixedSwatch(number = slot.slot + 1, color = colorOf(slot.slot), ramp = slot.ramp)
            Spacer(Modifier.width(10.dp))
            slot.mix.components.forEachIndexed { index, component ->
                if (index > 0) {
                    Text(if (gradient) "→" else "+", color = colors.text, style = OrcaTheme.typography.body13, modifier = Modifier.padding(horizontal = 4.dp))
                }
                val valid = component >= 1 && component <= presets.physicalFilaments
                if (valid) {
                    OrcaFilamentSlot(number = component, color = colorOf(component - 1))
                } else {
                    // A component that was deleted: a dash in an empty box.
                    Box(Modifier.size(22.dp).border(1.dp, colors.textDimmed), contentAlignment = Alignment.Center) {
                        Text("—", color = colors.textDimmed, style = OrcaTheme.typography.body13)
                    }
                }
                if (!gradient) {
                    Text("${slot.mix.ratios.getOrElse(index) { 0 }}%", color = colors.text, style = OrcaTheme.typography.body13, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
        OrcaContextMenu(expanded = menu, position = IntOffset.Zero, onDismissRequest = { menu = false }, iconColumn = false) {
            OrcaMenuItem(orcaString("Edit"), onClick = {
                menu = false
                onEdit()
            })
            OrcaMenuItem(orcaString("Delete"), onClick = {
                menu = false
                onRemove()
            })
        }
    }
}

/** A mix's swatch with its number: its blend, or its gradient from the bottom up. */
@Composable
private fun MixedSwatch(number: Int, color: Color, ramp: List<String>) {
    if (ramp.isEmpty()) {
        OrcaFilamentSlot(number = number, color = color)
        return
    }
    val colors = ramp.mapNotNull(::hexColor).reversed()
    Box(
        Modifier
            .size(22.dp)
            .background(Brush.verticalGradient(colors.ifEmpty { listOf(color, color) })),
        contentAlignment = Alignment.Center,
    ) {
        Text(number.toString(), color = Color.White, style = OrcaTheme.typography.body13)
    }
}

/**
 * MixedFilamentDialog of OrcaSlicer 2.5: the components, two or three, their
 * ratio by a slider of two or a triangle of three, the gradient of two, the
 * recommended blends and the preview, which the engine draws as the mix
 * changes; OK waits for a filament in every row, all of one type.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MixedFilamentDialog(
    initial: MixedFilament,
    editing: Boolean,
    presets: Presets,
    colorOf: (Int) -> Color,
    preview: suspend (MixedFilament) -> MixedFilamentPreview?,
    onConfirm: (MixedFilament) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = OrcaTheme.colors
    val physical = if (presets.mixedFilaments.isEmpty()) presets.selection.allFilaments.size else presets.physicalFilaments
    val names = (0 until physical).map { index -> presets.filaments.labelOf(presets.selection.allFilaments[index].value) }
    // collect_physical_filament_info(): the coarse type of each, "PLA" when unknown.
    val types = (0 until physical).map { presets.filamentTypes.getOrNull(it)?.ifEmpty { null } ?: "PLA" }
    val selectText = orcaString("-- Select --")
    val catalog = LocalOrcaCatalog.current
    var mix by remember { mutableStateOf(MixedFilamentEditing.forEditing(initial)) }
    var shown by remember { mutableStateOf<MixedFilamentPreview?>(null) }
    LaunchedEffect(mix) { shown = preview(mix) }
    val n = mix.components.size

    OrcaSheet(onDismissRequest = onDismiss, skipPartiallyExpanded = true) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                orcaString(if (editing) "Edit Mixed Filament" else "Add Mixed Filament"),
                color = colors.text,
                style = OrcaTheme.typography.head16,
                modifier = Modifier.padding(top = 4.dp),
            )
            // create_preview_panel()
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                val ramp = shown?.ramp.orEmpty().mapNotNull(::hexColor).reversed()
                val blend = shown?.color?.let(::hexColor) ?: colors.buttonBackground
                Box(
                    Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (mix.gradient && n == 2 && ramp.size >= 2) Brush.verticalGradient(ramp) else Brush.verticalGradient(listOf(blend, blend))),
                )
                Text(orcaString("Effect Preview"), color = colors.textSide, style = OrcaTheme.typography.body13, modifier = Modifier.padding(top = 4.dp))
            }

            // create_material_selection()
            Text(orcaString("Select Mixed Materials"), color = colors.text, style = OrcaTheme.typography.head14)
            mix.components.forEachIndexed { index, component ->
                val choices = MixedFilamentEditing.choices(mix, index, types)
                OrcaComboBox(
                    items = choices,
                    selected = choices.firstOrNull { it.filament == component } ?: choices.first(),
                    label = { choice -> if (choice.filament == 0) selectText else names.getOrElse(choice.filament - 1) { "" } },
                    onSelect = { choice -> mix = MixedFilamentEditing.select(mix, index, choice.filament) },
                    leading = { if (component >= 1) { OrcaFilamentSlot(component, color = colorOf(component - 1)); Spacer(Modifier.width(8.dp)) } },
                    itemLeading = { choice ->
                        if (choice.filament >= 1) {
                            // DD_ITEM_STYLE_DIMMED: a filament of another type than the others'.
                            OrcaFilamentSlot(choice.filament, color = colorOf(choice.filament - 1), modifier = Modifier.alpha(if (choice.dimmed) 0.4f else 1f))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OrcaOutlinedButton(
                    text = orcaString("+ Add Material"),
                    onClick = { MixedFilamentEditing.addMaterial(mix, physical)?.let { mix = it } },
                    enabled = n < MixedFilamentEditing.MAX_COMPONENTS && physical > n,
                )
                if (n >= 3) {
                    OrcaOutlinedButton(text = orcaString("- Delete Material"), onClick = { mix = MixedFilamentEditing.removeMaterial(mix) })
                }
            }

            // create_ratio_slider() and create_triangle_picker()
            if (n == 2 && !mix.gradient) {
                Text(orcaString("Ratio"), color = colors.text, style = OrcaTheme.typography.head14)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${mix.ratios[0]}%", color = colors.text, style = OrcaTheme.typography.body13, modifier = Modifier.width(44.dp))
                    Slider(
                        value = mix.ratios[0].toFloat(),
                        onValueChange = { mix = MixedFilamentEditing.setRatio(mix, it.roundToInt()) },
                        valueRange = MixedFilamentEditing.MIN_COMPONENT_RATIO.toFloat()..(100 - MixedFilamentEditing.MIN_COMPONENT_RATIO).toFloat(),
                        colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colorOf(mix.components[0] - 1), inactiveTrackColor = colorOf(mix.components[1] - 1)),
                        modifier = Modifier.weight(1f),
                    )
                    Text("${mix.ratios[1]}%", color = colors.text, style = OrcaTheme.typography.body13, modifier = Modifier.width(44.dp))
                }
            } else if (n >= 3) {
                Text(orcaString("Ratio"), color = colors.text, style = OrcaTheme.typography.head14)
                RatioTriangle(
                    ratios = mix.ratios,
                    colors = mix.components.map { if (it >= 1) colorOf(it - 1) else colors.buttonBackground },
                    numbers = mix.components,
                    onRatios = { r0, r1, r2 -> mix = MixedFilamentEditing.setTriangle(mix, r0, r1, r2) },
                )
            }

            // create_gradient_section(): two colours only.
            if (n == 2) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OrcaCheckBox(checked = mix.gradient, onCheckedChange = { mix = MixedFilamentEditing.setGradient(mix, it) })
                    Text(orcaString("Gradient Effect"), color = colors.text, style = OrcaTheme.typography.body13, modifier = Modifier.padding(start = 8.dp))
                }
                if (mix.gradient) {
                    // update_gradient_direction_items(): "first → second" and back.
                    val a = mix.components[0]
                    val b = mix.components[1]
                    OrcaComboBox(
                        items = listOf(0, 1),
                        selected = mix.gradientDirection,
                        label = { direction -> if (direction == 0) "$a → $b" else "$b → $a" },
                        onSelect = { mix = MixedFilamentEditing.setDirection(mix, it) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // The custom curve editor, between the direction and the per-part toggle.
                    GradientCurveEditor(
                        curve = GradientCurve.of(mix.gradientCurve, mix.gradientDirection),
                        colorLow = componentColor(mix.components[0], physical, colorOf),
                        colorHigh = componentColor(mix.components[1], physical, colorOf),
                        onChange = { mix = MixedFilamentEditing.setCurve(mix, it) },
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OrcaCheckBox(checked = mix.perPartGradient, onCheckedChange = { mix = MixedFilamentEditing.setPerPartGradient(mix, it) })
                        Text(orcaString("Enable per-part gradient effect"), color = colors.text, style = OrcaTheme.typography.body13, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }

            // paint_warning_panel(): the components' types do not match.
            val current = shown
            if (current != null && current.mismatchedTypes.size > 1) {
                val parts = current.mismatchedTypes.zip(current.mismatchedSlots).joinToString("; ") { (type, slots) ->
                    catalog.format(OrcaText(msgid = "Slot %s (%s)", args = listOf(slots.joinToString(", "), type)))
                }
                Text(
                    orcaText(OrcaText(msgid = "Different filament types cannot be mixed: %s. Please select the same filament type.", args = listOf(parts))),
                    color = colors.error,
                    style = OrcaTheme.typography.body13,
                )
            }

            // create_recommendation_grid()
            val recommendations = current?.recommendations.orEmpty()
            if (recommendations.isNotEmpty()) {
                Text(orcaString("Mixing Recommendations"), color = colors.text, style = OrcaTheme.typography.head14)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    recommendations.forEach { recommendation ->
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(hexColor(recommendation.color) ?: colors.buttonBackground)
                                .combinedClickable(role = Role.Button, onClickLabel = recommendation.names) {
                                    mix = MixedFilamentEditing.recommend(mix, recommendation)
                                },
                        )
                    }
                }
            }

            // create_button_panel(), with update_ok_button_state()'s reason under it.
            val reason = when {
                current?.hasUnselected == true -> orcaString("Please select a filament for all components")
                current != null && current.mismatchedTypes.size > 1 -> orcaString("Cannot mix different filament types")
                else -> null
            }
            reason?.let { Text(it, color = colors.textSide, style = OrcaTheme.typography.body12) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                Spacer(Modifier.weight(1f))
                OrcaButton(orcaString("Cancel"), onClick = onDismiss, style = OrcaButtonStyle.Regular)
                OrcaButton(orcaString("OK"), onClick = { onConfirm(mix) }, enabled = current?.canConfirm == true)
            }
        }
    }
}

/** comp_colour(): a component's filament colour, #D9D9D9 while none is chosen. */
private fun componentColor(component: Int, physical: Int, colorOf: (Int) -> Color): Color =
    if (component in 1..physical) colorOf(component - 1) else Color(0xFFD9D9D9)

/**
 * confirm_create_decompose_missing_components(): the base colours the project
 * lacks join it as physical filaments once OK goes on; "Don't show again"
 * turns the question off.
 */
@Composable
internal fun DecomposeMissingQuestion(result: ColorDecomposeResult, onAnswer: (ok: Boolean, dontShowAgain: Boolean) -> Unit) {
    val colors = OrcaTheme.colors
    val catalog = LocalOrcaCatalog.current
    var dontShowAgain by remember { mutableStateOf(false) }
    // TRN %1% is a color name such as "Cyan", %2% is a filament type such as "PLA Basic"
    val names = result.missing.joinToString(catalog.translate(", ")) { missing ->
        catalog.format(OrcaText("%1% %2%", listOf(catalog.translate(missing.base.msgid), missing.basicType), context = "Color and filament type"))
    }
    AlertDialog(
        onDismissRequest = { onAnswer(false, false) },
        title = { Text(orcaString("Tip"), style = OrcaTheme.typography.head16) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    orcaText(
                        OrcaText(
                            "The current filament list does not contain %s. A project filament required by the mixed filament will be created " +
                                "automatically after decomposition.",
                            listOf(names),
                            msgidPlural = "The current filament list does not contain %s. Project filaments required by the mixed filament will be " +
                                "created automatically after decomposition.",
                            count = result.missing.size.toLong(),
                        ),
                    ),
                    color = colors.text,
                    style = OrcaTheme.typography.body14,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OrcaCheckBox(checked = dontShowAgain, onCheckedChange = { dontShowAgain = it })
                    Text(orcaString("Don't show again"), color = colors.text, style = OrcaTheme.typography.body13, modifier = Modifier.padding(start = 8.dp))
                }
            }
        },
        confirmButton = { OrcaButton(orcaString("OK"), onClick = { onAnswer(true, dontShowAgain) }) },
        dismissButton = { OrcaButton(orcaString("Cancel"), onClick = { onAnswer(false, false) }, style = OrcaButtonStyle.Regular) },
        containerColor = colors.window,
    )
}

/**
 * The triangle picker of three components: a corner per component, its
 * colour and number; a touch or drag inside sets the ratios by how near it
 * is to each corner (barycentric weights), which apply_dragged_triangle_ratio()
 * keeps at ten percent each.
 */
@Composable
private fun RatioTriangle(ratios: List<Int>, colors: List<Color>, numbers: List<Int>, onRatios: (Int, Int, Int) -> Unit) {
    val ink = OrcaTheme.colors.text
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .size(width = 220.dp, height = 190.dp)
                .pointerInput(Unit) {
                    fun pick(position: Offset) {
                        val corners = corners(size.width.toFloat(), size.height.toFloat())
                        val weights = barycentric(position, corners)
                        onRatios((weights[0] * 100).roundToInt(), (weights[1] * 100).roundToInt(), (weights[2] * 100).roundToInt())
                    }
                    detectTapGestures { pick(it) }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        val corners = corners(size.width.toFloat(), size.height.toFloat())
                        val weights = barycentric(change.position, corners)
                        onRatios((weights[0] * 100).roundToInt(), (weights[1] * 100).roundToInt(), (weights[2] * 100).roundToInt())
                    }
                },
        ) {
            Canvas(Modifier.matchParentSize()) {
                val corners = corners(size.width, size.height)
                val path = Path().apply {
                    moveTo(corners[0].x, corners[0].y)
                    lineTo(corners[1].x, corners[1].y)
                    lineTo(corners[2].x, corners[2].y)
                    close()
                }
                drawPath(path, Brush.linearGradient(colors.take(3), start = corners[1], end = corners[2]), alpha = 0.35f)
                drawPath(path, ink, style = Stroke(width = 2f))
                corners.forEachIndexed { index, corner -> drawCircle(colors.getOrElse(index) { ink }, radius = 14f, center = corner) }
                val sum = ratios.take(3).sum().coerceAtLeast(1)
                val point = corners.foldIndexed(Offset.Zero) { index, acc, corner -> acc + corner * (ratios.getOrElse(index) { 0 }.toFloat() / sum) }
                drawCircle(Color.White, radius = 10f, center = point)
                drawCircle(ink, radius = 10f, center = point, style = Stroke(width = 2f))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            numbers.take(3).forEachIndexed { index, number ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OrcaFilamentSlot(number, color = colors.getOrElse(index) { ink })
                    Text("${ratios.getOrElse(index) { 0 }}%", color = ink, style = OrcaTheme.typography.body13, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
    }
}

/** The first component at the top, the second at the bottom left, the third at the bottom right. */
private fun corners(width: Float, height: Float): List<Offset> {
    val margin = 18f
    return listOf(Offset(width / 2, margin), Offset(margin, height - margin), Offset(width - margin, height - margin))
}

/** How near [point] is to each corner, clamped into the triangle and summing to one. */
private fun barycentric(point: Offset, corners: List<Offset>): List<Float> {
    val (a, b, c) = corners
    val det = (b.y - c.y) * (a.x - c.x) + (c.x - b.x) * (a.y - c.y)
    val w0 = ((b.y - c.y) * (point.x - c.x) + (c.x - b.x) * (point.y - c.y)) / det
    val w1 = ((c.y - a.y) * (point.x - c.x) + (a.x - c.x) * (point.y - c.y)) / det
    val weights = listOf(w0, w1, 1f - w0 - w1).map { it.coerceAtLeast(0f) }
    val sum = weights.sum().takeIf { it > 0f } ?: 1f
    return weights.map { it / sum }
}

/** "#RRGGBB" as OrcaSlicer writes a colour. */
private fun hexColor(value: String): Color? {
    val hex = value.removePrefix("#")
    if (hex.length < 6) return null
    val rgb = hex.take(6).toLongOrNull(radix = 16) ?: return null
    return Color(0xFF000000 or rgb)
}

/** EnforcerBlockerType::ExtruderMax */
internal const val MAX_FILAMENTS = 64

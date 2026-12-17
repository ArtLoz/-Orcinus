package app.orcinus.shadow.core.ui.plate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaCheckBox
import app.orcinus.shadow.core.designsystem.component.OrcaDialogWidth
import app.orcinus.shadow.core.designsystem.component.OrcaFilamentSlot
import app.orcinus.shadow.core.designsystem.component.OrcaIconButton
import app.orcinus.shadow.core.designsystem.component.OrcaSheet
import app.orcinus.shadow.core.designsystem.component.OrcaSpinInput
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.ColorDecomposeResult
import app.orcinus.shadow.core.model.ColorDecomposition
import app.orcinus.shadow.core.model.ColorSelection
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.TextureAutoMixMode
import app.orcinus.shadow.core.model.TextureFilamentEntry
import app.orcinus.shadow.core.model.TextureFilamentKind
import app.orcinus.shadow.core.model.TextureImportDialogState
import app.orcinus.shadow.core.model.TextureImportPhase
import app.orcinus.shadow.core.model.TextureMapping
import app.orcinus.shadow.core.model.TextureMeshRepair
import app.orcinus.shadow.core.model.TexturePreviewMode
import app.orcinus.shadow.core.model.parseFilamentColor
import app.orcinus.shadow.core.ui.color.ColorPickerDialog
import app.orcinus.shadow.core.ui.orca.orcaString
import app.orcinus.shadow.core.ui.orca.orcaText
import app.orcinus.shadow.core.designsystem.R as DesignR

/** What TextureImportDialog's controls do, through TextureImportPrompt. */
class TextureImportActions(
    val setColorCount: (Int) -> Unit,
    val setSmooth: (Int) -> Unit,
    val apply: () -> Unit,
    val auto: () -> Unit,
    val cancelComputation: () -> Unit,
    val setAutoMerge: (Boolean) -> Unit,
    val setView: (TexturePreviewMode) -> Unit,
    val select: (row: Int, filament: Int) -> Unit,
    val addMaterial: (row: Int, color: String) -> Unit,
    /** The mesh repair question's answer, null for its Cancel. */
    val answerRepair: (TextureMeshRepair?) -> Unit,
    val dismissFailure: () -> Unit,
    val skip: () -> Unit,
    val confirm: () -> Unit,
    val cancel: () -> Unit,
    /** The auto-mix popup's choice (set_auto_mix_mode()), and the mapping's reset to before it (reset_auto_mix()). */
    val autoMix: (TextureAutoMixMode) -> Unit = {},
    val resetAutoMix: () -> Unit = {},
    /** add_decomposed_mixed_filament(): ColorDecomposeDialog's results for the row's colour, and its OK. */
    val decomposition: suspend (row: Int, preferredType: String) -> ColorDecomposition? = { _, _ -> null },
    val decompose: (row: Int, result: ColorDecomposeResult, official: List<Boolean>) -> Unit = { _, _, _ -> },
)

/**
 * TextureImportDialog ("Import Model"): the model in a 3D preview, which shows
 * the colours of the filaments once its colours were computed and, while
 * "Original" or "Multi-Color" is held, the model's own colours or the
 * painting's; the colour count and smooth level of the computation, with
 * Apply and "Auto"; the filament mapping, a row for each colour with the
 * filament that prints it, chosen from the project's filaments, the ones the
 * dialog adds, or a colour picked ("+ Add Material"); and Confirm or "Skip
 * Matching". [preview] draws the 3D preview of the dialog, whose view it
 * resets when the count it is given changes.
 */
@Composable
fun TextureImportDialog(
    dialog: TextureImportDialogState,
    actions: TextureImportActions,
    preview: @Composable (dialog: TextureImportDialogState, resets: Int, modifier: Modifier) -> Unit,
) {
    val colors = OrcaTheme.colors
    var pickingRow by remember { mutableStateOf<Int?>(null) }
    var addingRow by remember { mutableStateOf<Int?>(null) }
    var decomposingRow by remember { mutableStateOf<Int?>(null) }
    var resets by remember { mutableIntStateOf(0) }
    val computing = dialog.computing
    OrcaSheet(onDismissRequest = actions.cancel, dialogWidth = OrcaDialogWidth.Large, skipPartiallyExpanded = true) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(orcaString("Import Model"), color = colors.text, style = OrcaTheme.typography.head16, modifier = Modifier.padding(top = 4.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .border(1.dp, colors.border),
            ) {
                preview(dialog, resets, Modifier.fillMaxSize())
                ViewButtons(dialog, actions.setView, Modifier.align(Alignment.TopStart).padding(8.dp))
                OrcaIconButton(
                    icon = DesignR.drawable.orca_refresh,
                    contentDescription = orcaString("Reset"),
                    onClick = { resets++ },
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                )
                if (computing) ComputingOverlay(dialog.progress, actions.cancelComputation, Modifier.align(Alignment.BottomCenter))
            }
            Parameters(dialog, actions)
            Mapping(dialog, actions, onPick = { pickingRow = it })
            if (dialog.phase == TextureImportPhase.READY && dialog.mapping.filamentsDropped) {
                Text(filamentLimitText(), color = colors.warning, style = OrcaTheme.typography.body13)
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End),
            ) {
                OrcaButton(
                    text = orcaString("Confirm"),
                    onClick = actions.confirm,
                    enabled = dialog.canConfirm,
                    style = OrcaButtonStyle.Confirm,
                )
                OrcaButton(text = orcaString("Skip Matching"), onClick = actions.skip, style = OrcaButtonStyle.Regular)
            }
        }
    }
    pickingRow?.let { row ->
        FilamentPicker(
            mapping = dialog.mapping,
            onSelect = { filament ->
                pickingRow = null
                actions.select(row, filament)
            },
            onAddMaterial = {
                pickingRow = null
                addingRow = row
            },
            onDecompose = {
                pickingRow = null
                decomposingRow = row
            },
            onDismiss = { pickingRow = null },
        )
    }
    decomposingRow?.let { row ->
        // add_decomposed_mixed_filament(): no source filament; the dialog's own
        // filaments and its rule of which base colours it adds count for the limit.
        ColorDecomposeDialog(
            load = { type -> actions.decomposition(row, type) },
            maxFilaments = TextureMapping.MAX_FILAMENTS,
            filamentCount = dialog.mapping.entries.size,
            newPhysical = { decomposition, result -> dialog.mapping.decomposeNewPhysical(result, decomposition.official) },
            onConfirm = { decomposition, result ->
                decomposingRow = null
                actions.decompose(row, result, decomposition.official)
            },
            onDismiss = { decomposingRow = null },
        )
    }
    addingRow?.let { row ->
        // FilamentSelectPopup's "+ Add Material": the colour picker opens at black, one opaque
        // colour, and the new filament takes it as "#RRGGBB".
        ColorPickerDialog(
            initial = ColorSelection.solid("#000000FF"),
            onConfirm = { selection ->
                addingRow = null
                actions.addMaterial(row, selection.colors[0].take(7))
            },
            onDismiss = { addingRow = null },
        )
    }
    if (dialog.repairQuestion) RepairQuestion(actions.answerRepair)
    if (dialog.failed) {
        AlertDialog(
            onDismissRequest = actions.dismissFailure,
            confirmButton = { OrcaButton(orcaString("OK"), onClick = actions.dismissFailure) },
            title = { Text(orcaString("Error"), style = OrcaTheme.typography.head16) },
            text = { Text(orcaString("Computation failed. Please adjust parameters and retry.")) },
            containerColor = colors.window,
            titleContentColor = colors.text,
            textContentColor = colors.text,
        )
    }
}

/**
 * The preview's "Original" and "Multi-Color" buttons: the desktop dialog shows
 * their view while the pointer rests on them, here while a finger holds them;
 * then the filaments' colours again once they were computed.
 */
@Composable
private fun ViewButtons(dialog: TextureImportDialogState, setView: (TexturePreviewMode) -> Unit, modifier: Modifier) {
    val rest = if (dialog.phase == TextureImportPhase.READY) TexturePreviewMode.FILAMENT_MAP else TexturePreviewMode.ORIGINAL
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        HoldButton(orcaString("Original"), orcaString("Your input texture model"), dialog.view == TexturePreviewMode.ORIGINAL) { held ->
            setView(if (held) TexturePreviewMode.ORIGINAL else rest)
        }
        if (dialog.paintedMesh != null) {
            HoldButton(orcaString("Multi-Color"), orcaString("Processed multi-color model"), dialog.view == TexturePreviewMode.MULTI_COLOR) { held ->
                setView(if (held) TexturePreviewMode.MULTI_COLOR else rest)
            }
        }
    }
}

@Composable
private fun HoldButton(label: String, description: String, active: Boolean, onHold: (Boolean) -> Unit) {
    val colors = OrcaTheme.colors
    Box(
        Modifier
            .background(if (active) colors.accent else colors.window, OrcaTheme.shapes.control)
            .border(1.dp, if (active) colors.accent else colors.border, OrcaTheme.shapes.control)
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    onHold(true)
                    tryAwaitRelease()
                    onHold(false)
                })
            }
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(label, color = if (active) colors.onAccent else colors.text, style = OrcaTheme.typography.body13)
    }
}

/** The progress dialog of a computation ("Computing texture colors..."), with its Cancel. */
@Composable
private fun ComputingOverlay(progress: Int, onCancel: () -> Unit, modifier: Modifier) {
    val colors = OrcaTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .background(colors.window.copy(alpha = 0.92f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                orcaString("Computing texture colors...") + " $progress%",
                color = colors.text,
                style = OrcaTheme.typography.body13,
                modifier = Modifier.weight(1f),
            )
            OrcaButton(orcaString("Cancel"), onClick = onCancel, style = OrcaButtonStyle.Regular)
        }
        LinearProgressIndicator(
            progress = { progress / 100f },
            modifier = Modifier.fillMaxWidth(),
            color = colors.accent,
            trackColor = colors.border,
        )
    }
}

/** build_params_panel(): the colour count with its 4, 8 and 16, the smooth level, "Auto" and Apply. */
@Composable
private fun Parameters(dialog: TextureImportDialogState, actions: TextureImportActions) {
    val colors = OrcaTheme.colors
    val enabled = !dialog.computing
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(orcaString("Color Count"), color = colors.text, style = OrcaTheme.typography.head14, modifier = Modifier.weight(1f))
        for (count in listOf(4, 8, 16)) {
            OrcaButton(
                text = count.toString(),
                onClick = { actions.setColorCount(count) },
                enabled = enabled,
                style = if (dialog.colorCount == count) OrcaButtonStyle.Confirm else OrcaButtonStyle.Regular,
            )
        }
    }
    SliderRow(dialog.colorCount, 1..TextureMapping.MAX_FILAMENTS, enabled, orcaString("Color Count"), actions.setColorCount)
    Text(orcaString("Smooth Level"), color = colors.text, style = OrcaTheme.typography.head14)
    SliderRow(dialog.smooth, 0..10, enabled, orcaString("Smooth Level"), actions.setSmooth)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OrcaButton(text = orcaString("Auto"), onClick = actions.auto, enabled = enabled, style = OrcaButtonStyle.Regular)
        OrcaButton(text = orcaString("Apply"), onClick = actions.apply, enabled = enabled, style = OrcaButtonStyle.Regular)
    }
    if (dialog.paramsDirty) {
        Text(orcaString("Reminder: parameters changed, click Apply to take effect"), color = colors.warning, style = OrcaTheme.typography.body13)
    }
}

@Composable
private fun SliderRow(value: Int, range: IntRange, enabled: Boolean, description: String, onChange: (Int) -> Unit) {
    val colors = OrcaTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
            enabled = enabled,
            colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent, inactiveTrackColor = colors.border),
            modifier = Modifier.weight(1f),
        )
        OrcaSpinInput(
            value = value,
            onValueChange = onChange,
            range = range,
            decreaseDescription = description,
            increaseDescription = description,
            enabled = enabled,
            modifier = Modifier.width(120.dp),
        )
    }
}

/** build_mapping_panel() and rebuild_mapping_rows(): "Auto-merge same filament" and a row for every colour. */
@Composable
private fun Mapping(dialog: TextureImportDialogState, actions: TextureImportActions, onPick: (Int) -> Unit) {
    val colors = OrcaTheme.colors
    val enabled = !dialog.computing
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(orcaString("Filament Mapping"), color = colors.text, style = OrcaTheme.typography.head14)
        // m_btn_mix_reset, shown once a one-click mix was applied.
        if (dialog.autoMixApplied) {
            OrcaIconButton(
                icon = DesignR.drawable.orca_revert_btn,
                contentDescription = orcaString("Reset filament mapping to the state before one-click mixing"),
                onClick = actions.resetAutoMix,
                enabled = enabled,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        AutoMixButton(dialog.autoMixMode, enabled, actions.autoMix)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OrcaCheckBox(checked = dialog.autoMerge, onCheckedChange = actions.setAutoMerge, enabled = enabled)
        Text(
            orcaString("Auto-merge same filament"),
            color = colors.text,
            style = OrcaTheme.typography.body14,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
    if (dialog.phase != TextureImportPhase.READY && dialog.mapping.matches.isEmpty()) return
    val numbers = dialog.mapping.displayNumbers()
    dialog.mapping.matches.forEachIndexed { row, match ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // The source card: the colour and its hex.
            Row(
                Modifier
                    .width(130.dp)
                    .border(1.dp, colors.border, OrcaTheme.shapes.control)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(20.dp)
                        .background(hexColor(match.clusterColor), CircleShape)
                        .border(1.dp, colors.border, CircleShape),
                )
                Text(match.clusterColor, color = colors.text, style = OrcaTheme.typography.body13, modifier = Modifier.padding(start = 6.dp))
            }
            Text("→", color = colors.textSide, style = OrcaTheme.typography.body14)
            Row(
                Modifier
                    .weight(1f)
                    .background(colors.window, OrcaTheme.shapes.control)
                    .border(1.dp, colors.border, OrcaTheme.shapes.control)
                    .pointerInput(enabled) { if (enabled) detectTapGestures { onPick(row) } }
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilamentLabel(dialog.mapping, match.filament, numbers, Modifier.weight(1f))
                Text("▾", color = colors.textSide, style = OrcaTheme.typography.body13)
            }
        }
    }
}

/** A filament as a mapping row and the popup show it: its number on its colour and its name, or a mix's components. */
@Composable
private fun FilamentLabel(mapping: TextureMapping, filament: Int, numbers: List<Int>, modifier: Modifier = Modifier) {
    val colors = OrcaTheme.colors
    val entry = mapping.entries.getOrNull(filament)
    if (entry != null && entry.kind.mixed) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            entry.mixedComponents.forEachIndexed { at, component ->
                if (at > 0) Text("+", color = colors.textSide, style = OrcaTheme.typography.body13)
                val part = mapping.entries.getOrNull(component - 1)
                OrcaFilamentSlot(number = displayNumber(numbers, component - 1), color = hexColor(part?.color ?: "#808080"))
                Text("${entry.mixedRatios.getOrElse(at) { 0 }}%", color = colors.text, style = OrcaTheme.typography.body13)
            }
        }
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        OrcaFilamentSlot(number = displayNumber(numbers, filament), color = hexColor(entry?.color ?: "#808080"))
        Text(
            filamentName(entry, displayNumber(numbers, filament)),
            color = colors.text,
            style = OrcaTheme.typography.body13,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

/**
 * m_btn_auto_mix and AutoMixSelectPopup: the one-click auto-mix the button
 * names, and its two modes, the current one checked; choosing one applies it.
 */
@Composable
private fun AutoMixButton(mode: TextureAutoMixMode, enabled: Boolean, onSelect: (TextureAutoMixMode) -> Unit) {
    val colors = OrcaTheme.colors
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clip(OrcaTheme.shapes.control)
                .border(1.dp, colors.border, OrcaTheme.shapes.control)
                .clickable(enabled = enabled, role = Role.DropdownList, onClickLabel = orcaString("Choose the one-click auto-mix mode for texture color import")) { open = true }
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(orcaString(mode.msgid), color = if (enabled) colors.text else colors.textDisabled, style = OrcaTheme.typography.body13)
            Icon(
                painterResource(DesignR.drawable.orca_drop_down),
                contentDescription = null,
                tint = colors.textSide,
                modifier = Modifier.padding(start = 4.dp).size(OrcaTheme.dimensions.iconSmall),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = colors.window, shape = OrcaTheme.shapes.control) {
            TextureAutoMixMode.entries.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(orcaString(choice.msgid), color = colors.text, style = OrcaTheme.typography.body14) },
                    onClick = {
                        open = false
                        onSelect(choice)
                    },
                    modifier = if (choice == mode) Modifier.background(colors.accentSelected) else Modifier,
                )
            }
        }
    }
}

/**
 * FilamentSelectPopup: the filaments by section, in the order of their
 * numbers, then "Decompose Color" and "+ Add Material", which the filament
 * limit disables.
 */
@Composable
private fun FilamentPicker(
    mapping: TextureMapping,
    onSelect: (Int) -> Unit,
    onAddMaterial: () -> Unit,
    onDecompose: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = OrcaTheme.colors
    val numbers = mapping.displayNumbers()
    OrcaSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for ((label, kind) in PICKER_SECTIONS) {
                val group = mapping.entries.withIndex().filter { it.value.kind == kind }
                if (group.isEmpty()) continue
                Text(orcaString(label), color = colors.textSide, style = OrcaTheme.typography.body12, modifier = Modifier.padding(top = 6.dp))
                for ((index, _) in group) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .pointerInput(index) { detectTapGestures { onSelect(index) } }
                            .padding(vertical = 6.dp),
                    ) {
                        FilamentLabel(mapping, index, numbers)
                    }
                }
            }
            val canAdd = mapping.canAddFilament
            Text(
                orcaString("Decompose Color"),
                color = if (canAdd) colors.accent else colors.textDimmed,
                style = OrcaTheme.typography.body14,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(canAdd) { if (canAdd) detectTapGestures { onDecompose() } }
                    .padding(vertical = 10.dp),
            )
            Text(
                orcaString("+ Add Material"),
                color = if (canAdd) colors.accent else colors.textDimmed,
                style = OrcaTheme.typography.body14,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(canAdd) { if (canAdd) detectTapGestures { onAddMaterial() } }
                    .padding(vertical = 10.dp),
            )
            if (!canAdd) Text(filamentLimitText(), color = colors.textSide, style = OrcaTheme.typography.body13)
        }
    }
}

/** on_mesh_repair_decision_required(): import as it is, repair first (the recommended one), or cancel. */
@Composable
private fun RepairQuestion(answer: (TextureMeshRepair?) -> Unit) {
    val colors = OrcaTheme.colors
    AlertDialog(
        onDismissRequest = { answer(null) },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(orcaString("Mesh repair"), style = OrcaTheme.typography.head16) },
        text = {
            Text(orcaString("The mesh has non-manifold geometry or open boundaries. You can import it as-is or repair it before importing."))
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OrcaButton(orcaString("Repair and import"), onClick = { answer(TextureMeshRepair.REPAIR_AND_IMPORT) })
                OrcaButton(
                    orcaString("Import without repair"),
                    onClick = { answer(TextureMeshRepair.IMPORT_WITHOUT_REPAIR) },
                    style = OrcaButtonStyle.Regular,
                )
                OrcaButton(orcaString("Cancel"), onClick = { answer(null) }, style = OrcaButtonStyle.Regular)
            }
        },
        containerColor = colors.window,
        titleContentColor = colors.text,
        textContentColor = colors.text,
    )
}

@Composable
private fun filamentLimitText(): String = orcaText(
    OrcaText(
        "The project supports up to %d filament. Extra filaments will be discarded.",
        listOf(TextureMapping.MAX_FILAMENTS.toString()),
        msgidPlural = "The project supports up to %d filaments. Extra filaments will be discarded.",
        count = TextureMapping.MAX_FILAMENTS.toLong(),
    ),
)

/** A filament's name, or "Filament %d" without one. */
@Composable
private fun filamentName(entry: TextureFilamentEntry?, number: Int): String =
    entry?.name?.takeIf(String::isNotEmpty) ?: orcaText(OrcaText("Filament %d", listOf(number.toString())))

private fun displayNumber(numbers: List<Int>, index: Int): Int = numbers.getOrNull(index)?.takeIf { it > 0 } ?: (index + 1)

private fun hexColor(hex: String): Color = parseFilamentColor(hex)?.let { Color(it.red, it.green, it.blue) } ?: Color.Gray

/** The popup's sections, in the order of the filaments' numbers (compute_display_numbers()). */
private val PICKER_SECTIONS = listOf(
    "Project Physical Filaments" to TextureFilamentKind.EXISTING_PHYSICAL,
    "New Physical Filaments" to TextureFilamentKind.NEW_PHYSICAL,
    "Project Mixed Filaments" to TextureFilamentKind.EXISTING_MIXED,
    "New Mixed Filaments" to TextureFilamentKind.NEW_MIXED,
)

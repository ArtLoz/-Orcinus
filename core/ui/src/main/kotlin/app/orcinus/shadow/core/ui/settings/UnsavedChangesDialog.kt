package app.orcinus.shadow.core.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaCheckBox
import app.orcinus.shadow.core.designsystem.component.OrcaLink
import app.orcinus.shadow.core.designsystem.component.orcaClickable
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.PendingPresetChange
import app.orcinus.shadow.core.model.PresetChange
import app.orcinus.shadow.core.model.PresetChangeAction
import app.orcinus.shadow.core.model.PresetKind
import app.orcinus.shadow.core.model.PresetNameOutcome
import app.orcinus.shadow.core.model.PresetSave
import app.orcinus.shadow.core.model.Presets
import app.orcinus.shadow.core.ui.R
import app.orcinus.shadow.core.ui.orca.orcaString
import app.orcinus.shadow.core.ui.orca.orcaText

/**
 * What the unsaved-changes dialog asks of the app (UnsavedChangesDialog's
 * buttons), each with the ids of the changes whose box was left unticked: a
 * Transfer moves only the ticked ones, a Save reverts the others first.
 */
class PresetChangeActions(
    val resolve: (PresetChangeAction, List<String>) -> Unit,
    val save: (PresetSave, List<String>) -> Unit,
    val cancel: () -> Unit,
)

/**
 * The dialog of the preset choice that waits, if one does: the app keeps it in
 * the plate, so whichever screen changes a preset shows it.
 */
@Composable
fun PresetChangeDialog(change: PendingPresetChange?, presets: Presets?, actions: PresetChangeActions, settings: SettingsActions) {
    if (change == null) return
    UnsavedChangesDialog(
        change = change,
        presetName = change.presetName.ifEmpty { presets?.selectedLabel(change.kind).orEmpty() },
        checkName = { name -> settings.checkPresetName(change.kind, name) },
        onTransfer = { unticked -> actions.resolve(PresetChangeAction.TRANSFER, unticked) },
        onDiscard = { actions.resolve(PresetChangeAction.DISCARD, emptyList()) },
        onSave = actions.save,
        onCancel = actions.cancel,
    )
}

/** The preset of a kind the app has selected, as its combo box shows it. */
fun Presets.selectedLabel(kind: PresetKind): String = when (kind) {
    PresetKind.FILAMENT -> filaments
    PresetKind.PRINTER -> printers
    // The settings of an object and of the plate override the process preset.
    else -> processes
}.firstOrNull { it.selected }?.label.orEmpty()

/**
 * OrcaSlicer's UnsavedChangesDialog: the preset that is left behind, or one
 * that depends on it, was modified, and the changes are saved under a name,
 * moved to the preset that is selected, or lost. Cancel selects nothing, unless
 * the dependent preset suits the new one. Every change is listed with the value
 * before and after it, under the page and group of its setting, each with a box
 * (m_option_checks) that keeps it in the Save or the Transfer; the boxes of the
 * preset, a page and a group tick every change under them.
 */
@Composable
fun UnsavedChangesDialog(
    change: PendingPresetChange,
    presetName: String,
    checkName: suspend (String) -> PresetNameOutcome,
    onTransfer: (unticked: List<String>) -> Unit,
    onDiscard: () -> Unit,
    onSave: (PresetSave, unticked: List<String>) -> Unit,
    onCancel: () -> Unit,
) {
    val colors = OrcaTheme.colors
    val uriHandler = LocalUriHandler.current
    var saving by rememberSaveable { mutableStateOf(false) }
    var droppingVariants by rememberSaveable { mutableStateOf(false) }
    // The changes whose box is unticked; every box starts ticked (check->SetValue(true)).
    var unticked by rememberSaveable(change.changes) { mutableStateOf(emptyList<String>()) }
    AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(orcaString("Transfer or discard changes"), style = OrcaTheme.typography.head16) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    orcaText(OrcaText("You have changed some settings of preset \"%1%\".", listOf(presetName))),
                    style = OrcaTheme.typography.body14,
                )
                Text(
                    orcaString(
                        if (change.canTransfer) {
                            "\nYou can save or discard the preset values you have modified, or choose to transfer the values you have modified to the new preset."
                        } else {
                            "\nYou can save or discard the preset values you have modified."
                        },
                    ),
                    color = colors.textSide,
                    style = OrcaTheme.typography.body13,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    presetChangeItems(listOf(change.kind to change.changes), unticked, onUntick = { unticked = it })
                }
                OrcaLink(orcaString("Help"), onClick = { runCatching { uriHandler.openUri(TRANSFER_DISCARD_HELP) } })
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // UnsavedChangesDialog::save(): only a preset that cannot be overwritten asks a name.
                OrcaButton(
                    orcaString("Save"),
                    onClick = { if (change.saveCanOverwrite) onSave(PresetSave(change.saveName), unticked) else saving = true },
                    style = OrcaButtonStyle.Regular,
                )
                if (change.canTransfer) {
                    OrcaButton(
                        orcaString("Transfer"),
                        // Tab::may_discard_current_dirty_preset(): the warning is for a selected change of the variants.
                        onClick = { if (change.transferDropped.any { it !in unticked }) droppingVariants = true else onTransfer(unticked) },
                        style = OrcaButtonStyle.Regular,
                    )
                }
                OrcaButton(orcaString("Discard"), onClick = onDiscard)
                OrcaButton(orcaString("Cancel"), onClick = onCancel, style = OrcaButtonStyle.Regular)
            }
        },
        containerColor = colors.window,
        titleContentColor = colors.text,
        textContentColor = colors.text,
        shape = OrcaTheme.shapes.window,
    )
    if (droppingVariants) {
        // Tab::may_discard_current_dirty_preset() with no_transfer_variant: the
        // message box only informs, and the Transfer goes on however it closes.
        val proceed = {
            droppingVariants = false
            onTransfer(unticked)
        }
        AlertDialog(
            onDismissRequest = proceed,
            title = { Text(orcaString("Use Modified Value"), style = OrcaTheme.typography.head16) },
            text = {
                Text(
                    orcaString(
                        "Switching to a printer with different extruder types or numbers will discard or reset changes to extruder or multi-nozzle-related parameters.",
                    ),
                    style = OrcaTheme.typography.body14,
                )
            },
            confirmButton = { OrcaButton(orcaString("OK"), onClick = proceed) },
            containerColor = colors.window,
            titleContentColor = colors.text,
            textContentColor = colors.text,
            shape = OrcaTheme.shapes.window,
        )
    }
    if (saving) {
        val copy = orcaString("Copy", context = "PresetName")
        SavePresetDialog(
            kind = change.kind,
            suggestedName = if (change.saveNameCopySuffix) "${change.saveName} - $copy" else change.saveName,
            checkName = checkName,
            onSave = { save ->
                saving = false
                onSave(save, unticked)
            },
            onDismiss = { saving = false },
        )
    }
}

/** The HyperLink "Help" of UnsavedChangesDialog::build() for a preset that is switched. */
private const val TRANSFER_DISCARD_HELP = "https://www.orcaslicer.com/wiki/transfer_discard_changes"

/** The change of the extruder count, which has no box: the per-extruder values follow it. */
private const val EXTRUDERS_COUNT = "extruders_count"

/** How far each level of the list (the preset, a page, a group, a change) stands in from the one above. */
private val LEVEL_INDENT = 8.dp

/**
 * UnsavedChangesDialog::update_list(): under the table's "Settings" header,
 * whose box ticks every change, the changes of each preset in [presets] (the
 * one that is switched, or every modified one for a project), the presets'
 * types in PRESET_TYPE_ORDER, each under its type, page and group, each
 * level with a box over every change under it, and every change with its own
 * box, identified by [box]. Pages and groups are grouped by name, not by
 * adjacency, in the order they first come.
 */
internal fun LazyListScope.presetChangeItems(
    presets: List<Pair<PresetKind, List<PresetChange>>>,
    unticked: List<String>,
    onUntick: (List<String>) -> Unit,
    box: (PresetKind, PresetChange) -> String = { _, change -> change.id },
) {
    val ordered = presets.sortedBy { (kind, _) -> PRESET_TYPE_ORDER.indexOf(kind).let { if (it < 0) PRESET_TYPE_ORDER.size else it } }
    val ids = { kind: PresetKind, changes: List<PresetChange> -> changes.filter { it.id != EXTRUDERS_COUNT }.map { box(kind, it) } }
    // The header's tick-all box (header_checks, column -1).
    item(key = "settings") {
        ChangeHeaderRow(
            orcaString("Settings"),
            ordered.flatMap { (kind, changes) -> ids(kind, changes) },
            unticked,
            onUntick,
            level = 0,
            style = OrcaTheme.typography.head13,
            color = OrcaTheme.colors.textSide,
        )
    }
    for ((kind, changes) in ordered) {
        val sections = LinkedHashMap<List<OrcaText>, LinkedHashMap<List<OrcaText>, MutableList<PresetChange>>>()
        for (preset in changes) sections.getOrPut(preset.category) { LinkedHashMap() }.getOrPut(preset.group) { mutableListOf() } += preset
        // emit_type_header(): the preset's type, whose box ticks every change of it; other types get none.
        typeHeader(kind)?.let { label ->
            item(key = "type:$kind") {
                ChangeHeaderRow(orcaString(label), ids(kind, changes), unticked, onUntick, level = 0, style = OrcaTheme.typography.head14)
            }
        }
        sections.entries.forEachIndexed { section, (category, groups) ->
            item(key = "category:$kind:$section") {
                ChangeHeaderRow(orcaText(category), ids(kind, groups.values.flatten()), unticked, onUntick, level = 1, style = OrcaTheme.typography.head13)
            }
            groups.entries.forEachIndexed { group, (name, rows) ->
                item(key = "group:$kind:$section:$group") {
                    ChangeHeaderRow(orcaText(name), ids(kind, rows), unticked, onUntick, level = 2, style = OrcaTheme.typography.head13, color = OrcaTheme.colors.textSide)
                }
                items(rows, key = { "change:$kind:${it.id}" }) { row ->
                    PresetChangeRow(row, place = false, modifier = Modifier.padding(start = LEVEL_INDENT * 3)) {
                        if (row.id == EXTRUDERS_COUNT) {
                            CheckBoxSpace()
                        } else {
                            val id = box(kind, row)
                            OrcaCheckBox(
                                checked = id !in unticked,
                                onCheckedChange = { tick -> onUntick(if (tick) unticked - id else unticked + id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** PRESET_TYPE_ORDER of UnsavedChangesDialog.cpp, by which the list sorts the presets' types. */
private val PRESET_TYPE_ORDER = listOf(PresetKind.PRINTER, PresetKind.FILAMENT, PresetKind.PRINT)

/** emit_type_header()'s labels; null for a preset of another type, which gets no header. */
private fun typeHeader(kind: PresetKind): String? = when (kind) {
    PresetKind.PRINT -> "Process settings"
    PresetKind.FILAMENT -> "Material settings"
    PresetKind.PRINTER -> "Printer settings"
    else -> null
}

/** A preset type, a page or a group, with its box over the changes [ids] under it. */
@Composable
private fun ChangeHeaderRow(
    label: String,
    ids: List<String>,
    unticked: List<String>,
    onUntick: (List<String>) -> Unit,
    level: Int,
    style: TextStyle,
    color: Color = OrcaTheme.colors.text,
) {
    Row(Modifier.fillMaxWidth().padding(start = LEVEL_INDENT * level), verticalAlignment = Alignment.CenterVertically) {
        AllCheckBox(ids, unticked, onUntick)
        Text(label, color = color, style = style)
    }
}

/**
 * UnsavedChangesDialog::add_all_check(): a box over several boxes, ticked when
 * they all are, half when some are, which ticks them all, or unticks them all
 * when they all were. A box over a single one would only repeat it, so it keeps
 * only its space (all->Show(cells.size() > 1)).
 */
@Composable
internal fun AllCheckBox(ids: List<String>, unticked: List<String>, onUntick: (List<String>) -> Unit) {
    if (ids.size <= 1) {
        CheckBoxSpace()
        return
    }
    val ticked = ids.count { it !in unticked }
    OrcaCheckBox(
        checked = when (ticked) {
            ids.size -> true
            0 -> false
            else -> null
        },
        onCheckedChange = { tick -> onUntick(if (tick) unticked - ids.toSet() else (unticked + ids).distinct()) },
    )
}

/** The space of a check box that is not shown (wxRESERVE_SPACE_EVEN_IF_HIDDEN). */
@Composable
internal fun CheckBoxSpace() {
    Spacer(Modifier.minimumInteractiveComponentSize().size(OrcaTheme.dimensions.checkBox))
}

/**
 * One changed value: where its setting sits ([place]), and the value before
 * and after, after [leading], the change's box in UnsavedChangesDialog. A value
 * too long for the row is cut short (DiffViewCtrl::Append()), and the row opens
 * FullCompareDialog on it, as the desktop tree's right click does.
 */
@Composable
internal fun PresetChangeRow(
    change: PresetChange,
    place: Boolean = true,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = OrcaTheme.colors
    val label = orcaText(change.label)
    val oldValue = orcaText(change.oldValue)
    val newValue = orcaText(change.newValue)
    val long = FullCompare.isLong(oldValue, newValue)
    var comparing by rememberSaveable { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        leading?.invoke()
        Column(
            Modifier
                .weight(1f)
                .then(if (long) Modifier.orcaClickable(role = Role.Button, onClickLabel = stringResource(R.string.full_compare)) { comparing = true } else Modifier)
                .padding(vertical = 6.dp),
        ) {
            if (place) {
                Text(
                    text = listOf(orcaText(change.category), orcaText(change.group)).filter(String::isNotEmpty).joinToString(" • "),
                    color = colors.textSide,
                    style = OrcaTheme.typography.body12,
                )
            }
            Text(label, color = colors.text, style = OrcaTheme.typography.body14)
            Text(
                text = FullCompare.shortValue(oldValue) + "  →  " + FullCompare.shortValue(newValue),
                color = colors.labelModified,
                style = OrcaTheme.typography.body13,
            )
            HorizontalDivider(color = colors.separator, thickness = 1.dp, modifier = Modifier.padding(top = 6.dp))
        }
    }
    if (comparing) {
        // The headers of UnsavedChangesDialog's value columns.
        FullCompareDialog(label, oldValue, newValue, orcaString("Old Value"), orcaString("New Value"), onDismiss = { comparing = false })
    }
}

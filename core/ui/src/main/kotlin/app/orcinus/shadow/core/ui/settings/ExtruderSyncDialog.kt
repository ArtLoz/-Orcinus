package app.orcinus.shadow.core.ui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.orcinus.shadow.core.designsystem.R as DesignR
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaCheckBox
import app.orcinus.shadow.core.designsystem.component.OrcaIconButton
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.ExtruderCopy
import app.orcinus.shadow.core.model.ExtruderSync
import app.orcinus.shadow.core.model.ExtruderSyncOutcome
import app.orcinus.shadow.core.model.ExtruderSyncRow
import app.orcinus.shadow.core.ui.orca.orcaString
import app.orcinus.shadow.core.ui.orca.orcaText
import kotlinx.coroutines.launch

/**
 * Tab::m_extruder_sync: the copy button beside the extruder switch, which
 * copies the values changed for the switch's selection to the other
 * extruders, or to a filament's other nozzle variants (Tab::sync_excluder()).
 * Its tooltip says what it does, or, while it is disabled, why (the tooltip of
 * the box around it).
 */
@Composable
internal fun ExtruderSyncButton(ui: SettingsTabUi, enabled: Boolean) {
    OrcaIconButton(
        icon = DesignR.drawable.orca_extruder_sync,
        contentDescription = orcaString(
            if (enabled) {
                "Synchronize the modification of parameters to the corresponding parameters of another extruder."
            } else {
                "Synchronization of different extruder drives or nozzle volume types is not supported."
            },
        ),
        onClick = {
            val kind = ui.state.kind
            ui.scope.launch {
                // Fewer than two columns: sync_excluder() returns before its dialog.
                val sync = (ui.actions.extruderSync(kind) as? ExtruderSyncOutcome.Success)?.sync
                ui.extruderSync = sync?.takeIf { it.columns.size >= 2 }
            }
        },
        enabled = enabled,
        // The icon keeps OrcaSlicer's colours.
        tint = Color.Unspecified,
    )
}

/**
 * UnsavedChangesDialog with SyncExtruderParams: the values the copy would
 * change, one column per extruder (or nozzle variant), the source's
 * highlighted, and a box, ticked at first, in every column whose value differs
 * from the source's. The boxes of a column, a page, a group and an option tick
 * every box under them. Yes copies the ticked values (get_sync_selection());
 * with nothing to copy, it says so instead ("No modifications need to be
 * copied.").
 */
@Composable
internal fun ExtruderSyncDialog(sync: ExtruderSync, onCopy: (List<ExtruderCopy>) -> Unit, onDismiss: () -> Unit) {
    val colors = OrcaTheme.colors
    if (sync.rows.isEmpty()) {
        // MessageDialog(plater, _L("No modifications need to be copied."), _L("Copy parameters"), wxICON_INFORMATION | wxOK)
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(orcaString("Copy parameters"), style = OrcaTheme.typography.head16) },
            text = { Text(orcaString("No modifications need to be copied."), style = OrcaTheme.typography.body14) },
            confirmButton = { OrcaButton(orcaString("OK"), onClick = onDismiss) },
            containerColor = colors.window,
            titleContentColor = colors.text,
            textContentColor = colors.text,
            shape = OrcaTheme.shapes.window,
        )
        return
    }
    // m_sync_checks: the boxes left unticked, by copyId(); every box starts ticked.
    var unticked by rememberSaveable(sync) { mutableStateOf(emptyList<String>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 16.dp),
        title = { Text(orcaText(sync.title), style = OrcaTheme.typography.head16) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(orcaText(sync.header), style = OrcaTheme.typography.body14, modifier = Modifier.padding(bottom = 8.dp))
                ExtruderSyncTable(sync, unticked, onUntick = { unticked = it })
            }
        },
        confirmButton = {
            // The sync dialog's Yes confirms its question, so it comes first.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OrcaButton(
                    orcaString("Yes"),
                    onClick = {
                        onCopy(
                            sync.rows.flatMap { row ->
                                row.boxes(sync.source).filter { it.id !in unticked }.map { ExtruderCopy(row.key, it.index) }
                            },
                        )
                    },
                )
                OrcaButton(orcaString("No"), onClick = onDismiss, style = OrcaButtonStyle.Regular)
            }
        },
        containerColor = colors.window,
        titleContentColor = colors.text,
        textContentColor = colors.text,
        shape = OrcaTheme.shapes.window,
    )
}

/** A box of the dialog: the option's value at [index] of column [column] takes the source's. */
private class SyncBox(val id: String, val column: Int, val index: Int)

/** The boxes of a row: a target whose value differs from the source's. */
private fun ExtruderSyncRow.boxes(source: Int): List<SyncBox> = cells.mapIndexedNotNull { column, cell ->
    if (column != source && cell.copies) SyncBox("$key#${cell.index}", column, cell.index) else null
}

/** A line of the table: the header, a page, a group, or an option of the copy. */
private class SyncLine(val label: String, val style: TextStyle, val level: Int, val ids: List<String>, val row: ExtruderSyncRow? = null)

/** The labels a line's text keeps to, and the width of a value column. */
private val SYNC_LABEL_WIDTH = 168.dp
private val SYNC_VALUE_WIDTH = 112.dp

/** Every line is as high as a check box takes, so the columns stay aligned. */
private val SYNC_ROW_HEIGHT = 48.dp
private val SYNC_LEVEL_INDENT = 6.dp

/**
 * UnsavedChangesDialog::update_list(params): the labels stay on the left, and
 * the columns of the extruders scroll beside them.
 */
@Composable
private fun ExtruderSyncTable(sync: ExtruderSync, unticked: List<String>, onUntick: (List<String>) -> Unit) {
    val colors = OrcaTheme.colors
    val typography = OrcaTheme.typography
    // The rows come in the order of the tab, a page's and a group's together.
    val lines = buildList {
        add(SyncLine(orcaString("Settings"), typography.body13, 0, sync.rows.flatMap { row -> row.boxes(sync.source).map(SyncBox::id) }))
        sync.rows.groupBy { it.category }.forEach { (category, categoryRows) ->
            add(SyncLine(orcaText(category), typography.head13, 0, categoryRows.flatMap { row -> row.boxes(sync.source).map(SyncBox::id) }))
            categoryRows.groupBy { it.group }.forEach { (group, groupRows) ->
                add(SyncLine(orcaText(group), typography.head13, 1, groupRows.flatMap { row -> row.boxes(sync.source).map(SyncBox::id) }))
                groupRows.forEach { row -> add(SyncLine(orcaText(row.label), typography.body13, 2, row.boxes(sync.source).map(SyncBox::id), row)) }
            }
        }
    }
    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
        Row {
            Column(Modifier.width(SYNC_LABEL_WIDTH)) {
                lines.forEach { line ->
                    Row(
                        Modifier.height(SYNC_ROW_HEIGHT).padding(start = SYNC_LEVEL_INDENT * line.level),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AllCheckBox(line.ids, unticked, onUntick)
                        Text(
                            line.label,
                            color = if (line.level == 1) colors.textSide else colors.text,
                            style = line.style,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                sync.columns.forEachIndexed { column, title ->
                    val source = column == sync.source
                    Column(Modifier.width(SYNC_VALUE_WIDTH)) {
                        // The column's title, the source's highlighted, with a box over its copies when there is
                        // more than one target.
                        Row(Modifier.height(SYNC_ROW_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                            if (sync.columns.size > 2 && !source) {
                                AllCheckBox(
                                    sync.rows.flatMap { row -> row.boxes(sync.source).filter { it.column == column }.map(SyncBox::id) },
                                    unticked,
                                    onUntick,
                                )
                            }
                            Text(
                                title,
                                color = if (source) colors.labelModified else colors.text,
                                style = typography.body13,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        lines.drop(1).forEach { line ->
                            Row(Modifier.height(SYNC_ROW_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                                val row = line.row ?: return@Row
                                val cell = row.cells.getOrNull(column) ?: return@Row
                                // The source has no box; a target that already has the value keeps the box's space.
                                if (!source) {
                                    val id = "${row.key}#${cell.index}"
                                    if (cell.copies) {
                                        OrcaCheckBox(
                                            checked = id !in unticked,
                                            onCheckedChange = { tick -> onUntick(if (tick) unticked - id else unticked + id) },
                                        )
                                    } else {
                                        CheckBoxSpace()
                                    }
                                }
                                // A column without a value of this option stays empty.
                                if (cell.index >= 0) {
                                    Text(
                                        orcaText(cell.value),
                                        color = if (source) colors.labelModified else colors.textSide,
                                        style = typography.body13,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

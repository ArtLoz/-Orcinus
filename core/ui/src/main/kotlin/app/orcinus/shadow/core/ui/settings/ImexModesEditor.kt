package app.orcinus.shadow.core.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.orcinus.shadow.core.designsystem.R as DesignR
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonSize
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaIconButton
import app.orcinus.shadow.core.designsystem.component.OrcaSheet
import app.orcinus.shadow.core.designsystem.component.OrcaTextField
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.GcodePlaceholderInfo
import app.orcinus.shadow.core.model.GcodePlaceholdersOutcome
import app.orcinus.shadow.core.model.ImexModeRow
import app.orcinus.shadow.core.model.ImexModesTable
import app.orcinus.shadow.core.model.ImexRole
import app.orcinus.shadow.core.model.ImexSavedModes
import app.orcinus.shadow.core.model.SettingState
import app.orcinus.shadow.core.model.SettingsLine
import app.orcinus.shadow.core.model.SettingsRequest
import app.orcinus.shadow.core.ui.orca.orcaString

/** The keys of the modes table's columns, as the line's options name them. */
private const val NAMES_KEY = "imex_mode_names"
private const val TOOLS_KEY = "imex_mode_active_tools"
private const val GCODES_KEY = "imex_mode_gcodes"

/** The key EditGCodeDialog lists the placeholders of a mode's G-code for. */
private const val MODE_GCODE_KEY = "imex_mode_gcode"

/**
 * TabPrinter's "Modes" line (IMEXModesCtrl): the printer's IDEX/IQEX modes as
 * a list, the reserved Primary row first, each row a tap away from a sheet
 * editing its name, the roles of its tools and its G-code. "Add Mode" adds a
 * row, and a row differing from the saved preset can be reset to it. Every
 * edit writes the whole table back to the preset (IMEXModesCtrl::on_change),
 * a deleted row's names with it, whose plates go back to Primary.
 */
@Composable
internal fun ImexModesLine(
    view: SettingsView,
    line: SettingsLine,
    enabled: Boolean,
    onRequest: (SettingsRequest) -> Unit,
    loadPlaceholders: suspend (String) -> GcodePlaceholdersOutcome,
    describePlaceholder: suspend (String, Boolean) -> GcodePlaceholderInfo,
) {
    val colors = OrcaTheme.colors
    val states = line.options.mapNotNull(view::state).associateBy(SettingState::key)
    val settings = view.settings.settings.associateBy(SettingState::key)
    // imex_grid_shape(): the grid the editor lays the tools on.
    val columns = settings["imex_tools_per_gantry"]?.value?.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val gantries = settings["imex_gantry_count"]?.value?.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val layout = settings["imex_tool_layout"]?.value
        ?.let { value -> view.tab.definitions["imex_tool_layout"]?.enumValues?.indexOf(value) }
        ?.coerceAtLeast(0) ?: 0
    val config = Triple(
        states[NAMES_KEY]?.listValues.orEmpty(),
        states[TOOLS_KEY]?.listValues.orEmpty(),
        states[GCODES_KEY]?.listValues.orEmpty(),
    )
    val loaded = ImexModesTable.load(config.first, config.second, config.third, columns, gantries, layout)
    // Row::orig_name: a row keeps the name it was built with across the editor's own writes,
    // so a delete still reports the name a plate was set from after the row was renamed. The
    // rows are built anew (load_from_config()) once the config no longer matches what the
    // editor wrote (matches_config()), as after a preset switch or a reset.
    var session by remember { mutableStateOf<Pair<Triple<List<String>, List<String>, List<String>>, List<String>>?>(null) }
    val origNames = session?.takeIf { (written, names) -> written == config && names.size == loaded.rows.size }?.second
    val table = if (origNames == null) loaded else loaded.copy(rows = loaded.rows.mapIndexed { index, row -> row.copy(origName = origNames[index]) })
    val saved = ImexSavedModes(
        names = states[NAMES_KEY]?.savedListValues.orEmpty(),
        tools = states[TOOLS_KEY]?.savedListValues.orEmpty(),
        gcodes = states[GCODES_KEY]?.savedListValues.orEmpty(),
    )
    // IMEXModesCtrl::notify(): the table as the editor holds it goes to the preset.
    fun write(changed: ImexModesTable, removed: List<String> = emptyList()) {
        val data = changed.modeData()
        session = data to changed.rows.map(ImexModeRow::origName)
        onRequest(SettingsRequest.SetImexModes(data.first, data.second, data.third, removed))
    }
    var editing by remember { mutableStateOf<Int?>(null) }
    var helpShown by remember { mutableStateOf(false) }
    var roleHint by remember { mutableStateOf<ImexRole?>(null) }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(orcaString(line.label), color = colors.labelDefault, style = OrcaTheme.typography.body14, modifier = Modifier.weight(1f))
            // Add Mode, then the "?" carrying the overview.
            OrcaButton(
                text = orcaString("Add Mode"),
                onClick = { write(table.withAddedRow()) },
                size = OrcaButtonSize.Compact,
                enabled = enabled,
            )
            OrcaIconButton(
                icon = DesignR.drawable.orca_question,
                contentDescription = orcaString("Help"),
                onClick = { helpShown = !helpShown },
            )
        }
        if (helpShown) {
            Text(
                orcaString(
                    "Each mode names the tool heads that take part and the role each one plays. " +
                        "Click a tool button to cycle its role — hover a color below for what each role does.",
                ),
                color = colors.textDimmed,
                style = OrcaTheme.typography.body12,
            )
        }
        RoleLegend(table, roleHint) { roleHint = if (roleHint == it) null else it }
        table.rows.forEachIndexed { index, row ->
            ModeRowCard(
                table = table,
                index = index,
                row = row,
                enabled = enabled,
                dirty = table.rowDiffersFromSaved(index, saved),
                onEdit = { editing = index },
                onReset = { write(table.withRowReset(index, saved)) },
            )
        }
    }

    editing?.takeIf { it in table.rows.indices }?.let { index ->
        ImexModeSheet(
            table = table,
            index = index,
            enabled = enabled,
            loadPlaceholders = { loadPlaceholders(MODE_GCODE_KEY) },
            describePlaceholder = describePlaceholder,
            onApply = { edited ->
                editing = null
                if (edited != table) write(edited)
            },
            onRemove = {
                editing = null
                val (remaining, removed) = table.withoutRow(index)
                write(remaining, removed)
            },
            onDismiss = { editing = null },
        )
    }
}

/**
 * IMEXModesCtrl::role_style(): the colours of a tile and the legend's name of
 * its role; null is Inactive, the tool taking no part in the mode.
 */
private fun roleColor(role: ImexRole?): Color = when (role) {
    null -> Color(90, 90, 90)
    ImexRole.PRIMARY -> Color(50, 160, 50)
    ImexRole.COPY -> Color(60, 120, 210)
    ImexRole.MIRROR -> Color(210, 130, 20)
    ImexRole.SPAN -> Color(180, 180, 40)
}

@Composable
private fun roleLabel(role: ImexRole?): String = when (role) {
    null -> orcaString("Inactive", "IDEX/IQEX role")
    ImexRole.PRIMARY -> orcaString("Primary", "IDEX/IQEX role")
    ImexRole.COPY -> orcaString("Copy", "IDEX/IQEX role")
    ImexRole.MIRROR -> orcaString("Mirror", "IDEX/IQEX role")
    ImexRole.SPAN -> orcaString("Span", "IDEX/IQEX role")
}

/** IMEXModesCtrl::role_hint(): what a role does, which the legend's swatch tells. */
@Composable
private fun roleHint(role: ImexRole): String = when (role) {
    ImexRole.PRIMARY -> orcaString(
        "Drives every sliced path. Always tool 1 — use Tool 1 Position above to choose " +
            "which corner of the bed it occupies. It cannot be moved from the grid.",
    )
    ImexRole.COPY -> orcaString(
        "Follows the Primary at the firmware level, printing the same paths offset into " +
            "its own zone.",
    )
    ImexRole.MIRROR -> orcaString(
        "Follows the Primary at the firmware level, printing the same paths reflected " +
            "across the boundary between the two zones.",
    )
    ImexRole.SPAN -> orcaString(
        "Marks a tool on the Primary's gantry as its multicolor partner. Required to " +
            "allow multi-color printing in paired-gantry modes.",
    )
}

/**
 * The colour legend of rebuild_info_and_header(): one entry per role the
 * printer offers, in kImexRoleTable's order; a tap on an entry tells what the
 * role does, as its tooltip does.
 */
@Composable
private fun RoleLegend(table: ImexModesTable, shownHint: ImexRole?, onHint: (ImexRole) -> Unit) {
    val colors = OrcaTheme.colors
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ImexRole.entries.filter(table::roleOffered).forEach { role ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .clickable(role = Role.Button) { onHint(role) },
            ) {
                Box(Modifier.size(12.dp).background(roleColor(role), RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(4.dp))
                Text(roleLabel(role), color = colors.text, style = OrcaTheme.typography.body12)
            }
        }
    }
    shownHint?.let { role -> Text(roleHint(role), color = colors.textDimmed, style = OrcaTheme.typography.body12) }
}

/** A row of the table in the list: its name, its tools in their roles, the start of its G-code, and its reset. */
@Composable
private fun ModeRowCard(table: ImexModesTable, index: Int, row: ImexModeRow, enabled: Boolean, dirty: Boolean, onEdit: () -> Unit, onReset: () -> Unit) {
    val colors = OrcaTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.border, OrcaTheme.shapes.control)
            .clickable(enabled = enabled, role = Role.Button, onClick = onEdit)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (row.primary) orcaString("Primary") else row.name,
                color = colors.text,
                style = OrcaTheme.typography.body14,
                fontWeight = if (row.primary) FontWeight.Bold else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ToolGrid(table, index, tileSize = 22, onTap = null)
            val gcode = row.gcode.lineSequence().firstOrNull().orEmpty()
            if (gcode.isNotEmpty()) {
                Text(
                    text = gcode,
                    color = colors.textDimmed,
                    style = OrcaTheme.typography.body12.copy(fontFamily = FontFamily.Monospace),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // The per-row reset, which shows while the row differs from the saved preset.
        if (dirty) {
            OrcaIconButton(
                icon = DesignR.drawable.orca_undo,
                contentDescription = orcaString("Discard in-session edits to this mode (snap back to saved value)"),
                onClick = onReset,
                enabled = enabled,
            )
        }
    }
}

/**
 * add_row()'s tool grid: a tile per tool, T1 to TN, top = rear, the corner of
 * tool 1 from imex_tool_layout, coloured by the tool's role; a tap cycles the
 * role of a tile that takes one ([onTap] null shows the grid alone).
 */
@Composable
private fun ToolGrid(table: ImexModesTable, index: Int, tileSize: Int, onTap: ((Int) -> Unit)?) {
    val row = table.rows[index]
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (tiles in table.gridRows()) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (tool in tiles) {
                    val role = row.roles[tool]
                    val tappable = onTap != null && table.tileEnabled(index, tool)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(tileSize.dp)
                            .background(roleColor(role), RoundedCornerShape(3.dp))
                            .then(if (tappable) Modifier.clickable(role = Role.Button) { onTap?.invoke(tool) } else Modifier),
                    ) {
                        // Always labelled T{n}: the colour encodes the role.
                        Text("T${tool + 1}", color = Color.White, style = OrcaTheme.typography.body12)
                    }
                }
            }
        }
    }
}

/**
 * The editing of one row: its name (the reserved Primary row's is fixed),
 * with the names the tool grid suggests; its tools, a tap cycling a tile's
 * role; its G-code, with EditGCodeDialog for the placeholders; and, but for
 * the Primary row, its removal. OK commits the row, a name it was given
 * fixed as the desktop field's leaving does (fix_row_name()).
 */
@Composable
private fun ImexModeSheet(
    table: ImexModesTable,
    index: Int,
    enabled: Boolean,
    loadPlaceholders: suspend () -> GcodePlaceholdersOutcome,
    describePlaceholder: suspend (String, Boolean) -> GcodePlaceholderInfo,
    onApply: (ImexModesTable) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = OrcaTheme.colors
    val original = table.rows[index]
    var edited by remember(table, index) { mutableStateOf(table) }
    var gcodeEditor by remember { mutableStateOf(false) }
    val row = edited.rows[index]
    fun update(change: ImexModeRow.() -> ImexModeRow) {
        edited = edited.copy(rows = edited.rows.mapIndexed { at, it -> if (at == index) it.change() else it })
    }

    OrcaSheet(onDismissRequest = onDismiss, skipPartiallyExpanded = true) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (row.primary) orcaString("Primary") else row.name.ifEmpty { orcaString("Mode") },
                color = colors.text,
                style = OrcaTheme.typography.head16,
            )

            // The mode column: the name, or "Primary" for the fixed row.
            SectionTitle(
                orcaString("Mode"),
                orcaString("How the mode is labeled in the plate's IDEX/IQEX mode selector. Required — a mode with no name cannot be selected."),
            )
            if (row.primary) {
                Text(orcaString("Primary"), color = colors.text, style = OrcaTheme.typography.body14, fontWeight = FontWeight.Bold)
            } else {
                OrcaTextField(
                    value = row.name,
                    onValueChange = { name -> update { copy(name = name) } },
                    enabled = enabled,
                    hint = orcaString("Mode name (required)"),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    orcaString(
                        "Name of this parallel mode, as it appears in the plate's IDEX/IQEX mode " +
                            "selector. Stored in the project by name, so renaming a mode that " +
                            "plates already use makes them fall back to Primary. Cannot be empty " +
                            "— a blank name is replaced with a generated one.",
                    ),
                    color = colors.textDimmed,
                    style = OrcaTheme.typography.body12,
                )
                // suggested_mode_names(): the names the tool grid can carry that no other row takes.
                val suggestions = edited.suggestedModeNames(skip = index)
                if (suggestions.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggestions.forEach { name ->
                            OrcaButton(
                                text = name,
                                onClick = { update { copy(name = name) } },
                                style = OrcaButtonStyle.Regular,
                                size = OrcaButtonSize.Compact,
                                enabled = enabled,
                            )
                        }
                    }
                }
            }

            SectionTitle(
                orcaString("Tools", "IDEX/IQEX modes"),
                orcaString("Which tool heads take part in the mode and what role each one plays. Click a tile to cycle its role."),
            )
            ToolGrid(edited, index, tileSize = 40, onTap = if (enabled) { tool -> edited = edited.cycleTile(index, tool) } else null)
            RoleLegend(edited, null) {}

            SectionTitle(
                orcaString("G-code"),
                orcaString(
                    "G-code emitted once at the start of a print that uses this mode, before " +
                        "the machine start G-code. This is where the printer is put into the " +
                        "matching firmware mode — for example a Klipper SET_PRINT_MODE call or a " +
                        "RepRapFirmware M567 — since the slicer only emits the Primary tool's " +
                        "paths and the firmware drives the Copy / Mirror tools.\n\nPlaceholders are " +
                        "supported; use the edit button to browse them. Leave empty if the mode " +
                        "needs no firmware setup.",
                ),
            )
            Row(verticalAlignment = Alignment.Top) {
                BasicTextField(
                    value = row.gcode,
                    onValueChange = { gcode -> update { copy(gcode = gcode) } },
                    enabled = enabled,
                    textStyle = OrcaTheme.typography.body13.copy(
                        color = if (enabled) colors.text else colors.textDisabled,
                        fontFamily = FontFamily.Monospace,
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    minLines = 3,
                    modifier = Modifier
                        .weight(1f)
                        .background(if (enabled) colors.window else colors.controlDisabledBackground, OrcaTheme.shapes.control)
                        .border(1.dp, colors.border, OrcaTheme.shapes.control)
                        .padding(8.dp),
                )
                OrcaIconButton(
                    icon = DesignR.drawable.orca_edit,
                    contentDescription = orcaString("Edit G-code / browse placeholders"),
                    onClick = { gcodeEditor = true },
                    enabled = enabled,
                )
            }

            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!original.primary) {
                    OrcaButton(orcaString("Remove mode"), onClick = onRemove, style = OrcaButtonStyle.Alert, enabled = enabled)
                }
                Spacer(Modifier.weight(1f))
                OrcaButton(orcaString("Cancel"), onClick = onDismiss, style = OrcaButtonStyle.Regular)
                Spacer(Modifier.width(8.dp))
                OrcaButton(
                    orcaString("OK"),
                    enabled = enabled,
                    onClick = {
                        // The name field's kill-focus: only an edit is checked, so a hand-edited
                        // profile's duplicate the user did not touch keeps its name.
                        val committed = if (row.name.isEmpty() || row.name != original.name) edited.withFixedRowName(index) else edited
                        onApply(committed)
                    },
                )
            }
        }
    }

    if (gcodeEditor) {
        EditGcodeDialog(
            key = MODE_GCODE_KEY,
            loadPlaceholders = loadPlaceholders,
            describePlaceholder = describePlaceholder,
            initial = row.gcode,
            onApply = { gcode ->
                gcodeEditor = false
                update { copy(gcode = gcode) }
            },
            onDismiss = { gcodeEditor = false },
        )
    }
}

/** A column header of the editor, with its tooltip under it. */
@Composable
private fun SectionTitle(title: String, tooltip: String) {
    Column {
        Text(title, color = OrcaTheme.colors.labelDefault, style = OrcaTheme.typography.body14)
        Text(tooltip, color = OrcaTheme.colors.textDimmed, style = OrcaTheme.typography.body12)
    }
}

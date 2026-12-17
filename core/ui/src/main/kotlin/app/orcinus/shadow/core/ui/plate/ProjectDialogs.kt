package app.orcinus.shadow.core.ui.plate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaCheckBox
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.PresetChange
import app.orcinus.shadow.core.model.PresetChangesAnswer
import app.orcinus.shadow.core.model.PresetKind
import app.orcinus.shadow.core.model.PresetNameOutcome
import app.orcinus.shadow.core.model.PresetSave
import app.orcinus.shadow.core.model.ProjectPrompt
import app.orcinus.shadow.core.ui.orca.orcaString
import app.orcinus.shadow.core.ui.orca.orcaText
import app.orcinus.shadow.core.ui.settings.presetChangeItems
import app.orcinus.shadow.core.ui.settings.SavePresetDialog

/**
 * Plater::close_with_confirm()'s message box before a new project or another
 * one: Yes saves the project first, No goes on without it, Cancel stays; with
 * "Remember my choice." (show_dsa_button) Yes or No is kept for the next time.
 */
@Composable
fun ProjectSaveChangesDialog(onAnswer: (save: Boolean?, remember: Boolean) -> Unit) {
    val colors = OrcaTheme.colors
    var remember by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { onAnswer(null, false) },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(orcaString("Save"), style = OrcaTheme.typography.head16) },
        text = {
            Column {
                Text(orcaString("The current project has unsaved changes. Would you like to save before continuing?"), style = OrcaTheme.typography.body14)
                RememberChoice(remember) { remember = it }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OrcaButton(orcaString("Yes"), onClick = { onAnswer(true, remember) })
                OrcaButton(orcaString("No"), onClick = { onAnswer(false, remember) }, style = OrcaButtonStyle.Regular)
                OrcaButton(orcaString("Cancel"), onClick = { onAnswer(null, false) }, style = OrcaButtonStyle.Regular)
            }
        },
        containerColor = colors.window,
        titleContentColor = colors.text,
        textContentColor = colors.text,
        shape = OrcaTheme.shapes.window,
    )
}

/**
 * EVT_RESTORE_PROJECT's message box (wxYES_NO | wxYES_DEFAULT): Yes restores
 * the backup an earlier run left; No, or closing the box, deletes it.
 */
@Composable
fun ProjectRestoreDialog(onAnswer: (restore: Boolean) -> Unit) {
    val colors = OrcaTheme.colors
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(orcaString("Restore"), style = OrcaTheme.typography.head16) },
        text = { Text(orcaString("Previously unsaved items have been detected. Do you want to restore them?"), style = OrcaTheme.typography.body14) },
        confirmButton = { OrcaButton(orcaString("Yes"), onClick = { onAnswer(true) }) },
        dismissButton = { OrcaButton(orcaString("No"), onClick = { onAnswer(false) }, style = OrcaButtonStyle.Regular) },
        containerColor = colors.window,
        titleContentColor = colors.text,
        textContentColor = colors.text,
        shape = OrcaTheme.shapes.window,
    )
}

/**
 * UnsavedChangesDialog for a project (no dependent presets), titled "caption:
 * unsaved changes": the changes of every preset with unsaved changes, each
 * with a box (m_option_checks) under the boxes of its type, page and group.
 * Transfer keeps the ticked changes for what comes next, Save saves the
 * presets but for the unticked changes (SavePresetDialog asks the names of the
 * presets that cannot be overwritten, one after another on a phone), Discard
 * lets them go. A project asks it with REMEMBER_CHOISE: "Remember my choice."
 * keeps the action; the Setup Wizard and the configuration updates ask it
 * without.
 */
@Composable
fun ProjectPresetChangesDialog(
    prompt: ProjectPrompt.PresetChanges,
    checkName: suspend (PresetKind, String) -> PresetNameOutcome,
    onAnswer: (answer: PresetChangesAnswer?, remember: Boolean) -> Unit,
) {
    val colors = OrcaTheme.colors
    // SavePresetDialog for the presets that need a name, in their order.
    val naming = prompt.presets.filterNot { it.canOverwrite }
    var saving by rememberSaveable { mutableStateOf(false) }
    var names by rememberSaveable { mutableStateOf(mapOf<PresetKind, String>()) }
    var toProject by rememberSaveable { mutableStateOf(mapOf<PresetKind, Boolean>()) }
    var remember by rememberSaveable { mutableStateOf(false) }
    // The boxes left unticked, as "kind:id"; every box starts ticked (check->SetValue(true)).
    var unticked by rememberSaveable(prompt.presets) { mutableStateOf(emptyList<String>()) }
    // get_unselected_options(type) of every type.
    val untickedByKind = {
        prompt.presets.associate { preset -> preset.kind to preset.changes.map(PresetChange::id).filter { boxId(preset.kind, it) in unticked } }
            .filterValues { it.isNotEmpty() }
    }
    AlertDialog(
        onDismissRequest = { onAnswer(null, false) },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(orcaText(prompt.caption) + ": " + orcaString("unsaved changes"), style = OrcaTheme.typography.head16) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    orcaString("You have previously modified your settings.") + orcaString(
                        if (prompt.transfer) {
                            "\nYou can discard the preset values you have modified, or choose to transfer the modified values to the new project"
                        } else {
                            "\nYou can save or discard the preset values you have modified."
                        },
                    ),
                    style = OrcaTheme.typography.body14,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    presetChangeItems(
                        prompt.presets.map { it.kind to it.changes },
                        unticked,
                        onUntick = { unticked = it },
                        box = { kind, change -> boxId(kind, change.id) },
                    )
                }
                if (prompt.remember) RememberChoice(remember) { remember = it }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (prompt.transfer) {
                    OrcaButton(
                        orcaString("Transfer"),
                        onClick = { onAnswer(PresetChangesAnswer.Transfer(untickedByKind()), remember) },
                        style = OrcaButtonStyle.Regular,
                    )
                }
                if (prompt.save) {
                    OrcaButton(
                        orcaString("Save"),
                        onClick = { if (naming.isEmpty()) onAnswer(PresetChangesAnswer.Save(emptyMap(), untickedByKind()), remember) else saving = true },
                        style = OrcaButtonStyle.Regular,
                    )
                }
                OrcaButton(orcaString("Discard"), onClick = { onAnswer(PresetChangesAnswer.Discard, remember) })
                OrcaButton(orcaString("Cancel"), onClick = { onAnswer(null, false) }, style = OrcaButtonStyle.Regular)
            }
        },
        containerColor = colors.window,
        titleContentColor = colors.text,
        textContentColor = colors.text,
        shape = OrcaTheme.shapes.window,
    )
    val next = naming.firstOrNull { it.kind !in names }
    if (saving && next != null) {
        val copy = orcaString("Copy", context = "PresetName")
        SavePresetDialog(
            kind = next.kind,
            suggestedName = if (next.saveNameCopySuffix) "${next.saveName} - $copy" else next.saveName,
            checkName = { name -> checkName(next.kind, name) },
            onSave = { save ->
                val chosen = names + (next.kind to save.name)
                val inProject = toProject + (next.kind to save.toProject)
                names = chosen
                toProject = inProject
                if (naming.all { it.kind in chosen }) {
                    saving = false
                    onAnswer(PresetChangesAnswer.Save(chosen.mapValues { (kind, name) -> PresetSave(name, inProject[kind] == true) }, untickedByKind()), remember)
                }
            },
            onDismiss = {
                // SavePresetDialog's Cancel: nothing is saved, the dialog stays.
                saving = false
                names = emptyMap()
                toProject = emptyMap()
            },
        )
    }
}

/** "Remember my choice." under a question (MessageDialog's DSA check box). */
@Composable
private fun RememberChoice(checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 8.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange),
    ) {
        OrcaCheckBox(checked = checked, onCheckedChange = null)
        Text(orcaString("Remember my choice."), color = OrcaTheme.colors.textSide, style = OrcaTheme.typography.body13, modifier = Modifier.padding(start = 8.dp))
    }
}

/** The box of the change [id] of the preset of [kind]: options_by_selection() tells the presets' changes apart by their type. */
private fun boxId(kind: PresetKind, id: String): String = "${kind.name}:$id"

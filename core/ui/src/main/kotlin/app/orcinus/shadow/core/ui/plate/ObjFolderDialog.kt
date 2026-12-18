package app.orcinus.shadow.core.ui.plate

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.ObjFolderQuestion
import app.orcinus.shadow.core.ui.R
import app.orcinus.shadow.core.ui.orca.orcaString

/**
 * The question of an OBJ file whose MTL files or textures the app could not
 * read, which Android's document picker leaves out: the folder they are in
 * is picked with the system's folder picker ([onChoose]), or the model loads
 * without them as the desktop app loads an OBJ file whose files are missing
 * ([onSkip]).
 */
@Composable
fun ObjFolderDialog(question: ObjFolderQuestion, onChoose: () -> Unit, onSkip: () -> Unit) {
    val colors = OrcaTheme.colors
    AlertDialog(
        onDismissRequest = {},
        confirmButton = { OrcaButton(stringResource(R.string.obj_folder_choose), onClick = onChoose) },
        dismissButton = { OrcaButton(orcaString("Skip"), onClick = onSkip, style = OrcaButtonStyle.Regular) },
        title = { Text(stringResource(R.string.obj_folder_title), style = OrcaTheme.typography.head16) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.obj_folder_message, question.name, question.missing.joinToString(", ")),
                    style = OrcaTheme.typography.body14,
                )
            }
        },
        containerColor = colors.window,
        titleContentColor = colors.text,
        textContentColor = colors.text,
        shape = OrcaTheme.shapes.window,
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    )
}

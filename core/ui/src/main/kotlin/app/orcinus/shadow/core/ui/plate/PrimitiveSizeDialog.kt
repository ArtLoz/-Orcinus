package app.orcinus.shadow.core.ui.plate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaCheckBox
import app.orcinus.shadow.core.designsystem.component.OrcaTextField
import app.orcinus.shadow.core.designsystem.component.textLocale
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.PrimitiveSizeAnswer
import app.orcinus.shadow.core.model.PrimitiveSizeQuestion
import app.orcinus.shadow.core.ui.orca.orcaString

/**
 * PrimitiveSizeDialog of OrcaSlicer 2.5: the dimensions of a shape in
 * millimetres before it is added, with "Uniform scale" (more than one
 * dimension: changing one changes the others in proportion), "Save these
 * settings as default" and "Don't show again"; OK warns of a value that is
 * no number or not above zero. The desktop's tooltips of the boxes show as
 * their second lines, as a phone has no hover.
 */
@Composable
fun PrimitiveSizeDialog(question: PrimitiveSizeQuestion, onAnswer: (PrimitiveSizeAnswer) -> Unit, onCancel: () -> Unit) {
    val colors = OrcaTheme.colors
    val locale = textLocale()
    // double_to_string(value, 2) in the user's decimal separator.
    val format = { value: Double -> String.format(locale, "%.2f", value).trimEnd('0').trimEnd('.', ',') }
    val texts = remember(question) { mutableStateListOf(*question.fields.map { format(it.value) }.toTypedArray()) }
    // m_last_values: the last valid value of each field, which uniform scaling multiplies.
    val last = remember(question) { mutableStateListOf(*question.fields.map { it.value }.toTypedArray()) }
    var uniform by remember(question) { mutableStateOf(false) }
    var saveDefault by remember(question) { mutableStateOf(false) }
    var dontShow by remember(question) { mutableStateOf(false) }
    var warning by remember(question) { mutableStateOf<Pair<String, Int>?>(null) }
    val focus = remember(question) { question.fields.map { FocusRequester() } }

    fun onInput(index: Int, value: String) {
        texts[index] = value
        // on_input_changed()
        val number = parse(value)?.takeIf { it > 0.0 } ?: return
        if (uniform) {
            val ratio = number / last[index]
            for (other in texts.indices) {
                if (other == index) continue
                last[other] = last[other] * ratio
                texts[other] = format(last[other])
            }
        }
        last[index] = number
    }

    fun confirm() {
        // read_values()
        val values = ArrayList<Double>()
        for ((index, text) in texts.withIndex()) {
            val number = parse(text)
            if (number == null || number <= 0.0) {
                warning = (if (number == null) "Invalid numeric input." else "The size must be greater than zero") to index
                return
            }
            values += number
        }
        onAnswer(PrimitiveSizeAnswer(values, saveDefault, dontShow))
    }

    // The first field takes the focus.
    LaunchedEffect(question) {
        focus.firstOrNull()?.requestFocus()
    }

    AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(orcaString(question.shape), style = OrcaTheme.typography.head16) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                question.fields.forEachIndexed { index, field ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(orcaString(field.label), style = OrcaTheme.typography.body14, modifier = Modifier.weight(1f))
                        OrcaTextField(
                            value = texts[index],
                            onValueChange = { onInput(index, it) },
                            unit = orcaString("mm"),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = if (index == texts.lastIndex) ImeAction.Done else ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(onDone = { confirm() }),
                            modifier = Modifier
                                .width(140.dp)
                                .focusRequester(focus[index]),
                        )
                    }
                }
                if (question.fields.size > 1) {
                    CheckRow(orcaString("Uniform scale"), orcaString("Changing one dimension changes the others in proportion."), uniform) { uniform = it }
                }
                CheckRow(
                    orcaString("Save these settings as default"),
                    orcaString("If enabled, these dimensions are used for this shape from now on, also when this dialog is not shown."),
                    saveDefault,
                ) { saveDefault = it }
                CheckRow(
                    orcaString("Don't show again"),
                    orcaString("If enabled, shapes are added at their default size without asking. The dialog can be turned back on in Preferences."),
                    dontShow,
                ) { dontShow = it }
            }
        },
        confirmButton = { OrcaButton(orcaString("OK"), onClick = ::confirm) },
        dismissButton = { OrcaButton(orcaString("Cancel"), onClick = onCancel, style = OrcaButtonStyle.Regular) },
        containerColor = colors.window,
        titleContentColor = colors.text,
        textContentColor = colors.text,
        shape = OrcaTheme.shapes.window,
    )
    warning?.let { (message, index) ->
        AlertDialog(
            onDismissRequest = { warning = null },
            confirmButton = {
                OrcaButton(orcaString("OK"), onClick = {
                    warning = null
                    // The field the warning is about takes the focus.
                    focus[index].requestFocus()
                })
            },
            text = { Text(orcaString(message), style = OrcaTheme.typography.body14) },
            containerColor = colors.window,
            textContentColor = colors.text,
            shape = OrcaTheme.shapes.window,
        )
    }
}

@Composable
private fun CheckRow(text: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange),
    ) {
        OrcaCheckBox(checked = checked, onCheckedChange = null)
        Column(Modifier.padding(start = 8.dp)) {
            Text(text, style = OrcaTheme.typography.body14)
            Text(hint, style = OrcaTheme.typography.body12, color = OrcaTheme.colors.textDimmed)
        }
    }
}

/** parse_input(): the number in the field, with either decimal separator; null when it is not a finite number. */
private fun parse(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

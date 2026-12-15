package app.orcinus.shadow.core.ui.plate

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.window.DialogProperties
import app.orcinus.shadow.core.designsystem.R as DesignR
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaCheckBox
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.Imex
import app.orcinus.shadow.core.model.ImexModeKind
import app.orcinus.shadow.core.model.ImexSliceWarning
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.ui.orca.orcaString
import app.orcinus.shadow.core.ui.orca.orcaText

/** PartPlateList::m_imex_mode_textures: the plate's mode icon of each ImexModeKind, the Primary kind showing "normal". */
@DrawableRes
fun imexModeIcon(kind: ImexModeKind): Int = when (kind) {
    ImexModeKind.PRIMARY -> DesignR.drawable.orca_plate_imex_normal_mode
    ImexModeKind.COPY -> DesignR.drawable.orca_plate_imex_copy_mode
    ImexModeKind.MIRROR -> DesignR.drawable.orca_plate_imex_mirror_mode
    ImexModeKind.CUSTOM -> DesignR.drawable.orca_plate_imex_custom_mode
}

/** How the plate's mode menu labels a mode: _L("Primary") for the reserved one, its own name otherwise. */
@Composable
fun imexModeLabel(mode: String): String = if (mode == Imex.PRIMARY) orcaString("Primary") else mode

/**
 * PartPlate's IDEX/IQEX mode icon (PLATE_IMEX_MODE_ID), which shows the mode
 * the current plate prints in ([kind]) and, while it prints in a parallel mode
 * with filaments the slicer refuses there ([conflict]), the warning badge
 * (obj_warning) at its corner. A tap takes the next mode, as a left click on
 * the desktop icon does; the plate settings sheet picks one, as its
 * right-click menu does. A finger held on it shows the plate's own mode and
 * the badge's warning, as the icon's tooltip does.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImexModeTool(kind: ImexModeKind, mode: String, conflict: Boolean, enabled: Boolean, onCycle: () -> Unit) {
    val colors = OrcaTheme.colors
    val label = orcaString("IDEX/IQEX Print Mode")
    val tooltip = buildString {
        append(label).append(": ").append(imexModeLabel(mode))
        if (conflict) {
            append("\n\n")
            append(
                orcaString(
                    "Warning: this plate uses a parallel IDEX/IQEX mode with multi-material objects. " +
                        "Proceed with caution — verify your G-code handles this combination correctly.",
                ),
            )
        }
    }
    IconButton(onClick = onCycle, enabled = enabled) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = {
                PlainTooltip(containerColor = colors.canvasPanel, contentColor = colors.onCanvasPanel, shadowElevation = 2.dp) {
                    Text(tooltip, style = OrcaTheme.typography.body12)
                }
            },
            state = rememberTooltipState(),
        ) {
            Box(Modifier.size(OrcaTheme.dimensions.iconLarge)) {
                Icon(
                    painter = painterResource(imexModeIcon(kind)),
                    contentDescription = label,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(OrcaTheme.dimensions.iconLarge),
                )
                // calc_vertex_for_imex_warn_badge(): the badge at the icon's bottom right corner.
                if (conflict) {
                    Icon(
                        painter = painterResource(DesignR.drawable.orca_obj_warning),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(OrcaTheme.dimensions.iconLarge / 2),
                    )
                }
            }
        }
    }
}

/**
 * The RichMessageDialog of on_action_slice_plate() and on_action_slice_all():
 * the concerns of the plates in a parallel IDEX/IQEX mode, "Continue
 * slicing?" with Yes and No, and "Don't show these warnings again".
 */
@Composable
fun ImexWarningDialog(warning: ImexSliceWarning, onAnswer: (yes: Boolean, dontShowAgain: Boolean) -> Unit) {
    val colors = OrcaTheme.colors
    var dontShow by remember(warning) { mutableStateOf(false) }
    val message = if (!warning.all && warning.plates.size == 1) {
        val plate = warning.plates.single()
        buildString {
            append(orcaText(OrcaText("Plate %d has IDEX/IQEX parallel mode active with the following concerns:\n\n", listOf(plate.plate.toString()))))
            plate.warnings.forEach { append("\u2022 ").append(it).append("\n\n") }
            append(orcaString("Continue slicing?"))
        }
    } else {
        buildString {
            append(orcaString("The following IDEX/IQEX parallel mode concerns were detected:\n\n"))
            warning.plates.forEach { plate ->
                append(orcaText(OrcaText("Plate %d:\n", listOf(plate.plate.toString()))))
                plate.warnings.forEach { append("  \u2022 ").append(it).append("\n") }
                append("\n")
            }
            append(orcaString("Continue slicing?"))
        }
    }
    AlertDialog(
        onDismissRequest = { onAnswer(false, dontShow) },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(orcaString("IDEX/IQEX Parallel Mode Warning"), style = OrcaTheme.typography.head16) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(message, style = OrcaTheme.typography.body14)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.toggleable(value = dontShow, role = Role.Checkbox, onValueChange = { dontShow = it }),
                ) {
                    OrcaCheckBox(checked = dontShow, onCheckedChange = null)
                    Text(orcaString("Don't show these warnings again"), style = OrcaTheme.typography.body14, modifier = Modifier.padding(start = 8.dp))
                }
            }
        },
        confirmButton = { OrcaButton(orcaString("Yes"), onClick = { onAnswer(true, dontShow) }) },
        dismissButton = { OrcaButton(orcaString("No"), onClick = { onAnswer(false, dontShow) }, style = OrcaButtonStyle.Regular) },
        containerColor = colors.window,
        titleContentColor = colors.text,
        textContentColor = colors.text,
        shape = OrcaTheme.shapes.window,
    )
}

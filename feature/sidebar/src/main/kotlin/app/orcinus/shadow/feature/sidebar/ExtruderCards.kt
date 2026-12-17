package app.orcinus.shadow.feature.sidebar

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.orcinus.shadow.core.designsystem.R as DesignR
import app.orcinus.shadow.core.designsystem.component.OrcaComboBox
import app.orcinus.shadow.core.designsystem.component.OrcaDialogWidth
import app.orcinus.shadow.core.designsystem.component.OrcaSheet
import app.orcinus.shadow.core.designsystem.component.OrcaSpinInput
import app.orcinus.shadow.core.designsystem.component.orcaClickable
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.ExtruderCard
import app.orcinus.shadow.core.model.NozzleFlowType
import app.orcinus.shadow.core.ui.orca.orcaString

/**
 * Sidebar::priv's left and right ExtruderGroup of a Bambu Lab printer with two
 * extruders (extruder_dual_sizer): side by side, each with its title, the AMS
 * installed on the nozzle, the nozzle's diameter and its flow. The desktop
 * card shows an edit button over its AMS row while the pointer hovers it;
 * here the row itself is the button, and AMSCountPopupWindow is a sheet.
 */
@Composable
internal fun DualExtruderCards(
    cards: List<ExtruderCard>,
    enabled: Boolean,
    /** combo_diameter of the card of the extruder (Sidebar::priv::switch_diameter(false)). */
    onDiameter: (extruder: Int, diameter: String) -> Unit,
    /** combo_flow of the card of the extruder (TabPrinter::set_extruder_volume_type()). */
    onFlow: (extruder: Int, volumeType: Int) -> Unit,
    /** AMSCountPopupWindow::SetAMSCount() of the extruder. */
    onAmsCount: (extruder: Int, ams4: Int, ams1: Int) -> Unit,
) {
    var editingAms by remember { mutableStateOf<Int?>(null) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        cards.forEach { card ->
            ExtruderCardBox(
                card = card,
                enabled = enabled,
                onDiameter = { diameter -> if (diameter != card.diameter) onDiameter(card.extruder, diameter) },
                onFlow = { type -> if (type != card.flowType) onFlow(card.extruder, type) },
                onEditAms = { editingAms = card.extruder },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
    val editing = editingAms?.let { extruder -> cards.firstOrNull { it.extruder == extruder } }
    if (editing != null) {
        AmsCountSheet(
            card = editing,
            other = cards.firstOrNull { it.extruder != editing.extruder },
            enabled = enabled,
            onAmsCount = { ams4, ams1 -> onAmsCount(editing.extruder, ams4, ams1) },
            onDismiss = { editingAms = null },
        )
    }
}

@Composable
private fun ExtruderCardBox(
    card: ExtruderCard,
    enabled: Boolean,
    onDiameter: (String) -> Unit,
    onFlow: (Int) -> Unit,
    onEditAms: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OrcaTheme.colors
    Column(
        modifier
            .clip(OrcaTheme.shapes.compact)
            .border(1.dp, colors.border, OrcaTheme.shapes.compact)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // The card's title (hover_label): which nozzle it is.
        Text(
            orcaString(card.title),
            color = colors.textSide,
            style = OrcaTheme.typography.body12,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        AmsRow(card, enabled, onEditAms)
        // combo_diameter: the printer variant the nozzle is, or its own diameter.
        OrcaComboBox(
            items = card.diameters,
            selected = card.diameter,
            label = { it },
            onSelect = onDiameter,
            enabled = enabled && card.diameters.isNotEmpty(),
        )
        // combo_flow, which a printer without flow variants does not show.
        if (card.flowShown) FlowComboBox(card, enabled, onFlow)
    }
}

/**
 * ExtruderGroup's AMS row: "AMS" and the AMS installed on the nozzle, one
 * picture of each kind with how many there are, or "Not installed".
 */
@Composable
private fun AmsRow(card: ExtruderCard, enabled: Boolean, onEditAms: () -> Unit) {
    val colors = OrcaTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(OrcaTheme.shapes.control)
            .orcaClickable(enabled = enabled, role = Role.Button, onClickLabel = orcaString("Set the number of AMS installed on the nozzle."), onClick = onEditAms)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(orcaString("AMS"), color = colors.text, style = OrcaTheme.typography.body13)
        if (card.ams4 == 0 && card.ams1 == 0) {
            Text(
                orcaString("Not installed"),
                color = colors.textSide,
                style = OrcaTheme.typography.body12,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                if (card.ams4 > 0) AmsCount(DesignR.drawable.orca_ams_4_tray, card.ams4)
                if (card.ams1 > 0) AmsCount(DesignR.drawable.orca_ams_1_tray, card.ams1)
            }
        }
        Icon(
            painterResource(DesignR.drawable.orca_edit),
            contentDescription = null,
            tint = if (enabled) colors.textSide else colors.textDisabled,
            modifier = Modifier.size(OrcaTheme.dimensions.iconSmall),
        )
    }
}

@Composable
private fun AmsCount(@DrawableRes picture: Int, count: Int) {
    Icon(painterResource(picture), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(22.dp))
    Text("×$count", color = OrcaTheme.colors.text, style = OrcaTheme.typography.body12, modifier = Modifier.padding(end = 4.dp))
}

/** combo_flow: the nozzle volume types the extruder offers, by their labels. */
@Composable
private fun FlowComboBox(card: ExtruderCard, enabled: Boolean, onFlow: (Int) -> Unit, modifier: Modifier = Modifier) {
    val selected = card.flowTypes.firstOrNull { it.value == card.flowType } ?: card.flowTypes.firstOrNull() ?: return
    val labels = card.flowTypes.associate { it.value to orcaString(it.label) }
    OrcaComboBox(
        items = card.flowTypes,
        selected = selected,
        label = { labels[it.value] ?: it.label },
        onSelect = { type: NozzleFlowType -> onFlow(type.value) },
        enabled = enabled,
        modifier = modifier,
    )
}

/**
 * The card of a printer that is not a dual one (single_extruder), whose
 * nozzle the row above reads out: its flow, when the printer has flow variants.
 */
@Composable
internal fun NozzleFlowRow(card: ExtruderCard, enabled: Boolean, onFlow: (extruder: Int, volumeType: Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            orcaString("Flow", "Nozzle Flow"),
            color = OrcaTheme.colors.textLabel,
            style = OrcaTheme.typography.body14,
            modifier = Modifier.weight(1f),
        )
        FlowComboBox(
            card = card,
            enabled = enabled,
            onFlow = { type -> if (type != card.flowType) onFlow(card.extruder, type) },
            modifier = Modifier.weight(1.6f),
        )
    }
}

/**
 * AMSCountPopupWindow: how many AMS of four slots and of one slot are
 * installed on the nozzle. Every change is set at once, as the popup's spin
 * inputs set it; the other nozzle's AMS leave four of four slots and eight
 * of one slot in all.
 */
@Composable
private fun AmsCountSheet(
    card: ExtruderCard,
    other: ExtruderCard?,
    enabled: Boolean,
    onAmsCount: (ams4: Int, ams1: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = OrcaTheme.colors
    OrcaSheet(onDismissRequest = onDismiss, dialogWidth = OrcaDialogWidth.Small) {
        Column(
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(orcaString(card.title), color = colors.text, style = OrcaTheme.typography.head16)
            Text(orcaString("Set the number of AMS installed on the nozzle."), color = colors.text, style = OrcaTheme.typography.body14)
            AmsCountRow(
                picture = DesignR.drawable.orca_ams_4_tray,
                label = orcaString("AMS(4 slots)"),
                value = card.ams4,
                range = 0..(MAX_AMS4 - (other?.ams4 ?: 0)).coerceAtLeast(0),
                enabled = enabled,
                onChange = { onAmsCount(it, card.ams1) },
            )
            AmsCountRow(
                picture = DesignR.drawable.orca_ams_1_tray,
                label = orcaString("AMS(1 slot)"),
                value = card.ams1,
                range = 0..(MAX_AMS1 - (other?.ams1 ?: 0)).coerceAtLeast(0),
                enabled = enabled,
                onChange = { onAmsCount(card.ams4, it) },
            )
        }
    }
}

@Composable
private fun AmsCountRow(@DrawableRes picture: Int, label: String, value: Int, range: IntRange, enabled: Boolean, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(painterResource(picture), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(44.dp))
        Text(label, color = OrcaTheme.colors.text, style = OrcaTheme.typography.body14, modifier = Modifier.weight(1f))
        OrcaSpinInput(
            value = value.coerceIn(range),
            onValueChange = { if (it != value) onChange(it) },
            range = range,
            decreaseDescription = label,
            increaseDescription = label,
            enabled = enabled,
            modifier = Modifier.width(120.dp),
        )
    }
}

/** AMSCountPopupWindow's spin inputs: 4 AMS of four slots and 8 of one slot between the two nozzles. */
private const val MAX_AMS4 = 4
private const val MAX_AMS1 = 8

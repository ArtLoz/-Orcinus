package app.orcinus.shadow.core.ui.plate

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.orcinus.shadow.core.designsystem.R as DesignR
import app.orcinus.shadow.core.designsystem.component.OrcaGizmoPanel
import app.orcinus.shadow.core.designsystem.component.OrcaIconButton
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.CenterOfMassDetails
import app.orcinus.shadow.core.model.CenterOfMassKind
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.Vector3
import app.orcinus.shadow.core.ui.orca.orcaString
import app.orcinus.shadow.core.ui.orca.orcaText
import java.util.Locale

/**
 * GLCanvas3D::CenterOfMass::render_details(): the window of the picked
 * center of mass marker, titled after what it stands for, with its close
 * button ([onClose]), and a table of its weight, its volume, where its center
 * stands in the box of what it stands for and that box's size, and its
 * moments of inertia about the axes through the center; masses in g, volumes
 * in cm³, as boost::format writes them, with a point. The phone's Back closes
 * it, as Esc does (GLCanvas3D::on_char()).
 */
@Composable
fun CenterOfMassDetailsPanel(details: CenterOfMassDetails, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val colors = OrcaTheme.colors
    val title = when {
        details.kind == CenterOfMassKind.PLATE -> orcaString("Plate center of mass")
        details.kind == CenterOfMassKind.BODY -> orcaString("Part center of mass")
        details.kind == CenterOfMassKind.SUPPORT -> orcaString("Support center of mass")
        details.assembly -> orcaString("Assembly center of mass")
        else -> orcaString("Object center of mass")
    }
    val sum = details.sum
    val center = sum.center
    val mm = orcaString("mm")
    val rows = buildList {
        add(orcaString("Weight") to format("%.2f g", sum.mass / 1000.0))
        add(orcaString("Volume") to format("%.2f cm³", sum.volume / 1000.0))
        val min = details.boxMin
        val max = details.boxMax
        if (min != null && max != null) {
            add(orcaString("Center in bounding box") to xyz(Vector3(center.x - min.x, center.y - min.y, center.z - min.z), "%.2f", mm))
            add(orcaString("Bounding box size") to xyz(Vector3(max.x - min.x, max.y - min.y, max.z - min.z), "%.2f", mm))
        }
        val inertia = sum.inertia()
        add(orcaString("Moment of inertia") to xyz(Vector3(inertia.x / 1000.0, inertia.y / 1000.0, inertia.z / 1000.0), "%.0f", "g·mm²"))
    }
    OrcaGizmoPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = colors.onCanvasPanel, style = OrcaTheme.typography.body14, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            OrcaIconButton(
                icon = DesignR.drawable.orca_notification_close,
                contentDescription = orcaString("Close"),
                onClick = onClose,
                tint = Color.Unspecified,
            )
        }
        // In the preview, whether the marker is of the finished print or of what is printed so far.
        if (details.preview) {
            val printed = details.printedUpToLayer
            Text(
                if (printed != null) orcaText(OrcaText("Printed up to layer %1%", listOf(printed.toString()))) else orcaString("Finished print"),
                color = colors.onCanvasPanel,
                style = OrcaTheme.typography.body13,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        // ImGui::BeginTable("##center_of_mass_details", 2): the labels in Orca's colour, as wide as the
        // widest, then the values; on a narrow phone a long label or value wraps within its column.
        val style = OrcaTheme.typography.body13
        val measurer = rememberTextMeasurer()
        val labelWidth = with(LocalDensity.current) { rows.maxOf { (label, _) -> measurer.measure(label, style).size.width }.toDp() }
            .coerceAtMost(LABEL_MAX_WIDTH)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { (label, value) ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(label, color = colors.accent, style = style, modifier = Modifier.width(labelWidth))
                    Text(value, color = colors.onCanvasPanel, style = style)
                }
            }
        }
    }
}

/** The widest the labels' column gets before a label wraps. */
private val LABEL_MAX_WIDTH = 150.dp

private fun format(pattern: String, value: Double): String = String.format(Locale.ROOT, pattern, value)

/** render_details()' xyz(): the three values after their axes, and the unit. */
private fun xyz(value: Vector3, number: String, unit: String): String =
    String.format(Locale.ROOT, "X: $number, Y: $number, Z: $number", value.x, value.y, value.z) + " " + unit

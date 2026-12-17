package app.orcinus.shadow.core.ui.plate

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import app.orcinus.shadow.core.designsystem.R as DesignR
import app.orcinus.shadow.core.designsystem.component.OrcaButton
import app.orcinus.shadow.core.designsystem.component.OrcaButtonSize
import app.orcinus.shadow.core.designsystem.component.OrcaButtonStyle
import app.orcinus.shadow.core.designsystem.component.OrcaCanvasRoundButton
import app.orcinus.shadow.core.designsystem.component.OrcaIconButton
import app.orcinus.shadow.core.designsystem.component.OrcaPickerAnchor
import app.orcinus.shadow.core.designsystem.component.OrcaPickerSheet
import app.orcinus.shadow.core.designsystem.component.OrcaRadioButton
import app.orcinus.shadow.core.designsystem.component.OrcaSwitch
import app.orcinus.shadow.core.designsystem.component.orcaPickerAnchor
import app.orcinus.shadow.core.designsystem.component.rememberOrcaPickerAnchor
import app.orcinus.shadow.core.designsystem.component.textLocale
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.AppConfigKeys
import app.orcinus.shadow.core.model.CameraView
import app.orcinus.shadow.core.model.CanvasPreferences
import app.orcinus.shadow.core.model.SectionView
import app.orcinus.shadow.core.ui.orca.orcaString

/**
 * GLCanvas3D::_render_canvas_toolbar(): the menu button and, while "Zoom
 * button" is on, the zoom button under it, which frames the selection or the
 * plate. A phone has no menu bar, so the menu also holds what the desktop
 * app's View menu does: the camera's views
 * (add_common_view_menu_items(), [onView] with null for "Default View") and
 * the projection, above the canvas menu's items. What an item changes
 * OrcaSlicer.conf keeps ([onSet]). A phone opens the menu as a sheet; a larger
 * window drops it down from its button, as the desktop's ImGui menu opens at
 * the canvas toolbar.
 */
@Composable
fun CanvasViewButtons(
    canvas: CanvasPreferences,
    onView: (CameraView?) -> Unit,
    onSet: (key: String, value: String) -> Unit,
    onZoom: () -> Unit,
    modifier: Modifier = Modifier,
    /** The preview's canvas, on which the items of the Prepare page's alone are disabled. */
    preview: Boolean = false,
    /** The assembly view's canvas, on which the items that do not work on assembly are disabled. */
    assembly: Boolean = false,
    /** The canvas section view, with its button on top; null for none. */
    section: SectionView? = null,
    sectionActions: SectionViewActions = SectionViewActions.NONE,
    /** The printer is an IDEX/IQEX one (is_imex), whose toolhead the preview's menu shows or hides. */
    imex: Boolean = false,
    /**
     * The preview shows belt G-code (GCodeViewer::is_belt_view()): whether it
     * shows the raw machine-frame G-code rather than the designed view; null
     * for any other G-code.
     */
    beltRawGcode: Boolean? = null,
    /** GCodeViewer::toggle_belt_show_designed() and Preview::refresh_belt_view(). */
    onToggleBeltRawGcode: () -> Unit = {},
    /** Plater::is_show_xray(): the canvas menu's "X-Ray", which the Prepare page's views draw with. */
    xray: Boolean = false,
    /** Plater::toggle_show_xray(). */
    onToggleXray: () -> Unit = {},
) {
    var open by rememberSaveable { mutableStateOf(false) }
    // SectionView::panel_open; Esc closing it is the Back gesture here.
    var sectionOpen by rememberSaveable { mutableStateOf(false) }
    val anchor = rememberOrcaPickerAnchor()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (section != null) {
            // On top, so its window opens beside it clear of the other buttons. A long press
            // is the icon's right click (toggle_section_view()).
            Box {
                OrcaCanvasRoundButton(
                    if (section.active) DesignR.drawable.orca_canvas_section_active else DesignR.drawable.orca_canvas_section,
                    orcaString("Section view"),
                    onClick = { sectionOpen = !sectionOpen },
                    onLongClick = sectionActions.toggle,
                )
                if (sectionOpen) {
                    BackHandler { sectionOpen = false }
                    // Not focusable: the canvas under it keeps turning, as the desktop's panel lets it.
                    Popup(
                        alignment = Alignment.TopEnd,
                        offset = with(LocalDensity.current) { IntOffset(-(SECTION_BUTTON + 8.dp).roundToPx(), 0) },
                        properties = PopupProperties(focusable = false),
                    ) {
                        SectionViewPanel(section, sectionActions)
                    }
                }
            }
        }
        OrcaCanvasRoundButton(DesignR.drawable.orca_canvas_menu, orcaString("View"), onClick = { open = true }, modifier = Modifier.orcaPickerAnchor(anchor))
        if (canvas.zoomButton) {
            OrcaCanvasRoundButton(DesignR.drawable.orca_canvas_zoom, orcaString("Fit camera to scene or selected object."), onClick = onZoom)
        }
    }
    if (open) {
        CanvasViewSheet(
            anchor = anchor,
            canvas = canvas,
            preview = preview,
            assembly = assembly,
            imex = imex,
            beltRawGcode = beltRawGcode,
            onToggleBeltRawGcode = onToggleBeltRawGcode,
            xray = xray,
            onToggleXray = onToggleXray,
            onView = { view ->
                open = false
                onView(view)
            },
            onSet = onSet,
            onDismiss = { open = false },
        )
    }
}

/** What the canvas section view's button and window do. */
class SectionViewActions(
    /** set_section_view_ratio(). */
    val setRatio: (Double) -> Unit,
    /** toggle_section_view(). */
    val toggle: () -> Unit,
    /** align_section_view_to_camera(). */
    val alignToCamera: () -> Unit,
) {
    companion object {
        val NONE = SectionViewActions({}, {}, {})
    }
}

/**
 * GLCanvas3D::_render_section_view_panel(): "Section view" with its slider
 * and value, "Set viewing angle", and the reset to off. The desktop's tips of
 * the mouse wheel and the icon's clicks have no touch counterpart but the long
 * press, which the button's description carries.
 */
@Composable
private fun SectionViewPanel(section: SectionView, actions: SectionViewActions) {
    val colors = OrcaTheme.colors
    Column(
        Modifier
            .width(SECTION_PANEL_WIDTH)
            .shadow(2.dp, OrcaTheme.shapes.canvasPanel)
            .clip(OrcaTheme.shapes.canvasPanel)
            .background(colors.canvasPanel)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(orcaString("Section view"), color = colors.onCanvasPanel, style = OrcaTheme.typography.body14, modifier = Modifier.weight(1f))
            Text(String.format(textLocale(), "%.2f", section.ratio), color = colors.onCanvasPanel, style = OrcaTheme.typography.body14)
            OrcaIconButton(
                icon = DesignR.drawable.orca_revert_btn,
                contentDescription = orcaString("Reset"),
                onClick = { actions.setRatio(0.0) },
                enabled = section.active,
                tint = Color.Unspecified,
            )
        }
        Slider(
            value = section.ratio.toFloat(),
            onValueChange = { actions.setRatio(it.toDouble()) },
            valueRange = 0f..1f,
        )
        OrcaButton(
            text = orcaString("Set viewing angle"),
            onClick = actions.alignToCamera,
            style = OrcaButtonStyle.Regular,
            size = OrcaButtonSize.Compact,
        )
    }
}

private val SECTION_BUTTON = 36.dp
private val SECTION_PANEL_WIDTH = 260.dp

/**
 * ImGuizmo's FaceLabels as GLCanvas3D::_render_3d_navigator() names them, in
 * ImGuizmo::FACES order: back, top, right, front, bottom and left.
 */
@Composable
fun navigatorFaceLabels(): List<String> = listOf(
    orcaString("Back"),
    orcaString("Top"),
    orcaString("Right", "Camera"),
    orcaString("Front"),
    orcaString("Bottom"),
    orcaString("Left", "Camera"),
)

@Composable
private fun CanvasViewSheet(
    anchor: OrcaPickerAnchor,
    canvas: CanvasPreferences,
    preview: Boolean,
    assembly: Boolean,
    imex: Boolean,
    beltRawGcode: Boolean?,
    onToggleBeltRawGcode: () -> Unit,
    xray: Boolean,
    onToggleXray: () -> Unit,
    onView: (CameraView?) -> Unit,
    onSet: (key: String, value: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = OrcaTheme.colors
    OrcaPickerSheet(anchor = anchor, onDismissRequest = onDismiss, title = orcaString("View"), minPopupWidth = MENU_WIDTH) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            // add_common_view_menu_items(), in one row that scrolls sideways, as a phone's
            // chips do: wrapped, the rows stood the height of a finger apart.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                VIEWS.forEach { (label, context, view) ->
                    OrcaButton(
                        text = orcaString(label, context),
                        onClick = { onView(view) },
                        style = OrcaButtonStyle.Regular,
                        size = OrcaButtonSize.Compact,
                    )
                }
            }
            HorizontalDivider(color = colors.separator)
            // Use Perspective View, Use Orthogonal View and Auto Perspective.
            RadioRow(orcaString("Use Perspective View"), canvas.perspective) { onSet(AppConfigKeys.USE_PERSPECTIVE_CAMERA, "true") }
            RadioRow(orcaString("Use Orthogonal View"), !canvas.perspective) { onSet(AppConfigKeys.USE_PERSPECTIVE_CAMERA, "false") }
            SwitchRow(
                orcaString("Auto Perspective"),
                orcaString("Automatically switch between orthographic and perspective when changing from top/bottom/side views."),
                canvas.autoPerspective,
            ) { onSet(AppConfigKeys.AUTO_PERSPECTIVE, it.toString()) }
            HorizontalDivider(color = colors.separator)
            // The canvas menu (CanvasToolbarMenu), in its order.
            // "not work on assembly"
            SwitchRow(orcaString("3D Navigator"), null, canvas.navigator, enabled = !assembly) { onSet(AppConfigKeys.SHOW_3D_NAVIGATOR, it.toString()) }
            SwitchRow(orcaString("Zoom button"), null, canvas.zoomButton) { onSet(AppConfigKeys.SHOW_CANVAS_ZOOM_BUTTON, it.toString()) }
            HorizontalDivider(color = colors.separator)
            // Plater::priv::is_view3D_overhang_shown(): off while the preview or the assembly view is shown.
            SwitchRow(orcaString("Overhangs"), null, canvas.overhang && !preview && !assembly, enabled = !preview && !assembly) {
                onSet(AppConfigKeys.SHOW_OVERHANG, it.toString())
            }
            SwitchRow(orcaString("Outline"), null, canvas.outline, enabled = !preview) { onSet(AppConfigKeys.SHOW_OUTLINE, it.toString()) }
            // TRN View toggle that draws models see-through, so hidden parts show. Not on the preview;
            // the Plater keeps it while the app runs (Plater::toggle_show_xray()).
            SwitchRow(orcaString("X-Ray"), null, xray, enabled = !preview) { onToggleXray() }
            SwitchRow(orcaString("Realistic View"), null, canvas.realistic) { onSet(AppConfigKeys.OPENGL_REALISTIC_MODE, it.toString()) }
            HorizontalDivider(color = colors.separator)
            SwitchRow(orcaString("Axes"), null, canvas.axes, enabled = !assembly) { onSet(AppConfigKeys.SHOW_AXES, it.toString()) }
            SwitchRow(orcaString("Gridlines"), null, canvas.gridlines, enabled = !assembly) { onSet(AppConfigKeys.SHOW_PLATE_GRIDLINES, it.toString()) }
            // MainFrame's View menu: the IDEX/IQEX toolhead around each active nozzle, which
            // only the preview of an IDEX/IQEX printer shows, so it is offered there alone.
            if (imex) {
                SwitchRow(
                    orcaString("Show IDEX/IQEX Toolhead"),
                    orcaString("Show the IDEX/IQEX toolhead representation around each active nozzle in the G-code preview."),
                    canvas.imexToolheadBoxes,
                    enabled = preview,
                ) { onSet(AppConfigKeys.SHOW_IMEX_TOOLHEAD_BOXES, it.toString()) }
            }
            HorizontalDivider(color = colors.separator)
            // Plater::priv::are_view3D_labels_shown(): off while the preview or the assembly view is shown.
            SwitchRow(orcaString("Labels"), null, canvas.labels && !preview && !assembly, enabled = !preview && !assembly) {
                onSet(AppConfigKeys.SHOW_LABELS, it.toString())
            }
            // GUI_App::toggle_show_center_of_mass(): the markers of the Prepare page's 3D view and of the
            // preview, there of the G-code's masses; not in the assembly view.
            SwitchRow(orcaString("Center of mass"), null, canvas.centerOfMass, enabled = !assembly) {
                onSet(AppConfigKeys.SHOW_CENTER_OF_MASS, it.toString())
            }
            // MainFrame's View menu: Plater::show_collision_volumes(), while the 3D view is shown.
            SwitchRow(
                orcaString("Show all collision volumes"),
                orcaString("Show the full height of every configured collision volume, including on an empty bed."),
                canvas.collisionVolumes,
                enabled = !preview && !assembly,
            ) { onSet(AppConfigKeys.SHOW_COLLISION_VOLUMES, it.toString()) }
            // Belt printers, G-code preview only: show the raw machine-frame G-code instead of
            // the designed (upright) view; lit for the raw G-code.
            if (preview && beltRawGcode != null) {
                HorizontalDivider(color = colors.separator)
                SwitchRow(orcaString("Show raw G-code (belt only)"), null, beltRawGcode) { onToggleBeltRawGcode() }
            }
            Spacer(Modifier.padding(bottom = 8.dp))
        }
    }
}

@Composable
private fun RadioRow(title: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 16.dp),
    ) {
        // The row takes the tap, so the radio button needs no finger-sized box of its own and
        // stands at the edge the other rows' text starts at, as Material's does in a list.
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            OrcaRadioButton(selected = selected, onClick = null)
        }
        Spacer(Modifier.width(16.dp))
        Text(title, color = OrcaTheme.colors.text, style = OrcaTheme.typography.body14)
    }
}

@Composable
private fun SwitchRow(title: String, detail: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) OrcaTheme.colors.text else OrcaTheme.colors.textDisabled, style = OrcaTheme.typography.body14)
            if (detail != null) Text(detail, color = OrcaTheme.colors.textSide, style = OrcaTheme.typography.body12)
        }
        Spacer(Modifier.width(12.dp))
        // The row toggles; the switch only shows it, so a tap ripples once.
        OrcaSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** add_common_view_menu_items(): the label, its context, and the view; "Default View" has none. */
private val VIEWS = listOf(
    Triple("Default View", "", null),
    Triple("Top", "", CameraView.TOP),
    Triple("Bottom", "", CameraView.BOTTOM),
    Triple("Front", "", CameraView.FRONT),
    Triple("Rear", "", CameraView.REAR),
    Triple("Left", "Camera", CameraView.LEFT),
    Triple("Right", "Camera", CameraView.RIGHT),
)

/** The drop-down's width, wide enough for the views' buttons in three rows and the switches' details. */
private val MENU_WIDTH = 360.dp

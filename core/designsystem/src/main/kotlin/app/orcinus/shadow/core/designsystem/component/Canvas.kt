package app.orcinus.shadow.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.orcinus.shadow.core.designsystem.R
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import kotlin.math.roundToInt

/** The 3D canvas surface: OrcaSlicer's canvas background colour. */
@Composable
fun OrcaCanvas(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.background(OrcaTheme.colors.canvas), content = content)
}

/**
 * The toolbar floating at the top of the canvas (add, arrange, orient, gizmos, ...).
 * OrcaSlicer shrinks its icons until every toolbar fits the canvas; on a
 * phone that would leave icons too small to touch, so the row scrolls instead.
 */
@Composable
fun OrcaCanvasToolbar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .shadow(2.dp, OrcaTheme.shapes.canvasPanel)
            .clip(OrcaTheme.shapes.canvasPanel)
            .background(OrcaTheme.colors.canvasPanel)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * A toolbar over a wide canvas, in a row as OrcaSlicer's main toolbar
 * (GLCanvas3D::_render_main_toolbar()) or in a column as its gizmos stand
 * without BBS_TOOLBAR_ON_TOP (GLGizmosManager::get_scaled_total_height()).
 * OrcaSlicer scales its toolbar icons down until the toolbars fit the
 * canvas's width, or its height for the gizmos' column
 * (GLCanvas3D::_check_and_update_toolbar_icon_scale()); here the tools shrink
 * to the room the toolbar has, down to a size a finger still hits, and below
 * that it scrolls.
 */
@Composable
fun OrcaFittedCanvasToolbar(
    vertical: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier) {
        val room = if (vertical) maxHeight else maxWidth
        val scroll = rememberScrollState()
        val separator = OrcaTheme.dimensions.iconLarge / 2
        val fullSize = OrcaTheme.dimensions.minimumTouchTarget
        Layout(
            // A column's tools show their tooltips beside them, clear of the next tool.
            content = { CompositionLocalProvider(LocalCanvasToolbarVertical provides vertical, content = content) },
            modifier = Modifier
                .shadow(2.dp, OrcaTheme.shapes.canvasPanel)
                .clip(OrcaTheme.shapes.canvasPanel)
                .background(OrcaTheme.colors.canvasPanel)
                .then(if (vertical) Modifier.verticalScroll(scroll) else Modifier.horizontalScroll(scroll))
                .padding(if (vertical) PaddingValues(vertical = ToolbarPadding) else PaddingValues(horizontal = ToolbarPadding)),
        ) { measurables, _ ->
            val separators = measurables.count { it.layoutId == CanvasToolbarSeparatorId }
            val tools = measurables.size - separators
            val separatorLength = separator.roundToPx()
            val full = fullSize.roundToPx()
            val fitted = if (room == Dp.Infinity || tools == 0) {
                full
            } else {
                (room.roundToPx() - (ToolbarPadding * 2).roundToPx() - separators * separatorLength) / tools
            }
            val size = fitted.coerceIn(MinimumFittedToolSize.roundToPx(), full)
            val placeables = measurables.map { measurable ->
                when {
                    measurable.layoutId != CanvasToolbarSeparatorId -> measurable.measure(Constraints.fixed(size, size))
                    vertical -> measurable.measure(Constraints.fixed(size, separatorLength))
                    else -> measurable.measure(Constraints.fixed(separatorLength, size))
                }
            }
            val length = placeables.sumOf { if (vertical) it.height else it.width }
            layout(if (vertical) size else length, if (vertical) length else size) {
                var at = 0
                placeables.forEach { placeable ->
                    if (vertical) placeable.place(0, at) else placeable.place(at, 0)
                    at += if (vertical) placeable.height else placeable.width
                }
            }
        }
    }
}

/** Whether the tools stand in a column of [OrcaFittedCanvasToolbar], whose tooltips then show at their end. */
private val LocalCanvasToolbarVertical = staticCompositionLocalOf { false }

/** The least size of a tool of [OrcaFittedCanvasToolbar] before it scrolls. */
private val MinimumFittedToolSize = 40.dp

private val ToolbarPadding = 4.dp

/** The layout id of [OrcaCanvasToolbarSeparator], which [OrcaFittedCanvasToolbar] sizes as a separator. */
private const val CanvasToolbarSeparatorId = "separator"

/**
 * A tool of [OrcaCanvasToolbar]. OrcaSlicer draws toolbar icons in one colour
 * and the active gizmo's icon, [selected], in the icon's own colours
 * (GLTexture::load_from_svg_files_as_sprites_array). The mouse over it shows
 * its [tooltip], as GLToolbar and GLGizmosManager show an item's tooltip on
 * hover, a disabled one's too; a finger held on it does as well. It shows
 * under a tool of a row, and beside one of a column.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrcaCanvasTool(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    selected: Boolean = false,
    tooltip: String = contentDescription,
) {
    val colors = OrcaTheme.colors
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .semantics { this.selected = selected }
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
                if (LocalCanvasToolbarVertical.current) TooltipAnchorPosition.End else TooltipAnchorPosition.Below,
            ),
            tooltip = {
                PlainTooltip(containerColor = colors.canvasPanel, contentColor = colors.onCanvasPanel, shadowElevation = 2.dp) {
                    Text(tooltip, style = OrcaTheme.typography.body12)
                }
            },
            state = rememberTooltipState(),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = contentDescription,
                tint = when {
                    !enabled -> colors.textDisabledOnBox
                    selected -> Color.Unspecified
                    else -> colors.onCanvasPanel
                },
                modifier = Modifier.size(OrcaTheme.dimensions.iconLarge),
            )
        }
    }
}

/** A separator of OrcaSlicer's toolbars: seperator.svg, half an icon wide, in the toolbar colour. */
@Composable
fun OrcaCanvasToolbarSeparator() {
    Icon(
        painter = painterResource(R.drawable.orca_seperator),
        contentDescription = null,
        tint = OrcaTheme.colors.onCanvasPanel,
        modifier = Modifier
            .layoutId(CanvasToolbarSeparatorId)
            .size(width = OrcaTheme.dimensions.iconLarge / 2, height = OrcaTheme.dimensions.iconLarge * 2),
    )
}

/**
 * The window a gizmo opens under the toolbar (GLGizmoBase::on_render_input_window),
 * as OrcaSlicer's ImGui toolbar style draws it.
 */
@Composable
fun OrcaGizmoPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // ImGuiWindowFlags_AlwaysAutoResize: as wide as the content, whose long lines
    // wrap on a wide canvas at about the width they wrap at on a phone.
    Column(
        modifier = modifier
            .widthIn(max = GizmoPanelMaxWidth)
            .width(IntrinsicSize.Max)
            .shadow(2.dp, OrcaTheme.shapes.canvasPanel)
            .clip(OrcaTheme.shapes.canvasPanel)
            .background(OrcaTheme.colors.canvasPanel)
            .padding(12.dp),
        content = content,
    )
}

/** The widest a gizmo's window gets on a wide canvas. */
private val GizmoPanelMaxWidth = 440.dp

/**
 * Round canvas buttons of OrcaSlicer's bottom-left corner (menu, zoom):
 * ImGui::ImageButton3() draws the button's own 36 x 36 image, circle and all,
 * in its light or dark variant.
 */
@Composable
fun OrcaCanvasRoundButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** What the desktop's right click on the icon does, as a long press. */
    onLongClick: (() -> Unit)? = null,
) {
    Image(
        painter = painterResource(icon),
        contentDescription = contentDescription,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(36.dp)
            .clip(CircleShape)
            .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick),
    )
}

/** How OrcaSlicer's NotificationManager draws a notification of a level. */
enum class OrcaNotificationLevel {
    /** The canvas panel with the accent bar on the left. */
    Regular,

    /** WarningNotificationLevel: the canvas panel with the bar in OrcaSlicer's warning colour. */
    Warning,

    /** SeriousWarningNotificationLevel: white text on OrcaSlicer's warning colour. */
    SeriousWarning,

    /** ErrorNotificationLevel: white text on OrcaSlicer's error colour. */
    Error,
}

private val LocalNotificationLevel = staticCompositionLocalOf { OrcaNotificationLevel.Regular }

// NotificationManager::PopNotification::m_ErrorColor, m_WarnColor and m_HyperTextColor; the error's link colour.
private val NotificationErrorColor = Color(0xFFE14747)
private val NotificationWarningColor = Color(0xFFF59B16)
private val NotificationLinkColor = Color(0f, 0.588f, 0.533f)
private val NotificationErrorLinkColor = Color(135, 43, 43)
private val NotificationSeriousWarningLinkColor = Color(0f, 0f, 0f, 0.4f)

/** What a notification's close and minimize buttons tell accessibility services, and its "More", in the app's language. */
@Immutable
data class OrcaNotificationLabels(
    val close: String = "Close",
    val more: String = "More",
    val minimize: String = "Minimize",
)

/** The labels of every notification below; the app provides them in its language. */
val LocalOrcaNotificationLabels = staticCompositionLocalOf { OrcaNotificationLabels() }

/**
 * OrcaSlicer's canvas notification, as the object information and slicing
 * progress in the bottom-right corner (NotificationManager::PopNotification).
 * [onClose] is its close button (render_close_button()); none without it, as
 * a job's progress shows its Cancel instead. A text of more than six lines
 * shows its first two, the second ending in "..More", which shows it whole
 * (init(), render_text()); [multiline] true shows it whole from the start, as
 * set_Multiline(true) does. Shown whole, a text of more than three lines can
 * be minimized to its first two again (render_minimize_button()), except on
 * an error or a serious warning, which OrcaSlicer draws as block
 * notifications without that button. Lines count in the height of "A" in the
 * notification's text, as CalcTextSize("A") does; [collapsible] false keeps a
 * notification that draws itself, as the slicing progress, whole.
 */
@Composable
fun OrcaNotification(
    modifier: Modifier = Modifier,
    level: OrcaNotificationLevel = OrcaNotificationLevel.Regular,
    onClose: (() -> Unit)? = null,
    multiline: Boolean? = null,
    collapsible: Boolean = true,
    action: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = OrcaTheme.colors
    val labels = LocalOrcaNotificationLabels.current
    val block = level == OrcaNotificationLevel.Error || level == OrcaNotificationLevel.SeriousWarning
    val background = when (level) {
        OrcaNotificationLevel.Error -> NotificationErrorColor
        OrcaNotificationLevel.SeriousWarning -> NotificationWarningColor
        else -> colors.canvasPanel
    }
    val lineHeight = rememberTextMeasurer().measure("A", OrcaTheme.typography.body13).size.height.toFloat()
    // m_lines_count of the last layout, m_multiline as init() set it, and as "More" and the minimize button set it.
    var lines by remember { mutableIntStateOf(0) }
    var initialMultiline by remember { mutableStateOf<Boolean?>(null) }
    var userMultiline by remember { mutableStateOf<Boolean?>(null) }
    val textLines = remember { NotificationTextLines() }
    fun whole(count: Int): Boolean = userMultiline ?: initialMultiline ?: multiline ?: (count <= MAX_WHOLE_LINES)
    val collapsed = collapsible && lines > COLLAPSED_LINES && !whole(lines)
    val minimizable = collapsible && !block && lines > MINIMIZABLE_LINES && whole(lines)
    Row(
        modifier = modifier
            .widthIn(max = 360.dp)
            .height(IntrinsicSize.Min)
            .shadow(2.dp, OrcaTheme.shapes.canvasPanel)
            .clip(OrcaTheme.shapes.canvasPanel)
            .background(background),
    ) {
        Box(
            Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(
                    when (level) {
                        OrcaNotificationLevel.Error -> NotificationErrorColor
                        OrcaNotificationLevel.Warning, OrcaNotificationLevel.SeriousWarning -> NotificationWarningColor
                        OrcaNotificationLevel.Regular -> colors.accent
                    },
                ),
        )
        CompositionLocalProvider(LocalNotificationLevel provides level, LocalNotificationTextLines provides textLines) {
            Box(
                Modifier
                    .weight(1f, fill = false)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Column(
                    modifier = Modifier
                        .clipToBounds()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                            val count = (placeable.height / lineHeight).roundToInt()
                            val shown = !collapsible || count <= COLLAPSED_LINES || whole(count)
                            val height = if (shown) placeable.height else minOf(placeable.height, (COLLAPSED_LINES * lineHeight).roundToInt())
                            layout(placeable.width, height) { placeable.place(0, 0) }
                        }
                        .onSizeChanged { size ->
                            textLines.width = size.width
                            val count = (size.height / lineHeight).roundToInt()
                            if (initialMultiline == null) initialMultiline = multiline ?: (count <= MAX_WHOLE_LINES)
                            lines = count
                        },
                    content = content,
                )
                if (collapsed) {
                    // render_text(): the second line ends in ".." and the "More" hypertext, right
                    // after its text, which a line too full to leave room for them loses
                    // whole characters of.
                    var moreWidth by remember { mutableIntStateOf(0) }
                    Row(
                        Modifier
                            .align(Alignment.BottomStart)
                            .onSizeChanged { moreWidth = it.width }
                            .offset {
                                val limit = (textLines.width - moreWidth).toFloat()
                                val end = textLines.endAt(COLLAPSED_LINES * lineHeight - lineHeight / 2, limit) ?: limit
                                IntOffset(end.roundToInt().coerceIn(0, limit.roundToInt().coerceAtLeast(0)), 0)
                            }
                            .background(background),
                    ) {
                        CompositionLocalProvider(LocalNotificationTextLines provides null) { OrcaNotificationText("..") }
                        Text(
                            text = labels.more,
                            color = notificationLinkColor(level),
                            style = OrcaTheme.typography.body13.copy(textDecoration = TextDecoration.Underline),
                            modifier = Modifier
                                .clip(OrcaTheme.shapes.control)
                                .clickable(role = Role.Button) { userMultiline = true },
                        )
                    }
                }
            }
        }
        if (action != null || onClose != null || minimizable) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(end = 4.dp, top = 2.dp, bottom = 2.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    action?.invoke(this)
                    onClose?.let { close ->
                        OrcaIconButton(
                            icon = if (block) R.drawable.orca_block_notification_close else R.drawable.orca_notification_close,
                            contentDescription = labels.close,
                            onClick = close,
                            tint = Color.Unspecified,
                        )
                    }
                }
                if (minimizable) {
                    Spacer(Modifier.weight(1f))
                    OrcaIconButton(
                        icon = R.drawable.orca_notification_minimalize,
                        contentDescription = labels.minimize,
                        onClick = { userMultiline = false },
                        tint = Color.Unspecified,
                    )
                }
            }
        }
    }
}

/**
 * Where the text lines of a notification end, as its texts lay them out, so the
 * ".." of a collapsed one follows the last word of its second line.
 */
private class NotificationTextLines {
    val layouts = mutableStateMapOf<Any, TextLayoutResult>()
    val positions = mutableStateMapOf<Any, Offset>()
    var width by mutableIntStateOf(0)

    /**
     * Where the line about [y] from the top of the text ends, or, when it runs past
     * [limit], where its last character that ends before [limit] does; null where no text is.
     */
    fun endAt(y: Float, limit: Float): Float? = layouts.firstNotNullOfOrNull { (key, layout) ->
        val position = positions[key] ?: return@firstNotNullOfOrNull null
        val inText = y - position.y
        if (inText < 0 || inText > layout.size.height) return@firstNotNullOfOrNull null
        val line = layout.getLineForVerticalPosition(inText)
        val right = position.x + layout.getLineRight(line)
        if (right <= limit) return@firstNotNullOfOrNull right
        var offset = layout.getOffsetForPosition(Offset(limit - position.x, inText))
        while (offset > layout.getLineStart(line) && position.x + layout.getHorizontalPosition(offset, true) > limit) offset--
        position.x + layout.getHorizontalPosition(offset, true)
    }

    fun remove(key: Any) {
        layouts.remove(key)
        positions.remove(key)
    }
}

private val LocalNotificationTextLines = staticCompositionLocalOf<NotificationTextLines?> { null }

/** PopNotification::init(): a text of up to six lines shows whole. */
private const val MAX_WHOLE_LINES = 6

/** render_text(): a collapsed text shows two lines. */
private const val COLLAPSED_LINES = 2

/** PopNotification::render(): the minimize button of a text of more than three lines. */
private const val MINIMIZABLE_LINES = 3

/** render_hypertext()'s colour of a notification of [level]. */
private fun notificationLinkColor(level: OrcaNotificationLevel): Color = when (level) {
    OrcaNotificationLevel.Error -> NotificationErrorLinkColor
    // render_hypertext(): the serious warning's link is a translucent black.
    OrcaNotificationLevel.SeriousWarning -> NotificationSeriousWarningLinkColor
    else -> NotificationLinkColor
}

/** PopNotification::render_hypertext(): the notification's underlined link, such as "Jump to". */
@Composable
fun OrcaNotificationLink(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        color = notificationLinkColor(LocalNotificationLevel.current),
        style = OrcaTheme.typography.body13.copy(textDecoration = TextDecoration.Underline),
        modifier = Modifier
            .padding(top = 4.dp)
            .clip(OrcaTheme.shapes.control)
            .clickable(role = Role.Button, onClick = onClick),
    )
}

/**
 * Body text line of a notification; an [error] line is in OrcaSlicer's error
 * colour, as PopNotification draws the text between <Error> marks.
 */
@Composable
fun OrcaNotificationText(text: String, emphasized: Boolean = false, error: Boolean = false) {
    val lines = LocalNotificationTextLines.current
    val key = remember { Any() }
    if (lines != null) {
        DisposableEffect(lines) { onDispose { lines.remove(key) } }
    }
    Text(
        text = text,
        onTextLayout = { lines?.layouts?.set(key, it) },
        modifier = if (lines == null) Modifier else Modifier.onPlaced { lines.positions[key] = it.positionInParent() },
        color = when {
            LocalNotificationLevel.current == OrcaNotificationLevel.Error ||
                LocalNotificationLevel.current == OrcaNotificationLevel.SeriousWarning -> Color.White
            error -> NotificationErrorColor
            emphasized -> OrcaTheme.colors.onCanvasPanel
            else -> OrcaTheme.colors.textSoft
        },
        style = if (emphasized) OrcaTheme.typography.head13 else OrcaTheme.typography.body13,
    )
}

/** Slicing progress notification with its cancel link. */
@Composable
fun OrcaProgressNotification(
    title: String,
    detail: String?,
    progress: Float,
    cancelLabel: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    /** What the notification holds under a separator line, such as SlicingProgressNotification's daily tips. */
    below: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = OrcaTheme.colors
    // ProgressBarNotification keeps its lines and has no minimize button.
    OrcaNotification(modifier, collapsible = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = colors.onCanvasPanel, style = OrcaTheme.typography.head13, modifier = Modifier.weight(1f, fill = false))
            Text(
                text = cancelLabel,
                color = colors.accent,
                style = OrcaTheme.typography.body13,
                modifier = Modifier
                    .padding(start = 16.dp)
                    .clip(OrcaTheme.shapes.control)
                    .clickable(role = Role.Button, onClick = onCancel)
                    .padding(vertical = 4.dp),
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            color = colors.accent,
            trackColor = colors.canvasPanelSeparator,
            modifier = Modifier
                .padding(vertical = 6.dp)
                .width(240.dp),
        )
        detail?.let { Text(it, color = colors.textSide, style = OrcaTheme.typography.body12) }
        below?.let { content ->
            Box(
                Modifier
                    .padding(vertical = 6.dp)
                    .width(240.dp)
                    .height(1.dp)
                    .background(colors.canvasPanelSeparator),
            )
            content()
        }
    }
}

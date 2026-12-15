package app.orcinus.shadow.core.ui.speeddial

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.orcinus.shadow.core.designsystem.R as DesignR
import app.orcinus.shadow.core.designsystem.component.OrcaContextMenu
import app.orcinus.shadow.core.designsystem.component.OrcaMenuItem
import app.orcinus.shadow.core.designsystem.component.OrcaSheet
import app.orcinus.shadow.core.designsystem.component.OrcaTextField
import app.orcinus.shadow.core.designsystem.component.orcaClickable
import app.orcinus.shadow.core.designsystem.icon.orcaIcon
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.OrcaKeyboardShortcuts
import app.orcinus.shadow.core.model.OrcaText
import app.orcinus.shadow.core.model.SettingsMode
import app.orcinus.shadow.core.model.SpeedDialAction
import app.orcinus.shadow.core.model.SpeedDialArrow
import app.orcinus.shadow.core.model.SpeedDialCatalog
import app.orcinus.shadow.core.model.SpeedDialEntry
import app.orcinus.shadow.core.model.SpeedDialField
import app.orcinus.shadow.core.model.SpeedDialHint
import app.orcinus.shadow.core.model.SpeedDialInput
import app.orcinus.shadow.core.model.SpeedDialMatch
import app.orcinus.shadow.core.model.SpeedDialModel
import app.orcinus.shadow.core.model.SpeedDialSelection
import app.orcinus.shadow.core.model.SpeedDialSnapshot
import app.orcinus.shadow.core.model.SpeedDialTab
import app.orcinus.shadow.core.ui.orca.LocalOrcaCatalog
import app.orcinus.shadow.core.ui.orca.OrcaCatalog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The texts of an action in the app's language, and their English
 * counterparts where they differ, as ActionRegistry gives the page an action
 * (action_json()): a command's catalog msgids (CommandAction), a setting's
 * label and its "Process : Page : Group" breadcrumb (setting_text()), "Go to
 * Plate N (name)" (materialize_plate_actions()), and a recent project's file
 * name over its path (materialize_recent_project_actions()).
 */
fun OrcaCatalog.speedDialAction(entry: SpeedDialEntry): SpeedDialAction {
    val english = OrcaCatalog.EMPTY
    return when (entry) {
        is SpeedDialEntry.Command -> {
            val command = entry.command
            val title = translate(command.title)
            val group = translate(command.group)
            SpeedDialAction(
                id = entry.id,
                title = title,
                source = SpeedDialCatalog.SOURCE_NAME,
                group = group,
                input = command.input,
                icon = command.icon,
                titleEn = SpeedDialAction.alias(command.title, title),
                groupEn = SpeedDialAction.alias(command.group, group),
            )
        }
        is SpeedDialEntry.Setting -> {
            val option = entry.option
            val type = SpeedDialCatalog.settingTypeContext(option.kind)
            fun path(catalog: OrcaCatalog, typeName: String) = listOf(typeName, catalog.format(option.page), catalog.format(option.group))
                .filterIndexed { i, part -> i == 0 || part.isNotEmpty() }
                .joinToString(" : ")
            val title = format(option.label)
            val source = path(this, translate(type))
            SpeedDialAction(
                id = entry.id,
                title = title,
                source = source,
                mode = option.mode,
                desc = format(option.tooltip),
                wiki = option.wikiUrl.orEmpty(),
                titleEn = SpeedDialAction.alias(english.format(option.label), title),
                sourceEn = SpeedDialAction.alias(path(english, type), source),
            )
        }
        is SpeedDialEntry.Plate -> {
            // "Go to Plate N" + " (name)" when the plate is named, as the object list labels it.
            val suffix = " ${entry.index + 1}" + if (entry.name.isNotEmpty()) " (${entry.name})" else ""
            val title = translate(SpeedDialCatalog.GO_TO_PLATE) + suffix
            val group = translate(SpeedDialCatalog.PLATE_GROUP)
            SpeedDialAction(
                id = entry.id,
                title = title,
                source = SpeedDialCatalog.SOURCE_NAME,
                group = group,
                titleEn = SpeedDialAction.alias(SpeedDialCatalog.GO_TO_PLATE + suffix, title),
                groupEn = SpeedDialAction.alias(SpeedDialCatalog.PLATE_GROUP, group),
            )
        }
        is SpeedDialEntry.RecentProject -> {
            val group = translate(SpeedDialCatalog.RECENT_PROJECTS_GROUP)
            SpeedDialAction(
                id = entry.id,
                title = entry.name.ifEmpty { entry.path },
                source = entry.path,
                group = group,
                groupEn = SpeedDialAction.alias(SpeedDialCatalog.RECENT_PROJECTS_GROUP, group),
            )
        }
    }
}

/** What the Speed Dial asks of the app (SpeedDialWebDialog::handle_web_command()). */
class SpeedDialSheetActions(
    /** run_action: the dial closes, and the app runs [action] with the second phase's [param]. */
    val run: (action: SpeedDialAction, param: String) -> Unit,
    /** toggle_favourite: false when the bar is full (favourite_full). */
    val setFavourite: suspend (id: String, on: Boolean) -> Boolean,
    /** reorder_favourites */
    val reorderFavourites: (ids: List<String>) -> Unit,
    /** set_tooltip_expanded */
    val setTooltipExpanded: (Boolean) -> Unit,
    /** open_wiki: the dial closes and the action's wiki page opens. */
    val openWiki: (SpeedDialAction) -> Unit,
)

/** The palette's phase: the commands, "Go to layer"'s percentage, or "Go to tab..."'s pages. */
private enum class Phase { COMMANDS, PERCENT, TAB }

/**
 * The Speed Dial (resources/web/dialog/SpeedDial): one search over every
 * action, setting, plate and recent project; the numbered favourites above it;
 * the recents and the categories while nothing is typed; and the selected
 * action's description and wiki link in the footer. A phone shows it as a
 * sheet, a larger window as a dialog. A tap runs an action; a long press
 * selects it, which shows its description, and on a favourite opens what
 * OrcaSlicer's right click does (Move left, Move right, Unpin). A hardware
 * keyboard has the page's keys: the arrows, Enter, Esc, Tab for the inline
 * completion, Ctrl+B to pin, Alt+1..9 and 0 for the favourites, F1 for the wiki.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpeedDialSheet(
    snapshot: SpeedDialSnapshot,
    userMode: SettingsMode,
    tooltipExpanded: Boolean,
    tabs: List<SpeedDialTab>,
    actions: SpeedDialSheetActions,
    onDismiss: () -> Unit,
) {
    val colors = OrcaTheme.colors
    val catalog = LocalOrcaCatalog.current
    val scope = rememberCoroutineScope()
    // T(): the page's runtime strings, %s filled in order and %% collapsed.
    fun t(msgid: String, vararg args: String): String =
        if (args.isEmpty()) catalog.translate(msgid).replace("%%", "%") else catalog.format(OrcaText(msgid, args.toList()))
    val other = t("Other")
    var query by remember { mutableStateOf("") }
    var phase by remember { mutableStateOf(Phase.COMMANDS) }
    var selection by remember { mutableStateOf(SpeedDialSelection()) }
    // The selection moved by the keys, which the list follows.
    var keyed by remember { mutableIntStateOf(0) }
    var phaseEnteredAt by remember { mutableLongStateOf(0L) }
    var flash by remember { mutableStateOf<String?>(null) }
    var favouriteMenu by remember { mutableStateOf<String?>(null) }
    val favourites = SpeedDialModel.visibleFavourites(snapshot.favourites, snapshot.actions)
    val byId = remember(snapshot.actions) { snapshot.actions.associateBy { it.id } }
    val commandList = remember(snapshot.actions, snapshot.recent, query, other) {
        SpeedDialModel.commandList(snapshot.actions, snapshot.recent, query, other)
    }
    val sections = remember(commandList, query) {
        SpeedDialModel.commandSections(commandList.actions, snapshot.recent.size, query, t("Recent"), other)
    }
    val tabList = SpeedDialModel.filterTabs(tabs, query)
    val listSize = when (phase) {
        Phase.COMMANDS -> commandList.actions.size
        Phase.TAB -> tabList.size
        Phase.PERCENT -> 0
    }
    // renderFav() and renderCommandsList(): the cursor stays within what is shown.
    val shownSelection = when {
        phase != Phase.COMMANDS || favourites.isEmpty() -> selection.copy(favourites = false)
        else -> selection
    }.let { if (it.favourites) it.copy(index = it.index.coerceIn(0, favourites.size - 1)) else it.copy(index = it.index.coerceIn(0, (listSize - 1).coerceAtLeast(0))) }
    val detail = if (phase == Phase.COMMANDS) SpeedDialModel.selectedActionId(shownSelection, commandList.actions, favourites)?.let(byId::get) else null
    val typed = query.trim().isNotEmpty()
    // updateGhost(): offered for a non-empty query that does not end in a blank.
    val completion = if (phase == Phase.COMMANDS && query.isNotEmpty() && !query.last().isWhitespace()) SpeedDialModel.completionFor(query, commandList.actions) else null
    val focus = remember { FocusRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(flash) {
        if (flash != null) {
            delay(FLASH_MILLIS)
            flash = null
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // render({resetScroll}): a new query or phase starts at the top of the list.
    LaunchedEffect(query, phase) { listState.scrollToItem(0) }

    fun resetPhaseInput() {
        query = ""
        selection = SpeedDialSelection()
    }
    fun enterPhase(next: Phase) {
        phase = next
        phaseEnteredAt = if (next == Phase.TAB) SystemClock.uptimeMillis() else 0L
        resetPhaseInput()
    }
    fun exitPhase() {
        phase = Phase.COMMANDS
        phaseEnteredAt = 0L
        resetPhaseInput()
    }
    // activateEntry(): the two-phase commands switch the palette to their phase; everything else runs.
    fun activate(action: SpeedDialAction) {
        when (action.input) {
            SpeedDialInput.PERCENT -> enterPhase(Phase.PERCENT)
            SpeedDialInput.TAB -> enterPhase(Phase.TAB)
            null -> actions.run(action, "")
        }
    }
    fun findByInput(input: SpeedDialInput) = snapshot.actions.firstOrNull { it.input == input }
    fun runJumpToLayer() {
        val percent = SpeedDialModel.layerPercent(query) ?: return
        findByInput(SpeedDialInput.PERCENT)?.let { actions.run(it, percent.toString()) }
    }
    fun jumpToTab(tab: SpeedDialTab) {
        findByInput(SpeedDialInput.TAB)?.let { actions.run(it, tab.id) }
    }
    fun runSelected() {
        when (phase) {
            Phase.PERCENT -> runJumpToLayer()
            Phase.TAB -> tabList.getOrNull(shownSelection.index)?.let(::jumpToTab)
            Phase.COMMANDS -> SpeedDialModel.selectedActionId(shownSelection, commandList.actions, favourites)?.let(byId::get)?.let(::activate)
        }
    }
    // toggleFav(): the bar is full past ten pins (favourite_full).
    fun toggleFavourite(id: String) {
        val on = id !in snapshot.favourites
        scope.launch {
            if (!actions.setFavourite(id, on)) flash = t("Favorites are full (%s max)", SpeedDialModel.FAV_LIMIT.toString())
        }
    }
    // moveFav(): a pin swaps with its visible neighbour, kept in the stored order.
    fun moveFavourite(id: String, direction: Int) {
        val at = favourites.indexOf(id)
        val target = at + direction
        if (at == -1 || target !in favourites.indices) return
        val stored = snapshot.favourites.toMutableList()
        val a = stored.indexOf(id)
        val b = stored.indexOf(favourites[target])
        if (a == -1 || b == -1) return
        stored[a] = favourites[target]
        stored[b] = id
        actions.reorderFavourites(stored)
        selection = SpeedDialSelection(favourites = true, index = target)
    }
    fun openWiki() {
        if (detail != null && detail.wiki.isNotEmpty()) actions.openWiki(detail) else flash = t("No wiki page for this action")
    }
    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        if (favouriteMenu != null && event.key == Key.Escape) {
            favouriteMenu = null
            return true
        }
        val plain = !event.isAltPressed && !event.isCtrlPressed && !event.isMetaPressed
        when {
            // F1 opens the selected setting's wiki page; one without flashes a hint.
            event.key == Key.F1 -> if (phase == Phase.COMMANDS) openWiki()
            // Tab accepts the inline completion; Shift+Tab keeps moving the focus.
            event.key == Key.Tab && phase == Phase.COMMANDS && completion != null && plain && !event.isShiftPressed -> {
                query += completion.suffix
                selection = SpeedDialSelection()
            }
            // Ctrl+B pins or unpins the highlighted action.
            phase == Phase.COMMANDS && (event.isCtrlPressed || event.isMetaPressed) && !event.isAltPressed && !event.isShiftPressed && event.key == Key.B ->
                SpeedDialModel.selectedActionId(shownSelection, commandList.actions, favourites)?.let(::toggleFavourite)
            // Alt+digit runs that numbered favourite.
            phase == Phase.COMMANDS && event.isAltPressed && !event.isCtrlPressed && !event.isMetaPressed &&
                SpeedDialModel.favIndexForDigit(digitOf(event.key)) in favourites.indices ->
                byId[favourites[SpeedDialModel.favIndexForDigit(digitOf(event.key))]]?.let(::activate)
            event.key == Key.DirectionDown || event.key == Key.DirectionUp ||
                ((event.key == Key.DirectionLeft || event.key == Key.DirectionRight) && shownSelection.favourites) -> {
                // In the percent phase the field owns the caret.
                if (phase == Phase.PERCENT) return false
                val arrow = when (event.key) {
                    Key.DirectionDown -> SpeedDialArrow.DOWN
                    Key.DirectionUp -> SpeedDialArrow.UP
                    Key.DirectionLeft -> SpeedDialArrow.LEFT
                    else -> SpeedDialArrow.RIGHT
                }
                selection = SpeedDialModel.nextSelection(shownSelection, arrow, listSize, if (phase == Phase.COMMANDS) favourites.size else 0)
                keyed++
            }
            event.key == Key.Enter || event.key == Key.NumPadEnter -> runSelected()
            event.key == Key.Escape -> when {
                phase != Phase.COMMANDS -> exitPhase()
                query.isNotEmpty() -> resetPhaseInput()
                else -> onDismiss()
            }
            else -> return false
        }
        return true
    }
    // The list follows the cursor the keys move.
    LaunchedEffect(keyed) {
        if (keyed == 0 || shownSelection.favourites) return@LaunchedEffect
        val headers = if (phase == Phase.COMMANDS) sections.keys.count { it <= shownSelection.index } else 0
        val item = shownSelection.index + headers
        val visible = listState.layoutInfo.visibleItemsInfo
        if (visible.none { it.index == item } || visible.firstOrNull()?.index == item || visible.lastOrNull()?.index == item) listState.animateScrollToItem((item - 1).coerceAtLeast(0))
    }
    // Back leaves a second phase as Esc does.
    BackHandler(enabled = phase != Phase.COMMANDS) { exitPhase() }

    OrcaSheet(onDismissRequest = onDismiss, skipPartiallyExpanded = true) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = MAX_HEIGHT)
                .imePadding()
                .navigationBarsPadding()
                .onPreviewKeyEvent(::onKey),
        ) {
            flash?.let { text ->
                Text(
                    text = text,
                    color = colors.warning,
                    style = OrcaTheme.typography.body12,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(OrcaTheme.shapes.control)
                        .background(colors.warning.copy(alpha = MARK_ALPHA))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            if (phase == Phase.COMMANDS && favourites.isNotEmpty()) {
                // updateFavEyebrow(): the selected favourite's name above the bar.
                if (shownSelection.favourites) {
                    byId[favourites[shownSelection.index]]?.let { action ->
                        Text(action.title, color = colors.textSide, style = OrcaTheme.typography.body11, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
                FavouriteBar(
                    favourites = favourites,
                    byId = byId,
                    selected = shownSelection.index.takeIf { shownSelection.favourites },
                    userMode = userMode,
                    menu = favouriteMenu,
                    label = { action -> t("%s from %s", action.title, SpeedDialModel.prettySource(action.source.ifEmpty { action.group })) },
                    slotLabel = { slot -> t("Favorite %s (%s)", if (slot == "0") "10" else slot, OrcaKeyboardShortcuts.ALT + slot) },
                    onRun = { index, action ->
                        selection = SpeedDialSelection(favourites = true, index = index)
                        activate(action)
                    },
                    onMenu = { index, id ->
                        selection = SpeedDialSelection(favourites = true, index = index)
                        favouriteMenu = id
                    },
                    onDismissMenu = { favouriteMenu = null },
                    menuItems = { id ->
                        val at = favourites.indexOf(id)
                        OrcaMenuItem(t("Move left"), enabled = at > 0, onClick = {
                            favouriteMenu = null
                            moveFavourite(id, -1)
                        })
                        OrcaMenuItem(t("Move right"), enabled = at >= 0 && at < favourites.size - 1, onClick = {
                            favouriteMenu = null
                            moveFavourite(id, 1)
                        })
                        OrcaMenuItem(t("Unpin"), onClick = {
                            favouriteMenu = null
                            toggleFavourite(id)
                        })
                    },
                )
            }
            SearchHead(
                query = query,
                placeholder = when (phase) {
                    Phase.COMMANDS -> t("Search actions")
                    Phase.PERCENT -> t("Go to layer %% (0-100)")
                    Phase.TAB -> t("Go to tab")
                },
                clearLabel = t("Clear"),
                completion = completion?.word,
                numeric = phase == Phase.PERCENT,
                focus = focus,
                onQuery = {
                    query = it
                    selection = SpeedDialSelection()
                },
                onClear = { resetPhaseInput() },
                onComplete = {
                    completion?.let { query += it.suffix }
                    selection = SpeedDialSelection()
                },
                onGo = ::runSelected,
            )
            // The count of what the list holds, while a query filters it, and of the pages.
            val count = when {
                phase == Phase.COMMANDS && typed && listSize > 0 -> t("Matching actions: %s", listSize.toString())
                phase == Phase.TAB && tabList.isNotEmpty() -> if (typed) t("Matching tabs: %s", tabList.size.toString()) else t("Tabs: %s", tabList.size.toString())
                else -> null
            }
            count?.let {
                Text(it, color = colors.textSide, style = OrcaTheme.typography.body11, modifier = Modifier.align(Alignment.End).padding(horizontal = 16.dp, vertical = 2.dp))
            }
            when {
                phase == Phase.PERCENT -> {
                    // renderPercentList(): what Enter will do, or how to use the field; a tap runs a valid one.
                    val percent = SpeedDialModel.layerPercent(query)
                    EmptyMessage(
                        text = if (typed) t("Go to %s%% of the layer range", query.trim()) else t("Enter a layer percentage (0-100)"),
                        onClick = if (percent != null) ::runJumpToLayer else null,
                    )
                }
                listSize == 0 -> EmptyMessage(
                    when {
                        phase == Phase.TAB -> if (typed) t("No tabs match") else t("No tabs")
                        typed -> t("No actions match (Total: %s)", snapshot.actions.size.toString())
                        else -> t("No actions yet")
                    },
                )
                else -> LazyColumn(state = listState, modifier = Modifier.weight(1f, fill = false)) {
                    if (phase == Phase.TAB) {
                        itemsIndexed(tabList, key = { _, tab -> "tab:" + tab.id }) { index, tab ->
                            TabRow(
                                title = SpeedDialModel.tabTitle(tab),
                                hint = SpeedDialModel.tabAliasHint(tab, query),
                                selected = !shownSelection.favourites && shownSelection.index == index,
                                onClick = {
                                    // A double tap's second tap lands on the row the phase put there.
                                    if (phaseEnteredAt > 0 && SystemClock.uptimeMillis() - phaseEnteredAt < PHASE_CLICK_GRACE_MILLIS) return@TabRow
                                    selection = SpeedDialSelection(index = index)
                                    jumpToTab(tab)
                                },
                            )
                        }
                    } else {
                        commandList.actions.forEachIndexed { index, action ->
                            sections[index]?.let { header ->
                                item(key = "section:$index") {
                                    Text(
                                        text = header.uppercase(),
                                        color = colors.textSide,
                                        style = OrcaTheme.typography.head10,
                                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
                                    )
                                }
                            }
                            item(key = "action:$index:${action.id}") {
                                val match = if (typed) commandList.matches[action.id] else null
                                ActionRow(
                                    action = action,
                                    match = match,
                                    selected = !shownSelection.favourites && shownSelection.index == index,
                                    pinned = action.id in snapshot.favourites,
                                    badge = catalog.modeBadge(action, userMode),
                                    // actionLabel(): "Title from Source", which a screen reader reads for the row.
                                    label = t("%s from %s", action.title, SpeedDialModel.prettySource(action.source.ifEmpty { action.group })),
                                    pinLabel = if (action.id in snapshot.favourites) {
                                        t("Unpin from favorites (%s)", OrcaKeyboardShortcuts.CTRL + "B")
                                    } else {
                                        t("Pin to favorites (%s)", OrcaKeyboardShortcuts.CTRL + "B")
                                    },
                                    onClick = {
                                        selection = SpeedDialSelection(index = index)
                                        activate(action)
                                    },
                                    // A long press selects the row, whose description the footer shows.
                                    onLongClick = { selection = SpeedDialSelection(index = index) },
                                    onPin = { toggleFavourite(action.id) },
                                )
                            }
                        }
                    }
                }
            }
            if (SpeedDialModel.hasDetail(detail)) {
                Detail(
                    action = detail!!,
                    expanded = tooltipExpanded,
                    wikiLabel = t("Wiki (F1)"),
                    toggleLabel = if (tooltipExpanded) t("Hide details") else t("Show details"),
                    onWiki = { actions.openWiki(detail) },
                    onToggle = { actions.setTooltipExpanded(!tooltipExpanded) },
                )
            }
        }
    }
}

/** The digit of a digit key, of the row or the keypad (favDigitFromEvent()); null for any other. */
private fun digitOf(key: Key): Int? = when (key) {
    Key.Zero, Key.NumPad0 -> 0
    Key.One, Key.NumPad1 -> 1
    Key.Two, Key.NumPad2 -> 2
    Key.Three, Key.NumPad3 -> 3
    Key.Four, Key.NumPad4 -> 4
    Key.Five, Key.NumPad5 -> 5
    Key.Six, Key.NumPad6 -> 6
    Key.Seven, Key.NumPad7 -> 7
    Key.Eight, Key.NumPad8 -> 8
    Key.Nine, Key.NumPad9 -> 9
    else -> null
}

/** modeBadge(): the mode an action needs above the user's (_u8L_CONTEXT(..., "Settings Mode")), "" when none. */
private fun OrcaCatalog.modeBadge(action: SpeedDialAction, userMode: SettingsMode): String {
    if (!SpeedDialModel.needsModeSwitch(action.mode, userMode)) return ""
    return when (action.mode) {
        SettingsMode.DEVELOP -> translate("Developer", SETTINGS_MODE_CONTEXT)
        SettingsMode.EXPERT -> translate("Expert", SETTINGS_MODE_CONTEXT)
        SettingsMode.ADVANCED -> translate("Advanced", SETTINGS_MODE_CONTEXT)
        SettingsMode.SIMPLE -> ""
    }
}

/** The context of the settings modes' names. */
const val SETTINGS_MODE_CONTEXT = "Settings Mode"

/** The search field with its icon, the inline completion and the clear button. */
@Composable
private fun SearchHead(
    query: String,
    placeholder: String,
    clearLabel: String,
    completion: String?,
    numeric: Boolean,
    focus: FocusRequester,
    onQuery: (String) -> Unit,
    onClear: () -> Unit,
    onComplete: () -> Unit,
    onGo: () -> Unit,
) {
    val colors = OrcaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(DesignR.drawable.orca_search), contentDescription = null, tint = colors.textSide, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        OrcaTextField(
            value = query,
            onValueChange = onQuery,
            hint = placeholder,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text,
                imeAction = ImeAction.Go,
                autoCorrectEnabled = false,
            ),
            keyboardActions = KeyboardActions(onGo = { onGo() }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus)
                .semantics { contentDescription = placeholder },
            trailing = {
                // The ghost of the inline completion, which a tap (or Tab) takes.
                completion?.let { word ->
                    Text(
                        text = word,
                        color = colors.textSide,
                        style = OrcaTheme.typography.body12,
                        maxLines = 1,
                        modifier = Modifier
                            .orcaClickable(role = Role.Button, onClick = onComplete)
                            .padding(horizontal = 6.dp),
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(OrcaTheme.dimensions.parameterControlHeight)
                            .orcaClickable(role = Role.Button, onClickLabel = clearLabel, onClick = onClear)
                            .semantics { contentDescription = clearLabel },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(DesignR.drawable.orca_cross), contentDescription = null, tint = colors.textSide, modifier = Modifier.size(12.dp))
                    }
                }
            },
        )
    }
}

/** The numbered favourites (the pinned quick-bar), each with its slot's badge. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavouriteBar(
    favourites: List<String>,
    byId: Map<String, SpeedDialAction>,
    selected: Int?,
    userMode: SettingsMode,
    menu: String?,
    label: (SpeedDialAction) -> String,
    slotLabel: (String) -> String,
    onRun: (Int, SpeedDialAction) -> Unit,
    onMenu: (Int, String) -> Unit,
    onDismissMenu: () -> Unit,
    menuItems: @Composable (String) -> Unit,
) {
    val colors = OrcaTheme.colors
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(favourites, key = { _, id -> id }) { index, id ->
            val action = byId[id] ?: return@itemsIndexed
            val slot = SpeedDialModel.favSlotForIndex(index)
            val badged = SpeedDialModel.needsModeSwitch(action.mode, userMode)
            Box {
                Box(
                    modifier = Modifier
                        .size(FAV_TILE)
                        .clip(OrcaTheme.shapes.compact)
                        .background(if (selected == index) colors.accentSelected else colors.buttonBackground)
                        .combinedClickable(
                            role = Role.Button,
                            onClick = { onRun(index, action) },
                            onLongClick = { onMenu(index, id) },
                        )
                        .semantics { contentDescription = label(action) + if (slot != null) ", " + slotLabel(slot) else "" },
                    contentAlignment = Alignment.Center,
                ) {
                    TileIcon(action.icon, Modifier.size(22.dp))
                    slot?.let {
                        Text(
                            text = it,
                            color = colors.textSide,
                            style = OrcaTheme.typography.body9,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(colors.textSide.copy(alpha = 0.18f))
                                .padding(horizontal = 3.dp),
                        )
                    }
                    if (badged) {
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(3.dp)
                                .size(5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(colors.warning),
                        )
                    }
                }
                OrcaContextMenu(expanded = menu == id, position = IntOffset.Zero, onDismissRequest = onDismissMenu, iconColumn = false) {
                    menuItems(id)
                }
            }
        }
    }
}

/** An action's row: its tile, its eyebrow over its name, the mode it needs, and its bookmark. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionRow(
    action: SpeedDialAction,
    match: SpeedDialMatch?,
    selected: Boolean,
    pinned: Boolean,
    badge: String,
    label: String,
    pinLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPin: () -> Unit,
) {
    val colors = OrcaTheme.colors
    val eyebrow = SpeedDialModel.actionEyebrow(action)
    val eyebrowRanges = match?.ranges?.get(if (match.useEyebrowGroup) SpeedDialField.GROUP else SpeedDialField.SOURCE)
    val titleRanges = match?.ranges?.get(SpeedDialField.TITLE)
    val breadcrumb = SpeedDialModel.englishBreadcrumb(action, match)
    val hint = SpeedDialModel.englishHint(action, match, titleRanges != null || eyebrowRanges != null)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = OrcaTheme.dimensions.minimumTouchTarget)
            .background(if (selected) colors.accentSelected else Color.Transparent)
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .semantics { contentDescription = label }
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(TILE)
                .clip(OrcaTheme.shapes.control)
                .background(colors.buttonBackground),
            contentAlignment = Alignment.Center,
        ) {
            TileIcon(action.icon, Modifier.size(18.dp))
        }
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
        ) {
            if (eyebrow.isNotEmpty() || breadcrumb != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = marked(eyebrow, eyebrowRanges),
                        color = colors.textSide,
                        style = OrcaTheme.typography.body10,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    breadcrumb?.let { BreadcrumbHint(it) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = marked(action.title, titleRanges),
                    color = colors.text,
                    style = OrcaTheme.typography.body14,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                hint?.let {
                    Text(
                        text = marked(it.text, it.ranges),
                        color = colors.textSide,
                        style = OrcaTheme.typography.body11,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (badge.isNotEmpty()) {
                    Text(
                        text = badge,
                        color = colors.warning,
                        style = OrcaTheme.typography.body10,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.warning.copy(alpha = MARK_ALPHA))
                            .padding(horizontal = 4.dp),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .size(OrcaTheme.dimensions.minimumTouchTarget)
                .orcaClickable(role = Role.Button, onClickLabel = pinLabel, onClick = onPin)
                .semantics { contentDescription = pinLabel },
            contentAlignment = Alignment.Center,
        ) {
            Bookmark(filled = pinned, color = if (pinned) colors.accent else colors.textSide)
        }
    }
}

/** The English breadcrumb a row matched through, beside the translated one. */
@Composable
private fun BreadcrumbHint(hint: SpeedDialHint) {
    Text(
        text = marked(hint.text, hint.ranges),
        color = OrcaTheme.colors.textSide,
        style = OrcaTheme.typography.body10,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A page of "Go to tab...": its title, and the English one it matched through. */
@Composable
private fun TabRow(title: String, hint: SpeedDialHint?, selected: Boolean, onClick: () -> Unit) {
    val colors = OrcaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = OrcaTheme.dimensions.minimumTouchTarget)
            .background(if (selected) colors.accentSelected else Color.Transparent)
            .orcaClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = colors.text, style = OrcaTheme.typography.body14, maxLines = 1, overflow = TextOverflow.Ellipsis)
        hint?.let {
            Text(marked(it.text, it.ranges), color = colors.textSide, style = OrcaTheme.typography.body11, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The list's placeholder (renderEmpty()); with [onClick], a tap does what Enter does. */
@Composable
private fun EmptyMessage(text: String, onClick: (() -> Unit)? = null) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(if (onClick != null) Modifier.orcaClickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (onClick != null) OrcaTheme.colors.accent else OrcaTheme.colors.textSide, style = OrcaTheme.typography.body13)
    }
}

/** renderDetail(): the description while expanded, the wiki link, and the arrow that expands or collapses every description. */
@Composable
private fun Detail(
    action: SpeedDialAction,
    expanded: Boolean,
    wikiLabel: String,
    toggleLabel: String,
    onWiki: () -> Unit,
    onToggle: () -> Unit,
) {
    val colors = OrcaTheme.colors
    val hasDesc = action.desc.isNotEmpty()
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .height(1.dp)
                .background(colors.separator),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (hasDesc && expanded) {
                    Text(action.desc, color = colors.textSide, style = OrcaTheme.typography.body12, maxLines = DESC_LINES, overflow = TextOverflow.Ellipsis)
                }
                // The wiki link belongs to the expanded detail; an action with a wiki alone always shows it.
                if (action.wiki.isNotEmpty() && (!hasDesc || expanded)) {
                    Text(
                        text = wikiLabel,
                        color = colors.accent,
                        style = OrcaTheme.typography.body12,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .heightIn(min = 32.dp)
                            .orcaClickable(role = Role.Button, onClick = onWiki)
                            .padding(vertical = 6.dp),
                    )
                }
            }
            if (hasDesc) {
                Box(
                    modifier = Modifier
                        .size(OrcaTheme.dimensions.minimumTouchTarget)
                        .orcaClickable(role = Role.Button, onClickLabel = toggleLabel, onClick = onToggle)
                        .semantics { contentDescription = toggleLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(DesignR.drawable.orca_drop_down),
                        contentDescription = null,
                        tint = colors.textSide,
                        modifier = Modifier
                            .size(14.dp)
                            .rotate(if (expanded) 180f else 0f),
                    )
                }
            }
        }
    }
}

/** fillTile(): the action's own pictogram, or the placeholder (action_default.svg). */
@Composable
private fun TileIcon(icon: String, modifier: Modifier) {
    val drawable = orcaIcon(icon.ifEmpty { DEFAULT_ICON }) ?: orcaIcon(DEFAULT_ICON) ?: return
    Icon(painterResource(drawable), contentDescription = null, tint = Color.Unspecified, modifier = modifier)
}

/** pinSvg(): a bookmark, outlined when unpinned and filled when saved to favourites. */
@Composable
private fun Bookmark(filled: Boolean, color: Color) {
    Canvas(Modifier.size(16.dp)) {
        val unit = size.minDimension / 24f
        val path = Path().apply {
            moveTo(6f * unit, 3.5f * unit)
            quadraticTo(6f * unit, 2f * unit, 7.5f * unit, 2f * unit)
            lineTo(16.5f * unit, 2f * unit)
            quadraticTo(18f * unit, 2f * unit, 18f * unit, 3.5f * unit)
            lineTo(18f * unit, 21f * unit)
            lineTo(12f * unit, 16.8f * unit)
            lineTo(6f * unit, 21f * unit)
            close()
        }
        if (filled) drawPath(path, color, style = Fill)
        drawPath(path, color, style = Stroke(width = 1.7f * unit, join = StrokeJoin.Round))
    }
}

/** markedText(): the text with the matched ranges marked as the page's <mark> is. */
@Composable
private fun marked(text: String, ranges: List<IntRange>?): AnnotatedString {
    if (ranges.isNullOrEmpty()) return AnnotatedString(text)
    val warning = OrcaTheme.colors.warning
    return buildAnnotatedString {
        append(text)
        for (range in ranges) {
            val start = range.first.coerceIn(0, text.length)
            val end = (range.last + 1).coerceIn(start, text.length)
            if (end > start) addStyle(SpanStyle(color = warning, background = warning.copy(alpha = MARK_ALPHA)), start, end)
        }
    }
}

/** DEFAULT_ICON: the placeholder of an action without a pictogram. */
private const val DEFAULT_ICON = "action_default"

/** flashHint()'s 2.5 seconds. */
private const val FLASH_MILLIS = 2_500L

/** PHASE_CLICK_GRACE_MS */
private const val PHASE_CLICK_GRACE_MILLIS = 500L

/** The page's highlight: --plugin-status-warn-bg over --plugin-status-warn. */
private const val MARK_ALPHA = 0.22f

/** The description's lines before it is cut, so the list keeps its room. */
private const val DESC_LINES = 6

/** The dial's height, about kPopupMaxHeight's rows and a footer, on a touch screen's rows. */
private val MAX_HEIGHT = 640.dp
private val TILE = 32.dp
private val FAV_TILE = 44.dp

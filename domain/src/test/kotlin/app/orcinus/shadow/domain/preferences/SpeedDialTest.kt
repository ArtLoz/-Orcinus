package app.orcinus.shadow.domain.preferences

import app.orcinus.shadow.core.model.SettingsMode
import app.orcinus.shadow.core.model.SpeedDialAction
import app.orcinus.shadow.core.model.SpeedDialArrow
import app.orcinus.shadow.core.model.SpeedDialField
import app.orcinus.shadow.core.model.SpeedDialModel
import app.orcinus.shadow.core.model.SpeedDialSelection
import app.orcinus.shadow.core.model.SpeedDialStats
import app.orcinus.shadow.core.model.SpeedDialTab
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Speed Dial's model, after OrcaSlicer's speeddial.test.js and ActionRegistry's tests. */
class SpeedDialTest {
    private fun action(id: String, title: String, source: String = "OrcaSlicer", group: String = "", mode: SettingsMode = SettingsMode.SIMPLE) =
        SpeedDialAction(id = id, title = title, source = source, group = group, mode = mode)

    private val pool = listOf(
        action("c1", "Layer Height", source = "Quality", group = "Quality : Layers"),
        action("s1", "Go to layer (percent)", group = "Commands"),
        action("c2", "Top Surface Layers", source = "Quality", group = "Quality : Layers"),
    )

    @Test
    fun `search ranks the precise match first and an empty query keeps the pool`() {
        assertEquals(pool, SpeedDialModel.searchActions(pool, "").actions)
        assertTrue(SpeedDialModel.searchActions(pool, "zzz").actions.isEmpty())
        assertEquals("c1", SpeedDialModel.searchActions(pool, "layer").actions.first().id)
        assertEquals("c2", SpeedDialModel.searchActions(pool, "surface").actions.first().id)
    }

    @Test
    fun `the words of a query may match different fields and a phrase outranks them`() {
        val settings = listOf(
            action("inner", "Inner wall", source = "Process : Speed : Acceleration"),
            action("speed", "Speed acceleration inner", source = "Process : Other"),
        )
        val found = SpeedDialModel.searchActions(settings, "speed acceleration inner")
        assertEquals(listOf("speed", "inner"), found.actions.map { it.id })
        assertEquals(listOf(0 until 5), found.matches.getValue("inner").ranges[SpeedDialField.TITLE])
    }

    @Test
    fun `an English alias finds a translated action and a mode keyword appends its settings`() {
        val localized = listOf(
            SpeedDialAction(id = "a", title = "Висота шару", source = "Процес", titleEn = "Layer height"),
            action("b", "Fuzzy skin", source = "Process", mode = SettingsMode.EXPERT),
        )
        assertEquals(listOf("a"), SpeedDialModel.searchActions(localized, "layer").actions.map { it.id })
        assertEquals(listOf("a"), SpeedDialModel.searchActions(localized, "висота").actions.map { it.id })
        assertEquals(listOf("b"), SpeedDialModel.searchActions(localized, "expert").actions.map { it.id })
    }

    @Test
    fun `an empty query lists the recents, then the rest grouped under sorted categories`() {
        val list = SpeedDialModel.commandList(pool, recents = listOf(pool[1]), query = "", other = "Other").actions
        assertEquals(listOf("s1", "c1", "c2"), list.map { it.id })
        val sections = SpeedDialModel.commandSections(list, recentCount = 1, query = "", recent = "Recent", other = "Other")
        assertEquals(mapOf(0 to "Recent", 1 to "Quality : Layers"), sections)
        assertTrue(SpeedDialModel.commandSections(list, 1, "layer", "Recent", "Other").isEmpty())
        // A setting's category is its breadcrumb's first segment.
        assertEquals("Process", SpeedDialModel.actionCategory(action("x", "Wall loops", source = "Process : Strength : Walls"), "Other"))
    }

    @Test
    fun `favourites are capped, refused past ten, reordered without losing the pins left out`() {
        val ten = (1..10).map { "a$it" }
        assertEquals(ten, SpeedDialModel.capFavourites(ten + "a1" + "a11"))
        assertNull(SpeedDialModel.setFavourite(ten, "a11", on = true))
        assertEquals(ten - "a3", SpeedDialModel.setFavourite(ten, "a3", on = false))
        assertEquals(listOf("b", "a", "c"), SpeedDialModel.reorderFavourites(listOf("a", "b", "c"), listOf("b", "a", "zzz")))
        assertEquals(listOf("c1", "s1"), SpeedDialModel.visibleFavourites(listOf("c1", "gone", "s1", "c1"), pool))
    }

    @Test
    fun `the snapshot sorts by frecency, keeps the recents newest first and prunes dead pins`() {
        val now = 10_000_000L
        val stats = mapOf(
            "c2" to SpeedDialStats(count = 3, last = now - 60),
            "s1" to SpeedDialStats(count = 1, last = now - 10),
        )
        val snapshot = SpeedDialModel.snapshot(pool, stats, favourites = listOf("gone", "c1"), recentLimit = 1, now = now)
        assertEquals(listOf("c2", "s1", "c1"), snapshot.actions.map { it.id })
        assertEquals(listOf("s1"), snapshot.recent.map { it.id })
        assertEquals(listOf("c1"), snapshot.favourites)
        assertTrue(snapshot.favouritesPruned)
        assertEquals(mapOf("s1" to SpeedDialStats(2, now)), SpeedDialModel.bumpStats(mapOf("s1" to SpeedDialStats(1, 1)), "s1", now))
    }

    @Test
    fun `digits map to the numbered slots and the arrows move between the bar and the list`() {
        assertEquals(0, SpeedDialModel.favIndexForDigit(1))
        assertEquals(9, SpeedDialModel.favIndexForDigit(0))
        assertEquals(-1, SpeedDialModel.favIndexForDigit(null))
        assertEquals("0", SpeedDialModel.favSlotForIndex(9))
        assertNull(SpeedDialModel.favSlotForIndex(10))
        assertEquals(SpeedDialSelection(favourites = true), SpeedDialModel.nextSelection(SpeedDialSelection(), SpeedDialArrow.UP, 3, 2))
        assertEquals(SpeedDialSelection(index = 2), SpeedDialModel.nextSelection(SpeedDialSelection(), SpeedDialArrow.UP, 3, 0))
        assertEquals(SpeedDialSelection(index = 0), SpeedDialModel.nextSelection(SpeedDialSelection(index = 2), SpeedDialArrow.DOWN, 3, 0))
    }

    @Test
    fun `tabs filter by title, id and English title, an untitled page named by its id`() {
        val tabs = listOf(SpeedDialTab("home", ""), SpeedDialTab("monitor", "Пристрій", "Device"), SpeedDialTab("prepare", "Підготовка"))
        assertEquals("Home", SpeedDialModel.tabTitle(tabs[0]))
        assertEquals(listOf("monitor"), SpeedDialModel.filterTabs(tabs, "device").map { it.id })
        assertEquals("Device", SpeedDialModel.tabAliasHint(tabs[1], "device")?.text)
        assertEquals(listOf("prepare"), SpeedDialModel.filterTabs(tabs, "prep").map { it.id })
    }

    @Test
    fun `completion, layer percentage and the recent count read as the page and AppConfig read them`() {
        assertEquals("Surface", SpeedDialModel.completionFor("top su", pool)?.word)
        assertEquals(50.0, SpeedDialModel.layerPercent(" 50 "))
        assertNull(SpeedDialModel.layerPercent("150"))
        assertEquals(5, SpeedDialModel.recentCount(""))
        assertEquals(10, SpeedDialModel.recentCount("42"))
    }

    @Test
    fun `the stats are written as nlohmann dumps them`() {
        val stats = Json.parseToJsonElement("""{"z":{"last":2,"count":1},"a":{"count":3,"last":4,"extra":true}}""") as JsonObject
        assertEquals("""{"a":{"count":3,"extra":true,"last":4},"z":{"count":1,"last":2}}""", SpeedDialPreferences.dump(stats))
        assertEquals("""["a","b"]""", SpeedDialPreferences.idsJson(listOf("a", "b")))
        assertEquals(listOf("a"), SpeedDialPreferences.stringArray("""["a",1,null]"""))
        assertEquals(SpeedDialStats(3, 4), SpeedDialPreferences.statsOf(stats).getValue("a"))
    }
}

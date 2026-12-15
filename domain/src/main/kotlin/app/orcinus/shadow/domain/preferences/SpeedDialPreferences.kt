package app.orcinus.shadow.domain.preferences

import app.orcinus.shadow.core.model.AppConfigOutcome
import app.orcinus.shadow.core.model.SpeedDialModel
import app.orcinus.shadow.core.model.SpeedDialStats
import app.orcinus.shadow.slicing.api.AppConfigStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** What the Speed Dial keeps in OrcaSlicer.conf: the pins in their order, each action's run history, and the footer's state. */
data class SpeedDialSaved(
    val favourites: List<String> = emptyList(),
    val stats: Map<String, SpeedDialStats> = emptyMap(),
    val tooltipExpanded: Boolean = true,
)

/**
 * The Speed Dial's state in OrcaSlicer.conf, as ActionRegistry.cpp keeps it:
 * the "speed_dial" section's "favourite_actions" (a JSON array of ids),
 * "stats" (a JSON object of {"count", "last"} by id) and "tooltip_expanded"
 * (a JSON boolean), each dumped as nlohmann::json writes it. ActionRegistry
 * is the only one writing them, and each write reads the value again first.
 */
class SpeedDialPreferences(private val store: AppConfigStore) {
    /** seed_state() and snapshot()'s reads: the capped pins, the stats and the footer's state. */
    suspend fun load(): SpeedDialSaved {
        val values = values(listOf(FAVOURITES, STATS, TOOLTIP_EXPANDED)) ?: return SpeedDialSaved()
        return SpeedDialSaved(
            favourites = SpeedDialModel.capFavourites(stringArray(values[FAVOURITES])),
            stats = statsOf(statsObject(values[STATS])),
            tooltipExpanded = (parse(values[TOOLTIP_EXPANDED]) as? JsonPrimitive)?.booleanOrNull ?: true,
        )
    }

    /** set_favourite(): false, and nothing written, when pinning would pass the quick-launch slots. */
    suspend fun setFavourite(id: String, on: Boolean): Boolean {
        val current = stringArray(values(listOf(FAVOURITES))?.get(FAVOURITES))
        val next = SpeedDialModel.setFavourite(current, id, on) ?: return false
        write(FAVOURITES, idsJson(next))
        return true
    }

    /** reorder_favourites(): the bar's new order, keeping the pins the page left out. */
    suspend fun reorderFavourites(ids: List<String>) {
        val current = stringArray(values(listOf(FAVOURITES))?.get(FAVOURITES))
        write(FAVOURITES, idsJson(SpeedDialModel.reorderFavourites(current, ids)))
    }

    /** snapshot(): the pins without a live action are dropped from what is kept. */
    suspend fun saveFavourites(ids: List<String>) = write(FAVOURITES, idsJson(ids))

    /**
     * run()'s write-through: the action's count goes up and its last run is
     * [now] (epoch seconds), the other entries and fields kept as they are.
     */
    suspend fun recordRun(id: String, now: Long) {
        val stats = statsObject(values(listOf(STATS))?.get(STATS))
        val entry = stats[id] as? JsonObject ?: JsonObject(emptyMap())
        val count = (entry["count"] as? JsonPrimitive)?.intOrNull ?: 0
        val updated = JsonObject(entry + mapOf("count" to JsonPrimitive(count + 1), "last" to JsonPrimitive(now)))
        write(STATS, dump(JsonObject(stats + (id to updated))))
    }

    /** set_tooltip_expanded(): the footer's expanded state, for every action. */
    suspend fun setTooltipExpanded(expanded: Boolean) = write(TOOLTIP_EXPANDED, expanded.toString())

    private suspend fun values(keys: List<String>): Map<String, String>? =
        (store.appConfigValues(keys, SECTION) as? AppConfigOutcome.Success)?.values

    // Written whole even when the dial closes meanwhile.
    private suspend fun write(key: String, value: String) {
        withContext(NonCancellable) { store.setAppConfigValue(key, value, SECTION) }
    }

    companion object {
        /** kConfigSection */
        const val SECTION = "speed_dial"
        const val FAVOURITES = "favourite_actions"
        const val STATS = "stats"
        const val TOOLTIP_EXPANDED = "tooltip_expanded"

        /** parse_config_json(): null for a value that is no JSON. */
        private fun parse(value: String?): JsonElement? = value?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() }

        /** read_string_array(): the strings of the array, anything else left out. */
        fun stringArray(value: String?): List<String> =
            (parse(value) as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content }

        /** read_section("stats", object): a corrupt or non-object value reads as an empty object. */
        private fun statsObject(value: String?): JsonObject = parse(value) as? JsonObject ?: JsonObject(emptyMap())

        /** seed_from(): each object entry's "count" and "last", 0 where missing. */
        fun statsOf(stats: JsonObject): Map<String, SpeedDialStats> = stats.mapNotNull { (id, entry) ->
            val fields = entry as? JsonObject ?: return@mapNotNull null
            id to SpeedDialStats(
                count = (fields["count"] as? JsonPrimitive)?.intOrNull ?: 0,
                last = (fields["last"] as? JsonPrimitive)?.longOrNull ?: 0L,
            )
        }.toMap()

        /** nlohmann::json(ids).dump(). */
        fun idsJson(ids: List<String>): String = buildJsonArray { ids.forEach { add(JsonPrimitive(it)) } }.toString()

        /** nlohmann::json::dump() of an object: its keys in std::map's order, no spaces. */
        fun dump(element: JsonElement): String = when (element) {
            is JsonObject -> element.keys.sorted().joinToString(",", "{", "}") { key -> JsonPrimitive(key).toString() + ":" + dump(element.getValue(key)) }
            is JsonArray -> element.joinToString(",", "[", "]") { dump(it) }
            else -> element.toString()
        }
    }
}

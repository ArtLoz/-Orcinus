package app.orcinus.shadow.domain.preferences

import app.orcinus.shadow.core.model.AppConfigOutcome
import app.orcinus.shadow.core.model.ColorBytes
import app.orcinus.shadow.core.model.ColorPickerModel
import app.orcinus.shadow.core.model.ColorPickerOptions
import app.orcinus.shadow.core.model.ColorPickerSaved
import app.orcinus.shadow.core.model.ColorPickerStore
import app.orcinus.shadow.core.model.ColorSelection
import app.orcinus.shadow.core.model.ColorSelectionType
import app.orcinus.shadow.slicing.api.AppConfigStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * ColorPickerDialog's state in OrcaSlicer.conf, as ColorPickerDialog.cpp
 * keeps it: the favorites in the "color_picker" section (its "version" "1"
 * and "favorites", a JSON array of {"colors", "type"}), taken once from the
 * custom colours of the older dialog ("custom_color_list"), and the palette
 * sidebar in "color_picker_ui" ("sidebar_open" "1" or "0", and "palette").
 */
class ColorPickerPreferences(private val store: AppConfigStore) : ColorPickerStore {
    override suspend fun load(): ColorPickerSaved {
        val ui = values(UI_SECTION, listOf(SIDEBAR_OPEN, PALETTE))
        val (favorites, writable) = loadFavorites()
        return ColorPickerSaved(
            favorites = favorites,
            favoritesWritable = writable,
            sidebarOpen = ui?.get(SIDEBAR_OPEN) == "1",
            palette = ui?.get(PALETTE).orEmpty().takeIf(::validPaletteId).orEmpty(),
        )
    }

    /**
     * handle_web_command("update_favorites"): save_color_picker_favorites(),
     * then the favorites as the page gets them back.
     */
    override suspend fun saveFavorites(favorites: List<ColorSelection>): List<ColorSelection>? {
        val section = values(SECTION, listOf(VERSION, FAVORITES)) ?: return null
        if (hasSection(section) && section[VERSION] != "1") return null
        val canonical = ColorPickerFavorites.validate(favorites) ?: return null
        return canonical.takeIf { save(it) }
    }

    /** handle_web_command("update_ui"): a palette id the page could not have sent is not kept. */
    override suspend fun saveUi(sidebarOpen: Boolean, palette: String) {
        if (!validPaletteId(palette)) return
        // Written whole even when the dialog closes meanwhile.
        withContext(NonCancellable) {
            store.setAppConfigValue(SIDEBAR_OPEN, if (sidebarOpen) "1" else "0", UI_SECTION)
            store.setAppConfigValue(PALETTE, palette, UI_SECTION)
        }
    }

    /**
     * load_color_picker_favorites(): the favorites of a section of this
     * version, which a section of another one keeps from being written; with
     * no section yet, the older dialog's custom colours, saved at once (an
     * empty import too, so that clearing them never imports them again).
     */
    private suspend fun loadFavorites(): Pair<List<ColorSelection>, Boolean> {
        val section = values(SECTION, listOf(VERSION, FAVORITES)) ?: return emptyList<ColorSelection>() to false
        if (hasSection(section)) {
            if (section[VERSION] != "1") return emptyList<ColorSelection>() to false
            return ColorPickerFavorites.fromJson(section[FAVORITES].orEmpty()).orEmpty() to true
        }
        val legacy = values(LEGACY_SECTION, LEGACY_KEYS).orEmpty()
        val imported = mutableListOf<ColorSelection>()
        for (value in LEGACY_KEYS.mapNotNull { key -> legacy[key]?.takeIf(String::isNotEmpty) }) {
            val selection = ColorPickerFavorites.legacyColor(value) ?: continue
            if (selection !in imported) imported += selection
            if (imported.size == ColorPickerModel.MAX_STORED_FAVORITES) break
        }
        save(imported)
        return imported to true
    }

    /** The section replaced by this version and the favorites; false when it could not be written. */
    private suspend fun save(favorites: List<ColorSelection>): Boolean = withContext(NonCancellable) {
        store.setAppConfigValue(VERSION, "1", SECTION) is AppConfigOutcome.Success &&
            store.setAppConfigValue(FAVORITES, ColorPickerFavorites.toJson(favorites), SECTION) is AppConfigOutcome.Success
    }

    private suspend fun values(section: String, keys: List<String>): Map<String, String>? =
        (store.appConfigValues(keys, section) as? AppConfigOutcome.Success)?.values

    /** AppConfig::has_section("color_picker"): AppConfig::get() reads an empty value for a key it lacks. */
    private fun hasSection(section: Map<String, String>): Boolean = section.values.any(String::isNotEmpty)

    companion object {
        const val SECTION = "color_picker"
        const val VERSION = "version"
        const val FAVORITES = "favorites"

        /** COLOR_PICKER_UI_SECTION: apart from "color_picker", which saving the favorites replaces whole. */
        const val UI_SECTION = "color_picker_ui"
        const val SIDEBAR_OPEN = "sidebar_open"
        const val PALETTE = "palette"

        /**
         * AppConfig::get_custom_color_from_config()'s section, whose keys
         * save_custom_color_to_config() numbers from 10, one for each of the
         * 16 custom colours of wxColourData.
         */
        const val LEGACY_SECTION = "custom_color_list"
        private val LEGACY_KEYS = (10 until 26).map(Int::toString)

        /** valid_palette_id(): a short lowercase word the page defines (basic, orca, ral, gradient ...). */
        fun validPaletteId(palette: String): Boolean =
            palette.isNotEmpty() && palette.length <= 32 && palette.all { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '-' }
    }
}

/** The favorites' JSON of ColorPickerDialog.cpp. */
object ColorPickerFavorites {
    /**
     * color_favorites_from_json() of a list: at most 24, each a colour or a
     * gradient of up to 7 with alpha, and each once; null when one is none.
     */
    fun validate(values: List<ColorSelection>): List<ColorSelection>? {
        if (values.size > ColorPickerModel.MAX_STORED_FAVORITES) return null
        return values.map { ColorPickerModel.normalize(it, ColorPickerModel.FULL_OPTIONS) ?: return null }.distinct()
    }

    /**
     * nlohmann::json::parse() without exceptions and color_favorites_from_json():
     * null for text that is no JSON, or an array that is no list of favorites.
     */
    fun fromJson(text: String): List<ColorSelection>? {
        val array = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonArray ?: return null
        if (array.size > ColorPickerModel.MAX_STORED_FAVORITES) return null
        return array.map { selectionOf(it as? JsonObject ?: return null) ?: return null }.distinct()
    }

    /** color_selection_to_json() of each, dumped as nlohmann::json does: keys in order, no spaces. */
    fun toJson(favorites: List<ColorSelection>): String = buildJsonArray {
        for (selection in favorites) {
            addJsonObject {
                putJsonArray("colors") { selection.colors.forEach { add(it) } }
                put("type", selection.type.value)
            }
        }
    }.toString()

    /**
     * legacy_color(): a custom colour of the older dialog, "#RRGGBB" or
     * "#RRGGBBAA", or color_to_string()'s "r,g,b,a" read strictly (bytes of
     * digits alone, none above 255).
     */
    fun legacyColor(value: String): ColorSelection? {
        if (value.startsWith("#")) return ColorPickerModel.normalize(ColorSelection.solid(value), LEGACY_OPTIONS)
        val parts = value.split(',')
        if (parts.size != 4) return null
        val bytes = parts.map { part -> if (part.isEmpty() || !part.all { it in '0'..'9' }) return null else part.toIntOrNull()?.takeIf { it <= 255 } ?: return null }
        return ColorSelection.solid(ColorPickerModel.toHex(ColorBytes(bytes[0], bytes[1], bytes[2], bytes[3])))
    }

    /** color_selection_from_json() with every capability: "solid" of one colour, "gradient" of 2 to 7. */
    private fun selectionOf(value: JsonObject): ColorSelection? {
        val type = (value["type"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        val colors = value["colors"] as? JsonArray ?: return null
        val selectionType = when {
            type == ColorSelectionType.SOLID.value && colors.size == 1 -> ColorSelectionType.SOLID
            type == ColorSelectionType.GRADIENT.value && ColorPickerModel.FULL_OPTIONS.supportsGradient(colors.size) -> ColorSelectionType.GRADIENT
            else -> return null
        }
        val hexes = colors.map { (it as? JsonPrimitive)?.takeIf { primitive -> primitive.isString }?.content ?: return null }
        return ColorPickerModel.normalize(ColorSelection(selectionType, hexes), ColorPickerModel.FULL_OPTIONS)
    }

    /** legacy_color()'s options: one colour, which keeps its alpha. */
    private val LEGACY_OPTIONS = ColorPickerOptions(allowGradient = false, allowAlpha = true)
}

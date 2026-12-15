package app.orcinus.shadow.core.model

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/*
 * OrcaSlicer 2.5's colour picker: ColorPickerDialog.cpp/.hpp, which opens it
 * and keeps its favorites, and the page it shows,
 * resources/web/dialog/ColorPickerDialog (colorpicker-model.js for the state
 * below, colorpicker.js for what its controls do with it).
 */

/** COLOR_PICKER_MAX_GRADIENT_COLORS (ColorPickerDialog.hpp), MAX_GRADIENT_COLORS of colorpicker-model.js. */
const val COLOR_PICKER_MAX_GRADIENT_COLORS = 7

/** colorpicker-model.js's NEW_GRADIENT_HUE_SHIFT: the hue step of every colour a gradient gains. */
const val NEW_GRADIENT_HUE_SHIFT = 75.0

/** ColorPickerOptions: what a caller lets the picker choose. */
data class ColorPickerOptions(
    val allowGradient: Boolean = false,
    val allowAlpha: Boolean = false,
    val maxGradientColors: Int = COLOR_PICKER_MAX_GRADIENT_COLORS,
) {
    /** gradient_color_limit() */
    val gradientColorLimit: Int get() = maxGradientColors.coerceIn(2, COLOR_PICKER_MAX_GRADIENT_COLORS)

    /** supports_gradient() */
    fun supportsGradient(count: Int): Boolean = allowGradient && count >= 2 && count <= gradientColorLimit
}

/** The "type" of a selection: one colour, or a gradient of several in order. */
enum class ColorSelectionType(val value: String) {
    SOLID("solid"),
    GRADIENT("gradient"),
    ;

    companion object {
        fun of(value: String): ColorSelectionType? = entries.firstOrNull { it.value == value }
    }
}

/**
 * ColorSelection as the page and the app configuration hold it, {type,
 * colors}: a solid has one colour, a gradient 2 to 7; a normalized one has
 * each as "#RRGGBBAA" in capitals.
 */
data class ColorSelection(val type: ColorSelectionType, val colors: List<String>) {
    companion object {
        fun solid(color: String) = ColorSelection(ColorSelectionType.SOLID, listOf(color))
    }
}

/** A colour of the page as its bytes, colorpicker-model.js's [r, g, b, a]. */
data class ColorBytes(val red: Int, val green: Int, val blue: Int, val alpha: Int = 255) {
    val rgb: List<Int> get() = listOf(red, green, blue)

    fun toColorRgba() = ColorRgba(red / 255f, green / 255f, blue / 255f, alpha / 255f)
}

/** The functions of colorpicker-model.js. */
object ColorPickerModel {
    private val HEX = Regex("^#[0-9a-f]{6}([0-9a-f]{2})?$", RegexOption.IGNORE_CASE)

    /** parseHex(): "#RRGGBB" (opaque) or "#RRGGBBAA"; null for anything else. */
    fun parseHex(hex: String?): ColorBytes? {
        if (hex == null || !HEX.matches(hex)) return null
        fun byte(offset: Int) = hex.substring(offset, offset + 2).toInt(16)
        return ColorBytes(byte(1), byte(3), byte(5), if (hex.length == 7) 255 else byte(7))
    }

    /** toHex(): "#RRGGBBAA" in capitals. */
    fun toHex(color: ColorBytes): String =
        "#" + listOf(color.red, color.green, color.blue, color.alpha).joinToString("") { it.toString(16).padStart(2, '0') }.uppercase()

    /**
     * normalizeSelection(), and color_selection_from_json() with
     * normalize_color_selection() of ColorPickerDialog.cpp, which agree: null
     * for a selection [options] cannot hold, otherwise its colours as
     * "#RRGGBBAA", opaque unless the options allow alpha.
     */
    fun normalize(value: ColorSelection?, options: ColorPickerOptions): ColorSelection? {
        if (value == null) return null
        if (value.type == ColorSelectionType.GRADIENT && !options.allowGradient) return null
        val count = value.colors.size
        if (if (value.type == ColorSelectionType.SOLID) count != 1 else count < 2 || count > options.gradientColorLimit) return null
        val colors = value.colors.map { parseHex(it) ?: return null }
        return ColorSelection(value.type, colors.map { toHex(if (options.allowAlpha) it else it.copy(alpha = 255)) })
    }

    /** rgbToHsl(): hue 0..360, saturation and lightness 0..100. */
    fun rgbToHsl(red: Int, green: Int, blue: Int): List<Double> {
        val r = red / 255.0
        val g = green / 255.0
        val b = blue / 255.0
        val max = max(r, max(g, b))
        val min = min(r, min(g, b))
        val delta = max - min
        var h = 0.0
        var s = 0.0
        val l = (max + min) / 2
        if (delta != 0.0) {
            s = delta / (1 - abs(2 * l - 1))
            h = when (max) {
                r -> ((g - b) / delta + (if (g < b) 6 else 0)) / 6
                g -> ((b - r) / delta + 2) / 6
                else -> ((r - g) / delta + 4) / 6
            }
        }
        return listOf(h * 360, s * 100, l * 100)
    }

    /** hslToRgb(): the bytes, rounded as Math.round(). */
    fun hslToRgb(hue: Double, saturation: Double, lightness: Double): List<Int> {
        val h = ((hue % 360) + 360) % 360 / 60
        val s = saturation / 100
        val l = lightness / 100
        val c = (1 - abs(2 * l - 1)) * s
        val x = c * (1 - abs(h % 2 - 1))
        val m = l - c / 2
        val sector = when (floor(h).toInt()) {
            0 -> listOf(c, x, 0.0)
            1 -> listOf(x, c, 0.0)
            2 -> listOf(0.0, c, x)
            3 -> listOf(0.0, x, c)
            4 -> listOf(x, 0.0, c)
            else -> listOf(c, 0.0, x)
        }
        return sector.map { round((it + m) * 255) }
    }

    fun hslToRgb(hsl: List<Double>): List<Int> = hslToRgb(hsl[0], hsl[1], hsl[2])

    /**
     * contrastColor(): [color] turned [hueShift] degrees round and its
     * lightness moved that far towards the opposite; a grey goes towards
     * white or black instead.
     */
    fun contrastColor(color: ColorBytes, hueShift: Double = 90.0): ColorBytes {
        val degrees = (if (hueShift.isFinite()) hueShift else 90.0).coerceIn(-180.0, 180.0)
        val amount = abs(degrees) / 180
        val (h, s, l) = rgbToHsl(color.red, color.green, color.blue)
        val grey = s < 10
        val target = if (grey) (if (l < 50) 100.0 else 0.0) else 100 - l
        val rgb = hslToRgb(h + degrees, if (grey) 0.0 else s, l + (target - l) * amount)
        return ColorBytes(rgb[0], rgb[1], rgb[2], color.alpha)
    }

    /** normalizeFavorites(): at most 24, each with every capability; those that are none dropped. */
    fun normalizeFavorites(values: List<ColorSelection>): List<ColorSelection> =
        values.take(MAX_STORED_FAVORITES).mapNotNull { normalize(it, FULL_OPTIONS) }

    /**
     * colorpicker.js's displayHsl(): the HSL last shown or set while it still
     * gives [color] (hue 360 and 0 are both red, and a grey has no hue in
     * RGB), the colour's own otherwise.
     */
    fun displayHsl(memory: List<Double>, color: ColorBytes): List<Double> =
        if (hslToRgb(memory) == color.rgb) memory else rgbToHsl(color.red, color.green, color.blue)

    /** Math.round() */
    fun round(value: Double): Int = floor(value + 0.5).toInt()

    /** colorpicker.js's round1(). */
    fun round1(value: Double): Double = (value * 10).roundToLong() / 10.0

    /** What favorites are normalized with: a gradient of up to 7 colours, and alpha. */
    val FULL_OPTIONS = ColorPickerOptions(allowGradient = true, allowAlpha = true)

    /** The favorites the app configuration holds at most (color_favorites_from_json(), normalizeFavorites()). */
    const val MAX_STORED_FAVORITES = 24

    /** colorpicker.js's FAVORITE_SLOTS: the favorites the page shows and keeps when it saves one. */
    const val FAVORITE_SLOTS = 16
}

/**
 * The state of colorpicker-model.js (createState()): what the caller allows,
 * whether a solid colour or a gradient is edited, which of the gradient's
 * colours, and both, as the solid colour stays while a gradient is edited
 * and the other way round. [gradient] is null until a selection gives one or
 * the gradient mode is chosen.
 */
data class ColorPickerState(
    val options: ColorPickerOptions,
    val mode: ColorSelectionType = ColorSelectionType.SOLID,
    val active: Int = 0,
    val solid: ColorBytes = ColorBytes(128, 128, 128),
    val gradient: List<ColorBytes>? = null,
) {
    /** activeColor() */
    val activeColor: ColorBytes get() = if (mode == ColorSelectionType.SOLID) solid else gradient!![active]

    /** applySelection(): null when the selection is none the caller allows. */
    fun applySelection(value: ColorSelection?): ColorPickerState? {
        val selection = ColorPickerModel.normalize(value, options) ?: return null
        val colors = selection.colors.map { ColorPickerModel.parseHex(it)!! }
        return if (selection.type == ColorSelectionType.SOLID) {
            copy(mode = selection.type, solid = colors[0])
        } else {
            // A gradient with fewer colours must not leave the selected one past its end.
            copy(mode = selection.type, gradient = colors, active = min(active, colors.size - 1))
        }
    }

    /** setMode(): a new gradient starts at the solid colour and ends at its contrast colour. */
    fun setMode(mode: ColorSelectionType): ColorPickerState? {
        if (mode == ColorSelectionType.GRADIENT && !options.allowGradient) return null
        val gradient = if (mode == ColorSelectionType.GRADIENT && gradient == null) {
            listOf(solid, ColorPickerModel.contrastColor(solid, NEW_GRADIENT_HUE_SHIFT))
        } else {
            gradient
        }
        return copy(mode = mode, gradient = gradient)
    }

    /** addGradientColor(): after the selected colour, its contrast colour, which is then selected. */
    fun addGradientColor(): ColorPickerState? {
        val colors = gradient
        if (mode != ColorSelectionType.GRADIENT || colors == null || colors.size >= options.gradientColorLimit) return null
        val added = colors.toMutableList().apply { add(active + 1, ColorPickerModel.contrastColor(colors[active], NEW_GRADIENT_HUE_SHIFT)) }
        return copy(gradient = added, active = active + 1)
    }

    /** removeGradientColor(): the selected colour leaves; a gradient keeps two. */
    fun removeGradientColor(): ColorPickerState? {
        val colors = gradient
        if (mode != ColorSelectionType.GRADIENT || colors == null || colors.size <= 2) return null
        val removed = colors.toMutableList().apply { removeAt(active) }
        return copy(gradient = removed, active = min(active, removed.size - 1))
    }

    /** setRgb(): the active colour's red, green and blue, each 0..255; its alpha stays. */
    fun setRgb(rgb: List<Double>): ColorPickerState? {
        if (rgb.size != 3 || rgb.any { !it.isFinite() || it < 0 || it > 255 }) return null
        val color = activeColor
        return withActive(ColorBytes(ColorPickerModel.round(rgb[0]), ColorPickerModel.round(rgb[1]), ColorPickerModel.round(rgb[2]), color.alpha))
    }

    /** setAlphaPercent(): the active colour's opacity, 0..100, where the caller allows alpha. */
    fun setAlphaPercent(value: Double): ColorPickerState? {
        if (!options.allowAlpha || !value.isFinite() || value < 0 || value > 100) return null
        return withActive(activeColor.copy(alpha = ColorPickerModel.round(value * 255 / 100)))
    }

    /** setHex(): "#RRGGBB" keeps the active colour's alpha, "#RRGGBBAA" sets it where alpha is allowed. */
    fun setHex(hex: String): ColorPickerState? {
        var color = ColorPickerModel.parseHex(hex) ?: return null
        if (hex.length == 7) color = color.copy(alpha = activeColor.alpha)
        if (!options.allowAlpha) color = color.copy(alpha = 255)
        return withActive(color)
    }

    /** exportSelection() */
    fun exportSelection(): ColorSelection? {
        val colors = if (mode == ColorSelectionType.SOLID) listOf(solid) else gradient.orEmpty()
        return ColorPickerModel.normalize(ColorSelection(mode, colors.map(ColorPickerModel::toHex)), options)
    }

    private fun withActive(color: ColorBytes): ColorPickerState =
        if (mode == ColorSelectionType.SOLID) {
            copy(solid = color)
        } else {
            copy(gradient = gradient!!.toMutableList().apply { set(active, color) })
        }

    companion object {
        /**
         * createState(): the options of the caller (a gradient's colours
         * limited by maxGradientColors) and the selection it opens with; null
         * when that is none they allow.
         */
        fun create(options: ColorPickerOptions, selection: ColorSelection = ColorSelection.solid("#808080")): ColorPickerState? =
            ColorPickerState(options.copy(maxGradientColors = options.gradientColorLimit)).applySelection(selection)
    }
}

/**
 * The value a filament's colour picker opens with and writes
 * (FilamentColorPickerValue): the colours of filament_multi_colour in order,
 * whether filament_colour_type makes them a gradient, and filament_colour.
 */
data class FilamentColorPickerValue(
    val colors: List<String>,
    val gradient: Boolean = false,
    val primary: String = "",
)

/** The filament helpers of ColorPickerDialog.cpp and PresetComboBoxes.cpp. */
object FilamentColorPicker {
    /** The options the sidebar's and FilamentPickerDialog's picker open with: a gradient, and alpha. */
    val OPTIONS = ColorPickerOptions(allowGradient = true, allowAlpha = true)

    /** filament_color_picker_value() of PresetComboBoxes.cpp: the filament at [index] of the project's presets. */
    fun value(presets: Presets, index: Int): FilamentColorPickerValue {
        val primary = presets.filamentColors.getOrNull(index).orEmpty()
        var colors = presets.filamentMultiColors.getOrNull(index)?.split(WHITESPACE)?.filter(String::isNotEmpty).orEmpty()
        if (colors.isEmpty() && primary.isNotEmpty()) colors = listOf(primary)
        val gradient = colors.size > 1 && presets.filamentColorTypes.getOrNull(index) == "0"
        return FilamentColorPickerValue(colors, gradient, primary)
    }

    /** filament_color_picker_selection(): the value as a selection; null when the picker cannot hold it. */
    fun selection(value: FilamentColorPickerValue): ColorSelection? =
        ColorPickerModel.normalize(
            ColorSelection(if (value.gradient) ColorSelectionType.GRADIENT else ColorSelectionType.SOLID, value.colors),
            ColorPickerModel.FULL_OPTIONS,
        )

    /**
     * filament_color_picker_initial(): the value itself, or else its first
     * colour, or filament_colour, opaque; black when none of them is a colour.
     */
    fun initial(value: FilamentColorPickerValue): ColorSelection {
        selection(value)?.let { return it }
        val primaryOnly = ColorPickerOptions(allowGradient = false, allowAlpha = true)
        value.colors.firstOrNull()?.let { first -> ColorPickerModel.normalize(ColorSelection.solid(first), primaryOnly)?.let { return it } }
        ColorPickerModel.normalize(ColorSelection.solid(value.primary), primaryOnly)?.let { return it }
        return ColorSelection.solid("#000000FF")
    }

    /** filament_color_picker_result(): opaque colours keep their "#RRGGBB" spelling, translucent ones "#RRGGBBAA". */
    fun result(selection: ColorSelection): FilamentColorPickerValue {
        val canonical = requireNotNull(ColorPickerModel.normalize(selection, ColorPickerModel.FULL_OPTIONS)) { "Invalid color selection channels" }
        return FilamentColorPickerValue(
            colors = canonical.colors.map { hex -> if (hex.substring(7, 9) == "FF") hex.substring(0, 7) else hex },
            gradient = canonical.type == ColorSelectionType.GRADIENT,
        )
    }

    /**
     * filament_color_picker_changed(): the picker's OK gave a selection whose
     * bytes differ from the one it opened with; one it could not hold stays
     * as it is otherwise.
     */
    fun changed(initial: ColorSelection, result: ColorSelection?): Boolean =
        result != null && ColorPickerModel.normalize(initial, ColorPickerModel.FULL_OPTIONS) != ColorPickerModel.normalize(result, ColorPickerModel.FULL_OPTIONS)

    private val WHITESPACE = Regex("\\s+")
}

/**
 * The swatch of a filament (get_extruder_color_icons() of wxExtensions.cpp):
 * its colours, and whether they fade from one to the next
 * (create_filament_bitmap()); otherwise one colour fills it, two halve it,
 * three and four split it, and more fade as well.
 */
data class FilamentSwatch(val colors: List<ColorRgba>, val gradient: Boolean = false) {
    companion object {
        /**
         * The swatch of the filament at [index]: from filament_multi_colour and
         * filament_colour_type while they list as many filaments as each other,
         * from filament_colour otherwise; null where neither has the filament.
         */
        fun of(presets: Presets, index: Int): FilamentSwatch? {
            val packs = presets.filamentMultiColors
            val types = presets.filamentColorTypes
            if (packs.isNotEmpty() && types.isNotEmpty() && packs.size == types.size) {
                val pack = packs.getOrNull(index) ?: return null
                // read_color_pack(): split_string() at every space, as std::getline() reads
                // them (no colour of an empty pack, none after a trailing space).
                val colors = if (pack.isEmpty()) emptyList() else pack.split(' ').let { if (it.last().isEmpty()) it.dropLast(1) else it }
                if (colors.size == 1) return parseFilamentColor(colors[0])?.let { FilamentSwatch(listOf(it)) }
                // get_extruder_color_icon(): wxColour of each; the default grey for none.
                val parsed = colors.mapNotNull(::parseFilamentColor).ifEmpty { listOf(parseFilamentColor(DEFAULT_COLOR)!!) }
                return FilamentSwatch(parsed, gradient = types[index] == "0")
            }
            return presets.filamentColors.getOrNull(index)?.let(::parseFilamentColor)?.let { FilamentSwatch(listOf(it)) }
        }

        /** get_extruder_color_icon()'s colour for a filament without colours. */
        private const val DEFAULT_COLOR = "#636363"
    }
}

/**
 * What ColorPickerDialog keeps in the app configuration between its
 * openings: the favorites of its "color_picker" section, whether it may write
 * them, and its palette sidebar ("color_picker_ui"), open or closed and the
 * palette chosen ("" for the first).
 */
data class ColorPickerSaved(
    val favorites: List<ColorSelection> = emptyList(),
    val favoritesWritable: Boolean = false,
    val sidebarOpen: Boolean = false,
    val palette: String = "",
)

/** Where ColorPickerDialog reads and writes [ColorPickerSaved]. */
interface ColorPickerStore {
    /** load_color_picker_favorites() and the sidebar's state, as the dialog opens. */
    suspend fun load(): ColorPickerSaved

    /** The page's update_favorites: the favorites as saved, normalized; null when they were not. */
    suspend fun saveFavorites(favorites: List<ColorSelection>): List<ColorSelection>?

    /** The page's update_ui: the sidebar open or closed and the palette chosen. */
    suspend fun saveUi(sidebarOpen: Boolean, palette: String)
}

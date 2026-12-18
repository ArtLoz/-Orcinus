package app.orcinus.shadow.domain.preferences

import app.orcinus.shadow.core.model.ColorBytes
import app.orcinus.shadow.core.model.ColorPickerModel
import app.orcinus.shadow.core.model.ColorPickerOptions
import app.orcinus.shadow.core.model.ColorPickerState
import app.orcinus.shadow.core.model.ColorSelection
import app.orcinus.shadow.core.model.ColorSelectionType
import app.orcinus.shadow.core.model.FilamentColorPicker
import app.orcinus.shadow.core.model.FilamentColorPickerValue
import app.orcinus.shadow.core.model.FilamentSwatch
import app.orcinus.shadow.core.model.Presets
import app.orcinus.shadow.core.model.ProfileId
import app.orcinus.shadow.core.model.SlicingProfileSelection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The colour model of ColorPickerDialog, after OrcaSlicer's colorpicker.test.js. */
class ColorPickerTest {
    private fun gradient(vararg colors: String) = ColorSelection(ColorSelectionType.GRADIENT, colors.toList())

    @Test
    fun `complete RGB or RGBA hex accepts mixed case and rejects partial input`() {
        assertEquals(ColorBytes(171, 18, 205, 128), ColorPickerModel.parseHex("#Ab12cD80"))
        for (hex in listOf("", "123456", "#123", "#1234567", "#123456789", "#12345Z", "#123456GG", " #123456", null)) {
            assertNull(ColorPickerModel.parseHex(hex), hex)
        }
        assertEquals("#0A0B0CFF", ColorPickerModel.toHex(ColorPickerModel.parseHex("#0a0b0c")!!))
    }

    @Test
    fun `HSL conversion keeps primary channels and hue wraps at 360`() {
        for (rgb in listOf(listOf(255, 0, 0), listOf(0, 255, 0), listOf(0, 0, 255), listOf(128, 128, 128), listOf(37, 129, 240))) {
            assertEquals(rgb, ColorPickerModel.hslToRgb(ColorPickerModel.rgbToHsl(rgb[0], rgb[1], rgb[2])))
        }
        assertEquals(listOf(255, 0, 0), ColorPickerModel.hslToRgb(360.0, 100.0, 50.0))
    }

    @Test
    fun `options without alpha or gradient reject them and make colours opaque`() {
        val state = ColorPickerState.create(ColorPickerOptions(maxGradientColors = 2))!!
        assertNull(state.applySelection(gradient("#FF000080", "#0000FF20")))
        assertNull(state.setMode(ColorSelectionType.GRADIENT))
        assertNull(state.setAlphaPercent(20.0))
        val opaque = ColorPickerState.create(ColorPickerOptions(allowGradient = true, maxGradientColors = 2), gradient("#FF000080", "#0000FF20"))!!
        assertEquals(gradient("#FF0000FF", "#0000FFFF"), opaque.exportSelection())
    }

    @Test
    fun `gradient edits keep order and the untouched alpha`() {
        var state = ColorPickerState.create(ColorPickerOptions(true, true, 2), gradient("#FF000001", "#0000FF80"))!!
        state = state.copy(active = 0).setRgb(listOf(0.0, 255.0, 0.0))!!
        state = state.copy(active = 1).setHex("#112233")!!
        assertEquals(gradient("#00FF0001", "#11223380"), state.exportSelection())
        assertEquals("#11223300", state.setAlphaPercent(0.0)!!.exportSelection()!!.colors[1])
    }

    @Test
    fun `adding a gradient colour turns the selected one 75 degrees and keeps the limits`() {
        var state = ColorPickerState.create(ColorPickerOptions(true, true, 4), gradient("#FF000080", "#0000FFFF"))!!
        assertNull(state.removeGradientColor())
        state = state.addGradientColor()!!
        assertEquals(listOf("#FF000080", "#BFFF0080", "#0000FFFF"), state.exportSelection()!!.colors)
        assertEquals(1, state.active)
        state = state.copy(active = 2).addGradientColor()!!
        assertEquals(3, state.active)
        assertNull(state.addGradientColor())
        val solid = ColorPickerState.create(ColorPickerOptions(true, true, 2), ColorSelection.solid("#FF000080"))!!
        assertEquals(listOf("#FF000080", "#BFFF0080"), solid.setMode(ColorSelectionType.GRADIENT)!!.exportSelection()!!.colors)
    }

    @Test
    fun `a filament keeps RGB spelling for opaque colours and RGBA for translucent ones`() {
        val result = FilamentColorPicker.result(gradient("#FF000080", "#00FF00FF"))
        assertEquals(FilamentColorPickerValue(listOf("#FF000080", "#00FF00"), gradient = true), result)
        val presets = Presets(
            selection = SlicingProfileSelection(ProfileId(""), ProfileId(""), ProfileId("")),
            setupRequired = false,
            printers = emptyList(),
            filaments = emptyList(),
            processes = emptyList(),
            nozzleDiameters = emptyList(),
            nozzleDiameter = "",
            filamentColors = listOf("#112233", "#FF0000"),
            filamentMultiColors = listOf("#112233", "#FF0000 #00FF00"),
            filamentColorTypes = listOf("1", "1"),
        )
        // A Bambu multi-colour filament (two colours, not a gradient) is more than the picker shows.
        val multi = FilamentColorPicker.value(presets, 1)
        assertNull(FilamentColorPicker.selection(multi))
        val initial = FilamentColorPicker.initial(multi)
        assertEquals(ColorSelection.solid("#FF0000FF"), initial)
        assertFalse(FilamentColorPicker.changed(initial, ColorSelection.solid("#ff0000")))
        assertTrue(FilamentColorPicker.changed(initial, ColorSelection.solid("#FF000080")))
        assertEquals(2, FilamentSwatch.of(presets, 1)!!.colors.size)
        assertFalse(FilamentSwatch.of(presets, 1)!!.gradient)
    }

    @Test
    fun `favorites are kept as OrcaSlicer dumps them and read back`() {
        val favorites = listOf(ColorSelection.solid("#ABCDEF80"), gradient("#FFFFFF00", "#00000010"))
        val json = ColorPickerFavorites.toJson(favorites)
        assertEquals("""[{"colors":["#ABCDEF80"],"type":"solid"},{"colors":["#FFFFFF00","#00000010"],"type":"gradient"}]""", json)
        assertEquals(favorites, ColorPickerFavorites.fromJson(json))
        assertNull(ColorPickerFavorites.fromJson("""[{"colors":["#12"],"type":"solid"}]"""))
        assertNull(ColorPickerFavorites.fromJson("not json"))
        assertNull(ColorPickerFavorites.validate(List(25) { ColorSelection.solid("#000000") }))
        assertEquals(ColorSelection.solid("#0102037F"), ColorPickerFavorites.legacyColor("1,2,3,127"))
        assertNull(ColorPickerFavorites.legacyColor("1,2,3,256"))
        assertNull(ColorPickerFavorites.legacyColor("1,2,3"))
        assertNotNull(ColorPickerFavorites.legacyColor("#a0b0c0"))
    }
}

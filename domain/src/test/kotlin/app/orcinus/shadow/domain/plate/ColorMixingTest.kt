package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.ColorDecomposeDialogState
import app.orcinus.shadow.core.model.ColorDecomposeMode
import app.orcinus.shadow.core.model.ColorDecomposeResult
import app.orcinus.shadow.core.model.ColorDecomposition
import app.orcinus.shadow.core.model.DecomposeBaseColor
import app.orcinus.shadow.core.model.DecomposeComponent
import app.orcinus.shadow.core.model.GradientCurve
import app.orcinus.shadow.core.model.GradientPoint
import app.orcinus.shadow.core.model.MixedFilament
import app.orcinus.shadow.core.model.StandardRecipe
import app.orcinus.shadow.core.model.TextureFilamentEntry
import app.orcinus.shadow.core.model.TextureFilamentKind
import app.orcinus.shadow.core.model.TextureImportQuestion
import app.orcinus.shadow.core.model.TextureMapping
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** GradientCurveEditor's curve, ColorDecomposeDialog's rules, and TextureImportDialog's auto-mix and decomposition. */
class ColorMixingTest {
    @Test
    fun `the curve samples as FilamentMixer does and stays in the blend band`() {
        // Two points: PCHIP's tangents are the slope, so the curve is the straight line.
        val line = GradientCurve.of(emptyList(), direction = 0)
        assertEquals(listOf(GradientPoint(0.0, 0.9), GradientPoint(1.0, 0.1)), line)
        assertEquals(0.5, GradientCurve.sample(line, 0.5), 1e-12)
        // A dip: symmetric, monotone on each side, never under its anchor.
        val dip = listOf(GradientPoint(0.0, 0.9), GradientPoint(0.5, 0.1), GradientPoint(1.0, 0.9))
        assertEquals(GradientCurve.sample(dip, 0.25), GradientCurve.sample(dip, 0.75), 1e-12)
        assertEquals(0.1, GradientCurve.sample(dip, 0.5), 1e-12)
        assertTrue((1..99).all { GradientCurve.sample(dip, it / 100.0) in 0.1..0.9 })
        // A bent tangent overrides PCHIP's, the clamp keeps the share in the band.
        val bent = listOf(GradientPoint(0.0, 0.85, tangentOut = 5.0), GradientPoint(1.0, 0.85))
        assertEquals(0.9, GradientCurve.sample(bent, 0.3), 1e-12)
    }

    @Test
    fun `the editor adds, drags, removes and mirrors anchors as GradientCurveEditor does`() {
        val line = GradientCurve.linear(0.9, 0.1)
        val (added, index) = GradientCurve.inserted(line, GradientCurve.segmentAt(line, 0.25), 0.25)!!
        assertEquals(1, index)
        assertEquals(0.7, added[1].y, 1e-12)
        assertNull(GradientCurve.inserted(line, 0, 0.0))
        // An inner anchor stays between its neighbours, an end keeps its height.
        val dragged = GradientCurve.moved(added, 1, 1.5, 0.95)
        assertEquals(1.0 - 1e-4, dragged[1].x, 1e-12)
        assertEquals(0.9, dragged[1].y, 1e-12)
        assertEquals(0.0, GradientCurve.moved(added, 0, 0.4, 0.5)[0].x, 1e-12)
        // The ends cannot be removed.
        assertEquals(added, GradientCurve.removed(added, 0))
        assertEquals(line, GradientCurve.removed(added, 1))
        // The direction mirrors the curve and its bent tangents.
        val mirrored = GradientCurve.reversed(listOf(GradientPoint(0.0, 0.8, tangentOut = 2.0), GradientPoint(1.0, 0.3)))
        assertEquals(0.2, mirrored[0].y, 1e-12)
        assertEquals(-2.0, mirrored[0].tangentOut, 1e-12)
        assertTrue(mirrored[1].tangentIn.isNaN())
        val mix = MixedFilamentEditing.setDirection(MixedFilament(listOf(1, 2), listOf(50, 50), gradient = true, gradientCurve = added), 1)
        assertEquals(mix.gradientCurve, GradientCurve.reversed(added))
    }

    private fun decomposition(types: List<String>, source: Int = -1, preferred: String) = ColorDecomposition(
        target = "#808080",
        colors = types.map { "#FFFFFF" },
        names = types,
        types = types,
        source = source,
        preferredType = preferred,
        results = ColorDecomposeMode.entries.map { mode ->
            ColorDecomposeResult(mode, "#808080", listOf(DecomposeComponent("#FFFFFF", 50), DecomposeComponent("#000000", 50)), newPhysical = 2)
        },
    )

    @Test
    fun `the dialog shows the cards its type has and keeps OK under the filament limit`() {
        // PLA Basic: CMYW and RYBW; the material list wants two other filaments of the type.
        val basic = ColorDecomposeDialogState.opened(decomposition(listOf("PLA Basic", "PLA", "PLA Basic"), source = 0, preferred = "PLA Basic"))
        assertEquals(ColorDecomposeMode.entries, basic.visible)
        assertEquals(ColorDecomposeMode.MATERIAL_LIST, basic.selected)
        val petg = ColorDecomposeDialogState.opened(decomposition(listOf("PETG", "PETG"), source = 0, preferred = "PETG"))
        assertTrue(petg.visible.isEmpty())
        assertFalse(petg.canConfirm(2, 64, 0))
        // A chosen card that hides gives way to the first one shown.
        val standard = basic.select(ColorDecomposeMode.RYBW).copy(decomposition = decomposition(listOf("PLA", "PLA", "PLA"), preferred = "PLA")).shown()
        assertEquals(ColorDecomposeMode.MATERIAL_LIST, standard.selected)
        // The mix and its new base colours must fit.
        assertTrue(basic.canConfirm(61, 64, 2))
        assertTrue(basic.limitExceeded(62, 64, 2))
        assertEquals(listOf("Project Filament List", "PLA Basic", "PLA", "Standard Mode Recommendations", "Bambu PLA Basic"),
            ColorDecomposeDialogState.typeItems(listOf("PLA Basic", "PLA", "PLA Basic 2"), listOf("PLA Basic", "PLA", "PLA Basic")).map { it.label })
    }

    private fun opened(vararg filaments: TextureFilamentEntry) =
        TextureMapping.opened(TextureImportQuestion(filaments.toList(), defaultPreset = "Bambu PLA Basic @BBL A1"))

    @Test
    fun `one-click auto-mix makes the colours mixes of PLA Basic base colours, and its reset takes them back`() {
        val white = TextureFilamentEntry(TextureFilamentKind.EXISTING_PHYSICAL, 0, "#FFFFFF", "Bambu PLA Basic", type = "PLA")
        val mapping = opened(white).computed(listOf("#808080", "#7F7F7F"), autoMerge = true)
        val recipe = StandardRecipe("#7A7A7A", listOf("#0086D6", "#FFFFFF"), listOf(20, 80))
        val mixed = mapping.autoMixed(listOf(recipe, recipe))

        assertTrue(mixed.changed)
        val entries = mixed.mapping.entries
        // The project's white is reused, cyan joins as PLA Basic, and both rows share one mix.
        assertEquals(listOf(TextureFilamentKind.EXISTING_PHYSICAL, TextureFilamentKind.NEW_PHYSICAL, TextureFilamentKind.NEW_MIXED), entries.map { it.kind })
        assertEquals("PLA Basic", entries[1].type)
        assertEquals(listOf(2, 1), entries[2].mixedComponents)
        assertEquals(listOf(20, 80), entries[2].mixedRatios)
        assertEquals(listOf(2, 2), mixed.mapping.matches.map { it.filament })
        // A colour without a recipe stays as it is.
        assertFalse(mapping.autoMixed(listOf(null, null)).changed)
        // reset_auto_mix(): the mixes and the base colours they alone used go.
        val reset = mixed.mapping.autoMixReset(listOf("#808080", "#7F7F7F"), autoMerge = true)
        assertTrue(reset.entries.none { it.kind.mixed })
        assertEquals(mapping.matches.map { it.cluster }, reset.matches.map { it.cluster })
    }

    @Test
    fun `a decomposed colour mixes the project's filaments and official base colours`() {
        val red = TextureFilamentEntry(TextureFilamentKind.EXISTING_PHYSICAL, 0, "#FF0000", "PLA")
        val white = TextureFilamentEntry(TextureFilamentKind.EXISTING_PHYSICAL, 1, "#FFFFFF", "Bambu PLA Basic")
        val mapping = opened(red, white).computed(listOf("#FF8080"), autoMerge = true)
        val result = ColorDecomposeResult(
            ColorDecomposeMode.CMYW,
            "#FF7F7F",
            listOf(DecomposeComponent("#FF0000", 40, filament = 1), DecomposeComponent("#FFFFFF", 60, base = DecomposeBaseColor.WHITE)),
        )
        // White is an official Bambu PLA Basic filament of the project: reused, nothing new.
        assertEquals(0, mapping.decomposeNewPhysical(result, official = listOf(false, true)))
        val decomposed = mapping.decomposed(0, result, official = listOf(false, true))
        val mix = decomposed.entries.last()
        assertEquals(TextureFilamentKind.NEW_MIXED, mix.kind)
        assertEquals(listOf(1, 2), mix.mixedComponents)
        assertEquals("#FF7F7F", mix.color)
        assertEquals(decomposed.entries.lastIndex, decomposed.matches[0].filament)
        // Not official: the base colour joins as a new physical filament.
        assertEquals(1, mapping.decomposeNewPhysical(result, official = listOf(false, false)))
        val added = mapping.decomposed(0, result, official = listOf(false, false))
        assertTrue(added.entries.any { it.kind == TextureFilamentKind.NEW_PHYSICAL && it.color == "#FFFFFF" })
    }
}

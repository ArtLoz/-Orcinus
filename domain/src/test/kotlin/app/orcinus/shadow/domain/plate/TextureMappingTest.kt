package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.TextureFilamentEntry
import app.orcinus.shadow.core.model.TextureFilamentKind
import app.orcinus.shadow.core.model.TextureImportQuestion
import app.orcinus.shadow.core.model.TextureMapping
import app.orcinus.shadow.core.model.deltaE2000
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TextureMappingTest {
    private fun physical(index: Int, color: String) = TextureFilamentEntry(TextureFilamentKind.EXISTING_PHYSICAL, index, color, "PLA $index")

    private fun opened(vararg filaments: TextureFilamentEntry) =
        TextureMapping.opened(TextureImportQuestion(filaments.toList(), defaultPreset = "Bambu PLA Basic @BBL X1C"))

    @Test
    fun `compute_delta_e is CIEDE2000 of the painting's colour and the filament's`() {
        // Worked out with a line-by-line copy of ColorUtils.cpp's ciede2000().
        assertEquals(0.0, deltaE2000("#336699", "#336699"), 1e-12)
        assertEquals(1.2285767053983987, deltaE2000("#FF0000", "#FA0A0A"), 1e-9)
        assertEquals(50.88308791645342, deltaE2000("#0000FF", "#FF0000"), 1e-9)
        assertEquals(9.375844836450968, deltaE2000("#12C85A", "#1EB478"), 1e-9)
        assertEquals(29.138071701973402, deltaE2000("#808080", "#C8321E"), 1e-9)
    }

    @Test
    fun `auto-merge maps a near colour to the project's filament and adds one for a far colour`() {
        val mapping = opened(physical(0, "#ff0000")).computed(listOf("#0000FF", "#FA0A0A"), autoMerge = true)

        assertEquals(2, mapping.entries.size)
        val added = mapping.entries[1]
        assertEquals(TextureFilamentKind.NEW_PHYSICAL, added.kind)
        assertEquals("#0000FF", added.color)
        assertEquals("Bambu PLA Basic @BBL X1C", added.presetName)
        // Shown by filament: the red colour (cluster 1) first.
        assertEquals(listOf(1, 0), mapping.matches.map { it.cluster })
        assertEquals(listOf(0, 1), mapping.matches.map { it.filament })
        assertTrue(mapping.valid)
        assertEquals(listOf(1, 0), mapping.clusterFilaments(2))
    }

    @Test
    fun `without auto-merge every colour gets a filament of its own`() {
        val mapping = opened(physical(0, "#FF0000")).computed(listOf("#FF0000", "#00FF00"), autoMerge = false)

        assertEquals(3, mapping.entries.size)
        assertEquals(listOf(1, 2), mapping.matches.map { it.filament })
        // Toggling it back merges the red one again and drops its filament.
        val merged = mapping.autoMerged(listOf("#FF0000", "#00FF00"), autoMerge = true)
        assertEquals(2, merged.entries.size)
        assertEquals(listOf(0, 1), merged.matches.sortedBy { it.cluster }.map { it.filament })
    }

    @Test
    fun `new physical filaments go before the project's mixed ones`() {
        val mixed = TextureFilamentEntry(TextureFilamentKind.EXISTING_MIXED, 2, "#7F007F", mixedComponents = listOf(1, 2), mixedRatios = listOf(50, 50))
        val mapping = opened(physical(0, "#FF0000"), physical(1, "#0000FF"), mixed)
            .computed(listOf("#7F007F", "#00FF00"), autoMerge = true)

        assertEquals(listOf(1, 2, 3, 4), mapping.displayNumbers().let { numbers -> listOf(numbers[0], numbers[1], numbers[3], numbers[2]) })
        // The mix stays mapped, its slot one up after the new physical filament.
        assertEquals(listOf(0, 1, 3, 2), mapping.finalIndices())
        assertEquals(listOf(3, 2), mapping.clusterFilaments(2))
    }

    @Test
    fun `a colour past the filament limit takes the nearest filament`() {
        val full = (0 until TextureMapping.MAX_FILAMENTS).map { physical(it, "#%02X0000".format(it * 8)) }
        val mapping = opened(*full.toTypedArray()).computed(listOf("#00FF00"), autoMerge = false)

        assertTrue(mapping.filamentsDropped)
        assertEquals(TextureMapping.MAX_FILAMENTS, mapping.entries.size)
        assertTrue(mapping.matches.single().filament in 0 until TextureMapping.MAX_FILAMENTS)
        assertFalse(mapping.canAddFilament)
    }

    @Test
    fun `a material added and then replaced is dropped on confirm`() {
        val computed = opened(physical(0, "#FF0000")).computed(listOf("#FF0000"), autoMerge = true)
        val added = computed.addMaterial(0, "#00ff00")
        assertEquals(2, added.entries.size)
        assertEquals(1, added.matches.single().filament)

        val back = added.select(0, 0).confirmed()
        assertEquals(1, back.entries.size)
        assertEquals(0, back.matches.single().filament)
    }
}

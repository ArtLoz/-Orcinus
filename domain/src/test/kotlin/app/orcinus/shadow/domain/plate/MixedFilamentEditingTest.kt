package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.GradientPoint
import app.orcinus.shadow.core.model.MixedFilament
import app.orcinus.shadow.core.model.MixedFilamentRecommendation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MixedFilamentEditingTest {
    private val two = MixedFilament(components = listOf(1, 2), ratios = listOf(50, 50))

    @Test
    fun `a third material takes the first filament left, and the ratios become even`() {
        val three = MixedFilamentEditing.addMaterial(two, physical = 3)!!
        assertEquals(listOf(1, 2, 3), three.components)
        assertEquals(listOf(33, 33, 34), three.ratios)
        assertNull(MixedFilamentEditing.addMaterial(three, physical = 4))
        assertNull(MixedFilamentEditing.addMaterial(two, physical = 2))
        assertEquals(two, MixedFilamentEditing.removeMaterial(three))
    }

    @Test
    fun `ratios keep each component at ten percent and sum to a hundred`() {
        assertEquals(listOf(10, 90), MixedFilamentEditing.setRatio(two, 3).ratios)
        val three = MixedFilament(listOf(1, 2, 3), listOf(33, 33, 34))
        // apply_dragged_triangle_ratio(): 5 is raised to 10, then the largest gives until the sum is 100.
        assertEquals(listOf(10, 45, 45), MixedFilamentEditing.setTriangle(three, 5, 50, 50).ratios)
        assertEquals(listOf(34, 33, 33), MixedFilamentEditing.setTriangle(three, 33, 33, 33).ratios)
    }

    @Test
    fun `a row offers the filaments the others have not taken, dimming other types`() {
        val types = listOf("PLA", "PLA", "PETG")
        assertEquals(
            listOf(MixedFilamentEditing.Choice(1, false), MixedFilamentEditing.Choice(3, true)),
            MixedFilamentEditing.choices(two, 0, types),
        )
        val unset = MixedFilament(listOf(1, 0), listOf(50, 50))
        assertEquals(listOf(0, 2, 3), MixedFilamentEditing.choices(unset, 1, types).map { it.filament })
    }

    @Test
    fun `turning the gradient mirrors its curve, and turning it off drops the per-part gradient`() {
        val curve = MixedFilament(
            components = listOf(1, 2),
            ratios = listOf(50, 50),
            gradient = true,
            perPartGradient = true,
            gradientCurve = listOf(GradientPoint(0.0, 0.9), GradientPoint(1.0, 0.2, tangentIn = 0.5)),
        )
        val turned = MixedFilamentEditing.setDirection(curve, 1)
        assertEquals(1, turned.gradientDirection)
        assertEquals(listOf(0.1, 0.8), turned.gradientCurve.map { Math.round(it.y * 10) / 10.0 })
        assertEquals(-0.5, turned.gradientCurve[1].tangentIn)
        assertEquals(false, MixedFilamentEditing.setGradient(curve, false).perPartGradient)
        val recommended = MixedFilamentEditing.recommend(curve, MixedFilamentRecommendation(listOf(2, 3, 1), listOf(25, 25, 50), "#000000", ""))
        assertEquals(listOf(2, 3, 1), recommended.components)
        assertEquals(listOf(25, 25, 50), recommended.ratios)
    }
}

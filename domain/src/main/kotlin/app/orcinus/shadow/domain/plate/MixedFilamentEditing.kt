package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.GradientCurve
import app.orcinus.shadow.core.model.GradientPoint
import app.orcinus.shadow.core.model.MixedFilament
import app.orcinus.shadow.core.model.MixedFilamentRecommendation

/**
 * What OrcaSlicer 2.5's MixedFilamentDialog does to the mix as it is edited:
 * the components a row can take, two or three of them, their ratios of at least
 * [MIN_COMPONENT_RATIO] percent, the gradient, and a recommendation taken. The
 * dialog of the app draws this; the engine previews and stores the result.
 */
object MixedFilamentEditing {
    /** MAX_COMPONENTS of MixedFilamentDialog.cpp */
    const val MAX_COMPONENTS = 3

    /** MIN_COMPONENT_RATIO of MixedFilamentDialog.cpp */
    const val MIN_COMPONENT_RATIO = 10

    /** The dialog opened to add a mix: the first two filaments, half each. */
    fun initial(physical: Int) = MixedFilament(components = listOf(1, if (physical >= 2) 2 else 1), ratios = listOf(50, 50))

    /** The dialog opened on a mix: fewer than two components start as the first two, half each. */
    fun forEditing(mix: MixedFilament): MixedFilament =
        if (mix.components.size < 2) mix.copy(components = listOf(1, 2), ratios = listOf(50, 50)) else mix

    /**
     * A filament a component's row offers (rebuild_all_combos()): [filament]
     * from 1, dimmed when its type is not one the other components have.
     */
    data class Choice(val filament: Int, val dimmed: Boolean)

    /**
     * rebuild_all_combos(): the filaments the row of component [index] offers,
     * every one the other components have not taken, after "-- Select --"
     * (filament 0) while the row has none.
     */
    fun choices(mix: MixedFilament, index: Int, types: List<String>): List<Choice> {
        val others = mix.components.filterIndexed { k, _ -> k != index }
        val otherTypes = others.mapNotNull { types.getOrNull(it - 1) }.toSet()
        val offered = types.indices.map { it + 1 }.filter { it !in others }.map { filament ->
            val type = types.getOrElse(filament - 1) { "PLA" }
            Choice(filament, dimmed = otherTypes.isNotEmpty() && type !in otherTypes)
        }
        return if (mix.components.getOrElse(index) { 0 } == 0) listOf(Choice(0, dimmed = false)) + offered else offered
    }

    /** on_filament_changed(): the row of component [index] took [filament]. */
    fun select(mix: MixedFilament, index: Int, filament: Int): MixedFilament =
        mix.copy(components = mix.components.mapIndexed { k, component -> if (k == index) filament else component })

    /**
     * on_add_material(): the first filament no component has joins, and the
     * ratios become even, the rest on the last; null when none is left or the
     * mix has as many components as it can.
     */
    fun addMaterial(mix: MixedFilament, physical: Int): MixedFilament? {
        val n = mix.components.size
        if (n >= MAX_COMPONENTS) return null
        val added = (1..physical).firstOrNull { it !in mix.components } ?: return null
        val each = 100 / (n + 1)
        return withoutThreeColorGradient(mix.copy(components = mix.components + added, ratios = List(n) { each } + (100 - each * n)))
    }

    /** update_component_count_ui(): a mix of three colours has no gradient. */
    private fun withoutThreeColorGradient(mix: MixedFilament): MixedFilament =
        if (mix.components.size >= 3) mix.copy(gradient = false, perPartGradient = false) else mix

    /** on_remove_material(): back to the first two components, half each. */
    fun removeMaterial(mix: MixedFilament): MixedFilament =
        if (mix.components.size <= 2) mix else mix.copy(components = mix.components.take(2), ratios = listOf(50, 50))

    /** on_ratio_changed(): the slider of two components gives the first [ratioA] percent. */
    fun setRatio(mix: MixedFilament, ratioA: Int): MixedFilament {
        if (mix.ratios.size < 2) return mix
        val first = ratioA.coerceIn(MIN_COMPONENT_RATIO, 100 - MIN_COMPONENT_RATIO)
        return mix.copy(ratios = listOf(first, 100 - first) + mix.ratios.drop(2))
    }

    /**
     * apply_dragged_triangle_ratio(): the triangle of three components gives
     * them [r0], [r1] and [r2]; each keeps at least the minimum, and the sum is
     * brought to 100 by the largest giving and the smallest taking.
     */
    fun setTriangle(mix: MixedFilament, r0: Int, r1: Int, r2: Int): MixedFilament {
        if (mix.ratios.size < 3) return mix
        val ratios = intArrayOf(r0, r1, r2).map { it.coerceIn(MIN_COMPONENT_RATIO, 100) }.toIntArray()
        var sum = ratios.sum()
        while (sum > 100) {
            var idx = 0
            for (i in 1 until 3) if (ratios[i] > ratios[idx]) idx = i
            if (ratios[idx] <= MIN_COMPONENT_RATIO) break
            ratios[idx]--
            sum--
        }
        while (sum < 100) {
            var idx = 0
            for (i in 1 until 3) if (ratios[i] < ratios[idx]) idx = i
            ratios[idx]++
            sum++
        }
        return mix.copy(ratios = ratios.toList())
    }

    /** on_gradient_toggled(): a gradient turned off takes the per-part gradient with it. */
    fun setGradient(mix: MixedFilament, on: Boolean): MixedFilament =
        mix.copy(gradient = on, perPartGradient = on && mix.perPartGradient)

    /** on_per_part_gradient_toggled() */
    fun setPerPartGradient(mix: MixedFilament, on: Boolean): MixedFilament = mix.copy(perPartGradient = on)

    /**
     * on_gradient_direction_changed(): a custom curve is mirrored around the
     * middle (GradientCurveEditor::reverse()), so its shape survives the turn;
     * the tangents of a bent segment change sign with it.
     */
    fun setDirection(mix: MixedFilament, direction: Int): MixedFilament {
        if (direction == mix.gradientDirection) return mix
        return mix.copy(gradientDirection = direction, gradientCurve = GradientCurve.reversed(mix.gradientCurve))
    }

    /** on_gradient_curve_changed(): the curve editor's points become the mix's curve. */
    fun setCurve(mix: MixedFilament, points: List<GradientPoint>): MixedFilament = mix.copy(gradientCurve = points)

    /** on_recommendation_clicked() and on_recommendation_clicked_triple(): the recommended blend replaces the components and ratios. */
    fun recommend(mix: MixedFilament, recommendation: MixedFilamentRecommendation): MixedFilament =
        withoutThreeColorGradient(mix.copy(components = recommendation.components, ratios = recommendation.ratios))
}

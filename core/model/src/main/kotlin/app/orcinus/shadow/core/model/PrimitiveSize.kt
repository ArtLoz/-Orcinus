package app.orcinus.shadow.core.model

import java.math.BigDecimal
import java.math.MathContext

/** PrimitiveSizeDialog::Field: a dimension the dialog asks for, by its label (a msgid) and its value in millimetres. */
data class PrimitiveSizeField(val label: String, val value: Double)

/**
 * primitive_size_fields() of GUI_ObjectList.cpp: the dimensions the size
 * dialog asks for of a [shape], filled with its default size; [side] is
 * get_size_proportional_to_max_bed_size(0.1). None for a shape sized another
 * way (a slab).
 */
fun primitiveSizeFields(shape: String, side: Double): List<PrimitiveSizeField> = when (shape) {
    "Cube" -> listOf(PrimitiveSizeField("X", side), PrimitiveSizeField("Y", side), PrimitiveSizeField("Z", side))
    "Cylinder", "Cone" -> listOf(PrimitiveSizeField("Diameter", side), PrimitiveSizeField("Height", side))
    "Sphere" -> listOf(PrimitiveSizeField("Diameter", side))
    "Disc" -> listOf(PrimitiveSizeField("Diameter", side), PrimitiveSizeField("Height", 0.2))
    "Torus" -> listOf(PrimitiveSizeField("Inner diameter", 0.75 * side), PrimitiveSizeField("Tube diameter", 0.25 * side))
    else -> emptyList()
}

/**
 * apply_saved_primitive_size(): the size the user saved for the shape, kept as
 * numbers apart by spaces, in place of the defaults; the defaults stay when
 * it does not give as many positive numbers.
 */
fun List<PrimitiveSizeField>.withSavedSize(saved: String): List<PrimitiveSizeField> {
    val tokens = saved.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
    if (tokens.size != size) return this
    val values = tokens.map { token -> token.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: return this }
    return mapIndexed { index, field -> field.copy(value = values[index]) }
}

/** The size as OrcaSlicer.conf keeps it: float_to_string_decimal_point() of each value, apart by spaces. */
fun primitiveSizeText(values: List<Double>): String =
    values.joinToString(" ") { BigDecimal(it).round(MathContext(6)).stripTrailingZeros().toPlainString() }

/** GLCanvas3D::get_size_proportional_to_max_bed_size(0.1): a tenth of the larger side of the bed. */
fun PlateState.primitiveSide(): Double {
    val area = plate?.geometry?.printableArea.orEmpty()
    if (area.isEmpty()) return 0.0
    return 0.1 * maxOf(area.maxOf(Point2::x) - area.minOf(Point2::x), area.maxOf(Point2::y) - area.minOf(Point2::y))
}

/** The size dialog open on a [shape] (its title, a msgid) with its [fields]. */
data class PrimitiveSizeQuestion(val shape: String, val fields: List<PrimitiveSizeField>)

/** OK of the size dialog: the [values], "Save these settings as default" and "Don't show again". */
data class PrimitiveSizeAnswer(val values: List<Double>, val saveAsDefault: Boolean, val dontShowAgain: Boolean)

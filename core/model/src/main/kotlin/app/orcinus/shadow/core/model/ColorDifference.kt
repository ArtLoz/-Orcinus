package app.orcinus.shadow.core.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * compute_delta_e() of libslic3r's TexturePainting.cpp: the CIEDE2000
 * difference of the colour [rgb] of a painting and the filament colour
 * [filament], both "#RRGGBB". The filament's colour goes through the floats
 * of parse_color_string() as the desktop app's does, and
 * calc_rgb_color_difference_by_ciede2000() of TextureToColor/ColorUtils.cpp
 * compares them, carried over unchanged.
 */
fun deltaE2000(rgb: String, filament: String): Double {
    val first = parseRgb(rgb)
    val second = parseRgb(filament).map { ((it / 255f) * 255.0f).toInt() }
    return ciede2000(rgbToLab(first), rgbToLab(second))
}

private fun parseRgb(color: String): List<Int> {
    // parse_color_string(): white unless "#RRGGBB".
    if (color.length < 7 || color[0] != '#') return listOf(255, 255, 255)
    val value = color.substring(1, 7).toLongOrNull(16) ?: return listOf(255, 255, 255)
    return listOf(((value shr 16) and 0xFF).toInt(), ((value shr 8) and 0xFF).toInt(), (value and 0xFF).toInt())
}

/** convert_rgb_to_xyz() and convert_xyz_to_lab() with the D65 white point. */
private fun rgbToLab(rgb: List<Int>): DoubleArray {
    fun gammaCorrect(component: Int): Double {
        val v = component / 255.0
        return if (v > 0.04045) ((v + 0.055) / 1.055).pow(2.4) else v / 12.92
    }
    val r = gammaCorrect(rgb[0])
    val g = gammaCorrect(rgb[1])
    val b = gammaCorrect(rgb[2])
    val x = r * 0.4124564 + g * 0.3575761 + b * 0.1804375
    val y = r * 0.2126729 + g * 0.7151522 + b * 0.0721750
    val z = r * 0.0193339 + g * 0.1191920 + b * 0.9503041
    fun f(t: Double): Double {
        val delta = 6.0 / 29.0
        return if (t > delta * delta * delta) cbrt(t) else t / (3.0 * delta * delta) + 4.0 / 29.0
    }
    val fx = f(x / 0.95047)
    val fy = f(y / 1.0)
    val fz = f(z / 1.08883)
    return doubleArrayOf(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz))
}

/** ciede2000() of ColorUtils.cpp. */
internal fun ciede2000(lab1: DoubleArray, lab2: DoubleArray): Double {
    val l1 = lab1[0]
    val a1 = lab1[1]
    val b1 = lab1[2]
    val l2 = lab2[0]
    val a2 = lab2[1]
    val b2 = lab2[2]

    val c1 = sqrt(a1 * a1 + b1 * b1)
    val c2 = sqrt(a2 * a2 + b2 * b2)
    val cAvg = (c1 + c2) / 2.0

    val c7 = cAvg * cAvg * cAvg * cAvg * cAvg * cAvg * cAvg
    val g = 0.5 * (1.0 - sqrt(c7 / (c7 + 6103515625.0)))

    val a1Prime = (1.0 + g) * a1
    val a2Prime = (1.0 + g) * a2

    val c1Prime = sqrt(a1Prime * a1Prime + b1 * b1)
    val c2Prime = sqrt(a2Prime * a2Prime + b2 * b2)
    val cPrimeAvg = (c1Prime + c2Prime) / 2.0

    var h1Prime = atan2(b1, a1Prime)
    var h2Prime = atan2(b2, a2Prime)
    if (h1Prime < 0) h1Prime += 2 * PI
    if (h2Prime < 0) h2Prime += 2 * PI

    val dhPrime = when {
        abs(h1Prime - h2Prime) <= PI -> h2Prime - h1Prime
        h2Prime <= h1Prime -> h2Prime - h1Prime + 2 * PI
        else -> h2Prime - h1Prime - 2 * PI
    }

    val dHPrime = 2.0 * sqrt(c1Prime * c2Prime) * sin(dhPrime / 2.0)
    val dLPrime = l2 - l1
    val dCPrime = c2Prime - c1Prime

    val hPrimeAvg = if (abs(h1Prime - h2Prime) > PI) (h1Prime + h2Prime + 2 * PI) / 2.0 else (h1Prime + h2Prime) / 2.0

    val t = 1.0 - 0.17 * cos(hPrimeAvg - PI / 6.0) + 0.24 * cos(2.0 * hPrimeAvg) + 0.32 * cos(3.0 * hPrimeAvg + PI / 30.0) -
        0.20 * cos(4.0 * hPrimeAvg - 3.0 * PI / 6.0)

    val hPrimeAvgDeg = hPrimeAvg * 180.0 / PI
    val cPrimeAvg7 = cPrimeAvg.pow(7)
    val r = -2.0 * sqrt(cPrimeAvg7 / (cPrimeAvg7 + 6103515625.0)) * sin((60.0 * PI / 180.0) * exp(-((hPrimeAvgDeg - 275.0) / 25.0).pow(2)))

    val lPrimeAvg = (l1 + l2) / 2.0
    val sl = 1.0 + 0.015 * (lPrimeAvg - 50.0).pow(2) / sqrt(20 + (lPrimeAvg - 50.0).pow(2))
    val sc = 1.0 + 0.045 * cPrimeAvg
    val sh = 1.0 + 0.015 * cPrimeAvg * t

    return sqrt((dLPrime / sl).pow(2) + (dCPrime / sc).pow(2) + (dHPrime / sh).pow(2) + r * (dCPrime / sc) * (dHPrime / sh))
}

package com.nivy.design.system.colors

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.withSign

/**
 * A color's sRGB channels, 0 to 1, unrounded and in doubles: outside 0 to 1 where it's out of
 * sRGB's gamut. What [OkLab] converts from and to, here rather than through Compose's color spaces,
 * which keep a color in bytes or half floats, so that shades worked out in it are exact and the
 * same in tests as in the app.
 */
internal data class Srgb(val red: Double, val green: Double, val blue: Double)

/**
 * A color in OkLab, Björn Ottosson's: its perceived lightness [l], 0 to 1, and its hue and chroma
 * as the [a] (green to red) and [b] (blue to yellow) axes.
 */
internal data class OkLab(val l: Double, val a: Double, val b: Double)

/** This color's channels, as stored. */
internal fun Color.toSrgb(): Srgb = Srgb(red.toChannel(), green.toChannel(), blue.toChannel())

/** This color in sRGB's gamut, each channel rounded to the nearest of its steps. */
internal fun Srgb.toColor(): Color = Color(red.toStep(), green.toStep(), blue.toStep())

/** This color with each channel brought into 0 to 1. */
internal fun Srgb.clamped(): Srgb = Srgb(red.coerceIn(0.0, 1.0), green.coerceIn(0.0, 1.0), blue.coerceIn(0.0, 1.0))

/** Whether sRGB holds this color, give or take a millionth a channel. */
internal fun Srgb.inGamut(): Boolean = listOf(red, green, blue).all { it in -GamutSlack..1 + GamutSlack }

/** Its relative luminance, as WCAG measures it: 0 for black, 1 for white. */
internal fun Srgb.luminance(): Double =
    RedLuminance * red.toLinear() + GreenLuminance * green.toLinear() + BlueLuminance * blue.toLinear()

/** This color in [OkLab]. */
internal fun Srgb.toOkLab(): OkLab {
    val (long, medium, short) = LinearToCones.times(red.toLinear(), green.toLinear(), blue.toLinear())
        .map { abs(it).pow(1 / Cube).withSign(it) }
    val (l, a, b) = ConesToOkLab.times(long, medium, short)
    return OkLab(l, a, b)
}

/** This color in [Srgb], outside 0 to 1 where sRGB doesn't hold it. */
internal fun OkLab.toSrgb(): Srgb {
    val (long, medium, short) = OkLabToCones.times(l, a, b).map { it.pow(Cube) }
    val (red, green, blue) = ConesToLinear.times(long, medium, short).map { it.toEncoded() }
    return Srgb(red, green, blue)
}

// sRGB's transfer function, from a stored channel to linear light.
private fun Double.toLinear(): Double =
    if (this <= StoredKnee) this / KneeSlope else ((this + CurveOffset) / CurveScale).pow(CurveGamma)

// And back, mirrored below 0 for a channel out of gamut.
private fun Double.toEncoded(): Double = when {
    this < 0 -> -(-this).toEncoded()
    this <= LinearKnee -> KneeSlope * this
    else -> CurveScale * pow(1 / CurveGamma) - CurveOffset
}

// A channel as stored, one of its steps, which Compose keeps as a float.
private fun Float.toChannel(): Double = round(this * TopStep) / TopStep

// A channel, 0 to 1, as the nearest of its steps: half a step to the even one.
private fun Double.toStep(): Int = round(coerceIn(0.0, 1.0) * TopStep).toInt()

// A 3 by 3 matrix, row by row.
private typealias Matrix = List<Triple<Double, Double, Double>>

// This matrix times the column (x, y, z).
private fun Matrix.times(x: Double, y: Double, z: Double): List<Double> = map { (a, b, c) -> a * x + b * y + c * z }

// Björn Ottosson's: linear sRGB to the cones' responses, long, medium and short, their cube roots
// to OkLab, and back.
private val LinearToCones: Matrix = listOf(
    Triple(0.4122214708, 0.5363325363, 0.0514459929),
    Triple(0.2119034982, 0.6806995451, 0.1073969566),
    Triple(0.0883024619, 0.2817188376, 0.6299787005),
)
private val ConesToOkLab: Matrix = listOf(
    Triple(0.2104542553, 0.7936177850, -0.0040720468),
    Triple(1.9779984951, -2.4285922050, 0.4505937099),
    Triple(0.0259040371, 0.7827717662, -0.8086757660),
)
private val OkLabToCones: Matrix = listOf(
    Triple(1.0, 0.3963377774, 0.2158037573),
    Triple(1.0, -0.1055613458, -0.0638541728),
    Triple(1.0, -0.0894841775, -1.2914855480),
)
private val ConesToLinear: Matrix = listOf(
    Triple(4.0767416621, -3.3077115913, 0.2309699292),
    Triple(-1.2684380046, 2.6097574011, -0.3413193965),
    Triple(-0.0041960863, -0.7034186147, 1.7076147010),
)

// OkLab takes the cube root of the cones' responses.
private const val Cube = 3.0

// sRGB's transfer function: up to its knee a stored channel is the linear light times the slope;
// past it, a power curve.
private const val StoredKnee = 0.04045
private const val LinearKnee = 0.0031308
private const val KneeSlope = 12.92
private const val CurveOffset = 0.055
private const val CurveScale = 1.055
private const val CurveGamma = 2.4

// How much each channel's linear light adds to the luminance.
private const val RedLuminance = 0.2126
private const val GreenLuminance = 0.7152
private const val BlueLuminance = 0.0722

// A channel's last step: a byte's 255.
private const val TopStep = 255.0

// How far out of 0 to 1 a channel can be and still count as in gamut: rounding's leeway.
private const val GamutSlack = 1e-6

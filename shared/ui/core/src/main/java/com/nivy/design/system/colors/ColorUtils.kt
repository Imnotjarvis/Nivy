package com.nivy.design.system.colors

import androidx.annotation.ColorInt
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.nivy.base.model.ColorStrength
import kotlin.math.pow

// Colors at or below this luminance count as dark.
private const val DarkLuminance = 0.5

// The WCAG contrast ratio adds this to both luminances.
private const val ContrastOffset = 0.05

// A color whose channels differ by less than this is a grey: also the near-neutral Black (#111114).
private const val GreyTolerance = 0.02f

// dynamicContrast() sorts a color by its HSV saturation (s) and value (v): vivid colors, pale
// colors and deep colors, and lightens or darkens it to stand out against itself.
private const val VividMinSaturation = 0.5f
private const val VividMinValue = 0.4f
private const val PaleMaxSaturation = 0.5f
private const val PaleMinValue = 0.8f
private const val DeepMinSaturation = 0.1f
private const val DeepMaxValue = 0.6f
private const val LightenedSaturation = 0.3f
private const val DarkenedSaturation = 0.6f
private const val DarkenedValue = 0.5f
private const val HsvComponents = 3

/** True for the light Nivy theme, false for the dark one. */
fun ColorScheme.isLight(): Boolean = surface.luminance() > DarkLuminance

/**
 * The color for text and icons on [background]: White or Black, whichever reads better on it,
 * the higher contrast ratio as WCAG measures it. The one rule for content on a fill, in every
 * color mode: on a bright green, black (9:1) rather than white (2:1).
 */
fun readableOn(background: Color): Color {
    val lightness = background.luminance()
    val whiteContrast = (White.luminance() + ContrastOffset) / (lightness + ContrastOffset)
    val blackContrast = (lightness + ContrastOffset) / (Black.luminance() + ContrastOffset)
    return if (whiteContrast >= blackContrast) White else Black
}

/**
 * A component's own [tint] on its [background] fill. White content (a button's text, the +)
 * follows [readableOn], the rule for text on fills: black on a bright green. Other tints stay as
 * designed, unless minimal colors turned the fill grey, as they were chosen for the color it no
 * longer has. On a translucent fill the tint stays: what shows through isn't known here.
 */
fun readableTint(background: Color, tint: Color): Color = when {
    background.alpha < 1f -> tint
    tint == White -> readableOn(background)
    ColorMode.minimal && background.isGrey() -> readableOn(background)
    else -> tint
}

/** Whether this color is a grey: its channels less than 0.02 apart, as the near-neutral Black's are. */
fun Color.isGrey(): Boolean =
    maxOf(red, green, blue) - minOf(red, green, blue) < GreyTolerance

fun isDarkColor(color: Color): Boolean {
    return isDarkColor(color.toArgb())
}

fun isDarkColor(@ColorInt color: Int): Boolean {
    return ColorUtils.calculateLuminance(color) <= DarkLuminance
}

/**
 * A shade of this color that stands out on it, for secondary text and icons on a fill: lighter
 * where [readableOn] puts white text on it, darker where it puts black, so both lean the same way.
 * A grey has no hue to keep, so its shade stays grey: white, or the grey half as light.
 */
fun Color.dynamicContrast(): Color {
    if (ColorMode.minimal) return readableOn(this)
    val lightContent = readableOn(this) == White
    if (isGrey()) return Color.hsv(0f, 0f, if (lightContent) 1f else maxOf(red, green, blue) * DarkenedValue)
    val pickedColor = this.toHSVSpec()

    return when {
        pickedColor.s >= VividMinSaturation && pickedColor.v >= VividMinValue -> {
            // Primary
            if (lightContent) {
                lighten()
            } else {
                darken()
            }
        }

        pickedColor.s <= PaleMaxSaturation && pickedColor.v >= PaleMinValue -> {
            // Light
            darken()
        }

        pickedColor.s >= DeepMinSaturation && pickedColor.v <= DeepMaxValue -> {
            // Dark
            lighten()
        }

        else -> {
            if (lightContent) {
                lighten()
            } else {
                darken()
            }
        }
    }
}

private fun Color.lighten(): Color {
    return this.hsv(
        s = LightenedSaturation,
        v = 1f
    )
}

private fun Color.darken(): Color {
    return this.hsv(
        s = DarkenedSaturation,
        v = DarkenedValue
    )
}

private fun Color.toHSVSpec(): HSVSpec {
    val hsv = FloatArray(HsvComponents)
    val color: Int = this.toArgb()
    android.graphics.Color.colorToHSV(color, hsv)
    return HSVSpec(hsv[0], hsv[1], hsv[2])
}

data class HSVSpec(
    val h: Float,
    val s: Float,
    val v: Float
)

// This color with its hue kept and the saturation and value given.
private fun Color.hsv(
    s: Float,
    v: Float
): Color {
    val hsv = FloatArray(HsvComponents)
    val color: Int = this.toArgb()
    android.graphics.Color.colorToHSV(color, hsv)

    hsv[1] = s
    hsv[2] = v

    return Color(android.graphics.Color.HSVToColor(hsv))
}

/**
 * A saved color (an account's, a category's, a loan's) as drawn: softer than picked, or in minimal
 * colors its grey, as light as the color is, so items stay apart as they do in color and a grey
 * picked there shows as itself.
 */
fun Int.toComposeColor() = Color(this).asItemColor()

/** A color picked for an item, as the item is drawn: softer than picked, its grey in minimal colors. */
fun Color.asItemColor(): Color = if (ColorMode.minimal) greyscale() else softened()

/**
 * An item's color as a mark on a chart's panel: itself, or in minimal colors its grey scaled into
 * the greys that stand 3:1 or more off the panel, as the minimal tones do (see minimalTone): no
 * lighter than #868686 on light themes, no darker than #7A7A7A on dark ones. The items' greys keep
 * their order, lighter to darker.
 */
fun Color.asMark(): Color {
    if (!ColorMode.minimal) return this
    val grey = greyscale().red
    val value = if (ColorMode.dark) MarkGreyDark + grey * (1f - MarkGreyDark) else grey * MarkGreyLight
    return Color(value, value, value, alpha)
}

/**
 * The greys of a chart's [count] parts in minimal colors, in their order, the largest first: from one well
 * off the panel on to the faintest a mark is ([asMark]). The first are the furthest apart, as they're what
 * most of the chart is; the more parts, the nearer the last ones.
 */
fun partGreys(count: Int): List<Color> {
    val (first, last) = if (ColorMode.dark) FirstPartDark to MarkGreyDark else FirstPartLight to MarkGreyLight
    fun way(steps: Int) = 1f - PartGreyStep.pow(steps)
    return List(count) { index ->
        val value = if (index == 0) first else first + (last - first) * way(index) / way(count - 1)
        Color(value, value, value)
    }
}

// The lightest grey a mark is on light panels, and the darkest on dark ones, in minimal colors.
private const val MarkGreyLight = 0x86 / 255f
private const val MarkGreyDark = 0x7A / 255f

// The grey of a chart's largest part, on light panels and on dark ones, and how much of the way left to the
// faintest one the next part leaves.
private const val FirstPartLight = 0x2E / 255f
private const val FirstPartDark = 0xE0 / 255f
private const val PartGreyStep = 0.8f

/**
 * This color 40% less saturated, its hue and lightness kept: people's own colors, mostly picked
 * from bright hues, sit with the app's calm palette, as light or as dark as they were picked.
 */
private fun Color.softened(): Color {
    val hsl = floatArrayOf(0f, 0f, 0f)
    ColorUtils.colorToHSL(toArgb(), hsl)
    return Color.hsl(hsl[0], hsl[1] * ItemSaturation, hsl[2], alpha)
}

/**
 * A tint of this color over [surface]: a chip's or an icon's fill. At the [strength] chosen in the
 * settings: soft, a sixth of the way from the surface (see [tintStart]) to the color, calmer than
 * the color; full, the color itself.
 */
fun Color.tintOver(surface: Color, strength: ColorStrength = ColorMode.strength): Color =
    lerp(surface.tintStart(), this, strength.shares().tint)

/**
 * Where a tint over this surface starts: the surface itself, or a shade above the dark theme's true
 * black, from which a tint this soft would be too dark to show its color.
 */
private fun Color.tintStart(): Color = if (this == TrueBlack) Black else this

/**
 * A big header's fill (an account's or a category's card, its page): this color's tint over
 * [surface], as chips have it on light themes, and a stronger one on dark themes, where a light
 * tint shows little of the color. It stands 1.15:1 or more off where it starts (see [tintStart]),
 * so off the surface too, and doesn't melt into the page: a tint nearer goes as little further
 * toward the color as that takes, and where even the color is nearer, on from the color toward the
 * text color on the surface ([readableOn]).
 */
fun Color.headerTintOver(surface: Color, strength: ColorStrength = ColorMode.strength): Color {
    val start = surface.tintStart()
    val shares = strength.shares()
    val share = if (isDarkColor(start)) shares.darkHeader else shares.tint
    val tint = lerp(start, this, share)
    return when {
        contrastOf(tint, start) >= HeaderContrast -> tint
        contrastOf(this, start) >= HeaderContrast -> apartFrom(start, from = start, to = this, after = share)
        else -> apartFrom(start, from = this, to = readableOn(start), after = 0f)
    }
}

// The shade on the way [from] one color [to] another, past the share [after], that is the nearest
// to [from] to stand HeaderContrast or more off [surface]: [to] itself where none before it does.
// The shades stand further off the further they go, so halving the way between one too near and
// one far enough finds it.
private fun apartFrom(surface: Color, from: Color, to: Color, after: Float): Color {
    var near = after
    var far = 1f
    repeat(HeaderHalvings) {
        val share = (near + far) / 2
        if (contrastOf(lerp(from, to, share), surface) >= HeaderContrast) far = share else near = share
    }
    return if (far < 1f) lerp(from, to, far) else to
}

/** An item's color as a chip, an icon or a selection draws it: its [fill] and what's on it, [content]. */
data class Tinted(val fill: Color, val content: Color)

/** This color on [surface] as a chip, an icon or a selection: its tint, and the color deepened on it. */
fun Color.tinted(surface: Color, strength: ColorStrength = ColorMode.strength): Tinted {
    val fill = tintOver(surface, strength)
    return Tinted(fill, onTint(fill))
}

/**
 * Text and icons on this color's [tint]: the color itself, taken toward black or white, whichever
 * reads better on the tint ([readableOn]), as far as it takes to read at 4.5:1. Deeper on a light
 * tint, lighter on a dark one; on a strong tint of a mid-tone, as far as black or white itself.
 */
fun Color.onTint(tint: Color): Color {
    val toward = readableOn(tint)
    var share = 0f
    var shade = this
    while (contrastOf(shade, tint) < TintTextContrast && share < 1f) {
        share = (share + TintStep).coerceAtMost(1f)
        shade = lerp(this, toward, share)
    }
    return shade
}

/** The WCAG contrast ratio of two colors, from 1:1 for two alike to 21:1 for black and white. */
fun contrastOf(a: Color, b: Color): Double = contrastOf(a.luminance().toDouble(), b.luminance().toDouble())

/**
 * The WCAG contrast ratio of two colors whose relative luminances are [a] and [b]: the lighter's
 * over the darker's, each plus 0.05, from 1:1 for two alike to 21:1 for black and white.
 */
internal fun contrastOf(a: Double, b: Double): Double =
    (maxOf(a, b) + ContrastOffset) / (minOf(a, b) + ContrastOffset)

// A saved color keeps this much of its saturation.
private const val ItemSaturation = 0.6f

// How much of its color a tint takes at a strength: chips, icons and the headers of light themes,
// and the headers of dark ones.
private class Shares(val tint: Float, val darkHeader: Float)

private fun ColorStrength.shares(): Shares = when (this) {
    ColorStrength.SOFT -> SoftShares
    ColorStrength.MEDIUM -> MediumShares
    ColorStrength.STRONG -> StrongShares
    ColorStrength.FULL -> FullShares
}

private val SoftShares = Shares(tint = 0.16f, darkHeader = 0.3f)
private val MediumShares = Shares(tint = 0.35f, darkHeader = 0.5f)
private val StrongShares = Shares(tint = 0.6f, darkHeader = 0.7f)
private val FullShares = Shares(tint = 1f, darkHeader = 1f)

// The text on a tint is looked for in steps a twentieth of the way to black or white.
private const val TintStep = 0.05f
private const val TintTextContrast = 4.5

// A header stands this far off the page at least, in WCAG's contrast ratio; the shade that does is
// found to a 4096th of the way.
private const val HeaderContrast = 1.15
private const val HeaderHalvings = 12

/**
 * The grey as light as this color, its luminance kept: the color in black and white, at the same
 * contrast against anything as the color itself.
 */
fun Color.greyscale(): Color {
    val linear = luminance()
    val value = if (linear <= LinearToSrgbKnee) {
        linear * LinearToSrgbSlope
    } else {
        SrgbScale * linear.pow(1 / SrgbGamma) - SrgbOffset
    }
    return Color(value, value, value, alpha)
}

// sRGB's transfer function, from linear light to the stored value.
private const val LinearToSrgbKnee = 0.0031308f
private const val LinearToSrgbSlope = 12.92f
private const val SrgbScale = 1.055f
private const val SrgbOffset = 0.055f
private const val SrgbGamma = 2.4f

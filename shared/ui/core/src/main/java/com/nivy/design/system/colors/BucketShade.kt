package com.nivy.design.system.colors

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.luminance
import kotlin.math.exp
import kotlin.math.ln

/**
 * Budgets' four buckets as shades of the palette's accent, so that they follow the palette chosen,
 * the wallpaper's too, and none takes a color that means something else: income's green, what's
 * upcoming's orange, tags' blue. Spending money is the accent itself, and Bills the shade farthest
 * from it in lightness that the theme allows, lighter or darker: fixed and flexible spending, on
 * Balance and Trends, take Bills' and Spending money's shades, so the two differ by lightness, not
 * hue. Set aside and Investments go where all four stay as far apart as they can, between the two
 * or beyond, Set aside the lighter. Each shade keeps the accent's hue, and 3:1 or more against the
 * panels. Outside minimal colors: there the buckets keep grays of their own ([shown]). The one place
 * a bucket's color comes from, wherever it's drawn.
 */
enum class BucketShade {
    Bills,
    Investments,
    SetAside,
    SpendingMoney,
    ;

    /** As the theme drawing it has it, from the palette's accent. */
    val tone: Color get() = appColors.bucketShades(ColorMode.dark).getValue(this)

    /**
     * As drawn: its [tone], or in minimal colors a gray of its own, four of them, as a range's bars
     * stack all four, each 3:1 or more against the panels' gray: Spending money black on the light
     * theme and white on the dark one, as a hue is.
     */
    val shown: Color get() = if (ColorMode.minimal) {
        (if (ColorMode.dark) MinimalDark else MinimalLight)[ordinal]
    } else {
        tone
    }
}

// The buckets' grays in minimal colors, in the buckets' order, as the minimal tones are but four.
private val MinimalLight = listOf(Color(0xFF3F3F44), Color(0xFF636368), Color(0xFF86868B), Color(0xFF000000))
private val MinimalDark = listOf(Color(0xFFC6C6C6), Color(0xFF9E9E9E), Color(0xFF7A7A7A), Color(0xFFFFFFFF))

/**
 * The buckets' shades of [accent], the accent's tone on the [dark] theme or the light one, against
 * that theme's panel. A shade's place is the log of its contrast against the panel, so that the gap
 * between two places is the log of the contrast between their shades; places keep within a range,
 * from just over 3:1 to short of black on light themes and of white on dark ones.
 */
internal fun bucketShadesOf(accent: Color, dark: Boolean): Map<BucketShade, Color> {
    val panel = if (dark) CardDark else MediumWhite
    val lab = accent.convert(ColorSpaces.Oklab)
    val place = ln(contrastOf(accent, panel))
    val plan = plan(place, ln(LeastContrast), ln(if (dark) MostContrastDark else MostContrastLight))
    // On dark themes a shade is lighter than the panel, so the more contrast the lighter it is.
    val shade = { at: Double -> lab.atContrast(panel, exp(at), lighter = dark) }
    val (investments, setAside) = listOf(shade(plan.first), shade(plan.second)).sortedBy { it.luminance() }
    return mapOf(
        BucketShade.Bills to shade(plan.bills),
        BucketShade.Investments to investments,
        BucketShade.SetAside to setAside,
        BucketShade.SpendingMoney to accent,
    )
}

// Where the shades go, as places like the accent's: Bills' and the two others'.
private class Plan(val bills: Double, val first: Double, val second: Double)

/**
 * Bills at the end of the range, [least] to [most], farther from the [accent], so fixed and
 * flexible spending stand apart as far as the theme allows. The other two where the smallest gap
 * between any two of the four is the largest: both between the accent and Bills; one halfway
 * between them and one at the range's other end; or one at the other end and one halfway between
 * it and the accent.
 */
private fun plan(accent: Double, least: Double, most: Double): Plan {
    val bills = if (accent - least >= most - accent) least else most
    val other = if (bills == least) most else least
    val placings = listOf(
        accent + (bills - accent) / Thirds to accent + 2 * (bills - accent) / Thirds,
        accent + (bills - accent) / 2 to other,
        other to accent + (other - accent) / 2,
    )
    // The first placing wins a tie.
    val (first, second) = placings.maxBy { (x, y) ->
        listOf(accent, bills, x, y).sorted().zipWithNext { lower, higher -> higher - lower }.min()
    }
    return Plan(bills, first, second)
}

/**
 * This color's shade, from OkLab, at [target] contrast against the [panel], [lighter] than it or
 * darker: its hue and chroma kept, its lightness looked for in halves.
 */
private fun Color.atContrast(panel: Color, target: Double, lighter: Boolean): Color {
    var low = 0f
    var high = 1f
    repeat(Halvings) {
        val middle = (low + high) / 2
        // Lighter than the panel, more lightness is more contrast; darker, less is.
        if ((contrastOf(atLightness(middle), panel) < target) == lighter) low = middle else high = middle
    }
    return atLightness((low + high) / 2).convert(ColorSpaces.Srgb)
}

/**
 * This color, from OkLab, at that [lightness], its hue kept and as much of its chroma as sRGB holds,
 * looked for in halves.
 */
private fun Color.atLightness(lightness: Float): Color {
    val (_, a, b) = this

    // In extended sRGB, whose channels go past 0 and 1 for a color that sRGB doesn't hold.
    fun withChroma(share: Float) =
        Color(lightness, a * share, b * share, colorSpace = ColorSpaces.Oklab).convert(ColorSpaces.ExtendedSrgb)

    var fits = 0f
    var over = 1f
    repeat(Halvings) {
        val middle = (fits + over) / 2
        val (red, green, blue) = withChroma(middle)
        if (listOf(red, green, blue).all { it in 0f..1f }) fits = middle else over = middle
    }
    return withChroma(fits)
}

// The range of a shade's contrast against the panel: just over the 3:1 a mark needs, and short of
// black on light themes and of white on dark ones.
private const val LeastContrast = 3.15
private const val MostContrastLight = 13.3
private const val MostContrastDark = 10.9

// Two shades between the accent and Bills split the way into thirds.
private const val Thirds = 3

// Halvings of the search for a shade's lightness and for the chroma sRGB holds: to a 4096th, as fine as
// Compose keeps a color in OkLab.
private const val Halvings = 12

package com.nivy.design.system.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import com.nivy.design.system.colors.TrueBlack
import com.nivy.design.system.colors.readableOn

// With glass on, the theme's three neutral tones are glass over the page, frosted blocks lighter than
// it on both themes: on the light one the page is a step darker than without glass, and on the dark
// one it stays true black. Each is chosen so that every text color keeps 4.5:1 on it at every level
// (GlassTonesTest): the light page is as dark as the grey text allows, the dark glass as light as it
// allows.
private val PageLight = Color(0xFFECECF1)
private val GlassLight = Color(0xFFFFFFFF)
private val GlassDark = Color(0xFF323238)

// A block's glass thins as the level rises, the light one less: over a light page there's little
// room between the page's tone and white, and a block has to stay apart from both the page and
// what sits on it.
private const val BlockLightMost = 0.8f
private const val BlockLightAtZero = 0.88f
private const val BlockLightPerLevel = 0.3f
private const val BlockDarkMost = 0.74f
private const val BlockDarkAtZero = 0.92f
private const val BlockDarkPerLevel = 0.6f

// What sits on a block is a window in it: the page's tone, nearly solid.
private const val InsetAlpha = 0.85f

// A colored control, and what floats over the page, at the clearest.
private const val TintClearest = 0.65f
private const val PaneClearest = 0.2f

/** The page's tone under glass. The dark one stays true black. */
internal fun glassPage(theme: GlassTheme): Color = when (theme) {
    GlassTheme.LIGHT -> PageLight
    GlassTheme.DARK -> TrueBlack
}

/** A block's glass at [level]: see-through, to draw over the page. */
internal fun blockGlass(theme: GlassTheme, level: Float): Color = when (theme) {
    GlassTheme.LIGHT -> GlassLight.copy(alpha = minOf(BlockLightMost, BlockLightAtZero - BlockLightPerLevel * level))
    GlassTheme.DARK -> GlassDark.copy(alpha = minOf(BlockDarkMost, BlockDarkAtZero - BlockDarkPerLevel * level))
}

/** The glass of what sits on a block: see-through, to draw over the block. */
internal fun insetGlass(theme: GlassTheme): Color = glassPage(theme).copy(alpha = InsetAlpha)

/** A block as it shows on the page at [level]: the theme's color for cards, chips and inputs under glass. */
internal fun glassBlock(theme: GlassTheme, level: Float): Color =
    blockGlass(theme, level).compositeOver(glassPage(theme))

/** What sits on a block as it shows there at [level]: the theme's surface color under glass. */
internal fun glassInset(theme: GlassTheme, level: Float): Color =
    insetGlass(theme).compositeOver(glassBlock(theme, level))

/**
 * How see-through what floats over the page is at [level]. Where what's behind it isn't [blurred]
 * it stays solid: sharp, what's behind would read through what's on it, and a shadow under it
 * would show through its fill.
 */
internal fun paneAlpha(level: Float, blurred: Boolean): Float =
    if (blurred) 1f - (1f - PaneClearest) * level else 1f

/**
 * A colored control's glass at [level]: [color], the more see-through the higher the level. Over
 * the light theme's blocks that pales it, and over the dark one's deepens it, so what's on it is
 * picked on what it shows ([glassShown]). Between the fills white reads on and those black does,
 * neither reads at 4.5:1: there it's as see-through as the nearest fill one of them reads on.
 */
internal fun tintGlass(color: Color, level: Float, theme: GlassTheme): Color {
    if (level <= 0f || !color.isSpecified) return color
    val wanted = 1f - (1f - TintClearest) * level
    val readable = if (color.alpha < 1f) null else readableAlpha(color, wanted, glassBlock(theme, level))
    return color.copy(alpha = readable ?: (color.alpha * wanted))
}

// The opacity nearest to [wanted] at which the app's white or black reads at 4.5:1 on [color] over
// [behind], or null if there's none near.
private fun readableAlpha(color: Color, wanted: Float, behind: Color): Float? {
    for (step in 0..TintSteps) {
        for (alpha in listOf(wanted + step * AlphaStep, wanted - step * AlphaStep)) {
            val glass = color.copy(alpha = alpha.coerceIn(0f, 1f))
            if (labelContrast(glass.compositeOver(behind)) >= LabelContrast) return glass.alpha
        }
    }
    return null
}

/**
 * [color] as a tinted glass shows it at the app's level, over a block: what a label on it has to be
 * read on. With glass off, [color] itself.
 */
fun glassShown(color: Color): Color {
    val level = AppGlass.level
    if (level <= 0f || !color.isSpecified) return color
    return tintGlass(color, level, AppGlass.theme).compositeOver(glassBlock(AppGlass.theme, level))
}

// The contrast of the more readable of the app's white and black on [fill], as WCAG measures it.
private fun labelContrast(fill: Color): Float {
    val label = readableOn(fill).luminance()
    val on = fill.luminance()
    return (maxOf(label, on) + ContrastOffset) / (minOf(label, on) + ContrastOffset)
}

private const val LabelContrast = 4.5f
private const val ContrastOffset = 0.05f
private const val AlphaStep = 1f / 255f

// As far as the search for a readable opacity goes: the band where neither label reads is narrower.
private const val TintSteps = 24

/**
 * How glass draws a fill: its [color], see-through, and the colors of its rim at its top and at its
 * bottom, [Color.Unspecified] for none.
 */
internal data class GlassFill(val color: Color, val rimTop: Color, val rimBottom: Color) {
    val rimmed: Boolean get() = rimTop.isSpecified
}

/**
 * How a fill of [color] is drawn at [level] in [theme]. Off, or where there's no fill to see, as it
 * is. On, the theme's block color is a block's glass with its lit rim, and its surface color the
 * window of what sits on a block. Any other color stays as it is, or [tinted], is a colored
 * control's glass; both with a rim that comes with the level.
 */
internal fun glassFill(color: Color, level: Float, theme: GlassTheme, tinted: Boolean = false): GlassFill = when {
    level <= 0f || !color.isSpecified || color.alpha == 0f -> GlassFill(color, Color.Unspecified, Color.Unspecified)
    color == glassBlock(theme, level) -> blockRim(theme).let { (top, bottom) ->
        GlassFill(blockGlass(theme, level), top, bottom)
    }
    color == glassInset(theme, level) -> GlassFill(insetGlass(theme), Color.Unspecified, Color.Unspecified)
    else -> floatingRim(theme, level).let { (top, bottom) ->
        GlassFill(if (tinted) tintGlass(color, level, theme) else color, top, bottom)
    }
}

// A rim is lit from above: brighter at its top than at its bottom. A block's is white, stronger on
// the light theme, where it's all that edges white glass.
private val BlockRimLight = Color.White.copy(alpha = 0.95f) to Color.White.copy(alpha = 0.45f)
private val BlockRimDark = Color.White.copy(alpha = 0.34f) to Color.White.copy(alpha = 0.07f)

// The rim of what floats over the page and of a colored control, at the clearest: on the light
// theme it ends in a shade, where white wouldn't show.
private val FloatingRimLight = Color.White.copy(alpha = 0.9f) to Color.Black.copy(alpha = 0.1f)
private val FloatingRimDark = Color.White.copy(alpha = 0.5f) to Color.White.copy(alpha = 0.1f)

private fun blockRim(theme: GlassTheme) = if (theme == GlassTheme.LIGHT) BlockRimLight else BlockRimDark

/** The rim of what floats over the page and of a colored control at [level]: its top's color and its bottom's. */
internal fun floatingRim(theme: GlassTheme, level: Float): Pair<Color, Color> {
    val (top, bottom) = if (theme == GlassTheme.LIGHT) FloatingRimLight else FloatingRimDark
    return top.copy(alpha = top.alpha * level) to bottom.copy(alpha = bottom.alpha * level)
}

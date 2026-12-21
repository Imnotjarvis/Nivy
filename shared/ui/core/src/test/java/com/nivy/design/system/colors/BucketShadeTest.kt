package com.nivy.design.system.colors

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.nivy.base.model.ColorPalette
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Budgets' buckets as shades of the palette's accent, in every palette, a few wallpapers' and both
 * themes: each one a mark that stands out where it's drawn, the four apart from each other, and
 * Bills, which fixed spending takes, far in lightness from Spending money, the accent, which
 * flexible spending takes.
 */
class BucketShadeTest {
    @After
    fun tearDown() {
        ColorMode.palette = ColorPalette.NIVY
        ColorMode.wallpaper = null
        ColorMode.dark = false
        ColorMode.minimal = false
    }

    @Test
    fun `each shade stands out at 3 to 1 from the panel and the sheet`() = everyPaletteAndTheme {
        // given
        val backdrops = if (ColorMode.dark) listOf(CardDark, Black) else listOf(MediumWhite, White)

        // when
        val shades = BucketShade.entries.map { it.tone }

        // then
        for (backdrop in backdrops) {
            shades.forEach { contrast(it, backdrop) shouldBeGreaterThanOrEqual GraphicsContrast }
        }
    }

    @Test
    fun `Spending money is the accent itself`() = everyPaletteAndTheme {
        // given
        val accent = appColors.accent.tone

        // when
        val spendingMoney = BucketShade.SpendingMoney.tone

        // then
        spendingMoney shouldBe accent
    }

    @Test
    fun `any two shades are 1,4 to 1 apart or more`() = everyPaletteAndTheme {
        // when
        val shades = BucketShade.entries.map { it.tone }

        // then
        shades.forEachIndexed { index, shade ->
            shades.drop(index + 1).forEach { contrast(shade, it) shouldBeGreaterThanOrEqual ShadesApart }
        }
    }

    @Test
    fun `Bills and Spending money are 2,3 to 1 apart or more, so fixed and flexible tell apart`() =
        everyPaletteAndTheme {
            // when
            val bills = BucketShade.Bills.tone
            val spendingMoney = BucketShade.SpendingMoney.tone

            // then
            contrast(bills, spendingMoney) shouldBeGreaterThanOrEqual FixedFromFlexible
        }

    @Test
    fun `Set aside is lighter than Investments`() = everyPaletteAndTheme {
        // when
        val setAside = BucketShade.SetAside.tone
        val investments = BucketShade.Investments.tone

        // then
        setAside.luminance() shouldBeGreaterThan investments.luminance()
    }

    @Test
    fun `as drawn, a bucket is its shade, whatever the palette`() = everyPaletteAndTheme {
        BucketShade.entries.forEach { it.shown shouldBe it.tone }
    }

    @Test
    fun `in minimal colors, each bucket is a gray of its own, the ones Budgets has, 3 to 1 from the panel`() {
        val themes = listOf(Triple(false, MediumWhite, MinimalLight), Triple(true, CardDark, MinimalDark))
        for ((dark, panel, grays) in themes) {
            // given
            ColorMode.minimal = true
            ColorMode.dark = dark

            // when
            val shown = BucketShade.entries.map { it.shown }

            // then
            withClue(if (dark) "dark" else "light") {
                shown shouldBe grays
                shown.forEach { contrast(it, panel) shouldBeGreaterThanOrEqual GraphicsContrast }
            }
        }
    }

    @Test
    fun `Nivy's shades are the ones reviewed, within 3 steps a channel`() {
        for ((dark, reviewed) in listOf(false to ReviewedLight, true to ReviewedDark)) {
            // given
            ColorMode.palette = ColorPalette.NIVY
            ColorMode.dark = dark

            // when
            val shades = BucketShade.entries.associateWith { it.tone }

            // then
            for ((shade, color) in reviewed) {
                withClue("$shade, ${if (dark) "dark" else "light"}") {
                    steps(shades.getValue(shade)).zip(steps(color)).forEach { (step, expected) ->
                        abs(step - expected) shouldBeLessThanOrEqual ReviewedSteps
                    }
                }
            }
        }
    }

    // Every palette, the wallpaper's with no colors from Android yet, which are Nivy's, and a few
    // wallpapers' as Android could give them, each on both themes.
    private fun everyPaletteAndTheme(check: () -> Unit) {
        for (palette in ColorPalette.entries) {
            bothThemes(palette.name, palette, wallpaper = null, check)
        }
        for ((name, colors) in Wallpapers) {
            bothThemes(name, ColorPalette.WALLPAPER, colors, check)
        }
    }

    private fun bothThemes(name: String, palette: ColorPalette, wallpaper: AppColors?, check: () -> Unit) {
        for (dark in listOf(false, true)) {
            ColorMode.palette = palette
            ColorMode.wallpaper = wallpaper
            ColorMode.dark = dark
            withClue("$name, ${if (dark) "dark" else "light"}") { check() }
        }
    }

    // A color's channels as stored, 0 to 255.
    private fun steps(color: Color): List<Int> =
        listOf(color.red, color.green, color.blue).map { (it * TopStep).roundToInt() }

    private companion object {
        const val GraphicsContrast = 3.0
        const val ShadesApart = 1.4
        const val FixedFromFlexible = 2.3
        const val ReviewedSteps = 3
        const val TopStep = 255

        // Nivy's, as reviewed, light and dark.
        val ReviewedLight = mapOf(
            BucketShade.Bills to Color(0xFF777CE1),
            BucketShade.Investments to Color(0xFF21106F),
            BucketShade.SetAside to Color(0xFF595CBD),
            BucketShade.SpendingMoney to Color(0xFF3F3D9B),
        )
        val ReviewedDark = mapOf(
            BucketShade.Bills to Color(0xFFC8CDFF),
            BucketShade.Investments to Color(0xFF8282F3),
            BucketShade.SetAside to Color(0xFFA1A5FF),
            BucketShade.SpendingMoney to Color(0xFF6866D4),
        )

        // Budgets' grays in minimal colors, Bills to Spending money, light and dark.
        val MinimalLight = listOf(Color(0xFF3F3F44), Color(0xFF636368), Color(0xFF86868B), Color(0xFF000000))
        val MinimalDark = listOf(Color(0xFFC6C6C6), Color(0xFF9E9E9E), Color(0xFF7A7A7A), Color(0xFFFFFFFF))

        // Wallpapers' colors as Android could give them: their primary tones, light and dark.
        val Wallpapers = mapOf(
            "a purple wallpaper" to wallpaper(light = 0xFF5B5891, dark = 0xFFC5C0FF),
            "a green wallpaper" to wallpaper(light = 0xFF3A6A1F, dark = 0xFF9FD67F),
            "a red wallpaper" to wallpaper(light = 0xFF9C4140, dark = 0xFFFFB3AE),
        )

        fun wallpaper(light: Long, dark: Long): AppColors =
            wallpaperColors(lightColorScheme(primary = Color(light)), darkColorScheme(primary = Color(dark)))
    }
}

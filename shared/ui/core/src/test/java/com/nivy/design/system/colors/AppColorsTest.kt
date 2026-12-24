package com.nivy.design.system.colors

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import com.nivy.base.model.ColorPalette
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test

/**
 * The accent as drawn, and the contrast it keeps in every palette (WCAG 2): 4.5:1 for text on it,
 * 3:1 for lines, marks and the edges of what's filled.
 */
class AppColorsTest {
    @After
    fun tearDown() {
        ColorMode.palette = ColorPalette.NIVY
        ColorMode.wallpaper = null
        ColorMode.minimal = false
        ColorMode.dark = false
    }

    @Test
    fun `the accent comes from the palette chosen`() {
        ColorMode.palette = ColorPalette.OCEAN

        Nivy shouldBe OceanColors.accent.light
        NivyLight shouldBe OceanColors.accentLight

        ColorMode.dark = true

        Nivy shouldBe OceanColors.accent.dark
        NivyDark shouldBe OceanColors.accentDark
    }

    @Test
    fun `in minimal colors it is the text color, whatever the palette`() {
        ColorMode.palette = ColorPalette.PINK
        ColorMode.minimal = true

        Nivy shouldBe Black
    }

    @Test
    fun `the wallpaper's palette is Nivy's until Android gives its colors`() {
        ColorMode.palette = ColorPalette.WALLPAPER

        Nivy shouldBe NivyColors.accent.light
        ColorPalette.WALLPAPER.drawn shouldBe ColorPalette.NIVY

        ColorMode.wallpaper = PinkColors

        Nivy shouldBe PinkColors.accent.light
        ColorPalette.WALLPAPER.drawn shouldBe ColorPalette.WALLPAPER
    }

    @Test
    fun `the wallpaper's colors arriving redraw what the wallpaper's palette colors, and nothing else`() {
        redrawnWhenTheWallpapersColorsArrive(ColorPalette.OCEAN) shouldBe false
        redrawnWhenTheWallpapersColorsArrive(ColorPalette.WALLPAPER) shouldBe true
    }

    /** Whether what's drawn with the accent in [palette] draws again when Android gives the wallpaper's colors. */
    private fun redrawnWhenTheWallpapersColorsArrive(palette: ColorPalette): Boolean {
        ColorMode.palette = palette
        ColorMode.wallpaper = null
        Snapshot.sendApplyNotifications()
        var redrawn = false
        // Compose's own record of what drawing read: a change to any of it draws again.
        val drawing = SnapshotStateObserver { it() }
        drawing.start()
        try {
            drawing.observeReads(palette, onValueChangedForScope = { redrawn = true }) { Nivy }
            ColorMode.wallpaper = PinkColors
            Snapshot.sendApplyNotifications()
        } finally {
            drawing.stop()
        }
        return redrawn
    }

    @Test
    fun `content on the accent reads at 4,5 to 1, in every palette`() = everyPalette {
        contrast(readableOn(Nivy), Nivy) shouldBeGreaterThanOrEqual TextContrast
    }

    @Test
    fun `the accent stands 3 to 1 on the light cards and page, and the dark page`() = everyPalette {
        val backgrounds = if (ColorMode.dark) {
            listOf(Black, TrueBlack)
        } else {
            listOf(MediumWhite, BackgroundLight)
        }
        for (background in backgrounds) {
            contrast(Nivy, background) shouldBeGreaterThanOrEqual MarkContrast
        }
    }

    // White text at 4.5:1 and 3:1 on the dark cards' grey can't both hold: they stand as far out
    // as white text on them allows, 2.95:1 and over.
    @Test
    fun `on the dark cards, the accent stands out as far as white text on it allows`() = everyPalette {
        if (ColorMode.dark) {
            for (card in listOf(MediumBlack, CardDark)) {
                contrast(Nivy, card) shouldBeGreaterThanOrEqual WhiteTextLimitOnDarkCards
            }
        }
    }

    // Every palette but the wallpaper's, whose colors are the phone's, on both themes.
    private fun everyPalette(check: () -> Unit) {
        for (palette in ColorPalette.entries - ColorPalette.WALLPAPER) {
            for (dark in listOf(false, true)) {
                ColorMode.palette = palette
                ColorMode.dark = dark
                withClue("$palette, ${if (dark) "dark" else "light"}") { check() }
            }
        }
    }

    private companion object {
        const val MarkContrast = 3.0
        const val WhiteTextLimitOnDarkCards = 2.95
    }
}

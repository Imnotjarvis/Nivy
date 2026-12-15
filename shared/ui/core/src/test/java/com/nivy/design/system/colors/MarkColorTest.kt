package com.nivy.design.system.colors

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test

/** An account's or a category's color as a chart's mark on a panel ([asMark]). */
class MarkColorTest {
    @After
    fun tearDown() {
        ColorMode.minimal = false
        ColorMode.dark = false
    }

    @Test
    fun `outside minimal colors, a mark is the item's color itself, on both themes`() {
        for (dark in listOf(false, true)) {
            // given
            ColorMode.dark = dark

            // when
            val marks = Picked.map { it.asMark() }

            // then
            marks shouldBe Picked
        }
    }

    @Test
    fun `in minimal colors on the light theme, every mark stands 3 to 1 off the panel`() {
        // given
        ColorMode.minimal = true

        // when
        val marks = Picked.map { it.toArgb().toComposeColor().asMark() }

        // then
        marks.forEach { contrast(it, MediumWhite) shouldBeGreaterThanOrEqual GraphicsContrast }
    }

    @Test
    fun `in minimal colors on the dark theme, every mark stands 3 to 1 off the panels`() {
        // given
        ColorMode.minimal = true
        ColorMode.dark = true

        // when
        val marks = Picked.map { it.toArgb().toComposeColor().asMark() }

        // then
        for (panel in DarkPanels) {
            marks.forEach { contrast(it, panel) shouldBeGreaterThanOrEqual GraphicsContrast }
        }
    }

    @Test
    fun `in minimal colors, the marks keep the items' greys in their order, on both themes`() {
        // given
        ColorMode.minimal = true

        for (dark in listOf(false, true)) {
            ColorMode.dark = dark
            val greys = Picked.map { it.toArgb().toComposeColor() }.sortedBy { it.luminance() }

            // when
            val marks = greys.map { it.asMark().luminance() }

            // then
            marks shouldBe marks.sorted()
        }
    }

    @Test
    fun `in minimal colors, greys a step apart on the picker's ring stay apart as marks`() {
        // given
        ColorMode.minimal = true

        for (dark in listOf(false, true)) {
            ColorMode.dark = dark
            val greys = (0..GreySteps).map { wheelGrey(it / GreySteps.toFloat()) }

            // when
            val marks = greys.map { it.toArgb().toComposeColor().asMark() }

            // then
            marks.distinct().size shouldBe marks.size
        }
    }

    private companion object {
        const val GraphicsContrast = 3.0
        const val GreySteps = 10

        // Every hue the picker saves, its greys from light to near black, and white and black: the
        // lightest and darkest greys an item can have.
        val Picked = NIVY_COLOR_PICKER_HUES +
            (0..GreySteps).map { wheelGrey(it / GreySteps.toFloat()) } +
            listOf(Color.White, Color.Black)

        // The dark theme's panels, and the cards' grey the other tests measure against.
        val DarkPanels = listOf(CardDark, MediumBlack)
    }
}

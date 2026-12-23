package com.nivy.design.system.colors

import androidx.compose.ui.graphics.Color
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test

/** The greys of a chart's parts in minimal colors ([partGreys]). */
class PartGreysTest {
    @After
    fun tearDown() {
        ColorMode.dark = false
    }

    @Test
    fun `every part stands 3 to 1 off the panel, and none more than the one before it`() {
        onEachTheme { panels ->
            for (count in 1..30) {
                // when
                val greys = partGreys(count)

                // then
                greys.size shouldBe count
                for (panel in panels) {
                    val contrasts = greys.map { contrast(it, panel) }
                    contrasts shouldBe contrasts.sortedDescending()
                    contrasts.last() shouldBeGreaterThanOrEqual GraphicsContrast
                }
            }
        }
    }

    @Test
    fun `up to twelve parts, no two are alike`() {
        onEachTheme {
            partGreys(12).distinct().size shouldBe 12
        }
    }

    @Test
    fun `up to five parts, each stands well apart from the next`() {
        onEachTheme {
            for (count in 2..5) {
                partGreys(count).zipWithNext { larger, smaller ->
                    contrast(larger, smaller) shouldBeGreaterThanOrEqual WellApart
                }
            }
        }
    }

    @Test
    fun `a chart with no parts has no greys`() {
        partGreys(0).shouldBeEmpty()
    }

    private fun onEachTheme(check: (panels: List<Color>) -> Unit) {
        for (dark in listOf(false, true)) {
            ColorMode.dark = dark
            check(if (dark) listOf(CardDark, MediumBlack) else listOf(MediumWhite))
        }
    }

    private companion object {
        const val GraphicsContrast = 3.0

        // Of the greys the parts of the sample month had of their own, the nearest were 1.05 apart.
        const val WellApart = 1.15
    }
}

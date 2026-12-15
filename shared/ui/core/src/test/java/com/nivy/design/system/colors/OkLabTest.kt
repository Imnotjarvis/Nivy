package com.nivy.design.system.colors

import androidx.compose.ui.graphics.Color
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Test

/** sRGB colors to OkLab and back, in doubles, as the buckets' shades are worked out in it. */
class OkLabTest {
    @Test
    fun `a color goes to OkLab and back within a step a channel`() {
        for (color in Colors) {
            // given
            val srgb = color.toSrgb()

            // when
            val back = srgb.toOkLab().toSrgb()

            // then
            withClue(color.toString()) {
                back.red shouldBe (srgb.red plusOrMinus Step)
                back.green shouldBe (srgb.green plusOrMinus Step)
                back.blue shouldBe (srgb.blue plusOrMinus Step)
            }
        }
    }

    @Test
    fun `pure red is where OkLab's reference puts it`() {
        // given
        val red = Color(0xFFFF0000).toSrgb()

        // when
        val lab = red.toOkLab()

        // then
        lab.l shouldBe (0.627955 plusOrMinus Published)
        lab.a shouldBe (0.224863 plusOrMinus Published)
        lab.b shouldBe (0.125846 plusOrMinus Published)
    }

    private companion object {
        // A channel's step: one of 255.
        const val Step = 1 / 255.0

        // OkLab's reference values are given to six decimals.
        const val Published = 0.000001

        // Black, white, a grey, the primaries, and the palettes' and a wallpaper's accents.
        val Colors = listOf(
            Color(0xFF000000),
            Color(0xFFFFFFFF),
            Color(0xFF808080),
            Color(0xFFFF0000),
            Color(0xFF00FF00),
            Color(0xFF0000FF),
            Color(0xFF3F3D9B),
            Color(0xFF6866D4),
            Color(0xFF1B73D5),
            Color(0xFFAF4DA9),
            Color(0xFFA86300),
            Color(0xFF617689),
            Color(0xFF9FD67F),
        )
    }
}

package com.nivy.wallet.ui.theme.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Density
import com.nivy.base.model.BottomBarStyle
import com.nivy.ui.testing.PxPerDp
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * The classic bar hides once the page has scrolled 24 dp down and comes back once it has scrolled 12 dp
 * up, counted from where the page last turned; a pull past the top brings it back at once. Driven
 * through its connection as a page's scrolling reaches it, on a screen of 3.5 px a dp.
 */
class BottomBarScrollTest {
    private val bar = BottomBarScroll(Density(PxPerDp.toFloat()), BottomBarStyle.CLASSIC)

    @Test
    fun `23 dp down the bar stays, 24 hide it`() {
        // when
        down(23f)

        // then
        bar.shown shouldBe true

        // when
        down(1f)

        // then
        bar.shown shouldBe false
    }

    @Test
    fun `a turn starts the count over`() {
        // when: down, then up a little, then down again
        down(20f)
        up(1f)
        down(20f)

        // then
        bar.shown shouldBe true

        // when
        down(4f)

        // then
        bar.shown shouldBe false

        // when: up, then down a little, then up again
        up(10f)
        down(1f)
        up(10f)

        // then
        bar.shown shouldBe false

        // when
        up(2f)

        // then
        bar.shown shouldBe true
    }

    @Test
    fun `12 dp up show it`() {
        // given
        down(24f)

        // when
        up(11f)

        // then
        bar.shown shouldBe false

        // when
        up(1f)

        // then
        bar.shown shouldBe true
    }

    @Test
    fun `a pull past the top shows it at once`() {
        // given
        down(24f)

        // when
        pastTheEnd(1f)

        // then
        bar.shown shouldBe true
    }

    @Test
    fun `nothing consumed changes nothing`() {
        // given
        down(20f)

        // when: pushed on past the page's end, and not moved at all
        pastTheEnd(-100f)
        bar.connection.onPostScroll(Offset.Zero, Offset.Zero, NestedScrollSource.UserInput)

        // then: shown, with the count where it was
        bar.shown shouldBe true
        down(4f)
        bar.shown shouldBe false

        // when
        pastTheEnd(-100f)

        // then
        bar.shown shouldBe false
    }

    @Test
    fun `the bar takes none of the page's scrolling`() {
        // when
        val taken = listOf(down(30f), up(30f), pastTheEnd(30f))

        // then
        taken shouldBe List(3) { Offset.Zero }
    }

    @Test
    fun `show() shows it and starts the count over`() {
        // given
        down(24f)

        // when
        bar.show()

        // then
        bar.shown shouldBe true

        // given: most of the way to hiding
        down(20f)

        // when
        bar.show()
        down(20f)

        // then: counted from the start again
        bar.shown shouldBe true
        down(4f)
        bar.shown shouldBe false
    }

    @Test
    fun `with touch exploration on, nothing hides it`() {
        // given
        bar.touchExploration = true

        // when
        down(100f)

        // then
        bar.shown shouldBe true
    }

    @Test
    fun `touch exploration turned on shows it, and off lets it hide again`() {
        // given
        down(24f)

        // when
        bar.touchExploration = true

        // then
        bar.shown shouldBe true

        // when
        bar.touchExploration = false
        down(24f)

        // then
        bar.shown shouldBe false
    }

    @Test
    fun `kept shown, as while its menu is open, nothing hides it`() {
        // given
        down(24f)

        // when
        bar.keepShown = true

        // then
        bar.shown shouldBe true
        down(100f)
        bar.shown shouldBe true

        // when
        bar.keepShown = false
        down(24f)

        // then
        bar.shown shouldBe false
    }

    // The page scrolled [dp] down, the finger going up, or up: all of it, as the page consumed it.
    private fun down(dp: Float) = scrolled(-dp)

    private fun up(dp: Float) = scrolled(dp)

    private fun scrolled(dp: Float) =
        bar.connection.onPostScroll(Offset(0f, px(dp)), Offset.Zero, NestedScrollSource.UserInput)

    // [dp] the page couldn't scroll: past its top, pulled down, or past its end, pushed on.
    private fun pastTheEnd(dp: Float) =
        bar.connection.onPostScroll(Offset.Zero, Offset(0f, px(dp)), NestedScrollSource.UserInput)

    private fun px(dp: Float) = dp * PxPerDp.toFloat()
}

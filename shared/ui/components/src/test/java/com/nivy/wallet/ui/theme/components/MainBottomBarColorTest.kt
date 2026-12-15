package com.nivy.wallet.ui.theme.components

import com.nivy.base.model.ColorPalette
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.colors
import com.nivy.wallet.data.model.MainTab
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test

/**
 * A selected tab is a state, so every tab of the main bar takes the accent, whichever palette's.
 */
class MainBottomBarColorTest {
    @After
    fun tearDown() {
        ColorMode.dark = false
        ColorMode.palette = ColorPalette.NIVY
    }

    @Test
    fun `every tab takes the accent while it's selected, in light and dark`() {
        val nivy = ColorPalette.NIVY.colors()
        for ((dark, accent) in listOf(false to nivy.accent.light, true to nivy.accent.dark)) {
            // given
            ColorMode.dark = dark

            // when
            val colors = MainTab.entries.map { it.bottomBarColor }

            // then
            colors.forEach { it shouldBe accent }
        }
    }

    @Test
    fun `every tab takes the accent of the palette the settings choose`() {
        // given
        val sunset = ColorPalette.SUNSET.colors()
        ColorMode.palette = ColorPalette.SUNSET

        // when
        val colors = MainTab.entries.map { it.bottomBarColor }

        // then
        colors.forEach { it shouldBe sunset.accent.light }
    }
}

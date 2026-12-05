package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.MainTab
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The main screen's bar, docked along the bottom: the tabs' icons alone, the selected one in its
 * palette color, the + in that color at the bar's end. Pill-shaped, its tabs in a tray beside the
 * +; classic, from edge to edge under a line, with a mark along its top edge above the selected
 * tab; an island, one floating block, the selected tab a block of its tint with its name. Without
 * the phone's bars, which the test would draw over it.
 */
@RunWith(TestParameterInjector::class)
class MainBottomBarPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the bar on each tab`(@TestParameter tab: MainTab) = shot(tab)

    @Test
    fun `snapshot the classic bar on each tab`(@TestParameter tab: MainTab) {
        AppBottomBar.style = BottomBarStyle.CLASSIC
        try {
            shot(tab)
        } finally {
            AppBottomBar.style = BottomBarStyle.PILL
        }
    }

    @Test
    fun `snapshot the island bar on each tab`(@TestParameter tab: MainTab) {
        AppBottomBar.style = BottomBarStyle.ISLAND
        try {
            shot(tab)
        } finally {
            AppBottomBar.style = BottomBarStyle.PILL
        }
    }

    private fun shot(tab: MainTab) {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                // The whole screen, as the main screen gives it.
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    SampleBottomBar(tab = tab)
                }
            }
        }
    }
}

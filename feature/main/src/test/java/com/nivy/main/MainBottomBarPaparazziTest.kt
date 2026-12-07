package com.nivy.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
 * tab; an island, one floating block, the selected tab a block of its tint with its name. The
 * pill-shaped bar over a list of cards: they show around its tray, which stands apart from them.
 * Without the phone's bars, which the test would draw over it.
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

    @Test
    fun `snapshot the bar over a list of cards`() = shot {
        // A list scrolled under the bar: blocks of the cards' color and corners, 16 dp from the
        // screen's sides and 12 dp apart, two passing behind the bar.
        Column(
            modifier = Modifier.fillMaxSize().offset(y = CardsUnderBar).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
        ) {
            repeat(Cards) {
                Spacer(
                    Modifier.fillMaxWidth().height(CardHeight)
                        .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium),
                )
            }
        }
        SampleBottomBar()
    }

    private fun shot(tab: MainTab) = shot { SampleBottomBar(tab = tab) }

    private fun shot(content: @Composable BoxWithConstraintsScope.() -> Unit) {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                // The whole screen, as the main screen gives it.
                BoxWithConstraints(Modifier.fillMaxSize(), content = content)
            }
        }
    }
}

// Four cards, the last one's bottom this far under the screen's: the one before passes behind the
// tray's top.
private const val Cards = 4
private val CardHeight = 120.dp
private val CardsUnderBar = 100.dp

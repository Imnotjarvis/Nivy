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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.model.MainTab
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewQuickAdd
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * The main screen's bar, docked along the bottom: the tabs' icons alone, the selected one in its
 * palette color and nothing else marking it, the + in the accent at the bar's end. Pill-shaped, the
 * tabs and the + nested in one centered 282 dp pill; classic, from edge to edge under
 * a line, the icons mirroring the +. The pill-shaped bar over a list of cards: they show whole around
 * the pill, which stands apart from them, and fade out as far at the screen's bottom edge as at its
 * top. The add menu open on each, over the dim, its end on the bar's, its quick adds under their
 * heading, the heading's Edit 48 dp tall: the row right under it would take a tap any nearer to it.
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
    fun `snapshot the bar over a list of cards`() = shot(statusBar = 32.dp, navigationBar = 24.dp) {
        // A list scrolled halfway: blocks of the cards' color and corners, 16 dp from the screen's
        // sides and 12 dp apart, one passing under its top edge, two behind the bar.
        Column(
            modifier = Modifier.fillMaxSize().offset(y = CardsUnderBar)
                .wrapContentHeight(Alignment.Bottom, unbounded = true).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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

    @Test
    fun `snapshot the add menu with its quick adds`() = shot {
        SampleBottomBar(expanded = true, quickAdds = QuickAdds, baseData = BaseData)
    }

    @Test
    fun `snapshot the classic bar's add menu with its quick adds`() {
        AppBottomBar.style = BottomBarStyle.CLASSIC
        try {
            shot { SampleBottomBar(expanded = true, quickAdds = QuickAdds, baseData = BaseData) }
        } finally {
            AppBottomBar.style = BottomBarStyle.PILL
        }
    }

    private fun shot(tab: MainTab) = shot { SampleBottomBar(tab = tab) }

    // In a window with the phone's bars, for what they change: none, unless a picture gives them.
    private fun shot(
        statusBar: Dp = 0.dp,
        navigationBar: Dp = 0.dp,
        content: @Composable BoxWithConstraintsScope.() -> Unit,
    ) {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            WithNavigationBar(navigationBar, statusBar) {
                NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                    // The whole screen, as the main screen gives it.
                    BoxWithConstraints(Modifier.fillMaxSize(), content = content)
                }
            }
        }
    }
}

// Cards from over the screen's top edge to this far under its bottom one, a card under each fade: the
// one before the last passes behind the pill's top.
private const val Cards = 8
private val CardHeight = 120.dp
private val CardsUnderBar = 75.dp

private val Bank = previewAccount("Main Bank", Palette.Blue3, icon = "bank", currency = "EUR", id = UUID(0, 1))
private val Cash = previewAccount("Cash", Palette.Green, icon = "cash", currency = "EUR", id = UUID(0, 2))
private val Savings = previewAccount("Savings", Palette.Purple1, icon = "safe", currency = "EUR", id = UUID(0, 3))
private val Transport = previewCategory("Transport", Palette.Blue, "transport", id = UUID(0, 11))
private val Bar = previewCategory("Bar", Palette.Orange3, "coffee", id = UUID(0, 12))
private val EatingOut = previewCategory("Eating out", Palette.Red3, "restaurant", id = UUID(0, 13))
private val Salary = previewCategory("Salary", Palette.Green2, "work", id = UUID(0, 14))

private val BaseData = AppBaseData(
    baseCurrency = "EUR",
    accounts = persistentListOf(Bank, Cash, Savings),
    categories = persistentListOf(Transport, Bar, EatingOut, Salary),
)

// Five: expenses with an amount and without, income and a transfer.
private val QuickAdds = persistentListOf(
    previewQuickAdd("Metro", TransactionType.EXPENSE, Bank, 2.2, Transport),
    previewQuickAdd("Coffee", TransactionType.EXPENSE, Cash, 1.3, Bar),
    previewQuickAdd("Lunch", TransactionType.EXPENSE, Bank, null, EatingOut),
    previewQuickAdd("Tips", TransactionType.INCOME, Cash, 20.0, Salary),
    previewQuickAdd("To savings", TransactionType.TRANSFER, Bank, 50.0, null, toAccount = Savings),
)

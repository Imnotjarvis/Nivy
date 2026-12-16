package com.nivy.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.ui.component.BudgetBar
import com.nivy.wallet.ui.component.BudgetLine
import com.nivy.wallet.ui.component.BudgetRow
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.utils.amountAndCode
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Budgets' bars and the lines under them, in a panel and on the page: in light and dark, in both
 * color modes; on a phone 360 dp wide, where the longest lines take two; and right to left.
 */
@RunWith(TestParameterInjector::class)
class BudgetBarsPaparazziTest : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot bars within, at and over their limits, their texts clear of them`(
        @TestParameter theme: PaparazziTheme,
        @TestParameter colors: Colors,
    ) {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            Bars()
        }
    }

    // What's left or over goes under what was spent, still at the end, where the two don't fit side
    // by side: the longest amounts' lines, in the panel and on the page.
    @Test
    fun `snapshot bars on a phone 360 dp wide, the longest lines taking two`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        snapshot(PaparazziTheme.Light) {
            Bars()
        }
    }

    // The bars fill from the right, an over one's gap where its limit falls counted from there, and
    // what was spent is at the right of each line, what's left or over at the left.
    @Test
    fun `snapshot bars right to left`() {
        snapshot(PaparazziTheme.Light) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Bars()
            }
        }
    }

    private companion object {
        // 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp.
        val NarrowPhone = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260)
    }
}

// A budget within its limit, at it, over it a little, over it a lot, and with amounts long enough
// that its line takes two on a narrow phone: in a panel, as Budgets and Balance list them, then on
// the page, as a budget's page draws its bar. The over bars' gap shows however little over they are,
// and no text runs into a bar or into the other text.
@Composable
private fun Bars() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 40.dp, bottom = 16.dp),
    ) {
        ChartPanel(title = "Budgets", legend = {}) {
            Cases.forEachIndexed { index, case ->
                if (index > 0) Spacer(Modifier.height(16.dp))
                BudgetRow(name = case.name, spent = case.spent, limit = case.limit, currency = "EUR")
            }
        }
        Spacer(Modifier.height(24.dp))
        Cases.forEach { case ->
            BudgetBar(case.spent, case.limit, Modifier.padding(horizontal = 8.dp), onPage = true)
            Spacer(Modifier.height(8.dp))
            BudgetLine(
                start = "Of ${amountAndCode(case.limit, "EUR")}",
                spent = case.spent,
                limit = case.limit,
                currency = "EUR",
                background = MaterialTheme.colorScheme.background,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

private class Case(val name: String, val spent: Double, val limit: Double)

private val Cases = listOf(
    Case("Groceries", spent = 118.4, limit = 300.0),
    Case("Rent", spent = 450.0, limit = 450.0),
    Case("Eating out", spent = 50.4, limit = 50.0),
    Case("Taxis", spent = 400.0, limit = 50.0),
    Case("Holiday", spent = 12_345_678.9, limit = 1_000_000.0),
)

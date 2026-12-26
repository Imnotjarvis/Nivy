package com.nivy.budgets.page

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.ui.component.Breakdown
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A budget's page, all of it on one phone as tall as it is, on November 12, 2026: a running month, one
 * over its limit, one that's finished, one with nothing spent; a range of months, and one of years; a
 * budget paid from two accounts, split by either; and, on a phone, the page scrolled to its end. Drawn
 * at twice the size of a dp.
 */
@RunWith(TestParameterInjector::class)
class OneBudgetPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {

    @Test
    fun `snapshot a running month`() = snapshot(loadedPage())

    @Test
    fun `snapshot a running month in minimal colors`() = snapshot(loadedPage(), minimal = true)

    // 318.40 EUR spent of 300.00 EUR: its bar red, the limit a gap in it, and how much it's over, as
    // every month before it is.
    @Test
    fun `snapshot a month over its limit`() = snapshot(loadedPage(budget = foodBudget(amount = 300.0)))

    @Test
    fun `snapshot a finished month`() = snapshot(loadedPage(period = month(9)))

    @Test
    fun `snapshot a month with nothing spent`() = snapshot(loadedPage(period = month(12)))

    // Six months of 400.00 EUR, the last of them running.
    @Test
    fun `snapshot a range of months`() =
        snapshot(loadedPage(period = dates("2026-06-01", "2026-11-30")), height = RangeHeight)

    // From March 14, 2023 on, with that month's first expense before it: that year is cut, this one isn't
    // over, and 2025 is over its 4,800.00 EUR.
    @Test
    fun `snapshot a range of years`() = snapshot(
        loadedPage(
            transactions = listOf(
                spent("2023-03-02", 40.0),
                spent("2023-04-02", 3_410.0),
                spent("2024-05-14", 4_560.0),
                spent("2025-05-20", 5_120.0),
            ) + Food,
            period = dates("2023-03-14", "2026-11-30"),
        ),
        height = RangeHeight,
    )

    @Test
    fun `snapshot a month paid from two accounts`() = snapshot(loadedPage(transactions = FromTwoAccounts))

    // With a dinner paid for others left out of the statistics: its note under the budget's line.
    @Test
    fun `snapshot a month by account, with an expense left out`() = snapshot(
        loadedPage(
            transactions = FromTwoAccounts +
                spent("2026-11-05", 250.0, EatingOut, "Team dinner", account = Cash, leftOut = true),
            breakdown = Breakdown.Accounts,
        )
    )

    // On a phone, its end 24 dp over the navigation bar, and the total in the header's place of the name.
    @Test
    fun `snapshot a page scrolled to its end`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        snapshot(theme) {
            WithNavigationBar(height = 48.dp) {
                OnNovember12(dark = theme == PaparazziTheme.Dark) {
                    UI(loadedPage(), listState = rememberLazyListState(initialFirstVisibleItemIndex = LastItem))
                }
            }
        }
    }

    private fun snapshot(state: BudgetPageState, minimal: Boolean = false, height: Int = MonthHeight) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = height))
        snapshot(theme, minimal) {
            OnNovember12(dark = theme == PaparazziTheme.Dark) { UI(state) }
        }
    }

    private companion object {
        // As tall, in pixels, as the longest page of a month, and of a range.
        const val MonthHeight = 3600
        const val RangeHeight = 6200

        // Past any page's last item: the list stops at its end.
        const val LastItem = 100

        val FromTwoAccounts = EarlierFood + listOf(
            spent("2026-11-03", 66.0, EatingOut, "Sushi", account = Cash),
            spent("2026-11-07", 150.2, Groceries, "Weekly shop"),
            spent("2026-11-12", 64.2, Groceries, "Supermarket"),
            spent("2026-11-12", 38.0, EatingOut, "Pizza night", account = Cash),
        )
    }
}

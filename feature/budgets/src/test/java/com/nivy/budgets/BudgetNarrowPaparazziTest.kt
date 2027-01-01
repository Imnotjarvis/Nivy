package com.nivy.budgets

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.Theme
import com.nivy.budgets.buckets.BucketsSheet
import com.nivy.data.preferences.BucketsSettings
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.split.Carried
import com.nivy.ui.testing.phoneAt2x
import com.nivy.ui.testing.releaseComposeMainDispatcher
import com.nivy.ui.testing.rememberScrolledToEnd
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.split.Investments
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth
import java.util.Locale
import java.util.UUID

/**
 * The Budget tab's page, also with transactions left out of the statistics and on the month's 4th, and
 * the buckets' sheet on a phone 360 dp wide, as many are, and the sheet's month picker on one 320 dp
 * wide too, with amounts in the thousands: the longest names, amounts and notes all keep their room.
 * Drawn at twice the size of a dp, as the whole page is.
 */
class BudgetNarrowPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = narrowPhone(height = 4500),
        showSystemUi = false,
        useDeviceResolution = true,
        maxPercentDifference = 0.005,
    )

    // A salary of 6,500: bills, investments and what's set aside each over a thousand, 2,340 of
    // spending money, and 1,250 of it bought by card and charged on the 20th.
    private val split = SampleSplit.copy(
        salary = 6500.0,
        bills = SampleSplit.bills.copy(paid = 1465.0),
        investments = Investments(moved = 1300.0, planned = 0.0, accounts = persistentListOf("Broker")),
        setAside = 1300.0,
        chargedLaterByDay = List(15) { if (it == 4) 1250.0 else 0.0 }.toImmutableList(),
        whereItWent = (listOf(sampleSpend("Shopping", 1250.0, Palette.Purple1)) + SampleSplit.whereItWent)
            .toImmutableList(),
    )
    private val state = SampleBudgetState.copy(
        split = split,
        buckets = BucketsSettings(salary = split.salary, setAside = split.setAside, share = 0.2),
    )

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `snapshot the whole page on a narrow phone`() {
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false) {
                BudgetScreenUiTest(isDark = false, state = state)
            }
        }
    }

    // The salary taken from the month's income, with income, a bill and moves into and out of the
    // broker left out of the statistics: each row's name keeps to one line beside its amount.
    @Test
    fun `snapshot the whole page with transactions left out on a narrow phone`() {
        val leftOut = LeftOut(
            spending = 10_000.0,
            bills = 120.0,
            income = 10_000.0,
            invested = 500.0,
            withdrawn = 250.0,
        )
        val fromIncome = state.copy(
            split = split.copy(fromIncome = true, leftOut = leftOut),
            buckets = state.buckets.copy(fromIncome = true),
        )
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false) {
                BudgetScreenUiTest(isDark = false, state = fromIncome)
            }
        }
    }

    // On the 4th "Today" is where the month's first date would be, which gives way to it.
    @Test
    fun `snapshot the fourth of the month on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = narrowPhone(height = 1600))
        val fourth = SampleSplit.copy(spentByDay = SampleSplit.spentByDay.take(4).toImmutableList())
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false) {
                BudgetScreenUiTest(isDark = false, state = SampleBudgetState.copy(split = fourth))
            }
        }
    }

    @Test
    fun `snapshot the buckets' sheet on a narrow phone`() = sheetShot {
        BucketsSheet(
            id = UUID(0, 1),
            split = split,
            buckets = state.buckets,
            firstMonth = SampleBudgetState.firstMonth,
            currency = "EUR",
            dismiss = {},
            onSave = {},
        )
    }

    // Carrying over from November of last year: 1,430 saved from then to October, the longest the
    // months and amounts are written.
    @Test
    fun `snapshot the running month carrying over on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = narrowPhone(height = 1600))
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false) {
                BudgetScreenUiTest(
                    isDark = false,
                    state = state.copy(
                        buckets = state.buckets.copy(carrySince = YearMonth.of(2025, 11)),
                        carried = Carried(1_430.0, YearMonth.of(2025, 11)),
                    ),
                )
            }
        }
    }

    // The month picked a year before, its pill with the year beside the note: scrolled to the sheet's
    // end, where the Carry over line is.
    @Test
    fun `snapshot the buckets' sheet carrying over on a narrow phone`() = sheetShot {
        BucketsSheet(
            id = UUID(0, 1),
            split = split,
            buckets = state.buckets.copy(carrySince = YearMonth.of(2025, 11)),
            firstMonth = SampleBudgetState.firstMonth,
            currency = "EUR",
            dismiss = {},
            onSave = {},
            scrollState = rememberScrolledToEnd(),
        )
    }

    // The month picker open in place under Carry over, the month picked a year before: too narrow for
    // the longest whole names, the months go by their short names.
    @Test
    fun `snapshot the carry-over picker with a month picked on a narrow phone`() = pickerShot(YearMonth.of(2025, 11))

    // Stepped back to last year, the first one offered, June picked on this year.
    @Test
    fun `snapshot the carry-over picker on an earlier year on a narrow phone`() =
        pickerShot(YearMonth.of(2026, 6), year = 2025)

    @Test
    fun `snapshot the carry-over picker with Off picked on a narrow phone`() = pickerShot(null)

    // On a phone 320 dp wide, the month picked a year before no longer fits beside the note: it goes
    // under it, at the line's start, the note whole.
    @Test
    fun `snapshot the carry-over picker on a 320 dp phone`() = pickerShot(YearMonth.of(2025, 11), width = 640)

    private fun pickerShot(since: YearMonth?, year: Int? = null, width: Int = 720) = sheetShot(width) {
        SheetWithPickerOpen(since = since, year = year, split = split)
    }

    // The tab with [sheet] over it, on a phone [width] pixels wide. A sheet makes room for its row of
    // buttons once that's measured, so Compose is let compose again first, whatever the tests before
    // left queued, as PaparazziScreenshotTest does.
    private fun sheetShot(width: Int = 720, sheet: @Composable BoxWithConstraintsScope.() -> Unit) {
        paparazzi.unsafeUpdateConfig(deviceConfig = narrowPhone(height = 1600, width = width))
        releaseComposeMainDispatcher()
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false) {
                NivyPreview(Theme.LIGHT, timeProvider = SampleToday) {
                    UI(state = state)
                    sheet()
                }
            }
        }
    }

    private fun narrowPhone(height: Int, width: Int = 720) = phoneAt2x(width = width, height = height)
}

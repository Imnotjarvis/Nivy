package com.nivy.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.budgets.buckets.BucketsSheet
import com.nivy.budgets.buckets.SpendingMoneyLeftPanel
import com.nivy.budgets.buckets.WhereItWentPanel
import com.nivy.budgets.range.EarlierSalary
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.split.Carried
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.split.Bills
import com.nivy.wallet.domain.pure.split.DueBill
import com.nivy.wallet.domain.pure.split.Investments
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * The Budget tab on the sample month, with purchases charged later in it, the next month before it
 * starts, before a salary is set, with neither a salary nor a budget, a month before its income comes
 * in, with a salary before it to plan from and without, a finished month, with its income and with
 * none, one that went over, a month that starts on the 25th, carrying over what the months before
 * didn't spend, spending money left with a day held, where it went with a long category name, and the
 * buckets' sheet, also edited, and with its month picker open: in light and dark. The sheets keep
 * clear of a 3-button navigation bar, as on a phone.
 */
@RunWith(TestParameterInjector::class)
class BudgetScreenPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot Budget Screen`() {
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark)
        }
    }

    // 60 bought by card and charged on the 20th, 40 on the 25th: the line continues, lighter.
    @Test
    fun `snapshot purchases charged later in the month`() {
        val split = SampleSplit.copy(
            chargedLaterByDay = List(15) {
                when (it) {
                    4 -> 60.0
                    9 -> 40.0
                    else -> 0.0
                }
            }.toImmutableList(),
            whereItWent = persistentListOf(
                sampleSpend("Groceries", 118.40, Palette.Green2),
                sampleSpend("Shopping", 100.0, Palette.Purple1),
                sampleSpend("Eating out", 62.30, Palette.Orange),
                sampleSpend("Leisure", 24.0, Palette.Yellow),
                sampleSpend("Transport", 14.50, Palette.Blue),
            ),
        )
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark, SampleBudgetState.copy(split = split))
        }
    }

    // December before it starts: 100 bought by card in November, charged on the 3rd.
    @Test
    fun `snapshot the next month before it starts`() {
        val december = TimePeriod(month = Month.fromMonthValue(12), year = 2026)
        val split = SampleSplit.copy(
            bills = Bills(
                paid = 0.0,
                due = persistentListOf(
                    DueBill(LocalDate.of(2026, 12, 1), "Rent", "Main Bank", 400.0),
                    DueBill(LocalDate.of(2026, 12, 5), "Phone", "Main Bank", 25.0),
                    DueBill(LocalDate.of(2026, 12, 10), "Internet", "Main Bank", 40.0),
                    DueBill(LocalDate.of(2026, 12, 20), "Gym", "Main Bank", 35.0),
                    DueBill(LocalDate.of(2026, 12, 22), "Electricity", "Main Bank", 60.0),
                ),
            ),
            investments = Investments(moved = 0.0, planned = 300.0, accounts = persistentListOf("Broker")),
            firstDay = LocalDate.of(2026, 12, 1),
            days = 31,
            current = false,
            spentByDay = persistentListOf(),
            chargedLaterByDay = List(31) { if (it == 2) 100.0 else 0.0 }.toImmutableList(),
            whereItWent = persistentListOf(sampleSpend("Shopping", 100.0, Palette.Purple1)),
        )
        val state = SampleBudgetState.copy(
            budgets = SampleBudgetState.budgets.map { it.copy(spentAmount = 0.0) }.toImmutableList(),
            split = split,
            timeRange = FromToTimeRange(
                from = Instant.parse("2026-12-01T00:00:00Z"),
                to = Instant.parse("2026-12-31T23:59:59Z"),
            ),
            period = december,
            contentPeriod = december,
        )
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark, state)
        }
    }

    // June to October didn't spend 430 of their spending money: with November's 520.80, 950.80.
    @Test
    fun `snapshot the running month carrying over what the months before didn't spend`() {
        val state = SampleBudgetState.copy(carrySince = June, carried = Carried(430.0, June))
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark, state)
        }
    }

    // June to October went 600 over in all: more than November has left.
    @Test
    fun `snapshot the running month carrying over what the months before went over`() {
        val state = SampleBudgetState.copy(carrySince = June, carried = Carried(-600.0, June))
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark, state)
        }
    }

    @Test
    fun `snapshot before a salary is set`() {
        val state = SampleBudgetState.copy(
            split = SampleSplit.copy(salary = 0.0, setAside = 0.0),
            setAsideShare = null,
        )
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark, state)
        }
    }

    // Neither a salary nor a budget yet: the way to set up the buckets, and to add a budget.
    @Test
    fun `snapshot no budgets and no salary`() {
        val state = SampleBudgetState.copy(
            budgets = persistentListOf(),
            split = SampleSplit.copy(salary = 0.0, setAside = 0.0),
            setAsideShare = null,
        )
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark, state)
        }
    }

    // October over, its salary in: the sample's 219.20 spent in its first half, then nothing.
    @Test
    fun `snapshot a finished month`() {
        val october = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
        val split = SampleSplit.copy(
            bills = Bills(paid = 560.0, due = persistentListOf()),
            firstDay = LocalDate.of(2026, 10, 1),
            days = 31,
            current = false,
            spentByDay = (SampleSplit.spentByDay + List(16) { 0.0 }).toImmutableList(),
            chargedLaterByDay = persistentListOf(),
        )
        val state = SampleBudgetState.copy(
            split = split,
            timeRange = FromToTimeRange(
                from = Instant.parse("2026-10-01T00:00:00Z"),
                to = Instant.parse("2026-10-31T23:59:59Z"),
            ),
            period = october,
            contentPeriod = october,
        )
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark, state)
        }
    }

    // October over, 836.00 spent of its 740.00 of spending money: 96.00 over.
    @Test
    fun `snapshot a finished month that went over`() {
        val october = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
        // The sample's 219.20 in the first half, then 400.00 on the 20th and 216.80 on the 26th.
        val secondHalf = List(16) { mapOf(4 to 400.0, 10 to 216.8)[it] ?: 0.0 }
        val split = SampleSplit.copy(
            bills = Bills(paid = 560.0, due = persistentListOf()),
            firstDay = LocalDate.of(2026, 10, 1),
            days = 31,
            current = false,
            spentByDay = (SampleSplit.spentByDay + secondHalf).toImmutableList(),
            chargedLaterByDay = persistentListOf(),
        )
        val state = SampleBudgetState.copy(
            split = split,
            timeRange = FromToTimeRange(
                from = Instant.parse("2026-10-01T00:00:00Z"),
                to = Instant.parse("2026-10-31T23:59:59Z"),
            ),
            period = october,
            contentPeriod = october,
        )
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark, state)
        }
    }

    // Months that start on the 25th: the one running on the 15th, from October 25 to November 24,
    // the sample's 219.20 spent from November 1 to today.
    @Test
    fun `snapshot a month that starts on the 25th`() {
        val october = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
        val split = SampleSplit.copy(
            firstDay = LocalDate.of(2026, 10, 25),
            days = 31,
            spentByDay = (List(7) { 0.0 } + SampleSplit.spentByDay).toImmutableList(),
            chargedLaterByDay = List(22) { 0.0 }.toImmutableList(),
        )
        val state = SampleBudgetState.copy(
            split = split,
            timeRange = FromToTimeRange(
                from = Instant.parse("2026-10-25T00:00:00Z"),
                to = Instant.parse("2026-11-24T23:59:59Z"),
            ),
            period = october,
            contentPeriod = october,
        )
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark, state, startDayOfMonth = 25)
        }
    }

    // A category's name too long for one line beside its amount and share.
    @Test
    fun `snapshot where it went with a long category name`() {
        val split = SampleSplit.copy(
            whereItWent = persistentListOf(
                sampleSpend("Groceries", 118.40, Palette.Green2),
                sampleSpend("Subscriptions and memberships", 62.30, Palette.Purple1),
                sampleSpend("Leisure", 24.0, Palette.Yellow),
                sampleSpend("Transport", 14.50, Palette.Blue),
            ),
        )
        snapshot(theme) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT, timeProvider = SampleToday) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 24.dp)) {
                    WhereItWentPanel(split, currency = "EUR")
                }
            }
        }
    }

    // The salary taken from each month's income, none come in yet, nor in a month before: 20% of
    // nothing is set aside, and the split folds to a note.
    @Test
    fun `snapshot a month before its income comes in`() {
        val state = SampleBudgetState.copy(
            split = SampleSplit.copy(salary = 0.0, setAside = 0.0, fromIncome = true),
            salaryFromIncome = true,
        )
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark, state)
        }
    }

    // The same month, October's 2,000 come in before it: the split is planned from it, 740.00 of
    // spending money with 520.80 left.
    @Test
    fun `snapshot a month before its income comes in planned from the salary before it`() {
        val state = SampleBudgetState.copy(
            split = SampleSplit.copy(salary = 0.0, setAside = 0.0, fromIncome = true),
            salaryFromIncome = true,
            earlierSalary = EarlierSalary(YearMonth.of(2026, 10), 2_000.0),
        )
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark, state)
        }
    }

    // October over, the salary taken from each month's income and none came in: nothing waits for it,
    // and the split lists what went out.
    @Test
    fun `snapshot a finished month with no income`() {
        val october = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
        val split = SampleSplit.copy(
            salary = 0.0,
            setAside = 0.0,
            fromIncome = true,
            bills = Bills(paid = 560.0, due = persistentListOf()),
            firstDay = LocalDate.of(2026, 10, 1),
            days = 31,
            current = false,
            // The sample's 219.20, spent in the first half.
            spentByDay = (SampleSplit.spentByDay + List(16) { 0.0 }).toImmutableList(),
            chargedLaterByDay = persistentListOf(),
        )
        val state = SampleBudgetState.copy(
            split = split,
            salaryFromIncome = true,
            timeRange = FromToTimeRange(
                from = Instant.parse("2026-10-01T00:00:00Z"),
                to = Instant.parse("2026-10-31T23:59:59Z"),
            ),
            period = october,
            contentPeriod = october,
        )
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark, state)
        }
    }

    // A finger on November 9th: what was left after it, over the line, the panel as tall.
    @Test
    fun `snapshot spending money left with a day held`() {
        snapshot(theme) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT, timeProvider = SampleToday) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 24.dp)) {
                    SpendingMoneyLeftPanel(SampleSplit, currency = "EUR", carry = null, held = 9)
                }
            }
        }
    }

    // What's set aside as 20%, with the amount it comes to under it.
    @Test
    fun `snapshot the buckets' sheet`() {
        sheetShot {
            BucketsSheet(
                id = UUID(0, 1),
                split = SampleSplit,
                setAsideShare = 0.2,
                salary = SampleSplit.salary,
                fromIncome = false,
                carrySince = null,
                firstMonth = SampleBudgetState.firstMonth,
                currency = "EUR",
                dismiss = {},
                onSave = {},
            )
        }
    }

    // What's set aside raised from the saved 20% to 25% before Save: 500 of the salary, and what's
    // left a day with what it was.
    @Test
    fun `snapshot the buckets' sheet edited`() {
        sheetShot {
            BucketsSheet(
                id = UUID(0, 1),
                split = SampleSplit,
                setAsideShare = 0.25,
                salary = SampleSplit.salary,
                fromIncome = false,
                carrySince = null,
                firstMonth = SampleBudgetState.firstMonth,
                currency = "EUR",
                dismiss = {},
                onSave = {},
            )
        }
    }

    // The salary taken from the month's income, 2,150 so far: its 20% set aside follows it.
    @Test
    fun `snapshot the buckets' sheet with the salary from each month's income`() {
        sheetShot {
            BucketsSheet(
                id = UUID(0, 1),
                split = SampleSplit.copy(income = 2_150.0),
                setAsideShare = 0.2,
                salary = SampleSplit.salary,
                fromIncome = true,
                carrySince = null,
                firstMonth = SampleBudgetState.firstMonth,
                currency = "EUR",
                dismiss = {},
                onSave = {},
            )
        }
    }

    // Carrying over from June: its pill picked, the row showing it.
    @Test
    fun `snapshot the buckets' sheet carrying over from a month picked`() {
        sheetShot {
            BucketsSheet(
                id = UUID(0, 1),
                split = SampleSplit,
                setAsideShare = 0.2,
                salary = SampleSplit.salary,
                fromIncome = false,
                carrySince = YearMonth.of(2026, 6),
                firstMonth = SampleBudgetState.firstMonth,
                currency = "EUR",
                dismiss = {},
                onSave = {},
            )
        }
    }

    // The month picker open in place under Carry over, carrying over from June: this year's months to
    // November, December still to come and not to pick, Off outlined.
    @Test
    fun `snapshot the carry-over picker with a month picked`() {
        pickerShot(since = June)
    }

    // Stepped back to last year, the first one offered: its back arrow greyed, June picked on the year
    // after, as the line under the year says.
    @Test
    fun `snapshot the carry-over picker on an earlier year`() {
        pickerShot(since = June, year = 2025)
    }

    // Carrying over off: Off filled, the picker on the running year.
    @Test
    fun `snapshot the carry-over picker with Off picked`() {
        pickerShot(since = null)
    }

    // The sheet with the picker open in it, scrolled to its end, the first transaction paid in January
    // of last year.
    private fun pickerShot(since: YearMonth?, year: Int? = null) = sheetShot {
        SheetWithPickerOpen(since = since, year = year)
    }

    // The tab with [sheet] over it, in a window whose navigation bar is one of three buttons. The
    // window has the bar's height before the preview composes what it holds, once it's measured, as
    // a phone's has it from the start: a sheet's foot, as tall as its row of buttons clear of the bar,
    // is right from the sheet's first frame, and a sheet scrolled to its end is at it in the frames a
    // picture is drawn in, whether or not a test ran before.
    private fun sheetShot(sheet: @Composable BoxWithConstraintsScope.() -> Unit) {
        snapshot(theme) {
            WithNavigationBar(height = 48.dp) {
                NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT, timeProvider = SampleToday) {
                    UI(state = SampleBudgetState)
                    sheet()
                }
            }
        }
    }

    private companion object {
        val June: YearMonth = YearMonth.of(2026, 6)
    }
}

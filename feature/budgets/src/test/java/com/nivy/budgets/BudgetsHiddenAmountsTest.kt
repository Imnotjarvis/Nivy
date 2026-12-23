package com.nivy.budgets

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.budgets.buckets.BucketsSheet
import com.nivy.budgets.buckets.SpendingMoneyLeftPanel
import com.nivy.budgets.insights.LentBucketsHeld
import com.nivy.budgets.insights.LentSalaryBars
import com.nivy.budgets.insights.LentSpendingLeft
import com.nivy.budgets.insights.bucketsHeldShown
import com.nivy.budgets.insights.salaryBarsShown
import com.nivy.budgets.insights.spendingLeftShown
import com.nivy.budgets.range.BudgetRange
import com.nivy.budgets.range.EarlierSalary
import com.nivy.data.model.Budget
import com.nivy.domain.usecase.split.Carried
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * While the app hides its amounts, none reads on the Budgets tab, over a month or a longer period, on
 * the panels it lends an answer or in its sheets, except the one typed in a sheet.
 */
@RunWith(TestParameterInjector::class)
class BudgetsHiddenAmountsTest : HiddenAmountsTest() {
    /** The tab as its pictures show it: a month in its states, then longer periods. */
    enum class Page(internal val state: BudgetScreenState) {
        Month(SampleBudgetState),
        ChargedLater(month(ChargedLaterSplit)),
        LeftOutOfStatistics(month(SampleSplit.copy(leftOut = Everything))),
        CarryingOver(SampleBudgetState.copy(carrySince = June, carried = Carried(430.0, June))),
        CarryingWhatWentOver(SampleBudgetState.copy(carrySince = June, carried = Carried(-600.0, June))),
        FromIncome(month(SampleSplit.copy(fromIncome = true, income = 2_150.0)).copy(salaryFromIncome = true)),
        BeforeItsIncome(month(NoIncomeYet).copy(salaryFromIncome = true)),
        PlannedFromAnEarlierSalary(
            month(NoIncomeYet).copy(
                salaryFromIncome = true,
                earlierSalary = EarlierSalary(YearMonth.of(2026, 10), 2_000.0),
            )
        ),
        Range(SampleRangeState),
        RangeWithTransactionsLeftOut(range(SampleRange.copy(leftOut = Everything))),
        RangeBelowZero(range(SummerAwayRange)),
        Years(
            sampleRangeState(
                sampleRange(LocalDate.of(2017, 1, 1), LocalDate.of(2026, 12, 31)),
                LocalDate.of(2017, 1, 1),
                LocalDate.of(2026, 12, 31),
            )
        ),
    }

    @Test
    fun `no amount reads on the tab`(@TestParameter page: Page) {
        amountsLeftOn { BudgetScreenUiTest(isDark = false, state = page.state) } shouldBe emptySet()

        // It's still all there, its amounts hidden.
        words.any { "****" in it } shouldBe true
    }

    @Test
    fun `a day held on the spending money's chart hides what was left`() {
        amountsLeftOn {
            NivyPreview(timeProvider = SampleToday) {
                SpendingMoneyLeftPanel(SampleSplit, currency = "EUR", carry = null, held = 9)
            }
        } shouldBe emptySet()
    }

    @Test
    fun `the panels lent to an answer hide theirs`() {
        val held = checkNotNull(bucketsHeldShown(SampleRange, "EUR", startDayOfMonth = 1))
        val salary =
            checkNotNull(salaryBarsShown(SummerAwayRange, "EUR", startDayOfMonth = 1, salaryFromIncome = false))
        val left = checkNotNull(spendingLeftShown(ChargedLaterSplit, "EUR"))

        amountsLeftOn {
            NivyPreview(timeProvider = SampleToday) {
                Column {
                    LentBucketsHeld(held)
                    LentSalaryBars(salary)
                    LentSpendingLeft(left)
                }
            }
        } shouldBe emptySet()

        words.any { "built up since June" in it } shouldBe true
    }

    @Test
    fun `a budget's dialog hides its saved amount, and shows the one typed`() {
        amountsLeftOn { Sheet { BudgetDialog(Groceries) } } shouldBe emptySet()
        said shouldContain "Hidden"

        // when
        AmountPrivacy.hidden = true
        tapThrough(tapNamed("Hidden"), tap("7"), tap("7"), tap("Enter")) { Sheet { BudgetDialog(Groceries) } }

        // then
        words shouldContain "77.00 EUR"
    }

    @Test
    fun `a new budget's amount shows`() {
        AmountPrivacy.hidden = true

        // when
        tapThrough { Sheet { BudgetDialog(budget = null) } }

        // then
        words shouldContain "0.00 EUR"

        // when
        tapThrough(tap("0.00 EUR"), tap("7"), tap("7"), tap("Enter")) { Sheet { BudgetDialog(budget = null) } }

        // then
        words shouldContain "77.00 EUR"
    }

    @Test
    fun `the buckets' sheet hides its amounts as it opens`(
        @TestParameter fromIncome: Boolean,
        @TestParameter asShare: Boolean,
    ) {
        amountsLeftOn {
            Sheet { Buckets(share = 0.2.takeIf { asShare }, fromIncome = fromIncome) }
        } shouldBe emptySet()

        words shouldContain "**** EUR"
    }

    @Test
    fun `a salary typed in the sheet shows, with what its share comes to, and the rest stays hidden`() {
        AmountPrivacy.hidden = true

        // when: the salary, the one amount to tap while what's set aside is a share
        tapThrough(tap("**** EUR"), tap("3"), tap("0"), tap("0"), tap("0"), tap("Enter")) {
            Sheet { Buckets(share = 0.2) }
        }

        // then: the bills, the investments and the spending money left
        words.filter { it.endsWith(" EUR") } shouldContainExactlyInAnyOrder
            listOf("3,000.00 EUR", "600.00 EUR", "**** EUR", "**** EUR", "**** EUR")
    }

    @Test
    fun `an amount set aside typed in the sheet shows, and nothing else`() {
        AmountPrivacy.hidden = true

        tapThrough(tap("**** EUR"), tap("4"), tap("5"), tap("0"), tap("Enter")) { Sheet { Buckets(share = null) } }

        // The salary and the other three buckets.
        words.filter { it.endsWith(" EUR") } shouldContainExactlyInAnyOrder
            listOf("450.00 EUR", "**** EUR", "**** EUR", "**** EUR", "**** EUR")
    }

    @Test
    fun `a share of a hidden salary, switched to its amount in the pad, stays hidden`() {
        AmountPrivacy.hidden = true

        // when: the share's pad switched to the currency, and closed
        tapThrough(tap("20%"), tap("EUR"), closeSheet()) { Sheet { Buckets(share = 0.2) } }

        // then
        words shouldNotContain "400.00 EUR"
        words.count { it == "**** EUR" } shouldBe 5
    }

    @Composable
    private fun BoxWithConstraintsScope.BudgetDialog(budget: Budget?) = BudgetModal(
        modal = BudgetModalData(
            budget = budget,
            baseCurrency = "EUR",
            categories = emptyList(),
            accounts = emptyList(),
            id = UUID(0, 1),
            autoFocusKeyboard = false,
        ),
        onCreate = { _, _, _, _ -> },
        onEdit = {},
        onDelete = {},
        dismiss = {},
    )

    // The buckets' sheet on the sample month, what's set aside a [share] of the salary or an amount.
    @Composable
    private fun BoxWithConstraintsScope.Buckets(share: Double?, fromIncome: Boolean = false) = BucketsSheet(
        id = UUID(0, 1),
        split = SampleSplit.copy(income = 2_150.0),
        setAsideShare = share,
        salary = SampleSplit.salary,
        fromIncome = fromIncome,
        carrySince = null,
        firstMonth = SampleBudgetState.firstMonth,
        currency = "EUR",
        dismiss = {},
        onSave = {},
    )

    @Composable
    private fun Sheet(content: @Composable BoxWithConstraintsScope.() -> Unit) =
        NivyPreview(timeProvider = SampleToday) {
            // The keypad asks the app for a setting of its own, which a preview doesn't have.
            CompositionLocalProvider(LocalInspectionMode provides true) { content() }
        }

    private companion object {
        val June: YearMonth = YearMonth.of(2026, 6)

        val Groceries = SampleBudgetState.budgets.first().budget

        // 60 bought by card and charged on the 20th, 40 on the 25th.
        val ChargedLaterSplit = SampleSplit.copy(
            chargedLaterByDay = List(15) { mapOf(4 to 60.0, 9 to 40.0)[it] ?: 0.0 }.toImmutableList(),
        )

        val NoIncomeYet = SampleSplit.copy(salary = 0.0, setAside = 0.0, fromIncome = true)

        val Everything = LeftOut(
            spending = 10_000.0,
            bills = 120.0,
            income = 10_000.0,
            invested = 500.0,
            withdrawn = 250.0,
        )

        fun month(split: MonthSplit) = SampleBudgetState.copy(split = split)

        fun range(range: BudgetRange) =
            sampleRangeState(range, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 11, 30))
    }
}

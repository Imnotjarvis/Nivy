package com.nivy.budgets

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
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
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.collections.shouldNotContainAnyOf
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * While the app hides its amounts, none reads on the Budgets tab, over a month or a longer period, on
 * the panels it lends an answer or in its sheets, except the one typed in a sheet. While it hides only
 * some, the others read, and nothing beside them tells a hidden one.
 */
@RunWith(TestParameterInjector::class)
class BudgetsHiddenAmountsTest : HiddenAmountsTest() {
    private lateinit var root: RootForTest

    // The tags on the page and the sheet over it when they were last read ([readTags]).
    private var tags: Set<String> = emptySet()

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
        RangeWithNothingInvested(range(NothingInvested)),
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
    fun `with all hidden, what isn't an amount stays on the tab as it was`() {
        amountsLeftOn({ readTags() }, shares = true) { Tab(Page.CarryingWhatWentOver) } shouldContainAll
            setOf("28.0%", "15.0%", "20.0%", "37.0%")
        words shouldContainAll listOf("Over in all", "Nothing", "Even pace")
        tags shouldContainAll MonthCharts

        amountsLeftOn(shares = true) { Tab(Page.RangeBelowZero) } shouldContain "25.9% of salary"
        words shouldContainAll listOf("Over", "Best month", "Tightest month", "Over in Jul, Aug and Sep")
    }

    @Test
    fun `hiding the balances hides nothing on the tab, and with the income as much as the income alone`(
        @TestParameter page: Page,
    ) {
        val shown = amountsLeftOn(hiding = emptySet(), shares = true) { Tab(page) }
        amountsLeftOn(hiding = setOf(BALANCES), shares = true) { Tab(page) } shouldBe shown
        words.none { "****" in it } shouldBe true

        val withoutIncome = amountsLeftOn(hiding = setOf(INCOME), shares = true) { Tab(page) }
        amountsLeftOn(hiding = setOf(BALANCES, INCOME), shares = true) { Tab(page) } shouldBe withoutIncome
    }

    @Test
    fun `hiding the income alone, a month still reads what went out, and no share of the salary`() {
        // when
        val left = amountsLeftOn({ readTags() }, hiding = setOf(INCOME), shares = true) { Tab(Page.Month) }

        // then: spent, by category, the bills and the investments
        left shouldBe setOf("219.20 EUR", "14.61 EUR", "219.20 EUR spent") + MonthSpending + MonthShares +
            setOf("560.00 EUR", "300.00 EUR", "95.00 EUR", "95.00 EUR still due", "-35.00 EUR", "-60.00 EUR") +
            MonthBudgets
        // Nor what would tell what's left from what was spent.
        words shouldContain "of ****\u00A0EUR"
        words shouldNotContain "Even pace"
        words.none { "pace" in it } shouldBe true
        tags shouldNotContainAnyOf MonthCharts
    }

    @Test
    fun `hiding the spending alone, a month still reads the salary, and no share of it`() {
        // when
        val left = amountsLeftOn({ readTags() }, hiding = setOf(SPENDING), shares = true) { Tab(Page.Month) }

        // then: a category's share is of what was spent, and tells nothing beside the salary
        left shouldBe setOf("2,000.00 EUR") + MonthShares
        tags shouldNotContainAnyOf MonthCharts
    }

    @Test
    fun `what's charged later still reads with the income hidden, without its chart`() {
        amountsLeftOn(hiding = setOf(INCOME)) { Tab(Page.ChargedLater) } shouldContain
            "100.00 EUR spent, charged later"
        words shouldNotContain "Charged later"
    }

    @Test
    fun `hiding the income or the spending alone, nothing says that a month is over`(
        @TestParameter("INCOME", "SPENDING") group: AmountGroup,
    ) {
        amountsLeftOn(hiding = setOf(group)) { Tab(Page.CarryingWhatWentOver) }

        words shouldContain "In all"
        words shouldNotContainAnyOf listOf("Over in all", "Nothing")
        // Nor that any of the spending money is left, which would be wrong when none is: two budgets have some.
        words.count { it.endsWith("EUR left") } shouldBe 2
        words.none { "over in" in it } shouldBe true
    }

    @Test
    fun `hiding the income alone, a range still reads what went out, and no share of the salary`() {
        // when
        val left = amountsLeftOn(hiding = setOf(INCOME), shares = true) { Tab(Page.Range) }

        // then: spent, the bills and the investments, in all and a month; then by category and the budgets
        left shouldBe setOf("3,876.40 EUR", "704.80 EUR", "704.80 EUR a month", "3,876.40 EUR spent") +
            setOf("3,107.00 EUR", "517.83 EUR", "517.83 EUR a month", "1,800.00 EUR", "300.00 EUR a month") +
            setOf("1,412.60 EUR", "742.30 EUR", "612.80 EUR", "498.40 EUR", "356.20 EUR", "142.70 EUR", "111.40 EUR") +
            setOf("256.84 EUR a month", "134.96 EUR a month", "111.42 EUR a month", "90.62 EUR a month") +
            setOf("64.76 EUR a month", "25.95 EUR a month", "20.25 EUR a month") + RangeShares +
            setOf("120.00 EUR a month", "150.00 EUR a month")
    }

    @Test
    fun `hiding the income alone, the buckets so far have a chart only of what was invested`() {
        // Each of the range's charts has its months under it.
        fun charts(page: Page, vararg groups: AmountGroup): Int {
            amountsLeftOn(hiding = groups.toSet()) { Tab(page) }
            return words.count { it == "Jun" }
        }

        charts(Page.Range, INCOME) shouldBe charts(Page.Range)
        charts(Page.RangeWithNothingInvested, INCOME) shouldBe charts(Page.RangeWithNothingInvested) - 1
    }

    @Test
    fun `hiding the spending alone, a range still reads the salary, and no share of it`() {
        amountsLeftOn(hiding = setOf(SPENDING), shares = true) { Tab(Page.Range) } shouldBe
            setOf("12,000.00 EUR") + RangeShares
    }

    @Test
    fun `hiding the income or the spending alone, nothing says which months of a range went over`(
        @TestParameter("INCOME", "SPENDING") group: AmountGroup,
    ) {
        amountsLeftOn(hiding = setOf(group)) { Tab(Page.RangeBelowZero) }

        words shouldNotContainAnyOf listOf("Best month", "Tightest month")
        words.none { it.startsWith("Over") || it.startsWith("Within") } shouldBe true
        // Nor that something wasn't spent, which would be wrong when more than there was is.
        words.none { it.endsWith("EUR not\u00A0spent") || it.startsWith("Not spent") } shouldBe true
        // What was spent, drawn alone, has a legend; hidden, it has no bars.
        words.count { it == "Spent" } shouldBe if (group == INCOME) 1 else 0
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
        amountsLeftOn { LentPanels() } shouldBe emptySet()

        words.any { "built up since June" in it } shouldBe true
    }

    @Test
    fun `whichever is hidden, the panels lent to an answer hide all theirs, and keep their charts`(
        @TestParameter group: AmountGroup,
    ) {
        amountsLeftOn(hiding = setOf(group), shares = true) { LentPanels() } shouldBe emptySet()

        words shouldContainAll listOf("Even pace", "Charged later", "**** EUR")
        words.none { "built up" in it || "pace of" in it || it.startsWith("Over") } shouldBe true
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
    fun `a budget's dialog shows its amount with the balances and the income hidden`() {
        amountsLeftOn(hiding = setOf(BALANCES, INCOME)) { Sheet { BudgetDialog(Groceries) } } shouldBe
            setOf("300.00 EUR")
        amountsLeftOn(hiding = setOf(SPENDING)) { Sheet { BudgetDialog(Groceries) } } shouldBe emptySet()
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
    fun `hiding the income or the spending alone, the buckets' sheet reads the other, and no share`(
        @TestParameter fromIncome: Boolean,
        @TestParameter asShare: Boolean,
    ) {
        fun left(vararg groups: AmountGroup) =
            amountsLeftOn({ readTags() }, hiding = groups.toSet(), shares = true) {
                Sheet { Buckets(share = 0.2.takeIf { asShare }, fromIncome = fromIncome) }
            }

        left(INCOME) shouldBe setOf("560.00 EUR", "300.00 EUR")
        tags shouldNotContain DraftBar
        left(BALANCES, INCOME) shouldBe setOf("560.00 EUR", "300.00 EUR")
        left(SPENDING) shouldBe setOf(if (fromIncome) "2,150.00 EUR" else "2,000.00 EUR")
        tags shouldNotContain DraftBar
        left(BALANCES) shouldBe left()
        tags shouldContain DraftBar
    }

    @Test
    fun `a share of what's set aside typed in the sheet shows, with what it comes to of a salary that does`() {
        AmountPrivacy.hidden = true
        AmountPrivacy.groups = setOf(SPENDING)

        // when: the share, hidden as it was saved
        tapThrough(tap("****"), tap("2"), tap("5"), tap("Enter")) { Sheet { Buckets(share = 0.2) } }

        // then
        words.filter { it.endsWith(" EUR") } shouldContainExactlyInAnyOrder
            listOf("2,000.00 EUR", "500.00 EUR", "**** EUR", "**** EUR", "**** EUR")
        shares shouldBe listOf("25%")
    }

    @Test
    fun `what's set aside, switched to its other form in the pad, stays hidden beside a salary that shows`() {
        AmountPrivacy.hidden = true
        AmountPrivacy.groups = setOf(SPENDING)

        // when: a share switched to its amount, and closed
        tapThrough(tap("****"), tap("EUR"), closeSheet()) { Sheet { Buckets(share = 0.2) } }

        // then
        words shouldNotContain "400.00 EUR"

        // when: an amount switched to its share, and closed
        tapThrough(tap("**** EUR"), tap("%"), closeSheet()) { Sheet { Buckets(share = null) } }

        // then
        shares shouldBe emptyList()
        words shouldNotContain "400.00 EUR"
    }

    @Test
    fun `with all hidden, the sheet's shares stay until an amount is typed beside them`() {
        AmountPrivacy.hidden = true

        // when
        tapThrough({ readTags() }) { Sheet { Buckets(share = null) } }

        // then
        shares shouldBe listOf("28.0%", "15.0%", "20.0%", "37.0%")
        tags shouldContain DraftBar

        // when: 450.00 at 22.5% would be a salary of 2,000.00
        tapThrough(tap("**** EUR"), *keys("450"), tap("Enter"), { readTags() }) { Sheet { Buckets(share = null) } }

        // then
        words shouldContain "450.00 EUR"
        shares shouldBe emptyList()
        tags shouldNotContain DraftBar

        // when: 3,000.00 at 18.7% would be bills of 560.00
        tapThrough(tap("**** EUR"), *keys("3000"), tap("Enter"), { readTags() }) { Sheet { Buckets(share = 0.2) } }

        // then: only the share it's set as
        words shouldContain "3,000.00 EUR"
        shares shouldBe listOf("20%")
        tags shouldNotContain DraftBar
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

    // The shares read on the last frame, "28.0%".
    private val shares get() = words.filter { Regex("""\d%""").containsMatchIn(it) }

    // The last step before the page's charts are looked for: they say nothing, and are found by their tags.
    private fun readTags() {
        tags = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
            .mapNotNullTo(mutableSetOf()) { it.config.getOrNull(SemanticsProperties.TestTag) }
    }

    @Composable
    private fun Tab(page: Page) {
        root = LocalView.current as RootForTest
        BudgetScreenUiTest(isDark = false, state = page.state)
    }

    @Composable
    private fun LentPanels() {
        val held = checkNotNull(bucketsHeldShown(SampleRange, "EUR", startDayOfMonth = 1))
        val salary =
            checkNotNull(salaryBarsShown(SummerAwayRange, "EUR", startDayOfMonth = 1, salaryFromIncome = false))
        val left = checkNotNull(spendingLeftShown(ChargedLaterSplit, "EUR"))
        NivyPreview(timeProvider = SampleToday) {
            Column {
                LentBucketsHeld(held)
                LentSalaryBars(salary)
                LentSpendingLeft(left)
            }
        }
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
    private fun Sheet(content: @Composable BoxWithConstraintsScope.() -> Unit) {
        root = LocalView.current as RootForTest
        NivyPreview(timeProvider = SampleToday) {
            // The keypad asks the app for a setting of its own, which a preview doesn't have.
            CompositionLocalProvider(LocalInspectionMode provides true) { content() }
        }
    }

    private companion object {
        val June: YearMonth = YearMonth.of(2026, 6)

        // The charts of a month that would tell what's left or the salary.
        val MonthCharts = listOf("buckets_left_chart", "buckets_split_bar")
        const val DraftBar = "buckets_draft_bar"

        // What the sample month spent by category, and each one's share of it.
        val MonthSpending = setOf("118.40 EUR", "62.30 EUR", "24.00 EUR", "14.50 EUR")
        val MonthShares = setOf("54.0%", "28.4%", "11.0%", "6.6%")

        // Its budgets: what each allows, what was spent of it, and what's left or over.
        val MonthBudgets = setOf("300.00 EUR", "118.40 EUR spent", "181.60 EUR left") +
            setOf("50.00 EUR", "62.30 EUR spent", "12.30 EUR over") +
            setOf("150.00 EUR", "24.00 EUR spent", "126.00 EUR left")

        // Each category's share of what the sample range spent.
        val RangeShares = setOf("36.4%", "19.1%", "15.8%", "12.9%", "9.2%", "3.7%", "2.9%")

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

        val NothingInvested = SampleRange.parts.map { it.copy(investments = 0.0) }.toImmutableList()
            .let { SampleRange.copy(parts = it, months = it) }

        fun month(split: MonthSplit) = SampleBudgetState.copy(split = split)

        fun range(range: BudgetRange) =
            sampleRangeState(range, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 11, 30))
    }
}

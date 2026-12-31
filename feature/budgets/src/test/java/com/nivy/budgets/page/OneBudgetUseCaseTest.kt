package com.nivy.budgets.page

import com.nivy.budgets.range.budgetFigures
import com.nivy.data.model.Budget
import com.nivy.data.model.CategoryId
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.Breakdown
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coVerify
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** What a budget's page has of a period, from the transactions of the months it shows. */
class OneBudgetUseCaseTest {
    private var transactions = Food
    private val repository = repositoryOf { transactions }
    private val useCase = budgetPageUseCase(repository)

    @Test
    fun `on a month, its own spending against its limit, and the six months that end in it, read once`() = runTest {
        // given: food since long before
        transactions = listOf(spent("2025-02-10", 210.0), spent("2026-05-10", 300.0)) + Food

        // when
        val page = page(month(11))

        // then
        page.spent shouldBe (318.4 plusOrMinus Cent)
        page.limit shouldBe 400.0
        page.range.from shouldBe startOf("2026-11-01")
        page.parts.step shouldBe ChartStep.Month
        page.parts.parts.map { YearMonth.from(it.first) } shouldBe months("2026-06", 6)
        page.spentOfParts() shouldBe listOf(362.0, 388.5, 431.2, 374.0, 355.6, 318.4)
        coVerify(exactly = 1) { repository.findAllBetween(any(), any()) }
    }

    @Test
    fun `none of the months before the first recorded one are there, but for a month before it`() = runTest {
        // when: the first is June
        val october = page(month(10))
        val may = page(month(5))

        // then
        october.parts.parts.map { YearMonth.from(it.first) } shouldBe months("2026-06", 5)
        may.parts.parts.map { YearMonth.from(it.first) } shouldBe months("2026-05", 1)
        may.spent shouldBe 0.0
    }

    @Test
    fun `a month starts on the day months start on, on its page and in its chart`() = runTest {
        // given: October is the days from the 25th to November 24
        transactions = listOf(
            spent("2026-09-24", 10.0),
            spent("2026-09-25", 20.0),
            spent("2026-10-24", 30.0),
            spent("2026-10-25", 40.0),
            spent("2026-11-12", 50.0),
        )

        // when
        val page = page(month(10), startDayOfMonth = 25)

        // then
        page.spent shouldBe 90.0
        page.limit shouldBe 400.0
        page.parts.parts.map { it.first } shouldBe
            listOf(LocalDate.of(2026, 8, 25), LocalDate.of(2026, 9, 25), LocalDate.of(2026, 10, 25))
        page.spentOfParts() shouldBe listOf(10.0, 50.0, 90.0)
        page.parts.parts.map { it.running } shouldBe listOf(false, false, true)
    }

    @Test
    fun `what's left out of the statistics isn't spent, but is said and listed`() = runTest {
        // given: a dinner paid for others, on another account, and a trip in October
        transactions = Food + listOf(
            spent("2026-11-05", 250.0, EatingOut, "Team dinner", account = Cash, leftOut = true),
            spent("2026-10-05", 900.0, EatingOut, "Trip", leftOut = true),
        )

        // when
        val page = page(month(11))

        // then
        page.spent shouldBe (318.4 plusOrMinus Cent)
        page.leftOut shouldBe 250.0
        page.spentOfParts()[4] shouldBe 355.6
        page.categories.sumOf { it.amount } shouldBe (318.4 plusOrMinus Cent)
        page.history.filterIsInstance<TransactionHistoryEntry>().size shouldBe 5
        // Nothing of it was paid from Cash: there's one account to split by.
        page.accounts.map { it.account } shouldBe listOf(Card)
        page.splitBy(Breakdown.Accounts) shouldBe Breakdown.Categories
    }

    @Test
    fun `a range has its own months, cut where it cuts them, and what the budget allows over them`() = runTest {
        // when: 15 of June's 30 days, then five whole months
        val page = page(dates("2026-06-16", "2026-11-30"))

        // then
        page.spent shouldBe (0.0 + 388.5 + 431.2 + 374.0 + 355.6 + 318.4 plusOrMinus Cent)
        page.limit shouldBe (2_200.0 plusOrMinus Cent)
        page.parts.parts.map { it.first } shouldBe
            listOf(LocalDate.of(2026, 6, 16)) + months("2026-07", 5).map { it.atDay(1) }
        page.parts.parts.map { it.whole } shouldBe listOf(false, true, true, true, true, false)
    }

    @Test
    fun `all time is from the first recorded month to the running one's end`() = runTest {
        // when
        val page = page(TimePeriod.allTime(November12))

        // then: six whole months, June too, whose first expense is on the 10th
        page.range.from shouldBe startOf("2026-06-01")
        page.range.to shouldBe endOf("2026-11-30")
        page.limit shouldBe 2_400.0
        page.parts.parts.map { it.whole } shouldBe listOf(true, true, true, true, true, false)
        budgetFigures(page.parts).single().run { kept to whole } shouldBe (4 to 5)
    }

    @Test
    fun `none of a range's months before the first recorded one are there, but the limit is for all it covers`() =
        runTest {
            // when: the first is June, of eleven
            val page = page(dates("2026-01-01", "2026-11-30"))

            // then
            page.parts.parts.map { YearMonth.from(it.first) } shouldBe months("2026-06", 6)
            budgetFigures(page.parts).single().run { kept to whole } shouldBe (4 to 5)
            page.limit shouldBe 4_400.0
        }

    @Test
    fun `past three years, a part is a year`() = runTest {
        // given: 300.00 EUR a month from 2023 on, and 600.00 EUR a month in 2024
        val since = YearMonth.of(2023, 1)
        transactions = (0L until 47).map { since.plusMonths(it) }.map { month ->
            spent("$month-03", if (month.year == 2024) 600.0 else 300.0)
        }

        // when
        val page = page(dates("2023-01-01", "2026-11-30"))
        val figure = budgetFigures(page.parts).single()

        // then
        page.parts.step shouldBe ChartStep.Year
        page.spentOfParts() shouldBe listOf(3_600.0, 7_200.0, 3_600.0, 3_300.0)
        figure.limits shouldBe listOf(4_800.0, 4_800.0, 4_800.0, 4_400.0)
        // This year isn't over: two of the three that are stayed within 4,800.00 EUR.
        (figure.kept to figure.whole) shouldBe (2 to 3)
        spentAMonthOfWhole(page.parts, figure).shouldNotBeNull() shouldBe (400.0 plusOrMinus Cent)
    }

    @Test
    fun `only finished months count as within the limit, and in the average`() = runTest {
        // when: November isn't over, August is, and is the one over its limit
        val november = page(month(11))
        val august = page(month(8))

        // then
        val inNovember = budgetFigures(november.parts).single()
        (inNovember.kept to inNovember.whole) shouldBe (4 to 5)
        spentAMonthOfWhole(november.parts, inNovember).shouldNotBeNull() shouldBe (382.26 plusOrMinus Cent)
        val inAugust = budgetFigures(august.parts).single()
        (inAugust.kept to inAugust.whole) shouldBe (2 to 3)
        spentAMonthOfWhole(august.parts, inAugust).shouldNotBeNull() shouldBe (393.9 plusOrMinus Cent)
    }

    @Test
    fun `with no finished month there's no average`() = runTest {
        // given: nothing before November
        transactions = listOf(spent("2026-11-03", 66.0))

        // when
        val page = page(month(11))

        // then
        spentAMonthOfWhole(page.parts, budgetFigures(page.parts).single()) shouldBe null
    }

    @Test
    fun `the categories add up to the total, and the accounts do, whatever became of a category`() = runTest {
        // given: a budget for all spending, some without a category and some in one deleted since
        val everything = foodBudget().copy(categories = emptyList())
        val deleted = Rent.copy(id = CategoryId(UUID.randomUUID()))
        transactions = listOf(
            spent("2026-11-01", 700.0, Rent, "Rent"),
            spent("2026-11-02", 60.0, Groceries, account = Cash),
            spent("2026-11-03", 25.0, category = null, title = "Unknown"),
            spent("2026-11-04", 15.0, deleted, "Old"),
        )

        // when
        val page = page(month(11), everything)

        // then
        page.spent shouldBe 800.0
        page.categories.map { it.category to it.amount } shouldBe
            listOf(Rent to 700.0, Groceries to 60.0, null to 40.0)
        page.categories.last().expenses.map { it.title?.value } shouldBe listOf("Unknown", "Old")
        page.accounts.map { it.account to it.amount } shouldBe listOf(Card to 740.0, Cash to 60.0)
        page.splitBy(Breakdown.Accounts) shouldBe Breakdown.Accounts
    }

    @Test
    fun `what's paid in another currency counts in the base currency everywhere`() = runTest {
        // given: 1 USD is 0.5 EUR
        transactions = listOf(
            spent("2026-10-03", 100.0, account = Dollars),
            spent("2026-11-02", 60.0, Groceries),
            spent("2026-11-03", 80.0, EatingOut, "Diner", account = Dollars),
            spent("2026-11-04", 30.0, EatingOut, "Airport", account = Dollars, leftOut = true),
        )

        // when
        val page = page(month(11))

        // then
        page.spent shouldBe 100.0
        page.leftOut shouldBe 15.0
        page.categories.map { it.amount } shouldBe listOf(60.0, 40.0)
        page.accounts.map { it.account to it.amount } shouldBe listOf(Card to 60.0, Dollars to 40.0)
        page.spentOfParts() shouldBe listOf(50.0, 100.0)
        page.baseData.baseCurrency shouldBe "EUR"
    }

    @Test
    fun `a month with nothing spent has its limit, and nothing to split or list`() = runTest {
        // when
        val december = page(month(12))

        // then
        december.spent shouldBe 0.0
        december.limit shouldBe 400.0
        december.categories.shouldBeEmpty()
        december.accounts.shouldBeEmpty()
        december.history.shouldBeEmpty()
        december.parts.parts.last().started shouldBe false
    }

    private suspend fun page(
        period: TimePeriod,
        budget: Budget = foodBudget(),
        startDayOfMonth: Int = 1,
    ): BudgetPageContent = useCase.content(
        budget = budget,
        period = period,
        startDayOfMonth = startDayOfMonth,
        accounts = listOf(Card, Cash, Dollars),
        categories = listOf(Groceries, EatingOut, Rent),
        baseCurrency = Eur,
    )

    private fun BudgetPageContent.spentOfParts() = parts.budgets.single().spent.map { Math.round(it * 100) / 100.0 }

    private fun months(first: String, count: Long) = (0 until count).map { YearMonth.parse(first).plusMonths(it) }

    private companion object {
        const val Cent = 0.005
    }
}

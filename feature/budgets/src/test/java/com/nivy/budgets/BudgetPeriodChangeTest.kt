package com.nivy.budgets

import com.nivy.ui.testing.runComposeTest
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.coEvery
import io.mockk.coVerify
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** The Budget tab from one period to another, picked on it or on a budget's page. */
class BudgetPeriodChangeTest : BudgetTabTest() {
    @Test
    fun `the previous month shows what was spent then`() {
        budgets = listOf(budget("All"))
        transactions = listOf(
            expense(bank, 40.0, "2026-10-20T10:00:00Z"),
            expense(bank, 30.0, "2026-11-03T10:00:00Z"),
        )

        openBudgets(BudgetScreenEvent.OnPreviousMonth) {
            period?.month shouldBe Month.fromMonthValue(10)
            spentOf("All") shouldBe 40.0
        }
    }

    @Test
    fun `shown again, back from a budget's page or from another tab, Budget shows the month it showed`() {
        openBudgets(BudgetScreenEvent.OnPreviousMonth, BudgetScreenEvent.OnOpen) {
            period?.month shouldBe Month.fromMonthValue(10)
        }
    }

    @Test
    fun `back to this month from another, it shows the current month`() {
        openBudgets(BudgetScreenEvent.OnPreviousMonth, BudgetScreenEvent.OnThisMonth) {
            period?.month shouldBe Month.fromMonthValue(11)
        }
    }

    @Test
    fun `the content's period follows a month picked only once its content is loaded`() {
        // December's transactions come after the tab has shown it picked.
        budgets = listOf(budget("All"))
        transactions = listOf(
            expense(bank, 30.0, "2026-11-03T10:00:00Z"),
            expense(bank, 40.0, "2026-12-03T10:00:00Z"),
        )
        val december = holdTransactions(from = "2026-12-01T00:00:00Z")
        val states = mutableListOf<BudgetScreenState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(BudgetScreenEvent.OnOpen)
                viewModel.onEvent(BudgetScreenEvent.OnNextMonth)
                december.complete(Unit)
            },
            context = paparazzi.context,
        ) {
            // then
            contentPeriod shouldBe December
        }
        val picked = states.filter { it.period == December }
        val whole = picked.indexOfFirst { it.contentPeriod != null }
        picked.take(whole).forEach { it.contentPeriod shouldBe null }
        picked[whole].contentPeriod shouldBe December
        picked[whole].spentOf("All") shouldBe 40.0
        picked[whole].split shouldBe split(Instant.parse("2026-12-01T00:00:00Z"))
    }

    @Test
    fun `a month's budgets come with its buckets, not before them`() {
        // The split takes its time, as its reads do.
        budgets = listOf(budget("All"))
        val buckets = CompletableDeferred<Unit>()
        coEvery { monthSplitUseCase.split(any(), any(), any(), any(), any()) } coAnswers {
            buckets.await()
            split(firstArg<ClosedTimeRange>().from)
        }
        val states = mutableListOf<BudgetScreenState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(BudgetScreenEvent.OnOpen)
                buckets.complete(Unit)
            },
            context = paparazzi.context,
        ) {
            // then
            budgets.map { it.budget.name.value } shouldBe listOf("All")
            split shouldBe split(Instant.parse("2026-11-01T00:00:00Z"))
        }
        // The tab shows what's loaded so far: budgets alone would show, then drop under the buckets.
        states.filter { it.split == null }.forEach { it.budgets shouldBe emptyList() }
    }

    @Test
    fun `a month picked shows its name at once, with nothing of the one before it`() {
        // December's transactions don't come: its load doesn't end.
        budgets = listOf(budget("All"))
        holdTransactions(from = "2026-12-01T00:00:00Z")
        val states = mutableListOf<BudgetScreenState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(BudgetScreenEvent.OnOpen)
                viewModel.onEvent(BudgetScreenEvent.OnNextMonth)
            },
            context = paparazzi.context,
        ) {
            // then
            period shouldBe December
        }
        states.filter { it.period == December }.forEach { it.shouldBeOnItsWay() }
    }

    @Test
    fun `back from a budget's page left on another month, the tab shows it, not whole until it's loaded`() {
        // given
        budgets = listOf(budget("All"))
        transactions = listOf(
            expense(bank, 30.0, "2026-11-03T10:00:00Z"),
            expense(bank, 40.0, "2026-10-03T10:00:00Z"),
        )
        val october = holdTransactions(from = "2026-10-01T00:00:00Z")
        val states = mutableListOf<BudgetScreenState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(BudgetScreenEvent.OnOpen)
                // The page has no way to the tab but the period they share.
                budgetsPeriod.step(-1)
                viewModel.onEvent(BudgetScreenEvent.OnOpen)
                october.complete(Unit)
            },
            context = paparazzi.context,
        ) {
            // then
            period shouldBe October
            contentPeriod shouldBe October
            spentOf("All") shouldBe 40.0
            split shouldBe split(Instant.parse("2026-10-01T00:00:00Z"))
        }
        // Whatever it shows on the way, no month's name is over another's content.
        states.forEach { if (it.contentPeriod == null) it.shouldBeOnItsWay() else it.contentPeriod shouldBe it.period }
        states.count { it.period == October && it.contentPeriod == null } shouldBeGreaterThan 0
    }

    @Test
    fun `where no month was picked, the tab moves on to the month that began, all of it at once`() {
        // given: November opened as this month
        budgets = listOf(budget("All"))
        transactions = listOf(
            expense(bank, 30.0, "2026-11-03T10:00:00Z"),
            expense(bank, 40.0, "2026-12-01T10:00:00Z"),
        )
        openBudgets { period shouldBe November }
        val states = mutableListOf<BudgetScreenState>()

        // when
        today = LocalDate.of(2026, 12, 1)
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = { viewModel.onEvent(BudgetScreenEvent.OnOpen) },
            context = paparazzi.context,
        ) {
            // then
            period shouldBe December
            spentOf("All") shouldBe 40.0
        }
        states.forEach { it.contentPeriod shouldBe it.period }
    }

    @Test
    fun `a month picked stays as another begins`() {
        // given
        openBudgets(BudgetScreenEvent.OnPreviousMonth) { period shouldBe October }

        // when
        today = LocalDate.of(2026, 12, 1)

        // then
        openBudgets { period shouldBe October }
    }

    @Test
    fun `this month picked again after another moves on as the next begins`() {
        // given
        openBudgets(BudgetScreenEvent.OnPreviousMonth, BudgetScreenEvent.OnThisMonth) { period shouldBe November }

        // when
        today = LocalDate.of(2026, 12, 1)

        // then
        openBudgets { period shouldBe December }
    }

    @Test
    fun `a month picked on the tab is the budget's page's too`() {
        openBudgets(BudgetScreenEvent.OnPreviousMonth)

        budgetsPeriod.selected shouldBe October
    }

    @Test
    fun `back to this month, the selector stays`() {
        // November's second load ends only after the tab has gone back to it.
        var loads = 0
        val again = CompletableDeferred<Unit>()
        coEvery { transactionRepository.findAllBetween(any(), any()) } coAnswers {
            if (loads++ == 2) again.await()
            emptyList()
        }
        val states = mutableListOf<BudgetScreenState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(BudgetScreenEvent.OnOpen)
                viewModel.onEvent(BudgetScreenEvent.OnPreviousMonth)
                viewModel.onEvent(BudgetScreenEvent.OnThisMonth)
                again.complete(Unit)
            },
            context = paparazzi.context,
        ) {
            // then
            period shouldBe November
        }
        loads shouldBe 3
        states.drop(states.indexOfFirst { it.period != null }).forEach { it.period shouldNotBe null }
    }

    @Test
    fun `a period that isn't a month loads its range, and no split`() {
        budgets = listOf(budget("All"), budget("Card", accounts = listOf(card.id)))

        openBudgets(BudgetScreenEvent.OnSetPeriod(AllTime)) {
            range shouldBe sampleRange(this@BudgetPeriodChangeTest.budgets)
            split shouldBe null
            period shouldBe AllTime
            contentPeriod shouldBe AllTime
            // The reorder dialog lists the budgets: with what they spent over the range.
            budgets.map { it.budget.name.value to it.spentAmount } shouldBe listOf("All" to 30.0, "Card" to 30.0)
        }

        coVerify(exactly = 1) {
            budgetRangeUseCase.range(
                period = AllTime,
                startDayOfMonth = 1,
                accounts = listOf(bank, card, dollars, offBalance),
                categories = emptyList(),
                budgets = budgets,
                baseCurrency = "EUR",
            )
        }
        // Only the month the tab opened on was split.
        coVerify(exactly = 1) { monthSplitUseCase.split(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a month picked again after a range loads its split, and no range`() {
        openBudgets(BudgetScreenEvent.OnSetPeriod(AllTime), BudgetScreenEvent.OnSetPeriod(October)) {
            range shouldBe null
            split shouldBe split(Instant.parse("2026-10-01T00:00:00Z"))
            period shouldBe October
        }
    }

    @Test
    fun `off a month, the arrows do nothing`() {
        openBudgets(
            BudgetScreenEvent.OnSetPeriod(AllTime),
            BudgetScreenEvent.OnPreviousMonth,
            BudgetScreenEvent.OnNextMonth,
        ) {
            period shouldBe AllTime
            range shouldBe sampleRange(emptyList())
        }
    }

    // The transactions of the month that begins [from] come only once the returned deferred
    // completes; the other months' come at once.
    private fun holdTransactions(from: String): CompletableDeferred<Unit> {
        val held = CompletableDeferred<Unit>()
        coEvery { transactionRepository.findAllBetween(any(), any()) } coAnswers {
            val (start, end) = firstArg<Instant>() to secondArg<Instant>()
            if (start == Instant.parse(from)) held.await()
            transactions.filter { it.time in start..end }
        }
        return held
    }

    // A period's name with nothing of any other's under it.
    private fun BudgetScreenState.shouldBeOnItsWay() {
        contentPeriod shouldBe null
        budgets shouldBe emptyList()
        split shouldBe null
        range shouldBe null
    }
}

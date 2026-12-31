package com.nivy.reports

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withCompositionLocals
import arrow.core.left
import arrow.core.right
import com.nivy.base.model.TransactionType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.model.TagId
import com.nivy.data.model.Transaction
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.RootScreen
import com.nivy.ui.LocalOutsideChanges
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Test
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.CoroutineContext

class ReportViewModelTest : ReportViewModelFixture() {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `a tag search typed quickly runs once, for what was typed last`() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            val viewModel = reportViewModel(
                object : DispatchersProvider {
                    override val main: CoroutineContext = dispatcher
                    override val io: CoroutineContext = dispatcher
                    override val default: CoroutineContext = dispatcher
                }
            )

            // when "w", then "wo" before the search waits out
            viewModel.onEvent(ReportScreenEvent.OnTagSearch("w"))
            dispatcher.scheduler.advanceTimeBy(100)
            viewModel.onEvent(ReportScreenEvent.OnTagSearch("wo"))
            dispatcher.scheduler.advanceUntilIdle()

            // then
            coVerify(exactly = 0) { tagRepository.findByText("w") }
            coVerify(exactly = 1) { tagRepository.findByText("wo") }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `the tags stay those searched for as the page is read again under their search`() {
        // given
        val work = tag("Work")
        coEvery { tagRepository.findAll() } returns listOf(work, tag("Holiday"))
        coEvery { tagRepository.findByText("wo") } returns listOf(work)
        var changes by mutableIntStateOf(0)

        runComposeTest(
            present = { withCompositionLocals(LocalOutsideChanges provides changes) { viewModel.uiState() } },
            // when
            actions = {
                viewModel.onEvent(ReportScreenEvent.OnTagSearch("wo"))
                changes++
            },
        ) {
            // then
            allTags shouldBe listOf(work)
        }
    }

    @Test
    fun `the tags are all there as the page opens again, though it was left with their search open`() {
        // given
        val all = listOf(tag("Work"), tag("Holiday"))
        coEvery { tagRepository.findAll() } returns all
        coEvery { tagRepository.findByText("wo") } returns all.take(1)
        viewModel.runTest(events = listOf(ReportScreenEvent.OnTagSearch("wo"))) {}

        // when
        viewModel.runTest {
            // then
            allTags shouldBe all
        }
    }

    @Test
    fun `of two filters in quick succession the last one is shown, though the first takes longer`() {
        whileTheFirstFilterLoads(ReportScreenEvent.OnFilter(filter(accounts = listOf(dollars)))) {
            transactions shouldBe listOf(diner)
            filter?.accounts shouldBe listOf(dollars)
            loading shouldBe false
        }
    }

    @Test
    fun `a filter reset while it loads shows no report, and none loading`() {
        whileTheFirstFilterLoads(ReportScreenEvent.OnFilter(null)) {
            filter shouldBe null
            transactions shouldBe emptyList()
            loading shouldBe false
        }
    }

    @Test
    fun `a payment made while a filter loads keeps that filter`() {
        whileTheFirstFilterLoads(ReportScreenEvent.OnPayOrGet(overdue)) {
            filter?.accounts shouldBe listOf(bank)
            transactions shouldContainExactlyInAnyOrder listOf(groceries, flatRent, salary)
        }
    }

    /** The report after [event] came while a first filter, the bank's, was still being read. */
    private fun whileTheFirstFilterLoads(event: ReportScreenEvent, verify: ReportScreenState.() -> Unit) {
        val first = ReportScreenEvent.OnFilter(filter(accounts = listOf(bank)))
        val read = CompletableDeferred<Unit>()
        beforeReading = {
            beforeReading = {}
            read.await()
        }
        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                viewModel.onEvent(first)
                viewModel.onEvent(event)
                read.complete(Unit)
            },
            verify = verify,
        )
    }

    @Test
    fun `an export lists what was paid the newest first, then what's due, by tag as without one`() {
        // given
        val holiday = TagId(UUID.randomUUID())
        tagged = mapOf(holiday to transactions.map { it.id })
        val file = mockk<Uri>()
        var exported = emptyList<Transaction>()
        coEvery { exportCsvUseCase.exportToFile(file, any()) } coAnswers {
            exported = secondArg<suspend TransactionRepository.() -> List<Transaction>>()(transactionRepository)
            Unit.right()
        }

        listOf(emptyList(), listOf(holiday)).forEach { tags ->
            // when
            report(
                ReportScreenEvent.OnFilter(filter(types = TransactionType.entries, includedTags = tags)),
                ReportScreenEvent.OnExport(screenThatPicks(file)),
            ) {}

            // then
            exported shouldBe listOf(diner, toDollars, salary, groceries, flatRent, overdue, upcoming)
        }
    }

    @Test
    fun `an export that can't write its file says so, and shares nothing`() {
        val file = mockk<Uri>()
        val screen = screenThatPicks(file)
        coEvery { exportCsvUseCase.exportToFile(file, any()) } returns IOException().left()

        report(ReportScreenEvent.OnFilter(filter()), ReportScreenEvent.OnExport(screen)) {}

        coVerify { toaster.show(R.string.msg_export_failed) }
        verify(exactly = 0) { screen.shareFile(any(), any()) }
    }

    @Test
    fun `the phone clicks for a payment paid, not for one skipped`() {
        report(ReportScreenEvent.SkipTransaction(overdue)) {}

        verify { saveHaptics wasNot Called }

        report(ReportScreenEvent.OnPayOrGet(overdue)) {}

        verify(exactly = 1) { saveHaptics.ended(saved = true) }
    }

    /** The activity, which Reports is given as a Context and uses as the RootScreen. */
    private abstract class RootScreenContext : Context(), RootScreen

    private fun screenThatPicks(file: Uri) = mockk<RootScreenContext>(relaxed = true) {
        every { createNewFile(any(), any()) } answers { secondArg<(Uri) -> Unit>().invoke(file) }
    }

    @Test
    fun `a report lists what was paid in the period, and adds it up`() {
        // when
        report(ReportScreenEvent.OnFilter(filter(accounts = listOf(bank)))) {
            // then
            transactions shouldContainExactlyInAnyOrder listOf(groceries, flatRent, salary)
            income shouldBe 1_000.0
            expenses shouldBe 120.0
            balance shouldBe 880.0
        }
    }

    @Test
    fun `what isn't paid yet is upcoming or overdue, outside the totals`() {
        // when
        report(ReportScreenEvent.OnFilter(filter(accounts = listOf(bank)))) {
            // then
            upcomingTransactions shouldBe listOf(upcoming)
            upcomingExpenses shouldBe 40.0
            overdueTransactions shouldBe listOf(overdue)
            overdueExpenses shouldBe 60.0
            expenses shouldBe 120.0
        }
    }

    @Test
    fun `a payment due earlier today is upcoming, as on Home and the account pages`() {
        // given: due this morning; it's noon
        val thisMorning = expense(bank, 25.0, "2026-11-15T08:00:00Z", food, settled = false)
        transactions = transactions + thisMorning

        // when
        report(ReportScreenEvent.OnFilter(filter(accounts = listOf(bank)))) {
            // then
            upcomingTransactions shouldBe listOf(thisMorning, upcoming)
            overdueTransactions shouldBe listOf(overdue)
        }
    }

    @Test
    fun `a report takes in all of its period, a card's purchases on the day they're charged`() {
        // given
        val first = expense(bank, 1.0, "2026-11-01T00:00:00Z", food)
        val last = expense(bank, 2.0, "2026-11-30T23:59:59.999Z", food)
        val lastDue = expense(bank, 3.0, "2026-11-30T23:59:59.999Z", food, settled = false)
        val chargedInIt = expense(bank, 4.0, "2026-11-20T10:00:00Z", food).boughtOn("2026-10-28T10:00:00Z")
        transactions = listOf(first, last, lastDue, chargedInIt) + listOf(
            expense(bank, 5.0, "2026-10-31T23:59:59.999Z", food),
            expense(bank, 6.0, "2026-12-01T00:00:00Z", food),
            expense(bank, 7.0, "2026-12-01T00:00:00Z", food, settled = false),
            expense(bank, 8.0, "2026-12-20T10:00:00Z", food).boughtOn("2026-11-28T10:00:00Z"),
        )

        // when
        report(ReportScreenEvent.OnFilter(filter())) {
            // then
            transactions shouldBe listOf(last, chargedInIt, first)
            upcomingTransactions shouldBe listOf(lastDue)
        }
    }

    @Test
    fun `a payment that kept its due date once paid, as an old backup's can, is listed once`() {
        // given
        coEvery { transactionRepository.findAllDueToBetween(any(), any()) } returns listOf(groceries, upcoming)

        // when
        report(ReportScreenEvent.OnFilter(filter(accounts = listOf(bank), categories = listOf(food)))) {
            // then
            transactions shouldBe listOf(groceries)
            upcomingTransactions shouldBe listOf(upcoming)
        }
    }

    @Test
    fun `of two payments due at the same moment, the one added last comes first`() {
        // given
        val addedLast = expense(bank, 25.0, "2026-11-25T10:00:00Z", food, settled = false)
        transactions = transactions + addedLast

        // when
        report(ReportScreenEvent.OnFilter(filter())) {
            // then
            upcomingTransactions shouldBe listOf(addedLast, upcoming)
        }
    }

    @Test
    fun `the account filter keeps transfers into the account as well as out of it`() {
        // when
        report(ReportScreenEvent.OnFilter(filter(types = TransactionType.entries, accounts = listOf(dollars)))) {
            // then
            transactions shouldContainExactlyInAnyOrder listOf(toDollars, diner)
        }
    }

    @Test
    fun `unspecified stands for transactions without a category, and transfers pass any category`() {
        // when
        report(
            ReportScreenEvent.OnFilter(
                filter(types = TransactionType.entries, accounts = listOf(bank), categories = listOf(unspecified))
            )
        ) {
            // then
            transactions shouldContainExactlyInAnyOrder listOf(salary, toDollars)
        }
    }

    @Test
    fun `amounts are compared in the base currency`() {
        // given 30 USD = 15 EUR
        report(ReportScreenEvent.OnFilter(filter(minAmount = 15.0, maxAmount = 20.0))) {
            // then
            transactions shouldContainExactlyInAnyOrder listOf(groceries, diner)
        }
    }

    @Test
    fun `a transfer in from an account the filter leaves out is compared in its own currency`() {
        // given 40 USD = 20 EUR, from the dollars account into the bank
        val fromDollars = transfer(dollars, bank, 40.0, "2026-11-08T10:00:00Z")
        transactions = transactions + fromDollars

        // when
        report(
            ReportScreenEvent.OnFilter(
                filter(types = TransactionType.entries, accounts = listOf(bank), minAmount = 15.0, maxAmount = 25.0)
            )
        ) {
            // then
            transactions shouldContainExactlyInAnyOrder listOf(groceries, fromDollars)
        }
    }

    @Test
    fun `a purchase in a currency without an exchange rate is within no amounts, and listed without them`() {
        // given
        val yen = account("Yen", Jpy)
        val ramen = expense(yen, 5_000.0, "2026-11-09T10:00:00Z", food)
        accounts = accounts + yen
        transactions = transactions + ramen

        // when
        report(ReportScreenEvent.OnFilter(filter(accounts = accounts, maxAmount = 20.0))) {
            // then
            transactions shouldContainExactlyInAnyOrder listOf(groceries, diner)
        }
        report(ReportScreenEvent.OnFilter(filter(accounts = accounts))) {
            transactions shouldContain ramen
        }
    }

    @Test
    fun `keywords match the title or description in any case, and excluded ones win`() {
        // when
        report(ReportScreenEvent.OnFilter(filter(includeKeywords = listOf("rent", "DINER")))) {
            // then
            transactions shouldContainExactlyInAnyOrder listOf(flatRent, diner)
        }
        val withExcluded = filter(includeKeywords = listOf("rent", "diner"), excludeKeywords = listOf("November"))
        report(ReportScreenEvent.OnFilter(withExcluded)) {
            transactions shouldBe listOf(diner)
        }
    }

    @Test
    fun `tags keep only the transactions that have them, or leave them out`() {
        // given
        val holiday = TagId(UUID.randomUUID())
        tagged = mapOf(holiday to listOf(groceries.id, diner.id))

        // when
        report(ReportScreenEvent.OnFilter(filter(includedTags = listOf(holiday)))) {
            // then
            transactions shouldContainExactlyInAnyOrder listOf(groceries, diner)
        }
        report(ReportScreenEvent.OnFilter(filter(excludedTags = listOf(holiday)))) {
            transactions shouldContainExactlyInAnyOrder listOf(flatRent, salary)
        }
    }

    @Test
    fun `transfers count as income and expenses only when asked to`() {
        // given
        val withTransfers = filter(types = TransactionType.entries, accounts = listOf(bank))

        // when
        report(ReportScreenEvent.OnFilter(withTransfers)) {
            // then
            showTransfersAsIncExpCheckbox shouldBe true
            expenses shouldBe 120.0
            balance shouldBe 830.0
            // The cash flow's 50 out to the dollars, said under it while the totals leave it out.
            transfersOut shouldBe 50.0
            transfersIn shouldBe 0.0
        }
        report(ReportScreenEvent.OnTreatTransfersAsIncomeExpense(true)) {
            expenses shouldBe 170.0
            balance shouldBe 830.0
        }
    }

    @Test
    fun `with no transfers to count, a report doesn't offer to`() {
        // given
        transactions = transactions - toDollars

        // when
        report(ReportScreenEvent.OnFilter(filter(types = TransactionType.entries))) {
            // then
            showTransfersAsIncExpCheckbox shouldBe false
        }
    }

    @Test
    fun `left out of the statistics, a payment is listed but not added up, and what's due still counts it`() {
        // given: 10,000 spent and paid back, 500 moved, and 500 due, all left out
        val spent = expense(bank, 10_000.0, "2026-11-04T10:00:00Z", food).leftOut()
        val paidBack = income(bank, 10_000.0, "2026-11-08T10:00:00Z").leftOut()
        val moved = transfer(bank, dollars, 500.0, "2026-11-09T10:00:00Z").leftOut()
        val due = expense(bank, 500.0, "2026-11-28T10:00:00Z", food, settled = false).leftOut()
        transactions = transactions + listOf(spent, paidBack, moved, due)

        // when
        report(ReportScreenEvent.OnFilter(filter(types = TransactionType.entries, accounts = listOf(bank)))) {
            // then
            this.transactions shouldContainExactlyInAnyOrder
                listOf(groceries, flatRent, salary, toDollars, spent, paidBack, moved)
            income shouldBe 1_000.0
            expenses shouldBe 120.0
            balance shouldBe 830.0
            upcomingTransactions shouldBe listOf(upcoming, due)
            upcomingExpenses shouldBe 540.0
        }
        report(ReportScreenEvent.OnTreatTransfersAsIncomeExpense(true)) {
            expenses shouldBe 170.0
            balance shouldBe 830.0
        }
    }

    @Test
    fun `clearing the filter empties the report`() {
        // given
        report(ReportScreenEvent.OnFilter(filter())) {}

        // when
        report(ReportScreenEvent.OnFilter(null)) {
            // then
            filter shouldBe null
            transactions shouldBe emptyList()
            income shouldBe 0.0
            expenses shouldBe 0.0
        }
    }

    @Test
    fun `a report has results when anything matched it, paid or still due`() {
        // when
        report(ReportScreenEvent.OnFilter(filter(accounts = listOf(bank)))) {
            // then
            hasResults shouldBe true
        }
        // only the payments still due: 40.00 upcoming and 60.00 overdue
        report(ReportScreenEvent.OnFilter(filter(accounts = listOf(bank), minAmount = 40.0, maxAmount = 60.0))) {
            transactions shouldBe emptyList()
            hasResults shouldBe true
        }
    }

    @Test
    fun `a filter that matches nothing is kept, with no results`() {
        // given nothing in September
        val september = filter(period = TimePeriod(month = Month.fromMonthValue(9), year = 2026))

        // when
        report(ReportScreenEvent.OnFilter(september)) {
            // then
            filter shouldBe september
            hasResults shouldBe false
        }
    }

    @Test
    fun `a filter without a period changes nothing`() {
        // when
        report(ReportScreenEvent.OnFilter(filter(period = null))) {
            // then
            filter shouldBe null
            transactions shouldBe emptyList()
        }
    }
}

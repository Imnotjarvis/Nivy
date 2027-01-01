package com.nivy.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withCompositionLocals
import arrow.core.Some
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.AccountId
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.design.system.colors.Palette
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.transaction.TransactionsIncomeExpenseUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.SearchScreen
import com.nivy.search.usecase.SearchTransactionsUseCase
import com.nivy.ui.LocalOutsideChanges
import com.nivy.ui.testing.ComposeViewModelTest
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class SearchViewModelTest : ComposeViewModelTest() {
    private val coffee = expense(title = "Morning coffee")
    private val rent = expense(title = "Rent")

    // Today is November 18, 2026: a salary paid in October, the plan's next two, and one missed.
    private val paidSalary = income(title = "Salary", time = "2026-10-27T09:00:00Z", settled = true)
    private val laterSalary = income(title = "Salary", time = "2026-12-27T09:00:00Z", settled = false)
    private val nextSalary = income(title = "Salary", time = "2026-11-27T09:00:00Z", settled = false)
    private val missedSalary = income(title = "Salary", time = "2026-09-27T09:00:00Z", settled = false)

    // Lunches paid, one in dollars, a refund, a transfer for them, and one still to pay.
    private val lunch = expense(title = "Lunch", amount = 12.5)
    private val lunchInNewYork = expense(title = "Lunch in New York", amount = 20.0, currency = Usd)
    private val lunchRefund = income(
        title = "Lunch refund",
        time = "2026-11-02T13:00:00Z",
        settled = true,
        amount = 7.5,
    )
    private val lunchFund = transfer(title = "Lunch fund", amount = 100.0)
    private val teamLunch = expense(title = "Team lunch", amount = 40.0, settled = false)

    // A dinner paid from an account of its own, and one still to pay, in a category of their own.
    private val eatingOut = previewCategory("Eating out")
    private val cash = previewAccount("Cash", Palette.Green)
    private val dinner = expense(title = "Da Gino", category = eatingOut.id, account = cash.id)
    private val nextDinner = expense(title = "Da Gino", settled = false, category = eatingOut.id)

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAll() } returns listOf(
            coffee, rent, paidSalary, laterSalary, nextSalary, missedSalary,
            lunch, lunchInNewYork, lunchRefund, lunchFund, teamLunch, dinner, nextDinner,
        )
    }
    private val dueTransactionsUseCase = mockk<DueTransactionsUseCase>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)
    private val searched = slot<List<Transaction>>()
    private val nav = Navigation().apply {
        navigateTo(MainScreen)
        navigateTo(SearchScreen)
    }

    // What the screen lists for what's found, whatever it is.
    private val results = listOf(TransactionHistoryDateDivider(LocalDate.of(2023, 11, 1), 0.0, 0.0))

    private val viewModel = SearchViewModel(
        searchTransactionsUseCase = SearchTransactionsUseCase(
            tagRepository = mockk<TagRepository> { coEvery { findAll() } returns emptyList() },
            dispatchers = TestDispatchersProvider,
        ),
        transactionsWithDateDividersUseCase = mockk<TransactionsWithDateDividersUseCase> {
            coEvery { withDateDividers(any(), capture(searched)) } returns results
        },
        transactionsIncomeExpenseUseCase = TransactionsIncomeExpenseUseCase(
            // A dollar is 0.9 euros; the base currency's amounts count as they are.
            exchangeUseCase = mockk<ExchangeUseCase> {
                coEvery { convert(value(1.0, Usd), Eur) } returns Some(value(0.9, Eur))
            },
            dispatchers = TestDispatchersProvider,
        ),
        dueTransactionsUseCase = dueTransactionsUseCase,
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(cash) },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns listOf(eatingOut) },
        currencyRepository = mockk<CurrencyRepository> {
            coEvery { getBaseCurrency() } returns Eur
        },
        transactionRepository = transactionRepository,
        userWrites = UserWrites(mockk(relaxed = true), saveHaptics),
        nav = nav,
        features = mockk(relaxed = true),
        timeProvider = November18,
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `nothing is listed before anything is typed`() {
        viewModel.runTest {
            transactions.shouldBeEmpty()
        }
        // What there is to search is read by then.
        coVerify(exactly = 1) { transactionRepository.findAll() }
    }

    @Test
    fun `a query lists the transactions it matches`() {
        viewModel.runTest(events = listOf(SearchEvent.Search("coffee"))) {
            searchQuery shouldBe "coffee"
            transactions shouldBe results
        }
        searched.captured shouldBe listOf(coffee)
    }

    @Test
    fun `a category's or an account's name lists its transactions, paid and still to pay`() {
        viewModel.runTest(events = listOf(SearchEvent.Search("eating out"))) {
            searchQuery shouldBe "eating out"
            overdue.trns shouldBe listOf(nextDinner)
        }
        searched.captured shouldBe listOf(dinner)

        viewModel.runTest(events = listOf(SearchEvent.Search("cash"))) {
            overdue.trns.shouldBeEmpty()
        }
        searched.captured shouldBe listOf(dinner)
    }

    @Test
    fun `each letter typed searches what was read once, those typed while it's read too`() {
        // given: what there is to search comes once this completes
        val read = CompletableDeferred<Unit>()
        coEvery { transactionRepository.findAll() } coAnswers {
            read.await()
            listOf(coffee, rent)
        }

        runComposeTest(
            present = { viewModel.uiState() },
            // when
            actions = {
                listOf("c", "co").map(SearchEvent::Search).forEach(viewModel::onEvent)
                read.complete(Unit)
                listOf("cof", "coffee").map(SearchEvent::Search).forEach(viewModel::onEvent)
            },
        ) {
            // then
            searchQuery shouldBe "coffee"
            transactions shouldBe results
        }
        searched.captured shouldBe listOf(coffee)
        coVerify(exactly = 1) { transactionRepository.findAll() }
    }

    @Test
    fun `what couldn't be read as the page opened is read again for what's typed`() {
        // given
        coEvery { transactionRepository.findAll() } throws IOException() andThen listOf(coffee, rent)

        // when
        viewModel.runTest(events = listOf(SearchEvent.Search("coffee"))) {
            // then
            transactions shouldBe results
        }
        searched.captured shouldBe listOf(coffee)
    }

    @Test
    fun `what's typed is what's searched as the page is read again, though what it finds isn't here yet`() {
        // given: what there is to search comes once this completes
        val read = CompletableDeferred<Unit>()
        coEvery { transactionRepository.findAll() } coAnswers {
            read.await()
            listOf(coffee, rent)
        }
        var changes by mutableIntStateOf(0)

        runComposeTest(
            present = { withCompositionLocals(LocalOutsideChanges provides changes) { viewModel.uiState() } },
            // when
            actions = {
                viewModel.onEvent(SearchEvent.Search("coffee"))
                changes++
                read.complete(Unit)
            },
        ) {
            // then
            searchQuery shouldBe "coffee"
            transactions shouldBe results
        }
        searched.captured shouldBe listOf(coffee)
    }

    @Test
    fun `clearing the query lists nothing again`() {
        viewModel.runTest(events = listOf(SearchEvent.Search("coffee"), SearchEvent.Search(""))) {
            searchQuery shouldBe ""
            transactions.shouldBeEmpty()
        }
    }

    @Test
    fun `left by going back, the page opens without the last search`() {
        // given
        viewModel.runTest(events = listOf(SearchEvent.Search("salary"), SearchEvent.SetUpcomingExpanded(true))) {
            searchQuery shouldBe "salary"
            nav.back()
        }

        // when: opened again, on the view model it had
        nav.navigateTo(SearchScreen)

        // then
        viewModel.runTest {
            searchQuery shouldBe ""
            transactions.shouldBeEmpty()
            upcoming.expanded shouldBe false
        }
    }

    @Test
    fun `covered by a result opened from it, the page comes back to its search`() {
        // given
        viewModel.runTest(events = listOf(SearchEvent.Search("salary"), SearchEvent.SetUpcomingExpanded(true))) {
            nav.navigateTo(EditTransactionScreen(initialTransactionId = null, type = TransactionType.INCOME))
        }

        // when
        nav.back()

        // then
        viewModel.runTest {
            searchQuery shouldBe "salary"
            transactions shouldBe results
            upcoming.expanded shouldBe true
        }
    }

    @Test
    fun `planned payments found are listed apart, from today on as upcoming and earlier as overdue`() {
        // when
        viewModel.runTest(events = listOf(SearchEvent.Search("salary"))) {
            // then
            upcoming.trns shouldBe listOf(nextSalary, laterSalary)
            upcoming.stats.income.toDouble() shouldBe 3_600.0
            overdue.trns shouldBe listOf(missedSalary)
            overdue.stats.income.toDouble() shouldBe 1_800.0
        }
        searched.captured shouldBe listOf(paidSalary)
    }

    @Test
    fun `the totals count what was paid, in the base currency, without transfers or what's still to pay`() {
        // when
        viewModel.runTest(events = listOf(SearchEvent.Search("lunch"))) {
            // then: 12.50 EUR and 20 USD at 0.9, and the refund.
            expenses shouldBe 30.5
            income shouldBe 7.5
        }
    }

    @Test
    fun `getting a planned income found gets it with a click, and the search runs again`() {
        // when
        viewModel.runTest(events = listOf(SearchEvent.Search("salary"), SearchEvent.PayOrGet(nextSalary))) {}

        // then
        coVerify(exactly = 1) { dueTransactionsUseCase.pay(nextSalary) }
        verify(exactly = 1) { saveHaptics.ended(saved = true) }
        coVerify(exactly = 2) { transactionRepository.findAll() }
    }

    @Test
    fun `skipping planned payments found skips them in silence, and the search runs again`() {
        // when
        val skipped = listOf(nextSalary, laterSalary)
        viewModel.runTest(events = listOf(SearchEvent.Search("salary"), SearchEvent.Skip(skipped))) {}

        // then
        coVerify(exactly = 1) { dueTransactionsUseCase.skip(skipped) }
        verify { saveHaptics wasNot Called }
        coVerify(exactly = 2) { transactionRepository.findAll() }
    }

    private fun expense(
        title: String,
        amount: Double = 10.0,
        currency: AssetCode = Eur,
        settled: Boolean = true,
        category: CategoryId? = null,
        account: AccountId = AccountId(UUID.randomUUID()),
    ) = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = NotBlankTrimmedString.unsafe(title),
        description = null,
        category = category,
        time = Instant.parse("2023-11-01T10:00:00Z"),
        settled = settled,
        metadata = Metadata,
        value = value(amount, currency),
        account = account,
    )

    private fun income(title: String, time: String, settled: Boolean, amount: Double = 1_800.0) = Income(
        id = TransactionId(UUID.randomUUID()),
        title = NotBlankTrimmedString.unsafe(title),
        description = null,
        category = null,
        time = Instant.parse(time),
        settled = settled,
        metadata = Metadata,
        value = value(amount, Eur),
        account = AccountId(UUID.randomUUID()),
    )

    private fun transfer(title: String, amount: Double) = Transfer(
        id = TransactionId(UUID.randomUUID()),
        title = NotBlankTrimmedString.unsafe(title),
        description = null,
        category = null,
        time = Instant.parse("2026-11-03T08:00:00Z"),
        settled = true,
        metadata = Metadata,
        fromAccount = AccountId(UUID.randomUUID()),
        fromValue = value(amount, Eur),
        toAccount = AccountId(UUID.randomUUID()),
        toValue = value(amount, Eur),
    )

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")
        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        fun value(amount: Double, asset: AssetCode) = PositiveValue(PositiveDouble.unsafe(amount), asset)

        /** November 18, 2026, at noon, in UTC. */
        val November18 = FixedTimeProvider(LocalDateTime.of(2026, 11, 18, 12, 0))
    }
}

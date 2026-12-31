package com.nivy.loans.loan

import android.database.sqlite.SQLiteFullException
import arrow.core.Some
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.LoanRecordType
import com.nivy.base.model.LoanType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanId
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.LoanRecordId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.ui.time.impl.DateTimePicker
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class LoanViewModelTest {

    private val bank = account("Bank", Eur, archived = false)
    private val oldDollars = account("Old dollars", Usd, archived = true)

    // 100 USD borrowed on an account archived since; 1 USD = 0.5 EUR.
    private val loan = Loan(
        id = LoanId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Car"),
        amount = PositiveDouble.unsafe(100.0),
        type = LoanType.BORROW,
        color = ColorInt(0),
        icon = null,
        account = oldDollars.id,
        note = null,
        dateTime = null,
        orderNum = 0.0,
    )

    private var loans = listOf(loan)
    private var lastSelectedAccount: Account? = null
    private val loanRepository = mockk<LoanRepository> {
        coEvery { findAll() } answers { loans }
        coEvery { findRecordsByLoanId(loan.id) } returns emptyList()
        coEvery { findMaxOrderNum() } returns 0.0
        coEvery { saveMany(any()) } returns Unit
    }
    private val loanTransactionsUseCase = mockk<LoanTransactionsUseCase>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)

    private val bike = loan.copy(
        id = LoanId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Bike"),
        amount = PositiveDouble.unsafe(900.0),
        account = bank.id,
        dateTime = FixedTime.localNow(),
    )
    private val addBike = LoanScreenEvent.OnLoanCreate(bike, createLoanTransaction = true)

    private val viewModel = LoanViewModel(
        loanRepository = loanRepository,
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns Eur },
        appPreferences = mockk<AppPreferences> {
            coEvery { lastSelectedAccountId() } answers { lastSelectedAccount?.id?.value?.toString() }
        },
        accountCreator = mockk(relaxed = true),
        loanTransactionsUseCase = loanTransactionsUseCase,
        exchangeUseCase = mockk<ExchangeUseCase> {
            coEvery { convert(any<PositiveValue>(), any()) } answers { Some(firstArg()) }
            coEvery { convert(PositiveValue(PositiveDouble.unsafe(100.0), Usd), to = Eur) } returns
                Some(PositiveValue(PositiveDouble.unsafe(50.0), Eur))
        },
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(bank, oldDollars) },
        timeConverter = TestTimeConverter(),
        timeProvider = FixedTime,
        // November 20 is picked, as soon as the picker opens.
        dateTimePicker = mockk<DateTimePicker> {
            every { pickDate(any<Instant>(), any()) } answers {
                secondArg<(LocalDate) -> Unit>()(LocalDate.of(2026, 11, 20))
            }
        },
        dispatchers = TestDispatchersProvider,
        userWrites = UserWrites(mockk(relaxed = true), saveHaptics),
    )

    @Test
    fun `a loan on an archived account is shown in its account's currency, and totalled converted`() {
        viewModel.runTest {
            pendingLoans.single().currencyCode shouldBe "USD"
            totalOwe shouldBe 50.0
            baseCurrency shouldBe "EUR"
        }
    }

    @Test
    fun `a loan paid back in equal payments with cents is completed`() {
        // given 600.24 lent from the bank, paid back in twelve payments of 50.02: added up as
        // doubles, they come to 600.2399999999999
        val lent = loan.copy(amount = PositiveDouble.unsafe(600.24), account = bank.id, type = LoanType.LEND)
        loans = listOf(lent)
        coEvery { loanRepository.findRecordsByLoanId(lent.id) } returns List(12) { payment(lent, 50.02) }

        viewModel.runTest {
            completedLoans.map { it.loan } shouldBe listOf(lent)
            pendingLoans shouldBe emptyList()
        }
    }

    @Test
    fun `the tiles count what's left of the open loans, borrowed and lent, in the base currency`() {
        // given the car's 100 USD, 50 EUR, borrowed; 300 EUR borrowed and 100 paid back; 500 EUR lent
        // and 200 got back; and 200 EUR lent and all got back, no longer open
        val mum = euros("Mum", 300.0, LoanType.BORROW, paidBack = 100.0)
        val laptop = euros("Laptop", 500.0, LoanType.LEND, paidBack = 200.0)
        val deposit = euros("Deposit", 200.0, LoanType.LEND, paidBack = 200.0)
        loans = listOf(loan, mum, laptop, deposit)

        viewModel.runTest {
            totalOwe shouldBe 250.0
            oweCount shouldBe 2
            totalOwed shouldBe 300.0
            owedCount shouldBe 1
            baseCurrency shouldBe "EUR"
        }
    }

    @Test
    fun `a side with no loan open counts none, so it has no tile`() {
        // given the car borrowed, and 200 EUR lent and all got back
        val deposit = euros("Deposit", 200.0, LoanType.LEND, paidBack = 200.0)
        loans = listOf(loan, deposit)

        viewModel.runTest {
            totalOwe shouldBe 50.0
            oweCount shouldBe 1
            totalOwed shouldBe 0.0
            owedCount shouldBe 0
        }
    }

    @Test
    fun `a new loan starts on the first account when the last one used is archived`() {
        // given
        lastSelectedAccount = oldDollars

        viewModel.runTest(events = listOf(LoanScreenEvent.OnAddLoan)) {
            loanModalData?.selectedAccount shouldBe bank
        }
    }

    @Test
    fun `a date picked for a new loan stays as the page loads again under its dialog`() {
        // given
        viewModel.runTest(events = listOf(LoanScreenEvent.OnAddLoan, LoanScreenEvent.OnChangeDate)) {}

        // when
        viewModel.runTest {
            // then
            dateTime shouldBe Instant.parse("2026-11-20T12:00:00Z")
        }

        // when: closed
        viewModel.runTest(events = listOf(LoanScreenEvent.OnLoanModalDismiss)) {
            // then
            dateTime shouldBe FixedTime.utcNow()
        }
    }

    @Test
    fun `the phone clicks for a new loan, not for a new order`() {
        // when
        viewModel.runTest(events = listOf(LoanScreenEvent.OnReordered(emptyList()))) {}

        // then
        coVerify(exactly = 1) { loanRepository.saveMany(any()) }
        verify { saveHaptics wasNot Called }

        // when
        viewModel.runTest(events = listOf(LoanScreenEvent.OnAddLoan, addBike)) {}

        // then
        verify(exactly = 1) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `a new loan is added after the others, with its transaction`() {
        // given
        coEvery { loanRepository.findMaxOrderNum() } returns 2.0

        // when
        viewModel.runTest(events = listOf(LoanScreenEvent.OnAddLoan, addBike)) {}

        // then
        coVerify(exactly = 1) {
            loanTransactionsUseCase.saveLoan(bike.copy(orderNum = 3.0), oldAccount = bank.id, createTransaction = true)
        }
    }

    @Test
    fun `a new loan's dialog closes once it's added, and stays open when it couldn't be`() {
        // given
        coEvery { loanTransactionsUseCase.saveLoan(any(), any(), any()) } throws SQLiteFullException()

        // when
        viewModel.runTest(events = listOf(LoanScreenEvent.OnAddLoan, LoanScreenEvent.OnChangeDate, addBike)) {
            // then
            (loanModalData != null) shouldBe true
            dateTime shouldBe Instant.parse("2026-11-20T12:00:00Z")
        }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }

        // given: there's room again
        coEvery { loanTransactionsUseCase.saveLoan(any(), any(), any()) } returns Unit

        // when
        viewModel.runTest(events = listOf(addBike)) {
            // then
            loanModalData shouldBe null
            dateTime shouldBe FixedTime.utcNow()
        }
    }

    @Test
    fun `a loan is added once however often Add is tapped, and closes no dialog opened since`() {
        // given: the save ends once this completes
        val saved = CompletableDeferred<Unit>()
        coEvery { loanTransactionsUseCase.saveLoan(any(), any(), any()) } coAnswers { saved.await() }

        // when: closed with × meanwhile, and another opened
        val addedTwice = listOf(LoanScreenEvent.OnAddLoan, addBike, addBike)
        val another = listOf(LoanScreenEvent.OnLoanModalDismiss, LoanScreenEvent.OnAddLoan, addBike)
        viewModel.runTest(events = addedTwice + another) {}
        runComposeTest(present = { viewModel.uiState() }, actions = { saved.complete(Unit) }) {
            // then
            (loanModalData != null) shouldBe true
        }
        coVerify(exactly = 1) { loanTransactionsUseCase.saveLoan(any(), any(), any()) }

        // when: added, then tapped once more as it closes
        viewModel.runTest(events = listOf(addBike, addBike)) {
            // then
            loanModalData shouldBe null
        }
        coVerify(exactly = 2) { loanTransactionsUseCase.saveLoan(any(), any(), any()) }
    }

    // A loan of [amount] from the bank, in euros, with one payment of [paidBack].
    private fun euros(name: String, amount: Double, type: LoanType, paidBack: Double): Loan {
        val euros = loan.copy(
            id = LoanId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            amount = PositiveDouble.unsafe(amount),
            type = type,
            account = bank.id,
        )
        coEvery { loanRepository.findRecordsByLoanId(euros.id) } returns listOf(payment(euros, paidBack))
        return euros
    }

    private fun payment(loan: Loan, amount: Double) = LoanRecord(
        id = LoanRecordId(UUID.randomUUID()),
        loan = loan.id,
        amount = PositiveDouble.unsafe(amount),
        note = null,
        dateTime = Instant.parse("2026-11-01T09:00:00Z"),
        interest = false,
        account = null,
        convertedAmount = null,
        type = LoanRecordType.DECREASE,
    )

    private fun account(name: String, asset: AssetCode, archived: Boolean) = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = asset,
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        type = AccountType.BANK,
        archived = archived,
        orderNum = 0.0,
    )

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
    }
}

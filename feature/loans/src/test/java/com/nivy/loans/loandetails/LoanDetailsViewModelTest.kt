package com.nivy.loans.loandetails

import android.database.sqlite.SQLiteFullException
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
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
import com.nivy.data.model.Transaction
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.domain.usecase.loan.NoLoanExchangeRate
import com.nivy.wallet.domain.pure.loan.LoanProgress
import com.nivy.loans.loan.data.DisplayLoanRecord
import com.nivy.loans.loandetails.events.DeleteLoanModalEvent
import com.nivy.loans.loandetails.events.LoanDetailsScreenEvent.OnAddRecord
import com.nivy.loans.loandetails.events.LoanDetailsScreenEvent.OnEditLoanClick
import com.nivy.loans.loandetails.events.LoanModalEvent
import com.nivy.loans.loandetails.events.LoanRecordModalEvent
import com.nivy.loans.model.CreateLoanRecordData
import com.nivy.loans.model.EditLoanRecordData
import com.nivy.navigation.LoanDetailsScreen
import com.nivy.navigation.Navigation
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.ui.time.impl.DateTimePicker
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

class LoanDetailsViewModelTest {

    private val bank = account("Bank", Eur)
    private val dollars = account("Dollars", Usd)
    private val loan = Loan(
        id = LoanId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Car"),
        amount = PositiveDouble.unsafe(1_000.0),
        type = LoanType.BORROW,
        color = ColorInt(0),
        icon = null,
        account = bank.id,
        note = null,
        dateTime = null,
        orderNum = 0.0,
    )
    private val payment = record(200.0, LoanRecordType.DECREASE, account = bank)
    private val interest = record(50.0, LoanRecordType.DECREASE, interest = true)
    private val moreLent = record(300.0, LoanRecordType.INCREASE)

    private var records = listOf(payment, interest, moreLent)
    private val loanRepository = mockk<LoanRepository>(relaxUnitFun = true) {
        coEvery { findById(loan.id) } answers { loan }
        coEvery { findRecordsByLoanId(loan.id) } answers { records }
        coEvery { findRecordById(any()) } answers { records.find { it.id == LoanRecordId(firstArg()) } }
    }
    private val paymentTransaction = mockk<Transaction>()
    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findLoanRecordTransaction(any()) } answers {
            paymentTransaction.takeIf { firstArg<UUID>() == payment.id.value }
        }
        coEvery { findLoanTransaction(any()) } returns null
    }

    // A record in dollars counts at 1 USD = 0.5 EUR toward the loan, kept in euros.
    private val loanTransactionsUseCase = mockk<LoanTransactionsUseCase>(relaxUnitFun = true) {
        coEvery { convertedAmount(any(), any(), any(), any()) } answers {
            val record = secondArg<LoanRecord>()
            if (record.account == dollars.id) PositiveDouble.unsafe(record.amount.value / 2) else null
        }
        coEvery { saveRecord(any(), any(), any()) } answers {
            val saved = secondArg<LoanRecord>()
            records = records.filterNot { it.id == saved.id } + saved
        }
    }
    private val deleteWithUndo = mockk<DeleteWithUndoUseCase>(relaxUnitFun = true)
    private val nav = mockk<Navigation>(relaxed = true)

    // November 20 and 18:45 are picked, as soon as the pickers open.
    private val dateTimePicker = mockk<DateTimePicker> {
        every { pickDate(any<LocalDate>(), any(), any(), any()) } answers {
            arg<(LocalDate) -> Unit>(3)(LocalDate.of(2026, 11, 20))
        }
        every { pickTime(any(), any()) } answers { secondArg<(LocalTime) -> Unit>()(LocalTime.of(18, 45)) }
    }
    private val toaster = mockk<Toaster>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)

    private val viewModel = LoanDetailsViewModel(
        loanRepository = loanRepository,
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns Eur },
        transactionRepository = transactionRepository,
        accountCreator = mockk(relaxed = true),
        loanTransactionsUseCase = loanTransactionsUseCase,
        deleteWithUndo = deleteWithUndo,
        nav = nav,
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(bank, dollars) },
        timeConverter = TestTimeConverter(),
        timeProvider = FixedTime,
        dateTimePicker = dateTimePicker,
        dispatchers = TestDispatchersProvider,
        userWrites = UserWrites(toaster, saveHaptics),
    ).also { it.screen = LoanDetailsScreen(loanId = loan.id.value) }

    /** A payment added, in a new one's dialog. */
    private val addPayment = LoanRecordModalEvent.OnCreateLoanRecord(
        CreateLoanRecordData(
            note = null,
            amount = 100.0,
            dateTime = Instant.parse("2026-11-10T10:00:00Z"),
            loanRecordType = LoanRecordType.DECREASE,
        )
    )

    /** The payment saved, as it was. */
    private val savePayment = LoanRecordModalEvent.OnEditLoanRecord(
        EditLoanRecordData(newLoanRecord = payment, originalLoanRecord = payment)
    )

    /** The payment's dialog, opened. */
    private val openPayment = LoanRecordModalEvent.OnClickLoanRecord(
        DisplayLoanRecord(payment, account = bank, loanCurrencyCode = "EUR", loanRecordCurrencyCode = "EUR")
    )

    @Test
    fun `a loan's page shows its records with their accounts, and how much is paid back`() {
        // when
        viewModel.runTest {
            // then
            baseCurrency shouldBe "EUR"
            displayLoanRecords.map { it.loanRecord } shouldBe listOf(payment, interest, moreLent)
            displayLoanRecords.first().account shouldBe bank
            displayLoanRecords.map { it.loanRecordTransaction } shouldBe listOf(true, false, false)
            progress shouldBe LoanProgress(total = 1_300.0, paid = 200.0, interestPaid = 50.0)
        }
    }

    @Test
    fun `the page shows nothing until all of the loan is read, then all of it at once`() {
        // given: its last payment's transaction comes once this completes
        val last = CompletableDeferred<Unit>()
        coEvery { transactionRepository.findLoanRecordTransaction(moreLent.id.value) } coAnswers {
            last.await()
            null
        }
        val states = mutableListOf<LoanDetailsScreenState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = { last.complete(Unit) },
        ) {
            // then
            loan shouldBe this@LoanDetailsViewModelTest.loan
        }
        states.first().loan shouldBe null
        states.filter { it.loan != null }.distinct() shouldBe listOf(states.last())
    }

    @Test
    fun `gone back to, the loan stays as it was left until all of it is read again`() {
        // given: a payment came in since, whose transaction doesn't come
        val left = mutableListOf<LoanDetailsScreenState>()
        viewModel.runTest { left += this }
        records = records + record(100.0, LoanRecordType.DECREASE)
        coEvery { transactionRepository.findLoanRecordTransaction(records.last().id.value) } coAnswers {
            awaitCancellation()
        }

        // when, then
        viewModel.runTest { this shouldBe left.single() }
    }

    @Test
    fun `a page just opened doesn't show the one left, whether it's another loan's or the same`() {
        // given: a loan that doesn't come
        viewModel.runTest {}
        coEvery { loanRepository.findById(any()) } coAnswers { awaitCancellation() }

        listOf(UUID.randomUUID(), loan.id.value).forEach { opened ->
            // when
            viewModel.screen = LoanDetailsScreen(loanId = opened)

            // then
            viewModel.runTest {
                loan shouldBe null
                displayLoanRecords shouldBe emptyList()
            }
        }
    }

    @Test
    fun `a payment saved only once another loan is open leaves that one's page there`() {
        // given: the save ends once this completes
        val saved = CompletableDeferred<Unit>()
        coEvery { loanTransactionsUseCase.saveRecord(any(), any(), any()) } coAnswers { saved.await() }
        val laptop = loan.copy(id = LoanId(UUID.randomUUID()))
        coEvery { loanRepository.findById(laptop.id) } returns laptop
        coEvery { loanRepository.findRecordsByLoanId(laptop.id) } returns emptyList()
        viewModel.runTest(events = listOf(openPayment, savePayment)) {}

        // when
        viewModel.screen = LoanDetailsScreen(loanId = laptop.id.value)
        runComposeTest(present = { viewModel.uiState() }, actions = { saved.complete(Unit) }) {
            // then
            loan shouldBe laptop
        }
    }

    @Test
    fun `a new record is saved converted to the loan's currency, with its transaction, and counted`() {
        // given
        val newPayment = CreateLoanRecordData(
            note = "Second",
            amount = 100.0,
            dateTime = Instant.parse("2026-11-10T10:00:00Z"),
            account = dollars,
            createLoanRecordTransaction = true,
            loanRecordType = LoanRecordType.DECREASE,
        )

        // when
        viewModel.runTest(events = listOf(OnAddRecord, LoanRecordModalEvent.OnCreateLoanRecord(newPayment))) {
            // then
            progress.paid shouldBe 250.0
        }
        val saved = records.last()
        saved.amount shouldBe PositiveDouble.unsafe(100.0)
        saved.convertedAmount shouldBe PositiveDouble.unsafe(50.0)
        saved.account shouldBe dollars.id
        coVerify(exactly = 1) { loanTransactionsUseCase.saveRecord(loan, saved, createTransaction = true) }
    }

    @Test
    fun `a record in another currency with no exchange rate isn't saved, and the page says why`() {
        // given
        coEvery { loanTransactionsUseCase.convertedAmount(any(), any(), any(), any()) } throws
            NoLoanExchangeRate(listOf(Usd))
        val newPayment = CreateLoanRecordData(
            note = null,
            amount = 100.0,
            dateTime = Instant.parse("2026-11-10T10:00:00Z"),
            account = dollars,
            loanRecordType = LoanRecordType.DECREASE,
        )

        // when
        viewModel.runTest(events = listOf(OnAddRecord, LoanRecordModalEvent.OnCreateLoanRecord(newPayment))) {}

        // then
        coVerify(exactly = 0) { loanTransactionsUseCase.saveRecord(any(), any(), any()) }
        coVerify(exactly = 1) { toaster.show(R.string.msg_no_loan_exchange_rate, "USD") }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
    }

    @Test
    fun `when a record can't be converted, the page says why and shows the loan as it was`() {
        // given
        coEvery { loanTransactionsUseCase.saveLoan(any(), any(), any()) } throws
            NoLoanExchangeRate(listOf(Usd))
        val moved = loan.copy(account = dollars.id)

        // when
        viewModel.runTest(events = moveTo(moved)) {
            // then
            waitModalVisible shouldBe false
        }
        coVerify(exactly = 1) { toaster.show(R.string.msg_no_loan_exchange_rate, "USD") }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
        // Loaded once, when the page opened.
        coVerify(exactly = 1) { loanRepository.findRecordsByLoanId(loan.id) }
    }

    @Test
    fun `a dialog closes once it's saved, and the next one is from now again`() {
        // given: dated November 20, except the payment
        val opened = listOf(
            listOf(OnAddRecord, LoanRecordModalEvent.OnChangeDate, addPayment),
            listOf(openPayment, savePayment),
            listOf(OnEditLoanClick, LoanModalEvent.OnChangeDate, LoanModalEvent.OnEditLoanModal(loan, true)),
        )

        opened.forEach { events ->
            // when
            viewModel.runTest(events = events) {
                // then
                loanRecordModalData shouldBe null
                loanModalData shouldBe null
                dateTime shouldBe FixedTime.utcNow()
            }
        }
        verify(exactly = 3) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `a dialog stays open while nothing is saved, for want of an exchange rate or of room on the phone`() {
        listOf(NoLoanExchangeRate(listOf(Usd)), SQLiteFullException()).forEach { failure ->
            // given
            coEvery { loanTransactionsUseCase.saveRecord(any(), any(), any()) } throws failure
            coEvery { loanTransactionsUseCase.saveLoan(any(), any(), any()) } throws failure

            // when, then
            listOf(OnAddRecord to addPayment, openPayment to savePayment).forEach { (open, save) ->
                var dialog: LoanRecordModalData? = null
                viewModel.runTest(events = listOf(open)) { dialog = loanRecordModalData }
                viewModel.runTest(events = listOf(save)) { loanRecordModalData shouldBe dialog }
            }
            viewModel.runTest(events = listOf(LoanRecordModalEvent.OnDismissLoanRecord) + moveTo(loan)) {
                loanModalData?.loan shouldBe loan
                waitModalVisible shouldBe false
            }
            viewModel.runTest(events = listOf(LoanModalEvent.OnDismissLoanModal)) {}
        }
        coVerify(exactly = 3) { toaster.show(R.string.msg_no_loan_exchange_rate, "USD") }
        coVerify(exactly = 3) { toaster.show(R.string.msg_change_not_saved) }
        verify(exactly = 6) { saveHaptics.ended(saved = false) }
    }

    @Test
    fun `more taps on Add, while the first one saves and once it has, add nothing`() {
        // given: the save ends once this completes
        val saved = CompletableDeferred<Unit>()
        coEvery { loanTransactionsUseCase.saveRecord(any(), any(), any()) } coAnswers { saved.await() }

        // when
        viewModel.runTest(events = listOf(OnAddRecord, addPayment, addPayment)) {
            // then
            (loanRecordModalData != null) shouldBe true
        }

        // when
        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                saved.complete(Unit)
                viewModel.onEvent(addPayment)
            },
        ) {
            // then
            loanRecordModalData shouldBe null
        }
        coVerify(exactly = 1) { loanTransactionsUseCase.saveRecord(any(), any(), any()) }
    }

    @Test
    fun `a save that ends late closes only its own dialog, not one opened since`() {
        // given: the save ends once this completes
        val saved = CompletableDeferred<Unit>()
        coEvery { loanTransactionsUseCase.saveRecord(any(), any(), any()) } coAnswers { saved.await() }

        // when: closed with × meanwhile, and the loan's opened
        val closed = listOf(openPayment, savePayment, LoanRecordModalEvent.OnDismissLoanRecord)
        viewModel.runTest(events = closed + moveTo(loan)) {
            // then: it isn't saved before the first is, nor waited for
            (loanModalData != null) shouldBe true
            waitModalVisible shouldBe false
        }

        // when
        runComposeTest(present = { viewModel.uiState() }, actions = { saved.complete(Unit) }) {
            // then
            loanModalData?.loan shouldBe loan
        }
        coVerify(exactly = 0) { loanTransactionsUseCase.saveLoan(any(), any(), any()) }

        // when
        viewModel.runTest(events = moveTo(loan)) {
            // then
            loanModalData shouldBe null
            waitModalVisible shouldBe false
        }
        coVerify(exactly = 1) { loanTransactionsUseCase.saveLoan(loan, bank.id, createTransaction = true) }
    }

    @Test
    fun `the wait stays while the loan's payments are worked out again, the dialog open under it`() {
        // given: the save ends once this completes
        val saved = CompletableDeferred<Unit>()
        coEvery { loanTransactionsUseCase.saveLoan(any(), any(), any()) } coAnswers { saved.await() }

        // when: the question's button was tapped twice
        viewModel.runTest(events = moveTo(loan) + moveTo(loan).drop(1)) {
            // then
            (loanModalData != null) shouldBe true
            waitModalVisible shouldBe true
        }

        // when
        runComposeTest(present = { viewModel.uiState() }, actions = { saved.complete(Unit) }) {
            // then
            loanModalData shouldBe null
            waitModalVisible shouldBe false
        }
        coVerify(exactly = 1) { loanTransactionsUseCase.saveLoan(any(), any(), any()) }
    }

    @Test
    fun `a payment deleted while its dialog saves is deleted after it, and Undo says it as it was saved`() {
        // given: moved to dollars, and more borrowed now; the save ends once this completes
        val saved = CompletableDeferred<Unit>()
        val moved = payment.copy(account = dollars.id, type = LoanRecordType.INCREASE)
        coEvery { loanTransactionsUseCase.saveRecord(any(), any(), any()) } coAnswers {
            saved.await()
            records = listOf(secondArg())
        }
        val savePayment = LoanRecordModalEvent.OnEditLoanRecord(
            EditLoanRecordData(newLoanRecord = moved, originalLoanRecord = payment)
        )

        // when
        viewModel.runTest(
            events = listOf(openPayment, savePayment, LoanRecordModalEvent.OnDeleteLoanRecord(payment))
        ) {}

        // then
        coVerify(exactly = 0) { deleteWithUndo.loanPayment(any(), any(), any()) }

        // when
        runComposeTest(present = { viewModel.uiState() }, actions = { saved.complete(Unit) }) {}

        // then
        coVerify(exactly = 1) { deleteWithUndo.loanPayment(payment.id, Usd, AmountKind.Income) }
    }

    @Test
    fun `a record without a positive amount isn't saved`() {
        // given
        val nothing = CreateLoanRecordData(
            note = null,
            amount = 0.0,
            dateTime = Instant.parse("2026-11-10T10:00:00Z"),
            loanRecordType = LoanRecordType.DECREASE,
        )

        // when
        viewModel.runTest(events = listOf(OnAddRecord, LoanRecordModalEvent.OnCreateLoanRecord(nothing))) {}

        // then
        coVerify(exactly = 0) { loanTransactionsUseCase.saveRecord(any(), any(), any()) }
    }

    @Test
    fun `an edited record is converted from the original, recalculated only when asked`() {
        // given
        val edited = payment.copy(amount = PositiveDouble.unsafe(250.0))
        val oldRecord = slot<LoanRecord>()
        val recalculate = slot<Boolean>()
        coEvery {
            loanTransactionsUseCase.convertedAmount(any(), edited, capture(oldRecord), capture(recalculate))
        } returns null

        // when
        viewModel.runTest(
            events = listOf(
                openPayment,
                LoanRecordModalEvent.OnEditLoanRecord(
                    EditLoanRecordData(
                        newLoanRecord = edited,
                        originalLoanRecord = payment,
                        reCalculateLoanAmount = true,
                    )
                )
            )
        ) {
            // then
            progress.paid shouldBe 250.0
        }
        oldRecord.captured shouldBe payment
        recalculate.captured shouldBe true
        coVerify(exactly = 1) { loanTransactionsUseCase.saveRecord(loan, edited, createTransaction = false) }
    }

    @Test
    fun `deleting a record deletes it, to be undone, and reloads the page`() {
        // when
        viewModel.runTest(events = listOf(LoanRecordModalEvent.OnDeleteLoanRecord(payment))) {}

        // then
        coVerify(exactly = 1) { deleteWithUndo.loanPayment(payment.id, Eur, AmountKind.Spending) }
        coVerify(exactly = 2) { loanRepository.findRecordsByLoanId(loan.id) }
    }

    @Test
    fun `editing the loan saves it from its old account, with its transaction, and closes the wait`() {
        // given
        val moved = loan.copy(account = dollars.id)

        // when
        viewModel.runTest(events = moveTo(moved)) {
            // then
            waitModalVisible shouldBe false
        }
        coVerify(exactly = 1) {
            loanTransactionsUseCase.saveLoan(moved, oldAccount = bank.id, createTransaction = true)
        }
    }

    @Test
    fun `the loan's dialog knows which currencies its payments are in, the main one without an account`() {
        // given
        records = listOf(payment, record(100.0, LoanRecordType.DECREASE, account = dollars), interest)

        // when
        viewModel.runTest(events = listOf(OnEditLoanClick)) {
            // then
            loanModalData?.paymentCurrencies shouldBe setOf("EUR", "USD")
        }
    }

    @Test
    fun `deleting the loan deletes it, with its records and transactions, and leaves its page`() {
        // when
        viewModel.runTest(events = listOf(DeleteLoanModalEvent.OnDeleteLoan)) {
            // then
            isDeleteModalVisible shouldBe false
        }
        coVerifyOrder {
            loanTransactionsUseCase.deleteLoan(loan.id)
            nav.back()
        }
    }

    @Test
    fun `the phone clicks for a record added, one edited and the loan edited`() {
        // when
        viewModel.runTest(
            events = listOf(
                OnAddRecord,
                addPayment,
                openPayment,
                savePayment,
                OnEditLoanClick,
                LoanModalEvent.OnEditLoanModal(loan, false),
            )
        ) {}

        // then
        verify(exactly = 3) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `deleting a record, then the loan, is silent`() {
        // when
        viewModel.runTest(
            events = listOf(LoanRecordModalEvent.OnDeleteLoanRecord(payment), DeleteLoanModalEvent.OnDeleteLoan)
        ) {}

        // then
        coVerify(exactly = 1) { loanTransactionsUseCase.deleteLoan(loan.id) }
        verify { saveHaptics wasNot Called }
    }

    @Test
    fun `a date picked for a payment keeps its time, and a time picked keeps its date`() {
        // when
        viewModel.runTest(events = listOf(openPayment, LoanRecordModalEvent.OnChangeDate)) {
            // then
            loanRecordModalData?.loanRecord?.dateTime shouldBe Instant.parse("2026-11-20T10:00:00Z")
            loanModalData shouldBe null
        }
        verify { dateTimePicker.pickDate(LocalDate.of(2026, 11, 1), any(), any(), any()) }

        // when
        viewModel.runTest(events = listOf(openPayment, LoanRecordModalEvent.OnChangeTime)) {
            // then
            loanRecordModalData?.loanRecord?.dateTime shouldBe Instant.parse("2026-11-01T18:45:00Z")
        }
        verify { dateTimePicker.pickTime(LocalTime.of(10, 0), any()) }
    }

    @Test
    fun `a date and a time picked for the loan, which had none, start from now`() {
        // when
        viewModel.runTest(
            events = listOf(OnEditLoanClick, LoanModalEvent.OnChangeDate)
        ) {
            // then
            loanModalData?.loan?.dateTime shouldBe LocalDateTime.of(2026, 11, 20, 12, 0)
        }
        verify { dateTimePicker.pickDate(LocalDate.of(2026, 11, 15), any(), any(), any()) }

        // when
        viewModel.runTest(events = listOf(LoanModalEvent.OnChangeTime)) {
            // then
            loanModalData?.loan?.dateTime shouldBe LocalDateTime.of(2026, 11, 20, 18, 45)
        }
    }

    @Test
    fun `a new payment has the date and the time picked, and the next one is from now again`() {
        // when
        viewModel.runTest(
            events = listOf(
                OnAddRecord,
                LoanRecordModalEvent.OnChangeDate,
                LoanRecordModalEvent.OnChangeTime,
            )
        ) {
            // then
            dateTime shouldBe Instant.parse("2026-11-20T18:45:00Z")
        }

        // when: closed, with a picker left open
        viewModel.runTest(
            events = listOf(LoanRecordModalEvent.OnDismissLoanRecord, LoanRecordModalEvent.OnChangeDate)
        ) {
            // then
            dateTime shouldBe Instant.parse("2026-11-15T12:00:00Z")
        }
    }

    @Test
    fun `a date picked for a new payment stays as the page loads again under its dialog`() {
        // given
        viewModel.runTest(events = listOf(OnAddRecord, LoanRecordModalEvent.OnChangeDate)) {}

        // when
        viewModel.runTest {
            // then
            dateTime shouldBe Instant.parse("2026-11-20T12:00:00Z")
        }
    }

    // The loan's dialog, saved as [moved] once what changes with its account is agreed to.
    private fun moveTo(moved: Loan) =
        listOf(OnEditLoanClick, LoanModalEvent.PerformCalculation, LoanModalEvent.OnEditLoanModal(moved, true))

    private fun record(
        amount: Double,
        type: LoanRecordType,
        interest: Boolean = false,
        account: Account? = null,
    ) = LoanRecord(
        id = LoanRecordId(UUID.randomUUID()),
        loan = loan.id,
        amount = PositiveDouble.unsafe(amount),
        note = null,
        dateTime = Instant.parse("2026-11-01T10:00:00Z"),
        interest = interest,
        account = account?.id,
        convertedAmount = null,
        type = type,
    )

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))

        fun account(name: String, asset: AssetCode) = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            asset = asset,
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.BANK,
            archived = false,
            orderNum = 0.0,
        )
    }
}

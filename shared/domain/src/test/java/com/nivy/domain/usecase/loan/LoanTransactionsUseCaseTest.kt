package com.nivy.domain.usecase.loan

import arrow.core.None
import arrow.core.Some
import com.nivy.base.model.AccountType
import com.nivy.base.model.LoanRecordType
import com.nivy.base.model.LoanType
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanId
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.LoanRecordId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.wallet.utils.AmountKind
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

class LoanTransactionsUseCaseTest {
    private val transactionRepository = mockk<TransactionRepository>(relaxed = true)
    private val loanRepository = mockk<LoanRepository>(relaxed = true)
    private val categoryRepository = mockk<CategoryRepository>(relaxed = true)
    private val accountRepository = mockk<AccountRepository>()
    private val currencyRepository = mockk<CurrencyRepository>()
    private val exchangeUseCase = mockk<ExchangeUseCase>()
    private val timeProvider = mockk<TimeProvider>()
    private val creditCardRepository = mockk<CreditCardRepository>()

    // The database transaction's block runs as it is; inTransaction says when, and writes says,
    // for each write in turn, whether it was made within one.
    private var inTransaction = false
    private val writes = mutableListOf<Boolean>()
    private val databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R {
            inTransaction = true
            return try {
                block()
            } finally {
                inTransaction = false
            }
        }
    }

    private val undoOffers = UndoOffers(mockk())

    private val useCase = LoanTransactionsUseCase(
        transactionRepository = transactionRepository,
        loanRepository = loanRepository,
        categoryRepository = categoryRepository,
        accountRepository = accountRepository,
        currencyRepository = currencyRepository,
        exchangeUseCase = exchangeUseCase,
        timeProvider = timeProvider,
        creditCardChargeUseCase = CreditCardChargeUseCase(creditCardRepository, TestTimeConverter()),
        databaseTransaction = databaseTransaction,
        undoOffers = undoOffers,
    )

    init {
        coEvery { accountRepository.findById(BgnAccount.id) } returns BgnAccount
        coEvery { accountRepository.findById(EurAccount.id) } returns EurAccount
        coEvery { accountRepository.findById(UsdAccount.id) } returns UsdAccount
        coEvery { currencyRepository.getBaseCurrency() } returns Bgn
        coEvery { exchangeUseCase.hasRate(any()) } returns true
        coEvery { categoryRepository.findAll() } returns listOf(LoansCategory)
        coEvery { transactionRepository.findLoanTransaction(any()) } returns null
        coEvery { transactionRepository.findLoanRecordTransaction(any()) } returns null
        coEvery { timeProvider.utcNow() } returns Now
        coEvery { transactionRepository.save(any()) } answers { writes += inTransaction }
        coEvery { transactionRepository.deleteById(any()) } answers { writes += inTransaction }
        coEvery { loanRepository.save(any()) } answers { writes += inTransaction }
        coEvery { loanRepository.deleteById(any()) } answers { writes += inTransaction }
        coEvery { loanRepository.saveRecord(any()) } answers { writes += inTransaction }
        coEvery { loanRepository.deleteRecordById(any()) } answers { writes += inTransaction }
    }

    @Test
    fun `borrowing creates an income in the loan's account`() = runTest {
        // when
        useCase.syncLoanTransaction(BorrowedLoan, create = true)

        // then
        val saved = slot<Transaction>()
        coVerify { transactionRepository.save(capture(saved)) }
        val income = saved.captured.shouldBeInstanceOf<Income>()
        income.account shouldBe BgnAccount.id
        income.value shouldBe PositiveValue(PositiveDouble.unsafe(500.0), Bgn)
        income.title shouldBe BorrowedLoan.name
        income.category shouldBe LoansCategory.id
        income.time shouldBe Now
        income.metadata.loanId shouldBe BorrowedLoan.id.value
        income.metadata.loanRecordId shouldBe null
    }

    @Test
    fun `a loan with a date dates its transaction by it`() = runTest {
        // given
        coEvery { timeProvider.getZoneId() } returns ZoneOffset.UTC
        val loan = BorrowedLoan.copy(dateTime = LocalDateTime.of(2024, 1, 15, 10, 0))

        // when
        useCase.syncLoanTransaction(loan, create = true)

        // then
        val saved = slot<Transaction>()
        coVerify { transactionRepository.save(capture(saved)) }
        saved.captured.time shouldBe Instant.parse("2024-01-15T10:00:00Z")
    }

    @Test
    fun `editing a loan without a date keeps its transaction's date`() = runTest {
        // given
        val made = Instant.parse("2022-05-04T09:00:00Z")
        coEvery { transactionRepository.findLoanTransaction(BorrowedLoan.id.value) } returns
            mockk<Transaction>(relaxed = true) { every { time } returns made }

        // when: it's renamed
        useCase.syncLoanTransaction(BorrowedLoan.copy(name = NotBlankTrimmedString.unsafe("Car, half")), create = true)

        // then
        val saved = slot<Transaction>()
        coVerify { transactionRepository.save(capture(saved)) }
        saved.captured.time shouldBe made
    }

    @Test
    fun `editing a loan keeps its transaction's card, and the day the card charged it`() = runTest {
        // given: lent on 3 February, paid with a card that charged on the 10th then, so on 10 March
        val card = card(chargeDay = 20)
        val loan = lentWith(card, charged = Instant.parse("2024-03-10T10:00:00Z"))

        // when: it's renamed
        useCase.syncLoanTransaction(loan.copy(name = NotBlankTrimmedString.unsafe("Car, half")), create = true)

        // then
        val saved = slot<Transaction>()
        coVerify { transactionRepository.save(capture(saved)) }
        saved.captured.metadata.creditCard shouldBe card.id
        saved.captured.metadata.purchaseDateTime shouldBe Instant.parse("2024-02-03T10:00:00Z")
        saved.captured.time shouldBe Instant.parse("2024-03-10T10:00:00Z")
    }

    @Test
    fun `a loan moved to another day has its transaction charged by the card's days as they are`() = runTest {
        // given
        val card = card(chargeDay = 20)
        val loan = lentWith(card, charged = Instant.parse("2024-03-10T10:00:00Z"))

        // when: lent on 4 January
        useCase.syncLoanTransaction(
            loan.copy(dateTime = LocalDateTime.of(2024, 1, 4, 10, 0)),
            create = true,
        )

        // then
        val saved = slot<Transaction>()
        coVerify { transactionRepository.save(capture(saved)) }
        saved.captured.metadata.purchaseDateTime shouldBe Instant.parse("2024-01-04T10:00:00Z")
        saved.captured.time shouldBe Instant.parse("2024-02-20T10:00:00Z")
    }

    private fun card(chargeDay: Int): CreditCard = CreditCard(
        id = CreditCardId(UUID.randomUUID()),
        account = BgnAccount.id,
        name = NotBlankTrimmedString.unsafe("Visa"),
        chargeDay = chargeDay,
        statementClosingDay = null,
        creditLimit = null,
    ).also { coEvery { creditCardRepository.findById(it.id) } returns it }

    // Lent on 3 February 2024 at 10:00 with the card, which charged it at [charged].
    private fun lentWith(card: CreditCard, charged: Instant): Loan {
        coEvery { timeProvider.getZoneId() } returns ZoneOffset.UTC
        val loan = BorrowedLoan.copy(type = LoanType.LEND, dateTime = LocalDateTime.of(2024, 2, 3, 10, 0))
        coEvery { transactionRepository.findLoanTransaction(loan.id.value) } returns Expense(
            id = TransactionId(UUID.randomUUID()),
            title = loan.name,
            description = null,
            category = LoansCategory.id,
            time = charged,
            settled = true,
            metadata = TransactionMetadata(
                recurringRuleId = null,
                paidForDateTime = null,
                loanId = loan.id.value,
                loanRecordId = null,
                purchaseDateTime = Instant.parse("2024-02-03T10:00:00Z"),
                creditCard = card.id,
            ),
            value = PositiveValue(loan.amount, Bgn),
            account = BgnAccount.id,
        )
        return loan
    }

    @Test
    fun `editing a loan keeps its transaction left out of the statistics`() = runTest {
        // given
        coEvery { transactionRepository.findLoanTransaction(BorrowedLoan.id.value) } returns Income(
            id = TransactionId(UUID.randomUUID()),
            title = BorrowedLoan.name,
            description = null,
            category = LoansCategory.id,
            time = Now,
            settled = true,
            metadata = TransactionMetadata(
                recurringRuleId = null,
                paidForDateTime = null,
                loanId = BorrowedLoan.id.value,
                loanRecordId = null,
                purchaseDateTime = null,
                leftOut = true,
            ),
            value = PositiveValue(BorrowedLoan.amount, Bgn),
            account = BgnAccount.id,
        )

        // when: it's renamed
        useCase.syncLoanTransaction(BorrowedLoan.copy(name = NotBlankTrimmedString.unsafe("Car, half")), create = true)

        // then
        val saved = slot<Transaction>()
        coVerify { transactionRepository.save(capture(saved)) }
        saved.captured.metadata.leftOut shouldBe true
    }

    @Test
    fun `not creating deletes the existing loan transaction`() = runTest {
        // given
        val existing = mockk<Transaction>(relaxed = true)
        coEvery { transactionRepository.findLoanTransaction(BorrowedLoan.id.value) } returns existing

        // when
        useCase.syncLoanTransaction(BorrowedLoan, create = false)

        // then
        coVerify { transactionRepository.deleteById(existing.id) }
        coVerify(exactly = 0) { transactionRepository.save(any()) }
    }

    @Test
    fun `paying back a borrowed loan is an expense`() = runTest {
        // given
        val record = record(type = LoanRecordType.DECREASE, account = BgnAccount.id)

        // when
        useCase.syncLoanRecordTransaction(BorrowedLoan, record, create = true)

        // then
        val saved = slot<Transaction>()
        coVerify { transactionRepository.save(capture(saved)) }
        val expense = saved.captured.shouldBeInstanceOf<Expense>()
        expense.time shouldBe record.dateTime
        expense.metadata.loanRecordId shouldBe record.id.value
    }

    @Test
    fun `record in the loan's currency has no converted amount`() = runTest {
        // when
        val converted = useCase.convertedAmount(
            loanAccount = BgnAccount.id,
            record = record(type = LoanRecordType.DECREASE, account = BgnAccount.id),
        )

        // then
        converted shouldBe null
    }

    @Test
    fun `new record in another currency is converted`() = runTest {
        // given
        coEvery {
            exchangeUseCase.convert(PositiveValue(PositiveDouble.unsafe(100.0), Eur), to = Bgn)
        } returns Some(PositiveValue(PositiveDouble.unsafe(195.0), Bgn))

        // when
        val converted = useCase.convertedAmount(
            loanAccount = BgnAccount.id,
            record = record(type = LoanRecordType.DECREASE, account = EurAccount.id),
        )

        // then
        converted shouldBe PositiveDouble.unsafe(195.0)
    }

    @Test
    fun `a record in another currency with no rate isn't taken one for one, as it can't be converted`() = runTest {
        // given
        coEvery { exchangeUseCase.convert(any<PositiveValue>(), any()) } returns None

        // when, then
        shouldThrow<NoLoanExchangeRate> {
            useCase.convertedAmount(
                loanAccount = BgnAccount.id,
                record = record(type = LoanRecordType.DECREASE, account = EurAccount.id),
            )
        }
    }

    @Test
    fun `what can't be converted names the currencies without a rate, never the main one`() = runTest {
        // given: BGN is the main currency
        coEvery { exchangeUseCase.convert(any<PositiveValue>(), any()) } returns None
        val inEuros = record(type = LoanRecordType.DECREASE, account = EurAccount.id)
        val inLev = record(type = LoanRecordType.DECREASE, account = BgnAccount.id)
        suspend fun missing(record: LoanRecord, loanAccount: Account) =
            shouldThrow<NoLoanExchangeRate> { useCase.convertedAmount(loanAccount.id, record) }.missing

        // when only dollars have none
        coEvery { exchangeUseCase.hasRate(Usd) } returns false

        // then
        missing(inEuros, UsdAccount) shouldBe listOf(Usd)
        missing(inLev, UsdAccount) shouldBe listOf(Usd)

        // when euros have none either
        coEvery { exchangeUseCase.hasRate(Eur) } returns false

        // then
        missing(inEuros, UsdAccount) shouldBe listOf(Eur, Usd)
        missing(inEuros, BgnAccount) shouldBe listOf(Eur)

        // when a download has just brought both
        coEvery { exchangeUseCase.hasRate(any()) } returns true

        // then
        missing(inEuros, UsdAccount) shouldBe listOf(Eur, Usd)
        missing(inLev, UsdAccount) shouldBe listOf(Usd)
    }

    @Test
    fun `when one record can't be converted, an account change converts none of them`() = runTest {
        // given: the loan moves from BGN to EUR; its records are in BGN, which converts, and USD
        val loan = BorrowedLoan.copy(account = EurAccount.id)
        val inLev = record(type = LoanRecordType.DECREASE, account = BgnAccount.id)
        val inDollars = record(type = LoanRecordType.DECREASE, account = UsdAccount.id)
        coEvery { loanRepository.findRecordsByLoanId(loan.id) } returns listOf(inLev, inDollars)
        coEvery { exchangeUseCase.convert(PositiveValue(inLev.amount, Bgn), to = Eur) } returns
            Some(PositiveValue(PositiveDouble.unsafe(51.0), Eur))
        coEvery { exchangeUseCase.convert(PositiveValue(inDollars.amount, Usd), to = Eur) } returns None

        // when
        shouldThrow<NoLoanExchangeRate> { useCase.recalculateRecords(loan, oldAccount = BgnAccount.id) }

        // then
        coVerify(exactly = 0) { loanRepository.saveRecord(any()) }
    }

    @Test
    fun `edited amount keeps the old rate`() = runTest {
        // given
        val old = record(type = LoanRecordType.DECREASE, account = EurAccount.id)
            .copy(convertedAmount = PositiveDouble.unsafe(200.0))
        val new = old.copy(amount = PositiveDouble.unsafe(50.0))

        // when
        val converted = useCase.convertedAmount(
            loanAccount = BgnAccount.id,
            record = new,
            oldRecord = old,
        )

        // then
        converted shouldBe PositiveDouble.unsafe(100.0)
    }

    @Test
    fun `changing a loan's type flips the records' existing transactions`() = runTest {
        // given: a borrowed loan, repaid with an expense, is changed to a lent one
        val repaid = record(type = LoanRecordType.DECREASE, account = BgnAccount.id)
        val noTransaction = record(type = LoanRecordType.DECREASE, account = BgnAccount.id)
        coEvery { loanRepository.findRecordsByLoanId(BorrowedLoan.id) } returns
            listOf(repaid, noTransaction)
        coEvery { transactionRepository.findLoanRecordTransaction(repaid.id.value) } returns
            mockk<Expense>(relaxed = true)
        val lent = BorrowedLoan.copy(type = LoanType.LEND)

        // when
        useCase.syncRecordTransactions(lent)

        // then: being paid back on a lent loan is income; a record without one gets none
        val saved = slot<Transaction>()
        coVerify(exactly = 1) { transactionRepository.save(capture(saved)) }
        saved.captured.shouldBeInstanceOf<Income>().metadata.loanRecordId shouldBe repaid.id.value
    }

    @Test
    fun `saving a loan converts its records, then saves it and its transactions, in one database transaction`() =
        runTest {
            // given: the loan moves from BGN to EUR; more was borrowed in BGN, with an income
            val loan = BorrowedLoan.copy(account = EurAccount.id)
            val more = record(type = LoanRecordType.INCREASE, account = BgnAccount.id)
            coEvery { loanRepository.findRecordsByLoanId(loan.id) } returns listOf(more)
            coEvery { transactionRepository.findLoanRecordTransaction(more.id.value) } returns
                mockk<Income>(relaxed = true)
            coEvery { exchangeUseCase.convert(PositiveValue(more.amount, Bgn), to = Eur) } returns
                Some(PositiveValue(PositiveDouble.unsafe(51.0), Eur))

            // when
            useCase.saveLoan(loan, oldAccount = BgnAccount.id, createTransaction = true)

            // then: the record, the loan, its transaction and the record's
            coVerify { loanRepository.saveRecord(more.copy(convertedAmount = PositiveDouble.unsafe(51.0))) }
            coVerify { loanRepository.save(loan) }
            writes shouldBe listOf(true, true, true, true)
        }

    @Test
    fun `deleting a loan deletes its transactions, its records and the loan, in one database transaction`() =
        runTest {
            // given
            val repaid = record(type = LoanRecordType.DECREASE, account = BgnAccount.id)
            coEvery { transactionRepository.findAllByLoanId(BorrowedLoan.id.value) } returns
                listOf(mockk<Expense>(relaxed = true))
            coEvery { loanRepository.findRecordsByLoanId(BorrowedLoan.id) } returns listOf(repaid)
            // A payment of it deleted just before, which could still be taken back.
            undoOffers.offer(Undoable.DeletedLoanPayment(repaid, Bgn, AmountKind.Spending)) {}

            // when
            useCase.deleteLoan(BorrowedLoan.id)

            // then
            coVerify { loanRepository.deleteRecordById(repaid.id) }
            coVerify { loanRepository.deleteById(BorrowedLoan.id) }
            writes shouldBe listOf(true, true, true)
            undoOffers.current.value shouldBe null
        }

    @Test
    fun `saving a record saves it and its transaction in one database transaction`() = runTest {
        // given
        val repaid = record(type = LoanRecordType.DECREASE, account = BgnAccount.id)

        // when
        useCase.saveRecord(BorrowedLoan, repaid, createTransaction = true)

        // then
        coVerify { loanRepository.saveRecord(repaid) }
        writes shouldBe listOf(true, true)
    }

    @Test
    fun `deleting a record deletes it and its transaction in one database transaction`() = runTest {
        // given
        val repaid = record(type = LoanRecordType.DECREASE, account = BgnAccount.id)
        coEvery { transactionRepository.findLoanRecordTransaction(repaid.id.value) } returns
            mockk<Expense>(relaxed = true)

        // when
        useCase.deleteRecord(repaid.id)

        // then
        coVerify { loanRepository.deleteRecordById(repaid.id) }
        writes shouldBe listOf(true, true)
    }

    @Test
    fun `an account's new currency and what its payment counts for then are saved in one database transaction`() =
        runTest {
            // given: a payment made from the EUR account, which turns out to be in USD
            val inDollars = EurAccount.copy(asset = Usd)
            coEvery { accountRepository.save(inDollars) } answers {
                writes += inTransaction
                coEvery { accountRepository.findById(EurAccount.id) } returns inDollars
            }
            val repaid = record(type = LoanRecordType.DECREASE, account = EurAccount.id)
            coEvery { loanRepository.findAll() } returns listOf(BorrowedLoan)
            coEvery { loanRepository.findRecordsByLoanId(BorrowedLoan.id) } returns listOf(repaid)
            coEvery { exchangeUseCase.convert(PositiveValue(repaid.amount, Usd), to = Bgn) } returns
                Some(PositiveValue(PositiveDouble.unsafe(170.0), Bgn))

            // when
            useCase.saveAccount(inDollars)

            // then: the account, then the payment
            coVerify { loanRepository.saveRecord(repaid.copy(convertedAmount = PositiveDouble.unsafe(170.0))) }
            writes shouldBe listOf(true, true)
        }

    @Test
    fun `an edited loan transaction updates the loan and converts its records in one database transaction`() =
        runTest {
            // given: the loan's income moves to the EUR account
            coEvery { timeProvider.getZoneId() } returns ZoneOffset.UTC
            coEvery { loanRepository.findById(BorrowedLoan.id) } returns BorrowedLoan
            val repaid = record(type = LoanRecordType.DECREASE, account = BgnAccount.id)
            coEvery { loanRepository.findRecordsByLoanId(BorrowedLoan.id) } returns listOf(repaid)
            coEvery { exchangeUseCase.convert(PositiveValue(repaid.amount, Bgn), to = Eur) } returns
                Some(PositiveValue(PositiveDouble.unsafe(51.0), Eur))
            val borrowed = Income(
                id = TransactionId(UUID.randomUUID()),
                title = BorrowedLoan.name,
                description = null,
                category = LoansCategory.id,
                time = Now,
                settled = true,
                metadata = TransactionMetadata(
                    recurringRuleId = null,
                    paidForDateTime = null,
                    loanId = BorrowedLoan.id.value,
                    loanRecordId = null,
                    purchaseDateTime = null,
                ),
                value = PositiveValue(PositiveDouble.unsafe(250.0), Eur),
                account = EurAccount.id,
            )

            // when
            useCase.updateFromTransaction(borrowed)

            // then: the record converted, then the loan
            coVerify { loanRepository.save(match { it.account == EurAccount.id }) }
            writes shouldBe listOf(true, true)
        }

    private fun record(type: LoanRecordType, account: AccountId) = LoanRecord(
        id = LoanRecordId(UUID.randomUUID()),
        loan = BorrowedLoan.id,
        amount = PositiveDouble.unsafe(100.0),
        note = null,
        dateTime = Instant.parse("2024-02-01T10:00:00Z"),
        interest = false,
        account = account,
        convertedAmount = null,
        type = type,
    )

    companion object {
        val Now: Instant = Instant.parse("2024-03-01T10:00:00Z")
        val Bgn = AssetCode.unsafe("BGN")
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")

        val BgnAccount = account("Bank", Bgn)
        val EurAccount = account("Revolut", Eur)
        val UsdAccount = account("Dollars", Usd)

        val LoansCategory = Category(
            id = CategoryId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Loans"),
            color = ColorInt(0),
            icon = null,
            orderNum = 0.0,
        )

        val BorrowedLoan = Loan(
            id = LoanId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Car"),
            amount = PositiveDouble.unsafe(500.0),
            type = LoanType.BORROW,
            color = ColorInt(0),
            icon = null,
            account = BgnAccount.id,
            note = null,
            dateTime = null,
            orderNum = 0.0,
        )

        private fun account(name: String, asset: AssetCode) = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            asset = asset,
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.OTHER,
            archived = false,
            orderNum = 0.0,
        )
    }
}

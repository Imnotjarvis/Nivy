package com.nivy.domain.usecase.loan

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.LoanRecordType
import com.nivy.base.model.LoanType
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.fake.FakeCategoryDao
import com.nivy.data.db.dao.fake.FakeLoanDao
import com.nivy.data.db.dao.fake.FakeLoanRecordDao
import com.nivy.data.model.Account
import com.nivy.data.model.CreditCard
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanId
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.LoanRecordId
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.fake.fakeRepositoryMemoFactory
import com.nivy.data.repository.mapper.CategoryMapper
import com.nivy.data.repository.mapper.LoanMapper
import com.nivy.domain.UndoOffers
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.wallet.domain.pure.loan.progress
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/** Loans, their payments and their accounts as they change, over the real repositories. */
class ChangedLoanTest {
    private val home = HomeNumbers()
    private val loanDao = FakeLoanDao()
    private val recordDao = FakeLoanRecordDao()
    private val loans = LoanRepository(loanDao, loanDao, recordDao, recordDao, LoanMapper(), TestDispatchersProvider)
    private val categoryDao = FakeCategoryDao()
    private val charge = CreditCardChargeUseCase(home.creditCards, HomeNumbers.timeConverter)
    private val useCase = LoanTransactionsUseCase(
        transactionRepository = home.transactions,
        loanRepository = loans,
        categoryRepository = CategoryRepository(
            mapper = CategoryMapper(),
            writeCategoryDao = categoryDao,
            categoryDao = categoryDao,
            dispatchersProvider = TestDispatchersProvider,
            memoFactory = fakeRepositoryMemoFactory(),
        ),
        accountRepository = home.accounts,
        currencyRepository = CurrencyRepository(
            appPreferences = mockk<AppPreferences> { coEvery { baseCurrency() } returns HomeNumbers.Euros },
            dispatchersProvider = TestDispatchersProvider,
        ),
        exchangeUseCase = home.exchange,
        timeProvider = HomeNumbers.Today,
        creditCardChargeUseCase = charge,
        databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
            override suspend fun <R> run(block: suspend () -> R): R = block()
        },
        undoOffers = UndoOffers(mockk(relaxed = true)),
    )

    @Test
    fun `a payment counts at the rate once its account's currency is another`() = runTest {
        // given: 1,000 borrowed, 200 paid back from another account and 100 from the loan's own
        home.rate("USD", perEuro = 1.25)
        val bank = home.account("Bank")
        val other = home.account("Other")
        val loan = loan(LoanType.BORROW, 1_000.0, bank)
        val fromOther = record(loan, 200.0, other)
        val fromBank = record(loan, 100.0, bank)

        // when: the other account is in dollars after all
        useCase.saveAccount(other.copy(asset = Dollars))

        // then: 200 dollars are 160 euros
        converted(fromOther) shouldBe 160.0
        converted(fromBank) shouldBe null
        left(loan) shouldBe 740.0

        // and when: it was in euros
        useCase.saveAccount(other)

        // then
        converted(fromOther) shouldBe null
        left(loan) shouldBe 700.0
    }

    @Test
    fun `a loan's payments count at the rate once its own account's currency is another`() = runTest {
        // given: payments from the loan's account, from another in euros and from one in dollars
        home.rate("USD", perEuro = 1.25)
        val bank = home.account("Bank")
        val loan = loan(LoanType.BORROW, 1_000.0, bank)
        val fromBank = record(loan, 100.0, bank)
        val inEuros = record(loan, 200.0, home.account("Other"))
        val inDollars = record(loan, 50.0, home.account("Dollars", currency = "USD"))
        val withoutAccount = record(loan, 40.0, account = null)

        // when
        useCase.saveAccount(bank.copy(asset = Dollars))

        // then: the loan is of 1,000 dollars, and what's paid in euros counts in dollars
        converted(fromBank) shouldBe null
        converted(inEuros) shouldBe 250.0
        converted(inDollars) shouldBe null
        converted(withoutAccount) shouldBe 50.0
        left(loan) shouldBe (550.0 plusOrMinus 1e-9)
    }

    @Test
    fun `without a rate, only an account with no loan's payment to convert takes another currency`() = runTest {
        // given
        val bank = home.account("Bank")
        val other = home.account("Other")
        val loan = loan(LoanType.BORROW, 1_000.0, bank)
        val fromOther = record(loan, 200.0, other)

        // when, then
        shouldThrow<NoLoanExchangeRate> { useCase.saveAccount(other.copy(asset = Dollars)) }
        converted(fromOther) shouldBe null

        // and: a loan's own account, with a payment from it alone, has nothing to convert
        val cash = home.account("Cash")
        record(loan(LoanType.LEND, 500.0, cash), 100.0, cash)
        useCase.saveAccount(cash.copy(asset = Dollars))
        home.accounts.findById(cash.id)?.asset shouldBe Dollars

        // and: neither has an account without loans
        val savings = home.account("Savings")
        useCase.saveAccount(savings.copy(asset = Dollars))
        home.accounts.findById(savings.id)?.asset shouldBe Dollars
    }

    @Test
    fun `an account's loan payments are in what they're made in, or their loan is, on the other account`() = runTest {
        // given: a loan of the bank's, paid from it, from one in dollars and from none, in euros then
        home.rate("USD", perEuro = 1.25)
        home.rate("GBP", perEuro = 0.5)
        val bank = home.account("Bank")
        val loan = loan(LoanType.BORROW, 1_000.0, bank)
        record(loan, 100.0, bank)
        useCase.loanCurrencies(bank.id) shouldBe emptySet()
        record(loan, 50.0, home.account("Dollars", currency = "USD"))
        record(loan, 40.0, account = null)

        // and: another account's, in pounds, paid from the bank
        val pounds = home.account("Pounds", currency = "GBP")
        record(loan(LoanType.LEND, 500.0, pounds), 10.0, bank)

        // when, then
        useCase.loanCurrencies(bank.id) shouldBe setOf(Dollars, AssetCode.unsafe("EUR"), AssetCode.unsafe("GBP"))
        useCase.loanCurrencies(pounds.id) shouldBe setOf(AssetCode.unsafe("EUR"))
        useCase.loanCurrencies(home.account("Savings").id) shouldBe emptySet()
    }

    @Test
    fun `an account saved in the currency it has keeps the rates its loans' payments were made at`() = runTest {
        // given: 200 dollars paid back at 1.25
        home.rate("USD", perEuro = 1.25)
        val dollars = home.account("Dollars", currency = "USD")
        val payment = record(loan(LoanType.BORROW, 1_000.0, home.account("Bank")), 200.0, dollars)

        // when: it's renamed once the rate is another
        home.rate("USD", perEuro = 1.60)
        useCase.saveAccount(dollars.copy(name = NotBlankTrimmedString.unsafe("Travel")))

        // then
        converted(payment) shouldBe 160.0
        home.accounts.findById(dollars.id)?.name?.value shouldBe "Travel"
    }

    @Test
    fun `a borrowed loan's income made a transfer leaves it borrowed, its payments expenses`() = runTest {
        // given: 500 borrowed into Bank, 200 of it paid back from there
        val bank = home.account("Bank")
        val cash = home.account("Cash")
        val loan = loan(LoanType.BORROW, 500.0, bank)
        val paidBack = record(loan, 200.0, bank)
        val income = transactionOf(loan).shouldBeInstanceOf<Income>()

        // when: it's made a transfer to Cash
        savedByEditor(income.asTransfer(to = cash))

        // then
        loans.findById(loan.id)?.type shouldBe LoanType.BORROW
        transactionOf(paidBack).shouldBeInstanceOf<Expense>()
        balance(bank) shouldBe -700.0

        // and when: it's an income again
        savedByEditor(income)

        // then
        loans.findById(loan.id)?.type shouldBe LoanType.BORROW
        balance(bank) shouldBe 300.0
    }

    @Test
    fun `the transfer a loan's transaction was made keeps its To account as the loan and its payments change`() =
        runTest {
            // given: 500 borrowed into Bank, sent on to a dollar account with Bank's card
            home.rate("USD", perEuro = 1.25)
            val bank = home.account("Bank")
            val dollars = home.account("Dollars", currency = "USD")
            val card = home.card(bank, chargeDay = 5)
            val loan = loan(LoanType.BORROW, 500.0, bank)
            val paidBack = record(loan, 200.0, bank)
            val income = transactionOf(loan).shouldBeInstanceOf<Income>()
            savedByEditor(income.asTransfer(to = dollars, brings = 600.0).withCard(card))

            // when: the loan is renamed and its amount corrected, then a payment
            val corrected = saved(loan).copy(name = Renamed, amount = amount(250.0))
            useCase.saveLoan(corrected, bank.id, createTransaction = true)
            useCase.saveRecord(saved(loan), paidBack.copy(amount = amount(100.0)), createTransaction = true)

            // then: at the rate it was sent at
            val transfer = transactionOf(loan).shouldBeInstanceOf<Transfer>()
            transfer.title shouldBe Renamed
            transfer.toAccount shouldBe dollars.id
            transfer.fromValue.amount shouldBe amount(250.0)
            transfer.toValue.amount shouldBe amount(300.0)
            transfer.metadata.creditCard shouldBe card.id
            transfer.time shouldBe ChargedDec5

            // and when: the loan moves to an account in pounds
            home.rate("GBP", perEuro = 0.5)
            val pounds = home.account("Pounds", currency = "GBP")
            useCase.saveLoan(saved(loan).copy(account = pounds.id), bank.id, createTransaction = true)

            // then: at today's rate, and Bank's card has no part in it
            val moved = transactionOf(loan).shouldBeInstanceOf<Transfer>()
            moved.fromAccount shouldBe pounds.id
            moved.toValue.amount shouldBe amount(625.0)
            moved.metadata.creditCard shouldBe null
        }

    @Test
    fun `a loan moved to the account its transfer goes to has its own transaction there again`() = runTest {
        // given
        val bank = home.account("Bank")
        val cash = home.account("Cash")
        val loan = loan(LoanType.BORROW, 500.0, bank)
        savedByEditor(transactionOf(loan).shouldBeInstanceOf<Income>().asTransfer(to = cash))

        // when
        useCase.saveLoan(saved(loan).copy(account = cash.id), bank.id, createTransaction = true)

        // then
        transactionOf(loan).shouldBeInstanceOf<Income>().account shouldBe cash.id
        balance(cash) shouldBe 500.0
        balance(bank) shouldBe 0.0
    }

    @Test
    fun `a loan moved to another account leaves the old one's card, and counts on the day it was made`() = runTest {
        // given: 200 lent on November 10 with Bank's card, charged on December 5
        val bank = home.account("Bank")
        val cash = home.account("Cash")
        val loan = loan(LoanType.LEND, 200.0, bank)
        savedByEditor(transactionOf(loan).withCard(home.card(bank, chargeDay = 5)))
        transactionOf(loan).time shouldBe ChargedDec5

        // when
        useCase.saveLoan(saved(loan).copy(account = cash.id), bank.id, createTransaction = true)

        // then
        val moved = transactionOf(loan).shouldBeInstanceOf<Expense>()
        moved.account shouldBe cash.id
        moved.metadata.creditCard shouldBe null
        moved.time shouldBe Nov10
        balance(cash) shouldBe -200.0
    }

    @Test
    fun `a loan's payment moved to another account leaves the old one's card too`() = runTest {
        // given: 500 borrowed, 200 paid back on November 10 with Bank's card, charged a month later than usual
        val bank = home.account("Bank")
        val cash = home.account("Cash")
        val loan = loan(LoanType.BORROW, 500.0, bank)
        val paidBack = record(loan, 200.0, bank)
        val byCard = transactionOf(paidBack).withCard(home.card(bank, chargeDay = 5))
        savedByEditor(byCard.copy(metadata = byCard.metadata.copy(chargeShift = 1)))

        // when
        useCase.saveRecord(loan, paidBack.copy(account = cash.id), createTransaction = true)

        // then
        val moved = transactionOf(paidBack)
        moved.metadata.creditCard shouldBe null
        moved.metadata.chargeShift shouldBe 0
        moved.time shouldBe Nov10
    }

    @Test
    fun `a loan's transfer leaves on the day its card charged it, though the card is removed since`() = runTest {
        // given: 500 borrowed on November 10 and sent on to Cash with Bank's card, charged on December 5
        val bank = home.account("Bank")
        val cash = home.account("Cash")
        val savings = home.account("Savings")
        val loan = loan(LoanType.BORROW, 500.0, bank)
        val income = transactionOf(loan).shouldBeInstanceOf<Income>()
        savedByEditor(income.asTransfer(to = cash).withCard(home.card(bank, chargeDay = 5)))
        val byCard = transactionOf(loan)
        val charged = byCard.copy(metadata = byCard.metadata.copy(creditCard = null))
        home.transactions.save(charged)

        // when: the loan is renamed, its transfer saved again, and the loan moved to another account
        useCase.saveLoan(saved(loan).copy(name = Renamed), bank.id, createTransaction = true)
        val renamed = transactionOf(loan)
        savedByEditor(renamed)
        val edited = transactionOf(loan)
        useCase.saveLoan(saved(loan).copy(account = savings.id), bank.id, createTransaction = true)
        val moved = transactionOf(loan)

        // then: it's still made on November 10
        charged.time shouldBe ChargedDec5
        listOf(renamed, edited, moved).map { it.time to it.metadata.purchaseDateTime } shouldBe
            List(3) { ChargedDec5 to Nov10 }

        // and when: the loan moves to the account it goes to
        useCase.saveLoan(saved(loan).copy(account = cash.id), savings.id, createTransaction = true)

        // then: an income has no charge
        transactionOf(loan).shouldBeInstanceOf<Income>().time shouldBe Nov10
        transactionOf(loan).metadata.purchaseDateTime shouldBe null
    }

    private suspend fun loan(type: LoanType, amount: Double, account: Account): Loan {
        val loan = Loan(
            id = LoanId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Car"),
            amount = amount(amount),
            type = type,
            color = ColorInt(0),
            icon = null,
            account = account.id,
            note = null,
            dateTime = LocalDateTime.of(2026, 11, 10, 10, 0),
            orderNum = 0.0,
        )
        useCase.saveLoan(loan, oldAccount = null, createTransaction = true)
        return loan
    }

    // Paid back on November 10, as the loan's page saves it.
    private suspend fun record(loan: Loan, amount: Double, account: Account?): LoanRecord {
        val record = LoanRecord(
            id = LoanRecordId(UUID.randomUUID()),
            loan = loan.id,
            amount = amount(amount),
            note = null,
            dateTime = Nov10,
            interest = false,
            account = account?.id,
            convertedAmount = null,
            type = LoanRecordType.DECREASE,
        )
        val converted = record.copy(convertedAmount = useCase.convertedAmount(loan.account, record))
        useCase.saveRecord(loan, converted, createTransaction = true)
        return converted
    }

    // As the transaction's editor saves one of a loan (TransactionSaving.save).
    private suspend fun savedByEditor(transaction: Transaction) {
        val made = transaction.metadata.purchaseDateTime
        useCase.updateFromTransaction(transaction.copy(time = made ?: transaction.time))
        home.transactions.save(if (made == null) charge.dated(transaction) else transaction)
    }

    private fun Transaction.withCard(card: CreditCard) = copy(metadata = metadata.copy(creditCard = card.id))

    private fun Income.asTransfer(to: Account, brings: Double = value.amount.value) = Transfer(
        id = id,
        title = title,
        description = description,
        category = category,
        time = time,
        settled = true,
        metadata = metadata,
        fromAccount = account,
        fromValue = value,
        toAccount = to.id,
        toValue = value.copy(amount = amount(brings), asset = to.asset),
    )

    private fun amount(value: Double) = PositiveDouble.unsafe(value)

    private suspend fun saved(loan: Loan): Loan = checkNotNull(loans.findById(loan.id))

    private suspend fun converted(record: LoanRecord): Double? =
        checkNotNull(loans.findRecordById(record.id)).convertedAmount?.value

    private suspend fun left(loan: Loan): Double = saved(loan).progress(loans.findRecordsByLoanId(loan.id)).left

    private suspend fun transactionOf(loan: Loan): Transaction =
        checkNotNull(home.transactions.findLoanTransaction(loan.id.value))

    private suspend fun transactionOf(record: LoanRecord): Transaction =
        checkNotNull(home.transactions.findLoanRecordTransaction(record.id.value))

    private suspend fun balance(account: Account): Double = home.accountBalance.balance(account).balance.toDouble()

    private companion object {
        val Dollars = AssetCode.unsafe("USD")
        val Renamed = NotBlankTrimmedString.unsafe("Car, half")
        val Nov10: Instant = Instant.parse("2026-11-10T10:00:00Z")
        val ChargedDec5: Instant = Instant.parse("2026-12-05T10:00:00Z")
    }
}

package com.nivy.domain.usecase.exchange

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.LoanRecordType
import com.nivy.base.model.LoanType
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.fake.FakeBudgetDao
import com.nivy.data.db.dao.fake.FakeLoanDao
import com.nivy.data.db.dao.fake.FakeLoanRecordDao
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.ExchangeRate
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanId
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.LoanRecordId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.ExchangeRatesRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.mapper.BudgetMapper
import com.nivy.data.repository.mapper.LoanMapper
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

class BaseCurrencyAmountsUseCaseTest {
    private val bank = account("Bank", Eur)
    private val dollars = account("Dollars", Usd)
    private val oldDollars = account("Old dollars", Usd)
    private val pounds = account("Pounds", Gbp)

    private val currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns Eur }
    private val exchangeRatesRepository = mockk<ExchangeRatesRepository> {
        // 1 EUR = 2 USD = 0.5 GBP; there's no rate for BGN
        coEvery { findRate(any(), any()) } returns null
        coEvery { findRate(Eur, Usd) } returns rate(Usd, 2.0)
        coEvery { findRate(Eur, Gbp) } returns rate(Gbp, 0.5)
    }

    private val budgetDao = FakeBudgetDao()
    private val budgetRepository = BudgetRepository(budgetDao, budgetDao, BudgetMapper(), TestDispatchersProvider)
    private val loanDao = FakeLoanDao()
    private val recordDao = FakeLoanRecordDao()
    private val loanRepository =
        LoanRepository(loanDao, loanDao, recordDao, recordDao, LoanMapper(), TestDispatchersProvider)

    // The amount of the first budget as the base currency is switched, and whether it's all within
    // the database transaction.
    private var inTransaction = false
    private val switchedWith = mutableListOf<Pair<Double?, Boolean>>()
    private val appPreferences = mockk<AppPreferences> {
        coEvery { setBaseCurrency(any(), any()) } coAnswers {
            switchedWith += budgetRepository.findAll().firstOrNull()?.amount?.value to inTransaction
        }
    }

    private val useCase = BaseCurrencyAmountsUseCase(
        currencyRepository = currencyRepository,
        exchangeUseCase = ExchangeUseCase(exchangeRatesRepository, currencyRepository),
        appPreferences = appPreferences,
        accountRepository = mockk<AccountRepository> {
            coEvery { findAll() } returns listOf(bank, dollars, oldDollars, pounds)
        },
        budgetRepository = budgetRepository,
        loanRepository = loanRepository,
        databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
            override suspend fun <R> run(block: suspend () -> R): R {
                inTransaction = true
                return block().also { inTransaction = false }
            }
        },
    )

    @Test
    fun `a new base currency converts the budgets, the salary and what's set aside, together`() = runTest {
        // given
        budgetRepository.saveMany(listOf(budget("Food", 100.0), budget("Trips", 40.0)))

        // when
        useCase.changeBaseCurrency(to = Usd)

        // then
        budgetRepository.findAll().map { it.name.value to it.amount.value } shouldBe
            listOf("Food" to 200.0, "Trips" to 80.0)
        coVerify(exactly = 1) { appPreferences.setBaseCurrency("USD", rate = 2.0) }
        switchedWith shouldBe listOf(200.0 to true)
    }

    @Test
    fun `a new base currency converts the loans and payments without an account, and no others`() = runTest {
        // given: 1,000 EUR lent, on an account deleted since
        val lent = loan("Lent", 1_000.0, AccountId(UUID.randomUUID()))
        payment(lent, 100.0, account = null)
        payment(lent, 50.0, dollars, counted = 25.0)
        payment(lent, 40.0, pounds, counted = 80.0)
        val inEuros = loan("In euros", 300.0, bank.id)
        payment(inEuros, 100.0, account = null)
        payment(inEuros, 20.0, dollars, counted = 9.0)
        val inDollars = loan("In dollars", 600.0, dollars.id)
        payment(inDollars, 30.0, account = null, counted = 62.0)

        // when
        useCase.changeBaseCurrency(to = Usd)

        // then: paid in dollars is counted as paid, and a payment already counted in dollars keeps that
        loans() shouldBe mapOf(
            "Lent" to 2_000.0 to listOf(200.0 to null, 50.0 to null, 40.0 to 160.0),
            "In euros" to 300.0 to listOf(200.0 to 100.0, 20.0 to 9.0),
            "In dollars" to 600.0 to listOf(62.0 to null),
        )
    }

    @Test
    fun `the loans and payments of an account about to be deleted are converted to the base currency`() = runTest {
        // given
        val lent = loan("Lent", 1_000.0, oldDollars.id)
        payment(lent, 200.0, oldDollars)
        payment(lent, 90.0, account = null, counted = 200.0)
        payment(lent, 40.0, pounds, counted = 150.0)
        payment(lent, 60.0, dollars)
        val inEuros = loan("In euros", 300.0, bank.id)
        payment(inEuros, 100.0, oldDollars, counted = 45.0)
        payment(inEuros, 20.0, dollars, counted = 9.0)
        val inDollars = loan("In dollars", 600.0, dollars.id)
        payment(inDollars, 100.0, oldDollars)

        // when
        useCase.convertLoansIn(oldDollars.id)

        // then
        loans() shouldBe mapOf(
            "Lent" to 500.0 to listOf(100.0 to null, 90.0 to null, 40.0 to 75.0, 60.0 to 30.0),
            "In euros" to 300.0 to listOf(45.0 to null, 20.0 to 9.0),
            "In dollars" to 600.0 to listOf(50.0 to 100.0),
        )
    }

    @Test
    fun `the loans of an account in the base currency stay as they are`() = runTest {
        // given
        val lent = loan("Lent", 1_000.0, bank.id)
        payment(lent, 100.0, bank)

        // when
        useCase.convertLoansIn(bank.id)

        // then
        loans() shouldBe mapOf("Lent" to 1_000.0 to listOf(100.0 to null))
    }

    @Test
    fun `without a rate to the new base currency, the amounts keep their numbers`() = runTest {
        // given
        budgetRepository.save(budget("Food", 100.0))
        loan("Lent", 1_000.0, account = null)

        // when
        useCase.changeBaseCurrency(to = AssetCode.unsafe("BGN"))

        // then
        budgetRepository.findAll().single().amount.value shouldBe 100.0
        loans() shouldBe mapOf("Lent" to 1_000.0 to emptyList())
        coVerify(exactly = 1) { appPreferences.setBaseCurrency("BGN", rate = 1.0) }
    }

    @Test
    fun `choosing the current base currency again changes no amount`() = runTest {
        // given
        budgetRepository.save(budget("Food", 100.0))
        loan("Lent", 1_000.0, account = null)

        // when
        useCase.changeBaseCurrency(to = Eur)

        // then
        budgetRepository.findAll().single().amount.value shouldBe 100.0
        loans() shouldBe mapOf("Lent" to 1_000.0 to emptyList())
        coVerify(exactly = 1) { appPreferences.setBaseCurrency("EUR", rate = 1.0) }
    }

    /** Each loan's name and amount, with its payments' amounts and what they count as in the loan's currency. */
    private suspend fun loans(): Map<Pair<String, Double>, List<Pair<Double, Double?>>> =
        loanRepository.findAll().associate { loan ->
            val payments = loanRepository.findRecordsByLoanId(loan.id).reversed()
            (loan.name.value to loan.amount.value) to payments.map { it.amount.value to it.convertedAmount?.value }
        }

    private suspend fun loan(name: String, amount: Double, account: AccountId?) = Loan(
        id = LoanId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        amount = PositiveDouble.unsafe(amount),
        type = LoanType.LEND,
        color = ColorInt(0),
        icon = null,
        account = account,
        note = null,
        dateTime = null,
        orderNum = 0.0,
    ).also { loanRepository.save(it) }

    // Each a day after the one before it: the newest is read first.
    private var paymentsMade = 0L

    private suspend fun payment(loan: Loan, amount: Double, account: Account?, counted: Double? = null) =
        loanRepository.saveRecord(
            LoanRecord(
                id = LoanRecordId(UUID.randomUUID()),
                loan = loan.id,
                amount = PositiveDouble.unsafe(amount),
                note = null,
                dateTime = Instant.parse("2026-11-01T09:00:00Z").plusSeconds(paymentsMade++ * SecondsInDay),
                interest = false,
                account = account?.id,
                convertedAmount = counted?.let(PositiveDouble::unsafe),
                type = LoanRecordType.DECREASE,
            )
        )

    private fun budget(name: String, amount: Double) = Budget(
        id = BudgetId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        amount = PositiveDouble.unsafe(amount),
        categories = emptyList(),
        accounts = emptyList(),
        orderNum = 0.0,
    )

    private fun account(name: String, currency: AssetCode) = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = currency,
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        type = AccountType.BANK,
        archived = false,
        orderNum = 0.0,
    )

    private fun rate(currency: AssetCode, rate: Double) =
        ExchangeRate(Eur, currency, PositiveDouble.unsafe(rate), manualOverride = false)

    private companion object {
        const val SecondsInDay = 86_400L
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")
        val Gbp = AssetCode.unsafe("GBP")
    }
}

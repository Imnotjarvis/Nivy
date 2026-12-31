package com.nivy.domain.usecase.exchange

import arrow.core.left
import arrow.core.right
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.LoanRecordType
import com.nivy.base.model.LoanType
import com.nivy.base.model.Theme
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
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
import com.nivy.data.model.MissingRate
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.ExchangeRatesRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.mapper.BudgetMapper
import com.nivy.data.repository.mapper.LoanMapper
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class BaseCurrencyAmountsUseCaseTest {
    private val bank = account("Bank", Eur)
    private val dollars = account("Dollars", Usd)
    private val oldDollars = account("Old dollars", Usd)
    private val pounds = account("Pounds", Gbp)

    private val currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns Eur }
    private val exchangeRatesRepository = mockk<ExchangeRatesRepository>(relaxUnitFun = true) {
        coEvery { findAllManuallyOverridden() } returns emptyList()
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
    private val savedAccountsInTransaction = mutableListOf<Boolean>()
    private val announcedInTransaction = mutableListOf<Boolean>()
    private val switchedWith = mutableListOf<Pair<Double?, Boolean>>()
    private val appPreferences = mockk<AppPreferences> {
        coEvery { salary() } returns 0.0
        coEvery { settings() } returns AppSettings(Theme.AUTO, baseCurrency = "EUR", bufferAmount = 0.0)
        coEvery { allOrNone(any()) } coAnswers { firstArg<suspend () -> Unit>()() }
        coEvery { setBaseCurrency(any(), any()) } coAnswers {
            switchedWith += budgetRepository.findAll().firstOrNull()?.amount?.value to inTransaction
        }
    }

    // Offline, unless a test says what a download brings.
    private val syncExchangeRates = mockk<SyncExchangeRatesUseCase> {
        coEvery { syncOrThrow(any()) } returns "No connection".left()
    }

    private val accounts = mutableListOf(bank, dollars, oldDollars, pounds)

    private val useCase = BaseCurrencyAmountsUseCase(
        currencyRepository = currencyRepository,
        exchangeUseCase = ExchangeUseCase(exchangeRatesRepository, currencyRepository),
        exchangeRatesRepository = exchangeRatesRepository,
        syncExchangeRatesUseCase = syncExchangeRates,
        appPreferences = appPreferences,
        accountRepository = mockk<AccountRepository> {
            coEvery { findAll() } answers { accounts.toList() }
            coEvery { saveMany(any()) } answers {
                val saved = firstArg<List<Account>>()
                accounts.replaceAll { account -> saved.find { it.id == account.id } ?: account }
                savedAccountsInTransaction += inTransaction
            }
        },
        budgetRepository = budgetRepository,
        loanRepository = loanRepository,
        databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
            override suspend fun <R> run(block: suspend () -> R): R {
                inTransaction = true
                return block().also { inTransaction = false }
            }
        },
        dataObserver = mockk<DataObserver> {
            coEvery { post(DataWriteEvent.AccountsChanged) } answers { announcedInTransaction += inTransaction }
        },
    )

    @Test
    fun `a new base currency converts the budgets, the salary and what's set aside, together`() = runTest {
        // given
        budgetRepository.saveMany(listOf(budget("Food", 100.0), budget("Trips", 40.0)))

        // when
        val missingRate = useCase.changeBaseCurrency(to = Usd)

        // then
        missingRate shouldBe null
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
        val missingRate = useCase.changeBaseCurrency(to = Bgn)

        // then
        missingRate shouldBe MissingRate(from = Eur, to = Bgn)
        budgetRepository.findAll().single().amount.value shouldBe 100.0
        loans() shouldBe mapOf("Lent" to 1_000.0 to emptyList())
        coVerify(exactly = 1) { appPreferences.setBaseCurrency("BGN", rate = 1.0) }
    }

    @Test
    fun `a rate the phone doesn't have is downloaded for the old currency, and converts the amounts`() = runTest {
        // given: 1 EUR = 1.95583 BGN, once downloaded
        coEvery { syncExchangeRates.syncOrThrow(Eur) } coAnswers {
            coEvery { exchangeRatesRepository.findRate(Eur, Bgn) } returns rate(Bgn, 1.95583)
            Unit.right()
        }
        budgetRepository.save(budget("Food", 100.0))

        // when
        val missingRate = useCase.changeBaseCurrency(to = Bgn)

        // then
        missingRate shouldBe null
        budgetRepository.findAll().single().amount.value shouldBe 195.583
        coVerify(exactly = 1) { appPreferences.setBaseCurrency("BGN", rate = 1.95583) }
    }

    @Test
    fun `a rate that takes too long to download isn't waited for`() = runTest {
        // given
        coEvery { syncExchangeRates.syncOrThrow(Eur) } coAnswers { awaitCancellation() }
        budgetRepository.save(budget("Food", 100.0))

        // when
        val missingRate = useCase.changeBaseCurrency(to = Bgn)

        // then
        missingRate shouldBe MissingRate(from = Eur, to = Bgn)
        budgetRepository.findAll().single().amount.value shouldBe 100.0
        coVerify(exactly = 1) { appPreferences.setBaseCurrency("BGN", rate = 1.0) }
    }

    @Test
    fun `a currency chosen while another's rate downloads takes its turn, and converts from that one`() = runTest {
        // given: 1 EUR = 4 BGN, once downloaded, and 1 BGN = 0.5 USD
        var base = Eur
        coEvery { currencyRepository.getBaseCurrency() } answers { base }
        coEvery { appPreferences.setBaseCurrency(any(), any()) } answers { base = AssetCode.unsafe(firstArg()) }
        val downloaded = CompletableDeferred<Unit>()
        coEvery { syncExchangeRates.syncOrThrow(Eur) } coAnswers {
            downloaded.await()
            coEvery { exchangeRatesRepository.findRate(Eur, Bgn) } returns rate(Bgn, 4.0)
            Unit.right()
        }
        coEvery { exchangeRatesRepository.findRate(Bgn, Usd) } returns rate(Usd, 0.5)
        budgetRepository.save(budget("Food", 100.0))

        // when
        val changes = listOf(Bgn, Usd).map { async { useCase.changeBaseCurrency(to = it) } }
        runCurrent()
        downloaded.complete(Unit)

        // then
        changes.awaitAll() shouldBe listOf(null, null)
        base shouldBe Usd
        budgetRepository.findAll().single().amount.value shouldBe 200.0
    }

    @Test
    fun `a change stopped while it's being saved is saved whole`() = runTest {
        // given
        val written = CompletableDeferred<Unit>()
        coEvery { appPreferences.setBaseCurrency("USD", rate = 2.0) } coAnswers { written.await() }
        budgetRepository.save(budget("Food", 100.0))
        val change = launch { useCase.changeBaseCurrency(to = Usd) }
        runCurrent()
        inTransaction shouldBe true

        // when
        change.cancel()
        written.complete(Unit)
        change.join()

        // then
        inTransaction shouldBe false
    }

    @Test
    fun `a salary or an amount set aside is reason enough to download the rate`() = runTest {
        // given
        coEvery { appPreferences.salary() } returns 2_000.0

        // then
        useCase.changeBaseCurrency(to = Bgn) shouldBe MissingRate(from = Eur, to = Bgn)

        // given
        coEvery { appPreferences.salary() } returns 0.0
        coEvery { appPreferences.settings() } returns
            AppSettings(Theme.AUTO, baseCurrency = "EUR", bufferAmount = 300.0)

        // then
        useCase.changeBaseCurrency(to = Bgn) shouldBe MissingRate(from = Eur, to = Bgn)
    }

    @Test
    fun `a wallet with nothing in the base currency changes it without a rate`() = runTest {
        // when
        val missingRate = useCase.changeBaseCurrency(to = Bgn)

        // then
        missingRate shouldBe null
        coVerify(exactly = 0) { syncExchangeRates.syncOrThrow(any()) }
        coVerify(exactly = 1) { appPreferences.setBaseCurrency("BGN", rate = 1.0) }
    }

    @Test
    fun `the accounts following the base currency take the new one with it, and the others keep theirs`() = runTest {
        // when
        useCase.changeBaseCurrency(to = Usd, following = setOf(bank.id))

        // then
        accounts shouldBe listOf(bank.copy(asset = Usd), dollars, oldDollars, pounds)
        savedAccountsInTransaction shouldBe listOf(true)
        announcedInTransaction shouldBe listOf(false)

        // when: no account changes
        useCase.changeBaseCurrency(to = Gbp)

        // then
        announcedInTransaction shouldBe listOf(false)
        accounts shouldBe listOf(bank.copy(asset = Usd), dollars, oldDollars, pounds)
    }

    @Test
    fun `an import is saved after what's converted, and before the currency, in one transaction`() = runTest {
        // given
        budgetRepository.save(budget("Food", 100.0))
        val imported = budget("Imported", 30.0)

        // when
        useCase.changeWithImport(to = Usd) {
            inTransaction shouldBe true
            switchedWith shouldBe emptyList()
            budgetRepository.save(imported)
        }

        // then
        budgetRepository.findAll().map { it.name.value to it.amount.value } shouldBe
            listOf("Food" to 200.0, "Imported" to 30.0)
        switchedWith shouldBe listOf(200.0 to true)
    }

    @Test
    fun `an import that fails leaves the currency as it was`() = runTest {
        // when
        shouldThrow<IllegalStateException> { useCase.changeWithImport(to = Usd) { error("database or disk is full") } }

        // then
        coVerify(exactly = 0) { appPreferences.setBaseCurrency(any(), any()) }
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
        val Bgn = AssetCode.unsafe("BGN")
    }
}

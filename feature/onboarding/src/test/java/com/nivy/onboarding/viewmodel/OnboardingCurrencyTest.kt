package com.nivy.onboarding.viewmodel

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.model.AccountType
import com.nivy.base.model.LoanType
import com.nivy.base.model.Theme
import com.nivy.base.time.TimeProvider
import com.nivy.data.DataObserver
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.fake.FakeAccountDao
import com.nivy.data.db.dao.fake.FakeBudgetDao
import com.nivy.data.db.dao.fake.FakeExchangeRatesDao
import com.nivy.data.db.dao.fake.FakeLoanDao
import com.nivy.data.db.dao.fake.FakeLoanRecordDao
import com.nivy.data.db.entity.AccountEntity
import com.nivy.data.db.entity.BudgetEntity
import com.nivy.data.db.entity.LoanEntity
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import com.nivy.data.remote.RemoteExchangeRatesDataSource
import com.nivy.data.remote.responses.ExchangeRatesResponse
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.ExchangeRatesRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.fake.fakeRepositoryMemoFactory
import com.nivy.data.repository.mapper.AccountMapper
import com.nivy.data.repository.mapper.BudgetMapper
import com.nivy.data.repository.mapper.ExchangeRateMapper
import com.nivy.data.repository.mapper.LoanMapper
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.exchange.BaseCurrencyAmountsUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.exchange.SyncExchangeRatesUseCase
import com.nivy.onboarding.OnboardingEvent
import com.nivy.onboarding.OnboardingState
import com.nivy.onboarding.StarterData
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.util.UUID

/**
 * What the currency chosen at the first start does to what the wallet holds by then: the real use
 * cases over in-memory DAOs, where 1 EUR = 2 USD = 0.5 CHF once the rates are downloaded.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingCurrencyTest {
    private val preferences = AppPreferences(InMemoryPreferencesDataStore())
    private val currencies = CurrencyRepository(preferences, TestDispatchersProvider)
    private val accountDao = FakeAccountDao()
    private val accounts = AccountRepository(
        mapper = AccountMapper(currencies),
        accountDao = accountDao,
        writeAccountDao = accountDao,
        dispatchersProvider = TestDispatchersProvider,
        memoFactory = fakeRepositoryMemoFactory(),
    )
    private val budgetDao = FakeBudgetDao()
    private val loanDao = FakeLoanDao()
    private val loanRecordDao = FakeLoanRecordDao()

    private var download: Either<String, ExchangeRatesResponse> =
        ExchangeRatesResponse(mapOf("eur" to 1.0, "usd" to 2.0, "chf" to 0.5)).right()
    private var downloaded = CompletableDeferred(Unit)
    private val ratesDao = FakeExchangeRatesDao()
    private val rates = ExchangeRatesRepository(
        mapper = ExchangeRateMapper(),
        exchangeRatesDao = ratesDao,
        writeExchangeRatesDao = ratesDao,
        remoteExchangeRatesDataSource = mockk<RemoteExchangeRatesDataSource> {
            coEvery { fetchEurExchangeRates() } coAnswers {
                downloaded.await()
                download
            }
        },
        dispatchers = TestDispatchersProvider,
    )
    private val syncExchangeRates = SyncExchangeRatesUseCase(
        repository = rates,
        appPreferences = preferences,
        timeProvider = mockk<TimeProvider> { every { utcNow() } returns Instant.parse("2026-11-11T10:00:00Z") },
        dataObserver = DataObserver(),
    )
    private val toaster = mockk<Toaster>(relaxed = true)

    // Saves the account, as the real one does on a thread of its own.
    private val accountCreator = mockk<AccountCreator> {
        coEvery { createAccount(any(), any()) } coAnswers {
            accounts.save(firstArg<CreateAccountData>().account())
            secondArg<suspend () -> Unit>()()
        }
        coEvery { editAccount(any(), any(), any(), any()) } coAnswers {
            accounts.save(firstArg<Account>())
            arg<suspend () -> Unit>(3)()
        }
    }

    private var saving = CompletableDeferred(Unit)
    private val inPlace = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R {
            saving.await()
            return block()
        }
    }

    private val starterData = StarterData(
        categoryRepository = mockk(relaxed = true),
        accountRepository = accounts,
        currencyRepository = currencies,
        resourceProvider = mockk {
            every { getString(any()) } returns "Other"
            every { getString(R.string.cash) } returns "Cash"
            every { getString(R.string.bank) } returns "Bank"
        },
        databaseTransaction = inPlace,
        dataObserver = DataObserver(),
    )

    private val viewModel = OnboardingViewModel(
        nav = mockk(relaxed = true),
        appPreferences = preferences,
        accountBalanceUseCase = mockk(relaxed = true),
        categoryCreator = mockk(relaxed = true),
        categoryRepository = mockk { coEvery { findAll() } returns emptyList() },
        accountCreator = accountCreator,
        accountRepository = accounts,
        baseCurrencyAmountsUseCase = BaseCurrencyAmountsUseCase(
            currencyRepository = currencies,
            exchangeUseCase = ExchangeUseCase(rates, currencies),
            exchangeRatesRepository = rates,
            syncExchangeRatesUseCase = syncExchangeRates,
            appPreferences = preferences,
            accountRepository = accounts,
            budgetRepository = BudgetRepository(budgetDao, budgetDao, BudgetMapper(), TestDispatchersProvider),
            loanRepository = LoanRepository(
                loanDao,
                loanDao,
                loanRecordDao,
                loanRecordDao,
                LoanMapper(),
                TestDispatchersProvider,
            ),
            databaseTransaction = inPlace,
            dataObserver = DataObserver(),
        ),
        transactionReminderScheduler = mockk(relaxed = true),
        starterData = starterData,
        deleteAllDataUseCase = mockk(relaxed = true),
        dispatchers = TestDispatchersProvider,
        toaster = toaster,
        userWrites = UserWrites(toaster, SaveHaptics()),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `another currency than a restored backup's converts what the wallet holds in it`() = runTest {
        // given
        restoreInEuros()

        // when
        choose("USD")

        // then
        preferences.baseCurrency() shouldBe "USD"
        inBaseCurrency() shouldBe listOf(1_000.0, 2_000.0, 6_000.0, 600.0)
        accountDao.findAll().map { it.currency } shouldBe listOf("EUR")
        coVerify { toaster wasNot Called }
    }

    @Test
    fun `with no rates to be had what a restored wallet holds keeps its numbers, and is told of`() = runTest {
        // given
        restoreInEuros()
        download = "No connection".left()

        // when
        choose("USD")

        // then
        preferences.baseCurrency() shouldBe "USD"
        inBaseCurrency() shouldBe listOf(500.0, 1_000.0, 3_000.0, 300.0)
        coVerify(exactly = 1) { toaster.show(R.string.msg_amounts_not_converted, "EUR", "USD") }
        preferences.isOnboardingCompleted() shouldBe true
    }

    @Test
    fun `a restored backup's own currency leaves its numbers, offline too`() = runTest {
        // given
        restoreInEuros()
        download = "No connection".left()

        // when
        choose("EUR")

        // then
        inBaseCurrency() shouldBe listOf(500.0, 1_000.0, 3_000.0, 300.0)
        coVerify { toaster wasNot Called }
    }

    @Test
    fun `another currency chosen while the first one's rates download is the one the wallet ends up in`() = runTest {
        // given
        restoreInEuros()
        downloaded = CompletableDeferred()
        choose("USD")

        // when
        choose("CHF")
        choose("CHF")

        // then
        viewModel.state.value shouldBe OnboardingState.CURRENCY
        preferences.baseCurrency() shouldBe "EUR"
        inBaseCurrency() shouldBe listOf(500.0, 1_000.0, 3_000.0, 300.0)

        // when
        downloaded.complete(Unit)

        // then: each amount converted once, from euros
        preferences.baseCurrency() shouldBe "CHF"
        inBaseCurrency() shouldBe listOf(250.0, 500.0, 1_500.0, 150.0)
        preferences.isOnboardingCompleted() shouldBe true
        coVerify { toaster wasNot Called }
    }

    @Test
    fun `back while the rates download leaves the wallet in its own currency, whenever they come`() = runTest {
        // given
        restoreInEuros()
        downloaded = CompletableDeferred()
        choose("USD")

        // when
        viewModel.onBack()
        downloaded.complete(Unit)

        // then: nothing ends onboarding under the question
        viewModel.state.value shouldBe OnboardingState.CURRENCY
        preferences.isOnboardingCompleted() shouldBe false
        preferences.baseCurrency() shouldBe "EUR"
        inBaseCurrency() shouldBe listOf(500.0, 1_000.0, 3_000.0, 300.0)

        // when: the import is kept, and the currency chosen again
        viewModel.onEvent(OnboardingEvent.KeepImport)
        choose("USD")

        // then
        preferences.baseCurrency() shouldBe "USD"
        inBaseCurrency() shouldBe listOf(1_000.0, 2_000.0, 6_000.0, 600.0)
        preferences.isOnboardingCompleted() shouldBe true
    }

    @Test
    fun `back while a currency with no rate is saved still tells that the amounts weren't converted`() = runTest {
        // given: a message that goes to the main thread to show, as the real one does
        var told = 0
        coEvery { toaster.show(R.string.msg_amounts_not_converted, "EUR", "USD") } coAnswers {
            withContext(TestDispatchersProvider.main) { told++ }
        }
        restoreInEuros()
        download = "No connection".left()
        saving = CompletableDeferred()
        choose("USD")

        // when
        viewModel.onBack()
        saving.complete(Unit)

        // then
        preferences.baseCurrency() shouldBe "USD"
        inBaseCurrency() shouldBe listOf(500.0, 1_000.0, 3_000.0, 300.0)
        preferences.isOnboardingCompleted() shouldBe false
        told shouldBe 1

        // when: the import is kept, and the currency chosen again
        viewModel.onEvent(OnboardingEvent.KeepImport)
        choose("USD")

        // then: it's the wallet's already
        preferences.isOnboardingCompleted() shouldBe true
        told shouldBe 1
    }

    @Test
    fun `the starter accounts take the currency chosen, however many times it's chosen again`() = runTest {
        // given
        choose("USD")
        viewModel.onEvent(OnboardingEvent.OnAddAccountsSkip)
        currenciesByName() shouldBe mapOf("Cash" to "USD", "Bank" to "USD")
        viewModel.onBack()

        listOf("EUR", "GBP", "USD").forEach { currency ->
            // when
            viewModel.onBack()
            viewModel.state.value shouldBe OnboardingState.CURRENCY
            choose(currency)

            // then
            viewModel.state.value shouldBe OnboardingState.ACCOUNTS
            currenciesByName() shouldBe mapOf("Cash" to currency, "Bank" to currency)
        }
    }

    @Test
    fun `the starter accounts still take the currency chosen after an import that failed`() = runTest {
        // given
        choose("USD")
        viewModel.onEvent(OnboardingEvent.OnAddAccountsSkip)
        repeat(3) { viewModel.onBack() }
        viewModel.state.value shouldBe OnboardingState.CHOOSE_PATH

        // when
        viewModel.importFinished(success = false)
        viewModel.onEvent(OnboardingEvent.StartFresh)
        choose("EUR")

        // then
        currenciesByName() shouldBe mapOf("Cash" to "EUR", "Bank" to "EUR")
    }

    @Test
    fun `an account that was edited keeps its currency, and so does one made by hand`() = runTest {
        // given: two of the suggestions tapped, one of them renamed since, and an account made by hand
        choose("USD")
        val (cash, suggestedBank) = starterData.accountSuggestions("USD")
        listOf(cash, suggestedBank, cash.copy(name = "Travel"))
            .forEach { viewModel.onEvent(OnboardingEvent.CreateAccount(it)) }
        val bank = accounts.findAll().single { it.name.value == "Bank" }
        viewModel.onEvent(
            OnboardingEvent.OnAccountModalData(AccountModalData(account = bank, baseCurrency = "USD", balance = 0.0))
        )
        viewModel.onEvent(
            OnboardingEvent.EditAccount(bank.copy(name = NotBlankTrimmedString.unsafe("Checking")), newBalance = 0.0)
        )

        // when
        viewModel.onBack()
        choose("EUR")

        // then
        currenciesByName() shouldBe mapOf("Cash" to "EUR", "Checking" to "USD", "Travel" to "USD")
    }

    @Test
    fun `the accounts a CSV file gave no currency take the one chosen next, and the others keep theirs`() = runTest {
        // given: a phone in dollars, and a file that says the currency of one account
        startInDollars()
        val unstated = account("Bank", "USD")
        val stated = account("Savings", "USD")

        // when
        viewModel.importFinished(success = true, currencyStated = mapOf(unstated to false, stated to true))
        choose("EUR")

        // then
        currenciesByName() shouldBe mapOf("Bank" to "EUR", "Savings" to "USD")
    }

    @Test
    fun `a CSV file imported again after most of it failed is still without its currency`() = runTest {
        // given: the first import made the accounts, and the second found them there, with one's currency
        startInDollars()
        val bank = account("Bank", "USD")
        val savings = account("Savings", "USD")
        viewModel.importFinished(success = false, currencyStated = mapOf(bank to false, savings to false))

        // when
        viewModel.importFinished(success = true, currencyStated = mapOf(savings to true))
        choose("EUR")

        // then
        currenciesByName() shouldBe mapOf("Bank" to "EUR", "Savings" to "USD")
    }

    @Test
    fun `the accounts of a CSV file whose result was left, and the import skipped, follow too`() = runTest {
        // given
        startInDollars()
        val bank = account("Bank", "USD")
        viewModel.importFinished(success = false, currencyStated = mapOf(bank to false))

        // when
        viewModel.importSkip()
        choose("EUR")

        // then
        viewModel.state.value shouldBe OnboardingState.ACCOUNTS
        currenciesByName() shouldBe mapOf("Bank" to "EUR")
    }

    @Test
    fun `a backup restored after a CSV file says the currency of its accounts`() = runTest {
        // given: the file's account is the backup's too, by its name
        startInDollars()
        val bank = account("Bank", "USD")
        viewModel.importFinished(success = false, currencyStated = mapOf(bank to false))

        // when
        viewModel.importFinished(success = true)
        choose("EUR")

        // then
        currenciesByName() shouldBe mapOf("Bank" to "USD")
    }

    /** The budget's amount, the loan's without an account, the salary and what's set aside. */
    private suspend fun inBaseCurrency() = listOf(
        budgetDao.findAll().single().amount,
        loanDao.findAll().single().amount,
        preferences.salary(),
        preferences.settings()?.bufferAmount,
    )

    private suspend fun currenciesByName() = accountDao.findAll().associate { it.name to it.currency }

    /** A backup in euros was just restored: the currency step is next. */
    private suspend fun restoreInEuros() {
        accountDao.save(AccountEntity(name = "Bank", currency = "EUR", color = 0))
        budgetDao.save(BudgetEntity("Food", 500.0, null, null, orderId = 0.0))
        loanDao.save(LoanEntity(name = "Anna", amount = 1_000.0, type = LoanType.LEND))
        preferences.saveSettings(AppSettings(Theme.LIGHT, baseCurrency = "EUR", bufferAmount = 0.0))
        preferences.setBuckets(salary = 3_000.0, setAside = 300.0, share = null)
        viewModel.importFinished(success = true)
    }

    private suspend fun startInDollars() =
        preferences.saveSettings(AppSettings(Theme.LIGHT, baseCurrency = "USD", bufferAmount = 0.0))

    private suspend fun account(name: String, currency: String): AccountId {
        val account = AccountEntity(name = name, currency = currency, color = 0)
        accountDao.save(account)
        return AccountId(account.id)
    }

    private fun CreateAccountData.account() = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = AssetCode.unsafe(currency),
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        type = AccountType.OTHER,
        archived = false,
        orderNum = 0.0,
    )

    private fun choose(code: String) =
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(NivyCurrency(code = code, name = code, isCrypto = false)))
}

package com.nivy.onboarding.viewmodel

import arrow.core.right
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.model.Theme
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.repository.AccountRepository
import com.nivy.domain.usecase.data.DeleteAllDataUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyAmountsUseCase
import com.nivy.domain.usecase.exchange.SyncExchangeRatesUseCase
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.OnboardingScreen
import com.nivy.onboarding.OnboardingEvent
import com.nivy.onboarding.OnboardingState
import com.nivy.onboarding.StarterData
import com.nivy.wallet.domain.data.NivyCurrency
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val nav = mockk<Navigation>(relaxed = true)
    private val appPreferences = mockk<AppPreferences>(relaxed = true) {
        // A new install: nothing saved yet.
        coEvery { settings() } returns null
    }
    private val accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns emptyList() }
    private val starterData = mockk<StarterData>(relaxed = true) {
        every { accountSuggestions(any()) } returns persistentListOf()
        every { categorySuggestions() } returns persistentListOf()
        coEvery { preloadAccounts() } returns emptyList()
    }
    private val deleteAllData = mockk<DeleteAllDataUseCase>(relaxed = true)
    private val syncExchangeRates = mockk<SyncExchangeRatesUseCase> {
        coEvery { sync(any()) } returns Unit.right()
    }

    private val baseCurrencyAmounts = mockk<BaseCurrencyAmountsUseCase> {
        coEvery { changeBaseCurrency(any(), any()) } returns true
    }

    private val viewModel = OnboardingViewModel(
        nav = nav,
        appPreferences = appPreferences,
        accountBalanceUseCase = mockk(relaxed = true),
        categoryCreator = mockk(relaxed = true),
        categoryRepository = mockk { coEvery { findAll() } returns emptyList() },
        accountCreator = mockk(relaxed = true),
        accountRepository = accountRepository,
        syncExchangeRatesUseCase = syncExchangeRates,
        baseCurrencyAmountsUseCase = baseCurrencyAmounts,
        transactionReminderScheduler = mockk(relaxed = true),
        starterData = starterData,
        deleteAllDataUseCase = deleteAllData,
        dispatchers = TestDispatchersProvider,
        toaster = mockk<Toaster>(relaxed = true),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a new install has no savings goal until one is set`() {
        viewModel.start(isSystemDarkMode = false)

        val settings = slot<AppSettings>()
        coVerify { appPreferences.saveSettings(capture(settings)) }
        settings.captured.bufferAmount shouldBe 0.0
    }

    @Test
    fun `the splash gives way to the welcome, and the welcome to the choice of a path`() {
        // when
        viewModel.start(isSystemDarkMode = false)
        step shouldBe OnboardingState.SPLASH
        dispatcher.scheduler.advanceUntilIdle()

        // then
        step shouldBe OnboardingState.WELCOME

        // when
        viewModel.onEvent(OnboardingEvent.GetStarted)

        // then
        step shouldBe OnboardingState.CHOOSE_PATH
    }

    @Test
    fun `starting fresh leads to the currency, and so does skipping the import`() {
        // when
        viewModel.onEvent(OnboardingEvent.StartFresh)

        // then
        step shouldBe OnboardingState.CURRENCY

        // when
        viewModel.onBack()
        viewModel.importSkip()

        // then
        step shouldBe OnboardingState.CURRENCY
    }

    @Test
    fun `back goes one step back, and nowhere from the splash and the welcome`() {
        // when
        viewModel.onBack()

        // then
        step shouldBe OnboardingState.SPLASH

        // when: from the last step of a new wallet
        toTheCategories()
        val steps = List(5) {
            viewModel.onBack()
            step
        }

        // then
        steps shouldBe listOf(
            OnboardingState.ACCOUNTS,
            OnboardingState.CURRENCY,
            OnboardingState.CHOOSE_PATH,
            OnboardingState.WELCOME,
            OnboardingState.WELCOME,
        )
        coVerify(exactly = 0) { deleteAllData() }
    }

    @Test
    fun `back from the currency of a restored wallet discards it and starts over`() {
        // given
        viewModel.start(isSystemDarkMode = false)
        viewModel.importFinished(success = true)
        step shouldBe OnboardingState.CURRENCY

        // when
        viewModel.onBack()

        // then: deleted with everything else, the settings of a new install are saved again
        coVerifyOrder {
            appPreferences.saveSettings(any())
            deleteAllData()
            nav.resetBackStack()
            nav.navigateTo(OnboardingScreen)
            appPreferences.saveSettings(any())
        }
        step shouldBe OnboardingState.WELCOME

        // when: nothing is restored any more
        viewModel.onEvent(OnboardingEvent.StartFresh)
        viewModel.onBack()

        // then: from the currency, back is one step again
        step shouldBe OnboardingState.CHOOSE_PATH
        coVerify(exactly = 1) { deleteAllData() }
    }

    @Test
    fun `an import that didn't succeed keeps the choice of a path, and restores nothing`() {
        // given
        viewModel.onEvent(OnboardingEvent.GetStarted)

        // when
        viewModel.importFinished(success = false)

        // then
        step shouldBe OnboardingState.CHOOSE_PATH

        // when
        viewModel.onEvent(OnboardingEvent.StartFresh)
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Eur))

        // then: the wallet is a new one, whose currency leads to the accounts, not out of onboarding
        step shouldBe OnboardingState.ACCOUNTS
        coVerify(exactly = 0) { appPreferences.setOnboardingCompleted(any()) }
    }

    @Test
    fun `the currency of a restored wallet, its own at first, finishes onboarding, with its rates`() {
        // given: a backup in euros
        coEvery { appPreferences.settings() } returns
            AppSettings(theme = Theme.LIGHT, baseCurrency = "EUR", bufferAmount = 0.0)
        viewModel.importFinished(success = true)

        // when
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Eur))

        // then
        coVerifyOrder {
            appPreferences.setOnboardingCompleted(true)
            nav.resetBackStack()
            nav.navigateTo(MainScreen)
            syncExchangeRates.sync(AssetCode.unsafe("EUR"))
        }
        // The page that adds accounts doesn't come by: the wallet has its own.
        verify(exactly = 0) { starterData.accountSuggestions(any()) }
        // Ready for a next time, after all the data is deleted.
        step shouldBe OnboardingState.SPLASH
    }

    @Test
    fun `another currency for a restored wallet converts what the wallet holds in its own`() {
        // given: a backup in euros, with its budgets, salary and loans
        coEvery { appPreferences.settings() } returns
            AppSettings(theme = Theme.LIGHT, baseCurrency = "EUR", bufferAmount = 0.0)
        viewModel.importFinished(success = true)

        // when
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Usd))

        // then: as Settings does
        coVerify(exactly = 1) { baseCurrencyAmounts.changeBaseCurrency(to = AssetCode.unsafe("USD")) }
    }

    @Test
    fun `the currency tapped again while its rates download is changed once, and then onboarding ends`() {
        // given
        val downloaded = CompletableDeferred<Boolean>()
        coEvery { baseCurrencyAmounts.changeBaseCurrency(any(), any()) } coAnswers { downloaded.await() }
        viewModel.importFinished(success = true)

        // when
        repeat(2) { viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Usd)) }

        // then
        step shouldBe OnboardingState.CURRENCY

        // when
        downloaded.complete(true)

        // then
        coVerify(exactly = 1) { baseCurrencyAmounts.changeBaseCurrency(any(), any()) }
        coVerify(exactly = 1) { appPreferences.setOnboardingCompleted(true) }
    }

    @Test
    fun `back while the rates download stops the change, and discards the restored wallet`() {
        // given
        var stopped = false
        coEvery { baseCurrencyAmounts.changeBaseCurrency(any(), any()) } coAnswers {
            suspendCancellableCoroutine { it.invokeOnCancellation { stopped = true } }
        }
        coEvery { deleteAllData() } answers { stopped shouldBe true }
        viewModel.importFinished(success = true)
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Usd))

        // when
        viewModel.onBack()

        // then
        step shouldBe OnboardingState.WELCOME
        coVerify(exactly = 1) { deleteAllData() }
        coVerify(exactly = 0) { appPreferences.setOnboardingCompleted(any()) }
    }

    @Test
    fun `the accounts lead to the categories`() {
        // when
        toTheCategories()

        // then
        step shouldBe OnboardingState.CATEGORIES
        coVerify(exactly = 0) { starterData.preloadAccounts() }
    }

    @Test
    fun `skipping the accounts makes the starter ones, and not a second time after going back`() {
        // when
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Eur))
        viewModel.onEvent(OnboardingEvent.OnAddAccountsSkip)

        // then
        step shouldBe OnboardingState.CATEGORIES

        // when
        coEvery { accountRepository.findAll() } returns listOf(mockk(relaxed = true))
        viewModel.onBack()
        viewModel.onEvent(OnboardingEvent.OnAddAccountsSkip)

        // then
        coVerify(exactly = 1) { starterData.preloadAccounts() }
    }

    @Test
    fun `finishing the categories completes onboarding, and adds no starter category`() {
        // given
        toTheCategories()

        // when
        viewModel.onEvent(OnboardingEvent.OnAddCategoriesDone)

        // then
        coVerify(exactly = 1) { appPreferences.setOnboardingCompleted(true) }
        verify(exactly = 1) { nav.navigateTo(MainScreen) }
        coVerify(exactly = 0) { starterData.preloadCategories() }
    }

    @Test
    fun `skipping the categories makes the starter ones before onboarding is done and the rates download`() {
        // given
        toTheCategories()

        // when
        viewModel.onEvent(OnboardingEvent.OnAddCategoriesSkip)

        // then
        coVerifyOrder {
            starterData.preloadCategories()
            appPreferences.setOnboardingCompleted(true)
            syncExchangeRates.sync(any())
        }
    }

    private val step get() = viewModel.state.value

    // Through every step of a new wallet to its last.
    private fun toTheCategories() = listOf(
        OnboardingEvent.GetStarted,
        OnboardingEvent.StartFresh,
        OnboardingEvent.SetBaseCurrency(Eur),
        OnboardingEvent.OnAddAccountsDone,
    ).forEach(viewModel::onEvent)

    private companion object {
        val Eur = NivyCurrency(code = "EUR", name = "Euro", isCrypto = false)
        val Usd = NivyCurrency(code = "USD", name = "US Dollar", isCrypto = false)
    }
}

package com.nivy.onboarding.viewmodel

import android.database.sqlite.SQLiteFullException
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.model.Theme
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.design.system.colors.Palette
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.data.DeleteAllDataUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyAmountsUseCase
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.OnboardingScreen
import com.nivy.onboarding.OnboardingEvent
import com.nivy.onboarding.OnboardingState
import com.nivy.onboarding.StarterData
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.io.IOException
import java.util.UUID
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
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
    private val categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() }
    private val starterData = mockk<StarterData>(relaxed = true) {
        every { accountSuggestions(any()) } returns persistentListOf()
        every { categorySuggestions() } returns persistentListOf()
        coEvery { preloadAccounts() } returns emptyList()
    }
    private val deleteAllData = mockk<DeleteAllDataUseCase>(relaxed = true)
    private val baseCurrencyAmounts = mockk<BaseCurrencyAmountsUseCase> {
        coEvery { changeBaseCurrency(any(), any()) } returns null
    }

    private val toaster = mockk<Toaster>(relaxed = true)

    // Writes nothing until a test says so.
    private val accountCreator = mockk<AccountCreator>(relaxed = true)
    private val openCash = OnboardingEvent.OnAccountModalData(
        AccountModalData(account = Cash, baseCurrency = "EUR", balance = 10.0)
    )
    private val saveCash = OnboardingEvent.EditAccount(Cash, newBalance = 10.0)

    private val viewModel = OnboardingViewModel(
        nav = nav,
        appPreferences = appPreferences,
        accountBalanceUseCase = mockk(relaxed = true),
        categoryCreator = mockk(relaxed = true),
        categoryRepository = categoryRepository,
        accountCreator = accountCreator,
        accountRepository = accountRepository,
        baseCurrencyAmountsUseCase = baseCurrencyAmounts,
        transactionReminderScheduler = mockk(relaxed = true),
        starterData = starterData,
        deleteAllDataUseCase = deleteAllData,
        dispatchers = TestDispatchersProvider,
        toaster = toaster,
        userWrites = UserWrites(toaster, SaveHaptics()),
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
    fun `back from the currency of a restored wallet asks, then deletes it and starts over`() {
        // given
        viewModel.start(isSystemDarkMode = false)
        viewModel.importFinished(success = true)
        step shouldBe OnboardingState.CURRENCY

        // when
        viewModel.onBack()

        // then
        step shouldBe OnboardingState.CURRENCY
        coVerify(exactly = 0) { deleteAllData() }

        // when
        viewModel.onEvent(OnboardingEvent.DeleteImport)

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
    fun `the currency of a restored wallet, its own at first, finishes onboarding`() {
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
        val downloaded = CompletableDeferred<Unit>()
        coEvery { baseCurrencyAmounts.changeBaseCurrency(any(), any()) } coAnswers {
            downloaded.await()
            null
        }
        viewModel.importFinished(success = true)

        // when
        repeat(2) { viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Usd)) }

        // then
        step shouldBe OnboardingState.CURRENCY

        // when
        downloaded.complete(Unit)

        // then
        coVerify(exactly = 1) { baseCurrencyAmounts.changeBaseCurrency(any(), any()) }
        coVerify(exactly = 1) { appPreferences.setOnboardingCompleted(true) }
    }

    @Test
    fun `back while the rates download stops the change as it asks, and deletes the restored wallet only then`() {
        // given
        var stopped = false
        coEvery { baseCurrencyAmounts.changeBaseCurrency(any(), any()) } coAnswers {
            suspendCancellableCoroutine { it.invokeOnCancellation { stopped = true } }
        }
        viewModel.importFinished(success = true)
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Usd))

        // when
        viewModel.onBack()

        // then
        stopped shouldBe true
        step shouldBe OnboardingState.CURRENCY
        coVerify(exactly = 0) { deleteAllData() }

        // when
        viewModel.onEvent(OnboardingEvent.DeleteImport)

        // then
        step shouldBe OnboardingState.WELCOME
        coVerify(exactly = 1) { deleteAllData() }
        coVerify(exactly = 0) { appPreferences.setOnboardingCompleted(any()) }
    }

    @Test
    fun `a currency chosen while the restored wallet is deleted changes nothing, and doesn't end onboarding`() {
        // given
        val deleted = CompletableDeferred<Unit>()
        coEvery { deleteAllData() } coAnswers { deleted.await() }
        viewModel.importFinished(success = true)
        viewModel.onBack()
        viewModel.onEvent(OnboardingEvent.DeleteImport)

        // when
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Usd))
        deleted.complete(Unit)

        // then
        step shouldBe OnboardingState.WELCOME
        coVerify(exactly = 0) { baseCurrencyAmounts.changeBaseCurrency(any(), any()) }
        coVerify(exactly = 0) { appPreferences.setOnboardingCompleted(any()) }

        // when
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Usd))

        // then: a new wallet's
        step shouldBe OnboardingState.ACCOUNTS
    }

    @Test
    fun `an import kept is still there, and its currency can be chosen again`() {
        // given: back asked while the rates downloaded
        coEvery { baseCurrencyAmounts.changeBaseCurrency(any(), any()) } coAnswers { awaitCancellation() }
        viewModel.importFinished(success = true)
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Usd))
        viewModel.onBack()

        // when: the question is closed, and its button tapped as it goes
        viewModel.onEvent(OnboardingEvent.KeepImport)
        viewModel.onEvent(OnboardingEvent.DeleteImport)

        // then
        step shouldBe OnboardingState.CURRENCY
        coVerify(exactly = 0) { deleteAllData() }

        // when
        coEvery { baseCurrencyAmounts.changeBaseCurrency(any(), any()) } returns null
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Usd))

        // then
        coVerify(exactly = 1) { appPreferences.setOnboardingCompleted(true) }
        verify(exactly = 1) { nav.navigateTo(MainScreen) }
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
    fun `an account's dialog stays open while it isn't saved, and closes once it is`() {
        // when: refused, or not written
        viewModel.runTest(events = listOf(openCash, saveCash)) {
            // then
            accountModalData shouldBe openCash.data
        }

        // when: refused, then saved
        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                listOf(openCash, saveCash).forEach(viewModel::onEvent)
                coEvery { accountCreator.editAccount(any(), any(), any(), any()) } coAnswers {
                    arg<suspend () -> Unit>(3)()
                }
                viewModel.onEvent(saveCash)
            },
        ) {
            // then
            accountModalData shouldBe null
        }
        coVerify(exactly = 3) { accountCreator.editAccount(any(), any(), any(), any()) }
    }

    @Test
    fun `an account is saved once however often Save is tapped, and closes no dialog opened since`() {
        // given: the save ends once this completes
        val saved = CompletableDeferred<Unit>()
        coEvery { accountCreator.editAccount(any(), any(), any(), any()) } coAnswers {
            saved.await()
            arg<suspend () -> Unit>(3)()
        }
        val another = OnboardingEvent.OnAccountModalData(openCash.data?.copy(id = UUID(0, 2)))

        // when: closed with × meanwhile, and another opened
        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                listOf(openCash, saveCash, saveCash, OnboardingEvent.OnAccountModalData(null), another)
                    .forEach(viewModel::onEvent)
                saved.complete(Unit)
            },
        ) {
            // then
            accountModalData shouldBe another.data
        }
        coVerify(exactly = 1) { accountCreator.editAccount(any(), any(), any(), any()) }

        // when: saved, then tapped once more as it closes
        viewModel.runTest(events = listOf(another, saveCash, saveCash)) {
            // then
            accountModalData shouldBe null
        }
        coVerify(exactly = 2) { accountCreator.editAccount(any(), any(), any(), any()) }
    }

    @Test
    fun `an account's dialog closes as its page leaves the screen, and drawn anew doesn't open it again`() {
        // when: opened, then the page goes, as when the phone is turned
        viewModel.runTest(events = listOf(openCash)) {
            // then
            accountModalData shouldBe openCash.data
        }

        // when
        viewModel.runTest {
            // then
            accountModalData shouldBe null
        }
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
    fun `skipping the categories makes the starter ones before onboarding is done`() {
        // given
        toTheCategories()

        // when
        viewModel.onEvent(OnboardingEvent.OnAddCategoriesSkip)

        // then
        coVerifyOrder {
            starterData.preloadCategories()
            appPreferences.setOnboardingCompleted(true)
        }
    }

    @Test
    fun `a first start the phone has no room for says so, and goes on to the welcome`() {
        // given
        coEvery { appPreferences.saveSettings(any()) } throws Full

        // when
        viewModel.start(isSystemDarkMode = false)
        dispatcher.scheduler.advanceUntilIdle()

        // then
        saysNotSaved(times = 1)
        step shouldBe OnboardingState.WELCOME
    }

    @Test
    fun `a currency the phone can't keep says so, stays to be chosen, and can be chosen again`() {
        // given
        coEvery { baseCurrencyAmounts.changeBaseCurrency(any(), any()) } throws Full
        viewModel.onEvent(OnboardingEvent.StartFresh)

        // when
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Usd))

        // then
        saysNotSaved(times = 1)
        step shouldBe OnboardingState.CURRENCY

        // when
        coEvery { baseCurrencyAmounts.changeBaseCurrency(any(), any()) } returns null
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Usd))

        // then
        step shouldBe OnboardingState.ACCOUNTS
    }

    @Test
    fun `starter accounts and categories the phone can't keep say so, and their step stays`() {
        // given
        coEvery { starterData.preloadAccounts() } throws SQLiteFullException("database or disk is full")
        coEvery { starterData.preloadCategories() } throws SQLiteFullException("database or disk is full")
        viewModel.onEvent(OnboardingEvent.SetBaseCurrency(Eur))

        // when
        viewModel.onEvent(OnboardingEvent.OnAddAccountsSkip)

        // then
        saysNotSaved(times = 1)
        step shouldBe OnboardingState.ACCOUNTS

        // when
        viewModel.onEvent(OnboardingEvent.OnAddAccountsDone)
        viewModel.onEvent(OnboardingEvent.OnAddCategoriesSkip)

        // then
        saysNotSaved(times = 2)
        step shouldBe OnboardingState.CATEGORIES
        verify(exactly = 0) { nav.navigateTo(MainScreen) }
    }

    @Test
    fun `an end of onboarding the phone can't keep says so, and its last step stays`() {
        // given: opened again, the app would start with onboarding
        coEvery { appPreferences.setOnboardingCompleted(any()) } throws Full
        toTheCategories()

        // when
        viewModel.onEvent(OnboardingEvent.OnAddCategoriesDone)

        // then
        saysNotSaved(times = 1)
        step shouldBe OnboardingState.CATEGORIES
        verify(exactly = 0) { nav.navigateTo(MainScreen) }
    }

    @Test
    fun `skipping the categories again, once the end couldn't be kept, doesn't add the starter ones twice`() {
        // given: the database took them, and the settings' file has no room
        coEvery { starterData.preloadCategories() } answers {
            coEvery { categoryRepository.findAll() } returns listOf(mockk())
        }
        coEvery { appPreferences.setOnboardingCompleted(any()) } throws Full
        toTheCategories()
        viewModel.onEvent(OnboardingEvent.OnAddCategoriesSkip)
        step shouldBe OnboardingState.CATEGORIES

        // when
        coEvery { appPreferences.setOnboardingCompleted(any()) } returns Unit
        viewModel.onEvent(OnboardingEvent.OnAddCategoriesSkip)

        // then
        coVerify(exactly = 1) { starterData.preloadCategories() }
        verify(exactly = 1) { nav.navigateTo(MainScreen) }
    }

    @Test
    fun `a restored wallet the phone can't delete says so, and stays`() {
        // given
        coEvery { deleteAllData() } throws SQLiteFullException("database or disk is full")
        viewModel.importFinished(success = true)

        // when
        viewModel.onBack()
        viewModel.onEvent(OnboardingEvent.DeleteImport)

        // then
        saysNotSaved(times = 1)
        step shouldBe OnboardingState.CURRENCY
        verify(exactly = 0) { nav.navigateTo(OnboardingScreen) }

        // when: asked again
        coEvery { deleteAllData() } returns Unit
        viewModel.onBack()
        viewModel.onEvent(OnboardingEvent.DeleteImport)

        // then
        step shouldBe OnboardingState.WELCOME
    }

    private fun saysNotSaved(times: Int) = coVerify(exactly = times) { toaster.show(R.string.msg_change_not_saved) }

    private val step get() = viewModel.state.value

    // Through every step of a new wallet to its last.
    private fun toTheCategories() = listOf(
        OnboardingEvent.GetStarted,
        OnboardingEvent.StartFresh,
        OnboardingEvent.SetBaseCurrency(Eur),
        OnboardingEvent.OnAddAccountsDone,
    ).forEach(viewModel::onEvent)

    private companion object {
        val Full = IOException("No space left on device")
        val Eur = NivyCurrency(code = "EUR", name = "Euro", isCrypto = false)
        val Usd = NivyCurrency(code = "USD", name = "US Dollar", isCrypto = false)
        val Cash = previewAccount("Cash", color = Palette.Green, currency = "EUR")
    }
}

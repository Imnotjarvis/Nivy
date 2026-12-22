package com.nivy.settings

import android.content.Context
import android.database.sqlite.SQLiteFullException
import android.net.Uri
import androidx.lifecycle.viewModelScope
import arrow.core.None
import arrow.core.Some
import arrow.core.left
import arrow.core.right
import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.ColorStrength
import com.nivy.base.model.Theme
import com.nivy.data.file.FileSystem
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.RootScreen
import com.nivy.domain.UserWrites
import com.nivy.domain.features.BoolFeature
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.csv.ExportCsvUseCase
import com.nivy.domain.usecase.data.DeleteAllDataUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.exchange.SyncExchangeRatesUseCase
import com.nivy.navigation.Navigation
import com.nivy.navigation.OnboardingScreen
import com.nivy.ui.R
import com.nivy.ui.testing.runTest
import com.nivy.wallet.ThemeState
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val budgetRepository = mockk<BudgetRepository>(relaxUnitFun = true)
    private val appPreferences = mockk<AppPreferences>(relaxed = true)
    private val exchangeUseCase = mockk<ExchangeUseCase>()
    private val syncExchangeRates = mockk<SyncExchangeRatesUseCase> {
        coEvery { sync(any()) } returns Unit.right()
    }
    private val toaster = mockk<Toaster>(relaxed = true)
    private val exportCsvUseCase = mockk<ExportCsvUseCase>()
    private val deleteAllDataUseCase = mockk<DeleteAllDataUseCase>(relaxed = true)
    private val nav = mockk<Navigation>(relaxed = true)
    private val themeState = mockk<ThemeState>(relaxed = true)
    private val context = mockk<Context>()

    // Each flag stands in for its value in the device's settings file: off, as a relaxed mock reads.
    private val compactAccounts = mockk<BoolFeature>(relaxed = true)
    private val compactCategories = mockk<BoolFeature>(relaxed = true)
    private val titleSuggestions = mockk<BoolFeature>(relaxed = true)
    private val categorySearch = mockk<BoolFeature>(relaxed = true)
    private val hideTotal = mockk<BoolFeature>(relaxed = true)
    private val leftADay = mockk<BoolFeature>(relaxed = true)
    private val phoneKeypad = mockk<BoolFeature>(relaxed = true)
    private val accountColors = mockk<BoolFeature>(relaxed = true)
    private val compactTransactions = mockk<BoolFeature>(relaxed = true)
    private val flags = listOf(
        compactAccounts,
        compactCategories,
        titleSuggestions,
        categorySearch,
        hideTotal,
        leftADay,
        phoneKeypad,
        accountColors,
        compactTransactions,
    )
    private val features = mockk<Features> {
        every { compactAccountsMode } returns compactAccounts
        every { compactCategoriesMode } returns compactCategories
        every { showTitleSuggestions } returns titleSuggestions
        every { showCategorySearchBar } returns categorySearch
        every { hideTotalBalance } returns hideTotal
        every { leftADayOnHome } returns leftADay
        every { standardKeypadLayout } returns phoneKeypad
        every { showAccountColorsInTransactions } returns accountColors
        every { compactTransactionsMode } returns compactTransactions
        every { allFeatures } returns flags
    }

    // An OpenRouter key kept, and the model asked.
    private val insightsKey = MutableStateFlow(false)
    private val insightsModel = MutableStateFlow(InsightsSettings.DefaultModel)
    private val insightsSettings = mockk<InsightsSettings>(relaxUnitFun = true) {
        every { keyAdded } returns insightsKey
        every { model } returns insightsModel
        coEvery { saveKey(any()) } returns true
    }

    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)

    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = SettingsViewModel(
            currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns Eur },
            themeState = themeState,
            deleteAllDataUseCase = deleteAllDataUseCase,
            nav = nav,
            appPreferences = appPreferences,
            backupDataUseCase = mockk(relaxed = true),
            startDayOfMonthUseCase = mockk(relaxed = true),
            syncExchangeRatesUseCase = syncExchangeRates,
            budgetRepository = budgetRepository,
            exchangeUseCase = exchangeUseCase,
            exportCsvUseCase = exportCsvUseCase,
            timeProvider = mockk(relaxed = true),
            toaster = toaster,
            dateFormatState = mockk(relaxed = true),
            userWrites = UserWrites(toaster, saveHaptics),
            saveHaptics = saveHaptics,
            features = features,
            insightsSettings = insightsSettings,
            context = context,
        )
    }

    @After
    fun tearDown() {
        // What an event started on another thread comes back to the main dispatcher: it ends before
        // the dispatcher goes, or it would fail there after its test, and be reported by a later one.
        runBlocking { viewModel.viewModelScope.coroutineContext.job.children.forEach { it.join() } }
        Dispatchers.resetMain()
    }

    @Test
    fun `budgets follow the base currency to the new one`() {
        val budgets = listOf(budget(100.0), budget(40.0))
        coEvery { budgetRepository.findAll() } returns budgets
        // 1 EUR = 2 USD
        coEvery { exchangeUseCase.convert(any<PositiveValue>(), Usd) } answers {
            Some(PositiveValue(PositiveDouble.unsafe(firstArg<PositiveValue>().amount.value * 2), Usd))
        }

        viewModel.onEvent(SettingsEvent.SetCurrency("USD"))

        coVerify(timeout = Timeout) { syncExchangeRates.sync(Usd) }
        // Converted with the rates of the old base currency, before it changes.
        coVerifyOrder {
            budgetRepository.saveMany(
                listOf(
                    budgets[0].copy(amount = PositiveDouble.unsafe(200.0)),
                    budgets[1].copy(amount = PositiveDouble.unsafe(80.0)),
                )
            )
            appPreferences.setBaseCurrency("USD")
        }
    }

    @Test
    fun `the phone clicks once the currency is saved, without waiting for its rates`() {
        // given
        coEvery { budgetRepository.findAll() } returns emptyList()

        // when
        viewModel.onEvent(SettingsEvent.SetCurrency("USD"))

        // then
        coVerify(timeout = Timeout) { syncExchangeRates.sync(Usd) }
        coVerifyOrder {
            appPreferences.setBaseCurrency("USD")
            saveHaptics.ended(saved = true)
            syncExchangeRates.sync(Usd)
        }
    }

    @Test
    fun `budgets the database refuses keep the base currency, and the failure shows`() {
        coEvery { budgetRepository.findAll() } returns listOf(budget(100.0))
        coEvery { exchangeUseCase.convert(any<PositiveValue>(), Usd) } answers {
            Some(PositiveValue(PositiveDouble.unsafe(firstArg<PositiveValue>().amount.value * 2), Usd))
        }
        coEvery { budgetRepository.saveMany(any()) } throws SQLiteFullException("database or disk is full")

        viewModel.onEvent(SettingsEvent.SetCurrency("USD"))

        coVerify(timeout = Timeout) { toaster.show(R.string.msg_change_not_saved, any()) }
        verify(timeout = Timeout, exactly = 1) { saveHaptics.ended(saved = false) }
        coVerify(exactly = 0) { appPreferences.setBaseCurrency(any()) }
        coVerify(exactly = 0) { syncExchangeRates.sync(any()) }
    }

    @Test
    fun `deleting all data starts over, from onboarding`() {
        viewModel.onEvent(SettingsEvent.DeleteAllUserData)

        verify(timeout = Timeout) { nav.navigateTo(OnboardingScreen) }
    }

    @Test
    fun `deleting all data the database refuses says so, and the app stays where it is`() {
        coEvery { deleteAllDataUseCase.invoke() } throws SQLiteFullException("database or disk is full")

        viewModel.onEvent(SettingsEvent.DeleteAllUserData)

        coVerify(timeout = Timeout) { toaster.show(R.string.msg_change_not_saved, any()) }
        verify(exactly = 0) { nav.navigateTo(any()) }
    }

    @Test
    fun `Settings is loaded once its values are read`() {
        every { appPreferences.appLockDelay } returns flowOf(AppLockDelay.Default)

        viewModel.runTest { loaded shouldBe true }
    }

    @Test
    fun `shown again, Settings isn't loaded until its values are read again`() {
        // given: the view model is the same one each time Settings shows, still holding what it showed last
        every { appPreferences.appLockDelay } returns flowOf(AppLockDelay.Default)
        viewModel.runTest { loaded shouldBe true }
        val lock = CompletableDeferred<Boolean>()
        coEvery { appPreferences.isAppLockEnabled() } coAnswers { lock.await() }

        // then
        viewModel.runTest { loaded shouldBe false }
    }

    @Test
    fun `choosing a theme saves it, and the app takes it`() {
        // when
        viewModel.onEvent(SettingsEvent.SetTheme(Theme.AMOLED_DARK))

        // then
        coVerify { appPreferences.setTheme(Theme.AMOLED_DARK) }
        verify { themeState.switchTheme(Theme.AMOLED_DARK) }
    }

    @Test
    fun `with every flag off, only the total above the accounts is on, as its flag hides it`() {
        // given
        every { appPreferences.appLockDelay } returns flowOf(AppLockDelay.Default)

        // then
        viewModel.runTest { featuresOn shouldBe setOf(SettingFeature.TotalAboveAccounts) }
    }

    @Test
    fun `turning a feature on saves its flag on, and no other flag`() {
        // when
        viewModel.onEvent(SettingsEvent.SetFeature(SettingFeature.CompactAccounts, on = true))

        // then
        coVerify { compactAccounts.set(context, true) }
        (flags - compactAccounts).forEach { coVerify(exactly = 0) { it.set(any(), any()) } }
    }

    @Test
    fun `turning the total above the accounts off saves its flag, which hides it, on`() {
        // when
        viewModel.onEvent(SettingsEvent.SetFeature(SettingFeature.TotalAboveAccounts, on = false))

        // then
        coVerify { hideTotal.set(context, true) }
        (flags - hideTotal).forEach { coVerify(exactly = 0) { it.set(any(), any()) } }
    }

    @Test
    fun `each feature is saved as its own flag`() {
        // given
        val flagOf = mapOf(
            SettingFeature.CompactAccounts to compactAccounts,
            SettingFeature.CompactCategories to compactCategories,
            SettingFeature.CompactTransactions to compactTransactions,
            SettingFeature.AccountColors to accountColors,
            SettingFeature.TotalAboveAccounts to hideTotal,
            SettingFeature.LeftADayOnHome to leftADay,
            SettingFeature.CategorySearch to categorySearch,
            SettingFeature.PhoneKeypad to phoneKeypad,
            SettingFeature.TitleSuggestions to titleSuggestions,
        )

        // when
        SettingFeature.entries.forEach { viewModel.onEvent(SettingsEvent.SetFeature(it, on = true)) }

        // then
        flagOf.keys shouldBe SettingFeature.entries.toSet()
        flagOf.forEach { (feature, flag) ->
            coVerify(exactly = 1) { flag.set(context, feature != SettingFeature.TotalAboveAccounts) }
        }
    }

    @Test
    fun `choosing how soon the app locks saves it`() {
        viewModel.onEvent(SettingsEvent.SetLockDelay(AppLockDelay.FIVE_MINUTES))

        coVerify { appPreferences.setAppLockDelay(AppLockDelay.FIVE_MINUTES) }
    }

    @Test
    fun `choosing a palette saves it, and leaves minimal colors`() {
        viewModel.onEvent(SettingsEvent.SetColorPalette(ColorPalette.SUNSET))

        coVerify { appPreferences.setColorPalette(ColorPalette.SUNSET) }
        coVerify { appPreferences.setMinimalColors(false) }
    }

    @Test
    fun `choosing how strong items' colors are saves it`() {
        viewModel.onEvent(SettingsEvent.SetColorStrength(ColorStrength.FULL))

        coVerify { appPreferences.setColorStrength(ColorStrength.FULL) }
    }

    @Test
    fun `choosing the classic bottom bar saves it`() {
        viewModel.onEvent(SettingsEvent.SetBottomBarStyle(BottomBarStyle.CLASSIC))

        coVerify { appPreferences.setBottomBarStyle(BottomBarStyle.CLASSIC) }
    }

    @Test
    fun `budgets without a rate to the new currency keep their amounts`() {
        coEvery { budgetRepository.findAll() } returns listOf(budget(100.0))
        coEvery { exchangeUseCase.convert(any<PositiveValue>(), Usd) } returns None

        viewModel.onEvent(SettingsEvent.SetCurrency("USD"))

        coVerify(timeout = Timeout) { syncExchangeRates.sync(Usd) }
        coVerify { budgetRepository.saveMany(emptyList()) }
        coVerify { appPreferences.setBaseCurrency("USD") }
    }

    @Test
    fun `choosing the current currency again changes no budget`() {
        coEvery { budgetRepository.findAll() } returns listOf(budget(100.0))

        viewModel.onEvent(SettingsEvent.SetCurrency("EUR"))

        coVerify(timeout = Timeout) { syncExchangeRates.sync(Eur) }
        coVerify(exactly = 0) { budgetRepository.saveMany(any()) }
    }

    @Test
    fun `rates that can't be downloaded for the new currency are reported`() {
        coEvery { budgetRepository.findAll() } returns emptyList()
        coEvery { syncExchangeRates.sync(Usd) } returns "No connection".left()

        viewModel.onEvent(SettingsEvent.SetCurrency("USD"))

        coVerify(timeout = Timeout) { toaster.show(R.string.msg_exchange_rates_not_downloaded, any()) }
    }

    @Test
    fun `a CSV export that can't write its file says so, and shares nothing`() {
        val file = mockk<Uri>()
        val rootScreen = mockk<RootScreen>(relaxed = true) {
            every { createNewFile(any(), any()) } answers { secondArg<(Uri) -> Unit>().invoke(file) }
        }
        coEvery { exportCsvUseCase.exportToFile(file, any()) } returns FileSystem.Failure.IO(IOException()).left()

        viewModel.onEvent(SettingsEvent.ExportToCsv(rootScreen))

        coVerify(timeout = Timeout) { toaster.show(R.string.msg_export_failed, any()) }
        verify(exactly = 0) { rootScreen.shareCSVFile(any()) }
    }

    @Test
    fun `without a key, Insights shows none added, and the default model`() {
        every { appPreferences.appLockDelay } returns flowOf(AppLockDelay.Default)

        viewModel.runTest {
            insightsKeyAdded shouldBe false
            insightsModel shouldBe InsightsSettings.DefaultModel
        }
    }

    @Test
    fun `with a key kept, Insights shows it added, and the model chosen`() {
        // given
        every { appPreferences.appLockDelay } returns flowOf(AppLockDelay.Default)
        insightsKey.value = true
        insightsModel.value = "acme/fast-model"

        // then
        viewModel.runTest {
            insightsKeyAdded shouldBe true
            insightsModel shouldBe "acme/fast-model"
        }
    }

    @Test
    fun `a key pasted is kept, and nothing says it failed`() {
        // when
        viewModel.onEvent(SettingsEvent.SaveInsightsKey("sk-or-test"))

        // then
        coVerify { insightsSettings.saveKey("sk-or-test") }
        coVerify(exactly = 0) { toaster.show(any<Int>(), any()) }
        verify(exactly = 1) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `a blank key isn't kept`() {
        // when
        viewModel.onEvent(SettingsEvent.SaveInsightsKey("   "))

        // then
        coVerify(exactly = 0) { insightsSettings.saveKey(any()) }
    }

    @Test
    fun `a key the phone can't keep says so`() {
        // given
        coEvery { insightsSettings.saveKey(any()) } returns false

        // when
        viewModel.onEvent(SettingsEvent.SaveInsightsKey("sk-or-test"))

        // then
        coVerify { toaster.show(R.string.insights_key_not_kept, any()) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
    }

    @Test
    fun `removing the key forgets it`() {
        // when
        viewModel.onEvent(SettingsEvent.RemoveInsightsKey)

        // then
        coVerify { insightsSettings.removeKey() }
    }

    @Test
    fun `a model chosen is asked from then on`() {
        // when
        viewModel.onEvent(SettingsEvent.SetInsightsModel("acme/other-model"))

        // then
        coVerify { insightsSettings.setModel("acme/other-model") }
        verify(exactly = 1) { saveHaptics.ended(saved = true) }
    }

    private fun budget(amount: Double) = Budget(
        id = BudgetId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Budget"),
        amount = PositiveDouble.unsafe(amount),
        categories = emptyList(),
        accounts = emptyList(),
        orderNum = 0.0,
    )

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")

        // The currency change runs on the IO dispatcher.
        const val Timeout = 5_000L
    }
}

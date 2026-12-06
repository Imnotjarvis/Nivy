package com.nivy.settings

import android.database.sqlite.SQLiteFullException
import android.net.Uri
import androidx.lifecycle.viewModelScope
import arrow.core.None
import arrow.core.Some
import arrow.core.left
import arrow.core.right
import com.nivy.base.Toaster
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.ColorStrength
import com.nivy.data.file.FileSystem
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
import com.nivy.domain.usecase.csv.ExportCsvUseCase
import com.nivy.domain.usecase.data.DeleteAllDataUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.exchange.SyncExchangeRatesUseCase
import com.nivy.navigation.Navigation
import com.nivy.navigation.OnboardingScreen
import com.nivy.ui.R
import com.nivy.ui.testing.runTest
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

    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = SettingsViewModel(
            currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns Eur },
            themeState = mockk(relaxed = true),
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
            userWrites = UserWrites(toaster),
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
    fun `budgets the database refuses keep the base currency, and the failure shows`() {
        coEvery { budgetRepository.findAll() } returns listOf(budget(100.0))
        coEvery { exchangeUseCase.convert(any<PositiveValue>(), Usd) } answers {
            Some(PositiveValue(PositiveDouble.unsafe(firstArg<PositiveValue>().amount.value * 2), Usd))
        }
        coEvery { budgetRepository.saveMany(any()) } throws SQLiteFullException("database or disk is full")

        viewModel.onEvent(SettingsEvent.SetCurrency("USD"))

        coVerify(timeout = Timeout) { toaster.show(R.string.msg_change_not_saved, any()) }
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
    fun `setting the glass saves its percent`() {
        viewModel.onEvent(SettingsEvent.SetGlass(60))

        coVerify { appPreferences.setGlass(60) }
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

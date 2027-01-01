package com.nivy.settings

import android.net.Uri
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.ColorStrength
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.backup.BackupSettings
import com.nivy.data.insights.FakeKeyCipher
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.RootScreen
import com.nivy.domain.UserWrites
import com.nivy.domain.features.BoolFeature
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.backup.WeeklyBackupUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyAmountsUseCase
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.ThemeState
import com.nivy.wallet.domain.usecase.StartDayOfMonthUseCase
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.LocalDateTime

/** Settings on a phone whose storage is full, which refuses what it's asked to keep. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsNotSavedTest {
    private val phone = InMemoryPreferencesDataStore()
    private val appPreferences = AppPreferences(phone)
    private val insightsSettings = InsightsSettings(phone, FakeKeyCipher(), TestDispatchersProvider)
    private val clock = FixedTimeProvider(LocalDateTime.of(2026, 12, 20, 12, 0))
    private val weeklyBackupUseCase = mockk<WeeklyBackupUseCase> {
        coEvery { turnOff() } throws IOException("No space left on device")
    }
    private val feature = mockk<BoolFeature>(relaxed = true) {
        coEvery { set(any(), any()) } throws IOException("No space left on device")
    }

    // Refused once its rates are there.
    private val ratesThere = CompletableDeferred<Unit>()
    private val baseCurrencyAmounts = mockk<BaseCurrencyAmountsUseCase> {
        coEvery { changeBaseCurrency(any()) } coAnswers {
            ratesThere.await()
            throw IOException("No space left on device")
        }
    }
    private val toaster = mockk<Toaster>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)

    // What the view model follows, it follows on the main thread.
    init {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    private val viewModel = SettingsViewModel(
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        themeState = ThemeState(),
        deleteAllDataUseCase = mockk(),
        nav = mockk(),
        appPreferences = appPreferences,
        backupDataUseCase = mockk(relaxUnitFun = true),
        weeklyBackupUseCase = weeklyBackupUseCase,
        backupSettings = BackupSettings(phone),
        startDayOfMonthUseCase = StartDayOfMonthUseCase(appPreferences, PeriodState(clock)),
        syncExchangeRatesUseCase = mockk(),
        baseCurrencyAmountsUseCase = baseCurrencyAmounts,
        exportCsvUseCase = mockk(),
        timeProvider = clock,
        toaster = toaster,
        dateFormatState = mockk(relaxed = true),
        userWrites = UserWrites(toaster, saveHaptics),
        saveHaptics = saveHaptics,
        features = mockk<Features>(relaxed = true) { every { compactAccountsMode } returns feature },
        insightsSettings = insightsSettings,
        openRouter = mockk(relaxed = true),
        dispatchers = TestDispatchersProvider,
        paymentReader = mockk(relaxed = true),
        phoneSettings = mockk(relaxed = true),
        context = mockk(),
    )

    @Before
    fun fillThePhone() {
        runBlocking { insightsSettings.saveKey("sk-or-test") }
        phone.full = true
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `each setting that can't be kept says so, and shows as it was`() {
        // given
        val chosen = listOf(
            SettingsEvent.SetTheme(Theme.DARK),
            SettingsEvent.SetLockApp(true),
            SettingsEvent.SetLockDelay(AppLockDelay.FIVE_MINUTES),
            SettingsEvent.SetShowNotifications(false, rootScreen = mockk()),
            SettingsEvent.SetHideAmounts(true),
            SettingsEvent.SetAmountsToHide(setOf(AmountGroup.BALANCES)),
            SettingsEvent.SetTransfersAsIncomeExpense(true),
            SettingsEvent.SetStartDateOfMonth(15),
            SettingsEvent.SetDateFormat(DateDisplayFormat.entries.last()),
            SettingsEvent.SetNumberFormat(NumberDisplayFormat.COMMA),
            SettingsEvent.SetCornerRadius(8),
            SettingsEvent.SetMinimalColors,
            SettingsEvent.SetColorPalette(ColorPalette.PINK),
            SettingsEvent.SetColorStrength(ColorStrength.FULL),
            SettingsEvent.SetBottomBarStyle(BottomBarStyle.CLASSIC),
            SettingsEvent.SetFeature(SettingFeature.CompactAccounts, on = true),
            SettingsEvent.SetWeeklyBackup(on = false, rootScreen = mockk()),
        )
        lateinit var before: SettingsState
        viewModel.runTest { before = this }

        // when
        viewModel.runTest(events = chosen) {
            // then
            this shouldBe before
        }
        coVerify(exactly = chosen.size) { toaster.show(R.string.msg_change_not_saved) }

        // when there's room for them again
        phone.full = false
        viewModel.runTest(events = chosen) {
            // then
            lockApp shouldBe true
            lockDelay shouldBe AppLockDelay.FIVE_MINUTES
            showNotifications shouldBe false
            treatTransfersAsIncomeExpense shouldBe true
            startDateOfMonth shouldBe 15
        }
    }

    @Test
    fun `of two base currencies chosen in a row, neither kept, the one before them shows`() {
        // when
        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                listOf("USD", "GBP").forEach { viewModel.onEvent(SettingsEvent.SetCurrency(it)) }
                ratesThere.complete(Unit)
            },
        ) {
            // then
            currencyCode shouldBe "EUR"
        }
        coVerify(exactly = 2) { toaster.show(R.string.msg_change_not_saved) }
    }

    @Test
    fun `Insights' key and model stay as they were, and the phone says no with its clicks for the model`() {
        // when
        viewModel.runTest(
            events = listOf(SettingsEvent.RemoveInsightsKey, SettingsEvent.SetInsightsModel("acme/fast-model"))
        ) {
            // then
            insightsKeyAdded shouldBe true
            insightsModel shouldBe InsightsSettings.DefaultModel
        }
        coVerify(exactly = 2) { toaster.show(R.string.msg_change_not_saved) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
        verify(exactly = 0) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `a backup that went through is shared, though when it was can't be kept`() {
        // given
        val file = mockk<Uri>()
        val rootScreen = mockk<RootScreen>(relaxed = true) {
            every { createNewFile(any(), any()) } answers { secondArg<(Uri) -> Unit>().invoke(file) }
        }

        // when
        viewModel.runTest(events = listOf(SettingsEvent.BackupData(rootScreen))) {
            // then
            lastBackupAt shouldBe null
        }
        verify(exactly = 1) { rootScreen.shareFile(file, "application/zip") }
        coVerify(exactly = 0) { toaster.show(any<Int>()) }
    }
}

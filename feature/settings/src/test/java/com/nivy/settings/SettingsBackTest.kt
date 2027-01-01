package com.nivy.settings

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.backup.BackupSettings
import com.nivy.data.backup.WeeklyBackup
import com.nivy.data.insights.FakeKeyCipher
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import com.nivy.data.repository.CurrencyRepository
import com.nivy.navigation.PaymentNotificationsScreen
import com.nivy.navigation.SettingsScreen
import com.nivy.ui.testing.BackToPageTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.ui.time.DateFormatState
import com.nivy.wallet.ThemeState
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

/** Where Settings is once a page opened from it is gone back from. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsBackTest : BackToPageTest() {
    // As tall as most, so that at the page's end Insights is still on screen.
    override val phone = phoneAt2x(width = 720, height = 1_600)

    // What the view model follows, it follows on the main thread.
    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `back from the payments from notifications, Settings is where it was left`() {
        foundWhereItWasLeft(SettingsScreen, open = { navigation.navigateTo(PaymentNotificationsScreen) }) {
            Settings(SampleSettingsState)
        }
    }

    @Test
    fun `back from importing data, Settings is at its end as it was left, with Insights' key and the weekly backup`() {
        val viewModel = withAKeyAndAWeeklyBackup()

        foundWhereItWasLeft(SettingsScreen, first = scrollToEnd, open = tap("Import data")) {
            Settings(viewModel.uiState())
        }
    }

    @Composable
    private fun BoxWithConstraintsScope.Settings(state: SettingsState) {
        CompositionLocalProvider(LocalContext provides ActivityStandIn(LocalContext.current)) {
            UI(state = state, onEvent = {})
        }
    }

    // The app's own, which outlives the page, on a phone that keeps both.
    private fun withAKeyAndAWeeklyBackup(): SettingsViewModel {
        val phone = InMemoryPreferencesDataStore()
        val insightsSettings = InsightsSettings(phone, FakeKeyCipher(), TestDispatchersProvider)
        val backupSettings = BackupSettings(phone)
        runBlocking {
            insightsSettings.saveKey("sk-or-test")
            backupSettings.turnWeeklyOn(WeeklyBackup("content://folder", "Backups", Instant.EPOCH, files = emptyList()))
        }
        return SettingsViewModel(
            currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
            themeState = ThemeState(),
            deleteAllDataUseCase = mockk(),
            nav = mockk(),
            appPreferences = AppPreferences(phone),
            backupDataUseCase = mockk(),
            weeklyBackupUseCase = mockk(),
            backupSettings = backupSettings,
            startDayOfMonthUseCase = mockk(),
            syncExchangeRatesUseCase = mockk(),
            baseCurrencyAmountsUseCase = mockk(),
            exportCsvUseCase = mockk(),
            timeProvider = FixedTimeProvider(LocalDateTime.of(2026, 12, 20, 12, 0)),
            toaster = mockk(),
            dateFormatState = DateFormatState(),
            userWrites = mockk(),
            saveHaptics = mockk(),
            features = mockk(relaxed = true),
            insightsSettings = insightsSettings,
            openRouter = mockk { coEvery { spentThisMonth(any()) } returns 0.12 },
            dispatchers = TestDispatchersProvider,
            paymentReader = mockk {
                every { available } returns true
                every { allowed() } returns true
            },
            phoneSettings = mockk {
                every { hasScreenLock() } returns true
                every { showsReminder() } returns true
            },
            context = mockk(),
        )
    }
}

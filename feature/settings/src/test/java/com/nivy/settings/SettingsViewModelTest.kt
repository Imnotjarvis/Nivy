package com.nivy.settings

import android.content.Context
import android.database.sqlite.SQLiteFullException
import android.net.Uri
import arrow.core.left
import arrow.core.right
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.ColorStrength
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.backup.BackupDataUseCase
import com.nivy.data.backup.BackupSettings
import com.nivy.data.backup.WeeklyBackup
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.model.MissingRate
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.RootScreen
import com.nivy.domain.UserWrites
import com.nivy.domain.features.BoolFeature
import com.nivy.domain.features.Features
import com.nivy.domain.notification.PaymentReader
import com.nivy.domain.usecase.backup.WeeklyBackupUseCase
import com.nivy.domain.usecase.csv.ExportCsvUseCase
import com.nivy.domain.usecase.data.DeleteAllDataUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyAmountsUseCase
import com.nivy.domain.usecase.exchange.SyncExchangeRatesUseCase
import com.nivy.navigation.Navigation
import com.nivy.navigation.OnboardingScreen
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.ThemeState
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val baseCurrencyAmounts = mockk<BaseCurrencyAmountsUseCase> {
        coEvery { changeBaseCurrency(any()) } returns null
    }

    // Whether amounts are hidden, as the settings keep it.
    private val hidden = MutableStateFlow(false)

    // Which ones are.
    private val toHide = MutableStateFlow(AmountGroup.All)

    // Whether the app locks, and whether the daily reminder is on: null while the phone is still reading them.
    private val lock = MutableStateFlow<Boolean?>(false)
    private val reminder = MutableStateFlow<Boolean?>(true)

    // Whether transfers count as income and expenses, and the day months start on.
    private val transfers = MutableStateFlow(false)
    private val monthStart = MutableStateFlow(1)

    // Whether payments are added from notifications.
    private val addsPayments = MutableStateFlow(false)
    private val appPreferences = mockk<AppPreferences>(relaxed = true) {
        every { hideAmounts } returns hidden
        coEvery { setHideAmounts(any()) } answers { hidden.value = firstArg() }
        every { amountsToHide } returns toHide
        coEvery { setAmountsToHide(any()) } answers { toHide.value = firstArg() }
        every { paymentsFromNotifications } returns addsPayments
        every { appLockEnabled } returns lock.filterNotNull()
        every { dailyReminder } returns reminder.filterNotNull()
        every { countTransfers } returns transfers
        every { monthStartDay } returns monthStart
        every { appLockDelay } returns flowOf(AppLockDelay.Default)
    }

    // The reader of notifications, on a phone that can have it and with Android's access to them.
    private val paymentReader = mockk<PaymentReader> {
        every { available } returns true
        every { allowed() } returns true
    }

    // A phone with a screen lock, that shows the daily reminder.
    private val phoneSettings = mockk<PhoneSettings>(relaxUnitFun = true) {
        every { hasScreenLock() } returns true
        every { showsReminder() } returns true
    }
    private val currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns Eur }
    private val syncExchangeRates = mockk<SyncExchangeRatesUseCase> {
        coEvery { sync(any()) } returns Unit.right()
    }
    private val toaster = mockk<Toaster>(relaxed = true)
    private val exportCsvUseCase = mockk<ExportCsvUseCase>()
    private val deleteAllDataUseCase = mockk<DeleteAllDataUseCase>(relaxed = true)
    private val nav = mockk<Navigation>(relaxed = true)
    private val themeState = ThemeState()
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

    // No OpenRouter key kept: SettingsInsightsTest is about Insights' settings.
    private val insightsSettings = mockk<InsightsSettings> {
        every { keyAdded } returns flowOf(false)
        every { model } returns flowOf(InsightsSettings.DefaultModel)
        coEvery { key() } returns null
    }

    // The weekly backup, while it's on, and when the last backup was saved.
    private val weeklyBackup = MutableStateFlow<WeeklyBackup?>(null)
    private val lastBackupAt = MutableStateFlow<Instant?>(null)
    private val backupSettings = mockk<BackupSettings>(relaxUnitFun = true) {
        every { weekly } returns weeklyBackup
        every { lastBackupAt } returns this@SettingsViewModelTest.lastBackupAt
    }
    private val backupDataUseCase = mockk<BackupDataUseCase>(relaxUnitFun = true)
    private val weeklyBackupUseCase = mockk<WeeklyBackupUseCase>(relaxUnitFun = true)

    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)

    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = SettingsViewModel(
            currencyRepository = currencyRepository,
            themeState = themeState,
            deleteAllDataUseCase = deleteAllDataUseCase,
            nav = nav,
            appPreferences = appPreferences,
            backupDataUseCase = backupDataUseCase,
            weeklyBackupUseCase = weeklyBackupUseCase,
            backupSettings = backupSettings,
            startDayOfMonthUseCase = mockk(relaxed = true),
            syncExchangeRatesUseCase = syncExchangeRates,
            baseCurrencyAmountsUseCase = baseCurrencyAmounts,
            exportCsvUseCase = exportCsvUseCase,
            timeProvider = FixedTimeProvider(LocalDateTime.of(2026, 12, 20, 12, 0)),
            toaster = toaster,
            dateFormatState = mockk(relaxed = true),
            userWrites = UserWrites(toaster, saveHaptics),
            saveHaptics = saveHaptics,
            features = features,
            insightsSettings = insightsSettings,
            openRouter = mockk(),
            dispatchers = TestDispatchersProvider,
            paymentReader = paymentReader,
            phoneSettings = phoneSettings,
            context = context,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    @Test
    fun `the phone clicks once the currency is saved, without waiting for its rates`() {
        // when
        viewModel.onEvent(SettingsEvent.SetCurrency("USD"))

        // then
        coVerify { syncExchangeRates.sync(Usd) }
        coVerifyOrder {
            baseCurrencyAmounts.changeBaseCurrency(to = Usd)
            saveHaptics.ended(saved = true)
            syncExchangeRates.sync(Usd)
        }
    }

    @Test
    fun `a currency the database refuses isn't chosen, and the failure shows`() {
        coEvery { baseCurrencyAmounts.changeBaseCurrency(any()) } throws SQLiteFullException("database or disk is full")

        viewModel.onEvent(SettingsEvent.SetCurrency("USD"))

        coVerify { toaster.show(R.string.msg_change_not_saved) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
        coVerify(exactly = 0) { syncExchangeRates.sync(any()) }
    }

    @Test
    fun `deleting all data starts over, from onboarding`() {
        viewModel.onEvent(SettingsEvent.DeleteAllUserData)

        verify { nav.navigateTo(OnboardingScreen) }
    }

    @Test
    fun `deleting all data the database refuses says so, and the app stays where it is`() {
        coEvery { deleteAllDataUseCase.invoke() } throws SQLiteFullException("database or disk is full")

        viewModel.onEvent(SettingsEvent.DeleteAllUserData)

        coVerify { toaster.show(R.string.msg_change_not_saved) }
        verify(exactly = 0) { nav.navigateTo(any()) }
    }

    @Test
    fun `payments from notifications are off until they're turned on, and stopped without Android's access`() {
        payments() shouldBe PaymentsFromNotifications.Off

        // Turned on, on their own page: held back, that one shows Settings before it's at the front. The view
        // model hears of it on the main thread, which running the state takes away with it.
        Dispatchers.setMain(UnconfinedTestDispatcher())
        addsPayments.value = true
        payments() shouldBe PaymentsFromNotifications.On

        // Taken back on Android's page, over Settings, and given again.
        val shownWith = { access: Boolean ->
            every { paymentReader.allowed() } returns access
            viewModel.onShown()
        }
        payments({ shownWith(false) }) shouldBe PaymentsFromNotifications.Stopped
        payments({ shownWith(false) }, { shownWith(true) }) shouldBe PaymentsFromNotifications.On
    }

    @Test
    fun `a phone that can't have payments from notifications leaves them out`() {
        every { paymentReader.available } returns false
        addsPayments.value = true

        payments() shouldBe null
    }

    // What the row says after [steps].
    private fun payments(vararg steps: () -> Unit) = after(*steps) { paymentsFromNotifications }

    // What Settings [shows] after [steps].
    private fun <T> after(vararg steps: () -> Unit, shows: SettingsState.() -> T): T {
        var shown: SettingsState? = null
        runComposeTest({ viewModel.uiState() }, actions = { steps.forEach { it() } }) { shown = this }
        return checkNotNull(shown).shows()
    }

    @Test
    fun `whether the phone has a screen lock is read again each time Settings is at the front`() {
        // given
        every { phoneSettings.hasScreenLock() } returns false

        // then
        after { hasScreenLock } shouldBe false

        // when it's set on the phone's page
        val rootScreen = mockk<RootScreen>()
        val set = {
            viewModel.onEvent(SettingsEvent.OpenScreenLock(rootScreen))
            every { phoneSettings.hasScreenLock() } returns true
            viewModel.onShown()
        }

        // then
        after(set) { hasScreenLock } shouldBe true
        verify(exactly = 1) { phoneSettings.openScreenLock(from = rootScreen) }
    }

    @Test
    fun `whether Android shows the daily reminder is read again once Settings is back from its answer`() {
        // given
        every { phoneSettings.showsReminder() } returns false

        // then
        after { showsReminder } shouldBe false

        // when it's allowed
        val rootScreen = mockk<RootScreen>()
        val allow = {
            viewModel.onEvent(SettingsEvent.AllowReminder(rootScreen))
            every { phoneSettings.showsReminder() } returns true
            viewModel.onShown()
        }

        // then
        after(allow) { showsReminder } shouldBe true
        verify(exactly = 1) { phoneSettings.allowReminder(from = rootScreen) }
    }

    @Test
    fun `turned on while Android blocks it, the daily reminder asks to be allowed, and only then`() {
        // given
        val rootScreen = mockk<RootScreen>()

        // when it's turned on where Android shows it, and off where it's blocked
        viewModel.onEvent(SettingsEvent.SetShowNotifications(true, rootScreen))
        every { phoneSettings.showsReminder() } returns false
        viewModel.onEvent(SettingsEvent.SetShowNotifications(false, rootScreen))

        // then
        verify(exactly = 0) { phoneSettings.allowReminder(any()) }

        // when
        viewModel.onEvent(SettingsEvent.SetShowNotifications(true, rootScreen))

        // then
        verify(exactly = 1) { phoneSettings.allowReminder(from = rootScreen) }
        coVerify(exactly = 2) { appPreferences.setShowNotifications(true) }
    }

    @Test
    fun `Settings is loaded once its values are read`() {
        viewModel.runTest { loaded shouldBe true }
    }

    @Test
    fun `shown again, Settings isn't loaded until its values are read again`() {
        // given: the view model is the same one each time Settings shows, still holding what it showed last
        viewModel.runTest { loaded shouldBe true }
        coEvery { currencyRepository.getBaseCurrency() } coAnswers { awaitCancellation() }

        // then
        viewModel.runTest { loaded shouldBe false }
    }

    @Test
    fun `as Settings opens it has the lock and the reminder as they're stored, and is loaded only with them`() {
        // given: a phone with the lock on and the reminder off, that takes a while to read them
        lock.value = null
        reminder.value = null
        val shown = mutableListOf<SettingsState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { shown += it } },
            actions = {
                lock.value = true
                reminder.value = false
            },
        ) {
            // then: before it's loaded the rows under the two come and go at once, and from then on they slide
            loaded shouldBe true
        }
        shown.first().loaded shouldBe false
        shown.filter { it.loaded }.map { it.lockApp to it.showNotifications }.distinct() shouldBe listOf(true to false)
    }

    @Test
    fun `shown again, Settings has the lock and the reminder from its first frame`() {
        // given: the view model is the same one each time Settings shows
        lock.value = true
        reminder.value = false
        viewModel.runTest { loaded shouldBe true }
        val shown = mutableListOf<SettingsState>()

        // when
        runComposeTest(present = { viewModel.uiState().also { shown += it } }) {
            // then
            loaded shouldBe true
        }
        shown.map { it.lockApp to it.showNotifications }.distinct() shouldBe listOf(true to false)
    }

    @Test
    fun `shown again, Settings has the backups and the payments from notifications from its first frame`() {
        // given
        val weekly = WeeklyBackup("content://folder", folderName = "Backups", savedAt = Now, files = emptyList())
        weeklyBackup.value = weekly
        lastBackupAt.value = Now
        addsPayments.value = true
        viewModel.runTest { weeklyBackup shouldBe weekly }
        val shown = mutableListOf<SettingsState>()

        // when
        runComposeTest(present = { viewModel.uiState().also { shown += it } }) {
            // then
            loaded shouldBe true
        }
        shown.map { Triple(it.weeklyBackup, it.lastBackupAt, it.paymentsFromNotifications) }.distinct() shouldBe
            listOf(Triple(weekly, Now, PaymentsFromNotifications.On))
    }

    @Test
    fun `Settings follows what's stored while it shows, as a restored backup changes it`() {
        // when
        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                lock.value = true
                reminder.value = false
                transfers.value = true
                monthStart.value = 15
                themeState.switchTheme(Theme.DARK)
            },
        ) {
            // then
            lockApp shouldBe true
            showNotifications shouldBe false
            treatTransfersAsIncomeExpense shouldBe true
            startDateOfMonth shouldBe 15
            currentTheme shouldBe Theme.DARK
        }
    }

    @Test
    fun `hiding the amounts saves it, and the switch follows`() {
        // when
        viewModel.runTest(events = listOf(SettingsEvent.SetHideAmounts(true))) {
            // then
            hideAmounts shouldBe true
        }
        coVerify(exactly = 1) { appPreferences.setHideAmounts(true) }
    }

    @Test
    fun `the switch follows amounts hidden or shown elsewhere, as by Home's eye`() {
        // given
        val shown = mutableListOf<Boolean>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { shown += it.hideAmounts } },
            actions = {
                hidden.value = true
                hidden.value = false
            },
        ) {
            // then
            hideAmounts shouldBe false
        }
        shown.distinctRuns() shouldBe listOf(false, true, false)
    }

    @Test
    fun `with amounts hidden, the switch is on from the first frame`() {
        // given: as the app starts, the root view model hides them
        hidden.value = true
        AmountPrivacy.hidden = true
        val shown = mutableListOf<Boolean>()

        // when
        runComposeTest(present = { viewModel.uiState().also { shown += it.hideAmounts } }) {
            // then
            hideAmounts shouldBe true
        }
        shown.distinct() shouldBe listOf(true)
    }

    @Test
    fun `choosing which amounts to hide saves them at once, and Settings follows`() {
        // given
        val balances = setOf(AmountGroup.BALANCES)

        // when
        viewModel.runTest(events = listOf(SettingsEvent.SetAmountsToHide(balances))) {
            // then
            amountsToHide shouldBe balances
            hideAmounts shouldBe false
        }
        coVerify(exactly = 1) { appPreferences.setAmountsToHide(balances) }
        coVerify(exactly = 0) { appPreferences.setHideAmounts(any()) }
    }

    @Test
    fun `with some amounts to hide, Settings says which from the first frame`() {
        // given: as the app starts, the root view model sets them
        val spending = setOf(AmountGroup.SPENDING)
        toHide.value = spending
        AmountPrivacy.groups = spending
        val shown = mutableListOf<Set<AmountGroup>>()

        // when
        runComposeTest(present = { viewModel.uiState().also { shown += it.amountsToHide } }) {
            // then
            amountsToHide shouldBe spending
        }
        shown.distinct() shouldBe listOf(spending)
    }

    @Test
    fun `choosing a theme saves it`() {
        // when
        viewModel.onEvent(SettingsEvent.SetTheme(Theme.DARK))

        // then
        coVerify { appPreferences.setTheme(Theme.DARK) }
    }

    @Test
    fun `choosing a number format saves it`() {
        viewModel.onEvent(SettingsEvent.SetNumberFormat(NumberDisplayFormat.COMMA))

        coVerify { appPreferences.setNumberFormat(NumberDisplayFormat.COMMA) }
    }

    @Test
    fun `Settings shows the number format the app writes with`() {
        // given: as the app starts, and as it changes, the root view model sets it
        AppNumberFormat.chosen = NumberDisplayFormat.POINT

        // then
        viewModel.runTest { numberFormat shouldBe NumberDisplayFormat.POINT }
    }

    @Test
    fun `with every flag off, only the total above the accounts is on, as its flag hides it`() {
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
        viewModel.onEvent(SettingsEvent.SetColorPalette(ColorPalette.PINK))

        coVerify { appPreferences.setColorPalette(ColorPalette.PINK) }
        coVerify { appPreferences.setMinimalColors(false) }
    }

    @Test
    fun `choosing minimal colors saves it`() {
        viewModel.onEvent(SettingsEvent.SetMinimalColors)

        coVerify { appPreferences.setMinimalColors(true) }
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
    fun `rates that can't be downloaded for the new currency are reported`() {
        coEvery { syncExchangeRates.sync(Usd) } returns "No connection".left()

        viewModel.onEvent(SettingsEvent.SetCurrency("USD"))

        coVerify { toaster.show(R.string.msg_exchange_rates_not_downloaded) }
    }

    @Test
    fun `amounts with no rate to convert them at are reported with both currencies, and nothing else is`() {
        // given
        coEvery { baseCurrencyAmounts.changeBaseCurrency(Usd) } returns MissingRate(from = AssetCode.EUR, to = Usd)

        // when
        viewModel.onEvent(SettingsEvent.SetCurrency("USD"))

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_amounts_not_converted, "EUR", "USD") }
        coVerify(exactly = 1) { syncExchangeRates.sync(Usd) }

        // when the new currency's rates can't be downloaded either
        coEvery { syncExchangeRates.sync(Usd) } returns "No connection".left()
        viewModel.onEvent(SettingsEvent.SetCurrency("USD"))

        // then
        coVerify(exactly = 2) { toaster.show(R.string.msg_amounts_not_converted, "EUR", "USD") }
        coVerify(exactly = 0) { toaster.show(R.string.msg_exchange_rates_not_downloaded) }
    }

    @Test
    fun `a CSV export that can't write its file says so, and shares nothing`() {
        val file = mockk<Uri>()
        val rootScreen = pickingFile(file)
        coEvery { exportCsvUseCase.exportToFile(file, any()) } returns IOException().left()

        viewModel.onEvent(SettingsEvent.ExportToCsv(rootScreen))

        coVerify { toaster.show(R.string.msg_export_failed) }
        verify(exactly = 0) { rootScreen.shareFile(any(), any()) }
    }

    @Test
    fun `a backup made by hand is the last one, and can be shared`() {
        // given
        val file = mockk<Uri>()
        val rootScreen = pickingFile(file)

        // when
        viewModel.onEvent(SettingsEvent.BackupData(rootScreen))

        // then
        verify { rootScreen.shareFile(file, "application/zip") }
        coVerifyOrder {
            backupDataUseCase.exportToFile(file)
            backupSettings.savedByHand(at = Now)
        }
    }

    @Test
    fun `a backup that can't write its file isn't the last one, and says so`() {
        // given
        val rootScreen = pickingFile(mockk<Uri>())
        coEvery { backupDataUseCase.exportToFile(any()) } throws IOException()

        // when
        viewModel.onEvent(SettingsEvent.BackupData(rootScreen))

        // then
        coVerify { toaster.show(R.string.msg_export_failed) }
        coVerify(exactly = 0) { backupSettings.savedByHand(any()) }
        verify(exactly = 0) { rootScreen.shareFile(any(), any()) }
    }

    @Test
    fun `the weekly backup is turned on to the folder picked`() {
        // given
        val folder = mockk<Uri>()
        coEvery { weeklyBackupUseCase.turnOn(folder) } returns true

        // when
        viewModel.onEvent(SettingsEvent.SetWeeklyBackup(on = true, rootScreen = pickingFolder(folder)))

        // then
        coVerify(exactly = 1) { weeklyBackupUseCase.turnOn(folder) }
        coVerify(exactly = 0) { toaster.show(any<Int>()) }
    }

    @Test
    fun `without a folder picked, the weekly backup stays off`() {
        // when: the folder's page is closed
        viewModel.onEvent(SettingsEvent.SetWeeklyBackup(on = true, rootScreen = mockk(relaxed = true)))

        // then
        coVerify(exactly = 0) { weeklyBackupUseCase.turnOn(any()) }
    }

    @Test
    fun `a folder that doesn't take the backup says so`() {
        // given
        coEvery { weeklyBackupUseCase.turnOn(any()) } returns false

        // when
        viewModel.onEvent(SettingsEvent.SetWeeklyBackup(on = true, rootScreen = pickingFolder(mockk())))

        // then
        coVerify { toaster.show(R.string.msg_weekly_backup_not_saved) }
    }

    @Test
    fun `turning the weekly backup off asks for no folder`() {
        // given
        val rootScreen = mockk<RootScreen>(relaxed = true)

        // when
        viewModel.onEvent(SettingsEvent.SetWeeklyBackup(on = false, rootScreen = rootScreen))

        // then
        coVerify { weeklyBackupUseCase.turnOff() }
        verify(exactly = 0) { rootScreen.openFolder(any()) }
    }

    @Test
    fun `Settings shows the weekly backup's folder and when the last backup was saved`() {
        // given
        val weekly = WeeklyBackup("content://folder", folderName = "Backups", savedAt = Now, files = emptyList())
        weeklyBackup.value = weekly
        lastBackupAt.value = Now

        // then
        viewModel.runTest {
            this.weeklyBackup shouldBe weekly
            this.lastBackupAt shouldBe Now
        }
    }

    private fun pickingFile(file: Uri) = mockk<RootScreen>(relaxed = true) {
        every { createNewFile(any(), any()) } answers { secondArg<(Uri) -> Unit>().invoke(file) }
    }

    private fun pickingFolder(folder: Uri) = mockk<RootScreen>(relaxed = true) {
        every { openFolder(any()) } answers { firstArg<(Uri) -> Unit>().invoke(folder) }
    }

    // Each value once for as long as it stayed.
    private fun List<Boolean>.distinctRuns() = filterIndexed { index, value -> index == 0 || value != this[index - 1] }

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")

        val Now: Instant = Instant.parse("2026-12-20T12:00:00Z")
    }
}

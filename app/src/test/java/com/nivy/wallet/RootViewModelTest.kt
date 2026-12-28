package com.nivy.wallet

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.biometric.AuthenticationResult
import androidx.biometric.BiometricPrompt
import com.nivy.base.Toaster
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.ColorStrength
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.preferences.AppPreferences
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.glass.AppGlass
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.domain.features.Features
import com.nivy.domain.notification.KeptNotifications
import com.nivy.domain.notification.PaymentReader
import com.nivy.domain.usecase.backup.WeeklyBackupUseCase
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.OnboardingScreen
import com.nivy.navigation.SettingsScreen
import com.nivy.ui.R
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.AppNumberFormat
import com.nivy.wallet.utils.amountToDoubleOrNull
import com.nivy.wallet.utils.formatGrouped
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.coroutines.CoroutineContext

@OptIn(ExperimentalCoroutinesApi::class)
class RootViewModelTest {

    // Unconfined: a launched coroutine starts at once, before the code that launched it goes on,
    // as one on Dispatchers.IO can. Delays still run on the test's virtual clock.
    private val dispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatchersProvider {
        override val main: CoroutineContext = dispatcher
        override val io: CoroutineContext = dispatcher
        override val default: CoroutineContext = dispatcher
    }

    private val themeSetting = MutableStateFlow(Theme.LIGHT)
    private val appLockSetting = MutableStateFlow(true)
    private val lockDelaySetting = MutableStateFlow(AppLockDelay.ONE_MINUTE)
    private val paletteSetting = MutableStateFlow(ColorPalette.NIVY)
    private val minimalSetting = MutableStateFlow(false)
    private val strengthSetting = MutableStateFlow(ColorStrength.SOFT)
    private val barStyleSetting = MutableStateFlow(BottomBarStyle.PILL)
    private val glassSetting = MutableStateFlow(0)
    private val hideAmountsSetting = MutableStateFlow(false)
    private val amountsToHideSetting = MutableStateFlow(AmountGroup.All)
    private val numberFormatSetting = MutableStateFlow(NumberDisplayFormat.PHONE)
    private val appPreferences = mockk<AppPreferences>(relaxed = true) {
        every { theme } returns themeSetting
        every { appLockEnabled } returns appLockSetting
        every { appLockDelay } returns lockDelaySetting
        every { dateFormat } returns emptyFlow()
        every { cornerRadius } returns emptyFlow()
        every { minimalColors } returns minimalSetting
        every { colorPalette } returns paletteSetting
        every { colorStrength } returns strengthSetting
        every { bottomBarStyle } returns barStyleSetting
        every { glass } returns glassSetting
        every { hideAmounts } returns hideAmountsSetting
        every { amountsToHide } returns amountsToHideSetting
        every { numberFormat } returns numberFormatSetting
        coEvery { isAppLockEnabled() } answers { appLockSetting.value }
        coEvery { isOnboardingCompleted() } returns true
        coEvery { settings() } returns null
        coEvery { startDayOfMonth() } returns 1
    }
    private val themeState = ThemeState()
    private val nav = Navigation()
    private val weeklyBackupUseCase = mockk<WeeklyBackupUseCase>(relaxUnitFun = true)
    private val paymentReader = mockk<PaymentReader>(relaxUnitFun = true)
    private val keptNotifications = mockk<KeptNotifications>(relaxUnitFun = true)
    private val toaster = mockk<Toaster>(relaxed = true)

    private var now = 0L
    private val clock = mockk<ElapsedClock> { every { millis() } answers { now } }

    // A launch from the launcher: its extras hold no transaction type to add.
    private val intent = mockk<Intent>(relaxed = true)

    // A launch to add an expense: a widget's, a shortcut's or another app's.
    private val addExpense = mockk<Intent>(relaxed = true) {
        every { getStringExtra(RootViewModel.EXTRA_ADD_TRANSACTION_TYPE) } returns "EXPENSE"
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        ColorMode.palette = ColorPalette.NIVY
        ColorMode.minimal = false
        ColorMode.strength = ColorStrength.SOFT
        AppBottomBar.style = BottomBarStyle.PILL
        AppGlass.level = 0f
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    private fun viewModel() = RootViewModel(
        periodState = mockk(relaxed = true),
        themeState = themeState,
        nav = nav,
        appPreferences = appPreferences,
        transactionReminderScheduler = mockk(relaxed = true),
        weeklyBackupUseCase = weeklyBackupUseCase,
        paymentReader = paymentReader,
        keptNotifications = keptNotifications,
        toaster = toaster,
        migrationsManager = mockk(relaxed = true),
        dateFormatState = mockk(relaxed = true),
        features = mockk<Features> { every { allFeatures } returns emptyList() },
        dispatchers = dispatchers,
        clock = clock,
        fileSystem = mockk(),
        appContext = mockk<Context>(relaxed = true),
    )

    private fun startedViewModel() = viewModel().also { it.start(systemDarkMode = false, intent = intent) }

    /**
     * The app off the screen for [seconds], then back. Nothing of it runs meanwhile, as Android
     * freezes the apps it moves to the background: only the clock moves.
     */
    private fun RootViewModel.away(seconds: Int) {
        onAppHidden()
        now += seconds * 1_000L
        onAppShown()
    }

    @Test
    fun `the theme follows the settings, as one is chosen or a backup brings its own`() = runTest(dispatcher) {
        // given
        startedViewModel()

        // when
        themeSetting.value = Theme.DARK

        // then
        themeState.theme shouldBe Theme.DARK
    }

    @Test
    fun `the app's own colors follow the palette chosen in the settings`() = runTest(dispatcher) {
        // given
        startedViewModel()

        // when
        paletteSetting.value = ColorPalette.PINK

        // then
        ColorMode.palette shouldBe ColorPalette.PINK
    }

    @Test
    fun `items' colors are as strong as chosen in the settings`() = runTest(dispatcher) {
        // given
        startedViewModel()

        // when
        strengthSetting.value = ColorStrength.STRONG

        // then
        ColorMode.strength shouldBe ColorStrength.STRONG
    }

    @Test
    fun `the bottom bar is pill-shaped or classic, as chosen in the settings`() = runTest(dispatcher) {
        // given
        startedViewModel()

        // when
        barStyleSetting.value = BottomBarStyle.CLASSIC

        // then
        AppBottomBar.style shouldBe BottomBarStyle.CLASSIC
    }

    @Test
    fun `amounts are hidden and shown as the setting changes`() = runTest(dispatcher) {
        // given
        startedViewModel()
        AmountPrivacy.hidden shouldBe false

        // when
        hideAmountsSetting.value = true

        // then
        AmountPrivacy.hidden shouldBe true

        // when
        hideAmountsSetting.value = false

        // then
        AmountPrivacy.hidden shouldBe false
    }

    @Test
    fun `which amounts are hidden follows the setting as it changes`() = runTest(dispatcher) {
        // given
        startedViewModel()
        AmountPrivacy.groups shouldBe AmountGroup.All

        // when
        amountsToHideSetting.value = setOf(AmountGroup.BALANCES)

        // then
        AmountPrivacy.groups shouldBe setOf(AmountGroup.BALANCES)
        AmountPrivacy.hidden shouldBe false

        // when
        amountsToHideSetting.value = setOf(AmountGroup.INCOME, AmountGroup.SPENDING)

        // then
        AmountPrivacy.groups shouldBe setOf(AmountGroup.INCOME, AmountGroup.SPENDING)
    }

    @Test
    fun `numbers are written and read as chosen in the settings, as it changes`() = runTest(dispatcher) {
        // given
        startedViewModel()
        AppNumberFormat.chosen shouldBe NumberDisplayFormat.PHONE

        // when
        numberFormatSetting.value = NumberDisplayFormat.COMMA

        // then
        1_234.56.formatGrouped(2) shouldBe "1.234,56"
        "1.234,56".amountToDoubleOrNull() shouldBe 1_234.56

        // when
        numberFormatSetting.value = NumberDisplayFormat.POINT

        // then
        1_234.56.formatGrouped(2) shouldBe "1,234.56"
        "1,234.56".amountToDoubleOrNull() shouldBe 1_234.56
    }

    @Test
    fun `the first screen waits until the app knows its colors`() = runTest(dispatcher) {
        // given: a phone in minimal colors, Pink before them, that takes a while to read its settings
        every { appPreferences.colorPalette } returns flow {
            delay(1_000)
            emit(ColorPalette.PINK)
        }
        every { appPreferences.minimalColors } returns flow {
            delay(1_000)
            emit(true)
        }

        // when
        startedViewModel()
        advanceTimeBy(1_001)

        // then
        nav.currentScreen shouldBe null

        // when
        advanceTimeBy(1_000)

        // then
        nav.currentScreen shouldBe MainScreen
        ColorMode.palette shouldBe ColorPalette.PINK
        ColorMode.minimal shouldBe true
    }

    @Test
    fun `the first screen waits until the app knows whether to hide its amounts`() = runTest(dispatcher) {
        // given: a phone that hides them, and takes a while to read its settings
        every { appPreferences.hideAmounts } returns flow {
            delay(1_000)
            emit(true)
        }

        // when
        startedViewModel()

        // then
        nav.currentScreen shouldBe null

        // when
        advanceTimeBy(1_001)

        // then
        nav.currentScreen shouldBe MainScreen
        AmountPrivacy.hidden shouldBe true
    }

    @Test
    fun `the first screen waits until the app knows which amounts to hide`() = runTest(dispatcher) {
        // given: a phone that hides its balances alone, and takes a while to read that
        hideAmountsSetting.value = true
        every { appPreferences.amountsToHide } returns flow {
            delay(1_000)
            emit(setOf(AmountGroup.BALANCES))
        }

        // when
        startedViewModel()

        // then
        nav.currentScreen shouldBe null

        // when
        advanceTimeBy(1_001)

        // then
        nav.currentScreen shouldBe MainScreen
        AmountPrivacy.hidden shouldBe true
        AmountPrivacy.groups shouldBe setOf(AmountGroup.BALANCES)
    }

    @Test
    fun `the first screen waits until the app knows how to read a number typed on it`() = runTest(dispatcher) {
        // given: a phone with the decimal comma chosen, that takes a while to read its settings
        every { appPreferences.numberFormat } returns flow {
            delay(1_000)
            emit(NumberDisplayFormat.COMMA)
        }

        // when
        startedViewModel()

        // then
        nav.currentScreen shouldBe null

        // when
        advanceTimeBy(1_001)

        // then
        nav.currentScreen shouldBe MainScreen
        AppNumberFormat.chosen shouldBe NumberDisplayFormat.COMMA
    }

    @Test
    fun `starting the app keeps the weekly backup scheduled`() = runTest(dispatcher) {
        // when
        startedViewModel()

        // then
        coVerify(exactly = 1) { weeklyBackupUseCase.keepScheduled() }
    }

    @Test
    fun `while Nivy is open, the part that reads payments is told of the apps a backup brings`() =
        runTest(dispatcher) {
            // when
            startedViewModel()

            // then
            coVerify(exactly = 1) { paymentReader.tellOfChanges() }
        }

    @Test
    fun `starting the app deletes what was read from notifications over 30 days ago`() = runTest(dispatcher) {
        // when
        startedViewModel()

        // then
        coVerify(exactly = 1) { keptNotifications.deleteOld() }
    }

    @Test
    fun `a folder picked goes to what asked for it`() = runTest(dispatcher) {
        // given
        val folder = mockk<Uri>()
        val picked = mutableListOf<Uri>()
        val viewModel = startedViewModel()
        viewModel.awaitFile { picked += it }

        // when
        viewModel.folderPicked(folder)

        // then
        picked shouldBe listOf(folder)
        coVerify(exactly = 0) { weeklyBackupUseCase.turnOn(any()) }
    }

    @Test
    fun `a folder picked after Android closed the app still turns the weekly backup on`() = runTest(dispatcher) {
        // given: a view model that didn't ask for it
        val folder = mockk<Uri>()
        coEvery { weeklyBackupUseCase.turnOn(folder) } returns true

        // when
        startedViewModel().folderPicked(folder)

        // then
        coVerify(exactly = 1) { weeklyBackupUseCase.turnOn(folder) }
        coVerify(exactly = 0) { toaster.show(any<Int>()) }
    }

    @Test
    fun `and says so if that folder doesn't take it`() = runTest(dispatcher) {
        // given
        coEvery { weeklyBackupUseCase.turnOn(any()) } returns false

        // when
        startedViewModel().folderPicked(mockk())

        // then
        coVerify { toaster.show(R.string.msg_weekly_backup_not_saved) }
    }

    @Test
    fun `the glass is as clear as chosen in the settings, and off at 0`() = runTest(dispatcher) {
        // given
        startedViewModel()

        // when
        glassSetting.value = 60

        // then
        AppGlass.level shouldBe 0.6f

        // when
        glassSetting.value = 0

        // then
        AppGlass.level shouldBe 0f
    }

    @Test
    fun `until the setting is read, the app counts as locked`() = runTest(dispatcher) {
        // given
        appLockSetting.value = false

        // when
        val viewModel = viewModel()

        // then
        viewModel.isAppLocked() shouldBe true
    }

    @Test
    fun `with the lock on, the app starts locked`() = runTest(dispatcher) {
        // given
        appLockSetting.value = true

        // when
        val viewModel = startedViewModel()

        // then
        viewModel.appLocked.value shouldBe true
        viewModel.isAppLocked() shouldBe true
    }

    @Test
    fun `with the lock off, the app starts unlocked`() = runTest(dispatcher) {
        // given
        appLockSetting.value = false

        // when
        val viewModel = startedViewModel()

        // then
        viewModel.appLocked.value shouldBe false
        viewModel.isAppLocked() shouldBe false
    }

    @Test
    fun `the lock follows the setting while the app runs`() = runTest(dispatcher) {
        // given
        appLockSetting.value = false
        val viewModel = startedViewModel()

        // when
        appLockSetting.value = true
        runCurrent()

        // then
        viewModel.appLockOn.value shouldBe true
    }

    @Test
    fun `a successful authentication unlocks the app`() = runTest(dispatcher) {
        // given
        val viewModel = startedViewModel()

        // when
        viewModel.onUnlockResult(
            AuthenticationResult.Success(
                crypto = null,
                authType = BiometricPrompt.AUTHENTICATION_RESULT_TYPE_BIOMETRIC,
            )
        )

        // then
        viewModel.isAppLocked() shouldBe false
    }

    @Test
    fun `a failed or cancelled authentication keeps the app locked`() = runTest(dispatcher) {
        // given
        val viewModel = startedViewModel()

        // when
        viewModel.onUnlockResult(
            AuthenticationResult.Error(BiometricPrompt.ERROR_USER_CANCELED, "Cancelled")
        )

        // then
        viewModel.isAppLocked() shouldBe true
    }

    @Test
    fun `the unlock prompt is open until it answers`() = runTest(dispatcher) {
        // given
        val viewModel = startedViewModel()
        viewModel.isUnlockPromptOpen() shouldBe false

        // when
        viewModel.onUnlockPromptOpened()

        // then
        viewModel.isUnlockPromptOpen() shouldBe true

        // when
        viewModel.onUnlockResult(
            AuthenticationResult.Error(BiometricPrompt.ERROR_USER_CANCELED, "Cancelled")
        )

        // then
        viewModel.isUnlockPromptOpen() shouldBe false
    }

    @Test
    fun `a minute away locks the app, not a second earlier`() = runTest(dispatcher) {
        // given
        val viewModel = startedViewModel()
        viewModel.unlockApp()

        // when
        viewModel.away(seconds = 59)

        // then
        viewModel.isAppLocked() shouldBe false

        // when
        viewModel.away(seconds = 60)

        // then
        viewModel.isAppLocked() shouldBe true
    }

    @Test
    fun `every time away counts from zero`() = runTest(dispatcher) {
        // given
        val viewModel = startedViewModel()
        viewModel.unlockApp()

        // when
        viewModel.away(seconds = 50)
        viewModel.away(seconds = 50)

        // then
        viewModel.isAppLocked() shouldBe false
    }

    @Test
    fun `after a timed lock, the next time away gets a full minute again`() = runTest(dispatcher) {
        // given
        val viewModel = startedViewModel()
        viewModel.unlockApp()
        viewModel.away(seconds = 60)
        viewModel.unlockApp()

        // when
        viewModel.away(seconds = 59)

        // then
        viewModel.isAppLocked() shouldBe false
    }

    @Test
    fun `set to lock immediately, the app locks as it leaves the screen`() = runTest(dispatcher) {
        // given
        lockDelaySetting.value = AppLockDelay.IMMEDIATELY
        val viewModel = startedViewModel()
        viewModel.unlockApp()

        // when
        viewModel.onAppHidden()

        // then
        viewModel.isAppLocked() shouldBe true
    }

    @Test
    fun `set to five minutes, the app locks after five minutes away, not a second earlier`() = runTest(dispatcher) {
        // given
        lockDelaySetting.value = AppLockDelay.FIVE_MINUTES
        val viewModel = startedViewModel()
        viewModel.unlockApp()

        // when
        viewModel.away(seconds = 299)

        // then
        viewModel.isAppLocked() shouldBe false

        // when
        viewModel.away(seconds = 300)

        // then
        viewModel.isAppLocked() shouldBe true
    }

    @Test
    fun `the delay follows the setting while the app runs`() = runTest(dispatcher) {
        // given
        val viewModel = startedViewModel()
        viewModel.unlockApp()

        // when
        lockDelaySetting.value = AppLockDelay.FIVE_MINUTES
        viewModel.away(seconds = 120)

        // then
        viewModel.isAppLocked() shouldBe false
    }

    @Test
    fun `a moment in a file picker the app opened isn't leaving it, until the app is back`() = runTest(dispatcher) {
        // given
        lockDelaySetting.value = AppLockDelay.IMMEDIATELY
        val viewModel = startedViewModel()
        viewModel.unlockApp()

        // when
        viewModel.awaitFile {}
        viewModel.onAppHidden()

        // then
        viewModel.isAppLocked() shouldBe false

        // when
        viewModel.onAppShown()
        viewModel.onAppHidden()

        // then
        viewModel.isAppLocked() shouldBe true
    }

    @Test
    fun `time away while locked doesn't lock the app again once unlocked`() = runTest(dispatcher) {
        // given: locked, and its unlock shows the phone's PIN screen, which hides the app
        val viewModel = startedViewModel()
        viewModel.onAppHidden()
        now += 120_000

        // when
        viewModel.unlockApp()
        viewModel.onAppShown()

        // then
        viewModel.isAppLocked() shouldBe false
    }

    @Test
    fun `with the lock off, time away doesn't lock the app`() = runTest(dispatcher) {
        // given
        appLockSetting.value = false
        lockDelaySetting.value = AppLockDelay.IMMEDIATELY
        val viewModel = startedViewModel()

        // when
        viewModel.away(seconds = 600)

        // then
        viewModel.isAppLocked() shouldBe false
    }

    @Test
    fun `opened again by its icon or a notification, the open app stays as it was left`() = runTest(dispatcher) {
        // given
        val viewModel = startedViewModel()
        nav.navigateTo(SettingsScreen)

        // when
        viewModel.openAgain(intent)
        runCurrent()

        // then
        nav.currentScreen shouldBe SettingsScreen
    }

    @Test
    fun `the open app asked for an expense to add opens it over the page there`() = runTest(dispatcher) {
        // given
        val viewModel = startedViewModel()
        nav.navigateTo(SettingsScreen)

        // when
        viewModel.openAgain(addExpense)
        runCurrent()

        // then
        nav.currentScreen shouldBe NewExpense

        // when
        nav.back()

        // then
        nav.currentScreen shouldBe SettingsScreen
    }

    @Test
    fun `an expense asked for before Nivy is set up doesn't open`() = runTest(dispatcher) {
        // given
        coEvery { appPreferences.isOnboardingCompleted() } returns false
        val viewModel = startedViewModel()

        // when
        viewModel.openAgain(addExpense)
        runCurrent()

        // then
        nav.currentScreen shouldBe OnboardingScreen
    }

    @Test
    fun `an app closed by Android opens an expense asked for once, as it starts`() = runTest(dispatcher) {
        // given
        val viewModel = viewModel()

        // when: the activity has the intent before its first page is chosen
        viewModel.openAgain(addExpense)
        viewModel.start(systemDarkMode = false, intent = addExpense)
        runCurrent()

        // then
        nav.currentScreen shouldBe NewExpense
        nav.back() shouldBe false
    }

    @Test
    fun `a recreated activity leaves the app unlocked and on its screen`() = runTest(dispatcher) {
        // given
        val viewModel = startedViewModel()
        nav.currentScreen shouldBe MainScreen
        viewModel.unlockApp()
        nav.navigateTo(SettingsScreen)

        // when
        viewModel.start(systemDarkMode = true, intent = intent)

        // then
        viewModel.isAppLocked() shouldBe false
        nav.currentScreen shouldBe SettingsScreen
    }

    private companion object {
        val NewExpense = EditTransactionScreen(initialTransactionId = null, type = TransactionType.EXPENSE)
    }
}

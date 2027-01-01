package com.nivy.wallet

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.nivy.base.Toaster
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.ColorStrength
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.file.FileSystem
import com.nivy.data.preferences.AppPreferences
import com.nivy.domain.features.Features
import com.nivy.navigation.Navigation
import com.nivy.ui.R
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.coroutines.CoroutineContext

/** Android's own page to pick a file, open over the app: what's told once it answers, and the app's lock. */
@OptIn(ExperimentalCoroutinesApi::class)
class FilePickerTest {

    // Unconfined: what's launched starts at once.
    private val dispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatchersProvider {
        override val main: CoroutineContext = dispatcher
        override val io: CoroutineContext = dispatcher
        override val default: CoroutineContext = dispatcher
    }

    private val lockDelaySetting = MutableStateFlow(AppLockDelay.ONE_MINUTE)
    private val appPreferences = mockk<AppPreferences>(relaxed = true) {
        every { appLockEnabled } returns MutableStateFlow(true)
        every { appLockDelay } returns lockDelaySetting
        coEvery { isAppLockEnabled() } returns true
        coEvery { settings() } returns null
        // What the app reads before its first screen, as it is without a setting.
        every { hideAmounts } returns flowOf(false)
        every { amountsToHide } returns flowOf(AmountGroup.All)
        every { numberFormat } returns flowOf(NumberDisplayFormat.Default)
        every { colorPalette } returns flowOf(ColorPalette.NIVY)
        every { minimalColors } returns flowOf(false)
        every { monthStartDay } returns flowOf(1)
        every { dateFormat } returns flowOf(DateDisplayFormat.Default)
        every { cornerRadius } returns flowOf(null)
        every { colorStrength } returns flowOf(ColorStrength.SOFT)
        every { bottomBarStyle } returns flowOf(BottomBarStyle.PILL)
        every { theme } returns emptyFlow()
    }
    private val toaster = mockk<Toaster>(relaxed = true)
    private val fileSystem = mockk<FileSystem>(relaxUnitFun = true)
    private val file = mockk<Uri>()
    private val picked = mutableListOf<Uri>()

    private var now = 0L

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = RootViewModel(
        periodState = mockk(relaxed = true),
        themeState = ThemeState(),
        nav = Navigation(),
        appPreferences = appPreferences,
        transactionReminderScheduler = mockk(relaxed = true),
        weeklyBackupUseCase = mockk(relaxUnitFun = true),
        paymentReader = mockk(relaxUnitFun = true),
        keptNotifications = mockk(relaxUnitFun = true),
        toaster = toaster,
        migrationsManager = mockk(relaxed = true),
        dateFormatState = mockk(relaxed = true),
        features = mockk<Features> { every { allFeatures } returns emptyList() },
        dispatchers = dispatchers,
        clock = mockk<ElapsedClock> { every { millis() } answers { now } },
        fileSystem = fileSystem,
        appContext = mockk<Context>(relaxed = true),
    )

    // The app with its lock on, unlocked.
    private fun unlockedViewModel() = viewModel().also {
        it.start(mockk<Intent>(relaxed = true))
        it.unlockApp()
    }

    // A file asked for, and the picker over the app for [seconds]: Android answers once the app is back.
    private fun RootViewModel.awayPicking(seconds: Int) {
        awaitFile { picked += it }
        onAppHidden()
        now += seconds * 1_000L
        onAppShown()
    }

    @Test
    fun `a file made or chosen goes to what asked for it, and says nothing`() = runTest(dispatcher) {
        // given
        val chosen = mockk<Uri>()
        val viewModel = unlockedViewModel()

        // when
        viewModel.awaitFile { picked += it }
        viewModel.fileCreated(file)
        viewModel.awaitFile { picked += it }
        viewModel.fileOpened(chosen)

        // then
        picked shouldBe listOf(file, chosen)
        coVerify(exactly = 0) { toaster.show(any<Int>()) }
        verify(exactly = 0) { fileSystem.deleteIfEmpty(any()) }
    }

    @Test
    fun `a file made after Android closed the app says it wasn't saved, and doesn't stay behind empty`() =
        runTest(dispatcher) {
            // when: a view model that didn't ask for it
            viewModel().fileCreated(file)

            // then
            coVerify(exactly = 1) { toaster.show(R.string.msg_export_app_closed) }
            verify(exactly = 1) { fileSystem.deleteIfEmpty(file) }
        }

    @Test
    fun `a file chosen after Android closed the app says nothing was imported, and stays`() = runTest(dispatcher) {
        // when: a view model that didn't ask for it
        viewModel().fileOpened(file)

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_import_app_closed) }
        verify(exactly = 0) { fileSystem.deleteIfEmpty(any()) }
    }

    @Test
    fun `a picker a double tap opened twice is answered once, and what's being written stays`() = runTest(dispatcher) {
        // given
        val viewModel = unlockedViewModel()
        repeat(2) { viewModel.awaitFile { picked += it } }

        // when: both pages chose the same file
        repeat(2) { viewModel.fileCreated(file) }
        repeat(2) { viewModel.awaitFile { picked += it } }
        repeat(2) { viewModel.fileOpened(file) }

        // then
        picked shouldBe listOf(file, file)
        coVerify(exactly = 0) { toaster.show(any<Int>()) }
        verify(exactly = 0) { fileSystem.deleteIfEmpty(any()) }
    }

    @Test
    fun `a minute in the picker locks the app, not a second earlier`() = runTest(dispatcher) {
        // given
        val viewModel = unlockedViewModel()

        // when
        viewModel.awayPicking(seconds = 59)

        // then
        viewModel.isAppLocked() shouldBe false

        // when
        viewModel.awayPicking(seconds = 60)

        // then
        viewModel.isAppLocked() shouldBe true
    }

    @Test
    fun `set to lock immediately, the app still gives the picker a minute`() = runTest(dispatcher) {
        // given
        lockDelaySetting.value = AppLockDelay.IMMEDIATELY
        val viewModel = unlockedViewModel()

        // when
        viewModel.awayPicking(seconds = 59)

        // then
        viewModel.isAppLocked() shouldBe false

        // when
        viewModel.awayPicking(seconds = 60)

        // then
        viewModel.isAppLocked() shouldBe true
    }

    @Test
    fun `set to five minutes, the app gives the picker as long`() = runTest(dispatcher) {
        // given
        lockDelaySetting.value = AppLockDelay.FIVE_MINUTES
        val viewModel = unlockedViewModel()

        // when
        viewModel.awayPicking(seconds = 299)

        // then
        viewModel.isAppLocked() shouldBe false

        // when
        viewModel.awayPicking(seconds = 300)

        // then
        viewModel.isAppLocked() shouldBe true
    }

    @Test
    fun `a file picked still goes to what asked for it, though the app is locked by then`() = runTest(dispatcher) {
        // given
        val viewModel = unlockedViewModel()
        viewModel.awayPicking(seconds = 60)

        // when
        viewModel.fileCreated(file)

        // then
        viewModel.isAppLocked() shouldBe true
        picked shouldBe listOf(file)
    }

    @Test
    fun `sharing what was saved while the app is locked waits until it's unlocked`() = runTest(dispatcher) {
        // given
        val viewModel = unlockedViewModel()
        viewModel.awayPicking(seconds = 60)
        var shares = 0

        // when
        viewModel.onceUnlocked { shares++ }

        // then
        shares shouldBe 0

        // when
        viewModel.unlockApp()

        // then
        shares shouldBe 1

        // when: locked and unlocked again
        viewModel.lockApp()
        viewModel.unlockApp()

        // then
        shares shouldBe 1
    }

    @Test
    fun `an unlocked app shares at once`() = runTest(dispatcher) {
        var shares = 0

        unlockedViewModel().onceUnlocked { shares++ }

        shares shouldBe 1
    }
}

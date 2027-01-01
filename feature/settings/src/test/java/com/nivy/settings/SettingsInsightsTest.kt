package com.nivy.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withCompositionLocals
import androidx.lifecycle.viewModelScope
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AppLockDelay
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.backup.BackupSettings
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.OpenRouterDataSource
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.UserWrites
import com.nivy.ui.LocalOutsideChanges
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime

/** Insights' section of Settings: its key, the model it asks, and what the key was charged this month. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsInsightsTest {
    // The key kept, if there is one, and the model asked.
    private val kept = MutableStateFlow<String?>(null)
    private val chosen = MutableStateFlow(InsightsSettings.DefaultModel)
    private val insightsSettings = mockk<InsightsSettings>(relaxUnitFun = true) {
        every { keyAdded } returns kept.map { it != null }
        every { model } returns chosen
        coEvery { key() } answers { kept.value }
        coEvery { saveKey(any()) } answers {
            kept.value = firstArg()
            true
        }
        coEvery { removeKey() } answers { kept.value = null }
    }

    // What each key was charged this month, once OpenRouter says it; null when it can't be reached.
    private val charged = mapOf(
        Key to CompletableDeferred<Double?>(),
        OtherKey to CompletableDeferred<Double?>(),
    )
    private val openRouter = mockk<OpenRouterDataSource> {
        coEvery { spentThisMonth(any()) } coAnswers { charged.getValue(firstArg()).await() }
    }

    // Raised as the app is back on another day.
    private var outsideChanges by mutableIntStateOf(0)

    // What the row said on each frame, from Settings' first.
    private val shown = mutableListOf<InsightsSpent>()

    private val toaster = mockk<Toaster>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)

    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = SettingsViewModel(
            currencyRepository = mockk<CurrencyRepository> {
                coEvery { getBaseCurrency() } returns AssetCode.unsafe("EUR")
            },
            themeState = mockk(relaxed = true),
            deleteAllDataUseCase = mockk(),
            nav = mockk(),
            appPreferences = mockk<AppPreferences>(relaxed = true) {
                every { hideAmounts } returns flowOf(false)
                every { amountsToHide } returns flowOf(AmountGroup.All)
                every { appLockEnabled } returns flowOf(false)
                every { appLockDelay } returns flowOf(AppLockDelay.Default)
                every { dailyReminder } returns flowOf(true)
            },
            backupDataUseCase = mockk(),
            weeklyBackupUseCase = mockk(),
            backupSettings = mockk<BackupSettings> {
                every { weekly } returns flowOf(null)
                every { lastBackupAt } returns flowOf(null)
            },
            startDayOfMonthUseCase = mockk(relaxed = true),
            syncExchangeRatesUseCase = mockk(),
            baseCurrencyAmountsUseCase = mockk(),
            exportCsvUseCase = mockk(),
            timeProvider = FixedTimeProvider(LocalDateTime.of(2026, 12, 20, 12, 0)),
            toaster = toaster,
            dateFormatState = mockk(relaxed = true),
            userWrites = UserWrites(toaster, saveHaptics),
            saveHaptics = saveHaptics,
            features = mockk(relaxed = true),
            insightsSettings = insightsSettings,
            openRouter = openRouter,
            dispatchers = TestDispatchersProvider,
            paymentReader = mockk(relaxed = true),
            phoneSettings = mockk(relaxed = true),
            context = mockk(),
        )
    }

    @After
    fun tearDown() {
        // Every answer still waited for comes, on a main dispatcher, which running the state takes away
        // with it, and is done with before that goes: later, it would fail, or never end. What the view model
        // follows for as long as it lives ends with it.
        Dispatchers.setMain(UnconfinedTestDispatcher())
        charged.values.forEach { it.complete(null) }
        runBlocking { viewModel.viewModelScope.coroutineContext.job.cancelAndJoin() }
        Dispatchers.resetMain()
    }

    @Test
    fun `without a key, Insights shows none added, and the default model`() {
        viewModel.runTest {
            insightsKeyAdded shouldBe false
            insightsModel shouldBe InsightsSettings.DefaultModel
        }
    }

    @Test
    fun `with a key kept, Insights shows it added, and the model chosen`() {
        // given
        kept.value = Key
        chosen.value = "acme/fast-model"

        // then
        viewModel.runTest {
            insightsKeyAdded shouldBe true
            insightsModel shouldBe "acme/fast-model"
        }
    }

    @Test
    fun `a key pasted is kept, and nothing says it failed`() {
        // when
        viewModel.onEvent(SettingsEvent.SaveInsightsKey(Key))

        // then
        coVerify { insightsSettings.saveKey(Key) }
        coVerify(exactly = 0) { toaster.show(any<Int>()) }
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
        viewModel.onEvent(SettingsEvent.SaveInsightsKey(Key))

        // then
        coVerify { toaster.show(R.string.insights_key_not_kept) }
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

    @Test
    fun `without a key, there's nothing to ask OpenRouter, and no row for it`() {
        settings()

        shown.distinct() shouldBe listOf(InsightsSpent.NoKey)
        coVerify(exactly = 0) { openRouter.spentThisMonth(any()) }
    }

    @Test
    fun `with a key kept, what it was charged this month shows once OpenRouter says it`() {
        // given
        kept.value = Key

        // when
        settings {
            rowSays(InsightsSpent.Asked)
            charged.getValue(Key).complete(0.12)
            rowSays(InsightsSpent.Known(0.12))
        }

        // then
        shown.runs() shouldBe listOf(InsightsSpent.NoKey, InsightsSpent.Asked, InsightsSpent.Known(0.12))
        coVerify(exactly = 1) { openRouter.spentThisMonth(any()) }
    }

    @Test
    fun `Settings is loaded without waiting for OpenRouter`() {
        kept.value = Key

        viewModel.runTest {
            loaded shouldBe true
            insightsSpent shouldBe InsightsSpent.Asked
        }
    }

    @Test
    fun `OpenRouter out of reach, the row says so`() {
        // given
        kept.value = Key
        charged.getValue(Key).complete(null)

        // then
        settings { rowSays(InsightsSpent.NotKnown) }
    }

    @Test
    fun `a key added is asked about at once`() {
        // given
        charged.getValue(Key).complete(0.0)

        // then
        settings {
            viewModel.onEvent(SettingsEvent.SaveInsightsKey(Key))
            rowSays(InsightsSpent.Known(0.0))
        }
    }

    @Test
    fun `another key never shows what the one before it was charged`() {
        // given
        kept.value = Key
        charged.getValue(Key).complete(0.12)

        // when
        settings {
            rowSays(InsightsSpent.Known(0.12))
            viewModel.onEvent(SettingsEvent.SaveInsightsKey(OtherKey))
            rowSays(InsightsSpent.Asked)
            charged.getValue(OtherKey).complete(3.4)
            rowSays(InsightsSpent.Known(3.4))
        }

        // then
        shown.runs().takeLast(3) shouldBe
            listOf(InsightsSpent.Known(0.12), InsightsSpent.Asked, InsightsSpent.Known(3.4))
    }

    @Test
    fun `nor when OpenRouter says it only after the other key is kept`() {
        // given
        kept.value = Key

        // when
        settings {
            rowSays(InsightsSpent.Asked)
            viewModel.onEvent(SettingsEvent.SaveInsightsKey(OtherKey))
            charged.getValue(Key).complete(0.12)
            charged.getValue(OtherKey).complete(3.4)
            rowSays(InsightsSpent.Known(3.4))
        }

        // then
        shown.filterIsInstance<InsightsSpent.Known>().distinct() shouldBe listOf(InsightsSpent.Known(3.4))
    }

    @Test
    fun `another key the phone can't keep leaves the one before, with what it was charged`() {
        // given
        kept.value = Key
        charged.getValue(Key).complete(0.12)
        coEvery { insightsSettings.saveKey(any()) } returns false

        // when
        settings {
            rowSays(InsightsSpent.Known(0.12))
            coEvery { openRouter.spentThisMonth(Key) } returns 0.15
            viewModel.onEvent(SettingsEvent.SaveInsightsKey(OtherKey))
            rowSays(InsightsSpent.Known(0.15))
        }

        // then
        coVerify(exactly = 0) { openRouter.spentThisMonth(OtherKey) }
    }

    @Test
    fun `the key removed, its row goes`() {
        // given
        kept.value = Key
        charged.getValue(Key).complete(0.12)

        // then
        settings {
            rowSays(InsightsSpent.Known(0.12))
            viewModel.onEvent(SettingsEvent.RemoveInsightsKey)
            rowSays(InsightsSpent.NoKey)
        }
    }

    @Test
    fun `shown again, Settings asks again, and shows what it was told last until then`() {
        // given
        kept.value = Key
        charged.getValue(Key).complete(0.12)
        settings { rowSays(InsightsSpent.Known(0.12)) }
        shown.clear()
        val anew = CompletableDeferred<Double?>()
        coEvery { openRouter.spentThisMonth(Key) } coAnswers { anew.await() }

        // when
        settings {
            rowSays(InsightsSpent.Known(0.12))
            anew.complete(0.15)
            rowSays(InsightsSpent.Known(0.15))
        }

        // then
        shown.runs() shouldBe listOf(InsightsSpent.NoKey, InsightsSpent.Known(0.12), InsightsSpent.Known(0.15))
    }

    @Test
    fun `left open, Settings asks again as another day starts, or a new month`() {
        // given
        kept.value = Key
        charged.getValue(Key).complete(3.2)

        // when
        settings {
            rowSays(InsightsSpent.Known(3.2))
            coEvery { openRouter.spentThisMonth(Key) } returns 0.0
            outsideChanges++
            rowSays(InsightsSpent.Known(0.0))
        }

        // then
        shown.runs().takeLast(2) shouldBe listOf(InsightsSpent.Known(3.2), InsightsSpent.Known(0.0))
        coVerify(exactly = 2) { openRouter.spentThisMonth(Key) }
    }

    // Settings open for as long as [meanwhile] takes.
    private fun settings(meanwhile: () -> Unit = {}) = runComposeTest(
        present = {
            withCompositionLocals(LocalOutsideChanges provides outsideChanges) { viewModel.uiState() }
                .also { shown += it.insightsSpent }
        },
        actions = meanwhile,
    ) {}

    // What the row says by now.
    private fun rowSays(spent: InsightsSpent) {
        shown.last() shouldBe spent
    }

    // Each value once for as long as it stayed.
    private fun List<InsightsSpent>.runs() =
        filterIndexed { index, spent -> index == 0 || spent != this[index - 1] }

    private companion object {
        const val Key = "sk-or-test"
        const val OtherKey = "sk-or-other"
    }
}

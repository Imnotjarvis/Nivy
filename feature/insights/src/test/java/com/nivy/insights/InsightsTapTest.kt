package com.nivy.insights

import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterDataSource
import com.nivy.data.insights.SavedChat
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.insights.InsightsPayloadUseCase
import com.nivy.navigation.InsightsScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.ui.testing.PageTapTest
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before

/**
 * What a test that taps Insights' page, opened from home, has behind it: its view model, over the totals of
 * [InsightsSample], and what the phone keeps.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class InsightsTapTest : PageTapTest() {
    protected val undoOffers = UndoOffers(mockk(relaxUnitFun = true))
    protected val navigation = Navigation().apply {
        navigateTo(MainScreen)
        navigateTo(InsightsScreen)
    }

    /** The chat the phone keeps, and every one it was told to keep, in turn. */
    protected val kept = MutableStateFlow<SavedChat?>(null)
    protected val saves = mutableListOf<SavedChat>()

    protected val payloadUseCase = mockk<InsightsPayloadUseCase> {
        coEvery { period(any(), any()) } returns InsightsSample.Period
        coEvery { payload(any(), any(), any(), any()) } returns InsightsSample.Payload
    }

    private val settings = mockk<InsightsSettings>(relaxUnitFun = true) {
        every { model } returns MutableStateFlow("acme/fast-model")
        every { chat } returns kept
        coEvery { key() } returns "sk-or-test"
        coEvery { saveChat(any()) } answers {
            saves += firstArg<SavedChat>()
            kept.value = firstArg()
        }
    }
    private val userWrites = UserWrites(mockk(relaxed = true), SaveHaptics())
    private val keptChat = KeptChat(settings, undoOffers, userWrites, CoroutineScope(Dispatchers.Unconfined))

    @Before
    fun setMain() {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun resetMain() {
        Dispatchers.resetMain()
    }

    /** The page's view model, each question of which OpenRouter answers with what [answer] gives then. */
    protected fun viewModelWith(answer: () -> Flow<OpenRouterAnswer>) = InsightsViewModel(
        payloadUseCase = payloadUseCase,
        settings = settings,
        kept = keptChat,
        openRouter = mockk<OpenRouterDataSource> { every { ask(any(), any(), any()) } answers { answer() } },
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        appPreferences = mockk<AppPreferences> { coEvery { startDayOfMonth() } returns 1 },
        timeProvider = Time,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
        lent = lentBy(),
    )

    protected companion object {
        const val Hint = "Ask, or send for an overview"
        val Time = FixedTimeProvider(InsightsSample.Now)
    }
}

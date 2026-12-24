package com.nivy.insights

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterDataSource
import com.nivy.data.insights.OpenRouterEnd
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.domain.usecase.insights.InsightsPayloadUseCase
import com.nivy.insights.answer.replyWith
import com.nivy.insights.scene.replyAt
import com.nivy.navigation.FigureScreen
import com.nivy.navigation.InsightsScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** What the page reads once something on it is tapped, or a question typed and sent, with the view model behind it. */
@OptIn(ExperimentalCoroutinesApi::class)
class AskingTapTest : PageTapTest() {
    private val undoOffers = UndoOffers(mockk(relaxUnitFun = true))
    private val navigation = Navigation().apply {
        navigateTo(MainScreen)
        navigateTo(InsightsScreen)
    }

    // Whose view models a page opened has its own beside: nothing here asks for any.
    private val activity = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    @Before
    fun setMain() {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun resetMain() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a question sent leaves its box empty, and is in a bubble over the wait`() {
        // when
        asking(still())

        // then
        words shouldContain Hint
        words shouldContain InsightsSample.Question
        words shouldContain "Waiting for fast-model"
    }

    @Test
    fun `a question that gets no answer is back in its box, to try again`() {
        // when
        asking(flowOf(OpenRouterAnswer(content = "", ended = OpenRouterEnd.TimedOut)))

        // then
        words shouldContain "No answer in time"
        words shouldContain "Try again"
        words shouldNotContain Hint
    }

    @Test
    fun `a suggestion tapped is in the box, to send or to change, and nothing is sent yet`() {
        // when
        onPage(still(), tap("Where does my money go?"))

        // then
        words shouldContainAll listOf("Ask about your money", "Where does my money go?")
        words shouldNotContain Hint
        words shouldNotContain "Waiting for fast-model"
    }

    @Test
    fun `the question mark at the top says what's sent`() {
        // when
        onPage(still(), tapNamed("What's sent"))

        // then
        words shouldContain "No titles, notes or tags, and no account or loan names"
    }

    @Test
    fun `the period in the box opens the choice of another`() {
        // when
        onPage(still(), tap("Last 12 months"))

        // then
        words shouldContain "Choose month"
    }

    @Test
    fun `the x beside the period goes back to this month`() {
        // when
        onPage(still(), tapNamed("This month"))

        // then
        words shouldContain "December"
        words shouldNotContain "Last 12 months"
    }

    @Test
    fun `an answer that came can be asked further about, or cleared for the page to start anew`() {
        // when
        asking(answered())

        // then
        words shouldContainAll listOf(InsightsSample.Question, "Clear", "Ask a follow-up")

        // when
        onPage(answered(), type(InsightsSample.Question, field = 0), tapNamed("Get insights"), tap("Clear"))

        // then
        words shouldContainAll listOf(Hint, "Ask about your money")
        words shouldNotContain "Clear"
        undoOffers.current.value?.done shouldBe Undoable.ClearedChat
    }

    @Test
    fun `a chat back after its Clear is as it was, with nothing to wait for`() {
        // when
        onPage(
            answered(),
            type(InsightsSample.Question, field = 0),
            tapNamed("Get insights"),
            tap("Clear"),
            { CoroutineScope(Dispatchers.Unconfined).launch { undoOffers.accept(undoOffers.current.value!!) } },
        )

        // then
        words shouldContainAll listOf(InsightsSample.Question, "Clear", "Ask a follow-up")
    }

    @Test
    fun `a link in an answer opens the transactions behind it`() {
        // given: the sample chat's first answer
        val reply = OpenRouterAnswer(replyAt("chat/1-where-it-went"), OpenRouterEnd.Done)

        // when
        onPage(
            flowOf(reply),
            type("Where did November's money go?", field = 0),
            tapNamed("Get insights"),
            tap("November's shopping"),
        )

        // then
        val opened = navigation.currentScreen.shouldBeInstanceOf<FigureScreen>()
        opened.title shouldBe "Shopping"
        opened.period shouldBe "November"
    }

    // OpenRouter answers whole.
    private fun answered(): Flow<OpenRouterAnswer> =
        flowOf(OpenRouterAnswer(replyWith(), OpenRouterEnd.Done))

    // Types the sample's question and sends it, for OpenRouter to answer with [answer].
    private fun asking(answer: Flow<OpenRouterAnswer>) =
        onPage(answer, type(InsightsSample.Question, field = 0), tapNamed("Get insights"))

    // OpenRouter is still at its answer, nothing written yet.
    private fun still(): Flow<OpenRouterAnswer> = flow {
        emit(OpenRouterAnswer(content = "", ended = null))
        awaitCancellation()
    }

    // Does [steps] in turn on the page, for OpenRouter to answer with [answer] what they send.
    private fun onPage(answer: Flow<OpenRouterAnswer>, vararg steps: () -> Unit) {
        val settings = mockk<InsightsSettings>(relaxUnitFun = true) {
            every { model } returns flowOf("acme/fast-model")
            every { chat } returns flowOf(null)
            coEvery { key() } returns "sk-or-test"
        }
        val viewModel = InsightsViewModel(
            payloadUseCase = mockk<InsightsPayloadUseCase> {
                coEvery { period(any(), any()) } returns InsightsSample.Period
                coEvery { payload(any(), any(), any(), any()) } returns InsightsSample.Payload
            },
            settings = settings,
            kept = KeptChat(settings, undoOffers, CoroutineScope(Dispatchers.Unconfined)),
            openRouter = mockk<OpenRouterDataSource> { every { ask(any(), any(), any()) } returns answer },
            currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
            appPreferences = mockk<AppPreferences> { coEvery { startDayOfMonth() } returns 1 },
            timeProvider = Time,
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
            lent = lentBy(),
        )
        viewModel.start()
        tapThrough(*steps) {
            NivyPreview(timeProvider = Time) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides activity) {
                    NavigationRoot(navigation) { screen ->
                        BoxWithConstraints {
                            if (screen == InsightsScreen) {
                                InsightsUi(viewModel.uiState(), viewModel.lent, onEvent = viewModel::onEvent)
                            }
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val Hint = "Ask, or send for an overview"
        val Time = FixedTimeProvider(InsightsSample.Now)
    }
}

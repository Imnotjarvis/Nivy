package com.nivy.insights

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
import com.nivy.domain.usecase.insights.InsightsPayloadUseCase
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** What the page reads once something on it is tapped, or a question typed and sent, with the view model behind it. */
@OptIn(ExperimentalCoroutinesApi::class)
class AskingTapTest : PageTapTest() {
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
        val viewModel = InsightsViewModel(
            payloadUseCase = mockk<InsightsPayloadUseCase> {
                coEvery { period(any(), any()) } returns InsightsSample.Period
                coEvery { payload(any(), any(), any(), any()) } returns InsightsSample.Payload
            },
            settings = mockk<InsightsSettings> {
                every { model } returns flowOf("acme/fast-model")
                every { lastAnswer } returns flowOf(null)
                coEvery { key() } returns "sk-or-test"
            },
            openRouter = mockk<OpenRouterDataSource> {
                every { ask(any(), any(), any(), any(), any()) } returns answer
            },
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
                InsightsUi(state = viewModel.uiState(), lent = viewModel.lent, onEvent = viewModel::onEvent)
            }
        }
    }

    private companion object {
        const val Hint = "Ask, or send for an overview"
        val Time = FixedTimeProvider(InsightsSample.Now)
    }
}

package com.nivy.insights

import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.insights.AnswerRole
import com.nivy.data.insights.AskedChat
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterDataSource
import com.nivy.data.insights.OpenRouterEnd
import com.nivy.data.insights.SavedChat
import com.nivy.data.insights.SavedTurn
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.insights.InsightsPayloadUseCase
import com.nivy.insights.answer.replyOf
import com.nivy.insights.answer.sentence
import com.nivy.ui.testing.runComposeTest
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Before
import java.util.Locale

/**
 * What a test of Insights' view model has behind the page: the totals of [InsightsSample], what the phone keeps,
 * an OpenRouter that answers what the test says, and the clock of what goes on once the page is left.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class InsightsPageTest {
    protected val time = FixedTimeProvider(InsightsSample.Now)

    /** The chat the phone keeps, and every one it was told to keep, in turn. */
    protected val kept = MutableStateFlow<SavedChat?>(null)
    protected val saves = mutableListOf<SavedChat>()

    /** What OpenRouter was asked, each try by itself, and what it answers those still to come with, in turn. */
    protected val asked = mutableListOf<AskedChat>()
    private val answers = ArrayDeque<Flow<OpenRouterAnswer>>()

    protected val payloadUseCase = mockk<InsightsPayloadUseCase> {
        coEvery { period(any(), any()) } returns InsightsSample.Period
        coEvery { payload(any(), any(), any(), any()) } returns InsightsSample.Payload
    }
    protected val settings = mockk<InsightsSettings> {
        every { model } returns flowOf(Model)
        every { chat } returns kept
        coEvery { key() } returns Key
        coEvery { saveChat(any()) } answers {
            saves += firstArg<SavedChat>()
            kept.value = firstArg()
        }
        coEvery { clearChat() } answers { kept.value = null }
    }
    protected val openRouter = mockk<OpenRouterDataSource> {
        every { ask(Key, Model, any()) } answers {
            val chat = thirdArg<AskedChat>()
            flow {
                asked += chat
                emitAll(answers.removeFirstOrNull() ?: flowOf(done(Reply)))
            }
        }
    }
    protected val undoOffers = UndoOffers(mockk(relaxUnitFun = true))

    // What outlives the page goes by a clock the test moves.
    private val clock = TestCoroutineScheduler()
    private val userWrites = UserWrites(mockk(relaxed = true), SaveHaptics())
    private val keptChat = KeptChat(settings, undoOffers, userWrites, CoroutineScope(UnconfinedTestDispatcher(clock)))

    protected val viewModel = viewModelWith(lentBy())

    protected fun viewModelWith(lent: LentPanels) = InsightsViewModel(
        payloadUseCase = payloadUseCase,
        settings = settings,
        kept = keptChat,
        openRouter = openRouter,
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        appPreferences = mockk<AppPreferences> { coEvery { startDayOfMonth() } returns 1 },
        timeProvider = time,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
        lent = lent,
    )

    @Before
    fun setUp() {
        // Amounts and shares as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    /** Goes on by so many [millis], for what's kept a little later. */
    protected fun later(millis: Long) = clock.advanceTimeBy(millis)

    /** The state [on] a page once it has started, the [events] have come and [then] has run. */
    protected fun test(
        vararg events: InsightsEvent,
        on: InsightsViewModel = viewModel,
        then: () -> Unit = {},
        verify: InsightsState.() -> Unit,
    ) = runComposeTest(
        present = { on.uiState() },
        actions = {
            on.start()
            events.forEach(on::onEvent)
            then()
        },
        verify = verify,
    )

    /** The message that the chat was cleared has its Undo tapped. */
    protected fun undo() {
        val offer = checkNotNull(undoOffers.current.value)
        CoroutineScope(Dispatchers.Unconfined).launch { undoOffers.accept(offer) }
    }

    /** A [question] typed, and sent. */
    protected fun ask(question: String) =
        arrayOf(InsightsEvent.ChangeQuestion(question), InsightsEvent.GetInsights("Last 12 months"))

    /** OpenRouter answers the next try with each of [soFar] in turn. */
    protected fun answers(vararg soFar: OpenRouterAnswer) = answers(flowOf(*soFar))

    /** OpenRouter answers the next try as [answer] comes. */
    protected fun answers(answer: Flow<OpenRouterAnswer>) {
        answers += answer
    }

    /** OpenRouter is still at its answer to the next try, [written] so far. */
    protected fun still(written: String = "") = answers(
        flow {
            emit(OpenRouterAnswer(written, ended = null))
            awaitCancellation()
        },
    )

    /** What the page has of the last question's answer. */
    protected val InsightsState.last: InsightsShows.Answer get() = shows.shouldBeInstanceOf<InsightsShows.Answer>()

    protected companion object {
        const val Key = "sk-or-test"
        const val Model = "acme/fast-model"

        /** A reply as a model writes it, and its sentences as the page shows them. */
        val Reply = replyOf(
            listOf(
                sentence("Spending was highest in {2026-11}, at {spending.2026-11}", AnswerRole.Answer),
                sentence("Rent was {c.1.avg} a month"),
            ),
        )
        const val RentWas = "Rent was 750.00\u00A0EUR a month"
        val Said = listOf("Spending was highest in November, at 2,042.66\u00A0EUR", RentWas)

        /** All of a [reply], as it ends, for what it [cost]. */
        fun done(reply: String, cost: Double? = null) = OpenRouterAnswer(reply, OpenRouterEnd.Done, cost)

        /** The question a test asks, with nothing answered yet. */
        val Asked = SavedTurn(
            question = "Where did it go?",
            period = "Last 12 months",
            askedAt = InsightsSample.asked(question = null).askedAt,
            model = Model,
        )
    }
}

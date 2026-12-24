package com.nivy.insights

import com.nivy.data.insights.AnswerRole
import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterEnd
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedPanel
import com.nivy.insights.answer.nivys
import com.nivy.insights.answer.panel
import com.nivy.insights.answer.replyOf
import com.nivy.insights.answer.sentence
import com.nivy.insights.answer.sentences
import com.nivy.insights.scene.SceneReading
import com.nivy.wallet.ui.insights.PanelsAsked
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** What the page shows of an answer while the model writes it, a character at a time, and what it comes to. */
class AnsweringTest {
    private val asked = InsightsSample.asked("Where did it go?")
    private val waiting = InsightsShows.Answer(asked, AnswerProgress.Waiting)

    // How often the screen worked its panel out.
    private var worked = 0
    private val screen = FakeScreenPanels(PanelKind.Pace) { _, input -> "Spending in ${input.month}".also { worked++ } }

    @Before
    fun setUp() {
        // Amounts as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `each sentence and each panel shows once it's whole, and a screen's panel is worked out once`() = runTest {
        // given
        val reply = replyOf(
            sentences = listOf(
                sentence("Rent was {c.1.avg} a month", AnswerRole.Answer),
                sentence("Groceries came to {c.2.avg}"),
            ),
            panels = listOf(
                panel("pace", month = "2026-11"),
                panel("finding", finding = "Rent was {c.1.2026-11} in {2026-11}"),
            ),
        )

        // when
        val shown = shownOf(written(reply)).map { it.shows }

        // then
        val both = listOf("Rent was 750.00\u00A0EUR a month", "Groceries came to 321.55\u00A0EUR")
        val spending = JsonPrimitive("Spending in 2026-11")
        val pace = SavedPanel("pace", "", "", emptyList(), month = "2026-11", data = spending)
        val finding = SavedPanel("finding", "", "Rent was 750.00\u00A0EUR in November", emptyList())
        shown.first() shouldBe waiting
        shown.drop(1).map { it.seen() } shouldBe listOf(
            Seen(both.take(1), emptyList(), AnswerProgress.Writing),
            Seen(both, emptyList(), AnswerProgress.Writing),
            Seen(both, listOf(pace), AnswerProgress.Writing),
            Seen(both, listOf(pace, finding), AnswerProgress.Writing),
            Seen(both, listOf(pace, finding), AnswerProgress.Whole),
        )
        worked shouldBe 1
    }

    @Test
    fun `the page waits for the first sentence that passes, which leads`() = runTest {
        // given: a rent the payload doesn't hold
        val reply = replyOf(
            listOf(sentence("Rent was {rent.avg}", AnswerRole.Answer), sentence("Groceries came to {c.2.avg}")),
        )

        // when
        val shown = shownOf(written(reply)).map { it.shows }

        // then
        val groceries = listOf("Groceries came to 321.55\u00A0EUR")
        shown.first() shouldBe waiting
        shown.drop(1).map { it.seen() } shouldBe listOf(
            Seen(groceries, emptyList(), AnswerProgress.Writing),
            Seen(groceries, emptyList(), AnswerProgress.Whole),
        )
    }

    @Test
    fun `an answer all written when the connection broke is whole, but not one the model had more of`() = runTest {
        mapOf(
            OpenRouterEnd.TimedOut to AnswerProgress.Whole,
            OpenRouterEnd.Failed to AnswerProgress.Whole,
            OpenRouterEnd.Unreachable to AnswerProgress.Whole,
            OpenRouterEnd.OutOfRoom to AnswerProgress.Stopped,
        ).forEach { (ended, progress) ->
            shownOf(written(RentWas, ended)).last().shows.seen().progress shouldBe progress
        }
    }

    @Test
    fun `an answer cut within a part, or with one it names missing, broke off, unless the model ended it`() = runTest {
        // given: the last bracket gone, and a panel that never came
        val cut = RentWas.dropLast(1)
        val missing = RentWas.replace(""""children":["s1"]""", """"children":["s1","p1"]""")
        missing.length shouldBe RentWas.length + 5

        // then
        listOf(cut, missing).forEach { reply ->
            mapOf(
                OpenRouterEnd.Done to AnswerProgress.Whole,
                OpenRouterEnd.TimedOut to AnswerProgress.Stopped,
                OpenRouterEnd.Failed to AnswerProgress.Stopped,
                OpenRouterEnd.OutOfRoom to AnswerProgress.Stopped,
            ).forEach { (ended, progress) ->
                shownOf(ending(reply, ended)).single().shows.seen().progress shouldBe progress
            }
        }
    }

    @Test
    fun `a reply the model ended that comes to no answer is asked for once more, and the second stands`() = runTest {
        // given: a panel, with no sentence that passes
        val rent = panel("finding", finding = "Rent was {c.1.2026-11} in {2026-11}")
        val none = replyOf(listOf(sentence("Rent was {rent.avg}", AnswerRole.Answer)), listOf(rent))

        // then: the page waits on, and says why there's no answer only after the second
        listOf(
            written(none) to InsightsFailure.NothingPassed,
            written("I can't say") to InsightsFailure.Unreadable,
            written("", OpenRouterEnd.TimedOut) to InsightsFailure.TimedOut,
            // the first was sent, so never that nothing was
            written("", OpenRouterEnd.Unreachable) to InsightsFailure.Failed,
        ).forEach { (second, failure) ->
            shownOf(written(none), second).map { it.shows } shouldBe listOf(waiting, InsightsShows.Failed(failure))
        }
        shownOf(written("I can't say"), written(RentWas)).map { it.shows }.run {
            any { it is InsightsShows.Failed } shouldBe false
            last().seen().progress shouldBe AnswerProgress.Whole
        }
    }

    @Test
    fun `what each try cost comes once, as it ends`() = runTest {
        shownOf(ending("", cost = 0.001), written(RentWas, cost = 0.002)).mapNotNull { it.cost } shouldBe
            listOf(0.001, 0.002)
        shownOf(ending("", OpenRouterEnd.OutOfCredit, cost = 0.004)) shouldBe
            listOf(AnswerNow(InsightsShows.Failed(InsightsFailure.OutOfCredit), 0.004))
    }

    // What the page has of an answer: its [sentences], its [panels], and how much there is of it.
    private data class Seen(
        val sentences: List<String>,
        val panels: List<SavedPanel>,
        val progress: AnswerProgress,
    )

    private fun InsightsShows.seen(): Seen =
        shouldBeInstanceOf<InsightsShows.Answer>().run { Seen(turn.sentences, turn.nivys, progress) }

    // A [reply] as it's written, a character at a time, until it [ended], for what it [cost].
    private fun written(
        reply: String,
        ended: OpenRouterEnd = OpenRouterEnd.Done,
        cost: Double? = null,
    ): Flow<OpenRouterAnswer> {
        val soFar = reply.indices.map { OpenRouterAnswer(reply.take(it + 1), ended = null) }
        return (soFar + OpenRouterAnswer(reply, ended, cost)).asFlow()
    }

    // A [reply] that comes all at once, as it [ended], for what it [cost].
    private fun ending(reply: String, ended: OpenRouterEnd = OpenRouterEnd.Done, cost: Double? = null) =
        listOf(OpenRouterAnswer(reply, ended, cost)).asFlow()

    // What the page shows of the question, each time it changes, as OpenRouter answers it with each of [tries] in
    // turn: every one of them is asked for.
    private suspend fun shownOf(vararg tries: Flow<OpenRouterAnswer>): List<AnswerNow> {
        val lent = lentBy(screen)
        val payload = InsightsSample.Payload
        val days = payload.period.first..payload.period.last
        val ready = lent.ready(PanelsAsked(days, startDayOfMonth = 1, currency = payload.currency))
        val offered = setOf(PanelKind.Pace, PanelKind.Finding)
        val left = ArrayDeque(tries.toList())
        val shown = Answering(asked) { SceneReading(asked, emptyList(), payload, offered, lent, ready) }
            .shown(flow { emitAll(left.removeFirst()) })
            .toList()
        left.size shouldBe 0
        return shown.fold(emptyList()) { all, now -> if (now == all.lastOrNull()) all else all + now }
    }

    private companion object {
        val RentWas = replyOf(listOf(sentence("Rent was {c.1.avg} a month", AnswerRole.Answer)))
    }
}

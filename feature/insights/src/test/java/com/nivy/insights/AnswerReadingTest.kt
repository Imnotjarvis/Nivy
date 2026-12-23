package com.nivy.insights

import com.nivy.data.insights.AnswerRole
import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterEnd
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedPanel
import com.nivy.insights.answer.answerOf
import com.nivy.insights.answer.panel
import com.nivy.insights.answer.sentence
import com.nivy.wallet.ui.insights.PanelsAsked
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** What the page shows of an answer while the model writes it, a character at a time. */
class AnswerReadingTest {
    private val asked = InsightsSample.Answer.copy(lines = emptyList(), panels = emptyList())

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
        val answer = answerOf(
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
        val shown = shownOf(answer)

        // then
        val rent = asked.copy(lines = listOf("Rent was 750.00\u00A0EUR a month"))
        val both = rent.copy(lines = rent.lines + "Groceries came to 321.55\u00A0EUR")
        val spending = JsonPrimitive("Spending in 2026-11")
        val pace = SavedPanel("pace", "", "", emptyList(), month = "2026-11", data = spending)
        val finding = SavedPanel("finding", "", "Rent was 750.00\u00A0EUR in November", emptyList())
        shown shouldBe listOf(
            InsightsShows.Answer(asked, AnswerProgress.Waiting),
            InsightsShows.Answer(rent, AnswerProgress.Writing),
            InsightsShows.Answer(both, AnswerProgress.Writing),
            InsightsShows.Answer(both.copy(panels = listOf(pace)), AnswerProgress.Writing),
            InsightsShows.Answer(both.copy(panels = listOf(pace, finding)), AnswerProgress.Writing),
            InsightsShows.Answer(both.copy(panels = listOf(pace, finding)), AnswerProgress.Whole),
        )
        worked shouldBe 1
    }

    @Test
    fun `the page waits for the first sentence that passes, which leads`() = runTest {
        // given: a rent the payload doesn't hold
        val answer = answerOf(
            listOf(sentence("Rent was {rent.avg}", AnswerRole.Answer), sentence("Groceries came to {c.2.avg}")),
        )

        // then
        val groceries = asked.copy(lines = listOf("Groceries came to 321.55\u00A0EUR"))
        shownOf(answer) shouldBe listOf(
            InsightsShows.Answer(asked, AnswerProgress.Waiting),
            InsightsShows.Answer(groceries, AnswerProgress.Writing),
            InsightsShows.Answer(groceries, AnswerProgress.Whole),
        )
    }

    @Test
    fun `with no sentence that passes there's no answer, and its panels never show`() = runTest {
        // given
        val answer = answerOf(
            sentences = listOf(sentence("Rent was {rent.avg}", AnswerRole.Answer)),
            panels = listOf(panel("finding", finding = "Rent was {c.1.2026-11} in {2026-11}")),
        )

        // then
        shownOf(answer) shouldBe listOf(
            InsightsShows.Answer(asked, AnswerProgress.Waiting),
            InsightsShows.Failed(InsightsFailure.NothingPassed),
        )
    }

    @Test
    fun `an answer that was all written when the connection broke is whole`() = runTest {
        // given
        val answer = answerOf(listOf(sentence("Rent was {c.1.avg} a month", AnswerRole.Answer)))

        // then
        shownOf(answer, ended = OpenRouterEnd.TimedOut).last() shouldBe
            InsightsShows.Answer(asked.copy(lines = listOf("Rent was 750.00\u00A0EUR a month")), AnswerProgress.Whole)
    }

    // What the page shows as the [answer] is written, a character at a time, and once it has [ended], each
    // time it changes.
    private suspend fun shownOf(
        answer: JsonObject,
        ended: OpenRouterEnd = OpenRouterEnd.Done,
    ): List<InsightsShows> {
        val lent = lentBy(screen)
        val payload = InsightsSample.Payload
        val days = payload.period.first..payload.period.last
        val reading = AnswerReading(
            asked = asked,
            sent = payload,
            offered = setOf(PanelKind.Pace, PanelKind.Finding),
            lent = lent,
            ready = lent.ready(PanelsAsked(days, startDayOfMonth = 1, currency = payload.currency)),
        )
        val content = answer.toString()
        val written = content.indices.map { OpenRouterAnswer(content.take(it + 1), ended = null) }
        return reading.shown((written + OpenRouterAnswer(content, ended)).asFlow()).toList().distinct()
    }
}

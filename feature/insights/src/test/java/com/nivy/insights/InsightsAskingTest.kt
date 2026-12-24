package com.nivy.insights

import com.nivy.data.insights.AnswerRole
import com.nivy.data.insights.AskedQuestion
import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterEnd
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedChat
import com.nivy.data.insights.SavedItem
import com.nivy.data.insights.SavedPanel
import com.nivy.insights.answer.ModelsKinds
import com.nivy.insights.answer.eur
import com.nivy.insights.answer.item
import com.nivy.insights.answer.nivys
import com.nivy.insights.answer.panel
import com.nivy.insights.answer.replyOf
import com.nivy.insights.answer.replyWith
import com.nivy.insights.answer.sentence
import com.nivy.insights.answer.sentences
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test
import java.time.YearMonth

/** One question asked on Insights' page, from its box to its answer, or to why there's none. */
class InsightsAskingTest : InsightsPageTest() {
    @Test
    fun `get insights sends the payload and the question, then shows the answer the phone wrote and keeps it`() =
        test(
            InsightsEvent.ChangeQuestion("  Where did it go?  "),
            InsightsEvent.GetInsights(periodWords = "Last 12 months"),
        ) {
            verify { openRouter.ask(Key, Model, any()) }
            asked.single().run {
                payload shouldBe InsightsSample.Payload.toJson()
                kinds shouldBe ModelsKinds
                asked shouldBe AskedQuestion("Where did it go?")
                before.shouldBeEmpty()
                overOthers.shouldBeEmpty()
            }
            last.progress shouldBe AnswerProgress.Whole
            last.turn.sentences shouldBe Said
            last.turn.copy(totals = null, scenes = emptyList()) shouldBe Asked
            last.turn.totals?.run { listOf(grouping, currency) } shouldBe listOf("month", "EUR")
            saves shouldBe listOf(SavedChat(listOf(last.turn)))
            // and the box is empty for the next question
            question shouldBe ""
        }

    @Test
    fun `while the app hides amounts the same is sent, and the answer is kept with its amounts`() {
        AmountPrivacy.hidden = true
        try {
            test(*ask("Where did it go?")) {
                asked.single().payload shouldBe InsightsSample.Payload.toJson()
                asked.single().asked shouldBe AskedQuestion("Where did it go?")
            }
        } finally {
            AmountPrivacy.hidden = false
        }
        saves.single().turns.single().sentences shouldBe Said
    }

    @Test
    fun `without a question an overview is asked for`() = test(InsightsEvent.GetInsights("Last 12 months")) {
        asked.single().asked shouldBe AskedQuestion(null)
        last.turn.question shouldBe null
    }

    @Test
    fun `until something of the answer comes, the page waits, the question sent in its bubble and out of its box`() {
        still()
        test(*ask("Where did it go?"), InsightsEvent.GetInsights("Last 12 months")) {
            shows shouldBe InsightsShows.Answer(Asked, AnswerProgress.Waiting)
            question shouldBe ""
            // and asks only once
            asked.size shouldBe 1
        }
    }

    @Test
    fun `the answer shows as it's written, nothing else is asked meanwhile, and nothing is kept yet`() {
        still(Partway)
        test(*ask("Where did it go?"), InsightsEvent.GetInsights("Last 12 months")) {
            last.progress shouldBe AnswerProgress.Writing
            last.turn.sentences shouldBe Said.take(1)
            asked.size shouldBe 1
        }
        saves.shouldBeEmpty()
    }

    @Test
    fun `an answer that breaks off shows what came of it, isn't kept, and leaves its question in the box`() {
        listOf(OpenRouterEnd.TimedOut, OpenRouterEnd.OutOfRoom, OpenRouterEnd.Failed).forEach { ended ->
            answers(OpenRouterAnswer(Partway, ended = null), OpenRouterAnswer(Partway, ended))
            test(*ask("Where did it go?")) {
                last.progress shouldBe AnswerProgress.Stopped
                last.turn.sentences shouldBe Said.take(1)
                question shouldBe "Where did it go?"
            }
        }
        // and it's not asked for again by itself: there's something to show
        asked.size shouldBe 3
        saves.shouldBeEmpty()
    }

    @Test
    fun `an answer the model ended is kept, though what's after its first sentence can't be read`() {
        answers(OpenRouterAnswer(Partway, ended = null), done(Partway))
        test(*ask("Where did it go?")) {
            last.progress shouldBe AnswerProgress.Whole
            last.turn.sentences shouldBe Said.take(1)
            question shouldBe ""
            saves shouldBe listOf(SavedChat(listOf(last.turn)))
        }
    }

    @Test
    fun `a question typed while another waits for its answer stays, though that one gets none`() {
        // given
        val failed = CompletableDeferred<OpenRouterAnswer>()
        answers(flow { emit(failed.await()) })

        // then
        test(
            *ask("Where did it go?"),
            InsightsEvent.ChangeQuestion("And in November?"),
            then = { failed.complete(OpenRouterAnswer("", OpenRouterEnd.Unreachable)) },
        ) {
            shows shouldBe InsightsShows.Failed(InsightsFailure.Unreachable)
            question shouldBe "And in November?"
        }
    }

    @Test
    fun `each way asking fails has its own words on the page, the question back in its box, and nothing kept`() {
        mapOf(
            OpenRouterEnd.Unreachable to InsightsFailure.Unreachable,
            OpenRouterEnd.TimedOut to InsightsFailure.TimedOut,
            OpenRouterEnd.KeyRefused to InsightsFailure.KeyRefused,
            OpenRouterEnd.OutOfCredit to InsightsFailure.OutOfCredit,
            OpenRouterEnd.TooManyRequests to InsightsFailure.TooManyRequests,
            OpenRouterEnd.Failed to InsightsFailure.Failed,
            OpenRouterEnd.OutOfRoom to InsightsFailure.Unreadable,
        ).forEach { (ended, failure) ->
            asked.clear()
            answers(OpenRouterAnswer("", ended))
            test(*ask("Where did it go?")) {
                shows shouldBe InsightsShows.Failed(failure)
                question shouldBe "Where did it go?"
                // the person's to try again, as nothing would be other so soon
                asked.size shouldBe 1
            }
        }
        saves.shouldBeEmpty()
    }

    @Test
    fun `a reply that comes to no answer is asked for once more, the page still waiting`() {
        // given: a rent the payload doesn't hold
        val second = CompletableDeferred<OpenRouterAnswer>()
        answers(OpenRouterAnswer(NoRent, ended = null), done(NoRent))
        answers(flow { emit(second.await()) })

        // then
        test(*ask("Where did it go?")) {
            shows shouldBe InsightsShows.Answer(Asked, AnswerProgress.Waiting)
            question shouldBe ""
            asked.size shouldBe 2
            asked.first() shouldBe asked.last()
        }
        test(then = { second.complete(done(Reply)) }) {
            last.progress shouldBe AnswerProgress.Whole
            last.turn.sentences shouldBe Said
            saves shouldBe listOf(SavedChat(listOf(last.turn)))
        }
    }

    @Test
    fun `panels without a sentence that passes are no answer the second time either, and nothing is kept`() {
        mapOf(
            // A rent the payload doesn't hold, then no sentence at all
            listOf(sentence("Rent was {rent.avg}", AnswerRole.Answer)) to InsightsFailure.NothingPassed,
            emptyList<JsonObject>() to InsightsFailure.Unreadable,
        ).forEach { (sentences, failure) ->
            asked.clear()
            repeat(2) { answers(done(replyOf(sentences, listOf(RentRows)))) }
            test(*ask("Where did it go?")) {
                shows shouldBe InsightsShows.Failed(failure)
                question shouldBe "Where did it go?"
                asked.size shouldBe 2
            }
        }
        saves.shouldBeEmpty()
    }

    @Test
    fun `try again asks the same question once more`() {
        answers(OpenRouterAnswer("", OpenRouterEnd.TimedOut))
        test(*ask("Where did it go?"), InsightsEvent.GetInsights("Last 12 months")) {
            asked.map { it.asked } shouldBe List(2) { AskedQuestion("Where did it go?") }
            last.progress shouldBe AnswerProgress.Whole
            question shouldBe ""
        }
    }

    @Test
    fun `without a key that opens nothing is sent, nor worked out by the screens`() {
        coEvery { settings.key() } returns null
        val screen = FakeScreenPanels(PanelKind.Line)
        test(*ask("Where did it go?"), on = viewModelWith(lentBy(screen))) {
            shows shouldBe InsightsShows.Failed(InsightsFailure.NoKey)
            question shouldBe "Where did it go?"
        }
        screen.asked.shouldBeEmpty()
        asked.shouldBeEmpty()
    }

    @Test
    fun `an answer with Nivy's own panels keeps them`() {
        answers(done(replyWith(RentRows)))
        test(InsightsEvent.GetInsights("Last 12 months")) {
            last.turn.sentences shouldBe listOf(RentWas)
            last.turn.nivys shouldBe listOf(Rent)
            saves.single().turns shouldBe listOf(last.turn)
        }
    }

    @Test
    fun `a panel a screen lends is kept with what it shows`() {
        // given
        val screen = FakeScreenPanels(PanelKind.Pace) { _, input -> "Spending in ${input.month}" }
        answers(done(replyWith(panel("pace", title = "Pace", month = "2026-11"))))

        // then
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            last.turn.nivys shouldBe listOf(lent("pace", "Spending in 2026-11").copy(month = "2026-11"))
            saves.single().turns shouldBe listOf(last.turn)
        }
    }

    @Test
    fun `a panel a screen lends is kept once, but one for each of two months`() {
        // given
        val screen = FakeScreenPanels(PanelKind.MonthBalance, PanelKind.Line) { kind, input ->
            "${kind.key} ${input.month ?: "now"}"
        }
        val written = replyWith(
            panel("monthBalance", month = "2026-10"),
            panel("line"),
            panel("monthBalance", month = "2026-11"),
            panel("line"),
            panel("monthBalance", month = "2026-10"),
        )
        answers(done(written))

        // then
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            last.turn.nivys shouldBe listOf(
                lent("monthBalance", "monthBalance 2026-10").copy(month = "2026-10"),
                lent("line", "line now"),
                lent("monthBalance", "monthBalance 2026-11").copy(month = "2026-11"),
            )
        }
    }

    @Test
    fun `a panel a screen lends that comes to nothing is dropped`() {
        // given: a screen with something to show in November alone
        val screen = FakeScreenPanels(PanelKind.DailyBars) { _, input ->
            "Spending each day".takeIf { input.month == YearMonth.of(2026, 11) }
        }
        answers(done(replyWith(panel("dailyBars", month = "2026-10"), panel("dailyBars", month = "2026-11"))))

        // then
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            last.turn.nivys shouldBe listOf(lent("dailyBars", "Spending each day").copy(month = "2026-11"))
        }
    }

    // A panel a screen lends, as an answer keeps it: none of the model's words, and what it [shows].
    private fun lent(kind: String, shows: String) = SavedPanel(
        kind = kind,
        title = "",
        finding = "",
        notes = emptyList(),
        data = JsonPrimitive(shows),
    )

    private companion object {
        // The reply up to the middle of its second sentence, and one whose only sentence doesn't pass.
        val Partway = Reply.substringBefore("Rent was")
        val NoRent = replyOf(listOf(sentence("Rent was {rent.avg}", AnswerRole.Answer)))

        // Rows of November's rent, as a model writes them and as they're kept.
        val RentRows = panel(
            "rows",
            title = "Rent",
            finding = "Rent was {c.1.2026-11} in {2026-11}",
            items = listOf(item("November", "{c.1.2026-11}", "As in {2026-10}")),
        )
        val Rent = SavedPanel(
            kind = "rows",
            title = "Rent",
            finding = "Rent was 750.00\u00A0EUR in November",
            notes = emptyList(),
            items = listOf(SavedItem("November", eur(750.0, "750.00"), "As in October")),
        )
    }
}

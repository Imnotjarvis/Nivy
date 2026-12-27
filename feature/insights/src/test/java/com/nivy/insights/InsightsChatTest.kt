package com.nivy.insights

import androidx.lifecycle.viewModelScope
import com.nivy.data.insights.AnsweredQuestion
import com.nivy.data.insights.AskedOverOthers
import com.nivy.data.insights.AskedQuestion
import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterEnd
import com.nivy.data.insights.SavedChat
import com.nivy.data.insights.SavedSet
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.answer.sentences
import com.nivy.insights.scene.SampleQuestions
import com.nivy.insights.scene.moved
import com.nivy.insights.scene.replyAt
import com.nivy.insights.scene.sampleChat
import com.nivy.insights.scene.scene
import com.nivy.insights.scene.set
import com.nivy.insights.scene.surfacesOf
import com.nivy.insights.scene.totalsId
import com.nivy.insights.scene.writtenAgain
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** Insights' chat, kept from before and gone on with: what goes with each question, its sliders, and its cost. */
class InsightsChatTest : InsightsPageTest() {
    @Test
    fun `the chat kept from before shows as the page opens, whole`() {
        // given
        val chat = chat(3)
        kept.value = SavedChat(chat, cost = 0.003)

        // then
        test {
            before shouldBe chat.take(2)
            shows shouldBe InsightsShows.Answer(chat.last(), AnswerProgress.Whole)
            cost shouldBe 0.003
        }
    }

    @Test
    fun `of a long chat the page has the last ten turns, and ten more each time it's asked for them`() {
        // given
        val chat = List(24) { i -> chat(1).single().copy(askedAt = i + 1L) }
        kept.value = SavedChat(chat)

        // then
        test {
            before shouldBe chat.dropLast(1)
            earlier shouldBe 14
        }
        test(InsightsEvent.ShowEarlier) { earlier shouldBe 4 }
        test(InsightsEvent.ShowEarlier) { earlier shouldBe 0 }
        test(InsightsEvent.ShowEarlier) { earlier shouldBe 0 }

        // and a chat that's back once its Clear is undone is as one the page opens with
        test(InsightsEvent.Clear) { earlier shouldBe 0 }
        test(then = ::undo) {
            before shouldBe chat.dropLast(1)
            earlier shouldBe 14
        }
    }

    @Test
    fun `the turns left off the page go with a question all the same, and are kept with it`() {
        // given
        val chat = List(12) { i -> chat(1).single().copy(askedAt = i + 1L) }
        kept.value = SavedChat(chat)

        // then
        test(*ask("Where did it go?")) {
            earlier shouldBe 2
            asked.single().before.size shouldBe 12
            saves.single().turns shouldBe chat + last.turn
        }
    }

    @Test
    fun `until the chat kept from before is read, the page doesn't say that nothing was asked`() {
        // given
        val reading = CompletableDeferred<SavedChat?>()
        every { settings.chat } returns flow { emit(reading.await()) }

        // then
        test { shows shouldBe InsightsShows.Opening }
        test(then = { reading.complete(null) }) { shows shouldBe InsightsShows.NothingAsked }
    }

    @Test
    fun `a question asked before the chat kept is read goes on from it`() {
        // given
        val reading = CompletableDeferred<SavedChat?>()
        every { settings.chat } returns flow { emit(reading.await()) }

        // then
        test(*ask("Where did it go?")) {
            shows shouldBe InsightsShows.Opening
            asked.shouldBeEmpty()
        }
        test(then = { reading.complete(SavedChat(chat(1))) }) {
            before shouldBe chat(1)
            last.turn.question shouldBe "Where did it go?"
            asked.single().before.size shouldBe 1
        }
    }

    @Test
    fun `each question goes on from those before it, with their answers, and the whole chat is kept`() {
        // given
        val chat = chat(2)
        kept.value = SavedChat(chat)

        // then
        test(*ask("Where did it go?"), InsightsEvent.GetInsights("Last 12 months")) {
            before.take(2) shouldBe chat
            before.map { it.question } shouldBe SampleQuestions.take(2) + "Where did it go?"
            last.turn.question shouldBe null
            last.turn.sentences shouldBe Said
            // what goes with each is what was answered before it, as the model wrote it
            asked.map { it.asked } shouldBe listOf(AskedQuestion("Where did it go?"), AskedQuestion(null))
            asked[0].before shouldBe goesWith(chat)
            asked[1].before shouldBe goesWith(before)
            asked.flatMap { it.overOthers }.shouldBeEmpty()
            saves shouldBe listOf(SavedChat(before), SavedChat(before + last.turn))
        }
    }

    @Test
    fun `no two questions are asked at the same time, however fast they come`() {
        test(*ask("Where did it go?"), *ask("And in October?"), *ask("And in May?")) {
            val first = Asked.askedAt
            (before + last.turn).map { it.askedAt } shouldBe listOf(first, first + 1, first + 2)
        }
    }

    @Test
    fun `an answer that never came, or broke off, gives way to the next question, and never goes with it`() {
        // given
        val chat = chat(1)
        listOf(
            OpenRouterAnswer("", OpenRouterEnd.TimedOut),
            OpenRouterAnswer(Reply.substringBefore("Rent was"), OpenRouterEnd.TimedOut),
        ).forEach { ended ->
            kept.value = SavedChat(chat)
            answers(ended)

            // then
            test(*ask("Where did it go?"), *ask("And in October?"), on = viewModelWith(lentBy())) {
                before shouldBe chat
                last.turn.question shouldBe "And in October?"
                last.progress shouldBe AnswerProgress.Whole
                asked.last().before shouldBe goesWith(chat)
                saves.last() shouldBe SavedChat(chat + last.turn)
            }
        }
    }

    @Test
    fun `asked over other totals, an earlier answer goes in the words the page shows`() {
        // given: the chat is of the last 12 months, and the page's period October alone now
        val chat = chat(1)
        kept.value = SavedChat(chat)
        val october = InsightsSample.Payload.copy(currency = "CHF")

        // then
        test(
            then = {
                coEvery { payloadUseCase.payload(any(), any(), any(), any()) } returns october
                viewModel.onEvent(InsightsEvent.SetPeriod(TimePeriod(month = Month.fromMonthValue(10), year = 2026)))
                ask("And over October?").forEach(viewModel::onEvent)
            },
        ) {
            asked.single().run {
                payload shouldBe october.toJson()
                before.shouldBeEmpty()
                overOthers shouldBe
                    listOf(AskedOverOthers(SampleQuestions[0], "Last 12 months", chat.single().sentences))
            }
            totals shouldBe october.totalsId()
            last.turn.totals?.id shouldBe october.totalsId()
        }
    }

    @Test
    fun `where the last answer's sliders are goes with the next question, and stays with it`() {
        // given: a cap of 200 a month, moved to 120
        val chat = chat(3)
        kept.value = SavedChat(chat)
        val cap = listOf(SavedSet("shopping", "Shopping a month", 120.0))

        // then
        test(cap(120.0), *ask(SampleQuestions[3])) {
            asked.single().asked shouldBe AskedQuestion(SampleQuestions[3], cap)
            last.turn.set shouldBe cap
            before.scene.set shouldBe cap
            // and the answer before goes as the model wrote it
            asked.single().before shouldBe goesWith(chat)
        }
    }

    @Test
    fun `an answer that changes an earlier one shows it changed, and leaves that as it was`() {
        // given
        val chat = chat(3).moved("shopping", 120.0)
        kept.value = SavedChat(chat)
        answers(done(replyAt("chat/4-a-trip-at-120")))

        // then
        test(*ask(SampleQuestions[3])) {
            before shouldBe chat
            last.turn.scenes.map { it.answers } shouldBe listOf(last.turn.askedAt, chat[2].askedAt)
            last.turn.scenes[1].data shouldBe mapOf("set/shopping" to 120.0)
            saves.single().turns shouldBe chat + last.turn
        }
    }

    @Test
    fun `a slider moved shows at once, and is kept a little after its last move, once`() {
        // given
        val chat = chat(3)
        kept.value = SavedChat(chat, cost = 0.003)

        // when
        test(cap(210.0), cap(190.0), cap(120.0)) {
            // then
            last.turn shouldBe chat.moved("shopping", 120.0).last()
            before shouldBe chat.take(2)
        }
        later(400)
        saves.shouldBeEmpty()
        later(101)
        saves shouldBe listOf(SavedChat(chat.moved("shopping", 120.0), cost = 0.003))
    }

    @Test
    fun `a slider of an earlier answer moves in that answer alone, and only to where it can stop`() {
        // given
        val chat = chat(4)
        kept.value = SavedChat(chat)

        // then
        val moved = chat.take(3).moved("shopping", 120.0)
        test(cap(120.0)) {
            before shouldBe moved
            last.turn shouldBe chat.last()
        }
        test(cap(10_000.0)) { before shouldBe moved }
    }

    @Test
    fun `what's moved while the answer is still being written stays as more of it comes`() {
        // given
        val reply = replyAt("chat/3-a-cap")
        val written = Channel<OpenRouterAnswer>(Channel.UNLIMITED)
        answers(written.consumeAsFlow())
        val moved = InsightsEvent.SetInAnswer(Asked.askedAt, scene = 0, path = "set/shopping", value = 120.0)

        // when: all is there but its last bracket, and the slider is moved
        test(
            *ask(SampleQuestions[2]),
            then = {
                written.trySend(OpenRouterAnswer(reply.dropLast(1), ended = null))
                viewModel.onEvent(moved)
            },
        ) {
            last.progress shouldBe AnswerProgress.Writing
            last.turn.scenes.single().data shouldBe mapOf("set/shopping" to 120.0)
        }
        later(1_000)
        saves.shouldBeEmpty()

        // then
        test(then = { written.trySend(done(reply)) }) {
            last.progress shouldBe AnswerProgress.Whole
            last.turn.scenes.single().data shouldBe mapOf("set/shopping" to 120.0)
            saves shouldBe listOf(SavedChat(listOf(last.turn)))
        }
    }

    @Test
    fun `what the chat cost adds up over its questions, each try of one, and those that came to nothing`() {
        // given: a reply with nothing to read, then one with an answer; then a question that failed
        answers(done("", cost = 0.25))
        answers(done(Reply, cost = 0.5))
        answers(OpenRouterAnswer("", OpenRouterEnd.Failed, cost = 1.0))

        // then
        test(*ask("Where did it go?")) {
            cost shouldBe 0.75
            saves.last() shouldBe SavedChat(listOf(last.turn), cost = 0.75)
        }
        test(*ask("And in October?")) {
            cost shouldBe 1.75
            shows shouldBe InsightsShows.Failed(InsightsFailure.Failed)
            saves.last() shouldBe SavedChat(before, cost = 1.75)
        }
        // and one that doesn't say what it cost changes nothing
        test(*ask("And in October?")) { cost shouldBe 1.75 }
    }

    @Test
    fun `what a question cost shows also where there's no chat to keep it with`() {
        answers(OpenRouterAnswer("", OpenRouterEnd.Failed, cost = 0.004))
        test(*ask("Where did it go?")) { cost shouldBe 0.004 }
        saves.shouldBeEmpty()
    }

    @Test
    fun `after an Undo what's sent is put together again, and the chat on the page stays`() {
        // given
        val chat = chat(1)
        kept.value = SavedChat(chat)
        val undone = InsightsSample.Payload.copy(currency = "USD")

        // when
        test(
            then = {
                coEvery { payloadUseCase.payload(any(), any(), any(), any()) } returns undone
                kept.value = SavedChat(chat(2))
                viewModel.readAgain()
            },
        ) {
            // then
            payload shouldBe undone
            totals shouldBe undone.totalsId()
            shows shouldBe InsightsShows.Answer(chat.single())
        }
    }

    @Test
    fun `a page with nothing asked shows the chat kept once there's one`() {
        // given
        test { shows shouldBe InsightsShows.NothingAsked }
        kept.value = SavedChat(chat(1), cost = 0.003)

        // then
        test(then = viewModel::readAgain) {
            shows shouldBe InsightsShows.Answer(chat(1).single())
            cost shouldBe 0.003
        }
    }

    @Test
    fun `an answer on its way as the page is left never reaches the chat kept`() {
        // given
        kept.value = SavedChat(chat(1))
        val answer = CompletableDeferred<OpenRouterAnswer>()
        answers(flow { emit(answer.await()) })

        // when
        test(
            *ask("Where did it go?"),
            then = {
                viewModel.viewModelScope.cancel()
                answer.complete(done(Reply, cost = 0.002))
            },
        ) {
            // then
            last.progress shouldBe AnswerProgress.Waiting
        }
        later(1_000)
        saves.shouldBeEmpty()
    }

    @Test
    fun `a slider moved right before the page is left is kept all the same`() {
        // given
        kept.value = SavedChat(chat(3))

        // when
        test(cap(120.0), then = { viewModel.viewModelScope.cancel() }) {}
        later(501)

        // then
        saves.map { it.turns } shouldBe listOf(chat(3).moved("shopping", 120.0))
    }

    private fun chat(turns: Int): List<SavedTurn> = runBlocking { sampleChat(turns) }

    // The cap on shopping in the sample chat's third answer moved to [value].
    private fun cap(value: Double) =
        InsightsEvent.SetInAnswer(turn = 3, scene = 0, path = "set/shopping", value = value)

    // What of a [chat] over the sample's totals goes with the question after it.
    private fun goesWith(chat: List<SavedTurn>): List<AnsweredQuestion> {
        val surfaces = surfacesOf(chat, InsightsSample.Payload.totalsId())
        return surfaces.map { (surface, turn) ->
            AnsweredQuestion(AskedQuestion(turn.question, turn.set), writtenAgain(surface, surfaces))
        }
    }
}

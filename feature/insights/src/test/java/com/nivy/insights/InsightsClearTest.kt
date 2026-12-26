package com.nivy.insights

import androidx.lifecycle.viewModelScope
import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterEnd
import com.nivy.data.insights.SavedChat
import com.nivy.data.insights.SavedTurn
import com.nivy.domain.Undoable
import com.nivy.insights.answer.sentences
import com.nivy.insights.scene.SampleQuestions
import com.nivy.insights.scene.moved
import com.nivy.insights.scene.sampleChat
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerifyOrder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** Clear on Insights' page, and its Undo, also with an answer on its way and once the page was left. */
class InsightsClearTest : InsightsPageTest() {
    private val chat: List<SavedTurn> = runBlocking { sampleChat(3) }

    @Test
    fun `Clear empties the page, forgets the chat, and offers to undo that`() {
        // given
        kept.value = SavedChat(chat, cost = 0.003)

        // then: what's typed in the box stays
        test(InsightsEvent.ChangeQuestion("And in May?"), InsightsEvent.Clear) {
            before.shouldBeEmpty()
            shows shouldBe InsightsShows.NothingAsked
            cost shouldBe null
            question shouldBe "And in May?"
        }
        kept.value shouldBe null
        undoOffers.current.value?.done shouldBe Undoable.ClearedChat
    }

    @Test
    fun `its Undo brings back the turns, the cost and the chat kept, but not over what's typed since`() {
        // given
        kept.value = SavedChat(chat, cost = 0.003)

        // then
        test(cap(120.0), InsightsEvent.Clear, InsightsEvent.ChangeQuestion("And in May?"), then = ::undo) {
            before shouldBe chat.take(2)
            shows shouldBe InsightsShows.Answer(chat.moved("shopping", 120.0).last())
            cost shouldBe 0.003
            question shouldBe "And in May?"
        }
        kept.value shouldBe SavedChat(chat.moved("shopping", 120.0), cost = 0.003)
        undoOffers.current.value shouldBe null
    }

    @Test
    fun `where a salary split's slider is goes with the chat, and is back with its Undo, but isn't kept`() {
        // given
        kept.value = SavedChat(chat)
        val place = SplitPlace(chat.last().askedAt, scene = 0, panel = "n1")
        viewModel.splitStops[place] = 3

        // then
        test(InsightsEvent.Clear) { viewModel.splitStops[place] shouldBe null }
        test(then = ::undo) { viewModel.splitStops[place] shouldBe 3 }
        kept.value shouldBe SavedChat(chat)
    }

    @Test
    fun `cleared while an answer is on its way, nothing more of it comes, on the page or in the chat kept`() {
        // given
        kept.value = SavedChat(chat)
        val rest = CompletableDeferred<OpenRouterAnswer>()
        answers(
            flow {
                emit(OpenRouterAnswer(Partway, ended = null))
                emit(rest.await())
            },
        )

        // then
        test(*ask("Where did it go?"), InsightsEvent.Clear, then = { rest.complete(done(Reply, cost = 0.002)) }) {
            shows shouldBe InsightsShows.NothingAsked
            cost shouldBe null
            question shouldBe ""
        }
        kept.value shouldBe null
        saves.shouldBeEmpty()
    }

    @Test
    fun `an answer cut off by Clear is back as far as it came, its question in the box to try again`() {
        // given
        kept.value = SavedChat(chat)
        still(Partway)

        // then
        test(*ask("Where did it go?"), InsightsEvent.Clear, then = ::undo) {
            before shouldBe chat
            last.progress shouldBe AnswerProgress.Stopped
            last.turn.sentences shouldBe Said.take(1)
            question shouldBe "Where did it go?"
        }
        // it isn't kept, as none that broke off is
        kept.value shouldBe SavedChat(chat)
    }

    @Test
    fun `a question typed since stays in the box over the one cut off`() {
        still()
        test(
            *ask("Where did it go?"),
            InsightsEvent.Clear,
            InsightsEvent.ChangeQuestion("And in May?"),
            then = ::undo,
        ) {
            last.progress shouldBe AnswerProgress.Stopped
            question shouldBe "And in May?"
        }
        // with nothing answered yet there was no chat to keep
        kept.value shouldBe null
        saves.shouldBeEmpty()
    }

    @Test
    fun `a question that failed can be cleared too, and is back with its reason`() {
        answers(OpenRouterAnswer("", OpenRouterEnd.Unreachable))
        test(*ask("Where did it go?"), InsightsEvent.Clear) {
            shows shouldBe InsightsShows.NothingAsked
            question shouldBe "Where did it go?"
        }
        test(then = ::undo) { shows shouldBe InsightsShows.Failed(InsightsFailure.Unreachable) }
    }

    @Test
    fun `Undo brings it back on a page opened anew, with the answer that was cut off`() {
        // given: cleared on one page, which is left, and opened again
        kept.value = SavedChat(chat, cost = 0.003)
        still(Partway)
        test(*ask("Where did it go?"), InsightsEvent.Clear) {}
        val opened = viewModelWith(lentBy())

        // then
        test(on = opened) { shows shouldBe InsightsShows.NothingAsked }
        test(on = opened, then = ::undo) {
            before shouldBe chat
            last.turn.sentences shouldBe Said.take(1)
            last.progress shouldBe AnswerProgress.Stopped
            cost shouldBe 0.003
            question shouldBe "Where did it go?"
        }
    }

    @Test
    fun `undone while no page is open, the chat is there the next time one opens`() {
        // given
        kept.value = SavedChat(chat, cost = 0.003)
        test(InsightsEvent.Clear, then = { viewModel.viewModelScope.cancel() }) {}

        // when
        undo()

        // then
        kept.value shouldBe SavedChat(chat, cost = 0.003)
        test(on = viewModelWith(lentBy())) {
            before shouldBe chat.take(2)
            shows shouldBe InsightsShows.Answer(chat.last())
        }
    }

    @Test
    fun `asking anew ends the offer to undo, and no other page's`() {
        // given
        kept.value = SavedChat(chat)

        // then
        test(InsightsEvent.Clear, *ask("Where did it go?")) {
            undoOffers.current.value shouldBe null
            before.shouldBeEmpty()
            kept.value shouldBe SavedChat(listOf(last.turn))
        }

        // and a payment skipped meanwhile can still be undone
        val skipped = Undoable.Skipped(emptyList())
        test(
            InsightsEvent.Clear,
            then = {
                undoOffers.offer(skipped) {}
                ask("And in May?").forEach(viewModel::onEvent)
            },
        ) {
            undoOffers.current.value?.done shouldBe skipped
        }
    }

    @Test
    fun `a slider moved right before Clear doesn't bring the chat back`() {
        // given
        kept.value = SavedChat(chat)

        // when
        test(cap(120.0), InsightsEvent.Clear) {}
        later(1_000)

        // then
        saves.shouldBeEmpty()
        kept.value shouldBe null
    }

    @Test
    fun `an answer still being saved as the chat is cleared doesn't bring it back`() {
        // given: a save that doesn't end by itself
        coEvery { settings.saveChat(any()) } coAnswers { awaitCancellation() }

        // when
        test(*ask("Where did it go?"), InsightsEvent.Clear) { shows shouldBe InsightsShows.NothingAsked }

        // then: the chat is forgotten once that's over, not before
        coVerifyOrder {
            settings.saveChat(any())
            settings.clearChat()
        }
        kept.value shouldBe null
    }

    @Test
    fun `a chat cleared, undone and gone on with keeps all of it`() {
        // given
        kept.value = SavedChat(chat.take(1))

        // then
        test(
            InsightsEvent.Clear,
            then = {
                undo()
                ask(SampleQuestions[1]).forEach(viewModel::onEvent)
            },
        ) {
            before shouldBe chat.take(1)
            asked.single().before.size shouldBe 1
            kept.value shouldBe SavedChat(chat.take(1) + last.turn)
        }
    }

    // The cap on shopping in the sample chat's third answer moved to [value].
    private fun cap(value: Double) =
        InsightsEvent.SetInAnswer(turn = 3, scene = 0, path = "set/shopping", value = value)

    private companion object {
        val Partway = Reply.substringBefore("Rent was")
    }
}

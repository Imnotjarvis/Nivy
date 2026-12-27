package com.nivy.insights

import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedChat
import com.nivy.data.insights.SavedTurn
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.domain.UserWrites
import com.nivy.insights.scene.sampleChat
import com.nivy.ui.R
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** The order Insights' chat is written in on the phone, whatever is on its way as it's cleared or read. */
@OptIn(ExperimentalCoroutinesApi::class)
class KeptChatTest {
    private val chat: List<SavedTurn> = runBlocking { sampleChat(3) }

    // What the phone has, what was written in turn, null for the chat forgotten, and what holds a save back.
    private val phone = MutableStateFlow<SavedChat?>(null)
    private val written = mutableListOf<SavedChat?>()
    private var writing = CompletableDeferred(Unit)
    private val settings = mockk<InsightsSettings> {
        every { chat } returns phone
        coEvery { saveChat(any()) } coAnswers {
            writing.await()
            written += firstArg<SavedChat>()
            phone.value = firstArg()
        }
        coEvery { clearChat() } coAnswers {
            written += null
            phone.value = null
        }
    }
    private val undoOffers = UndoOffers(mockk(relaxUnitFun = true))
    private val toaster = mockk<Toaster>(relaxed = true)

    private fun TestScope.keptChat() =
        KeptChat(settings, undoOffers, UserWrites(toaster, SaveHaptics()), backgroundScope)

    @Test
    fun `of what's kept while a save is on its way, the last is what the phone has`() = runTest {
        // given
        val kept = keptChat()
        writing = CompletableDeferred()

        // when
        kept.keep(chat(1))
        runCurrent()
        kept.keep(chat(2))
        kept.keep(chat(3))
        writing.complete(Unit)
        runCurrent()

        // then
        written shouldBe listOf(chat(3))
    }

    @Test
    fun `what's kept a little later gives way to what's kept at once, and neither is written after a Clear`() =
        runTest {
            // given
            val kept = keptChat()

            // when
            kept.keep(chat(1), soon = true)
            kept.keep(chat(2))
            runCurrent()
            kept.keep(chat(3), soon = true)
            kept.clear(onPage(3))
            advanceTimeBy(1_000)

            // then
            written shouldBe listOf(chat(2), null)
        }

    @Test
    fun `the chat is read with what's still on its way to the phone`() = runTest {
        // given
        val kept = keptChat()
        kept.keep(chat(1), soon = true)

        // when
        val read = async { kept.read() }
        runCurrent()

        // then
        read.isCompleted shouldBe false
        read.await() shouldBe chat(1)
    }

    @Test
    fun `an Undo keeps the chat again before it says so, and keeps none where there was nothing whole`() = runTest {
        // given
        val kept = keptChat()
        val undone = mutableListOf<Pair<ChatOnPage, SavedChat?>>()
        backgroundScope.launch { kept.undone.collect { undone += it to phone.value } }
        runCurrent()

        // when
        kept.clear(onPage(2))
        runCurrent()
        undoOffers.accept(checkNotNull(undoOffers.current.value))
        runCurrent()
        val failed = ChatOnPage(emptyList(), InsightsShows.Failed(InsightsFailure.TimedOut), "Why?", cost = 0.004)
        kept.clear(failed)
        runCurrent()
        undoOffers.accept(checkNotNull(undoOffers.current.value))
        runCurrent()

        // then
        undone shouldBe listOf(onPage(2) to chat(2), failed to null)
        written shouldBe listOf(null, chat(2), null)
    }

    @Test
    fun `a chat the phone has no room for says so, and the next one is kept once there is`() = runTest {
        // given
        val kept = keptChat()
        coEvery { settings.saveChat(chat(1)) } throws IOException("No space left on device")

        // when
        kept.keep(chat(1))
        runCurrent()

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved) }

        // when
        kept.keep(chat(2))
        runCurrent()

        // then
        written shouldBe listOf(chat(2))
    }

    @Test
    fun `a Clear the phone can't write says so, and the chat is back on its page with nothing to undo`() = runTest {
        // given
        val kept = keptChat()
        val back = mutableListOf<ChatOnPage>()
        backgroundScope.launch { kept.undone.collect { back += it } }
        kept.keep(chat(2))
        runCurrent()
        coEvery { settings.clearChat() } throws IOException("No space left on device")

        // when
        kept.clear(onPage(2))
        runCurrent()

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved) }
        back shouldBe listOf(onPage(2))
        undoOffers.current.value shouldBe null
        phone.value shouldBe chat(2)
    }

    @Test
    fun `a chat started anew ends the offer to undo a Clear, and no other`() = runTest {
        // given
        val kept = keptChat()

        // when
        kept.clear(onPage(1))
        kept.startedAnew()

        // then
        undoOffers.current.value shouldBe null
        val skipped = Undoable.Skipped(emptyList())
        undoOffers.offer(skipped) {}
        kept.startedAnew()
        undoOffers.current.value?.done shouldBe skipped
    }

    @Test
    fun `only turns whose answers are whole are kept, and no chat without any`() {
        // given
        val last = InsightsShows.Answer(chat[2])

        // then
        ChatOnPage(chat.take(2), last, "", 0.003).kept() shouldBe SavedChat(chat, 0.003)
        AnswerProgress.entries.filter { it != AnswerProgress.Whole }.forEach { progress ->
            ChatOnPage(chat.take(2), last.copy(progress = progress), "", null).kept() shouldBe SavedChat(chat.take(2))
            ChatOnPage(emptyList(), last.copy(progress = progress), "", 0.003).kept() shouldBe null
        }
        written.shouldBeEmpty()
    }

    // The sample chat after its first [turns], as it's kept, and as the page has it.
    private fun chat(turns: Int) = SavedChat(chat.take(turns))

    private fun onPage(turns: Int) =
        ChatOnPage(chat.take(turns - 1), InsightsShows.Answer(chat[turns - 1]), question = "", cost = null)
}

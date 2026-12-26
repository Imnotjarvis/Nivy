package com.nivy.insights

import com.nivy.base.di.AppCoroutineScope
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedChat
import com.nivy.data.insights.SavedTurn
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What Insights' page has of a chat: the turns [before] the last question, their answers whole, what it
 * [shows] of that one, the [question] in its box, what the chat [cost], and where the sliders of its salary
 * splits were left ([splitStops]), which only the page has.
 */
data class ChatOnPage(
    val before: List<SavedTurn>,
    val shows: InsightsShows,
    val question: String,
    val cost: Double?,
    val splitStops: Map<SplitPlace, Int> = emptyMap(),
)

/** What the phone keeps of this chat: its turns whose answers are whole; null without any. */
internal fun ChatOnPage.kept(): SavedChat? = SavedChat(wholeTurns(before, shows), cost).takeIf { it.turns.isNotEmpty() }

/**
 * Insights' chat as the phone keeps it, whichever page shows it. It's written one time after the other, the
 * latest in the place of any not written yet, and to its end when the page is left: so nothing kept late
 * brings back a chat that was cleared, and an Undo puts it back also once its page is gone. Called on the
 * main thread only.
 */
@Singleton
class KeptChat @Inject constructor(
    private val settings: InsightsSettings,
    private val undoOffers: UndoOffers,
    @AppCoroutineScope private val scope: CoroutineScope,
) {
    private val restored = MutableSharedFlow<ChatOnPage>()

    // What's being written, or will be.
    private var writing: Job? = null

    /** The chat as it was on its page each time a Clear is undone, for the page that's open then. */
    val undone: SharedFlow<ChatOnPage> = restored.asSharedFlow()

    /** The chat kept, with what's still being written of it; null without one. */
    suspend fun read(): SavedChat? {
        writing?.join()
        return settings.chat.first()
    }

    /** Keeps [chat] in place of the one before, at once, or a little later with [soon], when more may change. */
    fun keep(chat: SavedChat, soon: Boolean = false) {
        write(after = if (soon) AfterTheLastMove else 0) { settings.saveChat(chat) }
    }

    /** Forgets the chat, and offers to undo that: the chat is kept again, and back [as it was][was] on its page. */
    fun clear(was: ChatOnPage) {
        write { settings.clearChat() }
        undoOffers.offer(Undoable.ClearedChat) {
            was.kept()?.let { chat -> write { settings.saveChat(chat) }.join() }
            restored.emit(was)
        }
    }

    /** Ends what [clear] offered, if it still is: a new chat has started. */
    fun startedAnew() {
        undoOffers.current.value?.takeIf { it.done == Undoable.ClearedChat }?.let(undoOffers::withdraw)
    }

    // Each holds all of the chat, so one that isn't written yet gives way to the next, which waits for it to be
    // over.
    private fun write(after: Long = 0, write: suspend () -> Unit): Job {
        val before = writing
        before?.cancel()
        return scope.launch {
            before?.join()
            delay(after)
            write()
        }.also { writing = it }
    }

    private companion object {
        // How long a slider rests before where it is is kept, in milliseconds: not at every stop it passes.
        const val AfterTheLastMove = 500L
    }
}

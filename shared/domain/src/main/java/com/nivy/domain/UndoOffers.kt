package com.nivy.domain

import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.model.Transaction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Something done that the person can take back, as the message over the page tells it. */
sealed interface Undoable {
    /** A quick add's [transaction], added with one tap. */
    data class QuickAdded(val transaction: Transaction) : Undoable

    /** The automatic planned payments added as the app opened, one [transactions] each. */
    data class AddedAutomatically(val transactions: List<Transaction>) : Undoable

    /** A due [transaction] paid, on the day it counts on. */
    data class Paid(val transaction: Transaction) : Undoable

    /** Due [transactions] left out without paying them, one or more. */
    data class Skipped(val transactions: List<Transaction>) : Undoable
}

/** What was [done], while it can still be taken back. */
class UndoOffer internal constructor(val done: Undoable, internal val takeBack: suspend () -> Unit)

/**
 * The one thing that can be taken back now, whichever page did it: the use cases offer what they
 * did, and the root shows it with Undo over the page on screen. The latest replaces the other.
 */
@Singleton
class UndoOffers @Inject constructor(private val dataObserver: DataObserver) {
    private val offered = MutableStateFlow<UndoOffer?>(null)
    val current: StateFlow<UndoOffer?> = offered.asStateFlow()

    /** Offers to undo what was [done]: [takeBack] puts everything back as it was. */
    fun offer(done: Undoable, takeBack: suspend () -> Unit) {
        offered.value = UndoOffer(done, takeBack)
    }

    /** Ends [offer], unless another has replaced it. */
    fun withdraw(offer: UndoOffer) {
        offered.compareAndSet(offer, null)
    }

    /** Takes [offer] back, once: a second tap, or one after it ended, does nothing. */
    suspend fun accept(offer: UndoOffer) {
        if (!offered.compareAndSet(offer, null)) return
        offer.takeBack()
        dataObserver.post(DataWriteEvent.TransactionsChanged)
    }
}

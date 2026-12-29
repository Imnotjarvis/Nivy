package com.nivy.domain

import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.model.AccountValue
import com.nivy.data.model.Budget
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.QuickAdd
import com.nivy.data.model.Simulation
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.Transaction
import com.nivy.data.model.primitive.AssetCode
import com.nivy.wallet.utils.AmountKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Something done that the person can take back, as the message over the page tells it. */
sealed interface Undoable {
    /** A [transaction] added with one tap: a quick add's, a notification's payment, or a copy of another. */
    data class Added(val transaction: Transaction) : Undoable

    /** The automatic planned payments added as the app opened, one [transactions] each. */
    data class AddedAutomatically(val transactions: List<Transaction>) : Undoable

    /** A due [transaction] paid, on the day it counts on. */
    data class Paid(val transaction: Transaction) : Undoable

    /** Due [transactions] left out without paying them, one or more. */
    data class Skipped(val transactions: List<Transaction>) : Undoable

    /** One [transaction] deleted, paid or due. */
    data class DeletedTransaction(val transaction: Transaction) : Undoable

    /** A planned payment deleted, with what it had still to pay, its amount in [currency] when known. */
    data class DeletedPlannedPayment(val rule: PlannedPaymentRule, val currency: AssetCode?) : Undoable

    data class DeletedQuickAdd(val quickAdd: QuickAdd) : Undoable

    data class DeletedBudget(val budget: Budget) : Undoable

    /** A loan's payment deleted, its amount in [currency] and of this [kind]: money in, or money out. */
    data class DeletedLoanPayment(val record: LoanRecord, val currency: AssetCode, val kind: AmountKind) : Undoable

    data class DeletedSimulation(val simulation: Simulation) : Undoable

    data class DeletedSimulationItem(val item: SimulationItem) : Undoable

    /** What an investment account was worth on a day deleted, in its [currency]. */
    data class DeletedAccountValue(val value: AccountValue, val currency: AssetCode) : Undoable

    /** Insights' chat cleared, its questions and their answers. */
    data object ClearedChat : Undoable
}

/** What was [done], while it can still be taken back. */
class UndoOffer internal constructor(val done: Undoable, internal val takeBack: suspend () -> Unit)

/**
 * The one thing that can be taken back now, whichever page did it: what does it offers it here, and
 * the root shows it with Undo over the page on screen. The latest replaces the other.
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

    /**
     * Ends the offer there is, if any: what takes much away for good, as an account or a loan with its
     * payments, can take what it would be put back into.
     */
    fun withdraw() {
        offered.value = null
    }

    /** Takes [offer] back, once: a second tap, or one after it ended, does nothing. */
    suspend fun accept(offer: UndoOffer) {
        if (!offered.compareAndSet(offer, null)) return
        offer.takeBack()
        dataObserver.post(DataWriteEvent.TransactionsChanged)
    }
}

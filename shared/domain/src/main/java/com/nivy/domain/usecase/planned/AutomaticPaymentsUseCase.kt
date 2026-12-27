package com.nivy.domain.usecase.planned

import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.model.Transaction
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.wallet.utils.atEndOfDay
import javax.inject.Inject

/**
 * Adds the payments of the planned payments set to add themselves, as a Pay or Get tap would:
 * each due transaction of theirs whose day has come. Ones taken back stay due, for a tap to pay or
 * skip them, and a transfer without the exchange rate it needs waits for it.
 */
class AutomaticPaymentsUseCase @Inject constructor(
    private val plannedPaymentRuleRepository: PlannedPaymentRuleRepository,
    private val transactionRepository: TransactionRepository,
    private val dueTransactionsUseCase: DueTransactionsUseCase,
    private val appPreferences: AppPreferences,
    private val dataObserver: DataObserver,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val undoOffers: UndoOffers,
) {
    /** Adds what has come due, oldest first, tells what it added and offers to take it back. */
    suspend fun addDue() {
        val endOfToday = with(timeConverter) { timeProvider.localDateNow().atEndOfDay().toUTC() }
        val due = plannedPaymentRuleRepository.findAllAutomatic().flatMap { rule ->
            transactionRepository.findAllByRecurringRuleId(rule.id.value).filterNot { it.settled }
        }
        // Taken back, until paid or skipped: those no longer due are forgotten.
        val declined = appPreferences.declinedAutomaticPayments()
        val stillDeclined = declined.intersect(due.mapTo(HashSet()) { it.automaticKey() })
        if (stillDeclined != declined) appPreferences.setDeclinedAutomaticPayments(stillDeclined)

        val added = due
            .filter { it.time <= endOfToday && it.automaticKey() !in stillDeclined }
            .sortedBy { it.time }
            .mapNotNull { settled(it) }
        if (added.isEmpty()) return
        dataObserver.post(DataWriteEvent.TransactionsChanged)
        undoOffers.offer(Undoable.AddedAutomatically(added.map { it.paid })) {
            dueTransactionsUseCase.takeBack(added.map { it.handled })
        }
    }

    private suspend fun settled(due: Transaction): DueTransactionsUseCase.Settled? = try {
        dueTransactionsUseCase.settle(due)
    } catch (ignored: NoTransferExchangeRate) {
        null
    }
}

package com.nivy.domain.usecase.planned

import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.Transaction
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.utils.atEndOfDay
import javax.inject.Inject

/** An automatic planned payment just added: the due transaction it was, the payment, its rule. */
data class AutoPaid(val due: Transaction, val paid: Transaction, val rule: PlannedPaymentRule)

/**
 * Adds the payments of the planned payments set to add themselves, as a Pay or Get tap would:
 * each due transaction of theirs whose day has come, on its due date, or now when that's later
 * today. Ones taken back with [undo] stay due, for a tap to pay or skip them.
 */
class AutomaticPaymentsUseCase @Inject constructor(
    private val plannedPaymentRuleRepository: PlannedPaymentRuleRepository,
    private val transactionRepository: TransactionRepository,
    private val dueTransactionsUseCase: DueTransactionsUseCase,
    private val appPreferences: AppPreferences,
    private val dataObserver: DataObserver,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val databaseTransaction: DatabaseTransaction,
) {
    /** Adds what has come due. @return what it added, oldest first, to tell and to take back */
    suspend fun addDue(): List<AutoPaid> {
        val now = timeProvider.utcNow()
        val endOfToday = with(timeConverter) { timeProvider.localDateNow().atEndOfDay().toUTC() }
        val due = plannedPaymentRuleRepository.findAllAutomatic().flatMap { rule ->
            transactionRepository.findAllByRecurringRuleId(rule.id.value)
                .filterNot { it.settled }
                .map { it to rule }
        }
        // Taken back, until paid or skipped: those no longer due are forgotten.
        val declined = appPreferences.declinedAutomaticPayments()
        val stillDeclined = declined.intersect(due.mapTo(HashSet()) { (transaction, _) -> transaction.key() })
        if (stillDeclined != declined) appPreferences.setDeclinedAutomaticPayments(stillDeclined)

        val added = due
            .filter { (transaction, _) -> transaction.time <= endOfToday && transaction.key() !in stillDeclined }
            .sortedBy { (transaction, _) -> transaction.time }
            .mapNotNull { (transaction, rule) ->
                dueTransactionsUseCase.pay(transaction, at = minOf(transaction.time, now))
                    ?.let { AutoPaid(due = transaction, paid = it, rule = rule) }
            }
        if (added.isNotEmpty()) dataObserver.post(DataWriteEvent.TransactionsChanged)
        return added
    }

    /**
     * Takes [added] back: their transactions are due again, a rule removed as it ended with them
     * comes back, and they aren't added again until they are paid or skipped by hand.
     */
    suspend fun undo(added: List<AutoPaid>) {
        if (added.isEmpty()) return
        databaseTransaction.run {
            added.forEach { (due, _, rule) ->
                if (plannedPaymentRuleRepository.findById(rule.id) == null) plannedPaymentRuleRepository.save(rule)
                transactionRepository.save(due)
            }
        }
        val declined = appPreferences.declinedAutomaticPayments()
        appPreferences.setDeclinedAutomaticPayments(declined + added.map { it.due.key() })
        dataObserver.post(DataWriteEvent.TransactionsChanged)
    }

    private fun Transaction.key() = id.value.toString()
}

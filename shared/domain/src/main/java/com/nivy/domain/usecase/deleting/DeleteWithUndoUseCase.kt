package com.nivy.domain.usecase.deleting

import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.AccountValue
import com.nivy.data.model.BudgetId
import com.nivy.data.model.LoanRecordId
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.QuickAddId
import com.nivy.data.model.Simulation
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.TagAssociation
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.AccountValueRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.QuickAddRepository
import com.nivy.data.repository.SimulationRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase.Handled
import com.nivy.domain.usecase.planned.automaticKey
import com.nivy.wallet.utils.AmountKind
import javax.inject.Inject

/**
 * Deletes one thing at once, without a question first, and offers to bring it back as it was. What
 * takes much else with it, as an account, a category, a loan or a tag, asks first instead.
 */
class DeleteWithUndoUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val tagRepository: TagRepository,
    private val plannedPaymentRuleRepository: PlannedPaymentRuleRepository,
    private val dueTransactionsUseCase: DueTransactionsUseCase,
    private val quickAddRepository: QuickAddRepository,
    private val budgetRepository: BudgetRepository,
    private val loanRepository: LoanRepository,
    private val loanTransactionsUseCase: LoanTransactionsUseCase,
    private val simulationRepository: SimulationRepository,
    private val accountRepository: AccountRepository,
    private val accountValueRepository: AccountValueRepository,
    private val appPreferences: AppPreferences,
    private val databaseTransaction: DatabaseTransaction,
    private val undoOffers: UndoOffers,
) {
    /** Deletes the transaction with [id]: a paid one alone, a due one as Skip does, for its plan to go on. */
    suspend fun transaction(id: TransactionId) {
        val transaction = transactionRepository.findById(id) ?: return
        val deleted = databaseTransaction.run {
            if (transaction.settled) {
                withTags(listOf(transaction)).also { transactionRepository.deleteById(id) }
            } else {
                dueTransactionsUseCase.delete(listOf(transaction)).addingThemselves()
            }
        }
        undoOffers.offer(Undoable.DeletedTransaction(transaction)) { dueTransactionsUseCase.takeBack(deleted) }
    }

    /** Deletes the planned payment with [id] and what it has still to pay; what it paid stays. */
    suspend fun plannedPayment(id: PlannedPaymentRuleId) {
        val rule = plannedPaymentRuleRepository.findById(id) ?: return
        val currency = accountRepository.findById(rule.account)?.asset
        val deleted = databaseTransaction.run {
            val unpaid = transactionRepository.findAllByRecurringRuleId(id.value).filterNot { it.settled }
            withTags(unpaid).also {
                plannedPaymentRuleRepository.deleteById(id)
                transactionRepository.deletedByRecurringRuleIdAndNoDateTime(recurringRuleId = id.value)
            }
        }
        undoOffers.offer(Undoable.DeletedPlannedPayment(rule, currency)) {
            databaseTransaction.run {
                plannedPaymentRuleRepository.save(rule)
                dueTransactionsUseCase.takeBack(deleted)
            }
        }
    }

    /** Deletes the quick add with [id]; the transactions it added stay. */
    suspend fun quickAdd(id: QuickAddId) {
        val quickAdd = quickAddRepository.findById(id) ?: return
        quickAddRepository.deleteById(id)
        undoOffers.offer(Undoable.DeletedQuickAdd(quickAdd)) { quickAddRepository.save(quickAdd) }
    }

    /** Deletes the budget with [id]; what was spent on it stays. */
    suspend fun budget(id: BudgetId) {
        // As it is now: changed on its page, the one another page holds may be older.
        val budget = budgetRepository.findAll().find { it.id == id } ?: return
        budgetRepository.deleteById(id)
        undoOffers.offer(Undoable.DeletedBudget(budget)) { budgetRepository.save(budget) }
    }

    /**
     * Deletes the loan's payment with [id], its amount in [currency] and of this [kind], and the transaction it
     * added, if any.
     */
    suspend fun loanPayment(id: LoanRecordId, currency: AssetCode, kind: AmountKind) {
        val record = loanRepository.findRecordById(id) ?: return
        val added = databaseTransaction.run {
            withTags(listOfNotNull(transactionRepository.findLoanRecordTransaction(id.value)))
                .also { loanTransactionsUseCase.deleteRecord(id) }
        }
        undoOffers.offer(Undoable.DeletedLoanPayment(record, currency, kind)) {
            databaseTransaction.run {
                loanRepository.saveRecord(record)
                dueTransactionsUseCase.takeBack(added)
            }
        }
    }

    /** Deletes [simulation] and its items. */
    suspend fun simulation(simulation: Simulation) {
        // A second tap finds it gone, and leaves the first one's offer.
        if (simulationRepository.findAll().none { it.id == simulation.id }) return
        val items = databaseTransaction.run {
            simulationRepository.findItems(simulation.id).also { simulationRepository.deleteById(simulation.id) }
        }
        undoOffers.offer(Undoable.DeletedSimulation(simulation)) {
            databaseTransaction.run {
                simulationRepository.save(simulation)
                items.forEach { simulationRepository.saveItem(it) }
            }
        }
    }

    suspend fun simulationItem(item: SimulationItem) {
        simulationRepository.deleteItemById(item.id)
        undoOffers.offer(Undoable.DeletedSimulationItem(item)) { simulationRepository.saveItem(item) }
    }

    /** Deletes what an investment account was worth on a day, in its [currency]. */
    suspend fun accountValue(value: AccountValue, currency: AssetCode) {
        accountValueRepository.deleteById(value.id)
        undoOffers.offer(Undoable.DeletedAccountValue(value, currency)) { accountValueRepository.save(value) }
    }

    // As [DueTransactionsUseCase.takeBack] brings them back: deleted, they lose their tags.
    private suspend fun withTags(transactions: List<Transaction>): List<Handled> {
        val tags = tagRepository.findByAssociatedId(transactions.map { AssociationId(it.id.value) })
        return transactions.map { transaction ->
            val id = AssociationId(transaction.id.value)
            Handled(
                due = transaction,
                rule = transaction.metadata.recurringRuleId
                    ?.let { plannedPaymentRuleRepository.findById(PlannedPaymentRuleId(it)) },
                tags = tags[id].orEmpty().map { TagAssociation(it.id, id) },
            )
        }.addingThemselves()
    }

    // An automatic payment that was still to add itself does once it's back, unless one taken back before.
    private suspend fun List<Handled>.addingThemselves(): List<Handled> {
        val declined = appPreferences.declinedAutomaticPayments()
        return map { it.copy(addsItself = it.rule?.automatic == true && it.due.automaticKey() !in declined) }
    }
}

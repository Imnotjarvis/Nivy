package com.nivy.transactions

import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getToAccount
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.without
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.AccountValueRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.QuickAddRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.usecase.exchange.BaseCurrencyAmountsUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.navigation.Navigation
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

/** Deletes the page's account, with everything on it, or its category, then goes back. */
class AccountCategoryDeletion @Inject constructor(
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val plannedPaymentRuleRepository: PlannedPaymentRuleRepository,
    private val creditCardRepository: CreditCardRepository,
    private val accountValueRepository: AccountValueRepository,
    private val quickAddRepository: QuickAddRepository,
    private val budgetRepository: BudgetRepository,
    private val baseCurrencyAmountsUseCase: BaseCurrencyAmountsUseCase,
    private val dueTransactionsUseCase: DueTransactionsUseCase,
    private val transaction: DatabaseTransaction,
    private val dataObserver: DataObserver,
    private val undoOffers: UndoOffers,
    private val dispatchers: DispatchersProvider,
    private val nav: Navigation,
) {
    /** The budgets that count nothing but this account, or this category: they're deleted with it. */
    suspend fun budgetsDeletedWith(account: AccountId? = null, category: CategoryId? = null): List<Budget> =
        budgetRepository.findAll().filter { it.without(account, category) == null }

    suspend fun deleteAccount(accountId: UUID) {
        withContext(dispatchers.io) {
            // One database transaction: a deletion cut short leaves the account as it was, its
            // transfers with other accounts included.
            transaction.run {
                val transactions = transactionRepository.findAll()
                keepTransfersWithOtherAccounts(AccountId(accountId), transactions)
                baseCurrencyAmountsUseCase.convertLoansIn(AccountId(accountId))
                // Its own plans first: one that's left when its payments go is another account's.
                plannedPaymentRuleRepository.deleteAllByAccountId(accountId = AccountId(accountId))
                deleteDueOfOtherAccounts(AccountId(accountId), transactions)
                transactionRepository.deleteAllByAccountId(accountId = AccountId(accountId))
                creditCardRepository.deleteAllByAccountId(accountId = AccountId(accountId))
                accountValueRepository.deleteAllByAccountId(accountId = AccountId(accountId))
                quickAddRepository.deleteAllByAccountId(accountId = AccountId(accountId))
                takeOutOfBudgets(account = AccountId(accountId))
                accountRepository.deleteById(AccountId(accountId))
            }
            dataObserver.post(DataWriteEvent.AccountsChanged)
            undoOffers.withdraw()

            nav.back()
        }
    }

    /**
     * The money a transfer with another account moved was paid all the same: the other account keeps
     * it, as an expense when it went to the deleted account and an income when it came from it, with
     * a note naming the deleted account. Left a transfer, it would count for neither account, and the
     * other account's balance would change. One still to come goes: no money moved.
     */
    private suspend fun keepTransfersWithOtherAccounts(deleted: AccountId, transactions: List<Transaction>) {
        val name = accountRepository.findById(deleted)?.name?.value ?: return
        transactions.filterIsInstance<Transfer>()
            .filter { it.settled }
            .mapNotNull { transfer ->
                when (deleted) {
                    transfer.toAccount -> transfer.asExpense(note = "Transfer to $name, a deleted account")
                    transfer.fromAccount -> transfer.asIncome(note = "Transfer from $name, a deleted account")
                    else -> null
                }
            }
            .forEach { transactionRepository.save(it) }
    }

    /**
     * Deletes what's due on the [deleted] account that isn't its own: the transfers into it, and the
     * payments of another account's plan that were moved to it on their page. That plan goes on after
     * them, or ends.
     */
    private suspend fun deleteDueOfOtherAccounts(deleted: AccountId, transactions: List<Transaction>) {
        val due = transactions.filter {
            !it.settled && (it.getFromAccount() == deleted || it.getToAccount() == deleted)
        }
        val plansLeft = due.mapNotNullTo(mutableSetOf()) { it.metadata.recurringRuleId }
            .filter { plannedPaymentRuleRepository.findById(PlannedPaymentRuleId(it)) != null }
        dueTransactionsUseCase.deleteForGood(
            due.filter { it.getToAccount() == deleted || it.metadata.recurringRuleId in plansLeft }
        )
    }

    suspend fun deleteCategory(categoryId: UUID) {
        withContext(dispatchers.io) {
            transaction.run {
                takeOutOfBudgets(category = CategoryId(categoryId))
                categoryRepository.deleteById(CategoryId(categoryId))
            }
            undoOffers.withdraw()

            nav.back()
        }
    }

    private suspend fun takeOutOfBudgets(account: AccountId? = null, category: CategoryId? = null) {
        budgetRepository.findAll().forEach { budget ->
            when (val left = budget.without(account, category)) {
                null -> budgetRepository.deleteById(budget.id)
                budget -> Unit
                else -> budgetRepository.save(left)
            }
        }
    }
}

private fun Transfer.asExpense(note: String): Transaction = Expense(
    id = id,
    title = title,
    description = description.withNote(note),
    category = category,
    time = time,
    settled = settled,
    metadata = metadata,
    value = fromValue,
    account = fromAccount,
)

// It came in the day the transfer was made, not the one a card of the deleted account charges it on.
private fun Transfer.asIncome(note: String): Transaction = Income(
    id = id,
    title = title,
    description = description.withNote(note),
    category = category,
    time = metadata.purchaseDateTime ?: time,
    settled = settled,
    metadata = metadata.copy(purchaseDateTime = null, chargeShift = 0, creditCard = null),
    value = toValue,
    account = toAccount,
)

/** The description, with [note] on a line of its own after it. */
private fun NotBlankTrimmedString?.withNote(note: String): NotBlankTrimmedString =
    NotBlankTrimmedString.unsafe(listOfNotNull(this?.value, note).joinToString("\n"))

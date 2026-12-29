package com.nivy.transaction

import com.nivy.base.Toaster
import com.nivy.base.model.TransactionType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeProvider
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.TransactionId
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.TransactionRepository
import com.nivy.data.repository.mapper.TransactionMapper
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.domain.notification.PaymentNotificationActions
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.domain.usecase.loan.NoLoanExchangeRate
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.ui.R
import com.nivy.wallet.domain.data.CustomExchangeRateState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/** Checks and saves what the editor entered, a copy of it, or the payment of a planned one. */
class TransactionSaving @Inject constructor(
    private val toaster: Toaster,
    private val transactionRepo: TransactionRepository,
    private val transactionMapper: TransactionMapper,
    private val loanTransactionsUseCase: LoanTransactionsUseCase,
    private val creditCardChargeUseCase: CreditCardChargeUseCase,
    private val dueTransactionsUseCase: DueTransactionsUseCase,
    private val paymentNotificationActions: PaymentNotificationActions,
    private val dispatchers: DispatchersProvider,
    private val timeProvider: TimeProvider,
    private val databaseTransaction: DatabaseTransaction,
    private val undoOffers: UndoOffers,
) {
    fun validTransaction(
        scope: CoroutineScope,
        transactionType: TransactionType,
        account: Account?,
        toAccount: Account?,
        amount: Double,
        customExchangeRateState: CustomExchangeRateState,
    ): Boolean {
        if (hasChosenSameSourceAndDestinationAccountToTransfer(transactionType, account, toAccount)) {
            scope.launch {
                toaster.show(R.string.msg_source_account_destination_account_same_for_transfer)
            }
            return false
        }
        if (hasNotChosenAccountToTransfer(transactionType, toAccount)) {
            scope.launch {
                toaster.show(R.string.msg_select_account_to_transfer)
            }
            return false
        }

        if (amount <= 0.0) {
            return false
        }
        if (transactionType == TransactionType.TRANSFER && customExchangeRateState.showCard &&
            customExchangeRateState.exchangeRate == null
        ) {
            scope.launch {
                toaster.show(R.string.msg_enter_exchange_rate)
            }
            return false
        }

        return true
    }

    private fun hasNotChosenAccountToTransfer(transactionType: TransactionType, toAccount: Account?): Boolean {
        return transactionType == TransactionType.TRANSFER && toAccount == null
    }

    private fun hasChosenSameSourceAndDestinationAccountToTransfer(
        transactionType: TransactionType,
        account: Account?,
        toAccount: Account?,
    ): Boolean {
        return transactionType == TransactionType.TRANSFER && toAccount == account
    }

    /**
     * Runs [save] in the background; it returns false when it can't save. Then, or when it fails,
     * the screen says so and stays open with what was entered, instead of closing as if saved.
     * Any failure ends that way, where UserWrites catches only a refused write: nothing typed
     * into the editor is to be lost with it.
     */
    @Suppress("TooGenericExceptionCaught")
    suspend fun trySaving(save: suspend () -> Boolean): Boolean {
        val saved = try {
            withContext(dispatchers.io) { save() }
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: NoLoanExchangeRate) {
            toaster.show(R.string.msg_no_loan_exchange_rate)
            return false
        } catch (e: Exception) {
            Timber.e(e)
            false
        }
        if (!saved) toaster.show(R.string.msg_transaction_not_saved)
        return saved
    }

    /**
     * Saves [draft] on its card's charge date, the one it has or else by the card's days, after its loan,
     * which [loanUpdating] is told about, then runs [afterSave], in one database transaction; false when it
     * isn't a valid transaction. A new one that's the payment of the notification [paymentNotificationId] is
     * kept as such in it too.
     */
    internal suspend fun save(
        draft: TransactionDraft,
        paymentNotificationId: UUID?,
        afterSave: suspend () -> Unit,
        loanUpdating: (Boolean) -> Unit,
    ): Boolean {
        val transaction = draft.toDomain(transactionMapper) ?: return false
        val save: suspend () -> Unit = {
            if (transaction.metadata.loanId != null) {
                loanUpdating(true)
                try {
                    // A loan is of the day it was made, whenever a card charges it.
                    val made = transaction.metadata.purchaseDateTime ?: transaction.time
                    loanTransactionsUseCase.updateFromTransaction(transaction.copy(time = made))
                } finally {
                    loanUpdating(false)
                }
            }
            val dated = if (draft.chargedAt == null) creditCardChargeUseCase.dated(transaction) else transaction
            transactionRepo.save(dated)
            afterSave()
        }
        if (paymentNotificationId == null) {
            databaseTransaction.run(save)
        } else {
            paymentNotificationActions.addedAs(paymentNotificationId, TransactionId(draft.id), save)
        }
        return true
    }

    /**
     * Saves a copy of [draft] as [id], dated now, then [copyTags], and offers to take it back; false when it
     * isn't a valid one.
     */
    internal suspend fun saveCopy(draft: TransactionDraft, id: UUID, copyTags: suspend () -> Unit): Boolean {
        val copy = draft
            .copy(
                id = id,
                dateTime = timeProvider.utcNow(),
                chargedAt = null,
                // Not another payment of the planned rule, nor part of the loan.
                dueDate = null,
                recurringRuleId = null,
                paidFor = null,
                loanId = null,
                loanRecordId = null,
            )
            .toDomain(transactionMapper)
            ?.let { creditCardChargeUseCase.dated(it) }
            ?: return false
        // One database transaction: the copy isn't left without its tags.
        databaseTransaction.run {
            transactionRepo.save(copy)
            copyTags()
        }
        undoOffers.offer(Undoable.Added(copy)) { transactionRepo.deleteById(copy.id) }
        return true
    }

    /**
     * Pays the planned [draft], a transfer bringing [brings]: the paid transaction, or null when there's
     * nothing to pay.
     */
    internal suspend fun pay(draft: TransactionDraft, brings: Double?): TransactionDraft? =
        draft.toDomain(transactionMapper)
            ?.let { dueTransactionsUseCase.pay(it, brings?.let(PositiveDouble::from)?.getOrNull()) }
            ?.toDraft()
}

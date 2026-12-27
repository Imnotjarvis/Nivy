package com.nivy.domain.usecase.planned

import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.TagAssociation
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.wallet.domain.pure.transaction.startOfToday
import com.nivy.wallet.utils.atEndOfDay
import java.time.Instant
import javax.inject.Inject

/**
 * Pays or skips the due transactions that planned payment rules generate, and offers to take it
 * back.
 */
class DueTransactionsUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val plannedPaymentRuleRepository: PlannedPaymentRuleRepository,
    private val tagRepository: TagRepository,
    private val currencyRepository: CurrencyRepository,
    private val accountRepository: AccountRepository,
    private val plannedPaymentsGenerator: PlannedPaymentsGenerator,
    private val creditCardChargeUseCase: CreditCardChargeUseCase,
    private val countedDueUseCase: CountedDueUseCase,
    private val exchangeUseCase: ExchangeUseCase,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val databaseTransaction: DatabaseTransaction,
    private val undoOffers: UndoOffers,
) {
    /**
     * What the planned payments that count from the running month's start, [monthStart], to [to] bring to the
     * balance, in the base currency: nothing by a day that's over.
     */
    suspend fun dueBalance(monthStart: Instant, to: Instant): Double {
        val inBalance = accountRepository.findAll().filter { it.includeInBalance }.map { it.id }.toSet()
        val rates = BaseCurrencyRates(exchangeUseCase, currencyRepository.getBaseCurrency())
        return countedDueUseCase.balanceMovesBy(to, monthStart, startOfToday(timeProvider), inBalance, rates)
            .sumOf { it.amount }
    }

    /**
     * Pays a due [transaction], as [settle] does, and offers to take it back.
     * @param brings what a transfer brings, as its page says; without it, what the day's rate makes of it
     * @return the paid transaction, or null if it was already settled
     * @throws NoTransferExchangeRate when a transfer needs the day's rate and there's none; it stays due.
     */
    suspend fun pay(transaction: Transaction, brings: PositiveDouble? = null): Transaction? {
        val settled = settle(transaction, brings) ?: return null
        undoOffers.offer(Undoable.Paid(settled.paid)) { takeBack(listOf(settled.handled)) }
        return settled.paid
    }

    /**
     * Settles a due [transaction] on its due day, late or on time, so that it counts in the month
     * it was planned for; paid before then, now. A transfer brings what it's said to, or its amount at
     * the day's rate.
     * @return what it became, or null if it was already settled, or skipped, as by a second tap
     * @throws NoTransferExchangeRate as in [pay]
     */
    internal suspend fun settle(transaction: Transaction, brings: PositiveDouble? = null): Settled? {
        if (transaction.settled) return null
        val at = minOf(transaction.time, timeProvider.utcNow())
        // Paid with a credit card, it counts when the card charges it.
        val paid = creditCardChargeUseCase.dated(transaction.bringing(brings).paidAt(at))
        // One database transaction: the payment and what it changes in its rule land together.
        val handled = databaseTransaction.run {
            if (stillDue(listOf(transaction)).isEmpty()) return@run null
            transactionRepository.save(paid)
            afterHandled(transaction, handledUpTo = transaction.time)
        }
        return handled?.let { Settled(paid, it) }
    }

    /** Deletes the due [transactions] without paying them, and offers to bring them back. */
    suspend fun skip(transactions: List<Transaction>) {
        val handled = databaseTransaction.run { delete(stillDue(transactions)) }
        if (handled.isEmpty()) return
        undoOffers.offer(Undoable.Skipped(handled.map { it.due })) { takeBack(handled) }
    }

    /**
     * Deletes the [due] transactions with the account they're on, which can't be taken back. The rules
     * still there that planned them go on after them, or end, as in [skip].
     */
    suspend fun deleteForGood(due: List<Transaction>) {
        delete(due)
    }

    /**
     * Deletes the [due] transactions, skipped, deleted from their page or with their account, which is
     * the same to the rules that planned them: each goes on after them, or ends with its last one.
     * @return what to take back, in one database transaction with what else the caller does
     */
    internal suspend fun delete(due: List<Transaction>): List<Handled> = databaseTransaction.run {
        // Deleted, a transaction takes its tags' links with it.
        val tags = tagRepository.findByAssociatedId(due.map { AssociationId(it.id.value) })
        val lastOfRule = due.groupBy { it.metadata.recurringRuleId }.mapValues { (_, all) -> all.maxOf { it.time } }
        due.map { transaction ->
            val id = AssociationId(transaction.id.value)
            transactionRepository.deleteById(transaction.id)
            afterHandled(transaction, handledUpTo = lastOfRule.getValue(transaction.metadata.recurringRuleId))
                .copy(tags = tags[id].orEmpty().map { TagAssociation(it.id, id) })
        }
    }

    // Those of [transactions] neither paid nor skipped since the page read them: a second tap, before
    // the page shows the first one's change, does nothing.
    private suspend fun stillDue(transactions: List<Transaction>): List<Transaction> {
        val due = transactionRepository.findByIds(transactions.map { it.id })
            .filterNot { it.settled }.mapTo(HashSet()) { it.id }
        return transactions.filter { it.id in due }
    }

    /**
     * Makes what was [handled] due again, as it was: a rule removed as it ended with it comes back,
     * and the occurrences planned after it go, to be planned again. The automatic ones whose day has come aren't added
     * again by themselves until they are paid or skipped by hand, unless they were still to add
     * themselves ([Handled.addsItself]).
     */
    internal suspend fun takeBack(handled: List<Handled>) {
        databaseTransaction.run {
            handled.groupBy { it.rule?.id }.values.forEach { takeBackRule(it) }
            transactionRepository.saveMany(handled.map { it.due })
            tagRepository.associateMany(handled.flatMap { it.tags })
        }
        val endOfToday = with(timeConverter) { timeProvider.localDateNow().atEndOfDay().toUTC() }
        val byHand = handled.filter {
            it.rule?.automatic == true && !it.addsItself && !it.due.settled && it.due.time <= endOfToday
        }
        if (byHand.isNotEmpty()) {
            val declined = appPreferences.declinedAutomaticPayments()
            appPreferences.setDeclinedAutomaticPayments(declined + byHand.map { it.due.automaticKey() })
        }
    }

    // The rule of all the [handled] as it was before the first of them. One changed in between has
    // planned its payments again, and keeps them.
    private suspend fun takeBackRule(handled: List<Handled>) {
        val before = handled.first().rule ?: return
        val planned = handled.flatMap { it.planned }
        val now = plannedPaymentRuleRepository.findById(before.id)
        if (now != null && (planned.isEmpty() || now.plannedUntil != planned.maxOf { it.time })) return
        plannedPaymentRuleRepository.save((now ?: before).copy(plannedUntil = before.plannedUntil))
        planned.forEach { transactionRepository.deleteById(it.id) }
    }

    /**
     * Once a transaction is paid, skipped or deleted, a one-time rule has nothing left to plan, and a
     * recurring one gets more occurrences so that it keeps going, after those [handledUpTo].
     */
    private suspend fun afterHandled(transaction: Transaction, handledUpTo: Instant): Handled {
        val rule = transaction.metadata.recurringRuleId
            ?.let { plannedPaymentRuleRepository.findById(PlannedPaymentRuleId(it)) }
            ?: return Handled(transaction, rule = null)
        if (rule.interval == null) {
            plannedPaymentRuleRepository.deleteById(rule.id)
            return Handled(transaction, rule)
        }
        return Handled(transaction, rule, planned = plannedPaymentsGenerator.topUp(rule, handledUpTo))
    }

    // This transaction, a transfer bringing [amount], or what the day's rate makes of what leaves.
    private suspend fun Transaction.bringing(amount: PositiveDouble?): Transaction = when {
        this !is Transfer -> this
        amount != null -> copy(toValue = toValue.copy(amount = amount))
        else -> exchangeUseCase.convert(fromValue, to = toValue.asset).getOrNull()
            ?.let { copy(toValue = it) }
            ?: throw NoTransferExchangeRate(from = fromValue.asset, to = toValue.asset)
    }

    private fun Transaction.paidAt(time: Instant): Transaction {
        val metadata = metadata.copy(paidForDateTime = this.time)
        return copy(settled = true, time = time, metadata = metadata)
    }

    /** A due transaction [paid], and what to take back. */
    internal data class Settled(val paid: Transaction, val handled: Handled)

    /**
     * A transaction that was [due], paid, skipped or deleted, and what that changed: its [rule] as it was,
     * the occurrences [planned] after it, and the [tags] it lost. An automatic one deleted before the
     * app added it [addsItself] still, once it's back.
     */
    internal data class Handled(
        val due: Transaction,
        val rule: PlannedPaymentRule?,
        val planned: List<Transaction> = emptyList(),
        val tags: List<TagAssociation> = emptyList(),
        val addsItself: Boolean = false,
    )
}

/** How the preferences name an automatic payment taken back. */
internal fun Transaction.automaticKey(): String = id.value.toString()

/** A due transfer can't be paid: there's no exchange rate between its accounts' currencies. */
class NoTransferExchangeRate(from: AssetCode, to: AssetCode) :
    IllegalStateException("No exchange rate from ${from.code} to ${to.code}")

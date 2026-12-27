package com.nivy.domain.usecase.planned

import com.nivy.data.model.AccountId
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromAccount
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.wallet.utils.nivyMinTime
import java.time.Instant
import javax.inject.Inject

/**
 * The planned payments not paid yet, on the day each counts on: the one it has once it's paid on its due
 * day, so that a month, a day or a balance counts it the same before and after. One on a credit card
 * counts on the day the card charges it, with its due day kept as the purchase date.
 *
 * What sums them by month or by day asks here, and so does what adds them to the balance; a list of what's
 * due keeps their due days.
 */
class CountedDueUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val creditCardChargeUseCase: CreditCardChargeUseCase,
) {
    /** Those that count from [from] to [to]. */
    suspend fun due(from: Instant, to: Instant): List<Transaction> =
        creditCardChargeUseCase.oncePaid(unpaidBy(to)).filter { it.time in from..to }

    /**
     * What those that count from [from] on move the balance of the [accounts] in it by up to [to]. A transfer
     * due before then, which its card charges since, has brought what it brings by [from].
     */
    suspend fun balanceMoves(
        from: Instant,
        to: Instant,
        accounts: Set<AccountId>,
        rates: BaseCurrencyRates,
    ): List<DueMove> = balanceMoves(unpaidBy(to), accounts, rates)
        .filter { it.payment.time >= from && it.time <= to }
        .map { it.copy(time = maxOf(it.time, from)) }

    /**
     * What they move the balance of the [accounts] in it by up to [to], in the balance after planned
     * payments: from [monthStart], the running month's start, overdue too; nothing by a day that's over,
     * before [startOfToday]. A range up to now ends today: asked a moment later, what counts by its end is
     * the same.
     */
    suspend fun balanceMovesBy(
        to: Instant,
        monthStart: Instant,
        startOfToday: Instant,
        accounts: Set<AccountId>,
        rates: BaseCurrencyRates,
    ): List<DueMove> =
        if (to.isBefore(startOfToday)) emptyList() else balanceMoves(monthStart, to, accounts, rates)

    /**
     * What the [unpaid] payments move the balance of the [accounts] in it by, as the balance counts them
     * once they're paid on their due days: the incomes and expenses of those accounts, and the transfers
     * that leave them for another one, or reach them from one.
     */
    suspend fun balanceMoves(
        unpaid: List<Transaction>,
        accounts: Set<AccountId>,
        rates: BaseCurrencyRates,
    ): List<DueMove> = creditCardChargeUseCase.oncePaid(unpaid).flatMap { payment ->
        when {
            payment is Transfer -> rates.moves(payment, accounts)
            payment.getFromAccount() in accounts -> listOf(DueMove(payment, payment.time, rates.signed(payment)))
            else -> emptyList()
        }
    }

    // What a [transfer] sends leaves on the day the card charges it, with one, and what it brings arrives on
    // its due day. Between two of the [accounts] on the same day, it moves nothing.
    private suspend fun BaseCurrencyRates.moves(transfer: Transfer, accounts: Set<AccountId>): List<DueMove> {
        val leaves = transfer.time.takeIf { transfer.fromAccount in accounts }
        val arrives = (transfer.metadata.purchaseDateTime ?: transfer.time).takeIf { transfer.toAccount in accounts }
        if (leaves == arrives) return emptyList()
        return listOfNotNull(
            arrives?.let { DueMove(transfer, it, inBase(transfer.toValue)) },
            leaves?.let { DueMove(transfer, it, -inBase(transfer.fromValue)) },
        )
    }

    // Read from the first one: a card can charge a payment months after its due day.
    private suspend fun unpaidBy(to: Instant): List<Transaction> =
        transactionRepository.findAllDueToBetween(nivyMinTime(), to).filter { !it.settled }
}

/**
 * What a planned [payment] moves the balance by once it's paid, and when: the [amount] in the base
 * currency, below zero when it goes out.
 */
data class DueMove(val payment: Transaction, val time: Instant, val amount: Double)

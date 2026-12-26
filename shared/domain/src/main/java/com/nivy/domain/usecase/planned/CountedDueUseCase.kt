package com.nivy.domain.usecase.planned

import com.nivy.data.model.Transaction
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.wallet.utils.nivyMinTime
import java.time.Instant
import javax.inject.Inject

/**
 * The planned payments not paid yet, on the day each counts on: the one it has once it's paid on its due
 * day, so that a month, a day or a balance counts it the same before and after. One on a credit card
 * counts on the day the card charges it, with its due day kept as the purchase date.
 *
 * What sums them by month or by day asks here; a list of what's due keeps their due days.
 */
class CountedDueUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val creditCardChargeUseCase: CreditCardChargeUseCase,
) {
    /** Those that count from [from] to [to]. */
    suspend fun due(from: Instant, to: Instant): List<Transaction> {
        // Read from the first one: a card can charge a payment months after its due day.
        val unpaid = transactionRepository.findAllDueToBetween(nivyMinTime(), to).filter { !it.settled }
        return creditCardChargeUseCase.oncePaid(unpaid).filter { it.time in from..to }
    }

    /**
     * Those that count by [to] in the balance after planned payments: from [monthStart], the running
     * month's start, overdue too; nothing by a day that's over, before [startOfToday]. A range up to now
     * ends today: asked a moment later, what counts by its end is the same.
     */
    suspend fun dueBy(to: Instant, monthStart: Instant, startOfToday: Instant): List<Transaction> =
        if (to.isBefore(startOfToday)) emptyList() else due(monthStart, to)
}

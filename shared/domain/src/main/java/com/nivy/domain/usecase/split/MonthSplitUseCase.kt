package com.nivy.domain.usecase.split

import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.countedInStats
import com.nivy.data.model.leftOutOfStats
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.spending.leftOutFlow
import com.nivy.domain.usecase.spending.toFlow
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.days
import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.domain.pure.split.Move
import com.nivy.wallet.domain.pure.split.monthSplit
import com.nivy.wallet.domain.pure.split.splitLeftOut
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * The [MonthSplit] of the month a range covers, from the salary and what's set aside in the
 * settings, and from the month's transactions.
 */
class MonthSplitUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val exchangeUseCase: ExchangeUseCase,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * The split of the month [range] covers. [paid] are the transactions paid in it, of every
     * account, as Budgets already read them; the planned ones still due in it are read here, and so
     * are the transfers made in it, which the investments count, and the incomes received for it.
     * [months] is how much of a month the range is, less than 1 for one a period cuts: it has the
     * salary and what's set aside that many times. With the salary taken from each month's income,
     * it's what comes in for the range, received or still planned: one planned by when it was due.
     * A transaction left out of the statistics counts in none of it: the split says what those
     * would have counted, [MonthSplit.leftOut].
     */
    suspend fun split(
        range: ClosedTimeRange,
        paid: List<Transaction>,
        accounts: List<Account>,
        categories: List<Category>,
        baseCurrency: String,
        months: Double = 1.0,
    ): MonthSplit = withContext(dispatchers.io) {
        lookups(accounts, categories, baseCurrency).split(range, read(range, paid), months)
    }

    /**
     * The splits of [months], whole ones that follow each other, each as [split] splits it. What
     * they're split from is read once for all of them: reading a month's transfers and its incomes
     * goes through every transaction there is.
     */
    suspend fun splits(
        months: List<ClosedTimeRange>,
        accounts: List<Account>,
        categories: List<Category>,
        baseCurrency: String,
    ): List<MonthSplit> = withContext(dispatchers.io) {
        if (months.isEmpty()) return@withContext emptyList()
        val all = ClosedTimeRange(months.first().from, months.last().to)
        val read = read(all, paid = transactionRepository.findAllBetween(all.from, all.to))
        val lookups = lookups(accounts, categories, baseCurrency)
        months.map { lookups.split(it, read.within(it), months = 1.0) }
    }

    private fun lookups(accounts: List<Account>, categories: List<Category>, baseCurrency: String) = Lookups(
        rates = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(baseCurrency)),
        accounts = accounts.associateBy { it.id },
        categories = categories.associateBy { it.id },
    )

    // What a split of [range] is worked out from, its [paid] transactions read already.
    private suspend fun read(range: ClosedTimeRange, paid: List<Transaction>) = Read(
        paid = paid.filter { it.settled },
        due = transactionRepository.findAllDueToBetween(range.from, range.to).filter { !it.settled },
        made = transactionRepository.findAllTransfersMadeBetween(range.from, range.to).filter { it.settled },
        received = transactionRepository.findAllIncomesPaidForBetween(range.from, range.to).filter { it.settled },
    )

    // The split of [range], [months] of a month, from what's [read] of it.
    private suspend fun Lookups.split(range: ClosedTimeRange, read: Read, months: Double): MonthSplit {
        val due = read.due
        // What comes in, but a loan's money: it's borrowed, not earned.
        val incomes = (read.received + due).filterIsInstance<Income>()
            .filter { it.metadata.loanId == null && it.metadata.loanRecordId == null }
        return monthSplit(
            salary = appPreferences.salary() * months,
            setAside = (appPreferences.settings()?.bufferAmount ?: 0.0) * months,
            days = range.days(timeConverter),
            today = timeProvider.localDateNow(),
            paid = flows(read.paid),
            due = flows(due.filterIsInstance<Expense>()),
            moves = moves(read.made.countedInStats()),
            planned = moves(due.countedInStats()),
            setAsideShare = appPreferences.setAsideShare(),
            fromIncome = appPreferences.salaryFromIncome(),
            incomes = flows(incomes),
            // What those left out of the statistics would have counted, for the tab to say.
            leftOut = splitLeftOut(
                paid = leftOutFlows(read.paid),
                due = leftOutFlows(due.filterIsInstance<Expense>()),
                incomes = leftOutFlows(incomes),
                moves = moves(read.made.leftOutOfStats()),
                planned = moves(due.leftOutOfStats()),
            ),
        )
    }

    // The non-transfer transactions as flows in the base currency, those without a rate left out, and
    // those left out of the statistics.
    private suspend fun Lookups.flows(transactions: List<Transaction>): List<Flow> =
        transactions.mapNotNull { it.toFlow(rates, timeConverter, categories, accounts) }

    // The flows the non-transfer transactions left out of the statistics would have been.
    private suspend fun Lookups.leftOutFlows(transactions: List<Transaction>): List<Flow> =
        transactions.mapNotNull { it.leftOutFlow(rates, timeConverter, categories, accounts) }

    // The transfers among the transactions, in the order they were made.
    private suspend fun Lookups.moves(transactions: List<Transaction>): List<Move> =
        transactions.filterIsInstance<Transfer>().sortedBy { it.time }.map {
            Move(
                from = accounts[it.fromAccount],
                to = accounts[it.toAccount],
                sent = rates.inBaseOrNull(it.fromValue),
                received = rates.inBaseOrNull(it.toValue),
            )
        }

    // The transactions a range is split from: [paid] and still [due] in it, the transfers [made] in it,
    // and the incomes [received] for it.
    private class Read(
        val paid: List<Transaction>,
        val due: List<Transaction>,
        // What's moved to investments counts in the month it was made: one paid with a card is dated
        // when the card charges it, a month later or more, as the statement falls.
        val made: List<Transaction>,
        // One planned counts in the month it was due, received or not: marked received, it's dated
        // the day it was.
        val received: List<Transaction>,
    ) {
        /** Those of [month] alone, each by the date it was read by. */
        fun within(month: ClosedTimeRange): Read {
            val times = month.from..month.to
            return Read(
                paid = paid.filter { it.time in times },
                due = due.filter { it.time in times },
                made = made.filter { (it.metadata.purchaseDateTime ?: it.time) in times },
                received = received.filter { (it.metadata.paidForDateTime ?: it.time) in times },
            )
        }
    }

    // What the transactions are read with: the rates to the base currency, the accounts and categories by id.
    private class Lookups(
        val rates: BaseCurrencyRates,
        val accounts: Map<AccountId, Account>,
        val categories: Map<CategoryId, Category>,
    )
}

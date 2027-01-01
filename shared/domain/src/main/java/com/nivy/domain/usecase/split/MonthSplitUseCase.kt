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
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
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
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val currencyRepository: CurrencyRepository,
    private val countedDueUseCase: CountedDueUseCase,
    private val exchangeUseCase: ExchangeUseCase,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * The split of the month [range] covers. [paid] are the transactions paid in it, of every
     * account, as Budgets already read them; the planned ones still due that count in it are read
     * here, and so are the transfers made or due in it, which the investments count, and the incomes
     * received for it. With the salary taken from each month's income, it's what comes in for the
     * month, received or still planned: one planned by when it was due. A transaction left out of the
     * statistics counts in none of it: the split says what those would have counted,
     * [MonthSplit.leftOut].
     */
    suspend fun split(range: ClosedTimeRange, paid: List<Transaction>): MonthSplit =
        splits(listOf(MonthPart(range)), paid).single()

    /**
     * The splits of [parts], which follow each other, each as [split] splits a month: one a period
     * cuts has its share of the salary and of what's set aside. [paid] are the transactions paid in
     * all of them. What else they're split from is read once too: reading a month's transfers and its
     * incomes goes through every transaction there is.
     */
    suspend fun splits(
        parts: List<MonthPart>,
        paid: List<Transaction>,
    ): List<MonthSplit> = withContext(dispatchers.io) {
        if (parts.isEmpty()) return@withContext emptyList()
        val from = parts.first().dates.from
        val to = parts.last().dates.to
        val read = Read(
            paid = paid.filter { it.settled },
            due = countedDueUseCase.due(from, to),
            planned = transactionRepository.findAllDueToBetween(from, to).filter { !it.settled },
            made = transactionRepository.findAllTransfersMadeBetween(from, to).filter { it.settled },
            received = transactionRepository.findAllIncomesPaidForBetween(from, to).filter { it.settled },
        )
        val lookups = Lookups(
            rates = BaseCurrencyRates(exchangeUseCase, currencyRepository.getBaseCurrency()),
            accounts = accountRepository.findAll().associateBy { it.id },
            categories = categoryRepository.findAll().associateBy { it.id },
        )
        parts.map { lookups.split(it, read.within(it.dates)) }
    }

    // The split of [part], from what's [read] of it.
    private suspend fun Lookups.split(part: MonthPart, read: Read): MonthSplit {
        val due = read.due
        // What comes in, but a loan's money: it's borrowed, not earned.
        val incomes = (read.received + due).filterIsInstance<Income>()
            .filter { it.metadata.loanId == null && it.metadata.loanRecordId == null }
        return monthSplit(
            salary = appPreferences.salary() * part.share,
            setAside = (appPreferences.settings()?.bufferAmount ?: 0.0) * part.share,
            days = part.dates.days(timeConverter),
            today = timeProvider.localDateNow(),
            paid = flows(read.paid),
            due = flows(due.filterIsInstance<Expense>()),
            moves = moves(read.made.countedInStats()),
            planned = moves(read.planned.countedInStats()),
            setAsideShare = appPreferences.setAsideShare(),
            fromIncome = appPreferences.salaryFromIncome(),
            incomes = flows(incomes),
            // What those left out of the statistics would have counted, for the tab to say.
            leftOut = splitLeftOut(
                paid = leftOutFlows(read.paid),
                due = leftOutFlows(due.filterIsInstance<Expense>()),
                incomes = leftOutFlows(incomes),
                moves = moves(read.made.leftOutOfStats()),
                planned = moves(read.planned.leftOutOfStats()),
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

    // The transactions months are split from: [paid] in them and still [due], counting in them, the transfers
    // [planned] and [made] in them, and the incomes [received] for them.
    private class Read(
        val paid: List<Transaction>,
        val due: List<Transaction>,
        // What's moved to investments counts in the month it's due, and then made: one paid with a card is
        // dated when the card charges it, a month later or more, as the statement falls.
        val planned: List<Transaction>,
        val made: List<Transaction>,
        // One planned counts in the month it was due, received or not: marked received, it's dated
        // the day it was.
        val received: List<Transaction>,
    ) {
        /** Those in [dates] alone, each by the date it was read by. */
        fun within(dates: ClosedTimeRange): Read {
            val times = dates.from..dates.to
            return Read(
                paid = paid.filter { it.time in times },
                due = due.filter { it.time in times },
                planned = planned.filter { it.time in times },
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

/** A month to split, or the part of one a period has: its [dates], and how much of a month they are, [share]. */
data class MonthPart(val dates: ClosedTimeRange, val share: Double = 1.0)

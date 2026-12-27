package com.nivy.transactions

import androidx.compose.ui.graphics.toArgb
import com.nivy.base.resource.ResourceProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.countedInStats
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.RedLight
import com.nivy.domain.usecase.transaction.TransactionsIncomeExpenseUseCase
import com.nivy.ui.R
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.chartDays
import com.nivy.wallet.data.model.monthBefore
import com.nivy.wallet.domain.pure.transaction.expenses
import com.nivy.wallet.domain.pure.transaction.incomes
import com.nivy.wallet.domain.pure.transaction.totalKind
import com.nivy.wallet.utils.AmountKind
import kotlinx.collections.immutable.toImmutableList
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/** Reads a category's totals, history and due transactions in the period, for its page to show at once. */
class CategoryPeriodLoader @Inject constructor(
    private val periodState: PeriodState,
    private val categoryLogic: CategoryTransactionsLogic,
    private val transactionsIncomeExpenseUseCase: TransactionsIncomeExpenseUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val resourceProvider: ResourceProvider,
) {
    /**
     * The [page] of [pageCategory], or without one that of the transactions without a category, in the
     * accounts listed, in all of them when none is. A budget's slice gives its transactions in the period,
     * [given], and a search's or a report's those it found: any other page reads them. Those found are of no
     * one period, [withoutPeriod]: the page then has no chart, and nothing due.
     */
    internal suspend fun forCategory(
        page: PageContent,
        pageCategory: Category?,
        accountFilterList: List<UUID>,
        given: List<Transaction> = emptyList(),
        withoutPeriod: Boolean = false,
    ): PageContent {
        val filter = accountFilterList.toSet()
        val period = requireNotNull(page.period)
        val range = period.toRange(periodState.startDayOfMonth, timeConverter, timeProvider)

        // The transactions in the period, read once: the totals, history and chart all come from them.
        val inPeriod = if (given.isEmpty()) {
            categoryLogic.inPeriod(pageCategory, range, filter)
        } else {
            categoryLogic.among(given, pageCategory, filter)
        }
        val content = page.copy(
            initWithTransactions = page.initWithTransactions || given.isNotEmpty(),
            category = pageCategory,
            balance = categoryLogic.balanceOf(inPeriod),
            income = categoryLogic.countedTotal(inPeriod.filterIsInstance<Income>()),
            expenses = categoryLogic.countedTotal(inPeriod.filterIsInstance<Expense>()),
            history = categoryLogic.withDateDividers(inPeriod).toImmutableList(),
        )
        if (withoutPeriod) return content
        return content.copy(
            chart = chartOf(period, range, inPeriod) { categoryLogic.inPeriod(pageCategory, it, filter) },
            upcoming = dueOf(categoryLogic.upcoming(pageCategory, range, filter), categoryLogic::dueTotal),
            overdue = dueOf(categoryLogic.overdue(pageCategory, range, filter), categoryLogic::dueTotal),
        )
    }

    /** The [page] of the [transactions] that moved money between the accounts listed: nothing due is on it. */
    internal suspend fun forAccountTransfers(
        page: PageContent,
        accountFilterList: List<UUID>,
        transactions: List<Transaction>,
    ): PageContent {
        val accountFilterIdSet = accountFilterList.toHashSet()
        val moved = categoryLogic.asTheyAreNow(transactions)
        val trans = moved.filter {
            it is Transfer && it.category == null && (
                    it.fromAccount.value in accountFilterIdSet || it.toAccount.value in accountFilterIdSet
                    )
        }

        val historyIncomeExpense = transactionsIncomeExpenseUseCase.incomeExpense(
            transactions = trans,
            accounts = accountFilterList.mapNotNull { accID -> page.accounts.find { it.id.value == accID } },
            baseCurrency = page.baseCurrency
        )
        val income = historyIncomeExpense.transferIncome.toDouble()
        val expenses = historyIncomeExpense.transferExpense.toDouble()

        return page.copy(
            initWithTransactions = true,
            category = Category(
                name = NotBlankTrimmedString.unsafe(resourceProvider.getString(R.string.account_transfers)),
                color = ColorInt(RedLight.toArgb()),
                icon = IconAsset.unsafe("transfer"),
                id = CategoryId(UUID.randomUUID()),
                orderNum = 0.0,
            ),
            balance = income - expenses,
            income = income,
            expenses = expenses,
            history = categoryLogic.withDateDividers(moved).toImmutableList(),
        )
    }

    /**
     * The chart of the [now] transactions in the [period]'s [range], over what moved in the period
     * before, which [before] reads: a month's is the month before, and what of it counts, as Expenses
     * has them. None before a period that starts at the first transaction. Where all that came in, or
     * all that went out, in either of the two says a balance, so does how much more it is than the other.
     */
    private suspend fun chartOf(
        period: TimePeriod,
        range: FromToTimeRange,
        now: List<Transaction>,
        before: suspend (FromToTimeRange) -> List<Transaction>,
    ): PeriodChart? {
        val day = { time: Instant -> with(timeConverter) { time.toLocalDate() } }
        val flows = categoryLogic.flows(now, day)
        val today = timeProvider.localDateNow()
        val days = range.chartDays(flows.minOfOrNull { it.day }, today, timeConverter) ?: return null
        val startDay = periodState.startDayOfMonth
        val month = monthBefore(period, startDay, timeConverter, timeProvider)
        val daysBefore = month?.whole?.chartDays(first = null, today, timeConverter) ?: periodBefore(days, startDay)
        val then = if (range.from != null) before(daysBefore.toTimeRange(timeConverter)) else null
        val earlier = then?.let { daysBefore to categoryLogic.flows(it, day) }
        val counted = listOfNotNull(now, then).map { it.countedInStats() }
        fun kindOf(side: (List<Transaction>) -> List<Transaction>, kind: AmountKind) =
            if (counted.any { side(it).totalKind(kind) == AmountKind.Mixed }) AmountKind.Mixed else kind

        return categoryChart(days, today, flows, earlier, sameDay = month?.let { day(it.then.to()) })?.copy(
            incomeKind = kindOf(::incomes, AmountKind.Income),
            expensesKind = kindOf(::expenses, AmountKind.Spending),
        )
    }
}

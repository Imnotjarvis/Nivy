package com.nivy.transactions

import androidx.compose.runtime.MutableDoubleState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.resource.ResourceProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.RedLight
import com.nivy.navigation.BudgetPage
import com.nivy.domain.usecase.transaction.TransactionsIncomeExpenseUseCase
import com.nivy.ui.R
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.chartDays
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.utils.ioThread
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/** Loads a category's totals, history and due transactions in the period into the page's state. */
class CategoryPeriodLoader @Inject constructor(
    private val periodState: PeriodState,
    private val categoryLogic: CategoryTransactionsLogic,
    private val transactionsIncomeExpenseUseCase: TransactionsIncomeExpenseUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val resourceProvider: ResourceProvider,
) {
    /**
     * The page of [pageCategory], or without one that of the transactions without a category, in the
     * accounts listed, in all of them when none is. A pie chart's slice gives its transactions in the
     * period, [given]: any other page reads them.
     */
    internal suspend fun initForCategory(
        state: CategoryLoadState,
        pageCategory: Category?,
        accountFilterList: List<UUID>,
        given: List<Transaction> = emptyList(),
    ) = with(state) {
        val filter = accountFilterList.toSet()
        category.value = pageCategory
        val range = period.value.toRange(periodState.startDayOfMonth, timeConverter, timeProvider)

        // The transactions in the period, read once: the totals, history and chart all come from them.
        val inPeriod = if (given.isEmpty()) {
            ioThread { categoryLogic.inPeriod(pageCategory, range, filter) }
        } else {
            initWithTransactions.value = true
            ioThread { categoryLogic.among(given, pageCategory, filter) }
        }
        balance.doubleValue = ioThread { categoryLogic.balanceOf(inPeriod) }
        income.doubleValue = ioThread { categoryLogic.countedTotal(inPeriod.filterIsInstance<Income>()) }
        expenses.doubleValue = ioThread { categoryLogic.countedTotal(inPeriod.filterIsInstance<Expense>()) }
        history.value = ioThread { categoryLogic.withDateDividers(inPeriod).toImmutableList() }
        chart.value = ioThread { chartOf(range, inPeriod) { categoryLogic.inPeriod(pageCategory, it, filter) } }

        setDue(
            upcoming = ioThread { categoryLogic.upcoming(pageCategory, range, filter) },
            overdue = ioThread { categoryLogic.overdue(pageCategory, range, filter) },
            total = categoryLogic::dueTotal,
        )
    }

    internal suspend fun initForAccountTransfersCategory(
        state: CategoryLoadState,
        accountFilterList: List<UUID>,
        transactions: List<Transaction>,
    ) = with(state) {
        initWithTransactions.value = true
        val accountTransferCategory = Category(
            name = NotBlankTrimmedString.unsafe(resourceProvider.getString(R.string.account_transfers)),
            color = ColorInt(RedLight.toArgb()),
            icon = IconAsset.unsafe("transfer"),
            id = CategoryId(UUID.randomUUID()),
            orderNum = 0.0,
        )
        category.value = accountTransferCategory
        chart.value = null
        val accountFilterIdSet = accountFilterList.toHashSet()
        val moved = ioThread { categoryLogic.asTheyAreNow(transactions) }
        val trans = moved.filter {
            it is Transfer && it.category == null && (
                    it.fromAccount.value in accountFilterIdSet || it.toAccount.value in accountFilterIdSet
                    )
        }

        val historyIncomeExpense = transactionsIncomeExpenseUseCase.incomeExpense(
            transactions = trans,
            accounts = accountFilterList.mapNotNull { accID -> accounts.value.find { it.id.value == accID } },
            baseCurrency = baseCurrency.value
        )

        income.doubleValue = historyIncomeExpense.transferIncome.toDouble()
        expenses.doubleValue = historyIncomeExpense.transferExpense.toDouble()
        balance.doubleValue = income.doubleValue - expenses.doubleValue
        history.value = categoryLogic.withDateDividers(moved).toImmutableList()
        // Money moved between the accounts: nothing due is listed, nor left from another page.
        setDue(upcoming = emptyList(), overdue = emptyList(), total = categoryLogic::dueTotal)
    }

    /**
     * The chart of the [now] transactions in the period's [range], over what moved in the period
     * before, which [before] reads; none before a period that starts at the first transaction.
     */
    private suspend fun chartOf(
        range: FromToTimeRange,
        now: List<Transaction>,
        before: suspend (FromToTimeRange) -> List<Transaction>,
    ): PeriodChart? {
        val day = { time: Instant -> with(timeConverter) { time.toLocalDate() } }
        val flows = categoryLogic.flows(now, day)
        val today = timeProvider.localDateNow()
        val days = range.chartDays(flows.minOfOrNull { it.day }, today, timeConverter) ?: return null
        val earlier = periodBefore(days).takeIf { range.from != null }?.let { beforeDays ->
            beforeDays to categoryLogic.flows(before(beforeDays.toTimeRange(timeConverter)), day)
        }
        return categoryChart(days, today, flows, earlier)
    }
}

/** The view model's own state that loading a category, or an account's due transactions, fills in. */
internal class CategoryLoadState(
    val period: State<TimePeriod>,
    val baseCurrency: State<String>,
    val accounts: State<ImmutableList<Account>>,
    val category: MutableState<Category?>,
    val initWithTransactions: MutableState<Boolean>,
    val balance: MutableDoubleState,
    val income: MutableDoubleState,
    val expenses: MutableDoubleState,
    val history: MutableState<ImmutableList<TransactionHistoryItem>>,
    val upcoming: MutableState<ImmutableList<Transaction>>,
    val upcomingIncome: MutableDoubleState,
    val upcomingExpenses: MutableDoubleState,
    val overdue: MutableState<ImmutableList<Transaction>>,
    val overdueIncome: MutableDoubleState,
    val overdueExpenses: MutableDoubleState,
    val chart: MutableState<PeriodChart?>,
) {
    /**
     * The due transactions the page lists, and what they bring in and take out, as [total] adds them up.
     * Written together, once added up: until then, a payment moved from one list to the other was in both.
     */
    suspend fun setDue(
        upcoming: List<Transaction>,
        overdue: List<Transaction>,
        total: suspend (List<Transaction>) -> Double,
    ) {
        val upcomingIn = total(upcoming.filterIsInstance<Income>())
        val upcomingOut = total(upcoming.filterIsInstance<Expense>())
        val overdueIn = total(overdue.filterIsInstance<Income>())
        val overdueOut = total(overdue.filterIsInstance<Expense>())
        this.upcoming.value = upcoming.toImmutableList()
        upcomingIncome.doubleValue = upcomingIn
        upcomingExpenses.doubleValue = upcomingOut
        this.overdue.value = overdue.toImmutableList()
        overdueIncome.doubleValue = overdueIn
        overdueExpenses.doubleValue = overdueOut
    }
}

/** The period a budget's page covers, which pages opened from it keep to: its range. */
internal fun BudgetPage.period() = TimePeriod(fromToRange = FromToTimeRange(range.from, range.to))

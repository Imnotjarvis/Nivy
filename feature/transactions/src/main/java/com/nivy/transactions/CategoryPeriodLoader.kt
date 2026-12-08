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
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.RedLight
import com.nivy.navigation.BudgetPage
import com.nivy.domain.usecase.transaction.TransactionsIncomeExpenseUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.ui.R
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.chartDays
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.utils.computationThread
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
    private val transactionsWithDateDividersUseCase: TransactionsWithDateDividersUseCase,
    private val transactionsIncomeExpenseUseCase: TransactionsIncomeExpenseUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val resourceProvider: ResourceProvider,
) {
    internal suspend fun initForCategory(
        state: CategoryLoadState,
        pageCategory: Category,
        accountFilterList: List<UUID>,
    ) = with(state) {
        val accountFilterSet = accountFilterList.toSet()
        category.value = pageCategory
        val range = period.value.toRange(periodState.startDayOfMonth, timeConverter, timeProvider)

        // The category's transactions in the period, read once: its totals, history and chart all come from them.
        val inPeriod = ioThread { categoryLogic.byCategory(pageCategory, range, accountFilterSet) }

        balance.doubleValue = ioThread { categoryLogic.balanceOf(inPeriod) }

        income.doubleValue = ioThread {
            categoryLogic.calculateCategoryIncome(incomeTransaction = inPeriod.filterIsInstance<Income>())
        }

        expenses.doubleValue = ioThread {
            categoryLogic.calculateCategoryExpenses(expenseTransactions = inPeriod.filterIsInstance<Expense>())
        }

        history.value = ioThread { categoryLogic.withDateDividers(inPeriod).toImmutableList() }

        chart.value = ioThread {
            chartOf(range, inPeriod) { categoryLogic.byCategory(pageCategory, it, accountFilterSet) }
        }

        loadDue(pageCategory, range, accountFilterSet)
    }

    internal suspend fun initForCategoryWithTransactions(
        state: CategoryLoadState,
        pageCategory: Category,
        accountFilterList: List<UUID>,
        transactions: List<Transaction>,
    ) = with(state) {
        val categoryId = pageCategory.id.value
        computationThread {
            initWithTransactions.value = true

            val trans = transactions.filter {
                it !is Transfer && it.category?.value == categoryId
            }

            val accountFilterSet = accountFilterList.toSet()
            category.value = pageCategory
            val range =
                period.value.toRange(periodState.startDayOfMonth, timeConverter, timeProvider)

            val incomeTrans = transactions.filter {
                it is Income && it.category?.value == categoryId
            }

            val expenseTrans = transactions.filter {
                it is Expense && it.category?.value == categoryId
            }

            balance.doubleValue = ioThread {
                categoryLogic.calculateCategoryBalance(
                    pageCategory,
                    range,
                    accountFilterSet,
                    transactions = trans
                )
            }

            income.doubleValue = ioThread {
                categoryLogic.calculateCategoryIncome(
                    incomeTransaction = incomeTrans,
                    accountFilterSet = accountFilterSet
                )
            }

            expenses.doubleValue = ioThread {
                categoryLogic.calculateCategoryExpenses(
                    expenseTransactions = expenseTrans,
                    accountFilterSet = accountFilterSet
                )
            }

            history.value = ioThread {
                categoryLogic.historyByCategoryAccountWithDateDividers(
                    pageCategory,
                    range,
                    accountFilterSet = accountFilterList.toSet(),
                    transactions = trans
                ).toImmutableList()
            }

            chart.value = ioThread {
                chartOf(range, categoryLogic.byCategory(pageCategory, range, accountFilterSet, trans)) {
                    categoryLogic.byCategory(pageCategory, it, accountFilterSet)
                }
            }

            loadDue(pageCategory, range, accountFilterSet)
        }
    }

    internal suspend fun initForUnspecifiedCategory(state: CategoryLoadState) = with(state) {
        val range = period.value.toRange(periodState.startDayOfMonth, timeConverter, timeProvider)

        balance.doubleValue = ioThread {
            categoryLogic.calculateUnspecifiedBalance(range)
        }

        income.doubleValue = ioThread {
            categoryLogic.calculateUnspecifiedIncome(range)
        }

        expenses.doubleValue = ioThread {
            categoryLogic.calculateUnspecifiedExpenses(range)
        }

        history.value = ioThread {
            categoryLogic.historyUnspecified(range).toImmutableList()
        }

        chart.value = ioThread { chartOf(range, categoryLogic.unspecified(range)) { categoryLogic.unspecified(it) } }

        // Upcoming
        upcomingIncome.doubleValue = ioThread {
            categoryLogic.calculateUpcomingIncomeUnspecified(range)
        }

        upcomingExpenses.doubleValue = ioThread {
            categoryLogic.calculateUpcomingExpensesUnspecified(range)
        }

        upcoming.value = ioThread {
            categoryLogic.upcomingUnspecified(range).toImmutableList()
        }

        // Overdue
        overdueIncome.doubleValue = ioThread {
            categoryLogic.calculateOverdueIncomeUnspecified(range)
        }

        overdueExpenses.doubleValue = ioThread {
            categoryLogic.calculateOverdueExpensesUnspecified(range)
        }

        overdue.value = ioThread { categoryLogic.overdueUnspecified(range).toImmutableList() }
    }

    /** A pie chart's "Unspecified" slice: its transactions without a category, in its accounts. */
    internal suspend fun initForUnspecifiedWithTransactions(
        state: CategoryLoadState,
        accountFilterList: List<UUID>,
        transactions: List<Transaction>,
    ) = with(state) {
        initWithTransactions.value = true
        val accountFilterSet = accountFilterList.toSet()
        val trans = transactions.filter { it !is Transfer && it.category == null }

        income.doubleValue = categoryLogic.calculateCategoryIncome(
            incomeTransaction = trans.filterIsInstance<Income>(),
            accountFilterSet = accountFilterSet,
        )
        expenses.doubleValue = categoryLogic.calculateCategoryExpenses(
            expenseTransactions = trans.filterIsInstance<Expense>(),
            accountFilterSet = accountFilterSet,
        )
        balance.doubleValue = income.doubleValue - expenses.doubleValue
        history.value = transactionsWithDateDividersUseCase.withDateDividers(
            baseCurrency = baseCurrency.value,
            transactions = trans.filter {
                it.settled && (accountFilterSet.isEmpty() || it.getFromAccount().value in accountFilterSet)
            }
        ).toImmutableList()
        val range = period.value.toRange(periodState.startDayOfMonth, timeConverter, timeProvider)
        val inAccounts = trans.filter { accountFilterSet.isEmpty() || it.getFromAccount().value in accountFilterSet }
        chart.value = ioThread { chartOf(range, inAccounts) { categoryLogic.unspecified(it, accountFilterSet) } }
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
        val trans = transactions.filter {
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
        history.value = transactionsWithDateDividersUseCase.withDateDividers(
            baseCurrency = baseCurrency.value,
            transactions = transactions.filter { it.settled }
        ).toImmutableList()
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

    /**
     * The category's upcoming and overdue transactions in [range], of the [accounts] (all of them
     * when empty), and their totals.
     */
    private suspend fun CategoryLoadState.loadDue(category: Category, range: FromToTimeRange, accounts: Set<UUID>) {
        val upcomingList = ioThread { categoryLogic.upcomingByCategory(category, range, accounts) }
        upcomingIncome.doubleValue = categoryLogic.dueTotal(upcomingList.filterIsInstance<Income>())
        upcomingExpenses.doubleValue = categoryLogic.dueTotal(upcomingList.filterIsInstance<Expense>())
        upcoming.value = upcomingList.toImmutableList()

        val overdueList = ioThread { categoryLogic.overdueByCategory(category, range, accounts) }
        overdueIncome.doubleValue = categoryLogic.dueTotal(overdueList.filterIsInstance<Income>())
        overdueExpenses.doubleValue = categoryLogic.dueTotal(overdueList.filterIsInstance<Expense>())
        overdue.value = overdueList.toImmutableList()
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
)

/** The period a budget's page covers, which pages opened from it keep to: its range. */
internal fun BudgetPage.period() = TimePeriod(fromToRange = FromToTimeRange(range.from, range.to))

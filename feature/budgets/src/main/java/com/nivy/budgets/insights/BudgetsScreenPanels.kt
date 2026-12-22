package com.nivy.budgets.insights

import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.budgets.buckets.CarryLines
import com.nivy.budgets.buckets.carryLines
import com.nivy.budgets.buckets.runningMonth
import com.nivy.budgets.range.BudgetRange
import com.nivy.budgets.range.BudgetRangeUseCase
import com.nivy.data.insights.PanelKind
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.insights.ReadyPanel
import com.nivy.wallet.ui.insights.ScreenPanel
import com.nivy.wallet.ui.insights.ScreenPanels
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.time.YearMonth
import javax.inject.Inject

/**
 * The Budgets tab's panels in Insights' answers: the running month's spending money left, with what
 * earlier months carry into it, and, over the months asked, where the salary went and what its
 * buckets built up. All three are worked out as the tab works them out, and each is there while the
 * tab has it to show.
 */
class BudgetsScreenPanels @Inject constructor(
    private val budgetRangeUseCase: BudgetRangeUseCase,
    private val monthSplitUseCase: MonthSplitUseCase,
    private val carriedOverUseCase: CarriedOverUseCase,
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
) : ScreenPanels {
    override val panels: List<ScreenPanel<*>> = listOf(SpendingLeft, SalaryBars, BucketsHeld)

    override suspend fun ready(asked: PanelsAsked): List<ReadyPanel> {
        val fromIncome = appPreferences.salaryFromIncome()
        // Without a salary, set or from the income, there are no buckets, nor anything to read.
        if (!fromIncome && appPreferences.salary() <= 0) return emptyList()
        val accounts = accountRepository.findAll()
        val categories = categoryRepository.findAll()
        val month = split(asked, accounts, categories)
        val carry = carry(month, asked, accounts, categories)
        val months = range(asked, accounts, categories)
        val startDay = asked.startDayOfMonth
        return listOfNotNull(
            spendingLeftShown(month, asked.currency, carry)?.let(SpendingLeft::ready),
            months?.let { salaryBarsShown(it, asked.currency, startDay, fromIncome) }?.let(SalaryBars::ready),
            months?.let { bucketsHeldShown(it, asked.currency, startDay) }?.let(BucketsHeld::ready),
        )
    }

    // The running month split into its buckets, as the tab splits it.
    private suspend fun split(asked: PanelsAsked, accounts: List<Account>, categories: List<Category>): MonthSplit {
        val range = TimePeriod.currentMonth(asked.startDayOfMonth, timeProvider)
            .toRange(asked.startDayOfMonth, timeConverter, timeProvider)
            .toCloseTimeRange()
        return monthSplitUseCase.split(
            range = range,
            paid = transactionRepository.findAllBetween(range.from, range.to),
            accounts = accounts,
            categories = categories,
            baseCurrency = asked.currency,
        )
    }

    // What earlier months carry into the running one, which [split] splits, as the tab's lines have it.
    private suspend fun carry(
        split: MonthSplit,
        asked: PanelsAsked,
        accounts: List<Account>,
        categories: List<Category>,
    ): CarryLines? {
        val carried = carriedOverUseCase.carriedInto(
            running = runningMonth(asked.startDayOfMonth, timeProvider),
            startDayOfMonth = asked.startDayOfMonth,
            accounts = accounts,
            categories = categories,
            baseCurrency = asked.currency,
        )
        return carryLines(split, appPreferences.carrySince(), carried)
    }

    // The [salaryMonths] split into their buckets, read once for both panels of them.
    private suspend fun range(asked: PanelsAsked, accounts: List<Account>, categories: List<Category>): BudgetRange? {
        val startDay = asked.startDayOfMonth
        val months = salaryMonths(
            asked = asked,
            running = runningMonth(startDay, timeProvider),
            firstRecorded = budgetRangeUseCase.firstMonth(startDay),
        ) ?: return null
        return budgetRangeUseCase.wholeMonths(
            first = months.start,
            last = months.endInclusive,
            startDayOfMonth = startDay,
            accounts = accounts,
            categories = categories,
            baseCurrency = asked.currency,
        )
    }

    internal companion object {
        /** The running month's spending money left, as an answer keeps and draws it. */
        val SpendingLeft = ScreenPanel(PanelKind.SpendingLeft, SpendingLeftShown.serializer()) { LentSpendingLeft(it) }

        /** Where each month's salary went, as an answer keeps and draws it. */
        val SalaryBars = ScreenPanel(PanelKind.SalaryBars, SalaryBarsShown.serializer()) { LentSalaryBars(it) }

        /** What the buckets built up, as an answer keeps and draws it. */
        val BucketsHeld = ScreenPanel(PanelKind.BucketsHeld, BucketsHeldShown.serializer()) { LentBucketsHeld(it) }
    }
}

/** The Budgets tab's panels, among those the screens lend Insights. */
@Module
@InstallIn(SingletonComponent::class)
interface BudgetsScreenPanelsModule {
    @Binds
    @IntoSet
    fun bindScreenPanels(panels: BudgetsScreenPanels): ScreenPanels
}

/**
 * The months where the salary went and what its buckets built up are over, for a question [asked]:
 * whole ones, from the one its first day is in to the [running] one, and the last [LeastMonths] at
 * least, so that there's something to compare; none before the [firstRecorded]. Null while none is
 * recorded.
 */
internal fun salaryMonths(
    asked: PanelsAsked,
    running: YearMonth,
    firstRecorded: YearMonth?,
): ClosedRange<YearMonth>? {
    if (firstRecorded == null || firstRecorded > running) return null
    val from = minOf(monthOf(asked.days.start, asked.startDayOfMonth), running.minusMonths(LeastMonths - 1))
    return maxOf(from, firstRecorded)..running
}

private const val LeastMonths = 3L

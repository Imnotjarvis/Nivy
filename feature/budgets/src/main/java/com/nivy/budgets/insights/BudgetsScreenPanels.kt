package com.nivy.budgets.insights

import com.nivy.base.time.TimeProvider
import com.nivy.budgets.buckets.carryLines
import com.nivy.budgets.buckets.runningMonth
import com.nivy.budgets.range.BudgetRange
import com.nivy.budgets.range.BudgetRangeUseCase
import com.nivy.data.insights.PanelKind
import com.nivy.data.preferences.AppPreferences
import com.nivy.domain.usecase.split.RunningMonthUseCase
import com.nivy.wallet.domain.pure.data.monthOf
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
    private val runningMonthUseCase: RunningMonthUseCase,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
) : ScreenPanels {
    override val panels: List<ScreenPanel<*>> = listOf(SpendingLeft, SalaryBars, BucketsHeld)

    override suspend fun ready(asked: PanelsAsked): List<ReadyPanel> {
        val fromIncome = appPreferences.salaryFromIncome()
        // Without a salary, set or from the income, there are no buckets, nor anything to read.
        if (!fromIncome && appPreferences.salary() <= 0) return emptyList()
        val startDay = asked.startDayOfMonth
        val month = runningMonthUseCase.running(startDay)
        val carry = carryLines(month.split, appPreferences.carrySince(), month.carried)
        val months = range(asked)
        return listOfNotNull(
            spendingLeftShown(month.split, asked.currency, carry)?.let(SpendingLeft::ready),
            months?.let { salaryBarsShown(it, asked.currency, startDay, fromIncome) }?.let(SalaryBars::ready),
            months?.let { bucketsHeldShown(it, asked.currency, startDay) }?.let(BucketsHeld::ready),
        )
    }

    // The [salaryMonths] split into their buckets, read once for both panels of them.
    private suspend fun range(asked: PanelsAsked): BudgetRange? {
        val startDay = asked.startDayOfMonth
        val months = salaryMonths(
            asked = asked,
            running = runningMonth(startDay, timeProvider),
            firstRecorded = budgetRangeUseCase.firstMonth(startDay),
        ) ?: return null
        return budgetRangeUseCase.wholeMonths(months.start, months.endInclusive, startDay)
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

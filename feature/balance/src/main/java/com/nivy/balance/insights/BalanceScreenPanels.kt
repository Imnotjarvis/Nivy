package com.nivy.balance.insights

import com.nivy.balance.detail.MonthDetail
import com.nivy.balance.usecase.MonthDetailUseCase
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.insights.PanelKind
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.insights.ReadyPanel
import com.nivy.wallet.ui.insights.ScreenPanel
import com.nivy.wallet.ui.insights.ScreenPanels
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/**
 * The net worth screen's panels of a month in Insights' answers: its balance day by day, what was
 * spent each day, and its spending against the month before's. Each is of the month the answer names,
 * or else of the last month asked, worked out as the screen works it out.
 */
class BalanceScreenPanels @Inject constructor(
    private val monthDetailUseCase: MonthDetailUseCase,
    private val transactionRepository: TransactionRepository,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
) : ScreenPanels {
    override val panels: List<ScreenPanel<*>> = LentPanels.map { it.panel }

    /**
     * The panels with something to show of the last month asked, worked out once for all of them. Those
     * with nothing in it, as on a month's first day, are ready too when they have something of the month
     * before, one of those asked: the answer can name that one.
     */
    override suspend fun ready(asked: PanelsAsked): List<ReadyPanel> {
        val trackedSince = transactionRepository.findFirstPaidTime()?.let { with(timeConverter) { it.toLocalDate() } }
            ?: return emptyList()
        val startDay = asked.startDayOfMonth
        val tracked = monthOf(trackedSince, startDay)..monthOf(timeProvider.localDateNow(), startDay)

        // Only the months from the first paid transaction's to today's have anything to show.
        suspend fun shownOf(month: YearMonth): ShownMonth? = if (month in tracked) {
            val period = TimePeriod(month = Month.fromMonthValue(month.monthValue), year = month.year)
            ShownMonth(monthDetailUseCase.detail(period, startDay, asked.currency), asked.currency, trackedSince)
        } else {
            null
        }

        val last = monthOf(asked.days.endInclusive, startDay)
        val before = last.minusMonths(1)
        val ofLast = shownOf(last)
        val beforeAsked = monthOf(asked.days.start, startDay) <= before
        val ofBefore = if (beforeAsked && LentPanels.any { !it.shows(ofLast) }) shownOf(before) else null
        return LentPanels.filter { it.shows(ofLast) || it.shows(ofBefore) }.map { lent ->
            lent.readyFor { input ->
                val month = input.month ?: last
                when {
                    month == last -> ofLast
                    month == before && ofBefore != null -> ofBefore
                    else -> shownOf(month)
                }
            }
        }
    }
}

/** The net worth screen's panels, among those the screens lend Insights. */
@Module
@InstallIn(SingletonComponent::class)
interface BalanceScreenPanelsModule {
    @Binds
    @IntoSet
    fun bindScreenPanels(panels: BalanceScreenPanels): ScreenPanels
}

// A month to show: its [detail], amounts in [currency], and [trackedSince], the first paid transaction's day.
private class ShownMonth(val detail: MonthDetail, val currency: String, val trackedSince: LocalDate)

// A [panel] the screen lends, and all it has [shown] of a month: null where that's nothing.
private class LentPanel<T : Any>(val panel: ScreenPanel<T>, private val shown: (ShownMonth) -> T?) {
    fun shows(month: ShownMonth?): Boolean = month?.let(shown) != null

    fun readyFor(month: suspend (PanelInput) -> ShownMonth?): ReadyPanel =
        panel.readyFor { input -> month(input)?.let(shown) }
}

private val LentPanels: List<LentPanel<*>> = listOf(
    LentPanel(ScreenPanel(PanelKind.MonthBalance, MonthBalanceShown.serializer()) { LentMonthBalance(it) }) {
        monthBalanceShown(it.detail, it.currency, it.trackedSince)
    },
    LentPanel(ScreenPanel(PanelKind.DailyBars, DailyBarsShown.serializer()) { LentDailyBars(it) }) {
        dailyBarsShown(it.detail, it.currency)
    },
    LentPanel(ScreenPanel(PanelKind.Pace, PaceShown.serializer()) { LentPace(it) }) {
        paceShown(it.detail, it.currency)
    },
)

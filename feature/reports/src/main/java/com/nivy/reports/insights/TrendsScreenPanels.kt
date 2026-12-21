package com.nivy.reports.insights

import androidx.compose.runtime.remember
import com.nivy.base.time.TimeProvider
import com.nivy.data.insights.PanelKind
import com.nivy.data.model.primitive.AssetCode
import com.nivy.reports.trends.CalendarPanel
import com.nivy.reports.trends.ShiftsPanel
import com.nivy.reports.trends.TrendsRange
import com.nivy.reports.trends.WhenPanel
import com.nivy.reports.usecase.TrendsUseCase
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
import javax.inject.Inject

/**
 * The panels Trends lends an answer: the net worth, what each account holds, the habits that shifted,
 * when money goes, the last weeks' days, and where the months ahead may end. All are of the shortest of
 * Trends' ranges that takes in the days asked, worked out together as the page works them out, up to
 * the current month whatever the last day asked is.
 */
class TrendsScreenPanels @Inject constructor(
    private val trendsUseCase: TrendsUseCase,
    private val timeProvider: TimeProvider,
) : ScreenPanels {
    private val netWorth = ScreenPanel(PanelKind.Line, NetWorthShown.serializer()) { LentNetWorth(it) }
    private val accounts = ScreenPanel(PanelKind.StackedArea, AccountsShown.serializer()) { LentAccounts(it) }
    private val shifts = ScreenPanel(PanelKind.Shift, ShiftsShown.serializer()) {
        ShiftsPanel(it.shifts, it.currency, whole = true)
    }
    private val punchCard = ScreenPanel(PanelKind.PunchCard, PunchCardShown.serializer()) {
        WhenPanel(it.cells, it.currency, whole = true)
    }
    private val calendar = ScreenPanel(PanelKind.Calendar, CalendarShown.serializer()) { shown ->
        CalendarPanel(remember(shown) { shown.calendar() }, shown.currency, whole = true)
    }
    private val outlook = ScreenPanel(PanelKind.Outlook, OutlookShown.serializer()) { LentOutlook(it) }

    override val panels: List<ScreenPanel<*>> = listOf(netWorth, accounts, shifts, punchCard, calendar, outlook)

    override suspend fun ready(asked: PanelsAsked): List<ReadyPanel> {
        val currency = asked.currency
        val range = rangeFrom(asked.days.start, today = timeProvider.localDateNow())
        val detail = trendsUseCase.trends(range, asked.startDayOfMonth, AssetCode.unsafe(currency))
        return listOfNotNull(
            netWorthShown(detail, currency)?.let(netWorth::ready),
            accountsShown(detail, currency)?.let(accounts::ready),
            shiftsShown(detail, currency)?.let(shifts::ready),
            punchCardShown(detail, currency)?.let(punchCard::ready),
            calendarShown(detail, currency)?.let(calendar::ready),
            outlookShown(detail, currency)?.let(outlook::ready),
        )
    }
}

/**
 * The shortest of Trends' ranges that takes in the [first] day, counted back from [today]: 3 months when
 * it's no earlier than today less 3 months, then 6, then 12, else all of them.
 */
internal fun rangeFrom(first: LocalDate, today: LocalDate): TrendsRange = TrendsRange.entries.first { range ->
    range.months == null || !first.isBefore(today.minusMonths(range.months.toLong()))
}

/** Trends' panels, among those the screens lend Insights. */
@Module
@InstallIn(SingletonComponent::class)
interface TrendsPanelsModule {
    @Binds
    @IntoSet
    fun bindScreenPanels(panels: TrendsScreenPanels): ScreenPanels
}

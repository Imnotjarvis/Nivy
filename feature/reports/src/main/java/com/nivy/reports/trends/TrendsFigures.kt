package com.nivy.reports.trends

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.nivy.navigation.FigureScreen
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.period
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.wholeMonth
import com.nivy.wallet.domain.pure.spending.CategoryShift
import com.nivy.wallet.domain.pure.spending.ChangeMonths
import com.nivy.wallet.domain.pure.spending.Figure
import com.nivy.wallet.domain.pure.spending.FigureCategories
import com.nivy.wallet.domain.pure.spending.FigureKind
import com.nivy.wallet.ui.component.periodName
import java.time.YearMonth

// The pages Trends' amounts open: the transactions each counts, named as its row or its color is.

/** What an amount of the [month] counts: its [kind], in the [categories], under [title]. */
@Composable
@ReadOnlyComposable
internal fun monthFigure(
    kind: FigureKind,
    month: YearMonth,
    title: String,
    categories: FigureCategories = FigureCategories.All,
): FigureScreen = FigureScreen(
    figure = Figure(kind, month.range(), categories),
    title = title,
    period = periodName(month.period()),
)

/**
 * What a [shift]'s amount a month is the average of: its category's purchases, under [title], in the
 * last full months before the [current] one.
 */
@Composable
@ReadOnlyComposable
internal fun shiftFigure(shift: CategoryShift, current: YearMonth, title: String): FigureScreen {
    val range = FromToTimeRange(
        from = current.minusMonths(ChangeMonths.toLong()).range().from,
        to = current.minusMonths(1).range().to,
    )
    return FigureScreen(
        figure = Figure(
            kind = FigureKind.Purchases,
            range = range.toCloseTimeRange(),
            categories = FigureCategories.Only(shift.category?.id),
        ),
        title = title,
        period = range.toDisplay(LocalTimeFormatter.current),
        months = ChangeMonths,
    )
}

@Composable
@ReadOnlyComposable
private fun YearMonth.range(): ClosedTimeRange =
    wholeMonth(this, LocalPeriodState.current.startDayOfMonth).range(LocalTimeConverter.current)

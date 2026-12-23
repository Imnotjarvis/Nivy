package com.nivy.reports.trends

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.nivy.navigation.FigureScreen
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.spending.CategoryShift
import com.nivy.wallet.domain.pure.spending.ChangeMonths
import com.nivy.wallet.domain.pure.spending.Figure
import com.nivy.wallet.domain.pure.spending.FigureCategories
import com.nivy.wallet.domain.pure.spending.FigureKind
import com.nivy.wallet.ui.component.periodName

// The pages Trends' amounts open: the transactions each counts, named as its row or its color is.

/** What an amount of the [month] counts: its [kind], in the [categories], under [title]. */
@Composable
@ReadOnlyComposable
internal fun monthFigure(
    kind: FigureKind,
    month: TimePeriod,
    title: String,
    categories: FigureCategories = FigureCategories.All,
): FigureScreen = FigureScreen(
    figure = Figure(kind, month.range().toCloseTimeRange(), categories),
    title = title,
    period = periodName(month),
)

/**
 * What a [shift]'s amount a month is the average of: its category's purchases, under [title], in the
 * last full months before the [current] one.
 */
@Composable
@ReadOnlyComposable
internal fun shiftFigure(shift: CategoryShift, current: TimePeriod, title: String): FigureScreen {
    val year = current.year ?: LocalTimeProvider.current.localDateNow().year
    val month = requireNotNull(current.month)
    val range = FromToTimeRange(
        from = month.incrementMonthPeriod(-ChangeMonths.toLong(), year).range().from,
        to = month.incrementMonthPeriod(-1, year).range().to,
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
private fun TimePeriod.range(): FromToTimeRange =
    toRange(LocalPeriodState.current.startDayOfMonth, LocalTimeConverter.current, LocalTimeProvider.current)

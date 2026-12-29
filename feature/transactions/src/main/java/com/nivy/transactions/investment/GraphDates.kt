package com.nivy.transactions.investment

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.localDate
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.LabelsWithRoom
import com.nivy.wallet.ui.component.MonthLabels
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.pointLabel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** What's named under a graph, [place] along it from 0 to 1: a [day], or the month or the year it's in, as [named]. */
@Immutable
internal data class DateMark(val place: Float, val day: LocalDate, val named: DateName)

/** How a date is named under a graph: "Nov 14", "Nov", "Jan 2025" or "2025". */
internal enum class DateName { Day, Month, MonthOfYear, Year }

/** The dates under a graph, by their [marks]; with [ends], the first and the last are the graph's own, and stay. */
@Immutable
internal data class GraphDates(val marks: ImmutableList<DateMark>, val ends: Boolean)

/**
 * The dates under the graph of a [range], from and to these [dates]. One of a person's own has the two they picked at
 * its ends, by their day for three months or less, with the 1sts between, and by their month for more, with the
 * Januaries. So has all of it, while it's that short. The others have the months, and all of it, once that's more
 * than a year of them, the Januaries and the month it starts in; the years alone from three years on.
 */
internal fun graphDates(range: ValueRange, dates: FromToTimeRange, converter: TimeConverter): GraphDates {
    val from = dates.from
    val to = dates.to
    if (from == null || to == null) {
        // The one picked, where there's nothing to draw.
        val marks = listOf(0f to from, 1f to to).mapNotNull { (place, time) ->
            time?.let { DateMark(place, it.localDate(converter), DateName.Day) }
        }
        return GraphDates(marks.toImmutableList(), ends = true)
    }
    return with(DatedSpan(from, to, converter)) {
        when {
            range is ValueRange.Own || range == ValueRange.All && isShort -> GraphDates(ends(), ends = true)
            range == ValueRange.All && last > first.plusMonths(MostMonthsNamed) ->
                GraphDates(januaries(), ends = false)
            else -> GraphDates(months(), ends = false)
        }
    }
}

/** The days from the [first], [from] a time on, to the [last], [to] another. */
private class DatedSpan(private val from: Instant, private val to: Instant, private val converter: TimeConverter) {
    val first: LocalDate = from.localDate(converter)
    val last: LocalDate = to.localDate(converter)
    val isShort: Boolean = ChronoUnit.DAYS.between(first, last) <= MostDaysNamed

    private val months: List<YearMonth> = generateSequence(YearMonth.from(first)) { it.plusMonths(1) }
        .takeWhile { it <= YearMonth.from(last) }.toList()

    fun ends(): ImmutableList<DateMark> {
        if (first == last) return persistentListOf(DateMark(Middle, first, DateName.Day))
        val named = if (isShort) DateName.Day else DateName.MonthOfYear
        val between = if (isShort) {
            months.map { it.atDay(1) }.filter { it > first && it < last }.map { DateMark(placeOf(it), it, named) }
        } else {
            months.drop(1).dropLast(1).filter { it.monthValue == 1 }.map { it.mark(named) }
        }
        return (listOf(DateMark(0f, first, named)) + between + DateMark(1f, last, named)).toImmutableList()
    }

    // Those with half their days in it or more. Where it starts and ends in the same month, the last one alone.
    fun months(): ImmutableList<DateMark> = months.filter { month ->
        val days = ChronoUnit.DAYS.between(maxOf(first, month.atDay(1)), minOf(last, month.atEndOfMonth())) + 1
        days * 2 >= month.lengthOfMonth()
    }.takeLast(MonthsInAYear).map { it.mark(DateName.Month) }.toImmutableList()

    fun januaries(): ImmutableList<DateMark> {
        val named = if (last > first.plusMonths(MostMonthsAndYears)) DateName.Year else DateName.MonthOfYear
        return months.filterIndexed { index, month -> index == 0 || month.monthValue == 1 }
            .map { it.mark(named) }.toImmutableList()
    }

    // Under the middle of the part of it there is.
    private fun YearMonth.mark(named: DateName): DateMark =
        DateMark((placeOf(atDay(1)) + placeOf(plusMonths(1).atDay(1))) / 2, atDay(1), named)

    // Where a day starts along it, or the end it's past.
    private fun placeOf(day: LocalDate): Float =
        share(from, with(converter) { day.atStartOfDay().toUTC() }, to).toFloat().coerceIn(0f, 1f)
}

/** The [dates] under a graph, no two touching at any width and text size. */
@Composable
internal fun GraphDateLabels(dates: GraphDates) {
    val labels = dates.marks.map { it.place to nameOf(it) }
    when {
        dates.ends -> LabelsBetweenEnds(labels)
        dates.marks.all { it.named == DateName.Month } -> MonthLabels(labels, count = labels.size, selected = null)
        else -> LabelsWithRoom(labels)
    }
}

@Composable
@ReadOnlyComposable
internal fun nameOf(mark: DateMark): String = when (mark.named) {
    DateName.Day -> dayLabel(mark.day)
    DateName.Month -> pointLabel(mark.day, ChartStep.Month, spansYears = false)
    DateName.MonthOfYear -> pointLabel(mark.day, ChartStep.Month, spansYears = true)
    DateName.Year -> pointLabel(mark.day, ChartStep.Year, spansYears = true)
}

// The first and the last of [labels], with those between that have room. Where the two have none beside each other,
// as dates with their year in large text, the last is a line lower.
@Composable
private fun LabelsBetweenEnds(labels: List<Pair<Float, String>>) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal)
    val widths = labels.map { (_, text) -> measurer.measure(text, style).size.width }
    val gap = with(LocalDensity.current) { LabelsGap.roundToPx() }
    BoxWithConstraints {
        if (widths.size < 2 || widths.first() + gap + widths.last() <= constraints.maxWidth) {
            AxisLabels(labels.slice(betweenEnds(labels.map { it.first }, widths, constraints.maxWidth, gap)))
        } else {
            Column {
                AxisLabels(labels.take(1))
                AxisLabels(labels.takeLast(1))
            }
        }
    }
}

/**
 * Which labels under a chart [width] wide to show, by index: the first and the last, which have room for each other,
 * and of those between that come no nearer to either than a [gap], every one, every other one, or fewer, for as many
 * as stay that far apart. Each is centered on its one of [places] across the chart, from 0 to 1, as wide as its one
 * of [widths], and kept inside the chart, as [AxisLabels] draws it.
 */
internal fun betweenEnds(places: List<Float>, widths: List<Int>, width: Int, gap: Int): List<Int> {
    val spans = places.zip(widths) { place, label ->
        val left = (place * width - label / 2f).coerceIn(0f, (width - label).coerceAtLeast(0).toFloat())
        left..left + label
    }
    fun clear(one: Int, next: Int) = spans[one].endInclusive + gap <= spans[next].start
    val last = places.lastIndex
    val between = (1..<last).filter { clear(0, it) && clear(it, last) }
    val shown = (1..between.size).asSequence()
        .map { every -> between.filterIndexed { index, _ -> index % every == 0 } }
        .firstOrNull { shown -> shown.zipWithNext().all { (one, next) -> clear(one, next) } }
    return (listOf(0) + shown.orEmpty() + last).distinct()
}

private const val Middle = 0.5f
private const val MonthsInAYear = 12

// The longest that's dated by its days, by the months' names alone, and by the months with their years.
private const val MostDaysNamed = 92L
private const val MostMonthsNamed = 13L
private const val MostMonthsAndYears = 36L

private val LabelsGap = 8.dp

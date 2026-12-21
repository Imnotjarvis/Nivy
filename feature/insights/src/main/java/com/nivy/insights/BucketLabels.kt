package com.nivy.insights

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.nivy.data.insights.SavedBucket
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.BarLabel
import com.nivy.wallet.ui.component.barLabels
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.evenly
import com.nivy.wallet.ui.component.pointLabel
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.format.DateTimeParseException

// The labels under a chart over an answer's buckets, a slot each: which of them are named and how,
// and which of the names give way where there's no room for them all.

/**
 * The labels under a chart over the [buckets], each centered on its slot ([slotLabels]), the
 * [highlight]ed one's marked. Where they don't all have room, as in large text, some give way
 * ([givingWay]), so that none ever meets another.
 */
@Composable
internal fun BucketLabels(buckets: List<SavedBucket>, highlight: Int?, modifier: Modifier = Modifier) {
    val labels = slotLabels(buckets, highlight)
    BoxWithConstraints(modifier) {
        AxisLabels(
            labels = evenly(labels),
            selectedIndex = highlight,
            optional = givingWay(labels, highlight, constraints.maxWidth),
        )
    }
}

/**
 * A label for each of the [buckets], empty for one that isn't named. Over months: up to 12, each
 * one's short name ("Dec"); up to 24, its initial, and the [highlight]ed one's short name; more,
 * each January's year, and the highlighted month's short name and year ("Jul 2025"). Over days and
 * years, as [bucketLabels] has them.
 */
@Composable
@ReadOnlyComposable
internal fun slotLabels(buckets: List<SavedBucket>, highlight: Int?): List<String> {
    val months = pointsOf(buckets)?.takeIf { (_, step) -> step == ChartStep.Month }?.first
        ?: return bucketLabels(buckets, highlight)
    return months.mapIndexed { index, month ->
        val name = pointLabel(month, ChartStep.Month, spansYears = months.size > InitialsUpTo)
        when {
            index == highlight || months.size <= NamesUpTo -> name
            months.size <= InitialsUpTo -> name.take(1)
            month.monthValue == 1 -> "${month.year}"
            else -> ""
        }
    }
}

/**
 * The labels under bars over the [buckets]: up to 6, each one's month's short name ("Nov"), day's
 * number or year; more, only those Trends names (barLabels) and the [highlight]ed one, the others
 * empty. Their names where a key isn't a day's, a month's or a year's.
 */
@Composable
@ReadOnlyComposable
internal fun bucketLabels(buckets: List<SavedBucket>, highlight: Int?): List<String> {
    val (points, step) = pointsOf(buckets) ?: return buckets.map { it.name }
    val alone = when (step) {
        ChartStep.Day -> BarLabel.DayNumber
        ChartStep.Month -> BarLabel.MonthName
        ChartStep.Year -> BarLabel.Year
    }
    val named = if (points.size <= AllNamed) {
        points.indices.associateWith { alone }
    } else {
        barLabels(points, step).toMap()
    }
    // The highlighted bucket is named as the others are.
    val picked = named.values.firstOrNull() ?: alone
    return points.mapIndexed { index, point ->
        (named[index] ?: picked.takeIf { index == highlight })?.let { barLabel(point, it) }.orEmpty()
    }
}

@Composable
@ReadOnlyComposable
private fun barLabel(point: LocalDate, label: BarLabel): String = when (label) {
    BarLabel.DayNumber -> "${point.dayOfMonth}"
    BarLabel.Date -> dayLabel(point)
    BarLabel.MonthName -> pointLabel(point, ChartStep.Month, spansYears = false)
    BarLabel.Year -> "${point.year}"
}

/**
 * Which of the [labels] under a chart [width] pixels wide give way, by index, the [highlight]ed one
 * never: with every slot named, those without room beside the others, as they're written
 * ([withRoom]); with only some named, far apart, any but those [staying], where it would come near
 * one of them.
 */
@Composable
internal fun givingWay(labels: List<String>, highlight: Int?, width: Int): Set<Int> {
    val all = labels.indices.toSet()
    if (labels.any { it.isEmpty() }) return all - staying(labels, highlight)
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall
    val widths = labels.mapIndexed { index, label ->
        val weight = if (index == highlight) FontWeight.ExtraBold else FontWeight.Normal
        measurer.measure(label, style.copy(fontWeight = weight)).size.width
    }
    return all - withRoom(widths, width, highlight, gap = with(LocalDensity.current) { NamesGap.roundToPx() })
}

/**
 * The labels under bars that always show, by index: the [highlight]ed one, or the first, and every
 * other one named on each side of it, two names apart. Each of the others gives way where it would
 * come near one of these, as large text can bring it, rather than meet it.
 */
internal fun staying(labels: List<String>, highlight: Int?): Set<Int> {
    val named = labels.indices.filter { labels[it].isNotEmpty() }
    val from = highlight?.let(named::indexOf)?.coerceAtLeast(0) ?: 0
    return named.filterIndexed { position, _ -> (position - from) % 2 == 0 }.toSet()
}

/**
 * The labels that have room under a chart [width] wide, by index, one a slot, each of its [widths]:
 * the [highlight]ed one, or the first, then on each side of it every one that comes no nearer than
 * [gap] to the last that has room. So the initials beside a name go, and every other name once their
 * text is too large for all of them.
 */
internal fun withRoom(widths: List<Int>, width: Int, highlight: Int?, gap: Int): Set<Int> {
    // Where each goes: centered on its slot and kept inside the chart, as AxisLabels places it.
    val places = widths.mapIndexed { index, label ->
        val centered = (index + SlotMiddle) * width / widths.size - label / 2f
        val left = centered.coerceIn(0f, (width - label).coerceAtLeast(0).toFloat())
        left..left + label
    }
    val from = highlight ?: 0
    fun outward(indices: IntProgression): List<Int> = indices.fold(listOf(from)) { shown, index ->
        val last = places[shown.last()]
        val apart = maxOf(places[index].start - last.endInclusive, last.start - places[index].endInclusive)
        if (apart >= gap) shown + index else shown
    }
    return (outward(from + 1..widths.lastIndex) + outward(from - 1 downTo 0)).toSet()
}

/**
 * The [buckets]' first days and the step between them, by their keys: days' ("2026-11-28"), months'
 * ("2026-11") or years' ("2026"). Null where a key is none of them.
 */
internal fun pointsOf(buckets: List<SavedBucket>): Pair<List<LocalDate>, ChartStep>? = try {
    when (buckets.first().key.length) {
        DayKey -> buckets.map { LocalDate.parse(it.key) } to ChartStep.Day
        MonthKey -> buckets.map { YearMonth.parse(it.key).atDay(1) } to ChartStep.Month
        YearKey -> buckets.map { Year.parse(it.key).atDay(1) } to ChartStep.Year
        else -> null
    }
} catch (_: DateTimeParseException) {
    null
}

/** How long a year's key is ("2026"). */
internal const val YearKey = 4
private const val MonthKey = 7
private const val DayKey = 10

// Up to this many buckets, every one is named under its bar.
private const val AllNamed = 6

/** Up to this many months, each has its short name under a chart. */
internal const val NamesUpTo = 12

// Up to this many, its initial.
private const val InitialsUpTo = 24

private const val SlotMiddle = 0.5f

// Two names side by side are this far apart at least: in the text's own unit, so it grows with it.
private val NamesGap = 4.sp

package com.nivy.budgets.buckets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.typography.numberHeadlineMedium
import com.nivy.ui.R
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPointRing
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.dashedLine
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.heldMarker
import com.nivy.wallet.ui.component.holdPoints
import com.nivy.wallet.ui.component.likelyLine
import com.nivy.wallet.ui.component.plannedLine
import com.nivy.wallet.ui.component.pointInRing
import com.nivy.wallet.ui.theme.wallet.figureAndCode
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format

// What "Spending money left" is made of, the same on the month's page and in an answer the Budgets
// tab lends it to: its legend, the amount, the chart, and what's said under it.

/** What's left of the month's days, as the panel's legend: "15 days left", or "Last day". */
@Composable
internal fun DaysLeftText(legend: DaysLegend) {
    LegendText(
        when (legend) {
            is DaysLegend.Left -> pluralStringResource(R.plurals.buckets_days_left, legend.days, legend.days)
            DaysLegend.LastDay -> stringResource(R.string.buckets_last_day)
        }
    )
}

/** The spending money [left], the panel's headline: in red below zero, where that shows. */
@Composable
internal fun LeftAmount(left: Double, currency: String, kinds: BucketKinds = BucketKinds.OnTab) {
    Text(
        modifier = Modifier.padding(horizontal = 8.dp),
        text = figureAndCode(left.format(currency, kinds.flow), currency),
        style = MaterialTheme.typography.numberHeadlineMedium.copy(
            color = if (kinds.showsOver(left)) {
                expenseRed(MaterialTheme.colorScheme.surfaceVariant)
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        ),
    )
}

/**
 * The spending money left after each day so far, in its bucket's color, over the even pace,
 * dotted, which spends the same every day: from all that's free to nothing by the month's end. In
 * the current month today is marked. What's charged later continues the line past it, dashed. Its
 * legend and notes say in words what it draws, for screen readers. The [held] day, after its start,
 * is marked; a finger on the chart, up to today, tells [onHold] which it holds. Without [onHold] the
 * chart stands still.
 */
@Composable
internal fun LeftChart(byDay: LeftByDay, held: Int? = null, onHold: ((Int?) -> Unit)? = null) {
    val color = bucketColor(Bucket.SpendingMoney)
    val pace = Gray
    val ring = MaterialTheme.colorScheme.surfaceVariant
    val hold by rememberUpdatedState(onHold)
    val haptics = LocalHapticFeedback.current
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(140.dp)
            .testTag("buckets_left_chart")
            .then(
                if (onHold == null) {
                    Modifier
                } else {
                    Modifier.holdPoints(byDay.days + 1, 1..byDay.elapsed, haptics) { hold?.invoke(it) }
                }
            )
    ) {
        val left = byDay.left
        val scale = byDay.scale
        // Room for today's point at the top and bottom.
        val top = ChartPointRing.toPx()
        val bottom = size.height - ChartPointRing.toPx()
        fun x(day: Int) = dayEnd(byDay.days, day) * size.width
        fun y(amount: Double) = top + ((scale.high - amount) / (scale.high - scale.low)).toFloat() * (bottom - top)

        likelyLine(listOf(Offset(x(0), y(scale.high)), Offset(x(byDay.days), y(0.0))), pace)
        val today = Offset(x(byDay.elapsed), y(left.last()))
        if (byDay.current) dashedLine(pace, Offset(today.x, 0f), Offset(today.x, size.height))
        if (byDay.later.isNotEmpty()) {
            plannedLine(byDay.later.mapIndexed { index, amount -> Offset(x(byDay.elapsed + index), y(amount)) }, color)
        }
        chartLine(left.mapIndexed { day, amount -> Offset(x(day), y(amount)) }, color)
        if (byDay.current) pointInRing(today, color, ring)
        held?.takeIf { it in left.indices }?.let { heldMarker(Offset(x(it), y(left[it])), color, ring, pace) }
    }
}

/**
 * The month's first and last days under the chart, and between them the last day so far, marked, as
 * [today] writes it: left out without it. Where [endsGiveWay], an end so near it that the labels would
 * meet is left out instead.
 */
@Composable
internal fun LeftLabels(byDay: LeftByDay, today: String?, endsGiveWay: Boolean = false) {
    val labels = buildList {
        add(0f to dayLabel(byDay.firstDay))
        if (today != null) add(dayEnd(byDay.days, byDay.elapsed) to today)
        add(1f to dayLabel(byDay.firstDay.plusDays(byDay.days - 1L)))
    }
    AxisLabels(
        labels = labels,
        // As far in as the chart.
        modifier = Modifier.padding(horizontal = 8.dp),
        selectedIndex = if (today != null) 1 else null,
        optional = if (endsGiveWay) setOf(0, labels.lastIndex) else emptySet(),
    )
}

/**
 * What's under the chart and its labels: the key of its lines, then the month's finding, how it keeps
 * to an even [pace] ([paceNoteText]), unless its words would tell what's left ([BucketKinds.hidesHints]),
 * and in grey what's spent and [chargedLater], while something is.
 */
@Composable
internal fun LeftNotes(
    pace: PaceNote,
    chargedLater: Double?,
    currency: String,
    thisMonth: Boolean = false,
    kinds: BucketKinds = BucketKinds.OnTab,
) {
    Spacer(Modifier.height(12.dp))
    LinesLegend(chargedLater = chargedLater != null)
    if (!kinds.hidesHints) {
        Spacer(Modifier.height(16.dp))
        PanelNote(
            text = paceNoteText(pace, thisMonth, currency),
            // How far a finished month went over is adverse, as the range page's "over" is.
            color = if (pace is PaceNote.Over) {
                expenseRed(MaterialTheme.colorScheme.surfaceVariant)
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
    if (chargedLater != null) {
        Spacer(Modifier.height(if (kinds.hidesHints) 16.dp else 4.dp))
        ChargedLaterNote(chargedLater, currency, kinds.spending)
    }
}

/** What's spent and [chargedLater] in the month, in grey. */
@Composable
internal fun ChargedLaterNote(chargedLater: Double, currency: String, kind: AmountKind) {
    ContextNote(stringResource(R.string.buckets_spent_charged_later, amountAndCode(chargedLater, currency, kind)))
}

/**
 * How the month keeps to an even pace. While what earlier months carried leads the panel, [thisMonth],
 * it says the pace is this month's own, as the chart is. Once the month is finished, what it didn't
 * spend or how far it went over, in the range page's words.
 */
@Composable
@ReadOnlyComposable
internal fun paceNoteText(note: PaceNote, thisMonth: Boolean, currency: String): String {
    fun written(amount: Double) = amountAndCode(amount, currency, AmountKind.Flow)
    return when (note) {
        is PaceNote.FromSetAside -> stringResource(R.string.buckets_from_set_aside, written(note.amount))
        is PaceNote.Ahead -> stringResource(
            if (thisMonth) R.string.buckets_ahead_this_month else R.string.buckets_ahead,
            written(note.amount),
        )
        is PaceNote.Behind -> stringResource(
            if (thisMonth) R.string.buckets_behind_this_month else R.string.buckets_behind,
            written(note.amount),
        )
        is PaceNote.NotSpent -> stringResource(R.string.buckets_not_spent_amount, written(note.amount))
        is PaceNote.Over -> stringResource(R.string.buckets_over, written(note.amount))
    }
}

// The chart's lines as it draws them: the even pace and, while something is charged later, its
// dashed line.
@Composable
private fun LinesLegend(chargedLater: Boolean) {
    Row(modifier = Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendDot(Gray, stringResource(R.string.buckets_even_pace), mark = LegendMark.Dotted)
        if (chargedLater) {
            Spacer(Modifier.width(12.dp))
            LegendDot(
                color = bucketColor(Bucket.SpendingMoney),
                label = stringResource(R.string.buckets_charged_later_line),
                mark = LegendMark.Dashed,
            )
        }
    }
}

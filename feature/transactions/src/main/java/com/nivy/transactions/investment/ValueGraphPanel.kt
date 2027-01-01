package com.nivy.transactions.investment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.motion.InPlace
import com.nivy.design.system.motion.rememberChangeInPlace
import com.nivy.transactions.hidesInvested
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.HeldText
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.theme.components.SegmentedTrack
import kotlinx.collections.immutable.persistentListOf

/**
 * How the value of an account that holds investments went, by its [history], in [currency]: a graph over the range
 * [picked], and what that comes to. [yearly] is its return a year. [onPick] is told another range picked under the
 * graph, and [onPickDates] that one's own dates are to be picked. While only some amounts are hidden, its line goes
 * from update to update alone: a step of what moved would tell its scale, and so the others.
 */
@Composable
internal fun ValueGraphPanel(
    history: ValueHistory,
    yearly: Double?,
    currency: String,
    picked: ValueRange,
    onPick: (ValueRange) -> Unit,
    onPickDates: () -> Unit,
) {
    val startDay = LocalPeriodState.current.startDayOfMonth
    val converter = LocalTimeConverter.current
    val provider = LocalTimeProvider.current
    val shownIn = NivyCurrency.fromCode(currency)
    val alone = hidesInvested()
    val told = remember(history, alone) { if (alone) history.copy(moves = persistentListOf()) else history }
    val whole = remember(told, currency) { told.graph(told.updates.first().time, told.now, shownIn) }
    val shown = remember(told, yearly, currency, picked, startDay, converter, provider) {
        told.shown(picked, yearly, shownIn, startDay, converter, provider)
    }
    // What a finger holds, forgotten with the range.
    var held by remember(shown) { mutableStateOf<Int?>(null) }
    ValueGraphPanel(
        shown = shown,
        whole = whole,
        currency = currency,
        held = held,
        onHold = { held = it },
        onPick = onPick,
        onPickDates = onPickDates,
    )
}

/**
 * The panel of a range [shown], with an update [held], by its place among the graph's, or none: [onHold] is told the
 * one a finger holds, and null once it lets go. [whole] is the graph of all there is: the legend has room for all that
 * any range of it needs, and for any update read in its place, so that nothing moves from one to the other.
 */
@Composable
internal fun ValueGraphPanel(
    shown: RangeShown,
    whole: ValueGraph,
    currency: String,
    held: Int?,
    onHold: (Int?) -> Unit,
    onPick: (ValueRange) -> Unit,
    onPickDates: () -> Unit,
) {
    val converter = LocalTimeConverter.current
    val change = rememberChangeInPlace(shown, contentKey = { it.range })
    val holding = shown.graph?.updates?.getOrNull(held ?: -1)
    ChartPanel(
        title = stringResource(R.string.value),
        modifier = Modifier.testTag("account_value_chart"),
        legend = {
            if (holding != null) {
                HeldText(updateReading(holding, currency))
            } else {
                shown.graph?.let { GraphLegend(it) }
            }
        },
        widestLegend = { WidestLegend(whole, currency) },
    ) {
        InPlace(change, Modifier.withEdgeRoom()) {
            val range = change.shown
            val dates = remember(range, converter) { graphDates(range.range, range.dates, converter) }
            ValueGraphPlot(range.graph, dates, held, onHold)
        }
        Spacer(Modifier.height(16.dp))
        RangeTrack(shown, onPick, onPickDates)
        InPlace(change) { ValueNotes(valueNotes(change.shown, currency)) }
    }
}

// The longest of the legend and what's read in its place, for all of the [whole] graph: on its own, not to be worked
// out again at each update a finger passes. As wide as on one line, or as the panel, even where it's on more.
@Composable
private fun WidestLegend(whole: ValueGraph, currency: String) {
    Box(Modifier.width(IntrinsicSize.Max)) {
        GraphLegend(whole)
        HeldText(longestReading(whole.updates, currency))
    }
}

// The ranges to pick from, and one's own dates last: tapped again, they're to be picked again.
@Composable
private fun RangeTrack(shown: RangeShown, onPick: (ValueRange) -> Unit, onPickDates: () -> Unit) {
    val offered = shown.offered
    SegmentedTrack(
        labels = offered.map { rangeName(it) } + stringResource(R.string.value_range_dates),
        selected = offered.indexOf(shown.range).takeIf { it >= 0 } ?: offered.size,
        modifier = Modifier.testTag("value_range"),
        track = MaterialTheme.colorScheme.surface,
        opens = offered.size,
    ) { index ->
        offered.getOrNull(index)?.let(onPick) ?: onPickDates()
    }
}

@Composable
@ReadOnlyComposable
private fun rangeName(range: ValueRange): String = stringResource(
    when (range) {
        ValueRange.ThreeMonths -> R.string.trends_range_three_months
        ValueRange.Year -> R.string.trends_range_year
        ValueRange.All -> R.string.trends_range_all
        is ValueRange.Own -> R.string.value_range_dates
    }
)

// The keys of what a [graph] draws, on as many lines as they need.
@Composable
private fun GraphLegend(graph: ValueGraph) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LegendDot(color = Nivy, label = stringResource(R.string.value), mark = LegendMark.Line)
        if (hidesInvested()) return@FlowRow
        LegendDot(color = Gray, label = stringResource(R.string.invested), mark = LegendMark.Dashed)
        if (graph.putIn != null) {
            LegendDot(color = Gray, label = stringResource(R.string.cash), mark = LegendMark.Area)
        }
        if (graph.gains) {
            LegendDot(color = incomeGreen(panel), label = stringResource(R.string.gain), mark = LegendMark.Area)
        }
        if (graph.losses.isNotEmpty()) {
            LegendDot(color = expenseRed(panel), label = stringResource(R.string.loss), mark = LegendMark.Area)
        }
    }
}

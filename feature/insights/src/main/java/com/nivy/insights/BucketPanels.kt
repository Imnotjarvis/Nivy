package com.nivy.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.data.insights.SavedBucket
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedSeries
import com.nivy.data.insights.SavedValue
import com.nivy.design.system.colors.BucketShade
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.asMark
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.minimalTone
import com.nivy.design.system.colors.toComposeColor
import com.nivy.insights.answer.ChosenSeries
import com.nivy.insights.answer.FixedSeries
import com.nivy.insights.answer.writtenShare
import com.nivy.ui.R
import com.nivy.wallet.ui.component.AddedUpLine
import com.nivy.wallet.ui.component.AddedUpLines
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.BarLook
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.LabeledBars
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.LooksLegend
import com.nivy.wallet.ui.component.PairedBars
import com.nivy.wallet.ui.component.RateLine
import com.nivy.wallet.ui.component.SavedBars
import com.nivy.wallet.ui.component.StackedBars
import com.nivy.wallet.ui.component.TrackBars
import com.nivy.wallet.ui.component.addedUpAxis

// An answer's panels over its buckets, a slot each, by the charts the app's own screens draw them
// with: under the model's title, its legend, the chart and the buckets' labels, the bucket picked out
// standing out; then a key of how a month cut short or still running is drawn, where one is, and 12 dp
// under it the finding. They stand still: nothing in them answers a tap.

/**
 * A series over the buckets, in the text's color, the bucket picked out standing out: a month still
 * running light-filled and one the period has only part of outlined, as Budgets draws them, with a
 * key of each look drawn 12 dp under the labels. Up to 12 buckets are labeled as Trends labels bars
 * ([bucketLabels]), more as every other chart over an answer's buckets is ([slotLabels]).
 */
@Composable
internal fun BucketBarsPanel(panel: SavedPanel) {
    val looks = panel.buckets.map { it.look() }
    val labels = if (panel.buckets.size <= NamesUpTo) {
        bucketLabels(panel.buckets, panel.highlight)
    } else {
        slotLabels(panel.buckets, panel.highlight)
    }
    ChartPanel(title = panel.title, legend = {}) {
        BoxWithConstraints {
            val optional = givingWay(labels, panel.highlight, constraints.maxWidth)
            Column {
                LabeledBars(
                    // A bucket without a value is drawn as nothing, as a bucket of nothing is.
                    values = panel.series.single().bars,
                    labels = labels,
                    color = MaterialTheme.colorScheme.onSurface,
                    highlight = panel.highlight,
                    looks = looks,
                    optionalLabels = optional,
                )
            }
        }
        LooksLegend(looks, years = panel.overYears)
        Finding(panel, top = 12.dp)
    }
}

/** What came in beside what was spent, bucket by bucket, in Trends' colors for them. */
@Composable
internal fun PairedBarsPanel(panel: SavedPanel) {
    val bars = panel.series.map { it.bars }
    val (income, expenses) = bars
    ChartPanel(
        title = panel.title,
        legend = { LegendKeys(moneyKeys().filterIndexed { index, _ -> bars[index].any { it > 0 } }) },
    ) {
        PairedBars(income, expenses, selected = panel.highlight, looks = panel.buckets.map { it.look() })
        BucketLabels(panel.buckets, panel.highlight)
        LooksKey(panel) { income[it] > 0 || expenses[it] > 0 }
        Finding(panel, top = 12.dp)
    }
}

/** What each bucket saved, red where more went out than came in, the average dashed and in the legend. */
@Composable
internal fun SavedBarsPanel(panel: SavedPanel) {
    val saved = panel.series.single().bars
    ChartPanel(title = panel.title, legend = { AverageKey(panel.against) }) {
        SavedBars(
            saved = saved,
            average = panel.against?.value,
            selected = panel.highlight,
            looks = panel.buckets.map { it.look() },
        )
        BucketLabels(panel.buckets, panel.highlight)
        LooksKey(panel) { saved[it] != 0.0 }
        Finding(panel, top = 12.dp)
    }
}

/**
 * The share of income saved in each whole bucket, the average dashed and in the legend, and the
 * picked one's by its point, to a tenth of a percent as the model's words have it: over it, or, below
 * zero, where the line comes down to it, under it. While shares are hidden, its room alone is kept.
 */
@Composable
internal fun RateLinePanel(panel: SavedPanel) {
    val rates = panel.series.single().values
    ChartPanel(title = panel.title, legend = { AverageKey(panel.against) }) {
        RateLine(
            rates = rates,
            average = panel.against?.value,
            selected = panel.highlight,
            written = { if (hidesHints) "" else writtenShare(it) },
            writtenUnder = panel.highlight?.let(rates::get)?.let { it < 0 } ?: false,
        )
        BucketLabels(panel.buckets, panel.highlight)
        Finding(panel, top = 12.dp)
    }
}

/**
 * Each bucket's spending in parts, stacked: Fixed and Flexible as Trends names and colors them, their
 * dots in the legend, or categories in their own colors, taller as there are more of them, their dots
 * under the chart, as many to a row as fit, each name whole.
 */
@Composable
internal fun StackedBarsPanel(panel: SavedPanel) {
    val parts = panel.series.map { it.bars }
    // The payload's own two series are kept by its names for them, and never in a color, as a category is.
    val fixedAndChosen = panel.series.map { it.name } == listOf(FixedSeries, ChosenSeries) &&
        panel.series.all { it.color == null }
    val keys = if (fixedAndChosen) fixedAndFlexible() else panel.series.map { it.shown to it.name }
    val drawn = keys.filterIndexed { index, _ -> parts[index].any { it > 0 } }
    ChartPanel(title = panel.title, legend = { if (fixedAndChosen) LegendKeys(drawn) }) {
        StackedBars(
            series = parts,
            colors = keys.map { it.first },
            selected = panel.highlight,
            tag = "insights_stacked_chart",
            height = if (fixedAndChosen) 130.dp else 150.dp,
            looks = panel.buckets.map { it.look() },
        )
        BucketLabels(panel.buckets, panel.highlight)
        LooksKey(panel) { slot -> parts.any { it[slot] > 0 } }
        if (!fixedAndChosen) {
            Spacer(Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                drawn.forEach { (color, name) -> LegendDot(color, name) }
            }
        }
        Finding(panel, top = 12.dp)
    }
}

/**
 * What a budget spent in each month against what it allows in it, a tick over the bar, as Budgets
 * draws a range's months: in the accent, red past the tick, the running month's label marked.
 */
@Composable
internal fun BudgetTrackPanel(panel: SavedPanel) {
    val (spent, allowed) = panel.series.map { it.bars }
    val running = panel.buckets.indexOfFirst { !it.finished }.takeIf { it >= 0 }
    ChartPanel(title = panel.title, legend = {}) {
        TrackBars(
            tracks = allowed,
            fills = spent,
            looks = panel.buckets.map { it.look() },
            color = Nivy,
            height = 112.dp,
        )
        // The bars keep 8 dp from the chart's sides.
        BucketLabels(panel.buckets, highlight = running, modifier = Modifier.padding(horizontal = 8.dp))
        LooksKey(panel) { spent[it] > 0 }
        Finding(panel, top = 12.dp)
    }
}

/**
 * Income and spending as they add up through the period, a line each, ending in what each came to in
 * the [currency]: the axis runs to the period's last bucket, even one still to come.
 */
@Composable
internal fun AddedUpPanel(panel: SavedPanel, currency: String) {
    val keys = moneyKeys()
    val lines = panel.series.map { it.values.filterNotNull() }
    ChartPanel(title = panel.title, legend = { LegendKeys(keys, LegendMark.Line) }) {
        AddedUpLines(
            count = panel.buckets.size,
            lines = lines.zip(keys) { line, (color, _) -> AddedUpLine(line, color) },
            currency = currency,
        )
        pointsOf(panel.buckets)?.let { (points, step) ->
            val axis = addedUpAxis(points, step, reached = lines.first().lastIndex)
            // How far the lines got gives way to the period's ends, where it comes near one of them.
            AxisLabels(axis, optional = (1 until axis.lastIndex).toSet())
        }
        Finding(panel, top = 12.dp)
    }
}

// Income's and Expenses' color and name, as Trends has them.
@Composable
@ReadOnlyComposable
private fun moneyKeys(): List<Pair<Color, String>> = listOf(
    incomeGreen(MaterialTheme.colorScheme.surfaceVariant) to stringResource(R.string.income),
    MaterialTheme.colorScheme.onSurface to stringResource(R.string.expenses),
)

// Fixed and flexible spending's color and name, as Trends has them: Bills' and Spending money's
// shades, or, in minimal colors, greys by their place.
@Composable
@ReadOnlyComposable
private fun fixedAndFlexible(): List<Pair<Color, String>> = listOf(
    (if (ColorMode.minimal) minimalTone(0) else BucketShade.Bills.tone) to stringResource(R.string.month_fixed),
    (if (ColorMode.minimal) minimalTone(1) else BucketShade.SpendingMoney.tone) to
        stringResource(R.string.month_flexible),
)

// Each key's color and name in the legend's row, 12 dp apart, drawn as the chart draws it, by its [mark].
@Composable
private fun LegendKeys(keys: List<Pair<Color, String>>, mark: LegendMark = LegendMark.Dot) {
    keys.forEachIndexed { index, (color, name) ->
        if (index > 0) Spacer(Modifier.width(12.dp))
        LegendDot(color, name, mark = mark)
    }
}

// The average the chart dashes, "avg 389.70 EUR"; nothing without one.
@Composable
private fun AverageKey(average: SavedValue?) {
    average?.let { LegendText(stringResource(R.string.month_average_short, it.written)) }
}

// The key of the looks the [panel]'s buckets are drawn in, of those with something [drawn] only.
@Composable
private fun LooksKey(panel: SavedPanel, drawn: (Int) -> Boolean) {
    LooksLegend(
        looks = panel.buckets.filterIndexed { index, _ -> drawn(index) }.map { it.look() },
        years = panel.overYears,
    )
}

private fun SavedBucket.look(): BarLook = when {
    !finished -> BarLook.NotFinishedYet
    !whole -> BarLook.PartOf
    else -> BarLook.Whole
}

private val SavedPanel.overYears: Boolean get() = buckets.first().key.length == YearKey

// A bar a bucket: one without a value is drawn as nothing.
private val SavedSeries.bars: List<Double> get() = values.map { it ?: 0.0 }

// A category's own color as a chart draws it, in minimal colors its grey, and grey without one.
private val SavedSeries.shown: Color get() = color?.toComposeColor()?.asMark() ?: Gray

package com.nivy.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.data.insights.PanelFiller
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedItem
import com.nivy.data.insights.SavedOver
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedSplitParts
import com.nivy.data.insights.SavedValue
import com.nivy.design.system.colors.BucketShade
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.ui.R
import com.nivy.wallet.ui.component.BudgetRow
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.EndsLine
import com.nivy.wallet.ui.component.LabeledBars
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.ProgressBar
import com.nivy.wallet.ui.component.ShareRow
import com.nivy.wallet.ui.component.ShareRows
import com.nivy.wallet.ui.component.SplitBar
import com.nivy.wallet.ui.component.Stat
import com.nivy.wallet.ui.component.StatTiles
import com.nivy.wallet.ui.component.monthsSpan
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.formatDecimals
import kotlin.math.roundToInt

// An answer's panels, each drawn as its kind is: the title, with a legend beside it where the kind
// has one, the chart, then the finding and its notes. The words are as they were when the answer was
// read; every value is written as it's drawn, in the number format chosen by then, in the answer's
// currency, an amount hidden while the app hides any, and what hints at one while it hides only some.

/**
 * One [panel] of an answer, its words as they're shown, 16 dp under what's above it. One of a kind
 * a screen lends is drawn by the screen's own, of those [lent], from what the answer kept of it. A
 * kind this version doesn't draw, or a panel without what its kind draws, is skipped. The amounts
 * written here are in the [currency], and a salary split's slider is on its [splitStop]. It's drawn
 * inside [around], with which the page brings it in.
 */
@Composable
internal fun AnswerPanel(
    panel: SavedPanel,
    currency: String,
    lent: LentPanels,
    splitStop: SplitStop,
    around: @Composable (panel: @Composable () -> Unit) -> Unit,
) {
    val kind = PanelKind.of(panel.kind)
    if (kind?.filledBy == PanelFiller.Nivy) {
        val drawing = remember(panel, lent) { lent.drawing(panel) }
        if (drawing != null) {
            Spacer(Modifier.height(16.dp))
            around(drawing)
        }
    } else if (kind != null && drawn(kind, panel)) {
        Spacer(Modifier.height(16.dp))
        around { KindPanel(kind, panel, currency, splitStop) }
    }
}

// Whether a panel of [kind], one the model fills, has what the kind draws: as the reader keeps it,
// always.
private fun drawn(kind: PanelKind, panel: SavedPanel): Boolean = when (kind) {
    PanelKind.Finding -> true
    PanelKind.Tiles, PanelKind.Rows -> panel.items.isNotEmpty()
    PanelKind.Bars -> (panel.series.isEmpty() && panel.items.isNotEmpty()) || overBuckets(panel, series = 1)
    PanelKind.Shares -> panel.items.isNotEmpty() && (panel.against?.value ?: 0.0) > 0
    PanelKind.Split -> panel.split != null
    PanelKind.Budgets -> panel.budgets.isNotEmpty()
    PanelKind.Progress -> panel.items.size == 1 && (panel.against?.value ?: 0.0) > 0
    PanelKind.SavedBars, PanelKind.RateLine -> overBuckets(panel, series = 1)
    PanelKind.PairedBars, PanelKind.BudgetTrack -> overBuckets(panel, series = 2)
    PanelKind.StackedBars -> panel.series.isNotEmpty() && overBuckets(panel, series = panel.series.size)
    // Each line goes on from the first bucket to the last one gone by.
    PanelKind.AddedUp -> overBuckets(panel, series = 2) && panel.series.all { it.values.first() != null }
    else -> false
}

// Whether the panel has that many [series], each over all of its buckets.
private fun overBuckets(panel: SavedPanel, series: Int): Boolean =
    panel.buckets.isNotEmpty() && panel.series.size == series &&
        panel.series.all { it.values.size == panel.buckets.size }

// The panel of [kind] the answer [kept], as it's shown now.
@Composable
private fun KindPanel(kind: PanelKind, kept: SavedPanel, currency: String, splitStop: SplitStop) {
    val panel = kept.asShown(currency)
    when (kind) {
        PanelKind.Finding -> ChartPanel(title = panel.title, legend = {}) { Finding(panel, top = 0.dp) }
        PanelKind.Tiles -> TilesPanel(panel)
        PanelKind.Bars -> if (panel.series.isEmpty()) {
            ItemBarsPanel(panel, inFull = kept.items.map { it.copy(value = it.value.inFull(currency)) })
        } else {
            BucketBarsPanel(panel)
        }
        PanelKind.Shares -> panel.against?.let { SharesPanel(panel, it) }
        PanelKind.Rows -> ChartPanel(title = panel.title, legend = {}) { ItemRows(panel) }
        // With a share asked about, the slider's panel, whose words are all Nivy's; without one, the
        // split now.
        PanelKind.Split -> panel.split?.let { split ->
            val rate = panel.rate
            if (split.asked != null && rate != null) {
                SplitSliderPanel(split, rate, currency, splitStop)
            } else {
                SplitPanel(panel, split.now.asShown(currency))
            }
        }
        PanelKind.Budgets -> BudgetsPanel(panel, currency)
        PanelKind.Progress -> panel.against?.let { ProgressPanel(panel, panel.items.single(), it) }
        PanelKind.PairedBars -> PairedBarsPanel(panel)
        PanelKind.SavedBars -> SavedBarsPanel(panel)
        PanelKind.RateLine -> RateLinePanel(panel)
        PanelKind.StackedBars -> StackedBarsPanel(panel)
        PanelKind.BudgetTrack -> BudgetTrackPanel(panel)
        PanelKind.AddedUp -> AddedUpPanel(panel, currency)
        else -> Unit
    }
}

/** The [panel]'s finding, bold, and its grey notes, 4 dp apart, [top] under what's above. */
@Composable
internal fun Finding(panel: SavedPanel, top: Dp) {
    Spacer(Modifier.height(top))
    PanelNote(panel.finding)
    panel.notes.forEach { note ->
        Spacer(Modifier.height(4.dp))
        ContextNote(note)
    }
}

// The title, the finding and its notes in a panel, and 12 dp under it the figures as tiles, as
// Budgets has its tiles under a panel; a tile's line only of whole months, as the reader kept it.
@Composable
private fun TilesPanel(panel: SavedPanel) {
    ChartPanel(title = panel.title, legend = {}) { Finding(panel, top = 0.dp) }
    Spacer(Modifier.height(12.dp))
    StatTiles(
        stats = panel.items.map { item ->
            Stat(
                label = item.label,
                value = item.value.written,
                note = item.note,
                trend = item.trend?.takeIf { trend -> trend.none { it == null } }?.filterNotNull(),
            )
        },
        fillsRows = true,
    )
}

// Figures as bars in the text's color, each one's label under its bar and its value under the
// label, where every label and value fits its bar's slot at the text size shown, 8 dp to spare; the
// figures as rows where one doesn't, so that nothing overlaps or is cut. It goes by the figures written
// [inFull], so hiding amounts doesn't change which of the two it is.
@Composable
private fun ItemBarsPanel(panel: SavedPanel, inFull: List<SavedItem>) {
    ChartPanel(title = panel.title, legend = {}) {
        BoxWithConstraints {
            val fits = fitsSlots(inFull, panel.highlight, constraints.maxWidth / inFull.size)
            Column {
                if (fits) {
                    LabeledBars(
                        values = panel.items.map { it.value.value },
                        labels = panel.items.map { it.label },
                        color = MaterialTheme.colorScheme.onSurface,
                        highlight = panel.highlight,
                        notes = panel.items.map { it.value.underBar },
                    )
                    Finding(panel, top = 12.dp)
                } else {
                    ItemRows(panel)
                }
            }
        }
    }
}

// What's written under this value's bar: hidden ones leave their line empty, rather than fill it with asterisks.
private val SavedValue.underBar: String get() = if (isHidden) "" else written

// Whether each item's label and value fit a [slot] of that many pixels, 8 dp to spare, as the
// labels under bars write them: the [highlight]ed label bolder.
@Composable
private fun fitsSlots(items: List<SavedItem>, highlight: Int?, slot: Int): Boolean {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall
    val room = slot - with(LocalDensity.current) { SlotRoom.roundToPx() }
    return items.withIndex().all { (index, item) ->
        val label = style.copy(fontWeight = if (index == highlight) FontWeight.ExtraBold else FontWeight.Normal)
        measurer.measure(item.label, label).size.width <= room &&
            measurer.measure(item.value.written, style.copy(fontWeight = FontWeight.Normal)).size.width <= room
    }
}

// Parts of a whole, each its label over its amount, a bar of its share of the whole and the share,
// in the text's color, the whole in the legend; the bars alone while the shares are hidden.
@Composable
private fun SharesPanel(panel: SavedPanel, whole: SavedValue) {
    ChartPanel(
        title = panel.title,
        legend = { LegendText(stringResource(R.string.insights_budget_of, whole.written)) },
    ) {
        ShareRows(
            rows = panel.items.map { ShareRow(it.label, it.value.written, it.value.value / whole.value) },
            color = MaterialTheme.colorScheme.onSurface,
            highlight = panel.highlight,
            showsShares = !hidesHints,
        )
        Finding(panel, top = 16.dp)
    }
}

// Each figure a row, 12 dp apart, and 16 dp under them the finding.
@Composable
private fun ItemRows(panel: SavedPanel) {
    panel.items.forEachIndexed { index, item ->
        if (index > 0) Spacer(Modifier.height(12.dp))
        AnswerRow(title = item.label, value = item.value.written, note = item.note.ifEmpty { null })
    }
    Finding(panel, top = 16.dp)
}

// The salary split as it is [now] in one bar over a row a bucket, as Budgets has it, under the model's
// title, over its finding. Only ever a split without a share asked about: one with a share asked is the
// slider's panel (SplitSliderPanel).
@Composable
private fun SplitPanel(panel: SavedPanel, now: SavedSplitParts) {
    ChartPanel(title = panel.title, legend = { LegendText(now.salary.written) }) {
        SplitBar(barParts(now))
        Spacer(Modifier.height(16.dp))
        SplitRows(shown = now, now = null)
        Finding(panel, top = 16.dp)
    }
}

/**
 * A row a bucket, its dot beside it, each as [shown], with what it is [now] under it where that
 * differs; then what's left this month, in line with the buckets' names, and under it how far
 * earlier months went over, where it counts them. An amount below zero is red, whichever row it's on, but
 * for one that hides its sign.
 */
@Composable
internal fun SplitRows(shown: SavedSplitParts, now: SavedSplitParts?) {
    val rows = listOf(
        R.string.buckets_bills to SavedSplitParts::bills,
        R.string.buckets_investments to SavedSplitParts::investments,
        R.string.buckets_set_aside to SavedSplitParts::setAside,
        R.string.buckets_spending_money to SavedSplitParts::spendingMoney,
    )
    rows.forEachIndexed { index, (name, part) ->
        if (index > 0) Spacer(Modifier.height(12.dp))
        SplitRow(stringResource(name), part(shown), now?.let(part), dot = BucketShade.entries[index].shown)
    }
    Spacer(Modifier.height(12.dp))
    SplitRow(
        title = stringResource(R.string.insights_left_this_month),
        shown = shown.left,
        now = now?.left,
        modifier = Modifier.padding(start = DotSize + DotGap),
        counting = shown.over?.let { countingOver(it) },
    )
}

// How far earlier months went over, which what's left counts, in the Balance page's words:
// "Counting 100.00 EUR over in Oct".
@Composable
@ReadOnlyComposable
private fun countingOver(over: SavedOver): String =
    stringResource(R.string.month_counting_over, over.amount.written, monthsSpan(over.first, over.last))

// A row of the split: its [title] and its amount as [shown], red below zero, and in grey under it
// what it is [now], where that differs, and what it's [counting], a line each.
@Composable
private fun SplitRow(
    title: String,
    shown: SavedValue,
    now: SavedValue?,
    modifier: Modifier = Modifier,
    dot: Color? = null,
    counting: String? = null,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val was = now?.takeIf { it.value != shown.value }
    val lines = listOfNotNull(was?.let { stringResource(R.string.insights_now_amount, it.written) }, counting)
    val below = shown.value < 0 && !AmountPrivacy.hidesSign(AmountKind.Mixed)
    AnswerRow(
        title = title,
        value = shown.written,
        note = lines.joinToString("\n").ifEmpty { null },
        modifier = modifier,
        dot = dot,
        valueColor = if (below) expenseRed(panel) else MaterialTheme.colorScheme.onSurface,
    )
}

/** The buckets' parts of a split bar, Bills to Spending money, in their colors: none below zero. */
internal fun barParts(parts: SavedSplitParts): List<Pair<Double, Color>> =
    listOf(parts.bills, parts.investments, parts.setAside, parts.spendingMoney)
        .zip(BucketShade.entries) { part, shade -> part.value.coerceAtLeast(0.0) to shade.shown }

/**
 * The share of the salary a question asked about, [rate], as it was typed: "40%", "12.5%", "12.25%"; hidden as
 * any other share is.
 */
internal fun ratePercent(rate: Double): String {
    if (hidesHints) return HiddenAmount
    val hundredths = (rate * TenThousand).roundToInt()
    val digits = when {
        hundredths % Hundred == 0 -> 0
        hundredths % Ten == 0 -> 1
        else -> 2
    }
    return "${(hundredths.toDouble() / Hundred).formatDecimals(digits)}%"
}

// Each budget, 16 dp apart, what it spent against its limit, in the [currency]; the month picked
// out in the legend.
@Composable
private fun BudgetsPanel(panel: SavedPanel, currency: String) {
    val month = panel.highlight?.let { panel.buckets.getOrNull(it) }
    ChartPanel(title = panel.title, legend = { month?.let { LegendText(it.name) } }) {
        panel.budgets.forEachIndexed { index, budget ->
            if (index > 0) Spacer(Modifier.height(16.dp))
            BudgetRow(
                name = budget.name,
                spent = budget.spent.value,
                limit = budget.limit.value,
                currency = currency,
                // An answer hides all its amounts once any is hidden.
                kind = AmountKind.Mixed,
            )
        }
        Finding(panel, top = 16.dp)
    }
}

// How far a figure is to its [goal]: the [item] as a row over a bar in the accent, as progress is at
// every level, and under it the goal and how much of it the figure is.
@Composable
private fun ProgressPanel(panel: SavedPanel, item: SavedItem, goal: SavedValue) {
    val share = item.value.value / goal.value
    ChartPanel(title = panel.title, legend = {}) {
        AnswerRow(title = item.label, value = item.value.written, note = item.note.ifEmpty { null })
        Spacer(Modifier.height(8.dp))
        ProgressBar(share.coerceIn(0.0, 1.0), Nivy)
        Spacer(Modifier.height(8.dp))
        val style = MaterialTheme.typography.labelMedium
        EndsLine(
            modifier = Modifier.padding(horizontal = 8.dp),
            start = {
                Text(text = stringResource(R.string.insights_budget_of, goal.written), style = style.copy(color = Gray))
            },
            end = {
                Text(
                    text = shownShare(share),
                    style = style.copy(color = MaterialTheme.colorScheme.onSurface),
                )
            },
        )
        Finding(panel, top = 16.dp)
    }
}

// A row of a panel: its [title] at the start, whole, going on onto more lines rather than cut, and
// its [value] at the end, beside it where both fit, under it where they don't, still at the end;
// under them its grey [note], as long as it is, so that no name, amount or note is ever cut. With a
// [dot], the title and the note start past it, the dot beside the title's first line.
@Composable
private fun AnswerRow(
    title: String,
    value: String,
    note: String?,
    modifier: Modifier = Modifier,
    dot: Color? = null,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val titleStyle = MaterialTheme.typography.bodyMedium.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold,
    )
    val past = if (dot != null) DotSize + DotGap else 0.dp
    Column(modifier.padding(horizontal = 8.dp)) {
        EndsLine(
            start = { DottedTitle(title, titleStyle, dot) },
            end = { Text(text = value, style = MaterialTheme.typography.bodyMedium.copy(color = valueColor)) },
        )
        if (note != null) {
            Text(
                modifier = Modifier.padding(start = past),
                text = note,
                style = MaterialTheme.typography.labelSmall.copy(color = Gray),
            )
        }
    }
}

// The [title] in [style], after a [dot] of color, where there's one, beside the title's first line.
@Composable
private fun DottedTitle(title: String, style: TextStyle, dot: Color?) {
    Row {
        if (dot != null) {
            val line = rememberTextMeasurer().measure("A", style).size.height
            val top = (with(LocalDensity.current) { line.toDp() } - DotSize) / 2
            Box(
                Modifier
                    .padding(top = top.coerceAtLeast(0.dp))
                    .size(DotSize)
                    .background(dot, MaterialTheme.shapes.extraSmall),
            )
            Spacer(Modifier.width(DotGap))
        }
        Text(text = title, style = style)
    }
}

private const val Ten = 10
private const val Hundred = 100
private const val TenThousand = 10_000

// What a label under a bar keeps free of its slot, so that two side by side never touch.
private val SlotRoom = 8.dp

private val DotSize = 10.dp
private val DotGap = 8.dp

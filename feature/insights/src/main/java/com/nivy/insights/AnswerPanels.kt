package com.nivy.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedBucket
import com.nivy.data.insights.SavedItem
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedSplit
import com.nivy.data.insights.SavedSplitParts
import com.nivy.data.insights.SavedValue
import com.nivy.design.system.colors.BucketShade
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.BarLabel
import com.nivy.wallet.ui.component.BarLook
import com.nivy.wallet.ui.component.BudgetRow
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.EndsLine
import com.nivy.wallet.ui.component.LabeledBars
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.ProgressBar
import com.nivy.wallet.ui.component.ShareRow
import com.nivy.wallet.ui.component.ShareRows
import com.nivy.wallet.ui.component.SplitBar
import com.nivy.wallet.ui.component.Stat
import com.nivy.wallet.ui.component.StatTiles
import com.nivy.wallet.ui.component.barLabels
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.ui.component.pointLabel
import com.nivy.wallet.utils.formatDecimals
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.format.DateTimeParseException
import kotlin.math.roundToInt

// An answer's panels, each drawn as its kind is: the title, with a legend beside it where the kind
// has one, the chart, then the finding and its notes. Every value is as the phone wrote it when the
// answer was read; only a budget's spent, left or over is written here, in the answer's currency.

/**
 * The answer's [panels], in its order, each 16 dp under the one above. A kind this version doesn't
 * draw, or a panel without what its kind draws, is skipped. A budget's amounts are in [currency].
 */
@Composable
internal fun AnswerPanels(panels: List<SavedPanel>, currency: String) {
    panels.forEach { panel ->
        val kind = PanelKind.of(panel.kind)
        if (kind != null && drawn(kind, panel)) {
            Spacer(Modifier.height(16.dp))
            KindPanel(kind, panel, currency)
        }
    }
}

// Whether a panel of [kind] has what the kind draws: as the reader keeps it, always.
private fun drawn(kind: PanelKind, panel: SavedPanel): Boolean = when (kind) {
    PanelKind.Finding -> true
    PanelKind.Tiles, PanelKind.Rows -> panel.items.isNotEmpty()
    PanelKind.Bars -> panel.series.isEmpty() && panel.items.isNotEmpty() ||
        panel.series.singleOrNull()?.values?.size?.let { it == panel.buckets.size && it > 0 } == true
    PanelKind.Shares -> panel.items.isNotEmpty() && (panel.against?.value ?: 0.0) > 0
    PanelKind.Split -> panel.split != null
    PanelKind.Budgets -> panel.budgets.isNotEmpty()
    PanelKind.Progress -> panel.items.size == 1 && (panel.against?.value ?: 0.0) > 0
    else -> false
}

@Composable
private fun KindPanel(kind: PanelKind, panel: SavedPanel, currency: String) {
    when (kind) {
        PanelKind.Finding -> ChartPanel(title = panel.title, legend = {}) { Finding(panel, top = 0.dp) }
        PanelKind.Tiles -> TilesPanel(panel)
        PanelKind.Bars -> if (panel.series.isEmpty()) ItemBarsPanel(panel) else BucketBarsPanel(panel)
        PanelKind.Shares -> panel.against?.let { SharesPanel(panel, it) }
        PanelKind.Rows -> ChartPanel(title = panel.title, legend = {}) { ItemRows(panel) }
        // With a share asked about, the slider's panel, whose words are all Nivy's, even on an answer
        // kept before it, which held the model's title and finding; without one, the split now.
        PanelKind.Split -> panel.split?.let { split ->
            val rate = panel.rate
            if (split.asked != null && rate != null) {
                SplitSliderPanel(split, rate, currency)
            } else {
                SplitPanel(panel, split)
            }
        }
        PanelKind.Budgets -> BudgetsPanel(panel, currency)
        PanelKind.Progress -> panel.against?.let { ProgressPanel(panel, panel.items.single(), it) }
        else -> Unit
    }
}

// The finding, bold, and its grey notes, 4 dp apart, [top] under what's above.
@Composable
private fun Finding(panel: SavedPanel, top: Dp) {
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

// A series over the buckets, in the text's color, the bucket picked out standing out: a month
// still running light-filled and one the period has only part of outlined, as Budgets draws them,
// with a key of each look drawn 12 dp under the labels.
@Composable
private fun BucketBarsPanel(panel: SavedPanel) {
    val looks = panel.buckets.map { it.look() }
    val labels = bucketLabels(panel.buckets, panel.highlight)
    ChartPanel(title = panel.title, legend = {}) {
        LabeledBars(
            // A bucket without a value is drawn as nothing, as a bucket of nothing is.
            values = panel.series.single().values.map { it ?: 0.0 },
            labels = labels,
            color = MaterialTheme.colorScheme.onSurface,
            highlight = panel.highlight,
            looks = looks,
            optionalLabels = labels.indices.toSet() - staying(labels, panel.highlight),
        )
        LooksKey(looks, years = panel.buckets.first().key.length == YearKey)
        Finding(panel, top = 12.dp)
    }
}

private fun SavedBucket.look(): BarLook = when {
    !finished -> BarLook.NotFinishedYet
    !whole -> BarLook.PartOf
    else -> BarLook.Whole
}

// The labels under bars over the [buckets]: up to 6, each one's month's short name ("Nov"), day's
// number or year; more, only those Trends names (barLabels) and the [highlight]ed one, the others
// empty. Their names where a key isn't a day's, a month's or a year's.
@Composable
@ReadOnlyComposable
private fun bucketLabels(buckets: List<SavedBucket>, highlight: Int?): List<String> {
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

@Composable
@ReadOnlyComposable
private fun barLabel(point: LocalDate, label: BarLabel): String = when (label) {
    BarLabel.DayNumber -> "${point.dayOfMonth}"
    BarLabel.Date -> dayLabel(point)
    BarLabel.MonthName -> pointLabel(point, ChartStep.Month, spansYears = false)
    BarLabel.Year -> "${point.year}"
}

// The [buckets]' first days and the step between them, by their keys: days' ("2026-11-28"),
// months' ("2026-11") or years' ("2026"). Null where a key is none of them.
private fun pointsOf(buckets: List<SavedBucket>): Pair<List<LocalDate>, ChartStep>? = try {
    when (buckets.first().key.length) {
        DayKey -> buckets.map { LocalDate.parse(it.key) } to ChartStep.Day
        MonthKey -> buckets.map { YearMonth.parse(it.key).atDay(1) } to ChartStep.Month
        YearKey -> buckets.map { Year.parse(it.key).atDay(1) } to ChartStep.Year
        else -> null
    }
} catch (_: DateTimeParseException) {
    null
}

// A key of each look the bars have besides filled, as Budgets' range has them, going on onto more
// lines where large text needs it.
@Composable
private fun LooksKey(looks: List<BarLook>, years: Boolean) {
    val notFinished = BarLook.NotFinishedYet in looks
    val partOf = BarLook.PartOf in looks
    if (!notFinished && !partOf) return
    Spacer(Modifier.height(12.dp))
    FlowRow(
        modifier = Modifier.padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (notFinished) {
            LegendDot(Gray, stringResource(R.string.buckets_not_finished_yet), mark = LegendMark.LightFilled)
        }
        if (partOf) {
            val part = if (years) R.string.buckets_part_of_the_year else R.string.buckets_part_of_the_month
            LegendDot(Gray, stringResource(part), mark = LegendMark.Outlined)
        }
    }
}

// Figures as bars in the text's color, each one's label under its bar and its value under the
// label, where every label and value fits its bar's slot at the text size shown, 8 dp to spare; the
// figures as rows where one doesn't, so that nothing overlaps or is cut.
@Composable
private fun ItemBarsPanel(panel: SavedPanel) {
    ChartPanel(title = panel.title, legend = {}) {
        BoxWithConstraints {
            val fits = fitsSlots(panel.items, panel.highlight, constraints.maxWidth / panel.items.size)
            Column {
                if (fits) {
                    LabeledBars(
                        values = panel.items.map { it.value.value },
                        labels = panel.items.map { it.label },
                        color = MaterialTheme.colorScheme.onSurface,
                        highlight = panel.highlight,
                        notes = panel.items.map { it.value.written },
                    )
                    Finding(panel, top = 12.dp)
                } else {
                    ItemRows(panel)
                }
            }
        }
    }
}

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
// in the text's color, the whole in the legend.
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

// The salary split now in one bar over a row a bucket, as Budgets has it, under the model's title,
// over its finding. Only ever a split without a share asked about: one with a share asked is the
// slider's panel (SplitSliderPanel).
@Composable
private fun SplitPanel(panel: SavedPanel, split: SavedSplit) {
    ChartPanel(title = panel.title, legend = { LegendText(split.now.salary.written) }) {
        SplitBar(barParts(split.now))
        Spacer(Modifier.height(16.dp))
        SplitRows(shown = split.now, now = null)
        Finding(panel, top = 16.dp)
    }
}

/**
 * A row a bucket, its dot beside it, each as [shown], with what it is [now] under it where that
 * differs; then what's left this month, in line with the buckets' names. An amount below zero is
 * red, whichever row it's on.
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
    )
}

// A row of the split: its [title] and its amount as [shown], red below zero, and what it is [now]
// in grey under it where that differs.
@Composable
private fun SplitRow(
    title: String,
    shown: SavedValue,
    now: SavedValue?,
    modifier: Modifier = Modifier,
    dot: Color? = null,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val was = now?.takeIf { it.value != shown.value }
    AnswerRow(
        title = title,
        value = shown.written,
        note = was?.let { stringResource(R.string.insights_now_amount, it.written) },
        modifier = modifier,
        dot = dot,
        valueColor = if (shown.value < 0) expenseRed(panel) else MaterialTheme.colorScheme.onSurface,
    )
}

/** The buckets' parts of a split bar, Bills to Spending money, in their colors: none below zero. */
internal fun barParts(parts: SavedSplitParts): List<Pair<Double, Color>> =
    listOf(parts.bills, parts.investments, parts.setAside, parts.spendingMoney)
        .zip(BucketShade.entries) { part, shade -> part.value.coerceAtLeast(0.0) to shade.shown }

/** The share of the salary a question asked about, [rate], as it was typed: "40%", "12.5%", "12.25%". */
internal fun ratePercent(rate: Double): String {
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
            BudgetRow(name = budget.name, spent = budget.spent.value, limit = budget.limit.value, currency = currency)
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
                    text = percentTenths((share * Thousand).roundToInt()),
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

private const val YearKey = 4
private const val MonthKey = 7
private const val DayKey = 10

// Up to this many buckets, every one is named under its bar.
private const val AllNamed = 6

private const val Ten = 10
private const val Hundred = 100
private const val Thousand = 1000
private const val TenThousand = 10_000

// What a label under a bar keeps free of its slot, so that two side by side never touch.
private val SlotRoom = 8.dp

private val DotSize = 10.dp
private val DotGap = 8.dp

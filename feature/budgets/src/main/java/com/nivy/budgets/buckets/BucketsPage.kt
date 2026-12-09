package com.nivy.budgets.buckets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Blue
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.Orange
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.toComposeColor
import com.nivy.design.system.typography.numberHeadlineMedium
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ChartPointRing
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.GroupTitle
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.InfoRows
import com.nivy.wallet.ui.component.LeftOutLine
import com.nivy.wallet.ui.component.LeftOutNote
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.LikelyFillAlpha
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.SplitBar
import com.nivy.wallet.ui.component.Stat
import com.nivy.wallet.ui.component.StatTiles
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.heldMarker
import com.nivy.wallet.ui.component.holdPoints
import com.nivy.wallet.ui.component.likelyStroke
import com.nivy.wallet.ui.component.percent
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.ui.component.pointInRing
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.utils.amountAndCode
import kotlinx.collections.immutable.ImmutableList

/**
 * The month's buckets, over its budgets: the spending money left, its figures, how the salary is
 * split, the bills still due, and where what was spent went. [budgets] says whether budgets follow.
 * [carry]: what the months before didn't spend, carried over, on the running month. [onChange]
 * opens the buckets' sheet.
 */
@Composable
internal fun ColumnScope.BucketsSections(
    split: MonthSplit,
    currency: String,
    budgets: Boolean,
    carry: CarryLines?,
    onChange: () -> Unit,
) {
    SpendingMoneyLeftPanel(split, currency, carry)
    tileFigures(split)?.let {
        Spacer(Modifier.height(16.dp))
        BucketTiles(it, currency)
    }
    Spacer(Modifier.height(16.dp))
    SplitPanel(split, currency, onChange)
    if (split.bills.due.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        BillsDuePanel(split, currency)
    }
    if (showsSpendingSection(split, budgets)) GroupTitle(stringResource(R.string.buckets_from_spending_money))
    if (showsWhereItWent(split)) {
        WhereItWentPanel(split, currency)
        // 32 dp to the first budget, which keeps 24 above it.
        Spacer(Modifier.height(8.dp))
    }
}

/** Before a salary is set: what the buckets are, and the way to set them up. */
@Composable
internal fun SetUpBucketsPanel(onSetUp: () -> Unit) {
    ChartPanel(title = stringResource(R.string.buckets_split_salary), legend = {}) {
        Text(
            modifier = Modifier.padding(horizontal = 8.dp),
            text = stringResource(R.string.buckets_split_salary_text),
            style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
        )
        Spacer(Modifier.height(16.dp))
        NivyOutlinedButton(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("buckets_set_up"),
            text = stringResource(R.string.buckets_set_up),
            iconStart = R.drawable.ic_plus,
            solidBackground = true,
            onClick = onSetUp,
        )
    }
}

/**
 * A bucket's color, the same wherever it's drawn; in minimal colors a grey of its own, four of
 * them, as a range's bars stack all four: the spending money the theme's text color, as a hue is.
 */
internal fun bucketColor(bucket: Bucket): Color = if (ColorMode.minimal) {
    (if (ColorMode.dark) BucketTonesDark else BucketTonesLight)[bucket.ordinal]
} else {
    when (bucket) {
        Bucket.Bills -> Blue
        Bucket.Investments -> Orange
        Bucket.SetAside -> Green
        Bucket.SpendingMoney -> Nivy
    }
}

@Composable
@ReadOnlyComposable
internal fun bucketName(bucket: Bucket): String = stringResource(
    when (bucket) {
        Bucket.Bills -> R.string.buckets_bills
        Bucket.Investments -> R.string.buckets_investments
        Bucket.SetAside -> R.string.buckets_set_aside
        Bucket.SpendingMoney -> R.string.buckets_spending_money
    }
)

/** The spending money left; while a day is [held], by a finger or given, what was left after it. */
@Composable
internal fun SpendingMoneyLeftPanel(split: MonthSplit, currency: String, carry: CarryLines?, held: Int? = null) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    var touched by remember(split) { mutableStateOf<Int?>(null) }
    val reading = (held ?: touched)?.let { leftReading(split, it) }
    ChartPanel(
        modifier = Modifier.testTag("buckets_left"),
        title = stringResource(R.string.buckets_spending_money_left),
        legend = {
            when (val legend = daysLegend(split)) {
                is DaysLegend.Left -> LegendText(
                    pluralStringResource(R.plurals.buckets_days_left, legend.days, legend.days)
                )
                DaysLegend.LastDay -> LegendText(stringResource(R.string.buckets_last_day))
                null -> Unit
            }
        },
    ) {
        if (awaitsIncome(split)) {
            PanelNote(stringResource(R.string.buckets_no_income_yet))
            Spacer(Modifier.height(4.dp))
            ContextNote(stringResource(R.string.buckets_no_income_note))
            return@ChartPanel
        }
        // A month over that had no income doesn't wait for it any more.
        if (noIncome(split)) {
            PanelNote(stringResource(R.string.buckets_no_income))
            return@ChartPanel
        }
        val left = reading?.left ?: split.left
        Text(
            modifier = Modifier.padding(horizontal = 8.dp),
            text = amountAndCode(left, currency),
            style = MaterialTheme.typography.numberHeadlineMedium.copy(
                color = if (left < 0) expenseRed(panel) else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
            ),
        )
        Spacer(Modifier.height(4.dp))
        LeftLines(split, carry, reading, currency)
        // A month that hasn't started has nothing to chart or say yet.
        if (showsChart(split)) {
            Spacer(Modifier.height(20.dp))
            LeftChart(split, bucketColor(Bucket.SpendingMoney), held ?: touched) { touched = it }
            ChartLabels(split)
            Spacer(Modifier.height(12.dp))
            LinesLegend(split)
            Spacer(Modifier.height(16.dp))
            PanelNote(paceNoteText(paceNote(split), currency))
            chargedLaterOnChart(split)?.let {
                Spacer(Modifier.height(4.dp))
                ContextNote(stringResource(R.string.buckets_spent_charged_later, amountAndCode(it, currency)))
            }
        } else if (split.elapsed > 0) {
            Spacer(Modifier.height(16.dp))
            PanelNote(stringResource(R.string.buckets_nothing_left))
        }
    }
}

@Composable
@ReadOnlyComposable
private fun paceNoteText(note: PaceNote, currency: String): String = when (note) {
    is PaceNote.FromSetAside -> stringResource(R.string.buckets_from_set_aside, amountAndCode(note.amount, currency))
    is PaceNote.Ahead -> stringResource(R.string.buckets_ahead, amountAndCode(note.amount, currency))
    is PaceNote.Behind -> stringResource(R.string.buckets_behind, amountAndCode(note.amount, currency))
}

/**
 * The spending money left after each day so far, in its bucket's color, over the even pace,
 * dotted, which spends the same every day: from all that's free to nothing by the month's end. In
 * the current month today is marked. What's charged later continues the line past it, lighter. Its
 * legend and notes say in words what it draws, for screen readers. The [held] day, after its start,
 * is marked; a finger on the chart, up to today, tells [onHold] which it holds.
 */
@Composable
private fun LeftChart(split: MonthSplit, color: Color, held: Int?, onHold: (Int?) -> Unit) {
    val pace = Gray
    val ring = MaterialTheme.colorScheme.surfaceVariant
    val hold by rememberUpdatedState(onHold)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(140.dp)
            .testTag("buckets_left_chart")
            .holdPoints(split.days + 1, 1..split.elapsed) { hold(it) }
    ) {
        val left = leftAfterEachDay(split)
        val scale = chartScale(split)
        // Room for today's point at the top and bottom.
        val top = ChartPointRing.toPx()
        val bottom = size.height - ChartPointRing.toPx()
        fun x(day: Int) = dayEnd(split, day) * size.width
        fun y(amount: Double) = top + ((scale.high - amount) / (scale.high - scale.low)).toFloat() * (bottom - top)

        val evenPace = Path().apply {
            moveTo(x(0), y(scale.high))
            lineTo(x(split.days), y(0.0))
        }
        drawPath(evenPace, pace, style = likelyStroke())
        val today = Offset(x(split.elapsed), y(left.last()))
        if (split.current) {
            drawLine(
                pace,
                Offset(today.x, 0f),
                Offset(today.x, size.height),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(Dash.toPx(), Dash.toPx())),
            )
        }
        val later = leftAsChargesCome(split)
        if (later.isNotEmpty()) {
            val points = later.indices.map { Offset(x(split.elapsed + it), y(later[it])) }
            chartLine(points, color.copy(alpha = LikelyFillAlpha))
        }
        chartLine(left.indices.map { Offset(x(it), y(left[it])) }, color)
        if (split.current) pointInRing(today, color, ring)
        held?.takeIf { it in left.indices }?.let { heldMarker(Offset(x(it), y(left[it])), color, ring, pace) }
    }
}

// The chart's lines by their colors: the even pace and, while something is charged later, the lighter line.
@Composable
private fun LinesLegend(split: MonthSplit) {
    Row(modifier = Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendDot(Gray, stringResource(R.string.buckets_even_pace))
        if (chargedLaterOnChart(split) != null) {
            Spacer(Modifier.width(12.dp))
            LegendDot(
                color = bucketColor(Bucket.SpendingMoney).copy(alpha = LikelyFillAlpha),
                label = stringResource(R.string.buckets_charged_later_line),
            )
        }
    }
}

// The month's first and last days under the chart, and today between them in the current month,
// unless it's so near an end that the labels would meet.
@Composable
private fun ChartLabels(split: MonthSplit) {
    val today = dayEnd(split, split.elapsed).takeIf { split.current && it > EdgeRoom && it < 1 - EdgeRoom }
    val labels = buildList {
        add(0f to dayLabel(split.firstDay))
        if (today != null) add(today to stringResource(R.string.today))
        add(1f to dayLabel(split.firstDay.plusDays(split.days - 1L)))
    }
    AxisLabels(labels, selectedIndex = if (today != null) 1 else null)
}

@Composable
private fun BucketTiles(tiles: TileFigures, currency: String) {
    StatTiles(
        listOf(
            if (tiles.ongoing) {
                Stat(
                    label = stringResource(R.string.buckets_left_a_day),
                    value = amountAndCode(tiles.perDay, currency),
                    note = pluralStringResource(R.plurals.buckets_for_days, tiles.perDayDays, tiles.perDayDays),
                )
            } else {
                Stat(
                    label = stringResource(R.string.buckets_spent_a_day),
                    value = amountAndCode(tiles.perDay, currency),
                    note = pluralStringResource(R.plurals.buckets_over_days, tiles.perDayDays, tiles.perDayDays),
                )
            },
            Stat(
                label = stringResource(if (tiles.ongoing) R.string.buckets_spent_so_far else R.string.buckets_spent),
                value = amountAndCode(tiles.spent, currency),
                note = tiles.spentShare?.let { stringResource(R.string.buckets_of_the_total, percent(it)) }.orEmpty(),
            ),
            Stat(
                label = stringResource(
                    if (tiles.ahead) R.string.buckets_ahead_of_pace else R.string.buckets_behind_pace
                ),
                value = amountAndCode(tiles.pace, currency),
                note = stringResource(R.string.buckets_by, dayLabel(tiles.by)),
            ),
            Stat(
                label = stringResource(R.string.buckets_put_away),
                value = amountAndCode(tiles.putAway, currency),
                note = stringResource(R.string.buckets_put_away_note),
            ),
        )
    )
}

@Composable
private fun SplitPanel(split: MonthSplit, currency: String, onChange: () -> Unit) {
    ChartPanel(
        title = stringResource(R.string.buckets_how_split),
        legend = { LegendText(amountAndCode(split.salary, currency)) },
    ) {
        splitSteps(split).forEachIndexed { index, step ->
            if (index > 0) Spacer(Modifier.height(16.dp))
            // What's left of the spending money in the text's color, what's over it in red.
            val noteColor = when {
                step.bucket != Bucket.SpendingMoney -> Gray
                split.left >= 0 -> MaterialTheme.colorScheme.onSurface
                else -> expenseRed(MaterialTheme.colorScheme.surfaceVariant)
            }
            Step(step, stepNote(step.bucket, split, currency), noteColor, currency)
        }
        PanelLeftOut(salaryLeftOut(split.leftOut, split.fromIncome), currency)
        Spacer(Modifier.height(20.dp))
        NivyOutlinedButton(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("buckets_change"),
            text = stringResource(R.string.buckets_change),
            iconStart = R.drawable.ic_edit,
            solidBackground = true,
            onClick = onChange,
        )
    }
}

@Composable
@ReadOnlyComposable
private fun stepNote(bucket: Bucket, split: MonthSplit, currency: String): String = when (bucket) {
    Bucket.Bills -> when (val note = billsNote(split)) {
        is BillsNote.StillDue -> stringResource(R.string.buckets_still_due, amountAndCode(note.amount, currency))
        BillsNote.AllPaid -> stringResource(R.string.buckets_all_paid)
        BillsNote.NoPlanned -> stringResource(R.string.no_planned_payments)
    }
    Bucket.Investments -> when (val note = investmentsNote(split)) {
        is InvestmentsNote.StillToMove ->
            stringResource(R.string.buckets_still_to_move, amountAndCode(note.amount, currency))
        is InvestmentsNote.MovedTo -> stringResource(R.string.buckets_moved_to, note.account)
        is InvestmentsNote.MovedToMany ->
            pluralStringResource(R.plurals.buckets_moved_to_accounts, note.accounts, note.accounts)
        InvestmentsNote.NothingMoved -> stringResource(R.string.buckets_nothing_moved)
    }
    Bucket.SetAside -> stringResource(R.string.buckets_kept_locked)
    Bucket.SpendingMoney -> if (split.left >= 0) {
        stringResource(R.string.buckets_left, amountAndCode(split.left, currency))
    } else {
        stringResource(R.string.buckets_over, amountAndCode(-split.left, currency))
    }
}

// A step of the split: the bucket's name beside its amount, its note, in [noteColor], beside its
// share of the salary, and under them its part of the salary on a track, starting where the
// buckets before it end.
@Composable
private fun Step(step: SplitStep, note: String, noteColor: Color, currency: String) {
    val color = bucketColor(step.bucket)
    PairRow(
        dot = color,
        title = bucketName(step.bucket),
        value = (if (step.comesOut) "-" else "") + amountAndCode(step.amount, currency),
        note = note,
        trailing = step.tenths?.let(::percentTenths),
        noteColor = noteColor,
    )
    Spacer(Modifier.height(8.dp))
    val track = MaterialTheme.colorScheme.surface
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(12.dp)
    ) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, size = size, cornerRadius = radius)
        if (step.width > 0) {
            drawRoundRect(
                color = color,
                topLeft = Offset(step.start * size.width, 0f),
                size = Size(step.width * size.width, size.height),
                cornerRadius = radius,
            )
        }
    }
}

@Composable
private fun BillsDuePanel(split: MonthSplit, currency: String) {
    val red = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
    ChartPanel(
        title = stringResource(R.string.buckets_bills_due),
        legend = { LegendText(amountAndCode(split.bills.stillDue, currency)) },
    ) {
        InfoRows(split.bills.due) { bill ->
            InfoRow(
                lead = dayLabel(bill.day),
                title = bill.title ?: stringResource(R.string.buckets_planned_payment),
                note = bill.account,
                value = "-${amountAndCode(bill.amount, currency)}",
                valueColor = red,
            )
        }
    }
}

@Composable
private fun WhereItWentPanel(split: MonthSplit, currency: String) {
    ChartPanel(
        title = stringResource(R.string.buckets_where_it_went),
        legend = { LegendText(stringResource(R.string.buckets_spent_amount, amountAndCode(split.spent, currency))) },
    ) {
        // Everything spent may have been left out: then only that is said.
        if (split.spent > 0) WhereItWentRows(whereItWent(split), currency)
        PanelLeftOut(whereItWentLeftOut(split.leftOut), currency, top = if (split.spent > 0) 16.dp else 0.dp)
    }
}

/** What a panel's figures leave out, under them, [top] below them: nothing when nothing was left out. */
@Composable
internal fun PanelLeftOut(lines: ImmutableList<LeftOutLine>, currency: String, top: Dp = 16.dp) {
    if (lines.isEmpty()) return
    Spacer(Modifier.height(top))
    LeftOutNote(lines, currency)
}

/**
 * Where what was spent went: one bar split by category, then a row a category, its dot in the
 * category's color, grey for the rest of them and for what has none. Over a range, each with what
 * it comes to a month.
 */
@Composable
internal fun WhereItWentRows(rows: List<SpendRow>, currency: String) {
    SplitBar(rows.map { it.amount to spendColor(it) })
    Spacer(Modifier.height(16.dp))
    InfoRows(rows) { row ->
        val title = when {
            row.rest -> stringResource(R.string.buckets_other)
            else -> row.name ?: stringResource(R.string.unspecified)
        }
        val aMonth = row.aMonth
        if (aMonth != null) {
            PairRow(
                dot = spendColor(row),
                title = title,
                value = amountAndCode(row.amount, currency),
                note = stringResource(R.string.buckets_a_month, amountAndCode(aMonth, currency)),
                trailing = percentTenths(row.tenths),
            )
        } else {
            InfoRow(
                dot = spendColor(row),
                title = title,
                value = amountAndCode(row.amount, currency),
                trailing = percentTenths(row.tenths),
            )
        }
    }
}

/**
 * A row in a panel as a step of the split is, without its track: a [dot], the [title] beside its
 * [value], in [valueColor], and under them the [note], of up to [noteLines] lines, in [noteColor],
 * beside the [trailing] share. Each pair has a line of its own, so that on a narrow phone a long
 * name, a note and an amount in the thousands all keep their room.
 */
@Composable
internal fun PairRow(
    dot: Color,
    title: String,
    value: String,
    note: String? = null,
    trailing: String? = null,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    noteLines: Int = 1,
    noteColor: Color = Gray,
) {
    Column {
        Row(modifier = Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(StepDot)
                    .background(dot, MaterialTheme.shapes.extraSmall)
            )
            Spacer(Modifier.width(StepDotGap))
            Text(
                modifier = Modifier.weight(1f),
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = value,
                maxLines = 1,
                style = MaterialTheme.typography.bodyMedium.copy(color = valueColor),
            )
        }
        if (note != null || trailing != null) {
            // Under the name, past the dot.
            Row(modifier = Modifier.padding(start = 8.dp + StepDot + StepDotGap, end = 8.dp)) {
                Text(
                    modifier = Modifier
                        .weight(1f)
                        .alignByBaseline(),
                    text = note.orEmpty(),
                    maxLines = noteLines,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall.copy(color = noteColor),
                )
                if (trailing != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        modifier = Modifier.alignByBaseline(),
                        text = trailing,
                        maxLines = 1,
                        style = MaterialTheme.typography.labelMedium.copy(color = Gray, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }
}

// A category's color as the app shows it, its grey in minimal colors.
private fun spendColor(row: SpendRow): Color = row.color?.value?.toComposeColor() ?: Gray

private const val EdgeRoom = 0.12f
private val Dash = 4.dp

// The buckets' greys in minimal colors, each at 3:1 or more against the panels' grey, as the
// minimal tones are, but four of them.
private val BucketTonesLight = listOf(Color(0xFF3F3F44), Color(0xFF636368), Color(0xFF86868B), Color(0xFF000000))
private val BucketTonesDark = listOf(Color(0xFFC6C6C6), Color(0xFF9E9E9E), Color(0xFF7A7A7A), Color(0xFFFFFFFF))

// A step's dot and its distance from the name, as a row's in a panel.
private val StepDot = 10.dp
private val StepDotGap = 10.dp

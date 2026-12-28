package com.nivy.budgets.buckets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivy.design.system.colors.BucketShade
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.asMark
import com.nivy.design.system.colors.toComposeColor
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.GroupTitle
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.InfoRows
import com.nivy.wallet.ui.component.LeftOutLine
import com.nivy.wallet.ui.component.LeftOutNote
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.SplitBar
import com.nivy.wallet.ui.component.Stat
import com.nivy.wallet.ui.component.StatTiles
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.ui.component.shareTenths
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.keptAmount
import kotlinx.collections.immutable.ImmutableList

/**
 * The month's buckets, over its budgets: the spending money left, its figures, how the salary is
 * split, the bills still due, and where what was spent went. [budgets] says whether budgets follow.
 * [carry]: what the months before didn't spend, carried over, on the running month. [splitShown]:
 * what the salary's split shows of the month. [onChange] opens the buckets' sheet.
 */
@Composable
internal fun ColumnScope.BucketsSections(
    split: MonthSplit,
    currency: String,
    budgets: Boolean,
    carry: CarryLines?,
    splitShown: SplitShown,
    onChange: () -> Unit,
) {
    SpendingMoneyLeftPanel(split, currency, carry)
    tileFigures(split)?.let {
        Spacer(Modifier.height(16.dp))
        BucketTiles(it, split, carry, currency)
    }
    Spacer(Modifier.height(16.dp))
    SalarySplitPanel(splitShown, split, currency, onChange)
    if (split.bills.due.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        BillsDuePanel(split, currency)
    }
    if (showsSpendingSection(split, budgets)) GroupTitle(stringResource(R.string.buckets_from_spending_money))
    if (showsWhereItWent(split)) WhereItWentPanel(split, currency)
}

/**
 * Before a salary is set: what the buckets are, and the way to set them up. With no budget either,
 * the tab's one empty state: under it, a line that introduces the other way to start, and the way
 * to add a budget, [onAddBudget], outlined as the second of the two.
 */
@Composable
internal fun SetUpBucketsPanel(onSetUp: () -> Unit, onAddBudget: (() -> Unit)? = null) {
    ChartPanel(title = stringResource(R.string.buckets_split_salary), legend = {}) {
        Text(
            modifier = Modifier.padding(horizontal = 8.dp),
            text = stringResource(R.string.buckets_split_salary_text),
            style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
        )
        Spacer(Modifier.height(16.dp))
        NivyButton(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("buckets_set_up"),
            text = stringResource(R.string.buckets_set_up),
            wrapContentMode = false,
            onClick = onSetUp,
        )
        if (onAddBudget != null) {
            Spacer(Modifier.height(24.dp))
            Text(
                modifier = Modifier.padding(horizontal = 8.dp),
                text = stringResource(R.string.buckets_or_add_a_budget),
                style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
            )
            Spacer(Modifier.height(12.dp))
            NivyOutlinedButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("buckets_add_budget"),
                text = stringResource(R.string.buckets_add_a_budget),
                iconStart = null,
                borderColor = MaterialTheme.colorScheme.surface,
                onClick = onAddBudget,
            )
        }
    }
}

/**
 * A bucket's color, the same wherever it's drawn, Insights too ([BucketShade.shown]): a shade of the
 * accent; in minimal colors a gray of its own, four of them, as a range's bars stack all four: the
 * spending money the theme's text color, as a hue is.
 */
internal fun bucketColor(bucket: Bucket): Color = when (bucket) {
    Bucket.Bills -> BucketShade.Bills
    Bucket.Investments -> BucketShade.Investments
    Bucket.SetAside -> BucketShade.SetAside
    Bucket.SpendingMoney -> BucketShade.SpendingMoney
}.shown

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

/**
 * The spending money left; while what earlier months didn't spend carries over, [carry], all there
 * is in all, with this month's own under it. While a day is [held], by a finger or given, what was
 * left after it. While only some amounts are hidden there's no chart, which would tell what's left from
 * what was spent, nor is it said that nothing is left: only what's charged later.
 */
@Composable
internal fun SpendingMoneyLeftPanel(split: MonthSplit, currency: String, carry: CarryLines?, held: Int? = null) {
    var touched by remember(split) { mutableStateOf<Int?>(null) }
    val reading = (held ?: touched)?.let { leftReading(split, it) }
    ChartPanel(
        modifier = Modifier.testTag("buckets_left"),
        title = stringResource(R.string.buckets_spending_money_left),
        legend = { daysLegend(split)?.let { DaysLeftText(it) } },
    ) {
        if (awaitsIncome(split)) {
            PanelNote(
                if (split.current) {
                    stringResource(R.string.buckets_no_income_yet)
                } else {
                    stringResource(R.string.buckets_no_income_yet_in, splitMonthName(split))
                }
            )
            Spacer(Modifier.height(4.dp))
            ContextNote(stringResource(R.string.buckets_no_income_note))
            return@ChartPanel
        }
        // A finished month that had no income doesn't wait for it any more: it says so once, here,
        // with what it spent.
        if (noIncome(split)) {
            PanelNote(stringResource(R.string.buckets_no_income, splitMonthName(split)))
            if (split.spent > 0) {
                Spacer(Modifier.height(4.dp))
                PanelNote(
                    text = stringResource(
                        R.string.buckets_spent_amount,
                        amountAndCode(split.spent, currency, AmountKind.Spending),
                    ),
                    fontWeight = FontWeight.Normal,
                )
            }
            return@ChartPanel
        }
        if (carry != null) {
            InAllLeft(split.left, split.free, carry, reading, currency)
        } else {
            LeftAmount(reading?.left ?: split.left, currency)
            Spacer(Modifier.height(4.dp))
            LeftLines(split, reading, currency)
        }
        // A month that hasn't started has nothing to chart or say yet.
        if (BucketKinds.OnTab.hidesHints) {
            chargedLaterOnChart(split)?.let {
                Spacer(Modifier.height(12.dp))
                ChargedLaterNote(it, currency, AmountKind.Spending)
            }
        } else if (showsChart(split)) {
            val byDay = remember(split) { leftByDay(split) }
            Spacer(Modifier.height(20.dp))
            LeftChart(byDay, held ?: touched) { touched = it }
            LeftLabels(byDay, todayLabel(split))
            LeftNotes(paceNote(split), chargedLaterOnChart(split), currency, thisMonth = carry != null)
        } else if (split.elapsed > 0) {
            Spacer(Modifier.height(16.dp))
            PanelNote(stringResource(R.string.buckets_nothing_left))
        }
    }
}

// Today's label under the chart, in the current month, unless it's so near an end that the labels would meet.
@Composable
@ReadOnlyComposable
private fun todayLabel(split: MonthSplit): String? {
    val today = dayEnd(split, split.elapsed)
    return stringResource(R.string.today).takeIf { split.current && today > EdgeRoom && today < 1 - EdgeRoom }
}

/**
 * The month's figures, as tiles: while days are left, what's left a day, what was spent so far, what
 * was spent a day on average, and what was put away; once none is, the three last, the third the
 * whole row. While what earlier months didn't spend carries over, [carry], "Left a day" says what it
 * counts of it. What was spent names the whole its share is of, this month's spending money, alone where
 * the share would tell it.
 */
@Composable
private fun BucketTiles(tiles: TileFigures, split: MonthSplit, carry: CarryLines?, currency: String) {
    val carried = carry?.let { carriedADay(split, it) }
    val leftADay = when {
        carried != null -> carriedADayStat(carried, currency)
        tiles.perDay != null -> Stat(
            label = stringResource(R.string.buckets_left_a_day),
            value = amountAndCode(tiles.perDay, currency, AmountKind.Flow),
            note = pluralStringResource(R.plurals.buckets_for_days, tiles.perDayDays, tiles.perDayDays),
        )
        else -> null
    }
    val free = keptAmount(split.free, currency, AmountKind.Flow)
    StatTiles(
        listOfNotNull(
            leftADay,
            Stat(
                label = stringResource(if (tiles.ongoing) R.string.buckets_spent_so_far else R.string.buckets_spent),
                value = amountAndCode(tiles.spent, currency, AmountKind.Spending),
                note = when {
                    BucketKinds.OnTab.hidesHints -> stringResource(R.string.buckets_of, free)
                    tiles.spentShare == null -> ""
                    else ->
                        stringResource(R.string.buckets_share_of, percentTenths(shareTenths(tiles.spentShare)), free)
                },
            ),
            Stat(
                label = stringResource(R.string.buckets_spent_a_day),
                value = amountAndCode(tiles.spentADay, currency, AmountKind.Spending),
                note = pluralStringResource(R.plurals.buckets_on_average_days, tiles.daysGone, tiles.daysGone),
            ),
            Stat(
                label = stringResource(R.string.buckets_put_away),
                value = amountAndCode(tiles.putAway, currency, AmountKind.Flow),
                note = stringResource(R.string.buckets_put_away_note),
            ),
        ),
        fillsRows = true,
    )
}

@Composable
private fun BillsDuePanel(split: MonthSplit, currency: String) {
    ChartPanel(
        title = stringResource(R.string.buckets_bills_due),
        legend = { LegendText(amountAndCode(split.bills.stillDue, currency, AmountKind.Spending)) },
    ) {
        InfoRows(split.bills.due) { bill ->
            InfoRow(
                lead = dayLabel(bill.day),
                title = bill.title ?: stringResource(R.string.buckets_planned_payment),
                note = bill.account,
                wholeNote = true,
                // Money out, in the text's color, its minus sign kept.
                value = "-${amountAndCode(bill.amount, currency, AmountKind.Spending)}",
                wrapsTitle = true,
            )
        }
    }
}

/** Where what was spent went, by category, and what the statistics leave out of it. */
@Composable
internal fun WhereItWentPanel(split: MonthSplit, currency: String) {
    ChartPanel(
        title = stringResource(R.string.buckets_where_it_went),
        legend = {
            val spent = amountAndCode(split.spent, currency, AmountKind.Spending)
            LegendText(stringResource(R.string.buckets_spent_amount, spent))
        },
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
                value = amountAndCode(row.amount, currency, AmountKind.Spending),
                note = stringResource(
                    R.string.buckets_a_month,
                    amountAndCode(aMonth, currency, AmountKind.Spending),
                ),
                trailing = percentTenths(row.tenths),
            )
        } else {
            // A long name goes on onto a second line, as the pie chart's rows do, never cut.
            InfoRow(
                dot = spendColor(row),
                title = title,
                value = amountAndCode(row.amount, currency, AmountKind.Spending),
                trailing = percentTenths(row.tenths),
                wrapsTitle = true,
            )
        }
    }
}

/**
 * A row in a panel as a step of the split is: a [dot], the [title] beside its [value], in
 * [valueColor], and under them the [note], of up to [noteLines] lines, in [noteColor], beside the
 * [trailing] share. Each pair has a line of its own, so that on a narrow phone a long name, a note
 * and an amount in the thousands all keep their room. A name too long for its line goes on onto
 * more, never cut, and the row then lines up at its top, the dot beside the name's first line.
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
    // Whether the name took a second line: set as it's laid out, and read only as the row places what
    // it holds, so that the row lines up at its top on the very frame the name wraps in.
    val wraps = remember { mutableStateOf(false) }
    val alignment = remember {
        Alignment.Vertical { size, space ->
            (if (wraps.value) Alignment.Top else Alignment.CenterVertically).align(size, space)
        }
    }
    Column {
        Row(modifier = Modifier.padding(horizontal = 8.dp), verticalAlignment = alignment) {
            Box(
                Modifier
                    .offset { IntOffset(0, if (wraps.value) WrappedDotTop.roundToPx() else 0) }
                    .size(StepDot)
                    .background(dot, MaterialTheme.shapes.extraSmall)
            )
            Spacer(Modifier.width(StepDotGap))
            Text(
                modifier = Modifier.weight(1f),
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
                onTextLayout = { wraps.value = it.lineCount > 1 },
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

// A category's color as the app shows it on a panel, in minimal colors its grey as a mark (asMark).
private fun spendColor(row: SpendRow): Color = row.color?.value?.toComposeColor()?.asMark() ?: Gray

private const val EdgeRoom = 0.12f

// A step's dot and its distance from the name, as a row's in a panel; and how far down the dot sits
// once the name wraps, beside its first line at any text size, as a panel's row puts it.
private val StepDot = 10.dp
private val StepDotGap = 10.dp
private val WrappedDotTop = 6.sp

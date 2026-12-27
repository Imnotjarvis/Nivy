package com.nivy.transactions

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.R
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.holdPoints
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.amountKind
import com.nivy.wallet.utils.format
import kotlin.math.roundToInt

// The parts of an account's next days that its page and an answer draw alike: the strip of the days,
// its labels, and the notes on them. What a day closes at is a balance ahead, which mixes every amount
// (AmountKind.Mixed), as its amounts are when nothing else is said.

/**
 * Whether a day's [close] shows as below zero, in red or in words: not while only some amounts are hidden, as
 * the payments that show and the day they take it there would tell the balance, or the other way round.
 */
internal fun showsBelowZero(close: Double): Boolean = close < 0 && !AmountPrivacy.hidesSign(AmountKind.Mixed)

/**
 * The days [ahead] as a strip of cells, today first: red where the balance closes below zero, if that
 * shows ([showsBelowZero]), else a neutral tone apart from the panel's, and a dot under each day
 * something counts on, red under a red day. Today's cell is outlined, or the [held] one. With [onHold],
 * a finger on the strip, and moving along it, a tick a day, tells it the day under it; one moving up or
 * down scrolls the page. Without, the strip stands still.
 */
@Composable
internal fun DayStrip(ahead: DaysAhead, held: Int? = null, onHold: ((Int?) -> Unit)? = null) {
    val red = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
    val calm = MaterialTheme.colorScheme.surface
    val outline = MaterialTheme.colorScheme.onSurface
    val dot = Gray
    val radius = AppCornerRadius.value
    val hold by rememberUpdatedState(onHold)
    val haptics = LocalHapticFeedback.current
    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .height(StripHeight)
            .testTag("next_days_strip"),
        content = {
            Canvas(Modifier) {
                val gap = CellGap.toPx()
                val cell = cellWidth(size.width, gap)
                val height = CellHeight.toPx()
                val corner = minOf(cell * (radius / CornerScale), cell / 2)
                ahead.closes.forEachIndexed { index, close ->
                    val left = index * (cell + gap)
                    val below = showsBelowZero(close)
                    drawRoundRect(
                        color = if (below) red else calm,
                        topLeft = Offset(left, 0f),
                        size = Size(cell, height),
                        cornerRadius = CornerRadius(corner),
                    )
                    if (index in ahead.marked) {
                        drawCircle(
                            color = if (below) red else dot,
                            radius = DotSize.toPx() / 2,
                            center = Offset(left + cell / 2, height + DotGap.toPx() + DotSize.toPx() / 2),
                        )
                    }
                }
                // Inside its cell, clear of the next.
                val stroke = OutlineWidth.toPx()
                drawRoundRect(
                    color = outline,
                    topLeft = Offset((held ?: 0) * (cell + gap) + stroke / 2, stroke / 2),
                    size = Size(cell - stroke, height - stroke),
                    cornerRadius = CornerRadius((corner - stroke / 2).coerceAtLeast(0f)),
                    style = Stroke(stroke),
                )
            }
            // Where a finger holds a day: the strip and its reach past each end ([stripReach]).
            if (onHold != null) {
                Box(Modifier.holdPoints(NextDaysCount + 2, 1..NextDaysCount, haptics) { hold?.invoke(it?.minus(1)) })
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = StripHeight.roundToPx()
        val reach = stripReach(width.toFloat(), CellGap.toPx())
        val strip = measurables[0].measure(Constraints.fixed(width, height))
        val touch = measurables.getOrNull(1)?.measure(Constraints.fixed(width + 2 * reach, height))
        layout(width, height) {
            strip.place(0, 0)
            touch?.place(-reach, 0)
        }
    }
}

// A cell's width on a strip [width] wide, its cells [gap] apart, in pixels.
private fun cellWidth(width: Float, gap: Float): Float = (width - gap * (NextDaysCount - 1)) / NextDaysCount

/**
 * How far past each of its ends a strip [width] wide, its cells [gap] apart, takes a finger, in
 * pixels: half a cell and a gap. Over the strip and that reach, the points a finger holds, two more
 * than the days and spread evenly, are then the cells' middles, and one past each end, which holds
 * the end's day: a finger holds the cell it's on, to the end cells' outer edges.
 */
internal fun stripReach(width: Float, gap: Float): Int = (cellWidth(width, gap) / 2 + gap).roundToInt()

/**
 * The labels under the strip of the days [ahead], [past] or not, as [stripLabels] has them: the two in
 * between give way where they'd meet an end's.
 */
@Composable
internal fun StripLabels(ahead: DaysAhead, past: Boolean = false) {
    AxisLabels(labels = stripLabels(ahead, past), optional = setOf(1, 2))
}

/**
 * "Today" under the first cell, or its date once that day is [past], then three days spread evenly, the
 * last the window's: each under its cell's middle.
 */
@Composable
@ReadOnlyComposable
internal fun stripLabels(ahead: DaysAhead, past: Boolean = false): List<Pair<Float, String>> {
    val last = NextDaysCount - 1
    val spread = (1..LabelsAhead).map { (it * last / LabelsAhead.toFloat()).roundToInt() }
    val first = if (past) dayLabel(ahead.today) else stringResource(R.string.today)
    return listOf(middle(0) to first) + spread.map { middle(it) to dayLabel(ahead.day(it)) }
}

private fun middle(index: Int): Float = (index + CellMiddle) / NextDaysCount

/**
 * What the notes under the strip say, a line each: the [finding], in bold; what's [needed], while a day
 * is below zero; and [more] of it, in grey.
 */
@Immutable
internal data class DaysNotes(val finding: String, val needed: String?, val more: List<String>)

/** The [notes] under the strip, a line each. */
@Composable
internal fun NextDaysNotes(notes: DaysNotes) {
    Column(verticalArrangement = Arrangement.spacedBy(NotesApart)) {
        PanelNote(notes.finding)
        if (notes.needed != null) {
            Text(
                modifier = Modifier.padding(horizontal = 8.dp),
                text = notes.needed,
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            )
        }
        notes.more.forEach { ContextNote(it) }
    }
}

/**
 * What the days [ahead] come to: below zero, the first day it is, what's needed by then, the low it's
 * needed for when that's a later day, and what's due that day; else the lowest point and what's due
 * that day. Then the overdue income, which isn't counted. Once the day they start on is [past], what's
 * said of today goes by its date. [lent] to an answer, what's due comes before the low of a later day, so
 * that "that day" can only be the one the notes tell of, and every amount hides once any does.
 *
 * While only some amounts are hidden, the day they'd tell of comes from both those and the ones that show:
 * there's a lowest point, and neither when nor what's due then.
 */
@Composable
@ReadOnlyComposable
internal fun daysNotes(ahead: DaysAhead, past: Boolean = false, lent: Boolean = false): DaysNotes {
    val currency = ahead.currency
    val income = ahead.overdueIn?.let { overdueInNote(it, currency, lent) }
    if (AmountPrivacy.hidesHint(AmountKind.Mixed)) {
        return DaysNotes(
            finding = stringResource(R.string.month_lowest_point, HiddenAmount, currency, HiddenAmount),
            needed = null,
            more = listOfNotNull(income),
        )
    }
    val day = dayLabel(ahead.day(ahead.noted))
    val close = ahead.closes[ahead.noted].format(currency)
    val need = ahead.need?.format(currency)
    val today = ahead.noted == 0 && !past
    val low = fallsTo(ahead)
    val due = ahead.due?.let { dueNote(it, currency, today) }
    return DaysNotes(
        finding = when {
            need == null -> stringResource(R.string.month_lowest_point, close, currency, day)
            today -> stringResource(R.string.account_next_days_below_today, close, currency)
            else -> stringResource(R.string.account_next_days_below_on, day, close, currency)
        },
        needed = when {
            need == null -> null
            today -> stringResource(R.string.account_next_days_needs_today, need, currency)
            else -> stringResource(R.string.account_next_days_needs_by, need, currency, day)
        },
        more = if (lent) listOfNotNull(due, low, income) else listOfNotNull(low, due, income),
    )
}

// What's needed keeps every day at zero or above: when the lowest day is a later one than the notes
// tell of, its low says where the amount comes from.
@Composable
@ReadOnlyComposable
private fun fallsTo(ahead: DaysAhead): String? {
    if (ahead.lowest == ahead.noted) return null
    return stringResource(
        R.string.account_next_days_falls_to,
        ahead.closes[ahead.lowest].format(ahead.currency),
        ahead.currency,
        dayLabel(ahead.day(ahead.lowest)),
    )
}

// What's [due] on the day the notes tell of, [today] or that day: its largest payment out, a card's by
// what it charges, and how many more there are; an overdue one, as counted then.
@Composable
@ReadOnlyComposable
private fun dueNote(due: DueOut, currency: String, today: Boolean): String {
    val name = paymentTitle(due.payment.title, due.payment.type)
    val amount = due.payment.amount.format(currency)
    val more = due.others
    val day = stringResource(
        if (today) R.string.account_next_days_when_today else R.string.account_next_days_that_day
    )
    return when {
        due.overdue && today -> stringResource(R.string.account_next_days_overdue_out, name, amount, currency)
        due.overdue -> stringResource(R.string.insights_overdue_counted_that_day, name, amount, currency)
        due.card && more > 0 -> stringResource(R.string.account_next_days_card_more, name, amount, currency, more, day)
        due.card -> stringResource(R.string.account_next_days_card, name, amount, currency, day)
        more > 0 -> stringResource(R.string.account_next_days_due_more, name, amount, currency, more, day)
        else -> stringResource(R.string.account_next_days_due, name, amount, currency, day)
    }
}

// The overdue income left out: the one by its title and amount, or how many there are. [lent] to an answer,
// its amount hides with any.
@Composable
@ReadOnlyComposable
private fun overdueInNote(overdueIn: OverdueIn, currency: String, lent: Boolean): String {
    val only = overdueIn.only
        ?: return stringResource(R.string.account_next_days_overdue_in_count, overdueIn.count)
    return stringResource(
        R.string.account_next_days_overdue_in,
        paymentTitle(only.title, only.type),
        only.amount.format(currency, if (lent) AmountKind.Mixed else only.type.amountKind),
        currency,
    )
}

private const val LabelsAhead = 3
private const val CellMiddle = 0.5f
private val CellHeight = 24.dp
private val CellGap = 2.dp
private val DotGap = 4.dp
private val DotSize = 4.dp
private val StripHeight = CellHeight + DotGap + DotSize
private val OutlineWidth = 2.dp
private val NotesApart = 4.dp

// The cells' corners: the app's radius as a block this wide has it, scaled down to the cell.
private val CornerScale = 48.dp

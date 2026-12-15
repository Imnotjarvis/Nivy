package com.nivy.transactions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.R
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.holdPoints
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format
import java.util.UUID
import kotlin.math.roundToInt

/**
 * The [nextDays] of the page's account, [accountId], under its header, on the list's surface,
 * whose corners start over the header's [itemColor]; none without them. An account's own item:
 * one's list, left open, doesn't open on another's page.
 */
internal fun LazyListScope.nextDaysItem(
    nextDays: NextDays?,
    accountId: UUID?,
    itemColor: Color,
    onFoldingChange: (Boolean) -> Unit,
) {
    if (nextDays == null) return
    item(key = "next_days_$accountId") {
        Box {
            RoundedTopJoin(itemColor)
            NextDaysPanel(
                nextDays = nextDays,
                modifier = Modifier.padding(top = 16.dp),
                onFoldingChange = onFoldingChange,
            )
        }
    }
}

/**
 * An account's next 30 days, under its balance: a strip of the days, red where the balance closes
 * below zero, what that comes to in a few lines, and the list of what's scheduled, which opens
 * under them. A finger held on the strip reads a day. The list starts folded and stays as it's
 * left while the page is shown. [onFoldingChange] as [ChartPanel]'s.
 */
@Composable
internal fun NextDaysPanel(
    nextDays: NextDays,
    modifier: Modifier = Modifier,
    onFoldingChange: (Boolean) -> Unit = {},
) {
    // What a finger holds, forgotten with the days.
    var held by remember(nextDays) { mutableStateOf<Int?>(null) }
    var open by rememberSaveable { mutableStateOf(false) }
    NextDaysPanel(
        nextDays = nextDays,
        held = held,
        onHold = { held = it },
        open = open,
        onOpenChange = { open = it },
        modifier = modifier,
        onFoldingChange = onFoldingChange,
    )
}

/**
 * The panel with the day [held], by its place from today, or none, and its list [open] or folded:
 * [onHold] is told the day a finger holds on the strip, and null once it lets go; [onOpenChange],
 * that the list is to open or fold.
 */
@Composable
internal fun NextDaysPanel(
    nextDays: NextDays,
    held: Int?,
    onHold: (Int?) -> Unit,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onFoldingChange: (Boolean) -> Unit = {},
) {
    val red = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
    val holding = held?.takeIf { it in nextDays.closes.indices }
    ChartPanel(
        modifier = modifier.testTag("next_days"),
        title = stringResource(R.string.account_next_days),
        legend = {
            if (holding != null) {
                HeldReading(nextDays, holding)
            } else if (nextDays.firstBelow != null) {
                Text(
                    text = stringResource(R.string.account_next_days_below_zero),
                    maxLines = 1,
                    style = MaterialTheme.typography.labelMedium.copy(color = red, fontWeight = FontWeight.ExtraBold),
                )
            }
        },
    ) {
        DayStrip(nextDays, holding, onHold)
        AxisLabels(labels = stripLabels(nextDays), optional = setOf(1, 2))
        Spacer(Modifier.height(12.dp))
        NextDaysNotes(nextDays)
        Spacer(Modifier.height(12.dp))
        ScheduledFold(nextDays, open, onOpenChange, onFoldingChange)
    }
}

// A held day's date and close, in the legend's place, as the Balance tab reads a held point.
@Composable
private fun HeldReading(nextDays: NextDays, held: Int) {
    Text(
        text = stringResource(
            R.string.chart_reading,
            dayLabel(nextDays.day(held)),
            amountAndCode(nextDays.closes[held], nextDays.currency),
        ),
        maxLines = 1,
        style = MaterialTheme.typography.labelMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
        ),
    )
}

/**
 * The days as a strip of cells, today first: red where the balance closes below zero, else a
 * neutral tone apart from the panel's, and a dot under each day something counts on, red under a
 * red day. Today's cell is outlined, or the [held] one. A finger on the strip, and moving along it,
 * tells [onHold] the day under it; one moving up or down scrolls the page.
 */
@Composable
private fun DayStrip(nextDays: NextDays, held: Int?, onHold: (Int?) -> Unit) {
    val red = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
    val calm = MaterialTheme.colorScheme.surface
    val outline = MaterialTheme.colorScheme.onSurface
    val dot = Gray
    val radius = AppCornerRadius.value
    val marked = remember(nextDays) { nextDays.closes.indices.filter { nextDays.counted(it).isNotEmpty() }.toSet() }
    val hold by rememberUpdatedState(onHold)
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
                nextDays.closes.forEachIndexed { index, close ->
                    val left = index * (cell + gap)
                    drawRoundRect(
                        color = if (close < 0) red else calm,
                        topLeft = Offset(left, 0f),
                        size = Size(cell, height),
                        cornerRadius = CornerRadius(corner),
                    )
                    if (index in marked) {
                        drawCircle(
                            color = if (close < 0) red else dot,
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
            Box(Modifier.holdPoints(NextDaysCount + 2, 1..NextDaysCount) { hold(it?.minus(1)) })
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = StripHeight.roundToPx()
        val reach = stripReach(width.toFloat(), CellGap.toPx())
        val strip = measurables[0].measure(Constraints.fixed(width, height))
        val touch = measurables[1].measure(Constraints.fixed(width + 2 * reach, height))
        layout(width, height) {
            strip.place(0, 0)
            touch.place(-reach, 0)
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

// "Today" under the first cell, then three days spread evenly, the last the window's: each under
// its cell's middle.
@Composable
@ReadOnlyComposable
private fun stripLabels(nextDays: NextDays): List<Pair<Float, String>> {
    val last = NextDaysCount - 1
    val spread = (1..LabelsAhead).map { (it * last / LabelsAhead.toFloat()).roundToInt() }
    return listOf(middle(0) to stringResource(R.string.today)) +
        spread.map { middle(it) to dayLabel(nextDays.day(it)) }
}

private fun middle(index: Int): Float = (index + CellMiddle) / NextDaysCount

/**
 * What the days come to, a line each: below zero, the first day it is, what's needed by then, the
 * low it's needed for when that's a later day, and what's due that day; else the lowest point and
 * what's due that day. Then the overdue income, which isn't counted.
 */
@Composable
private fun NextDaysNotes(nextDays: NextDays) {
    val currency = nextDays.currency
    val below = nextDays.firstBelow
    val need = nextDays.need
    Column(verticalArrangement = Arrangement.spacedBy(NotesApart)) {
        if (below != null && need != null) {
            val close = nextDays.closes[below].format(currency)
            val day = dayLabel(nextDays.day(below))
            PanelNote(
                if (below == 0) {
                    stringResource(R.string.account_next_days_below_today, close, currency)
                } else {
                    stringResource(R.string.account_next_days_below_on, day, close, currency)
                },
            )
            Text(
                modifier = Modifier.padding(horizontal = 8.dp),
                text = if (below == 0) {
                    stringResource(R.string.account_next_days_needs_today, need.format(currency), currency)
                } else {
                    stringResource(R.string.account_next_days_needs_by, need.format(currency), currency, day)
                },
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            )
            // What's needed keeps every day at zero or above: when the lowest day is a later one,
            // its low says where the amount comes from.
            val lowest = nextDays.lowest
            if (lowest != below) {
                ContextNote(
                    stringResource(
                        R.string.account_next_days_falls_to,
                        nextDays.closes[lowest].format(currency),
                        currency,
                        dayLabel(nextDays.day(lowest)),
                    )
                )
            }
        } else {
            val lowest = nextDays.lowest
            PanelNote(
                stringResource(
                    R.string.month_lowest_point,
                    nextDays.closes[lowest].format(currency),
                    currency,
                    dayLabel(nextDays.day(lowest)),
                ),
            )
        }
        dueThatDay(nextDays)?.let { ContextNote(it) }
        overdueInNote(nextDays)?.let { ContextNote(it) }
    }
}

// What's due on the day the notes tell of, today or that day: its largest payment out, a card's by
// what it charges, and how many more there are; an overdue one, as counted today.
@Composable
@ReadOnlyComposable
private fun dueThatDay(nextDays: NextDays): String? {
    val largest = nextDays.largestOut ?: return null
    val currency = nextDays.currency
    val name = entryTitle(largest)
    val amount = (-largest.amount).format(currency)
    val more = nextDays.othersThatDay
    val card = largest.kind is NextDayKind.Card
    val day = stringResource(
        if (nextDays.noted == 0) R.string.account_next_days_when_today else R.string.account_next_days_that_day
    )
    return when {
        largest in nextDays.overdue -> stringResource(R.string.account_next_days_overdue_out, name, amount, currency)
        card && more > 0 -> stringResource(R.string.account_next_days_card_more, name, amount, currency, more, day)
        card -> stringResource(R.string.account_next_days_card, name, amount, currency, day)
        more > 0 -> stringResource(R.string.account_next_days_due_more, name, amount, currency, more, day)
        else -> stringResource(R.string.account_next_days_due, name, amount, currency, day)
    }
}

// The overdue income left out: the one by its title and amount, or how many there are.
@Composable
@ReadOnlyComposable
private fun overdueInNote(nextDays: NextDays): String? {
    val overdueIn = nextDays.overdueIn
    val first = overdueIn.firstOrNull() ?: return null
    val currency = nextDays.currency
    return if (overdueIn.size == 1) {
        stringResource(
            R.string.account_next_days_overdue_in,
            entryTitle(first),
            first.amount.format(currency),
            currency,
        )
    } else {
        stringResource(R.string.account_next_days_overdue_in_count, overdueIn.size)
    }
}

/**
 * "See what's scheduled", the app's arrow at its end turning up while the list is [open]; a tap
 * tells [onOpenChange]. The list opens and folds in place under it, as a panel's fold does,
 * telling [onFoldingChange] while it moves.
 */
@Composable
private fun ScheduledFold(
    nextDays: NextDays,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onFoldingChange: (Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val rotation by animateFloatAsState(targetValue = if (open) OpenRotation else 0f, animationSpec = appearTween())
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource, indication = null, role = Role.Button) { onOpenChange(!open) }
            .padding(horizontal = 8.dp)
            .testTag("next_days_see_scheduled"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            modifier = Modifier.weight(1f),
            text = stringResource(R.string.account_next_days_see_scheduled),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )
        NivyIcon(modifier = Modifier.rotate(rotation), icon = R.drawable.ic_expandarrow)
    }
    // Open or folded at once as the panel first shows; a tap opens or folds it softly.
    val fold = remember { MutableTransitionState(open) }
    fold.targetState = open
    val folding = !fold.isIdle
    val currentOnFoldingChange by rememberUpdatedState(onFoldingChange)
    // A list that leaves mid-fold isn't folding anymore.
    DisposableEffect(folding) {
        currentOnFoldingChange(folding)
        onDispose { currentOnFoldingChange(false) }
    }
    AnimatedVisibility(visibleState = fold, enter = openInPlace(), exit = closeInPlace()) {
        ScheduledDays(nextDays, Modifier.padding(top = ListGap))
    }
}

private const val LabelsAhead = 3
private const val CellMiddle = 0.5f
private const val OpenRotation = -180f
private val CellHeight = 24.dp
private val CellGap = 2.dp
private val DotGap = 4.dp
private val DotSize = 4.dp
private val StripHeight = CellHeight + DotGap + DotSize
private val OutlineWidth = 2.dp
private val NotesApart = 4.dp
private val ListGap = 16.dp

// The cells' corners: the app's radius as a block this wide has it, scaled down to the cell.
private val CornerScale = 48.dp

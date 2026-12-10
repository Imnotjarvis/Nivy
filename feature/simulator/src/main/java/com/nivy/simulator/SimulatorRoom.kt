package com.nivy.simulator

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.simulator.UnderFloor
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.heldMarker
import com.nivy.wallet.ui.component.holdPoints
import com.nivy.wallet.ui.component.likelihood
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.formatAmount
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** How much the [projection]'s one-off expense can cost, when it explores one, with [state]'s floor. */
@Composable
internal fun OneOffRoom(
    state: SimulatorState,
    projection: Projection,
    onEvent: (SimulatorEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val oneOff = projection.oneOff ?: return
    RoomPanel(
        oneOff = oneOff,
        title = state.items.firstOrNull { it.whatIf == oneOff.once }?.item?.title?.value.orEmpty(),
        floor = state.floor,
        currency = state.currency,
        onFloor = { onEvent(SimulatorEvent.OpenFloor) },
        modifier = modifier,
    )
}

/**
 * How much the one-off expense [oneOff], [title]'s, can cost before the risk of the savings dipping
 * below the [floor], in [currency], is over 10%. A finger held on the chart tries another price;
 * let go, it's back at the expense's own. [onFloor] opens the floor's amount pad.
 */
@Composable
internal fun RoomPanel(
    oneOff: OneOff,
    title: String,
    floor: Double,
    currency: String,
    onFloor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var held by remember { mutableStateOf<Double?>(null) }
    RoomPanel(oneOff, title, floor, currency, held, { held = it }, onFloor, modifier)
}

/**
 * The panel at the price [held], or at the expense's own while none is: the risk of dipping below
 * the [floor] at each price, a mark at the price, what it comes to, and the largest price that keeps
 * it to 10%. [onHold] is told the price a finger holds, and null once it's let go.
 */
@Composable
internal fun RoomPanel(
    oneOff: OneOff,
    title: String,
    floor: Double,
    currency: String,
    held: Double?,
    onHold: (Double?) -> Unit,
    onFloor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val paid = oneOff.once.amount
    val under = remember(oneOff, floor) { UnderFloor(oneOff.lows, floor, paid) }
    val largest = remember(under) { under.largestPrice(Share) }
    val scale = remember(under, largest) { roomScale(under.allUnderPast, paid, largest) }
    val price = held ?: paid
    ChartPanel(
        title = stringResource(R.string.simulator_room_title),
        legend = { LegendText(stringResource(R.string.simulator_room_item, title, monthYear(oneOff.once.month))) },
        modifier = modifier,
    ) {
        RoomChart(under, scale, price, onHold)
        AxisLabels(scale.labels().map { (place, amount) -> place to wholeAmount(amount) })
        Spacer(Modifier.height(12.dp))
        // What the panel's title asks first, the risk named with the floor, then the price shown,
        // then how to try another.
        val below = if (floor == 0.0) {
            stringResource(R.string.simulator_room_zero)
        } else {
            stringResource(R.string.simulator_room_amount, wholeAmount(floor), currency)
        }
        PanelNote(
            if (largest != null) {
                stringResource(R.string.simulator_room_up_to, wholeAmount(largest), currency, below)
            } else {
                stringResource(R.string.simulator_room_none, below)
            }
        )
        Spacer(Modifier.height(4.dp))
        // The risk ends the line: kept whole, as "under 1%", where a narrow phone wraps it.
        PanelNote(
            text = stringResource(
                R.string.simulator_room_at,
                wholeAmount(price),
                currency,
                likelihood(under.count(price), under.runs).replace(' ', NoBreak),
            ),
            fontWeight = FontWeight.Normal,
        )
        Spacer(Modifier.height(4.dp))
        ContextNote(stringResource(R.string.simulator_room_hold))
        Spacer(Modifier.height(16.dp))
        FloorRow(floor, currency, onFloor)
    }
}

// The risk of dipping below the floor at each price on the grid, exact, in the forecast's color up
// to 10% and in the expenses' red past it; the 10% line, and the [price] marked on the line.
@Composable
private fun RoomChart(under: UnderFloor, scale: RoomScale, price: Double, onHold: (Double?) -> Unit) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val red = expenseRed(panel)
    val gray = Gray
    val measurer = rememberTextMeasurer()
    val limitStyle = MaterialTheme.typography.labelSmall.copy(color = gray)
    val limitLabel = stringResource(R.string.simulator_room_one_in_ten)
    val values = remember(under, scale) { List(scale.stops + 1) { share(under.count(it * scale.step), under.runs) } }
    val shown = share(under.count(price), under.runs)
    val current by rememberUpdatedState(scale)
    val currentOnHold by rememberUpdatedState(onHold)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .holdPoints(scale.stops + 1, 0..scale.stops) { index -> currentOnHold(index?.let { it * current.step }) }
    ) {
        val inset = PlotInset.toPx()
        val plot = size.height - 2 * inset
        fun x(index: Double) = (index / scale.stops * size.width).toFloat()
        fun y(value: Double) = (inset + plot * (1 - value / Hundred)).toFloat()

        // The 10% line, its label where the line isn't: beside it, over it or under it.
        val text = measurer.measure(limitLabel, limitStyle)
        val gap = LimitGap.toPx()
        val left = size.width - text.size.width
        val past = values.drop(floor((left - gap) / size.width * scale.stops).toInt().coerceIn(0, scale.stops))
        val lineTop = y(past.max()) - gap
        val lineBottom = y(past.min()) + gap
        val limit = y(Limit)
        val tops = listOf(limit - text.size.height / 2f, limit - gap - text.size.height, limit + gap)
        val top = tops.firstOrNull { it > lineBottom || it + text.size.height < lineTop } ?: tops.last()
        drawLine(
            gray,
            Offset(0f, limit),
            Offset(left - gap, limit),
            LimitWidth.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(Dash.toPx(), Dash.toPx())),
        )
        drawText(text, topLeft = Offset(left, top))

        val (low, high) = stepParts(values, Limit)
        val width = LineWidth
        if (low.size > 1) chartLine(low.map { (index, value) -> Offset(x(index), y(value)) }, Nivy, width)
        if (high.size > 1) chartLine(high.map { (index, value) -> Offset(x(index), y(value)) }, red, width)
        val point = Offset(x(price / scale.step), y(shown))
        heldMarker(point, if (shown <= Limit) Nivy else red, panel, gray)
    }
}

// The floor: its name over what it is, and the amount in a pill that opens its pad.
@Composable
private fun FloorRow(floor: Double, currency: String, onFloor: () -> Unit) {
    Row(modifier = Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.simulator_room_keep),
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.simulator_room_keep_note),
                style = MaterialTheme.typography.labelMedium.copy(color = Gray),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            modifier = Modifier
                .testTag("simulator_room_floor")
                .clip(PillShape)
                .border(2.dp, Gray, PillShape)
                .clickable(role = Role.Button, onClick = onFloor)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            text = amountAndCode(floor, currency),
            maxLines = 1,
            style = MaterialTheme.typography.numberBodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
            ),
        )
    }
}

/** The floor's amount pad, open while the page is [SimulatorState.settingFloor]. */
@Composable
internal fun BoxWithConstraintsScope.FloorPad(state: SimulatorState, onEvent: (SimulatorEvent) -> Unit) {
    // Opened with a new id each time the floor is another, so the pad starts from it.
    val opened = dialogData(state.floor.takeIf { state.settingFloor })
    val id = remember(opened) { UUID.randomUUID() }
    AmountModal(
        id = id,
        visible = state.settingFloor,
        currency = state.currency,
        initialAmount = state.floor,
        dismiss = { onEvent(SimulatorEvent.Dismiss) },
        emptyAmount = formatAmount(0.0, state.currency),
        header = {
            Spacer(Modifier.height(24.dp))
            Text(
                modifier = Modifier.padding(start = 32.dp),
                text = stringResource(R.string.simulator_room_keep),
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
        },
        onAmountChanged = { onEvent(SimulatorEvent.SetFloor(it)) },
    )
}

/**
 * The price axis: from nothing, [stops] steps of [step] across, to [end]; labelled every
 * [labelStep].
 */
internal data class RoomScale(val step: Double, val stops: Int, val labelStep: Double) {
    val end: Double get() = step * stops

    /** The labels' places across the chart, from 0 to 1, and their amounts. */
    fun labels(): List<Pair<Float, Double>> = (0..(end / labelStep + Tiny).toInt())
        .map { (it * labelStep / end).toFloat() to it * labelStep }
}

/**
 * The axis for prices up to a round amount a little past [allUnderPast], where every run goes
 * under; at least twice what's [paid], and far enough past the [largest] price within 10% for the
 * line to climb past the 10% line before its label at the right edge. About 250 stops of a round step.
 */
internal fun roomScale(allUnderPast: Double, paid: Double, largest: Double?): RoomScale {
    val reach = maxOf(allUnderPast * PastAllUnder, paid * 2, (largest ?: 0.0) * PastLargest, MinReach)
    val labelStep = roundUp(reach / Intervals, LabelSteps)
    val end = ceil(reach / labelStep - Tiny) * labelStep
    val step = roundUp(end / Stops, GridSteps)
    return RoomScale(step, ceil(end / step - Tiny).toInt(), labelStep)
}

// [value] up to the first of [steps] times its power of ten that's as large.
private fun roundUp(value: Double, steps: List<Double>): Double {
    val power = Ten.pow(floor(log10(value)))
    return steps.map { it * power }.first { it >= value * (1 - Tiny) }
}

/**
 * The step line through [values], one a stop, as corners (stop, value): flat from each stop to the
 * next, then up. Split where it climbs past [limit]: the part at or under it, then the part over.
 */
private fun stepParts(values: List<Double>, limit: Double): Pair<List<Corner>, List<Corner>> {
    val past = values.indexOfFirst { it > limit }.takeIf { it >= 0 } ?: values.size
    fun corners(range: IntRange): List<Corner> = range.flatMap { index ->
        val flat = if (index > range.first) listOf(index.toDouble() to values[index - 1]) else emptyList()
        flat + (index.toDouble() to values[index])
    }
    // Where it climbs past the limit, the climb is parted at it.
    val climbs = past in 1 until values.size
    val low = corners(0 until past) +
        if (climbs) listOf(past.toDouble() to values[past - 1], past.toDouble() to limit) else emptyList()
    val high = (if (climbs) listOf(past.toDouble() to limit) else emptyList()) + corners(past until values.size)
    return low to high
}

// [count] of [runs] in percent, exactly: what's drawn and held to the limit, never the text's rounding.
private fun share(count: Int, runs: Int): Double = if (runs > 0) count * Hundred / runs else 0.0

// A corner of a step line: its stop, and its value there.
private typealias Corner = Pair<Double, Double>

// An amount whole, with its thousands apart: 8,450.
private fun wholeAmount(amount: Double): String = "%,.0f".format(amount)

// The risk of dipping below the floor may be 10% at most.
private const val Share = 0.1
private const val Limit = 10.0
private const val Hundred = 100.0
private const val Ten = 10.0
private const val Intervals = 4
private const val Stops = 250
private const val PastAllUnder = 1.02
private const val PastLargest = 1.25
private const val MinReach = 1.0
private const val Tiny = 1e-9
private const val NoBreak = '\u00A0'
private val LabelSteps = listOf(1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0)
private val GridSteps = listOf(1.0, 2.0, 2.5, 5.0, 10.0)
private val PlotInset = 8.dp
private val LineWidth = 2.dp
private val LimitWidth = 1.dp
private val LimitGap = 4.dp
private val Dash = 4.dp

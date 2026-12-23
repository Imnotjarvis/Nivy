package com.nivy.simulator

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.data.model.SimulationItemId
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.simulator.UnderFloor
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.dashedLine
import com.nivy.wallet.ui.component.heldMarker
import com.nivy.wallet.ui.component.holdPoints
import com.nivy.wallet.ui.component.wholeAmount
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.formatAlways
import kotlinx.serialization.Serializable
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** How much the expense [state]'s panel explores can cost, when it has one to explore. */
@Composable
internal fun ExploredRoom(state: SimulatorState, onEvent: (SimulatorEvent) -> Unit, modifier: Modifier = Modifier) {
    val room = state.room ?: return
    RoomPanel(
        room = room,
        currency = state.currency,
        onExplore = { onEvent(SimulatorEvent.Explore(it)) },
        onFloor = { onEvent(SimulatorEvent.OpenFloor) },
        modifier = modifier,
    )
}

/**
 * How much [room]'s expense can cost before the risk of the savings dipping below its floor, in
 * [currency], is over 10%; with others to explore, a chip for each, [onExplore] told the one
 * tapped. A finger held on the chart tries another value; let go, it's back at the expense's own.
 * [onFloor] opens the floor's amount pad.
 */
@Composable
internal fun RoomPanel(
    room: ItemRoom,
    currency: String,
    onExplore: (SimulationItemId) -> Unit,
    onFloor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var held by remember { mutableStateOf<Double?>(null) }
    RoomPanel(room, currency, held, { held = it }, onExplore, onFloor, modifier)
}

/**
 * The panel at the value [held], or at the expense's own while none is: the risk of dipping below
 * the floor at each value, a mark at the value, what it comes to, and the largest value that keeps
 * it to 10%. [onHold] is told the value a finger holds, and null once it's let go. [chips] is how
 * far the row of chips is scrolled.
 */
@Composable
internal fun RoomPanel(
    room: ItemRoom,
    currency: String,
    held: Double?,
    onHold: (Double?) -> Unit,
    onExplore: (SimulationItemId) -> Unit,
    onFloor: () -> Unit,
    modifier: Modifier = Modifier,
    chips: ScrollState = rememberScrollState(),
) {
    val explored = room.explored
    val under = room.under
    val own = ownValue(explored.whatIf)
    val largest = remember(under) { under.largestWithinLimit }
    val scale = remember(under, own, largest) { roomScale(under, own, largest) }
    ChartPanel(
        title = stringResource(R.string.simulator_room_title),
        legend = { LegendText(roomLegend(explored)) },
        modifier = modifier,
        // Laid out for the longest of the legends, so the panel keeps its height from one to another.
        widestLegend = { Box { room.items.forEach { LegendText(roomLegend(it)) } } },
    ) {
        if (room.items.size > 1) {
            ItemChips(room.items, explored.item.id, onExplore, chips)
            Spacer(Modifier.height(16.dp))
        }
        val value = held ?: own
        RoomChart(
            risks = remember(under, scale) { scale.values.map { under.riskAt(it) } },
            scale = scale,
            marked = PricedRisk(value, under.riskAt(value)),
            onHold = onHold,
        )
        RoomAxis(scale)
        Spacer(Modifier.height(12.dp))
        RoomNotes(explored, under, largest, value, room.floor, currency)
        Spacer(Modifier.height(16.dp))
        FloorRow(room.floor, currency, onFloor)
    }
}

/** The risk of dipping below the floor at a [price], or a repeating amount, in percent. */
@Immutable
internal data class PricedRisk(val price: Double, val risk: Double)

/**
 * The risk of dipping below the floor at each stop of [scale], [risks], in percent and exact: in the
 * forecast's color up to 10% and in the expenses' red past it; the 10% line; and the one [marked], if any,
 * on the line. With an [onHold], a finger on the chart tells it the value it holds, null once it's let go.
 */
@Composable
internal fun RoomChart(
    risks: List<Double>,
    scale: RoomScale,
    marked: PricedRisk?,
    onHold: ((Double?) -> Unit)? = null,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val red = expenseRed(panel)
    val gray = Gray
    val measurer = rememberTextMeasurer()
    val limitStyle = MaterialTheme.typography.labelSmall.copy(color = gray)
    val limitLabel = stringResource(R.string.simulator_room_one_in_ten)
    val current by rememberUpdatedState(scale)
    val currentOnHold by rememberUpdatedState(onHold)
    val haptics = LocalHapticFeedback.current
    val holds = if (onHold == null) {
        Modifier
    } else {
        // A tick at each amount written under the line, as its stops are too close to tell apart.
        Modifier.holdPoints(scale.stops + 1, 0..scale.stops, haptics, mark = { current.labelsUpTo(it) }) { index ->
            currentOnHold?.invoke(index?.let(current::at))
        }
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .then(holds)
    ) {
        val inset = PlotInset.toPx()
        val plot = size.height - 2 * inset
        fun x(index: Double) = (index / scale.stops * size.width).toFloat()
        fun y(value: Double) = (inset + plot * (1 - value / Hundred)).toFloat()

        // The 10% line, its label where the line isn't: beside it, over it or under it.
        val text = measurer.measure(limitLabel, limitStyle)
        val gap = LimitGap.toPx()
        val left = size.width - text.size.width
        val past = risks.drop(floor((left - gap) / size.width * scale.stops).toInt().coerceIn(0, scale.stops))
        val lineTop = y(past.max()) - gap
        val lineBottom = y(past.min()) + gap
        val limit = y(Limit)
        val tops = listOf(limit - text.size.height / 2f, limit - gap - text.size.height, limit + gap)
        val top = tops.firstOrNull { it > lineBottom || it + text.size.height < lineTop } ?: tops.last()
        dashedLine(gray, Offset(0f, limit), Offset(left - gap, limit))
        drawText(text, topLeft = Offset(left, top))

        val (low, high) = stepParts(risks, Limit)
        val width = LineWidth
        if (low.size > 1) chartLine(low.map { (index, value) -> Offset(x(index), y(value)) }, Nivy, width)
        if (high.size > 1) chartLine(high.map { (index, value) -> Offset(x(index), y(value)) }, red, width)
        if (marked != null) {
            val point = Offset(x((marked.price - scale.from) / scale.step), y(marked.risk))
            heldMarker(point, if (marked.risk <= Limit) Nivy else red, panel, gray)
        }
    }
}

/** The amounts under [RoomChart], where its [scale] has them; while amounts are hidden, their room alone. */
@Composable
internal fun RoomAxis(scale: RoomScale) {
    val labels = scale.labels()
    AxisLabels(
        labels = labels.map { (place, amount) -> place to wholeAmount(amount) },
        modifier = if (AmountPrivacy.hidden) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier,
        // From a down payment, a round amount close by gives way to it.
        optional = if (scale.from > 0) labels.indices.drop(1).toSet() else emptySet(),
    )
}

// The floor: its name over what it is, and the amount in a pill that opens its pad. The pill sits
// beside them, both centered, when the name fits on one line beside it; else under them, so that
// no word of the name is left alone on a line.
@Composable
private fun FloorRow(floor: Double, currency: String, onFloor: () -> Unit) {
    Layout(
        modifier = Modifier.padding(horizontal = 8.dp),
        content = {
            Text(
                text = stringResource(R.string.simulator_room_keep),
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
            Text(
                text = stringResource(R.string.simulator_room_keep_note),
                style = MaterialTheme.typography.labelMedium.copy(color = Gray),
            )
            Text(
                modifier = Modifier
                    .testTag("simulator_room_floor")
                    .clip(PillShape)
                    .background(MaterialTheme.colorScheme.surface, PillShape)
                    .clickable(role = Role.Button, onClick = onFloor)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                text = amountAndCode(floor, currency),
                maxLines = 1,
                style = MaterialTheme.typography.numberBodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
        },
    ) { measurables, constraints ->
        val (title, note, pill) = measurables
        val width = constraints.maxWidth
        val noteGap = NoteGap.roundToPx()
        val pillGap = PillGap.roundToPx()
        val pillPlaced = pill.measure(Constraints(maxWidth = width))
        val beside = floorBeside(title.maxIntrinsicWidth(Constraints.Infinity), pillPlaced.width, pillGap, width)
        val textWidth = if (beside) width - pillGap - pillPlaced.width else width
        val titlePlaced = title.measure(Constraints(maxWidth = textWidth))
        val notePlaced = note.measure(Constraints(maxWidth = textWidth))
        val text = titlePlaced.height + noteGap + notePlaced.height
        val height = if (beside) maxOf(text, pillPlaced.height) else text + pillGap + pillPlaced.height
        layout(width, height) {
            val top = if (beside) Alignment.CenterVertically.align(text, height) else 0
            titlePlaced.place(0, top)
            notePlaced.place(0, top + titlePlaced.height + noteGap)
            if (beside) {
                pillPlaced.place(width - pillPlaced.width, Alignment.CenterVertically.align(pillPlaced.height, height))
            } else {
                pillPlaced.place(0, text + pillGap)
            }
        }
    }
}

/**
 * Whether the floor's amount, a pill [pill] wide, sits beside its name, [title] wide on one line,
 * [gap] apart in a row [width] wide; else it goes under. Widths in pixels.
 */
internal fun floorBeside(title: Int, pill: Int, gap: Int, width: Int): Boolean = title + gap + pill <= width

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
        emptyAmount = 0.0.formatAlways(state.currency),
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

/** The largest value that keeps the risk of dipping below the floor to 10%; null when none does. */
internal val UnderFloor.largestWithinLimit: Double? get() = largest(Share)

/** The risk of dipping below the floor at [value], in percent and exact. */
internal fun UnderFloor.riskAt(value: Double): Double = riskOf(count(value), runs)

/** [count] of [runs] in percent, exactly: what's drawn and held to the limit, never the text's rounding. */
internal fun riskOf(count: Int, runs: Int): Double = if (runs > 0) count * Hundred / runs else 0.0

/**
 * The axis of values: from [from], nothing or a down payment, [stops] steps of [step] across;
 * labelled at [from] and every [labelStep] past it.
 */
@Serializable
@Immutable
internal data class RoomScale(val from: Double, val step: Double, val stops: Int, val labelStep: Double) {
    /** The value at each stop. */
    val values: List<Double> get() = List(stops + 1, ::at)

    /** The value at the stop [index]. */
    fun at(index: Int): Double = from + index * step

    /** How many multiples of [labelStep] the stop [index] is at or past. */
    fun labelsUpTo(index: Int): Int = (at(index) / labelStep + Tiny).toInt()

    /** The labels' places across the chart, from 0 to 1, and their amounts. */
    fun labels(): List<Pair<Float, Double>> {
        val span = step * stops
        val round = (1..((from + span) / labelStep + Tiny).toInt()).map { it * labelStep }.filter { it > from + Tiny }
        return (listOf(from) + round).map { ((it - from) / span).toFloat() to it }
    }
}

/** The axis for the runs that go [under] the floor, an expense's [own] value and the [largest] within 10%. */
internal fun roomScale(under: UnderFloor, own: Double, largest: Double?): RoomScale =
    roomScale(under.underPast(MostUnder), own, largest, under.least)

/**
 * The axis from [from] to a round amount a little past [mostUnderPast], where 99% of the runs go
 * under; at least twice the expense's [own] value, and far enough past the [largest] value within
 * 10% for the line to climb past the 10% line before its label at the right edge. About 250 stops
 * of a round step.
 */
internal fun roomScale(mostUnderPast: Double, own: Double, largest: Double?, from: Double = 0.0): RoomScale {
    val reach = maxOf(mostUnderPast * PastMostUnder, own * 2, (largest ?: 0.0) * PastLargest, from + MinReach)
    val labelStep = roundUp(reach / Intervals, LabelSteps)
    val end = ceil(reach / labelStep - Tiny) * labelStep
    val step = roundUp((end - from) / Stops, GridSteps)
    return RoomScale(from, step, ceil((end - from) / step - Tiny).toInt(), labelStep)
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

// A corner of a step line: its stop, and its value there.
private typealias Corner = Pair<Double, Double>

// The risk of dipping below the floor may be 10% at most; the axis goes a little past where 99% of
// the runs go under, as the last 1% can lie far out.
private const val Share = 0.1
private const val MostUnder = 0.99
private const val Limit = 10.0
private const val Hundred = 100.0
private const val Ten = 10.0
private const val Intervals = 4
private const val Stops = 250
private const val PastMostUnder = 1.02
private const val PastLargest = 1.25
private const val MinReach = 1.0
private const val Tiny = 1e-9
private val LabelSteps = listOf(1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0)
private val GridSteps = listOf(1.0, 2.0, 2.5, 5.0, 10.0)
private val PlotInset = 8.dp

// Between the floor's name and what it is, and between them and its amount.
private val NoteGap = 4.dp
private val PillGap = 12.dp
private val LineWidth = 2.dp
private val LimitGap = 4.dp

package com.nivy.simulator

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.data.model.SimulationItemKind
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Orange
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.simulator.Financing
import com.nivy.wallet.domain.pure.simulator.LowPressureShare
import com.nivy.wallet.domain.pure.simulator.SimulatedMonth
import com.nivy.wallet.domain.pure.simulator.UsualMonth
import com.nivy.wallet.ui.component.ChartLabel
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.MonthLabels
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.dashedLine
import com.nivy.wallet.ui.component.drawLabel
import com.nivy.wallet.ui.component.labelRoom
import com.nivy.wallet.ui.component.monthName
import com.nivy.wallet.ui.component.monthYear
import com.nivy.wallet.ui.component.optionalInRuns
import com.nivy.wallet.ui.component.outlined
import com.nivy.wallet.ui.component.pickedSlot
import com.nivy.wallet.ui.component.placeLabels
import com.nivy.wallet.ui.component.pressureName
import com.nivy.wallet.ui.component.roundBar
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.formatAmount
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Month by month: each month's spending as a share of its money in, the usual part and what the
 * simulation adds, against all of it and four fifths; and the [selected] month in detail.
 */
@Composable
internal fun PressurePanel(
    months: List<SimulatedMonth>,
    selected: Int,
    items: List<PlanItem>,
    currency: String,
    onSelect: (Int) -> Unit,
) {
    ChartPanel(
        title = stringResource(R.string.simulator_pressure),
        legend = { PressureLegend() },
    ) {
        PressureBars(months, selected, onSelect)
        Spacer(Modifier.height(20.dp))
        MonthBreakdown(months[selected], items, currency)
    }
}

/**
 * The legend of [PressureBars]: the usual spending, and what the simulation adds to it or, spending
 * [less], takes off it, outlined as in the bars.
 */
@Composable
internal fun PressureLegend(less: Boolean = false) {
    LegendDot(Gray, stringResource(R.string.simulator_usual))
    Spacer(Modifier.width(12.dp))
    LegendDot(
        color = Orange,
        label = stringResource(R.string.simulator_what_if),
        mark = if (less) LegendMark.Outlined else LegendMark.Dot,
    )
}

/**
 * Each of [months]' spending as a share of its money in, a bar a month: the usual part and, over it, what
 * the simulation adds. Where it takes some off, the usual part is what's still spent, and the part taken
 * off is over it, up to the usual share, outlined as it isn't spent. All of the money in and four fifths
 * of it are a line each, named at its end, where no bar comes under its name; the months are under their
 * bars. The [selected] month's slot stands out; with an [onSelect], a tap tells it the month it's on.
 */
@Composable
internal fun PressureBars(
    months: List<SimulatedMonth>,
    selected: Int? = null,
    onSelect: ((Int) -> Unit)? = null,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val slotColor = MaterialTheme.colorScheme.surface
    val measurer = rememberTextMeasurer()
    val guideStyle = MaterialTheme.typography.labelSmall.copy(color = Gray)
    val all = measurer.measure(sharePercent(1.0), guideStyle)
    val fifth = measurer.measure(sharePercent(LowPressureShare), guideStyle)
    val overStyle = MaterialTheme.typography.labelSmall.copy(
        color = expenseRed(panel),
        fontWeight = FontWeight.ExtraBold,
    )
    // Over the bars, the room of a share past the cap, however large the text; beside them, a guide's name's.
    val density = LocalDensity.current
    val headroom = maxOf(OverRoom, with(density) { all.size.height.toDp() })
    val beside = with(density) { all.size.width.toDp() } + GuideGap
    Column(Modifier.absolutePadding(right = beside)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(headroom + BarsHeight)
                .testTag("simulator_pressure_bars")
                .then(if (onSelect != null) Modifier.selects(months.size, onSelect) else Modifier)
        ) {
            val chart = BarsHeight.toPx()
            val slot = size.width / months.size
            val bar = slot * BarWidth
            val gap = MeterGap.toPx()
            fun y(share: Double) = size.height - (share.coerceAtMost(Cap) / Cap).toFloat() * chart
            if (selected != null) pickedSlot(selected, months.size, slotColor)
            guide(all, y(1.0), beside) { from, to -> drawLine(Gray, from, to, 1.dp.toPx()) }
            guide(fifth, y(LowPressureShare), beside) { from, to -> dashedLine(Gray, from, to) }
            val over = mutableListOf<Pair<Int, TextLayoutResult>>()
            months.forEachIndexed { index, month ->
                val left = index * slot + (slot - bar) / 2
                val moneyIn = month.usual.moneyIn + month.received
                val usualShare = if (moneyIn > 0) month.usual.spending / moneyIn else Cap
                val usualTop = y(usualShare)
                val top = y(month.share)
                val less = month.spent < 0
                fillBar(Gray, left, bar, if (less) top else usualTop, size.height)
                if (month.spent > 0) fillBar(Orange, left, bar, top, usualTop - gap)
                if (less) outlineBar(Orange, left, bar, usualTop, top - gap)
                if (month.share > Cap && !hidesHints) {
                    over += index to measurer.measure(sharePercent(month.share), overStyle)
                }
            }
            // Over the bars past the cap, their share, unless it's hidden; where they'd meet, the chosen month's
            // and the highest.
            val room = labelRoom(bottom = headroom.toPx())
            val labels = over.map { (index, text) ->
                ChartLabel(
                    Offset(index * slot + (slot - bar) / 2 + bar / 2, text.size.height.toFloat()),
                    text.size.width.toFloat(),
                    text.size.height.toFloat(),
                )
            }
            val chosen = over.indexOfFirst { it.first == selected }.takeIf { it >= 0 }
            val kept = optionalInRuns(labels, over.map { months[it.first].share }, chosen, room)
            placeLabels(kept, emptyList(), room).forEachIndexed { index, placed ->
                drawLabel(over[index].second, placed, slotColor)
            }
        }
        MonthLabels(monthAxis(months.map { it.month }), months.size, selected)
    }
}

// A line across the bars at [y], and past them, in the [beside] room they leave, its [name] at its end.
private fun DrawScope.guide(name: TextLayoutResult, y: Float, beside: Dp, line: (Offset, Offset) -> Unit) {
    val left = size.width + beside.toPx() - name.size.width
    line(Offset(0f, y), Offset(left - GuideGap.toPx(), y))
    drawText(name, topLeft = Offset(left, y - name.size.height / 2f))
}

// Tells [onSelect] which of the [months] across the chart is tapped.
private fun Modifier.selects(months: Int, onSelect: (Int) -> Unit): Modifier = pointerInput(months) {
    detectTapGestures { onSelect((it.x / size.width * months).toInt().coerceIn(0, months - 1)) }
}

private fun DrawScope.fillBar(color: Color, left: Float, width: Float, top: Float, bottom: Float) {
    val height = bottom - top
    if (height <= 0f) return
    drawRoundRect(color, Offset(left, top), Size(width, height), CornerRadius(minOf(width / 2, height / 2)))
}

// The edge alone of the bar [fillBar] would fill.
private fun DrawScope.outlineBar(color: Color, left: Float, width: Float, top: Float, bottom: Float) {
    val height = bottom - top
    if (height <= 0f) return
    outlined(roundBar(Offset(left, top), Size(width, height), radius = width / 2), color)
}

// A month in detail: its level, what comes in, the usual spending, what's entered ahead or charged
// later, each item, and what's left.
@Composable
private fun MonthBreakdown(month: SimulatedMonth, items: List<PlanItem>, currency: String) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val usual = month.usual
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            modifier = Modifier.weight(1f),
            text = monthYear(month.month),
            style = MaterialTheme.typography.titleSmall.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
            ),
        )
        // The level's dot and words in the text's color, as the headline has the level.
        val color = MaterialTheme.colorScheme.onSurface
        Spacer(
            Modifier
                .size(8.dp)
                .background(color, PillShape)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (hidesHints) {
                pressureName(month.pressure)
            } else {
                stringResource(
                    R.string.simulator_level_share,
                    pressureName(month.pressure),
                    sharePercent(month.share),
                )
            },
            style = MaterialTheme.typography.labelMedium.copy(color = color, fontWeight = FontWeight.ExtraBold),
        )
    }
    Spacer(Modifier.height(16.dp))
    // What's known of the month, entered ahead or charged later, has a row of its own under the usual
    // money in or spending, so that their notes fit their two lines.
    MonthRow(
        title = stringResource(R.string.simulator_money_in),
        note = moneyInNote(usual, currency),
        value = "+${amountAndCode(usual.usualPlannedIncome + usual.usualIncome, currency)}",
        valueColor = incomeGreen(panel),
    )
    if (usual.knownMoneyIn > 0) {
        Spacer(Modifier.height(12.dp))
        MonthRow(
            title = stringResource(R.string.simulator_entered_ahead),
            value = "+${amountAndCode(usual.knownMoneyIn, currency)}",
            valueColor = incomeGreen(panel),
        )
    }
    Spacer(Modifier.height(12.dp))
    MonthRow(
        title = stringResource(R.string.simulator_usual_spending),
        note = spendingNote(usual, currency),
        // Money out in the text's color, its minus sign kept.
        value = "-${amountAndCode(usual.usualPlanned + usual.usualEveryday, currency)}",
    )
    if (usual.knownSpending > 0) {
        Spacer(Modifier.height(12.dp))
        MonthRow(
            title = stringResource(R.string.simulator_charged_later),
            note = stringResource(R.string.simulator_already_spent),
            value = "-${amountAndCode(usual.knownSpending, currency)}",
        )
    }
    items.forEach { plan ->
        val whatIf = plan.whatIf ?: return@forEach
        val spent = whatIf.spentIn(month.month)
        val received = whatIf.receivedIn(month.month)
        if (spent <= 0 && received <= 0) return@forEach
        Spacer(Modifier.height(12.dp))
        MonthRow(
            title = plan.item.title.value,
            note = itemMonthNote(plan.item.kind, month.month),
            value = if (received > 0) {
                "+${amountAndCode(received, currency)}"
            } else {
                "-${amountAndCode(spent, currency)}"
            },
            valueColor = if (received > 0) incomeGreen(panel) else MaterialTheme.colorScheme.onSurface,
        )
    }
    Spacer(Modifier.height(16.dp))
    PanelNote(
        text = monthNote(month, currency),
        color = if (month.change < 0) expenseRed(panel) else MaterialTheme.colorScheme.onSurface,
    )
}

/**
 * Where a [usual] month's money in comes from: planned payments, and the median month until those take
 * its place. Money already entered for the month has a row of its own.
 */
@Composable
@ReadOnlyComposable
internal fun moneyInNote(usual: UsualMonth, currency: String): String? = listOfNotNull(
    usual.usualPlannedIncome.takeIf { it > 0 }?.let {
        stringResource(R.string.simulator_planned_amount, formatAmount(it, currency))
    },
    usual.usualIncome.takeIf { it > 0 }?.let {
        stringResource(R.string.simulator_as_most_months, formatAmount(it, currency))
    },
).joinToString(", ").ifEmpty { null }

/**
 * What a [usual] month's spending is: its planned payments and everyday spending. What's already
 * spent and charged later has a row of its own.
 */
@Composable
@ReadOnlyComposable
internal fun spendingNote(usual: UsualMonth, currency: String): String = stringResource(
    R.string.simulator_planned_everyday,
    formatAmount(usual.usualPlanned, currency),
    formatAmount(usual.usualEveryday, currency),
)

// Which of its payments an item makes in [month].
@Composable
@ReadOnlyComposable
private fun itemMonthNote(kind: SimulationItemKind, month: YearMonth): String? = when (kind) {
    is SimulationItemKind.Once -> null
    is SimulationItemKind.Repeating -> when (kind.months.value) {
        1 -> null
        MonthsPerYear -> stringResource(R.string.simulator_every_named_month, monthName(month))
        else -> stringResource(R.string.simulator_note_every_months, kind.months.value)
    }
    is SimulationItemKind.Financing -> {
        val after = ChronoUnit.MONTHS.between(kind.start, month).toInt()
        when {
            after == 0 && kind.downPayment.value > 0 -> stringResource(R.string.simulator_down_payment_costs)
            after == 0 -> stringResource(R.string.simulator_start_costs_note)
            after <= kind.payments.value -> stringResource(R.string.simulator_payment_of, after, kind.payments.value)
            else -> stringResource(R.string.simulator_final_payment)
        }
    }
}

// What a month leaves, or takes from the savings, and without the simulation when it's different.
@Composable
@ReadOnlyComposable
private fun monthNote(month: SimulatedMonth, currency: String): String {
    val change = month.change
    val before = month.changeBefore
    val same = month.spent <= 0 && month.received <= 0 || change.readsAs(before, currency)
    return when {
        change >= 0 && same -> stringResource(R.string.simulator_month_left, formatAmount(change, currency), currency)
        change >= 0 && before >= 0 ->
            stringResource(
                R.string.simulator_month_left_without,
                formatAmount(change, currency),
                currency,
                formatAmount(before, currency),
            )
        change >= 0 -> stringResource(
            R.string.simulator_month_left_short_without,
            formatAmount(change, currency),
            currency,
            formatAmount(-before, currency),
        )
        same || before >= 0 -> stringResource(R.string.simulator_month_short, formatAmount(-change, currency), currency)
        else -> stringResource(
            R.string.simulator_month_short_without,
            formatAmount(-change, currency),
            currency,
            formatAmount(-before, currency),
        )
    }
}

// The bars stop at 150%, a month above it labeled with its share.
private const val Cap = 1.5
private const val BarWidth = 0.5f
private val BarsHeight = 150.dp

// The least over the bars, and between a guide and its name.
private val OverRoom = 18.dp
private val GuideGap = 4.dp

package com.nivy.simulator

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nivy.data.model.SimulationItemKind
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.Orange
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.simulator.Financing
import com.nivy.wallet.domain.pure.simulator.SimulatedMonth
import com.nivy.wallet.domain.pure.simulator.WhatIf
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.LikelyBandAlpha
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.Stat
import com.nivy.wallet.ui.component.StatTiles
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.pointInRing
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.components.SegmentedButton
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** The ranges to look ahead over, in a track, the chosen one filled. */
@Composable
internal fun RangeTrack(range: SimulatorRange, onSelect: (SimulatorRange) -> Unit) {
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraLarge)
            .selectableGroup()
            .testTag("simulator_range"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(8.dp))
        SimulatorRange.entries.forEachIndexed { index, option ->
            if (index > 0) Spacer(Modifier.width(8.dp))
            val label = when (option) {
                SimulatorRange.OneYear -> R.string.simulator_range_one_year
                SimulatorRange.TwoYears -> R.string.simulator_range_two_years
                SimulatorRange.FiveYears -> R.string.simulator_range_five_years
            }
            SegmentedButton(label = stringResource(label), selected = option == range) { onSelect(option) }
        }
        Spacer(Modifier.width(8.dp))
    }
}

/**
 * Money pressure: most months' level, the share of the income going out, with the simulation and
 * without, and what's saved or taken from the savings each month, down to the lowest they reach.
 * [planned] when an item of the simulation counts.
 */
@Composable
internal fun PressureHeadline(projection: Projection, planned: Boolean, currency: String) {
    val most = projection.most.month
    val share = most.share
    val before = projection.most.shareBefore
    Column(Modifier.padding(horizontal = 24.dp)) {
        Text(
            text = stringResource(R.string.simulator_money_pressure),
            style = MaterialTheme.typography.bodyMedium.copy(color = Gray, fontWeight = FontWeight.Bold),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = pressureName(most.pressure),
            style = MaterialTheme.typography.displaySmall.copy(
                color = pressureColor(most.pressure),
                fontWeight = FontWeight.ExtraBold,
            ),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = when {
                !share.isFinite() -> stringResource(R.string.simulator_most_months_no_income)
                !planned -> stringResource(R.string.simulator_most_months_now, sharePercent(share))
                sharePercent(share) == sharePercent(before) ->
                    stringResource(R.string.simulator_most_months_same, sharePercent(share))
                share > before ->
                    stringResource(R.string.simulator_most_months_up, sharePercent(share), sharePercent(before))
                else -> stringResource(R.string.simulator_most_months_down, sharePercent(share), sharePercent(before))
            },
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = savingsSummary(projection, planned, currency),
            style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
        )
    }
}

// What a usual month saves, or takes from the savings, and how low they go.
@Composable
@ReadOnlyComposable
private fun savingsSummary(projection: Projection, planned: Boolean, currency: String): String {
    val change = projection.most.month.change
    val lowest = projection.savings.lowest
    val runsOut = projection.savings.with.indexOfFirst { it.likely < 0 }.takeIf { it >= 0 }
    return when {
        change >= 0 -> stringResource(
            if (planned) R.string.simulator_you_would_save else R.string.simulator_you_save,
            amount(change, currency),
            currency,
            approxAmount(lowest.likely),
        )
        runsOut != null -> stringResource(
            if (planned) R.string.simulator_runs_out else R.string.simulator_runs_out_now,
            amount(-change, currency),
            currency,
            monthYear(projection.months[runsOut].month),
        )
        else -> stringResource(
            if (planned) R.string.simulator_from_savings else R.string.simulator_from_savings_now,
            amount(-change, currency),
            currency,
            approxAmount(lowest.likely),
            monthYear(lowest.month),
        )
    }
}

/**
 * A usual month, the one most months are like: its usual spending, what the simulation adds to it
 * and brings in, and what's left or taken from the savings, on a meter as long as the money in.
 */
@Composable
internal fun UsualMonthPanel(most: SimulatedMonth, items: List<PlanItem>, currency: String) {
    val usual = most.usual
    val panel = MaterialTheme.colorScheme.surfaceVariant
    ChartPanel(
        title = stringResource(R.string.simulator_usual_month),
        legend = { LegendText(stringResource(R.string.simulator_legend_from, monthYear(most.month))) },
    ) {
        PressureMeter(usual.spending, most.spent, usual.moneyIn + most.received)
        Spacer(Modifier.height(16.dp))
        InfoRow(
            title = stringResource(R.string.simulator_usual_spending),
            note = stringResource(
                R.string.simulator_planned_everyday,
                amount(usual.planned, currency),
                amount(usual.everyday, currency),
            ),
            value = "${amount(usual.spending, currency)} $currency",
            dot = Gray,
        )
        val spending = items.inMonth { it.spentIn(most.month) }
        if (spending.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            InfoRow(
                title = stringResource(R.string.simulator_what_if),
                note = titledAmounts(spending, currency),
                value = "${amount(most.spent, currency)} $currency",
                dot = Orange,
            )
        }
        val received = items.inMonth { it.receivedIn(most.month) }
        if (received.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            InfoRow(
                title = stringResource(R.string.simulator_more_money_in),
                note = titledAmounts(received, currency),
                value = "+${amount(most.received, currency)} $currency",
                valueColor = incomeGreen(panel),
                dot = Green,
            )
        }
        Spacer(Modifier.height(12.dp))
        val change = most.change
        InfoRow(
            title = stringResource(if (change >= 0) R.string.simulator_left else R.string.simulator_from_your_savings),
            note = beforeNote(change, most.changeBefore, currency),
            value = "${amount(abs(change), currency)} $currency",
            dot = if (change >= 0) MaterialTheme.colorScheme.surface else expenseRed(panel),
        )
    }
}

// What the month would save, or take from the savings, without the simulation; null when it's the same.
@Composable
@ReadOnlyComposable
private fun beforeNote(change: Double, before: Double, currency: String): String? = when {
    amount(change, currency) == amount(before, currency) -> null
    before >= 0 && change >= 0 -> stringResource(R.string.simulator_without_it, amount(before, currency))
    before >= 0 -> stringResource(R.string.simulator_saved_without_it, amount(before, currency))
    else -> stringResource(R.string.simulator_short_without_it, amount(-before, currency))
}

// The items that [amountIn] a month, with that amount: what they spend or bring in.
private fun List<PlanItem>.inMonth(amountIn: (WhatIf) -> Double) =
    mapNotNull { plan -> plan.whatIf?.let { plan.item.title.value to amountIn(it) } }
        .filter { (_, value) -> value > 0 }

@Composable
@ReadOnlyComposable
private fun titledAmounts(amounts: List<Pair<String, Double>>, currency: String): String =
    amounts.map { (title, value) -> stringResource(R.string.simulator_title_amount, title, amount(value, currency)) }
        .joinToString(", ")

/**
 * A track as long as the month's money in, filled with the usual spending, then what the
 * simulation adds; past the money in, the track grows and a line marks where the money in ends.
 */
@Composable
private fun PressureMeter(usual: Double, added: Double, moneyIn: Double) {
    val track = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(16.dp)
    ) {
        val scale = maxOf(moneyIn, usual + added).takeIf { it > 0 } ?: return@Canvas
        val radius = CornerRadius(size.height / 2)
        val gap = MeterGap.toPx()
        drawRoundRect(track, size = size, cornerRadius = radius)
        val usualWidth = (usual / scale).toFloat() * size.width
        drawRoundRect(Gray, size = Size(usualWidth, size.height), cornerRadius = radius)
        if (added > 0) {
            val addedWidth = (added / scale).toFloat() * size.width
            drawRoundRect(
                Orange,
                topLeft = Offset(usualWidth + gap, 0f),
                size = Size((addedWidth - gap).coerceAtLeast(0f), size.height),
                cornerRadius = radius,
            )
        }
        if (usual + added > moneyIn) {
            val x = (moneyIn / scale).toFloat() * size.width
            drawLine(ink, Offset(x, -MeterOverhang.toPx()), Offset(x, size.height + MeterOverhang.toPx()), 2.dp.toPx())
        }
    }
}

/**
 * The simulation's items: each with what it does and a switch, tapped to change it, and the
 * button that adds one. [noRate] says why the items are left out, when their currency has no rate.
 */
@Composable
internal fun ItemsPanel(
    items: List<PlanItem>,
    currency: String,
    noRate: String?,
    onSwitch: (PlanItem, Boolean) -> Unit,
    onEdit: (PlanItem) -> Unit,
    onAdd: () -> Unit,
) {
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraLarge)
            .padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        if (items.isEmpty()) {
            Text(
                modifier = Modifier.padding(horizontal = 8.dp),
                text = stringResource(R.string.simulator_no_items),
                style = MaterialTheme.typography.labelMedium.copy(color = Gray),
            )
        }
        items.forEachIndexed { index, plan ->
            if (index > 0) Spacer(Modifier.height(16.dp))
            ItemRow(plan, currency, onSwitch = { onSwitch(plan, it) }, onEdit = { onEdit(plan) })
        }
        if (noRate != null) {
            Spacer(Modifier.height(16.dp))
            Text(
                modifier = Modifier.padding(horizontal = 8.dp),
                text = noRate,
                style = MaterialTheme.typography.labelSmall.copy(color = Gray),
            )
        }
        Spacer(Modifier.height(20.dp))
        NivyOutlinedButton(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("simulator_add"),
            text = stringResource(R.string.simulator_add),
            iconStart = R.drawable.ic_plus,
            solidBackground = true,
        ) { onAdd() }
    }
}

@Composable
private fun ItemRow(plan: PlanItem, currency: String, onSwitch: (Boolean) -> Unit, onEdit: () -> Unit) {
    val item = plan.item
    val ink = if (item.on) MaterialTheme.colorScheme.onSurface else Gray
    Row(
        modifier = Modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onEdit)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.surface, PillShape),
            contentAlignment = Alignment.Center,
        ) {
            NivyIcon(icon = kindIcon(item.kind), tint = ink)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title.value,
                style = MaterialTheme.typography.bodyMedium.copy(color = ink, fontWeight = FontWeight.Bold),
            )
            val kind = item.kind
            Text(
                text = itemNote(
                    kind = kind,
                    currency = currency,
                    monthly = (kind as? SimulationItemKind.Financing)?.let { financing(it, 1.0).monthly },
                ),
                style = MaterialTheme.typography.labelSmall.copy(color = Gray),
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = item.on,
            onCheckedChange = onSwitch,
            colors = SwitchDefaults.colors(
                checkedThumbColor = readableTint(Green, White),
                checkedTrackColor = Green,
                checkedBorderColor = Green,
                uncheckedThumbColor = Gray,
                uncheckedTrackColor = MaterialTheme.colorScheme.surface,
                uncheckedBorderColor = Gray,
            ),
        )
    }
}

@DrawableRes
internal fun kindIcon(kind: SimulationItemKind): Int = when (kind) {
    is SimulationItemKind.Once -> R.drawable.ic_vue_shop_cart
    is SimulationItemKind.Repeating -> R.drawable.ic_planned_payments
    is SimulationItemKind.Financing -> R.drawable.ic_custom_loan_m
}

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
        legend = {
            LegendDot(Gray, stringResource(R.string.simulator_usual))
            Spacer(Modifier.width(12.dp))
            LegendDot(Orange, stringResource(R.string.simulator_what_if))
        },
    ) {
        PressureBars(months, selected, onSelect)
        val axis = monthAxis(months.map { it.month })
        AxisLabels(axis, selectedIndex = selected.takeIf { axis.size == months.size })
        Spacer(Modifier.height(20.dp))
        MonthBreakdown(months[selected], items, currency)
    }
}

@Composable
private fun PressureBars(months: List<SimulatedMonth>, selected: Int, onSelect: (Int) -> Unit) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val slotColor = MaterialTheme.colorScheme.surface
    val measurer = rememberTextMeasurer()
    val guideStyle = MaterialTheme.typography.labelSmall.copy(color = Gray)
    val overStyle = MaterialTheme.typography.labelSmall.copy(
        color = expenseRed(panel),
        fontWeight = FontWeight.ExtraBold,
    )
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp)
            .testTag("simulator_pressure_bars")
            .pointerInput(months.size) {
                detectTapGestures { onSelect((it.x / size.width * months.size).toInt().coerceIn(0, months.lastIndex)) }
            }
    ) {
        val headroom = 18.dp.toPx()
        val chart = size.height - headroom
        val slot = size.width / months.size
        val bar = slot * BarWidth
        val gap = MeterGap.toPx()
        fun y(share: Double) = size.height - (share.coerceAtMost(Cap) / Cap).toFloat() * chart
        drawRoundRect(
            slotColor,
            topLeft = Offset(selected * slot, 0f),
            size = Size(slot, size.height),
            cornerRadius = CornerRadius(8.dp.toPx()),
        )
        drawLine(Gray, Offset(0f, y(1.0)), Offset(size.width, y(1.0)), 1.dp.toPx())
        drawLine(
            Gray,
            Offset(0f, y(LowShare)),
            Offset(size.width, y(LowShare)),
            1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
        )
        months.forEachIndexed { index, month ->
            val left = index * slot + (slot - bar) / 2
            val moneyIn = month.usual.moneyIn + month.received
            val usualShare = if (moneyIn > 0) month.usual.spending / moneyIn else Cap
            val usualTop = y(usualShare)
            roundBar(Gray, left, bar, usualTop, size.height)
            if (month.spent > 0) roundBar(Orange, left, bar, y(month.share), usualTop - gap)
            if (month.share > Cap) {
                val text = measurer.measure(sharePercent(month.share), overStyle)
                val textLeft = (left + bar / 2 - text.size.width / 2f).coerceIn(0f, size.width - text.size.width)
                drawText(text, topLeft = Offset(textLeft, 0f))
            }
        }
        val all = measurer.measure("100%", guideStyle)
        drawText(all, topLeft = Offset(0f, y(1.0) - all.size.height))
        val fifth = measurer.measure("80%", guideStyle)
        drawText(fifth, topLeft = Offset(0f, y(LowShare) - fifth.size.height))
    }
}

private fun DrawScope.roundBar(color: Color, left: Float, width: Float, top: Float, bottom: Float) {
    val height = bottom - top
    if (height <= 0f) return
    drawRoundRect(color, Offset(left, top), Size(width, height), CornerRadius(minOf(width / 2, height / 2)))
}

// A month in detail: its level, what comes in, the usual spending, each item, and what's left.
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
        val color = pressureColor(month.pressure, panel)
        Spacer(
            Modifier
                .size(8.dp)
                .background(color, PillShape)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(
                R.string.simulator_level_share,
                pressureName(month.pressure),
                sharePercent(month.share),
            ),
            style = MaterialTheme.typography.labelMedium.copy(color = color, fontWeight = FontWeight.ExtraBold),
        )
    }
    Spacer(Modifier.height(16.dp))
    InfoRow(
        title = stringResource(R.string.simulator_money_in),
        note = moneyInNote(month, currency),
        value = "+${amount(usual.moneyIn, currency)} $currency",
        valueColor = incomeGreen(panel),
    )
    Spacer(Modifier.height(12.dp))
    InfoRow(
        title = stringResource(R.string.simulator_usual_spending),
        note = stringResource(
            R.string.simulator_planned_everyday,
            amount(usual.planned, currency),
            amount(usual.everyday, currency),
        ),
        value = "-${amount(usual.spending, currency)} $currency",
        valueColor = expenseRed(panel),
    )
    items.forEach { plan ->
        val whatIf = plan.whatIf ?: return@forEach
        val spent = whatIf.spentIn(month.month)
        val received = whatIf.receivedIn(month.month)
        if (spent <= 0 && received <= 0) return@forEach
        Spacer(Modifier.height(12.dp))
        InfoRow(
            title = plan.item.title.value,
            note = itemMonthNote(plan.item.kind, month.month),
            value = if (received > 0) {
                "+${amount(received, currency)} $currency"
            } else {
                "-${amount(spent, currency)} $currency"
            },
            valueColor = if (received > 0) incomeGreen(panel) else expenseRed(panel),
        )
    }
    Spacer(Modifier.height(16.dp))
    PanelNote(
        text = monthNote(month, currency),
        color = if (month.change < 0) expenseRed(panel) else MaterialTheme.colorScheme.onSurface,
    )
}

// Where a month's money in comes from: planned payments, and the month of the past it's like.
@Composable
@ReadOnlyComposable
private fun moneyInNote(month: SimulatedMonth, currency: String): String? {
    val usual = month.usual
    val from = usual.from
    return listOfNotNull(
        usual.plannedIncome.takeIf { it > 0 }?.let {
            stringResource(R.string.simulator_planned_amount, amount(it, currency))
        },
        usual.income.takeIf { it > 0 }?.let {
            if (from != null) {
                stringResource(R.string.simulator_as_in, amount(it, currency), monthYear(from))
            } else {
                stringResource(R.string.simulator_as_most_months, amount(it, currency))
            }
        },
    ).joinToString(", ").ifEmpty { null }
}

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
            else -> stringResource(R.string.simulator_final_payment_note)
        }
    }
}

// What a month leaves, or takes from the savings, and without the simulation when it's different.
@Composable
@ReadOnlyComposable
private fun monthNote(month: SimulatedMonth, currency: String): String {
    val change = month.change
    val before = month.changeBefore
    val same = month.spent <= 0 && month.received <= 0 || amount(change, currency) == amount(before, currency)
    return when {
        change >= 0 && same -> stringResource(R.string.simulator_month_left, amount(change, currency), currency)
        change >= 0 && before >= 0 ->
            stringResource(
                R.string.simulator_month_left_without,
                amount(change, currency),
                currency,
                amount(before, currency),
            )
        change >= 0 -> stringResource(
            R.string.simulator_month_left_short_without,
            amount(change, currency),
            currency,
            amount(-before, currency),
        )
        same || before >= 0 -> stringResource(R.string.simulator_month_short, amount(-change, currency), currency)
        else -> stringResource(
            R.string.simulator_month_short_without,
            amount(-change, currency),
            currency,
            amount(-before, currency),
        )
    }
}

/**
 * The savings month by month with the simulation, likely and the band 8 runs in 10 stay within,
 * and without it when it counts; the lowest point, how low a busier month takes them, and where
 * they end without it, or when they're back where they start.
 */
@Composable
internal fun SavingsPanel(
    projection: Projection,
    planned: Boolean,
    now: Double,
    start: Double,
    guide: Pair<Int, String>?,
    currency: String,
) {
    val savings = projection.savings
    val months = projection.months
    ChartPanel(
        title = stringResource(R.string.simulator_savings_ahead),
        legend = {
            LegendDot(Nivy, stringResource(R.string.simulator_with_it))
            if (planned) {
                Spacer(Modifier.width(12.dp))
                LegendDot(Gray, stringResource(R.string.simulator_without))
            }
        },
    ) {
        SavingsChart(projection, planned, guide)
        AxisLabels(monthAxis(months.map { it.month }))
        Spacer(Modifier.height(16.dp))
        val lowest = savings.lowest
        PanelNote(
            stringResource(R.string.simulator_lowest, approxAmount(lowest.likely), currency, monthYear(lowest.month))
        )
        Spacer(Modifier.height(6.dp))
        SavingsNote(busierNote(projection, now, currency))
        if (planned) {
            val with = savings.with.last().likely
            val without = savings.without.last()
            Spacer(Modifier.height(6.dp))
            SavingsNote(
                stringResource(
                    if (without >= with) R.string.simulator_without_it_by else R.string.simulator_without_it_by_less,
                    approxAmount(without),
                    currency,
                    monthYear(months.last().month),
                    approxAmount(abs(without - with)),
                )
            )
        }
        savings.backBy?.let { back ->
            Spacer(Modifier.height(6.dp))
            SavingsNote(stringResource(R.string.simulator_back_by, approxAmount(start), currency, monthYear(back)))
        }
    }
}

@Composable
private fun SavingsNote(text: String) {
    Text(
        modifier = Modifier.padding(horizontal = 8.dp),
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(color = Gray),
    )
}

// How low a busier month takes the savings, and how many months of spending that is.
@Composable
@ReadOnlyComposable
private fun busierNote(projection: Projection, now: Double, currency: String): String {
    val low = projection.savings.lowest.low
    val most = projection.most.month
    val spending = most.usual.spending + most.spent
    if (low <= 0 || spending <= 0) {
        return stringResource(R.string.simulator_as_low_as_short, approxAmount(low), currency, amount(now, currency))
    }
    val months = (low / spending).roundToInt()
    val spendingMonths = if (months < 1) {
        stringResource(R.string.simulator_less_than_a_month)
    } else {
        pluralStringResource(R.plurals.simulator_months_of_spending, months, months)
    }
    return stringResource(
        R.string.simulator_as_low_as,
        approxAmount(low),
        currency,
        spendingMonths,
        amount(now, currency),
    )
}

@Composable
private fun SavingsChart(projection: Projection, planned: Boolean, guide: Pair<Int, String>?) {
    val savings = projection.savings
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val measurer = rememberTextMeasurer()
    val pointStyle = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.ExtraBold,
    )
    val guideStyle = MaterialTheme.typography.labelSmall.copy(color = Gray)
    val lowestIndex = projection.months.indexOfFirst { it.month == savings.lowest.month }.coerceAtLeast(0)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
    ) {
        val count = savings.with.size
        val values = savings.with.flatMap { listOf(it.low, it.high) } + if (planned) savings.without else emptyList()
        val top = values.max()
        val bottom = values.min()
        val pad = ((top - bottom) * ChartPadding).takeIf { it > 0 } ?: 1.0
        val min = bottom - pad
        val max = top + pad
        val slot = size.width / count
        fun x(index: Int) = (index + 0.5f) * slot
        // Room under the lines for the lowest point's label.
        val plot = size.height - LowestLabelRoom.toPx()
        fun y(value: Double) = plot - ((value - min) / (max - min)).toFloat() * plot
        guide?.let { (index, label) ->
            drawLine(
                Gray,
                Offset(x(index), 0f),
                Offset(x(index), size.height),
                1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
            val text = measurer.measure(label, guideStyle)
            val left = x(index) + 6.dp.toPx()
            // Beside the line, or before it when it doesn't fit after.
            val fits = left + text.size.width <= size.width
            drawText(text, topLeft = Offset(if (fits) left else x(index) - 6.dp.toPx() - text.size.width, 0f))
        }
        val band = Path().apply {
            moveTo(x(0), y(savings.with[0].high))
            for (index in 1 until count) lineTo(x(index), y(savings.with[index].high))
            for (index in count - 1 downTo 0) lineTo(x(index), y(savings.with[index].low))
            close()
        }
        drawPath(band, Nivy.copy(alpha = LikelyBandAlpha))
        if (planned) {
            val without = Path().apply {
                moveTo(x(0), y(savings.without[0]))
                for (index in 1 until count) lineTo(x(index), y(savings.without[index]))
            }
            drawPath(
                without,
                Gray,
                style = Stroke(
                    2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())),
                ),
            )
        }
        chartLine(savings.with.indices.map { Offset(x(it), y(savings.with[it].likely)) }, Nivy)
        val point = Offset(x(lowestIndex), y(savings.with[lowestIndex].likely))
        pointInRing(point, Nivy, panel)
        val text = measurer.measure(approxAmount(savings.lowest.likely), pointStyle)
        val below = point.y + 10.dp.toPx()
        drawText(
            text,
            topLeft = Offset(
                (point.x - text.size.width / 2f).coerceIn(0f, size.width - text.size.width),
                if (below + text.size.height > size.height) point.y - 10.dp.toPx() - text.size.height else below,
            ),
        )
    }
}

/**
 * A financing's numbers: each month's payment and when the last is, its effective rate, the
 * interest and costs over what's borrowed, and the share of the usual month's [moneyIn] a payment
 * takes, [monthlyInBase] in the base currency, when both are known.
 */
@Composable
internal fun FinancingTiles(
    kind: SimulationItemKind.Financing,
    financing: Financing,
    currency: String,
    monthlyInBase: Double?,
    moneyIn: Double?,
) {
    val stats = listOfNotNull(
        Stat(
            label = stringResource(R.string.simulator_each_month),
            value = "${amount(financing.monthly, currency)} $currency",
            note = stringResource(
                R.string.simulator_payments_to,
                financing.payments,
                monthYear(kind.start.plusMonths(financing.payments.toLong())),
            ),
        ),
        Stat(
            label = stringResource(R.string.simulator_effective_rate),
            value = financing.effectiveRate?.let { stringResource(R.string.simulator_taeg, ratePercent(it)) } ?: "-",
            note = stringResource(R.string.simulator_from_tan, ratePercent(financing.rate)),
        ),
        Stat(
            label = stringResource(R.string.simulator_interest_and_costs),
            value = "${amount(financing.interest + financing.costs, currency)} $currency",
            note = stringResource(R.string.simulator_on_borrowed, amount(financing.borrowed, currency)),
        ),
        if (moneyIn != null && moneyIn > 0 && monthlyInBase != null) {
            Stat(
                label = stringResource(R.string.simulator_of_your_income),
                value = sharePercent(monthlyInBase / moneyIn),
                note = stringResource(R.string.simulator_banks_third),
            )
        } else {
            null
        },
    )
    StatTiles(stats)
}

/** The note under the simulator's page: where its numbers come from, and what the levels mean. */
@Composable
internal fun Footnote() {
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = stringResource(R.string.simulator_footnote),
        style = MaterialTheme.typography.labelSmall.copy(color = Gray),
    )
}

// The bars stop at 150%, a month above it labeled with its share.
private const val Cap = 1.5
private const val LowShare = 0.8
private const val BarWidth = 0.5f
private const val ChartPadding = 0.1
private const val MonthsPerYear = 12
private val MeterGap = 3.dp
private val MeterOverhang = 4.dp
private val LowestLabelRoom = 20.dp

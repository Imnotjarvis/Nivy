package com.nivy.simulator

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.data.model.SimulationItemKind
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Orange
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.simulator.Financing
import com.nivy.wallet.domain.pure.simulator.LowPressureShare
import com.nivy.wallet.domain.pure.simulator.SimulatedMonth
import com.nivy.wallet.domain.pure.simulator.WhatIf
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.Stat
import com.nivy.wallet.ui.component.StatTiles
import com.nivy.wallet.ui.component.monthYear
import com.nivy.wallet.ui.component.pressureName
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.components.NivySwitch
import com.nivy.wallet.ui.theme.components.SegmentedTrack
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.formatAmount
import java.time.YearMonth
import kotlin.math.abs

/** The ranges to look ahead over, in a track, the chosen one filled. */
@Composable
internal fun RangeTrack(range: SimulatorRange, onSelect: (SimulatorRange) -> Unit) {
    SegmentedTrack(
        labels = SimulatorRange.entries.map { option ->
            val label = when (option) {
                SimulatorRange.OneYear -> R.string.simulator_range_one_year
                SimulatorRange.TwoYears -> R.string.simulator_range_two_years
                SimulatorRange.FiveYears -> R.string.simulator_range_five_years
            }
            stringResource(label)
        },
        selected = range.ordinal,
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .testTag("simulator_range"),
    ) { onSelect(SimulatorRange.entries[it]) }
}

/**
 * Money pressure: most months' level, the share of the income going out, with the simulation and
 * without, and what's saved or taken from the savings each month, with when they run out, if they
 * do. [planned] when an item of the simulation counts.
 */
@Composable
internal fun PressureHeadline(projection: Projection, planned: Boolean, currency: String) {
    val most = projection.most.month
    Column(Modifier.padding(horizontal = 24.dp)) {
        Text(
            text = stringResource(R.string.simulator_money_pressure),
            style = MaterialTheme.typography.bodyMedium.copy(color = Gray, fontWeight = FontWeight.Bold),
        )
        Spacer(Modifier.height(4.dp))
        // The level in words, in the text's color at every level: green, orange and red mean money
        // in, what's upcoming and what's over.
        Text(
            text = pressureName(most.pressure),
            style = MaterialTheme.typography.displaySmall.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
            ),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = mostMonthsText(most.share, projection.most.shareBefore, planned),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )
        val summary = savingsSummary(projection, currency)
        Spacer(Modifier.height(4.dp))
        Text(
            text = summary.fact,
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        )
        summary.note?.let {
            Spacer(Modifier.height(4.dp))
            Text(text = it, style = MaterialTheme.typography.bodyMedium.copy(color = Gray))
        }
    }
}

/**
 * The [share] of the income going out most months and, when something of the simulation is [planned],
 * whether that's more, less or as much as [before] it, to the percent. While the shares are hidden, that
 * nothing comes in isn't said either.
 */
@Composable
@ReadOnlyComposable
internal fun mostMonthsText(share: Double, before: Double, planned: Boolean = true): String = when {
    !share.isFinite() && !hidesHints -> stringResource(R.string.simulator_most_months_no_income)
    !planned -> stringResource(R.string.simulator_most_months_now, shownShare(share))
    sharePercent(share) == sharePercent(before) ->
        stringResource(R.string.simulator_most_months_same, shownShare(share))
    share > before -> stringResource(R.string.simulator_most_months_up, shownShare(share), shownShare(before))
    else -> stringResource(R.string.simulator_most_months_down, shownShare(share), shownShare(before))
}

/** What a usual month saves or takes from the savings, the [fact], and a [note] of when they run out. */
@Immutable
internal data class SavingsSummary(val fact: String, val note: String? = null)

/**
 * What a usual month saves, or takes from the savings; taking from them, the month they first
 * likely run out, if they do within the months. Not how low they go: the savings' panel leads with it.
 */
@Composable
@ReadOnlyComposable
internal fun savingsSummary(projection: Projection, currency: String): SavingsSummary =
    savingsSummary(projection.most.month.change, projection.runsOut, currency)

/** The same for a usual month that adds [change] to the savings, which first likely run out in [runsOut]. */
@Composable
@ReadOnlyComposable
internal fun savingsSummary(change: Double, runsOut: YearMonth?, currency: String): SavingsSummary {
    if (change >= 0) {
        return SavingsSummary(stringResource(R.string.simulator_saving, formatAmount(change, currency), currency))
    }
    return SavingsSummary(
        fact = stringResource(R.string.simulator_from_savings, formatAmount(-change, currency), currency),
        note = runsOut?.let { stringResource(R.string.simulator_runs_out, monthYear(it)) },
    )
}

/** The first month the savings likely end below zero with the simulation, if they do within its months. */
internal val Projection.runsOut: YearMonth?
    get() = savings.with.indexOfFirst { it.likely < 0 }.takeIf { it >= 0 }?.let { months[it].month }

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
        MonthRow(
            title = stringResource(R.string.simulator_usual_spending),
            note = stringResource(
                R.string.simulator_planned_everyday,
                formatAmount(usual.planned, currency),
                formatAmount(usual.everyday, currency),
            ),
            value = amountAndCode(usual.spending, currency),
            dot = Gray,
        )
        val spending = items.inMonth { it.spentIn(most.month) }
        if (spending.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            MonthRow(
                title = stringResource(R.string.simulator_what_if),
                note = titledAmounts(spending, currency),
                value = amountAndCode(most.spent, currency),
                dot = Orange,
            )
        }
        val received = items.inMonth { it.receivedIn(most.month) }
        if (received.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            MonthRow(
                title = stringResource(R.string.simulator_more_money_in),
                note = titledAmounts(received, currency),
                value = "+${amountAndCode(most.received, currency)}",
                valueColor = incomeGreen(panel),
                dot = Green,
            )
        }
        Spacer(Modifier.height(12.dp))
        val change = most.change
        MonthRow(
            title = stringResource(if (change >= 0) R.string.simulator_left else R.string.simulator_from_your_savings),
            note = beforeNote(change, most.changeBefore, currency),
            value = amountAndCode(abs(change), currency),
            dot = if (change >= 0) MaterialTheme.colorScheme.surface else expenseRed(panel),
        )
    }
}

/**
 * A row of what a month comes to: its [title] over its [note], both whole on as many lines as they need,
 * and its [value]. Every row lines up at its top, as some of a panel's notes take a second line.
 */
@Composable
@NonRestartableComposable
internal fun MonthRow(
    title: String,
    value: String,
    note: String? = null,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    dot: Color? = null,
) {
    InfoRow(
        title = title,
        value = value,
        note = note,
        noteLines = 2,
        wholeNote = true,
        dot = dot,
        valueColor = valueColor,
        wrapsTitle = true,
    )
}

// What the month would save, or take from the savings, without the simulation; null when it's the same.
@Composable
@ReadOnlyComposable
private fun beforeNote(change: Double, before: Double, currency: String): String? = when {
    change.readsAs(before, currency) -> null
    before >= 0 && change >= 0 -> stringResource(R.string.simulator_without_it, formatAmount(before, currency))
    before >= 0 -> stringResource(R.string.simulator_saved_without_it, formatAmount(before, currency))
    else -> stringResource(R.string.simulator_short_without_it, formatAmount(-before, currency))
}

// The items that [amountIn] a month, with that amount: what they spend or bring in.
private fun List<PlanItem>.inMonth(amountIn: (WhatIf) -> Double) =
    mapNotNull { plan -> plan.whatIf?.let { plan.item.title.value to amountIn(it) } }
        .filter { (_, value) -> value > 0 }

@Composable
@ReadOnlyComposable
private fun titledAmounts(amounts: List<Pair<String, Double>>, currency: String): String =
    amounts.map { (title, value) ->
        stringResource(R.string.simulator_title_amount, title, formatAmount(value, currency))
    }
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
 * button, labeled [add], that adds one, or makes the first simulation. [noRate] says why the items
 * are left out, when their currency has no rate.
 */
@Composable
internal fun ItemsPanel(
    items: List<PlanItem>,
    currency: String,
    noRate: String?,
    onSwitch: (PlanItem, Boolean) -> Unit,
    onEdit: (PlanItem) -> Unit,
    @StringRes add: Int,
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
            text = stringResource(add),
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
        NivySwitch(enabled = item.on, onEnabledChange = onSwitch)
    }
}

@DrawableRes
internal fun kindIcon(kind: SimulationItemKind): Int = when (kind) {
    is SimulationItemKind.Once -> R.drawable.ic_cart
    is SimulationItemKind.Repeating -> R.drawable.ic_planned_payments
    is SimulationItemKind.Financing -> R.drawable.home_more_menu_loans
}

/**
 * A financing's numbers: each month's payment and how many there are, its effective rate, the
 * interest and costs over what's borrowed, and the share of the usual month's [moneyIn] a payment
 * takes, [monthlyInBase] in the base currency, when both are known.
 */
@Composable
internal fun FinancingTiles(
    financing: Financing,
    currency: String,
    monthlyInBase: Double?,
    moneyIn: Double?,
) {
    val stats = listOfNotNull(
        Stat(
            label = stringResource(R.string.simulator_each_month),
            value = amountAndCode(financing.monthly, currency),
            note = pluralStringResource(R.plurals.month_payments, financing.payments, financing.payments),
        ),
        Stat(
            label = stringResource(R.string.simulator_effective_rate),
            value = financing.effectiveRate?.let { stringResource(R.string.simulator_taeg, ratePercent(it)) } ?: "-",
            note = stringResource(R.string.simulator_from_tan, ratePercent(financing.rate)),
        ),
        Stat(
            label = stringResource(R.string.simulator_interest_and_costs),
            value = amountAndCode(financing.interest + financing.costs, currency),
            note = stringResource(R.string.simulator_on_borrowed, formatAmount(financing.borrowed, currency)),
        ),
        if (moneyIn != null && moneyIn > 0 && monthlyInBase != null) {
            Stat(
                label = stringResource(R.string.simulator_of_your_income),
                value = shownShare(monthlyInBase / moneyIn),
                // The share banks lend up to, in the tile's unit.
                note = stringResource(R.string.simulator_banks_third, sharePercent(BanksShare)),
            )
        } else {
            null
        },
    )
    StatTiles(stats)
}

/** The note under the simulator's page, a definition a line, 4 dp apart: the [footnoteLines]. */
@Composable
internal fun Footnote(incomeRepeats: Boolean, usualPay: Boolean, datedAhead: Boolean) {
    Column(Modifier.padding(horizontal = 24.dp)) {
        footnoteLines(incomeRepeats, usualPay, datedAhead).forEachIndexed { index, line ->
            if (index > 0) Spacer(Modifier.height(4.dp))
            Text(text = line, style = MaterialTheme.typography.labelSmall.copy(color = Gray))
        }
    }
}

/**
 * Where the simulator's numbers come from: the money in, what's planned when an income repeats among
 * the planned payments, [incomeRepeats], with the median month too where the [usualPay] counts beside
 * it; and the spending, card purchases charged later in it when anything paid is dated ahead,
 * [datedAhead]. Then what the pressure's levels mean, here as beside the money pressure's headline they
 * would need a line of their own.
 */
@Composable
@ReadOnlyComposable
internal fun footnoteLines(
    incomeRepeats: Boolean,
    usualPay: Boolean = false,
    datedAhead: Boolean = false,
): List<String> = listOf(
    stringResource(
        when {
            !incomeRepeats -> R.string.simulator_footnote_money_in_median
            usualPay -> R.string.simulator_footnote_money_in_both
            else -> R.string.simulator_footnote_money_in
        }
    ),
    stringResource(
        if (datedAhead) R.string.simulator_footnote_spending_charged else R.string.simulator_footnote_spending
    ),
    stringResource(R.string.simulator_footnote_pressure, sharePercent(LowPressureShare), sharePercent(1.0)),
)

// What banks lend up to, of the income, for a loan's payments: a third.
private const val BanksShare = 1.0 / 3
internal val MeterGap = 3.dp
private val MeterOverhang = 4.dp

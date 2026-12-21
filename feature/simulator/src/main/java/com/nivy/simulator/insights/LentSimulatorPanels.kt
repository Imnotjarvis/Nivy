package com.nivy.simulator.insights

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.simulator.PressureBars
import com.nivy.simulator.PressureLegend
import com.nivy.simulator.PricedRisk
import com.nivy.simulator.RoomAxis
import com.nivy.simulator.RoomChart
import com.nivy.simulator.SavingsChart
import com.nivy.simulator.SavingsLegend
import com.nivy.simulator.SavingsNotes
import com.nivy.simulator.backByText
import com.nivy.simulator.busierRow
import com.nivy.simulator.lowestText
import com.nivy.simulator.monthAxis
import com.nivy.simulator.monthYear
import com.nivy.simulator.mostMonthsText
import com.nivy.simulator.riskOf
import com.nivy.simulator.riskText
import com.nivy.simulator.savingsSummary
import com.nivy.simulator.upToText
import com.nivy.simulator.withoutRow
import com.nivy.ui.R
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.utils.amountAndCode
import java.time.temporal.ChronoUnit
import kotlin.math.abs

// What if's panels in an answer: the simulator's own charts and words over what the answer kept, standing
// still, saying what's tried as no items around them do.

/** The savings over the year with a change in each month's spending, and without it, as Savings draws them. */
@Composable
internal fun LentWhatIfSavings(shown: WhatIfSavingsShown) {
    val currency = shown.currency
    val months = remember(shown) { shown.with.indices.map { shown.first.plusMonths(it.toLong()) } }
    val lowest = shown.first.until(shown.lowestIn, ChronoUnit.MONTHS).toInt()
    ChartPanel(
        title = stringResource(R.string.insights_savings_over_the_year),
        legend = { Tried(shown.change, currency) { SavingsLegend(without = true) } },
    ) {
        SavingsChart(shown.with, shown.without, lowest)
        AxisLabels(monthAxis(months))
        val without = withoutRow(shown.with.last().likely, shown.without.last(), months.last(), currency)
        SavingsNotes(
            lowest = lowestText(shown.with[lowest].likely, shown.lowestIn, currency).bound(currency),
            rows = listOf(
                busierRow(shown.low, shown.spending, currency),
                without.copy(note = without.note?.bound(currency)),
            ),
            back = shown.backBy?.let { backByText(shown.start, it, currency).bound(currency) },
        )
    }
}

/**
 * How much of the money in goes out each month with a change in its spending, as Pressure draws it, with
 * what Money pressure's headline says of most months.
 */
@Composable
internal fun LentPressure(shown: PressureShown) {
    ChartPanel(
        title = stringResource(R.string.simulator_money_pressure),
        legend = { Tried(shown.change, shown.currency) { PressureLegend(less = shown.change < 0) } },
    ) {
        PressureBars(remember(shown) { shown.simulated })
        AxisLabels(monthAxis(shown.months.map { it.month }))
        Spacer(Modifier.height(12.dp))
        PanelNote(mostMonthsText(shown.share, shown.shareBefore))
        val summary = savingsSummary(shown.saved, shown.runsOut, shown.currency)
        Spacer(Modifier.height(4.dp))
        ContextNote(summary.fact.bound(shown.currency))
        summary.note?.let {
            Spacer(Modifier.height(4.dp))
            ContextNote(it)
        }
    }
}

/**
 * How much one purchase can cost before the savings risk dipping below the floor, as How much it can cost
 * draws it, and the risk at the price asked about, when there's one.
 */
@Composable
internal fun LentRoom(shown: RoomShown) {
    val currency = shown.currency
    val asked = shown.asked
    ChartPanel(
        title = stringResource(R.string.simulator_room_title),
        legend = { LegendText(stringResource(R.string.insights_one_purchase, monthYear(shown.month))) },
    ) {
        RoomChart(
            risks = remember(shown) { shown.under.map { riskOf(it, shown.runs) } },
            scale = shown.scale,
            marked = asked?.let { PricedRisk(it.price, riskOf(it.under, shown.runs)) },
        )
        RoomAxis(shown.scale)
        Spacer(Modifier.height(12.dp))
        PanelNote(upToText(shown.largest, shown.floor, currency).bound(currency))
        if (asked != null) {
            Spacer(Modifier.height(4.dp))
            PanelNote(
                text = riskText(asked.price, asked.under, shown.runs, currency).bound(currency),
                fontWeight = FontWeight.Normal,
            )
        }
    }
}

// The legend of a chart that tries a [change] in each month's spending, more or less of it: it says so in a
// line of its own under the title, then has the chart's [marks].
@Composable
private fun Tried(change: Double, currency: String, marks: @Composable RowScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        LegendText(
            stringResource(
                if (change > 0) R.string.insights_what_if_more else R.string.insights_what_if_less,
                amountAndCode(abs(change), currency).bound(currency),
            )
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, content = marks)
    }
}

// This text with each amount kept on a line with its [currency].
private fun String.bound(currency: String): String = replace(" $currency", "$NoBreak$currency")

private const val NoBreak = '\u00A0'

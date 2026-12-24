package com.nivy.simulator

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.nivy.data.model.SimulationItemId
import com.nivy.design.system.colors.Nivy
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.simulator.UnderFloor
import com.nivy.wallet.domain.pure.simulator.WhatIf
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.likelihood
import com.nivy.wallet.ui.component.monthYear
import com.nivy.wallet.ui.component.wholeAmount
import com.nivy.wallet.ui.edit.core.ChipFrame
import com.nivy.wallet.ui.edit.core.ChipIcon
import com.nivy.wallet.ui.edit.core.ChipStyle
import com.nivy.wallet.ui.theme.components.ChoiceRoom
import com.nivy.wallet.ui.theme.components.choiceColor
import com.nivy.wallet.ui.theme.components.chosenShare
import com.nivy.wallet.utils.formatAmount
import com.nivy.wallet.utils.unbroken

// The parts of the panel "How much it can cost" besides its chart: the chips to pick the expense
// explored, its legend, and its notes.

/**
 * A chip for each expense of [items]: the one [explored] is filled with the accent and has a tick
 * before its name, both readable on it, as on a button; the others are filled with the page's color,
 * as a panel's buttons are. [onExplore] is told the one tapped. One line, scrolled sideways by
 * [scroll] when it doesn't fit, sliding under the panel's edges.
 */
@Composable
internal fun ItemChips(
    items: List<RoomItem>,
    explored: SimulationItemId,
    onExplore: (SimulationItemId) -> Unit,
    scroll: ScrollState,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .bleed(PanelPadding)
            .fillMaxWidth()
            .horizontalScroll(scroll)
            // Unscrolled, the chips start 8 dp in, as the panel's rows do.
            .padding(horizontal = PanelPadding + 8.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            val set = item.item.id == explored
            val share = chosenShare(set)
            val content = choiceColor(share)
            ChipFrame(filled = true, fill = lerp(MaterialTheme.colorScheme.surface, Nivy, share)) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .selectable(selected = set, role = Role.RadioButton) { onExplore(item.item.id) }
                        .padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChoiceRoom(share, start = 12.dp, bare = 16.dp) {
                        Row {
                            ChipIcon(icon = R.drawable.ic_check, color = content)
                            Spacer(Modifier.width(8.dp))
                        }
                    }
                    Text(
                        text = item.item.title.value,
                        maxLines = 1,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = content,
                            fontWeight = if (set) ChipStyle.Set.weight else ChipStyle.Offer.weight,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * The expense [item] and when it's judged: a one-off's month, "Laptop, March 2027"; how often a
 * repeating amount falls and over which range, "Fuel, every month, over 1 year"; a loan's range,
 * "Car loan, over 5 years".
 */
@Composable
@ReadOnlyComposable
internal fun roomLegend(item: RoomItem): String {
    val title = item.item.title.value
    val years = item.range.months / MonthsPerYear
    return when (val whatIf = item.whatIf) {
        is WhatIf.Once -> stringResource(R.string.simulator_room_item, title, monthYear(whatIf.month))
        is WhatIf.Repeating -> {
            val every = stringResource(R.string.simulator_room_item, title, everyPhrase(whatIf.months))
            pluralStringResource(R.plurals.simulator_room_over, years, every, years)
        }
        is WhatIf.Financed -> pluralStringResource(R.plurals.simulator_room_over, years, title, years)
    }
}

/**
 * The notes under the chart, one fact a line: the largest value of [explored] that keeps the risk
 * of dipping below the [floor] under 10%, [largest], or that none does; the risk at the [value]
 * shown; for a loan, what the largest price comes to; and how to try another value.
 */
@Composable
internal fun RoomNotes(
    explored: RoomItem,
    under: UnderFloor,
    largest: Double?,
    value: Double,
    floor: Double,
    currency: String,
) {
    val whatIf = explored.whatIf
    val each = eachPhrase(whatIf)
    PanelNote(upToText(largest, floor, currency, each))
    Spacer(Modifier.height(4.dp))
    PanelNote(
        text = riskText(value, under.count(value), under.runs, currency, each),
        fontWeight = FontWeight.Normal,
    )
    if (whatIf is WhatIf.Financed && largest != null) {
        Spacer(Modifier.height(4.dp))
        val payments = whatIf.financing.payments
        val monthly = whatIf.financing.copy(price = largest).monthly
        ContextNote(
            pluralStringResource(
                R.plurals.simulator_room_payments,
                payments,
                stringResource(R.string.simulator_room_amount, wholeAmount(largest), currency),
                payments,
                stringResource(R.string.simulator_room_amount, formatAmount(monthly, currency), currency),
            )
        )
    }
    Spacer(Modifier.height(4.dp))
    ContextNote(
        stringResource(
            if (whatIf is WhatIf.Repeating) R.string.simulator_room_hold_amount else R.string.simulator_room_hold
        )
    )
}

/**
 * The [largest] value that keeps the risk of dipping below the [floor] under 10%, or that none does; a
 * repeating amount with how often it comes out, [each].
 */
@Composable
@ReadOnlyComposable
internal fun upToText(largest: Double?, floor: Double, currency: String, each: String? = null): String {
    val below = if (floor == 0.0) {
        stringResource(R.string.simulator_room_zero)
    } else {
        stringResource(R.string.simulator_room_amount, wholeAmount(floor), currency)
    }
    return when {
        largest == null -> stringResource(R.string.simulator_room_none, below)
        each == null -> stringResource(R.string.simulator_room_up_to, wholeAmount(largest), currency, below)
        else -> stringResource(R.string.simulator_room_up_to_each, wholeAmount(largest), currency, each, below)
    }
}

/**
 * The risk at [value], [count] of the [runs] going under the floor; a repeating amount with how often it
 * comes out, [each].
 */
@Composable
@ReadOnlyComposable
internal fun riskText(value: Double, count: Int, runs: Int, currency: String, each: String? = null): String {
    // The risk ends the line: kept whole, as "under 1%", where a narrow phone wraps it.
    val risk = likelihood(count, runs).unbroken()
    return if (each == null) {
        stringResource(R.string.simulator_room_at, wholeAmount(value), currency, risk)
    } else {
        stringResource(R.string.simulator_room_at_each, wholeAmount(value), currency, each, risk)
    }
}

// Out past the panel's padding, [padding] on each side: as wide as the panel, so that what scrolls in
// it slides under the panel's edges.
private fun Modifier.bleed(padding: Dp): Modifier = layout { measurable, constraints ->
    val out = padding.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * out))
    layout((placeable.width - 2 * out).coerceAtLeast(0), placeable.height) { placeable.place(-out, 0) }
}

/** What the panel tries other values of for [whatIf]: a one-off's or a loan's price, a repeating amount each time. */
internal fun ownValue(whatIf: WhatIf): Double = when (whatIf) {
    is WhatIf.Once -> whatIf.amount
    is WhatIf.Repeating -> whatIf.amount
    is WhatIf.Financed -> whatIf.financing.price
}

// How often a repeating amount comes out, after it: "a month", "a year", "every 3 months". Nothing
// for a price.
@Composable
@ReadOnlyComposable
private fun eachPhrase(whatIf: WhatIf): String? = when {
    whatIf !is WhatIf.Repeating -> null
    whatIf.months == 1 -> stringResource(R.string.simulator_room_a_month)
    whatIf.months == MonthsPerYear -> stringResource(R.string.simulator_room_a_year)
    else -> stringResource(R.string.simulator_room_every_months, whatIf.months)
}

// ChartPanel's padding inside its background.
private val PanelPadding = 16.dp

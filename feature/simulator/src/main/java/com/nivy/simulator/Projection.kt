package com.nivy.simulator

import androidx.compose.runtime.Immutable
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.SimulationItemKind
import com.nivy.simulator.usecase.MonthsAhead
import com.nivy.wallet.domain.pure.simulator.Financing
import com.nivy.wallet.domain.pure.simulator.MostMonths
import com.nivy.wallet.domain.pure.simulator.SavingsAhead
import com.nivy.wallet.domain.pure.simulator.SimulatedMonth
import com.nivy.wallet.domain.pure.simulator.WhatIf
import com.nivy.wallet.domain.pure.simulator.mostMonths
import com.nivy.wallet.domain.pure.simulator.savingsAhead
import com.nivy.wallet.domain.pure.simulator.simulate
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlin.random.Random

/** How far ahead the simulator looks: a year, two or five. */
enum class SimulatorRange(val months: Int) {
    OneYear(12),
    TwoYears(24),
    FiveYears(60),
}

/**
 * An item of the simulation shown, and what it does in the months ahead, in the base currency:
 * [whatIf] is null when it's switched off, or when its amounts have no rate to the base currency.
 */
@Immutable
data class PlanItem(val item: SimulationItem, val whatIf: WhatIf?)

/**
 * The simulation over the [range] it was worked out over: each month ahead with what it adds,
 * [most] months, and the savings, with the runs they're drawn from.
 */
@Immutable
data class Projection(
    val range: SimulatorRange,
    val months: ImmutableList<SimulatedMonth>,
    val most: MostMonths,
    val savings: SavingsAhead,
)

/** What [kind] spends or brings in, its amounts multiplied by [factor] into the base currency. */
fun whatIf(kind: SimulationItemKind, factor: Double): WhatIf = when (kind) {
    is SimulationItemKind.Once -> WhatIf.Once(kind.amount.value * factor, kind.month, kind.income)
    is SimulationItemKind.Repeating -> WhatIf.Repeating(
        amount = kind.amount.value * factor,
        months = kind.months.value,
        from = kind.from,
        until = kind.until,
        income = kind.income,
    )
    is SimulationItemKind.Financing -> WhatIf.Financed(financing(kind, factor), kind.start)
}

/** [kind]'s loan, its amounts multiplied by [factor]. */
fun financing(kind: SimulationItemKind.Financing, factor: Double): Financing = Financing(
    price = kind.price.value * factor,
    downPayment = kind.downPayment.value * factor,
    payments = kind.payments.value,
    rate = kind.rate.value,
    startCosts = kind.startCosts.value * factor,
    paymentCost = kind.paymentCost.value * factor,
    finalPayment = kind.finalPayment.value * factor,
)

/**
 * The [range]'s months of [ahead], with what [plan] spends and brings in, and the savings over
 * them, drawn with [random], their runs kept to work out how much an expense can cost; null without
 * months ahead, with too little of the past.
 */
fun project(ahead: MonthsAhead, plan: List<WhatIf>, range: SimulatorRange, random: Random): Projection? {
    val months = simulate(ahead.months?.take(range.months) ?: return null, plan)
    val most = mostMonths(months)
    val savings = savingsAhead(ahead.start, months, ahead.past, random, keepRuns = true)
    return if (most != null && savings != null) Projection(range, months.toImmutableList(), most, savings) else null
}

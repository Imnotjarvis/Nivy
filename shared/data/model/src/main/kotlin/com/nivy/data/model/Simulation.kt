package com.nivy.data.model

import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.model.sync.Identifiable
import com.nivy.data.model.sync.UniqueId
import java.time.YearMonth
import java.util.UUID

@JvmInline
value class SimulationId(override val value: UUID) : UniqueId

@JvmInline
value class SimulationItemId(override val value: UUID) : UniqueId

/**
 * A simulation: expenses and incomes tried on the months ahead, kept to compare and come back to.
 *
 * @property currency the currency of its items' amounts: the base currency when it was made.
 * @property orderNum where it shows among the others, the smallest first.
 */
data class Simulation(
    override val id: SimulationId,
    val name: NotBlankTrimmedString,
    val currency: AssetCode,
    val orderNum: Double,
) : Identifiable<SimulationId>

/**
 * An expense or an income [simulation] adds, [kind] telling what and when. Switched off, it's kept
 * but doesn't count, to see the months without it.
 *
 * @property orderNum where it shows among its simulation's others, the smallest first.
 */
data class SimulationItem(
    override val id: SimulationItemId,
    val simulation: SimulationId,
    val title: NotBlankTrimmedString,
    val on: Boolean,
    val kind: SimulationItemKind,
    val orderNum: Double,
) : Identifiable<SimulationItemId>

/** What a simulation's item is, and the months it falls in. */
sealed interface SimulationItemKind {
    /** [amount] once, in [month]; money in when [income]. */
    data class Once(val amount: PositiveDouble, val month: YearMonth, val income: Boolean) : SimulationItemKind

    /** [amount] every [months] months from [from] on, up to [until] when it ends; money in when [income]. */
    data class Repeating(
        val amount: PositiveDouble,
        val months: PositiveInt,
        val from: YearMonth,
        val until: YearMonth?,
        val income: Boolean,
    ) : SimulationItemKind

    /**
     * Something bought in [start] with a loan: its [price] less a [downPayment] borrowed, paid back
     * in [payments] monthly payments at the nominal yearly [rate] (the TAN, 0.0645 for 6.45%), with
     * [startCosts] at the start, a [paymentCost] with each payment, and a [finalPayment] a month
     * after the last, or none.
     */
    data class Financing(
        val price: PositiveDouble,
        val downPayment: NonNegativeDouble,
        val payments: PositiveInt,
        val rate: NonNegativeDouble,
        val startCosts: NonNegativeDouble,
        val paymentCost: NonNegativeDouble,
        val finalPayment: NonNegativeDouble,
        val start: YearMonth,
    ) : SimulationItemKind
}

package com.nivy.simulator

import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Simulation
import com.nivy.data.model.SimulationId
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.SimulationItemId
import com.nivy.data.model.SimulationItemKind
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.simulator.item.ItemDraft
import com.nivy.simulator.item.ItemSheet
import com.nivy.simulator.item.preview
import com.nivy.simulator.usecase.MonthsAhead
import com.nivy.wallet.domain.pure.simulator.PastMonth
import com.nivy.wallet.domain.pure.simulator.PlannedMonth
import com.nivy.wallet.domain.pure.simulator.usualMonths
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID
import kotlin.random.Random

/**
 * The simulator's mockups' person on November 9th, 2026: 1,980 EUR a month, twice in December; 760
 * of planned payments; 720 of everyday spending, 350 more in December and 620 more in August; and
 * 8,109.55 EUR of savings. The first car's simulation: a financing in March 2027, its insurance and
 * fuel, and winter tyres switched off.
 */
internal object SimulatorSample {
    val November9 = FixedTimeProvider(LocalDateTime.of(2026, 11, 9, 12, 0))

    private val First = YearMonth.of(2026, 12)

    private val Past = (0L until 12L).map { back ->
        val month = YearMonth.of(2025, 11).plusMonths(back)
        PastMonth(
            month = month,
            income = if (month.monthValue == 12) 3_960.0 else 1_980.0,
            everyday = 720.0 + when (month.monthValue) {
                12 -> 350.0
                8 -> 620.0
                else -> 0.0
            },
        )
    }

    val Ahead = (0L until 60L).map { First.plusMonths(it) }.let { months ->
        MonthsAhead(
            first = First,
            months = usualMonths(Past, months, months.associateWith { PlannedMonth(income = 0.0, expenses = 760.0) }),
            past = Past,
            now = 8_109.55,
            start = 8_109.55,
        )
    }

    val Car = Simulation(
        id = SimulationId(UUID(1L, 1L)),
        name = NotBlankTrimmedString.unsafe("First car"),
        currency = AssetCode.EUR,
        orderNum = 0.0,
    )

    private val Holiday = Car.copy(
        id = SimulationId(UUID(1L, 2L)),
        name = NotBlankTrimmedString.unsafe("Summer holiday"),
    )

    val Loan = SimulationItemKind.Financing(
        price = PositiveDouble.unsafe(15_900.0),
        downPayment = NonNegativeDouble.unsafe(4_900.0),
        payments = PositiveInt.unsafe(60),
        rate = NonNegativeDouble.unsafe(0.0645),
        startCosts = NonNegativeDouble.unsafe(316.0),
        paymentCost = NonNegativeDouble.unsafe(3.5),
        finalPayment = NonNegativeDouble.unsafe(0.0),
        start = YearMonth.of(2027, 3),
    )

    val Items = listOf(
        item(1, "Car loan", Loan),
        item(2, "Car insurance", repeating(480.0, every = 12)),
        item(3, "Fuel", repeating(60.0, every = 1)),
        item(
            4,
            "Winter tyres",
            SimulationItemKind.Once(PositiveDouble.unsafe(420.0), YearMonth.of(2027, 11), income = false),
            on = false,
        ),
    )

    /** The page over [range], with [items], the month by month panel on [selected] or the busiest. */
    fun state(
        range: SimulatorRange = SimulatorRange.OneYear,
        items: List<SimulationItem> = Items,
        selected: Int? = null,
        sheet: ItemSheet? = null,
        ahead: MonthsAhead = Ahead,
        simulation: Simulation? = Car,
        choosing: Boolean = false,
        naming: Naming? = null,
    ): SimulatorState {
        val plans = items.map { PlanItem(it, if (it.on) whatIf(it.kind, 1.0) else null) }
        return SimulatorState(
            currency = "EUR",
            simulations = if (simulation == null) persistentListOf() else persistentListOf(Car, Holiday),
            simulation = simulation,
            items = plans.toImmutableList(),
            range = range,
            ahead = ahead,
            projection = project(ahead, plans.mapNotNull { it.whatIf }, range, Random(Seed)),
            selectedMonth = selected,
            sheet = sheet,
            naming = naming,
            deleting = false,
            choosing = choosing,
        )
    }

    /** The add sheet with [draft], set against the first car's items. */
    fun sheet(draft: ItemDraft): ItemSheet {
        val plans = Items.map { PlanItem(it, if (it.on) whatIf(it.kind, 1.0) else null) }
        return ItemSheet(draft = draft, preview = preview(draft, plans, Ahead, 1.0), first = First)
    }

    // The view model's draws: the same all day.
    private val Seed = November9.localDateNow().toEpochDay()

    /** A new item's draft, for March 2027. */
    fun draft(): ItemDraft = ItemDraft.new(YearMonth.of(2027, 3), orderNum = 4.0)

    private fun repeating(amount: Double, every: Int) = SimulationItemKind.Repeating(
        amount = PositiveDouble.unsafe(amount),
        months = PositiveInt.unsafe(every),
        from = YearMonth.of(2027, 3),
        until = null,
        income = false,
    )

    private fun item(order: Long, title: String, kind: SimulationItemKind, on: Boolean = true) = SimulationItem(
        id = SimulationItemId(UUID(2L, order)),
        simulation = Car.id,
        title = NotBlankTrimmedString.unsafe(title),
        on = on,
        kind = kind,
        orderNum = order.toDouble(),
    )
}

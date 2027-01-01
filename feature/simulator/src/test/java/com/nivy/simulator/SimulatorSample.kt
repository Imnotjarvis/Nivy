package com.nivy.simulator

import com.nivy.base.model.AccountType
import com.nivy.base.resource.TestResourceProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Simulation
import com.nivy.data.model.SimulationId
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.SimulationItemId
import com.nivy.data.model.SimulationItemKind
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.SimulationRepository
import com.nivy.domain.usecase.planned.PlannedPaymentsGenerator
import com.nivy.simulator.item.ItemDraft
import com.nivy.simulator.item.ItemSheet
import com.nivy.simulator.item.preview
import com.nivy.simulator.plan.PlanSheet
import com.nivy.simulator.usecase.AddAsPlannedPaymentsUseCase
import com.nivy.simulator.usecase.MonthsAhead
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.simulator.KnownMonth
import com.nivy.wallet.domain.pure.simulator.PastMonth
import com.nivy.wallet.domain.pure.simulator.PlannedMonth
import com.nivy.wallet.domain.pure.simulator.RepeatingIncome
import com.nivy.wallet.domain.pure.simulator.SimulatedMonth
import com.nivy.wallet.domain.pure.simulator.usualMonths
import io.mockk.mockk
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

    // The pay planned, a thirteenth in December, with 760 of planned payments.
    val Ahead = ahead()

    /** [Ahead] with 1,200 EUR bought on a card for it to charge in December. */
    val ChargedInDecember = ahead(
        known = mapOf(First to KnownMonth(cash = -1_200.0, income = 0.0, everyday = 1_200.0, card = 1_200.0)),
    )

    /**
     * [Ahead] with December's money in of each kind: a tax refund of 450 EUR planned for it; and, as
     * no income repeats among the planned payments, the median month's 1,980, 600 of it entered ahead,
     * dated in December. The spending as [Ahead]'s.
     */
    val EnteredInDecember = run {
        val months = (0L until 60L).map { First.plusMonths(it) }
        val planned = months.associateWith {
            PlannedMonth(income = if (it == First) 450.0 else 0.0, expenses = 760.0)
        }
        val known = mapOf(First to KnownMonth(cash = 600.0, income = 600.0, everyday = 0.0, card = 0.0))
        Ahead.copy(
            months = usualMonths(Past, months, planned, known = known),
            incomeRepeats = false,
            datedAhead = true,
        )
    }

    /**
     * Two years of [Ahead] with a car bought in the first spring and another the spring after: runs of months
     * past the pressure chart's cap.
     */
    val PastTheCap = checkNotNull(Ahead.months).take(24).mapIndexed { index, month ->
        val spent = when (index) {
            0 -> 1_400.0
            3, 4, 5 -> 3_400.0 + index * 150
            in 14..17 -> 3_300.0
            else -> 150.0
        }
        SimulatedMonth(month, spent = spent, received = 0.0)
    }

    /** The months ahead as [Ahead] has them, with what's [known] of each: paid, but dated in it. */
    fun ahead(known: Map<YearMonth, KnownMonth> = emptyMap()): MonthsAhead {
        val months = (0L until 60L).map { First.plusMonths(it) }
        val planned = months.associateWith {
            PlannedMonth(income = if (it.monthValue == 12) 3_960.0 else 1_980.0, expenses = 760.0)
        }
        return MonthsAhead(
            first = First,
            months = usualMonths(Past, months, planned, listOf(RepeatingIncome(First, 1_980.0)), known),
            past = Past,
            start = 8_109.55,
            incomeRepeats = true,
            datedAhead = known.isNotEmpty(),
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

    /** A laptop of 1,400 EUR in March 2027, on its own: a simulation's one-off expense. */
    val Laptop = item(
        5,
        "Laptop",
        SimulationItemKind.Once(PositiveDouble.unsafe(1_400.0), YearMonth.of(2027, 3), income = false),
    )

    /** A rent of 600 EUR a month: with [Items], the savings run out in the second year ahead. */
    val Rent = item(6, "Rent", repeating(600.0, every = 1))

    /**
     * The page over [range], with [items], the month by month panel on [selected] or the busiest,
     * and how much the expense [explored], or the costliest, can cost at the [floor].
     */
    fun state(
        range: SimulatorRange = SimulatorRange.OneYear,
        items: List<SimulationItem> = Items,
        selected: Int? = null,
        sheet: ItemSheet? = null,
        ahead: MonthsAhead = Ahead,
        simulation: Simulation? = Car,
        choosing: Boolean = false,
        naming: Naming? = null,
        plan: PlanSheet? = null,
        floor: Double = 0.0,
        explored: SimulationItemId? = null,
    ): SimulatorState {
        val plans = items.map { PlanItem(it, if (it.on) whatIf(it.kind, 1.0) else null) }

        // Each range's projection as the view model draws it, with the day's draws.
        fun projectionOf(over: SimulatorRange) = project(ahead, plans.mapNotNull { it.whatIf }, over, Random(Seed))
        val projection = projectionOf(range)
        return SimulatorState(
            loaded = true,
            currency = "EUR",
            simulations = if (simulation == null) persistentListOf() else persistentListOf(Car, Holiday),
            simulation = simulation,
            items = plans.toImmutableList(),
            range = range,
            ahead = ahead,
            projection = projection,
            selectedMonth = selected,
            sheet = sheet,
            naming = naming,
            choosing = choosing,
            plan = plan,
            floor = floor,
            settingFloor = false,
            room = projection?.let { itemRoom(plans, ahead, range, explored, floor, ::projectionOf) },
        )
    }

    private val Bank = account("Bank", UUID(7L, 1L), 0xFF5C3DF5.toInt())
    private val Card = account("Card", UUID(7L, 2L), 0xFF12B886.toInt())

    /** Adding the first car as planned payments, paid from the bank account. */
    fun plan(): PlanSheet = PlanSheet(
        accounts = persistentListOf(Bank, Card),
        account = Bank,
        rules = addAsPlannedPayments().plan(Items, Bank.id, factor = 1.0, startDayOfMonth = 1).toImmutableList(),
        noRate = false,
    )

    /** What adds a simulation as planned payments, with the words of its titles, to [rules] and [simulations]. */
    fun addAsPlannedPayments(
        rules: PlannedPaymentRuleRepository = mockk(),
        generator: PlannedPaymentsGenerator = mockk(),
        simulations: SimulationRepository = mockk(),
    ) = AddAsPlannedPaymentsUseCase(
        plannedPaymentRuleRepository = rules,
        plannedPaymentsGenerator = generator,
        simulationRepository = simulations,
        // No transactions: the block simply runs.
        databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
            override suspend fun <R> run(block: suspend () -> R): R = block()
        },
        resourceProvider = TestResourceProvider().apply {
            putString(R.string.simulator_plan_down_payment, "%1\$s, down payment")
            putString(R.string.simulator_plan_start_costs, "%1\$s, costs at the start")
            putString(R.string.simulator_plan_final_payment, "%1\$s, final payment")
        },
        timeConverter = TestTimeConverter(),
    )

    private fun account(name: String, id: UUID, color: Int) = Account(
        id = AccountId(id),
        name = NotBlankTrimmedString.unsafe(name),
        asset = AssetCode.EUR,
        color = ColorInt(color),
        icon = null,
        includeInBalance = true,
        type = AccountType.BANK,
        archived = false,
        orderNum = 0.0,
    )

    /**
     * The add sheet with [draft], set against the first car's items, or, with one of theirs, the sheet
     * that changes it.
     */
    fun sheet(draft: ItemDraft): ItemSheet {
        val plans = Items.map { PlanItem(it, if (it.on) whatIf(it.kind, 1.0) else null) }
        return ItemSheet(
            draft = draft,
            preview = preview(draft, plans, Ahead, 1.0),
            first = First,
            saved = Items.find { it.id == draft.id }?.let(ItemDraft::of),
        )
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

package com.nivy.simulator

import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.resource.TestResourceProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Simulation
import com.nivy.data.model.SimulationId
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.SimulationItemId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.sync.UniqueId
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.SimulationRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.navigation.SimulatorScreen
import com.nivy.simulator.item.ItemDraft
import com.nivy.simulator.usecase.AddAsPlannedPaymentsUseCase
import com.nivy.simulator.usecase.SimulatorUseCase
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.time.YearMonth
import java.util.UUID
import kotlin.coroutines.CoroutineContext

class SimulatorViewModelTest {
    private val simulations = mutableListOf(SimulatorSample.Car)
    private val items = SimulatorSample.Items.toMutableList()
    private val rules = mockk<PlannedPaymentRuleRepository>(relaxed = true)
    private val simulatorUseCase = mockk<SimulatorUseCase> {
        coEvery { monthsAhead(any(), any()) } returns SimulatorSample.Ahead
    }
    private val repository = mockk<SimulationRepository> {
            coEvery { findAll() } answers { simulations.sortedBy { it.orderNum } }
            coEvery { findItems(any()) } answers { items.filter { it.simulation.value == uuid(firstArg()) } }
            coEvery { save(any()) } answers {
                val saved = firstArg<Simulation>()
                simulations.removeAll { it.id == saved.id }
                simulations += saved
            }
            coEvery { saveItem(any()) } answers {
                val saved = firstArg<SimulationItem>()
                items.removeAll { it.id == saved.id }
                items += saved
            }
            coEvery { deleteById(any()) } answers {
                val id = uuid(firstArg())
                simulations.removeAll { it.id.value == id }
                items.removeAll { it.simulation.value == id }
            }
            coEvery { deleteItemById(any()) } answers { items.removeAll { it.id.value == uuid(firstArg()) } }
    }

    private val undoOffers = UndoOffers(mockk(relaxed = true))
    private val deleteWithUndo = DeleteWithUndoUseCase(
        transactionRepository = mockk(),
        tagRepository = mockk(),
        plannedPaymentRuleRepository = mockk(),
        dueTransactionsUseCase = mockk(),
        quickAddRepository = mockk(),
        budgetRepository = mockk(),
        loanRepository = mockk(),
        loanTransactionsUseCase = mockk(),
        simulationRepository = repository,
        accountRepository = mockk(),
        accountValueRepository = mockk(),
        appPreferences = mockk(),
        databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
            override suspend fun <R> run(block: suspend () -> R): R = block()
        },
        undoOffers = undoOffers,
    )

    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)

    private val viewModel = viewModel(TestDispatchersProvider)

    private fun viewModel(dispatchers: DispatchersProvider) = SimulatorViewModel(
        simulatorUseCase = simulatorUseCase,
        addAsPlannedPayments = AddAsPlannedPaymentsUseCase(
            plannedPaymentRuleRepository = rules,
            plannedPaymentsGenerator = mockk(relaxed = true),
            simulationRepository = repository,
            databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
                override suspend fun <R> run(block: suspend () -> R): R = block()
            },
            resourceProvider = TestResourceProvider().apply {
                putString(R.string.simulator_plan_down_payment, "%1\$s, down payment")
            },
            timeConverter = TestTimeConverter(),
        ),
        simulationRepository = repository,
        deleteWithUndo = deleteWithUndo,
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(Bank) },
        accountCreator = mockk(relaxed = true),
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        // The simulations are in the base currency: no rate to ask for.
        exchangeUseCase = mockk(),
        appPreferences = mockk<AppPreferences> { coEvery { startDayOfMonth() } returns 1 },
        timeProvider = SimulatorSample.November9,
        userWrites = UserWrites(mockk(relaxed = true), saveHaptics),
        toaster = mockk(relaxed = true),
        dispatchers = dispatchers,
    )

    private val loan = SimulatorSample.Items.first()
    private val fuel = SimulatorSample.Items[2]

    @Test
    fun `the first simulation at first, laid on a year ahead`() = test {
        simulation shouldBe SimulatorSample.Car
        items.map { it.item } shouldBe SimulatorSample.Items
        val projection = projection.shouldNotBeNull()
        projection.months.size shouldBe 12
        projection.most.month.share shouldBe ((1_480.0 + 218.47 + 60.0) / 1_980.0 plusOrMinus 0.0001)
    }

    @Test
    fun `the page is loaded once the first months are worked out, all of it there at once`() {
        // given: the months ahead, read last, come once this completes
        val months = CompletableDeferred<Unit>()
        coEvery { simulatorUseCase.monthsAhead(any(), any()) } coAnswers {
            months.await()
            SimulatorSample.Ahead
        }
        val states = mutableListOf<SimulatorState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = { viewModel.start(SimulatorScreen()) },
        ) {
            // then
            loaded shouldBe false
        }
        runComposeTest(present = { viewModel.uiState().also { states += it } }, actions = { months.complete(Unit) }) {
            loaded shouldBe true
            simulation shouldBe SimulatorSample.Car
            projection.shouldNotBeNull()
        }
        states.filter { it.loaded }.distinct() shouldBe listOf(states.last())
    }

    @Test
    fun `the floor is nothing at first, its pad closed`() = test {
        floor shouldBe 0.0
        settingFloor shouldBe false
    }

    @Test
    fun `the floor's pad opens`() = test(SimulatorEvent.OpenFloor) {
        settingFloor shouldBe true
    }

    @Test
    fun `the floor set on its pad stays while the page does, another range too`() =
        test(
            SimulatorEvent.OpenFloor,
            SimulatorEvent.SetFloor(3_000.0),
            SimulatorEvent.Dismiss,
            SimulatorEvent.SelectRange(SimulatorRange.TwoYears),
        ) {
            settingFloor shouldBe false
            floor shouldBe 3_000.0
        }

    @Test
    fun `at first the costliest expense is explored, the loan over five years, among those switched on`() = test {
        val room = room.shouldNotBeNull()
        room.items.map { it.item } shouldBe SimulatorSample.Items.take(3)
        room.explored.item shouldBe loan
        room.explored.range shouldBe SimulatorRange.FiveYears
        room.floor shouldBe 0.0
        room.under.largest(share = 0.1) shouldBe 34_500.0
    }

    @Test
    fun `an item chosen is explored over its range, at the floor`() =
        test(SimulatorEvent.SetFloor(3_000.0), SimulatorEvent.Explore(fuel.id)) {
            val room = room.shouldNotBeNull()
            room.explored.item shouldBe fuel
            room.explored.range shouldBe SimulatorRange.OneYear
            room.floor shouldBe 3_000.0
            room.under.largest(share = 0.1) shouldBe 485.0
        }

    @Test
    fun `a new floor works the figures out again`() = test(SimulatorEvent.SetFloor(3_000.0)) {
        room?.floor shouldBe 3_000.0
        room?.under?.largest(share = 0.1) shouldBe 31_000.0
    }

    @Test
    fun `the item chosen stays while the page does, another range too`() =
        test(SimulatorEvent.Explore(fuel.id), SimulatorEvent.SelectRange(SimulatorRange.FiveYears)) {
            room?.explored?.item shouldBe fuel
            room?.explored?.range shouldBe SimulatorRange.FiveYears
        }

    @Test
    fun `the item chosen switched off, the costliest is explored`() =
        test(SimulatorEvent.Explore(fuel.id), SimulatorEvent.SwitchItem(fuel.id, on = false)) {
            room?.explored?.item shouldBe loan
            room?.items?.map { it.item } shouldBe SimulatorSample.Items.take(2)
        }

    @Test
    fun `the item chosen switched on again is explored again`() =
        test(
            SimulatorEvent.Explore(fuel.id),
            SimulatorEvent.SwitchItem(fuel.id, on = false),
            SimulatorEvent.SwitchItem(fuel.id, on = true),
        ) {
            room?.explored?.item?.id shouldBe fuel.id
        }

    @Test
    fun `the item chosen deleted, the costliest is explored`() =
        test(SimulatorEvent.Explore(fuel.id), SimulatorEvent.EditItem(fuel.id), SimulatorEvent.DeleteItem) {
            room?.explored?.item shouldBe loan
        }

    @Test
    fun `the figures are worked out off the main thread, a new floor's too`() {
        // given a page whose work off the main thread waits until it's let through
        val held = HeldDispatcher()
        val viewModel = viewModel(object : DispatchersProvider by TestDispatchersProvider {
            override val default: CoroutineContext = held
        })

        // when the floor is set once the first figures are worked out
        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                viewModel.start(SimulatorScreen())
                held.letThrough()
                viewModel.onEvent(SimulatorEvent.SetFloor(3_000.0))
            },
        ) {
            // then the floor shows at once, the figures still the floor's before
            floor shouldBe 3_000.0
            room?.floor shouldBe 0.0
        }
        // and once the work is let through, the new floor's
        runComposeTest(present = { viewModel.uiState() }, actions = { held.letThrough() }) {
            room?.floor shouldBe 3_000.0
        }
    }

    @Test
    fun `an item switched off is saved so, and the months are worked out without it`() =
        test(SimulatorEvent.SwitchItem(loan.id, on = false)) {
            items.first { it.item.id == loan.id }.let {
                it.item.on shouldBe false
                it.whatIf.shouldBeNull()
            }
            this@SimulatorViewModelTest.items.first { it.id == loan.id }.on shouldBe false
            projection?.most?.month?.share shouldBe ((1_480.0 + 60.0) / 1_980.0 plusOrMinus 0.0001)
        }

    @Test
    fun `another range works out its months, the busiest picked again`() =
        test(SimulatorEvent.SelectMonth(5), SimulatorEvent.SelectRange(SimulatorRange.TwoYears)) {
            projection?.range shouldBe SimulatorRange.TwoYears
            projection?.months?.size shouldBe 24
            selectedMonth.shouldBeNull()
        }

    @Test
    fun `an item added from the sheet is saved to the simulation shown`() {
        val draft = SimulatorSample.draft().copy(title = "Winter tyres", amount = 420.0, month = YearMonth.of(2027, 11))

        test(SimulatorEvent.AddItem, SimulatorEvent.ChangeDraft(draft), SimulatorEvent.SaveItem) {
            sheet.shouldBeNull()
            val added = items.last().item
            added.title.value shouldBe "Winter tyres"
            added.simulation shouldBe SimulatorSample.Car.id
            added.on shouldBe true
        }
    }

    @Test
    fun `an item's sheet keeps it as it was saved while it's changed, and a new item's has none`() {
        val saved = ItemDraft.of(loan)

        test(SimulatorEvent.EditItem(loan.id), SimulatorEvent.ChangeDraft(saved.copy(price = 16_500.0))) {
            sheet?.draft?.price shouldBe 16_500.0
            sheet?.saved shouldBe saved
        }
        test(SimulatorEvent.AddItem) { sheet.shouldNotBeNull().saved.shouldBeNull() }
    }

    @Test
    fun `an item deleted from its sheet goes`() =
        test(SimulatorEvent.EditItem(loan.id), SimulatorEvent.DeleteItem) {
            sheet.shouldBeNull()
            items.map { it.item.id } shouldBe SimulatorSample.Items.drop(1).map { it.id }
        }

    @Test
    fun `a new simulation is in the base currency, and shown`() =
        test(SimulatorEvent.Choose, SimulatorEvent.New, SimulatorEvent.SaveName(" Summer holiday ")) {
            choosing shouldBe false
            naming.shouldBeNull()
            simulation?.name?.value shouldBe "Summer holiday"
            simulation?.currency shouldBe AssetCode.EUR
            simulations.size shouldBe 2
            items.shouldBeEmpty()
        }

    @Test
    fun `the simulation shown is renamed`() =
        test(SimulatorEvent.Rename, SimulatorEvent.SaveName("Second car")) {
            simulation?.id shouldBe SimulatorSample.Car.id
            simulation?.name?.value shouldBe "Second car"
        }

    @Test
    fun `deleting the only simulation leaves none`() =
        test(SimulatorEvent.Delete) {
            simulation.shouldBeNull()
            simulations.shouldBeEmpty()
            items.shouldBeEmpty()
        }

    @Test
    fun `a simulation deleted and brought back shows again, with its items`() {
        // given: the second of two
        val second = SimulatorSample.Car.copy(id = SimulationId(UUID.randomUUID()), orderNum = 5.0)
        simulations += second
        items += fuel.copy(id = SimulationItemId(UUID.randomUUID()), simulation = second.id)

        runComposeTest(
            present = { viewModel.uiState() },
            // when
            actions = {
                viewModel.start(SimulatorScreen(simulationId = second.id.value))
                viewModel.onEvent(SimulatorEvent.Delete)
                simulations shouldBe listOf(SimulatorSample.Car)
                undo()
            },
        ) {
            // then
            simulation shouldBe second
            items.map { it.item.title } shouldBe listOf(fuel.title)
        }
    }

    @Test
    fun `a simulation deleted, then brought back after another change, shows again`() {
        // given: the second of two
        val second = SimulatorSample.Car.copy(id = SimulationId(UUID.randomUUID()), orderNum = 5.0)
        simulations += second

        runComposeTest(
            present = { viewModel.uiState() },
            // when: exchange rates come meanwhile
            actions = {
                viewModel.start(SimulatorScreen(simulationId = second.id.value))
                viewModel.onEvent(SimulatorEvent.Delete)
                viewModel.reload()
                undo()
            },
        ) {
            // then
            simulation shouldBe second
        }
    }

    @Test
    fun `an item deleted and brought back is there again, the simulation and the month shown the same`() =
        runComposeTest(
            present = { viewModel.uiState() },
            // when
            actions = {
                viewModel.start(SimulatorScreen())
                viewModel.onEvent(SimulatorEvent.SelectMonth(5))
                viewModel.onEvent(SimulatorEvent.EditItem(loan.id))
                viewModel.onEvent(SimulatorEvent.DeleteItem)
                undo()
            },
        ) {
            // then
            simulation shouldBe SimulatorSample.Car
            items.map { it.item }.toSet() shouldBe SimulatorSample.Items.toSet()
            selectedMonth shouldBe 5
        }

    @Test
    fun `read again once another month began, the months ahead have the same one picked`() {
        // given: May, the sixth month ahead of November
        val fromJanuary = SimulatorSample.Ahead.run { copy(first = first.plusMonths(1), months = months?.drop(1)) }

        runComposeTest(
            present = { viewModel.uiState() },
            // when
            actions = {
                viewModel.start(SimulatorScreen())
                viewModel.onEvent(SimulatorEvent.SelectMonth(5))
                coEvery { simulatorUseCase.monthsAhead(any(), any()) } returns fromJanuary
                viewModel.reload()
            },
        ) {
            // then
            selectedMonth shouldBe 4
            projection?.months?.get(4)?.month shouldBe YearMonth.of(2027, 5)
        }
    }

    @Test
    fun `adding as planned payments starts from the first account, with the items switched on`() =
        test(SimulatorEvent.OpenPlan) {
            val plan = plan.shouldNotBeNull()
            plan.account shouldBe Bank
            // The loan's down payment and payments, the insurance and the fuel: not the tyres
            plan.rules.map { it.title?.value } shouldBe
                listOf("Car loan, down payment", "Car loan", "Car insurance", "Fuel")
        }

    @Test
    fun `added as planned payments, the items switch off and the months are read again`() =
        test(SimulatorEvent.OpenPlan, SimulatorEvent.ConfirmPlan) {
            plan.shouldBeNull()
            items.map { it.item.on }.distinct() shouldBe listOf(false)
            coVerify(exactly = 4) { rules.save(any()) }
            coVerify(exactly = 2) { simulatorUseCase.monthsAhead(any(), any()) }
        }

    @Test
    fun `the phone clicks for a simulation named, an item saved and the items added as planned payments`() =
        test(
            SimulatorEvent.Rename,
            SimulatorEvent.SaveName("Second car"),
            SimulatorEvent.EditItem(loan.id),
            SimulatorEvent.SaveItem,
            SimulatorEvent.OpenPlan,
            SimulatorEvent.ConfirmPlan,
        ) {
            verify(exactly = 3) { saveHaptics.ended(saved = true) }
        }

    @Test
    fun `an item switched off or deleted, or a simulation deleted, is silent`() =
        test(
            SimulatorEvent.SwitchItem(fuel.id, on = false),
            SimulatorEvent.EditItem(loan.id),
            SimulatorEvent.DeleteItem,
            SimulatorEvent.Delete,
        ) {
            simulation.shouldBeNull()
            verify { saveHaptics wasNot Called }
        }

    // Holds what's sent to it until let through, then runs it where it's let through.
    private class HeldDispatcher : CoroutineDispatcher() {
        private val waiting = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            waiting += block
        }

        fun letThrough() {
            while (waiting.isNotEmpty()) waiting.removeFirst().run()
        }
    }

    // MockK hands an id over as the UUID it wraps.
    private fun uuid(id: Any): UUID = (id as? UniqueId)?.value ?: id as UUID

    private companion object {
        val Bank = Account(
            id = AccountId(UUID(7L, 7L)),
            name = NotBlankTrimmedString.unsafe("Bank"),
            asset = AssetCode.EUR,
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.BANK,
            archived = false,
            orderNum = 0.0,
        )
    }

    // As the message's Undo does, and the page after it.
    private fun undo() {
        runBlocking { undoOffers.accept(undoOffers.current.value!!) }
        viewModel.reload()
    }

    private fun test(vararg events: SimulatorEvent, verify: SimulatorState.() -> Unit) = runComposeTest(
        present = { viewModel.uiState() },
        actions = {
            viewModel.start(SimulatorScreen())
            events.forEach(viewModel::onEvent)
        },
        verify = verify,
    )
}

package com.nivy.simulator

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.resource.TestResourceProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Simulation
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.sync.UniqueId
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.SimulationRepository
import com.nivy.domain.UserWrites
import com.nivy.navigation.SimulatorScreen
import com.nivy.simulator.usecase.AddAsPlannedPaymentsUseCase
import com.nivy.simulator.usecase.SimulatorUseCase
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import org.junit.Test
import java.time.YearMonth
import java.util.UUID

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

    private val viewModel = SimulatorViewModel(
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
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(Bank) },
        accountCreator = mockk(relaxed = true),
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        // The simulations are in the base currency: no rate to ask for.
        exchangeUseCase = mockk(),
        appPreferences = mockk<AppPreferences> { coEvery { startDayOfMonth() } returns 1 },
        timeProvider = SimulatorSample.November9,
        userWrites = UserWrites(mockk(relaxed = true)),
        toaster = mockk(relaxed = true),
        dispatchers = TestDispatchersProvider,
    )

    private val loan = SimulatorSample.Items.first()

    @Test
    fun `the first simulation at first, laid on a year ahead`() = test {
        simulation shouldBe SimulatorSample.Car
        items.map { it.item } shouldBe SimulatorSample.Items
        val projection = projection.shouldNotBeNull()
        projection.months.size shouldBe 12
        projection.most.month.share shouldBe ((1_480.0 + 218.47 + 60.0) / 1_980.0 plusOrMinus 0.0001)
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
        test(SimulatorEvent.Delete, SimulatorEvent.ConfirmDelete) {
            deleting shouldBe false
            simulation.shouldBeNull()
            simulations.shouldBeEmpty()
            items.shouldBeEmpty()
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

    private fun test(vararg events: SimulatorEvent, verify: SimulatorState.() -> Unit) = runComposeTest(
        present = { viewModel.uiState() },
        actions = {
            viewModel.start(SimulatorScreen())
            events.forEach(viewModel::onEvent)
        },
        verify = verify,
    )
}

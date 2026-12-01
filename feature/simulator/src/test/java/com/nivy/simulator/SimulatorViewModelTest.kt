package com.nivy.simulator

import com.nivy.base.TestDispatchersProvider
import com.nivy.data.model.Simulation
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.sync.UniqueId
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.SimulationRepository
import com.nivy.domain.UserWrites
import com.nivy.navigation.SimulatorScreen
import com.nivy.simulator.usecase.SimulatorUseCase
import com.nivy.ui.testing.runComposeTest
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import org.junit.Test
import java.time.YearMonth
import java.util.UUID

class SimulatorViewModelTest {
    private val simulations = mutableListOf(SimulatorSample.Car)
    private val items = SimulatorSample.Items.toMutableList()

    private val viewModel = SimulatorViewModel(
        simulatorUseCase = mockk<SimulatorUseCase> {
            coEvery { monthsAhead(any(), any()) } returns SimulatorSample.Ahead
        },
        simulationRepository = mockk<SimulationRepository> {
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
        },
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        // The simulations are in the base currency: no rate to ask for.
        exchangeUseCase = mockk(),
        appPreferences = mockk<AppPreferences> { coEvery { startDayOfMonth() } returns 1 },
        timeProvider = SimulatorSample.November9,
        userWrites = UserWrites(mockk(relaxed = true)),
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

    // MockK hands an id over as the UUID it wraps.
    private fun uuid(id: Any): UUID = (id as? UniqueId)?.value ?: id as UUID

    private fun test(vararg events: SimulatorEvent, verify: SimulatorState.() -> Unit) = runComposeTest(
        present = { viewModel.uiState() },
        actions = {
            viewModel.start(SimulatorScreen())
            events.forEach(viewModel::onEvent)
        },
        verify = verify,
    )
}

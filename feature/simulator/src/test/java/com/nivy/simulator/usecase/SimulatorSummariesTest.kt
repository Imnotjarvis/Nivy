package com.nivy.simulator.usecase

import com.nivy.data.model.Simulation
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.SimulationRepository
import com.nivy.domain.usecase.simulator.SimulationSummary
import com.nivy.simulator.SimulatorSample
import com.nivy.wallet.domain.pure.simulator.Pressure
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SimulatorSummariesTest {
    private var simulations = listOf(SimulatorSample.Car)
    private var ahead = SimulatorSample.Ahead
    private val simulatorUseCase = mockk<SimulatorUseCase> { coEvery { monthsAhead(any(), any()) } answers { ahead } }

    private val summaries = SimulatorSummaries(
        simulatorUseCase = simulatorUseCase,
        simulationRepository = mockk<SimulationRepository> {
            coEvery { findAll() } answers { simulations }
            coEvery { findItems(any()) } returns SimulatorSample.Items
        },
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        // In the base currency: no rate to ask for.
        exchangeUseCase = mockk(),
        appPreferences = mockk<AppPreferences> { coEvery { startDayOfMonth() } returns 1 },
    )

    @Test
    fun `each simulation a year ahead, with its items switched on`() = runTest {
        // when
        val car = summaries.summaries().single()

        // then: March's down payment, costs and insurance, and from April the payments and fuel
        car.id shouldBe SimulatorSample.Car.id
        car.name shouldBe "First car"
        car.pressure shouldBe Pressure.Moderate
        car.yearChange.shouldNotBeNull() shouldBe (-(5_756.0 + 8 * 278.47) plusOrMinus 0.001)
    }

    @Test
    fun `without simulations, the months ahead aren't read`() = runTest {
        // given
        simulations = emptyList<Simulation>()

        // then
        summaries.summaries().shouldBeEmpty()
        coVerify(exactly = 0) { simulatorUseCase.monthsAhead(any(), any()) }
    }

    @Test
    fun `with too little of the past, a simulation has no pressure or change`() = runTest {
        // given
        ahead = SimulatorSample.Ahead.copy(months = null)

        // then
        summaries.summaries() shouldBe listOf(
            SimulationSummary(SimulatorSample.Car.id, "First car", pressure = null, yearChange = null)
        )
    }
}

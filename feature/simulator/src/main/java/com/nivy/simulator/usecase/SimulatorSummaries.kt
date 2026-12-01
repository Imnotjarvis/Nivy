package com.nivy.simulator.usecase

import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.SimulationRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.simulator.SimulationSummaries
import com.nivy.domain.usecase.simulator.SimulationSummary
import com.nivy.simulator.SimulatorRange
import com.nivy.simulator.whatIf
import com.nivy.wallet.domain.pure.simulator.mostMonths
import com.nivy.wallet.domain.pure.simulator.simulate
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

/**
 * The saved simulations a year ahead, as the simulator lays them on the months: each one's
 * pressure most months, and what its items switched on add or take over the year. Items in a
 * currency without a rate to the base currency are left out, as on the simulator's page.
 */
class SimulatorSummaries @Inject constructor(
    private val simulatorUseCase: SimulatorUseCase,
    private val simulationRepository: SimulationRepository,
    private val currencyRepository: CurrencyRepository,
    private val exchangeUseCase: ExchangeUseCase,
    private val appPreferences: AppPreferences,
) : SimulationSummaries {
    override suspend fun summaries(): List<SimulationSummary> {
        val simulations = simulationRepository.findAll()
        if (simulations.isEmpty()) return emptyList()
        val base = currencyRepository.getBaseCurrency()
        val year = simulatorUseCase.monthsAhead(appPreferences.startDayOfMonth(), base).months
            ?.take(SimulatorRange.OneYear.months)
        val rates = BaseCurrencyRates(exchangeUseCase, base)
        return simulations.map { simulation ->
            val factor = rates.factor(simulation.currency)
            val plan = if (factor == null) {
                emptyList()
            } else {
                simulationRepository.findItems(simulation.id).filter { it.on }.map { whatIf(it.kind, factor) }
            }
            val months = year?.let { simulate(it, plan) }
            SimulationSummary(
                id = simulation.id,
                name = simulation.name.value,
                pressure = months?.let(::mostMonths)?.month?.pressure,
                yearChange = months?.sumOf { it.received - it.spent },
            )
        }
    }
}

/** The simulator's summaries, for the screens that show them. */
@Module
@InstallIn(SingletonComponent::class)
interface SimulatorModule {
    @Binds
    fun bindSummaries(summaries: SimulatorSummaries): SimulationSummaries
}

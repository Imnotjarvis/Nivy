package com.nivy.domain.usecase.simulator

import androidx.compose.runtime.Immutable
import com.nivy.data.model.SimulationId
import com.nivy.wallet.domain.pure.simulator.Pressure

/**
 * The saved simulations as screens other than the simulator's show them. The simulator works them
 * out, and binds its own implementation: features don't depend on each other.
 */
interface SimulationSummaries {
    /** Each saved simulation, in their order; none without any. */
    suspend fun summaries(): List<SimulationSummary>
}

/**
 * A simulation a year ahead: the money [pressure] most months, and its [yearChange], what it adds
 * to the savings over the year, less when it takes from them, in the base currency. Both are null
 * with too little of the past to know the months ahead.
 */
@Immutable
data class SimulationSummary(
    val id: SimulationId,
    val name: String,
    val pressure: Pressure?,
    val yearChange: Double?,
)

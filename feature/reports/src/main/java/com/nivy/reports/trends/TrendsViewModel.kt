package com.nivy.reports.trends

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.ConsumerPricesRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.usecase.simulator.SimulationSummaries
import com.nivy.domain.usecase.simulator.SimulationSummary
import com.nivy.reports.usecase.TrendsUseCase
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.PageLoadEffect
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class TrendsState(
    val baseCurrency: String,
    val range: TrendsRange,
    // Once loaded.
    val detail: TrendsDetail?,
    // The month the charts mark, of the detail's months.
    val selectedIndex: Int,
    // The saved simulations a year ahead, once read.
    val simulations: ImmutableList<SimulationSummary>?,
)

sealed interface TrendsEvent {
    data class SelectMonth(val index: Int) : TrendsEvent
    data class SelectRange(val range: TrendsRange) : TrendsEvent
}

/** The trends of the last months: a year at first, or the range chosen. */
@Stable
@HiltViewModel
class TrendsViewModel @Inject constructor(
    private val trendsUseCase: TrendsUseCase,
    private val currencyRepository: CurrencyRepository,
    private val appPreferences: AppPreferences,
    private val consumerPricesRepository: ConsumerPricesRepository,
    private val simulationSummaries: SimulationSummaries,
) : ComposeViewModel<TrendsState, TrendsEvent>() {
    private var baseCurrency by mutableStateOf("")
    private var range by mutableStateOf(TrendsRange.Year)
    private var detail by mutableStateOf<TrendsDetail?>(null)
    private var selectedIndex by mutableStateOf<Int?>(null)
    private var simulations by mutableStateOf<ImmutableList<SimulationSummary>?>(null)
    private var loadJob: Job? = null

    // Whether the months loaded next, as the page opens and in another range, mark the current one
    // again; loaded again as they are, the one picked stays.
    private var marksThisMonth = false

    @Composable
    override fun uiState(): TrendsState {
        PageLoadEffect { opening ->
            // Read again each time Trends opens: back from the simulator, they may have changed.
            viewModelScope.launch { simulations = simulationSummaries.summaries().toImmutableList() }
            if (opening) marksThisMonth = true
            load()
            // The net worth after inflation reads Italy's consumer prices: newer ones, once
            // downloaded, load the trends again.
            if (currencyRepository.getBaseCurrency() == AssetCode.EUR && consumerPricesRepository.syncIfDue()) load()
        }

        return TrendsState(
            baseCurrency = baseCurrency,
            range = range,
            detail = detail,
            selectedIndex = selectedIndex ?: detail?.months?.lastIndex ?: 0,
            simulations = simulations,
        )
    }

    override fun onEvent(event: TrendsEvent) {
        when (event) {
            is TrendsEvent.SelectMonth -> selectedIndex = event.index
            is TrendsEvent.SelectRange -> if (event.range != range) {
                range = event.range
                marksThisMonth = true
                load()
            }
        }
    }

    // A newer load replaces one still running, which would otherwise put back another range.
    private fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val base = currencyRepository.getBaseCurrency()
            val loaded = trendsUseCase.trends(range, appPreferences.startDayOfMonth(), base)
            val picked = selectedIndex?.takeUnless { marksThisMonth }?.let { detail?.months?.getOrNull(it)?.period }
            selectedIndex = loaded.months.indexOfFirst { it.period == picked }.takeIf { it >= 0 }
            marksThisMonth = false
            detail = loaded
            baseCurrency = base.code
        }
    }
}

package com.nivy.balance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.balance.detail.MonthDetail
import com.nivy.balance.usecase.MonthDetailUseCase
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.navigation.BalanceScreen
import com.nivy.navigation.Navigation
import com.nivy.ui.LocalOutsideChanges
import com.nivy.wallet.PeriodState
import com.nivy.ui.ComposeViewModel
import com.nivy.wallet.data.model.TimePeriod
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@Stable
@HiltViewModel
class BalanceViewModel @Inject constructor(
    private val periodState: PeriodState,
    private val currencyRepository: CurrencyRepository,
    private val walletBalanceUseCase: WalletBalanceUseCase,
    private val monthDetailUseCase: MonthDetailUseCase,
    private val nav: Navigation,
) : ComposeViewModel<BalanceState, BalanceEvent>() {

    private var period by mutableStateOf(periodState.selected)
    private var contentPeriod by mutableStateOf<TimePeriod?>(null)
    private var baseCurrencyCode by mutableStateOf("")
    private var currentBalance by mutableDoubleStateOf(0.0)
    private var detail by mutableStateOf<MonthDetail?>(null)
    private var picked by mutableStateOf<LocalDate?>(null)
    private var loadJob: Job? = null

    @Composable
    override fun uiState(): BalanceState {
        LaunchedEffect(LocalOutsideChanges.current) {
            start()
        }
        // Back from a page opened from it, the page still marks the day picked; opened anew, it doesn't.
        DisposableEffect(Unit) {
            onDispose { if (!nav.isOpen(BalanceScreen)) picked = null }
        }

        return BalanceState(
            period = period,
            // What the view model holds is left from the last time the screen showed: since the month
            // changed elsewhere, it's another month's until this one loads. Read once per composition
            // is enough: the screen's is new each time it appears, and a month picked on it also
            // clears the content period here.
            contentPeriod = contentPeriod?.takeIf { it == periodState.selected },
            currentBalance = currentBalance,
            baseCurrencyCode = baseCurrencyCode,
            detail = detail,
            picked = picked,
        )
    }

    override fun onEvent(event: BalanceEvent) {
        when (event) {
            is BalanceEvent.OnNextMonth -> stepMonths(1L)
            is BalanceEvent.OnSetPeriod -> setTimePeriod(event.timePeriod)
            is BalanceEvent.OnPreviousMonth -> stepMonths(-1L)
            is BalanceEvent.OnPick -> picked = event.point
        }
    }

    // A newer load replaces one still running, which would otherwise put back an older month.
    private fun start(
        timePeriod: TimePeriod = periodState.selected
    ) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            period = timePeriod
            // Another period's content is on its way: until it's there, what the state holds isn't the period's.
            if (timePeriod != contentPeriod) {
                contentPeriod = null
                picked = null
            }

            val baseCurrency = currencyRepository.getBaseCurrency().code
            val balance = walletBalanceUseCase.balance(baseCurrency).toDouble()
            val month = monthDetailUseCase.detail(timePeriod, periodState.startDayOfMonth, baseCurrency)
            // Written together: the screen shows them all at once, and what's planned adds up with the balance.
            baseCurrencyCode = baseCurrency
            currentBalance = balance
            detail = month
            contentPeriod = timePeriod
        }
    }

    // A period chosen in the dialog is the one the app's screens show from then on.
    private fun setTimePeriod(timePeriod: TimePeriod) {
        periodState.select(timePeriod)
        start(timePeriod = timePeriod)
    }

    private fun stepMonths(increment: Long) {
        periodState.selectMonth(period, increment)?.let { start(it) }
    }
}

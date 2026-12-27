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
import com.nivy.balance.usecase.lastMoment
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.navigation.BalanceScreen
import com.nivy.navigation.Navigation
import com.nivy.ui.LocalOutsideChanges
import com.nivy.wallet.PeriodState
import com.nivy.ui.ComposeViewModel
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.utils.ioThread
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

@Stable
@HiltViewModel
class BalanceViewModel @Inject constructor(
    private val dueTransactionsUseCase: DueTransactionsUseCase,
    private val periodState: PeriodState,
    private val currencyRepository: CurrencyRepository,
    private val walletBalanceUseCase: WalletBalanceUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val monthDetailUseCase: MonthDetailUseCase,
    private val nav: Navigation,
) : ComposeViewModel<BalanceState, BalanceEvent>() {

    private var period by mutableStateOf(periodState.selected)
    private var contentPeriod by mutableStateOf<TimePeriod?>(periodState.selected)
    private var baseCurrencyCode by mutableStateOf("")
    private var currentBalance by mutableDoubleStateOf(0.0)
    private var plannedPaymentsAmount by mutableDoubleStateOf(0.0)
    private var balanceAfterPlannedPayments by mutableDoubleStateOf(0.0)
    private var plannedBy by mutableStateOf<LocalDate?>(null)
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
            balanceAfterPlannedPayments = balanceAfterPlannedPayments,
            currentBalance = currentBalance,
            baseCurrencyCode = baseCurrencyCode,
            plannedPaymentsAmount = plannedPaymentsAmount,
            plannedBy = plannedBy,
            detail = detail,
            picked = picked,
        )
    }

    override fun onEvent(event: BalanceEvent) {
        when (event) {
            is BalanceEvent.OnNextMonth -> nextMonth()
            is BalanceEvent.OnSetPeriod -> setTimePeriod(event.timePeriod)
            is BalanceEvent.OnPreviousMonth -> previousMonth()
            is BalanceEvent.OnPick -> picked = event.point
        }
    }

    // A newer load replaces one still running, which would otherwise put back an older month.
    private fun start(
        timePeriod: TimePeriod = periodState.selected
    ) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            baseCurrencyCode = currencyRepository.getBaseCurrency().code
            period = timePeriod
            // Another period's content is on its way: until all of it is, what the state holds isn't whole.
            if (timePeriod != contentPeriod) {
                contentPeriod = null
                picked = null
            }

            currentBalance = walletBalanceUseCase.balance(baseCurrencyCode).toDouble()

            val startDay = periodState.startDayOfMonth
            val end = timePeriod.toRange(startDay, timeConverter, timeProvider).lastMoment(timeConverter, timeProvider)
            plannedPaymentsAmount = ioThread {
                // What's planned from the start of the current month to the end of the selected one:
                // above zero when it brings the balance more than it takes out, else below
                val currentMonth = TimePeriod.currentMonth(startDay, timeProvider)
                    .toRange(startDay, timeConverter, timeProvider)
                dueTransactionsUseCase.dueBalance(currentMonth.from(), end)
            } + chargesToCome(end)
            plannedBy = with(timeConverter) { end.toLocalDate() }
            balanceAfterPlannedPayments =
                currentBalance + plannedPaymentsAmount

            // The month's detail takes longer: the balances come first, then it below them. Until it
            // comes, the state keeps the detail before: the same month's, or another month's while the
            // state isn't whole.
            detail = ioThread {
                monthDetailUseCase.detail(timePeriod, startDay, baseCurrencyCode)
            }
            // Written last: the screen shows the period's content once all of it is there.
            contentPeriod = timePeriod
        }
    }

    /**
     * What's paid but dated after now, up to [end]: a credit card's purchases, until the card
     * charges them. The active balance leaves them out; the balance at the period's end doesn't.
     */
    private suspend fun chargesToCome(end: Instant): Double {
        if (!end.isAfter(timeProvider.utcNow())) return 0.0
        val atEnd = walletBalanceUseCase.balance(baseCurrencyCode, range = ClosedTimeRange.to(end))
        return atEnd.toDouble() - currentBalance
    }

    // A period chosen in the dialog is the one the app's screens show from then on.
    private fun setTimePeriod(timePeriod: TimePeriod) {
        periodState.select(timePeriod)
        start(timePeriod = timePeriod)
    }

    private fun nextMonth() {
        val month = period.month
        val year = period.year ?: timeProvider.localDateNow().year
        if (month != null) {
            start(
                timePeriod = periodState.selectMonth(month, 1L, year)
            )
        }
    }

    private fun previousMonth() {
        val month = period.month
        val year = period.year ?: timeProvider.localDateNow().year
        if (month != null) {
            start(
                timePeriod = periodState.selectMonth(month, -1L, year)
            )
        }
    }
}

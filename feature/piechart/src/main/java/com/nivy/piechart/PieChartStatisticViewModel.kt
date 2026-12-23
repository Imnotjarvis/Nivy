package com.nivy.piechart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.base.model.TransactionType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Transaction
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown
import com.nivy.wallet.utils.ioThread
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.piechart.usecase.PieChartData
import com.nivy.piechart.usecase.PieChartUseCase
import com.nivy.ui.ComposeViewModel
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

@Stable
@HiltViewModel
class PieChartStatisticViewModel @Inject constructor(
    private val currencyRepository: CurrencyRepository,
    private val transactionRepository: TransactionRepository,
    private val periodState: PeriodState,
    private val pieChartUseCase: PieChartUseCase,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) : ComposeViewModel<PieChartStatisticState, PieChartStatisticEvent>() {

    // What was loaded last, of the page and the period it says: one view model serves every page,
    // expenses, income and those of an account. Null until one's is.
    private var content by mutableStateOf<Content?>(null)

    // The page that opened last, whose content the loads read.
    @Volatile
    private var screen: PieChartStatisticScreen? = null
    private var breakdown by mutableStateOf(Breakdown.Categories)
    private var choosePeriodModal by mutableStateOf<ChoosePeriodModalData?>(null)

    @Composable
    override fun uiState(): PieChartStatisticState {
        val content = content
        val data = content?.data
        val splitsByAccount = data != null && data.accountsCovered > 1 && data.accountAmounts.isNotEmpty()
        return PieChartStatisticState(
            transactionType = content?.screen?.type ?: TransactionType.EXPENSE,
            // The month's name comes with its content: another month's, picked, once that's loaded.
            period = content?.period ?: periodState.selected,
            baseCurrency = content?.baseCurrency.orEmpty(),
            totalAmount = data?.totalAmount ?: 0.0,
            categoryAmounts = data?.categoryAmounts ?: persistentListOf(),
            accountAmounts = data?.accountAmounts ?: persistentListOf(),
            accountIdFilterList = content?.screen?.accountList ?: persistentListOf(),
            showCloseButtonOnly = content?.screen?.transactions.orEmpty().isNotEmpty(),
            choosePeriodModal = choosePeriodModal,
            // By account only where there's more than one to split by.
            breakdown = if (splitsByAccount) breakdown else Breakdown.Categories,
            showBreakdownToggle = splitsByAccount,
            change = data?.change,
            // What the view model holds is left from the last time the screen showed: since the month
            // changed elsewhere, it's another month's until this one loads. Read once per composition
            // is enough: the screen's is new each time it appears, and a month picked on it writes the
            // content here once it's loaded.
            contentPeriod = content?.period?.takeIf { it == periodState.selected },
            contentScreen = content?.screen,
            leftOut = data?.leftOut ?: 0.0,
        )
    }

    override fun onEvent(event: PieChartStatisticEvent) {
        viewModelScope.launch(dispatchers.default) {
            when (event) {
                is PieChartStatisticEvent.OnSelectNextMonth -> stepMonths(1)
                is PieChartStatisticEvent.OnSelectPreviousMonth -> stepMonths(-1)
                is PieChartStatisticEvent.OnSetPeriod -> onSetPeriod(event.timePeriod)
                is PieChartStatisticEvent.OnShowMonthModal -> configureMonthModal(event.timePeriod)
                is PieChartStatisticEvent.OnBreakdownSelected -> onBreakdownSelected(event.breakdown)
                is PieChartStatisticEvent.OnStart -> start(event.screen, event.opening)
            }
        }
    }

    private var loadJob: Job? = null

    // A newer load replaces one still running, which would otherwise put back what it read: a month
    // chosen after another would turn back into the other one when its load ended last.
    private fun loadLatest(load: suspend () -> Unit) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch(dispatchers.default) { load() }
    }

    private fun start(opened: PieChartStatisticScreen, opening: Boolean) {
        // What a report or a search gives the page is as they've just read it, unless the page showed it
        // before.
        val readsAgain = !opening || content?.screen == opened
        screen = opened
        if (content?.screen != opened) content = null
        loadLatest {
            // The split last chosen, by category or by account.
            breakdown = if (appPreferences.pieChartByAccount()) Breakdown.Accounts else Breakdown.Categories
            load(periodState.selected, readsAgain)
        }
    }

    // The [period]'s content of the page that opened last, shown all at once. A page that was given its
    // transactions [readsAgain] those, which may have changed since.
    private suspend fun load(period: TimePeriod, readsAgain: Boolean = false) {
        val page = screen ?: return
        val given = page.transactions.takeIf { it.isNotEmpty() }?.let { if (readsAgain) it.asTheyAreNow() else it }
        val baseCurrency = currencyRepository.getBaseCurrency().code
        val startDay = periodState.startDayOfMonth
        val transfersCount = page.treatTransfersAsIncomeExpense && page.accountList.isNotEmpty() &&
            appPreferences.transfersAsIncomeExpense()
        val data = ioThread {
            pieChartUseCase.pieChart(
                baseCurrency = baseCurrency,
                range = period.toRange(startDay, timeConverter, timeProvider),
                type = page.type,
                accountIdFilterList = page.accountList,
                treatTransferAsIncExp = transfersCount,
                existingTransactions = given,
                // What the page was given isn't of its month, so there's no month before to compare it with.
                monthBefore = if (given == null) {
                    monthBefore(period, startDay, timeConverter, timeProvider)
                } else {
                    null
                },
            )
        }
        content = Content(page, period, baseCurrency, data)
    }

    // Without those deleted since, and those no longer paid, as Undo leaves them.
    private suspend fun List<Transaction>.asTheyAreNow(): List<Transaction> =
        transactionRepository.findByIds(map { it.id }).filter { it.settled }.sortedByDescending { it.time }

    // What a [screen] shows over a [period]: a page of expenses, or of income.
    private class Content(
        val screen: PieChartStatisticScreen,
        val period: TimePeriod,
        val baseCurrency: String,
        val data: PieChartData,
    )

    private fun onSetPeriod(period: TimePeriod) {
        periodState.select(period)
        loadLatest { load(period) }
    }

    // The month [increment] months from the one selected; a range, the last N or all time has none.
    private fun stepMonths(increment: Long) {
        val selected = periodState.selected
        val month = selected.month ?: return
        val year = selected.year ?: timeProvider.localDateNow().year
        val stepped = periodState.selectMonth(month, increment, year)
        loadLatest { load(stepped) }
    }

    private suspend fun configureMonthModal(timePeriod: TimePeriod?) {
        val choosePeriodModalData = if (timePeriod != null) {
            ChoosePeriodModalData(period = timePeriod)
        } else {
            null
        }

        choosePeriodModal = choosePeriodModalData
    }

    // The split chosen is the one the page opens with next time.
    private suspend fun onBreakdownSelected(value: Breakdown) {
        breakdown = value
        appPreferences.setPieChartByAccount(value == Breakdown.Accounts)
    }
}

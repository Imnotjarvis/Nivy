package com.nivy.budgets.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.budgets.BudgetModalData
import com.nivy.budgets.BudgetsPeriod
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.pickable
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.navigation.BudgetPageScreen
import com.nivy.navigation.Navigation
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A budget's page: every budget's has this one view model, as the screens' view models live in the activity. */
@Stable
@HiltViewModel
class BudgetPageViewModel @Inject constructor(
    private val budgetsPeriod: BudgetsPeriod,
    private val budgetPageUseCase: BudgetPageUseCase,
    private val budgetRepository: BudgetRepository,
    private val deleteWithUndo: DeleteWithUndoUseCase,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val currencyRepository: CurrencyRepository,
    private val appPreferences: AppPreferences,
    private val periodState: PeriodState,
    private val userWrites: UserWrites,
    private val features: Features,
    private val nav: Navigation,
) : ComposeViewModel<BudgetPageState, BudgetPageEvent>() {

    private var screen by mutableStateOf<BudgetPageScreen?>(null)
    private var budget by mutableStateOf<Budget?>(null)
    private var content by mutableStateOf<BudgetPageContent?>(null)
    private var breakdown by mutableStateOf(Breakdown.Categories)
    private var budgetModalData by mutableStateOf<BudgetModalData?>(null)

    // The latest load: a new one cancels it, so a slower load of another month can't land last.
    private var loadJob: Job? = null

    // The dialog on its way: the page that opens next isn't the one it was asked on.
    private var editJob: Job? = null

    @Composable
    override fun uiState(): BudgetPageState {
        val period = budgetsPeriod.selected ?: budgetsPeriod.thisMonth
        return BudgetPageState(
            screen = screen,
            budget = budget,
            period = period,
            // Another period picked, here or on the tab, what was loaded isn't its content.
            content = content?.takeIf { it.period == period },
            breakdown = breakdown,
            compactTransactions = features.compactTransactionsMode.asEnabledState(),
            showAccountColors = features.showAccountColorsInTransactions.asEnabledState(),
            budgetModalData = budgetModalData,
        )
    }

    override fun onEvent(event: BudgetPageEvent) {
        when (event) {
            is BudgetPageEvent.OnStart -> start(event.screen)
            is BudgetPageEvent.OnPreviousMonth -> stepMonths(-1)
            is BudgetPageEvent.OnNextMonth -> stepMonths(1)
            is BudgetPageEvent.OnSetPeriod -> show(event.period)
            is BudgetPageEvent.OnBreakdown -> split(event.breakdown)
            is BudgetPageEvent.OnEdit -> edit()
            is BudgetPageEvent.OnDismissDialog -> budgetModalData = null
            is BudgetPageEvent.OnSave -> save(event.budget)
            is BudgetPageEvent.OnDelete -> delete(event.budget.id)
        }
    }

    // The page as [opened] shows: what's held stays while it loads when it's this page's.
    private fun start(opened: BudgetPageScreen) {
        if (screen !== opened) {
            editJob?.cancel()
            budgetModalData = null
            if (budget != opened.budget) {
                content = null
                budget = opened.budget
            }
        }
        screen = opened
        load {
            breakdown = lastBreakdown()
        }
    }

    // The split last chosen, by category or by account, here or on Expenses.
    private suspend fun lastBreakdown() =
        if (appPreferences.pieChartByAccount()) Breakdown.Accounts else Breakdown.Categories

    // The budget as it is now and what it spent, after [first]. One that's gone, as with its only category
    // deleted from a page opened from here, has no page.
    private fun load(first: suspend () -> Unit = {}) {
        val opened = screen ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            first()
            val read = budgetRepository.findAll().find { it.id == opened.budget.id } ?: return@launch closeGone(opened)
            val startDay = appPreferences.startDayOfMonth().also(periodState::setStartDayOfMonth)
            val period = budgetsPeriod.toLoad().also(budgetsPeriod::show)
            val loaded = budgetPageUseCase.content(
                budget = read,
                period = period,
                startDayOfMonth = startDay,
                accounts = accountRepository.findAll(),
                categories = categoryRepository.findAll(),
                baseCurrency = currencyRepository.getBaseCurrency(),
            )
            // Written together, nothing awaited in between: a new name or limit comes with its figures.
            budget = read
            content = loaded
        }
    }

    private fun stepMonths(increment: Long) {
        if (budgetsPeriod.step(increment)) load()
    }

    // The period picked: its name at once, its content once it's loaded.
    private fun show(picked: TimePeriod) {
        budgetsPeriod.select(picked)
        load()
    }

    // The split the page opens with next time too, and Expenses.
    private fun split(by: Breakdown) {
        breakdown = by
        viewModelScope.launch {
            val saved = userWrites.run(R.string.msg_change_not_saved) {
                appPreferences.setPieChartByAccount(by == Breakdown.Accounts)
            }
            if (!saved) breakdown = lastBreakdown()
        }
    }

    // The budget's dialog, over the accounts and categories as they are now.
    private fun edit() {
        val edited = budget ?: return
        editJob?.cancel()
        editJob = viewModelScope.launch {
            budgetModalData = BudgetModalData(
                budget = edited,
                baseCurrency = currencyRepository.getBaseCurrency().code,
                categories = categoryRepository.findAll(),
                accounts = accountRepository.findAll().pickable(edited.accounts),
                autoFocusKeyboard = false,
            )
        }
    }

    // What the dialog saves, then the page as it is now; a failure is shown instead.
    private fun save(edited: Budget) {
        viewModelScope.launch {
            if (userWrites.save(R.string.msg_change_not_saved) { budgetRepository.save(edited) }) load()
        }
    }

    // Deleted, the budget has no page: loaded again, it closes, unless the database refused.
    private fun delete(id: BudgetId) {
        viewModelScope.launch {
            if (userWrites.run(R.string.msg_change_not_saved) { deleteWithUndo.budget(id) }) load()
        }
    }

    // Goes back from [page], whose budget is gone, unless it has been left since. Under another one, it
    // goes once it's shown.
    private suspend fun closeGone(page: BudgetPageScreen) {
        if (nav.isOpen(page)) nav.backFrom(page)
    }
}

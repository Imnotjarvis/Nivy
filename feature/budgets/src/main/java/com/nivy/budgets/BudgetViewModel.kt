package com.nivy.budgets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewModelScope
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.budgets.buckets.awaitsIncome
import com.nivy.budgets.buckets.runningMonth
import com.nivy.budgets.buckets.yearMonth
import com.nivy.budgets.model.DisplayBudget
import com.nivy.budgets.range.BudgetRange
import com.nivy.budgets.range.BudgetRangeUseCase
import com.nivy.budgets.range.EarlierSalary
import com.nivy.budgets.range.spentOf
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.split.Carried
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.data.model.pickable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject

@Stable
@HiltViewModel
class BudgetViewModel @Inject constructor(
    private val appPreferences: AppPreferences,
    private val budgetRepository: BudgetRepository,
    private val deleteWithUndo: DeleteWithUndoUseCase,
    private val periodState: PeriodState,
    private val categoryRepository: CategoryRepository,
    private val accountRepository: AccountRepository,
    private val currencyRepository: CurrencyRepository,
    private val transactionRepository: TransactionRepository,
    private val exchangeUseCase: ExchangeUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val userWrites: UserWrites,
    private val monthSplitUseCase: MonthSplitUseCase,
    private val budgetRangeUseCase: BudgetRangeUseCase,
    private val carriedOverUseCase: CarriedOverUseCase,
) : ComposeViewModel<BudgetScreenState, BudgetScreenEvent>() {

    private val baseCurrency = mutableStateOf("")
    private val timeRange = mutableStateOf<FromToTimeRange?>(null)
    private val period = mutableStateOf<TimePeriod?>(null)
    private val contentPeriod = mutableStateOf<TimePeriod?>(null)
    private val budgets = mutableStateOf<ImmutableList<DisplayBudget>>(persistentListOf())
    private val categories = mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private val accounts = mutableStateOf<ImmutableList<Account>>(persistentListOf())
    private val split = mutableStateOf<MonthSplit?>(null)
    private val range = mutableStateOf<BudgetRange?>(null)
    private val setAsideShare = mutableStateOf<Double?>(null)
    private val fixedSalary = mutableDoubleStateOf(0.0)
    private val salaryFromIncome = mutableStateOf(false)
    private val carrySince = mutableStateOf<YearMonth?>(null)
    private val carried = mutableStateOf<Carried?>(null)
    private val firstMonth = mutableStateOf<YearMonth?>(null)
    private val earlierSalary = mutableStateOf<EarlierSalary?>(null)
    private val reorderModalVisible = mutableStateOf(false)
    private val budgetModalData = mutableStateOf<BudgetModalData?>(null)

    // The latest load: a new one cancels it, so a slower load of another month can't land last.
    private var loadJob: Job? = null

    @Composable
    override fun uiState(): BudgetScreenState {
        return BudgetScreenState(
            baseCurrency = baseCurrency.value,
            categories = categories.value,
            accounts = accounts.value,
            budgets = budgets.value,
            split = split.value,
            range = range.value,
            setAsideShare = setAsideShare.value,
            fixedSalary = fixedSalary.doubleValue,
            salaryFromIncome = salaryFromIncome.value,
            carrySince = carrySince.value,
            carried = carried.value,
            firstMonth = firstMonth.value,
            earlierSalary = earlierSalary.value,
            timeRange = timeRange.value,
            period = period.value,
            contentPeriod = contentPeriod.value,
            reorderModalVisible = reorderModalVisible.value,
            budgetModalData = budgetModalData.value
        )
    }

    override fun onEvent(event: BudgetScreenEvent) {
        when (event) {
            is BudgetScreenEvent.OnOpen -> start()

            is BudgetScreenEvent.OnNewBudget -> {
                budgetModalData.value = BudgetModalData(
                    budget = null,
                    baseCurrency = baseCurrency.value,
                    categories = categories.value,
                    accounts = accounts.value.pickable(),
                )
            }

            is BudgetScreenEvent.OnCreateBudget -> {
                createBudget(event.name, event.amount, event.categories, event.accounts)
            }

            is BudgetScreenEvent.OnEditBudget -> {
                editBudget(event.budget)
            }

            is BudgetScreenEvent.OnDeleteBudget -> {
                deleteBudget(event.budget)
            }

            is BudgetScreenEvent.OnReorder -> {
                reorder(event.newOrder)
            }

            is BudgetScreenEvent.OnReorderModalVisible -> {
                reorderModalVisible.value = event.visible
            }

            is BudgetScreenEvent.OnBudgetModalData -> {
                budgetModalData.value = event.budgetModalData
            }

            is BudgetScreenEvent.OnPreviousMonth -> selectMonth(increment = -1)

            is BudgetScreenEvent.OnNextMonth -> selectMonth(increment = 1)

            is BudgetScreenEvent.OnThisMonth -> selectThisMonth()

            is BudgetScreenEvent.OnSetPeriod -> show(event.period)

            is BudgetScreenEvent.OnSaveBuckets -> saveBuckets(event)
        }
    }

    private fun start() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            categories.value = categoryRepository.findAll().toImmutableList()
            accounts.value = accountRepository.findAll().toImmutableList()
            val baseCurrency = currencyRepository.getBaseCurrency()
            val startDateOfMonth = appPreferences.startDayOfMonth().also(periodState::setStartDayOfMonth)
            // The month the user navigated to; the current one until they do.
            val selectedPeriod = period.value ?: TimePeriod.currentMonth(
                startDayOfMonth = startDateOfMonth,
                timeProvider = timeProvider,
            )
            val budgets = budgetRepository.findAll()
            val since = appPreferences.carrySince()
            // A month has its split; any other period, a range, the last N, all time, its months'.
            val content = if (selectedPeriod.month != null) {
                monthContent(selectedPeriod, startDateOfMonth, budgets, baseCurrency, since)
            } else {
                rangeContent(selectedPeriod, startDateOfMonth, budgets, baseCurrency)
            }
            val first = budgetRangeUseCase.firstMonth(startDateOfMonth)
            val share = appPreferences.setAsideShare()
            val salary = appPreferences.salary()
            val fromIncome = appPreferences.salaryFromIncome()
            // Written together, nothing awaited in between: the tab shows what's loaded so far, and
            // budgets shown before their buckets would drop under them a moment later.
            this@BudgetViewModel.budgets.value = content.budgets
            split.value = content.split
            range.value = content.range
            setAsideShare.value = share
            fixedSalary.doubleValue = salary
            salaryFromIncome.value = fromIncome
            carrySince.value = since
            carried.value = content.carried
            firstMonth.value = first
            earlierSalary.value = content.earlierSalary
            this@BudgetViewModel.baseCurrency.value = baseCurrency.code
            this@BudgetViewModel.timeRange.value = content.timeRange
            period.value = selectedPeriod
            // Written last: the tab shows the period's content once all of it is there.
            contentPeriod.value = selectedPeriod
        }
    }

    // A month's budgets and its buckets, from what the tab reads of it, on the running month what the
    // months from [since] didn't spend, and while it waits for its income, the salary it's planned from.
    private suspend fun monthContent(
        month: TimePeriod,
        startDayOfMonth: Int,
        budgets: List<Budget>,
        baseCurrency: AssetCode,
        since: YearMonth?,
    ): Content {
        val timeRange = month.toRange(startDateOfMonth = startDayOfMonth, timeConverter, timeProvider)
        val range = timeRange.toCloseTimeRange()
        val transactions = transactionRepository.findAllBetween(range.from, range.to)
        val rates = BaseCurrencyRates(exchangeUseCase, baseCurrency)
        val shown = budgets.map {
            DisplayBudget(budget = it, spentAmount = rates.spentOf(it, transactions))
        }.toImmutableList()
        val monthSplit = monthSplitUseCase.split(
            range = range,
            paid = transactions,
            accounts = accounts.value,
            categories = categories.value,
            baseCurrency = baseCurrency.code,
        )
        return Content(
            budgets = shown,
            split = monthSplit,
            range = null,
            timeRange = timeRange,
            carried = carriedInto(month, startDayOfMonth, baseCurrency, since),
            earlierSalary = earlierSalaryFor(month, monthSplit, startDayOfMonth, baseCurrency),
        )
    }

    // What the months from [since] up to [month] didn't spend, when [month] is the running one and
    // carries over from a month before it: null otherwise, as nothing of it shows then.
    private suspend fun carriedInto(
        month: TimePeriod,
        startDayOfMonth: Int,
        baseCurrency: AssetCode,
        since: YearMonth?,
    ): Carried? {
        val running = month.yearMonth()?.takeIf { it == runningMonth(startDayOfMonth, timeProvider) }
        if (running == null || since == null || since >= running) return null
        return carriedOverUseCase.carried(
            since = since,
            until = running,
            startDayOfMonth = startDayOfMonth,
            accounts = accounts.value,
            categories = categories.value,
            baseCurrency = baseCurrency.code,
        )
    }

    // While [month] waits for its income, as [split] says, the salary being each month's income: the
    // most recent month before it whose income came in. Null otherwise: a month with its salary, or
    // one over without any, shows its own split.
    private suspend fun earlierSalaryFor(
        month: TimePeriod,
        split: MonthSplit,
        startDayOfMonth: Int,
        baseCurrency: AssetCode,
    ): EarlierSalary? {
        val waiting = month.yearMonth()?.takeIf { awaitsIncome(split) } ?: return null
        return budgetRangeUseCase.earlierSalary(
            month = waiting,
            startDayOfMonth = startDayOfMonth,
            accounts = accounts.value,
            categories = categories.value,
            baseCurrency = baseCurrency.code,
        )
    }

    // Another period's months, and its budgets with what they spent over all of it, as the reorder
    // dialog lists them.
    private suspend fun rangeContent(
        period: TimePeriod,
        startDayOfMonth: Int,
        budgets: List<Budget>,
        baseCurrency: AssetCode,
    ): Content {
        val budgetRange = budgetRangeUseCase.range(
            period = period,
            startDayOfMonth = startDayOfMonth,
            accounts = accounts.value,
            categories = categories.value,
            budgets = budgets,
            baseCurrency = baseCurrency.code,
        )
        return Content(
            budgets = budgetRange.budgets.map { DisplayBudget(it.budget, it.spent.sum()) }.toImmutableList(),
            split = null,
            range = budgetRange,
            timeRange = budgetRangeUseCase.bounded(period, startDayOfMonth),
        )
    }

    // What a period loads: shown all at once.
    private class Content(
        val budgets: ImmutableList<DisplayBudget>,
        val split: MonthSplit?,
        val range: BudgetRange?,
        val timeRange: FromToTimeRange,
        val carried: Carried? = null,
        val earlierSalary: EarlierSalary? = null,
    )

    private fun selectMonth(increment: Long) {
        val month = period.value?.month ?: return
        val year = period.value?.year ?: timeProvider.localDateNow().year
        show(month.incrementMonthPeriod(increment, year))
    }

    // The current month again, as Budgets shows until the user goes to another.
    private fun selectThisMonth() {
        show(TimePeriod.currentMonth(startDayOfMonth = periodState.startDayOfMonth, timeProvider = timeProvider))
    }

    // The period picked: its label and dates at once, its content once it's loaded.
    private fun show(picked: TimePeriod) {
        // Another month's content is on its way: until all of it is, what the state holds isn't whole.
        // Written before the month, as its dates are: a state with the new month is never said whole
        // or under the old month's dates.
        if (picked != contentPeriod.value) contentPeriod.value = null
        timeRange.value = picked.toRange(startDateOfMonth = periodState.startDayOfMonth, timeConverter, timeProvider)
        period.value = picked
        start()
    }

    // Set as a share, what's set aside is that part of the salary.
    private fun saveBuckets(event: BudgetScreenEvent.OnSaveBuckets) = save {
        val setAside = event.share?.let { it * event.salary } ?: event.setAside
        appPreferences.setBuckets(
            salary = event.salary,
            setAside = setAside,
            share = event.share,
            fromIncome = event.fromIncome,
            carrySince = event.carrySince,
        )
    }

    private fun createBudget(
        name: NotBlankTrimmedString,
        amount: PositiveDouble,
        categories: List<CategoryId>,
        accounts: List<AccountId>,
    ) = save {
        budgetRepository.save(
            Budget(
                id = BudgetId(UUID.randomUUID()),
                name = name,
                amount = amount,
                categories = categories,
                accounts = accounts,
                orderNum = budgetRepository.findMaxOrderNum() + 1,
            )
        )
    }

    private fun editBudget(budget: Budget) = save { budgetRepository.save(budget) }

    private fun deleteBudget(budget: Budget) = change { deleteWithUndo.budget(budget) }

    private fun reorder(newOrder: List<DisplayBudget>) = change {
        budgetRepository.saveMany(
            newOrder.mapIndexed { index, item ->
                item.budget.copy(orderNum = index.toDouble())
            }
        )
    }

    // What a dialog's button saves, then the budgets as they are now; a failure is shown instead.
    private fun save(write: suspend () -> Unit) {
        viewModelScope.launch {
            if (userWrites.save(R.string.msg_change_not_saved, write = write)) start()
        }
    }

    // As [save], for what's deleted or reordered.
    private fun change(write: suspend () -> Unit) {
        viewModelScope.launch {
            if (userWrites.run(R.string.msg_change_not_saved, write)) start()
        }
    }
}

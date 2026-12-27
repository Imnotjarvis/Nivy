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
import com.nivy.data.model.Transaction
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
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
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
    private val budgetsPeriod: BudgetsPeriod,
) : ComposeViewModel<BudgetScreenState, BudgetScreenEvent>() {

    private val baseCurrency = mutableStateOf("")
    private val content = mutableStateOf<Content?>(null)
    private val categories = mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private val accounts = mutableStateOf<ImmutableList<Account>>(persistentListOf())
    private val setAsideShare = mutableStateOf<Double?>(null)
    private val fixedSalary = mutableDoubleStateOf(0.0)
    private val salaryFromIncome = mutableStateOf(false)
    private val carrySince = mutableStateOf<YearMonth?>(null)
    private val firstMonth = mutableStateOf<YearMonth?>(null)
    private val reorderModalVisible = mutableStateOf(false)
    private val budgetModalData = mutableStateOf<BudgetModalData?>(null)

    // The latest load: a new one cancels it, so a slower load of another month can't land last.
    private var loadJob: Job? = null

    @Composable
    override fun uiState(): BudgetScreenState {
        val period = budgetsPeriod.selected
        // Another period picked, here or on a budget's page, what was loaded isn't its content: until
        // that is, the state holds none, so that no period's name is ever over another's.
        val content = content.value?.takeIf { it.period == period }
        return BudgetScreenState(
            baseCurrency = baseCurrency.value,
            categories = categories.value,
            accounts = accounts.value,
            budgets = content?.budgets ?: persistentListOf(),
            split = content?.split,
            range = content?.range,
            setUpSplit = content?.setUpSplit,
            setAsideShare = setAsideShare.value,
            fixedSalary = fixedSalary.doubleValue,
            salaryFromIncome = salaryFromIncome.value,
            carrySince = carrySince.value,
            carried = content?.carried,
            firstMonth = firstMonth.value,
            earlierSalary = content?.earlierSalary,
            period = period,
            contentPeriod = content?.period,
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

            is BudgetScreenEvent.OnPreviousMonth -> stepMonths(-1)

            is BudgetScreenEvent.OnNextMonth -> stepMonths(1)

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
            // The period picked here or on a budget's page; the current month until one is.
            val selectedPeriod = budgetsPeriod.toLoad()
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
            // Written together, nothing awaited in between, and the content last: the tab shows it once
            // all of what it's drawn with is there.
            setAsideShare.value = share
            fixedSalary.doubleValue = salary
            salaryFromIncome.value = fromIncome
            carrySince.value = since
            firstMonth.value = first
            this@BudgetViewModel.baseCurrency.value = baseCurrency.code
            // Names the month Budgets opens on, or moves on to; one picked while a load ran stays.
            budgetsPeriod.show(selectedPeriod)
            this@BudgetViewModel.content.value = content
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
        val range = month.toRange(startDayOfMonth, timeConverter, timeProvider).toCloseTimeRange()
        val transactions = transactionRepository.findAllBetween(range.from, range.to)
        val rates = BaseCurrencyRates(exchangeUseCase, baseCurrency)
        val shown = budgets.map {
            DisplayBudget(budget = it, spentAmount = rates.spentOf(it, transactions))
        }.toImmutableList()
        val monthSplit = splitOf(range, transactions, baseCurrency)
        return Content(
            period = month,
            budgets = shown,
            split = monthSplit,
            carried = carriedInto(month, startDayOfMonth, baseCurrency, since),
            earlierSalary = earlierSalaryFor(month, monthSplit, startDayOfMonth, baseCurrency),
        )
    }

    // How the salary of the month of [range], with [paid] in it, splits into buckets.
    private suspend fun splitOf(range: ClosedTimeRange, paid: List<Transaction>, baseCurrency: AssetCode): MonthSplit =
        monthSplitUseCase.split(
            range = range,
            paid = paid,
            accounts = accounts.value,
            categories = categories.value,
            baseCurrency = baseCurrency.code,
        )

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
    // dialog lists them. Without a salary it has the way to set up the buckets, from the running month.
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
            period = period,
            budgets = budgetRange.budgets.map { DisplayBudget(it.budget, it.spent.sum()) }.toImmutableList(),
            range = budgetRange,
            setUpSplit = if (budgetRange.hasSalary(appPreferences.salaryFromIncome())) {
                null
            } else {
                runningSplit(startDayOfMonth, baseCurrency)
            },
        )
    }

    private suspend fun runningSplit(startDayOfMonth: Int, baseCurrency: AssetCode): MonthSplit {
        val range = budgetsPeriod.thisMonth.toRange(startDayOfMonth, timeConverter, timeProvider).toCloseTimeRange()
        return splitOf(range, transactionRepository.findAllBetween(range.from, range.to), baseCurrency)
    }

    // What a [period] loads: shown all at once.
    private class Content(
        val period: TimePeriod,
        val budgets: ImmutableList<DisplayBudget>,
        val split: MonthSplit? = null,
        val range: BudgetRange? = null,
        val setUpSplit: MonthSplit? = null,
        val carried: Carried? = null,
        val earlierSalary: EarlierSalary? = null,
    )

    private fun stepMonths(increment: Long) {
        if (budgetsPeriod.step(increment)) start()
    }

    // The current month again, as Budgets shows until the user goes to another.
    private fun selectThisMonth() {
        show(budgetsPeriod.thisMonth)
    }

    // The period picked: its name at once, its content once it's loaded.
    private fun show(picked: TimePeriod) {
        budgetsPeriod.select(picked)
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

    private fun deleteBudget(budget: Budget) = change { deleteWithUndo.budget(budget.id) }

    // Only their order, on the budgets as they are now: one changed or deleted on its page since the
    // dialog's were read isn't put back as it was.
    private fun reorder(newOrder: List<DisplayBudget>) = change {
        val now = budgetRepository.findAll().associateBy { it.id }
        budgetRepository.saveMany(
            newOrder.mapNotNull { now[it.budget.id] }
                .mapIndexed { index, budget -> budget.copy(orderNum = index.toDouble()) }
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

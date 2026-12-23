package com.nivy.planned.list

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.base.model.TransactionType
import com.nivy.base.time.TimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.domain.usecase.planned.PlanDates
import com.nivy.domain.usecase.planned.PlannedPaymentAmountsUseCase
import com.nivy.domain.usecase.planned.PlannedPaymentDatesUseCase
import com.nivy.ui.ComposeViewModel
import com.nivy.data.model.Category
import com.nivy.data.repository.CategoryRepository
import com.nivy.ui.LocalOutsideChanges
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import javax.inject.Inject

@Stable
@HiltViewModel
class PlannedPaymentsViewModel @Inject constructor(
    private val currencyRepository: CurrencyRepository,
    private val plannedPaymentRuleRepository: PlannedPaymentRuleRepository,
    private val plannedPaymentAmountsUseCase: PlannedPaymentAmountsUseCase,
    private val plannedPaymentDatesUseCase: PlannedPaymentDatesUseCase,
    private val categoriesRepository: CategoryRepository,
    private val accountRepository: AccountRepository,
    private val timeConverter: TimeConverter,
) : ComposeViewModel<PlannedPaymentsScreenState, PlannedPaymentsScreenEvent>() {

    private var currency by mutableStateOf("")
    private var categories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private var accounts by mutableStateOf<ImmutableList<Account>>(persistentListOf())
    private var oneTimePlannedPayment by
        mutableStateOf<ImmutableList<ListedPlan>>(persistentListOf())
    private var recurringPlannedPayment by
        mutableStateOf<ImmutableList<ListedPlan>>(persistentListOf())
    private var oneTimeIncome by mutableDoubleStateOf(0.0)
    private var oneTimeExpenses by mutableDoubleStateOf(0.0)
    private var recurringIncome by mutableDoubleStateOf(0.0)
    private var recurringExpenses by mutableDoubleStateOf(0.0)
    private var isOneTimePaymentsExpanded by mutableStateOf(true)
    private var isRecurringPaymentsExpanded by mutableStateOf(true)

    @Composable
    override fun uiState(): PlannedPaymentsScreenState {
        LaunchedEffect(LocalOutsideChanges.current) {
            start()
        }

        return PlannedPaymentsScreenState(
            currency = currency,
            categories = categories,
            accounts = accounts,
            oneTimeIncome = oneTimeIncome,
            oneTimeExpenses = oneTimeExpenses,
            recurringExpenses = recurringExpenses,
            recurringIncome = recurringIncome,
            recurringPlannedPayment = recurringPlannedPayment,
            oneTimePlannedPayment = oneTimePlannedPayment,
            isOneTimePaymentsExpanded = isOneTimePaymentsExpanded,
            isRecurringPaymentsExpanded = isRecurringPaymentsExpanded
        )
    }

    override fun onEvent(event: PlannedPaymentsScreenEvent) {
        when (event) {
            is PlannedPaymentsScreenEvent.OnOneTimePaymentsExpanded -> {
                isOneTimePaymentsExpanded = event.isExpanded
            }
            is PlannedPaymentsScreenEvent.OnRecurringPaymentsExpanded -> {
                isRecurringPaymentsExpanded = event.isExpanded
            }
        }
    }

    private fun start() {
        viewModelScope.launch {
            val baseCurrency = currencyRepository.getBaseCurrency()
            currency = baseCurrency.code

            categories = categoriesRepository.findAll().toImmutableList()
            accounts = accountRepository.findAll().toImmutableList()

            val oneTime = plannedPaymentRuleRepository.findAllByOneTime(oneTime = true)
            val recurring = plannedPaymentRuleRepository.findAllByOneTime(oneTime = false)
            val dates = plannedPaymentDatesUseCase.dates(oneTime + recurring)

            oneTimePlannedPayment = oneTime.soonestFirst(dates)
            oneTimeIncome = plannedPaymentAmountsUseCase.total(
                rules = oneTime.filter { it.type == TransactionType.INCOME },
                currency = baseCurrency,
            )
            oneTimeExpenses = plannedPaymentAmountsUseCase.total(
                rules = oneTime.filter { it.type == TransactionType.EXPENSE },
                currency = baseCurrency,
            )

            recurringPlannedPayment = recurring.soonestFirst(dates)
            recurringIncome = plannedPaymentAmountsUseCase.monthlyTotal(
                rules = recurring.filter { it.type == TransactionType.INCOME },
                currency = baseCurrency,
            )
            recurringExpenses = plannedPaymentAmountsUseCase.monthlyTotal(
                rules = recurring.filter { it.type == TransactionType.EXPENSE },
                currency = baseCurrency,
            )
        }
    }

    // By the day of the first payment still to pay, so one overdue comes before any to come. Those on
    // the same day stay in the repository's order, the largest amount first, and a plan with nothing
    // left to pay comes last.
    private fun List<PlannedPaymentRule>.soonestFirst(
        dates: Map<PlannedPaymentRuleId, PlanDates>,
    ): ImmutableList<ListedPlan> = map { ListedPlan(rule = it, dates = dates[it.id] ?: PlanDates()) }
        .sortedWith(compareBy(nullsLast()) { plan -> with(timeConverter) { plan.dates.first?.toLocalDate() } })
        .toImmutableList()
}

package com.nivy.categories

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.viewModelScope
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Transaction
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.category.CategoryIncomeExpenseUseCase
import com.nivy.domain.usecase.transaction.TransactionsInRangeUseCase
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.LocalOutsideChanges
import com.nivy.ui.R
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.data.SortOrder
import com.nivy.wallet.domain.logic.CategoryCreator
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import com.nivy.wallet.ui.theme.modal.edit.CategoryModalData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@Stable
@HiltViewModel
class CategoriesViewModel @Inject constructor(
    private val categoryCreator: CategoryCreator,
    private val categoryRepository: CategoryRepository,
    private val periodState: PeriodState,
    private val appPreferences: AppPreferences,
    private val currencyRepository: CurrencyRepository,
    private val accountRepository: AccountRepository,
    private val transactionsInRangeUseCase: TransactionsInRangeUseCase,
    private val categoryIncomeExpenseUseCase: CategoryIncomeExpenseUseCase,
    private val features: Features,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
    private val userWrites: UserWrites,
) : ComposeViewModel<CategoriesScreenState, CategoriesScreenEvent>() {

    private val baseCurrency = mutableStateOf("")
    private val categories =
        mutableStateOf<ImmutableList<CategoryData>>(persistentListOf<CategoryData>())
    private val searchQuery = mutableStateOf("")
    private val reorderModalVisible = mutableStateOf(false)
    private val categoryModalData = mutableStateOf<CategoryModalData?>(null)
    private val sortModalVisible = mutableStateOf(false)
    private val sortOrder = mutableStateOf(SortOrder.DEFAULT)

    @Composable
    override fun uiState(): CategoriesScreenState {
        LaunchedEffect(LocalOutsideChanges.current) {
            start()
        }

        return CategoriesScreenState(
            baseCurrency = baseCurrency.value,
            categories = getCategories(),
            allCategories = categories.value,
            reorderModalVisible = reorderModalVisible.value,
            categoryModalData = categoryModalData.value,
            sortOrder = sortOrder.value,
            sortModalVisible = sortModalVisible.value,
            compactCategoriesModeEnabled = getCompactCategoriesMode(),
            showCategorySearchBar = getShowCategorySearchBar()
        )
    }

    @Composable
    private fun getCompactCategoriesMode(): Boolean {
        return features.compactCategoriesMode.asEnabledState()
    }

    @Composable
    private fun getShowCategorySearchBar(): Boolean {
        return features.showCategorySearchBar.asEnabledState()
    }

    @Composable
    private fun getCategories(): ImmutableList<CategoryData> {
        val allCats = categories.value
        return remember(allCats, searchQuery.value) {
            allCats.matching(searchQuery.value).toImmutableList()
        }
    }

    private var allAccounts = emptyList<Account>()
    private var transactions = emptyList<Transaction>()

    private fun start() {
        // The search field starts empty, so the list does too.
        searchQuery.value = ""
        viewModelScope.launch(dispatchers.io) {
            initialise()
            loadCategories()
        }
    }

    private suspend fun initialise() {
        withContext(dispatchers.io) {
            val range = TimePeriod.currentMonth(
                startDayOfMonth = periodState.startDayOfMonth,
                timeProvider = timeProvider,
            ).toRange(
                periodState.startDayOfMonth,
                timeConverter,
                timeProvider
            ) // this must be monthly

            allAccounts = accountRepository.findAll()
            baseCurrency.value = currencyRepository.getBaseCurrency().code

            transactions = transactionsInRangeUseCase.transactions(
                range = range.toCloseTimeRange(),
                accountIdFilterSet = allAccounts.map { it.id.value }.toHashSet()
            )

            val sortOrder = SortOrder.from(
                appPreferences.categorySortOrder(default = SortOrder.DEFAULT.orderNum)
            )

            this@CategoriesViewModel.sortOrder.value = sortOrder
        }
    }

    private suspend fun loadCategories() {
        withContext(dispatchers.io) {
            val categories = categoryRepository.findAll().mapAsync(this) {
                val catIncomeExpense = categoryIncomeExpenseUseCase.incomeExpense(
                    transactions = transactions,
                    accountFilterList = allAccounts,
                    category = it,
                    baseCurrency = baseCurrency.value
                )

                CategoryData(
                    category = it,
                    monthlyBalance = (catIncomeExpense.income - catIncomeExpense.expense).toDouble(),
                    monthlyIncome = catIncomeExpense.income.toDouble(),
                    monthlyExpenses = catIncomeExpense.expense.toDouble()
                )
            }

            val sortedList = categories.inOrder(sortOrder.value).toImmutableList()
            this@CategoriesViewModel.categories.value = sortedList
        }
    }

    private fun updateSearchQuery(queryString: String) {
        searchQuery.value = queryString
    }

    private suspend fun reorder(
        newOrder: List<CategoryData>,
        sortOrder: SortOrder = SortOrder.DEFAULT
    ) {
        val sortedList = newOrder.inOrder(sortOrder).toImmutableList()

        if (sortOrder == SortOrder.DEFAULT) {
            val saved = userWrites.run(R.string.msg_change_not_saved) {
                withContext(dispatchers.io) {
                    sortedList.forEachIndexed { index, categoryData ->
                        categoryRepository.save(categoryData.category.copy(orderNum = index.toDouble()))
                    }
                }
            }
            if (!saved) return
        }

        appPreferences.setCategorySortOrder(sortOrder.orderNum)

        this.categories.value = sortedList
        this.sortOrder.value = sortOrder
    }

    private suspend fun createCategory(data: CreateCategoryData) {
        categoryCreator.createCategory(data) {
            loadCategories()
        }
    }

    override fun onEvent(event: CategoriesScreenEvent) {
        viewModelScope.launch(dispatchers.default) {
            when (event) {
                is CategoriesScreenEvent.OnReorder -> reorder(event.newOrder, event.sortOrder)
                is CategoriesScreenEvent.OnCreateCategory -> createCategory(event.createCategoryData)
                is CategoriesScreenEvent.OnReorderModalVisible -> {
                    reorderModalVisible.value = event.visible
                }

                is CategoriesScreenEvent.OnSortOrderModalVisible -> {
                    sortModalVisible.value = event.visible
                }

                is CategoriesScreenEvent.OnCategoryModalVisible -> {
                    categoryModalData.value = event.categoryModalData
                }

                is CategoriesScreenEvent.OnSearchQueryUpdate -> updateSearchQuery(event.queryString)
            }
        }
    }
}

private suspend inline fun <T, R> Iterable<T>.mapAsync(
    scope: CoroutineScope,
    crossinline transform: suspend (T) -> R
): List<R> {
    return this.map {
        scope.async {
            transform(it)
        }
    }.awaitAll()
}

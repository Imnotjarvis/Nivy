package com.nivy.transactions.figure

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.spending.FigureTransactionsUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.ui.ComposeViewModel
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.domain.pure.spending.Figure
import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.transaction.amountKind
import com.nivy.wallet.utils.AmountKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class FigureState(
    // Once read.
    val content: FigureContent?,
    val showAccountColors: Boolean,
    val compactTransactions: Boolean,
)

/** What a figure is made of, amounts in the base currency. */
@Immutable
data class FigureContent(
    val baseData: AppBaseData,
    val total: Double,
    val count: Int,
    val biggest: Flow?,
    // What its amount is, to hide it by: a balance's adjustment, or a loan, says more than its type.
    val biggestKind: AmountKind,
    // Counted by the figure, and still due.
    val planned: ImmutableList<Flow>,
    // Those paid, by day.
    val history: ImmutableList<TransactionHistoryItem>,
)

sealed interface FigureEvent {
    data class Load(val figure: Figure) : FigureEvent
}

/** The transactions behind a figure, read each time the page shows: back from one, it may have changed. */
@Stable
@HiltViewModel
class FigureViewModel @Inject constructor(
    private val figureTransactionsUseCase: FigureTransactionsUseCase,
    private val transactionsWithDateDividersUseCase: TransactionsWithDateDividersUseCase,
    private val currencyRepository: CurrencyRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val features: Features,
) : ComposeViewModel<FigureState, FigureEvent>() {
    private var content by mutableStateOf<FigureContent?>(null)

    @Composable
    override fun uiState() = FigureState(
        content = content,
        showAccountColors = features.showAccountColorsInTransactions.asEnabledState(),
        compactTransactions = features.compactTransactionsMode.asEnabledState(),
    )

    override fun onEvent(event: FigureEvent) {
        when (event) {
            is FigureEvent.Load -> load(event.figure)
        }
    }

    private fun load(figure: Figure) {
        viewModelScope.launch {
            val currency = currencyRepository.getBaseCurrency()
            val found = figureTransactionsUseCase.transactions(figure, currency)
            content = FigureContent(
                baseData = AppBaseData(
                    baseCurrency = currency.code,
                    accounts = accountRepository.findAll().toImmutableList(),
                    categories = categoryRepository.findAll().toImmutableList(),
                ),
                total = found.total,
                count = found.count,
                biggest = found.biggest,
                // One still planned is a bill.
                biggestKind = found.paid.find { it.id == found.biggest?.id }?.amountKind ?: AmountKind.Spending,
                planned = found.planned.toImmutableList(),
                history = transactionsWithDateDividersUseCase
                    .withDateDividers(baseCurrency = currency.code, transactions = found.paid)
                    .toImmutableList(),
            )
        }
    }
}

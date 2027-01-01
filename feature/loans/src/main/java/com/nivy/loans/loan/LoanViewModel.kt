package com.nivy.loans.loan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Loan
import com.nivy.data.model.pickable
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.domain.usecase.loan.OpenLoans
import com.nivy.domain.usecase.loan.openLoans
import com.nivy.loans.LoanModalData
import com.nivy.loans.loan.data.DisplayLoan
import com.nivy.ui.LocalOutsideChanges
import com.nivy.wallet.domain.pure.loan.progress
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.pure.account.startingAccount
import com.nivy.wallet.utils.getDefaultFIATCurrency
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

@Stable
@HiltViewModel
class LoanViewModel @Inject constructor(
    private val loanRepository: LoanRepository,
    private val currencyRepository: CurrencyRepository,
    private val appPreferences: AppPreferences,
    private val accountCreator: AccountCreator,
    private val loanTransactionsUseCase: LoanTransactionsUseCase,
    private val exchangeUseCase: ExchangeUseCase,
    private val accountRepository: AccountRepository,
    private val dispatchers: DispatchersProvider,
    private val userWrites: UserWrites,
) : ComposeViewModel<LoanScreenState, LoanScreenEvent>() {

    private var baseCurrencyCode by mutableStateOf(getDefaultFIATCurrency().currencyCode)
    private var completedLoans by mutableStateOf<ImmutableList<DisplayLoan>>(persistentListOf())
    private var pendingLoans by mutableStateOf<ImmutableList<DisplayLoan>>(persistentListOf())
    private var accounts by mutableStateOf<ImmutableList<Account>>(persistentListOf())
    private var selectedAccount by mutableStateOf<Account?>(null)
    private var loanModalData by mutableStateOf<LoanModalData?>(null)
    private var reorderModalVisible by mutableStateOf(false)

    /** Contains all loans including both paidOff and pending*/
    private var allLoans: ImmutableList<DisplayLoan> = persistentListOf()
    private var defaultCurrencyCode = ""
    private var totals = OpenLoans()
    private var saving: Job? = null

    @Composable
    override fun uiState(): LoanScreenState {
        LaunchedEffect(LocalOutsideChanges.current) {
            start()
        }

        return LoanScreenState(
            baseCurrency = defaultCurrencyCode,
            accounts = accounts,
            loanModalData = loanModalData,
            reorderModalVisible = reorderModalVisible,
            totalOwe = totals.owe,
            totalOwed = totals.owed,
            oweCount = totals.oweCount,
            owedCount = totals.owedCount,
            completedLoans = completedLoans,
            pendingLoans = pendingLoans
        )
    }

    override fun onEvent(event: LoanScreenEvent) {
        when (event) {
            is LoanScreenEvent.OnLoanCreate -> {
                createLoan(event.loan, event.createLoanTransaction)
            }

            is LoanScreenEvent.OnAddLoan -> {
                // A new loan starts at its amount, as a new payment does: the pad opens, not the
                // keyboard.
                loanModalData = LoanModalData(
                    loan = null,
                    baseCurrency = baseCurrencyCode,
                    selectedAccount = selectedAccount,
                    autoOpenAmountModal = true,
                )
            }

            is LoanScreenEvent.OnLoanModalDismiss -> {
                loanModalData = null
            }

            is LoanScreenEvent.OnReOrderModalShow -> {
                reorderModalVisible = event.show
            }

            is LoanScreenEvent.OnReordered -> {
                reorder(event.reorderedList)
            }

            is LoanScreenEvent.OnCreateAccount -> {
                createAccount(event.accountData)
            }
        }
    }

    private fun start() {
        viewModelScope.launch(dispatchers.default) {
            defaultCurrencyCode = withContext(dispatchers.io) {
                currencyRepository.getBaseCurrency().code
            }.also {
                baseCurrencyCode = it
            }

            initialiseAccounts()

            withContext(dispatchers.io) {
                // Every account, archived ones too: the picker's list leaves those out.
                val allAccounts = accountRepository.findAll()
                val loans = loanRepository.findAll()
                    .map { it to it.progress(loanRepository.findRecordsByLoanId(it.id)) }
                allLoans = loans.map { (loan, progress) ->
                    DisplayLoan(
                        loan = loan,
                        loanTotalAmount = progress.total,
                        amountPaid = progress.paid,
                        currencyCode = findCurrencyCode(allAccounts, loan.account?.value),
                        percentPaid = progress.percentPaid,
                        paidOff = progress.paidOff,
                    )
                }.toImmutableList()
                totals = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(defaultCurrencyCode))
                    .openLoans(loans, allAccounts)
            }
            loadPendingLoans()
            loadCompletedLoans()
        }
    }

    private suspend fun initialiseAccounts() {
        val accountsList = accountRepository.findAll().pickable().toImmutableList()
        accounts = accountsList
        selectedAccount = defaultAccountId(accountsList)
        selectedAccount?.let {
            baseCurrencyCode = it.asset.code
        }
    }

    // The dialog closes once its loan is saved: not written, it stays open as typed. A second tap on Add,
    // while the first one's loan is written or as the dialog closes, does nothing.
    private fun createLoan(loan: Loan, createTransaction: Boolean) {
        val dialog = loanModalData?.id
        if (dialog == null || saving?.isActive == true) return
        saving = viewModelScope.launch {
            val saved = userWrites.save(R.string.msg_change_not_saved) {
                // A new loan has no records to convert.
                loanTransactionsUseCase.saveLoan(
                    loan.copy(orderNum = loanRepository.findMaxOrderNum() + 1),
                    oldAccount = loan.account,
                    createTransaction = createTransaction,
                )
            }
            if (!saved) return@launch
            // Closed meanwhile, with another open since, it's not that one that closes.
            if (loanModalData?.id == dialog) loanModalData = null
            start()
        }
    }

    private fun reorder(newOrder: List<DisplayLoan>) {
        viewModelScope.launch {
            val saved = userWrites.run(R.string.msg_change_not_saved) {
                loanRepository.saveMany(
                    newOrder.mapIndexed { index, item -> item.loan.copy(orderNum = index.toDouble()) }
                )
            }
            if (saved) start()
        }
    }

    private fun loadCompletedLoans() {
        completedLoans = allLoans.filter { loan -> loan.paidOff }.toImmutableList()
    }

    private fun loadPendingLoans() {
        pendingLoans = allLoans.filterNot { loan -> loan.paidOff }.toImmutableList()
    }

    private fun createAccount(data: CreateAccountData) {
        viewModelScope.launch {
            accountCreator.createAccount(data) {
                accounts = accountRepository.findAll().pickable().toImmutableList()
            }
        }
    }

    private suspend fun defaultAccountId(
        accounts: List<Account>,
    ): Account? = accounts.startingAccount(appPreferences.lastSelectedAccountId()?.let(UUID::fromString))

    private fun findCurrencyCode(accounts: List<Account>, accountId: UUID?): String {
        return accountId?.let {
            accounts.find { account -> account.id.value == it }?.asset?.code
        } ?: defaultCurrencyCode
    }
}

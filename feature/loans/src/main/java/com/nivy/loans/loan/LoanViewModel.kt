package com.nivy.loans.loan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.viewModelScope
import arrow.core.raise.either
import com.nivy.base.model.LoanType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.pickable
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.loans.LoanModalData
import com.nivy.loans.loan.data.DisplayLoan
import com.nivy.loans.model.CreateLoanData
import com.nivy.ui.LocalOutsideChanges
import com.nivy.wallet.domain.pure.loan.progress
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import com.nivy.ui.time.impl.DateTimePicker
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
import java.time.Instant
import java.time.LocalDateTime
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
    private val timeConverter: TimeConverter,
    private val timeProvider: TimeProvider,
    private val dateTimePicker: DateTimePicker,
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
    private var dateTime by mutableStateOf<Instant>(timeProvider.utcNow())

    /** Contains all loans including both paidOff and pending*/
    private var allLoans: ImmutableList<DisplayLoan> = persistentListOf()
    private var defaultCurrencyCode = ""
    private var totals = OpenTotals()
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
            dateTime = dateTime,
            completedLoans = completedLoans,
            pendingLoans = pendingLoans
        )
    }

    override fun onEvent(event: LoanScreenEvent) {
        when (event) {
            is LoanScreenEvent.OnLoanCreate -> {
                createLoan(event.createLoanData)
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
                closeDialog()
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

            is LoanScreenEvent.OnChangeDate -> {
                handleChangeDate()
            }

            is LoanScreenEvent.OnChangeTime -> {
                handleChangeTime()
            }
        }
    }

    private fun start() {
        viewModelScope.launch(dispatchers.default) {
            // The date picked in a dialog that's open stays.
            if (loanModalData == null) dateTime = timeProvider.utcNow()

            defaultCurrencyCode = withContext(dispatchers.io) {
                currencyRepository.getBaseCurrency().code
            }.also {
                baseCurrencyCode = it
            }

            initialiseAccounts()

            var counted = OpenTotals()
            allLoans = withContext(dispatchers.io) {
                // Every account, archived ones too: the picker's list leaves those out.
                val allAccounts = accountRepository.findAll()
                loanRepository.findAll()
                    .map { loan ->
                        val progress = loan.progress(loanRepository.findRecordsByLoanId(loan.id))
                        val currCode = findCurrencyCode(allAccounts, loan.account?.value)

                        // The totals count the loans still open, in the base currency; each loan
                        // is in its account's.
                        if (!progress.paidOff) {
                            counted = counted.plus(loan.type, inBaseCurrency(progress.left, currCode))
                        }

                        DisplayLoan(
                            loan = loan,
                            loanTotalAmount = progress.total,
                            amountPaid = progress.paid,
                            currencyCode = currCode,
                            percentPaid = progress.percentPaid,
                            paidOff = progress.paidOff,
                        )
                    }.toImmutableList()
            }
            totals = counted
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

    // This screen's dialog only adds loans: the date and time it changes are the new loan's.
    private fun handleChangeDate() {
        dateTimePicker.pickDate(initialDate = dateTime) { localDate ->
            updateDateTime(localDate.atTime(with(timeConverter) { dateTime.toLocalTime() }))
        }
    }

    private fun handleChangeTime() {
        dateTimePicker.pickTime(initialTime = with(timeConverter) { dateTime.toLocalTime() }) { localTime ->
            updateDateTime(with(timeConverter) { dateTime.toLocalDate() }.atTime(localTime))
        }
    }

    private fun updateDateTime(newDateTime: LocalDateTime) {
        if (loanModalData != null) {
            dateTime = with(timeConverter) { newDateTime.toUTC() }
        }
    }

    private fun closeDialog() {
        loanModalData = null
        dateTime = timeProvider.utcNow()
    }

    // The dialog closes once its loan is saved: not written, it stays open as typed. A second tap on Add,
    // while the first one's loan is written or as the dialog closes, does nothing.
    private fun createLoan(data: CreateLoanData) {
        val dialog = loanModalData?.id
        if (dialog == null || saving?.isActive == true) return
        saving = viewModelScope.launch {
            val loan = either {
                Loan(
                    id = LoanId(UUID.randomUUID()),
                    name = NotBlankTrimmedString.from(data.name).bind(),
                    amount = PositiveDouble.from(data.amount).bind(),
                    type = data.type,
                    color = ColorInt(data.color.toArgb()),
                    icon = data.icon?.let(IconAsset::from)?.getOrNull(),
                    account = data.account?.id,
                    note = data.note?.let(NotBlankTrimmedString::from)?.getOrNull(),
                    dateTime = data.dateTime,
                    orderNum = loanRepository.findMaxOrderNum() + 1,
                )
            }.getOrNull() ?: return@launch
            val saved = userWrites.save(R.string.msg_change_not_saved) {
                // A new loan has no records to convert.
                loanTransactionsUseCase.saveLoan(
                    loan,
                    oldAccount = loan.account,
                    createTransaction = data.createLoanTransaction,
                )
            }
            if (!saved) return@launch
            // Closed meanwhile, with another open since, it's not that one that closes.
            if (loanModalData?.id == dialog) closeDialog()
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

    /** The amount in the base currency, or 0 when there's no rate for it, as budgets count it. */
    private suspend fun inBaseCurrency(amount: Double, currencyCode: String): Double {
        val size = PositiveDouble.from(amount).getOrNull() ?: return 0.0
        return exchangeUseCase.convert(
            PositiveValue(amount = size, asset = AssetCode.unsafe(currencyCode)),
            to = AssetCode.unsafe(defaultCurrencyCode),
        ).getOrNull()?.amount?.value ?: 0.0
    }

    private fun findCurrencyCode(accounts: List<Account>, accountId: UUID?): String {
        return accountId?.let {
            accounts.find { account -> account.id.value == it }?.asset?.code
        } ?: defaultCurrencyCode
    }
}

/**
 * What's left of the open loans, in the base currency: [owe] of the [oweCount] borrowed, [owed] of
 * the [owedCount] lent.
 */
private data class OpenTotals(
    val owe: Double = 0.0,
    val owed: Double = 0.0,
    val oweCount: Int = 0,
    val owedCount: Int = 0,
) {
    // With a loan of [type] that has [left] still to pay back.
    fun plus(type: LoanType, left: Double): OpenTotals = when (type) {
        LoanType.BORROW -> copy(owe = owe + left, oweCount = oweCount + 1)
        LoanType.LEND -> copy(owed = owed + left, owedCount = owedCount + 1)
    }
}

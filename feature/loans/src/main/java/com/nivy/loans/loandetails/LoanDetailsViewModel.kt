package com.nivy.loans.loandetails

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewModelScope
import arrow.core.raise.either
import com.nivy.base.model.LoanType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanId
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.LoanRecordId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.domain.usecase.loan.NoLoanExchangeRate
import com.nivy.loans.LoanModalData
import com.nivy.ui.LocalOutsideChanges
import com.nivy.wallet.domain.pure.loan.LoanProgress
import com.nivy.loans.loan.data.DisplayLoanRecord
import com.nivy.loans.loandetails.events.DeleteLoanModalEvent
import com.nivy.loans.loandetails.events.LoanDetailsScreenEvent
import com.nivy.loans.loandetails.events.LoanModalEvent
import com.nivy.loans.loandetails.events.LoanRecordModalEvent
import com.nivy.loans.model.CreateLoanRecordData
import com.nivy.loans.model.EditLoanRecordData
import com.nivy.wallet.domain.pure.loan.progress
import com.nivy.navigation.LoanDetailsScreen
import com.nivy.navigation.Navigation
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import com.nivy.ui.time.impl.DateTimePicker
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.sayWhy
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject

@Stable
@HiltViewModel
class LoanDetailsViewModel @Inject constructor(
    private val loanRepository: LoanRepository,
    private val currencyRepository: CurrencyRepository,
    private val transactionRepository: TransactionRepository,
    private val accountCreator: AccountCreator,
    private val loanTransactionsUseCase: LoanTransactionsUseCase,
    private val deleteWithUndo: DeleteWithUndoUseCase,
    private val nav: Navigation,
    private val accountRepository: AccountRepository,
    private val timeConverter: TimeConverter,
    private val timeProvider: TimeProvider,
    private val dateTimePicker: DateTimePicker,
    private val dispatchers: DispatchersProvider,
    private val userWrites: UserWrites,
) : ComposeViewModel<LoanDetailsScreenState, LoanDetailsScreenEvent>() {

    // Written whole, once all of it is read. One view model serves every loan's page: it's left from the
    // last one that showed until the next one's is there.
    private val content = mutableStateOf<LoanContent?>(null)
    private val accounts = mutableStateOf<ImmutableList<Account>>(persistentListOf())
    private var loading: Job? = null
    private var saving: Job? = null
    private val loanModalData = mutableStateOf<LoanModalData?>(null)
    private val loanRecordModalData = mutableStateOf<LoanRecordModalData?>(null)
    private val waitModalVisible = mutableStateOf(false)
    private val isDeleteModalVisible = mutableStateOf(false)
    private var dateTime = mutableStateOf<Instant>(timeProvider.utcNow())
    lateinit var screen: LoanDetailsScreen

    @Composable
    override fun uiState(): LoanDetailsScreenState {
        LaunchedEffect(LocalOutsideChanges.current) {
            load()
        }

        val content = shown()
        return LoanDetailsScreenState(
            baseCurrency = content?.currency.orEmpty(),
            loan = content?.loan,
            displayLoanRecords = content?.records ?: persistentListOf(),
            progress = content?.progress ?: LoanProgress.None,
            accounts = accounts.value,
            selectedLoanAccount = content?.account,
            loanModalData = loanModalData.value,
            loanRecordModalData = loanRecordModalData.value,
            waitModalVisible = waitModalVisible.value,
            isDeleteModalVisible = isDeleteModalVisible.value,
            dateTime = dateTime.value
        )
    }

    // What the open page shows; null until all of it is read. Opened again, it's another screen, and only
    // Back to it finds it as it was left.
    private fun shown(): LoanContent? = content.value?.takeIf { it.screen === screen }

    override fun onEvent(event: LoanDetailsScreenEvent) {
        when (event) {
            is LoanRecordModalEvent -> handleLoanRecordModalEvents(event)
            is LoanModalEvent -> handleLoanModalEvents(event)
            is DeleteLoanModalEvent -> handleDeleteLoanModalEvents(event)
            is LoanDetailsScreenEvent -> handleLoanDetailsScreenEvents(event)
        }
    }

    private fun handleLoanRecordModalEvents(event: LoanRecordModalEvent) {
        when (event) {
            is LoanRecordModalEvent.OnClickLoanRecord -> {
                loanRecordModalData.value = LoanRecordModalData(
                    loanRecord = event.displayLoanRecord.loanRecord,
                    loanType = shown()?.loan?.type ?: LoanType.BORROW,
                    baseCurrency = event.displayLoanRecord.loanRecordCurrencyCode,
                    selectedAccount = event.displayLoanRecord.account,
                    createLoanRecordTransaction = event.displayLoanRecord.loanRecordTransaction,
                    isLoanInterest = event.displayLoanRecord.loanRecord.interest,
                    loanAccountCurrencyCode = event.displayLoanRecord.loanCurrencyCode
                )
            }

            is LoanRecordModalEvent.OnCreateLoanRecord -> {
                createLoanRecord(event.loanRecordData)
            }

            is LoanRecordModalEvent.OnDeleteLoanRecord -> {
                deleteLoanRecord(event.loanRecord)
            }

            LoanRecordModalEvent.OnDismissLoanRecord -> {
                closeDialog()
            }

            is LoanRecordModalEvent.OnEditLoanRecord -> {
                editLoanRecord(event.loanRecordData)
            }

            is LoanRecordModalEvent.OnChangeDate -> changeDate()
            is LoanRecordModalEvent.OnChangeTime -> changeTime()
        }
    }

    private fun handleLoanModalEvents(event: LoanModalEvent) {
        when (event) {
            LoanModalEvent.OnDismissLoanModal -> {
                closeDialog()
            }

            is LoanModalEvent.OnEditLoanModal -> {
                editLoan(event.loan, event.createLoanTransaction)
            }

            LoanModalEvent.PerformCalculation -> {
                // With no save to come, nothing would hide it.
                if (canSave()) waitModalVisible.value = true
            }

            LoanModalEvent.OnChangeDate -> changeDate()

            LoanModalEvent.OnChangeTime -> changeTime()
        }
    }

    private fun handleDeleteLoanModalEvents(event: DeleteLoanModalEvent) {
        when (event) {
            DeleteLoanModalEvent.OnDeleteLoan -> {
                deleteLoan()
                isDeleteModalVisible.value = false
            }

            is DeleteLoanModalEvent.OnDismissDeleteLoan -> {
                isDeleteModalVisible.value = event.isDeleteModalVisible
            }
        }
    }

    private fun handleLoanDetailsScreenEvents(event: LoanDetailsScreenEvent) {
        when (event) {
            LoanDetailsScreenEvent.OnEditLoanClick -> {
                val content = shown() ?: return
                loanModalData.value = LoanModalData(
                    loan = content.loan,
                    baseCurrency = content.currency,
                    selectedAccount = content.account,
                    paymentCurrencies = content.records.map { it.loanRecordCurrencyCode }.toImmutableSet(),
                    createLoanTransaction = content.hasTransaction
                )
            }

            LoanDetailsScreenEvent.OnAddRecord -> {
                val content = shown() ?: return
                loanRecordModalData.value = LoanRecordModalData(
                    loanRecord = null,
                    loanType = content.loan.type,
                    baseCurrency = content.currency,
                    selectedAccount = content.account
                )
            }

            is LoanDetailsScreenEvent.OnCreateAccount -> {
                createAccount(event.data)
            }

            else -> {}
        }
    }

    // Reads the open page's loan: after a change to another, saved as this one opened, too.
    private fun load() {
        loading?.cancel()
        val screen = screen
        loading = viewModelScope.launch {
            // The date picked in a dialog that's open stays.
            if (loanModalData.value == null && loanRecordModalData.value == null) {
                dateTime.value = timeProvider.utcNow()
            }

            val all = accountRepository.findAll().toImmutableList()
            accounts.value = all
            content.value = withContext(dispatchers.io) { read(screen, all) }
        }
    }

    // All that [screen]'s page shows; null when its loan is gone.
    private suspend fun read(screen: LoanDetailsScreen, accounts: List<Account>): LoanContent? {
        val id = LoanId(screen.loanId)
        val loan = loanRepository.findById(id) ?: return null
        val baseCurrency = currencyRepository.getBaseCurrency().code
        val loanAccount = accounts.find { it.id == loan.account }
        val currency = loanAccount?.asset?.code ?: baseCurrency
        val records = loanRepository.findRecordsByLoanId(id).map { record ->
            val account = accounts.find { it.id == record.account }
            DisplayLoanRecord(
                loanRecord = record,
                account = account,
                loanRecordTransaction = transactionRepository.findLoanRecordTransaction(record.id.value) != null,
                loanRecordCurrencyCode = account?.asset?.code ?: baseCurrency,
                loanCurrencyCode = currency,
            )
        }.toImmutableList()
        return LoanContent(
            screen = screen,
            loan = loan,
            account = loanAccount,
            currency = currency,
            records = records,
            progress = loan.progress(records.map { it.loanRecord }),
            hasTransaction = transactionRepository.findLoanTransaction(loanId = id.value) != null,
        )
    }

    // The loan's dialog or a payment's, the one that's open.
    private fun openDialog(): UUID? = loanModalData.value?.id ?: loanRecordModalData.value?.id

    private fun closeDialog() {
        loanModalData.value = null
        loanRecordModalData.value = null
        dateTime.value = timeProvider.utcNow()
    }

    // A second tap on Save, while the first one's save runs or as it closes the dialog, does nothing.
    private fun canSave(): Boolean = openDialog() != null && saving?.isActive != true

    /**
     * Runs [save], of what's in the open dialog, and closes that dialog once it's saved: refused or not written,
     * it stays open as typed. One opened since, of another loan's page too, isn't closed by it.
     */
    private fun saveDialog(save: suspend () -> Boolean) {
        if (!canSave()) return
        val dialog = openDialog()
        saving = viewModelScope.launch {
            val saved = try {
                save()
            } catch (e: NoLoanExchangeRate) {
                e.sayWhy(userWrites::refuse)
                false
            } finally {
                // Shown while an account change recalculates the records; nothing else hides it.
                waitModalVisible.value = false
            }
            if (!saved) return@launch
            if (openDialog() == dialog) closeDialog()
            load()
        }
    }

    private fun editLoan(loan: Loan, createLoanTransaction: Boolean) = saveDialog {
        val oldAccount = shown()?.loan?.account
        // When a record can't be converted to the new account's currency, the loan stays as it was.
        userWrites.save(R.string.msg_change_not_saved) {
            loanTransactionsUseCase.saveLoan(loan, oldAccount, createTransaction = createLoanTransaction)
        }
    }

    private fun deleteLoan() {
        val loan = shown()?.loan ?: return
        viewModelScope.launch {
            val deleted = userWrites.run(R.string.msg_change_not_saved) { loanTransactionsUseCase.deleteLoan(loan.id) }
            if (deleted) nav.back()
        }
    }

    private fun createLoanRecord(data: CreateLoanRecordData) {
        val loan = shown()?.loan ?: return
        saveDialog {
            val record = either {
                LoanRecord(
                    id = LoanRecordId(UUID.randomUUID()),
                    loan = loan.id,
                    amount = PositiveDouble.from(data.amount).bind(),
                    note = data.note?.let(NotBlankTrimmedString::from)?.getOrNull(),
                    dateTime = data.dateTime,
                    interest = data.interest,
                    account = data.account?.id,
                    convertedAmount = null,
                    type = data.loanRecordType,
                )
            }.getOrNull() ?: return@saveDialog false
            userWrites.save(R.string.msg_change_not_saved) {
                val convertedAmount = loanTransactionsUseCase.convertedAmount(
                    loanAccount = loan.account,
                    record = record,
                )
                loanTransactionsUseCase.saveRecord(
                    loan = loan,
                    record = record.copy(convertedAmount = convertedAmount),
                    createTransaction = data.createLoanRecordTransaction,
                )
            }
        }
    }

    private fun editLoanRecord(editLoanRecordData: EditLoanRecordData) {
        val loan = shown()?.loan ?: return
        val record = editLoanRecordData.newLoanRecord
        saveDialog {
            userWrites.save(R.string.msg_change_not_saved) {
                val convertedAmount = loanTransactionsUseCase.convertedAmount(
                    loanAccount = loan.account,
                    record = record,
                    oldRecord = editLoanRecordData.originalLoanRecord,
                    recalculate = editLoanRecordData.reCalculateLoanAmount,
                )
                loanTransactionsUseCase.saveRecord(
                    loan = loan,
                    record = record.copy(convertedAmount = convertedAmount),
                    createTransaction = editLoanRecordData.createLoanRecordTransaction,
                )
            }
        }
    }

    private fun deleteLoanRecord(loanRecord: LoanRecord) {
        val loan = shown()?.loan ?: return
        viewModelScope.launch {
            // Its dialog is still open while it's saved: written after, the payment would be back.
            saving?.join()
            // As it's saved by then, for Undo's message: that save may have moved it to another currency.
            val saved = loanRepository.findRecordById(loanRecord.id) ?: loanRecord
            val account = accounts.value.find { it.id == saved.account }
            val currency = account?.asset ?: currencyRepository.getBaseCurrency()
            val kind = paymentKind(loan.type, saved.type)
            val deleted = userWrites.run(R.string.msg_change_not_saved) {
                deleteWithUndo.loanPayment(loanRecord.id, currency, kind)
            }
            if (deleted) load()
        }
    }

    // The date of the loan or the payment whose dialog is open: its own, or the one picked for a new
    // payment.
    private fun shownDateTime(): LocalDateTime = loanModalData.value?.loan?.dateTime
        ?: with(timeConverter) {
            (loanRecordModalData.value?.loanRecord?.dateTime ?: dateTime.value).toLocalDateTime()
        }

    private fun changeDate() = dateTimePicker.pickDate(initialDate = shownDateTime().toLocalDate()) { date ->
        setDateTime(shownDateTime().with(date))
    }

    private fun changeTime() = dateTimePicker.pickTime(initialTime = shownDateTime().toLocalTime()) { time ->
        setDateTime(shownDateTime().with(time))
    }

    // A dialog closed meanwhile takes no date: the next one starts from now.
    private fun setDateTime(picked: LocalDateTime) {
        val utc = with(timeConverter) { picked.toUTC() }
        loanModalData.value?.let {
            loanModalData.value = it.copy(loan = it.loan?.copy(dateTime = picked))
            dateTime.value = utc
        }
        loanRecordModalData.value?.let {
            loanRecordModalData.value = it.copy(loanRecord = it.loanRecord?.copy(dateTime = utc))
            dateTime.value = utc
        }
    }

    private fun createAccount(data: CreateAccountData) {
        viewModelScope.launch {
            accountCreator.createAccount(data) {
                accounts.value = accountRepository.findAll().toImmutableList()
            }
        }
    }
}

/**
 * What a loan's page, opened as [screen], shows, read in full before any of it does: a part that came later
 * would move what's already drawn under it. The [records] are the payments, newest first, and
 * [hasTransaction] is whether the loan's own money is among the account's transactions.
 */
private data class LoanContent(
    val screen: LoanDetailsScreen,
    val loan: Loan,
    val account: Account?,
    val currency: String,
    val records: ImmutableList<DisplayLoanRecord>,
    val progress: LoanProgress,
    val hasTransaction: Boolean,
)

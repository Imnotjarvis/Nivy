package com.nivy.transaction

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.base.SaveHaptics
import com.nivy.base.model.TransactionType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.pickable
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.domain.usecase.category.MostUsedCategoriesUseCase
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import com.nivy.wallet.data.EditTransactionDisplayLoan
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.CategoryCreator
import com.nivy.wallet.domain.logic.SmartTitleSuggestionsLogic
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import com.nivy.wallet.ui.edit.core.CardCharge
import com.nivy.wallet.ui.edit.core.EditorReading
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject

@Stable
@HiltViewModel
class EditTransactionViewModel @Inject constructor(
    private val transactionLoanDisplay: TransactionLoanDisplay,
    private val transferExchangeRate: TransferExchangeRate,
    private val transactionSaving: TransactionSaving,
    private val nav: Navigation,
    private val appPreferences: AppPreferences,
    private val categoryCreator: CategoryCreator,
    private val accountCreator: AccountCreator,
    private val smartTitleSuggestionsLogic: SmartTitleSuggestionsLogic,
    private val mostUsedCategoriesUseCase: MostUsedCategoriesUseCase,
    private val categoryRepository: CategoryRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepo: TransactionRepository,
    private val deleteWithUndo: DeleteWithUndoUseCase,
    private val transactionTags: TransactionTags,
    private val features: Features,
    private val timeConverter: TimeConverter,
    private val timeProvider: TimeProvider,
    private val transactionDateTimePicker: TransactionDateTimePicker,
    creditCardRepository: CreditCardRepository,
    shownBalancesUseCase: ShownBalancesUseCase,
    private val userWrites: UserWrites,
    private val saveHaptics: SaveHaptics,
    private val dispatchers: DispatchersProvider,
) : ComposeViewModel<EditTransactionViewState, EditTransactionViewEvent>() {

    private var transactionType by mutableStateOf(TransactionType.EXPENSE)
    private var initialTitle by mutableStateOf<String?>(null)
    private var currency by mutableStateOf("")
    private var description by mutableStateOf<String?>(null)
    private var dateTime by mutableStateOf<Instant?>(null)
    private var dueDate by mutableStateOf<Instant?>(null)
    private var categories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private var mostUsedCategories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private var category by mutableStateOf<Category?>(null)
    private var amount by mutableDoubleStateOf(0.0)
    private var hasChanges by mutableStateOf(false)
    private var displayLoanHelper by mutableStateOf(EditTransactionDisplayLoan())
    private var repeatable by mutableStateOf(false)
    private var leftOut by mutableStateOf(false)

    private var paidHistory: Instant? = null

    // This is used to when the transaction is associated with a loan/loan record,
    // used to indicate the background updating of loan/loanRecord data
    private var backgroundProcessingStarted by mutableStateOf(false)

    private var loadedTransaction: TransactionDraft? = null

    // A saved transaction as it was last read or saved: null for a new one.
    private var stored: Transaction? = null
    private var deleted = false
    private var editMode = false

    // The notification a new transaction is the payment of, if it's one's.
    private var paymentNotificationId: UUID? = null

    private var title: String? = null

    private val reading = EditorReading(viewModelScope)
    private val accounts = TransactionAccounts(
        accountRepository = accountRepository,
        creditCardRepository = creditCardRepository,
        shownBalances = shownBalancesUseCase,
        scope = viewModelScope,
    )
    private val tags = EditorTags(
        transactionTags = transactionTags,
        userWrites = userWrites,
        scope = viewModelScope,
        transactionId = { loadedTransaction().id },
        stored = { editMode },
        afterTagAdd = { saveIfEditMode() },
        io = dispatchers.io,
    )
    private val titleSuggestions = TitleSuggestions(smartTitleSuggestionsLogic, features, viewModelScope, dispatchers)
    private val rateCard = RateCard(transferExchangeRate)

    fun start(screen: EditTransactionScreen) = reading.read(
        screen,
        showAgain = { initialTitle = title },
        refresh = ::refresh,
    ) {
        // After the saves still under way: they're of what's held until now.
        saveMutex.withLock { }
        editMode = screen.initialTransactionId != null
        paymentNotificationId = screen.paymentNotificationId

        val tagList = async { transactionTags.getAllTags() }

        val getAccounts = accountRepository.findAll()
        stored = screen.initialTransactionId?.let { transactionRepo.findById(TransactionId(it)) }
        if (getAccounts.isEmpty() || editMode && stored == null) {
            nav.backOrMain()
            return@read false
        }

        categories = categoryRepository.findAll().toImmutableList()
        val creditCards = accounts.readCreditCards()

        reset()

        val transaction = stored?.toDraft()
            ?: newDraft(screen, getAccounts.pickable().ifEmpty { getAccounts }, creditCards, appPreferences)

        tags.show(all = tagList.await(), transaction = transaction.id)
        show(transaction, all = getAccounts)
        true
    }

    /**
     * Shows a saved transaction as it's stored now, if that isn't as it was last read or saved, as once another
     * notification of its payment changed it; false when it's gone, as with that notification's Undo. A title
     * typed and not saved yet stays, and is saved.
     */
    private suspend fun refresh(): Boolean = saveMutex.withLock {
        val before = stored
        // Deleted here, the editor closes by itself.
        if (before == null || deleted) return@withLock true
        val now = transactionRepo.findById(before.id)
        if (now == null) {
            deleted = true
            nav.backOrMain()
        } else if (now != before) {
            stored = now
            val typed = title?.trim().orEmpty() != before.title?.value.orEmpty()
            val shownTitle = if (typed || now.title == before.title) title else now.title?.value
            show(now.toDraft().copy(title = shownTitle), all = accountRepository.findAll())
            if (typed) saveIfEditMode()
        }
        now != null
    }

    @Composable
    override fun uiState(): EditTransactionViewState {
        return EditTransactionViewState(
            transactionType = transactionType,
            initialTitle = initialTitle,
            titleSuggestions = titleSuggestions.shown(),
            currency = currency,
            description = description,
            dateTime = dateTime,
            dueDate = dueDate,
            accountChoices = accounts.choices(transactionType),
            account = accounts.account,
            toAccount = accounts.toAccount,
            creditCard = accounts.creditCard,
            charge = charge(),
            categories = categories,
            mostUsedCategories = mostUsedCategories,
            category = category,
            amount = amount,
            canSave = amount > 0.0,
            hasChanges = hasChanges,
            displayLoanHelper = displayLoanHelper,
            repeatable = repeatable,
            backgroundProcessingStarted = backgroundProcessingStarted,
            customExchangeRateState = rateCard.state,
            tags = tags.all,
            transactionAssociatedTags = tags.associated,
            tagNames = tags.names,
            leftOut = leftOut,
            loaded = reading.loaded(),
        )
    }

    private fun purchase(): LocalDateTime = with(timeConverter) {
        (dateTime ?: timeProvider.utcNow()).toLocalDateTime()
    }

    private fun chargedOn(): LocalDate? = with(timeConverter) { accounts.chargedAt?.toLocalDate() }

    private fun charge(): CardCharge? =
        cardCharge(transactionType, dueDate, accounts.creditCard, accounts.chargeShift, chargedOn(), ::purchase)

    override fun onEvent(event: EditTransactionViewEvent) = reading.whenRead { handle(event) }

    private fun handle(event: EditTransactionViewEvent) {
        when (event) {
            is EditTransactionViewEvent.CreateAccount -> createAccount(event.data)
            is EditTransactionViewEvent.CreateCategory -> createCategory(event.data)
            EditTransactionViewEvent.Delete -> delete()
            EditTransactionViewEvent.Duplicate -> duplicate()
            is EditTransactionViewEvent.EditCategory -> editCategory(event.updatedCategory)
            is EditTransactionViewEvent.OnPayWithChanged -> onPayWithChanged(event.account, event.creditCard)
            is EditTransactionViewEvent.OnAmountChanged -> onAmountChanged(event.newAmount)
            is EditTransactionViewEvent.OnCategoryChanged -> onCategoryChanged(event.newCategory)
            is EditTransactionViewEvent.OnDescriptionChanged ->
                onDescriptionChanged(event.newDescription)

            is EditTransactionViewEvent.OnDueDateChanged -> onDueDateChanged(event.newDueDate)
            EditTransactionViewEvent.OnPayPlannedPayment -> onPayPlannedPayment()
            is EditTransactionViewEvent.OnChangeDate -> handleChangeDate()
            is EditTransactionViewEvent.OnChangeTime -> handleChangeTime()
            is EditTransactionViewEvent.OnMoveCharge -> onMoveCharge(event.months)
            is EditTransactionViewEvent.OnSetTransactionType ->
                onSetTransactionType(event.newTransactionType)

            is EditTransactionViewEvent.OnTitleChanged -> onTitleChanged(event.newTitle)
            is EditTransactionViewEvent.OnToAccountChanged -> onToAccountChanged(event.newAccount)
            is EditTransactionViewEvent.Save -> onSave(event.closeScreen)
            is EditTransactionViewEvent.UpdateExchangeRate -> updateExchangeRate(event.exRate)
            is EditTransactionViewEvent.TagEvent -> tags.onEvent(event)
            is EditTransactionViewEvent.OnLeftOutChanged -> onLeftOutChanged(event.leftOut)
        }
    }

    private suspend fun show(transaction: TransactionDraft, all: List<Account>) {
        loadedTransaction = transaction
        accounts.show(transaction, all)
        display(transaction)
        accounts.readBalances(transaction)
    }

    private suspend fun display(transaction: TransactionDraft) {
        this.title = transaction.title

        transactionType = transaction.type
        mostUsedCategories = mostUsedCategoriesUseCase.mostUsed(transaction.type).toImmutableList()
        initialTitle = transaction.title
        dateTime = transaction.dateTime
        description = transaction.description
        dueDate = transaction.dueDate
        paidHistory = transaction.paidFor
        category = transaction.categoryId?.let {
            categoryRepository.findById(CategoryId(it))
        }
        amount = transaction.amount
        leftOut = transaction.leftOut

        updateCurrency()

        rateCard.show(transaction, accounts.account, accounts.toAccount, currency)

        displayLoanHelper = transactionLoanDisplay.getDisplayLoanHelper(trans = transaction)
        // Saved and paid, in no plan and no loan: a plan can repeat it, a quick add add it again.
        repeatable = editMode && transaction.dueDate == null && transaction.recurringRuleId == null &&
            transaction.loanId == null && transaction.loanRecordId == null
    }

    private fun onAmountChanged(newAmount: Double) {
        viewModelScope.launch {
            loadedTransaction = loadedTransaction().copy(
                amount = newAmount
            )
            amount = newAmount
            updateCustomExchangeRateState()

            saveIfEditMode()
        }
    }

    private fun onTitleChanged(newTitle: String?) {
        // Its field says its text again as it's tapped, and as it leaves the screen: that's no change to save.
        if (newTitle.orEmpty() != title.orEmpty()) {
            loadedTransaction = loadedTransaction().copy(title = newTitle)
            this.title = newTitle

            saveIfEditMode()
        }

        updateTitleSuggestions(newTitle)
    }

    private fun onDescriptionChanged(newDescription: String?) {
        loadedTransaction = loadedTransaction().copy(
            description = newDescription
        )
        description = newDescription

        saveIfEditMode()
    }

    private fun onLeftOutChanged(newLeftOut: Boolean) {
        loadedTransaction = loadedTransaction().copy(leftOut = newLeftOut)
        leftOut = newLeftOut

        saveIfEditMode()
    }

    private fun onPayWithChanged(newAccount: Account, newCard: CreditCard?) {
        viewModelScope.launch {
            accounts.payWith(newAccount, newCard)
            loadedTransaction = accounts.payFor(loadedTransaction())

            updateCustomExchangeRateState()
            updateCurrency()

            // A new transaction starts on the account used last. In a saved one, that's noted once it's saved.
            if (!editMode) appPreferences.setLastSelectedAccountId(newAccount.id.value.toString())

            saveIfEditMode()

            updateTitleSuggestions()
        }
    }

    private fun updateCurrency() {
        currency = accounts.account?.asset?.code.orEmpty()
    }

    private fun onToAccountChanged(newAccount: Account) {
        viewModelScope.launch {
            loadedTransaction = loadedTransaction().copy(
                toAccountId = newAccount.id.value
            )
            accounts.toAccount = newAccount
            updateCustomExchangeRateState()

            saveIfEditMode()
        }
    }

    private fun onDueDateChanged(newDueDate: LocalDateTime) {
        val newDueDateUtc = with(timeConverter) { newDueDate.toUTC() }
        loadedTransaction = loadedTransaction().copy(
            dueDate = newDueDateUtc
        )
        dueDate = newDueDateUtc

        saveIfEditMode()
    }

    private fun handleChangeDate() {
        transactionDateTimePicker.pickDate(
            initialDate = loadedTransaction?.dateTime,
            dateTime = { loadedTransaction().dateTime },
            onPicked = ::updateDateTime,
        )
    }

    private fun handleChangeTime() {
        transactionDateTimePicker.pickTime(
            initialDateTime = loadedTransaction?.dateTime,
            dateTime = { loadedTransaction().dateTime },
            onPicked = ::updateDateTime,
        )
    }

    private fun updateDateTime(newDateTime: LocalDateTime) {
        val newDateTimeUtc = with(timeConverter) { newDateTime.toUTC() }
        // At another time of the same day, it's still charged on the day it was.
        val charged = chargedOn()?.takeIf { newDateTime.toLocalDate() == purchase().toLocalDate() }
        accounts.changeDate(with(timeConverter) { charged?.atTime(newDateTime.toLocalTime())?.toUTC() })
        loadedTransaction = accounts.payFor(loadedTransaction()).copy(dateTime = newDateTimeUtc)
        dateTime = newDateTimeUtc

        saveIfEditMode()
    }

    private fun onMoveCharge(months: Int) {
        accounts.moveCharge(months, from = charge()?.day ?: return, purchase = purchase())
        loadedTransaction = accounts.payFor(loadedTransaction())

        saveIfEditMode()
    }

    private fun onSetTransactionType(newTransactionType: TransactionType) {
        if (newTransactionType != transactionType) accounts.changeType(newTransactionType)
        loadedTransaction = accounts.payFor(loadedTransaction()).copy(type = newTransactionType)
        transactionType = newTransactionType
        saveIfEditMode()
        viewModelScope.launch {
            mostUsedCategories = mostUsedCategoriesUseCase.mostUsed(newTransactionType).toImmutableList()
        }
    }

    private fun onPayPlannedPayment() {
        viewModelScope.launch {
            if (refusedWithoutRate()) return@launch
            val brings = if (transactionType == TransactionType.TRANSFER) received() else null
            var paid: TransactionDraft? = null
            val written = userWrites.run(R.string.msg_change_not_saved) {
                paid = transactionSaving.pay(loadedTransaction(), brings)
            }
            if (!written) saveHaptics.ended(saved = false)
            // Nothing to pay, or it couldn't be: the screen stays as it is.
            val paidTransaction = paid ?: return@launch
            loadedTransaction = paidTransaction
            paidHistory = paidTransaction.paidFor
            dueDate = paidTransaction.dueDate
            dateTime = paidTransaction.dateTime

            saveIfEditMode(closeScreen = true, byButton = true)
        }
    }

    // Whether a transfer can't be made, by paying or copying it, for want of a rate: the message asks for one.
    private suspend fun refusedWithoutRate(): Boolean {
        val needsRate = transactionType == TransactionType.TRANSFER &&
            rateMutex.withLock { rateCard.state.needsRateToPay }
        if (needsRate) userWrites.refuse(R.string.msg_enter_exchange_rate)
        return needsRate
    }

    private fun delete() {
        // A second tap would go back twice.
        if (deleted) return
        deleted = true
        val id = loadedTransaction?.id
        viewModelScope.launch {
            // After the saves still under way, or one of them would bring it back.
            deleted = saveMutex.withLock {
                userWrites.run(R.string.msg_change_not_saved) {
                    id?.let { deleteWithUndo.transaction(TransactionId(it)) }
                }
            }
            if (deleted) nav.backOrMain()
        }
    }

    private fun duplicate() {
        // A double tap would add two copies and go back twice.
        if (closingSave?.isActive == true) return
        closingSave = viewModelScope.launch {
            if (refusedWithoutRate()) return@launch
            val saved = transactionSaving.trySaving {
                val id = UUID.randomUUID()
                transactionSaving.saveCopy(loadedTransaction().copy(toAmount = received()), id) { tags.linkTo(id) }
            }

            saveHaptics.ended(saved)
            if (saved) nav.backOrMain()
        }
    }

    private fun createCategory(data: CreateCategoryData) {
        viewModelScope.launch {
            categoryCreator.createCategory(data) {
                categories = categoryRepository.findAll().toImmutableList()

                // Select the newly created category
                onCategoryChanged(it)
            }
        }
    }

    private fun onCategoryChanged(newCategory: Category?) {
        loadedTransaction = loadedTransaction().copy(
            categoryId = newCategory?.id?.value
        )
        category = newCategory

        saveIfEditMode()

        updateTitleSuggestions()
    }

    private fun updateTitleSuggestions(title: String? = loadedTransaction().title) {
        titleSuggestions.update(
            title = title,
            categoryId = category?.id?.value,
            accountId = accounts.account?.id?.value,
        )
    }

    private fun editCategory(updatedCategory: Category) {
        viewModelScope.launch {
            categoryCreator.editCategory(updatedCategory) {
                categories = categoryRepository.findAll().toImmutableList()
            }
        }
    }

    private fun createAccount(data: CreateAccountData) {
        viewModelScope.launch {
            accountCreator.createAccount(data) { accounts.onAccountCreated() }
        }
    }

    // The Save button. On a planned payment it stays open, and its changes count as saved: the
    // button is Pay again, unless what's entered can't be saved.
    private fun onSave(closeScreen: Boolean) {
        if (save(closeScreen, byButton = true) && !closeScreen) hasChanges = false
    }

    /**
     * False when what's entered can't be saved; why is shown, unless it's the missing amount. The
     * phone clicks for a save [byButton] only, not for those the editor makes as things change.
     */
    private fun save(closeScreen: Boolean, byButton: Boolean): Boolean {
        // Deleted, it stays so, whatever was still under way.
        if (deleted) return false
        val valid = transactionSaving.validTransaction(
            scope = viewModelScope,
            transactionType = transactionType,
            accounts = accounts,
            amount = amount,
            customExchangeRateState = rateCard.state,
        )
        if (!valid && byButton) saveHaptics.ended(saved = false)
        // A double tap would save twice and go back twice.
        if (valid && !(closeScreen && closingSave?.isActive == true)) {
            val job = viewModelScope.launch {
                // Edit mode saves on every change: one save at a time, in order, so a slow one
                // can't land after a newer one and undo it.
                saveMutex.withLock { saveInternal(closeScreen, byButton) }
            }
            if (closeScreen) closingSave = job
        }
        return valid
    }

    private var closingSave: Job? = null
    private val saveMutex = Mutex()

    // Held while what a transfer receives is worked out, for a save to wait for it.
    private val rateMutex = Mutex()

    // What a transfer brings to the other account, as the page shows it.
    private suspend fun received(): Double = rateMutex.withLock { rateCard.state.convertedAmount } ?: amount

    private suspend fun saveInternal(closeScreen: Boolean, byButton: Boolean) {
        var asSaved = stored
        var account: UUID? = null
        val saved = transactionSaving.trySaving(onNoRate = { account?.let { goBackFrom(it) } }) {
            // First: what's changed while it waits for the rate is saved too.
            val arrives = received()
            loadedTransaction = loadedTransaction().copy(
                accountId = accounts.account?.id?.value ?: error("no accountId"),
                toAccountId = accounts.toAccount?.id?.value,
                toAmount = arrives,
                title = title?.trim(),
                description = description?.trim(),
                amount = amount,
                type = transactionType,
                dueDate = dueDate,
                paidFor = paidHistory,
                dateTime = when {
                    loadedTransaction().dateTime == null &&
                            dueDate == null -> {
                        timeProvider.utcNow()
                    }

                    else -> loadedTransaction().dateTime
                },
                categoryId = category?.id?.value,
            )

            val draft = loadedTransaction()
            account = draft.accountId
            val afterSave = suspend {
                tags.onSaved(draft.id)
                // In the same database transaction: what changes it after that is another's.
                if (editMode) asSaved = transactionRepo.findById(TransactionId(draft.id))
            }
            transactionSaving.save(draft, paymentNotificationId, afterSave) {
                backgroundProcessingStarted = it
            }
        }

        if (saved) {
            val before = stored?.getFromAccount()?.value
            if (before != null && before != account) appPreferences.setLastSelectedAccountId(account.toString())
            stored = asSaved
        }
        if (byButton) saveHaptics.ended(saved)
        when {
            !saved -> Unit
            closeScreen -> nav.backOrMain()
            else -> accounts.readBalances(loadedTransaction())
        }
    }

    /**
     * Puts a loan's transaction back on the account it was last saved on, with its card and the rate of a
     * transfer from there, once the [refused] one has no rate to the loan's currency: every later change
     * would be refused for it too. All else stays as entered, and so does another account picked since.
     */
    private suspend fun goBackFrom(refused: UUID) {
        val before = stored?.toDraft() ?: return
        val all = accountRepository.findAll()
        if (before.accountId == refused || accounts.account?.id?.value != refused) return

        val draft = loadedTransaction().copy(
            accountId = before.accountId,
            creditCardId = before.creditCardId,
            chargeShift = before.chargeShift,
            chargedAt = before.chargedAt,
        )
        loadedTransaction = draft
        accounts.show(draft, all)
        updateCurrency()
        rateCard.show(before, accounts.account, all.find { it.id.value == before.toAccountId }, currency)
        updateCustomExchangeRateState()
        accounts.readBalances(draft)
    }

    private fun reset() {
        loadedTransaction = null
        deleted = false

        initialTitle = null
        description = null
        dueDate = null
        category = null
        hasChanges = false
    }

    private fun loadedTransaction() = loadedTransaction ?: error("Loaded transaction is null")

    private fun updateExchangeRate(exRate: Double?) {
        // With a rate of 0 nothing is received, and the transfer would be stored with the sent
        // amount on the receiving side instead.
        if (exRate != null && exRate <= 0.0) return
        viewModelScope.launch {
            updateCustomExchangeRateState(exchangeRate = exRate, resetRate = exRate == null)
        }
    }

    private suspend fun updateCustomExchangeRateState(
        exchangeRate: Double? = null,
        resetRate: Boolean = false
    ) {
        val shown = rateMutex.withLock {
            withContext(dispatchers.default) {
                rateCard.update(
                    from = accounts.account,
                    to = accounts.toAccount,
                    amount = { amount },
                    exchangeRate = exchangeRate,
                    resetRate = resetRate,
                )
            }
        }
        if (shown) {
            saveIfEditMode()
        }
    }

    private fun saveIfEditMode(closeScreen: Boolean = false, byButton: Boolean = false) {
        if (editMode) {
            hasChanges = true

            save(closeScreen, byButton)
        }
    }
}

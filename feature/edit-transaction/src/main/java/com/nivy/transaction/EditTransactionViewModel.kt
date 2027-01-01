package com.nivy.transaction

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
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
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.domain.usecase.category.MostUsedCategoriesUseCase
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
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
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject

@Stable
@HiltViewModel
class EditTransactionViewModel @Inject constructor(
    private val transactionLoanDisplay: TransactionLoanDisplay,
    exchangeUseCase: ExchangeUseCase,
    private val transactionSaving: TransactionSaving,
    private val nav: Navigation,
    private val appPreferences: AppPreferences,
    private val categoryCreator: CategoryCreator,
    private val accountCreator: AccountCreator,
    smartTitleSuggestionsLogic: SmartTitleSuggestionsLogic,
    private val mostUsedCategoriesUseCase: MostUsedCategoriesUseCase,
    private val categoryRepository: CategoryRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepo: TransactionRepository,
    private val deleteWithUndo: DeleteWithUndoUseCase,
    tagRepository: TagRepository,
    features: Features,
    @ApplicationContext context: Context,
    private val timeConverter: TimeConverter,
    private val timeProvider: TimeProvider,
    creditCardRepository: CreditCardRepository,
    shownBalancesUseCase: ShownBalancesUseCase,
    private val userWrites: UserWrites,
    private val saveHaptics: SaveHaptics,
    private val dispatchers: DispatchersProvider,
) : ComposeViewModel<EditTransactionViewState, EditTransactionViewEvent>() {

    // The transaction as the page has it, with all that was filled in or changed; an empty one until the
    // first is read.
    private var draft by mutableStateOf(
        TransactionDraft(accountId = UUID.randomUUID(), type = TransactionType.EXPENSE, amount = 0.0)
    )

    private var initialTitle by mutableStateOf<String?>(null)
    private var currency by mutableStateOf("")
    private var categories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private var mostUsedCategories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private var category by mutableStateOf<Category?>(null)
    private var hasChanges by mutableStateOf(false)
    private var displayLoanHelper by mutableStateOf(EditTransactionDisplayLoan())
    private var repeatable by mutableStateOf(false)

    // This is used to when the transaction is associated with a loan/loan record,
    // used to indicate the background updating of loan/loanRecord data
    private var backgroundProcessingStarted by mutableStateOf(false)

    // A saved transaction as it was last read or saved: null for a new one.
    private var stored: Transaction? = null
    private var deleted = false
    private var editMode = false

    // The notification a new transaction is the payment of, if it's one's.
    private var paymentNotificationId: UUID? = null

    private val reading = EditorReading(viewModelScope)
    private val accounts = TransactionAccounts(
        accountRepository = accountRepository,
        creditCardRepository = creditCardRepository,
        shownBalances = shownBalancesUseCase,
        scope = viewModelScope,
    )
    private val tags = EditorTags(
        tagRepository = tagRepository,
        userWrites = userWrites,
        scope = viewModelScope,
        transactionId = { draft.id },
        stored = { editMode },
    )
    private val titleSuggestions =
        TitleSuggestions(smartTitleSuggestionsLogic, features, context, viewModelScope, dispatchers)
    private val rateCard = RateCard(exchangeUseCase)

    fun start(screen: EditTransactionScreen) = reading.read(
        screen,
        showAgain = { initialTitle = draft.title },
        refresh = ::refresh,
    ) {
        // After the saves still under way: they're of what's held until now.
        saveMutex.withLock { }
        editMode = screen.initialTransactionId != null
        paymentNotificationId = screen.paymentNotificationId

        val getAccounts = accountRepository.findAll()
        stored = screen.initialTransactionId?.let { transactionRepo.findById(TransactionId(it)) }
        if (getAccounts.isEmpty() || editMode && stored == null) {
            nav.backOrMain()
            return@read false
        }

        categories = categoryRepository.findAll().toImmutableList()
        val creditCards = accounts.readCreditCards()

        deleted = false
        hasChanges = false
        initialTitle = null

        val transaction = stored?.toDraft()
            ?: newDraft(screen, getAccounts.pickable().ifEmpty { getAccounts }, creditCards, appPreferences)

        tags.show(transaction.id)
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
            val typed = draft.title?.trim().orEmpty() != before.title?.value.orEmpty()
            val shownTitle = if (typed || now.title == before.title) draft.title else now.title?.value
            show(now.toDraft().copy(title = shownTitle), all = accountRepository.findAll())
            if (typed) saveIfEditMode()
        }
        now != null
    }

    @Composable
    override fun uiState(): EditTransactionViewState {
        return EditTransactionViewState(
            transactionType = draft.type,
            initialTitle = initialTitle,
            titleSuggestions = titleSuggestions.shown(),
            currency = currency,
            description = draft.description,
            dateTime = draft.dateTime,
            dueDate = draft.dueDate,
            accountChoices = accounts.choices(draft.type),
            account = accounts.account,
            toAccount = accounts.toAccount,
            creditCard = accounts.creditCard,
            charge = charge(),
            categories = categories,
            mostUsedCategories = mostUsedCategories,
            category = category,
            amount = draft.amount,
            canSave = draft.amount > 0.0,
            hasChanges = hasChanges,
            displayLoanHelper = displayLoanHelper,
            repeatable = repeatable,
            backgroundProcessingStarted = backgroundProcessingStarted,
            customExchangeRateState = rateCard.state,
            tags = tags.all,
            transactionAssociatedTags = tags.associated,
            tagNames = tags.names,
            leftOut = draft.leftOut,
            loaded = reading.loaded(),
        )
    }

    private fun purchase(): LocalDateTime = with(timeConverter) {
        (draft.dateTime ?: timeProvider.utcNow()).toLocalDateTime()
    }

    private fun chargedOn(): LocalDate? = with(timeConverter) { draft.chargedAt?.toLocalDate() }

    private fun charge(): CardCharge? =
        cardCharge(draft.type, draft.dueDate, accounts.creditCard, draft.chargeShift, chargedOn(), ::purchase)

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
                change { copy(description = event.newDescription) }

            is EditTransactionViewEvent.OnDueDateChanged -> onDueDateChanged(event.newDueDate)
            EditTransactionViewEvent.OnPayPlannedPayment -> onPayPlannedPayment()
            is EditTransactionViewEvent.OnDateTimeChanged -> onDateTimeChanged(event.newDateTime)
            is EditTransactionViewEvent.OnMoveCharge -> onMoveCharge(event.months)
            is EditTransactionViewEvent.OnSetTransactionType ->
                onSetTransactionType(event.newTransactionType)

            is EditTransactionViewEvent.OnTitleChanged -> onTitleChanged(event.newTitle)
            is EditTransactionViewEvent.OnToAccountChanged -> onToAccountChanged(event.newAccount)
            is EditTransactionViewEvent.Save -> onSave(event.closeScreen)
            is EditTransactionViewEvent.UpdateExchangeRate -> updateExchangeRate(event.exRate)
            is EditTransactionViewEvent.TagEvent -> tags.onEvent(event)
            is EditTransactionViewEvent.OnLeftOutChanged -> change { copy(leftOut = event.leftOut) }
        }
    }

    private suspend fun show(transaction: TransactionDraft, all: List<Account>) {
        category = transaction.categoryId?.let { categoryRepository.findById(CategoryId(it)) }
        // In a category that's gone since, it has none.
        draft = transaction.copy(categoryId = category?.id?.value)
        initialTitle = transaction.title
        accounts.show(draft, all)
        updateCurrency()
        mostUsedCategories = mostUsedCategoriesUseCase.mostUsed(transaction.type).toImmutableList()

        rateCard.show(transaction, accounts.account, accounts.toAccount, currency)

        displayLoanHelper = transactionLoanDisplay.getDisplayLoanHelper(trans = transaction)
        // Saved and paid, in no plan and no loan: a plan can repeat it, a quick add add it again.
        repeatable = editMode && transaction.dueDate == null && transaction.recurringRuleId == null &&
            transaction.loanId == null && transaction.loanRecordId == null
        accounts.readBalances(draft)
    }

    /** Makes a [change] to the transaction; a saved one is saved with it. */
    private fun change(change: TransactionDraft.() -> TransactionDraft) {
        draft = draft.change()
        saveIfEditMode()
    }

    private fun onAmountChanged(newAmount: Double) {
        viewModelScope.launch {
            draft = draft.copy(amount = newAmount)
            updateCustomExchangeRateState()

            saveIfEditMode()
        }
    }

    private fun onTitleChanged(newTitle: String?) {
        // Its field says its text again as it's tapped, and as it leaves the screen: that's no change to save.
        if (newTitle.orEmpty() != draft.title.orEmpty()) change { copy(title = newTitle) }

        updateTitleSuggestions()
    }

    private fun onPayWithChanged(newAccount: Account, newCard: CreditCard?) {
        viewModelScope.launch {
            draft = accounts.payWith(draft, newAccount, newCard)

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
            draft = draft.copy(toAccountId = newAccount.id.value)
            accounts.toAccount = newAccount
            updateCustomExchangeRateState()

            saveIfEditMode()
        }
    }

    private fun onDueDateChanged(newDueDate: LocalDateTime) =
        change { copy(dueDate = with(timeConverter) { newDueDate.toUTC() }) }

    private fun onDateTimeChanged(newDateTime: LocalDateTime) {
        // At another time of the same day, it's still charged on the day it was.
        val charged = chargedOn()?.takeIf { newDateTime.toLocalDate() == purchase().toLocalDate() }
            ?.atTime(newDateTime.toLocalTime())
        change {
            with(timeConverter) { copy(dateTime = newDateTime.toUTC(), chargedAt = charged?.toUTC()) }
        }
    }

    private fun onMoveCharge(months: Int) {
        val from = charge()?.day ?: return
        change { accounts.moveCharge(this, months, from, purchase()) }
    }

    private fun onSetTransactionType(newTransactionType: TransactionType) {
        change { if (newTransactionType == type) this else accounts.changeType(this, newTransactionType) }
        viewModelScope.launch {
            mostUsedCategories = mostUsedCategoriesUseCase.mostUsed(newTransactionType).toImmutableList()
        }
    }

    private fun onPayPlannedPayment() {
        viewModelScope.launch {
            if (refused()) return@launch
            val brings = if (draft.type == TransactionType.TRANSFER) received() else null
            var paid: TransactionDraft? = null
            val written = userWrites.run(R.string.msg_change_not_saved) {
                paid = transactionSaving.pay(draft, brings)
            }
            if (!written) saveHaptics.ended(saved = false)
            // Nothing to pay, or it couldn't be: the screen stays as it is. What's changed meanwhile stays too.
            draft = paid?.run { draft.copy(dateTime = dateTime, dueDate = dueDate, paidFor = paidFor) } ?: return@launch

            saveIfEditMode(closeScreen = true, byButton = true)
        }
    }

    // Whether a transfer can't be made, by paying or copying it, for want of its other account or of a rate: the
    // message says which.
    private suspend fun refused(): Boolean {
        val needsRate = draft.type == TransactionType.TRANSFER && rateMutex.withLock { rateCard.state.needsRateToPay }
        val why = accounts.refusal(draft.type) ?: R.string.msg_enter_exchange_rate.takeIf { needsRate }
        if (why != null) userWrites.refuse(why)
        return why != null
    }

    private fun delete() {
        // A second tap would go back twice.
        if (deleted) return
        deleted = true
        val id = TransactionId(draft.id)
        viewModelScope.launch {
            // After the saves still under way, or one of them would bring it back.
            deleted = saveMutex.withLock {
                userWrites.run(R.string.msg_change_not_saved) { deleteWithUndo.transaction(id) }
            }
            if (deleted) nav.backOrMain()
        }
    }

    private fun duplicate() {
        // A double tap would add two copies and go back twice.
        if (closingSave?.isActive == true) return
        closingSave = viewModelScope.launch {
            if (refused()) return@launch
            val brings = received()
            val copied = draft.copy(toAmount = brings)
            val saved = transactionSaving.trySaving {
                val id = UUID.randomUUID()
                transactionSaving.saveCopy(copied, id) { tags.linkTo(id) }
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
        category = newCategory
        change { copy(categoryId = newCategory?.id?.value) }

        updateTitleSuggestions()
    }

    private fun updateTitleSuggestions() {
        titleSuggestions.update(
            title = draft.title,
            categoryId = draft.categoryId,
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
     * False when what's entered can't be saved. Only a button's save says why, unless it's the missing amount,
     * and only for one does the phone click: those the editor makes as things change wait for the rest.
     */
    private fun save(closeScreen: Boolean, byButton: Boolean): Boolean {
        // Deleted, it stays so, whatever was still under way.
        if (deleted) return false
        val hasAmount = draft.amount > 0.0
        val noRate = draft.type == TransactionType.TRANSFER &&
            rateCard.state.showCard && rateCard.state.exchangeRate == null
        val why = accounts.refusal(draft.type) ?: R.string.msg_enter_exchange_rate.takeIf { hasAmount && noRate }
        if (why != null || !hasAmount) {
            if (byButton) {
                viewModelScope.launch {
                    if (why != null) userWrites.refuse(why) else saveHaptics.ended(saved = false)
                }
            }
            return false
        }
        // A double tap would save twice and go back twice.
        if (!(closeScreen && closingSave?.isActive == true)) {
            val job = viewModelScope.launch {
                // Edit mode saves on every change: one save at a time, in order, so a slow one
                // can't land after a newer one and undo it.
                saveMutex.withLock { saveInternal(closeScreen, byButton) }
            }
            if (closeScreen) closingSave = job
        }
        return true
    }

    private var closingSave: Job? = null
    private val saveMutex = Mutex()

    // Held while what a transfer receives is worked out, for a save to wait for it.
    private val rateMutex = Mutex()

    // What a transfer brings to the other account, as the page shows it.
    private suspend fun received(): Double = rateMutex.withLock { rateCard.state.convertedAmount } ?: draft.amount

    private suspend fun saveInternal(closeScreen: Boolean, byButton: Boolean) {
        // First: what's changed while it waits for the rate is saved too.
        val brings = received()
        // As it is once its turn comes, not as it was when asked: if the save before it was refused for the
        // account, it's for the one put back. What's changed while it's written has a save of its own.
        val saving = draft.copy(
            toAmount = brings,
            dateTime = draft.dateTime ?: timeProvider.utcNow().takeIf { draft.dueDate == null },
        )
        var asSaved = stored
        val saved = transactionSaving.trySaving(onNoRate = { goBackFrom(saving.accountId) }) {
            val afterSave = suspend {
                tags.onSaved(saving.id)
                // In the same database transaction: what changes it after that is another's.
                if (editMode) asSaved = transactionRepo.findById(TransactionId(saving.id))
            }
            transactionSaving.save(saving, paymentNotificationId, afterSave) {
                backgroundProcessingStarted = it
            }
        }

        if (saved) {
            val before = stored?.getFromAccount()?.value
            if (before != null && before != saving.accountId) {
                appPreferences.setLastSelectedAccountId(saving.accountId.toString())
            }
            stored = asSaved
        }
        if (byButton) saveHaptics.ended(saved)
        when {
            !saved -> Unit
            closeScreen -> nav.backOrMain()
            else -> accounts.readBalances(saving)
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
        if (before.accountId == refused || draft.accountId != refused) return

        draft = draft.copy(
            accountId = before.accountId,
            creditCardId = before.creditCardId,
            chargeShift = before.chargeShift,
            chargedAt = before.chargedAt,
        )
        accounts.show(draft, all)
        updateCurrency()
        rateCard.show(before, accounts.account, all.find { it.id.value == before.toAccountId }, currency)
        updateCustomExchangeRateState()
        accounts.readBalances(draft)
    }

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
                    amount = { draft.amount },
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

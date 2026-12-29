package com.nivy.planned.edit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import arrow.core.raise.either
import arrow.core.raise.ensureNotNull
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.TimeConverter
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.domain.usecase.category.MostUsedCategoriesUseCase
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.domain.usecase.planned.PlannedPaymentsGenerator
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.Navigation
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.CategoryCreator
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import com.nivy.wallet.ui.edit.core.EditorAccounts
import com.nivy.wallet.ui.edit.core.EditorReading
import com.nivy.wallet.ui.theme.modal.PlanSchedule
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject

@Stable
@HiltViewModel
class EditPlannedViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val mostUsedCategoriesUseCase: MostUsedCategoriesUseCase,
    private val nav: Navigation,
    private val plannedPaymentRuleRepository: PlannedPaymentRuleRepository,
    private val deleteWithUndo: DeleteWithUndoUseCase,
    private val plannedPaymentsGenerator: PlannedPaymentsGenerator,
    private val categoryCreator: CategoryCreator,
    private val accountCreator: AccountCreator,
    private val transactionRepository: TransactionRepository,
    private val databaseTransaction: DatabaseTransaction,
    private val timeConverter: TimeConverter,
    creditCardRepository: CreditCardRepository,
    shownBalancesUseCase: ShownBalancesUseCase,
    private val userWrites: UserWrites,
) : ComposeViewModel<EditPlannedScreenState, EditPlannedScreenEvent>() {

    private val saveMutex = Mutex()

    private var transactionType by mutableStateOf(TransactionType.INCOME)
    private var startDate by mutableStateOf<LocalDateTime?>(null)
    private var intervalN by mutableStateOf<Int?>(null)
    private var intervalType by mutableStateOf<IntervalType?>(null)
    private var oneTime by mutableStateOf(false)
    private var endDate by mutableStateOf<LocalDateTime?>(null)
    private var initialTitle by mutableStateOf<String?>(null)
    private var description by mutableStateOf<String?>(null)
    private var automatic by mutableStateOf(false)
    private var category by mutableStateOf<Category?>(null)
    private var amount by mutableDoubleStateOf(0.0)
    private var categories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private var mostUsedCategories by mutableStateOf<ImmutableList<Category>>(persistentListOf())

    private var ruleId: PlannedPaymentRuleId? = null
    private var editMode = false

    // The saved transaction a new rule repeats: it's the rule's first payment.
    private var repeatedTransaction: TransactionId? = null
    private var title: String? = null

    private val reading = EditorReading(viewModelScope)
    private val accounts = EditorAccounts(
        accountRepository = accountRepository,
        creditCardRepository = creditCardRepository,
        shownBalances = shownBalancesUseCase,
        scope = viewModelScope,
    )

    @Composable
    override fun uiState(): EditPlannedScreenState {
        return EditPlannedScreenState(
            transactionType = transactionType,
            amount = amount,
            initialTitle = initialTitle,
            description = description,
            currency = accounts.account?.asset?.code.orEmpty(),
            accountChoices = accounts.choices(transactionType),
            account = accounts.account,
            toAccount = accounts.toAccount,
            creditCard = accounts.creditCard,
            categories = categories,
            mostUsedCategories = mostUsedCategories,
            category = category,
            startDate = startDate,
            intervalN = intervalN,
            intervalType = intervalType,
            oneTime = oneTime,
            endDate = endDate,
            automatic = automatic,
            canSave = rule() != null,
            loaded = reading.loaded(),
        )
    }

    override fun onEvent(event: EditPlannedScreenEvent) = reading.whenRead { handle(event) }

    private fun handle(event: EditPlannedScreenEvent) {
        when (event) {
            is EditPlannedScreenEvent.OnSave -> save(closeScreen = true)
            is EditPlannedScreenEvent.OnDelete -> delete()
            is EditPlannedScreenEvent.OnSetTransactionType ->
                updateTransactionType(event.newTransactionType)

            is EditPlannedScreenEvent.OnDescriptionChanged ->
                updateDescription(event.newDescription)

            is EditPlannedScreenEvent.OnCreateAccount -> createAccount(event.data)
            is EditPlannedScreenEvent.OnCreateCategory -> createCategory(event.data)
            is EditPlannedScreenEvent.OnPayWithChanged -> payWith(event.account, event.creditCard)
            is EditPlannedScreenEvent.OnToAccountChanged -> updateToAccount(event.newAccount)
            is EditPlannedScreenEvent.OnAutomaticChanged -> updateAutomatic(event.automatic)
            is EditPlannedScreenEvent.OnAmountChanged -> updateAmount(event.newAmount)
            is EditPlannedScreenEvent.OnTitleChanged -> updateTitle(event.newTitle)
            is EditPlannedScreenEvent.OnRuleChanged -> updateRule(event.schedule)

            is EditPlannedScreenEvent.OnCategoryChanged -> updateCategory(event.newCategory)
            is EditPlannedScreenEvent.OnEditCategory -> editCategory(event.updatedCategory)
        }
    }

    fun start(screen: EditPlannedScreen) = reading.read(screen, showAgain = { initialTitle = title }) {
        editMode = screen.plannedPaymentRuleId != null
        repeatedTransaction = screen.repeatedTransactionId?.let(::TransactionId)

        val all = accountRepository.findAll()
        if (all.isEmpty()) {
            nav.back()
            return@read false
        }
        categories = categoryRepository.findAll().toImmutableList()
        accounts.readCreditCards()

        val rule = screen.plannedPaymentRuleId?.let {
            plannedPaymentRuleRepository.findById(PlannedPaymentRuleId(it))
        }
        if (rule != null) display(rule, all) else displayNew(screen, all)
        mostUsedCategories = mostUsedCategoriesUseCase.mostUsed(transactionType).toImmutableList()
        accounts.readBalances()
        true
    }

    private suspend fun display(rule: PlannedPaymentRule, all: List<Account>) {
        ruleId = rule.id
        title = rule.title?.value
        initialTitle = rule.title?.value
        description = rule.description?.value
        transactionType = rule.type
        startDate = with(timeConverter) { rule.startDate.toLocalDateTime() }
        oneTime = rule.interval == null
        intervalN = rule.interval?.n?.value
        intervalType = rule.interval?.type
        endDate = rule.endDate?.let { with(timeConverter) { it.toLocalDateTime() } }
        accounts.show(all, rule.account, rule.toAccount, rule.creditCard)
        automatic = rule.automatic
        category = rule.category?.let { categoryRepository.findById(it) }
        amount = rule.amount.value
    }

    private suspend fun displayNew(screen: EditPlannedScreen, all: List<Account>) {
        ruleId = PlannedPaymentRuleId(UUID.randomUUID())
        title = screen.title
        initialTitle = screen.title
        description = screen.description
        transactionType = screen.type
        // The day the schedule dialog starts on, today without one: it has no schedule yet.
        startDate = screen.startDate?.let { with(timeConverter) { it.toLocalDateTime() } }
        oneTime = false
        intervalN = null
        intervalType = null
        endDate = null
        accounts.showNew(all, screen.type, screen.accountId, screen.toAccountId, screen.creditCardId)
        automatic = false
        category = screen.categoryId?.let { categoryRepository.findById(CategoryId(it)) }
        amount = screen.amount ?: 0.0
    }

    private fun updateRule(schedule: PlanSchedule) {
        startDate = schedule.startDate
        intervalN = schedule.intervalN
        intervalType = schedule.intervalType
        oneTime = schedule.oneTime
        endDate = schedule.endDate

        saveIfEditMode()
    }

    private fun updateAmount(newAmount: Double) {
        this@EditPlannedViewModel.amount = newAmount

        saveIfEditMode()
    }

    private fun updateTitle(newTitle: String?) {
        this.title = newTitle

        saveIfEditMode()
    }

    private fun updateDescription(newDescription: String?) {
        this@EditPlannedViewModel.description = newDescription

        saveIfEditMode()
    }

    private fun updateCategory(newCategory: Category?) {
        this@EditPlannedViewModel.category = newCategory

        saveIfEditMode()
    }

    private fun payWith(newAccount: Account, newCard: CreditCard?) {
        accounts.payWith(newAccount, newCard)

        saveIfEditMode()
    }

    private fun updateToAccount(newAccount: Account) {
        accounts.toAccount = newAccount

        saveIfEditMode()
    }

    private fun updateAutomatic(newAutomatic: Boolean) {
        automatic = newAutomatic

        saveIfEditMode()
    }

    private fun updateTransactionType(newTransactionType: TransactionType) {
        if (newTransactionType != transactionType) accounts.changeType(newTransactionType)
        this@EditPlannedViewModel.transactionType = newTransactionType

        saveIfEditMode()
        viewModelScope.launch {
            mostUsedCategories = mostUsedCategoriesUseCase.mostUsed(newTransactionType).toImmutableList()
        }
    }

    private fun saveIfEditMode() {
        if (editMode) {
            save(closeScreen = false)
        }
    }

    // The button saves and closes; edit mode saves at each change, and stays open.
    private fun save(closeScreen: Boolean) {
        val rule = rule() ?: return
        accounts.refusal(transactionType)?.let { why ->
            // Only the button says why: what's changed until then waits for the other account.
            if (closeScreen) viewModelScope.launch { userWrites.refuse(why) }
            return
        }
        // A double tap would save twice and go back twice.
        if (closeScreen && closingSave?.isActive == true) return

        val job = viewModelScope.launch {
            // Edit mode saves on every keystroke. Generating deletes the unpaid payments and adds
            // them again, so overlapping runs would leave duplicates: one run at a time, in order.
            val saved = saveMutex.withLock {
                userWrites.save(R.string.msg_change_not_saved, byButton = closeScreen) {
                    // The rule as it was, so that the payments already skipped stay so, and what was
                    // changed on one by hand; one with nothing left to pay ended with its last save.
                    val previous = plannedPaymentRuleRepository.findById(rule.id)
                        ?: lastSaved?.takeIf { it.id == rule.id }
                    // The form doesn't have the last date it planned.
                    val saving = rule.copy(plannedUntil = previous?.plannedUntil)
                    // One database transaction: a payment that isn't as the rule has it was changed by hand.
                    lastSaved = databaseTransaction.run {
                        plannedPaymentRuleRepository.save(saving)
                        repeatedTransaction?.let { transactionRepository.findById(it) }
                            ?.let { transactionRepository.save(it.firstPaymentOf(rule)) }
                        plannedPaymentsGenerator.generate(saving, previous = previous)
                    }
                }
            }

            if (saved && closeScreen) {
                nav.back()
            }
        }
        if (closeScreen) closingSave = job
    }

    private var closingSave: Job? = null
    private var lastSaved: PlannedPaymentRule? = null

    /**
     * The rule the form describes, or null while it's incomplete, but for the account a transfer goes to:
     * [save] says when that's missing.
     */
    private fun rule(): PlannedPaymentRule? = either {
        val startDate = ensureNotNull(startDate) { "No start date" }
        PlannedPaymentRule(
            id = ensureNotNull(ruleId) { "No rule" },
            type = transactionType,
            account = ensureNotNull(accounts.account) { "No account" }.id,
            toAccount = accounts.toAccount?.id.takeIf { transactionType == TransactionType.TRANSFER },
            amount = PositiveDouble.from(amount).bind(),
            category = category?.id,
            title = title?.let(NotBlankTrimmedString::from)?.getOrNull(),
            description = description?.let(NotBlankTrimmedString::from)?.getOrNull(),
            startDate = with(timeConverter) { startDate.toUTC() },
            interval = if (oneTime) {
                null
            } else {
                PlannedPaymentInterval(
                    n = PositiveInt.from(ensureNotNull(intervalN) { "No interval" }).bind(),
                    type = ensureNotNull(intervalType) { "No interval type" },
                )
            },
            endDate = endDate.takeUnless { oneTime }?.let { with(timeConverter) { it.toUTC() } },
            creditCard = accounts.creditCard?.id,
            automatic = automatic,
        )
    }.getOrNull()

    /**
     * This paid transaction as [rule]'s first payment: in the rule, paid for the day it was made,
     * its purchase's for one paid with a card.
     */
    private fun Transaction.firstPaymentOf(rule: PlannedPaymentRule): Transaction {
        val metadata = metadata.copy(
            recurringRuleId = rule.id.value,
            paidForDateTime = metadata.purchaseDateTime ?: time,
        )
        return copy(metadata = metadata)
    }

    private fun delete() {
        val deleted = ruleId ?: return
        // At once: a second tap would go back twice, and a late change would save it again.
        ruleId = null
        viewModelScope.launch {
            // After the saves still under way, or one of them would bring back its payments.
            val done = saveMutex.withLock {
                userWrites.run(R.string.msg_change_not_saved) { deleteWithUndo.plannedPayment(deleted) }
            }
            if (done) {
                nav.back()
            } else {
                ruleId = deleted
            }
        }
    }

    private fun createCategory(data: CreateCategoryData) {
        viewModelScope.launch {
            categoryCreator.createCategory(data) {
                categories = categoryRepository.findAll().toImmutableList()

                updateCategory(it)
            }
        }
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
}

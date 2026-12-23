package com.nivy.planned.edit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.TimeConverter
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
import com.nivy.data.model.pickable
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.category.MostUsedCategoriesUseCase
import com.nivy.domain.usecase.creditcard.accountCreditCards
import com.nivy.domain.usecase.creditcard.defaultCreditCard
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
    private val timeConverter: TimeConverter,
    private val creditCardRepository: CreditCardRepository,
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
    private var account by mutableStateOf<Account?>(null)
    private var toAccount by mutableStateOf<Account?>(null)
    private var allCreditCards by mutableStateOf<List<CreditCard>>(emptyList())
    private var creditCard by mutableStateOf<CreditCard?>(null)
    private var automatic by mutableStateOf(false)
    private var category by mutableStateOf<Category?>(null)
    private var amount by mutableDoubleStateOf(0.0)
    private var currency by mutableStateOf("")
    private var categories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private var mostUsedCategories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private var accounts by mutableStateOf<ImmutableList<Account>>(persistentListOf())

    private var ruleId: PlannedPaymentRuleId? = null
    private var editMode = false

    // The saved transaction a new rule repeats: it's the rule's first payment.
    private var repeatedTransaction: TransactionId? = null
    private var title: String? = null

    @Composable
    override fun uiState(): EditPlannedScreenState {
        return EditPlannedScreenState(
            currency = currency,
            categories = categories,
            mostUsedCategories = mostUsedCategories,
            accounts = accounts,
            transactionType = transactionType,
            startDate = startDate,
            intervalN = intervalN,
            oneTime = oneTime,
            endDate = endDate,
            account = account,
            toAccount = toAccount,
            creditCards = accountCreditCards(transactionType, allCreditCards, account),
            creditCard = creditCard,
            automatic = automatic,
            category = category,
            amount = amount,
            initialTitle = initialTitle,
            description = description,
            intervalType = intervalType,
            canSave = rule() != null,
        )
    }

    override fun onEvent(event: EditPlannedScreenEvent) {
        when (event) {
            is EditPlannedScreenEvent.OnSave -> save(closeScreen = true)
            is EditPlannedScreenEvent.OnDelete -> delete()
            is EditPlannedScreenEvent.OnSetTransactionType ->
                updateTransactionType(event.newTransactionType)

            is EditPlannedScreenEvent.OnDescriptionChanged ->
                updateDescription(event.newDescription)

            is EditPlannedScreenEvent.OnCreateAccount -> createAccount(event.data)
            is EditPlannedScreenEvent.OnCreateCategory -> createCategory(event.data)
            is EditPlannedScreenEvent.OnAccountChanged -> updateAccount(event.newAccount)
            is EditPlannedScreenEvent.OnToAccountChanged -> updateToAccount(event.newAccount)
            is EditPlannedScreenEvent.OnCreditCardChanged -> updateCreditCard(event.creditCard)
            is EditPlannedScreenEvent.OnAutomaticChanged -> updateAutomatic(event.automatic)
            is EditPlannedScreenEvent.OnAmountChanged -> updateAmount(event.newAmount)
            is EditPlannedScreenEvent.OnTitleChanged -> updateTitle(event.newTitle)
            is EditPlannedScreenEvent.OnRuleChanged -> updateRule(event.schedule)

            is EditPlannedScreenEvent.OnCategoryChanged -> updateCategory(event.newCategory)
            is EditPlannedScreenEvent.OnEditCategory -> editCategory(event.updatedCategory)
        }
    }

    fun start(screen: EditPlannedScreen) {
        viewModelScope.launch {
            transactionType = screen.type
            editMode = screen.plannedPaymentRuleId != null

            val accounts = accountRepository.findAll()
            if (accounts.isEmpty()) {
                nav.back()
                return@launch
            }
            categories = categoryRepository.findAll().toImmutableList()
            allCreditCards = creditCardRepository.findAll()

            reset()

            val rule = screen.plannedPaymentRuleId?.let {
                plannedPaymentRuleRepository.findById(PlannedPaymentRuleId(it))
            }
            // An archived account a rule already uses, or goes to, stays there to pick.
            val pickable = accounts.pickable(listOf(rule?.account, rule?.toAccount)).ifEmpty { accounts }
                .toImmutableList()
            this@EditPlannedViewModel.accounts = pickable
            if (rule != null) {
                display(rule)
            } else {
                displayNew(screen, pickable)
            }
            mostUsedCategories = mostUsedCategoriesUseCase.mostUsed(transactionType).toImmutableList()
        }
    }

    private suspend fun display(rule: PlannedPaymentRule) {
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
        account = accountRepository.findById(rule.account)
        toAccount = rule.toAccount?.let { accountRepository.findById(it) }
        creditCard = allCreditCards.find { it.id == rule.creditCard }
        automatic = rule.automatic
        category = rule.category?.let { categoryRepository.findById(it) }
        amount = rule.amount.value

        account?.let(::updateCurrency)
    }

    private suspend fun displayNew(screen: EditPlannedScreen, accounts: List<Account>) {
        ruleId = PlannedPaymentRuleId(UUID.randomUUID())
        title = screen.title
        initialTitle = screen.title
        description = screen.description
        startDate = null
        oneTime = false
        intervalN = null
        intervalType = null
        endDate = null
        account = accounts.find { it.id.value == screen.accountId } ?: accounts.first()
        toAccount = screen.toAccountId?.let { id -> accounts.find { it.id.value == id } }
        creditCard = screen.creditCardId?.let { id -> allCreditCards.find { it.id.value == id } }
            ?: account?.let { defaultCreditCard(allCreditCards, it, transactionType) }
        repeatedTransaction = screen.repeatedTransactionId?.let(::TransactionId)
        category = screen.categoryId?.let { categoryRepository.findById(CategoryId(it)) }
        amount = screen.amount ?: 0.0

        account?.let(::updateCurrency)
    }

    private fun updateCurrency(account: Account) {
        currency = account.asset.code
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

    private fun updateAccount(newAccount: Account) {
        // Another account's card can't pay it: the one its new expenses start on instead.
        if (newAccount.id != account?.id) creditCard = defaultCreditCard(allCreditCards, newAccount, transactionType)
        this@EditPlannedViewModel.account = newAccount
        updateCurrency(account = newAccount)

        saveIfEditMode()
    }

    private fun updateToAccount(newAccount: Account) {
        toAccount = newAccount

        saveIfEditMode()
    }

    private fun updateCreditCard(newCreditCard: CreditCard?) {
        creditCard = newCreditCard

        saveIfEditMode()
    }

    private fun updateAutomatic(newAutomatic: Boolean) {
        automatic = newAutomatic

        saveIfEditMode()
    }

    private fun updateTransactionType(newTransactionType: TransactionType) {
        // Only an expense or a transfer is paid with a card.
        if (newTransactionType != transactionType) {
            creditCard = account?.let { defaultCreditCard(allCreditCards, it, newTransactionType) }
        }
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
        // A double tap would save twice and go back twice.
        if (closeScreen && closingSave?.isActive == true) return

        val job = viewModelScope.launch {
            // Edit mode saves on every keystroke. Generating deletes the unpaid payments and adds
            // them again, so overlapping runs would leave duplicates: one run at a time, in order.
            val saved = saveMutex.withLock {
                userWrites.save(R.string.msg_change_not_saved, byButton = closeScreen) {
                    // The rule as it was, so that the payments already skipped stay so.
                    val previous = plannedPaymentRuleRepository.findById(rule.id)
                    plannedPaymentRuleRepository.save(rule)
                    repeatedTransaction?.let { transactionRepository.findById(it) }
                        ?.let { transactionRepository.save(it.firstPaymentOf(rule)) }
                    plannedPaymentsGenerator.generate(rule, previous = previous)
                }
            }

            if (saved && closeScreen) {
                nav.back()
            }
        }
        if (closeScreen) closingSave = job
    }

    private var closingSave: Job? = null

    /** The rule the form describes, or null while it's incomplete. */
    private fun rule(): PlannedPaymentRule? = either {
        val startDate = ensureNotNull(startDate) { "No start date" }
        val account = ensureNotNull(account) { "No account" }.id
        val toAccount = if (transactionType == TransactionType.TRANSFER) {
            ensureNotNull(toAccount) { "No account to transfer to" }.id
                .also { ensure(it != account) { "A transfer to the account it leaves" } }
        } else {
            null
        }
        PlannedPaymentRule(
            id = ensureNotNull(ruleId) { "No rule" },
            type = transactionType,
            account = account,
            toAccount = toAccount,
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
            creditCard = creditCard?.id,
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
            accountCreator.createAccount(data) {
                accounts = accountRepository.findAll().pickable(listOf(account?.id)).toImmutableList()
                allCreditCards = creditCardRepository.findAll()
            }
        }
    }

    private fun reset() {
        ruleId = null

        initialTitle = null
        description = null
        category = null
    }
}

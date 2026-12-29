package com.nivy.quickadd.edit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import arrow.core.raise.either
import arrow.core.raise.ensureNotNull
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.QuickAdd
import com.nivy.data.model.QuickAddId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.QuickAddRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.domain.usecase.category.MostUsedCategoriesUseCase
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.navigation.Navigation
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.CategoryCreator
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import com.nivy.wallet.ui.edit.core.EditorAccounts
import com.nivy.wallet.ui.edit.core.EditorReading
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject

/**
 * A quick add's editor, as a planned payment's without its schedule: its type, title, category,
 * account, or two for a transfer, the card it's paid with, and an amount, or none to enter each
 * time. A quick add already saved is saved on every change; a new one when Add is pressed.
 */
@Stable
@HiltViewModel
class EditQuickAddViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val mostUsedCategoriesUseCase: MostUsedCategoriesUseCase,
    creditCardRepository: CreditCardRepository,
    private val quickAddRepository: QuickAddRepository,
    private val deleteWithUndo: DeleteWithUndoUseCase,
    private val categoryCreator: CategoryCreator,
    private val accountCreator: AccountCreator,
    shownBalancesUseCase: ShownBalancesUseCase,
    private val nav: Navigation,
    private val userWrites: UserWrites,
) : ComposeViewModel<EditQuickAddState, EditQuickAddEvent>() {

    private var type by mutableStateOf(TransactionType.EXPENSE)
    private var initialTitle by mutableStateOf<String?>(null)
    private var title: String? = null
    private var category by mutableStateOf<Category?>(null)
    private var amount by mutableDoubleStateOf(0.0)
    private var categories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private var mostUsedCategories by mutableStateOf<ImmutableList<Category>>(persistentListOf())

    private var id: QuickAddId? = null
    private var orderNum = 0.0
    private var editMode = false

    private val reading = EditorReading(viewModelScope)
    private val accounts = EditorAccounts(
        accountRepository = accountRepository,
        creditCardRepository = creditCardRepository,
        shownBalances = shownBalancesUseCase,
        scope = viewModelScope,
    )

    @Composable
    override fun uiState(): EditQuickAddState = EditQuickAddState(
        type = type,
        amount = amount,
        initialTitle = initialTitle,
        currency = accounts.account?.asset?.code.orEmpty(),
        accountChoices = accounts.choices(type),
        account = accounts.account,
        toAccount = accounts.toAccount,
        creditCard = accounts.creditCard,
        categories = categories,
        mostUsedCategories = mostUsedCategories,
        category = category,
        canSave = quickAdd() != null,
        loaded = reading.loaded(),
    )

    override fun onEvent(event: EditQuickAddEvent) = reading.whenRead { handle(event) }

    private fun handle(event: EditQuickAddEvent) {
        when (event) {
            is EditQuickAddEvent.OnTypeChanged -> updateType(event.type)
            is EditQuickAddEvent.OnTitleChanged -> changed { title = event.title }
            is EditQuickAddEvent.OnAmountChanged -> changed { amount = event.amount }
            is EditQuickAddEvent.OnPayWithChanged -> changed { accounts.payWith(event.account, event.creditCard) }
            is EditQuickAddEvent.OnToAccountChanged -> changed { accounts.toAccount = event.account }
            is EditQuickAddEvent.OnCategoryChanged -> changed { category = event.category }
            is EditQuickAddEvent.OnCreateCategory -> createCategory(event.data)
            is EditQuickAddEvent.OnEditCategory -> editCategory(event.category)
            is EditQuickAddEvent.OnCreateAccount -> createAccount(event.data)
            EditQuickAddEvent.OnSave -> save(closeScreen = true)
            EditQuickAddEvent.OnDelete -> delete()
        }
    }

    fun start(screen: EditQuickAddScreen) = reading.read(screen, showAgain = { initialTitle = title }) {
        val all = accountRepository.findAll()
        if (all.isEmpty()) {
            nav.back()
            return@read false
        }
        categories = categoryRepository.findAll().toImmutableList()
        accounts.readCreditCards()

        val quickAdd = screen.quickAddId?.let { quickAddRepository.findById(QuickAddId(it)) }
        editMode = quickAdd != null
        if (quickAdd != null) display(quickAdd, all) else displayNew(screen, all)
        mostUsedCategories = mostUsedCategoriesUseCase.mostUsed(type).toImmutableList()
        accounts.readBalances()
        true
    }

    private suspend fun display(quickAdd: QuickAdd, all: List<Account>) {
        id = quickAdd.id
        orderNum = quickAdd.orderNum
        type = quickAdd.type
        title = quickAdd.title?.value
        initialTitle = title
        accounts.show(all, quickAdd.account, quickAdd.toAccount, quickAdd.creditCard)
        category = quickAdd.category?.let { categoryRepository.findById(it) }
        amount = quickAdd.amount?.value ?: 0.0
    }

    private suspend fun displayNew(screen: EditQuickAddScreen, all: List<Account>) {
        id = QuickAddId(UUID.randomUUID())
        // After the others.
        orderNum = (quickAddRepository.findAll().maxOfOrNull { it.orderNum } ?: -1.0) + 1.0
        type = screen.type
        title = screen.title
        initialTitle = screen.title
        accounts.showNew(all, screen.type, screen.accountId, screen.toAccountId, screen.creditCardId)
        category = screen.categoryId?.let { categoryRepository.findById(CategoryId(it)) }
        amount = screen.amount ?: 0.0
    }

    private fun updateType(newType: TransactionType) {
        if (newType != type) accounts.changeType(newType)
        changed { type = newType }
        viewModelScope.launch {
            mostUsedCategories = mostUsedCategoriesUseCase.mostUsed(newType).toImmutableList()
        }
    }

    // A quick add already saved keeps every change at once.
    private fun changed(change: () -> Unit) {
        change()
        if (editMode) save(closeScreen = false)
    }

    // The button saves and closes; [changed] saves too, and stays open.
    private fun save(closeScreen: Boolean) {
        val quickAdd = quickAdd() ?: return
        accounts.refusal(type)?.let { why ->
            // Only the button says why: what's changed until then waits for the other account.
            if (closeScreen) viewModelScope.launch { userWrites.refuse(why) }
            return
        }
        // A double tap would save twice and go back twice.
        if (closeScreen && closingSave?.isActive == true) return
        val job = viewModelScope.launch {
            // It saves on every keystroke: one save at a time, in order, so a slow one can't land last.
            val saved = saveMutex.withLock {
                userWrites.save(R.string.msg_change_not_saved, byButton = closeScreen) {
                    quickAddRepository.save(quickAdd)
                }
            }
            if (saved && closeScreen) nav.back()
        }
        if (closeScreen) closingSave = job
    }

    private var closingSave: Job? = null
    private val saveMutex = Mutex()

    /**
     * The quick add the form describes, or null while it's incomplete, but for the account a transfer goes to:
     * [save] says when that's missing.
     */
    private fun quickAdd(): QuickAdd? = either {
        QuickAdd(
            id = ensureNotNull(id) { "No quick add" },
            type = type,
            account = ensureNotNull(accounts.account) { "No account" }.id,
            toAccount = accounts.toAccount?.id.takeIf { type == TransactionType.TRANSFER },
            // None: it's entered each time.
            amount = PositiveDouble.from(amount).getOrNull(),
            category = category?.id,
            title = title?.let(NotBlankTrimmedString::from)?.getOrNull(),
            creditCard = accounts.creditCard?.id,
            orderNum = orderNum,
        )
    }.getOrNull()

    private fun delete() {
        val deleted = id ?: return
        // At once: a second tap would go back twice, and a late change would save it again.
        id = null
        viewModelScope.launch {
            // After the saves still under way, or one of them would bring it back.
            val done = saveMutex.withLock {
                userWrites.run(R.string.msg_change_not_saved) { deleteWithUndo.quickAdd(deleted) }
            }
            if (done) {
                nav.back()
            } else {
                id = deleted
            }
        }
    }

    private fun createCategory(data: CreateCategoryData) {
        viewModelScope.launch {
            categoryCreator.createCategory(data) {
                categories = categoryRepository.findAll().toImmutableList()
                changed { category = it }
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

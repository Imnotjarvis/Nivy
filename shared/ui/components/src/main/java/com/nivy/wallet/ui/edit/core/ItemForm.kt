package com.nivy.wallet.ui.edit.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.domain.usecase.category.MostUsedCategoriesUseCase
import com.nivy.navigation.Navigation
import com.nivy.ui.R
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.CategoryCreator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject

/** What an [ItemForm] needs of the app. */
class ItemFormNeeds @Inject constructor(
    val accountRepository: AccountRepository,
    val categoryRepository: CategoryRepository,
    val creditCardRepository: CreditCardRepository,
    val mostUsedCategories: MostUsedCategoriesUseCase,
    val shownBalances: ShownBalancesUseCase,
    val categoryCreator: CategoryCreator,
    val accountCreator: AccountCreator,
    val nav: Navigation,
    val userWrites: UserWrites,
)

/**
 * The form a planned payment's and a quick add's editor share, in its view model's [scope]: what both items
 * have, how it's read, changed, saved and deleted. An item already saved is saved on every change; a new one
 * when its button is pressed. What only one of them has is its editor's own, changed with [change].
 *
 * @param item the item the form describes, or null while it's incomplete, but for the account a transfer goes
 * to: the button says when that's missing.
 */
@Stable
class ItemForm<Item : Any>(
    private val needs: ItemFormNeeds,
    private val scope: CoroutineScope,
    private val item: () -> Item?,
    private val saveItem: suspend (Item) -> Unit,
    private val deleteItem: suspend (UUID) -> Unit,
) {
    /** The item's; null once it's deleted. */
    var id: UUID? = null
        private set
    var type by mutableStateOf(TransactionType.EXPENSE)
        private set
    var title: String? = null
        private set
    var amount by mutableDoubleStateOf(0.0)
        private set
    var category by mutableStateOf<Category?>(null)
        private set
    private var initialTitle by mutableStateOf<String?>(null)
    private var categories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private var mostUsedCategories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private var isSaved = false

    val accounts = EditorAccounts(
        accountRepository = needs.accountRepository,
        creditCardRepository = needs.creditCardRepository,
        shownBalances = needs.shownBalances,
        scope = scope,
    )
    private val reading = EditorReading(scope)
    private val saveMutex = Mutex()
    private var closingSave: Job? = null

    @Composable
    fun state() = ItemFormState(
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
        canSave = item() != null,
        loaded = reading.loaded(),
    )

    fun onEvent(event: ItemFormEvent) = reading.whenRead { handle(event) }

    private fun handle(event: ItemFormEvent) {
        when (event) {
            is ItemFormEvent.OnTypeChanged -> changeType(event.type)
            is ItemFormEvent.OnTitleChanged -> changed { title = event.title }
            is ItemFormEvent.OnAmountChanged -> changed { amount = event.amount }
            is ItemFormEvent.OnPayWithChanged -> changed { accounts.payWith(event.account, event.creditCard) }
            is ItemFormEvent.OnToAccountChanged -> changed { accounts.toAccount = event.account }
            is ItemFormEvent.OnCategoryChanged -> changed { category = event.category }
            is ItemFormEvent.OnCreateCategory -> scope.launch {
                needs.categoryCreator.createCategory(event.data) {
                    readCategories()
                    changed { category = it }
                }
            }
            is ItemFormEvent.OnEditCategory -> scope.launch {
                needs.categoryCreator.editCategory(event.category) { readCategories() }
            }
            is ItemFormEvent.OnCreateAccount -> scope.launch {
                needs.accountCreator.createAccount(event.data) { accounts.onAccountCreated() }
            }
            ItemFormEvent.OnSave -> save(closeScreen = true)
            ItemFormEvent.OnDelete -> delete()
        }
    }

    /**
     * Reads the item [screen] opens on with [show], given every account, which says whether it's one already
     * saved. Without an account the editor closes.
     */
    fun start(screen: Any, show: suspend (List<Account>) -> Boolean) =
        reading.read(screen, showAgain = { initialTitle = title }) {
            val all = needs.accountRepository.findAll()
            if (all.isEmpty()) {
                needs.nav.back()
                return@read false
            }
            readCategories()
            accounts.readCreditCards()
            isSaved = show(all)
            readMostUsed()
            accounts.readBalances()
            true
        }

    /** Shows an item, but for its [accounts]. */
    fun show(id: UUID, type: TransactionType, title: String?, amount: Double?, category: UUID?) {
        this.id = id
        this.type = type
        this.title = title
        initialTitle = title
        this.amount = amount ?: 0.0
        this.category = categories.find { it.id.value == category }
    }

    private suspend fun readCategories() {
        categories = needs.categoryRepository.findAll().toImmutableList()
    }

    private suspend fun readMostUsed() {
        mostUsedCategories = needs.mostUsedCategories.mostUsed(type).toImmutableList()
    }

    private fun changeType(newType: TransactionType) {
        if (newType != type) accounts.changeType(newType)
        changed { type = newType }
        scope.launch { readMostUsed() }
    }

    /** Does [change] to what the item has of its own, once it's read. */
    fun change(change: () -> Unit) = reading.whenRead { changed(change) }

    private fun changed(change: () -> Unit) {
        change()
        if (isSaved) save(closeScreen = false)
    }

    // The button saves and closes; [changed] saves too, and stays open.
    private fun save(closeScreen: Boolean) {
        val item = item() ?: return
        accounts.refusal(type)?.let { why ->
            // Only the button says why: what's changed until then waits for the other account.
            if (closeScreen) scope.launch { needs.userWrites.refuse(why) }
            return
        }
        // A double tap would save twice and go back twice.
        if (closeScreen && closingSave?.isActive == true) return

        val job = scope.launch {
            // It saves on every keystroke: one save at a time, in order, so a slow one can't land last.
            val saved = saveMutex.withLock {
                needs.userWrites.save(R.string.msg_change_not_saved, byButton = closeScreen) { saveItem(item) }
            }
            if (saved && closeScreen) needs.nav.back()
        }
        if (closeScreen) closingSave = job
    }

    private fun delete() {
        val deleted = id ?: return
        // At once: a second tap would go back twice, and a late change would save it again.
        id = null
        scope.launch {
            // After the saves still under way, or one of them would bring it back.
            val done = saveMutex.withLock {
                needs.userWrites.run(R.string.msg_change_not_saved) { deleteItem(deleted) }
            }
            if (done) needs.nav.back() else id = deleted
        }
    }
}

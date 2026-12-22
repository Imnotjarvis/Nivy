package com.nivy.main

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivy.base.SaveHaptics
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.QuickAdd
import com.nivy.data.model.TransactionId
import com.nivy.data.model.getFromValue
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.QuickAddRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.planned.AutoPaid
import com.nivy.domain.usecase.planned.AutomaticPaymentsUseCase
import com.nivy.domain.usecase.quickadd.QuickAddUseCase
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import com.nivy.ui.R
import com.nivy.wallet.MainScreenState
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.model.MainTab
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.model.CreateAccountData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What a quick add just saved: the transaction, to take back, and what it was. */
data class QuickAdded(val transaction: TransactionId, val quickAdd: QuickAdd, val value: PositiveValue)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val mainScreenState: MainScreenState,
    private val accountCreator: AccountCreator,
    private val currencyRepository: CurrencyRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val quickAddRepository: QuickAddRepository,
    private val quickAddUseCase: QuickAddUseCase,
    private val automaticPaymentsUseCase: AutomaticPaymentsUseCase,
    private val userWrites: UserWrites,
    private val saveHaptics: SaveHaptics,
    private val nav: Navigation,
) : ViewModel() {

    /** The quick adds the add menu shows, in their order. */
    var quickAdds by mutableStateOf<ImmutableList<QuickAdd>>(persistentListOf())
        private set

    /** The accounts and categories the quick adds show. */
    var baseData by mutableStateOf(AppBaseData("", persistentListOf(), persistentListOf()))
        private set

    /** The quick add whose amount is being entered, as it has none of its own. */
    var amountAsked by mutableStateOf<QuickAdd?>(null)
        private set

    /** What the last quick add saved, while it can still be taken back. */
    var added by mutableStateOf<QuickAdded?>(null)
        private set

    /** The automatic planned payments just added, while they can still be taken back. */
    var autoAdded by mutableStateOf<ImmutableList<AutoPaid>?>(null)
        private set

    private var undoShown: Job? = null
    private var addingDue: Job? = null

    /** Again on coming back to the main screen: the quick adds may have changed meanwhile. */
    fun start() {
        viewModelScope.launch {
            val baseCurrency = currencyRepository.getBaseCurrency().code
            baseData = AppBaseData(
                baseCurrency = baseCurrency,
                accounts = accountRepository.findAll().toImmutableList(),
                categories = categoryRepository.findAll().toImmutableList(),
            )
            quickAdds = quickAddRepository.findAll().toImmutableList()
        }
    }

    fun selectTab(tab: MainTab) {
        mainScreenState.selectTab(tab)
    }

    fun createAccount(data: CreateAccountData) {
        viewModelScope.launch {
            accountCreator.createAccount(data) {}
        }
    }

    /** Adds [quickAdd] now; one without an amount asks for it first. */
    fun quickAdd(quickAdd: QuickAdd) {
        if (quickAdd.amount == null) amountAsked = quickAdd else add(quickAdd, amount = null)
    }

    /** The amount entered for the quick add that asked for it. */
    fun enterAmount(amount: Double) {
        val quickAdd = amountAsked ?: return
        amountAsked = null
        PositiveDouble.from(amount).getOrNull()?.let { add(quickAdd, it) }
    }

    fun dismissAmount() {
        amountAsked = null
    }

    /** Opens the transaction editor filled in with [quickAdd], to change it before it's saved. */
    fun edit(quickAdd: QuickAdd, amount: PositiveDouble? = null) {
        nav.navigateTo(
            EditTransactionScreen(
                initialTransactionId = null,
                type = quickAdd.type,
                accountId = quickAdd.account.value,
                categoryId = quickAdd.category?.value,
                toAccountId = quickAdd.toAccount?.value,
                title = quickAdd.title?.value,
                amount = (quickAdd.amount ?: amount)?.value,
                creditCardId = quickAdd.creditCard?.value,
            )
        )
    }

    /**
     * Adds the automatic planned payments that have come due, as the app opens or comes back, and
     * tells which, to take back. One run at a time: the next adds what this one left.
     */
    fun addAutomaticPayments() {
        if (addingDue?.isActive == true) return
        addingDue = viewModelScope.launch {
            var paid = emptyList<AutoPaid>()
            userWrites.run(R.string.msg_change_not_saved) { paid = automaticPaymentsUseCase.addDue() }
            if (paid.isNotEmpty()) showUndo(paid.toImmutableList())
        }
    }

    /**
     * Takes back what the message offers to: what the last quick add saved, or the automatic planned
     * payments just added, which are due again.
     */
    fun undo() {
        val quick = added
        val automatic = autoAdded
        hideUndo()
        viewModelScope.launch {
            userWrites.run(R.string.msg_change_not_saved) {
                quick?.let { quickAddUseCase.undo(it.transaction) }
                automatic?.let { automaticPaymentsUseCase.undo(it) }
            }
        }
    }

    private fun add(quickAdd: QuickAdd, amount: PositiveDouble?) {
        viewModelScope.launch {
            var saved: QuickAdded? = null
            val wrote = userWrites.run(R.string.msg_transaction_not_saved) {
                saved = quickAddUseCase.add(quickAdd, amount)?.let { QuickAdded(it.id, quickAdd, it.getFromValue()) }
            }
            val done = saved
            when {
                !wrote -> saveHaptics.ended(saved = false)
                // A transfer between currencies without a rate: the editor asks for one.
                done == null -> edit(quickAdd, amount)
                else -> {
                    saveHaptics.ended(saved = true)
                    showUndo(done)
                }
            }
        }
    }

    // One message at a time: the latest replaces the other.
    private fun showUndo(quickAdded: QuickAdded) {
        hideUndo()
        added = quickAdded
        undoShown = viewModelScope.launch {
            delay(UndoShownMillis)
            added = null
        }
    }

    private fun showUndo(paid: ImmutableList<AutoPaid>) {
        hideUndo()
        autoAdded = paid
        undoShown = viewModelScope.launch {
            delay(AutoUndoShownMillis)
            autoAdded = null
        }
    }

    private fun hideUndo() {
        undoShown?.cancel()
        added = null
        autoAdded = null
    }

    private companion object {
        // Long enough to read it and reach Undo; longer for what was added without a tap, as the
        // app opens, when it's least expected.
        const val UndoShownMillis = 5_000L
        const val AutoUndoShownMillis = 8_000L
    }
}

package com.nivy.onboarding.viewmodel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.base.Toaster
import com.nivy.base.model.Theme
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.data.DeleteAllDataUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyAmountsUseCase
import com.nivy.navigation.ImportScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.OnboardingScreen
import com.nivy.onboarding.OnboardingDetailState
import com.nivy.onboarding.OnboardingEvent
import com.nivy.onboarding.OnboardingState
import com.nivy.onboarding.StarterData
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import com.nivy.wallet.data.model.AccountBalance
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.CategoryCreator
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import com.nivy.wallet.domain.logic.notification.TransactionReminderScheduler
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

private val SplashDuration = 1.seconds

/**
 * The first-start pages, one step after the other: the splash, the welcome, a new wallet or a backup to
 * restore, and the currency; then a new wallet's accounts and categories, while a restored one has its
 * own. Home comes last.
 */
@Stable
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val nav: Navigation,
    private val appPreferences: AppPreferences,
    private val accountBalanceUseCase: AccountBalanceUseCase,
    private val categoryCreator: CategoryCreator,
    private val categoryRepository: CategoryRepository,
    private val accountCreator: AccountCreator,
    private val accountRepository: AccountRepository,
    private val baseCurrencyAmountsUseCase: BaseCurrencyAmountsUseCase,
    private val transactionReminderScheduler: TransactionReminderScheduler,
    private val starterData: StarterData,
    private val deleteAllDataUseCase: DeleteAllDataUseCase,
    private val dispatchers: DispatchersProvider,
    private val toaster: Toaster,
    private val userWrites: UserWrites,
) : ComposeViewModel<OnboardingDetailState, OnboardingEvent>() {

    private val _state = mutableStateOf(OnboardingState.SPLASH)
    val state: State<OnboardingState> = _state

    private var currency by mutableStateOf(NivyCurrency.getDefault())
    private var accounts by mutableStateOf<ImmutableList<AccountBalance>>(persistentListOf())
    private var accountSuggestions by mutableStateOf<ImmutableList<CreateAccountData>>(persistentListOf())
    private var accountModalData by mutableStateOf<AccountModalData?>(null)
    private var savingAccount: Job? = null
    private var categories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private var categorySuggestions by mutableStateOf<ImmutableList<CreateCategoryData>>(persistentListOf())

    // The user restored their data with an import, rather than starting fresh: the currency step
    // then finishes onboarding, and going back from it deletes the import, once it's asked ([askingToDelete]).
    private var restoredFromImport = false
    private var askingToDelete by mutableStateOf(false)

    // The currency step stays on screen until the import is gone: Back and a currency do nothing meanwhile.
    private var deletingImport = false

    private var systemDarkMode = false

    // The accounts whose currency nobody chose: the starter ones, and those a CSV file gave none. They
    // were made in the base currency, and follow it each time it's chosen, until they're edited.
    private var followingBase = emptySet<AccountId>()

    // The change of base currency, which can have the rates to download first, and the one it's to.
    private var currencyChange: Job? = null
    private var changingTo: NivyCurrency? = null

    @Composable
    override fun uiState(): OnboardingDetailState {
        // What's typed in the account's dialog goes with the page, as when the phone is turned: the dialog goes
        // too, rather than come back as it opened.
        DisposableEffect(Unit) {
            onDispose { accountModalData = null }
        }

        return OnboardingDetailState(
            currency = currency,
            accounts = accounts,
            accountSuggestions = accountSuggestions,
            accountModalData = accountModalData,
            categories = categories,
            categorySuggestions = categorySuggestions,
            askingToDelete = askingToDelete,
        )
    }

    fun start(isSystemDarkMode: Boolean) {
        systemDarkMode = isSystemDarkMode
        viewModelScope.launch {
            initiateSettings()
            if (_state.value == OnboardingState.SPLASH) {
                delay(SplashDuration)
                _state.value = OnboardingState.WELCOME
            }
        }
    }

    private suspend fun initiateSettings() {
        val defaultCurrency = NivyCurrency.getDefault()
        currency = savedCurrency() ?: defaultCurrency

        if (appPreferences.settings() == null) {
            val settings = AppSettings(
                theme = if (systemDarkMode) Theme.DARK else Theme.LIGHT,
                baseCurrency = defaultCurrency.code,
                // The savings goal: none until the user sets one, in Budgets.
                bufferAmount = 0.0,
            )
            save { appPreferences.saveSettings(settings) }
        }
    }

    /** The base currency already saved, e.g. by a restored backup. */
    private suspend fun savedCurrency(): NivyCurrency? =
        appPreferences.settings()?.baseCurrency?.let(NivyCurrency::fromCode)

    // Back goes one step back. The screen doesn't send it on the welcome step, where back leaves the
    // app, and it does nothing on the splash.
    fun onBack() {
        if (deletingImport) return
        when (_state.value) {
            OnboardingState.SPLASH, OnboardingState.WELCOME -> {}
            OnboardingState.CHOOSE_PATH -> _state.value = OnboardingState.WELCOME
            OnboardingState.CURRENCY -> if (restoredFromImport) {
                // Let go on, the change would end onboarding under the question.
                currencyChange?.cancel()
                askingToDelete = true
            } else {
                _state.value = OnboardingState.CHOOSE_PATH
            }
            OnboardingState.ACCOUNTS -> _state.value = OnboardingState.CURRENCY
            OnboardingState.CATEGORIES -> _state.value = OnboardingState.ACCOUNTS
        }
    }

    private suspend fun deleteImport() {
        // Closed meanwhile, as onboarding ended under it.
        if (!askingToDelete) return
        askingToDelete = false
        deletingImport = true
        // Stopped while it's saved, the change is saved whole first.
        currencyChange?.cancelAndJoin()
        val deleted = save { deleteAllDataUseCase() }
        deletingImport = false
        if (!deleted) return
        nav.resetBackStack()
        nav.navigateTo(OnboardingScreen)
        restoredFromImport = false
        followingBase = emptySet()
        start(systemDarkMode)
        _state.value = OnboardingState.WELCOME
    }

    override fun onEvent(event: OnboardingEvent) {
        viewModelScope.launch {
            when (event) {
                OnboardingEvent.GetStarted -> _state.value = OnboardingState.CHOOSE_PATH
                OnboardingEvent.StartImport -> nav.navigateTo(ImportScreen(launchedFromOnboarding = true))
                OnboardingEvent.StartFresh -> _state.value = OnboardingState.CURRENCY
                is OnboardingEvent.SetBaseCurrency -> setBaseCurrency(event.baseCurrency)
                is OnboardingEvent.OnAccountModalData -> accountModalData = event.data
                is OnboardingEvent.CreateAccount -> createAccount(event.data)
                is OnboardingEvent.EditAccount -> editAccount(event.account, event.newBalance)
                OnboardingEvent.DeleteImport -> deleteImport()
                OnboardingEvent.KeepImport -> askingToDelete = false
                OnboardingEvent.OnAddAccountsDone -> showCategories()
                OnboardingEvent.OnAddAccountsSkip -> skipAccounts()
                is OnboardingEvent.CreateCategory -> categoryCreator.createCategory(event.data) { loadCategories() }
                is OnboardingEvent.EditCategory ->
                    categoryCreator.editCategory(event.updatedCategory) { loadCategories() }
                OnboardingEvent.OnAddCategoriesDone -> finish()
                OnboardingEvent.OnAddCategoriesSkip -> skipCategories()
            }
        }
    }

    fun importSkip() {
        _state.value = OnboardingState.CURRENCY
    }

    /**
     * [currencyStated] is what a CSV file says of its accounts' currencies (ImportResult): null for a
     * backup or Cashew's file, which give every account its own.
     */
    fun importFinished(success: Boolean, currencyStated: Map<AccountId, Boolean>? = null) {
        if (currencyStated != null) {
            followingBase += currencyStated.filterValues { !it }.keys
            followingBase -= currencyStated.filterValues { it }.keys
        } else if (success) {
            followingBase = emptySet()
        }
        if (!success) return
        restoredFromImport = true
        viewModelScope.launch {
            // A restored backup brings its base currency: offer that rather than the device's.
            savedCurrency()?.let { currency = it }
        }
        _state.value = OnboardingState.CURRENCY
    }

    private suspend fun setBaseCurrency(chosen: NivyCurrency) {
        if (deletingImport) return
        // Tapped again while the rates download, it's the change already under way; another one takes its place.
        if (currencyChange?.isActive == true && chosen == changingTo) return
        currencyChange?.cancel()
        changingTo = chosen
        // What a restored wallet holds in its own currency, as its budgets, is converted, or there's no rate
        // for it.
        val change = viewModelScope.async {
            save {
                val missingRate = baseCurrencyAmountsUseCase.changeBaseCurrency(
                    to = AssetCode.unsafe(chosen.code),
                    following = followingBase,
                )
                // Stopped while it's saved, the change is saved whole, and this isn't said again.
                withContext(NonCancellable) {
                    missingRate?.let { toaster.show(R.string.msg_amounts_not_converted, it.from.code, it.to.code) }
                }
            }
        }
        currencyChange = change
        val saved = change.await()
        if (!saved) return
        currency = chosen
        if (restoredFromImport) {
            finish()
        } else {
            loadAccounts()
            accountSuggestions = starterData.accountSuggestions(chosen.code)
            _state.value = OnboardingState.ACCOUNTS
        }
    }

    private suspend fun loadAccounts() {
        accounts = accountRepository.findAll().map {
            AccountBalance(account = it, balance = accountBalanceUseCase.balance(account = it).balance.toDouble())
        }.toImmutableList()
    }

    private suspend fun createAccount(data: CreateAccountData) {
        val before = accounts.map { it.account.id }.toSet()
        accountCreator.createAccount(data) {
            loadAccounts()
            // One of the suggestions, tapped: nobody chose its currency.
            if (data in accountSuggestions) followingBase += accounts.map { it.account.id } - before
        }
    }

    // The dialog closes once its account is saved: not written, it stays open as typed. A second tap on Save,
    // while the first one's save runs or as it closes the dialog, does nothing.
    private fun editAccount(account: Account, newBalance: Double) {
        val dialog = accountModalData?.id
        if (dialog == null || savingAccount?.isActive == true) return
        savingAccount = viewModelScope.launch {
            accountCreator.editAccount(account, newBalance, creditCards = null) {
                // Closed meanwhile, with another open since, it's not that one that closes.
                if (accountModalData?.id == dialog) accountModalData = null
                followingBase -= account.id
                loadAccounts()
            }
        }
    }

    private suspend fun skipAccounts() {
        // Skipping again after going back must not add Cash and Bank a second time.
        val noAccounts = accountRepository.findAll().isEmpty()
        if (noAccounts && !save { followingBase += starterData.preloadAccounts().map { it.id } }) return
        showCategories()
    }

    private suspend fun showCategories() {
        loadCategories()
        categorySuggestions = starterData.categorySuggestions()
        _state.value = OnboardingState.CATEGORIES
    }

    private suspend fun loadCategories() {
        categories = categoryRepository.findAll().toImmutableList()
    }

    private suspend fun skipCategories() {
        // The starter categories first: a process closed meanwhile would leave a wallet with no
        // categories and onboarding done. Skipping again, after its end couldn't be saved, must not add
        // them a second time.
        val noCategories = categoryRepository.findAll().isEmpty()
        if (noCategories && !save { starterData.preloadCategories() }) return
        finish()
    }

    private suspend fun finish() {
        if (!save { appPreferences.setOnboardingCompleted(true) }) return
        nav.resetBackStack()
        nav.navigateTo(MainScreen)
        withContext(dispatchers.io) {
            transactionReminderScheduler.scheduleReminder()
        }
        // Ready for a next time, after all the data is deleted.
        _state.value = OnboardingState.SPLASH
        restoredFromImport = false
        askingToDelete = false
        followingBase = emptySet()
    }

    // False when the phone refused, its storage full: a message says so, and the step stays as it is.
    private suspend fun save(write: suspend () -> Unit): Boolean =
        userWrites.run(R.string.msg_change_not_saved, write)
}

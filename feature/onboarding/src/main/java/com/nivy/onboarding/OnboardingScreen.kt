package com.nivy.onboarding

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nivy.data.model.Category
import com.nivy.design.utils.hideKeyboard
import com.nivy.wallet.data.model.AccountBalance
import com.nivy.onboarding.steps.OnboardingAccounts
import com.nivy.onboarding.steps.OnboardingCategories
import com.nivy.onboarding.steps.OnboardingSetCurrency
import com.nivy.onboarding.steps.OnboardingSplashWelcome
import com.nivy.onboarding.steps.OnboardingType
import com.nivy.onboarding.viewmodel.OnboardingViewModel
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import com.nivy.wallet.ui.theme.modal.DeleteModal
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import kotlinx.collections.immutable.ImmutableList
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler

@Composable
fun BoxWithConstraintsScope.OnboardingScreen() {
    val viewModel: OnboardingViewModel = viewModel()

    val state by viewModel.state
    val uiState = viewModel.uiState()

    val isSystemDarkTheme = isSystemInDarkTheme()
    LaunchedEffect(Unit) {
        viewModel.start(isSystemDarkMode = isSystemDarkTheme)
    }

    // Back goes to the previous step; on the welcome step it leaves the app.
    val view = LocalView.current
    BackHandler(enabled = state != OnboardingState.WELCOME) {
        // The keyboard of the currencies' search would push the question up over them.
        hideKeyboard(view)
        viewModel.onBack()
    }

    UI(
        onboardingState = state,
        currency = uiState.currency,

        accountSuggestions = uiState.accountSuggestions,
        accounts = uiState.accounts,
        accountModalData = uiState.accountModalData,

        categorySuggestions = uiState.categorySuggestions,
        categories = uiState.categories,

        askingToDelete = uiState.askingToDelete,

        onEvent = viewModel::onEvent

    )
}

@Composable
private fun BoxWithConstraintsScope.UI(
    onboardingState: OnboardingState,
    currency: NivyCurrency,

    accountSuggestions: ImmutableList<CreateAccountData>,
    accounts: ImmutableList<AccountBalance>,
    accountModalData: AccountModalData?,

    categorySuggestions: ImmutableList<CreateCategoryData>,
    categories: ImmutableList<Category>,

    askingToDelete: Boolean,

    onEvent: (OnboardingEvent) -> Unit = {}
) {
    when (onboardingState) {
        OnboardingState.SPLASH, OnboardingState.WELCOME -> {
            OnboardingSplashWelcome(
                onboardingState = onboardingState,
                onStart = { onEvent(OnboardingEvent.GetStarted) }
            )
        }

        OnboardingState.CHOOSE_PATH -> {
            OnboardingType(
                onStartImport = { onEvent(OnboardingEvent.StartImport) },
                onStartFresh = { onEvent(OnboardingEvent.StartFresh) }
            )
        }

        OnboardingState.CURRENCY -> {
            OnboardingSetCurrency(
                preselectedCurrency = currency,
                onSetCurrency = { onEvent(OnboardingEvent.SetBaseCurrency(it)) }
            )

            DeleteModal(
                title = stringResource(R.string.delete_import_question),
                description = stringResource(R.string.delete_import_description),
                visible = askingToDelete,
                dismiss = { onEvent(OnboardingEvent.KeepImport) },
                onDelete = { onEvent(OnboardingEvent.DeleteImport) },
            )
        }

        OnboardingState.ACCOUNTS -> {
            OnboardingAccounts(
                baseCurrency = currency.code,
                suggestions = accountSuggestions,
                accounts = accounts,
                accountModalData = accountModalData,

                onAccountModalData = { onEvent(OnboardingEvent.OnAccountModalData(it)) },
                onCreateAccount = { onEvent(OnboardingEvent.CreateAccount(it)) },
                onEditAccount = { account, newBalance ->
                    onEvent(
                        OnboardingEvent.EditAccount(
                            account,
                            newBalance
                        )
                    )
                },

                onDoneClick = { onEvent(OnboardingEvent.OnAddAccountsDone) },
                onSkip = { onEvent(OnboardingEvent.OnAddAccountsSkip) }
            )
        }

        OnboardingState.CATEGORIES -> {
            OnboardingCategories(
                suggestions = categorySuggestions,
                categories = categories,

                onCreateCategory = { onEvent(OnboardingEvent.CreateCategory(it)) },
                onEditCategory = { onEvent(OnboardingEvent.EditCategory(it)) },

                onDoneClick = { onEvent(OnboardingEvent.OnAddCategoriesDone) },
                onSkip = { onEvent(OnboardingEvent.OnAddCategoriesSkip) }
            )
        }
    }
}

package com.nivy.onboarding

import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData

sealed interface OnboardingEvent {

    data object GetStarted : OnboardingEvent
    data object StartImport : OnboardingEvent
    data object StartFresh : OnboardingEvent
    data class SetBaseCurrency(val baseCurrency: NivyCurrency) : OnboardingEvent

    /** Opens the dialog of an account on [data], or closes it with none. */
    data class OnAccountModalData(val data: AccountModalData?) : OnboardingEvent
    data class EditAccount(val account: Account, val newBalance: Double) : OnboardingEvent
    data class CreateAccount(val data: CreateAccountData) : OnboardingEvent

    /** The answers to the question that Back asks once something was imported: go back, or stay. */
    data object DeleteImport : OnboardingEvent
    data object KeepImport : OnboardingEvent
    data object OnAddAccountsDone : OnboardingEvent
    data object OnAddAccountsSkip : OnboardingEvent
    data class EditCategory(val updatedCategory: Category) : OnboardingEvent
    data class CreateCategory(val data: CreateCategoryData) : OnboardingEvent
    data object OnAddCategoriesDone : OnboardingEvent
    data object OnAddCategoriesSkip : OnboardingEvent
}

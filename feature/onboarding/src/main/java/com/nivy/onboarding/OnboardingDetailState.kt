package com.nivy.onboarding

import androidx.compose.runtime.Immutable
import com.nivy.data.model.Category
import com.nivy.wallet.data.model.AccountBalance
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import kotlinx.collections.immutable.ImmutableList

@Immutable
data class OnboardingDetailState(
    val currency: NivyCurrency,
    val accounts: ImmutableList<AccountBalance>,
    val accountSuggestions: ImmutableList<CreateAccountData>,
    // An account's dialog, or a new one's; null while it's closed.
    val accountModalData: AccountModalData?,
    val categories: ImmutableList<Category>,
    val categorySuggestions: ImmutableList<CreateCategoryData>,
    // Back, which deletes what was imported, asks first.
    val askingToDelete: Boolean,
)

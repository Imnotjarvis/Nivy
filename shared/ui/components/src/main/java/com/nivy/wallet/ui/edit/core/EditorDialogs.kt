package com.nivy.wallet.ui.edit.core

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CreditCard
import com.nivy.ui.R
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import com.nivy.wallet.ui.theme.modal.edit.AccountModal
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import com.nivy.wallet.ui.theme.modal.edit.CategoryModal
import com.nivy.wallet.ui.theme.modal.edit.CategoryModalData
import com.nivy.wallet.ui.theme.modal.edit.ChooseCategoryModal
import kotlinx.collections.immutable.ImmutableList

/** Which of the dialogs all the editors have is open, and what the open one was opened with. */
@Stable
open class OpenDialogs {
    /** The sheet of the account it's paid from, or an income is added to. */
    var payWith by mutableStateOf(false)

    /** The sheet of the account a transfer goes to. */
    var toAccount by mutableStateOf(false)
    var newAccount by mutableStateOf<AccountModalData?>(null)
    var chooseCategory by mutableStateOf(false)
    var editCategory by mutableStateOf<CategoryModalData?>(null)
    var changeType by mutableStateOf(false)
    var delete by mutableStateOf(false)
}

/**
 * The sheets the [account] of an item of [type], or its [creditCard], and the one a transfer goes to are
 * chosen on, each titled as its row, and over them the dialog that makes a new account.
 */
@Composable
fun BoxWithConstraintsScope.AccountSheets(
    open: OpenDialogs,
    type: TransactionType,
    accounts: ImmutableList<AccountChoice>,
    account: Account?,
    creditCard: CreditCard?,
    toAccount: Account?,
    onPayWith: (Account, CreditCard?) -> Unit,
    onToAccount: (Account) -> Unit,
    onCreateAccount: (CreateAccountData) -> Unit,
    charge: CardCharge? = null,
    onMoveCharge: (months: Int) -> Unit = {},
) {
    val onAddAccount = {
        open.newAccount = AccountModalData(
            account = null,
            baseCurrency = account?.asset?.code.orEmpty(),
            balance = 0.0,
        )
    }

    AccountSheet(
        visible = open.payWith,
        title = accountLabel(type),
        accounts = accounts,
        account = account,
        creditCard = creditCard,
        charge = charge,
        onChoose = onPayWith,
        onMoveCharge = onMoveCharge,
        onAddAccount = onAddAccount,
        dismiss = { open.payWith = false },
    )

    AccountSheet(
        visible = open.toAccount,
        title = stringResource(R.string.to),
        accounts = remember(accounts) { accounts.withoutCards() },
        account = toAccount,
        onChoose = { chosen, _ -> onToAccount(chosen) },
        onAddAccount = onAddAccount,
        dismiss = { open.toAccount = false },
    )

    AccountModal(
        modal = open.newAccount,
        onCreateAccount = onCreateAccount,
        onEditAccount = { _, _, _ -> },
        dismiss = { open.newAccount = null },
    )
}

/**
 * The dialog an item's [category] is chosen in, and over it the one that makes a category or changes one.
 * [afterChoice] runs once one is chosen, or none; a new one closes both.
 */
@Composable
fun BoxWithConstraintsScope.CategoryDialogs(
    open: OpenDialogs,
    category: Category?,
    categories: ImmutableList<Category>,
    mostUsed: ImmutableList<Category>,
    onChoose: (Category?) -> Unit,
    onCreate: (CreateCategoryData) -> Unit,
    onEdit: (Category) -> Unit,
    afterChoice: () -> Unit,
) {
    ChooseCategoryModal(
        visible = open.chooseCategory,
        initialCategory = category,
        categories = categories,
        mostUsed = mostUsed,
        showCategoryModal = { open.editCategory = CategoryModalData(it) },
        onCategoryChanged = {
            onChoose(it)
            // Taking the chosen one away leaves the dialog open, to choose another.
            if (it != null || category == null) afterChoice()
        },
        dismiss = { open.chooseCategory = false },
    )

    CategoryModal(
        modal = open.editCategory,
        onCreateCategory = {
            onCreate(it)
            open.chooseCategory = false
        },
        onEditCategory = onEdit,
        dismiss = { open.editCategory = null },
    )
}

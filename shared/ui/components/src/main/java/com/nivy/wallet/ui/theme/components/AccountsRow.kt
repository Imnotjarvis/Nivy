package com.nivy.wallet.ui.theme.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.nivy.data.model.Account
import com.nivy.ui.R
import com.nivy.wallet.ui.edit.core.EditorChip

/** The accounts a dialog picks one from, all of them in sight, with Add account after the last. */
@Composable
@Suppress("ParameterNaming")
fun AccountsRow(
    accounts: List<Account>,
    selectedAccount: Account?,
    onSelectedAccountChanged: (Account) -> Unit,
    modifier: Modifier = Modifier,
    childrenTestTag: String? = null,
    onAddNewAccount: () -> Unit,
) {
    ListItemFlowRow(modifier) {
        accounts.forEach { account ->
            ListItem(
                modifier = Modifier.testTag(childrenTestTag ?: "account"),
                icon = account.icon?.id,
                defaultIcon = R.drawable.ic_custom_account_s,
                text = account.name.value,
                selected = account == selectedAccount,
            ) {
                onSelectedAccountChanged(account)
            }
        }

        EditorChip(
            text = stringResource(R.string.add_account),
            icon = R.drawable.ic_plus,
            onClick = onAddNewAccount,
        )
    }
}

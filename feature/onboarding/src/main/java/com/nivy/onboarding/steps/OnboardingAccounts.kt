package com.nivy.onboarding.steps

import com.nivy.design.system.colors.headerTintOver
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import com.nivy.design.system.shapes.PillShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Account
import com.nivy.wallet.data.model.AccountBalance
import com.nivy.ui.R
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.design.system.colors.Orange
import com.nivy.wallet.ui.theme.components.ItemIconMDefaultIcon
import com.nivy.design.system.colors.readableOn
import com.nivy.wallet.ui.theme.modal.edit.AccountModal
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import com.nivy.wallet.ui.theme.wallet.figureAndCode
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.format
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.colors.accountColor
import com.nivy.design.system.colors.onTint
import com.nivy.design.system.typography.numberTitleLarge

@Composable
internal fun BoxWithConstraintsScope.OnboardingAccounts(
    baseCurrency: String,

    suggestions: List<CreateAccountData>,
    accounts: List<AccountBalance>,

    onCreateAccount: (CreateAccountData) -> Unit = { },
    onEditAccount: (Account, Double) -> Unit = { _, _ -> },

    onSkip: () -> Unit = {},
    onDoneClick: () -> Unit = {}
) {
    var accountModalData: AccountModalData? by remember { mutableStateOf(null) }

    AddStep(
        title = stringResource(R.string.add_accounts),
        picture = painterResource(R.drawable.onboarding_illustration_accounts),
        step = 2,
        stepColor = Orange,
        last = false,
        added = accounts.map { it.account.name.value },
        suggestions = suggestions.associate { it.name to { onCreateAccount(it) } },
        onAddNew = {
            accountModalData = AccountModalData(
                account = null,
                baseCurrency = baseCurrency,
                balance = 0.0,
                creditCards = null,
            )
        },
        onSkip = onSkip,
        onNext = onDoneClick,
    ) {
        for (account in accounts) {
            AccountCard(account) {
                accountModalData = AccountModalData(
                    account = account.account,
                    baseCurrency = baseCurrency,
                    balance = account.balance,
                    // Cards come later, from the account's screen.
                    creditCards = null,
                    autoFocusKeyboard = false
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    AccountModal(
        modal = accountModalData,
        onCreateAccount = onCreateAccount,
        onEditAccount = { account, balance, _ -> onEditAccount(account, balance) },
        dismiss = {
            accountModalData = null
        }
    )
}

@Composable
private fun AccountCard(
    accountBalance: AccountBalance,
    onClick: () -> Unit
) {
    val account = accountBalance.account
    // A tint of the account's color, stronger on dark themes, and the color itself, deepened or
    // lightened until it reads on it.
    val color = accountColor(account.color.value)
    val headerColor = color.headerTintOver(MaterialTheme.colorScheme.surface)
    val secondary = color.onTint(headerColor)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(MaterialTheme.shapes.large)
            .background(headerColor, MaterialTheme.shapes.large)
            .clickable {
                onClick()
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        ItemIconMDefaultIcon(
            modifier = Modifier
                .padding(vertical = 16.dp)
                .background(secondary, PillShape),
            iconName = account.icon?.id,
            defaultIcon = R.drawable.ic_custom_account_m,
            tint = headerColor
        )

        Spacer(Modifier.width(20.dp))

        Column {
            Text(
                text = account.name.value,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = secondary,
                    fontWeight = FontWeight.ExtraBold
                )
            )

            Text(
                text = figureAndCode(
                    accountBalance.balance.format(account.asset.code, AmountKind.Balance),
                    account.asset.code
                ),
                style = MaterialTheme.typography.numberTitleLarge.copy(color = readableOn(headerColor)),
            )
        }

        Spacer(Modifier.width(24.dp))
    }
}

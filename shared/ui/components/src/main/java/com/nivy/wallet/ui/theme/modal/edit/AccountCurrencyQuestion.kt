package com.nivy.wallet.ui.theme.modal.edit

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.theme.modal.QuestionModal
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.keptAmount
import com.nivy.wallet.utils.showsAsZero

/**
 * Asks before the account of [modal] is saved in another [currency] than its own: its amounts keep their
 * numbers, as the balance its dialog opened with shows, whatever was typed over it since.
 */
@Composable
internal fun BoxWithConstraintsScope.AccountCurrencyQuestion(
    modal: AccountModalData?,
    currency: String,
    visible: Boolean,
    dismiss: () -> Unit,
    onConfirm: () -> Unit,
) = QuestionModal(
    title = stringResource(R.string.account_change_currency_question),
    description = modal?.let { whatChanges(it, currency) }.orEmpty(),
    buttonText = stringResource(R.string.account_change_currency),
    visible = visible,
    dismiss = dismiss,
    onConfirm = onConfirm,
)

@Composable
@ReadOnlyComposable
private fun whatChanges(modal: AccountModalData, currency: String): String? {
    val account = modal.account ?: return null
    val name = account.name.value
    val before = account.asset.code
    val amounts = if (modal.balance.showsAsZero(NivyCurrency.fromCode(before))) {
        stringResource(R.string.account_changes_currency_no_balance, name, currency, before)
    } else {
        stringResource(
            R.string.account_changes_currency,
            name,
            keptAmount(modal.balance, before, AmountKind.Balance),
            keptAmount(modal.balance, currency, AmountKind.Balance),
        )
    }
    val atRate = modal.loanCurrencies.any { it != currency }
    return if (atRate) {
        "$amounts ${stringResource(R.string.account_changes_currency_loan_payments)}"
    } else {
        amounts
    }
}

package com.nivy.wallet.ui.theme.modal

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.nivy.data.model.Account
import com.nivy.ui.R
import com.nivy.wallet.utils.unbroken

/**
 * A loan, or with [isPayment] one of its payments, about to move to an [account] in another currency than its
 * own, [currency]: its [amount] keeps its number, and is hidden here while its form hides it. With [atRate],
 * the payment, or some of the loan's, count toward the loan at today's rate from then on.
 */
@Immutable
data class LoanAccountChange(
    val account: Account,
    val amount: Double,
    val currency: String,
    val isAmountHidden: Boolean,
    val isPayment: Boolean,
    val atRate: Boolean,
)

/** Asks before a [change] of a loan's or a payment's account that gives it another currency; closed without one. */
@Composable
fun BoxWithConstraintsScope.LoanAccountQuestion(
    change: LoanAccountChange?,
    dismiss: () -> Unit,
    onConfirm: () -> Unit,
) = QuestionModal(
    title = stringResource(R.string.loan_change_account_question),
    description = change?.let { whatChanges(it) }.orEmpty(),
    buttonText = stringResource(R.string.loan_change_account),
    visible = change != null,
    dismiss = dismiss,
    onConfirm = onConfirm,
)

@Composable
@ReadOnlyComposable
private fun whatChanges(change: LoanAccountChange): String {
    val newCurrency = change.account.asset.code
    val text = when {
        change.isPayment && change.atRate -> R.string.loan_payment_changes_currency_at_rate
        change.isPayment -> R.string.loan_payment_changes_currency
        change.atRate -> R.string.loan_changes_currency_payments_at_rate
        else -> R.string.loan_changes_currency
    }
    return stringResource(
        text,
        change.account.name.value,
        newCurrency,
        workedOutAmount(change.amount, change.currency, change.isAmountHidden).unbroken(),
        workedOutAmount(change.amount, newCurrency, change.isAmountHidden).unbroken(),
    )
}

package com.nivy.paymentnotifications

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nivy.base.model.TransactionType
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.wallet.ui.component.PanelPage
import com.nivy.wallet.ui.component.PanelRow
import com.nivy.wallet.ui.component.PanelSectionTitle
import com.nivy.wallet.ui.component.panel
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.edit.core.PanelChip
import com.nivy.wallet.ui.theme.components.EmptyState
import com.nivy.wallet.utils.keptAmount

@Composable
fun BoxWithConstraintsScope.PaymentsCaughtScreen() {
    val viewModel: PaymentsCaughtViewModel = screenScopedViewModel()
    PaymentsCaughtUI(state = viewModel.uiState(), onEvent = viewModel::onEvent)
}

/** The payments the apps told of in the last 30 days: those that weren't added and why, then those added. */
@Composable
internal fun PaymentsCaughtUI(state: PaymentsCaughtState, onEvent: (PaymentsCaughtEvent) -> Unit) {
    val nav = navigation()
    val page = state.page
    if (page == null) {
        PanelPage(title = stringResource(R.string.payments_last_days)) {}
        return
    }

    PanelPage(
        title = stringResource(R.string.payments_last_days),
        note = stringResource(R.string.payments_title),
    ) {
        if (page.notAdded.isEmpty() && page.added.isEmpty()) {
            item {
                EmptyState(
                    icon = R.drawable.ic_notransactions_l,
                    title = stringResource(R.string.payments_nothing),
                    text = stringResource(R.string.payments_nothing_text),
                )
            }
        }
        notAdded(page.notAdded, onEvent)
        added(page.added, nav)
    }
}

private fun LazyListScope.notAdded(payments: List<NotAddedPayment>, onEvent: (PaymentsCaughtEvent) -> Unit) {
    if (payments.isEmpty()) return
    item {
        PanelSectionTitle(
            text = stringResource(R.string.payments_not_added, count(payments.size)),
            note = stringResource(R.string.payments_not_added_note),
        )
    }
    panel(payments, key = { it.id }) { payment, piece ->
        NotAddedRow(payment, piece) { onEvent(PaymentsCaughtEvent.Add(payment.id)) }
    }
}

private fun LazyListScope.added(payments: List<AddedPayment>, nav: Navigation) {
    if (payments.isEmpty()) return
    item { PanelSectionTitle(stringResource(R.string.payments_added, count(payments.size))) }
    panel(payments, key = { it.id }) { payment, piece ->
        AddedRow(payment, piece) {
            nav.navigateTo(EditTransactionScreen(initialTransactionId = payment.transactionId, type = payment.type))
        }
    }
}

private val AddedPayment.type get() = if (amount < 0) TransactionType.EXPENSE else TransactionType.INCOME

@Composable
private fun NotAddedRow(payment: NotAddedPayment, piece: PanelPiece, onAdd: () -> Unit) {
    PanelRow(
        name = stringResource(payment.why.text),
        note = listOfNotNull(
            payment.what(),
            if (payment.why == WhyNotAdded.Hidden) stringResource(R.string.payments_why_hidden_note) else null,
            payment.app,
            momentText(payment.time),
        ).joinToString("\n"),
        piece = piece,
        button = if (payment.why.canBeAdded) {
            { PanelChip(stringResource(R.string.payments_add_it), onAdd) }
        } else {
            null
        },
    )
}

/** "25.00 EUR at Mario Rossi", or what's known of it. */
@Composable
private fun NotAddedPayment.what(): String? {
    val amount = if (amount != null && currency != null) keptAmount(amount, currency) else null
    return if (amount != null && shop != null) stringResource(R.string.payments_amount_at, amount, shop) else amount ?: shop
}

@Composable
private fun AddedRow(payment: AddedPayment, piece: PanelPiece, onClick: () -> Unit) {
    val apps = if (payment.otherApp == null) {
        payment.app
    } else {
        stringResource(R.string.buckets_list_last, payment.app, payment.otherApp)
    }
    PanelRow(
        name = payment.shop ?: stringResource(R.string.payments_payment),
        note = apps + "\n" + momentText(payment.time),
        value = keptAmount(payment.amount, payment.currency),
        piece = piece,
        onClick = onClick,
    )
}

package com.nivy.paymentnotifications

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.incomeGreen
import com.nivy.domain.notification.NotAddedFromNotification
import com.nivy.domain.notification.Why
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.PaymentsCaughtScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.paymentreader.MoneyWay
import com.nivy.ui.R
import com.nivy.ui.rememberPageListState
import com.nivy.wallet.ui.component.PanelPage
import com.nivy.wallet.ui.component.PanelRow
import com.nivy.wallet.ui.component.PanelSectionTitle
import com.nivy.wallet.ui.component.panel
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.amountPrefix
import com.nivy.wallet.ui.edit.core.PanelChip
import com.nivy.wallet.ui.theme.components.EmptyState
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountKind
import com.nivy.wallet.utils.keptAmount
import kotlin.math.absoluteValue

@Composable
fun BoxWithConstraintsScope.PaymentsCaughtScreen() {
    val viewModel: PaymentsCaughtViewModel = screenScopedViewModel()
    PaymentsCaughtUI(state = viewModel.uiState(), onEvent = viewModel::onEvent)
}

/** The payments the apps told of in the last 30 days: those that weren't added and why, then those added. */
@Composable
internal fun PaymentsCaughtUI(state: PaymentsCaughtState, onEvent: (PaymentsCaughtEvent) -> Unit) {
    val nav = navigation()
    // Back from the editor, the page is where it was left.
    val listState = rememberPageListState(key = "payments_caught", covered = { nav.isOpen(PaymentsCaughtScreen) })
    val page = state.page
    if (page == null) {
        PanelPage(title = stringResource(R.string.payments_last_days)) {}
        return
    }

    PanelPage(
        title = stringResource(R.string.payments_last_days),
        note = stringResource(R.string.payments_title),
        listState = listState,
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

private fun LazyListScope.notAdded(
    payments: List<NotAddedFromNotification>,
    onEvent: (PaymentsCaughtEvent) -> Unit,
) {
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
private fun NotAddedRow(payment: NotAddedFromNotification, piece: PanelPiece, onAdd: () -> Unit) {
    PanelRow(
        name = stringResource(payment.why.text),
        note = listOfNotNull(
            payment.what(),
            if (payment.why == Why.Hidden) stringResource(R.string.payments_why_hidden_note) else null,
            payment.app,
            momentText(payment.time),
        ).joinToString("\n"),
        piece = piece,
        button = if (payment.why?.canBeAdded != false) {
            { PanelChip(stringResource(R.string.payments_add_it), onAdd) }
        } else {
            null
        },
    )
}

/** "25.00 EUR at Esselunga", "25.00 EUR from Mario Rossi", or what's known of it. */
@Composable
@ReadOnlyComposable
private fun NotAddedFromNotification.what(): String? {
    val kept = keptAmount(amount ?: return shop, currency ?: return shop, way.amountKind)
    val withWhom = when (way) {
        MoneyWay.Received -> R.string.payments_amount_from
        MoneyWay.Sent -> R.string.payments_amount_to
        MoneyWay.Spent, MoneyWay.Cash, null -> R.string.payments_amount_at
    }
    return shop?.let { stringResource(withWhom, kept, it) } ?: kept
}

// What nothing says the way of can be anything, a balance too.
private val MoneyWay?.amountKind: AmountKind
    get() = when (this) {
        MoneyWay.Received -> AmountKind.Income
        MoneyWay.Spent, MoneyWay.Sent, MoneyWay.Cash -> AmountKind.Spending
        null -> AmountKind.Mixed
    }

/** Why it wasn't added; without a reason it was, and the person took it back. */
@get:StringRes
private val Why?.text: Int
    get() = when (this) {
        null -> R.string.payments_why_taken_back
        Why.Hold -> R.string.payments_why_hold
        Why.Declined -> R.string.payments_why_declined
        Why.NoAmount -> R.string.payments_why_no_amount
        Why.Hidden -> R.string.payments_why_hidden
        Why.MoneyIn -> R.string.payments_why_money_in
        Why.SentToPerson -> R.string.payments_why_sent
        Why.Cash -> R.string.payments_why_cash
        Why.OtherCurrency -> R.string.payments_why_currency
        Why.Unread -> R.string.payments_why_unread
        Why.LikelyRepeat -> R.string.payments_why_repeat
        Why.AddedByHand -> R.string.payments_why_by_hand
        Why.Planned -> R.string.payments_why_planned
        Why.NoAccount -> R.string.payments_why_no_account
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
        value = amountPrefix(payment.type) +
            keptAmount(payment.amount.absoluteValue, payment.currency, payment.type.amountKind),
        valueColor = with(MaterialTheme.colorScheme) {
            if (payment.type == TransactionType.INCOME) incomeGreen(surfaceVariant) else onSurface
        },
        piece = piece,
        onClick = onClick,
    )
}

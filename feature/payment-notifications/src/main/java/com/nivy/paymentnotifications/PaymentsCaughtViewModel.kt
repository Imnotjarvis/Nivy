package com.nivy.paymentnotifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.base.SaveHaptics
import com.nivy.data.DataObserver
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromValue
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.domain.UserWrites
import com.nivy.domain.notification.AddResult
import com.nivy.domain.notification.AddedFromNotification
import com.nivy.domain.notification.NotAddedFromNotification
import com.nivy.domain.notification.PaymentNotificationActions
import com.nivy.domain.notification.PaymentNotificationListUseCase
import com.nivy.domain.notification.Why
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.PaymentsCaughtScreen
import com.nivy.paymentreader.MoneyWay
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

/** What came of the last 30 days' notifications, read again as one comes in or its transaction changes. */
@Stable
@HiltViewModel
class PaymentsCaughtViewModel @Inject constructor(
    private val paymentNotificationListUseCase: PaymentNotificationListUseCase,
    private val paymentNotificationActions: PaymentNotificationActions,
    private val undoOffers: UndoOffers,
    private val userWrites: UserWrites,
    private val saveHaptics: SaveHaptics,
    private val nav: Navigation,
    dataObserver: DataObserver,
) : ComposeViewModel<PaymentsCaughtState, PaymentsCaughtEvent>() {
    private var page by mutableStateOf<CaughtPage?>(null)
    private var reading: Job? = null
    private var adding: Job? = null

    init {
        viewModelScope.launch {
            dataObserver.writeEvents.collect { read() }
        }
    }

    @Composable
    override fun uiState(): PaymentsCaughtState {
        LaunchedEffect(Unit) {
            read()
        }
        return PaymentsCaughtState(page)
    }

    override fun onEvent(event: PaymentsCaughtEvent) = when (event) {
        is PaymentsCaughtEvent.Add -> add(event.id)
    }

    // A newer read replaces one still running, which would otherwise put back what it read.
    private fun read() {
        reading?.cancel()
        reading = viewModelScope.launch {
            val payments = paymentNotificationListUseCase.load()
            page = CaughtPage(
                notAdded = payments.notAdded.map { it.toPayment() }.toImmutableList(),
                added = payments.added.map { it.toPayment() }.toImmutableList(),
            )
        }
    }

    // One at a time: the next is tapped where it is once this one has left the list.
    private fun add(id: UUID) {
        if (adding?.isActive == true) return
        adding = viewModelScope.launch {
            // Left halfway, the page wouldn't say that it was added, nor offer to undo it.
            when (val result = withContext(NonCancellable) { addNow(id) }) {
                is AddResult.FillIn -> fillIn(result)
                AddResult.Nothing -> read()
                AddResult.Added, null -> Unit
            }
        }
    }

    /** Null when it couldn't be saved. The phone clicks for a save, and one to fill in isn't yet. */
    private suspend fun addNow(id: UUID): AddResult? {
        var result: AddResult? = null
        val written = userWrites.run(R.string.msg_change_not_saved) { result = paymentNotificationActions.add(id) }
        if (!written) saveHaptics.ended(saved = false)
        if (result == AddResult.Added) {
            saveHaptics.ended(saved = true)
            offerUndo(id)
        }
        return result
    }

    private suspend fun offerUndo(id: UUID) {
        val added = paymentNotificationListUseCase.load().added.find { it.id == id } ?: return
        undoOffers.offer(Undoable.QuickAdded(added.transaction)) { paymentNotificationActions.undo(id) }
    }

    /** Opens the editor on what there is of it, unless the person has gone elsewhere meanwhile. */
    private fun fillIn(payment: AddResult.FillIn) {
        if (nav.currentScreen != PaymentsCaughtScreen) return
        nav.navigateTo(
            EditTransactionScreen(
                initialTransactionId = null,
                type = payment.type,
                accountId = payment.account?.value,
                categoryId = payment.category?.value,
                title = payment.title,
                amount = payment.amount,
                creditCardId = payment.creditCard?.value,
                time = payment.time,
                paymentNotificationId = payment.id,
            )
        )
    }
}

private fun NotAddedFromNotification.toPayment() = NotAddedPayment(
    id = id,
    why = why.toShown(),
    app = app,
    time = time,
    amount = amount,
    currency = currency,
    shop = shop,
    party = when (way) {
        MoneyWay.Received -> Party.Sender
        MoneyWay.Sent -> Party.Receiver
        MoneyWay.Spent, MoneyWay.Cash, null -> Party.Shop
    },
)

private fun Why?.toShown(): WhyNotAdded = when (this) {
    // It was, and the person took it back.
    null -> WhyNotAdded.TakenBack
    Why.Hold -> WhyNotAdded.Hold
    Why.Declined -> WhyNotAdded.Declined
    Why.NoAmount -> WhyNotAdded.NoAmount
    Why.Hidden -> WhyNotAdded.Hidden
    Why.MoneyIn -> WhyNotAdded.MoneyIn
    Why.SentToPerson -> WhyNotAdded.SentToPerson
    Why.Cash -> WhyNotAdded.Cash
    Why.OtherCurrency -> WhyNotAdded.OtherCurrency
    Why.Unread -> WhyNotAdded.Unread
    Why.LikelyRepeat -> WhyNotAdded.LikelyRepeat
    Why.AddedByHand -> WhyNotAdded.AddedByHand
    Why.Planned -> WhyNotAdded.Planned
    Why.NoAccount -> WhyNotAdded.NoAccount
}

private fun AddedFromNotification.toPayment(): AddedPayment {
    val value = transaction.getFromValue()
    val amount = value.amount.value
    return AddedPayment(
        id = id,
        transactionId = transaction.id.value,
        shop = shop ?: transaction.title?.value,
        app = app,
        otherApp = otherApp,
        time = time,
        amount = when (transaction) {
            is Income -> amount
            is Expense, is Transfer -> -amount
        },
        currency = value.asset.code,
    )
}

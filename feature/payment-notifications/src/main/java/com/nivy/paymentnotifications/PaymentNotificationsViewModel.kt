package com.nivy.paymentnotifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.data.DataObserver
import com.nivy.data.model.AccountId
import com.nivy.data.preferences.AppPreferences
import com.nivy.domain.RootScreen
import com.nivy.domain.UserWrites
import com.nivy.domain.notification.PaymentNotificationActions
import com.nivy.domain.notification.PaymentReader
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import com.nivy.wallet.domain.logic.AccountCreator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

/** An [event] of the page, with the app's activity it's on: that opens Android's pages, and asks for what it allows. */
data class PaymentsPageEvent(val rootScreen: RootScreen, val event: PaymentNotificationsEvent)

/**
 * The page of the payments from notifications. What it says is Android's to change, on pages of its own:
 * it's read again each time the page is back at the front ([onShown]).
 */
@Stable
@HiltViewModel
class PaymentNotificationsViewModel @Inject constructor(
    private val paymentsPageUseCase: PaymentsPageUseCase,
    private val shownBalancesUseCase: ShownBalancesUseCase,
    private val paymentNotificationActions: PaymentNotificationActions,
    private val paymentReader: PaymentReader,
    private val tryItOut: TryItOut,
    private val phonePages: PhonePages,
    private val appPreferences: AppPreferences,
    private val accountCreator: AccountCreator,
    private val userWrites: UserWrites,
    dataObserver: DataObserver,
) : ComposeViewModel<PaymentNotificationsState, PaymentsPageEvent>() {
    private var page by mutableStateOf<PaymentsPage?>(null)
    private var balances by mutableStateOf(emptyMap<AccountId, Double>())
    private var listening by mutableStateOf<Boolean?>(null)
    private var heardAt by mutableStateOf<Instant?>(null)

    // What came of a try is told until the page is left, even for a moment: by then it may not hold. One that
    // needs the permission to notify goes on once that's given, unless something else is tapped.
    private var tryIt by mutableStateOf<TryIt?>(null)

    // Whether the page is at the front, and whether to ask if it's listening although it said so before.
    private var shown = false
    private var askAgain = false

    private var reading: Job? = null
    private var asking: Job? = null
    private var trying: Job? = null

    // The switch tapped twice ends as it was tapped last.
    private val oneChange = Mutex()

    init {
        viewModelScope.launch {
            // Any of them but new exchange rates changes something here: a payment, an account or its balance, an app.
            dataObserver.writeEvents.collect { read() }
        }
    }

    @Composable
    override fun uiState(): PaymentNotificationsState {
        LaunchedEffect(Unit) {
            if (reading == null) read()
        }
        return PaymentNotificationsState(
            when (val page = page) {
                null, PaymentsPage.FirstTime -> page
                is PaymentsPage.SetUp -> page.copy(
                    listening = listening,
                    heardAt = heardAt,
                    tryIt = tryIt,
                    accounts = page.accounts.map { it.copy(balance = balances[it.account.id]) }.toImmutableList(),
                )
            }
        )
    }

    override fun onEvent(event: PaymentsPageEvent) {
        val root = event.rootScreen
        if (tryIt == TryIt.NeedsPermission) tryIt = null
        when (val asked = event.event) {
            is PaymentNotificationsEvent.SetOn -> setOn(asked.on)
            is PaymentNotificationsEvent.SetTellEachTime -> setTellEachTime(asked.on, root)
            PaymentNotificationsEvent.TryIt -> tryOrAsk(root)
            PaymentNotificationsEvent.OpenAccess -> phonePages.openAccess(root)
            PaymentNotificationsEvent.OpenAppInfo -> phonePages.openAppInfo(root)
            PaymentNotificationsEvent.KeepAwake -> phonePages.openBattery(root)
            is PaymentNotificationsEvent.ChooseAccount -> payFrom(asked)
            is PaymentNotificationsEvent.CreateAccount -> change { accountCreator.createAccount(asked.data) { read() } }
        }
    }

    /** The page is at the front, as it opens or again: what Android allows may have changed meanwhile. */
    fun onShown() {
        shown = true
        askAgain = true
        read()
        when (tryIt) {
            TryIt.NeedsPermission -> if (phonePages.canNotify()) tryNow()
            TryIt.Read, TryIt.NotHeard -> tryIt = null
            TryIt.Waiting, null -> Unit
        }
    }

    /** The page isn't at the front any more: what it was asking can wait until it is. */
    fun onHidden() {
        shown = false
        asking?.cancel()
    }

    // A newer read replaces one still running, which would otherwise put back what it read.
    private fun read() {
        reading?.cancel()
        reading = viewModelScope.launch {
            val read = paymentsPageUseCase.load()
            page = read
            if (read !is PaymentsPage.SetUp) return@launch
            heardAt = read.heardAt
            when {
                !read.canListen() -> {
                    asking?.cancel()
                    listening = null
                }

                // Not asked yet, or said not to be: it may have come back since, as what changed can be a payment
                // it told of.
                shown && (askAgain || listening != true && asking?.isActive != true) -> askIfListening()
            }
            balances = shownBalancesUseCase.shownBalances(read.accounts.map { it.account })
        }
    }

    private fun PaymentsPage?.canListen() = this is PaymentsPage.SetUp && on && access

    // It can take 6 seconds to say no: what it said last stays shown meanwhile, if it could listen then.
    private fun askIfListening() {
        askAgain = false
        asking?.cancel()
        asking = viewModelScope.launch {
            listening = paymentReader.isListening()
            heardAt = appPreferences.paymentsHeardAt()
        }
    }

    private fun setOn(on: Boolean) {
        trying?.cancel()
        tryIt = null
        change { if (on) paymentNotificationActions.turnOn() else paymentNotificationActions.turnOff() }
    }

    // Shown on once Android lets it, which the page reads again after asking.
    private fun setTellEachTime(on: Boolean, rootScreen: RootScreen) {
        if (on && !phonePages.canNotify()) rootScreen.askToNotify()
        change {
            appPreferences.setTellPayments(on)
            read()
        }
    }

    private fun tryOrAsk(rootScreen: RootScreen) {
        when {
            // A second tap changes nothing while the first one's is on its way.
            tryIt == TryIt.Waiting -> Unit
            phonePages.canNotify() -> tryNow()
            else -> {
                tryIt = TryIt.NeedsPermission
                rootScreen.askToNotify()
            }
        }
    }

    private fun tryNow() {
        tryIt = TryIt.Waiting
        trying = viewModelScope.launch {
            tryIt = tryItOut.run()
            // Read or not, it says something of whether it's listening.
            if (shown && page.canListen()) askIfListening()
        }
    }

    private fun payFrom(chosen: PaymentNotificationsEvent.ChooseAccount) = change {
        val account = chosen.account.id
        val creditCard = chosen.creditCard?.id
        val card = chosen.source.card
        if (card == null) {
            paymentNotificationActions.setAppAccount(chosen.source.packageName, account, creditCard)
        } else {
            paymentNotificationActions.setCardAccount(card, account, creditCard)
        }
    }

    // One at a time, to its end though the page is left: halfway, the reader would miss that it was turned off.
    private fun change(write: suspend () -> Unit) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                oneChange.withLock { userWrites.run(R.string.msg_change_not_saved, write) }
            }
        }
    }
}

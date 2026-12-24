package com.nivy.paymentnotifications

import androidx.compose.runtime.Immutable
import com.nivy.data.model.Account
import com.nivy.data.model.CreditCard
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.ui.edit.core.AccountChoice
import kotlinx.collections.immutable.ImmutableList
import java.time.Instant

/** @property page what's shown, null until it's read. */
@Immutable
data class PaymentNotificationsState(val page: PaymentsPage?)

sealed interface PaymentsPage {
    /** No app is chosen yet: what it does, and what it doesn't. */
    data object FirstTime : PaymentsPage

    /**
     * The apps are chosen.
     *
     * @property access whether Android lets Nivy read notifications.
     * @property listening whether the part of Nivy that reads them answers; null while it's being asked.
     * @property heardAt when one of the chosen apps last posted a notification.
     * @property tryIt how the made-up payment is going; null until it's sent.
     * @property added how many payments of the last 30 days were added, and [notAdded] how many weren't.
     * @property samsung whether it's a Samsung phone, whose battery settings have a list of their own.
     * @property fromFile whether Nivy was installed from a file on Android 13 or later, where Android keeps
     * the switch that lets it read notifications grey at first.
     * @property accounts what a source can pay from, and [baseCurrency] what a new account starts in.
     */
    @Immutable
    data class SetUp(
        val on: Boolean,
        val access: Boolean,
        val listening: Boolean?,
        val heardAt: Instant?,
        val tellEachTime: Boolean,
        val tryIt: TryIt?,
        val added: Int,
        val notAdded: Int,
        val sources: ImmutableList<PaysFromRow>,
        val samsung: Boolean,
        val fromFile: Boolean,
        val accounts: ImmutableList<AccountChoice>,
        val baseCurrency: String,
    ) : PaymentsPage
}

/** How the made-up payment is going: [NotHeard] once it's waited long enough. */
enum class TryIt { Waiting, Read, NotHeard, NeedsPermission }

/** What a payment is made with: an app, or a card in a wallet, by its last four digits. */
sealed interface SourceId {
    data class App(val packageName: String) : SourceId
    data class Card(val lastDigits: String) : SourceId
}

/**
 * What [source] pays from.
 *
 * @property app the app's name, and [card] the last four digits of the card, where it's one's.
 * @property account the account it pays from; null once that's deleted.
 * @property creditCard the credit card of [account] it's paid with, if it is.
 */
@Immutable
data class PaysFromRow(
    val source: SourceId,
    val app: String,
    val card: String?,
    val account: Account?,
    val creditCard: CreditCard? = null,
) {
    /** What it pays from, by name; null once that's deleted. */
    val paysFrom: String? get() = creditCard?.name?.value ?: account?.name?.value
}

sealed interface PaymentNotificationsEvent {
    data class SetOn(val on: Boolean) : PaymentNotificationsEvent
    data class SetTellEachTime(val on: Boolean) : PaymentNotificationsEvent

    /** Sends the made-up payment. */
    data object TryIt : PaymentNotificationsEvent

    /** Opens the phone's list of the apps that read notifications, to turn Nivy on or off there. */
    data object OpenAccess : PaymentNotificationsEvent

    /** Opens the phone's page about Nivy. */
    data object OpenAppInfo : PaymentNotificationsEvent

    /** Opens the phone's battery settings. */
    data object KeepAwake : PaymentNotificationsEvent

    data class ChooseAccount(
        val source: SourceId,
        val account: Account,
        val creditCard: CreditCard?,
    ) : PaymentNotificationsEvent

    /** Makes an account, for the sheet to list. */
    data class CreateAccount(val data: CreateAccountData) : PaymentNotificationsEvent
}

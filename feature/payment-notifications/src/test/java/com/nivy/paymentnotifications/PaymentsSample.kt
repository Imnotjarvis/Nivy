package com.nivy.paymentnotifications

import androidx.compose.ui.graphics.Color
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.wallet.ui.edit.core.AccountChoice
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCreditCard
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/** Someone who pays with a wallet, its bank's app and PayPal, on the evening of December 24, 2026, in UTC. */
internal object PaymentsSample {
    val Now = FixedTimeProvider(LocalDateTime.of(2026, 12, 24, 21, 50))

    val Checking = previewAccount("Checking", Color(0xFF6B4DFF), icon = "bank", currency = "EUR", id = id("checking"))
    val PayPal = previewAccount("PayPal", Color(0xFF457BE6), icon = "account", currency = "EUR", id = id("paypal"))
    val Card = previewCreditCard("Credit card", Checking)

    val WalletCard = PaysFromRow(SourceId.Card("4417"), app = "Google Wallet", card = "4417", account = Checking)

    /** On and listening, two weeks after it was turned on. */
    val On = PaymentsPage.SetUp(
        on = true,
        access = true,
        listening = true,
        heardAt = Instant.parse("2026-12-24T21:41:00Z"),
        tellEachTime = true,
        tryIt = null,
        added = 24,
        notAdded = 2,
        sources = persistentListOf(
            WalletCard,
            PaysFromRow(SourceId.Card("0932"), app = "Google Wallet", card = "0932", Checking, creditCard = Card),
            PaysFromRow(SourceId.App("bank"), app = "Intesa Sanpaolo Mobile", card = null, account = Checking),
            PaysFromRow(SourceId.App("paypal"), app = "PayPal", card = null, account = PayPal),
        ),
        samsung = true,
        fromFile = true,
        accounts = persistentListOf(
            AccountChoice(Checking, balance = 2_410.35, cards = persistentListOf(Card)),
            AccountChoice(PayPal, balance = 86.2),
        ),
        baseCurrency = "EUR",
    )

    /** Android stopped the part of Nivy that listens, three days ago. */
    val Stopped = On.copy(listening = false, heardAt = Instant.parse("2026-12-21T20:03:00Z"))

    /** The apps just chosen: Android hasn't been asked yet. */
    val NoAccess = On.copy(access = false, listening = false, heardAt = null, added = 0, notAdded = 0)

    private val Banks =
        listOf("Google Wallet", "Intesa Sanpaolo Mobile", "PayPal", "Postepay", "Revolut", "Samsung Wallet")
            .map(::app).toImmutableList()

    /** The banks and wallets on the phone, three of them chosen. */
    val Apps = AppsPage(
        listed = Banks,
        all = (listOf("Calendar", "Camera", "Clock", "Edenred", "Messages") + Banks.map { it.name })
            .sorted().map(::app).toImmutableList(),
        chosen = persistentSetOf("Google Wallet", "Intesa Sanpaolo Mobile", "PayPal"),
        changing = false,
    )

    val Refused = notAdded(WhyNotAdded.Declined, "Google Wallet", "2026-12-24T13:12:00Z")
    val NoAmount = notAdded(WhyNotAdded.NoAmount, "Postepay", "2026-12-22T18:20:00Z")

    val Esselunga = AddedPayment(
        id = id("esselunga"),
        transactionId = id("esselunga's"),
        shop = "Esselunga",
        app = "Google Wallet",
        otherApp = "Intesa Sanpaolo",
        time = Instant.parse("2026-12-24T21:41:00Z"),
        amount = -23.4,
        currency = "EUR",
    )

    val LastDays = CaughtPage(
        notAdded = persistentListOf(NoAmount, Refused),
        added = persistentListOf(
            Esselunga,
            added("Trenitalia", "PayPal", otherApp = null, "2026-12-24T08:15:00Z", -19.9),
            added("Bar Centrale", "Google Wallet", otherApp = "Intesa Sanpaolo", "2026-12-23T10:02:00Z", -3.6),
            added(shop = null, "Google Wallet", otherApp = null, "2026-12-23T09:30:00Z", -11.2),
        ),
    )

    /** A payment that wasn't added for each reason there is, with what a notification can say of it. */
    val EveryReason = CaughtPage(
        notAdded = WhyNotAdded.entries.map { why ->
            val payment = notAdded(why, "Intesa Sanpaolo Mobile", "2026-12-23T18:20:00Z")
            val withPerson = payment.copy(amount = 25.0, currency = "EUR", shop = "Mario Rossi")
            when (why) {
                WhyNotAdded.NoAmount, WhyNotAdded.Hidden -> payment
                WhyNotAdded.Cash -> payment.copy(amount = 100.0, currency = "EUR")
                WhyNotAdded.OtherCurrency -> payment.copy(amount = 42.0, currency = "CHF", shop = "Coop Lugano")
                WhyNotAdded.MoneyIn -> withPerson.copy(party = Party.Sender)
                WhyNotAdded.SentToPerson -> withPerson.copy(party = Party.Receiver)
                else -> withPerson
            }
        }.toImmutableList(),
        added = persistentListOf(),
    )

    private fun app(name: String) = PhoneApp(packageName = name, name = name)

    private fun notAdded(why: WhyNotAdded, app: String, time: String) =
        NotAddedPayment(id = id(why.name), why = why, app = app, time = Instant.parse(time))

    private fun added(shop: String?, app: String, otherApp: String?, time: String, amount: Double) = AddedPayment(
        id = id(time),
        transactionId = id("$time's"),
        shop = shop,
        app = app,
        otherApp = otherApp,
        time = Instant.parse(time),
        amount = amount,
        currency = "EUR",
    )

    private fun id(name: String): UUID = UUID.nameUUIDFromBytes(name.toByteArray())
}

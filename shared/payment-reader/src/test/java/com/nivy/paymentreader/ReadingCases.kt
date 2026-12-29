package com.nivy.paymentreader

import io.kotest.assertions.assertSoftly
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe

// What the reader's tests share: notifications of several apps, and what each should read as.

internal fun expect(vararg cases: Pair<NotificationText, Reading>) {
    assertSoftly {
        cases.forEach { (notification, reading) ->
            withClue("${notification.title} / ${notification.text}") {
                PaymentNotificationReader.read(notification) shouldBe reading
            }
        }
    }
}

internal fun revolut(title: String?, text: String) = NotificationText(
    packageName = "com.revolut.revolut",
    appName = "Revolut",
    title = title,
    text = text,
)

internal fun wallet(title: String?, text: String) = NotificationText(
    packageName = PaymentNotificationReader.GoogleWallet,
    appName = "Wallet",
    title = title,
    text = text,
)

internal fun samsung(title: String?, text: String) = NotificationText(
    packageName = PaymentNotificationReader.SamsungWallet,
    appName = "Samsung Wallet",
    title = title,
    text = text,
)

// A bank's app, its name as its title, unless the notification has one of its own.
internal fun bank(app: String, text: String) = bank(app, app, text)

internal fun bank(app: String, title: String?, text: String) = NotificationText(
    packageName = "test.bank.${app.lowercase().filter(Char::isLetter)}",
    appName = app,
    title = title,
    text = text,
)

internal fun money(
    way: MoneyWay?,
    cents: Long,
    merchant: String?,
    currency: String = "EUR",
    card: String? = null,
    isCredit: Boolean? = null,
) = Reading.Money(way = way, cents = cents, currency = currency, merchant = merchant, card = card, isCredit = isCredit)

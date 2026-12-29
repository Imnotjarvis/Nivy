package com.nivy.paymentreader

import android.content.ContentResolver
import android.net.Uri
import android.os.Bundle
import java.time.Instant

/**
 * What the reader and Nivy's main process say to each other. The reader calls the main process's
 * content provider, which answers every call it has dealt with, even one it can't read, with a
 * Bundle, an empty one where there's nothing to say: null is no answer, and the reader tries again.
 */
object Handover {
    /** Asks which apps are chosen. The answer is [putApps]'s, without any while the feature is off. */
    const val Apps = "apps"

    /** Hands over a [Handed], which [handed] reads. One of Nivy's own is from [TestTag]'s notification. */
    const val Hand = "hand"

    /** Says that a chosen app posted a notification, and only when: [time] reads it. */
    const val Heard = "heard"

    /** Says that the reader is listening: once it knows the chosen apps, and after a [pingUri]. */
    const val Listening = "listening"

    /** The tag of the notification Nivy posts to try the reader out: the only one of its own that's read. */
    const val TestTag = "nivy_payment_test"

    fun authority(applicationId: String): String = "$applicationId.payments"

    /** What the main process notifies when the chosen apps change, or the feature is turned off. */
    fun appsUri(applicationId: String): Uri = uri(applicationId, "apps")

    /** What the main process notifies to hear whether the reader is listening. */
    fun pingUri(applicationId: String): Uri = uri(applicationId, "ping")

    private fun uri(applicationId: String, path: String): Uri =
        Uri.Builder().scheme(ContentResolver.SCHEME_CONTENT).authority(authority(applicationId)).path(path).build()
}

/** The chosen apps, by package name, each with its name. */
fun Bundle.putApps(apps: Map<String, String?>) {
    apps.forEach { (app, name) -> putString(app, name) }
}

internal fun Bundle.apps(): Map<String, String?> = keySet().associateWith(::getString)

internal fun Bundle.putTime(time: Instant) = putLong(TimeKey, time.toEpochMilli())

/** When the notification was posted. Null when it isn't said: a time is never negative. */
fun Bundle.time(): Instant? = getLong(TimeKey, -1).takeIf { it >= 0 }?.let(Instant::ofEpochMilli)

internal fun Bundle.putHanded(handed: Handed) {
    putString(AppKey, handed.app)
    putTime(handed.time)
    putLong(KeyMarkKey, handed.keyMark.toLong())
    when (handed) {
        is Handed.NotAdded -> putString(WhyKey, handed.why.name)
        is Handed.Payment -> {
            putInt(TextMarkKey, handed.textMark)
            putMoney(handed.money)
        }
    }
}

/** What was handed over, or null when any part of it isn't what the reader writes. */
fun Bundle.handed(): Handed? {
    val app = getString(AppKey)
    val time = time()
    // Beyond an Int's when it's missing or no number.
    val keyMark = getLong(KeyMarkKey, Long.MAX_VALUE).takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
    if (app == null || time == null || keyMark == null) return null
    val handed = if (containsKey(WhyKey)) {
        NotPayment.entries.find { it.name == getString(WhyKey) }?.let { Handed.NotAdded(app, time, keyMark, it) }
    } else {
        money()?.let { Handed.Payment(app, time, keyMark, getInt(TextMarkKey, -1), it) }
    }
    return handed?.takeIf(Handed::isValid)
}

private fun Bundle.putMoney(money: Reading.Money) {
    putLong(CentsKey, money.cents)
    putString(CurrencyKey, money.currency)
    money.way?.let { putString(WayKey, it.name) }
    money.merchant?.let { putString(ShopKey, it) }
    money.card?.let { putString(CardKey, it) }
    money.isCredit?.let { putInt(CreditKey, if (it) 1 else 0) }
    money.counterpart?.let {
        putLong(OtherCentsKey, it.cents)
        putString(OtherCurrencyKey, it.currency)
    }
}

private fun Bundle.money(): Reading.Money? {
    val currency = getString(CurrencyKey)
    val way = MoneyWay.entries.find { it.name == getString(WayKey) }
    // Not the same as left out: a way that isn't one, a part that isn't a text, half a counterpart.
    val broken = way == null && containsKey(WayKey) ||
        Optional.any { containsKey(it) && getString(it) == null } ||
        containsKey(CreditKey) && getInt(CreditKey, -1) !in 0..1 ||
        containsKey(OtherCentsKey) != containsKey(OtherCurrencyKey)
    if (currency == null || broken) return null
    return Reading.Money(
        way = way,
        cents = getLong(CentsKey),
        currency = currency,
        merchant = getString(ShopKey),
        card = getString(CardKey),
        counterpart = getString(OtherCurrencyKey)?.let { Counted(getLong(OtherCentsKey), it) },
        isCredit = if (containsKey(CreditKey)) getInt(CreditKey, -1) == 1 else null,
    )
}

private const val AppKey = "app"
private const val TimeKey = "time"
private const val KeyMarkKey = "keyMark"
private const val WhyKey = "why"
private const val TextMarkKey = "textMark"
private const val WayKey = "way"
private const val CentsKey = "cents"
private const val CurrencyKey = "currency"
private const val ShopKey = "shop"
private const val CardKey = "card"
private const val CreditKey = "credit"
private const val OtherCentsKey = "otherCents"
private const val OtherCurrencyKey = "otherCurrency"
private val Optional = listOf(ShopKey, CardKey, OtherCurrencyKey)

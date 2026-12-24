package com.nivy.paymentreader

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.time.Instant

/** What the reader hands over, never a notification's title or text. */
sealed interface Handed {
    /** The package name of the app that posted it. */
    val app: String

    /** When it was posted. */
    val time: Instant

    /** A hash of Android's key for it, to know it again when the app updates it. */
    val keyMark: Int

    /** Money that moved, whichever way. */
    data class Payment(
        override val app: String,
        override val time: Instant,
        override val keyMark: Int,
        /** 16 bits of a hash of its title and text, to know the same words again. */
        val textMark: Int,
        val money: Reading.Money,
    ) : Handed

    data class NotAdded(
        override val app: String,
        override val time: Instant,
        override val keyMark: Int,
        val why: NotPayment,
    ) : Handed
}

/**
 * The first 16 bits of a hash of its title and text: enough to tell a repeat within the hour among
 * one app's payments of the same amount, too short to work the text out from.
 */
internal fun textMark(notification: NotificationText): Int {
    val said = listOf(notification.title, notification.text)
        .joinToString("\n") { PaymentNotificationReader.normalize(it.orEmpty()) }
    val hash = MessageDigest.getInstance("SHA-256").digest(said.toByteArray())
    return ByteBuffer.wrap(hash).char.code
}

/** Whether each part is one the reader writes: nothing else is sent, nor taken in. */
internal fun Handed.isValid(): Boolean = app.isNotBlank() && !time.isBefore(Instant.EPOCH) && when (this) {
    is Handed.NotAdded -> why.told
    is Handed.Payment -> textMark in TextMarkRange && money.isValid()
}

private fun Reading.Money.isValid(): Boolean =
    listOfNotNull(Counted(cents, currency), counterpart).all { it.cents in CentsRange && isCurrency(it.currency) } &&
        (merchant == null || isShop(merchant)) &&
        (card == null || card.length == CardLength && card.all { it in '0'..'9' })

private fun isCurrency(currency: String) =
    currency in CurrencySymbols || currency.length == CodeLength && currency.all { it in 'A'..'Z' }

private fun isShop(name: String) =
    name.length in 1..PaymentNotificationReader.MerchantMaxLength && '\n' !in name && '\r' !in name

private val TextMarkRange = 0..Char.MAX_VALUE.code
private val CentsRange = 1L..1_000_000_000_00
private const val CardLength = 4
private const val CodeLength = 3

package com.nivy.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.util.UUID

/**
 * A payment a chosen app's notification told of, and what became of it. It has no column for the
 * notification's title or text, and never gets one: only the payment is kept. It's this phone's log,
 * for 30 days at most, and never goes into a backup.
 */
@Entity(tableName = "payment_notifications", indices = [Index("postTime")])
data class PaymentNotificationEntity(
    @PrimaryKey
    val id: UUID,
    val packageName: String,
    // The app's name as the phone had it, shown once the app is gone from it.
    val appName: String? = null,
    val postTime: Instant,
    // A hash of Android's key for the notification, to know it again when the app updates it.
    val keyMark: Int,
    // 16 bits of a hash of what it said: they tell a repeat, and are too few to work the text out from.
    val textMark: Int? = null,
    // The names of its outcome, of why it wasn't added and of the way its money went.
    val outcome: String,
    val why: String? = null,
    val way: String? = null,
    val cents: Long? = null,
    val currency: String? = null,
    // The same payment in another currency, when that's known: "50 $ (47,10 €)".
    val counterpartCents: Long? = null,
    val counterpartCurrency: String? = null,
    val merchant: String? = null,
    // The card's last four digits.
    val card: String? = null,
    // Whether it was said to be a credit card, or a debit one: "with BBVA Credit". Null when it was neither.
    val isCredit: Boolean? = null,
    // The transaction it added, which may be deleted since, or the one entered by hand or planned that
    // it's the same payment as.
    val transactionId: UUID? = null,
    // The notification it repeats, or that told of the same payment first.
    val about: UUID? = null,
    // What Nivy put its transaction on: the account, and its credit card. It can only move while it's still
    // there, as a person hasn't changed it. Null without one, and when a person added it in the editor.
    val accountId: UUID? = null,
    val creditCardId: UUID? = null,
    // That account when it was a guess, as nobody had said what its app or its card pays from: once someone
    // does, it moves. Null when it was no guess.
    val guessedAccount: UUID? = null,
)

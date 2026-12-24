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
    val appName: String?,
    val postTime: Instant,
    // A hash of Android's key for the notification, to know it again when the app updates it.
    val keyMark: Int,
    // 16 bits of a hash of what it said: they tell a repeat, and are too few to work the text out from.
    val textMark: Int?,
    // The names of its outcome, of why it wasn't added and of the way its money went.
    val outcome: String,
    val why: String?,
    val way: String?,
    val cents: Long?,
    val currency: String?,
    val merchant: String?,
    // The card's last four digits.
    val card: String?,
    // The transaction it added, which may be deleted since.
    val transactionId: UUID?,
    // The notification it repeats, or that told of the same payment first.
    val about: UUID?,
    // Whether its account was a guess, as its card had none of its own yet.
    val guessedAccount: Boolean,
)

package com.nivy.data.db.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.nivy.base.kotlinxserilzation.KSerializerUUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * A shop or a person whose payments are read from notifications, with the transaction of the last one:
 * the next is titled as that one is by then, and goes in its category. It's kept as long as the data is,
 * not for 30 days as the notifications are.
 */
@Keep
@Serializable
@Entity(tableName = "known_shops")
data class KnownShopEntity(
    // As a notification calls it, trimmed, with single spaces and in small letters. What came in from there
    // has its own, with a "+" before it.
    @PrimaryKey
    @SerialName("name")
    val name: String,
    // It may be deleted since: then the title and category it had when the payment was added count.
    @SerialName("transactionId")
    @Serializable(with = KSerializerUUID::class)
    val transactionId: UUID,
    @SerialName("title")
    val title: String? = null,
    @SerialName("categoryId")
    @Serializable(with = KSerializerUUID::class)
    val categoryId: UUID? = null,
)

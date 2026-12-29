package com.nivy.data.db.entity

import androidx.annotation.Keep
import androidx.room.Entity
import com.nivy.base.kotlinxserilzation.KSerializerUUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * What a payment read from a notification is paid from: a chosen app ([App]) or a card seen in the
 * notifications ([Card]), with its account, or that account's credit card. It outlives its account:
 * the app stays chosen, and its page asks for another one.
 */
@Keep
@Serializable
@Entity(tableName = "payment_sources", primaryKeys = ["kind", "id"])
data class PaymentSourceEntity(
    @SerialName("kind")
    val kind: String,
    // The app's package name, or the card's last four digits.
    @SerialName("id")
    val id: String,
    // The app's name when it was chosen, shown while the phone doesn't have the app. A card's is the
    // wallet's it was seen in.
    @SerialName("name")
    val name: String?,
    @SerialName("accountId")
    @Serializable(with = KSerializerUUID::class)
    val accountId: UUID,
    // Null when it's paid from the account.
    @SerialName("creditCardId")
    @Serializable(with = KSerializerUUID::class)
    val creditCardId: UUID? = null,
    // Whether nobody has said yet that it pays from that account: it's the one an app starts with, or that
    // of the bank that told of the card's last payment too.
    @SerialName("guessed")
    val guessed: Boolean = false,
) {
    companion object {
        const val App = "app"
        const val Card = "card"
    }
}

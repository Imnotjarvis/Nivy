package com.nivy.data.db.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.nivy.base.kotlinxserilzation.KSerializerUUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

@Keep
@Serializable
@Entity(tableName = "simulations")
data class SimulationEntity(
    @SerialName("name")
    val name: String,
    // The currency of its items' amounts: the base currency when it was made.
    @SerialName("currency")
    val currency: String,
    @SerialName("orderNum")
    val orderNum: Double = 0.0,
    @PrimaryKey
    @SerialName("id")
    @Serializable(with = KSerializerUUID::class)
    val id: UUID = UUID.randomUUID(),
)

/**
 * An expense or an income a simulation adds. Its [kind] is [Once], [Repeating] or [Financing], and
 * the columns another kind uses stay null; months are written as "2027-03".
 */
@Keep
@Serializable
@Entity(tableName = "simulation_items")
data class SimulationItemEntity(
    @SerialName("simulationId")
    @Serializable(with = KSerializerUUID::class)
    val simulationId: UUID,
    @SerialName("title")
    val title: String,
    // Off, it's kept but doesn't count.
    @SerialName("enabled")
    val enabled: Boolean,
    @SerialName("kind")
    val kind: String,
    // Once and repeating: the month it falls in, or the first; a financing: the month of the purchase.
    @SerialName("month")
    val month: String,
    // Once and repeating: the amount, and whether it comes in rather than goes out.
    @SerialName("amount")
    val amount: Double? = null,
    @SerialName("income")
    val income: Boolean = false,
    // Repeating: every how many months, and the last month it can fall in; null when it doesn't end.
    @SerialName("everyMonths")
    val everyMonths: Int? = null,
    @SerialName("untilMonth")
    val untilMonth: String? = null,
    // A financing, as its offer states it; the rate is the nominal yearly one, 0.0645 for 6.45%.
    @SerialName("price")
    val price: Double? = null,
    @SerialName("downPayment")
    val downPayment: Double? = null,
    @SerialName("payments")
    val payments: Int? = null,
    @SerialName("rate")
    val rate: Double? = null,
    @SerialName("startCosts")
    val startCosts: Double? = null,
    @SerialName("paymentCost")
    val paymentCost: Double? = null,
    @SerialName("finalPayment")
    val finalPayment: Double? = null,
    @SerialName("orderNum")
    val orderNum: Double = 0.0,
    @PrimaryKey
    @SerialName("id")
    @Serializable(with = KSerializerUUID::class)
    val id: UUID = UUID.randomUUID(),
) {
    companion object {
        const val Once = "once"
        const val Repeating = "repeating"
        const val Financing = "financing"
    }
}

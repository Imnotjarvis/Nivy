package com.nivy.simulator.item

import androidx.compose.runtime.Immutable
import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import arrow.core.raise.nullable
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.SimulationItemId
import com.nivy.data.model.SimulationItemKind
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.simulator.financing
import com.nivy.wallet.domain.pure.simulator.nominalRate
import java.time.YearMonth

/** The kinds of item the sheet adds: an amount once, an amount that repeats, or a financing. */
enum class ItemType { Once, Repeating, Financing }

/** Why a financing's monthly payment, once typed, makes no rate: the first of these that's so. */
enum class NoRate { NoPrice, NothingToBorrow, NoPayment, PaymentTooLow, PaymentTooHigh }

/**
 * What the add and edit sheet holds, before it's added or saved. Every kind's fields are kept, so
 * switching between kinds keeps what was typed. [month] is when a one-off falls, when a repeating
 * amount starts, and when a financing's purchase is made. [payment] is the monthly payment typed
 * instead of the rate, which is then worked out from it; null while the rate is typed. It starts from
 * [workedPayment], the one the rate made; null once that needn't be hidden.
 */
@Immutable
data class ItemDraft(
    val id: SimulationItemId?,
    val type: ItemType,
    val title: String,
    val income: Boolean,
    val amount: Double,
    val month: YearMonth,
    val every: Int,
    val until: YearMonth?,
    val price: Double,
    val downPayment: Double,
    val payments: Int,
    val rate: Double,
    val payment: Double?,
    val startCosts: Double,
    val paymentCost: Double,
    val finalPayment: Double,
    val on: Boolean,
    val orderNum: Double,
    val workedPayment: Double? = null,
) {
    /** What's borrowed: the price less the down payment. */
    val borrowed: Double get() = price - downPayment

    /** The rate typed, or the one the payment typed works out to; null when there's none. */
    val workedRate: Double?
        get() = if (payment == null) rate else rateOf(payment).getOrNull()

    /** The rate a monthly [payment] works out to, or why there's none. */
    fun rateOf(payment: Double): Either<NoRate, Double> = either {
        ensure(price > 0) { NoRate.NoPrice }
        ensure(borrowed > 0) { NoRate.NothingToBorrow }
        ensure(payment > 0) { NoRate.NoPayment }
        ensureNotNull(nominalRate(borrowed, payments, payment, finalPayment)) {
            val paidBack = payment * payments + finalPayment
            if (paidBack < borrowed) NoRate.PaymentTooLow else NoRate.PaymentTooHigh
        }
    }

    /**
     * What the sheet adds, as the database keeps it, or null while something is missing or wrong:
     * an amount above nothing, an end not before the start, a financing that leaves something to
     * pay back each month.
     */
    fun kind(): SimulationItemKind? = nullable {
        when (type) {
            ItemType.Once -> SimulationItemKind.Once(PositiveDouble.from(amount).getOrNull().bind(), month, income)
            ItemType.Repeating -> {
                ensure(until == null || !until.isBefore(month))
                SimulationItemKind.Repeating(
                    amount = PositiveDouble.from(amount).getOrNull().bind(),
                    months = PositiveInt.from(every).getOrNull().bind(),
                    from = month,
                    until = until,
                    income = income,
                )
            }
            ItemType.Financing -> {
                ensure(downPayment + finalPayment < price)
                SimulationItemKind.Financing(
                    price = PositiveDouble.from(price).getOrNull().bind(),
                    downPayment = NonNegativeDouble.from(downPayment).getOrNull().bind(),
                    payments = PositiveInt.from(payments).getOrNull().bind(),
                    rate = NonNegativeDouble.from(workedRate.bind()).getOrNull().bind(),
                    startCosts = NonNegativeDouble.from(startCosts).getOrNull().bind(),
                    paymentCost = NonNegativeDouble.from(paymentCost).getOrNull().bind(),
                    finalPayment = NonNegativeDouble.from(finalPayment).getOrNull().bind(),
                    start = month,
                )
            }
        }
    }

    /** The draft with the monthly payment typed instead of the rate, starting from the one the rate makes. */
    fun typingPayment(): ItemDraft {
        val worked = (kind() as? SimulationItemKind.Financing)?.let { financing(it, 1.0).payment } ?: 0.0
        return copy(payment = worked, workedPayment = worked)
    }

    /** The draft with the rate typed again, starting from the one the payment works out to. */
    fun typingRate(): ItemDraft = copy(rate = workedRate ?: rate, payment = null, workedPayment = null)

    /** The title, when it isn't blank. */
    fun name(): NotBlankTrimmedString? = NotBlankTrimmedString.from(title).getOrNull()

    companion object {
        /** A new item, money out, falling in [month]: a one-off. */
        fun new(month: YearMonth, orderNum: Double) = ItemDraft(
            id = null,
            type = ItemType.Once,
            title = "",
            income = false,
            amount = 0.0,
            month = month,
            every = 1,
            until = null,
            price = 0.0,
            downPayment = 0.0,
            payments = DefaultPayments,
            rate = 0.0,
            payment = null,
            startCosts = 0.0,
            paymentCost = 0.0,
            finalPayment = 0.0,
            on = true,
            orderNum = orderNum,
        )

        /** [item] to edit, its kind's fields filled in and the others as a new item's. */
        fun of(item: SimulationItem): ItemDraft {
            val kind = item.kind
            val month = when (kind) {
                is SimulationItemKind.Once -> kind.month
                is SimulationItemKind.Repeating -> kind.from
                is SimulationItemKind.Financing -> kind.start
            }
            val blank = new(month, item.orderNum).copy(id = item.id, title = item.title.value, on = item.on)
            return when (kind) {
                is SimulationItemKind.Once -> blank.copy(
                    type = ItemType.Once,
                    amount = kind.amount.value,
                    income = kind.income,
                )
                is SimulationItemKind.Repeating -> blank.copy(
                    type = ItemType.Repeating,
                    amount = kind.amount.value,
                    every = kind.months.value,
                    until = kind.until,
                    income = kind.income,
                )
                is SimulationItemKind.Financing -> blank.copy(
                    type = ItemType.Financing,
                    price = kind.price.value,
                    downPayment = kind.downPayment.value,
                    payments = kind.payments.value,
                    rate = kind.rate.value,
                    startCosts = kind.startCosts.value,
                    paymentCost = kind.paymentCost.value,
                    finalPayment = kind.finalPayment.value,
                )
            }
        }

        // Five years, as car loans often are.
        private const val DefaultPayments = 60
    }
}

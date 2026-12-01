package com.nivy.data.repository.mapper

import arrow.core.Either
import arrow.core.raise.Raise
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import com.nivy.data.db.entity.SimulationEntity
import com.nivy.data.db.entity.SimulationItemEntity
import com.nivy.data.model.Simulation
import com.nivy.data.model.SimulationId
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.SimulationItemId
import com.nivy.data.model.SimulationItemKind
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import java.time.YearMonth
import java.time.format.DateTimeParseException
import javax.inject.Inject

class SimulationMapper @Inject constructor() {
    fun SimulationEntity.toDomain(): Either<String, Simulation> = either {
        Simulation(
            id = SimulationId(id),
            name = NotBlankTrimmedString.from(name).bind(),
            currency = AssetCode.from(currency).bind(),
            orderNum = orderNum,
        )
    }

    fun Simulation.toEntity(): SimulationEntity = SimulationEntity(
        name = name.value,
        currency = currency.code,
        orderNum = orderNum,
        id = id.value,
    )

    fun SimulationItemEntity.toDomain(): Either<String, SimulationItem> = either {
        val item = this@toDomain
        val first = ensureNotNull(yearMonthOrNull(month)) { "Simulation item $id has no month in $month" }
        val kind = when (kind) {
            SimulationItemEntity.Once -> SimulationItemKind.Once(positive(item, amount, "amount"), first, income)
            SimulationItemEntity.Repeating -> repeating(item, first)
            SimulationItemEntity.Financing -> financing(item, first)
            else -> raise("Simulation item $id is of no known kind, $kind")
        }
        SimulationItem(
            id = SimulationItemId(id),
            simulation = SimulationId(simulationId),
            title = NotBlankTrimmedString.from(title).bind(),
            on = enabled,
            kind = kind,
            orderNum = orderNum,
        )
    }

    fun SimulationItem.toEntity(): SimulationItemEntity {
        val item = SimulationItemEntity(
            simulationId = simulation.value,
            title = title.value,
            enabled = on,
            kind = "",
            month = "",
            orderNum = orderNum,
            id = id.value,
        )
        return when (val kind = kind) {
            is SimulationItemKind.Once -> item.copy(
                kind = SimulationItemEntity.Once,
                month = kind.month.toString(),
                amount = kind.amount.value,
                income = kind.income,
            )

            is SimulationItemKind.Repeating -> item.copy(
                kind = SimulationItemEntity.Repeating,
                month = kind.from.toString(),
                amount = kind.amount.value,
                income = kind.income,
                everyMonths = kind.months.value,
                untilMonth = kind.until?.toString(),
            )

            is SimulationItemKind.Financing -> item.copy(
                kind = SimulationItemEntity.Financing,
                month = kind.start.toString(),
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

    private fun Raise<String>.repeating(item: SimulationItemEntity, from: YearMonth): SimulationItemKind.Repeating {
        val until = item.untilMonth?.let {
            ensureNotNull(yearMonthOrNull(it)) { "Simulation item ${item.id} has no last month in $it" }
        }
        ensure(until == null || !until.isBefore(from)) { "Simulation item ${item.id} ends before it starts" }
        return SimulationItemKind.Repeating(
            amount = positive(item, item.amount, "amount"),
            months = PositiveInt.from(required(item, item.everyMonths, "everyMonths")).bind(),
            from = from,
            until = until,
            income = item.income,
        )
    }

    private fun Raise<String>.financing(item: SimulationItemEntity, start: YearMonth): SimulationItemKind.Financing {
        val price = positive(item, item.price, "price")
        val downPayment = nonNegative(item, item.downPayment, "downPayment")
        val finalPayment = nonNegative(item, item.finalPayment, "finalPayment")
        // Something is borrowed, and the monthly payments pay back more than the final one.
        ensure(downPayment.value + finalPayment.value < price.value) {
            "Simulation item ${item.id} leaves nothing to pay back each month"
        }
        return SimulationItemKind.Financing(
            price = price,
            downPayment = downPayment,
            payments = PositiveInt.from(required(item, item.payments, "payments")).bind(),
            rate = nonNegative(item, item.rate, "rate"),
            startCosts = nonNegative(item, item.startCosts, "startCosts"),
            paymentCost = nonNegative(item, item.paymentCost, "paymentCost"),
            finalPayment = finalPayment,
            start = start,
        )
    }

    private fun <T : Any> Raise<String>.required(item: SimulationItemEntity, value: T?, name: String): T =
        ensureNotNull(value) { "Simulation item ${item.id} has no $name" }

    private fun Raise<String>.positive(item: SimulationItemEntity, value: Double?, name: String): PositiveDouble =
        PositiveDouble.from(required(item, value, name)).bind()

    private fun Raise<String>.nonNegative(item: SimulationItemEntity, value: Double?, name: String): NonNegativeDouble =
        NonNegativeDouble.from(required(item, value, name)).bind()
}

// A month as written, "2027-03"; null when it isn't one.
private fun yearMonthOrNull(text: String): YearMonth? = try {
    YearMonth.parse(text)
} catch (_: DateTimeParseException) {
    null
}

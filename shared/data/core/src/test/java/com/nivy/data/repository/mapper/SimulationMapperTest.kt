package com.nivy.data.repository.mapper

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
import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.YearMonth
import java.util.UUID

class SimulationMapperTest {
    private val mapper = SimulationMapper()

    @Test
    fun `maps a simulation to domain and back`() {
        val simulation = with(mapper) { CarEntity.toDomain() }.shouldBeRight()

        simulation shouldBe Car
        with(mapper) { simulation.toEntity() } shouldBe CarEntity
    }

    @Test
    fun `a simulation without a name or a currency isn't valid`() {
        with(mapper) { CarEntity.copy(name = " ").toDomain() }.shouldBeLeft()
        with(mapper) { CarEntity.copy(currency = "").toDomain() }.shouldBeLeft()
    }

    @Test
    fun `each kind of item maps to domain and back`() {
        listOf(LoanEntity to Loan, InsuranceEntity to Insurance, TyresEntity to Tyres).forEach { (entity, item) ->
            val mapped = with(mapper) { entity.toDomain() }.shouldBeRight()

            mapped shouldBe item
            with(mapper) { mapped.toEntity() } shouldBe entity
        }
    }

    @Test
    fun `a repeating item that doesn't end maps back without its last month`() {
        val forever = InsuranceEntity.copy(untilMonth = null)

        val item = with(mapper) { forever.toDomain() }.shouldBeRight()

        (item.kind as SimulationItemKind.Repeating).until shouldBe null
        with(mapper) { item.toEntity() } shouldBe forever
    }

    @Test
    fun `an item of no known kind, or without a month, isn't valid`() {
        with(mapper) { TyresEntity.copy(kind = "weekly").toDomain() }.shouldBeLeft()
        with(mapper) { TyresEntity.copy(month = "November").toDomain() }.shouldBeLeft()
        with(mapper) { InsuranceEntity.copy(untilMonth = "later").toDomain() }.shouldBeLeft()
    }

    @Test
    fun `an item without what its kind needs isn't valid`() {
        with(mapper) { TyresEntity.copy(amount = null).toDomain() }.shouldBeLeft()
        with(mapper) { TyresEntity.copy(amount = 0.0).toDomain() }.shouldBeLeft()
        with(mapper) { InsuranceEntity.copy(everyMonths = null).toDomain() }.shouldBeLeft()
        with(mapper) { InsuranceEntity.copy(everyMonths = 0).toDomain() }.shouldBeLeft()
        with(mapper) { LoanEntity.copy(payments = null).toDomain() }.shouldBeLeft()
        with(mapper) { LoanEntity.copy(rate = -0.01).toDomain() }.shouldBeLeft()
    }

    @Test
    fun `a repeating item that ends before it starts isn't valid`() {
        with(mapper) { InsuranceEntity.copy(untilMonth = "2027-02").toDomain() }.shouldBeLeft()
    }

    @Test
    fun `a financing that leaves nothing to pay back each month isn't valid`() {
        // the down payment pays it all, or with the final payment does
        with(mapper) { LoanEntity.copy(downPayment = 15_900.0).toDomain() }.shouldBeLeft()
        with(mapper) { LoanEntity.copy(finalPayment = 11_000.0).toDomain() }.shouldBeLeft()
    }

    private companion object {
        val CarId: UUID = UUID.randomUUID()

        val CarEntity = SimulationEntity(name = "First car", currency = "EUR", orderNum = 1.0, id = CarId)
        val Car = Simulation(
            id = SimulationId(CarId),
            name = NotBlankTrimmedString.unsafe("First car"),
            currency = AssetCode.EUR,
            orderNum = 1.0,
        )

        val LoanEntity = SimulationItemEntity(
            simulationId = CarId,
            title = "Car loan",
            enabled = true,
            kind = SimulationItemEntity.Financing,
            month = "2027-03",
            price = 15_900.0,
            downPayment = 4_900.0,
            payments = 60,
            rate = 0.0645,
            startCosts = 316.0,
            paymentCost = 3.5,
            finalPayment = 0.0,
            orderNum = 0.0,
            id = UUID.randomUUID(),
        )
        val Loan = SimulationItem(
            id = SimulationItemId(LoanEntity.id),
            simulation = SimulationId(CarId),
            title = NotBlankTrimmedString.unsafe("Car loan"),
            on = true,
            kind = SimulationItemKind.Financing(
                price = PositiveDouble.unsafe(15_900.0),
                downPayment = NonNegativeDouble.unsafe(4_900.0),
                payments = PositiveInt.unsafe(60),
                rate = NonNegativeDouble.unsafe(0.0645),
                startCosts = NonNegativeDouble.unsafe(316.0),
                paymentCost = NonNegativeDouble.unsafe(3.5),
                finalPayment = NonNegativeDouble.unsafe(0.0),
                start = YearMonth.of(2027, 3),
            ),
            orderNum = 0.0,
        )

        val InsuranceEntity = SimulationItemEntity(
            simulationId = CarId,
            title = "Car insurance",
            enabled = true,
            kind = SimulationItemEntity.Repeating,
            month = "2027-03",
            amount = 480.0,
            everyMonths = 12,
            untilMonth = "2031-03",
            orderNum = 1.0,
            id = UUID.randomUUID(),
        )
        val Insurance = SimulationItem(
            id = SimulationItemId(InsuranceEntity.id),
            simulation = SimulationId(CarId),
            title = NotBlankTrimmedString.unsafe("Car insurance"),
            on = true,
            kind = SimulationItemKind.Repeating(
                amount = PositiveDouble.unsafe(480.0),
                months = PositiveInt.unsafe(12),
                from = YearMonth.of(2027, 3),
                until = YearMonth.of(2031, 3),
                income = false,
            ),
            orderNum = 1.0,
        )

        // Money in, switched off.
        val TyresEntity = SimulationItemEntity(
            simulationId = CarId,
            title = "Old car sold",
            enabled = false,
            kind = SimulationItemEntity.Once,
            month = "2027-03",
            amount = 2_500.0,
            income = true,
            orderNum = 2.0,
            id = UUID.randomUUID(),
        )
        val Tyres = SimulationItem(
            id = SimulationItemId(TyresEntity.id),
            simulation = SimulationId(CarId),
            title = NotBlankTrimmedString.unsafe("Old car sold"),
            on = false,
            kind = SimulationItemKind.Once(
                amount = PositiveDouble.unsafe(2_500.0),
                month = YearMonth.of(2027, 3),
                income = true,
            ),
            orderNum = 2.0,
        )
    }
}

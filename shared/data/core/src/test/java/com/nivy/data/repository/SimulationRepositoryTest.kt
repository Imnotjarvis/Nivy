package com.nivy.data.repository

import com.nivy.base.TestDispatchersProvider
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.fake.FakeSimulationDao
import com.nivy.data.db.entity.SimulationEntity
import com.nivy.data.db.entity.SimulationItemEntity
import com.nivy.data.model.Simulation
import com.nivy.data.model.SimulationId
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.SimulationItemId
import com.nivy.data.model.SimulationItemKind
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.mapper.SimulationMapper
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.YearMonth
import java.util.UUID

class SimulationRepositoryTest {
    private val dao = FakeSimulationDao()
    private val repository = SimulationRepository(
        simulationDao = dao,
        writeSimulationDao = dao,
        mapper = SimulationMapper(),
        databaseTransaction = FakeDatabaseTransaction(),
        dispatchersProvider = TestDispatchersProvider,
    )

    @Test
    fun `a simulation and its items read back as they were saved`() = runTest {
        // when
        repository.save(Car)
        repository.saveItem(Tyres)

        // then
        repository.findAll() shouldBe listOf(Car)
        repository.findById(Car.id) shouldBe Car
        repository.findItems(Car.id) shouldBe listOf(Tyres)
    }

    @Test
    fun `deleting a simulation takes its items, and leaves the others' alone`() = runTest {
        // given
        val holiday = Car.copy(id = SimulationId(UUID.randomUUID()), name = NotBlankTrimmedString.unsafe("Holiday"))
        val flights = Tyres.copy(id = SimulationItemId(UUID.randomUUID()), simulation = holiday.id)
        repository.save(Car)
        repository.save(holiday)
        repository.saveItem(Tyres)
        repository.saveItem(flights)

        // when
        repository.deleteById(Car.id)

        // then
        repository.findAll() shouldBe listOf(holiday)
        repository.findItems(Car.id).shouldBeEmpty()
        repository.findItems(holiday.id) shouldBe listOf(flights)
    }

    @Test
    fun `rows that aren't valid are left out`() = runTest {
        // given a simulation without a name, and an item of no known kind
        dao.save(SimulationEntity(name = "", currency = "EUR"))
        repository.save(Car)
        dao.saveItem(
            SimulationItemEntity(
                simulationId = Car.id.value,
                title = "Tyres",
                enabled = true,
                kind = "weekly",
                month = "2027-11",
            )
        )

        // then
        repository.findAll() shouldBe listOf(Car)
        repository.findItems(Car.id).shouldBeEmpty()
    }

    @Test
    fun `delete all takes every simulation and item`() = runTest {
        // given
        repository.save(Car)
        repository.saveItem(Tyres)

        // when
        repository.deleteAll()

        // then
        repository.findAll().shouldBeEmpty()
        dao.findAllItems().shouldBeEmpty()
    }

    /** The fake has no transactions; the block simply runs. */
    private class FakeDatabaseTransaction : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R = block()
    }

    private companion object {
        val Car = Simulation(
            id = SimulationId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("First car"),
            currency = AssetCode.EUR,
            orderNum = 0.0,
        )
        val Tyres = SimulationItem(
            id = SimulationItemId(UUID.randomUUID()),
            simulation = Car.id,
            title = NotBlankTrimmedString.unsafe("Winter tyres"),
            on = true,
            kind = SimulationItemKind.Once(PositiveDouble.unsafe(420.0), YearMonth.of(2027, 11), income = false),
            orderNum = 0.0,
        )
    }
}

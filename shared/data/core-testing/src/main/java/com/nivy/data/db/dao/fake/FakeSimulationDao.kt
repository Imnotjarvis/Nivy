package com.nivy.data.db.dao.fake

import com.nivy.data.db.dao.read.SimulationDao
import com.nivy.data.db.dao.write.WriteSimulationDao
import com.nivy.data.db.entity.SimulationEntity
import com.nivy.data.db.entity.SimulationItemEntity
import org.jetbrains.annotations.VisibleForTesting
import java.util.UUID

@VisibleForTesting
class FakeSimulationDao : SimulationDao, WriteSimulationDao {
    private val simulations = mutableListOf<SimulationEntity>()
    private val items = mutableListOf<SimulationItemEntity>()

    override suspend fun findAll(): List<SimulationEntity> = simulations.sortedBy { it.orderNum }

    override suspend fun findById(id: UUID): SimulationEntity? = simulations.find { it.id == id }

    override suspend fun findItems(simulationId: UUID): List<SimulationItemEntity> =
        items.filter { it.simulationId == simulationId }.sortedBy { it.orderNum }

    override suspend fun findAllItems(): List<SimulationItemEntity> = items.sortedBy { it.orderNum }

    override suspend fun save(value: SimulationEntity) {
        simulations.upsert(value) { it.id == value.id }
    }

    override suspend fun saveMany(values: List<SimulationEntity>) {
        values.forEach { save(it) }
    }

    override suspend fun saveItem(value: SimulationItemEntity) {
        items.upsert(value) { it.id == value.id }
    }

    override suspend fun saveItems(values: List<SimulationItemEntity>) {
        values.forEach { saveItem(it) }
    }

    override suspend fun deleteById(id: UUID) {
        simulations.removeIf { it.id == id }
    }

    override suspend fun deleteItemsOf(simulationId: UUID) {
        items.removeIf { it.simulationId == simulationId }
    }

    override suspend fun deleteItemById(id: UUID) {
        items.removeIf { it.id == id }
    }

    override suspend fun deleteAll() {
        simulations.clear()
    }

    override suspend fun deleteAllItems() {
        items.clear()
    }
}

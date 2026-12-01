package com.nivy.data.repository

import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.read.SimulationDao
import com.nivy.data.db.dao.write.WriteSimulationDao
import com.nivy.data.model.Simulation
import com.nivy.data.model.SimulationId
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.SimulationItemId
import com.nivy.data.repository.mapper.SimulationMapper
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Simulations and their items; those that aren't valid are left out. */
class SimulationRepository @Inject constructor(
    private val simulationDao: SimulationDao,
    private val writeSimulationDao: WriteSimulationDao,
    private val mapper: SimulationMapper,
    private val databaseTransaction: DatabaseTransaction,
    private val dispatchersProvider: DispatchersProvider,
) {
    /** In their order. */
    suspend fun findAll(): List<Simulation> = withContext(dispatchersProvider.io) {
        simulationDao.findAll().mapNotNull { with(mapper) { it.toDomain() }.orLogged() }
    }

    suspend fun findById(id: SimulationId): Simulation? = withContext(dispatchersProvider.io) {
        simulationDao.findById(id.value)?.let { with(mapper) { it.toDomain() }.orLogged() }
    }

    /** [simulation]'s items, in their order. */
    suspend fun findItems(simulation: SimulationId): List<SimulationItem> = withContext(dispatchersProvider.io) {
        simulationDao.findItems(simulation.value).mapNotNull { with(mapper) { it.toDomain() }.orLogged() }
    }

    suspend fun save(value: Simulation): Unit = withContext(dispatchersProvider.io) {
        writeSimulationDao.save(with(mapper) { value.toEntity() })
    }

    suspend fun saveItem(value: SimulationItem): Unit = withContext(dispatchersProvider.io) {
        writeSimulationDao.saveItem(with(mapper) { value.toEntity() })
    }

    /** [id] and its items: one database transaction, so that no item is left without its simulation. */
    suspend fun deleteById(id: SimulationId): Unit = withContext(dispatchersProvider.io) {
        databaseTransaction.run {
            writeSimulationDao.deleteItemsOf(id.value)
            writeSimulationDao.deleteById(id.value)
        }
    }

    suspend fun deleteItemById(id: SimulationItemId): Unit = withContext(dispatchersProvider.io) {
        writeSimulationDao.deleteItemById(id.value)
    }

    /** Every simulation and item, as Delete all does in its one database transaction. */
    suspend fun deleteAll(): Unit = withContext(dispatchersProvider.io) {
        writeSimulationDao.deleteAllItems()
        writeSimulationDao.deleteAll()
    }
}

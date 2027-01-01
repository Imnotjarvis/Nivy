package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nivy.data.db.entity.SimulationEntity
import com.nivy.data.db.entity.SimulationItemEntity
import java.util.UUID

@Dao
interface SimulationDao {
    @Query("SELECT * FROM simulations ORDER BY orderNum ASC")
    suspend fun findAll(): List<SimulationEntity>

    @Query("SELECT * FROM simulation_items WHERE simulationId = :simulationId ORDER BY orderNum ASC")
    suspend fun findItems(simulationId: UUID): List<SimulationItemEntity>

    @Query("SELECT * FROM simulation_items ORDER BY orderNum ASC")
    suspend fun findAllItems(): List<SimulationItemEntity>

    @Upsert
    suspend fun save(value: SimulationEntity)

    @Upsert
    suspend fun saveMany(values: List<SimulationEntity>)

    @Upsert
    suspend fun saveItem(value: SimulationItemEntity)

    @Upsert
    suspend fun saveItems(values: List<SimulationItemEntity>)

    @Query("DELETE FROM simulations WHERE id = :id")
    suspend fun deleteById(id: UUID)

    @Query("DELETE FROM simulation_items WHERE simulationId = :simulationId")
    suspend fun deleteItemsOf(simulationId: UUID)

    @Query("DELETE FROM simulation_items WHERE id = :id")
    suspend fun deleteItemById(id: UUID)

    @Query("DELETE FROM simulations")
    suspend fun deleteAll()

    @Query("DELETE FROM simulation_items")
    suspend fun deleteAllItems()
}

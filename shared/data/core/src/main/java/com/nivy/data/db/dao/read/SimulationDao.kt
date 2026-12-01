package com.nivy.data.db.dao.read

import androidx.room.Dao
import androidx.room.Query
import com.nivy.data.db.entity.SimulationEntity
import com.nivy.data.db.entity.SimulationItemEntity
import java.util.UUID

@Dao
interface SimulationDao {
    @Query("SELECT * FROM simulations ORDER BY orderNum ASC")
    suspend fun findAll(): List<SimulationEntity>

    @Query("SELECT * FROM simulations WHERE id = :id")
    suspend fun findById(id: UUID): SimulationEntity?

    @Query("SELECT * FROM simulation_items WHERE simulationId = :simulationId ORDER BY orderNum ASC")
    suspend fun findItems(simulationId: UUID): List<SimulationItemEntity>

    @Query("SELECT * FROM simulation_items ORDER BY orderNum ASC")
    suspend fun findAllItems(): List<SimulationItemEntity>
}

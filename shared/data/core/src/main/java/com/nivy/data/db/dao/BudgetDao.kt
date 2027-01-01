package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nivy.data.db.entity.BudgetEntity
import java.util.UUID

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY orderId ASC")
    suspend fun findAll(): List<BudgetEntity>

    @Query("SELECT MAX(orderId) FROM budgets")
    suspend fun findMaxOrderNum(): Double?

    @Upsert
    suspend fun save(value: BudgetEntity)

    @Upsert
    suspend fun saveMany(value: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: UUID)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

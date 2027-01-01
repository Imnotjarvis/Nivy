package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nivy.data.db.entity.LoanEntity
import java.util.UUID

@Dao
interface LoanDao {
    @Query("SELECT * FROM loans ORDER BY orderNum ASC")
    suspend fun findAll(): List<LoanEntity>

    @Query("SELECT * FROM loans WHERE id = :id")
    suspend fun findById(id: UUID): LoanEntity?

    @Query("SELECT MAX(orderNum) FROM loans")
    suspend fun findMaxOrderNum(): Double?

    @Upsert
    suspend fun save(value: LoanEntity)

    @Upsert
    suspend fun saveMany(value: List<LoanEntity>)

    @Query("DELETE FROM loans WHERE id = :id")
    suspend fun deleteById(id: UUID)

    @Query("DELETE FROM loans")
    suspend fun deleteAll()
}

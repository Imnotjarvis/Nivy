package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nivy.data.db.entity.PaymentSourceEntity

@Dao
interface PaymentSourceDao {
    @Query("SELECT * FROM payment_sources")
    suspend fun findAll(): List<PaymentSourceEntity>

    @Upsert
    suspend fun save(value: PaymentSourceEntity)

    @Upsert
    suspend fun saveMany(values: List<PaymentSourceEntity>)

    @Query("DELETE FROM payment_sources WHERE kind = :kind AND id = :id")
    suspend fun delete(kind: String, id: String)

    @Query("DELETE FROM payment_sources")
    suspend fun deleteAll()
}

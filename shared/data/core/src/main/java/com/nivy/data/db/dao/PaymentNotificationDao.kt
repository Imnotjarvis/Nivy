package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nivy.data.db.entity.PaymentNotificationEntity
import java.time.Instant
import java.util.UUID

@Dao
interface PaymentNotificationDao {
    @Query("SELECT * FROM payment_notifications WHERE postTime >= :since ORDER BY postTime DESC")
    suspend fun findSince(since: Instant): List<PaymentNotificationEntity>

    @Query("SELECT * FROM payment_notifications WHERE id = :id")
    suspend fun findById(id: UUID): PaymentNotificationEntity?

    @Upsert
    suspend fun save(value: PaymentNotificationEntity)

    @Query("DELETE FROM payment_notifications WHERE postTime < :before")
    suspend fun deleteOlderThan(before: Instant)

    @Query("DELETE FROM payment_notifications")
    suspend fun deleteAll()
}

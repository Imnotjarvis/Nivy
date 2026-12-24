package com.nivy.data.db.dao.fake

import com.nivy.data.db.dao.read.PaymentNotificationDao
import com.nivy.data.db.dao.write.WritePaymentNotificationDao
import com.nivy.data.db.entity.PaymentNotificationEntity
import org.jetbrains.annotations.VisibleForTesting
import java.time.Instant
import java.util.UUID

@VisibleForTesting
class FakePaymentNotificationDao : PaymentNotificationDao, WritePaymentNotificationDao {
    private val items = mutableListOf<PaymentNotificationEntity>()

    override suspend fun findSince(since: Instant): List<PaymentNotificationEntity> =
        items.filter { it.postTime >= since }.sortedByDescending { it.postTime }

    override suspend fun findById(id: UUID): PaymentNotificationEntity? = items.find { it.id == id }

    override suspend fun save(value: PaymentNotificationEntity) {
        items.upsert(value) { it.id == value.id }
    }

    override suspend fun deleteOlderThan(before: Instant) {
        items.removeIf { it.postTime < before }
    }

    override suspend fun deleteAll() {
        items.clear()
    }
}

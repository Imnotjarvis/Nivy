package com.nivy.data.repository

import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.db.dao.read.PaymentNotificationDao
import com.nivy.data.db.dao.read.PaymentSourceDao
import com.nivy.data.db.dao.write.WritePaymentNotificationDao
import com.nivy.data.db.dao.write.WritePaymentSourceDao
import com.nivy.data.db.entity.PaymentNotificationEntity
import com.nivy.data.db.entity.PaymentSourceEntity
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/** The payments the chosen apps' notifications told of, and the apps and cards they're paid from. */
class PaymentNotificationRepository @Inject constructor(
    private val paymentNotificationDao: PaymentNotificationDao,
    private val writePaymentNotificationDao: WritePaymentNotificationDao,
    private val paymentSourceDao: PaymentSourceDao,
    private val writePaymentSourceDao: WritePaymentSourceDao,
    private val dispatchersProvider: DispatchersProvider,
) {
    /** Those posted from [since] on, the newest first. */
    suspend fun findSince(since: Instant): List<PaymentNotificationEntity> = withContext(dispatchersProvider.io) {
        paymentNotificationDao.findSince(since)
    }

    suspend fun findById(id: UUID): PaymentNotificationEntity? = withContext(dispatchersProvider.io) {
        paymentNotificationDao.findById(id)
    }

    suspend fun save(value: PaymentNotificationEntity): Unit = withContext(dispatchersProvider.io) {
        writePaymentNotificationDao.save(value)
    }

    suspend fun deleteOlderThan(before: Instant): Unit = withContext(dispatchersProvider.io) {
        writePaymentNotificationDao.deleteOlderThan(before)
    }

    suspend fun findSources(): List<PaymentSourceEntity> = withContext(dispatchersProvider.io) {
        paymentSourceDao.findAll()
    }

    suspend fun saveSource(value: PaymentSourceEntity): Unit = withContext(dispatchersProvider.io) {
        writePaymentSourceDao.save(value)
    }

    /** [kind] and [id] as [PaymentSourceEntity] has them. */
    suspend fun deleteSource(kind: String, id: String): Unit = withContext(dispatchersProvider.io) {
        writePaymentSourceDao.delete(kind, id)
    }

    /** Every payment read, app and card, as Delete all does in its one database transaction. */
    suspend fun deleteAll(): Unit = withContext(dispatchersProvider.io) {
        writePaymentNotificationDao.deleteAll()
        writePaymentSourceDao.deleteAll()
    }
}

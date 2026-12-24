package com.nivy.data.repository

import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.db.dao.read.KnownShopDao
import com.nivy.data.db.dao.read.PaymentNotificationDao
import com.nivy.data.db.dao.read.PaymentSourceDao
import com.nivy.data.db.dao.write.WriteKnownShopDao
import com.nivy.data.db.dao.write.WritePaymentNotificationDao
import com.nivy.data.db.dao.write.WritePaymentSourceDao
import com.nivy.data.db.entity.KnownShopEntity
import com.nivy.data.db.entity.PaymentNotificationEntity
import com.nivy.data.db.entity.PaymentSourceEntity
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/** The payments the chosen apps' notifications told of, the apps and cards they're paid from, and their shops. */
class PaymentNotificationRepository @Inject constructor(
    private val paymentNotificationDao: PaymentNotificationDao,
    private val writePaymentNotificationDao: WritePaymentNotificationDao,
    private val paymentSourceDao: PaymentSourceDao,
    private val writePaymentSourceDao: WritePaymentSourceDao,
    private val knownShopDao: KnownShopDao,
    private val writeKnownShopDao: WriteKnownShopDao,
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

    /** The shop a payment was from, by its [name] as [KnownShopEntity] has it. */
    suspend fun findShop(name: String): KnownShopEntity? = withContext(dispatchersProvider.io) {
        knownShopDao.findByName(name)
    }

    suspend fun saveShop(value: KnownShopEntity): Unit = withContext(dispatchersProvider.io) {
        writeKnownShopDao.save(value)
    }

    /** Every payment read, app, card and shop, as Delete all does in its one database transaction. */
    suspend fun deleteAll(): Unit = withContext(dispatchersProvider.io) {
        writePaymentNotificationDao.deleteAll()
        writePaymentSourceDao.deleteAll()
        writeKnownShopDao.deleteAll()
    }
}

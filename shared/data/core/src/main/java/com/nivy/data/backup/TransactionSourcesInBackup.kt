package com.nivy.data.backup

import com.nivy.data.db.dao.read.AccountDao
import com.nivy.data.db.dao.read.KnownShopDao
import com.nivy.data.db.dao.read.PaymentSourceDao
import com.nivy.data.db.dao.read.QuickAddDao
import com.nivy.data.db.dao.write.WriteKnownShopDao
import com.nivy.data.db.dao.write.WritePaymentSourceDao
import com.nivy.data.db.dao.write.WriteQuickAddDao
import com.nivy.data.db.entity.KnownShopEntity
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.db.entity.QuickAddEntity
import javax.inject.Inject

/**
 * What adds transactions besides the editor, as a backup carries it: the quick adds, and the apps,
 * cards and shops of the payments read from notifications. The payments read stay on the phone.
 */
class TransactionSourcesInBackup @Inject constructor(
    private val quickAddDao: QuickAddDao,
    private val quickAddWriter: WriteQuickAddDao,
    private val paymentSourceDao: PaymentSourceDao,
    private val paymentSourceWriter: WritePaymentSourceDao,
    private val knownShopDao: KnownShopDao,
    private val knownShopWriter: WriteKnownShopDao,
    private val accountDao: AccountDao,
) {
    suspend fun quickAdds(): List<QuickAddEntity> = quickAddDao.findAll()

    suspend fun paymentSources(): List<PaymentSourceEntity> = paymentSourceDao.findAll()

    suspend fun knownShops(): List<KnownShopEntity> = knownShopDao.findAll()

    /** Saves [backup]'s, once its accounts are in: an app or a card whose account isn't there is left out. */
    suspend fun restore(backup: NivyCompleteData) {
        quickAddWriter.saveMany(backup.quickAdds)
        val accounts = accountDao.findAll().mapTo(mutableSetOf()) { it.id }
        paymentSourceWriter.saveMany(backup.paymentSources.filter { it.accountId in accounts })
        knownShopWriter.saveMany(backup.knownShops)
    }
}

package com.nivy.data.db.dao.fake

import com.nivy.data.db.dao.read.PlannedPaymentRuleDao
import com.nivy.data.db.dao.write.WritePlannedPaymentRuleDao
import com.nivy.data.db.entity.PlannedPaymentRuleEntity
import org.jetbrains.annotations.VisibleForTesting
import java.util.UUID

@VisibleForTesting
class FakePlannedPaymentDao : PlannedPaymentRuleDao, WritePlannedPaymentRuleDao {
    private val items = mutableListOf<PlannedPaymentRuleEntity>()

    override suspend fun findAll(): List<PlannedPaymentRuleEntity> {
        return items
    }

    override suspend fun findAllByOneTime(oneTime: Boolean): List<PlannedPaymentRuleEntity> {
        return items.filter { it.oneTime == oneTime }
            .sortedWith(compareByDescending<PlannedPaymentRuleEntity> { it.amount }.thenBy { it.startDate })
    }

    override suspend fun findAllAutomatic(): List<PlannedPaymentRuleEntity> = items.filter { it.automatic }

    override suspend fun findById(id: UUID): PlannedPaymentRuleEntity? {
        return items.find { it.id == id }
    }

    override suspend fun countPlannedPayments(): Long {
        return items.size.toLong()
    }

    override suspend fun save(value: PlannedPaymentRuleEntity) {
        items.upsert(value) { it.id == value.id }
    }

    override suspend fun saveMany(value: List<PlannedPaymentRuleEntity>) {
        value.forEach { save(it) }
    }

    override suspend fun deleteAllByAccountId(accountId: UUID) {
        items.removeIf { it.accountId == accountId || it.toAccountId == accountId }
    }

    override suspend fun deleteById(id: UUID) {
        items.removeIf { it.id == id }
    }

    override suspend fun deleteAll() {
        items.clear()
    }
}

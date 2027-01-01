package com.nivy.data.db.dao.fake

import com.nivy.data.db.dao.BudgetDao
import com.nivy.data.db.entity.BudgetEntity
import org.jetbrains.annotations.VisibleForTesting
import java.util.UUID

@VisibleForTesting
class FakeBudgetDao : BudgetDao {
    private val items = mutableListOf<BudgetEntity>()

    override suspend fun findAll(): List<BudgetEntity> {
        return items.sortedBy { it.orderId }
    }

    override suspend fun findMaxOrderNum(): Double? {
        return items.maxOfOrNull { it.orderId }
    }

    override suspend fun save(value: BudgetEntity) {
        items.upsert(value) { it.id == value.id }
    }

    override suspend fun saveMany(value: List<BudgetEntity>) {
        value.forEach { save(it) }
    }

    override suspend fun deleteById(id: UUID) {
        items.removeIf { it.id == id }
    }

    override suspend fun deleteAll() {
        items.clear()
    }
}

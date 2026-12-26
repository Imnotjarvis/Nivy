package com.nivy.data.db.dao.fake

import com.nivy.data.db.dao.read.CategoryDao
import com.nivy.data.db.dao.write.WriteCategoryDao
import com.nivy.data.db.entity.CategoryEntity
import org.jetbrains.annotations.VisibleForTesting
import java.util.UUID

/**
 * @param transactions what can name a category, with the [plannedPayments] and the [quickAdds]: one that's
 * deleted, or isn't there, is taken off them, as the database's queries do. None unless given.
 */
@VisibleForTesting
class FakeCategoryDao(
    private val transactions: FakeTransactionDao = FakeTransactionDao(),
    private val plannedPayments: FakePlannedPaymentDao = FakePlannedPaymentDao(),
    private val quickAdds: FakeQuickAddDao = FakeQuickAddDao(),
) : CategoryDao, WriteCategoryDao {
    private val items = mutableListOf<CategoryEntity>()

    override suspend fun findAll(): List<CategoryEntity> {
        return items.toList()
    }

    override suspend fun findById(id: UUID): CategoryEntity? {
        return items.find { it.id == id }
    }

    override suspend fun findMaxOrderNum(): Double? {
        return items.maxOfOrNull { it.orderNum }
    }

    override suspend fun save(value: CategoryEntity) {
        val existingItemIndex = items.indexOfFirst { it.id == value.id }
        if (existingItemIndex > -1) {
            items[existingItemIndex] = value
        } else {
            items.add(value)
        }
    }

    override suspend fun saveMany(values: List<CategoryEntity>) {
        values.forEach { save(it) }
    }

    override suspend fun uncategorizeTransactions(id: UUID) = uncategorizeTransactions { it == id }

    override suspend fun uncategorizePlannedPaymentRules(id: UUID) = uncategorizePlannedPaymentRules { it == id }

    override suspend fun uncategorizeQuickAdds(id: UUID) = uncategorizeQuickAdds { it == id }

    override suspend fun uncategorizeTransactionsOfMissing() = uncategorizeTransactions(::isMissing)

    override suspend fun uncategorizePlannedPaymentRulesOfMissing() = uncategorizePlannedPaymentRules(::isMissing)

    override suspend fun uncategorizeQuickAddsOfMissing() = uncategorizeQuickAdds(::isMissing)

    private fun isMissing(id: UUID) = items.none { it.id == id }

    private suspend fun uncategorizeTransactions(of: (UUID) -> Boolean) = transactions.findAll()
        .filter { it.categoryId?.let(of) == true }
        .forEach { transactions.save(it.copy(categoryId = null)) }

    private suspend fun uncategorizePlannedPaymentRules(of: (UUID) -> Boolean) = plannedPayments.findAll()
        .filter { it.categoryId?.let(of) == true }
        .forEach { plannedPayments.save(it.copy(categoryId = null)) }

    private suspend fun uncategorizeQuickAdds(of: (UUID) -> Boolean) = quickAdds.findAll()
        .filter { it.categoryId?.let(of) == true }
        .forEach { quickAdds.save(it.copy(categoryId = null)) }

    override suspend fun deleteCategoryRow(id: UUID) {
        items.removeIf { it.id == id }
    }

    override suspend fun deleteAll() {
        items.clear()
    }
}

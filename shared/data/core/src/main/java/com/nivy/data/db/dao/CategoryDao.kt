package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.nivy.data.db.entity.CategoryEntity
import java.util.UUID

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY orderNum ASC")
    suspend fun findAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun findById(id: UUID): CategoryEntity?

    @Upsert
    suspend fun save(value: CategoryEntity)

    @Upsert
    suspend fun saveMany(values: List<CategoryEntity>)

    /** Deletes the category. Its transactions, planned payments and quick adds stay, without a category. */
    @Transaction
    suspend fun deleteById(id: UUID) {
        uncategorizeTransactions(id)
        uncategorizePlannedPaymentRules(id)
        uncategorizeQuickAdds(id)
        deleteCategoryRow(id)
    }

    @Query("UPDATE transactions SET categoryId = NULL WHERE categoryId = :id")
    suspend fun uncategorizeTransactions(id: UUID)

    @Query("UPDATE planned_payment_rules SET categoryId = NULL WHERE categoryId = :id")
    suspend fun uncategorizePlannedPaymentRules(id: UUID)

    @Query("UPDATE quick_adds SET categoryId = NULL WHERE categoryId = :id")
    suspend fun uncategorizeQuickAdds(id: UUID)

    /**
     * Leaves the transactions, planned payments and quick adds that name a category that isn't there
     * without one, as [deleteById] does with a deleted one's.
     */
    @Transaction
    suspend fun uncategorizeMissing() {
        uncategorizeTransactionsOfMissing()
        uncategorizePlannedPaymentRulesOfMissing()
        uncategorizeQuickAddsOfMissing()
    }

    @Query("UPDATE transactions SET categoryId = NULL WHERE categoryId NOT IN (SELECT id FROM categories)")
    suspend fun uncategorizeTransactionsOfMissing()

    @Query("UPDATE planned_payment_rules SET categoryId = NULL WHERE categoryId NOT IN (SELECT id FROM categories)")
    suspend fun uncategorizePlannedPaymentRulesOfMissing()

    @Query("UPDATE quick_adds SET categoryId = NULL WHERE categoryId NOT IN (SELECT id FROM categories)")
    suspend fun uncategorizeQuickAddsOfMissing()

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategoryRow(id: UUID)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

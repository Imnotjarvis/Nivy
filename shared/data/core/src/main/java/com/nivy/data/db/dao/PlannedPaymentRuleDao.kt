package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nivy.data.db.entity.PlannedPaymentRuleEntity
import java.util.UUID

@Dao
interface PlannedPaymentRuleDao {
    @Query("SELECT * FROM planned_payment_rules ORDER BY amount DESC, startDate ASC")
    suspend fun findAll(): List<PlannedPaymentRuleEntity>

    @Query(
        "SELECT * FROM planned_payment_rules WHERE oneTime = :oneTime ORDER BY amount DESC, startDate ASC"
    )
    suspend fun findAllByOneTime(oneTime: Boolean): List<PlannedPaymentRuleEntity>

    @Query("SELECT * FROM planned_payment_rules WHERE automatic = 1")
    suspend fun findAllAutomatic(): List<PlannedPaymentRuleEntity>

    @Query("SELECT * FROM planned_payment_rules WHERE id = :id")
    suspend fun findById(id: UUID): PlannedPaymentRuleEntity?

    @Query("SELECT COUNT(*) FROM planned_payment_rules")
    suspend fun countPlannedPayments(): Long

    @Upsert
    suspend fun save(value: PlannedPaymentRuleEntity)

    @Upsert
    suspend fun saveMany(value: List<PlannedPaymentRuleEntity>)

    // An account's: its incomes and expenses, and the transfers out of it or into it.
    @Query("DELETE FROM planned_payment_rules WHERE accountId = :accountId OR toAccountId = :accountId")
    suspend fun deleteAllByAccountId(accountId: UUID)

    @Query("DELETE FROM planned_payment_rules WHERE id = :id")
    suspend fun deleteById(id: UUID)

    @Query("DELETE FROM planned_payment_rules")
    suspend fun deleteAll()
}

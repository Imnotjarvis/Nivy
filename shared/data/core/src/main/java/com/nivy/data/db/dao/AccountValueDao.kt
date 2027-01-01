package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nivy.data.db.entity.AccountValueEntity
import java.util.UUID

@Dao
interface AccountValueDao {
    @Query("SELECT * FROM account_values ORDER BY time")
    suspend fun findAll(): List<AccountValueEntity>

    @Query("SELECT * FROM account_values WHERE accountId = :accountId ORDER BY time")
    suspend fun findByAccountId(accountId: UUID): List<AccountValueEntity>

    @Upsert
    suspend fun save(value: AccountValueEntity)

    @Upsert
    suspend fun saveMany(values: List<AccountValueEntity>)

    @Query("DELETE FROM account_values WHERE id = :id")
    suspend fun deleteById(id: UUID)

    @Query("DELETE FROM account_values WHERE accountId = :accountId")
    suspend fun deleteAllByAccountId(accountId: UUID)

    @Query("DELETE FROM account_values")
    suspend fun deleteAll()
}

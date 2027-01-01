package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nivy.data.db.entity.AccountEntity
import java.util.UUID

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY orderNum ASC")
    suspend fun findAll(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun findById(id: UUID): AccountEntity?

    @Upsert
    suspend fun save(value: AccountEntity)

    @Upsert
    suspend fun saveMany(values: List<AccountEntity>)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: UUID)

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()
}

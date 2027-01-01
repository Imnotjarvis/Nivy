package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nivy.data.db.entity.LoanRecordEntity
import java.util.UUID

@Dao
interface LoanRecordDao {
    @Query("SELECT * FROM loan_records ORDER BY dateTime DESC")
    suspend fun findAll(): List<LoanRecordEntity>

    @Query("SELECT * FROM loan_records WHERE id = :id")
    suspend fun findById(id: UUID): LoanRecordEntity?

    @Query("SELECT * FROM loan_records WHERE loanId = :loanId ORDER BY dateTime DESC")
    suspend fun findAllByLoanId(loanId: UUID): List<LoanRecordEntity>

    @Upsert
    suspend fun save(value: LoanRecordEntity)

    @Upsert
    suspend fun saveMany(value: List<LoanRecordEntity>)

    @Query("DELETE FROM loan_records WHERE id = :id")
    suspend fun deleteById(id: UUID)

    @Query("DELETE FROM loan_records")
    suspend fun deleteAll()
}

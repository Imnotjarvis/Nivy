package com.nivy.data.repository

import com.nivy.data.db.dao.LoanDao
import com.nivy.data.db.dao.LoanRecordDao
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanId
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.LoanRecordId
import com.nivy.data.repository.mapper.LoanMapper
import javax.inject.Inject

/** Loans and their records. Items that aren't valid are left out. */
class LoanRepository @Inject constructor(
    private val loanDao: LoanDao,
    private val loanRecordDao: LoanRecordDao,
    private val mapper: LoanMapper,
) {
    /** Sorted by [Loan.orderNum]. */
    suspend fun findAll(): List<Loan> = loanDao.findAll().mapNotNull { with(mapper) { it.toDomain() }.orLogged() }

    suspend fun findById(id: LoanId): Loan? =
        loanDao.findById(id.value)?.let { with(mapper) { it.toDomain() }.orLogged() }

    suspend fun findMaxOrderNum(): Double = loanDao.findMaxOrderNum() ?: 0.0

    suspend fun save(value: Loan): Unit = loanDao.save(with(mapper) { value.toEntity() })

    suspend fun saveMany(values: List<Loan>): Unit = loanDao.saveMany(values.map { with(mapper) { it.toEntity() } })

    suspend fun deleteById(id: LoanId): Unit = loanDao.deleteById(id.value)

    /** Newest first. */
    suspend fun findRecordsByLoanId(loanId: LoanId): List<LoanRecord> =
        loanRecordDao.findAllByLoanId(loanId.value).mapNotNull { with(mapper) { it.toDomain() }.orLogged() }

    suspend fun findRecordById(id: LoanRecordId): LoanRecord? =
        loanRecordDao.findById(id.value)?.let { with(mapper) { it.toDomain() }.orLogged() }

    suspend fun saveRecord(value: LoanRecord): Unit = loanRecordDao.save(with(mapper) { value.toEntity() })

    suspend fun deleteRecordById(id: LoanRecordId): Unit = loanRecordDao.deleteById(id.value)

    /** Deletes every loan and every record. */
    suspend fun deleteAll() {
        loanRecordDao.deleteAll()
        loanDao.deleteAll()
    }
}

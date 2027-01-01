package com.nivy.data.repository

import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.db.dao.LoanDao
import com.nivy.data.db.dao.LoanRecordDao
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanId
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.LoanRecordId
import com.nivy.data.repository.mapper.LoanMapper
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Loans and their records. Items that aren't valid are left out. */
class LoanRepository @Inject constructor(
    private val loanDao: LoanDao,
    private val loanRecordDao: LoanRecordDao,
    private val mapper: LoanMapper,
    private val dispatchersProvider: DispatchersProvider,
) {
    /** Sorted by [Loan.orderNum]. */
    suspend fun findAll(): List<Loan> = withContext(dispatchersProvider.io) {
        loanDao.findAll().mapNotNull { with(mapper) { it.toDomain() }.orLogged() }
    }

    suspend fun findById(id: LoanId): Loan? = withContext(dispatchersProvider.io) {
        loanDao.findById(id.value)?.let { with(mapper) { it.toDomain() }.orLogged() }
    }

    suspend fun findMaxOrderNum(): Double = withContext(dispatchersProvider.io) {
        loanDao.findMaxOrderNum() ?: 0.0
    }

    suspend fun save(value: Loan): Unit = withContext(dispatchersProvider.io) {
        loanDao.save(with(mapper) { value.toEntity() })
    }

    suspend fun saveMany(values: List<Loan>): Unit = withContext(dispatchersProvider.io) {
        loanDao.saveMany(values.map { with(mapper) { it.toEntity() } })
    }

    suspend fun deleteById(id: LoanId): Unit = withContext(dispatchersProvider.io) {
        loanDao.deleteById(id.value)
    }

    /** Newest first. */
    suspend fun findRecordsByLoanId(loanId: LoanId): List<LoanRecord> =
        withContext(dispatchersProvider.io) {
            loanRecordDao.findAllByLoanId(loanId.value)
                .mapNotNull { with(mapper) { it.toDomain() }.orLogged() }
        }

    suspend fun findRecordById(id: LoanRecordId): LoanRecord? =
        withContext(dispatchersProvider.io) {
            loanRecordDao.findById(id.value)?.let { with(mapper) { it.toDomain() }.orLogged() }
        }

    suspend fun saveRecord(value: LoanRecord): Unit = withContext(dispatchersProvider.io) {
        loanRecordDao.save(with(mapper) { value.toEntity() })
    }

    suspend fun deleteRecordById(id: LoanRecordId): Unit = withContext(dispatchersProvider.io) {
        loanRecordDao.deleteById(id.value)
    }

    /** Deletes every loan and every record. */
    suspend fun deleteAll(): Unit = withContext(dispatchersProvider.io) {
        loanRecordDao.deleteAll()
        loanDao.deleteAll()
    }
}

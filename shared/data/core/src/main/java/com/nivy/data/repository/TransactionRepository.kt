package com.nivy.data.repository

import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.TransactionDao
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.AccountId
import com.nivy.data.model.BalanceChange
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.repository.mapper.TransactionMapper
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

class TransactionRepository @Inject constructor(
    private val mapper: TransactionMapper,
    private val transactionDao: TransactionDao,
    private val dispatchersProvider: DispatchersProvider,
    private val tagRepository: TagRepository,
    private val databaseTransaction: DatabaseTransaction,
) {
    suspend fun findAll(): List<Transaction> = read { findAll() }

    suspend fun findAllBetween(startDate: Instant, endDate: Instant): List<Transaction> =
        read { findAllBetween(startDate, endDate) }

    suspend fun findAllByAccountAndBetween(
        accountId: AccountId,
        startDate: Instant,
        endDate: Instant,
    ): List<Transaction> = read { findAllByAccountAndBetween(accountId.value, startDate, endDate) }

    suspend fun findAllToAccountAndBetween(
        toAccountId: AccountId,
        startDate: Instant,
        endDate: Instant,
    ): List<Transaction> = read { findAllToAccountAndBetween(toAccountId.value, startDate, endDate) }

    /** The transfers made from [startDate] to [endDate]: one paid with a card by when it was made, not charged. */
    suspend fun findAllTransfersMadeBetween(startDate: Instant, endDate: Instant): List<Transaction> =
        read { findAllTransfersMadeBetween(startDate, endDate) }

    /**
     * The incomes for [startDate] to [endDate]: one planned and then received by when it was due, not
     * when it came in; one never planned by when it came in.
     */
    suspend fun findAllIncomesPaidForBetween(startDate: Instant, endDate: Instant): List<Transaction> =
        read { findAllIncomesPaidForBetween(startDate, endDate) }

    /**
     * What [accountId]'s transactions dated from [startDate] to [endDate] add up to, as if read with
     * [findAllByAccountAndBetween] and [findAllToAccountAndBetween] and added up, but summed by the
     * database: an account's history can run to thousands of transactions.
     */
    suspend fun balance(accountId: AccountId, startDate: Instant, endDate: Instant): Double =
        transactionDao.balance(accountId.value, startDate, endDate)

    /**
     * What moved every account's [balance] from [startDate] to [endDate], oldest first, at one time money in
     * before out: read once, it gives the balances at many times, each of which would go through its
     * account's history again.
     */
    suspend fun balanceChanges(startDate: Instant, endDate: Instant): List<BalanceChange> =
        transactionDao.balanceChanges(startDate, endDate)

    suspend fun findAllDueToBetween(startDate: Instant, endDate: Instant): List<Transaction> =
        read { findAllDueToBetween(startDate, endDate) }

    suspend fun findAllDueToBetweenByCategory(
        startDate: Instant,
        endDate: Instant,
        categoryId: CategoryId,
    ): List<Transaction> = read { findAllDueToBetweenByCategory(startDate, endDate, categoryId.value) }

    suspend fun findAllDueToBetweenByCategoryUnspecified(startDate: Instant, endDate: Instant): List<Transaction> =
        read { findAllDueToBetweenByCategoryUnspecified(startDate, endDate) }

    suspend fun findAllDueToBetweenByAccount(
        startDate: Instant,
        endDate: Instant,
        accountId: AccountId,
    ): List<Transaction> = read { findAllDueToBetweenByAccount(startDate, endDate, accountId.value) }

    suspend fun findAllUnspecifiedAndBetween(startDate: Instant, endDate: Instant): List<Transaction> =
        read { findAllUnspecifiedAndBetween(startDate, endDate) }

    suspend fun findAllByCategoryAndBetween(
        categoryId: UUID,
        startDate: Instant,
        endDate: Instant,
    ): List<Transaction> = read { findAllByCategoryAndBetween(categoryId, startDate, endDate) }

    suspend fun findAllByRecurringRuleId(recurringRuleId: UUID): List<Transaction> =
        read { findAllByRecurringRuleId(recurringRuleId) }

    suspend fun findById(id: TransactionId): Transaction? = transactionDao.findById(id.value)?.toDomainOrNull()

    suspend fun findByIds(ids: List<TransactionId>): List<Transaction> = read {
        ids.map { it.value }.chunked(MAX_SQL_LITE_QUERY_SIZE).flatMap { findByIds(it) }
    }

    suspend fun save(value: Transaction): Unit = transactionDao.save(with(mapper) { value.toEntity() })

    suspend fun saveMany(value: List<Transaction>): Unit =
        transactionDao.saveMany(value.map { with(mapper) { it.toEntity() } })

    suspend fun deleteById(id: TransactionId): Unit = deleting { deleteById(id.value) }

    suspend fun deleteAllByAccountId(accountId: AccountId): Unit = deleting { deleteAllByAccountId(accountId.value) }

    suspend fun deletedByRecurringRuleIdAndNoDateTime(recurringRuleId: UUID): Unit =
        deleting { deletedByRecurringRuleIdAndNoDateTime(recurringRuleId) }

    /**
     * Runs [delete], then deletes the tag links of what it deleted, in one database transaction: a
     * deleted transaction takes its links with it.
     */
    private suspend fun deleting(delete: suspend TransactionDao.() -> Unit): Unit = databaseTransaction.run {
        transactionDao.delete()
        tagRepository.deleteLinksOfDeletedTransactions()
    }

    suspend fun deleteAll(): Unit = transactionDao.deleteAll()

    /** When the first paid transaction was made, or null without any. */
    suspend fun findFirstPaidTime(): Instant? = transactionDao.findFirstDateTime()

    /** Whether [account] has any: planned ones, and transfers from other accounts, too. */
    suspend fun hasTransactions(account: AccountId): Boolean = transactionDao.hasTransactionsOf(account.value)

    suspend fun countHappenedTransactions(): Long = transactionDao.countHappenedTransactions()

    suspend fun findLoanTransaction(loanId: UUID): Transaction? =
        transactionDao.findLoanTransaction(loanId)?.toDomainOrNull()

    suspend fun findLoanRecordTransaction(loanRecordId: UUID): Transaction? =
        transactionDao.findLoanRecordTransaction(loanRecordId)?.toDomainOrNull()

    suspend fun findAllByLoanId(loanId: UUID): List<Transaction> = read { findAllByLoanId(loanId) }

    // Room reads on a thread of its own, but hands what it read to the caller's, and it can be years of transactions.
    private suspend fun read(query: suspend TransactionDao.() -> List<TransactionEntity>): List<Transaction> =
        withContext(dispatchersProvider.io) { transactionDao.query().mapNotNull { it.toDomainOrNull() } }

    private suspend fun TransactionEntity.toDomainOrNull(): Transaction? =
        with(mapper) { this@toDomainOrNull.toDomain() }.orLogged()
}

/** SQLite before 3.32 (Android 9 to 11) allows at most so many variables a query. */
internal const val MAX_SQL_LITE_QUERY_SIZE = 999

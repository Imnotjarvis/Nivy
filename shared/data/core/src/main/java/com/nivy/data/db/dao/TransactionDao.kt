package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nivy.base.model.TransactionType
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.BalanceChange
import java.time.Instant
import java.util.UUID

/**
 * What the paid transactions move the accounts' balances by, a [BalanceChange] each: their incomes in,
 * their expenses and their transfers to other accounts out, the transfers from other accounts in at
 * what they received, one paid with a card from when it was made (its date is when the card charges it).
 * As the transactions are counted when read (TransactionMapper, AccountValueFunctions.balance), what
 * can't be read as one counts for nothing: an amount that isn't positive and finite, a transfer to
 * itself or between accounts not there. A row with a receiving account that isn't a transfer counts
 * there too, as it always has.
 */
private const val BalanceChanges = """
    SELECT t.accountId AS accountId, t.dateTime AS time,
        CASE WHEN t.type = 'INCOME' THEN t.amount ELSE -t.amount END AS amount
    FROM transactions t
    WHERE t.dateTime IS NOT NULL
        AND t.amount > 0 AND t.amount < 9e999
        AND (t.type != 'TRANSFER'
            OR (t.toAccountId != t.accountId AND t.toAccountId IN (SELECT id FROM accounts)))
    UNION ALL
    SELECT t.toAccountId, COALESCE(t.purchaseDateTime, t.dateTime),
        CASE
            WHEN t.type = 'TRANSFER' THEN
                CASE WHEN t.toAmount > 0 AND t.toAmount < 9e999 THEN t.toAmount ELSE t.amount END
            WHEN t.type = 'INCOME' THEN t.amount
            ELSE -t.amount
        END
    FROM transactions t
    WHERE t.toAccountId IS NOT NULL
        AND t.amount > 0 AND t.amount < 9e999
        AND t.accountId IN (SELECT id FROM accounts)
        AND NOT (t.type = 'TRANSFER' AND t.accountId = t.toAccountId)
"""

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY dateTime DESC, dueDate ASC")
    suspend fun findAll(): List<TransactionEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM transactions)")
    suspend fun hasTransactions(): Boolean

    // An account's: also planned, and transfers going to it.
    @Query("SELECT EXISTS(SELECT 1 FROM transactions WHERE accountId = :accountId OR toAccountId = :accountId)")
    suspend fun hasTransactionsOf(accountId: UUID): Boolean

    // When the first paid transaction was made: a planned one has no date until it's paid.
    @Query("SELECT MIN(dateTime) FROM transactions")
    suspend fun findFirstDateTime(): Instant?

    @Query(
        "SELECT * FROM transactions WHERE dateTime >= :startDate AND dateTime <= :endDate ORDER BY dateTime DESC"
    )
    suspend fun findAllBetween(
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions " +
            "WHERE accountId = :accountId AND dateTime >= :startDate AND dateTime <= :endDate " +
            "ORDER BY dateTime DESC"
    )
    suspend fun findAllByAccountAndBetween(
        accountId: UUID,
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions " +
            "WHERE (categoryId = :categoryId) AND dateTime >= :startDate AND dateTime <= :endDate " +
            "ORDER BY dateTime DESC"
    )
    suspend fun findAllByCategoryAndBetween(
        categoryId: UUID,
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions " +
            "WHERE (categoryId IS NULL) AND dateTime >= :startDate AND dateTime <= :endDate " +
            "ORDER BY dateTime DESC"
    )
    suspend fun findAllUnspecifiedAndBetween(
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity>

    // A transfer paid with a card is in the receiving account from when it was made.
    @Query(
        "SELECT * FROM transactions " +
            "WHERE toAccountId = :toAccountId " +
            "AND COALESCE(purchaseDateTime, dateTime) BETWEEN :startDate AND :endDate " +
            "ORDER BY dateTime DESC"
    )
    suspend fun findAllToAccountAndBetween(
        toAccountId: UUID,
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity>

    // The transfers made in a period: one paid with a card by when it was made, its date being when the
    // card charges it. A planned one has neither until it's paid.
    @Query(
        "SELECT * FROM transactions " +
            "WHERE type = 'TRANSFER' " +
            "AND COALESCE(purchaseDateTime, dateTime) BETWEEN :startDate AND :endDate " +
            "ORDER BY dateTime DESC"
    )
    suspend fun findAllTransfersMadeBetween(
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity>

    // The incomes for a period: one planned and then received by when it was due, its date being
    // when it came in; one never planned by when it came in. A planned one has neither until it's received.
    @Query(
        "SELECT * FROM transactions " +
            "WHERE type = 'INCOME' " +
            "AND COALESCE(paidForDateTime, dateTime) BETWEEN :startDate AND :endDate " +
            "ORDER BY dateTime DESC"
    )
    suspend fun findAllIncomesPaidForBetween(
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity>

    /** What [accountId]'s [balanceChanges] add up to, summed here rather than read one by one. */
    @Query(
        "SELECT IFNULL(SUM(amount), 0) FROM ($BalanceChanges) " +
            "WHERE accountId = :accountId AND time BETWEEN :startDate AND :endDate"
    )
    suspend fun balance(
        accountId: UUID,
        startDate: Instant,
        endDate: Instant,
    ): Double

    /**
     * What moved each account's balance from [startDate] to [endDate]: the oldest first and, at one time, money in
     * before money out.
     */
    @Query("SELECT * FROM ($BalanceChanges) WHERE time BETWEEN :startDate AND :endDate ORDER BY time, amount DESC")
    suspend fun balanceChanges(
        startDate: Instant,
        endDate: Instant,
    ): List<BalanceChange>

    @Query(
        "SELECT * FROM transactions WHERE dueDate >= :startDate AND dueDate <= :endDate ORDER BY dueDate ASC"
    )
    suspend fun findAllDueToBetween(
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions " +
            "WHERE dueDate >= :startDate AND dueDate <= :endDate AND (categoryId = :categoryId) " +
            "ORDER BY dateTime DESC, dueDate ASC"
    )
    suspend fun findAllDueToBetweenByCategory(
        startDate: Instant,
        endDate: Instant,
        categoryId: UUID
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions " +
            "WHERE dueDate >= :startDate AND dueDate <= :endDate AND (categoryId IS NULL) " +
            "ORDER BY dateTime DESC, dueDate ASC"
    )
    suspend fun findAllDueToBetweenByCategoryUnspecified(
        startDate: Instant,
        endDate: Instant,
    ): List<TransactionEntity>

    // An account's: what it pays or gets, and the transfers going to it.
    @Query(
        "SELECT * FROM transactions " +
            "WHERE dueDate >= :startDate AND dueDate <= :endDate " +
            "AND (accountId = :accountId OR toAccountId = :accountId) " +
            "ORDER BY dateTime DESC, dueDate ASC"
    )
    suspend fun findAllDueToBetweenByAccount(
        startDate: Instant,
        endDate: Instant,
        accountId: UUID
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE recurringRuleId = :recurringRuleId ORDER BY dateTime DESC"
    )
    suspend fun findAllByRecurringRuleId(recurringRuleId: UUID): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun findById(id: UUID): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE id in (:ids)")
    suspend fun findByIds(ids: List<UUID>): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM transactions WHERE dateTime IS NOT null")
    suspend fun countHappenedTransactions(): Long

    // Smart Title Suggestions
    @Query("SELECT * FROM transactions WHERE title LIKE :pattern")
    suspend fun findAllByTitleMatchingPattern(pattern: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE (categoryId = :categoryId) ORDER BY dateTime DESC")
    suspend fun findAllByCategory(
        categoryId: UUID,
    ): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE accountId = :accountId ORDER BY dateTime DESC")
    suspend fun findAllByAccount(
        accountId: UUID
    ): List<TransactionEntity>

    // The categories a type's transactions made since a time are in most, at most limit of them:
    // the most used first, and of those used as often, the one used last.
    @Query(
        "SELECT categoryId FROM transactions " +
            "WHERE categoryId IS NOT NULL AND type = :type AND dateTime >= :since " +
            "GROUP BY categoryId ORDER BY COUNT(*) DESC, MAX(dateTime) DESC LIMIT :limit"
    )
    suspend fun findMostUsedCategoryIds(type: TransactionType, since: Instant, limit: Int): List<UUID>

    @Query("SELECT * FROM transactions WHERE loanId = :loanId AND loanRecordId IS NULL")
    suspend fun findLoanTransaction(
        loanId: UUID
    ): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE loanRecordId = :loanRecordId")
    suspend fun findLoanRecordTransaction(
        loanRecordId: UUID
    ): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE loanId = :loanId")
    suspend fun findAllByLoanId(
        loanId: UUID
    ): List<TransactionEntity>

    @Upsert
    suspend fun save(value: TransactionEntity)

    @Upsert
    suspend fun saveMany(value: List<TransactionEntity>)

    @Query("DELETE FROM transactions WHERE recurringRuleId = :recurringRuleId AND dateTime IS NULL")
    suspend fun deletedByRecurringRuleIdAndNoDateTime(recurringRuleId: UUID)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: UUID)

    @Query("DELETE FROM transactions WHERE accountId = :accountId")
    suspend fun deleteAllByAccountId(accountId: UUID)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

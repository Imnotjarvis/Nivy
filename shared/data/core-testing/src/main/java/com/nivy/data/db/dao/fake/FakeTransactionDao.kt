package com.nivy.data.db.dao.fake

import com.nivy.base.model.TransactionType
import com.nivy.data.db.dao.read.AccountDao
import com.nivy.data.db.dao.read.TransactionDao
import com.nivy.data.db.dao.write.WriteTransactionDao
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.BalanceChange
import org.jetbrains.annotations.VisibleForTesting
import java.time.Instant
import java.util.UUID

/**
 * @param accounts the accounts there are, which the balance looks in as the database's query
 * does: none unless given.
 */
@VisibleForTesting
class FakeTransactionDao(
    private val accounts: AccountDao = FakeAccountDao(),
) : TransactionDao, WriteTransactionDao {
    private val items = mutableListOf<TransactionEntity>()

    override suspend fun findAll(): List<TransactionEntity> {
        return items
            .sortedWith(
                compareByDescending<TransactionEntity> { it.dateTime }
                    .then(compareBy { it.dueDate })
            )
    }

    override suspend fun hasTransactions(): Boolean {
        return findAll().isNotEmpty()
    }

    override suspend fun findFirstDateTime(): Instant? {
        return items.mapNotNull { it.dateTime }.minOrNull()
    }

    override suspend fun findAllBetween(
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity> {
        return items.filter {
            val dateTime = it.dateTime ?: return@filter false
            isBetween(dateTime, startDate, endDate)
        }.sortedByDescending { it.dateTime }
    }

    override suspend fun findAllByAccountAndBetween(
        accountId: UUID,
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity> {
        return items.filter {
            val dateTime = it.dateTime ?: return@filter false
            isBetween(dateTime, startDate, endDate) && it.accountId == accountId
        }.sortedByDescending { it.dateTime }
    }

    override suspend fun findAllByCategoryAndBetween(
        categoryId: UUID,
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity> {
        return items.filter {
            val dateTime = it.dateTime ?: return@filter false
            isBetween(dateTime, startDate, endDate) && it.categoryId == categoryId
        }.sortedByDescending { it.dateTime }
    }

    override suspend fun findAllUnspecifiedAndBetween(
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity> {
        return items.filter {
            val dateTime = it.dateTime ?: return@filter false
            isBetween(dateTime, startDate, endDate) && it.categoryId == null
        }.sortedByDescending { it.dateTime }
    }

    override suspend fun findAllUnspecifiedAndTypeAndBetween(
        type: TransactionType,
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity> {
        return items.filter {
            val dateTime = it.dateTime ?: return@filter false
            isBetween(dateTime, startDate, endDate) && it.type == type
        }.sortedByDescending { it.dateTime }
    }

    override suspend fun findAllToAccountAndBetween(
        toAccountId: UUID,
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity> {
        return items.filter {
            val dateTime = it.purchaseDateTime ?: it.dateTime ?: return@filter false
            isBetween(dateTime, startDate, endDate) &&
                    it.toAccountId == toAccountId
        }.sortedByDescending { it.dateTime }
    }

    // As the query does; TransfersMadeCases holds the cases both must pass.
    override suspend fun findAllTransfersMadeBetween(
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity> {
        return items.filter {
            val made = it.purchaseDateTime ?: it.dateTime ?: return@filter false
            it.type == TransactionType.TRANSFER && isBetween(made, startDate, endDate)
        }.sortedByDescending { it.dateTime }
    }

    // As the query does; IncomesPaidForCases holds the cases both must pass.
    override suspend fun findAllIncomesPaidForBetween(
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity> {
        return items.filter {
            val paidFor = it.paidForDateTime ?: it.dateTime ?: return@filter false
            it.type == TransactionType.INCOME && isBetween(paidFor, startDate, endDate)
        }.sortedByDescending { it.dateTime }
    }

    override suspend fun balance(
        accountId: UUID,
        startDate: Instant,
        endDate: Instant
    ): Double = balanceChanges(startDate, endDate).filter { it.accountId == accountId }.sumOf { it.amount }

    // As the query does; BalanceCases holds the cases both must pass.
    override suspend fun balanceChanges(
        startDate: Instant,
        endDate: Instant
    ): List<BalanceChange> {
        val there = accounts.findAll().map { it.id }.toSet()
        val counted = items.filter { it.amount.isPositiveAndFinite() }
        val out = counted
            .filter { it.type != TransactionType.TRANSFER || it.toAccountId != it.accountId && it.toAccountId in there }
            .mapNotNull {
                val amount = if (it.type == TransactionType.INCOME) it.amount else -it.amount
                change(it.accountId, it.dateTime, amount)
            }
        val received = counted
            .filter { it.accountId in there }
            .filter { it.type != TransactionType.TRANSFER || it.accountId != it.toAccountId }
            .mapNotNull {
                val amount = when (it.type) {
                    TransactionType.TRANSFER -> it.toAmount?.takeIf { amount -> amount.isPositiveAndFinite() }
                        ?: it.amount
                    TransactionType.INCOME -> it.amount
                    TransactionType.EXPENSE -> -it.amount
                }
                change(it.toAccountId, it.purchaseDateTime ?: it.dateTime, amount)
            }
        return (out + received).filter { isBetween(it.time, startDate, endDate) }.sortedBy { it.time }
    }

    private fun change(accountId: UUID?, time: Instant?, amount: Double): BalanceChange? =
        if (accountId != null && time != null) BalanceChange(accountId, time, amount) else null

    private fun Double.isPositiveAndFinite(): Boolean = this > 0 && isFinite()

    override suspend fun findAllDueToBetween(
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity> {
        return items.filter {
            val dueDate = it.dueDate ?: return@filter false
            isBetween(dueDate, startDate, endDate)
        }.sortedByDescending { it.dateTime }
    }

    override suspend fun findAllDueToBetweenByCategory(
        startDate: Instant,
        endDate: Instant,
        categoryId: UUID
    ): List<TransactionEntity> {
        return items.filter {
            val dueDate = it.dueDate ?: return@filter false
            isBetween(dueDate, startDate, endDate) && it.categoryId == categoryId
        }.sortedByDescending { it.dateTime }
    }

    override suspend fun findAllDueToBetweenByCategoryUnspecified(
        startDate: Instant,
        endDate: Instant
    ): List<TransactionEntity> {
        return items.filter {
            val dueDate = it.dueDate ?: return@filter false
            isBetween(dueDate, startDate, endDate) && it.categoryId == null
        }.sortedByDescending { it.dateTime }
    }

    override suspend fun findAllDueToBetweenByAccount(
        startDate: Instant,
        endDate: Instant,
        accountId: UUID
    ): List<TransactionEntity> {
        return items.filter {
            val dueDate = it.dueDate ?: return@filter false
            isBetween(dueDate, startDate, endDate) && (it.accountId == accountId || it.toAccountId == accountId)
        }.sortedByDescending { it.dateTime }
    }

    override suspend fun findAllByRecurringRuleId(recurringRuleId: UUID): List<TransactionEntity> {
        return items.filter { it.recurringRuleId == recurringRuleId }
            .sortedByDescending { it.dateTime }
    }

    override suspend fun findById(id: UUID): TransactionEntity? {
        return items.find { it.id == id }
    }

    override suspend fun findByIds(ids: List<UUID>): List<TransactionEntity> {
        return items.filter { it.id in ids }
    }

    override suspend fun countHappenedTransactions(): Long {
        return items.count { it.dateTime != null }.toLong()
    }

    // No order asked.
    override suspend fun findAllByTitleMatchingPattern(pattern: String): List<TransactionEntity> {
        val like = likeRegex(pattern)
        return items.filter { it.title?.let(like::matches) == true }
    }

    override suspend fun findAllByCategory(categoryId: UUID): List<TransactionEntity> {
        return items.filter { it.categoryId == categoryId }
            .sortedByDescending { it.dateTime }
    }

    override suspend fun findAllByAccount(accountId: UUID): List<TransactionEntity> {
        return items.filter { it.accountId == accountId }
            .sortedByDescending { it.dateTime }
    }

    override suspend fun findMostUsedCategoryIds(
        type: TransactionType,
        since: Instant,
        limit: Int,
    ): List<UUID> = items
        .filter { it.type == type && it.dateTime?.let { time -> time >= since } == true }
        .mapNotNull { transaction -> transaction.categoryId?.let { it to transaction.dateTime } }
        .groupBy({ it.first }, { it.second })
        .entries
        .sortedWith(
            compareByDescending<Map.Entry<UUID, List<Instant?>>> { it.value.size }
                .thenByDescending { it.value.filterNotNull().maxOrNull() }
        )
        .take(limit)
        .map { it.key }

    override suspend fun findLoanTransaction(loanId: UUID): TransactionEntity? {
        return items.find { it.loanId == loanId && it.loanRecordId == null }
    }

    override suspend fun findLoanRecordTransaction(loanRecordId: UUID): TransactionEntity? {
        return items.find { it.loanRecordId == loanRecordId }
    }

    override suspend fun findAllByLoanId(loanId: UUID): List<TransactionEntity> {
        return items.filter { it.loanId == loanId }
            .sortedByDescending { it.dateTime }
    }

    override suspend fun save(value: TransactionEntity) {
        val existingItemIndex = items.indexOfFirst { it.id == value.id }
        if (existingItemIndex > -1) {
            items[existingItemIndex] = value
        } else {
            items.add(value)
        }
    }

    override suspend fun saveMany(value: List<TransactionEntity>) {
        value.forEach { save(it) }
    }

    override suspend fun deletedByRecurringRuleIdAndNoDateTime(recurringRuleId: UUID) {
        items.removeIf { it.recurringRuleId == recurringRuleId && it.dateTime == null }
    }

    override suspend fun deleteById(id: UUID) {
        items.removeIf { it.id == id }
    }

    override suspend fun deleteAllByAccountId(accountId: UUID) {
        items.removeIf { it.accountId == accountId }
    }

    override suspend fun deleteAll() {
        items.clear()
    }

    private fun isBetween(
        dateTime: Instant,
        startDate: Instant,
        endDate: Instant
    ): Boolean {
        return !dateTime.isAfter(endDate) && !dateTime.isBefore(startDate)
    }
}

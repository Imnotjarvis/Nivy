package com.nivy.data.db.dao

import com.nivy.base.model.TransactionType
import com.nivy.data.db.entity.TransactionEntity
import org.jetbrains.annotations.VisibleForTesting
import java.time.Instant
import java.util.UUID

/**
 * What the transaction queries without cases of their own answer, and in which order: the database's
 * (TransactionDaoQueriesTest, on a device) and FakeTransactionDao's copies of them
 * (FakeTransactionDaoQueriesTest), so that the two can't drift apart.
 */
@VisibleForTesting
object TransactionQueriesCases {
    /** The [answer] to a [query] asked of [transactions], just saved: where it's several, by their titles. */
    class Case(val query: String, val answer: Any, val ask: suspend TransactionDao.() -> Any?)

    // November 2026, the period asked for.
    private val From = Instant.parse("2026-11-01T00:00:00Z")
    private val To = Instant.parse("2026-11-30T23:59:59.999Z")

    private val Bank = id("Bank")
    private val Cash = id("Cash")
    private val Food = id("Food")
    private val Home = id("Home")
    private val Rent = id("Rent")
    private val Loan = id("Loan")
    private val LoanRecord = id("Loan record")

    /** In none of the orders asked for. */
    val transactions = listOf(
        paid("Lunch", "2026-11-10T12:00:00Z").copy(categoryId = Food),
        paid("At the last instant", "$To").copy(categoryId = Food),
        paid("At the first instant", "$From").copy(accountId = Cash),
        paid("Before", "2026-10-31T23:59:59.999Z").copy(categoryId = Food),
        paid("After", "2026-12-01T00:00:00Z").copy(categoryId = Food),
        paid("Rent, paid", "2026-10-01T09:00:00Z").copy(categoryId = Home, recurringRuleId = Rent),
        paid("Car, a payment", "2026-11-08T09:00:00Z").copy(loanId = Loan, loanRecordId = LoanRecord),
        paid("Car, the loan", "2026-11-03T09:00:00Z").copy(type = TransactionType.INCOME, loanId = Loan),
        paid("Moved", "2026-11-05T09:00:00Z").toTheBank(),
        // Made by card in November, charged in December: in the bank from when it was made.
        paid("Moved by card", "2026-12-15T09:00:00Z").toTheBank()
            .copy(purchaseDateTime = Instant.parse("2026-11-28T09:00:00Z")),
        due("Phone, after", "2026-12-01T00:00:00Z").copy(accountId = Cash, categoryId = Home),
        due("Rent", "$To").copy(categoryId = Home, recurringRuleId = Rent),
        due("To move", "2026-11-22T09:00:00Z").toTheBank(),
        due("rent of the garage", "2026-11-20T09:00:00Z").copy(accountId = Cash),
        due("Light", "$From").copy(accountId = Cash, categoryId = Home),
    )

    private val Paid = listOf(
        "Moved by card", "After", "At the last instant", "Lunch", "Car, a payment", "Moved", "Car, the loan",
        "At the first instant", "Before", "Rent, paid",
    )
    private val All = Paid + listOf("Light", "rent of the garage", "To move", "Rent", "Phone, after")

    // Cash's own, paid and due, the transfers out of it too: the rest is the bank's.
    private val OfCash = listOf("Moved by card", "Moved", "At the first instant") +
        listOf("Light", "rent of the garage", "To move", "Phone, after")

    val cases = listOf(
        Case("findAll", All) { findAll().titles() },
        Case("hasTransactions", true) { hasTransactions() },
        Case("countHappenedTransactions", Paid.size.toLong()) { countHappenedTransactions() },
        Case("findAllBetween", Paid - setOf("Moved by card", "After", "Before", "Rent, paid")) {
            findAllBetween(From, To).titles()
        },
        Case("findAllByAccountAndBetween", listOf("At the last instant", "Lunch", "Car, a payment", "Car, the loan")) {
            findAllByAccountAndBetween(Bank, From, To).titles()
        },
        Case("findAllByCategoryAndBetween", listOf("At the last instant", "Lunch")) {
            findAllByCategoryAndBetween(Food, From, To).titles()
        },
        Case(
            "findAllUnspecifiedAndBetween",
            listOf("Car, a payment", "Moved", "Car, the loan", "At the first instant"),
        ) { findAllUnspecifiedAndBetween(From, To).titles() },
        Case("findAllToAccountAndBetween", listOf("Moved by card", "Moved")) {
            findAllToAccountAndBetween(Bank, From, To).titles()
        },
        Case("findAllDueToBetween", listOf("Light", "rent of the garage", "To move", "Rent")) {
            findAllDueToBetween(From, To).titles()
        },
        Case("findAllDueToBetweenByCategory", listOf("Light", "Rent")) {
            findAllDueToBetweenByCategory(From, To, Home).titles()
        },
        Case("findAllDueToBetweenByCategoryUnspecified", listOf("rent of the garage", "To move")) {
            findAllDueToBetweenByCategoryUnspecified(From, To).titles()
        },
        // The bank's own, and the transfer going to it.
        Case("findAllDueToBetweenByAccount", listOf("To move", "Rent")) {
            findAllDueToBetweenByAccount(From, To, Bank).titles()
        },
        Case("findAllByRecurringRuleId", listOf("Rent, paid", "Rent")) { findAllByRecurringRuleId(Rent).titles() },
        Case("findById", "Lunch") { findById(id("Lunch"))?.title },
        Case("findByIds", setOf("Lunch", "Rent")) { findByIds(listOf(id("Lunch"), id("Rent"))).titles().toSet() },
        // Not "Moved by card", which has it further on.
        Case("findAllByTitleMatchingPattern", setOf("Car, a payment", "Car, the loan")) {
            findAllByTitleMatchingPattern("CAR%").titles().toSet()
        },
        Case("findAllByCategory", listOf("After", "At the last instant", "Lunch", "Before")) {
            findAllByCategory(Food).titles()
        },
        Case("findAllByAccount", All - OfCash) { findAllByAccount(Bank).titles() },
        Case("findLoanTransaction", "Car, the loan") { findLoanTransaction(Loan)?.title },
        Case("findLoanRecordTransaction", "Car, a payment") { findLoanRecordTransaction(LoanRecord)?.title },
        Case("findAllByLoanId", setOf("Car, a payment", "Car, the loan")) { findAllByLoanId(Loan).titles().toSet() },
        Case("deletedByRecurringRuleIdAndNoDateTime", All - "Rent") {
            deletedByRecurringRuleIdAndNoDateTime(Rent)
            findAll().titles()
        },
        Case("deleteById", All - "Lunch") {
            deleteById(id("Lunch"))
            findAll().titles()
        },
        // The transfers into it stay.
        Case("deleteAllByAccountId", OfCash) {
            deleteAllByAccountId(Bank)
            findAll().titles()
        },
        Case("deleteAll", false) {
            deleteAll()
            hasTransactions()
        },
    )

    private fun id(name: String): UUID = UUID.nameUUIDFromBytes(name.toByteArray())

    private fun List<TransactionEntity>.titles(): List<String?> = map { it.title }

    private fun paid(title: String, on: String) = due(title, on).copy(dateTime = Instant.parse(on), dueDate = null)

    private fun due(title: String, on: String) = TransactionEntity(
        id = id(title),
        title = title,
        accountId = Bank,
        type = TransactionType.EXPENSE,
        amount = 10.0,
        dueDate = Instant.parse(on),
    )

    private fun TransactionEntity.toTheBank() =
        copy(type = TransactionType.TRANSFER, accountId = Cash, toAccountId = Bank, toAmount = 10.0)
}

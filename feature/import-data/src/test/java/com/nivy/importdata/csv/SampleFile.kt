package com.nivy.importdata.csv

import com.nivy.base.model.TransactionType
import kotlinx.collections.immutable.toImmutableList

/**
 * A bank's export of 48 rows, its columns named in the bank's words, and the CSV page's state with it:
 * each field with the column that holds it, read as the view model reads it.
 */
internal object SampleFile {
    private val names = listOf("Booked on", "Details", "Category", "Account", "Value", "Currency", "Kind")
    private val transactions = listOf(
        listOf("05/11/2026", "Groceries", "Food", "Bank", "41.20", "EUR", "Expense"),
        listOf("06/11/2026", "Salary", "Work", "Bank", "2400.00", "EUR", "Income"),
        listOf("07/11/2026", "Coffee", "Food", "Cash", "3.20", "EUR", "Expense"),
        listOf("08/11/2026", "Train", "Travel", "Bank", "18.60", "EUR", "Expense"),
        listOf("09/11/2026", "Dinner", "Food", "Bank", "38.00", "EUR", "Expense"),
        listOf("10/11/2026", "Rent", "Home", "Bank", "780.00", "EUR", "Expense"),
        listOf("11/11/2026", "Refund", "Shopping", "Bank", "24.90", "EUR", "Income"),
        listOf("12/11/2026", "Lunch", "Food", "Cash", "12.50", "EUR", "Expense"),
    )
    val rows = (listOf(names) + List(48) { transactions[it % transactions.size] }).map(::CSVRow).toImmutableList()
    val columns = fileColumns(rows)

    /** The page's state, the fields in [without] with no column. */
    fun state(without: Set<CSVField> = emptySet()): CSVState {
        val columns = mapOf(
            CSVField.Amount to "Value",
            CSVField.Type to "Kind",
            CSVField.Date to "Booked on",
            CSVField.Account to "Account",
            CSVField.AccountCurrency to "Currency",
            CSVField.Category to "Category",
            CSVField.Title to "Details",
        ).minus(without).mapValues { (_, name) -> CSVColumn(names.indexOf(name)) }
        return CSVState(
            uiState = UIState.Idle,
            csv = rows,
            fields = mappedFields(rows, Unmapped + columns).toImmutableList(),
        )
    }

    /** The field as the page has it, for its sheet. */
    fun field(field: CSVField): MappedField = state().fields.single { it.field == field }

    /** A type column with words of its own: money in as Credit, money out as Debit. */
    fun typeWithItsWords() = MappedField(
        field = CSVField.Type,
        column = CSVColumn(
            index = names.indexOf("Kind"),
            words = TrnTypeMetadata(income = "Credit", expense = "Debit", transfer = null),
        ),
        name = "Kind",
        values = listOf(TransactionType.EXPENSE),
    )
}

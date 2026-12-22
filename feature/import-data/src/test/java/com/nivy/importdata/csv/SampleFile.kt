package com.nivy.importdata.csv

import com.nivy.base.model.TransactionType
import com.nivy.importdata.csv.domain.parseAmount
import com.nivy.importdata.csv.domain.parseDate
import com.nivy.importdata.csv.domain.parseStatus
import com.nivy.importdata.csv.domain.parseText
import com.nivy.importdata.csv.domain.parseTransactionType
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
        fun <M> column(field: CSVField, name: String, how: M) =
            if (field in without) ColumnMapping("", NoColumn, how) else ColumnMapping(name, names.indexOf(name), how)

        fun <M> none(how: M) = ColumnMapping("", NoColumn, how)

        val amount = column(CSVField.Amount, "Value", 1)
        val type = column(CSVField.Type, "Kind", TrnTypeMetadata(income = "", expense = "", transfer = null))
        val date = column(CSVField.Date, "Booked on", DateMetadata.DateFirst)
        val account = column(CSVField.Account, "Account", Unit)
        val currency = column(CSVField.AccountCurrency, "Currency", Unit)
        val category = column(CSVField.Category, "Category", Unit)
        val title = column(CSVField.Title, "Details", Unit)
        return CSVState(
            uiState = UIState.Idle,
            columns = rows.first(),
            csv = rows,
            important = ImportantFields(
                amount = amount,
                amountStatus = read(amount) { value, multiplier -> parseAmount(value, multiplier) },
                type = type,
                typeStatus = read(type, ::parseTransactionType),
                date = date,
                dateStatus = read(date, ::parseDate),
                account = account,
                accountStatus = read(account, ::parseText),
                accountCurrency = currency,
                accountCurrencyStatus = read(currency, ::parseText),
            ),
            transfer = TransferFields(
                toAccount = none(Unit),
                toAccountStatus = Unread,
                toAccountCurrency = none(Unit),
                toAccountCurrencyStatus = Unread,
                toAmount = none(1),
                toAmountStatus = Unread,
            ),
            optional = OptionalFields(
                category = category,
                categoryStatus = read(category, ::parseText),
                title = title,
                titleStatus = read(title, ::parseText),
                description = none(Unit),
                descriptionStatus = Unread,
            ),
            continueEnabled = without.none { it.needed },
        )
    }

    /** The field as the page has it, for its sheet. */
    fun field(field: CSVField): MappedField = state().fields().single { it.field == field }

    /** A type column with words of its own: money in as Credit, money out as Debit. */
    fun typeWithItsWords() = MappedField(
        field = CSVField.Type,
        mapping = ColumnMapping(
            name = "Kind",
            index = names.indexOf("Kind"),
            metadata = TrnTypeMetadata(income = "Credit", expense = "Debit", transfer = null),
        ),
        status = MappingStatus(listOf(TransactionType.EXPENSE), success = true),
    )

    private fun <T : Any, M> read(column: ColumnMapping<M>, parse: (String, M) -> T?) =
        rows.drop(1).parseStatus(column, parse)

    private val Unread = MappingStatus<Nothing>(emptyList(), success = false)
}

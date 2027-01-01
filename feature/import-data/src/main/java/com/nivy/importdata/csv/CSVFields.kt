package com.nivy.importdata.csv

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.nivy.base.model.TransactionType
import com.nivy.importdata.csv.domain.MappedRow
import com.nivy.importdata.csv.domain.decimalSeparatorsIn
import com.nivy.importdata.csvimport.flow.BetweenValues
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.utils.AppNumberFormat
import com.nivy.wallet.utils.numberFormat
import com.nivy.wallet.utils.unbroken
import java.time.LocalDateTime

/** The CSV page's sections, in its order: a panel each, of the fields that can come from a column. */
enum class CSVSection(@StringRes val title: Int) {
    Needed(R.string.csv_needed),
    Optional(R.string.csv_optional),
    Transfers(R.string.csv_transfers),
}

/**
 * What a column of the file can be read as, in the page's order. Without a column a field can say
 * [what] it is; its sheet has some [help] on the column to choose, and one that can't be read says so
 * ([unread]).
 */
enum class CSVField(
    val section: CSVSection,
    @StringRes val title: Int,
    @StringRes val unread: Int,
    @StringRes val what: Int? = null,
    @StringRes val help: Int? = null,
) {
    Amount(
        section = CSVSection.Needed,
        title = R.string.csv_amount,
        unread = R.string.csv_amount_unread,
        what = R.string.csv_amount_what,
        help = R.string.csv_amount_help,
    ),
    Date(
        section = CSVSection.Needed,
        title = R.string.csv_date,
        unread = R.string.csv_date_unread,
        what = R.string.csv_date_what,
        help = R.string.csv_date_help,
    ),
    Type(
        section = CSVSection.Needed,
        title = R.string.csv_type,
        unread = R.string.csv_type_unread,
        what = R.string.csv_type_what,
        help = R.string.csv_type_help,
    ),
    Account(
        section = CSVSection.Needed,
        title = R.string.csv_account,
        unread = R.string.csv_text_unread,
        what = R.string.csv_account_what,
        help = R.string.csv_account_help,
    ),
    Category(
        section = CSVSection.Optional,
        title = R.string.csv_category,
        unread = R.string.csv_text_unread,
        help = R.string.csv_category_help,
    ),
    Title(section = CSVSection.Optional, title = R.string.csv_name, unread = R.string.csv_text_unread),
    Description(section = CSVSection.Optional, title = R.string.csv_description, unread = R.string.csv_text_unread),
    AccountCurrency(
        section = CSVSection.Optional,
        title = R.string.csv_account_currency,
        unread = R.string.csv_text_unread,
        help = R.string.csv_account_currency_help,
    ),
    ToAccount(
        section = CSVSection.Transfers,
        title = R.string.csv_to_account,
        unread = R.string.csv_text_unread,
        what = R.string.csv_to_account_help,
        help = R.string.csv_to_account_help,
    ),
    ToAccountCurrency(
        section = CSVSection.Transfers,
        title = R.string.csv_to_account_currency,
        unread = R.string.csv_text_unread,
        help = R.string.csv_account_currency_help,
    ),
    ToAmount(
        section = CSVSection.Transfers,
        title = R.string.csv_to_amount,
        unread = R.string.csv_amount_unread,
        what = R.string.csv_to_amount_help,
        help = R.string.csv_to_amount_help,
    ),
    ;

    /** Whether the import waits for it. */
    val needed: Boolean get() = section == CSVSection.Needed
}

/** A [field], its [column] of the file, that one's [name] and the [values] the field reads in its first rows. */
data class MappedField(
    val field: CSVField,
    val column: CSVColumn,
    val name: String,
    val values: List<Any>,
) {
    /** Whether a column is chosen for it. */
    val mapped: Boolean get() = column.index != NoColumn
}

/** The fields of a [csv] file, in the page's order, each read in its column of [columns]. */
internal fun mappedFields(csv: List<CSVRow>, columns: Map<CSVField, CSVColumn>): List<MappedField> {
    val rows = firstRows(csv, columns)
    return CSVField.entries.map { field ->
        val column = columns.getValue(field)
        MappedField(
            field = field,
            column = column,
            // The first row names the columns.
            name = csv.firstOrNull()?.values?.getOrNull(column.index).orEmpty(),
            values = rows.mapNotNull { row ->
                when (field) {
                    CSVField.Amount, CSVField.ToAmount -> row.amount(field)
                    CSVField.Date -> row.date()
                    CSVField.Type -> row.type()
                    else -> row[field]
                }
            },
        )
    }
}

/** The [csv]'s rows that the page reads to show what its columns hold, read as the import does. */
private fun firstRows(csv: List<CSVRow>, columns: Map<CSVField, CSVColumn>): List<MappedRow> {
    val decimals = decimalSeparatorsIn(csv, columns)
    return csv.drop(1).take(RowsRead).map { MappedRow(it, columns, decimals) }
}

private const val RowsRead = 20

/** The needed fields that aren't read yet: they have no column, or one with nothing they can read. */
internal fun List<MappedField>.missing(): List<CSVField> =
    filter { it.field.needed && it.values.isEmpty() }.map { it.field }

/** What the field reads in its column's first rows: its first different values, as the app writes them. */
@Composable
internal fun MappedField.sample(): String {
    val formatter = LocalTimeFormatter.current
    val types = mapOf(
        TransactionType.INCOME to stringResource(R.string.income),
        TransactionType.EXPENSE to stringResource(R.string.expense),
        TransactionType.TRANSFER to stringResource(R.string.transfer),
    )
    // Not a read-only composable: the lambda would be remembered in the caller's place, not here.
    return remember(this, formatter, types, AppNumberFormat.chosen) {
        samplesOf(
            values = values,
            count = if (field == CSVField.Date) DatesShown else ValuesShown,
        ) { value ->
            when (value) {
                is Double -> amountText(value)
                is TransactionType -> types.getValue(value)
                is LocalDateTime -> with(formatter) { value.format(DateWritten) }.unbroken()
                else -> value.toString()
            }
        }
    }
}

/** The first [count] of [values] that read differently, as [write] writes them, with a dot between them. */
internal fun <T> samplesOf(values: List<T>, count: Int, write: (T) -> String): String =
    values.asSequence().map(write).distinct().take(count).joinToString(BetweenValues)

// A date is long: two show how it's read, and stay on a line.
private const val ValuesShown = 3
private const val DatesShown = 2

private val DateWritten = TimeFormatter.Style.DateOnly(includeWeekDay = false, withYear = true)

/** [amount] as the app groups it, with two decimals or, as a coin's can have, up to nine. */
internal fun amountText(amount: Double): String = numberFormat("#,##0.00#######").format(amount)

/** A column of the file to choose: its place, its name in the first row and the first value in it. */
internal data class FileColumn(val index: Int, val name: String, val sample: String?)

/**
 * The columns there are to choose from: those the file's first row names, and those it doesn't but
 * that hold something. One with neither, as a separator at the end of each line makes, is left out.
 */
internal fun fileColumns(csv: List<CSVRow>): List<FileColumn> {
    val names = csv.firstOrNull()?.values.orEmpty()
    val rows = csv.drop(1)
    return names.mapIndexed { index, name ->
        val sample = rows.firstNotNullOfOrNull { row -> row.values.getOrNull(index)?.takeIf { it.isNotBlank() } }
        FileColumn(index, name, sample)
    }.filter { it.name.isNotBlank() || it.sample != null }
}

/** A column's name, or its place for one the file leaves without: "Column 3". */
@Composable
@ReadOnlyComposable
internal fun columnName(name: String, index: Int): String =
    name.ifBlank { stringResource(R.string.csv_unnamed_column, index + 1) }

/** Whether the field can be read from [column]: a needed one has no "None". */
internal fun CSVField.takes(column: CSVColumn): Boolean = column.index != NoColumn || !needed

/** An amount as the file writes it, and as it's read. */
internal data class ReadAmount(val written: String, val amount: Double)

/**
 * The first amount above zero the [field] reads in the [csv]'s first rows, or one of zero where there's no
 * other: it shows what moving the decimal point does. Null where there's none to read.
 */
internal fun readAmount(csv: List<CSVRow>, columns: Map<CSVField, CSVColumn>, field: CSVField): ReadAmount? {
    val amounts = firstRows(csv, columns).mapNotNull { row ->
        row.amount(field)?.let { ReadAmount(row.written(field), it) }
    }
    return amounts.firstOrNull { it.amount > 0 } ?: amounts.firstOrNull()
}

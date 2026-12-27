package com.nivy.importdata.csv

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.nivy.base.model.TransactionType
import com.nivy.importdata.csv.domain.SAMPLE_SIZE
import com.nivy.importdata.csv.domain.decimalSeparatorIn
import com.nivy.importdata.csv.domain.extractValue
import com.nivy.importdata.csv.domain.parseAmount
import com.nivy.importdata.csvimport.flow.BetweenValues
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.utils.AppNumberFormat
import com.nivy.wallet.utils.numberFormat
import com.nivy.wallet.utils.unbroken
import java.time.LocalDateTime

/** The CSV page's sections, in its order: a panel each, of the fields that can come from a column. */
internal enum class CSVSection(@StringRes val title: Int) {
    Needed(R.string.csv_needed),
    Optional(R.string.csv_optional),
    Transfers(R.string.csv_transfers),
}

/**
 * What a column of the file can be read as, in the page's order. Without a column a field can say
 * [what] it is; its sheet has some [help] on the column to choose, and one that can't be read says so
 * ([unread]).
 */
internal enum class CSVField(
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

/** A [field], the column it's read from, and what it reads there. */
internal data class MappedField(
    val field: CSVField,
    val mapping: ColumnMapping<*>,
    val status: MappingStatus<*>,
) {
    /** Whether a column is chosen for it. */
    val mapped: Boolean get() = mapping.index != NoColumn
}

/** The file's fields, in the page's order; none before there's a file, read for all of them. */
internal fun CSVState.fields(): List<MappedField> {
    if (important == null || optional == null || transfer == null) return emptyList()
    return listOf(
        MappedField(CSVField.Amount, important.amount, important.amountStatus),
        MappedField(CSVField.Date, important.date, important.dateStatus),
        MappedField(CSVField.Type, important.type, important.typeStatus),
        MappedField(CSVField.Account, important.account, important.accountStatus),
        MappedField(CSVField.Category, optional.category, optional.categoryStatus),
        MappedField(CSVField.Title, optional.title, optional.titleStatus),
        MappedField(CSVField.Description, optional.description, optional.descriptionStatus),
        MappedField(CSVField.AccountCurrency, important.accountCurrency, important.accountCurrencyStatus),
        MappedField(CSVField.ToAccount, transfer.toAccount, transfer.toAccountStatus),
        MappedField(CSVField.ToAccountCurrency, transfer.toAccountCurrency, transfer.toAccountCurrencyStatus),
        MappedField(CSVField.ToAmount, transfer.toAmount, transfer.toAmountStatus),
    )
}

/** The needed fields that aren't read yet: they have no column, or one with nothing they can read. */
internal fun List<MappedField>.missing(): List<CSVField> =
    filter { it.field.needed && !it.status.success }.map { it.field }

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
            values = status.sampleValues,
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

/**
 * What a field's sheet holds until it's applied: the column chosen, and how it's read, where the
 * field asks that: an amount's multiplier, which part of a date comes first, a type's own words.
 */
internal data class ColumnDraft(
    val field: CSVField,
    val index: Int,
    val name: String,
    val multiplier: Int = 1,
    val dateOrder: DateMetadata = DateMetadata.DateFirst,
    val words: TrnTypeMetadata = TrnTypeMetadata(income = "", expense = "", transfer = null),
) {
    /** Whether there's something to apply: a needed field has no "None". */
    val ready: Boolean get() = index != NoColumn || !this.field.needed
}

/** The field as it is now, for its sheet to change. */
internal fun MappedField.draft(): ColumnDraft {
    val draft = ColumnDraft(field, mapping.index, mapping.name)
    return when (val how = mapping.metadata) {
        is Int -> draft.copy(multiplier = how)
        is DateMetadata -> draft.copy(dateOrder = how)
        is TrnTypeMetadata -> draft.copy(words = how)
        else -> draft
    }
}

/** What applies the draft. */
internal fun ColumnDraft.events(): List<CSVEvent> = when (field) {
    CSVField.Amount -> listOf(CSVEvent.MapAmount(index, name), CSVEvent.AmountMultiplier(multiplier))
    CSVField.Date -> listOf(CSVEvent.MapDate(index, name), CSVEvent.DataMetaChange(dateOrder))
    CSVField.Type -> listOf(CSVEvent.MapType(index, name), CSVEvent.TypeMetaChange(words))
    CSVField.Account -> listOf(CSVEvent.MapAccount(index, name))
    CSVField.Category -> listOf(CSVEvent.MapCategory(index, name))
    CSVField.Title -> listOf(CSVEvent.MapTitle(index, name))
    CSVField.Description -> listOf(CSVEvent.MapDescription(index, name))
    CSVField.AccountCurrency -> listOf(CSVEvent.MapAccountCurrency(index, name))
    CSVField.ToAccount -> listOf(CSVEvent.MapToAccount(index, name))
    CSVField.ToAccountCurrency -> listOf(CSVEvent.MapToAccountCurrency(index, name))
    CSVField.ToAmount -> listOf(CSVEvent.MapToAmount(index, name), CSVEvent.ToAmountMetaChange(multiplier))
}

/** An amount as the file writes it, and as it's read. */
internal data class ReadAmount(val written: String, val amount: Double)

/**
 * The first amount above zero the draft reads in the [csv]'s first rows, or one of zero where there's
 * no other: it shows what moving the decimal point does. Null where there's none to read. As the import
 * does, it reads a column that can't tell its decimal sign as the other amount of the file's [fields].
 */
internal fun ColumnDraft.readAmount(csv: List<CSVRow>, fields: List<MappedField>): ReadAmount? {
    val column = ColumnMapping(name, index, multiplier)
    val other = fields.find { it.field == if (field == CSVField.Amount) CSVField.ToAmount else CSVField.Amount }
    val decimal = decimalSeparatorIn(csv, column, other?.mapping)
    val amounts = csv.drop(1).take(SAMPLE_SIZE).mapNotNull { row ->
        val written = row.extractValue(column)
        parseAmount(written, multiplier, decimal)?.let { ReadAmount(written, it) }
    }
    return amounts.firstOrNull { it.amount > 0 } ?: amounts.firstOrNull()
}

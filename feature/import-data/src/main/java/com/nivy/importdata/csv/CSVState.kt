package com.nivy.importdata.csv

import com.nivy.base.model.TransactionType
import com.nivy.data.backup.ImportResult
import kotlinx.collections.immutable.ImmutableList
import java.time.LocalDateTime

data class CSVState(
    val uiState: UIState,
    val columns: CSVRow?,
    val csv: ImmutableList<CSVRow>?,
    val important: ImportantFields?,
    val transfer: TransferFields?,
    val optional: OptionalFields?,
    val continueEnabled: Boolean,
)

sealed interface UIState {
    object Idle : UIState
    data class Processing(val percent: Int) : UIState
    data class Result(val importResult: ImportResult) : UIState
}

data class ImportantFields(
    val amount: ColumnMapping<Int>,
    val amountStatus: MappingStatus<Double>,
    val type: ColumnMapping<TrnTypeMetadata>,
    val typeStatus: MappingStatus<TransactionType>,
    val date: ColumnMapping<DateMetadata>,
    val dateStatus: MappingStatus<LocalDateTime>,
    val account: ColumnMapping<Unit>,
    val accountStatus: MappingStatus<String>,
    val accountCurrency: ColumnMapping<Unit>,
    val accountCurrencyStatus: MappingStatus<String>,
)

data class TrnTypeMetadata(
    val income: String,
    val expense: String,
    val transfer: String?,
)

enum class DateMetadata {
    MonthFirst, DateFirst
}

data class TransferFields(
    val toAccount: ColumnMapping<Unit>,
    val toAccountStatus: MappingStatus<String>,
    val toAccountCurrency: ColumnMapping<Unit>,
    val toAccountCurrencyStatus: MappingStatus<String>,
    val toAmount: ColumnMapping<Int>,
    val toAmountStatus: MappingStatus<Double>,
)

data class OptionalFields(
    val category: ColumnMapping<Unit>,
    val categoryStatus: MappingStatus<String>,
    val title: ColumnMapping<Unit>,
    val titleStatus: MappingStatus<String>,
    val description: ColumnMapping<Unit>,
    val descriptionStatus: MappingStatus<String>,
)

/** The file's column a field is read from, by its [index] ([NoColumn] while none is chosen), and how. */
data class ColumnMapping<M>(
    val name: String,
    val index: Int,
    val metadata: M,
)

/** The index of no column: a field's before one is chosen for it, and once it's let go. */
const val NoColumn = -1

/** What a field reads in the file's first rows. */
data class MappingStatus<out T>(
    val sampleValues: List<T>,
    val success: Boolean,
)

data class CSVRow(
    val values: List<String>
)

package com.nivy.importdata.csv

import com.nivy.data.backup.ImportResult
import kotlinx.collections.immutable.ImmutableList

data class CSVState(
    val uiState: UIState,
    val csv: ImmutableList<CSVRow>?,
    /** The file's fields, in the page's order; none before there's a file. */
    val fields: ImmutableList<MappedField>,
)

sealed interface UIState {
    object Idle : UIState
    data class Processing(val percent: Int) : UIState
    data class Result(val importResult: ImportResult) : UIState
}

data class TrnTypeMetadata(
    val income: String,
    val expense: String,
    val transfer: String?,
)

enum class DateMetadata {
    MonthFirst, DateFirst
}

/**
 * The file's column a field is read from, by its [index] ([NoColumn] while none is chosen), and how it's
 * read, where the field asks that: an amount's [multiplier], which part of a date comes first, a type's own
 * [words].
 */
data class CSVColumn(
    val index: Int = NoColumn,
    val multiplier: Int = 1,
    val dateOrder: DateMetadata = DateMetadata.DateFirst,
    val words: TrnTypeMetadata = TrnTypeMetadata(income = "", expense = "", transfer = null),
)

/** The columns a file starts with: none chosen, for any field. */
val Unmapped: Map<CSVField, CSVColumn> = CSVField.entries.associateWith { CSVColumn() }

/** The index of no column: a field's before one is chosen for it, and once it's let go. */
const val NoColumn = -1

data class CSVRow(
    val values: List<String>
)

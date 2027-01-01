package com.nivy.importdata.csv.domain

import com.nivy.base.model.TransactionType
import com.nivy.importdata.csv.CSVColumn
import com.nivy.importdata.csv.CSVField
import com.nivy.importdata.csv.CSVRow
import java.time.LocalDateTime

/**
 * A [row] of a file as its fields, each read in its column of [columns], and the amounts with the decimal
 * separators the whole file tells ([decimalSeparatorsIn]).
 */
class MappedRow(
    private val row: CSVRow,
    private val columns: Map<CSVField, CSVColumn>,
    private val decimals: Map<CSVField, Char?>,
) {
    /** A [field] of text; null when it's blank. */
    operator fun get(field: CSVField): String? = parseText(written(field))

    fun type(): TransactionType? = parseTransactionType(written(CSVField.Type), columns.getValue(CSVField.Type).words)

    fun date(): LocalDateTime? = parseDate(written(CSVField.Date), columns.getValue(CSVField.Date).dateOrder)

    fun amount(field: CSVField): Double? =
        parseAmount(written(field), columns.getValue(field).multiplier, decimals[field])

    /** What the row holds in the [field]'s column; "" when the row is shorter. */
    fun written(field: CSVField): String = row.values.getOrElse(columns.getValue(field).index) { "" }
}

package com.nivy.importdata.csv.domain

import com.nivy.importdata.csv.CSVColumn
import com.nivy.importdata.csv.CSVField
import com.nivy.importdata.csv.CSVRow
import com.nivy.importdata.csv.Unmapped
import com.nivy.importdata.csv.mappedFields
import io.kotest.matchers.shouldBe
import org.junit.Test

class MappedRowTest {
    private val rows = listOf(
        CSVRow(listOf("Coffee", "3.20")),
        // A blank line in the file: a row shorter than the mapped column.
        CSVRow(listOf("")),
        CSVRow(listOf("Rent", "800")),
    )

    @Test
    fun `a row shorter than the mapped column is skipped, not the whole column`() {
        amountsIn(column = 1) shouldBe listOf(3.2, 800.0)
    }

    @Test
    fun `a column no row has reads nothing`() {
        amountsIn(column = 2) shouldBe emptyList()
    }

    @Test
    fun `a short row's value is empty when imported`() {
        // when
        val row = MappedRow(rows[1], amountIn(column = 1), decimals = emptyMap())

        // then
        row.written(CSVField.Amount) shouldBe ""
    }

    /** What the page reads in the amount's [column]. */
    private fun amountsIn(column: Int): List<Any> {
        val header = CSVRow(listOf("Title", "Amount"))
        return mappedFields(listOf(header) + rows, amountIn(column)).single { it.field == CSVField.Amount }.values
    }

    private fun amountIn(column: Int) = Unmapped + (CSVField.Amount to CSVColumn(column))
}

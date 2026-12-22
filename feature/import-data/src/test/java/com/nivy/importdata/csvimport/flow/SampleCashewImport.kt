package com.nivy.importdata.csvimport.flow

import com.nivy.data.backup.ImportResult
import com.nivy.importdata.cashew.LeftOut
import com.nivy.importdata.cashew.LeftOut.Item
import com.nivy.importdata.cashew.LeftOut.Reason
import com.nivy.importdata.usecase.CashewImportResult
import kotlinx.collections.immutable.persistentListOf
import java.time.LocalDate

/** A Cashew import with some of everything, and what of it didn't come over, or only in part. */
internal val SampleCashewImport = CashewImportResult(
    result = ImportResult(
        rowsFound = 1_248,
        transactionsImported = 1_246,
        accountsImported = 4,
        categoriesImported = 15,
        failedRows = persistentListOf(),
    ),
    plannedPayments = 6,
    loans = 2,
    budgets = 3,
    tags = 9,
    leftOut = listOf(
        LeftOut(
            Reason.NoAmount,
            listOf(
                Item("Free coffee", LocalDate.of(2026, 3, 8)),
                Item("Refund", LocalDate.of(2026, 6, 2)),
            ),
        ),
        LeftOut(Reason.CantRepeat, listOf(Item("Gym"))),
        LeftOut(Reason.Budget, listOf(Item("Weekly groceries"), Item("Salary"))),
        LeftOut(Reason.CategoryLimits, listOf(Item("Everything"))),
    ),
)

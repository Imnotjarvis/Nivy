package com.nivy.importdata.csvimport.flow

import app.cash.paparazzi.Paparazzi
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.backup.ImportResult
import com.nivy.importdata.cashew.LeftOut
import com.nivy.importdata.cashew.LeftOut.Item
import com.nivy.importdata.cashew.LeftOut.Reason
import com.nivy.importdata.usecase.CashewImportResult
import com.nivy.ui.R
import com.nivy.ui.testing.wordsOn
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime
import java.util.Locale

/** What an import's result says: how much came in, what it added, and how much of a long list it shows. */
class ImportResultTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `a CSV file's result counts its rows, of all there were where some stayed out`() {
        titleOf(counts(found = 48, imported = 41), csv = true) shouldBe "41 of 48 rows imported"
        titleOf(counts(found = 48, imported = 48), csv = true) shouldBe "48 rows imported"
        titleOf(counts(found = 1, imported = 1), csv = true) shouldBe "1 row imported"
    }

    @Test
    fun `a backup's and Cashew's results count transactions`() {
        titleOf(counts(found = 1_248, imported = 1_246)) shouldBe "1,246 of 1,248 transactions imported"
        titleOf(counts(found = 1_248, imported = 1_248)) shouldBe "1,248 transactions imported"
    }

    @Test
    fun `a file without transactions is imported for the rest it has`() {
        titleOf(counts(found = 0, imported = 0, accounts = 2)) shouldBe "File imported"
    }

    @Test
    fun `an import that added nothing says so, whatever the file has`() {
        titleOf(counts(found = 0, imported = 0)) shouldBe "Nothing was imported"
        titleOf(counts(found = 48, imported = 0), csv = true) shouldBe "Nothing was imported"
    }

    @Test
    fun `a CSV file's accounts and categories are new ones, and what it didn't add isn't counted`() {
        // when
        val added = countsAdded(
            result = counts(found = 48, imported = 41, accounts = 3, categories = 0),
            isManualCsvImport = true,
            cashew = null,
        )

        // then
        added shouldBe listOf(R.string.import_transactions to 41, R.string.import_new_accounts to 3)
    }

    @Test
    fun `Cashew's import counts what only it brings too`() {
        // when
        val added = countsAdded(
            result = counts(found = 12, imported = 10, accounts = 4, categories = 15),
            isManualCsvImport = false,
            cashew = CashewImportResult(counts(found = 12, imported = 10), plannedPayments = 6, loans = 2, tags = 9),
        )

        // then
        added shouldBe listOf(
            R.string.import_transactions to 10,
            R.string.accounts to 4,
            R.string.categories to 15,
            R.string.planned_payments_inline to 6,
            R.string.loans to 2,
            R.string.tags to 9,
        )
    }

    @Test
    fun `five are all shown, and of six the first four, until they're asked for`() {
        shownOf(listOf(1, 2, 3, 4, 5), whole = false) shouldBe listOf(1, 2, 3, 4, 5)
        shownOf(listOf(1, 2, 3, 4, 5, 6), whole = false) shouldBe listOf(1, 2, 3, 4)
        shownOf(listOf(1, 2, 3, 4, 5, 6), whole = true) shouldBe listOf(1, 2, 3, 4, 5, 6)
    }

    @Test
    fun `a reason has what it's about under it, a line each, with a chip for all of many`() {
        // given
        val few = LeftOut(Reason.CantRepeat, listOf(Item("Gym")))
        val names = listOf("Free coffee", "Refund", "Gift", "Lunch", "Dinner", "Taxi").map(::Item)
        val many = LeftOut(Reason.NoAmount, names)

        // then
        linesOf(few, whole = false) shouldBe listOf(Line.Why(Reason.CantRepeat), Line.About(Item("Gym")))
        linesOf(many, whole = false) shouldBe
            listOf(Line.Why(Reason.NoAmount)) + names.take(4).map(Line::About) + Line.More(Reason.NoAmount, count = 6)
        linesOf(many, whole = true) shouldBe listOf(Line.Why(Reason.NoAmount)) + names.map(Line::About)
    }

    private fun titleOf(result: ImportResult, csv: Boolean = false) =
        wordsOn(FixedTimeProvider(LocalDateTime.of(2026, 11, 20, 10, 0)), paparazzi.context) {
            resultTitle(
                result = result,
                nothingAdded = countsAdded(result, csv, cashew = null).isEmpty(),
                isManualCsvImport = csv,
            )
        }

    private fun counts(found: Int, imported: Int, accounts: Int = 0, categories: Int = 0) = ImportResult(
        rowsFound = found,
        transactionsImported = imported,
        accountsImported = accounts,
        categoriesImported = categories,
        failedRows = persistentListOf(),
    )
}

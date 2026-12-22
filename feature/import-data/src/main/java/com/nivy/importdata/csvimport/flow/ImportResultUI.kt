package com.nivy.importdata.csvimport.flow

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.data.backup.CSVRow
import com.nivy.data.backup.ImportResult
import com.nivy.data.backup.RowProblem
import com.nivy.importdata.cashew.LeftOut.Reason
import com.nivy.importdata.usecase.CashewImportResult
import com.nivy.navigation.CSVScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.ui.edit.core.EditorChip
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.utils.formatInt
import kotlinx.collections.immutable.persistentListOf

/**
 * What an import brought: how much of the file came in, what it added to Nivy, and what stayed out
 * and why: a CSV file's rows, or what [cashew]'s import left out. After a Nivy backup that couldn't be
 * restored it offers a CSV file instead.
 */
@Composable
internal fun ImportResultUI(
    result: ImportResult,
    launchedFromOnboarding: Boolean,
    isManualCsvImport: Boolean = false,
    // A Cashew import's: what else it brought, and what it left out.
    cashew: CashewImportResult? = null,
    onFinish: () -> Unit,
) {
    val nav = navigation()
    val added = countsAdded(result, isManualCsvImport, cashew)
    // The rows, and Cashew's reasons, shown whole.
    var allRows by rememberSaveable { mutableStateOf(false) }
    var wholeReasons by rememberSaveable { mutableStateOf(emptySet<Reason>()) }

    ImportPage(
        title = resultTitle(result, nothingAdded = added.isEmpty(), isManualCsvImport),
        note = result.error,
        foot = {
            // Cashew's data file holds more than its CSV: no CSV import to fall back on.
            if (added.isEmpty() && !isManualCsvImport && cashew == null) {
                NivyOutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    text = stringResource(R.string.import_csv_instead),
                    iconStart = null,
                    padding = 16.dp,
                ) {
                    nav.navigateTo(CSVScreen(launchedFromOnboarding))
                }
            }
            ImportAction(text = stringResource(R.string.finish), onClick = onFinish)
        },
    ) {
        if (added.isNotEmpty()) {
            item { ImportSectionTitle(stringResource(R.string.import_added)) }
            panel(added) { (name, count), piece -> CountRow(stringResource(name), count, piece) }
        }
        rowsNotImported(result.failedRows, whole = allRows, onShowAll = { allRows = true })
        cashewLeftOut(
            leftOut = cashew?.leftOut.orEmpty(),
            whole = wholeReasons,
            onShowAll = { wholeReasons = wholeReasons + it },
        )
    }
}

/** How much of the file came in: rows of a CSV file, transactions of a backup or of Cashew's. */
@Composable
@ReadOnlyComposable
internal fun resultTitle(result: ImportResult, nothingAdded: Boolean, isManualCsvImport: Boolean): String {
    val imported = result.transactionsImported
    val found = result.rowsFound
    return when {
        nothingAdded -> stringResource(R.string.import_result_nothing)
        // No transactions in the file: what it had besides came in.
        found == 0 -> stringResource(R.string.import_result_file)
        imported < found -> stringResource(
            if (isManualCsvImport) R.string.import_result_rows_of else R.string.import_result_transactions_of,
            formatInt(imported.toLong()),
            formatInt(found.toLong()),
        )
        else -> pluralStringResource(
            if (isManualCsvImport) R.plurals.import_result_rows else R.plurals.import_result_transactions,
            imported,
            formatInt(imported.toLong()),
        )
    }
}

/**
 * What the import added, each by its name, without the counts of none. A CSV file's accounts and
 * categories are those Nivy didn't have yet.
 */
internal fun countsAdded(
    result: ImportResult,
    isManualCsvImport: Boolean,
    cashew: CashewImportResult?,
): List<Pair<Int, Int>> = listOf(
    R.string.import_transactions to result.transactionsImported,
    (if (isManualCsvImport) R.string.import_new_accounts else R.string.accounts) to result.accountsImported,
    (if (isManualCsvImport) R.string.import_new_categories else R.string.categories) to result.categoriesImported,
    R.string.planned_payments_inline to (cashew?.plannedPayments ?: 0),
    R.string.loans to (cashew?.loans ?: 0),
    R.string.budgets to (cashew?.budgets ?: 0),
    R.string.tags to (cashew?.tags ?: 0),
).filter { (_, count) -> count > 0 }

/** The CSV file's rows that stayed out, each with why, its number in the file and what it holds. */
private fun LazyListScope.rowsNotImported(rows: List<CSVRow>, whole: Boolean, onShowAll: () -> Unit) {
    if (rows.isEmpty()) return
    item {
        ImportSectionTitle(
            text = stringResource(R.string.import_not_imported),
            note = pluralStringResource(
                R.plurals.import_rows_of_the_file,
                rows.size,
                formatInt(rows.size.toLong()),
            ),
        )
    }
    val shown = shownOf(rows, whole)
    // The chip that shows the rest is the panel's last piece.
    panel(if (shown.size < rows.size) shown + null else shown) { row, piece ->
        Column(
            modifier = Modifier
                .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 16.dp)
                .padding(top = if (row != null) 16.dp else 12.dp, bottom = if (piece.last) 16.dp else 0.dp),
        ) {
            if (row != null) FailedRow(row) else ShowAll(rows.size, onClick = onShowAll)
        }
    }
}

@Composable
private fun FailedRow(row: CSVRow) {
    Column(Modifier.readAsOne()) {
        Row {
            RowName(
                modifier = Modifier
                    .weight(1f)
                    .alignByBaseline(),
                text = stringResource(row.problem.text()),
            )
            Spacer(Modifier.width(12.dp))
            GreyText(text = stringResource(R.string.import_row, row.index), modifier = Modifier.alignByBaseline())
        }
        val values = row.content.filter { it.isNotBlank() }
        if (values.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            // Enough of a long row to know it by: its number finds it in the file.
            GreyText(text = values.joinToString(BetweenValues), maxLines = 3)
        }
    }
}

/**
 * What's shown of a list that can be long: all of it when it's [whole] or has five at most, else its
 * first four, over the chip that shows the rest ([ShowAll]).
 */
internal fun <T> shownOf(items: List<T>, whole: Boolean): List<T> =
    if (whole || items.size <= MaxShown) items else items.take(MaxShown - 1)

private const val MaxShown = 5

/** Shows a list of [count] whole. */
@Composable
internal fun ShowAll(count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    EditorChip(
        modifier = modifier,
        text = stringResource(R.string.import_show_all, formatInt(count.toLong())),
        icon = R.drawable.ic_expandarrow,
        set = false,
        onPanel = true,
        onClick = onClick,
    )
}

@StringRes
private fun RowProblem.text(): Int = when (this) {
    RowProblem.NoType -> R.string.import_problem_type
    RowProblem.NoAmount -> R.string.import_problem_amount
    RowProblem.ZeroAmount -> R.string.import_problem_zero
    RowProblem.NoDate -> R.string.import_problem_date
    RowProblem.NoAccount -> R.string.import_problem_account
    RowProblem.NoToAccount -> R.string.import_problem_to_account
    RowProblem.SameAccount -> R.string.import_problem_same_account
    RowProblem.NoToAmount -> R.string.import_problem_to_amount
    RowProblem.NotAdded -> R.string.import_problem_not_added
}

@Preview
@Composable
private fun Preview() {
    NivyPreview {
        ImportResultUI(
            result = ImportResult(
                rowsFound = 356,
                transactionsImported = 320,
                accountsImported = 4,
                categoriesImported = 13,
                failedRows = persistentListOf(),
            ),
            launchedFromOnboarding = false,
        ) {
        }
    }
}

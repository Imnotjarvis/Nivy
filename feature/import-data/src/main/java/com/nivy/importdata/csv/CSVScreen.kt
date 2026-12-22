package com.nivy.importdata.csv

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nivy.design.system.colors.Gray
import com.nivy.domain.RootScreen
import com.nivy.importdata.csvimport.flow.ImportAction
import com.nivy.importdata.csvimport.flow.ImportPage
import com.nivy.importdata.csvimport.flow.ImportProcessing
import com.nivy.importdata.csvimport.flow.ImportResultUI
import com.nivy.importdata.csvimport.flow.ImportRow
import com.nivy.importdata.csvimport.flow.ImportSectionTitle
import com.nivy.importdata.csvimport.flow.PanelGap
import com.nivy.importdata.csvimport.flow.panel
import com.nivy.importdata.csvimport.flow.readAsOne
import com.nivy.importdata.csvimport.flow.whileOn
import com.nivy.navigation.CSVScreen
import com.nivy.onboarding.viewmodel.OnboardingViewModel
import com.nivy.ui.R
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.ui.edit.core.EditorChip
import com.nivy.wallet.utils.formatInt

@Composable
fun BoxWithConstraintsScope.CSVScreen(screen: CSVScreen) {
    val viewModel: CSVViewModel = viewModel()
    val state = viewModel.uiState()
    val onboardingViewModel: OnboardingViewModel = viewModel()

    // Back does nothing while the file is imported, and lets go of a result.
    BackHandler(enabled = state.uiState is UIState.Processing) {}
    BackHandler(enabled = state.uiState is UIState.Result) { viewModel.onEvent(CSVEvent.LeaveResult) }

    val shown = whileOn(screen, state)
    when (val ui = shown.uiState) {
        UIState.Idle -> CSVPage(
            state = shown,
            launchedFromOnboarding = screen.launchedFromOnboarding,
            onEvent = viewModel::onEvent
        )

        is UIState.Processing -> ImportProcessing(
            progressPercent = ui.percent,
            title = R.string.importing_the_csv_file,
        )

        is UIState.Result -> ImportResultUI(
            result = ui.importResult,
            isManualCsvImport = true,
            launchedFromOnboarding = screen.launchedFromOnboarding,
            onFinish = {
                viewModel.onEvent(
                    CSVEvent.FinishImport(
                        launchedFromOnboarding = screen.launchedFromOnboarding,
                        onboardingViewModel = onboardingViewModel,
                    )
                )
            }
        )
    }
}

/**
 * The import of a CSV file: what the file needs, then, once there's one, the file and which of its
 * columns holds what. A field opens the sheet that chooses its column.
 */
@Composable
internal fun BoxWithConstraintsScope.CSVPage(
    state: CSVState,
    launchedFromOnboarding: Boolean,
    onEvent: (CSVEvent) -> Unit,
) {
    val context = LocalContext.current
    val chooseFile = { context.openFile(onEvent) }
    val csv = state.csv
    val fields = state.fields()
    if (csv == null || fields.isEmpty()) {
        BeforeFile(launchedFromOnboarding, chooseFile)
        return
    }

    val columns = remember(csv) { fileColumns(csv) }
    var opened by remember { mutableStateOf<CSVField?>(null) }
    FilePage(
        csv = csv,
        columns = columns,
        fields = fields,
        ready = state.continueEnabled,
        onChooseFile = chooseFile,
        onOpen = { opened = it },
        onImport = { onEvent(CSVEvent.Continue) },
    )
    ColumnSheet(
        field = fields.find { it.field == opened },
        csv = csv,
        columns = columns,
        onEvent = onEvent,
        dismiss = { opened = null },
    )
}

private fun Context.openFile(onEvent: (CSVEvent) -> Unit) {
    // Looked up on a tap, so previews without the activity still draw.
    (this as RootScreen).openFile { onEvent(CSVEvent.FilePicked(it)) }
}

/** What to have in the file, and what importing it again does, where Nivy already has transactions. */
@Composable
private fun BeforeFile(launchedFromOnboarding: Boolean, onChooseFile: () -> Unit) {
    ImportPage(
        title = stringResource(R.string.csv_title),
        foot = { ImportAction(stringResource(R.string.import_choose_file), onClick = onChooseFile) },
    ) {
        item { PanelGap() }
        val notes = listOfNotNull(
            R.string.csv_a_row_each to R.string.csv_a_row_each_note,
            (R.string.csv_duplicates to R.string.csv_duplicates_note).takeUnless { launchedFromOnboarding },
        )
        panel(notes) { (name, note), piece ->
            ImportRow(name = stringResource(name), note = stringResource(note), piece = piece)
        }
    }
}

@Composable
private fun FilePage(
    csv: List<CSVRow>,
    columns: List<FileColumn>,
    fields: List<MappedField>,
    ready: Boolean,
    onChooseFile: () -> Unit,
    onOpen: (CSVField) -> Unit,
    onImport: () -> Unit,
) {
    // The first row names the columns.
    val rows = csv.size - 1
    val count = formatInt(rows.toLong())
    val missing = fields.missing().map { stringResource(it.title) }
    ImportPage(
        title = stringResource(R.string.csv_title),
        note = pluralStringResource(R.plurals.csv_rows, rows, count) + ", " +
            pluralStringResource(R.plurals.csv_columns, columns.size, columns.size),
        footNote = if (missing.isEmpty()) null else stringResource(R.string.csv_columns_missing, listed(missing)),
        foot = {
            ImportAction(
                text = pluralStringResource(R.plurals.csv_import_rows, rows, count),
                enabled = ready,
                onClick = onImport,
            )
        },
    ) {
        item { PanelGap() }
        item { FirstRows(csv, columns, onChooseFile) }
        CSVSection.entries.forEach { section ->
            item { ImportSectionTitle(stringResource(section.title)) }
            panel(fields.filter { it.field.section == section }) { field, piece ->
                FieldRow(field, piece) { onOpen(field.field) }
            }
        }
    }
}

/** [names] in a sentence: "Amount, Date and Type". */
@Composable
@ReadOnlyComposable
private fun listed(names: List<String>): String = names.dropLast(1)
    .reduceOrNull { list, name -> stringResource(R.string.buckets_list_more, list, name) }
    ?.let { stringResource(R.string.buckets_list_last, it, names.last()) }
    ?: names.single()

/**
 * The file's columns, their names over their first rows, each as wide as what's in it: they scroll
 * sideways in their panel, which has the way to another file.
 */
@Composable
private fun FirstRows(csv: List<CSVRow>, columns: List<FileColumn>, onChooseFile: () -> Unit) {
    val rows = remember(csv) { csv.drop(1).take(RowsShown) }
    Column {
        Row(
            modifier = Modifier
                .panelPiece(PanelPiece(first = true, last = false), MaterialTheme.colorScheme.surfaceVariant)
                .horizontalScroll(remember(csv) { ScrollState(0) })
                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            columns.forEach { column ->
                Column(Modifier.readAsOne()) {
                    Cell(columnName(column.name, column.index), MaterialTheme.colorScheme.onSurface, FontWeight.Bold)
                    rows.forEachIndexed { index, row ->
                        Spacer(Modifier.height(if (index == 0) 8.dp else 4.dp))
                        Cell(row.values.getOrElse(column.index) { "" }, Gray, FontWeight.Normal)
                    }
                }
            }
        }
        Box(
            Modifier
                .panelPiece(PanelPiece(first = false, last = true), MaterialTheme.colorScheme.surfaceVariant)
                // In large text on a narrow phone the chip runs on into the panel's end, to say all of it.
                .padding(start = 16.dp, end = 4.dp, bottom = 16.dp)
        ) {
            EditorChip(
                text = stringResource(R.string.csv_choose_another_file),
                icon = R.drawable.ic_upload,
                set = false,
                onPanel = true,
                onClick = onChooseFile,
            )
        }
    }
}

// Rows of the file the page shows.
private const val RowsShown = 3

@Composable
private fun Cell(text: String, color: Color, weight: FontWeight) {
    Text(
        modifier = Modifier.widthIn(max = 200.dp),
        text = text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyMedium.copy(color = color, fontWeight = weight),
    )
}

/** A field: what it reads, or what it is while it has no column, and its column at the end. */
@Composable
private fun FieldRow(field: MappedField, piece: PanelPiece, onClick: () -> Unit) {
    val unread = field.mapped && !field.status.success
    ImportRow(
        name = stringResource(field.field.title),
        note = when {
            unread -> stringResource(field.field.unread)
            field.mapped -> field.sample()
            else -> field.field.what?.let { stringResource(it) }
        },
        noteColor = if (unread) MaterialTheme.colorScheme.onSurface else Gray,
        // A line for each value of the sample: a file's texts can be longer.
        noteLines = if (field.mapped && !unread) 3 else Int.MAX_VALUE,
        value = when {
            field.mapped -> columnName(field.mapping.name, field.mapping.index)
            field.field.needed -> stringResource(R.string.csv_choose)
            else -> stringResource(R.string.csv_none)
        },
        valueColor = if (field.mapped || field.field.needed) MaterialTheme.colorScheme.onSurface else Gray,
        piece = piece,
        onClick = onClick,
    )
}

@Preview
@Composable
private fun Preview() {
    NivyPreview {
        CSVPage(
            state = CSVState(UIState.Idle, null, null, null, null, null, continueEnabled = false),
            launchedFromOnboarding = false,
            onEvent = {},
        )
    }
}

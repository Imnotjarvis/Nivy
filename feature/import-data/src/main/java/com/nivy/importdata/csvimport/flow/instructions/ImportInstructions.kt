package com.nivy.importdata.csvimport.flow.instructions

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nivy.importdata.csvimport.ImportSource
import com.nivy.importdata.csvimport.flow.ImportAction
import com.nivy.importdata.csvimport.flow.ImportPage
import com.nivy.importdata.csvimport.flow.ImportRow
import com.nivy.importdata.csvimport.flow.PanelGap
import com.nivy.importdata.csvimport.flow.StepNumber
import com.nivy.importdata.csvimport.flow.panel
import com.nivy.ui.R
import com.nivy.wallet.NivyPreview

/** How to get the [source]'s file, a step a row, with the choice of the file at the page's foot. */
@Composable
internal fun ImportInstructions(
    hasSkip: Boolean,
    onSkip: () -> Unit,
    onChooseFile: () -> Unit,
    source: ImportSource,
) {
    ImportPage(
        title = stringResource(
            when (source) {
                ImportSource.NIVY -> R.string.import_backup_title
                ImportSource.CASHEW -> R.string.import_cashew_title
            }
        ),
        hasSkip = hasSkip,
        onSkip = onSkip,
        foot = { ImportAction(stringResource(R.string.import_choose_file), onClick = onChooseFile) },
    ) {
        item { PanelGap() }
        panel(stepsOf(source).withIndex().toList()) { (index, step), piece ->
            ImportRow(
                name = stringResource(step.name),
                note = step.note?.let { stringResource(it) },
                piece = piece,
                lead = { StepNumber(index + 1) },
            )
        }
    }
}

private class Step(@StringRes val name: Int, @StringRes val note: Int? = null)

private fun stepsOf(source: ImportSource): List<Step> = when (source) {
    ImportSource.NIVY -> listOf(
        Step(R.string.import_backup_save, R.string.import_backup_save_note),
        Step(R.string.import_choose_that_file, R.string.import_backup_choose_note),
    )

    // Its data file, the whole of its database.
    ImportSource.CASHEW -> listOf(
        Step(R.string.import_cashew_open),
        Step(R.string.import_cashew_export, R.string.import_cashew_export_note),
        Step(R.string.import_choose_that_file, R.string.import_cashew_choose_note),
    )
}

@Preview
@Composable
private fun Preview() {
    NivyPreview {
        ImportInstructions(hasSkip = true, onSkip = {}, onChooseFile = {}, source = ImportSource.NIVY)
    }
}

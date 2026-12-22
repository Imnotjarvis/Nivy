package com.nivy.importdata.csvimport.flow

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.typography.numberHeadlineMedium
import com.nivy.ui.R
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.ui.theme.components.ProgressBar

/** The wait while a file is imported: which file in the [title], and how much of it is done. */
@Composable
internal fun ImportProcessing(progressPercent: Int, @StringRes title: Int) {
    ImportPage(
        title = stringResource(title),
        note = stringResource(R.string.import_wait_note),
        hasBack = false,
    ) {
        item { PanelGap() }
        item { Done(progressPercent) }
    }
}

@Composable
private fun Done(percent: Int) {
    Column(
        modifier = Modifier
            .panelPiece(PanelPiece.Alone, MaterialTheme.colorScheme.surfaceVariant)
            .readAsOne()
            .padding(16.dp),
    ) {
        Row {
            Text(
                modifier = Modifier.alignByBaseline(),
                text = "$percent%",
                style = MaterialTheme.typography.numberHeadlineMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                modifier = Modifier.alignByBaseline(),
                text = stringResource(R.string.import_done),
                style = MaterialTheme.typography.bodyLarge.copy(color = Gray, fontWeight = FontWeight.Normal),
            )
        }
        Spacer(Modifier.height(12.dp))
        ProgressBar(percent = percent / 100.0)
    }
}

@Preview
@Composable
private fun Preview() {
    NivyPreview {
        ImportProcessing(progressPercent = 49, title = R.string.importing_the_csv_file)
    }
}

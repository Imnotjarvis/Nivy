package com.nivy.importdata.csvimport.flow

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nivy.navigation.CSVScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.ui.theme.components.NivyIcon

/** Where the data comes from, a row each: a backup and Cashew's file have their steps, a CSV file its page. */
@Composable
internal fun ImportFrom(
    launchedFromOnboarding: Boolean,
    onSkip: () -> Unit = {},
    onNivyBackup: () -> Unit = {},
    onCashew: () -> Unit = {},
) {
    val nav = navigation()
    ImportPage(
        title = stringResource(R.string.import_from),
        hasSkip = launchedFromOnboarding,
        onSkip = onSkip,
    ) {
        item { PanelGap() }
        item {
            ImportRow(
                name = stringResource(R.string.nivy_backup),
                note = stringResource(R.string.import_backup_note),
                piece = PanelPiece(first = true, last = false),
                onClick = onNivyBackup,
                // Nivy's own icon, in its own colors.
                lead = { Image(painterResource(R.drawable.nivy_app_icon), contentDescription = null) },
            )
        }
        item {
            ImportRow(
                name = stringResource(R.string.cashew),
                note = stringResource(R.string.import_cashew_note),
                piece = PanelPiece.Middle,
                onClick = onCashew,
                // A document, not Cashew's own logo.
                lead = { NivyIcon(icon = R.drawable.ic_document, size = IconSize.Large) },
            )
        }
        item {
            ImportRow(
                name = stringResource(R.string.import_csv),
                note = stringResource(R.string.import_csv_note),
                piece = PanelPiece(first = false, last = true),
                onClick = { nav.navigateTo(CSVScreen(launchedFromOnboarding)) },
                lead = { NivyIcon(icon = R.drawable.ic_export_csv, size = IconSize.Large) },
            )
        }
    }
}

@Preview
@Composable
private fun Preview() {
    NivyPreview {
        ImportFrom(launchedFromOnboarding = true)
    }
}

package com.nivy.wallet.ui.theme.modal.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.ui.R
import com.nivy.wallet.ui.edit.core.EditorChip
import com.nivy.wallet.ui.theme.modal.SheetLine

/**
 * What's under the title of the sheet a rate is typed on ([AmountModal]'s header): that it's what 1 of
 * [currency] buys and, with [onReset], a chip that goes back to the market's rate.
 */
@Composable
fun RateHeader(currency: String, onReset: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Spacer(Modifier.height(4.dp))

        SheetLine(stringResource(R.string.rates_what_one_buys, currency))

        if (onReset != null) {
            Spacer(Modifier.height(16.dp))

            EditorChip(
                modifier = Modifier.padding(horizontal = 24.dp),
                text = stringResource(R.string.rate_reset),
                icon = R.drawable.ic_refresh,
                set = false,
                onClick = onReset,
            )
        }
    }
}

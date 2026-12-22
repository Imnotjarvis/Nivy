package com.nivy.exchangerates

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.MainActionBar
import com.nivy.wallet.ui.theme.components.NivyButton

@Composable
internal fun BoxWithConstraintsScope.ExchangeRatesBottomBar(
    onAddRate: () -> Unit
) {
    MainActionBar {
        NivyButton(
            text = stringResource(R.string.add_rate),
            iconStart = R.drawable.ic_plus
        ) {
            onAddRate()
        }
    }
}

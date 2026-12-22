package com.nivy.exchangerates.modal

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.hideKeyboard
import com.nivy.design.utils.isKeyboardVisible
import com.nivy.design.utils.uncoveredNavigationBar
import com.nivy.exchangerates.BarRoom
import com.nivy.exchangerates.CurrencyRow
import com.nivy.exchangerates.CurrencySearch
import com.nivy.exchangerates.NoMatches
import com.nivy.exchangerates.addableCurrencies
import com.nivy.exchangerates.currencyNames
import com.nivy.ui.R
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import kotlinx.collections.immutable.ImmutableMap

/**
 * Which currency a new rate is for: every one in [names] but the base, a row each of one panel, those
 * the search finds. A tap closes the sheet and gives [onChoose] the currency's code.
 */
@Composable
internal fun BoxWithConstraintsScope.AddRateSheet(
    visible: Boolean,
    baseCurrency: String,
    names: ImmutableMap<String, String>,
    dismiss: () -> Unit,
    onChoose: (String) -> Unit,
) {
    NivyModal(
        id = null,
        visible = visible,
        dismiss = dismiss,
        // The rows are its action: only × at its foot.
        primaryAction = {},
        includeActionsRowPadding = false,
        scrollState = null,
    ) {
        val view = LocalView.current
        LaunchedEffect(Unit) { hideKeyboard(view) }

        // While the keyboard is open the list takes the title's room, as in the currency dialog.
        val typing = isKeyboardVisible()
        if (!typing) {
            Spacer(Modifier.height(32.dp))

            ModalTitle(text = stringResource(R.string.add_rate))

            Spacer(Modifier.height(4.dp))

            SheetLine(stringResource(R.string.rates_which_currency))
        }

        Spacer(Modifier.height(if (typing) 24.dp else 16.dp))

        // Not composed while the sheet is closed, so it opens with nothing searched for.
        var query by remember { mutableStateOf("") }
        CurrencySearch(query = query, onSearch = { query = it })

        Spacer(Modifier.height(16.dp))

        val currencies = remember(names, baseCurrency, query) { addableCurrencies(names, baseCurrency, query) }
        LazyColumn(
            modifier = Modifier.weight(1f),
            // What a new search finds is shown from its first.
            state = remember(query) { LazyListState() },
            contentPadding = PaddingValues(bottom = BarRoom + uncoveredNavigationBar()),
        ) {
            itemsIndexed(currencies, key = { _, code -> code }) { index, code ->
                CurrencyRow(
                    code = code,
                    name = names[code],
                    piece = PanelPiece(first = index == 0, last = index == currencies.lastIndex),
                    onClick = {
                        hideKeyboard(view)
                        dismiss()
                        onChoose(code)
                    },
                )
            }
            if (currencies.isEmpty()) {
                item(key = "no_matches") {
                    NoMatches()
                }
            }
        }
    }
}

@Preview
@Composable
private fun Preview() {
    NivyPreview {
        AddRateSheet(
            visible = true,
            baseCurrency = "EUR",
            names = currencyNames(),
            dismiss = {},
            onChoose = {},
        )
    }
}

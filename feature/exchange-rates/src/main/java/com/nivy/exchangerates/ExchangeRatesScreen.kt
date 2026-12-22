package com.nivy.exchangerates

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nivy.design.system.colors.Gray
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.exchangerates.data.RateUi
import com.nivy.exchangerates.data.SavedRate
import com.nivy.exchangerates.modal.AddRateSheet
import com.nivy.exchangerates.modal.RateSheet
import com.nivy.exchangerates.modal.RateSheetData
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.SearchInput
import com.nivy.wallet.ui.theme.components.EmptyState
import kotlinx.collections.immutable.persistentListOf

@Composable
fun BoxWithConstraintsScope.ExchangeRatesScreen() {
    val viewModel: ExchangeRatesViewModel = viewModel()
    val state = viewModel.uiState()

    UI(
        state = state,
        onEvent = viewModel::onEvent,
    )
}

/**
 * What 1 of the base currency buys: the title and the search over the list of rates. A tap on a rate
 * opens its sheet, and Add rate the choice of a currency, which opens that same sheet.
 */
@Composable
internal fun BoxWithConstraintsScope.UI(
    state: RatesState,
    onEvent: (RatesEvent) -> Unit,
) {
    val nav = navigation()
    var addRateVisible by remember { mutableStateOf(false) }
    var rateSheet by remember { mutableStateOf<RateSheetData?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Spacer(Modifier.height(32.dp))

        Title(state.baseCurrency)

        Spacer(Modifier.height(16.dp))

        CurrencySearch(query = state.query, onSearch = { onEvent(RatesEvent.Search(it)) })

        RatesList(state = state, onOpen = { rateSheet = state.sheetOf(it) })
    }

    ExchangeRatesBottomBar(
        onClose = { nav.back() },
        onAddRate = { addRateVisible = true }
    )

    AddRateSheet(
        visible = addRateVisible,
        baseCurrency = state.baseCurrency,
        names = state.names,
        dismiss = { addRateVisible = false },
        onChoose = { rateSheet = state.sheetOf(it) },
    )

    RateSheet(
        sheet = rateSheet,
        dismiss = { rateSheet = null },
        onEvent = onEvent,
    )
}

@Composable
private fun Title(baseCurrency: String) {
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = stringResource(R.string.exchange_rates),
        style = MaterialTheme.typography.headlineSmall.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
        ),
    )

    Spacer(Modifier.height(4.dp))

    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        // Empty until the base currency is read, its line there already: nothing moves once it is.
        text = if (baseCurrency.isEmpty()) "" else stringResource(R.string.rates_what_one_buys, baseCurrency),
        style = MaterialTheme.typography.bodyMedium.copy(
            color = Gray,
            fontWeight = FontWeight.Normal,
        ),
    )
}

/** The field that searches currencies by code or by name, on the page and in the sheet that adds a rate. */
@Composable
internal fun CurrencySearch(query: String, onSearch: (String) -> Unit) {
    var searchQueryTextFieldValue by remember {
        mutableStateOf(selectEndTextFieldValue(query))
    }

    SearchInput(
        searchQueryTextFieldValue = searchQueryTextFieldValue,
        hint = stringResource(R.string.rates_search),
        focus = false,
        showClearIcon = searchQueryTextFieldValue.text.isNotEmpty(),
        onSetSearchQueryTextField = {
            searchQueryTextFieldValue = it
            onSearch(it.text)
        }
    )
}

// The rates, or why there are none to show; nothing until they're read.
@Composable
private fun RatesList(state: RatesState, onOpen: (String) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        // What a new search finds is shown from its first.
        state = rememberSaveable(state.query, saver = LazyListState.Saver) { LazyListState() },
        contentPadding = WindowInsets.navigationBars.union(WindowInsets.ime)
            .add(WindowInsets(bottom = BarRoom))
            .asPaddingValues(),
    ) {
        when {
            state.rates == null -> Unit

            state.rates.isEmpty() -> item(key = "no_rates") {
                EmptyState(
                    icon = R.drawable.ic_vue_money_transfer,
                    title = stringResource(R.string.rates_none),
                    text = stringResource(R.string.rates_none_text),
                )
            }

            state.manual.isEmpty() && state.automatic.isEmpty() -> item(key = "no_matches") {
                NoMatches()
            }

            else -> rateSections(state = state, onOpen = onOpen)
        }
    }
}

/** The sheet of the rate to [currency], a code, with the rate there is whatever is searched for. */
internal fun RatesState.sheetOf(currency: String) = RateSheetData(
    baseCurrency = baseCurrency,
    currency = currency,
    name = names[currency],
    saved = rates?.find { it.rate.to == currency },
)

// Under a list's end, room for the bar at the foot of the page or of a sheet, so its last row
// scrolls clear of it.
internal val BarRoom = 96.dp

@Preview
@Composable
private fun Preview() {
    NivyPreview {
        UI(
            state = RatesState(
                baseCurrency = "EUR",
                query = "",
                rates = persistentListOf(
                    SavedRate(RateUi("EUR", "USD", 1.09), byHand = true),
                    SavedRate(RateUi("EUR", "GBP", 0.84123775), byHand = false),
                    SavedRate(RateUi("EUR", "JPY", 163.21470966), byHand = false),
                ),
                names = currencyNames(),
            ),
            onEvent = {}
        )
    }
}

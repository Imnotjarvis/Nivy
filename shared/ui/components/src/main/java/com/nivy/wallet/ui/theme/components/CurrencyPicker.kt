package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.isKeyboardVisible
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.SearchInput
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import androidx.compose.material3.MaterialTheme

/**
 * The [selected] currency, which is [preselected] until someone picks one, over a search and the currencies there
 * are. With the keyboard open only the last two are, and [endRoom] is what the list leaves free at its end.
 */
@Composable
fun CurrencyPicker(
    selected: NivyCurrency,
    endRoom: Dp,
    modifier: Modifier = Modifier,
    preselected: Boolean = false,
    onSelect: (NivyCurrency) -> Unit
) {
    Column(modifier) {
        var search by remember { mutableStateOf(TextFieldValue("")) }

        if (!isKeyboardVisible()) {
            SelectedCurrencyCard(selected, preselected)

            Spacer(Modifier.height(20.dp))
        }

        SearchInput(
            searchQueryTextFieldValue = search,
            hint = stringResource(R.string.rates_search),
            focus = false,
        ) {
            search = it
        }

        Spacer(Modifier.height(20.dp))

        CurrencyList(query = search.text, selected, endRoom, onSelect)
    }
}

@Composable
private fun SelectedCurrencyCard(
    currency: NivyCurrency,
    preselected: Boolean,
) {
    val fill = if (preselected) Green else Nivy
    // Readable on the card, also where minimal colors turn it into the text color.
    val content = readableTint(fill, White)
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(
                color = fill,
                shape = MaterialTheme.shapes.large
            )
            .padding(vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        Column(Modifier.weight(1f)) {
            Text(
                text = currency.name,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = content,
                    fontWeight = FontWeight.SemiBold
                )
            )

            Spacer(Modifier.height(4.dp))

            Text(
                text = currency.code,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = content,
                    fontWeight = FontWeight.ExtraBold
                )
            )
        }

        Spacer(Modifier.width(16.dp))

        NivyIcon(
            icon = R.drawable.ic_check,
            tint = content
        )

        Text(
            text = if (preselected) stringResource(R.string.pre_selected) else stringResource(R.string.selected_text),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = content,
                fontWeight = FontWeight.SemiBold
            )
        )

        Spacer(Modifier.width(24.dp))
    }
}

// The currencies the [query] finds under their first letters, and the crypto ones after them.
@Composable
private fun CurrencyList(
    query: String,
    selected: NivyCurrency,
    endRoom: Dp,
    onSelect: (NivyCurrency) -> Unit
) {
    val crypto = stringResource(R.string.crypto)
    val groups = NivyCurrency.getAvailable()
        .matching(query)
        .sortedWith(compareBy({ it.isCrypto }, { it.code }))
        .groupBy { if (it.isCrypto) crypto else it.code.take(1) }

    // What another search finds shows from its top.
    LazyColumn(state = remember(query) { LazyListState() }) {
        groups.entries.forEachIndexed { index, (title, currencies) ->
            item(key = "letter-$title") {
                GroupTitle(title, spacerTop = if (index == 0) 12.dp else 32.dp)
            }
            items(currencies, key = { it.code }) { currency ->
                CurrencyItemCard(
                    currency = currency,
                    selected = currency == selected
                ) {
                    onSelect(currency)
                }
            }
        }

        item {
            Spacer(Modifier.height(endRoom))
        }
    }
}

@Composable
private fun CurrencyItemCard(
    currency: NivyCurrency,
    selected: Boolean,

    onClick: () -> Unit,
) {
    Spacer(Modifier.height(12.dp))

    // Readable on the fill, also where minimal colors turn it into the text color.
    val selectedContent = readableTint(Nivy, White)
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(
                color = if (selected) Nivy else MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium
            )
            .clickable {
                onClick()
            }
            .padding(vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        Text(
            text = currency.code,
            style = MaterialTheme.typography.titleLarge.copy(
                color = if (selected) selectedContent else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold
            )
        )

        Spacer(Modifier.width(16.dp))

        Text(
            modifier = Modifier.weight(1f),
            text = currency.name,
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = if (selected) selectedContent else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
        )

        Spacer(Modifier.width(24.dp))
    }
}

@Composable
private fun GroupTitle(
    title: String,
    spacerTop: Dp
) {
    Spacer(Modifier.height(spacerTop))

    Text(
        modifier = Modifier.padding(start = 24.dp),
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold
        )
    )

    Spacer(Modifier.height(8.dp))
}

/** The currencies whose code or name starts with [query], whatever the case; all of them while it's blank. */
internal fun List<NivyCurrency>.matching(query: String): List<NivyCurrency> {
    val start = query.trim()
    return filter {
        start.isEmpty() || it.code.startsWith(start, ignoreCase = true) || it.name.startsWith(start, ignoreCase = true)
    }
}

package com.nivy.exchangerates

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.exchangerates.data.RateUi
import com.nivy.ui.R
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.ui.theme.components.EmptyState
import com.nivy.wallet.ui.theme.components.SectionTitle
import com.nivy.wallet.utils.rateText

/**
 * The rates the search finds: those set by hand, then the downloaded ones, in a panel each, which is
 * left out with none in it. A tap on a rate gives [onOpen] its currency's code.
 */
internal fun LazyListScope.rateSections(state: RatesState, onOpen: (String) -> Unit) {
    section(rates = state.manual, byHand = true, names = state.names, onOpen = onOpen)
    section(rates = state.automatic, byHand = false, names = state.names, onOpen = onOpen)
}

private fun LazyListScope.section(
    rates: List<RateUi>,
    byHand: Boolean,
    names: Map<String, String>,
    onOpen: (String) -> Unit,
) {
    if (rates.isEmpty()) return

    // A rate that changes section is a new row there, so the list stays where it was scrolled to.
    val key = if (byHand) "by_hand" else "automatic"
    item(key = key) {
        Spacer(Modifier.height(16.dp))

        SectionHeader(
            title = stringResource(if (byHand) R.string.rates_set_by_you else R.string.rates_automatic),
            note = stringResource(if (byHand) R.string.rates_set_by_you_note else R.string.rates_automatic_note),
        )
    }
    itemsIndexed(rates, key = { _, rate -> "$key-${rate.to}" }) { index, rate ->
        CurrencyRow(
            code = rate.to,
            name = names[rate.to],
            piece = PanelPiece(first = false, last = index == rates.lastIndex),
            onClick = { onOpen(rate.to) },
            rate = rateText(rate.rate, byHand),
        )
    }
}

// A section's title over a grey line on where its rates come from: the first piece of its panel.
@Composable
private fun SectionHeader(title: String, note: String) {
    Column(
        Modifier
            .panelPiece(PanelPiece(first = true, last = false), MaterialTheme.colorScheme.surfaceVariant)
            .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp)
    ) {
        SectionTitle(title)

        Spacer(Modifier.height(4.dp))

        GreyLine(note)
    }
}

/**
 * A currency as a row of its panel, [piece], and one button: its code over its [name], left out when
 * it has none but the code, and at the end its [rate], if the row is for one. The rate is never cut,
 * so the name wraps to leave it its room; where a word of the name has none beside it, as in large
 * text on a narrow phone, the rate goes under the name.
 */
@Composable
internal fun CurrencyRow(
    code: String,
    name: String?,
    piece: PanelPiece,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rate: String? = null,
) {
    FlowRow(
        modifier = modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp)
            .padding(top = if (piece.first) 12.dp else 8.dp, bottom = if (piece.last) 12.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = code,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
            )

            if (name != null && name != code) GreyLine(name)
        }

        if (rate != null) {
            Text(
                text = rate,
                style = MaterialTheme.typography.numberBodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

/** What a search that finds no currency shows, on the page and in the sheet that adds a rate. */
@Composable
internal fun NoMatches(modifier: Modifier = Modifier) {
    EmptyState(
        modifier = modifier,
        icon = R.drawable.ic_notransactions_l,
        title = stringResource(R.string.no_matches),
        text = stringResource(R.string.rates_no_matches_text),
    )
}

@Composable
private fun GreyLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            color = Gray,
            fontWeight = FontWeight.Normal,
        ),
    )
}

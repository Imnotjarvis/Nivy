package com.nivy.exchangerates.modal

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.exchangerates.MaxRateDecimals
import com.nivy.exchangerates.RatesEvent
import com.nivy.exchangerates.data.RateUi
import com.nivy.exchangerates.data.SavedRate
import com.nivy.exchangerates.rateText
import com.nivy.ui.R
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.edit.core.EditorChip
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.utils.amountToDoubleOrNull
import java.util.UUID

/**
 * The rate a sheet opens with, from [baseCurrency] to [currency], codes both: as it's [saved], null for
 * one being added. The currency's [name] heads the sheet. Every opening has an [id] of its own.
 */
@Immutable
internal data class RateSheetData(
    val baseCurrency: String,
    val currency: String,
    val name: String?,
    val saved: SavedRate?,
    val id: UUID = UUID.randomUUID(),
)

/**
 * Sets a rate by hand: a keypad that opens with the rate there is, as its row has it, or with none for
 * a new one. A rate set by hand can go back to the market's. Open while there's a [sheet].
 */
@Composable
internal fun BoxWithConstraintsScope.RateSheet(
    sheet: RateSheetData?,
    dismiss: () -> Unit,
    onEvent: (RatesEvent) -> Unit,
) {
    // Closing clears the data: the sheet keeps showing the last while it fades out.
    val shown = dialogData(sheet)
    val saved = shown?.saved
    val byHand = saved?.byHand == true

    AmountModal(
        id = remember(shown) { shown?.id ?: UUID.randomUUID() },
        visible = sheet != null,
        currency = "",
        unit = shown?.currency.orEmpty(),
        initialAmount = saved?.rate?.rate,
        decimalCountMax = MaxRateDecimals,
        // A downloaded rate as its row has it; what the calculator gives is set by hand.
        asText = { rateText(it, byHand = byHand || it != saved?.rate?.rate) },
        dismiss = dismiss,
        amountSpacerTop = if (byHand) 24.dp else 48.dp,
        header = {
            if (shown != null) {
                Header(
                    sheet = shown,
                    onReset = {
                        saved?.let { onEvent(RatesEvent.RemoveOverride(it.rate)) }
                        dismiss()
                    },
                )
            }
        },
        onAmountChanged = { number ->
            shown?.let { onEvent(it.save(number)) }
        }
    )
}

@Composable
private fun Header(sheet: RateSheetData, onReset: () -> Unit) {
    Spacer(Modifier.height(32.dp))

    ModalTitle(text = sheet.name ?: sheet.currency)

    Spacer(Modifier.height(4.dp))

    SheetLine(stringResource(R.string.rates_what_one_buys, sheet.baseCurrency))

    if (sheet.saved?.byHand == true) {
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

/** The grey line under a sheet's title. */
@Composable
internal fun SheetLine(text: String) {
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(
            color = Gray,
            fontWeight = FontWeight.Normal,
        ),
    )
}

/**
 * What Enter sends with [number] in the sheet: a new rate, or the one there was, set by hand. A
 * downloaded rate is written rounded, so the number the sheet opened with saves the rate itself.
 */
internal fun RateSheetData.save(number: Double): RatesEvent {
    if (saved == null) return RatesEvent.AddRate(RateUi(from = baseCurrency, to = currency, rate = number))

    val opened = rateText(saved.rate.rate, saved.byHand).amountToDoubleOrNull()
    return RatesEvent.UpdateRate(saved.rate, newRate = if (number == opened) saved.rate.rate else number)
}

@Preview
@Composable
private fun Preview() {
    NivyPreview {
        RateSheet(
            sheet = RateSheetData(
                baseCurrency = "EUR",
                currency = "USD",
                name = "US Dollar",
                saved = SavedRate(RateUi("EUR", "USD", 1.09), byHand = true),
            ),
            dismiss = {},
            onEvent = {},
        )
    }
}

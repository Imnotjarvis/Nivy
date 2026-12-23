package com.nivy.exchangerates.modal

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import com.nivy.exchangerates.MaxRateDecimals
import com.nivy.exchangerates.RatesEvent
import com.nivy.exchangerates.data.RateUi
import com.nivy.exchangerates.data.SavedRate
import com.nivy.exchangerates.rateText
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.ui.theme.modal.edit.RateHeader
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
        title = shown?.let { it.name ?: it.currency }.orEmpty(),
        currency = "",
        unit = shown?.currency.orEmpty(),
        initialAmount = saved?.rate?.rate,
        decimalCountMax = MaxRateDecimals,
        // A downloaded rate as its row has it; what a sum comes to is set by hand.
        asText = { rateText(it, byHand = byHand || it != saved?.rate?.rate) },
        dismiss = dismiss,
        header = {
            if (shown != null) {
                RateHeader(
                    currency = shown.baseCurrency,
                    onReset = {
                        saved?.let { onEvent(RatesEvent.RemoveOverride(it.rate)) }
                        dismiss()
                    }.takeIf { byHand },
                )
            }
        },
        onAmountChanged = { number ->
            shown?.let { onEvent(it.save(number)) }
        }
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

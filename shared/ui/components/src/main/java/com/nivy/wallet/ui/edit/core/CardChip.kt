package com.nivy.wallet.ui.edit.core

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.nivy.data.model.CreditCard
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.ui.theme.components.NivyDropdown
import kotlinx.collections.immutable.ImmutableList
import java.time.LocalDateTime

/**
 * What it's paid with: "Debit", from its account, or one of the account's credit [cards]. A tap
 * opens the menu to choose, which closes once one is chosen. With a [chargeDate], the chip says when
 * the card charges it, and the menu moves the charge by a month ([onMoveCharge]), staying open: the
 * chip above it shows the new date.
 */
@Composable
fun CardChip(
    cards: ImmutableList<CreditCard>,
    selected: CreditCard?,
    onSelect: (CreditCard?) -> Unit,
    modifier: Modifier = Modifier,
    chargeDate: LocalDateTime? = null,
    canMoveEarlier: Boolean = false,
    onMoveCharge: (months: Int) -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    val name = selected?.name?.value ?: stringResource(R.string.card_choice_debit)
    val label = chargeDate?.let { charge ->
        val date = with(LocalTimeFormatter.current) {
            charge.format(TimeFormatter.Style.DateOnly(includeWeekDay = false))
        }
        stringResource(R.string.card_charged_on, name, date)
    } ?: name
    Box(modifier) {
        ChipFrame(filled = true, modifier = Modifier.testTag("card_choice")) {
            ChipPart(
                modifier = Modifier.clickable { expanded = true },
                text = label,
                icon = R.drawable.ic_card,
                style = ChipStyle.Set,
            )
        }

        NivyDropdown(expanded = expanded, onDismiss = { expanded = false }) {
            CardMenuItems(
                cards = cards,
                selected = selected,
                hasChargeDate = chargeDate != null,
                canMoveEarlier = canMoveEarlier,
                onSelect = {
                    expanded = false
                    onSelect(it)
                },
                onMove = onMoveCharge,
            )
        }
    }
}

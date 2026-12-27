package com.nivy.wallet.ui.theme.modal

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.NivyDividerLine
import androidx.compose.material3.MaterialTheme
import com.nivy.wallet.utils.AmountKind

/**
 * A dialog's amount: its [label] over it, and the amount, which a tap opens to change. At the
 * dialog's bottom a line sets it off from what's above; with [divider] false, as at the dialog's
 * top under its title, there's none. While amounts of its [kind] are hidden, one that's still the one the
 * dialog was opened with, [saved], is hidden too, and one typed in it shows ([hiddenInForm]).
 */
@Composable
fun ModalAmountSection(
    label: String,
    currency: String,
    amount: Double,
    saved: Double?,
    amountPaddingTop: Dp,
    amountPaddingBottom: Dp,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    divider: Boolean = true,
    kind: AmountKind = AmountKind.Mixed,
    showAmountModal: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (divider) NivyDividerLine()

        header?.invoke()

        Spacer(Modifier.height(amountPaddingTop))

        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.ExtraBold
            )
        )

        Spacer(Modifier.height(4.dp))

        BalanceRow(
            modifier = Modifier
                .clickableNoIndication(rememberInteractionSource()) {
                    showAmountModal()
                }
                .testTag("amount_balance"),
            currency = currency,
            balance = amount,

            balanceFontSize = 40.sp,

            kind = kind,
            hiddenMode = hiddenInForm(amount, saved, currency, kind),
        )

        Spacer(Modifier.height(amountPaddingBottom))
    }
}

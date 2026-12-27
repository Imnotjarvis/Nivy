package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.TextUnit
import com.nivy.design.system.typography.numberHeadlineLarge
import com.nivy.design.system.typography.numberHeadlineMedium
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.theme.wallet.figureAndCode
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.formatAlways
import com.nivy.wallet.utils.masked

/**
 * A page's or a form's big figure: the [balance], after [balanceAmountPrefix], a sign of the caller's,
 * and with its code. In [hiddenMode], as it is while the app hides amounts of its [kind], asterisks stand for
 * the number and TalkBack reads "Hidden" rather than them; false shows the number also then, as a
 * form does with what was typed in it.
 */
@Composable
fun BalanceRow(
    currency: String,
    balance: Double,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    balanceFontSize: TextUnit? = null,
    balanceAmountPrefix: String? = null,
    kind: AmountKind = AmountKind.Mixed,
    hiddenMode: Boolean = AmountPrivacy.hides(kind),
) {
    val hidden = stringResource(R.string.amount_hidden)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            modifier = if (hiddenMode) {
                Modifier.clearAndSetSemantics { contentDescription = hidden }
            } else {
                Modifier
            },
            text = figureAndCode(balanceText(balance, currency, balanceAmountPrefix, hiddenMode, kind), currency),
            style = if (balanceFontSize == null) {
                MaterialTheme.typography.numberHeadlineMedium.copy(color = textColor)
            } else {
                MaterialTheme.typography.numberHeadlineLarge.copy(color = textColor, fontSize = balanceFontSize)
            }
        )
    }
}

// The number alone, by hiddenMode rather than by what the app hides: its sign stays either way, the
// number's own, unless its [kind] hides that, or the caller's prefix.
internal fun balanceText(
    balance: Double,
    currency: String,
    prefix: String?,
    hidden: Boolean,
    kind: AmountKind = AmountKind.Mixed,
): String {
    val number = if (hidden) balance.masked(kind, NivyCurrency.fromCode(currency)) else balance.formatAlways(currency)
    return prefix.orEmpty() + number
}

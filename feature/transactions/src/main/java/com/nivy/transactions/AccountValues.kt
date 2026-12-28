package com.nivy.transactions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.glass.glass
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.formatGainPercent

/**
 * A value entered: its day, the money invested by then and its cash, if entered; what the
 * investments were worth and the gain on the money invested. The value and its cash are another day's, so
 * they hide with any amount (AmountKind.Mixed), and the gain's percentage with them.
 */
@Composable
internal fun ValueEntryRow(
    entry: ValueEntry,
    currency: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val value = entry.value.value.value
    val gain = value - entry.invested
    Row(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .glass(MaterialTheme.colorScheme.surfaceVariant, rim = MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("account_value_entry"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = with(LocalTimeFormatter.current) {
                    entry.value.time.formatLocal(TimeFormatter.Style.DateOnly(includeWeekDay = true))
                },
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold
                )
            )
            Text(
                text = stringResource(
                    R.string.invested_amount,
                    amountAndCode(entry.invested, currency, AmountKind.Invested),
                ),
                style = MaterialTheme.typography.bodySmall.copy(color = Gray, fontWeight = FontWeight.SemiBold)
            )
            entry.value.cash?.let {
                Text(
                    text = stringResource(R.string.cash_amount, amountAndCode(it.value, currency)),
                    style = MaterialTheme.typography.bodySmall.copy(color = Gray, fontWeight = FontWeight.SemiBold)
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = amountAndCode(value, currency),
                maxLines = 1,
                style = MaterialTheme.typography.numberBodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold
                )
            )
            formatGainPercent(gain, entry.invested)?.takeUnless { AmountPrivacy.hidesHint(AmountKind.Mixed) }?.let {
                // Green for a gain, red for a loss, below zero, also in minimal colors.
                val panel = MaterialTheme.colorScheme.surfaceVariant
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (gain < 0) expenseRed(panel) else incomeGreen(panel),
                        fontWeight = FontWeight.ExtraBold
                    )
                )
            }
        }
    }
}

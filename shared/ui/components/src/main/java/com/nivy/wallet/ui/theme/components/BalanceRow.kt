package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.nivy.design.system.typography.numberHeadlineLarge
import com.nivy.design.system.typography.numberHeadlineMedium
import com.nivy.wallet.ui.theme.wallet.figureAndCode
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.formatAmount

@Composable
fun BalanceRowMedium(
    currency: String,
    balance: Double,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    balanceAmountPrefix: String? = null,
    shortenBigNumbers: Boolean = false,
    hiddenMode: Boolean = false,
) {
    BalanceRow(
        modifier = modifier,

        textColor = textColor,
        currency = currency,
        balance = balance,
        hiddenMode = hiddenMode,
        balanceFontSize = 26.sp,

        balanceAmountPrefix = balanceAmountPrefix,
        shortenBigNumbers = shortenBigNumbers
    )
}

@Composable
fun BalanceRowMini(
    currency: String,
    balance: Double,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    balanceAmountPrefix: String? = null,
    shortenBigNumbers: Boolean = false,
    hiddenMode: Boolean = false,
) {
    BalanceRow(
        modifier = modifier,

        textColor = textColor,
        currency = currency,
        balance = balance,
        hiddenMode = hiddenMode,
        balanceFontSize = 22.sp,

        balanceAmountPrefix = balanceAmountPrefix,
        shortenBigNumbers = shortenBigNumbers
    )
}

@Composable
fun BalanceRow(
    currency: String,
    balance: Double,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    hiddenMode: Boolean = false,
    balanceFontSize: TextUnit? = null,
    balanceAmountPrefix: String? = null,
    shortenBigNumbers: Boolean = false,
) {
    val integerPartFormatted = formatAmount(balance, currency, shorten = shortenBigNumbers)

    val balanceText = when {
        hiddenMode -> HiddenAmount
        balanceAmountPrefix != null -> "$balanceAmountPrefix$integerPartFormatted"
        else -> integerPartFormatted
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = figureAndCode(balanceText, currency),
            style = if (balanceFontSize == null) {
                MaterialTheme.typography.numberHeadlineMedium.copy(color = textColor)
            } else {
                MaterialTheme.typography.numberHeadlineLarge.copy(color = textColor, fontSize = balanceFontSize)
            }
        )
    }
}

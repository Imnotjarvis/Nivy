package com.nivy.wallet.ui.theme.wallet

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.design.system.typography.numberTitleLarge
import com.nivy.wallet.utils.format

/**
 * A figure with its code after it, a space between them: the [number] bold and the [code] in regular
 * weight, so the number leads. Where the two don't fit on a line, the code goes on the next, whole.
 */
fun figureAndCode(number: String, code: String): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(number) }
    withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append(" $code") }
}

@Composable
fun AmountCurrencyB2Row(
    amount: Double,
    currency: String,
    modifier: Modifier = Modifier,
    amountFontWeight: FontWeight = FontWeight.ExtraBold,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = amount.format(currency),
            style = MaterialTheme.typography.numberBodyLarge.copy(
                color = textColor,
                fontWeight = amountFontWeight
            )
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = currency,
            style = MaterialTheme.typography.numberBodyLarge.copy(
                color = textColor,
                fontWeight = FontWeight.Normal
            )
        )
    }
}

@Composable
fun AmountCurrencyB1Row(
    amount: Double,
    currency: String,
    modifier: Modifier = Modifier,
    amountFontWeight: FontWeight = FontWeight.Bold,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AmountCurrencyB1(
            amount = amount,
            currency = currency,
            amountFontWeight = amountFontWeight,
            textColor = textColor
        )
    }
}

@Composable
fun AmountCurrencyB1(
    amount: Double,
    currency: String,
    modifier: Modifier = Modifier,
    amountFontWeight: FontWeight = FontWeight.Bold,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Text(
        modifier = modifier.testTag("amount_currency_b1"),
        text = amount.format(currency),
        style = MaterialTheme.typography.numberTitleLarge.copy(
            color = textColor,
            fontWeight = amountFontWeight
        )
    )
    Spacer(modifier = Modifier.width(4.dp))
    Text(
        text = currency,
        style = MaterialTheme.typography.numberTitleLarge.copy(
            color = textColor,
            fontWeight = FontWeight.Normal
        )
    )
}

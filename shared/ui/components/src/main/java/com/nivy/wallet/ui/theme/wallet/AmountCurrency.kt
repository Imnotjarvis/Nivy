package com.nivy.wallet.ui.theme.wallet

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * A figure with its code after it, a space between them: the [number] bold and the [code] in regular
 * weight, so the number leads. Where the two don't fit on a line, the code goes on the next, whole.
 */
fun figureAndCode(number: String, code: String): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(number) }
    withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append(" $code") }
}

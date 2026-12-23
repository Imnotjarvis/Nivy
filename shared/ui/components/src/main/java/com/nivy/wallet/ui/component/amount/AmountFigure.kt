package com.nivy.wallet.ui.component.amount

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.design.system.typography.numberHeadlineLarge
import com.nivy.design.utils.thenIf
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.wallet.figureAndCode
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.formatInt

/**
 * The amount being typed, big: its number and [unit]'s code or, of a sum, the sum alone, with what it
 * comes to and the code on a line under it. While it's [typing] a caret stands after the number, in the
 * space before the code, so nothing moves for it.
 *
 * It's never cut or made smaller: the code, or the rest of a long sum, goes on the next line. TalkBack
 * reads it as one thing, and again as it changes.
 */
@Composable
fun AmountFigure(
    typed: TypedAmount,
    unit: String,
    modifier: Modifier = Modifier,
    typing: Boolean = true,
    // Asterisks stand for the number, which is read as hidden.
    hidden: Boolean = false,
    textAlign: TextAlign = TextAlign.Center,
    // An amount that can be left empty, as a quick add's: shown in grey while nothing's typed.
    emptyAmount: String? = null,
    // Keeps the line under it without a sum too, so that nothing moves as one is typed.
    keepsSumLine: Boolean = false,
) {
    Column(modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        if (emptyAmount != null && typed.isEmpty) {
            Figure(AnnotatedString(emptyAmount), emptyAmount, caretAt = 0.takeIf { typing }, textAlign, Gray)
        } else {
            // With nothing typed it's 0, as the phone writes it.
            val number = if (hidden) HiddenAmount else typed.withBreaks().ifEmpty { formatInt(0) }
            val inOne = !typed.isSum && unit.isNotEmpty()
            Figure(
                text = if (inOne) figureAndCode(number, unit) else AnnotatedString(number),
                read = when {
                    hidden -> stringResource(R.string.amount_hidden)
                    inOne -> "$number $unit"
                    else -> typed.text.ifEmpty { number }
                },
                caretAt = number.length.takeIf { typing },
                textAlign = textAlign,
            )
        }
        if (typed.isSum || keepsSumLine) SumLine(typed, unit, textAlign)
    }
}

// [caretAt] is the letter of the text the caret stands before, or the number's end.
@Composable
private fun Figure(
    text: AnnotatedString,
    read: String,
    caretAt: Int?,
    textAlign: TextAlign,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val caret = Nivy
    Text(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { this.text = AnnotatedString(read) }
            .drawBehind { if (caretAt != null) layout?.let { drawCaret(it, caretAt, caret) } },
        text = text,
        style = MaterialTheme.typography.numberHeadlineLarge.copy(color = color, textAlign = textAlign),
        onTextLayout = { layout = it },
    )
}

// 3 dp from the digit before it, or from the word after it, and as tall as the text is big, its middle at
// the digits' own: the line's can be lower, as another font draws the digits JetBrains Mono doesn't have.
private fun DrawScope.drawCaret(layout: TextLayoutResult, at: Int, color: Color) {
    val x = layout.getHorizontalPosition(at, usePrimaryDirection = true)
    val baseline = layout.getLineBaseline(layout.getLineForOffset(at))
    val width = 3.dp.toPx()
    val height = layout.layoutInput.style.fontSize.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(
            x = if (at == 0) x - width * 2 else x + width,
            y = baseline - (height * DigitHeight + height) / 2,
        ),
        size = Size(width, height),
        cornerRadius = CornerRadius(width / 2),
    )
}

@Composable
private fun SumLine(typed: TypedAmount, unit: String, textAlign: TextAlign) {
    val comesTo = typed.comesTo
    val surface = MaterialTheme.colorScheme.surface
    Text(
        // Blank while there's nothing to say, it keeps its room and isn't read.
        modifier = Modifier.fillMaxWidth().thenIf(comesTo == null) { clearAndSetSemantics {} },
        text = if (comesTo == null) "" else "= $comesTo $unit".trimEnd(),
        style = MaterialTheme.typography.numberBodyLarge.copy(
            color = if (typed.isRefused) expenseRed(surface) else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            textAlign = textAlign,
        ),
    )
}

/**
 * What's typed, as it's drawn: a line can end after each sign, where the phone sees one long number,
 * and the signs keep to the order they're typed in, where Arabic's digits would turn it round.
 */
private fun TypedAmount.withBreaks(): String =
    parts.joinToString("") { it.number + LeftToRight + it.sign.symbol + LeftToRight + LineCanEnd } + number

// JetBrains Mono's digits, of the text's size.
private const val DigitHeight = 0.73f

private const val LeftToRight = '\u200E'
private const val LineCanEnd = '\u200B'

package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.typography.numberTitleLarge
import com.nivy.wallet.ui.theme.wallet.figureAndCode
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format

/**
 * Two amounts side by side, with a line between them: a month's income and expenses, or what an
 * investment cost and what it made. Each is under its label, or under its glyph ([startIcon],
 * [endIcon]) where the period the labels name is said once above a list of these rows: in the
 * label's place, so that a row is as wide as its amounts either way. TalkBack still says the
 * label before the amount. Each hides by its kind, [startKind] and [endKind].
 */
@Composable
fun TwoAmountsRow(
    startLabel: String,
    startAmount: Double,
    endLabel: String,
    endAmount: Double,
    currency: String,
    modifier: Modifier = Modifier,
    startColor: Color = MaterialTheme.colorScheme.onSurface,
    endColor: Color = MaterialTheme.colorScheme.onSurface,
    @DrawableRes startIcon: Int? = null,
    @DrawableRes endIcon: Int? = null,
    startKind: AmountKind = AmountKind.Mixed,
    endKind: AmountKind = AmountKind.Mixed,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.weight(1f))

        LabeledAmount(
            label = startLabel,
            icon = startIcon,
            amount = startAmount,
            currency = currency,
            amountColor = startColor,
            kind = startKind,
        )

        Spacer(Modifier.weight(1f))

        VerticalDivider(
            modifier = Modifier
                // As tall as the amounts with their labels, or their glyphs, over them.
                .height(LabeledHeight)
                .clip(PillShape),
            thickness = 2.dp,
            color = MaterialTheme.colorScheme.surfaceVariant
        )

        Spacer(Modifier.weight(1f))

        LabeledAmount(
            label = endLabel,
            icon = endIcon,
            amount = endAmount,
            currency = currency,
            amountColor = endColor,
            kind = endKind,
        )

        Spacer(Modifier.weight(1f))
    }
}

// An amount under its label, or under its glyph, grey as on Home's income and expenses cards,
// TalkBack then saying the label first: "Income this month, 3,045.00 USD".
@Composable
private fun LabeledAmount(
    label: String,
    @DrawableRes icon: Int?,
    amount: Double,
    currency: String,
    amountColor: Color,
    kind: AmountKind,
) {
    Column(
        modifier = if (icon != null) {
            val said = "$label, ${amountAndCode(amount, currency, kind)}"
            Modifier.clearAndSetSemantics { contentDescription = said }
        } else {
            Modifier
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (icon != null) {
            // The glyph at Home's size in the label's line, a little taller than the line.
            NivyIcon(
                modifier = Modifier.size(GlyphLine),
                icon = icon,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Normal
                )
            )
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = figureAndCode(amount.format(currency, kind), currency),
            style = MaterialTheme.typography.numberTitleLarge.copy(color = amountColor),
            textAlign = TextAlign.Center,
        )
    }
}

// The line between the amounts, and a glyph's line, as tall as a label's.
private val LabeledHeight = 48.dp
private val GlyphLine = 16.dp

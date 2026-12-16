package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.PillShape
import com.nivy.wallet.ui.theme.wallet.AmountCurrencyB1
import com.nivy.wallet.utils.amountAndCode

/**
 * Two amounts side by side, with a line between them: a month's income and expenses, or what an
 * investment cost and what it made. Each is under its label, or under its glyph ([startIcon],
 * [endIcon]) where the period the labels name is said once above a list of these rows: in the
 * label's place, so that a row is as wide as its amounts either way. TalkBack still says the
 * label before the amount.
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
) {
    Column(
        modifier = if (icon != null) {
            val said = "$label, ${amountAndCode(amount, currency)}"
            Modifier.clearAndSetSemantics { contentDescription = said }
        } else {
            Modifier
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (icon != null) {
            // The glyph at Home's size in the label's line: it's drawn in the middle half of its
            // box, so the box's empty edge spills out of the line unseen.
            Box(modifier = Modifier.size(GlyphLine), contentAlignment = Alignment.Center) {
                NivyIcon(
                    modifier = Modifier.requiredSize(GlyphBox),
                    icon = icon,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            AmountCurrencyB1(
                textColor = amountColor,
                amount = amount,
                currency = currency
            )
        }
    }
}

// The line between the amounts; a glyph's line, as tall as a label's; and the box it's drawn in.
private val LabeledHeight = 48.dp
private val GlyphLine = 16.dp
private val GlyphBox = 32.dp

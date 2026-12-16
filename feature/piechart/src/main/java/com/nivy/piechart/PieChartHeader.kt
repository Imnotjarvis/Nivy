package com.nivy.piechart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.typography.numberHeadlineLarge
import com.nivy.wallet.ui.theme.components.BalanceRowMini
import com.nivy.wallet.ui.theme.components.CloseButton
import com.nivy.wallet.utils.shortenAmount

/**
 * The pie chart's header, which stays as the page scrolls: the × 24 dp from the start, and, as the big
 * total scrolls away ([percentExpanded] going from 1 to 0), the total it folds into, after a grey
 * [label] that says what it is: "Expenses 1.23m EUR".
 */
@Composable
internal fun Header(
    percentExpanded: Float,
    label: String,
    currency: String,
    amount: Double,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Solid, in the page's own color: not a lighter shade over it.
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            // Like Home's header: room below the row too, so scrolled content stays clear of it.
            .padding(top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        CloseButton {
            onClose()
        }

        Spacer(Modifier.width(12.dp))

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (percentExpanded < 1f) {
                Row(Modifier.alpha(1f - percentExpanded)) {
                    // The label whole, as wide as it takes: the amount gets the room left.
                    Text(
                        text = label,
                        modifier = Modifier.alignByBaseline(),
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.bodyLarge.copy(color = Gray, fontWeight = FontWeight.Normal),
                    )
                    Spacer(Modifier.width(8.dp))
                    FittingBalanceMini(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .alignByBaseline(),
                        currency = currency,
                        amount = amount,
                    )
                }
            }
        }

        Spacer(Modifier.width(24.dp))
    }
}

// The amount in full when it fits the width it's given, otherwise shortened (2.69k EUR), and
// smaller still if even that is too wide. The number comes first, as in every amount: where even
// the smallest size doesn't fit, the line keeps its first word, and that has to be the number.
@Composable
private fun FittingBalanceMini(
    currency: String,
    amount: Double,
    modifier: Modifier = Modifier,
) {
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity)
        val full = subcompose("full") {
            BalanceRowMini(currency = currency, balance = amount)
        }.map { it.measure(loose) }
        val placeables = if (full.maxOf { it.width } <= constraints.maxWidth) {
            full
        } else {
            subcompose("short") {
                Text(
                    text = "${shortenAmount(amount)} $currency",
                    style = MaterialTheme.typography.numberHeadlineLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 22.sp),
                )
            }.map { it.measure(constraints.copy(minWidth = 0)) }
        }
        val width = placeables.maxOf { it.width }.coerceAtMost(constraints.maxWidth)
        val height = placeables.maxOf { it.height }
        // Its text's baseline, so the label before it lines up with it.
        val first = placeables.first()
        val baseline = first[FirstBaseline].takeIf { it != AlignmentLine.Unspecified }
        val lines = baseline?.let { mapOf<AlignmentLine, Int>(FirstBaseline to it + (height - first.height) / 2) }
            .orEmpty()
        layout(width, height, lines) {
            placeables.forEach { it.place(0, (height - it.height) / 2) }
        }
    }
}

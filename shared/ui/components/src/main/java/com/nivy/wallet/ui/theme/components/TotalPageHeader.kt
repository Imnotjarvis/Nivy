package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.ChangingContent
import com.nivy.design.system.motion.InPlace
import com.nivy.design.system.typography.numberHeadlineLarge
import com.nivy.wallet.ui.theme.wallet.figureAndCode
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.shortenAmount

/**
 * The header of a page led by a total, which stays as the page scrolls: its [title], and, once the big
 * total has scrolled away ([folded]), that total in its place, after a grey [label] that says what it
 * is: "Expenses 1.23m EUR", hidden by its [kind]. It changes with the page's, as [change] does. [end] is the
 * page's own round buttons.
 */
@Composable
fun TotalPageHeader(
    title: String,
    folded: Boolean,
    label: String,
    currency: String,
    amount: Double,
    change: ChangingContent<*>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    kind: AmountKind = AmountKind.Mixed,
    end: @Composable RowScope.() -> Unit = {},
) {
    PageHeader(
        modifier = modifier
            // Solid, in the page's own color: not a lighter shade over it.
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            // Room below the row too, so scrolled content stays clear of it.
            .padding(bottom = 16.dp),
        title = title,
        onBack = onBack,
        folded = folded,
        foldedTitle = {
            InPlace(change) {
                Row {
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
                        kind = kind,
                    )
                }
            }
        },
        end = end,
    )
}

// The amount in full when it fits the width it's given, otherwise shortened (2.69k EUR), and
// smaller still if even that is too wide. The number comes first, as in every amount: where even
// the smallest size doesn't fit, the line keeps its first word, and that has to be the number.
@Composable
private fun FittingBalanceMini(
    currency: String,
    amount: Double,
    kind: AmountKind,
    modifier: Modifier = Modifier,
) {
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity)
        val full = subcompose("full") {
            BalanceRow(currency = currency, balance = amount, balanceFontSize = 22.sp, kind = kind)
        }.map { it.measure(loose) }
        val placeables = if (full.maxOf { it.width } <= constraints.maxWidth) {
            full
        } else {
            subcompose("short") {
                Text(
                    text = figureAndCode(shortenAmount(amount, kind), currency),
                    style = MaterialTheme.typography.numberHeadlineLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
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

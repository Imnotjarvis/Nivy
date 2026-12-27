package com.nivy.wallet.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.motion.appearTween
import com.nivy.ui.R
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format

/**
 * A budget's bar, as tall and as round as [ProgressBar]: what was [spent] of its [limit]. Within the
 * limit, the accent fills as much of a track, which stands for the limit, as was spent. Over it, the
 * bar stands for what was spent, all red, with a gap where the limit falls, as a range's bars draw a
 * part over what it had; the gap keeps its own width or more from the bar's ends, however little or
 * much over it is. The bar runs from the start edge, the right one right to left. The track and the
 * gap take the colors of what the bar sits on: in a panel, the track is the page's and the gap the
 * panel's; [onPage], the track is the panels' and the gap the page's. What's spent changing, the bar
 * glides to it, drawn at it the first time; over or not changes at once.
 */
@Composable
fun BudgetBar(spent: Double, limit: Double, modifier: Modifier = Modifier, onPage: Boolean = false) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    // In a panel, the track is the page's color as ProgressBar's is; on the page, the panels'.
    val track = if (onPage) panel else MaterialTheme.colorScheme.surface
    val behind = if (onPage) MaterialTheme.colorScheme.background else panel
    val red = expenseRed(behind)
    val accent = Nivy
    val shape = budgetBarShape(spent, limit)
    // Read while drawing: the glide doesn't recompose the bar.
    val shown by animateFloatAsState(shape.share.toFloat(), appearTween(), label = "budget")
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(12.dp)
    ) {
        val radius = CornerRadius(size.height / 2)
        // Drawn from the left, and mirrored right to left, so it fills from the start edge.
        scale(scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, scaleY = 1f) {
            if (shape.over) {
                drawRoundRect(red, size = size, cornerRadius = radius)
                val gap = OverGap.toPx()
                val middle = (shown * size.width).coerceIn(gap * GapRoom, size.width - gap * GapRoom)
                drawRect(behind, topLeft = Offset(middle - gap / 2, 0f), size = Size(gap, size.height))
            } else {
                drawRoundRect(track, size = size, cornerRadius = radius)
                drawRoundRect(accent, size = Size(shown * size.width, size.height), cornerRadius = radius)
            }
        }
    }
}

/**
 * What a budget's bar draws: whether it's [over] its limit, and a [share] of the bar's length, from 0
 * to 1. Within the limit, that's how much of the track the accent fills; over it, where on the bar,
 * which then stands for what was spent, the limit falls.
 */
internal data class BudgetBarShape(val over: Boolean, val share: Double)

/**
 * The shape of a budget's bar for what was [spent] of its [limit]. Anything spent is over a limit of
 * nothing, which falls at the bar's start; less than nothing spent, as refunds can leave, fills none
 * of the track.
 */
internal fun budgetBarShape(spent: Double, limit: Double): BudgetBarShape {
    val over = spent > 0 && spent > limit
    val share = when {
        over -> limit / spent
        limit <= 0 -> 0.0
        else -> spent / limit
    }
    return BudgetBarShape(over = over, share = share.coerceIn(0.0, 1.0))
}

/**
 * A budget in a panel, as Balance's month and the Budgets tab list them: its [name], whole, and its
 * [limit], 8 dp over its [BudgetBar] of what was [spent], and 8 dp under the bar its [BudgetLine]:
 * what was spent, in grey, and what's left or how much it's over. A budget's amounts are spending, unless
 * another [kind] is given, as in an answer, which hides all of its amounts together.
 */
@Composable
fun BudgetRow(
    name: String,
    spent: Double,
    limit: Double,
    currency: String,
    modifier: Modifier = Modifier,
    kind: AmountKind = AmountKind.Spending,
) {
    Column(modifier) {
        InfoRow(title = name, value = amountAndCode(limit, currency, kind), wrapsTitle = true)
        Spacer(Modifier.height(8.dp))
        BudgetBar(spent = spent, limit = limit)
        Spacer(Modifier.height(8.dp))
        BudgetLine(
            start = stringResource(R.string.month_spent_amount, spent.format(currency, kind), currency),
            spent = spent,
            limit = limit,
            currency = currency,
            background = MaterialTheme.colorScheme.surfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp),
            kind = kind,
        )
    }
}

/**
 * The line under a budget's bar, in [style]: [start] in grey at its start, and at its end what's left
 * of the [limit] after what was [spent], in the text's color, or how much it's over, in red as it
 * reads on [background], hidden by its [kind]. Where the two don't fit side by side 8 dp apart, the end
 * one goes under the other, still at the end, so neither is cut.
 */
@Composable
fun BudgetLine(
    start: String,
    spent: Double,
    limit: Double,
    currency: String,
    background: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    kind: AmountKind = AmountKind.Spending,
) {
    val over = budgetBarShape(spent, limit).over
    val end = if (over) {
        stringResource(R.string.month_budget_over, (spent - limit).format(currency, kind), currency)
    } else {
        stringResource(R.string.month_left_amount, (limit - spent).format(currency, kind), currency)
    }
    val endColor = if (over) expenseRed(background) else MaterialTheme.colorScheme.onSurface
    EndsLine(
        modifier = modifier,
        start = { Text(text = start, style = style.copy(color = Gray)) },
        end = { Text(text = end, style = style.copy(color = endColor)) },
    )
}

/**
 * A line with [start] at its start and [end] at its end, each one element, 8 dp apart at least.
 * Where the two don't fit side by side, the end one goes under the other, [linesApart], still at
 * the end, so neither is cut: as a budget's line under its bar.
 */
@Composable
fun EndsLine(
    start: @Composable () -> Unit,
    end: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    linesApart: Dp = 0.dp,
) {
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            start()
            end()
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val (first, second) = measurables.map { it.measure(loose) }
        val sideBySide = first.width + LineGap.roundToPx() + second.width <= constraints.maxWidth
        val under = first.height + linesApart.roundToPx()
        val height = if (sideBySide) maxOf(first.height, second.height) else under + second.height
        // Placed from the left, and mirrored right to left, so each keeps its edge.
        layout(constraints.maxWidth, height) {
            first.placeRelative(0, 0)
            second.placeRelative(constraints.maxWidth - second.width, if (sideBySide) 0 else under)
        }
    }
}

// The gap where a budget's limit falls on its bar, and how far, in gaps, its middle keeps from the ends.
private val OverGap = 2.dp
private const val GapRoom = 1.5f

// The least room between the two ends of a budget's line.
private val LineGap = 8.dp

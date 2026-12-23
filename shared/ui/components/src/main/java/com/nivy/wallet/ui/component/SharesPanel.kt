package com.nivy.wallet.ui.component

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.asMark
import com.nivy.design.system.colors.toComposeColor
import com.nivy.design.system.shapes.nestedShape
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.showsAsZero
import kotlinx.collections.immutable.ImmutableList

/** A part of a total, a category or an account: its [name], the [color] of its bar, and its [amount]. */
@Immutable
data class SharePart(val name: String, val color: Color, val amount: Double)

/**
 * A category's color as its bar draws it: in minimal colors its grey as a mark, and grey for
 * Unspecified, the transactions without one.
 */
fun categoryMark(category: Category?): Color = category?.color?.value?.toComposeColor()?.asMark() ?: Gray

/** An account's color as its bar draws it, its grey as a mark in minimal colors. */
fun accountMark(account: Account): Color = account.color.value.toComposeColor().asMark()

/**
 * What a total splits into, most first: for each of the [parts] its name, its amount and its share of
 * the [total], over a bar in its color, the largest one's the longest. A tap on a part opens it,
 * [onOpen] told which it is. Under them, the panel's finding, the part that took [most], a string with
 * its name and its share, unless it's the only one or another took as much; and the [note], in grey.
 */
@Composable
fun SharesPanel(
    title: String,
    legend: String,
    parts: ImmutableList<SharePart>,
    total: Double,
    currency: String,
    @StringRes most: Int,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
) {
    val tenths = remember(parts, total) { shareTenths(parts.map { it.amount }, total) }
    ChartPanel(title = title, legend = { LegendText(legend) }, modifier = modifier) {
        val sharesWidth = sharesWidth(tenths)
        val largest = parts.maxOfOrNull { it.amount } ?: 0.0
        Column(Modifier.outset(PartRoom)) {
            parts.forEachIndexed { index, part ->
                Part(
                    part = part,
                    share = percentTenths(tenths[index]),
                    sharesWidth = sharesWidth,
                    length = if (largest > 0) part.amount / largest else 0.0,
                    currency = currency,
                ) { onOpen(index) }
            }
        }
        val top = largestAlone(parts.map { it.amount }, currency)
        if (top != null) {
            Spacer(Modifier.height(20.dp))
            PanelNote(stringResource(most, parts[top].name, percentTenths(tenths[top])))
        }
        if (note != null) {
            Spacer(Modifier.height(if (top != null) 4.dp else 20.dp))
            ContextNote(note)
        }
    }
}

/**
 * The [amounts]' shares of [total] as their rows write them: tenths of a percent, rounded together
 * so they come to 100.0% where the amounts make the total. Nothing in total, nothing to share.
 */
fun shareTenths(amounts: List<Double>, total: Double): List<Int> =
    if (total != 0.0) tenthsOfWhole(amounts.map { it / total }) else amounts.map { 0 }

/**
 * Which of the [amounts], in [currency], is the largest: none when it's the only one, or when another is
 * as large, to the cent.
 */
internal fun largestAlone(amounts: List<Double>, currency: String): Int? {
    val largest = amounts.maxOrNull() ?: return null
    val shownIn = NivyCurrency.fromCode(currency)
    return amounts.indexOf(largest).takeIf {
        amounts.size > 1 && amounts.count { (largest - it).showsAsZero(shownIn) } == 1
    }
}

// A part: its line over its bar. All of it answers a tap, and half of the room to the next part too,
// so that it's 48 dp tall or more, however small the text.
@Composable
private fun Part(
    part: SharePart,
    share: String,
    sharesWidth: Dp,
    length: Double,
    currency: String,
    onClick: () -> Unit,
) {
    val track = MaterialTheme.colorScheme.surface
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(nestedShape(PartInset))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = PartRoom),
    ) {
        NameAndFigures(
            name = {
                Text(
                    text = part.name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            },
            amount = {
                Text(
                    text = amountAndCode(part.amount, currency),
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                )
            },
            share = {
                Text(
                    modifier = Modifier.width(sharesWidth),
                    text = share,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.End,
                    style = shareStyle(),
                )
            },
        )
        Spacer(Modifier.height(8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
        ) {
            val radius = CornerRadius(size.height / 2)
            // Drawn from the left, and mirrored right to left, so it fills from the start edge.
            scale(scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, scaleY = 1f) {
                drawRoundRect(track, size = size, cornerRadius = radius)
                // Round at both ends however small the part is, so a sliver of it still shows.
                val width = (length.coerceIn(0.0, 1.0).toFloat() * size.width).coerceAtLeast(size.height)
                drawRoundRect(part.color, size = Size(width, size.height), cornerRadius = radius)
            }
        }
    }
}

/**
 * A name with its figures at the end, an amount and its share, none ever cut: the name goes on onto more
 * lines to leave them their room. In large text on a narrow phone, where one of its words is too wide for
 * that, the figures go under it, and where they're too wide for a line, the share goes under the amount.
 */
@Composable
private fun NameAndFigures(
    name: @Composable () -> Unit,
    amount: @Composable () -> Unit,
    share: @Composable () -> Unit,
) {
    Layout(contents = listOf(name, amount, share)) { (names, amounts, shares), constraints ->
        val width = constraints.maxWidth
        val sum = amounts.single().measure(Constraints(maxWidth = width))
        val part = shares.single().measure(Constraints(maxWidth = width))
        val oneLine = sum.width + part.width <= width
        val figuresWidth = if (oneLine) sum.width + part.width else maxOf(sum.width, part.width)
        val figuresHeight = if (oneLine) maxOf(sum.height, part.height) else sum.height + part.height
        val room = width - figuresWidth - 8.dp.roundToPx()
        val beside = names.single().minIntrinsicWidth(Constraints.Infinity) <= room
        val start = names.single().measure(Constraints(maxWidth = if (beside) room else width))
        val top = if (beside) 0 else start.height
        layout(width, maxOf(start.height, top + figuresHeight)) {
            start.placeRelative(0, 0)
            sum.placeRelative(width - sum.width - if (oneLine) part.width else 0, top)
            part.placeRelative(width - part.width, if (oneLine) top else top + sum.height)
        }
    }
}

// The shares' column: as wide as the widest of them and 8 dp more, 60 dp at least, so that the amounts
// before it end level, and large text never cuts a share.
@Composable
private fun sharesWidth(tenths: List<Int>): Dp {
    val measurer = rememberTextMeasurer()
    val style = shareStyle()
    val widest = tenths.maxOfOrNull { measurer.measure(percentTenths(it), style).size.width } ?: 0
    return maxOf(with(LocalDensity.current) { widest.toDp() } + ShareGap, ShareWidth)
}

@Composable
private fun shareStyle() = MaterialTheme.typography.bodyMedium.copy(color = Gray, fontWeight = FontWeight.Bold)

// As tall as what it holds less [by] at each end: the parts' own room, which only answers a tap there,
// doesn't add to the panel's.
private fun Modifier.outset(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val out = by.roundToPx()
    layout(placeable.width, (placeable.height - out * 2).coerceAtLeast(0)) { placeable.place(0, -out) }
}

// Half the 16 dp between two parts, which each of them answers a tap across.
private val PartRoom = 8.dp

// How far a part keeps from the panel's edge.
private val PartInset = 16.dp

private val ShareWidth = 60.dp
private val ShareGap = 8.dp

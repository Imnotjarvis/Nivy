package com.nivy.wallet.ui.component

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateBounds
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.partGreys
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.components.choiceColor
import com.nivy.wallet.ui.theme.components.chosenShare
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.showsAsZero
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.util.UUID

/**
 * A part of a total, a category or an account: its [id], null for what has no category, its [name], the
 * [color] of its slice, and its [amount].
 */
@Immutable
data class SharePart(val id: UUID?, val name: String, val color: Color, val amount: Double)

/** The part picked, by its [id]: it stays picked as the amounts change, and is let go of with its part. */
@Immutable
data class PickedPart(val id: UUID?)

/**
 * What a total splits into, most first: a donut with a slice for each of the [parts], over their rows,
 * each with its name, its amount and its share of the [total]. A tap on a slice picks its part, [onPick]
 * told which it is, or none for the picked one again and off the slices; the part [picked], if it's among
 * them, comes first, filled with the accent, its row gliding there as the others make room, and "Show
 * all" lets go of it. A tap on a row opens its part, [onOpen] told
 * which. Under them, the panel's finding, the part that took [most], a string with its name and its
 * share, unless it's the only one or another took as much; and the [note], in grey. The amounts are of
 * one [kind] and hide by it; their shares, each of that kind's total, tell none and stay.
 *
 * In minimal colors the parts take their greys by their place ([partGreys]), not each its own, two of
 * which can be alike: from the largest, which stands most off the panel, on to the smallest.
 */
@Composable
fun SharesPanel(
    title: String,
    legend: String,
    parts: ImmutableList<SharePart>,
    total: Double,
    currency: String,
    @StringRes most: Int,
    picked: PickedPart?,
    onPick: (PickedPart?) -> Unit,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    kind: AmountKind = AmountKind.Mixed,
) {
    val first = picked?.let { parts.indexOfFirst { part -> part.id == it.id } }?.takeIf { it >= 0 }
    val tenths = remember(parts, total) { shareTenths(parts.map { it.amount }, total) }
    val colors = if (ColorMode.minimal) partGreys(parts.size) else parts.map { it.color }
    ChartPanel(title = title, legend = { LegendText(legend) }, modifier = modifier) {
        PieChart(
            slices = parts.mapIndexed { index, part -> PieSlice(colors[index], part.amount) }.toImmutableList(),
            picked = first,
            onTap = { tapped -> onPick(tapped?.takeIf { it != first }?.let { PickedPart(parts[it].id) }) },
        )
        Spacer(Modifier.height(8.dp))
        // Both in it, so that a row glides to where "Show all" leaves it room, not after it.
        LookaheadScope {
            Column {
                AnimatedVisibility(visible = first != null, enter = openInPlace(), exit = closeInPlace()) {
                    ShowAll { onPick(null) }
                }
                Column(Modifier.shorterBy(RowRoom)) {
                    (listOfNotNull(first) + (parts.indices - setOfNotNull(first))).forEach { index ->
                        key(parts[index].id) {
                            PartRow(
                                part = parts[index],
                                color = colors[index],
                                share = percentTenths(tenths[index]),
                                picked = index == first,
                                currency = currency,
                                kind = kind,
                                modifier = Modifier
                                    // Over the rows it passes.
                                    .zIndex(if (index == first) 1f else 0f)
                                    .animateBounds(this@LookaheadScope, boundsTransform = { _, _ -> appearTween() }),
                            ) { onOpen(index) }
                        }
                    }
                }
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
internal fun shareTenths(amounts: List<Double>, total: Double): List<Int> =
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

// Lets go of the part picked: a 40 dp pill in the page's color, centered in a row 48 dp high, which keeps
// what's over and under it off its taps.
@Composable
private fun ShowAll(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .height(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        NivyOutlinedButton(
            text = stringResource(R.string.piechart_show_all),
            iconStart = null,
            solidBackground = true,
            minHeight = 40.dp,
            borderColor = MaterialTheme.colorScheme.surface,
            padding = 8.dp,
            onClick = onClick,
        )
    }
}

// A part's row, 48 dp tall or more, all of which answers a tap: a dot in its slice's [color], its name,
// its amount and its share. Picked, it's filled with the accent, a tick in the dot's place.
@Composable
private fun PartRow(
    part: SharePart,
    color: Color,
    share: String,
    picked: Boolean,
    currency: String,
    kind: AmountKind,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val filled = chosenShare(picked)
    val text = choiceColor(filled)
    // Solid on its way, over the rows it passes.
    val fill = if (filled > 0f) lerp(MaterialTheme.colorScheme.surfaceVariant, Nivy, filled) else Color.Transparent
    Box(
        modifier = modifier
            .clip(shape)
            .background(fill, shape)
            .semantics { if (picked) selected = true }
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = RowRoom),
        contentAlignment = Alignment.CenterStart,
    ) {
        InfoRow(
            title = part.name,
            value = amountAndCode(part.amount, currency, kind),
            dot = color,
            ticked = filled,
            titleColor = text,
            valueColor = text,
            trailing = share,
            trailingColor = choiceColor(filled, off = Gray),
            wrapsTitle = true,
        )
    }
}

// As tall as what it holds less [by] at its foot: the last row's own room, which only answers a tap
// there, doesn't add to the panel's.
private fun Modifier.shorterBy(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, (placeable.height - by.roundToPx()).coerceAtLeast(0)) { placeable.place(0, 0) }
}

// What a row keeps over and under its text, at least.
private val RowRoom = 12.dp

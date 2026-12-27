package com.nivy.budgets.buckets

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.motion.appearTween
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.ui.component.lightFilled
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountAndCode

/**
 * The salary as the sheet's draft splits it, in one bar ([BucketsBar]), with a mark where the saved
 * set aside ends. Under it, what the spending money left comes to a day and for how many days, or
 * on the month's last day what's left today; while the draft changes it, a grey line under it says
 * what it was, after a small mark like the bar's, as the mark shows where the saved split was. Once
 * more is spent than the spending money leaves, how far below zero it goes instead, in red. The
 * text wraps rather than leave the sheet. Without [showsBar], only the text.
 */
@Composable
internal fun SplitBar(figures: SplitBarFigures, currency: String, showsBar: Boolean = true) {
    // The sheet's own color, between the parts and around the mark.
    val sheet = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface
    val red = expenseRed(sheet)

    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
        if (showsBar) {
            BucketsBar(
                bar = BarParts(figures.parts, figures.whole, figures.salaryEnd),
                background = sheet,
                modifier = Modifier.testTag("buckets_draft_bar"),
                mark = figures.savedEnd,
            )
        }
        val textTop = if (showsBar) 8.dp else 0.dp
        val aDay = figures.aDay
        val leftToday = figures.leftToday
        val belowZero = figures.belowZero
        if (belowZero != null) {
            Spacer(Modifier.height(textTop))
            Text(
                text = stringResource(
                    if (figures.edited) R.string.buckets_would_go_below else R.string.buckets_is_below,
                    amountAndCode(belowZero, currency, AmountKind.Flow),
                ),
                style = MaterialTheme.typography.labelMedium.copy(color = red, fontWeight = FontWeight.ExtraBold),
            )
        } else if (aDay != null) {
            Spacer(Modifier.height(textTop))
            Row(modifier = Modifier.fillMaxWidth()) {
                // It wraps in its own width rather than push the days out.
                Text(
                    modifier = Modifier.weight(1f),
                    text = stringResource(R.string.buckets_a_day, amountAndCode(aDay, currency, AmountKind.Flow)),
                    style = MaterialTheme.typography.labelMedium.copy(color = ink, fontWeight = FontWeight.ExtraBold),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = pluralStringResource(R.plurals.buckets_for_days, figures.daysLeft, figures.daysLeft),
                    maxLines = 1,
                    style = MaterialTheme.typography.labelMedium.copy(color = Gray),
                )
            }
            figures.wasADay?.let {
                WasLine(stringResource(R.string.buckets_was_a_day, amountAndCode(it, currency, AmountKind.Flow)))
            }
        } else if (leftToday != null) {
            Spacer(Modifier.height(textTop))
            Text(
                text = stringResource(R.string.buckets_left_today, amountAndCode(leftToday, currency, AmountKind.Flow)),
                style = MaterialTheme.typography.labelMedium.copy(color = ink, fontWeight = FontWeight.ExtraBold),
            )
            figures.wasLeftToday?.let {
                WasLine(stringResource(R.string.buckets_was_left_today, amountAndCode(it, currency, AmountKind.Flow)))
            }
        }
    }
}

// What the caption was before the draft changed it, grey, 4 dp under it: a small mark like the bar's
// before the words, as the bar's mark is where the saved split was. The mark goes with the text's
// first line, wherever the text wraps.
@Composable
private fun WasLine(text: String) {
    val ink = MaterialTheme.colorScheme.onSurface
    Spacer(Modifier.height(4.dp))
    Text(
        text = buildAnnotatedString {
            appendInlineContent(SavedMark, "|")
            append(text)
        },
        inlineContent = mapOf(
            SavedMark to InlineTextContent(
                Placeholder(
                    width = MarkRoom,
                    height = MarkTall,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                ),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val x = MarkWidth.toPx() / 2
                    drawLine(ink, Offset(x, 0f), Offset(x, size.height), MarkWidth.toPx())
                }
            },
        ),
        style = MaterialTheme.typography.labelMedium.copy(color = Gray),
    )
}

/**
 * The salary split in one bar, [bar]: each bucket's part in its color, in order, a gap of the
 * [background]'s color between them, and in red, past where the salary ends, what the parts take
 * more than it. Light-filled while [planned], as what isn't final yet is. With a [mark], from 0 to
 * 1, a line across the bar there, with the background's color on each side, as the sheet marks where
 * the saved set aside ends; the bar is then drawn taller than the parts, for the mark to stand out
 * of them. When the parts change, they glide to their new places.
 */
@Composable
internal fun BucketsBar(
    bar: BarParts,
    background: Color,
    modifier: Modifier = Modifier,
    mark: Double? = null,
    planned: Boolean = false,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val colors = bar.parts.keys.map(::bucketColor)
    // Where each part ends, from 0 to 1: the last always at the bar's end.
    var before = 0.0
    val ends: List<State<Float>> = bar.parts.values.toList().dropLast(1).mapIndexed { index, amount ->
        before += amount
        val end = if (bar.whole > 0) before / bar.whole else 0.0
        animateFloatAsState(end.toFloat(), appearTween(), label = "part_end_$index")
    }
    val markAt = animateFloatAsState((mark ?: 0.0).toFloat(), appearTween(), label = "saved_end")
    val salaryEnd = animateFloatAsState(bar.salaryEnd.toFloat(), appearTween(), label = "salary_end")
    val red = expenseRed(background)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(if (mark != null) CanvasHeight else BarHeight)
    ) {
        val height = BarHeight.toPx()
        val top = (size.height - height) / 2
        val stops = listOf(0f) + ends.map { it.value * size.width } + size.width
        val outline = Path().apply {
            addRoundRect(RoundRect(0f, top, size.width, top + height, CornerRadius(height / 2)))
        }
        // Where the salary ends: the parts stop there, and what they take more than it is red.
        val salaryX = salaryEnd.value * size.width
        val gap = Gap.toPx()
        if (planned) {
            // Each part light-filled inside its own edge, which follows the bar's round ends, with
            // the gap kept clear between them.
            colors.forEachIndexed { index, color ->
                val start = stops[index] + if (index > 0) gap / 2 else 0f
                val end = minOf(stops[index + 1], salaryX) - if (index < colors.lastIndex) gap / 2 else 0f
                if (end > start) {
                    val part = Path().apply { addRect(Rect(start, top, end, top + height)) }
                    lightFilled(Path.combine(PathOperation.Intersect, part, outline), color)
                }
            }
        } else {
            clipPath(outline) {
                colors.forEachIndexed { index, color ->
                    val start = stops[index]
                    val end = minOf(stops[index + 1], salaryX)
                    if (end > start) drawRect(color, topLeft = Offset(start, top), size = Size(end - start, height))
                }
            }
        }
        clipPath(outline) {
            if (salaryX < size.width) {
                drawRect(red, topLeft = Offset(salaryX, top), size = Size(size.width - salaryX, height))
            }
            // The background's color between the parts, and before the red, where one ends inside the bar.
            val gaps = (if (planned) emptyList() else stops.drop(1).dropLast(1)) + salaryX
            gaps.distinct().filter { it > 0f && it < size.width }.forEach { x ->
                drawLine(background, Offset(x, top), Offset(x, top + height), gap)
            }
        }
        if (mark != null) {
            // The mark, with the background's color on each side, all of it on the canvas.
            val reach = MarkWidth.toPx() / 2 + gap
            val x = (markAt.value * size.width).coerceIn(reach, size.width - reach)
            drawLine(background, Offset(x, 0f), Offset(x, size.height), reach * 2)
            drawLine(ink, Offset(x, 0f), Offset(x, size.height), MarkWidth.toPx())
        }
    }
}

/**
 * The sheet's [SplitBar] of [split] as the [draft] splits it, then the sheet's 24 dp to the next
 * row; nothing without a split, or before the draft has a salary. The bar goes with the shares of the
 * salary ([hidesShares]), and the text with it while only some amounts are hidden: what's left hides with
 * any of them, and that it's below zero would tell it.
 */
@Composable
internal fun DraftSplitBar(split: MonthSplit?, draft: BucketsDraft, untyped: BucketsDraft, currency: String) {
    val figures = split?.let { splitBar(it, draft) } ?: return
    if (AmountPrivacy.hidesHint(AmountKind.Flow)) return
    SplitBar(figures, currency, showsBar = !draft.hidesShares(untyped, currency))
    Spacer(Modifier.height(24.dp))
}

private val CanvasHeight = 20.dp
private val BarHeight = 12.dp
private val MarkWidth = 2.dp
private val Gap = 2.dp

// The caption's small mark: as wide as the bar's, with room after it, and as tall as a capital.
private const val SavedMark = "saved_mark"
private val MarkRoom = 8.sp
private val MarkTall = 11.sp

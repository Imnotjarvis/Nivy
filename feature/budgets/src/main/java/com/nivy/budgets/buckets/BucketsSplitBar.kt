package com.nivy.budgets.buckets

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.appearTween
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.formatAmount

/**
 * The salary as the sheet's draft splits it, in one bar: the bills, investments, set aside and
 * spending money in the buckets' colors, a mark where the saved set aside ends. When the draft
 * changes, the parts glide to their new places. Under it, what the spending money left comes to a
 * day and for how many days; while the draft changes it, what it was too. The text wraps rather
 * than leave the sheet.
 */
@Composable
internal fun SplitBar(figures: SplitBarFigures, currency: String) {
    // The sheet's own color, between the parts and around the mark.
    val sheet = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface
    val buckets = figures.parts.keys.toList()
    val colors = buckets.map(::bucketColor)
    // Where each part ends, from 0 to 1: the last always at the bar's end.
    var before = 0.0
    val ends: List<State<Float>> = figures.parts.values.toList().dropLast(1).mapIndexed { index, amount ->
        before += amount
        animateFloatAsState((before / figures.whole).toFloat(), appearTween(), label = "part_end_$index")
    }
    val mark = animateFloatAsState(figures.savedEnd.toFloat(), appearTween(), label = "saved_end")

    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(CanvasHeight)
        ) {
            val bar = BarHeight.toPx()
            val top = (size.height - bar) / 2
            val stops = listOf(0f) + ends.map { it.value * size.width } + size.width
            val outline = Path().apply {
                addRoundRect(RoundRect(0f, top, size.width, top + bar, CornerRadius(bar / 2)))
            }
            clipPath(outline) {
                colors.forEachIndexed { index, color ->
                    val start = stops[index]
                    val end = stops[index + 1]
                    if (end > start) drawRect(color, topLeft = Offset(start, top), size = Size(end - start, bar))
                }
                // The sheet's color between the parts, where one ends inside the bar.
                stops.drop(1).dropLast(1).distinct().filter { it > 0f && it < size.width }.forEach { x ->
                    drawLine(sheet, Offset(x, top), Offset(x, top + bar), Gap.toPx())
                }
            }
            // Where the saved set aside ends, with the sheet's color on each side, all of it on the canvas.
            val reach = MarkWidth.toPx() / 2 + Gap.toPx()
            val x = (mark.value * size.width).coerceIn(reach, size.width - reach)
            drawLine(sheet, Offset(x, 0f), Offset(x, size.height), reach * 2)
            drawLine(ink, Offset(x, 0f), Offset(x, size.height), MarkWidth.toPx())
        }
        val aDay = figures.aDay
        if (aDay != null) {
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                val was = figures.wasADay
                // It wraps in its own width rather than push the days out.
                Text(
                    modifier = Modifier.weight(1f),
                    text = if (was != null) {
                        stringResource(
                            R.string.buckets_a_day_was,
                            amountAndCode(aDay, currency),
                            formatAmount(was, currency),
                        )
                    } else {
                        stringResource(R.string.buckets_a_day, amountAndCode(aDay, currency))
                    },
                    style = MaterialTheme.typography.labelMedium.copy(color = ink, fontWeight = FontWeight.ExtraBold),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = pluralStringResource(R.plurals.buckets_for_days, figures.daysLeft, figures.daysLeft),
                    maxLines = 1,
                    style = MaterialTheme.typography.labelMedium.copy(color = Gray),
                )
            }
        }
    }
}

/**
 * The sheet's [SplitBar] of [split] as the [draft] splits it, then the sheet's 24 dp to the next
 * row; nothing without a split, or before the draft has a salary.
 */
@Composable
internal fun DraftSplitBar(split: MonthSplit?, draft: BucketsDraft, currency: String) {
    val figures = split?.let { splitBar(it, draft) } ?: return
    SplitBar(figures, currency)
    Spacer(Modifier.height(24.dp))
}

private val CanvasHeight = 20.dp
private val BarHeight = 12.dp
private val MarkWidth = 2.dp
private val Gap = 2.dp

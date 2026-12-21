package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.ui.R

/** How a chart draws a bar's time. */
enum class BarLook {
    /** Filled: a time that's finished, all of it in the chart. */
    Whole,

    /** Light-filled ([lightFilled]): a time still running or still to come, its amount not final yet. */
    NotFinishedYet,

    /** Outlined ([outlined]): a time that's finished, only part of it in the chart. */
    PartOf,
}

/** A bar, or a piece of a stacked one, [size] big at [topLeft], as its [look] draws it; none without room. */
fun DrawScope.lookBar(look: BarLook, color: Color, topLeft: Offset, size: Size, radius: Float) {
    if (size.width <= 0f || size.height <= 0f) return
    when (look) {
        BarLook.Whole -> drawRoundRect(color, topLeft, size, CornerRadius(radius))
        BarLook.NotFinishedYet -> lightFilled(roundBar(topLeft, size, radius), color)
        BarLook.PartOf -> outlined(roundBar(topLeft, size, radius), color)
    }
}

/**
 * The key 12 dp under a chart of the [looks] its bars take besides filled, in grey, as a look is the
 * same in each color, going on onto more lines where large text needs it: nothing when every bar is
 * filled. The bars are of [years], or of months.
 */
@Composable
fun LooksLegend(looks: Collection<BarLook>, years: Boolean, modifier: Modifier = Modifier) {
    val notFinished = BarLook.NotFinishedYet in looks
    val partOf = BarLook.PartOf in looks
    if (!notFinished && !partOf) return
    Spacer(Modifier.height(12.dp))
    FlowRow(
        modifier = modifier.padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (notFinished) {
            LegendDot(Gray, stringResource(R.string.buckets_not_finished_yet), mark = LegendMark.LightFilled)
        }
        if (partOf) {
            val part = if (years) R.string.buckets_part_of_the_year else R.string.buckets_part_of_the_month
            LegendDot(Gray, stringResource(part), mark = LegendMark.Outlined)
        }
    }
}

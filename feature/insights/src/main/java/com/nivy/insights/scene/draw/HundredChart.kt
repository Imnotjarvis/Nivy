package com.nivy.insights.scene.draw

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.incomeGreen
import com.nivy.insights.hidesHints
import com.nivy.insights.scene.ScenePart.Hundred
import com.nivy.ui.R
import com.nivy.wallet.ui.component.EndsLine
import com.nivy.wallet.ui.component.Tone
import com.nivy.wallet.utils.HiddenAmount
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * What each hundred of an amount went on: a hundred squares, colored by part, over a row for each with its
 * amount and how many of the squares are its. What the parts leave of the hundred is outlined.
 */
@Composable
internal fun HundredChart(hundred: Hundred, currency: String) {
    val counts = remember(hundred) { ofHundred(hundred.parts.map { it.value.value / hundred.whole.value }) }
    val colors = hundred.parts.colors()
    val measurer = rememberTextMeasurer()
    val style = rowStyle().copy(fontWeight = FontWeight.Bold)
    BoxWithConstraints(Modifier.padding(horizontal = 8.dp)) {
        val room = constraints.maxWidth - with(LocalDensity.current) { (KeyWidth + KeyGap + NameGap).roundToPx() }
        val beside = remember(hundred, currency, room, style) {
            fun wide(text: String) = measurer.measure(text, style, softWrap = false).size.width
            hundred.parts.all { wide(it.label) + wide(it.value.inFull(currency)) <= room }
        }
        Column {
            Squares(counts, colors)
            Spacer(Modifier.height(4.dp))
            hundred.parts.forEachIndexed { index, part ->
                Spacer(Modifier.height(12.dp))
                HundredRow(part, counts[index], colors[index], currency, beside)
            }
        }
    }
}

/**
 * [shares] of a whole, from 0 to 1, as whole parts of a hundred that come to what the shares come to: rounded
 * down, then one more for those that lost the most by it.
 */
internal fun ofHundred(shares: List<Double>): List<Int> {
    val exact = shares.map { it * All }
    val counts = exact.map { floor(it).toInt() }
    val over = exact.sum().roundToInt() - counts.sum()
    val oneMore = exact.indices.sortedByDescending { exact[it] - counts[it] }.take(over).toSet()
    return counts.mapIndexed { index, count -> if (index in oneMore) count + 1 else count }
}

// The accent for the one the answer is about, green for what stayed, and for the others tones of the text's
// color, those next to each other far apart, as there may be no accent to tell them by.
@Composable
@ReadOnlyComposable
private fun List<Hundred.Item>.colors(): List<Color> {
    val ink = MaterialTheme.colorScheme.onSurface
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val plain = PlainTones.map { lerp(ink, panel, it) }.iterator()
    return map { part ->
        when (part.tone) {
            Tone.Picked -> Nivy
            Tone.Kept -> incomeGreen(panel)
            Tone.Plain -> plain.next()
        }
    }
}

// A part's name with its amount [beside] it, over how many of the squares are its; or, where one of the rows has no
// room for that, the amount beside those. How many is a share of the whole, and hidden as one.
@Composable
private fun HundredRow(part: Hundred.Item, count: Int, color: Color, currency: String, beside: Boolean) {
    val share = when {
        hidesHints -> HiddenAmount
        count == 0 && part.value.value > 0 -> stringResource(R.string.insights_under_one_of_hundred, currency)
        else -> stringResource(R.string.insights_of_every_hundred, count, currency)
    }
    val name = @Composable { RowName(part.label, picked = part.tone == Tone.Picked) }
    val amount = @Composable { RowAmount(part.value.written) }
    val shareStyle = MaterialTheme.typography.labelSmall.copy(color = Gray, fontWeight = FontWeight.Normal)
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(KeyWidth)) { drawRoundRect(color, cornerRadius = CornerRadius(SquareRadius.toPx())) }
        Spacer(Modifier.width(KeyGap))
        Column(Modifier.weight(1f)) {
            if (beside) {
                EndsLine(start = name, end = amount)
                Text(share, style = shareStyle)
            } else {
                name()
                EndsLine(start = { Text(share, style = shareStyle) }, end = amount)
            }
        }
    }
}

// As many squares as each of the [counts] in its color, one part after the other, across the width. The rows say it
// all, so TalkBack reads them alone.
@Composable
private fun Squares(counts: List<Int>, colors: List<Color>) {
    val rest = Gray
    val parts = remember(counts) { counts.flatMapIndexed { part, count -> List(count) { part } } }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val side = minOf((maxWidth - SquaresGap * (Across - 1)) / Across, LargestSquare)
        Canvas(Modifier.fillMaxWidth().height(side * Down + SquaresGap * (Down - 1))) {
            val square = Size(side.toPx(), side.toPx())
            val gapAcross = (size.width - square.width * Across) / (Across - 1)
            val round = CornerRadius(SquareRadius.toPx())
            val edge = 1.dp.toPx()
            repeat(All) { index ->
                // Down each column, so that a part stays together.
                val place = Offset(
                    x = (index / Down) * (square.width + gapAcross),
                    y = (index % Down) * (square.height + SquaresGap.toPx()),
                )
                val part = parts.getOrNull(index)
                if (part != null) {
                    drawRoundRect(colors[part], place, square, round)
                } else {
                    val inside = Size(square.width - edge, square.height - edge)
                    drawRoundRect(rest, place + Offset(edge / 2, edge / 2), inside, round, style = Stroke(edge))
                }
            }
        }
    }
}

private const val All = 100
private const val Across = 20
private const val Down = 5

private val SquareRadius = 3.dp
private val SquaresGap = 4.dp
private val LargestSquare = 16.dp

// A row's square, the key to its color, and the least room after it and between the name and its amount.
private val KeyWidth = 12.dp
private val KeyGap = 8.dp
private val NameGap = 8.dp

// How far each tone is from the text's color to the panel's: the lightest still stands out on it.
private val PlainTones = listOf(0.42f, 0.2f, 0.54f, 0.32f, 0.05f)

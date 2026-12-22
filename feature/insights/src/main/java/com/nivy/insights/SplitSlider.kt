package com.nivy.insights

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.nivy.data.insights.SavedSplit
import com.nivy.data.insights.SavedSplitParts
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.domain.usecase.insights.cents
import com.nivy.domain.usecase.insights.setAsideAt
import com.nivy.insights.answer.savedAmount
import com.nivy.ui.R
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.EndsLine
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.SplitBar
import kotlin.math.abs
import kotlin.math.roundToInt

// The salary split with the share of the salary a question asked about, and a slider to try other
// shares on the phone. Every word on the panel is Nivy's, and each share is worked out as the
// answer's reader works out the share asked, so what it says never disagrees with its chart.

/**
 * The salary [split] with the share the question asked about, [rate], set aside, and a slider over
 * other shares, starting at the one asked: the second bar, the rows and the sentence under them
 * follow it, all in Nivy's words, amounts in [currency]. Moving it changes only what the panel
 * shows: it never asks the model, and nothing is written or saved. The stop it's on is kept while
 * the page is, through a rotation too, for this split and share.
 */
@Composable
internal fun SplitSliderPanel(split: SavedSplit, rate: Double, currency: String) {
    val stops = remember(split, rate) { shareStops(asked = rate, today = split.now.todayShare) }
    var stop by rememberSaveable(split, rate) { mutableIntStateOf(stops.nearest(rate)) }
    SplitSliderPanel(
        split = split,
        stops = stops,
        stop = stop.coerceIn(stops.indices),
        currency = currency,
        onStop = { stop = it },
    )
}

/**
 * The salary [split] now and with the share of the [stop]-th of the [stops] set aside, a bar each,
 * under "Salary split" with the salary beside it, and the slider on that stop, 0% and the top at
 * its ends. Then each bucket's amount at that share, with what it is now under it where that
 * differs, and what the share leaves of spending money, over what's already spent of it, amounts in
 * [currency]. At today's share it's the split as it is now. It holds no state: a drag, or TalkBack,
 * hands [onStop] the stop it moves to, and nothing else leaves the panel.
 */
@Composable
internal fun SplitSliderPanel(
    split: SavedSplit,
    stops: List<Double>,
    stop: Int,
    currency: String,
    onStop: (Int) -> Unit,
) {
    val now = split.now
    val share = stops[stop]
    val shown = split.shownAt(share, currency)
    ChartPanel(title = stringResource(R.string.buckets_how_split), legend = { LegendText(now.salary.written) }) {
        ContextNote(stringResource(R.string.insights_now))
        Spacer(Modifier.height(8.dp))
        SplitBar(barParts(now))
        Spacer(Modifier.height(12.dp))
        ContextNote(stringResource(R.string.insights_set_aside_share, ratePercent(share)))
        Spacer(Modifier.height(8.dp))
        SplitBar(barParts(shown))
        Spacer(Modifier.height(4.dp))
        ShareSlider(stops, stop, onStop)
        Spacer(Modifier.height(12.dp))
        SplitRows(shown = shown, now = now)
        Spacer(Modifier.height(16.dp))
        PanelNote(stringResource(R.string.insights_set_aside_leaves, ratePercent(share), shown.spendingMoney.written))
        Spacer(Modifier.height(4.dp))
        val spent = savedAmount(split.base.spent, currency)
        ContextNote(stringResource(R.string.insights_already_spent, spent.written))
    }
}

// The slider over the [stops], on the [stop]-th: its thumb, and its track up to the thumb, in the
// accent, the rest of the track the page's color, as a progress bar's is. It's 8 dp in, as the bars
// are, so its thumb at either end stays within their edges, and it still answers touches across
// 48 dp. Under it, 0% and the top. A drag stops at a stop, and TalkBack moves a stop at a time,
// saying the share of the salary rather than how far along its track the slider is.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareSlider(stops: List<Double>, stop: Int, onStop: (Int) -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val colors = SliderDefaults.colors(
        thumbColor = Nivy,
        activeTrackColor = Nivy,
        inactiveTrackColor = MaterialTheme.colorScheme.surface,
    )
    val name = stringResource(R.string.insights_set_aside_slider)
    val state = stringResource(R.string.insights_set_aside_slider_state, ratePercent(stops[stop]))
    Slider(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .semantics {
                contentDescription = name
                stateDescription = state
            },
        value = stop.toFloat(),
        onValueChange = { onStop(it.roundToInt()) },
        valueRange = 0f..stops.lastIndex.toFloat(),
        // A stop for each share between the two ends.
        steps = stops.size - 2,
        colors = colors,
        interactionSource = interactionSource,
        thumb = { SliderDefaults.Thumb(interactionSource = interactionSource, colors = colors, thumbSize = ThumbSize) },
        track = { sliderState ->
            SliderDefaults.Track(
                sliderState = sliderState,
                modifier = Modifier.height(TrackHeight),
                colors = colors,
                drawStopIndicator = null,
                drawTick = { _, _ -> },
                thumbTrackGapSize = 0.dp,
            )
        },
    )
    val style = MaterialTheme.typography.labelSmall.copy(color = Gray)
    EndsLine(
        modifier = Modifier.padding(horizontal = 8.dp),
        start = { Text(text = ratePercent(stops.first()), style = style) },
        end = { Text(text = ratePercent(stops.last()), style = style) },
    )
}

/**
 * The shares the slider stops at, from the least: every 5% from 0% to the top, and the share
 * [asked] and [today]'s where they fall between; each to 4 decimals, as the payload sends a share,
 * and each once. The top is 50%, or the share asked or today's rounded up to the next 10% where
 * either is above that, never above 100%. Today's share outside 0% to 100% is no stop, and moves no
 * top.
 */
internal fun shareStops(asked: Double, today: Double): List<Double> {
    val shares = listOf(asked, today).filter { it in 0.0..1.0 }.map(::stopOf)
    val top = (shares.map { it.roundedUpTo(TopStep) } + LeastTop).max().coerceAtMost(Whole)
    return ((0..top step Step) + shares).distinct().sorted().map { it.toDouble() / Whole }
}

/**
 * The parts with [share] of the salary set aside, 0.4 for 40%, worked out by [setAsideAt] as the
 * answer's reader works out the share asked, and written as it writes them, in [currency]. What was
 * spent is the spending money less what's left and what earlier months went over, to the cent, which
 * is exact on parts [setAsideAt] worked out, as an answer's split as asked is: what's left there is
 * its spending money less the two, all in cents. On the split now, whose amounts the payload rounds
 * each on its own, it can be a cent off where they had parts of a cent, as amounts at an exchange
 * rate can.
 */
internal fun SavedSplitParts.atShare(share: Double, currency: String): SavedSplitParts {
    val at = setAsideAt(
        salary = salary.value,
        bills = bills.value,
        investments = investments.value,
        spent = spent,
        over = beforeOver,
        share = share,
    )
    return copy(
        setAside = savedAmount(at.setAside, currency),
        spendingMoney = savedAmount(at.spendingMoney, currency),
        left = savedAmount(at.left, currency),
    )
}

/**
 * The parts the slider's panel shows at [share], a stop: at today's share, the split now as it is,
 * which today's share to the stops' 4 decimals can miss by a few cents (300.00 of 2,850.00 is
 * 10.53%, which sets aside 300.11); at any other, the parts [atShare] works out from the split as
 * asked, as the answer's reader would for that share, in [currency].
 */
internal fun SavedSplit.shownAt(share: Double, currency: String): SavedSplitParts {
    val today = now.todayShare.takeIf { it in 0.0..1.0 }?.let(::stopOf)
    return if (today == stopOf(share)) now else base.atShare(share, currency)
}

// The parts other shares are worked out from: the split as asked, whose spending money less what's
// left of it is what was spent and what earlier months went over, exactly; the split now, where
// there's none.
private val SavedSplit.base: SavedSplitParts get() = asked ?: now

// What was spent by choice, to the cent: the spending money less what's left of it and what earlier
// months went over.
private val SavedSplitParts.spent: Double get() = cents(spendingMoney.value - left.value - beforeOver)

// How far earlier months went over, which what's left counts; nothing where they didn't.
private val SavedSplitParts.beforeOver: Double get() = over?.amount?.value ?: 0.0

// What's set aside now, as a share of the salary.
private val SavedSplitParts.todayShare: Double get() = setAside.value / salary.value

// The index of the stop nearest [share]: its own, for a share that's a stop.
private fun List<Double>.nearest(share: Double): Int = indices.minBy { abs(this[it] - share) }

// [share] as a stop: in ten-thousandths of the salary, to its 4 decimals.
private fun stopOf(share: Double): Int = (share * Whole).roundToInt()

// This many ten-thousandths, up to the next multiple of [step].
private fun Int.roundedUpTo(step: Int): Int = (this + step - 1) / step * step

// The whole salary, in ten-thousandths: shares to 4 decimals, as the payload sends them.
private const val Whole = 10_000

// Every 5%, from 0% to 50% at least, or to the next 10% up from a share above that.
private const val Step = 500
private const val LeastTop = 5_000
private const val TopStep = 1_000

// The slider's thumb, round, and its track.
private val ThumbSize = DpSize(20.dp, 20.dp)
private val TrackHeight = 4.dp

package com.nivy.reports.trends

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.motion.rememberFadeThrough
import com.nivy.ui.R
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.domain.pure.forecast.Curve
import com.nivy.wallet.domain.pure.forecast.ForecastRuns
import com.nivy.wallet.domain.pure.forecast.below
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.likelihood
import com.nivy.wallet.utils.AmountPrivacy
import java.text.NumberFormat

/**
 * The net worth's months ahead, as the [outlook]'s runs spread over the [ahead] months, a month
 * picked or none and the target where it was left, kept through a rotation.
 */
@Composable
internal fun AheadPanel(outlook: NetWorthOutlook, ahead: List<TimePeriod>, currency: String) {
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }
    var target by rememberSaveable { mutableStateOf<Double?>(null) }
    AheadPanel(
        outlook = outlook,
        ahead = ahead,
        currency = currency,
        picked = picked?.takeIf { it in outlook.spread.indices },
        target = target ?: defaultTarget(outlook.months.first().likely),
        onPick = { picked = it },
        onTarget = { target = it },
    )
}

/**
 * The [outlook]'s runs over the [ahead] months: as ridges, one behind the other, with none
 * [picked]; the [picked] month face on, its low, middle and high marked. Both show how many runs
 * end under the [target]. A month tapped, or a tap back, goes to [onPick], a fade through from one
 * view to the other; the target dragged goes to [onTarget]. The panel is as tall in both views.
 */
@Composable
internal fun AheadPanel(
    outlook: NetWorthOutlook,
    ahead: List<TimePeriod>,
    currency: String,
    picked: Int?,
    target: Double,
    onPick: (Int?) -> Unit,
    onTarget: (Double) -> Unit,
) {
    val spread = outlook.spread
    // The ridges have a key of their own: a null key would be no content yet, replaced at once.
    val view = rememberFadeThrough(target = picked, contentKey = { it ?: RidgesKey })
    val nearest = outlook.months.first().likely
    val targetLabel = stringResource(R.string.trends_ahead_amount, approxAmount(target), currency)
    val runs = simulationsText(ForecastRuns)
    val curves = remember(spread) { spread.map { it.together } }
    ChartPanel(
        title = stringResource(R.string.trends_ahead_title),
        legend = {
            when (val shown = view.shown) {
                null -> LegendText(runs, view.modifier)
                else -> MonthReading(ahead[shown], view.modifier)
            }
        },
        // The runs' count is the wider legend: where it can't be beside the title, a month picked
        // goes under the title too, so the panel is as tall in both views.
        widestLegend = { LegendText(runs) },
    ) {
        Column(view.modifier) {
            when (val shown = view.shown) {
                null -> {
                    RidgesChart(
                        curves = curves,
                        names = ahead.map { monthName(it).take(ShortMonth) },
                        target = target,
                        targetLabel = targetLabel,
                        onPick = onPick,
                    )
                    Spacer(Modifier.height(4.dp))
                    RidgesAxis(curves)
                }
                else -> {
                    FaceChart(
                        month = spread[shown],
                        band = outlook.months[shown],
                        target = target,
                        targetLabel = targetLabel,
                        snap = { snappedTarget(it, nearest, spread[shown].alone.line) },
                        onBack = { onPick(null) },
                        onTarget = onTarget,
                    )
                    Spacer(Modifier.height(4.dp))
                    FaceAxis(spread[shown], outlook.months[shown])
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // Every view's notes, one over the other, only the shown one seen: the panel is as tall as
        // the tallest, whichever view is shown.
        Box {
            (listOf<Int?>(null) + spread.indices).forEach { each ->
                val notes = if (each == view.shown) view.modifier else Modifier.alpha(0f).clearAndSetSemantics {}
                Column(notes) {
                    if (each == null) {
                        PanelNote(
                            stringResource(
                                R.string.trends_ahead_likely_end,
                                monthName(ahead.first()),
                                approxAmount(nearest),
                                currency,
                            )
                        )
                        Spacer(Modifier.height(4.dp))
                        ContextNote(stringResource(R.string.trends_ahead_tap_month))
                    } else {
                        val band = outlook.months[each]
                        val ends = spread[each].ends
                        PanelNote(
                            stringResource(
                                R.string.trends_ahead_below,
                                likelihood(below(ends, target), ends.size, capitalized = true),
                                approxAmount(target),
                                currency,
                            )
                        )
                        // The first month's runs went below by then just as they end below.
                        if (each > 0) {
                            val lows = spread[each].lows
                            Spacer(Modifier.height(4.dp))
                            PanelNote(
                                text = stringResource(
                                    R.string.trends_ahead_by_then,
                                    likelihood(below(lows, target), lows.size, capitalized = true),
                                ),
                                fontWeight = FontWeight.Normal,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        ContextNote(
                            stringResource(
                                R.string.trends_ahead_between,
                                approxAmount(band.low),
                                approxAmount(band.high),
                                currency,
                            )
                        )
                        Spacer(Modifier.height(4.dp))
                        ContextNote(stringResource(R.string.trends_ahead_drag))
                    }
                }
            }
        }
    }
}

/** How many [runs] the months ahead are simulated by, said in the legend's place: "2,000 simulations". */
@Composable
@ReadOnlyComposable
internal fun simulationsText(runs: Int): String =
    stringResource(R.string.trends_ahead_runs, NumberFormat.getIntegerInstance().format(runs))

/**
 * Round amounts under the front one of the ridges of [curves], where they fall along its floor, drawn
 * by [labels]. While amounts are hidden, their room alone.
 */
@Composable
internal fun RidgesAxis(
    curves: List<Curve>,
    labels: @Composable (List<Pair<Float, String>>) -> Unit = { AxisLabels(it) },
) {
    val line = curves.first().line
    BoxWithConstraints(if (AmountPrivacy.hidden) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier) {
        val width = maxWidth
        val span = (width - NameRoom - RidgeStepX * (curves.size - 1)) / width
        val left = NameRoom / width
        labels(
            amountTicks(line, AxisAmounts).map { amount ->
                (left + span * ((amount - line.lo) / (line.hi - line.lo)).toFloat()) to approxAmount(amount)
            }
        )
    }
}

// Low, middle and high, under the month's cuts.
@Composable
private fun FaceAxis(month: MonthSpread, band: Band) {
    val line = month.alone.line
    fun at(amount: Double) = ((amount - line.lo) / (line.hi - line.lo)).toFloat()
    AxisLabels(
        listOf(
            at(band.low) to stringResource(R.string.trends_ahead_low),
            at(band.likely) to stringResource(R.string.trends_ahead_middle),
            at(band.high) to stringResource(R.string.trends_ahead_high),
        ),
        selectedIndex = 1,
    )
}

// The picked month, short, and its year, in the legend's place: the legend's type in the text's color.
@Composable
private fun MonthReading(month: TimePeriod, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier,
        text = stringResource(R.string.trends_month_year, monthName(month).take(ShortMonth), month.year ?: 0),
        maxLines = 1,
        style = MaterialTheme.typography.labelMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
        ),
    )
}

// About this many amounts under the ridges.
private const val AxisAmounts = 4

/** A month's name in three letters, beside its ridge. */
internal const val ShortMonth = 3

// The ridges' key in the fade through, no month's index.
private const val RidgesKey = -1

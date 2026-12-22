package com.nivy.wallet.ui.theme.modal

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.haptics.pointPassed
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.design.system.typography.numberHeadlineMedium
import com.nivy.design.system.typography.numberTitleLarge
import com.nivy.ui.R
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.theme.components.NivyIcon
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A day of the month, from 1 to 31, picked on a wheel: [title] over it, with [line], what the day
 * picked means, under it when given. It opens on [selectedStartDateOfMonth], or the nearest day of
 * the wheel; Save sends [onStartDateOfMonthSelected] the day in the middle and closes it, and closing
 * it otherwise changes nothing.
 */
@Suppress("ParameterNaming")
@Composable
fun BoxWithConstraintsScope.ChooseStartDateOfMonthModal(
    visible: Boolean,
    selectedStartDateOfMonth: Int,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.start_day_of_month),
    line: (@Composable (Int) -> String)? = null,
    id: UUID = UUID.randomUUID(),
    onStartDateOfMonthSelected: (Int) -> Unit,
) {
    // A new wheel each time it opens, on the day set then; it keeps its day while it fades out.
    val opened = remember(visible) { if (visible) UUID.randomUUID() else null }
    val shown = dialogData(opened)
    val wheel = remember(shown) {
        LazyListState(firstVisibleItemIndex = selectedStartDateOfMonth.coerceIn(FirstDay, LastDay) - FirstDay)
    }
    val rowPx = with(LocalDensity.current) { WheelRow.roundToPx() }
    val day by remember(wheel, rowPx) {
        derivedStateOf { wheelDay(wheel.firstVisibleItemIndex, wheel.firstVisibleItemScrollOffset, rowPx) }
    }

    NivyModal(
        modifier = modifier,
        id = id,
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            ModalDone(modifier = Modifier.testTag("start_day_save")) {
                onStartDateOfMonthSelected(day)
                dismiss()
            }
        },
    ) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(text = title)
        Spacer(Modifier.height(24.dp))
        DayWheel(state = wheel, day = day, rowPx = rowPx)
        if (line != null) {
            Spacer(Modifier.height(16.dp))
            Text(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                text = line(day),
                style = MaterialTheme.typography.labelMedium.copy(color = Gray, textAlign = TextAlign.Center),
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** What a month's start [day] means, in words, for the line under the wheel. */
@Composable
@ReadOnlyComposable
fun startDayOfMonthLine(day: Int): String = when (val meaning = startDayMeaning(day)) {
    StartDayMeaning.CalendarMonths -> stringResource(R.string.start_day_calendar_months)
    is StartDayMeaning.FromTo -> stringResource(R.string.start_day_from_to, meaning.from, meaning.to)
    is StartDayMeaning.FromOrLastDay -> stringResource(R.string.start_day_from_or_last, meaning.from)
}

/** What a month's start day means, its days written as "25th". */
internal sealed interface StartDayMeaning {
    /** From the 1st: the calendar's months. */
    data object CalendarMonths : StartDayMeaning

    /** From a day every month has to the day before it. */
    data class FromTo(val from: String, val to: String) : StartDayMeaning

    /** From a day past the 28th: a shorter month starts on its last day, as the app counts its months. */
    data class FromOrLastDay(val from: String) : StartDayMeaning
}

internal fun startDayMeaning(day: Int): StartDayMeaning = when {
    day <= FirstDay -> StartDayMeaning.CalendarMonths
    day <= ShortestMonth -> StartDayMeaning.FromTo(ordinal(day), ordinal(day - 1))
    else -> StartDayMeaning.FromOrLastDay(ordinal(day))
}

/**
 * The day in the wheel's middle, scrolled to [firstIndex] and [offset] px past it, with rows [row] px
 * tall: the nearest, from 1 to 31.
 */
internal fun wheelDay(firstIndex: Int, offset: Int, row: Int): Int {
    val past = if (row > 0) (offset.toFloat() / row).roundToInt() else 0
    return (FirstDay + firstIndex + past).coerceIn(FirstDay, LastDay)
}

// 1st, 2nd, 3rd, 4th; 11th, 12th and 13th, the teens all "th".
private fun ordinal(day: Int): String {
    val teen = day / Ten % Ten == 1
    return "$day" + if (teen) Th else Suffixes.getOrElse(day % Ten) { Th }
}

// The days in a column, five in sight: the middle one the day picked, large, on the accent with
// a tick; its neighbours smaller and grey, the outer two fainter. The phone ticks as each day comes
// to the middle. It snaps to a day when it stops, and a tap on another day scrolls it to the middle.
// To accessibility it's one control that's adjusted, the day its value.
@Composable
private fun DayWheel(state: LazyListState, day: Int, rowPx: Int) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val rowHeight = with(LocalDensity.current) { rowPx.toDp() }
    // The day it opens on isn't one that came to the middle.
    LaunchedEffect(state, rowPx, haptics) {
        snapshotFlow { wheelDay(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset, rowPx) }
            .drop(1)
            .collect { haptics.pointPassed() }
    }
    val scrollTo: (Int) -> Unit = { target ->
        val by = (target - FirstDay - state.firstVisibleItemIndex) * rowPx - state.firstVisibleItemScrollOffset
        scope.launch { state.animateScrollBy(by.toFloat(), tween(DurationMs)) }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight * InSight)
            .testTag("start_day_wheel")
            .clearAndSetSemantics {
                stateDescription = day.toString()
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = day.toFloat(),
                    range = FirstDay.toFloat()..LastDay.toFloat(),
                    steps = LastDay - FirstDay - 1,
                )
                setProgress { value ->
                    scrollTo(value.roundToInt().coerceIn(FirstDay, LastDay))
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // The day picked is filled with the accent and has a tick, as every choice is; readable on
        // the accent, also where minimal colors turn it into the text color.
        val onAccent = readableTint(Nivy, White)
        Box(
            Modifier
                .width(WheelWidth)
                .height(rowHeight)
                .background(Nivy, PillShape),
            contentAlignment = Alignment.CenterStart,
        ) {
            NivyIcon(modifier = Modifier.padding(start = 16.dp), icon = R.drawable.ic_check, tint = onAccent)
        }
        LazyColumn(
            state = state,
            modifier = Modifier
                .width(WheelWidth)
                .height(rowHeight * InSight)
                .readableOnBand(rowPx, onAccent),
            contentPadding = PaddingValues(vertical = rowHeight * (InSight / 2)),
            flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(Days, key = { it }) { number ->
                WheelNumber(number = number, away = abs(number - day), height = rowHeight) { scrollTo(number) }
            }
        }
    }
}

// The days are drawn twice: in their own colors outside the band, and in [onBand] inside it. A day
// turning through the band reads on it and beside it, never in the band's own color.
private fun Modifier.readableOnBand(rowPx: Int, onBand: Color): Modifier = drawWithCache {
    val top = (size.height - rowPx) / 2f
    val band = Path().apply {
        addOutline(PillShape.createOutline(Size(size.width, rowPx.toFloat()), layoutDirection, this@drawWithCache))
        translate(Offset(0f, top))
    }
    val bounds = Rect(0f, top, size.width, top + rowPx)
    val tint = Paint().apply { colorFilter = ColorFilter.tint(onBand) }
    onDrawWithContent {
        clipPath(band, ClipOp.Difference) { this@onDrawWithContent.drawContent() }
        clipPath(band) {
            drawIntoCanvas { it.saveLayer(bounds, tint) }
            this@onDrawWithContent.drawContent()
            drawIntoCanvas { it.restore() }
        }
    }
}

@Composable
private fun WheelNumber(number: Int, away: Int, height: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val style = when (away) {
        0 -> MaterialTheme.typography.numberHeadlineMedium
        1 -> MaterialTheme.typography.numberTitleLarge
        else -> MaterialTheme.typography.numberBodyLarge
    }
    val color = when (away) {
        0 -> MaterialTheme.colorScheme.onSurface
        1 -> Gray
        // Solid, a quarter of the way from the grey to the dialog: 3:1 on it still, light and dark.
        else -> lerp(Gray, MaterialTheme.colorScheme.surface, FarFade)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clickable(enabled = away != 0, indication = null, interactionSource = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = number.toString(),
            style = style.copy(
                color = color,
                fontWeight = if (away == 0) FontWeight.ExtraBold else FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

private const val Ten = 10
private const val Th = "th"
private val Suffixes = listOf(Th, "st", "nd", "rd")

private const val FirstDay = 1
private const val LastDay = 31

// The last day every month has: from the day after, a shorter month starts on its last day.
private const val ShortestMonth = 28
private val Days = (FirstDay..LastDay).toList()
private const val InSight = 5
private val WheelRow = 52.dp
private val WheelWidth = 160.dp
private const val FarFade = 0.25f
private const val DurationMs = 200

@Preview
@Composable
private fun Preview() {
    NivyPreview {
        ChooseStartDateOfMonthModal(
            visible = true,
            selectedStartDateOfMonth = 25,
            line = { startDayOfMonthLine(it) },
            dismiss = {}
        ) {
        }
    }
}

package com.nivy.wallet.ui.theme.wallet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.nivy.design.system.shapes.outline
import com.nivy.design.utils.thenIf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.ui.theme.components.ButtonText
import com.nivy.wallet.ui.theme.components.ClearIcon
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.components.roomToSpare
import com.nivy.wallet.utils.unbroken
import androidx.compose.material3.MaterialTheme

/**
 * The period a page shows, in a bar 16 dp from the screen's sides: ‹ and › step to the month before
 * and after, and the label, the month's name, opens the choice of another period. While [onThisMonth]
 * isn't null, a × after the name goes back to this month, as on Home's month chip. The arrows and the
 * × always keep their room, whatever the name ([PeriodName]).
 */
@Composable
fun PeriodSelector(
    period: TimePeriod,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onShowChoosePeriodModal: () -> Unit,
    // Null while the period is this month, or where it can't change: no × then.
    onThisMonth: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .outline(SoftOutline, PillShape),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(8.dp))

        if (period.month != null) {
            NivyIcon(
                modifier = Modifier
                    .size(48.dp)
                    .clip(PillShape)
                    .clickable {
                        onPreviousMonth()
                    }
                    .padding(all = 8.dp)
                    .rotate(-180f),
                icon = R.drawable.ic_arrow_right,
                size = IconSize.Large,
            )
        }

        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            PeriodLabel(period, onShowChoosePeriodModal, onThisMonth)
        }

        if (period.month != null) {
            NivyIcon(
                modifier = Modifier
                    .size(48.dp)
                    .clip(PillShape)
                    .clickable {
                        onNextMonth()
                    }
                    .padding(all = 8.dp),
                icon = R.drawable.ic_arrow_right,
                size = IconSize.Large,
            )
        }

        Spacer(Modifier.width(8.dp))
    }
}

// The period's name, a button that opens the choice of another period, and the × back to this
// month.
@Composable
private fun PeriodLabel(
    period: TimePeriod,
    onShowChoosePeriodModal: () -> Unit,
    onThisMonth: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            // Not PillShape, whose circle would cut words about as tall as they're wide.
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onShowChoosePeriodModal)
            // As much as the × has after it, or the calendar before it: what's seen is in the bar's middle.
            .roomToSpare(
                start = if (onThisMonth != null) 12.dp else 0.dp,
                end = if (onThisMonth != null) 0.dp else 6.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PeriodName(period, Modifier.weight(1f, fill = false))

        if (onThisMonth != null) {
            ClearIcon(
                onClear = onThisMonth,
                label = stringResource(R.string.month_this_month),
                modifier = Modifier.height(48.dp)
            )
        }
    }
}

// The period's name after a calendar, in the room left. A month's that doesn't fit on a line, as beside the
// × on a narrow phone with larger text, is written short, "Sep", rather than broken in two, and TalkBack
// still says it whole; days too long for a line, "Sep 25, 2023 - Oct 24, 2023", go on onto the next. Where
// each of the two only fits without the calendar, as on a narrow phone, it's the calendar that goes.
@Composable
private fun PeriodName(period: TimePeriod, modifier: Modifier = Modifier) {
    val whole = periodLabel(period)
    val short = periodLabel(period, shortMonth = true)
    val style = MaterialTheme.typography.bodyLarge.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold
    )
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        fun linesAfter(start: Dp): Int {
            val room = with(density) { (constraints.maxWidth - start.roundToPx()).coerceAtLeast(0) }
            return measurer.measure(whole, style, constraints = Constraints(maxWidth = room)).lineCount
        }

        val lines = linesAfter(CalendarRoom)
        val shortened = short != whole && lines > 1
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (lines <= 2 || linesAfter(NoCalendarRoom) > 2) {
                NivyIcon(
                    icon = R.drawable.ic_calendar,
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(4.dp))
            } else {
                Spacer(Modifier.width(NoCalendarRoom))
            }
            ButtonText(
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .thenIf(shortened) { semantics { contentDescription = whole } },
                text = if (shortened) short else whole,
                style = style
            )
        }
    }
}

// Before the name: the calendar and the gap after it or, without one, as much as there is before what the
// calendar draws, so that what's seen stays in the middle.
private val CalendarRoom = 36.dp
private val NoCalendarRoom = 6.dp

/**
 * The [period]'s name on a button that opens the choice of another. Where it's days too long for a line, it
 * breaks between the two dates, "Dec 25, 2026 -" over "Jan 24, 2027", and in one only before its year, where
 * even that has no room.
 */
@Composable
@ReadOnlyComposable
fun periodLabel(period: TimePeriod, shortMonth: Boolean = false): String = period.toDisplayShort(
    startDateOfMonth = LocalPeriodState.current.startDayOfMonth,
    timeConverter = LocalTimeConverter.current,
    timeProvider = LocalTimeProvider.current,
    timeFormatter = LocalTimeFormatter.current,
    shortMonth = shortMonth,
).let { if (" - " in it) it.replace(InADate) { space -> space.value.unbroken() } else it }

// The spaces of a range's dates, but for those before a year, and the one before the dash.
private val InADate = Regex("(?<!-) (?!\\d{4}\\b)")

/**
 * Goes back to this month, the period the screens start on, through [select]: what a period's ×
 * does. None while [period] is this month, so the × shows only when there's somewhere to go back.
 */
@Composable
fun backToThisMonth(period: TimePeriod, select: (TimePeriod) -> Unit): (() -> Unit)? {
    val thisMonth = TimePeriod.currentMonth(LocalPeriodState.current.startDayOfMonth, LocalTimeProvider.current)
    // Remembered whatever the period, in this function's own group. @ReadOnlyComposable, which lint
    // asked for while the compiler remembered the lambda out of sight, takes the group away: going
    // back to this month then dropped a slot from the caller's state (the crash in Insights).
    val back = remember(thisMonth, select) { { select(thisMonth) } }
    return if (period == thisMonth) null else back
}

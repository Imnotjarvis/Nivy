package com.nivy.wallet.ui.theme.wallet

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.nivy.design.utils.thenIf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.base.time.impl.DeviceTimeProvider
import com.nivy.wallet.NivyComponentPreview
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.ui.theme.components.ClearIcon
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.ui.theme.components.NivyIcon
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
    // Null where there's no other period to choose: the label then isn't a button.
    onShowChoosePeriodModal: (() -> Unit)?,
    // Null while the period is this month, or where it can't change: no × then.
    onThisMonth: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .border(SoftOutline, PillShape),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(20.dp))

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

        Spacer(Modifier.width(20.dp))
    }
}

// The period's name, a button where there's another period to choose, and the × back to this month.
@Composable
private fun PeriodLabel(
    period: TimePeriod,
    onShowChoosePeriodModal: (() -> Unit)?,
    onThisMonth: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(PillShape)
            .thenIf(onShowChoosePeriodModal != null) {
                clickable { onShowChoosePeriodModal?.invoke() }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        NivyIcon(
            icon = R.drawable.ic_calendar,
            tint = MaterialTheme.colorScheme.onSurface
        )

        Spacer(Modifier.width(4.dp))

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

// The period's name, in the room left. A month's that doesn't fit on a line, as beside the × on a narrow
// phone with larger text, is written short, "Sep", rather than broken in two, and TalkBack still says it
// whole; days too long for a line, "Sep 25, 2023 - Oct 24, 2023", go on onto the next.
@Composable
private fun PeriodName(period: TimePeriod, modifier: Modifier = Modifier) {
    val whole = periodName(period)
    val short = periodName(period, shortMonth = true)
    val style = MaterialTheme.typography.bodyLarge.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold
    )
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val shortened = short != whole &&
            measurer.measure(whole, style, maxLines = 1).size.width > constraints.maxWidth
        Text(
            modifier = Modifier.thenIf(shortened) { semantics { contentDescription = whole } },
            text = if (shortened) short else whole,
            style = style
        )
    }
}

@Composable
@ReadOnlyComposable
private fun periodName(period: TimePeriod, shortMonth: Boolean = false): String = period.toDisplayShort(
    startDateOfMonth = LocalPeriodState.current.startDayOfMonth,
    timeConverter = LocalTimeConverter.current,
    timeProvider = LocalTimeProvider.current,
    timeFormatter = LocalTimeFormatter.current,
    shortMonth = shortMonth,
)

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

@Preview
@Composable
private fun Preview() {
    NivyComponentPreview {
        PeriodSelector(
            period = TimePeriod.currentMonth(
                startDayOfMonth = 1,
                timeProvider = DeviceTimeProvider(),
            ), // preview
            onPreviousMonth = { },
            onNextMonth = { },
            onShowChoosePeriodModal = {},
            onThisMonth = null,
        )
    }
}

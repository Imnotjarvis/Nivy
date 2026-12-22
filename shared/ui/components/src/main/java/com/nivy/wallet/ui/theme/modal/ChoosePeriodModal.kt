package com.nivy.wallet.ui.theme.modal

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.base.model.IntervalType
import com.nivy.domain.RootScreen
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.Month.Companion.fromMonthValue
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.design.utils.isKeyboardVisible
import com.nivy.ui.R
import com.nivy.design.system.colors.Gray
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.ui.theme.components.ChoiceChip
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.IntervalPicker
import com.nivy.wallet.ui.theme.components.MonthPicker
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.util.UUID
import java.util.concurrent.TimeUnit
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.typography.numberBodyLarge
import androidx.compose.runtime.LaunchedEffect

data class ChoosePeriodModalData(
    val id: UUID = UUID.randomUUID(),
    val period: TimePeriod
)

/**
 * Picks a period, and hands it to [onPeriodSelected]. What it's for is the caller's: a screen makes
 * it the period the app's screens show (PeriodState), a filter keeps it to itself.
 */
@Suppress("ParameterNaming")
@Composable
fun BoxWithConstraintsScope.ChoosePeriodModal(
    modal: ChoosePeriodModalData?,

    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onPeriodSelected: (TimePeriod) -> Unit
) {
    // Closing clears the data: the dialog keeps showing the last while it fades out.
    val shown = dialogData(modal)
    var period by remember(shown) {
        mutableStateOf(shown?.period)
    }

    // The year whose months are in sight: the period's as the sheet opens, or this one.
    val timeProvider = LocalTimeProvider.current
    val thisYear = timeProvider.localDateNow().year
    var year by remember(shown) {
        mutableIntStateOf(shown?.period?.year ?: thisYear)
    }

    val modalScrollState = rememberScrollState()

    NivyModal(
        modifier = modifier,
        id = shown?.id,
        visible = modal != null,
        dismiss = dismiss,
        scrollState = modalScrollState,
        primaryAction = {
            ModalDone(
                enabled = period != null && period!!.isValid()
            ) {
                if (period != null) {
                    dismiss()
                    onPeriodSelected(period!!)
                }
            }
        }
    ) {
        Spacer(Modifier.height(32.dp))

        ChooseMonth(
            year = year,
            onYear = { year = it },
            selected = period?.month?.let { YearMonth.of(period?.year ?: thisYear, it.monthValue) },
        ) {
            period = TimePeriod(
                month = fromMonthValue(it.monthValue),
                year = it.year
            )
        }

        Spacer(Modifier.height(24.dp))

        // All time is a range too, up to this time tomorrow, but no date of it was picked: it has a chip
        // of its own and leaves the dates empty. A date picked is up to its day's last moment.
        val range = period?.fromToRange
        val end = with(LocalTimeConverter.current) { range?.to?.toLocalTime() }
        val allTime = range?.from == null && end != null && end != LocalTime.MAX
        FromToRange(
            timeRange = range.takeUnless { allTime }
        ) {
            period = TimePeriod(
                fromToRange = it
            )
        }

        Spacer(Modifier.height(24.dp))

        LastNPeriod(
            modalScrollState = modalScrollState,
            lastNTimeRange = period?.lastNRange,
        ) {
            period = TimePeriod(
                lastNRange = it
            )
        }

        Spacer(Modifier.height(24.dp))

        ChoiceChip(
            modifier = Modifier.padding(start = 24.dp),
            text = stringResource(R.string.all_time),
            chosen = allTime,
        ) {
            period = TimePeriod(
                fromToRange = FromToTimeRange(
                    from = null,
                    to = timeProvider.utcNow().plusSeconds(TimeUnit.HOURS.toSeconds(24L))
                )
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
@Suppress("ParameterNaming")
private fun ColumnScope.ChooseMonth(
    year: Int,
    onYear: (Int) -> Unit,
    selected: YearMonth?,
    onSelected: (YearMonth) -> Unit,
) {
    Text(
        modifier = Modifier
            .padding(start = 24.dp),
        text = stringResource(R.string.choose_month),
        style = MaterialTheme.typography.titleLarge.copy(
            color = if (selected != null) MaterialTheme.colorScheme.onSurface else Gray,
            fontWeight = FontWeight.ExtraBold
        )
    )

    Spacer(Modifier.height(24.dp))

    MonthPicker(
        year = year,
        picked = selected,
        onYear = onYear,
        onPick = onSelected,
    )
}

@Composable
@Suppress("ParameterNaming")
private fun ColumnScope.FromToRange(
    timeRange: FromToTimeRange?,
    onSelected: (FromToTimeRange?) -> Unit,
) {
    Text(
        modifier = Modifier
            .padding(start = 24.dp),
        text = stringResource(R.string.or_custom_range),
        style = MaterialTheme.typography.titleLarge.copy(
            color = if (timeRange != null) MaterialTheme.colorScheme.onSurface else Gray,
            fontWeight = FontWeight.ExtraBold
        )
    )

    Spacer(Modifier.height(16.dp))

    val converter = LocalTimeConverter.current
    IntervalFromToDate(
        border = IntervalBorder.FROM,
        dateTime = with(converter) { timeRange?.from?.toLocalDateTime() },
        otherEndDateTime = with(converter) { timeRange?.to?.toLocalDateTime() }
    ) { from ->
        onSelected(
            if (from == null && timeRange?.to == null) {
                null
            } else {
                timeRange?.copy(
                    from = with(converter) { from?.toUTC() }
                ) ?: FromToTimeRange(
                    from = with(converter) { from?.toUTC() },
                    to = null
                )
            }
        )
    }

    Spacer(Modifier.height(12.dp))

    IntervalFromToDate(
        border = IntervalBorder.TO,
        dateTime = with(converter) { timeRange?.to?.toLocalDateTime() },
        otherEndDateTime = with(converter) { timeRange?.from?.toLocalDateTime() },
    ) { to ->
        onSelected(
            if (timeRange?.from == null && to == null) {
                null
            } else {
                timeRange?.copy(
                    to = with(converter) { to?.plusDays(1)?.minusNanos(1)?.toUTC() }
                ) ?: FromToTimeRange(
                    from = null,
                    to = with(converter) { to?.plusDays(1)?.minusNanos(1)?.toUTC() }
                )
            }
        )
    }
}

@Composable
@Suppress("ParameterNaming")
private fun IntervalFromToDate(
    border: IntervalBorder,
    dateTime: LocalDateTime?,
    otherEndDateTime: LocalDateTime?,
    onSelected: (LocalDateTime?) -> Unit
) {
    // looked up on tap, so previews without the activity still draw
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .clip(PillShape)
            .border(SoftOutline, PillShape)
            .clickable {
                (context as RootScreen).pickDate(
                    minDate = if (border == IntervalBorder.TO) {
                        otherEndDateTime
                            ?.toLocalDate()
                            ?.plusDays(1)
                    } else {
                        null
                    },
                    maxDate = if (border == IntervalBorder.FROM) {
                        otherEndDateTime
                            ?.toLocalDate()
                            ?.minusDays(1)
                    } else {
                        null
                    },
                    initialDate = dateTime?.toLocalDate()
                ) {
                    onSelected(it.atStartOfDay())
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        Text(
            modifier = Modifier
                .padding(
                    vertical = 16.dp,
                ),
            text = if (border == IntervalBorder.FROM) {
                stringResource(R.string.from)
            } else {
                stringResource(
                    R.string.to
                )
            },
            // In the text's color, set or not: the date beside it says it's set.
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold
            )
        )

        if (dateTime != null) {
            Spacer(Modifier.width(16.dp))
        } else {
            Spacer(Modifier.weight(1f))
        }

        Text(
            text = dateTime?.let {
                with(LocalTimeFormatter.current) { it.format(TimeFormatter.Style.DateOnly(includeWeekDay = false)) }
            }
                ?: stringResource(R.string.add_date),
            style = MaterialTheme.typography.numberBodyLarge.copy(
                color = if (dateTime != null) MaterialTheme.colorScheme.onSurface else Gray,
                fontWeight = FontWeight.Bold
            )
        )

        if (dateTime != null) {
            Spacer(Modifier.weight(1f))

            CircleButtonFilled(
                icon = R.drawable.ic_dismiss
            ) {
                onSelected(null)
            }

            Spacer(Modifier.width(4.dp))
        } else {
            Spacer(Modifier.width(24.dp))
        }
    }
}

private enum class IntervalBorder {
    FROM, TO
}

@Composable
@Suppress("ParameterNaming")
private fun ColumnScope.LastNPeriod(
    modalScrollState: ScrollState,
    lastNTimeRange: LastNTimeRange?,

    onSelected: (LastNTimeRange) -> Unit
) {
    // Scroll the input into view once the keyboard has opened.
    val keyboardShown = isKeyboardVisible()
    LaunchedEffect(keyboardShown) {
        if (keyboardShown) {
            delay(200)
            modalScrollState.animateScrollTo(modalScrollState.maxValue)
        }
    }

    IntervalPicker(
        intervalN = lastNTimeRange?.periodN ?: 0,
        intervalType = lastNTimeRange?.periodType,
        label = {
            Text(
                text = stringResource(R.string.or_in_the_last),
                style = MaterialTheme.typography.titleLarge.copy(
                    color = if (lastNTimeRange != null) MaterialTheme.colorScheme.onSurface else Gray,
                    fontWeight = FontWeight.ExtraBold
                )
            )
        },
        onSetIntervalN = {
            onSelected(
                lastNTimeRange?.copy(
                    periodN = it
                ) ?: com.nivy.wallet.data.model.LastNTimeRange(
                    periodN = it,
                    periodType = IntervalType.WEEK
                )
            )
        },
        onSetIntervalType = {
            onSelected(
                lastNTimeRange?.copy(
                    periodType = it
                ) ?: com.nivy.wallet.data.model.LastNTimeRange(
                    periodN = 1,
                    periodType = it
                )
            )
        }
    )
}

@Preview
@Composable
private fun Preview_MonthSelected() {
    NivyPreview {
        ChoosePeriodModal(
            modal = ChoosePeriodModalData(
                period = TimePeriod(
                    month = fromMonthValue(3)
                )
            ),
            dismiss = {}
        ) {
        }
    }
}

@Preview
@Composable
private fun Preview_FromTo() {
    NivyPreview {
        ChoosePeriodModal(
            modal = ChoosePeriodModalData(
                period = TimePeriod(
                    fromToRange = FromToTimeRange(
                        from = LocalTimeProvider.current.utcNow(),
                        to = LocalTimeProvider.current.utcNow()
                            .plusSeconds(TimeUnit.DAYS.toSeconds(36L))
                    )
                )
            ),
            dismiss = {}
        ) {
        }
    }
}

@Preview
@Composable
private fun Preview_LastN() {
    NivyPreview {
        ChoosePeriodModal(
            modal = ChoosePeriodModalData(
                period = TimePeriod(
                    lastNRange = LastNTimeRange(
                        periodN = 1,
                        periodType = IntervalType.WEEK
                    )
                )
            ),
            dismiss = {}
        ) {
        }
    }
}

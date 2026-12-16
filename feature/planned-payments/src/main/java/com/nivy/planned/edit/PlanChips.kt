package com.nivy.planned.edit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.ui.edit.core.CardChip
import com.nivy.wallet.ui.edit.core.CategoryChip
import com.nivy.wallet.ui.edit.core.ChipIconInset
import com.nivy.wallet.ui.edit.core.ChipSlot
import com.nivy.wallet.ui.edit.core.EditorChip
import com.nivy.wallet.ui.edit.core.EditorChipRow
import com.nivy.wallet.ui.edit.core.SwitchChip
import java.time.LocalDateTime

/**
 * What the plan has besides its title and description, in one wrapping row of chips: its category,
 * its schedule and, for one that repeats and ends, its end date (a tap on either opens the
 * schedule, through [onSchedule]), the card it's paid with, and whether it's added automatically.
 */
@Composable
internal fun PlanChips(
    state: EditPlannedScreenState,
    onEvent: (EditPlannedScreenEvent) -> Unit,
    onSchedule: () -> Unit,
    onChooseCategory: () -> Unit,
) {
    val schedule = scheduleShown(
        startDate = state.startDate,
        intervalN = state.intervalN,
        intervalType = state.intervalType,
        oneTime = state.oneTime,
        endDate = state.endDate,
    )
    EditorChipRow {
        ChipSlot { CategoryChip(category = state.category, onClick = onChooseCategory) }

        ChipSlot { ScheduleChip(schedule = schedule, onClick = onSchedule) }

        val until = (schedule as? ScheduleShown.Repeating)?.until
        if (until != null) {
            ChipSlot {
                EditorChip(
                    text = endsText(until),
                    icon = R.drawable.ic_calendar,
                    set = true,
                    onClick = onSchedule,
                )
            }
        }

        if (state.creditCards.isNotEmpty()) {
            ChipSlot {
                CardChip(
                    cards = state.creditCards,
                    selected = state.creditCard,
                    onSelect = { onEvent(EditPlannedScreenEvent.OnCreditCardChanged(it)) },
                )
            }
        }

        // Added on its due date as the app opens, without a Pay or Get tap.
        ChipSlot {
            SwitchChip(
                on = state.automatic,
                offText = stringResource(R.string.planned_automatic),
                onText = stringResource(R.string.planned_added_automatically),
                icon = R.drawable.ic_refresh,
                onChange = { onEvent(EditPlannedScreenEvent.OnAutomaticChanged(it)) },
                iconInset = ChipIconInset,
            )
        }
    }
}

/** When the plan falls: an offer to set it, its one date, or how often from when. */
@Composable
private fun ScheduleChip(schedule: ScheduleShown, onClick: () -> Unit) {
    val set = schedule != ScheduleShown.None
    EditorChip(
        text = scheduleText(schedule),
        icon = if (set) R.drawable.ic_planned_payments else R.drawable.ic_plus,
        set = set,
        onClick = onClick,
    )
}

/**
 * When a plan falls, in the words its schedule chip and its row in the plans' list both use: its
 * one date, "Planned for Dec 12", or how often from when, "Every month from Dec 1"; without a
 * schedule yet, the chip's offer to set one, "Add date".
 */
@Composable
@ReadOnlyComposable
internal fun scheduleText(schedule: ScheduleShown): String = when (schedule) {
    ScheduleShown.None -> stringResource(R.string.plan_add_date)

    is ScheduleShown.Once -> stringResource(R.string.planned_for_date, schedule.date.dateText())

    is ScheduleShown.Repeating -> stringResource(
        R.string.schedule_from,
        pluralStringResource(everyPlural(schedule.intervalType), schedule.intervalN, schedule.intervalN),
        schedule.from.dateText(),
    )
}

/**
 * The last day a repeating plan falls on, as its chip and its row in the plans' list say it: "Ends
 * Nov 30, 2027".
 */
@Composable
@ReadOnlyComposable
internal fun endsText(until: LocalDateTime): String = stringResource(R.string.ends_date, until.dateText())

// "Nov 20", or "Dec 31, 2027" in another year, as the plans' list says it.
@Composable
@ReadOnlyComposable
private fun LocalDateTime.dateText(): String = with(LocalTimeFormatter.current) {
    format(TimeFormatter.Style.DateOnly(includeWeekDay = false))
}

package com.nivy.planned.edit

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nivy.ui.R
import com.nivy.wallet.ui.edit.core.AmountTyping
import com.nivy.wallet.ui.edit.core.EditorRow
import com.nivy.wallet.ui.edit.core.EditorSwitchRow
import com.nivy.wallet.ui.edit.core.RowIcon

/** The rows only a plan has, its last. A tap on either closes the number keys first ([typing]). */
@Composable
internal fun PlanRows(
    state: EditPlannedScreenState,
    typing: AmountTyping,
    open: OpenModals,
    onEvent: (EditPlannedScreenEvent) -> Unit,
) {
    ScheduleRow(
        schedule = state.schedule,
        loaded = state.form.loaded,
        onClick = typing.closing { open.schedule = state.scheduleModalData() },
    )

    EditorSwitchRow(
        name = stringResource(R.string.planned_automatic),
        on = state.automatic,
        onChange = {
            typing.close()
            onEvent(EditPlannedScreenEvent.OnAutomaticChanged(it))
        },
    ) {
        RowIcon(R.drawable.ic_refresh)
    }
}

/** What the plan is: how often it repeats, or the one day it's planned for, once that's set. */
@Composable
private fun ScheduleRow(schedule: ScheduleShown, loaded: Boolean, onClick: () -> Unit) {
    val words = scheduleWords(schedule)
    EditorRow(
        name = words.name,
        value = words.value,
        offers = schedule == ScheduleShown.None,
        note = words.note,
        loaded = loaded,
        onClick = onClick,
    ) {
        RowIcon(R.drawable.ic_planned_payments)
    }
}

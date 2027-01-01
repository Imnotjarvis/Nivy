package com.nivy.planned.edit

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.wallet.ui.edit.core.OpenDialogs
import com.nivy.wallet.ui.theme.modal.RecurringRuleModal
import com.nivy.wallet.ui.theme.modal.RecurringRuleModalData
import com.nivy.wallet.ui.theme.modal.edit.DescriptionModal

/** Which of the editor's modals is open, and what the open one was opened with. */
@Stable
internal class OpenModals : OpenDialogs() {
    var description by mutableStateOf(false)
    var schedule by mutableStateOf<RecurringRuleModalData?>(null)
}

/** The schedule dialog's start: the plan's schedule as it is. */
internal fun EditPlannedScreenState.scheduleModalData() = RecurringRuleModalData(
    initialStartDate = startDate,
    initialIntervalN = intervalN,
    initialIntervalType = intervalType,
    initialOneTime = oneTime,
    initialEndDate = endDate,
)

/**
 * The modals only a plan has, each shown while [open] says so. [afterSchedule] runs once the schedule a new
 * plan asks for is set, for what comes next.
 */
@Composable
internal fun BoxWithConstraintsScope.EditPlannedModals(
    open: OpenModals,
    state: EditPlannedScreenState,
    onEvent: (EditPlannedScreenEvent) -> Unit,
    afterSchedule: () -> Unit,
) {
    DescriptionModal(
        visible = open.description,
        description = state.description,
        onDescriptionChanged = { onEvent(EditPlannedScreenEvent.OnDescriptionChanged(it)) },
        dismiss = { open.description = false }
    )

    RecurringRuleModal(
        modal = open.schedule,
        onRuleChanged = {
            onEvent(EditPlannedScreenEvent.OnRuleChanged(it))
            afterSchedule()
        },
        dismiss = { open.schedule = null }
    )
}

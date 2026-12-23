package com.nivy.planned.edit

import com.nivy.navigation.EditPlannedScreen
import com.nivy.wallet.ui.edit.core.NewItemStep

/**
 * Whether the plan the editor was [opened] on, with this [title], lacks what [step] asks for. Its type is only
 * asked for when the editor was opened with nothing given; a saved plan is asked for nothing.
 */
internal fun EditPlannedScreenState.lacks(step: NewItemStep, opened: EditPlannedScreen, title: String): Boolean =
    opened.plannedPaymentRuleId == null && when (step) {
        NewItemStep.Type -> opened.accountId == null
        NewItemStep.Amount -> amount == 0.0
        NewItemStep.Category -> category == null
        NewItemStep.Schedule -> schedule == ScheduleShown.None
        NewItemStep.Title -> title.isBlank()
    }

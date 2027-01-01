package com.nivy.planned.edit

import androidx.compose.runtime.Immutable
import com.nivy.base.model.IntervalType
import com.nivy.navigation.EditPlannedScreen
import com.nivy.wallet.ui.edit.core.ItemFormEvent
import com.nivy.wallet.ui.edit.core.ItemFormState
import com.nivy.wallet.ui.theme.modal.PlanSchedule
import java.time.LocalDateTime

/** The plan's [form], as a quick add's, and what only a plan has. */
@Immutable
data class EditPlannedScreenState(
    val form: ItemFormState,
    val description: String?,
    val startDate: LocalDateTime? = null,
    val intervalN: Int? = null,
    val intervalType: IntervalType? = null,
    val oneTime: Boolean = false,
    // The last day a repeating plan can fall on; null when it doesn't end.
    val endDate: LocalDateTime? = null,
    // Added on its due date when the app opens, without a Pay or Get tap.
    val automatic: Boolean = false,
)

/** What the editor shows until its plan is read: what it was opened with, and nothing of the last one. */
internal fun EditPlannedScreen.unread() = EditPlannedScreenState(
    form = ItemFormState(type = type, amount = amount ?: 0.0, initialTitle = title),
    description = description,
)

sealed interface EditPlannedScreenEvent {
    data class OnForm(val event: ItemFormEvent) : EditPlannedScreenEvent
    data class OnRuleChanged(val schedule: PlanSchedule) : EditPlannedScreenEvent
    data class OnDescriptionChanged(val newDescription: String?) : EditPlannedScreenEvent
    data class OnAutomaticChanged(val automatic: Boolean) : EditPlannedScreenEvent
}

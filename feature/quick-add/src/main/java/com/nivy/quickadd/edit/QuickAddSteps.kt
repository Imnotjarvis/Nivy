package com.nivy.quickadd.edit

import com.nivy.navigation.EditQuickAddScreen
import com.nivy.wallet.ui.edit.core.NewItemStep

/**
 * Whether the quick add the editor was [opened] on, with this [title], lacks what [step] asks for. Its type is
 * only asked for when the editor was opened with nothing given; a saved quick add is asked for nothing.
 */
internal fun EditQuickAddState.lacks(step: NewItemStep, opened: EditQuickAddScreen, title: String): Boolean =
    opened.quickAddId == null && when (step) {
        NewItemStep.Type -> opened.accountId == null
        NewItemStep.Amount -> amount == 0.0
        NewItemStep.Category -> category == null
        NewItemStep.Schedule -> false
        NewItemStep.Title -> title.isBlank()
    }

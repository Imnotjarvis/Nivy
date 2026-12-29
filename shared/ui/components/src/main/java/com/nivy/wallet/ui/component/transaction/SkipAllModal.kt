package com.nivy.wallet.ui.component.transaction

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nivy.data.model.Transaction
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.modal.DeleteModal
import com.nivy.wallet.ui.theme.modal.dialogData
import kotlinx.collections.immutable.ImmutableList

/**
 * What a page asks when its Overdue section's Skip all is tapped, saying how many payments [onSkip] is given:
 * the page's [overdue] ones, which that section lists.
 */
@Composable
fun BoxWithConstraintsScope.SkipAllModal(
    visible: Boolean,
    overdue: ImmutableList<Transaction>,
    dismiss: () -> Unit,
    onSkip: (List<Transaction>) -> Unit,
) {
    // The last one paid or skipped under it, it closes, still asking about that one as it fades out.
    val asked = dialogData(overdue, visible = overdue.isNotEmpty())
    val close by rememberUpdatedState(dismiss)
    LaunchedEffect(visible, overdue.isEmpty()) {
        if (visible && overdue.isEmpty()) close()
    }

    DeleteModal(
        visible = visible,
        title = stringResource(R.string.confirm_skip_all),
        description = pluralStringResource(R.plurals.confirm_skip_all_description, asked.size, asked.size),
        buttonText = stringResource(R.string.skip_all),
        iconStart = R.drawable.ic_agreed,
        dismiss = dismiss,
    ) {
        onSkip(asked)
        dismiss()
    }
}

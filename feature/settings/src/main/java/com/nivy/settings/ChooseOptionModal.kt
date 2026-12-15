package com.nivy.settings

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.nivy.wallet.ui.theme.components.ChoiceRow
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import java.util.UUID

/**
 * A dialog to choose one of [options], each a [ChoiceRow] showing its [label] in [style]: the
 * [selected] one is filled with the accent and has a tick before its label; the others are outlined.
 * Choosing one closes it. [tag] names each row for the UI tests.
 */
@Composable
internal fun <T> BoxWithConstraintsScope.ChooseOptionModal(
    id: UUID,
    visible: Boolean,
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    style: TextStyle,
    tag: (T) -> String,
    dismiss: () -> Unit,
    onSelect: (T) -> Unit,
) {
    NivyModal(
        id = id,
        visible = visible,
        dismiss = dismiss,
        primaryAction = { },
    ) {
        Spacer(Modifier.height(32.dp))

        ModalTitle(text = title)

        Spacer(Modifier.height(16.dp))

        for (option in options) {
            ChoiceRow(
                modifier = Modifier.testTag(tag(option)),
                text = label(option),
                chosen = option == selected,
                style = style,
            ) {
                onSelect(option)
                dismiss()
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

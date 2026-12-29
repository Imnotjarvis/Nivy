package com.nivy.wallet.ui.theme.modal

import android.os.SystemClock
import com.nivy.design.system.colors.deleteRed
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.blockTouchesBefore
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.NivyNameTextField
import androidx.compose.material3.MaterialTheme

// How long a question takes no touches as it opens: more than between two quick taps.
private const val UnreadMillis = 500L

@Composable
fun BoxWithConstraintsScope.DeleteModal(
    title: String,
    description: String,
    visible: Boolean,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    buttonText: String = stringResource(R.string.delete),
    // None where it only leads to a second question.
    iconStart: Int? = R.drawable.ic_delete,
    onDelete: () -> Unit,
) {
    // Deleting clears what the dialog names: it keeps its words and its button while it fades out.
    val shownTitle = dialogData(title, visible)
    val shownDescription = dialogData(description, visible)
    val shownButtonText = dialogData(buttonText, visible)
    val shownIcon = dialogData(iconStart, visible)
    // Its button can come where the one that opened it was: a second tap there would answer it unread.
    val unreadUntil = remember(dialogOpening(visible)) { SystemClock.uptimeMillis() + UnreadMillis }

    NivyModal(
        modifier = modifier.blockTouchesBefore(unreadUntil),
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            ModalNegativeButton(
                text = shownButtonText,
                iconStart = shownIcon
            ) {
                onDelete()
            }
        }
    ) {
        Spacer(Modifier.height(32.dp))

        ModalTitle(text = shownTitle, color = deleteRed())

        Spacer(Modifier.height(24.dp))

        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = shownDescription,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
        )

        Spacer(Modifier.height(48.dp))
    }
}

@Composable
fun BoxWithConstraintsScope.DeleteConfirmationModal(
    title: String,
    description: String,
    visible: Boolean,
    enableDeletionButton: Boolean,
    onAccountNameChange: (String) -> Unit,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String = stringResource(id = R.string.account_name),
    onDelete: () -> Unit,
) {
    // Each time it opens, nothing's typed.
    var deletionTextFieldValue by remember(dialogOpening(visible)) {
        mutableStateOf(TextFieldValue(""))
    }
    // Closing clears the name its page checks: the button stays on while the dialog fades out.
    val canDelete = dialogData(enableDeletionButton, visible)

    NivyModal(
        modifier = modifier,
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            ModalNegativeButton(
                text = stringResource(R.string.delete),
                iconStart = R.drawable.ic_delete,
                enabled = canDelete
            ) {
                onDelete()
            }
        }
    ) {
        Spacer(Modifier.height(32.dp))

        ModalTitle(text = title, color = deleteRed())

        Spacer(Modifier.height(24.dp))

        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = description,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
        )

        Spacer(Modifier.height(12.dp))

        NivyNameTextField(
            modifier = Modifier
                .padding(start = 28.dp, end = 36.dp),
            underlineModifier = Modifier.padding(start = 24.dp, end = 32.dp),
            value = deletionTextFieldValue,
            hint = hint,
        ) { newValue ->
            deletionTextFieldValue = newValue
            onAccountNameChange(newValue.text)
        }

        Spacer(Modifier.height(48.dp))
    }
}

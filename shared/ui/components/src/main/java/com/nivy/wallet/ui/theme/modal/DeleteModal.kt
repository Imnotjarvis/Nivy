package com.nivy.wallet.ui.theme.modal

import com.nivy.design.system.colors.deleteRed
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.hideKeyboard
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.NivyNameTextField
import java.util.UUID
import androidx.compose.material3.MaterialTheme

@Composable
fun BoxWithConstraintsScope.DeleteModal(
    title: String,
    description: String,
    visible: Boolean,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    id: UUID = UUID.randomUUID(),
    buttonText: String = stringResource(R.string.delete),
    iconStart: Int = R.drawable.ic_delete,
    onDelete: () -> Unit,
) {
    // Deleting clears what the text names: the dialog keeps its words while it fades out.
    val shownDescription = dialogData(description.takeIf { visible }).orEmpty()

    NivyModal(
        modifier = modifier,
        id = id,
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            ModalNegativeButton(
                text = buttonText,
                iconStart = iconStart
            ) {
                onDelete()
            }
        }
    ) {
        Spacer(Modifier.height(32.dp))

        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                color = deleteRed(),
                fontWeight = FontWeight.ExtraBold
            )
        )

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
    id: UUID = UUID.randomUUID(),
    hint: String = stringResource(id = R.string.account_name),
    buttonText: String = stringResource(R.string.delete),
    iconStart: Int = R.drawable.ic_delete,
    onDelete: () -> Unit,
) {
    var deletionTextFieldValue by remember(this) {
        mutableStateOf(TextFieldValue(""))
    }
    NivyModal(
        modifier = modifier,
        id = id,
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            ModalNegativeButton(
                text = buttonText,
                iconStart = iconStart,
                enabled = enableDeletionButton
            ) {
                onDelete()
            }
        }
    ) {
        Spacer(Modifier.height(32.dp))

        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                color = deleteRed(),
                fontWeight = FontWeight.ExtraBold
            )
        )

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

        val view = LocalView.current

        NivyNameTextField(
            modifier = Modifier
                .padding(start = 28.dp, end = 36.dp),
            underlineModifier = Modifier.padding(start = 24.dp, end = 32.dp),
            value = deletionTextFieldValue,
            hint = hint,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done,
                keyboardType = KeyboardType.Text,
                autoCorrectEnabled = true
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    hideKeyboard(view)
                }
            ),
        ) { newValue ->
            deletionTextFieldValue = newValue
            onAccountNameChange(newValue.text)
        }

        Spacer(Modifier.height(48.dp))
    }
}

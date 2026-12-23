package com.nivy.settings

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.nivy.data.insights.InsightsSettings
import com.nivy.design.system.colors.Gray
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.NivyNameTextField
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.modal.ModalSave
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.dialogOpening
import java.util.UUID

/**
 * Insights' OpenRouter key: a field to paste it in, its characters hidden, and in grey what becomes
 * of it. Save keeps what was pasted, in place of any key kept before; while one is kept, Remove key,
 * outlined in the text's color, forgets it. The key kept is never shown, not even in part, and the
 * field is empty each time the sheet opens.
 */
@Composable
internal fun BoxScope.InsightsKeyModal(
    visible: Boolean,
    keyAdded: Boolean,
    dismiss: () -> Unit,
    onSave: (String) -> Unit,
    onRemove: () -> Unit,
) {
    var pasted by remember { mutableStateOf(TextFieldValue("")) }
    // Saving a key or removing it changes this as the sheet closes.
    val removable = dialogData(keyAdded, visible)
    NivyModal(
        id = remember { UUID.randomUUID() },
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            ModalSave(enabled = pasted.text.isNotBlank()) {
                onSave(pasted.text.trim())
                dismiss()
            }
        },
    ) {
        // Forgotten once the sheet has closed, so the key pasted doesn't stay in it.
        DisposableEffect(Unit) { onDispose { pasted = TextFieldValue("") } }
        Spacer(Modifier.height(32.dp))
        ModalTitle(text = stringResource(R.string.insights_openrouter_key))
        Spacer(Modifier.height(24.dp))
        @Suppress("DEPRECATION")
        val hidden = PasswordVisualTransformation()
        NivyNameTextField(
            modifier = Modifier.padding(horizontal = 28.dp),
            value = pasted,
            hint = stringResource(R.string.insights_paste_key),
            visualTransformation = hidden,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
        ) {
            pasted = it
        }
        Spacer(Modifier.height(16.dp))
        SheetLine(stringResource(R.string.insights_key_kept))
        Spacer(Modifier.height(4.dp))
        SheetLine(stringResource(R.string.insights_key_left_out))
        Spacer(Modifier.height(4.dp))
        SheetLine(stringResource(R.string.insights_key_limit))
        if (removable) {
            Spacer(Modifier.height(24.dp))
            NivyOutlinedButton(
                modifier = Modifier.padding(start = 24.dp),
                text = stringResource(R.string.insights_remove_key),
                iconStart = null,
            ) {
                onRemove()
                dismiss()
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * The OpenRouter model Insights asks: its whole id in a field, to change, and in grey what it is.
 * Save asks the id typed from then on; saved empty, the default, which the empty field shows.
 */
@Composable
internal fun BoxScope.InsightsModelModal(
    visible: Boolean,
    model: String,
    dismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var typed by remember(dialogOpening(visible)) { mutableStateOf(selectEndTextFieldValue(model)) }
    NivyModal(
        id = remember { UUID.randomUUID() },
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            ModalSave {
                onSave(typed.text.trim())
                dismiss()
            }
        },
    ) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(text = stringResource(R.string.insights_model))
        Spacer(Modifier.height(24.dp))
        NivyNameTextField(
            modifier = Modifier.padding(horizontal = 28.dp),
            value = typed,
            hint = InsightsSettings.DefaultModel,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
            ),
        ) {
            typed = it
        }
        Spacer(Modifier.height(16.dp))
        SheetLine(stringResource(R.string.insights_model_hint))
        Spacer(Modifier.height(24.dp))
    }
}

// A grey line under a sheet's field, at the page text's edge.
@Composable
private fun SheetLine(text: String) {
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
    )
}

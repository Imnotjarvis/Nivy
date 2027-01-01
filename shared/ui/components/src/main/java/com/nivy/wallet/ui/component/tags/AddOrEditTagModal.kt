package com.nivy.wallet.ui.component.tags

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import arrow.core.raise.either
import com.nivy.data.model.Tag
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.wallet.ui.theme.components.DeleteButton
import com.nivy.wallet.ui.theme.components.NivyTitleTextField
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.ModalAddSave
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.dialogOpening
import com.nivy.ui.R

@Composable
fun BoxWithConstraintsScope.AddOrEditTagModal(
    modifier: Modifier = Modifier,
    visible: Boolean = false,
    initialTag: Tag? = null,
    onTagAdd: (String) -> Unit = {},
    onTagEdit: (Tag) -> Unit = {},
    onTagDelete: (Tag) -> Unit = {},
    onDismiss: () -> Unit
) {
    val titleFocus = remember { FocusRequester() }

    // Closing clears the tag: the dialog keeps showing the last while it fades out.
    val tag = dialogData(initialTag, visible)
    var name by remember(dialogOpening(visible)) {
        mutableStateOf(selectEndTextFieldValue(initialTag?.name?.value))
    }

    NivyModal(
        modifier = modifier,
        visible = visible,
        dismiss = onDismiss,
        primaryAction = {
            // Add when the tag is new, Save when it's renamed.
            ModalAddSave(
                item = tag,
                enabled = name.text.isNotBlank(),
                onClick = {
                    if (tag != null) {
                        val updatedTag = either {
                            tag.copy(
                                name = NotBlankTrimmedString.from(name.text).bind()
                            )
                        }.getOrNull()

                        if (updatedTag != null) {
                            onTagEdit(updatedTag)
                        }
                    } else {
                        onTagAdd(name.text)
                    }
                    onDismiss()
                },
            )
        }
    ) {
        Spacer(Modifier.height(32.dp))

        Row(
            modifier = Modifier
                .padding(start = 0.dp, end = 32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ModalTitle(text = if (tag == null) "Tag Name" else "Edit Tag Name")

            Spacer(modifier = Modifier.weight(1f))

            if (tag != null) {
                DeleteButton(
                    onClick = {
                        onTagDelete(tag)
                    }
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        NivyTitleTextField(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .focusRequester(titleFocus),
            value = name,
            hint = stringResource(R.string.enter_tag_name),
        ) {
            name = it
        }

        LaunchedEffect(titleFocus) {
            titleFocus.requestFocus()
        }
    }
}

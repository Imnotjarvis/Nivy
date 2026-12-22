package com.nivy.wallet.ui.theme.modal

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.nivy.wallet.ui.theme.components.NivyNameTextField
import androidx.compose.runtime.LaunchedEffect

@Composable
fun ModalNameInput(
    hint: String,
    autoFocusKeyboard: Boolean,
    textFieldValue: TextFieldValue,
    setTextFieldValue: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nameFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (autoFocusKeyboard) {
            nameFocus.requestFocus()
        }
    }

    NivyNameTextField(
        modifier = modifier
            .padding(start = 24.dp, end = 28.dp)
            .focusRequester(nameFocus),
        value = textFieldValue,
        hint = hint,
        onValueChange = setTextFieldValue,
    )
}

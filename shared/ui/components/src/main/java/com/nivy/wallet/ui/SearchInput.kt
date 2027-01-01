package com.nivy.wallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.outline
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.NivyTextField
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nivy.design.utils.hideKeyboard
import kotlinx.coroutines.flow.first

@Composable
fun SearchInput(
    searchQueryTextFieldValue: TextFieldValue,
    hint: String,
    modifier: Modifier = Modifier,
    // The room at its sides: a page's, or 24 dp in a dialog whose choices have as much.
    sides: Dp = 16.dp,
    focus: Boolean = true,
    showClearIcon: Boolean = true,
    // What the keyboard's Done does once it closes the keyboard.
    onSubmit: () -> Unit = {},
    // Given, a back arrow takes the lens's place, as on a page that is only for searching; it's
    // as tall as the field, 48 dp, and as wide as the lens's place.
    onBack: (() -> Unit)? = null,
    onSetSearchQueryTextField: (TextFieldValue) -> Unit
) {
    val searchFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = sides)
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.surface)
            .outline(SoftOutline, PillShape)
            // A tap anywhere on the bar types in it: the field itself is only as wide as its text. The
            // field keeps the focus once the keyboard is closed, so the keyboard is asked for too.
            .pointerInput(keyboard) {
                detectTapGestures {
                    searchFocus.requestFocus()
                    keyboard?.show()
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(BackHeight)
                    .clickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                NivyIcon(icon = R.drawable.ic_back, contentDescription = stringResource(R.string.back))
            }
        } else {
            NivyIcon(icon = R.drawable.ic_search, modifier = Modifier.weight(1f))
        }

        val view = LocalView.current
        // The clear icon shows at the end of the text's place, so that the lens and the text stay
        // where they are once it does.
        Box(
            modifier = Modifier.weight(5f),
            contentAlignment = Alignment.CenterEnd
        ) {
            NivyTextField(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = if (showClearIcon) ClearIconWidth else 0.dp)
                    .padding(vertical = 12.dp)
                    .focusRequester(searchFocus),
                value = searchQueryTextFieldValue,
                hint = hint,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                // A hint wider than the field ends with an ellipsis instead of growing it.
                hintLines = 1,
                keyboardActions = KeyboardActions(
                    onDone = {
                        hideKeyboard(view)
                        onSubmit()
                    }
                ),
                onValueChange = onSetSearchQueryTextField,
            )

            if (showClearIcon && searchQueryTextFieldValue.text.isNotEmpty()) {
                // Only once there's text to clear. No taller than the text, so that the bar keeps its
                // height once it shows: with nothing else to tap above or below it, a tap 48 dp tall
                // around it still reaches it.
                Box(
                    modifier = Modifier
                        .clickable(role = Role.Button) {
                            onSetSearchQueryTextField(selectEndTextFieldValue(""))
                        }
                        .padding(horizontal = 12.dp),
                ) {
                    NivyIcon(
                        modifier = Modifier.size(24.dp),
                        icon = R.drawable.ic_dismiss,
                        contentDescription = stringResource(R.string.clear_search),
                    )
                }
            }
        }

        if (focus) {
            val page = LocalLifecycleOwner.current.lifecycle
            LaunchedEffect(Unit) {
                // On the page behind while Back is held, it waits to be shown: the keyboard would open
                // over the page that's still there.
                page.currentStateFlow.first { it.isAtLeast(Lifecycle.State.STARTED) }
                searchFocus.requestFocus()
            }
        }
    }
}

// The clear icon's width, with the room on its sides to tap it.
private val ClearIconWidth = 48.dp

// The back arrow's height, which the field takes: a touch target's.
private val BackHeight = 48.dp

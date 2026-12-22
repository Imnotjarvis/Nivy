package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.hideKeyboard

/**
 * What a field is made of, whatever its look: the text typed in [style], in the text's color, and
 * while there's none its [hint] in the same place. The keyboard's Done closes the keyboard, unless
 * [keyboardActions] say what else it does.
 */
@Suppress("DEPRECATION")
@Composable
internal fun NivyTextField(
    value: TextFieldValue,
    hint: String?,
    style: TextStyle,
    modifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
    hintStyle: TextStyle = style,
    hintColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    hintLines: Int = Int.MAX_VALUE,
    contentAlignment: Alignment = Alignment.CenterStart,
    singleLine: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions(
        capitalization = KeyboardCapitalization.Sentences,
        imeAction = ImeAction.Done,
    ),
    keyboardActions: KeyboardActions? = null,
    onValueChange: (TextFieldValue) -> Unit,
) {
    val view = LocalView.current
    Box(modifier = modifier, contentAlignment = contentAlignment) {
        if (hint != null && value.text.isBlank()) {
            Text(
                text = hint,
                style = hintStyle,
                color = hintColor,
                maxLines = hintLines,
                overflow = TextOverflow.Ellipsis,
            )
        }

        BasicTextField(
            modifier = textModifier,
            value = value,
            onValueChange = onValueChange,
            textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
            singleLine = singleLine,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions ?: KeyboardActions(onDone = { hideKeyboard(view) }),
        )
    }
}

/** A title to type, as big as a page's, over a line 24 dp from both edges. */
@Composable
fun ColumnScope.NivyTitleTextField(
    value: TextFieldValue,
    hint: String,
    modifier: Modifier = Modifier,
    keyboardActions: KeyboardActions? = null,
    onValueChange: (TextFieldValue) -> Unit,
) {
    NivyTextField(
        modifier = modifier,
        textModifier = Modifier.fillMaxWidth(),
        value = value,
        hint = hint,
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
        keyboardActions = keyboardActions,
        onValueChange = onValueChange,
    )

    Spacer(Modifier.height(8.dp))

    NivyDividerLineRounded(modifier = Modifier.padding(horizontal = 24.dp))
}

/**
 * A name to type, over a line: [modifier] places the text and [underlineModifier] the line under it,
 * since dialogs pad them differently; the Column only stacks the two.
 */
@Suppress("ModifierNotUsedAtRoot", "DEPRECATION")
@Composable
fun NivyNameTextField(
    value: TextFieldValue,
    hint: String?,
    modifier: Modifier = Modifier,
    underlineModifier: Modifier = Modifier.padding(horizontal = 24.dp),
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions(
        capitalization = KeyboardCapitalization.Words,
        imeAction = ImeAction.Done,
    ),
    onValueChange: (TextFieldValue) -> Unit,
) {
    Column {
        NivyTextField(
            modifier = modifier,
            value = value,
            hint = hint,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            hintStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            onValueChange = onValueChange,
        )

        Spacer(Modifier.height(8.dp))

        NivyDividerLineRounded(modifier = underlineModifier)
    }
}

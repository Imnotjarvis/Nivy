package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.readableOn
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource

// A Material3 checkbox in Nivy's colors: checked, a box in the accent, as everything chosen is, its
// check readable on it, also where minimal colors turn it into the text color; a gray outline
// when off.
@Composable
private fun NivyCheckbox(
    checked: Boolean,
    modifier: Modifier = Modifier,
    onCheckedChange: (checked: Boolean) -> Unit
) {
    Checkbox(
        modifier = modifier,
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = CheckboxDefaults.colors(
            checkedColor = Nivy,
            uncheckedColor = Gray,
            checkmarkColor = readableOn(Nivy),
        )
    )
}

/** A checkbox and what it's for, across a dialog: its box and its [text] keep 24 dp from the sides, as all else. */
@Composable
fun NivyCheckboxWithText(
    text: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onCheckedChange: (checked: Boolean) -> Unit
) {
    Row(
        modifier = modifier
            .clickableNoIndication(rememberInteractionSource()) {
                onCheckedChange(!checked)
            }
            // The box has 14 dp of its own around it, for a finger.
            .padding(start = 10.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NivyCheckbox(
            checked = checked,
            onCheckedChange = onCheckedChange
        )

        Spacer(modifier = Modifier.width(4.dp))

        Text(
            // One on two lines stays apart from the next one's text.
            modifier = Modifier.padding(vertical = 4.dp),
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

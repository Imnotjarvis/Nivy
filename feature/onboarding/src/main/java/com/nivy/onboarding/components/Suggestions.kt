package com.nivy.onboarding.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.outline
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.components.WrapContentRow
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline
import androidx.compose.material3.MaterialTheme

/** The [suggestions] left, by name, each with what a tap on it does, and Add new after them. */
@Composable
internal fun Suggestions(
    suggestions: Map<String, () -> Unit>,
    onAddNew: () -> Unit
) {
    WrapContentRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        // Add new is the one that's null.
        items = suggestions.toList() + null,
        horizontalMarginBetweenItems = 8.dp,
        verticalMarginBetweenRows = 12.dp
    ) { suggestion ->
        if (suggestion == null) {
            AddNewButton(onClick = onAddNew)
        } else {
            val (name, onAdd) = suggestion
            Suggestion(name = name, onClick = onAdd)
        }
    }
}

@Composable
private fun Suggestion(
    name: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.surfaceVariant, PillShape)
            .clickable {
                onClick()
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(16.dp))

        NivyIcon(icon = R.drawable.ic_plus)

        Spacer(Modifier.width(8.dp))

        Text(
            modifier = Modifier.padding(vertical = 16.dp),
            text = name,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        )

        // As much room after the text as before the icon's drawing, which sits a few dp inside its box.
        Spacer(Modifier.width(22.dp))
    }
}

@Composable
private fun AddNewButton(
    onClick: () -> Unit
) {
    // An offer, outlined as the dialogs' "Add new" is, the suggestions' size beside them.
    Row(
        modifier = Modifier
            .clip(PillShape)
            .outline(SoftOutline, PillShape)
            .clickable {
                onClick()
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(16.dp))

        NivyIcon(
            icon = R.drawable.ic_plus,
            tint = MaterialTheme.colorScheme.onSurface,
        )

        Spacer(Modifier.width(8.dp))

        Text(
            modifier = Modifier.padding(vertical = 16.dp),
            text = stringResource(R.string.add_new),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
        )

        Spacer(Modifier.width(22.dp))
    }
}

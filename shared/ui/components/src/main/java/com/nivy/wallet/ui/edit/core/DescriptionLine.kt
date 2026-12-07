package com.nivy.wallet.ui.edit.core

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.ui.R
import com.nivy.wallet.utils.isNotNullOrBlank

/** Under an editor's title, in line with its text: the description, or an offer to add one; a tap edits it. */
@Composable
fun DescriptionLine(description: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val set = description.isNotNullOrBlank()
    Row(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            modifier = if (set) Modifier.testTag("trn_description") else Modifier,
            text = if (set) description.orEmpty() else stringResource(R.string.add_description),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = if (set) MaterialTheme.colorScheme.onSurface else Gray,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

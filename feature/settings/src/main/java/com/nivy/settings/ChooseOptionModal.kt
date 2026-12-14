package com.nivy.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import java.util.UUID

/**
 * A dialog to choose one of [options], each a row showing its [label] in [style]: the [selected]
 * one is filled with the accent and has a tick before its label; the others are outlined.
 * Choosing one closes it. [tag] names each row for the UI tests.
 */
@Composable
internal fun <T> BoxWithConstraintsScope.ChooseOptionModal(
    id: UUID,
    visible: Boolean,
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    style: TextStyle,
    tag: (T) -> String,
    dismiss: () -> Unit,
    onSelect: (T) -> Unit,
) {
    NivyModal(
        id = id,
        visible = visible,
        dismiss = dismiss,
        primaryAction = { },
    ) {
        Spacer(Modifier.height(32.dp))

        ModalTitle(text = title)

        Spacer(Modifier.height(16.dp))

        for (option in options) {
            val isSelected = option == selected
            val shape = MaterialTheme.shapes.medium
            // Readable on the fill, also where minimal colors turn it into the text color.
            val content = if (isSelected) readableTint(Nivy, White) else MaterialTheme.colorScheme.onSurface
            Row(
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 4.dp)
                    .fillMaxWidth()
                    .clip(shape)
                    .then(if (isSelected) Modifier.background(Nivy, shape) else Modifier.border(1.dp, Gray, shape))
                    .clickable {
                        onSelect(option)
                        dismiss()
                    }
                    .padding(start = 4.dp, end = 16.dp)
                    .testTag(tag(option)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Every row keeps the tick's room, the menus' 32 dp, so the labels line up; the rows
                // stay as tall.
                Box(Modifier.size(32.dp)) {
                    if (isSelected) NivyIcon(icon = R.drawable.ic_check, tint = content)
                }
                Text(
                    modifier = Modifier.padding(vertical = 16.dp),
                    text = label(option),
                    style = style.copy(color = content, fontWeight = FontWeight.Bold),
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

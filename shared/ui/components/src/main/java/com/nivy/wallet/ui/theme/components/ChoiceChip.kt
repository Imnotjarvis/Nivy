package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline

/**
 * A chip of words alone to choose, where a [ListItem] has an icon too: filled with the accent, a
 * tick before its [text], once it's [chosen], outlined until then, and going from one to the other in 200
 * ms. It's one of several to choose
 * from, or, with [role] a checkbox, one that can be chosen beside others. [onLongClick] is what
 * holding it does, if anything, as holding a tag edits it.
 */
@Composable
fun ChoiceChip(
    text: String,
    chosen: Boolean,
    modifier: Modifier = Modifier,
    role: Role = Role.RadioButton,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val share = chosenShare(chosen)
    val content = choiceColor(share)
    Row(
        modifier = modifier
            .clip(PillShape)
            .choiceFrame(share, SoftOutline, PillShape)
            .combinedClickable(role = role, onLongClick = onLongClick, onClick = onClick)
            .semantics { selected = chosen }
            .padding(end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChoiceTick(share, content, start = 8.dp, bare = 20.dp)
        Text(
            modifier = Modifier
                .padding(vertical = 12.dp)
                .weight(1f, fill = false),
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(color = content, fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

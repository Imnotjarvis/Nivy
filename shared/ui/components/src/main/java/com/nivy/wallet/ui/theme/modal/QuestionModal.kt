package com.nivy.wallet.ui.theme.modal

import android.os.SystemClock
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.blockTouchesBefore
import com.nivy.ui.R

// How long a question takes no touches as it opens: more than between two quick taps.
private const val UnreadMillis = 500L

/**
 * [DeleteModal]'s twin for a question that deletes nothing: the title in the text's color, and the button,
 * which says what it does, in the accent.
 */
@Composable
fun BoxWithConstraintsScope.QuestionModal(
    title: String,
    description: String,
    buttonText: String,
    visible: Boolean,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onConfirm: () -> Unit,
) {
    // Its answer clears what the words name: the dialog keeps them all while it fades out.
    val (shownTitle, shownDescription, shownButton) = dialogData(Triple(title, description, buttonText), visible)

    NivyModal(
        modifier = modifier.blockTouchesBefore(unreadUntil(visible)),
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            ModalPositiveButton(
                text = shownButton,
                iconStart = R.drawable.ic_agreed,
                onClick = onConfirm
            )
        }
    ) {
        QuestionWords(title = shownTitle, description = shownDescription)
    }
}

/**
 * Until when, on the clock touches are timed by, a question takes none: its button can come where the one that
 * opened it was, and a second tap there would answer it unread.
 */
@Composable
internal fun unreadUntil(visible: Boolean): Long =
    remember(dialogOpening(visible)) { SystemClock.uptimeMillis() + UnreadMillis }

/** What a question reads: its [title], and under it the [description] of what the answer does. */
@Composable
internal fun ColumnScope.QuestionWords(
    title: String,
    description: String,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    roomBelow: Dp = 48.dp,
) {
    Spacer(Modifier.height(32.dp))

    ModalTitle(text = title, color = titleColor)

    Spacer(Modifier.height(24.dp))

    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = description,
        style = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium
        )
    )

    Spacer(Modifier.height(roomBelow))
}

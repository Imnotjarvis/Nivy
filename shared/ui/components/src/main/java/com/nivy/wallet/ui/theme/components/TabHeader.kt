package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Where the main screen's pages, Home and its tabs, have their header: a row this far below the
 * status bar, as tall as the round button at its end, so that the headers stay put as the tabs
 * change.
 */
val TabHeaderTop = 20.dp
val TabHeaderHeight = 48.dp

// The page's room from the screen's edges, and the title's before the button.
private val PageMargin = 24.dp
private val TitleGap = 16.dp

/**
 * A tab's header, [TabHeaderTop] below the status bar: its [title] at the start, centered on
 * [action], round buttons as tall as the row, at the end, each 24 dp from the screen's edge, as
 * Home's header row and its menu button are.
 */
@Composable
fun TabHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = PageMargin, top = TabHeaderTop, end = PageMargin),
        content = {
            Text(
                text = title,
                maxLines = 1,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
            action()
        },
    ) { measurables, constraints ->
        val row = TabHeaderHeight.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val button = measurables[1].measure(loose)
        val texts = loose.copy(maxWidth = (constraints.maxWidth - button.width - TitleGap.roundToPx()).coerceAtLeast(0))
        val titleText = measurables[0].measure(texts)
        layout(constraints.maxWidth, row) {
            titleText.place(0, (row - titleText.height) / 2)
            button.place(constraints.maxWidth - button.width, (row - button.height) / 2)
        }
    }
}

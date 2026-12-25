package com.nivy.wallet.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.gradientCutBackgroundTop
import com.nivy.design.system.motion.appearTween
import com.nivy.design.utils.densityScope
import com.nivy.navigation.rememberOnBack
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.PageEnd
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.ui.theme.components.SectionTitle

/**
 * A page of panels: its header, which stays, with its [title] and what's at its [end]; then a grey
 * [note] and its [content], a list, as it can hold thousands of rows. Its main action stays at its
 * [foot], over the list's end, with a [footNote] over it where there's something to know or to do
 * first. A wait has no way back ([hasBack]).
 */
@Composable
fun PanelPage(
    title: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    hasBack: Boolean = true,
    footNote: String? = null,
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    end: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    // Measured, so that the list's end stays clear of it in any text size.
    var footHeight by remember { mutableIntStateOf(0) }
    // A Material3 screen gets no Surface from the app, so the page paints the theme's background itself.
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column {
            PageHeader(
                modifier = Modifier.statusBarsPadding(),
                title = title,
                onBack = rememberOnBack().takeIf { hasBack },
                end = end,
            )

            // The list goes on under the foot or the navigation bar, and ends clear of it.
            val endRoom = if (foot != null) {
                densityScope { footHeight.toDp() } + 8.dp
            } else {
                WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + PageEnd
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                state = listState,
                contentPadding = PaddingValues(
                    // The note close under the title; a panel or a section's title brings its own room.
                    top = if (note != null) 8.dp else 0.dp,
                    bottom = endRoom,
                ),
            ) {
                if (note != null) item { PageNote(note) }
                content()
            }
        }

        if (foot != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { footHeight = it.height }
                    .gradientCutBackgroundTop(
                        pure = MaterialTheme.colorScheme.background,
                        density = LocalDensity.current,
                        // The list fades out over the button, or over the note, never behind it.
                        endY = if (footNote != null) 16.dp else 32.dp,
                    )
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (footNote != null) {
                    Text(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        text = footNote,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    )
                }
                foot()
            }
        }
    }
}

@Composable
private fun PageNote(note: String) {
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = note,
        style = MaterialTheme.typography.bodyMedium.copy(color = Gray, fontWeight = FontWeight.Normal),
    )
}

/** A page's main action, as wide as its panels, at its foot. */
@Composable
fun PageAction(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    NivyButton(
        modifier = modifier.fillMaxWidth(),
        text = text,
        enabled = enabled,
        wrapContentMode = false,
        padding = 16.dp,
        onClick = onClick,
    )
}

/** The room over a page's first panel, as every page's has, where no section's title gives it. */
@Composable
fun PanelGap(modifier: Modifier = Modifier) {
    Spacer(modifier.height(16.dp))
}

/** A section's title over its panel, as Settings has them, with a grey [note] on what it holds. */
@Composable
fun PanelSectionTitle(text: String, modifier: Modifier = Modifier, note: String? = null) {
    Column(modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 12.dp)) {
        SectionTitle(text)
        if (note != null) {
            Spacer(Modifier.height(4.dp))
            GreyText(note)
        }
    }
}

/**
 * A panel of [rows], each an item of the list, that [row] draws as its piece of the panel. With a [key],
 * told apart from every other on the page, a row that comes or goes does so in place, the others moving
 * to make its room.
 */
fun <T> LazyListScope.panel(
    rows: List<T>,
    key: ((T) -> Any)? = null,
    row: @Composable (T, PanelPiece) -> Unit,
) {
    itemsIndexed(rows, key = key?.let { { _, item -> it(item) } }) { index, item ->
        val piece = PanelPiece(first = index == 0, last = index == rows.lastIndex)
        if (key == null) {
            row(item, piece)
        } else {
            Box(
                Modifier.animateItem(
                    fadeInSpec = appearTween(),
                    placementSpec = appearTween(),
                    fadeOutSpec = appearTween(),
                )
            ) {
                row(item, piece)
            }
        }
    }
}

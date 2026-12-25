package com.nivy.importdata.csvimport.flow

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.navigation.Screen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.ui.component.NameAndValue
import com.nivy.wallet.ui.component.PanelPage
import com.nivy.wallet.ui.component.RowName
import com.nivy.wallet.ui.component.RowValue
import com.nivy.wallet.ui.component.readAsOne
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.utils.formatInt

/**
 * A page of the import: a [PanelPage] with, in onboarding, Skip at its header's end.
 */
@Composable
internal fun ImportPage(
    title: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    hasBack: Boolean = true,
    hasSkip: Boolean = false,
    onSkip: () -> Unit = {},
    footNote: String? = null,
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    PanelPage(
        title = title,
        modifier = modifier,
        note = note,
        hasBack = hasBack,
        footNote = footNote,
        foot = foot,
        end = { if (hasSkip) Skip(onSkip) },
        content = content,
    )
}

// In grey at the header's end, its word at the page's edge: the room a tap lights up around it goes
// past it.
@Composable
private fun Skip(onSkip: () -> Unit) {
    Text(
        modifier = Modifier
            .offset(x = 12.dp)
            .clip(PillShape)
            .clickable(role = Role.Button, onClick = onSkip)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        text = stringResource(R.string.skip),
        style = MaterialTheme.typography.bodyLarge.copy(color = Gray, fontWeight = FontWeight.Bold),
    )
}

/**
 * What [screen] shows: [state] while it's the one on, then the last it showed, as it goes. Finishing
 * an import clears it, which would turn its result back into the import's first page on the way out.
 */
@Composable
internal fun <T> whileOn(screen: Screen, state: T): T {
    val shown = remember { Shown(state) }
    if (navigation().currentScreen == screen) shown.state = state
    return shown.state
}

private class Shown<T>(var state: T)

/** A row of a panel of counts, 40 dp tall, with 8 dp more at the panel's ends. */
@Composable
internal fun CountRow(name: String, count: Int, piece: PanelPiece, modifier: Modifier = Modifier) {
    NameAndValue(
        modifier = modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .readAsOne()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .padding(top = if (piece.first) 8.dp else 0.dp, bottom = if (piece.last) 8.dp else 0.dp),
        name = { RowName(name) },
        value = { RowValue(formatInt(count.toLong()), MaterialTheme.colorScheme.onSurface) },
    )
}

/** A step's number, on the page's color. */
@Composable
internal fun StepNumber(number: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(28.dp)
            .background(MaterialTheme.colorScheme.surface, PillShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = number.toString(),
            style = MaterialTheme.typography.numberBodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

/** Between a file's values on one line, never at the start of the next. */
internal const val BetweenValues = "\u00A0· "

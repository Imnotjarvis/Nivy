package com.nivy.importdata.csvimport.flow

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.gradientCutBackgroundTop
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.design.utils.densityScope
import com.nivy.navigation.Screen
import com.nivy.navigation.navigation
import com.nivy.navigation.rememberOnBack
import com.nivy.ui.R
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.ui.theme.components.SectionTitle
import com.nivy.wallet.utils.formatInt

/**
 * A page of the import: its header, which stays, with its [title] and, in onboarding, Skip; then a
 * grey [note] and its [content], a list, as a result can hold thousands of rows. Its main action stays
 * at its [foot], over the list's end, with a [footNote] over it where something is still needed. A
 * wait has no way back ([hasBack]).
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
    // Measured, so that the list's end stays clear of it in any text size.
    var footHeight by remember { mutableIntStateOf(0) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        Column {
            PageHeader(
                modifier = Modifier.statusBarsPadding(),
                title = title,
                onBack = rememberOnBack().takeIf { hasBack },
            ) {
                if (hasSkip) Skip(onSkip)
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    // The note close under the title; a panel or a section's title brings its own room.
                    top = if (note != null) 8.dp else 0.dp,
                    bottom = densityScope { footHeight.toDp() } + 8.dp,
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

@Composable
private fun PageNote(note: String) {
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = note,
        style = MaterialTheme.typography.bodyMedium.copy(color = Gray, fontWeight = FontWeight.Normal),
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

/** A page's main action, as wide as its panels, at its foot. */
@Composable
internal fun ImportAction(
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
internal fun PanelGap() {
    Spacer(Modifier.height(16.dp))
}

/** A section's title over its panel, as Settings has them, with a grey [note] on what it holds. */
@Composable
internal fun ImportSectionTitle(text: String, modifier: Modifier = Modifier, note: String? = null) {
    Column(modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 12.dp)) {
        SectionTitle(text)
        if (note != null) {
            Spacer(Modifier.height(4.dp))
            GreyText(note)
        }
    }
}

/** A panel of [rows], each an item of the list, that [row] draws as its piece of the panel. */
internal fun <T> LazyListScope.panel(rows: List<T>, row: @Composable (T, PanelPiece) -> Unit) {
    itemsIndexed(rows) { index, item ->
        row(item, PanelPiece(first = index == 0, last = index == rows.lastIndex))
    }
}

/**
 * A row of the import's panels, a piece of one, laid out as a setting's: a slot for its [lead], an
 * icon or a step's number, then its [name], a [note] 4 dp under it, in grey, or in the text's color
 * where it says what's wrong, and its [value] at the end.
 */
@Composable
internal fun ImportRow(
    name: String,
    piece: PanelPiece,
    modifier: Modifier = Modifier,
    note: String? = null,
    noteColor: Color = Gray,
    noteLines: Int = Int.MAX_VALUE,
    value: String? = null,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
    lead: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .readAsOne()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(start = if (lead != null) 4.dp else 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (lead != null) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { lead() }
            Spacer(Modifier.width(4.dp))
        }
        NameAndValue(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp),
            name = {
                Column {
                    RowName(name)
                    if (note != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = note,
                            maxLines = noteLines,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = noteColor,
                                fontWeight = FontWeight.Normal,
                            ),
                        )
                    }
                }
            },
            value = { if (value != null) RowValue(value, valueColor) },
        )
    }
}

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

/**
 * A row's [name] at its start, and its [value], if it has one, at the end, beside its middle. A long
 * value, as a column's name can be, wraps at half the row; where a word at the start has no room
 * beside it, as in large text on a narrow phone, it goes under, still at the end. So neither is cut.
 */
@Composable
private fun NameAndValue(
    name: @Composable () -> Unit,
    value: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(name, value), modifier = modifier) { (names, values), constraints ->
        val width = constraints.maxWidth
        val gap = 16.dp.roundToPx()
        val start = names.single()
        val end = values.singleOrNull()
        val endWidth = end?.let { minOf(it.maxIntrinsicWidth(Constraints.Infinity), (width - gap) / 2) } ?: 0
        val startWidth = if (end == null) width else width - gap - endWidth
        val beside = start.minIntrinsicWidth(Constraints.Infinity) <= startWidth

        val first = start.measure(Constraints(maxWidth = if (beside) startWidth else width))
        val second = end?.measure(Constraints(maxWidth = if (beside) endWidth else width))
        val under = first.height + 4.dp.roundToPx()
        val height = when {
            second == null -> first.height
            beside -> maxOf(first.height, second.height)
            else -> under + second.height
        }
        layout(width, height) {
            first.placeRelative(0, if (beside) (height - first.height) / 2 else 0)
            second?.placeRelative(width - second.width, if (beside) (height - second.height) / 2 else under)
        }
    }
}

/** Makes TalkBack read what's in it together, as a count with what it counts. */
internal fun Modifier.readAsOne(): Modifier = semantics(mergeDescendants = true) {}

/** What a row is called, or why something stayed out. */
@Composable
internal fun RowName(text: String, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier,
        text = text,
        style = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        ),
    )
}

@Composable
private fun RowValue(text: String, color: Color) {
    Text(
        text = text,
        textAlign = TextAlign.End,
        style = MaterialTheme.typography.numberBodyLarge.copy(color = color, fontWeight = FontWeight.Bold),
    )
}

/** Small grey text: what a section holds, a row's number, what a row that stayed out holds. */
@Composable
internal fun GreyText(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    Text(
        modifier = modifier,
        text = text,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.labelMedium.copy(color = Gray, fontWeight = FontWeight.Normal),
    )
}

/** A row's icon, drawn [size] big in its slot, as the settings' are. */
@Composable
internal fun RowIcon(
    @DrawableRes icon: Int,
    size: Dp,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Icon(
        modifier = modifier.requiredSize(size),
        painter = painterResource(icon),
        contentDescription = null,
        tint = tint,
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

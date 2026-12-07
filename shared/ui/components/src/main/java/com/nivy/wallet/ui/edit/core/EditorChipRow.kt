package com.nivy.wallet.ui.edit.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * An editor's chips in one row that wraps, 16 dp from the screen's sides, 8 dp apart. Each chip goes
 * in a [ChipSlot], which carries the 8 dp under it: one that comes or goes takes its room along.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorChipRow(modifier: Modifier = Modifier, content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ChipGap),
        content = content,
    )
}

/** A chip with the room under it, so the next row starts below. */
@Composable
fun ChipSlot(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.padding(bottom = ChipGap)) { content() }
}

private val ChipGap = 8.dp

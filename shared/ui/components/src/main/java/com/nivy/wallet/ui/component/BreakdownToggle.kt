package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.SegmentedTrack

/** What a page splits its total by. */
enum class Breakdown { Categories, Accounts }

/** Splits a page's total by category or by account: the two in a track, the chosen one filled. */
@Composable
fun BreakdownToggle(
    breakdown: Breakdown,
    modifier: Modifier = Modifier,
    onSelect: (Breakdown) -> Unit,
) {
    SegmentedTrack(
        labels = listOf(stringResource(R.string.categories), stringResource(R.string.accounts)),
        selected = breakdown.ordinal,
        modifier = modifier
            .padding(horizontal = 16.dp)
            .testTag("breakdown"),
    ) { onSelect(Breakdown.entries[it]) }
}

package com.nivy.piechart

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.SegmentedTrack

/** What the chart splits its total by. */
enum class Breakdown { Categories, Accounts }

/** Splits the chart by category or by account: the two in a track, the chosen one filled. */
@Composable
internal fun BreakdownToggle(
    breakdown: Breakdown,
    modifier: Modifier = Modifier,
    onSelect: (Breakdown) -> Unit,
) {
    SegmentedTrack(
        labels = listOf(stringResource(R.string.categories), stringResource(R.string.accounts)),
        selected = breakdown.ordinal,
        modifier = modifier
            .padding(horizontal = 16.dp)
            .testTag("piechart_breakdown"),
    ) { onSelect(Breakdown.entries[it]) }
}

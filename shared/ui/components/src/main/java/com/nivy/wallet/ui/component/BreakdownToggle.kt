package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.design.system.motion.ChangingContent
import com.nivy.design.system.motion.InPlace
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.SegmentedTrack

/** What a page splits its total by. */
enum class Breakdown { Categories, Accounts }

/**
 * Splits a page's total by category or by account: the two in a track, the chosen one filled, 24 dp under
 * what's over it. It's [there] only for a month with something to split, and what's over it can be taller
 * in one month than in another: so it changes with the page's [month], coming, going or changing place.
 */
@Composable
fun BreakdownToggle(
    breakdown: Breakdown,
    there: Boolean,
    month: ChangingContent<*>,
    onSelect: (Breakdown) -> Unit,
) {
    // The same track in each month: its fill glides on, and TalkBack stays on it.
    val track = remember {
        movableContentOf<Breakdown, (Breakdown) -> Unit> { chosen, select -> Track(chosen, select) }
    }
    InPlace(month) {
        if (there) track(breakdown, onSelect)
    }
}

@Composable
private fun Track(breakdown: Breakdown, onSelect: (Breakdown) -> Unit) {
    SegmentedTrack(
        labels = listOf(stringResource(R.string.categories), stringResource(R.string.accounts)),
        selected = breakdown.ordinal,
        modifier = Modifier
            .padding(top = 24.dp)
            .padding(horizontal = 16.dp)
            .testTag("breakdown"),
    ) { onSelect(Breakdown.entries[it]) }
}

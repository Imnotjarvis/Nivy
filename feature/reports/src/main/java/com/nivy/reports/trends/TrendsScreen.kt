package com.nivy.reports.trends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.design.system.motion.ChangingContent
import com.nivy.design.system.motion.rememberChangeInPlace
import com.nivy.design.system.motion.rememberLastWhole
import com.nivy.navigation.MainScreen
import com.nivy.navigation.ReportScreen
import com.nivy.navigation.SimulatorScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.BarRoom
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.ui.theme.components.SegmentedTrack

/**
 * The main screen's Trends tab: each time it shows, it loads again. Back from a page opened from it, as
 * a figure's transactions, it's where it was left; after another tab, it starts at its top.
 */
@Composable
fun TrendsTab(modifier: Modifier = Modifier) {
    val viewModel: TrendsViewModel = screenScopedViewModel()
    val nav = navigation()
    TrendsUi(
        state = viewModel.uiState(),
        onEvent = viewModel::onEvent,
        modifier = modifier,
        listState = rememberTrendsListState(covered = { nav.currentScreen != MainScreen }),
    )
}

// The title, with Reports beside it as the Accounts tab has its order button, the range to look
// back over, the net worth now as the big number, then the trends in groups of panels, room left
// below them to scroll the last above the bottom bar. A list, as it's many screens long: another
// range picked, only the blocks on screen are built. What's under the range's selector changes once
// that range's trends are loaded.
@Composable
internal fun TrendsUi(
    state: TrendsState,
    onEvent: (TrendsEvent) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val nav = navigation()
    // What the tab shows under the range's selector is the last state that was whole: while another
    // range's trends are on their way, the ones before stay, then turn into them where they are. The
    // same range's trends change at once. A whole state's detail, if it has one, is its range's.
    // Without a detail the tab follows the latest.
    val whole = rememberLastWhole(state) { state.detail == null || state.detail.range == state.range }
    val range = rememberChangeInPlace(target = whole, contentKey = { it.detail?.range })
    val blocks = blocksOf(range, onEvent)
    // A Material3 screen gets no Surface from the app (only legacy screens do), so it paints the
    // theme's background itself: white, dark or black with the theme.
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = WindowInsets.systemBars.asPaddingValues(),
        state = listState,
    ) {
        item(key = "header") {
            PageHeader(title = stringResource(R.string.trends)) {
                CircleButtonFilled(
                    modifier = Modifier.testTag("trends_reports"),
                    icon = R.drawable.home_more_menu_reports,
                    contentDescription = stringResource(R.string.reports),
                ) {
                    nav.navigateTo(ReportScreen)
                }
            }
        }

        item(key = "range") {
            Spacer(Modifier.height(16.dp))
            RangeChips(range = state.range, onSelect = { onEvent(TrendsEvent.SelectRange(it)) })
        }

        // Nothing without a month of trends.
        if (blocks != null) {
            trendsSections(
                blocks = blocks,
                onOpenSimulator = { nav.navigateTo(SimulatorScreen(it?.value)) },
                onOpen = nav::navigateTo,
            )
        }

        item(key = "bar_room") {
            Spacer(Modifier.height(BarRoom))
        }
    }
}

// What the page's blocks draw of the [range] shown; null without a month of trends.
@Composable
private fun blocksOf(range: ChangingContent<TrendsState>, onEvent: (TrendsEvent) -> Unit): TrendsBlocks? {
    val state = range.shown
    val detail = state.detail?.takeIf { it.months.isNotEmpty() }
    // Kept over their panel, which is built anew for another range and once it's scrolled back to; as
    // the months ahead go, so does what was picked on them.
    val aheadLook = key(detail?.outlook?.spread.isNullOrEmpty()) { rememberAheadLook() }
    return detail?.let {
        TrendsBlocks(
            range = range,
            detail = detail,
            selected = state.selectedIndex.coerceIn(0, detail.months.lastIndex),
            currency = state.baseCurrency,
            simulations = state.simulations,
            axis = monthAxis(detail.months.map { it.period }),
            phrase = rangePhrase(detail.range, detail.months.first().period, changeSince(detail.months)),
            aheadLook = aheadLook,
            onSelect = { onEvent(TrendsEvent.SelectMonth(it)) },
        )
    }
}

// Where Trends was left as a page opened from it covered it: the first item on screen, and how far past
// its top.
private var leftAt: Pair<Int, Int>? = null

/**
 * How far Trends is scrolled. [covered] by a page opened from it, as it says when it stops showing, it
 * comes back to where it was left; left for good, it starts at its top.
 */
@Composable
internal fun rememberTrendsListState(covered: () -> Boolean): LazyListState {
    val listState = rememberSaveable(saver = LazyListState.Saver) {
        val (item, offset) = leftAt ?: (0 to 0)
        LazyListState(item, offset)
    }
    val stillThere by rememberUpdatedState(covered)
    DisposableEffect(Unit) {
        onDispose {
            leftAt = if (stillThere()) {
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
            } else {
                null
            }
        }
    }
    return listState
}

/** The ranges to look back over, in a track, the chosen one filled. */
@Composable
private fun RangeChips(range: TrendsRange, onSelect: (TrendsRange) -> Unit) {
    SegmentedTrack(
        labels = TrendsRange.entries.map { rangeLabel(it) },
        selected = range.ordinal,
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .testTag("trends_range"),
    ) { onSelect(TrendsRange.entries[it]) }
}

@Composable
@ReadOnlyComposable
private fun rangeLabel(range: TrendsRange): String = stringResource(
    when (range) {
        TrendsRange.ThreeMonths -> R.string.trends_range_three_months
        TrendsRange.SixMonths -> R.string.trends_range_six_months
        TrendsRange.Year -> R.string.trends_range_year
        TrendsRange.All -> R.string.trends_range_all
    }
)

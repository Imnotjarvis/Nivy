package com.nivy.reports.trends

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.navigation.ReportScreen
import com.nivy.navigation.SimulatorScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.TabHeader
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.SegmentedTrack

/** The main screen's Trends tab: each time it shows, it loads again. */
@Composable
fun TrendsTab(modifier: Modifier = Modifier) {
    val viewModel: TrendsViewModel = screenScopedViewModel()
    TrendsUi(
        state = viewModel.uiState(),
        onEvent = viewModel::onEvent,
        modifier = modifier,
    )
}

// The title, with Reports beside it as the Accounts tab has its order button, the range to look
// back over, the net worth now as the big number, then the trends in groups of panels, room left
// below them to scroll the last above the bottom bar.
@Composable
internal fun TrendsUi(
    state: TrendsState,
    onEvent: (TrendsEvent) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
) {
    val nav = navigation()
    // A Material3 screen gets no Surface from the app (only legacy screens do), so it paints the
    // theme's background itself: white, dark or black with the theme.
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scrollState),
    ) {
        TabHeader(title = stringResource(R.string.trends)) {
            // Its icon is drawn on 24 dp, the reorder buttons' on 32: in more room, as big a circle.
            CircleButtonFilled(
                modifier = Modifier.testTag("trends_reports"),
                icon = R.drawable.home_more_menu_reports,
                contentDescription = stringResource(R.string.reports),
                clickAreaPadding = 12.dp,
            ) {
                nav.navigateTo(ReportScreen)
            }
        }

        Spacer(Modifier.height(16.dp))
        RangeChips(range = state.range, onSelect = { onEvent(TrendsEvent.SelectRange(it)) })

        val detail = state.detail
        if (detail != null && detail.months.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            NetWorthSummary(detail, state.range, state.baseCurrency)
            TrendsSections(
                detail = detail,
                range = state.range,
                selected = state.selectedIndex.coerceIn(0, detail.months.lastIndex),
                currency = state.baseCurrency,
                simulations = state.simulations,
                onSelect = { onEvent(TrendsEvent.SelectMonth(it)) },
                onOpenSimulator = { nav.navigateTo(SimulatorScreen(it?.value)) },
            )
        }

        Spacer(Modifier.height(150.dp))
    }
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

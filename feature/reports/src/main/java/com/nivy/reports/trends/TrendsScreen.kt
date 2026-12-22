package com.nivy.reports.trends

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.data.model.SimulationId
import com.nivy.design.system.motion.rememberFadeThrough
import com.nivy.navigation.ReportScreen
import com.nivy.navigation.SimulatorScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.SegmentedTrack
import kotlin.math.sign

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
// below them to scroll the last above the bottom bar. Another range picked, what's under its selector
// changes once that range's trends are loaded.
@Composable
internal fun TrendsUi(
    state: TrendsState,
    onEvent: (TrendsEvent) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
) {
    val nav = navigation()
    // What the tab shows under the range's selector is the last state that was whole: while another
    // range's trends are on their way, the ones before stay, then fade through to them, sliding the
    // way the selector's fill went. The same range's trends change where they are. A whole state's
    // detail, if it has one, is its range's. Without a detail the tab follows the latest.
    var whole by remember { mutableStateOf(state) }
    if (state.detail == null || state.detail.range == state.range) whole = state
    val range = rememberFadeThrough(
        target = whole,
        contentKey = { it.detail?.range },
        slide = { from, to ->
            val old = from.detail?.range
            val new = to.detail?.range
            if (old != null && new != null) new.compareTo(old).sign else 0
        },
    )
    // A Material3 screen gets no Surface from the app (only legacy screens do), so it paints the
    // theme's background itself: white, dark or black with the theme.
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        PageHeader(title = stringResource(R.string.trends)) {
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
        TrendsContent(
            state = range.shown,
            modifier = range.modifier,
            onEvent = onEvent,
            onOpenSimulator = { nav.navigateTo(SimulatorScreen(it?.value)) },
        )

        Spacer(Modifier.height(150.dp))
    }
}

// What lies under the range's selector, as one block: the net worth now, then the trends in groups
// of panels; nothing without a month of trends.
@Composable
private fun TrendsContent(
    state: TrendsState,
    onEvent: (TrendsEvent) -> Unit,
    onOpenSimulator: (SimulationId?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val detail = state.detail
    if (detail != null && detail.months.isNotEmpty()) {
        Column(modifier = modifier.fillMaxWidth()) {
            Spacer(Modifier.height(24.dp))
            NetWorthSummary(detail, state.baseCurrency)
            TrendsSections(
                detail = detail,
                selected = state.selectedIndex.coerceIn(0, detail.months.lastIndex),
                currency = state.baseCurrency,
                simulations = state.simulations,
                onSelect = { onEvent(TrendsEvent.SelectMonth(it)) },
                onOpenSimulator = onOpenSimulator,
            )
        }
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

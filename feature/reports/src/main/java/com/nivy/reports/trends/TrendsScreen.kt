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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.data.model.SimulationId
import com.nivy.design.system.motion.rememberFadeThrough
import com.nivy.design.system.motion.rememberLastWhole
import com.nivy.navigation.FigureScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.ReportScreen
import com.nivy.navigation.SimulatorScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.ui.rememberPageScrollState
import com.nivy.wallet.ui.theme.components.BarRoom
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.SegmentedTrack
import kotlin.math.sign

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
        scrollState = rememberPageScrollState(key = "trends", covered = { nav.currentScreen != MainScreen }),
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
    val whole = rememberLastWhole(state) { state.detail == null || state.detail.range == state.range }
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
            CircleButtonFilled(
                modifier = Modifier.testTag("trends_reports"),
                icon = R.drawable.home_more_menu_reports,
                contentDescription = stringResource(R.string.reports),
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
            onOpen = nav::navigateTo,
        )

        Spacer(Modifier.height(BarRoom))
    }
}

// What lies under the range's selector, as one block: the net worth now, then the trends in groups
// of panels; nothing without a month of trends.
@Composable
private fun TrendsContent(
    state: TrendsState,
    onEvent: (TrendsEvent) -> Unit,
    onOpenSimulator: (SimulationId?) -> Unit,
    onOpen: (FigureScreen) -> Unit,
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
                onOpen = onOpen,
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

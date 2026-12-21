package com.nivy.insights

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.navigationBarInset
import com.nivy.design.utils.toDensityDp
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.BackBottomBar
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.wallet.PeriodSelector
import com.nivy.wallet.ui.theme.wallet.backToThisMonth

@Composable
fun BoxWithConstraintsScope.InsightsScreen() {
    val viewModel: InsightsViewModel = screenScopedViewModel()
    LaunchedEffect(Unit) {
        viewModel.start()
    }
    InsightsUi(state = viewModel.uiState(), lent = viewModel.lent, onEvent = viewModel::onEvent)
}

/**
 * Insights' page, and its sheets over it: the choice of a period, and What's sent. The panels of the
 * answer that a screen lends are drawn by [lent].
 */
@Composable
internal fun BoxWithConstraintsScope.InsightsUi(
    state: InsightsState,
    lent: LentPanels,
    onEvent: (InsightsEvent) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    bottomInset: Dp = navigationBarInset().toDensityDp(),
) {
    InsightsPage(state, lent, onEvent, scrollState, bottomInset)
    InsightsSheets(state, onEvent)
}

/**
 * Insights: the title, the period sent with how its totals go and what goes, the question, and
 * under it what the page shows, the answer or why there's none. Get insights at the foot sends;
 * while the page waits it can't be tapped, and after an error it's Try again.
 */
@Composable
internal fun BoxWithConstraintsScope.InsightsPage(
    state: InsightsState,
    lent: LentPanels,
    onEvent: (InsightsEvent) -> Unit,
    scrollState: ScrollState,
    bottomInset: Dp,
) {
    val nav = navigation()
    val focus = LocalFocusManager.current
    val periodWords = periodWords(state.period)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Spacer(Modifier.height(32.dp))
        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = stringResource(R.string.insights),
            style = MaterialTheme.typography.headlineSmall.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
            ),
        )
        Spacer(Modifier.height(16.dp))
        PeriodSelector(
            period = state.period,
            onPreviousMonth = { onEvent(InsightsEvent.PreviousMonth) },
            onNextMonth = { onEvent(InsightsEvent.NextMonth) },
            onShowChoosePeriodModal = { onEvent(InsightsEvent.ChoosePeriod) },
            onThisMonth = backToThisMonth(state.period) { onEvent(InsightsEvent.SetPeriod(it)) },
        )
        Spacer(Modifier.height(8.dp))
        GroupingLine(state.payload?.grouping)
        Spacer(Modifier.height(4.dp))
        WhatsSentLink { onEvent(InsightsEvent.ShowSent) }
        Spacer(Modifier.height(16.dp))
        QuestionField(question = state.question) { onEvent(InsightsEvent.ChangeQuestion(it)) }
        UnderQuestion(state.shows, lent)
        // The back bar's room.
        Spacer(Modifier.height(96.dp))
    }

    BackBottomBar(onBack = { nav.back() }, bottomInset = bottomInset) {
        NivyButton(
            text = stringResource(
                if (state.shows is InsightsShows.Failed) R.string.insights_try_again else R.string.insights_get,
            ),
            enabled = state.shows !is InsightsShows.Waiting,
        ) {
            focus.clearFocus()
            onEvent(InsightsEvent.GetInsights(periodWords))
        }
    }
}

/** The page's sheets: the choice of a period, and What's sent. */
@Composable
internal fun BoxWithConstraintsScope.InsightsSheets(state: InsightsState, onEvent: (InsightsEvent) -> Unit) {
    ChoosePeriodModal(
        modal = state.choosePeriod,
        dismiss = { onEvent(InsightsEvent.Dismiss) },
        onPeriodSelected = { onEvent(InsightsEvent.SetPeriod(it)) },
    )
    WhatsSentSheet(
        visible = state.showingSent,
        payload = state.payload,
        periodWords = periodWords(state.period),
        dismiss = { onEvent(InsightsEvent.Dismiss) },
    )
}

package com.nivy.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.keyboardHeight
import com.nivy.design.utils.uncoveredNavigationBar
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.PageLoadEffect
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.wallet.backToThisMonth

@Composable
fun BoxWithConstraintsScope.InsightsScreen() {
    val viewModel: InsightsViewModel = screenScopedViewModel()
    PageLoadEffect { opening ->
        if (opening) viewModel.start() else viewModel.readAgain()
    }
    InsightsUi(state = viewModel.uiState(), lent = viewModel.lent, onEvent = viewModel::onEvent)
}

/**
 * Insights' page, and its sheets over it: the choice of a period, and What's sent. The panels of an
 * answer that a screen lends are drawn by [lent]. The question's box stays clear of [bottomInset], the
 * phone's keyboard while a question is typed, or its navigation bar.
 */
@Composable
internal fun BoxWithConstraintsScope.InsightsUi(
    state: InsightsState,
    lent: LentPanels,
    onEvent: (InsightsEvent) -> Unit,
    bottomInset: Dp = keyboardHeight() + uncoveredNavigationBar(),
) {
    InsightsPage(state, lent, onEvent, bottomInset)
    InsightsSheets(state, onEvent)
}

/**
 * Insights, as a chat: the header, which stays, with a question mark that says what's sent; what was
 * asked and answered ([Conversation]); and at the foot the box the next question is typed in
 * ([QuestionBox]). While an answer is on its way nothing else can be sent.
 */
@Composable
internal fun InsightsPage(
    state: InsightsState,
    lent: LentPanels,
    onEvent: (InsightsEvent) -> Unit,
    bottomInset: Dp,
) {
    val nav = navigation()
    val focus = LocalFocusManager.current
    val periodWords = periodWords(state.period)
    // Once a question is sent from here, what comes of it moves; the answer the page opens with doesn't.
    var sentHere by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            // Off the page's height, so that the box gives way to the keyboard.
            .padding(bottom = 8.dp + bottomInset),
    ) {
        PageHeader(title = stringResource(R.string.insights), onBack = { nav.back() }) {
            CircleButtonFilled(
                icon = R.drawable.ic_question_mark,
                contentDescription = stringResource(R.string.insights_whats_sent),
                onClick = {
                    focus.clearFocus()
                    onEvent(InsightsEvent.ShowSent)
                },
            )
        }
        Conversation(
            modifier = Modifier.weight(1f),
            before = state.before,
            shows = state.shows,
            sentHere = sentHere,
            // Taken as true until the totals are put together: most who ask have a split.
            hasSplit = state.payload?.let { it.split != null } ?: true,
            lent = lent,
            onSuggestion = { onEvent(InsightsEvent.ChangeQuestion(it)) },
        )
        QuestionBox(
            modifier = Modifier.padding(horizontal = 16.dp),
            question = state.question,
            periodWords = periodWords,
            underway = state.shows.underway,
            again = state.shows.fellShort,
            onChange = { onEvent(InsightsEvent.ChangeQuestion(it)) },
            onChoosePeriod = {
                focus.clearFocus()
                onEvent(InsightsEvent.ChoosePeriod)
            },
            onThisMonth = backToThisMonth(state.period) { onEvent(InsightsEvent.SetPeriod(it)) },
            onSend = {
                focus.clearFocus()
                sentHere = true
                onEvent(InsightsEvent.GetInsights(periodWords))
            },
        )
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

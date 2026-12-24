package com.nivy.insights

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.utils.keyboardHeight
import com.nivy.design.utils.uncoveredNavigationBar
import com.nivy.insights.scene.draw.asFigure
import com.nivy.navigation.InsightsScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.PageLoadEffect
import com.nivy.ui.R
import com.nivy.ui.rememberPageScrollState
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.PageFoot
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.ui.theme.components.pageFoot
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.wallet.backToThisMonth

/** Insights' page, which has the box its question is typed in at its [foot]. */
@Composable
fun BoxWithConstraintsScope.InsightsScreen(foot: PageFoot) {
    val viewModel: InsightsViewModel = screenScopedViewModel()
    val nav = navigation()
    PageLoadEffect { opening ->
        if (opening) viewModel.start() else viewModel.readAgain()
    }
    InsightsUi(
        state = viewModel.uiState(),
        lent = viewModel.lent,
        onEvent = viewModel::onEvent,
        foot = foot,
        // Back from the transactions a link opens, the page is where it was left; opened anew, at its last question.
        scroll = rememberPageScrollState(
            key = "insights",
            covered = { nav.isOpen(InsightsScreen) },
            start = AtLastQuestion,
        ),
    )
}

/**
 * Insights' page, and its sheets over it: the choice of a period, and What's sent. The panels of an
 * answer that a screen lends are drawn by [lent]. The question's box, the page's [foot], stays clear of
 * [bottomInset], the phone's keyboard while a question is typed, or its navigation bar.
 */
@Composable
internal fun BoxWithConstraintsScope.InsightsUi(
    state: InsightsState,
    lent: LentPanels,
    onEvent: (InsightsEvent) -> Unit,
    bottomInset: Dp = keyboardHeight() + uncoveredNavigationBar(),
    foot: PageFoot = remember { PageFoot() },
    scroll: ScrollState = rememberScrollState(AtLastQuestion),
) {
    InsightsPage(state, lent, onEvent, bottomInset, foot, scroll)
    InsightsSheets(state, onEvent)
}

/**
 * Insights, as a chat: the header, which stays, with Clear once something was asked and a question mark that
 * says what's sent; what was asked and answered ([Conversation]), scrolled by [scroll]; and at the [foot] the
 * box the next question is typed in ([QuestionBox]). While an answer is on its way nothing else can be sent.
 */
@Composable
internal fun InsightsPage(
    state: InsightsState,
    lent: LentPanels,
    onEvent: (InsightsEvent) -> Unit,
    bottomInset: Dp,
    foot: PageFoot = remember { PageFoot() },
    scroll: ScrollState = rememberScrollState(AtLastQuestion),
) {
    val nav = navigation()
    val focus = LocalFocusManager.current
    val expenses = stringResource(R.string.expenses)
    val converter = LocalTimeConverter.current
    val periodWords = periodWords(state.period)
    // Once a question is sent from here, what comes of it moves; the chat the page opens with doesn't, nor one
    // that's back once its Clear is undone.
    var sentHere by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            // Off the page's height, so that the box gives way to the keyboard.
            .padding(bottom = UnderBox + bottomInset),
    ) {
        PageHeader(title = stringResource(R.string.insights), onBack = { nav.back() }) {
            if (state.shows.asked) {
                ClearButton {
                    sentHere = false
                    onEvent(InsightsEvent.Clear)
                }
            }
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
            onSet = onEvent,
            onOpen = { nav.navigateTo(it.asFigure(expenses, converter)) },
            scroll = scroll,
        )
        QuestionBox(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .pageFoot(foot, above = UnderBox),
            question = state.question,
            hint = stringResource(
                if (state.chat.isEmpty()) R.string.insights_question_hint else R.string.insights_follow_up_hint,
            ),
            periodWords = periodWords,
            cost = state.cost,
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

// Between the question's box and the navigation bar, or the keyboard.
private val UnderBox = 8.dp

// Clears the chat: as tall as the header's round buttons, and in their grey.
@Composable
private fun ClearButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.clear),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            ),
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
        chat = state.chat,
        totals = state.totals,
        dismiss = { onEvent(InsightsEvent.Dismiss) },
    )
}

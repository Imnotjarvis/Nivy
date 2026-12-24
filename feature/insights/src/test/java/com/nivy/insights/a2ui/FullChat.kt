package com.nivy.insights.a2ui

import androidx.a2ui.compose.runtime.A2uiComponentState
import androidx.a2ui.compose.runtime.LocalA2uiReadinessEvaluator
import androidx.a2ui.compose.runtime.observeA2uiComponentState
import androidx.a2ui.compose.ui.A2uiComponent
import androidx.a2ui.compose.ui.asReadinessEvaluator
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedAnswer
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.shapes.PillShape
import com.nivy.insights.AnswerProgress
import com.nivy.insights.FadeHeight
import com.nivy.insights.FromNivy
import com.nivy.insights.LentPanels
import com.nivy.insights.Question
import com.nivy.insights.QuestionBox
import com.nivy.insights.fadedEnds
import com.nivy.insights.topGap
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.utils.formatAlways
import kotlin.math.roundToInt

/** What the page shows of a turn: how much of its answer is there, and how far each part has come in. */
internal class TurnShown(
    val turn: Turn,
    val progress: AnswerProgress = AnswerProgress.Whole,
    val questionIn: Float = 1f,
    val coming: (Int) -> Float = { 1f },
)

/** The full chat, as it's drawn: its [turns], over what's [typed] next. */
internal class FullChatState(
    val turns: List<TurnShown>,
    val typed: String = "",
    /** How far the page is scrolled, in pixels; null for a page as tall as its chat. */
    val scroll: Int? = null,
    /** What the chat has cost so far, as "0.003 USD", and where it's written; null for not at all. */
    val spent: String? = null,
    val spentAt: SpentAt = SpentAt.Box,
    /** The button that starts over by its word, Clear, rather than by a +. */
    val clearInWords: Boolean = false,
    /** Told where the last question is on the page, which the page scrolls to once it's sent. */
    val onLastTop: (Int) -> Unit = {},
)

/** Where the page says what the chat has cost: in the question's box, or under its last answer. */
internal enum class SpentAt { Box, Answer }

/**
 * Insights as a chat of several turns: the page of today's (InsightsPage), its header, bubbles, words and
 * box, with answers drawn from A2UI scenes in Nivy's own parts, and a button that starts over.
 */
@Composable
internal fun FullChatPage(session: ChatSession, state: FullChatState, lent: LentPanels, bottomInset: Dp) {
    val scroll = remember(state.scroll) { ScrollState(state.scroll ?: 0) }
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(bottom = 8.dp + bottomInset),
    ) {
        PageHeader(title = stringResource(R.string.insights), onBack = {}) {
            if (state.turns.isNotEmpty() && state.clearInWords) {
                ClearButton(onClick = {})
            } else if (state.turns.isNotEmpty()) {
                CircleButtonFilled(icon = R.drawable.ic_plus, contentDescription = "New chat", onClick = {})
            }
            CircleButtonFilled(
                icon = R.drawable.ic_question_mark,
                contentDescription = stringResource(R.string.insights_whats_sent),
                onClick = {},
            )
        }
        BoxWithConstraints(Modifier.weight(1f).fadedEnds(scroll, MaterialTheme.colorScheme.background)) {
            // The last question with its answer takes all the room there is, as on today's page.
            val last = Modifier
                .heightIn(min = if (state.scroll == null) 0.dp else maxHeight)
                .onPlaced { state.onLastTop(it.positionInParent().y.roundToInt()) }
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                state.turns.forEachIndexed { index, shown ->
                    val isLast = index == state.turns.lastIndex
                    TurnOnPage(
                        session = session,
                        shown = shown,
                        index = session.turns.indexOf(shown.turn),
                        isFirst = index == 0,
                        isLast = isLast,
                        lent = lent,
                        spent = state.spent.takeIf { isLast && state.spentAt == SpentAt.Answer },
                        modifier = if (isLast) last else Modifier,
                    )
                }
            }
        }
        QuestionBox(
            modifier = Modifier.padding(horizontal = 16.dp),
            question = state.typed,
            periodWords = "Last 12 months",
            underway = state.turns.lastOrNull()?.progress.let { it == AnswerProgress.Waiting || it == AnswerProgress.Writing },
            again = false,
            onChange = {},
            onChoosePeriod = {},
            onThisMonth = {},
            onSend = {},
            hint = if (state.turns.isEmpty()) stringResource(R.string.insights_question_hint) else "Ask a follow-up",
            spent = state.spent?.takeIf { state.spentAt == SpentAt.Box }?.let { "This chat\n$it" },
        )
    }
}

@Composable
private fun TurnOnPage(
    session: ChatSession,
    shown: TurnShown,
    index: Int,
    isFirst: Boolean,
    isLast: Boolean,
    lent: LentPanels,
    spent: String?,
    modifier: Modifier = Modifier,
) {
    val turn = shown.turn
    val scenes = listOf(turn.scene) + turn.also
    Column(modifier.padding(top = topGap(isFirst), bottom = FadeHeight)) {
        Column(Modifier.alpha(shown.questionIn)) { Question(asked(turn, index, session)) }
        if (shown.progress != AnswerProgress.Waiting) {
            Spacer(Modifier.height(24.dp))
            var before = 0
            scenes.forEachIndexed { i, scene ->
                val surface = session.surface(scene) ?: return@forEachIndexed
                val words = remember(surface) {
                    SceneWords(
                        payload = session.payload,
                        // The amounts sliders were set to are the person's as much as the ones typed.
                        questions = (session.turns.takeWhile { it !== turn } + turn)
                            .flatMap { listOf(it.asked) + it.set.values.map { set -> set.formatAlways(session.payload.currency) } },
                        surface = surface,
                        beside = (scenes - scene).mapNotNull(session::surface),
                    )
                }
                val from = before
                CompositionLocalProvider(
                    LocalSceneWords provides words,
                    LocalLent provides lent,
                    LocalA2uiReadinessEvaluator provides remember { NivyCatalog.asReadinessEvaluator() },
                    LocalComing provides { child -> shown.coming(from + child) },
                    // Of an earlier answer's scene, only the panel: its words were that answer's.
                    LocalPanelsOnly provides (i > 0),
                ) {
                    val root = observeA2uiComponentState(surface) as? A2uiComponentState.Success
                    if (root != null) A2uiComponent(root.component)
                }
                before += ScenePlaces
            }
        }
        Spacer(Modifier.height(24.dp))
        Status(session.model, shown.progress, goesOn = isLast && index > 0, spent)
    }
}

// The question as today's page has it: when it was asked, over the first alone, and what goes with it.
private fun asked(turn: Turn, index: Int, session: ChatSession) = SavedAnswer(
    lines = emptyList(),
    question = turn.asked,
    period = "Last 12 months, " + if (turn.set.isEmpty()) {
        "a total a month"
    } else {
        turn.set.entries.joinToString { (what, value) -> "${what.replaceFirstChar { it.lowercase() }} at ${value.formatAlways(session.payload.currency)}\u00A0${session.payload.currency}" }
    },
    grouping = "",
    askedAt = FirstAsked + index * MinuteAndAHalf,
    model = session.model,
    panels = emptyList(),
    currency = session.payload.currency,
)

@Composable
private fun Status(model: String, progress: AnswerProgress, goesOn: Boolean, spent: String?) {
    val name = InsightsSettings.shortName(model)
    val working = progress == AnswerProgress.Waiting || progress == AnswerProgress.Writing
    FromNivy(working = working, color = Nivy) {
        val style = MaterialTheme.typography.labelMedium.copy(color = Gray)
        Text(
            text = when (progress) {
                AnswerProgress.Waiting -> stringResource(R.string.insights_waiting, name)
                AnswerProgress.Writing -> stringResource(R.string.insights_writing, name)
                else -> stringResource(R.string.insights_on_openrouter, name)
            },
            style = style,
        )
        val under = when {
            working -> null
            spent != null -> "This chat so far: $spent"
            goesOn -> "Goes on from what's asked above"
            else -> null
        }
        if (under != null) {
            Spacer(Modifier.height(4.dp))
            Text(under, style = style)
        }
    }
}

// As tall as the header's round buttons, and in their grey.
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
            text = "Clear",
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

// 3:05 PM on Dec 17, 2026.
private const val FirstAsked = 1_797_519_900_000L
private const val MinuteAndAHalf = 90_000L

/** How many parts of an answer are counted before those of a scene it changed. */
internal const val ScenePlaces = 10

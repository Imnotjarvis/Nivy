package com.nivy.insights

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedAnswer
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.theme.components.EmptyState
import com.nivy.wallet.ui.theme.components.SectionTitle
import java.time.Instant

/** Insights' icon, as in quick access, wherever the page shows nothing else. */
val InsightsIcon = R.drawable.ic_insights_l

// Softer than a field's grey, as the page is mostly the box and what's under it, and still 3:1 against
// the page in light, dark and minimal.
private val BoxOutline: Color get() = Gray.copy(alpha = .75f)

/**
 * The [period]'s words, as its bar names it: "Last 12 months", "November". All time, which the
 * choice of a period makes a range to a day ahead, is "All time": its days start where tracking did.
 */
@Composable
@ReadOnlyComposable
internal fun periodWords(period: TimePeriod): String {
    val range = period.fromToRange
    return if (range != null && range.from == null && range.to?.isAfter(LocalTimeProvider.current.utcNow()) == true) {
        stringResource(R.string.all_time)
    } else {
        period.toDisplayShort(
            startDateOfMonth = LocalPeriodState.current.startDayOfMonth,
            timeConverter = LocalTimeConverter.current,
            timeProvider = LocalTimeProvider.current,
            timeFormatter = LocalTimeFormatter.current,
        )
    }
}

/** The unit a total is of, as words say it: "day", "month", "year". */
@Composable
@ReadOnlyComposable
internal fun unitWord(grouping: InsightsGrouping): String = stringResource(
    when (grouping) {
        InsightsGrouping.Day -> R.string.insights_unit_day
        InsightsGrouping.Month -> R.string.insights_unit_month
        InsightsGrouping.Year -> R.string.insights_unit_year
    },
)

// How the period's totals go, in grey: "A total a month". Nothing until the payload is ready, its
// line kept so the page doesn't move.
@Composable
internal fun GroupingLine(grouping: InsightsGrouping?) {
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = grouping?.let { stringResource(R.string.insights_a_total_a, unitWord(it)) }.orEmpty(),
        style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
    )
}

// A link in the text's color, underlined: Compose stretches its reach to 48 dp, nothing else to
// tap being that close.
@Composable
internal fun WhatsSentLink(onClick: () -> Unit) {
    Text(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick),
        text = stringResource(R.string.insights_whats_sent),
        style = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textDecoration = TextDecoration.Underline,
        ),
    )
}

/**
 * The box a question is typed in, a field of several lines, outlined in a soft grey, in the accent only
 * while it's typed in; its hint in grey. Left empty, the model gives an overview.
 */
@Suppress("DEPRECATION")
@Composable
internal fun QuestionField(question: String, onChange: (String) -> Unit) {
    var typing by remember { mutableStateOf(false) }
    BasicTextField(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .onFocusChanged { typing = it.hasFocus },
        value = question,
        onValueChange = { onChange(it.take(InsightsViewModel.MaxQuestion)) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorationBox = { field ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .border(1.dp, if (typing) Nivy else BoxOutline, MaterialTheme.shapes.extraLarge)
                    .padding(16.dp),
            ) {
                if (question.isEmpty()) {
                    Text(
                        text = stringResource(R.string.insights_question_hint),
                        style = MaterialTheme.typography.bodyLarge.copy(color = Gray),
                    )
                }
                field()
            }
        },
    )
}

/**
 * What shows under the box: nothing asked yet, the last question and under it the wait or the answer,
 * its words and then its panels, those a screen lends drawn by [lent], or why there's none.
 */
@Composable
internal fun UnderQuestion(shows: InsightsShows, lent: LentPanels) {
    when (shows) {
        InsightsShows.NothingAsked -> NoAnswer(
            title = stringResource(R.string.insights_nothing_asked),
            text = stringResource(R.string.insights_nothing_asked_text),
        )
        is InsightsShows.Failed -> {
            val (title, text) = shows.failure.words()
            NoAnswer(title = stringResource(title), text = stringResource(text))
        }
        is InsightsShows.Answer -> {
            val answer = shows.answer.typedAmountsHidden()
            Spacer(Modifier.height(24.dp))
            QuestionPanel(answer)
            if (shows.progress == AnswerProgress.Waiting) {
                NoAnswer(
                    title = stringResource(R.string.insights_waiting, InsightsSettings.shortName(answer.model)),
                    text = stringResource(R.string.insights_waiting_text),
                )
            } else {
                Spacer(Modifier.height(16.dp))
                AnswerPanel(answer, shows.progress)
                AnswerPanels(answer.panels, answer.currency, lent)
            }
        }
    }
}

// An empty state under the question, in place of the answer.
@Composable
private fun NoAnswer(title: String, text: String) {
    Spacer(Modifier.height(40.dp))
    EmptyState(icon = InsightsIcon, title = title, text = text, spaceBelow = 0.dp)
}

// The words of what went wrong: its title, and what to do about it.
private fun InsightsFailure.words(): Pair<Int, Int> = when (this) {
    InsightsFailure.Unreachable -> R.string.insights_unreachable to R.string.insights_unreachable_text
    InsightsFailure.TimedOut -> R.string.insights_timed_out to R.string.insights_tap_try_again
    InsightsFailure.KeyRefused -> R.string.insights_key_refused to R.string.insights_key_refused_text
    InsightsFailure.OutOfCredit -> R.string.insights_out_of_credit to R.string.insights_out_of_credit_text
    InsightsFailure.TooManyRequests -> R.string.insights_too_many_requests to R.string.insights_too_many_requests_text
    InsightsFailure.Failed -> R.string.insights_failed to R.string.insights_tap_try_again
    InsightsFailure.Unreadable -> R.string.insights_unreadable to R.string.insights_unreadable_text
    InsightsFailure.NothingPassed -> R.string.insights_no_answer to R.string.insights_no_answer_text
    InsightsFailure.NoKey -> R.string.insights_no_key to R.string.insights_no_key_text
}

/**
 * What was [asked], in a panel of its own over its answer: the question as it was typed, but for its
 * amounts while the app hides them ([typedAmountsHidden]), or that it was an overview, then, grey, the
 * period it was asked of, with how its totals go once they're put together, and when.
 */
@Composable
internal fun QuestionPanel(asked: SavedAnswer) {
    val grouping = InsightsGrouping.entries.find { it.key == asked.grouping }
    ChartPanel(title = "", legend = {}) {
        Text(
            modifier = Modifier.padding(horizontal = 8.dp),
            text = asked.question ?: stringResource(R.string.insights_overview),
            style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        )
        Spacer(Modifier.height(8.dp))
        ContextNote(
            grouping?.let { stringResource(R.string.insights_period_and_total, asked.period, unitWord(it)) }
                ?: asked.period,
        )
        Spacer(Modifier.height(4.dp))
        ContextNote(askedWords(Instant.ofEpochMilli(asked.askedAt)))
    }
}

/**
 * The [answer] in words: its first sentence, the answer itself, as the panel's title, then what it rests
 * on, a line each, 12 dp apart, and, grey, the model that gave it or, while it's in [progress], that
 * it's still writing. One that broke off says so. Its amounts are hidden while the app hides them.
 */
@Composable
internal fun AnswerPanel(answer: SavedAnswer, progress: AnswerProgress) {
    val stopped = stringResource(R.string.insights_stopped).takeIf { progress == AnswerProgress.Stopped }
    val lines = answer.lines.map { it.asShown(answer.currency) }
    ChartPanel(title = "", legend = {}) {
        SectionTitle(lines.first(), Modifier.padding(horizontal = 8.dp))
        (lines.drop(1) + listOfNotNull(stopped)).forEach { line ->
            Spacer(Modifier.height(12.dp))
            PanelNote(line, fontWeight = FontWeight.Normal)
        }
        Spacer(Modifier.height(12.dp))
        ContextNote(
            stringResource(
                if (progress == AnswerProgress.Writing) R.string.insights_writing else R.string.insights_on_openrouter,
                InsightsSettings.shortName(answer.model),
            ),
        )
    }
}

// "Asked Dec 17 at 3:05 PM": the day as the settings' date format writes it, the time as the
// phone's clock does.
@Composable
@ReadOnlyComposable
private fun askedWords(at: Instant): String {
    val formatter = LocalTimeFormatter.current
    val converter = LocalTimeConverter.current
    val day = with(formatter) { at.formatLocal(TimeFormatter.Style.DateOnly(includeWeekDay = false)) }
    val time = with(formatter) { with(converter) { at.toLocalTime() }.format() }
    return stringResource(R.string.insights_asked, day, time)
}

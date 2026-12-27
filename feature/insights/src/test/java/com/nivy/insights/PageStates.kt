package com.nivy.insights

import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedTurn
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.insights.scene.totalsId
import com.nivy.wallet.data.model.TimePeriod

// What Insights' page is drawn from in its pictures, its layout's tests and those of hidden amounts.

/** The page over a [payload], the sample's, with nothing asked but what's given. */
internal fun pageState(
    shows: InsightsShows = InsightsShows.NothingAsked,
    before: List<SavedTurn> = emptyList(),
    earlier: Int = 0,
    question: String = "",
    cost: Double? = null,
    payload: InsightsPayload = InsightsSample.Payload,
    period: TimePeriod = InsightsViewModel.DefaultPeriod,
    showingSent: Boolean = false,
) = InsightsState(
    period = period,
    payload = payload,
    totals = payload.totalsId(),
    question = question,
    before = before,
    earlier = earlier,
    shows = shows,
    cost = cost,
    model = InsightsSettings.DefaultModel,
    choosePeriod = null,
    showingSent = showingSent,
)

/** The page with a [chat] on it, the answer to its last question as far as its [progress]. */
internal fun chatState(
    chat: List<SavedTurn>,
    progress: AnswerProgress = AnswerProgress.Whole,
    question: String = "",
    cost: Double? = null,
    showingSent: Boolean = false,
) = pageState(
    shows = InsightsShows.Answer(chat.last(), progress),
    before = chat.dropLast(1),
    question = question,
    cost = cost,
    showingSent = showingSent,
)

/**
 * These turns as if they were asked on the sample's day, two minutes apart up to its time: tests ask theirs at 1,
 * 2, 3 and so on.
 */
internal fun List<SavedTurn>.today(): List<SavedTurn> {
    val last = InsightsSample.asked(question = null).askedAt
    val times = mapIndexed { i, turn -> turn.askedAt to last - (lastIndex - i) * 120_000L }.toMap()
    return map { turn ->
        turn.copy(
            askedAt = times.getValue(turn.askedAt),
            scenes = turn.scenes.map { it.copy(answers = times.getValue(it.answers)) },
        )
    }
}

/** A chat of 24 questions, "Question a" to "Question x", each with the first answer of the [sample] chat. */
internal fun longChat(sample: List<SavedTurn>): List<SavedTurn> =
    List(24) { i -> sample[0].copy(question = "Question ${'a' + i}", askedAt = i + 1L) }
        .map { turn -> turn.copy(scenes = turn.scenes.map { it.copy(answers = turn.askedAt) }) }
        .today()

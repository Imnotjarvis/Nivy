package com.nivy.insights

import androidx.compose.runtime.Immutable
import com.nivy.data.insights.SavedAnswer
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData

/**
 * Insights' page: the [period] whose totals are sent, its own and not the app's, the [payload] of
 * it once it's put together, the [question] being typed, and over it the answers [before] the last
 * question, whole ones, the oldest first, and what the page [shows] of that one. [model] is the
 * OpenRouter model's whole id. [choosePeriod] and [showingSent] are the sheets open.
 */
@Immutable
data class InsightsState(
    val period: TimePeriod,
    val payload: InsightsPayload?,
    val question: String,
    val before: List<SavedAnswer>,
    val shows: InsightsShows,
    val model: String,
    val choosePeriod: ChoosePeriodModalData?,
    val showingSent: Boolean,
)

/** What the page shows of the last question asked. */
@Immutable
sealed interface InsightsShows {
    /** Not known yet, as the page opens: the answer kept from before is being read. */
    data object Opening : InsightsShows

    /** Nothing asked yet, and no answer kept from before. */
    data object NothingAsked : InsightsShows

    /** The last question asked, and as much of its [answer] as there is, by its [progress]. */
    data class Answer(
        val answer: SavedAnswer,
        val progress: AnswerProgress = AnswerProgress.Whole,
    ) : InsightsShows

    /** There's no answer, as the [failure] says. */
    data class Failed(val failure: InsightsFailure) : InsightsShows
}

/** How much of an answer there is. */
enum class AnswerProgress {
    /** The totals are on their way, or the model thinks: no sentence of it that passes has come yet. */
    Waiting,

    /** The model is still writing it. */
    Writing,

    /** All of it, as it's kept on the phone. */
    Whole,

    /** What came of it before it broke off, which isn't kept. */
    Stopped,
}

/** Whether an answer is on its way: nothing else is asked until it's there. */
internal val InsightsShows.underway: Boolean
    get() = this is InsightsShows.Answer && (progress == AnswerProgress.Waiting || progress == AnswerProgress.Writing)

/** Whether the last question got no answer, or only part of it, so it can be tried again. */
internal val InsightsShows.fellShort: Boolean
    get() = this is InsightsShows.Failed || (this is InsightsShows.Answer && progress == AnswerProgress.Stopped)

/** Why there's no answer, each with its own words on the page. */
enum class InsightsFailure {
    /** OpenRouter couldn't be reached: offline, or its name didn't resolve. Nothing was sent. */
    Unreachable,

    /** No answer came in time. */
    TimedOut,

    /** OpenRouter refused the key (401). */
    KeyRefused,

    /** The key is out of credit (402). */
    OutOfCredit,

    /** Too many requests at once (429). */
    TooManyRequests,

    /** OpenRouter couldn't answer, for another reason. */
    Failed,

    /** What came held no sentence to read. */
    Unreadable,

    /** An answer came, but no sentence of it passed the phone's checks. */
    NothingPassed,

    /** The key kept couldn't be opened, as on a phone the app moved to, and was removed. */
    NoKey,
}

sealed interface InsightsEvent {
    // The period: its sheet, and the one chosen there, or this month by the ×.
    data object ChoosePeriod : InsightsEvent
    data class SetPeriod(val period: TimePeriod) : InsightsEvent

    data object ShowSent : InsightsEvent
    data class ChangeQuestion(val question: String) : InsightsEvent

    /** Sends the totals, and the question if there's one; [periodWords] name the period, as shown. */
    data class GetInsights(val periodWords: String) : InsightsEvent

    /** Closes whichever sheet is open. */
    data object Dismiss : InsightsEvent
}

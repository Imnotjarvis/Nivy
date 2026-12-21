package com.nivy.insights

import androidx.compose.runtime.Immutable
import com.nivy.data.insights.SavedAnswer
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData

/**
 * Insights' page: the [period] whose totals are sent, its own and not the app's, the [payload] of
 * it once it's put together, the [question] typed, and under it what the page [shows]. [model] is
 * the OpenRouter model's whole id. [choosePeriod] and [showingSent] are the sheets open.
 */
@Immutable
data class InsightsState(
    val period: TimePeriod,
    val payload: InsightsPayload?,
    val question: String,
    val shows: InsightsShows,
    val model: String,
    val choosePeriod: ChoosePeriodModalData?,
    val showingSent: Boolean,
)

/** What shows under the question. */
@Immutable
sealed interface InsightsShows {
    /** Nothing asked yet, and no answer kept from before. */
    data object NothingAsked : InsightsShows

    /** The totals went to [model], its short name, and the page waits for its answer. */
    data class Waiting(val model: String) : InsightsShows

    /** The [answer] to the last question, kept on the phone. */
    data class Answer(val answer: SavedAnswer) : InsightsShows

    /** Asking went wrong, as the [failure] says. */
    data class Failed(val failure: InsightsFailure) : InsightsShows
}

/** What can go wrong when asking, each with its own words on the page. */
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

    /** An answer came, but no fact or panel of it could be shown. */
    Unreadable,

    /** The key kept couldn't be opened, as on a phone the app moved to, and was removed. */
    NoKey,
}

sealed interface InsightsEvent {
    // The period: its sheet, the one chosen there, and ‹ and › for a month.
    data object ChoosePeriod : InsightsEvent
    data class SetPeriod(val period: TimePeriod) : InsightsEvent
    data object PreviousMonth : InsightsEvent
    data object NextMonth : InsightsEvent

    data object ShowSent : InsightsEvent
    data class ChangeQuestion(val question: String) : InsightsEvent

    /** Sends the totals, and the question if there's one; [periodWords] name the period, as shown. */
    data class GetInsights(val periodWords: String) : InsightsEvent

    /** Closes whichever sheet is open. */
    data object Dismiss : InsightsEvent
}

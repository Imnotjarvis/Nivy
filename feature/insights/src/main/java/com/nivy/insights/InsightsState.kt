package com.nivy.insights

import androidx.compose.runtime.Immutable
import com.nivy.data.insights.SavedTurn
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData

/**
 * Insights' page: the [period] whose totals are sent, its own and not the app's, the [payload] of it once
 * it's put together, with what says which [totals] those are, as a [SavedTurn] names the ones it was asked
 * over, the [question] being typed, and over it the chat: the turns [before] the last question, their
 * answers whole, the oldest first, so many of which are [earlier] than those on the page until it's scrolled to
 * its top, what the page [shows] of the last one, and what the chat [cost] so far in US dollars, null until some
 * of it is known. [model] is the OpenRouter model's whole id. [choosePeriod] and
 * [showingSent] are the sheets open.
 */
@Immutable
data class InsightsState(
    val period: TimePeriod,
    val payload: InsightsPayload?,
    val totals: String?,
    val question: String,
    val before: List<SavedTurn>,
    val earlier: Int,
    val shows: InsightsShows,
    val cost: Double?,
    val model: String,
    val choosePeriod: ChoosePeriodModalData?,
    val showingSent: Boolean,
)

/** What the page shows of the last question asked. */
@Immutable
sealed interface InsightsShows {
    /** Not known yet, as the page opens: the chat kept from before is being read. */
    data object Opening : InsightsShows

    /** Nothing asked yet, and no chat kept from before, or it was cleared. */
    data object NothingAsked : InsightsShows

    /** The last question asked, a [turn] with as much of its answer as there is, by its [progress]. */
    data class Answer(
        val turn: SavedTurn,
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

/**
 * The turns of the chat on the page whose answers are whole, the oldest first: those it goes on from, and
 * those that are kept. An answer that's on its way, broke off or never came isn't one.
 */
internal val InsightsState.chat: List<SavedTurn> get() = wholeTurns(before, shows)

/** [InsightsState.chat], of the turns [before] the last question and what the page [shows] of that one. */
internal fun wholeTurns(before: List<SavedTurn>, shows: InsightsShows): List<SavedTurn> {
    val last = (shows as? InsightsShows.Answer)?.takeIf { it.progress == AnswerProgress.Whole }?.turn
    return if (last == null) before else before + last
}

/** Whether something was asked, so that there's a chat to clear. */
internal val InsightsShows.asked: Boolean get() = this is InsightsShows.Answer || this is InsightsShows.Failed

/** Whether an answer is on its way: nothing else is asked until it's there. */
internal val InsightsShows.underway: Boolean get() = this is InsightsShows.Answer && progress.underway

/** Whether more of an answer is to come. */
internal val AnswerProgress.underway: Boolean get() = this == AnswerProgress.Waiting || this == AnswerProgress.Writing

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

    /**
     * What the person set to a [value] in the answer of a [turn], by when that was asked: a slider's amount,
     * or which of a choice's views shows, at its [path] in the data of one of the turn's scenes, by its place,
     * [scene].
     */
    data class SetInAnswer(val turn: Long, val scene: Int, val path: String, val value: Double) : InsightsEvent

    /** Shows more of the turns from before those on the page, as it's scrolled to its top. */
    data object ShowEarlier : InsightsEvent

    /** Clears the chat, to be undone while the message about it shows. */
    data object Clear : InsightsEvent

    /** Closes whichever sheet is open. */
    data object Dismiss : InsightsEvent
}

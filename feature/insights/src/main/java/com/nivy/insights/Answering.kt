package com.nivy.insights

import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterEnd
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.scene.SceneReading
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * What the page [shows] of a question once more of its answer has come, and what the try that has just ended
 * [cost] in US dollars, once, where OpenRouter says.
 */
internal data class AnswerNow(val shows: InsightsShows, val cost: Double? = null)

/**
 * What the page shows of a question's answer as the model writes it, each time a sentence or a panel of it is
 * whole, and last what it comes to: all of it, what came before it broke off, or, with no answer, why. It's an
 * answer once a sentence of it passes: until then the page waits, and with none in the end there's no answer,
 * whatever panels came. A reply the model finished that comes to no answer is asked for once more, the page still
 * waiting: what comes then stands. What can't be read of an answer the model finished is left out of it, and it's
 * whole without that.
 *
 * @property asked the turn with nothing in it yet.
 * @property reading reads one reply, from its start.
 */
internal class Answering(private val asked: SavedTurn, private val reading: () -> SceneReading) {
    /** What the page shows of [reply], which is asked for each time it's collected. */
    fun shown(reply: Flow<OpenRouterAnswer>): Flow<AnswerNow> = flow {
        val again = emitRead(reply, last = false)
        if (again) emitRead(reply, last = true)
    }

    // Emits what [reply] comes to as it's written; true when it's to be asked for once more, which the [last] never is.
    private suspend fun FlowCollector<AnswerNow>.emitRead(reply: Flow<OpenRouterAnswer>, last: Boolean): Boolean {
        val reader = reading()
        var again = false
        reply.map { answer ->
            val read = reader.read(answer.content, over = answer.ended != null)
            again = !last && answer.ended == OpenRouterEnd.Done && read.turn == null
            AnswerNow(if (again) waiting else read.shown(answer.ended, last), answer.cost)
        }.distinctUntilChanged().collect(::emit)
        return again
    }

    private val waiting = InsightsShows.Answer(asked, AnswerProgress.Waiting)

    // What the page shows of the question, its answer [ended] so, the [second] one or the first.
    private fun SceneReading.Read.shown(ended: OpenRouterEnd?, second: Boolean): InsightsShows {
        val turn = turn
        return when {
            turn != null -> InsightsShows.Answer(turn, progress(ended))
            ended == null -> waiting
            // A connection gone by the second try says that nothing was sent, but the first try was.
            second && ended == OpenRouterEnd.Unreachable -> InsightsShows.Failed(InsightsFailure.Failed)
            else -> InsightsShows.Failed(ended.failure(wrote))
        }
    }
}

// How much there is of an answer that ended so, or hasn't yet. One the model finished is whole, and one it had more to
// write of never is; one whose connection broke is when it was all written by then.
private fun SceneReading.Read.progress(ended: OpenRouterEnd?): AnswerProgress = when (ended) {
    null -> AnswerProgress.Writing
    OpenRouterEnd.Done -> AnswerProgress.Whole
    OpenRouterEnd.OutOfRoom -> AnswerProgress.Stopped
    else -> if (whole) AnswerProgress.Whole else AnswerProgress.Stopped
}

// Why there's no answer from a model that ended so, and [wrote] sentences or none.
private fun OpenRouterEnd.failure(wrote: Boolean): InsightsFailure = when (this) {
    OpenRouterEnd.Done, OpenRouterEnd.OutOfRoom ->
        if (wrote) InsightsFailure.NothingPassed else InsightsFailure.Unreadable
    OpenRouterEnd.Unreachable -> InsightsFailure.Unreachable
    OpenRouterEnd.TimedOut -> InsightsFailure.TimedOut
    OpenRouterEnd.KeyRefused -> InsightsFailure.KeyRefused
    OpenRouterEnd.OutOfCredit -> InsightsFailure.OutOfCredit
    OpenRouterEnd.TooManyRequests -> InsightsFailure.TooManyRequests
    OpenRouterEnd.Failed -> InsightsFailure.Failed
}

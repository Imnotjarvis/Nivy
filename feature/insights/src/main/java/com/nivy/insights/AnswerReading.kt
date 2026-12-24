package com.nivy.insights

import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterEnd
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedAnswer
import com.nivy.data.insights.SavedPanel
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.insights.answer.AnswerSoFar
import com.nivy.insights.answer.answerSoFar
import com.nivy.insights.answer.holdsSentences
import com.nivy.insights.answer.readAnswer
import com.nivy.insights.answer.readPanels
import com.nivy.wallet.ui.insights.ReadyPanel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonElement

/**
 * Reads the answer to one question as the model writes it: each sentence and panel once it's whole,
 * written by the phone ([readAnswer], [readPanels]), each panel a screen lends with what it shows as of
 * now. It's an answer once a sentence of it passes: until then the page waits, and with none in the end
 * there's no answer, whatever panels came.
 *
 * @property asked the answer with nothing in it yet: the question, and what it was asked of.
 * @property sent the totals that were sent with it, which every figure is worked out from.
 * @property offered the kinds of panels the model was offered.
 * @property ready of the kinds the [lent] panels are of, those with something to show.
 */
internal class AnswerReading(
    private val asked: SavedAnswer,
    private val sent: InsightsPayload,
    private val offered: Set<PanelKind>,
    private val lent: LentPanels,
    private val ready: Map<PanelKind, ReadyPanel>,
) {
    // What each panel the model asked for came to, null for nothing: worked out once, as the answer is
    // read again each time there's more of it.
    private val filled = mutableMapOf<SavedPanel, SavedPanel?>()

    /**
     * What the page shows of the [answer] as it comes, each time a sentence or a panel of it is whole,
     * and last what it comes to: all of it, what came before it broke off, or, with no answer, why.
     */
    fun shown(answer: Flow<OpenRouterAnswer>): Flow<InsightsShows> = answer
        .map { answerSoFar(it.content) to it.ended }
        .distinctUntilChanged()
        .map { (soFar, ended) -> read(soFar, ended) }

    private suspend fun read(soFar: AnswerSoFar?, ended: OpenRouterEnd?): InsightsShows {
        val answer = soFar?.let { written(it) }
        return when {
            answer != null -> InsightsShows.Answer(answer, soFar.progress(ended))
            ended == null -> InsightsShows.Answer(asked, AnswerProgress.Waiting)
            else -> InsightsShows.Failed(ended.failure(wrote = soFar != null && holdsSentences(soFar.json)))
        }
    }

    // The sentences and panels there are [soFar]; null until a sentence passes. A panel a screen lends is
    // dropped where what it shows comes to nothing.
    private suspend fun written(soFar: AnswerSoFar): SavedAnswer? {
        val lines = readAnswer(soFar.json, sent, asked.question)
        if (lines.isEmpty()) return null
        val panels = readPanels(soFar.json, sent, asked.question, offered)
        panels.filter { it !in filled }.forEach { filled[it] = lent.filled(it, ready) }
        return asked.copy(lines = lines, panels = panels.mapNotNull(filled::get).withoutRepeats())
    }
}

// How much there is of an answer that ended so, or hasn't yet.
private fun AnswerSoFar.progress(ended: OpenRouterEnd?): AnswerProgress = when {
    ended == null -> AnswerProgress.Writing
    whole -> AnswerProgress.Whole
    else -> AnswerProgress.Stopped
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

// Of the panels Nivy fills, one that shows the same as one of its kind before it is dropped: asking
// for the same twice adds nothing.
private fun List<SavedPanel>.withoutRepeats(): List<SavedPanel> {
    val shown = mutableSetOf<Pair<String, JsonElement>>()
    return filter { panel -> panel.data?.let { shown.add(panel.kind to it) } ?: true }
}

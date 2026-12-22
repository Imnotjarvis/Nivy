package com.nivy.insights

import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterEnd
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedAnswer
import com.nivy.data.insights.SavedPanel
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.insights.answer.AnswerSoFar
import com.nivy.insights.answer.answerSoFar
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
 * now.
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
     * and last what it comes to: all of it, what came before it broke off, or, with nothing to show, why.
     */
    fun shown(answer: Flow<OpenRouterAnswer>): Flow<InsightsShows> = answer
        .map { answerSoFar(it.content) to it.ended }
        .distinctUntilChanged()
        .map { (soFar, ended) -> read(soFar, ended) }

    private suspend fun read(soFar: AnswerSoFar?, ended: OpenRouterEnd?): InsightsShows {
        val answer = if (soFar == null) asked else written(soFar)
        val nothing = answer.lines.isEmpty() && answer.panels.isEmpty()
        return when {
            ended == null && nothing && !answer.leftOut -> InsightsShows.Answer(answer, AnswerProgress.Waiting)
            ended == null -> InsightsShows.Answer(answer, AnswerProgress.Writing)
            nothing -> InsightsShows.Failed(ended.failure)
            soFar?.whole == true -> InsightsShows.Answer(answer, AnswerProgress.Whole)
            else -> InsightsShows.Answer(answer, AnswerProgress.Stopped)
        }
    }

    // The sentences and panels there are [soFar]. A panel a screen lends is dropped where what it shows
    // comes to nothing.
    private suspend fun written(soFar: AnswerSoFar): SavedAnswer {
        val words = readAnswer(soFar.json, sent, asked.question)
        val panels = readPanels(soFar.json, sent, asked.question, offered)
        panels.filter { it !in filled }.forEach { filled[it] = lent.filled(it, ready) }
        return asked.copy(
            lines = words.lines,
            leftOut = words.leftOut,
            panels = panels.mapNotNull(filled::get).withoutRepeats(),
        )
    }
}

// Why nothing shows of an answer that ended so.
private val OpenRouterEnd.failure: InsightsFailure
    get() = when (this) {
        OpenRouterEnd.Done -> InsightsFailure.Unreadable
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

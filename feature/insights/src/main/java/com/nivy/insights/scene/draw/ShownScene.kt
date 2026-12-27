package com.nivy.insights.scene.draw

import com.nivy.data.insights.SavedTurn
import com.nivy.data.insights.SavedValue
import com.nivy.insights.amountsHidden
import com.nivy.insights.answer.TypedAmounts
import com.nivy.insights.asShown
import com.nivy.insights.hidesHints
import com.nivy.insights.reworded
import com.nivy.insights.scene.Scene
import com.nivy.insights.scene.ScenePanel
import com.nivy.insights.scene.ScenePart
import com.nivy.insights.scene.ScenePart.Bridge
import com.nivy.insights.scene.ScenePart.Choice
import com.nivy.insights.scene.ScenePart.Compare
import com.nivy.insights.scene.ScenePart.Course
import com.nivy.insights.scene.ScenePart.Figures
import com.nivy.insights.scene.ScenePart.Flow
import com.nivy.insights.scene.ScenePart.Hundred
import com.nivy.insights.scene.ScenePart.Slider
import com.nivy.insights.signsHidden
import com.nivy.wallet.utils.AmountPrivacy

// A scene is worked out with its amounts in full. What the page and its panels show of it is made here, so
// that a sentence and the panel under it hide the same.

/**
 * What the person gave by a turn of a chat, by the [turns] up to it: the amounts typed in the questions, and
 * where sliders were as each was asked. An answer's words repeat them, with a currency or without one; while
 * the app hides amounts, they're hidden too, with those in [currency]. While it hides only some, so is what
 * would tell one from another that shows: each percent, a sign, and how long the balance lasts.
 */
internal class GivenAmounts(turns: List<SavedTurn>, val currency: String) {
    // A full stop between two questions, so that no number is read across them.
    private val typed by lazy {
        TypedAmounts(
            question = turns.mapNotNull { it.question }.joinToString(".\n"),
            currency = currency,
            set = turns.flatMap { turn -> turn.set.map { it.amount } },
            months = turns.mapNotNull { it.totals?.figures?.get(MonthsCovered)?.value },
        )
    }

    /** These [words], a question's or an answer's, as they're shown: as they are, or with no amount left in them. */
    fun shown(words: String): String = when {
        !AmountPrivacy.hidden -> words
        hidesHints -> typed.hiddenIn(words, hints = true).amountsHidden(currency).signsHidden()
        else -> typed.hiddenIn(words).amountsHidden(currency)
    }

    private companion object {
        // The id of how many months the balance lasts, among the totals.
        const val MonthsCovered = "balance.monthsCovered"
    }
}

/**
 * What the person gave by a [turn] of the [chat]. While nothing of its answer is in, its amounts are in the
 * currency of the one before.
 */
internal fun givenBy(turn: SavedTurn, chat: List<SavedTurn>): GivenAmounts {
    val turns = chat.takeWhile { it.askedAt != turn.askedAt } + turn
    return GivenAmounts(turns, currency = turns.mapNotNull { it.totals }.lastOrNull()?.currency.orEmpty())
}

/**
 * This scene as it's shown: as it is, or, while the app hides amounts, with none in its sentences, its panels'
 * words and what's written of its figures, those the person [given] among them. The figures themselves stay, as
 * charts keep their shapes, and what a chart writes of them it hides as it's drawn.
 */
internal fun Scene.asShown(given: GivenAmounts): Scene =
    if (AmountPrivacy.hidden) Scene(sentences.map(given::shown), panels.map { it.hidden(given) }) else this

private fun ScenePanel.hidden(given: GivenAmounts): ScenePanel = when (this) {
    // What it shows but its words is hidden by what draws it, [AnswerPanel].
    is ScenePanel.Nivys -> copy(panel = panel.reworded(given::shown))
    is ScenePanel.OfParts -> copy(
        title = given.shown(title),
        legend = legend?.let(given::shown),
        parts = parts.map { it.hidden(given) },
        finding = finding?.let(given::shown),
        note = note?.let(given::shown),
        link = link?.let { it.copy(label = given.shown(it.label)) },
    )
}

private fun ScenePart.hidden(given: GivenAmounts): ScenePart {
    fun words(text: String) = given.shown(text)
    fun value(of: SavedValue) = of.asShown(given.currency)
    fun stream(of: Flow.Stream): Flow.Stream =
        of.copy(label = words(of.label), value = value(of.value), parts = of.parts.map(::stream))
    fun amount(of: Bridge.Amount) = of.copy(label = words(of.label), value = value(of.value))
    fun line(of: Course.Line) = of.copy(label = words(of.label))
    return when (this) {
        is Figures -> copy(
            items = items.map { Figures.Item(words(it.label), value(it.value), it.note?.let(::words)) },
        )
        is Flow -> copy(whole = stream(whole))
        is Bridge -> Bridge(amount(from), changes.map(::amount), amount(to))
        is Course -> copy(
            adds = words(adds),
            now = now?.let(::line),
            tried = tried?.let(::line),
            once = once?.let { it.copy(label = words(it.label)) },
        )
        is Hundred -> Hundred(
            whole = value(whole),
            parts = parts.map { it.copy(label = words(it.label), value = value(it.value)) },
        )
        is Compare -> Compare(words(before), words(after), rows.map { it.copy(label = words(it.label)) })
        is Slider -> copy(label = words(label), value = value(value))
        is Choice -> copy(options = options.map { Choice.Option(words(it.label), it.part.hidden(given)) })
    }
}

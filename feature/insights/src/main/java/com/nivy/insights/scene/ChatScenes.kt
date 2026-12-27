package com.nivy.insights.scene

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.insights.SavedScene
import com.nivy.data.insights.SavedSet
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.answer.KeptTotals
import com.nivy.wallet.utils.AppNumberFormat
import kotlin.math.abs

// What the page asks of the turns it keeps: how each is drawn, and where its sliders and choices are.

/**
 * What a [turn] of the [chat], one of its turns, shows, its sliders where they are: worked out from what's kept
 * alone, with the numbers the person typed in it and before it, in the [format] chosen now, whichever it was read
 * in. Empty while there's nothing of its answer.
 */
internal fun sceneOf(
    turn: SavedTurn,
    chat: List<SavedTurn>,
    format: NumberDisplayFormat = AppNumberFormat.chosen,
): Scene {
    val totals = turn.totals ?: return Scene(emptyList(), emptyList())
    val asked = chat.takeWhile { it.askedAt != turn.askedAt } + turn
    val typed = asked.typedNumbers(totals.currency)
    val words = SceneWords(KeptTotals(totals), typed, advice = turn.question != null, format)
    return SceneReader(turn.scenes, words, turn.set).read().scene
}

/** Where this scene's sliders are, which goes with the next question: each once, in the page's order. */
internal val Scene.set: List<SavedSet>
    get() = panels.filterIsInstance<ScenePanel.OfParts>()
        .flatMap { it.parts }
        .filterIsInstance<ScenePart.Slider>()
        .map { SavedSet(id = it.path.removePrefix(SetPath), label = it.label, amount = it.value.value) }
        .distinctBy { it.id }

/**
 * This turn with what the person set to a [value] in one of its scenes, by its place, [scene]: a slider's amount,
 * or which of a choice's views shows, by where it is in the scene's data, its [path]. As it was, for a place a
 * slider doesn't stop at, or a view a choice doesn't have.
 */
internal fun SavedTurn.with(scene: Int, path: String, value: Double): SavedTurn {
    val held = scenes.getOrNull(scene) ?: return this
    val place = held.placeOf(path, value) ?: return this
    val moved = held.copy(data = held.data + (path to place))
    return copy(scenes = scenes.mapIndexed { index, own -> if (index == scene) moved else own })
}

// The stop of the slider at [path] that [value] is, but for how it was rounded, or the view of the choice there.
private fun SavedScene.placeOf(path: String, value: Double): Double? {
    val places = stops[path]?.all
        ?: parts.filter { it.component == ChoicePart && it.path == path }.maxOfOrNull { it.held.size }
            ?.let { views -> List(views) { it.toDouble() } }
    return places?.firstOrNull { abs(it - value) < Closeness }
}

// How close a value has to be to a place to be it: the finger's position comes as a Float.
private const val Closeness = 0.01

package com.nivy.data.insights

import com.nivy.base.kotlinxserilzation.KSerializerLocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

// Insights' chat as the phone keeps it, to show again and go on from: each question with the scenes that
// answer it, in the parts the model wrote (A2UI), and the figures those parts point at, as they were when
// they were sent. So a chat reads the same later, whatever has changed since, and its sliders still work.
// Never in a backup. Of it, the questions, where the sliders were and the answers' parts go with the next
// question.

/**
 * The chat: its [turns], the oldest first, and what it [cost] so far in US dollars, as OpenRouter counts
 * it, every try with it, also those that came to nothing; null until some of it is known.
 */
@Serializable
data class SavedChat(val turns: List<SavedTurn> = emptyList(), val cost: Double? = null)

/**
 * A question of the chat and its answer.
 *
 * @property question what was asked, or null for an overview.
 * @property period the period's words, as they were when it was asked ("Last 12 months").
 * @property askedAt when it was asked, in milliseconds since the epoch; no two turns have the same, so it
 * also says which turn one is.
 * @property model the OpenRouter model that answered, its whole id.
 * @property set where the sliders of the answer before were as it was asked, which went with it.
 * @property totals the totals it was asked over; null while they're put together.
 * @property scenes what answers it: its own scene, then those of earlier answers it changed, each as it
 * is after the change; none until something of it has come.
 */
@Serializable
data class SavedTurn(
    val question: String?,
    val period: String,
    val askedAt: Long,
    val model: String,
    val set: List<SavedSet> = emptyList(),
    val totals: SavedTotals? = null,
    val scenes: List<SavedScene> = emptyList(),
)

/** Where a slider was: its [id], "shopping" in {set.shopping}, its [label], as it's read, and its [amount]. */
@Serializable
data class SavedSet(val id: String, val label: String, val amount: Double)

/**
 * What a turn keeps of the totals it was asked over: what its scenes use of them, and what says which they
 * were.
 *
 * @property id the same for two questions that were sent the same totals.
 * @property grouping how they were grouped, a grouping's key (a day, a month or a year).
 * @property currency the currency of every amount.
 * @property today the day they were sent.
 * @property monthStartDay the day of the month months started on, which says which month [today] was in.
 * @property figures the value of each id the scenes point at.
 * @property names the names and dates in them with a number, which a sentence may hold as they are.
 */
@Serializable
data class SavedTotals(
    val id: String,
    val grouping: String,
    val currency: String,
    @Serializable(with = KSerializerLocalDate::class) val today: LocalDate,
    val monthStartDay: Int,
    val figures: Map<String, SavedFigure> = emptyMap(),
    val names: List<String> = emptyList(),
)

/**
 * What an id stood for: a [value] that's an amount, a share or a count, by its [measure], or, with none, a number no
 * formula takes, written to its tenth; or a [text].
 */
@Serializable
data class SavedFigure(val value: Double? = null, val measure: SavedMeasure? = null, val text: String? = null)

/**
 * A scene: the parts of an answer, as the model wrote them, and what they're bound to.
 *
 * @property answers the turn whose answer it is, by when that was asked: the turn it's kept in, or an
 * earlier one, whose answer the turn it's kept in changed.
 * @property parts its parts, each whole, with an id of its own; one named Answer holds the rest.
 * @property changed of an earlier answer's, the ids of the parts this turn wrote anew.
 * @property start what its parts were bound to as it came, by path: "set/shopping" is a slider's amount,
 * "view/by" which of a choice's views shows, from 0.
 * @property data the same as the person has them now.
 * @property panels Nivy's own panels in it, by their parts' ids, filled when the answer was read.
 * @property links what its links open, by their parts' ids.
 * @property stops where each of its sliders may stop, by its path.
 * @property sliderless the paths of the amounts the model set with no slider on the page, which nothing tells.
 */
@Serializable
data class SavedScene(
    val answers: Long,
    val parts: List<JsonObject>,
    val changed: List<String> = emptyList(),
    val start: Map<String, Double> = emptyMap(),
    val data: Map<String, Double> = start,
    val panels: Map<String, SavedPanel> = emptyMap(),
    val links: Map<String, SavedLink> = emptyMap(),
    val stops: Map<String, SavedStops> = emptyMap(),
    val sliderless: Set<String> = emptySet(),
)

/**
 * The transactions a link opens: the expenses [from] one day [to] another, both counted, of one
 * [category], by its id, or of every one with [everyCategory]; with neither, those without a category.
 * [title] and [period] name them, as the page that opens does.
 */
@Serializable
data class SavedLink(
    val title: String,
    val period: String,
    @Serializable(with = KSerializerLocalDate::class) val from: LocalDate,
    @Serializable(with = KSerializerLocalDate::class) val to: LocalDate,
    val category: String? = null,
    val everyCategory: Boolean = false,
)

/**
 * Where a slider may stop: every [step] from [least] to [most]. Only as far as everything that follows it
 * can still be worked out, so that nothing goes from the page as it moves.
 */
@Serializable
data class SavedStops(val least: Double, val most: Double, val step: Double)

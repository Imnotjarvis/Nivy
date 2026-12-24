package com.nivy.data.insights

// A question of Insights as it's sent, with the chat before it.

/**
 * A question of a chat, and all that goes with it.
 *
 * @property payload the totals it's asked over, in JSON.
 * @property kinds the kinds of Nivy's own panels an answer may ask for.
 * @property asked the question.
 * @property before the questions before it over the same totals, with their answers, the oldest first:
 * [MostBefore] at most, the last ones.
 * @property overOthers the questions before it over other totals, as of another period or another day, the oldest
 * first.
 */
data class AskedChat(
    val payload: String,
    val kinds: Set<PanelKind>,
    val asked: AskedQuestion,
    val before: List<AnsweredQuestion> = emptyList(),
    val overOthers: List<AskedOverOthers> = emptyList(),
) {
    companion object {
        /** How many questions over the same totals go with one, at most. */
        const val MostBefore = 20
    }
}

/**
 * What was asked: the [question], or null for an overview, and where the sliders of the answer before were as it
 * was, the [set], none without any.
 */
data class AskedQuestion(val question: String?, val set: List<SavedSet> = emptyList())

/**
 * A question [asked] over the same totals, and its [reply], as the phone writes it again from what it kept: A2UI
 * messages, a line each. Its surface is named by its place among those sent, "a1" for the first, whatever the
 * model called it.
 */
data class AnsweredQuestion(val asked: AskedQuestion, val reply: String)

/**
 * A question asked over other totals: its [question], or null for an overview, the [period]'s words, and the
 * [sentences] of its answer as the page showed them.
 */
data class AskedOverOthers(val question: String?, val period: String, val sentences: List<String>)

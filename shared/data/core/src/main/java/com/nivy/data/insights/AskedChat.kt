package com.nivy.data.insights

// A question of Insights as it's sent, with the chat before it.

/**
 * A question of a chat, and all that goes with it.
 *
 * @property payload the totals it's asked over, in JSON.
 * @property kinds the kinds of Nivy's own panels an answer may ask for.
 * @property asked the question.
 * @property before of the chat's last [MostBefore] questions before it, those over the same totals, with their
 * answers, the oldest first.
 * @property overOthers the rest of those, over other totals, as of another period or another day, the oldest first.
 */
data class AskedChat(
    val payload: String,
    val kinds: Set<PanelKind>,
    val asked: AskedQuestion,
    val before: List<AnsweredQuestion> = emptyList(),
    val overOthers: List<AskedOverOthers> = emptyList(),
) {
    companion object {
        /** How many questions of the chat go with the next at most, the last ones, whichever totals they're over. */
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
 * [sentences] of its answer as the page showed them, their numbers with a dot whichever format it writes them in.
 */
data class AskedOverOthers(val question: String?, val period: String, val sentences: List<String>)

package com.nivy.data.insights

/** What a sentence of Insights' answer is for, by its [key], as the model writes it and the schema lists it. */
enum class AnswerRole(val key: String) {
    /** The answer itself. */
    Answer("answer"),

    /** What the answer rests on. */
    Reason("reason"),

    /** What the question needs and the totals sent don't hold. */
    Missing("missing"),
}

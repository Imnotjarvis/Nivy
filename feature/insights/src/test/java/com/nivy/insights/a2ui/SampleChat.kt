package com.nivy.insights.a2ui

import com.nivy.insights.InsightsSample

/** What's asked in the sample chat, each question leaning on what came before it. */
internal val SampleQuestions = listOf(
    "Where did November's money go?",
    "Why was it more than October?",
    "What if I keep shopping at 200 a month?",
    "And with a 1,200 trip in March?",
)

/** The sample chat, its first [turns] answered, each reply as a model writes it, over [InsightsSample]'s totals. */
internal fun sampleChat(turns: Int = SampleQuestions.size): ChatSession = ChatSession(InsightsSample.Payload).apply {
    SampleQuestions.take(turns).forEachIndexed { i, question -> reply(question, sceneFile("turn${i + 1}")) }
}

internal fun sceneFile(name: String): String = sceneText("$name.jsonl")

internal fun sceneText(file: String): String =
    checkNotNull(ChatSession::class.java.getResource("/a2ui/$file")) { "No $file" }.readText()

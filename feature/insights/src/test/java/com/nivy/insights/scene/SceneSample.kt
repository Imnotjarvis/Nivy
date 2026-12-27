package com.nivy.insights.scene

import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedSet
import com.nivy.data.insights.SavedTurn
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.insights.InsightsSample
import com.nivy.insights.LentPanels
import com.nivy.insights.answer.offeredKinds
import com.nivy.insights.lentBy
import com.nivy.wallet.ui.insights.ReadyPanel
import io.kotest.matchers.nulls.shouldNotBeNull
import java.time.YearMonth

// Replies as a model writes them, whole ones from the test resources and small ones put together here, and
// what reads them, over [InsightsSample]'s payload: a chat asked on Dec 17, 2026.

/** The questions of the sample chat, a reply each in "chat", and again by a model in "replies". */
internal val SampleQuestions = listOf(
    "Where did November's money go?",
    "Why was it more than October?",
    "What if I keep shopping at 200 a month?",
    "And with a 1,200 trip in March?",
)

/** The month after the sample's day, which what adds up starts with. */
internal val NextMonth: YearMonth = YearMonth.of(2027, 1)

/** The reply in the test resources at [path]: "chat/3-a-cap". */
internal fun replyAt(path: String): String =
    checkNotNull(SceneReading::class.java.getResource("/scene/$path.jsonl")) { "No $path" }.readText().trim()

/** A turn as it's asked after those [before], with nothing of its answer: the sliders on the page go with it. */
internal fun asked(
    question: String?,
    before: List<SavedTurn> = emptyList(),
    set: List<SavedSet> = before.lastOrNull()?.let { sceneOf(it, before).set }.orEmpty(),
) = SavedTurn(question, "Last 12 months", askedAt = before.size + 1L, InsightsSettings.DefaultModel, set)

/** What reads the reply to the turn [asked], after those [before], over the [payload]. */
internal fun readingOf(
    asked: SavedTurn,
    before: List<SavedTurn> = emptyList(),
    payload: InsightsPayload = InsightsSample.Payload,
    lent: LentPanels = lentBy(),
    ready: Map<PanelKind, ReadyPanel> = emptyMap(),
) = SceneReading(asked, before, payload, offeredKinds(payload) + ready.keys, lent, ready)

/** These turns and one more: the [question] as asked now, answered with a whole [reply]. */
internal suspend fun List<SavedTurn>.andAsked(
    question: String?,
    reply: String,
    payload: InsightsPayload = InsightsSample.Payload,
): List<SavedTurn> =
    this + readingOf(asked(question, this), this, payload).read(reply, over = true).turn.shouldNotBeNull()

/** The sample chat after its first [turns] questions. */
internal suspend fun sampleChat(turns: Int): List<SavedTurn> {
    val replies = listOf("chat/1-where-it-went", "chat/2-why-more", "chat/3-a-cap", "chat/4-a-trip")
    return SampleQuestions.zip(replies).take(turns).fold(emptyList()) { chat, (question, reply) ->
        chat.andAsked(question, replyAt(reply))
    }
}

/** What the last of these turns shows. */
internal val List<SavedTurn>.scene: Scene get() = sceneOf(last(), this)

/** These turns with a slider of the last one's moved: the one of its [scene] that sets [name], to [value]. */
internal fun List<SavedTurn>.moved(name: String, value: Double, scene: Int = 0): List<SavedTurn> =
    dropLast(1) + last().with(scene, "set/$name", value)

/** The panels the last of these turns shows that the model put together. */
internal val Scene.ofParts: List<ScenePanel.OfParts> get() = panels.filterIsInstance<ScenePanel.OfParts>()

/** The first part of a type in this scene. */
internal inline fun <reified T : ScenePart> Scene.first(): T =
    ofParts.flatMap { it.parts }.filterIsInstance<T>().first()

/** A part as a model writes it: its [id], what it is, its [component], and its other [properties] in JSON. */
internal fun part(id: String, component: String, properties: String = ""): String =
    listOf(""""id":"$id"""", """"component":"$component"""", properties).filter { it.isNotEmpty() }
        .joinToString(",", "{", "}")

/** A sentence of an answer as a model writes it. */
internal fun said(id: String, text: String, role: String = "reason"): String =
    part(id, "Sentence", """"role":"$role","text":"$text"""")

/** The root that holds [children]. */
internal fun root(vararg children: String): String = part("root", "Answer", children(*children))

/** The property that names the parts another holds. */
internal fun children(vararg ids: String): String = ids.joinToString(",", """"children":[""", "]") { "\"$it\"" }

/** The message that makes a [surface]. */
internal fun made(surface: String): String =
    """{"version":"v0.9","createSurface":{"surfaceId":"$surface","catalogId":"nivy/insights/1"}}"""

/** The message with the [parts] of a [surface]. */
internal fun written(surface: String, vararg parts: String): String =
    """{"version":"v0.9","updateComponents":{"surfaceId":"$surface","components":[${parts.joinToString(",")}]}}"""

/** The message that sets a [surface]'s sliders to the amounts in [set], in JSON. */
internal fun setTo(surface: String, set: String): String =
    """{"version":"v0.9","updateDataModel":{"surfaceId":"$surface","path":"/set","value":{$set}}}"""

/** The sentence of the small answers here: rent was 750.00 EUR a month. */
internal const val RentSaid = "Rent was {c.1.avg} a month"

/** [RentSaid] as the page shows it. */
internal const val RentShown = "Rent was 750.00\u00A0EUR a month"

/** An answer of one [sentence] and what else its root [held], with the [parts] of it and what's [set], in JSON. */
internal fun answered(
    held: List<String>,
    vararg parts: String,
    set: String = "",
    sentence: String = RentSaid,
): String =
    listOfNotNull(
        made("a1"),
        setTo("a1", set).takeIf { set.isNotEmpty() },
        written("a1", root("s1", *held.toTypedArray()), said("s1", sentence, role = "answer"), *parts),
    ).joinToString("\n")

/** What the page shows of a [reply] to a [question] asked first; null when it's no answer. */
internal suspend fun shown(reply: String, question: String? = "What about 300, 2,000 and 1,200?"): Scene? {
    val turn = readingOf(asked(question)).read(reply, over = true).turn ?: return null
    return sceneOf(turn, listOf(turn))
}

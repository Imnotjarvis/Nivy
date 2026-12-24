package com.nivy.data.insights

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

// The way Insights asked before it was a chat: each question on its own, answered with one JSON object. Its page
// still does until it's built again. Then this file goes, with what it alone uses: OpenRouterDataSource's ask for
// one question, ChatRequest's response format, InsightsSettings' last answer, and SavedAnswer.

/**
 * The request that asks [model] about the [payload] and the [question], offering the panel [kinds]: the
 * system prompt and the answer's schema with the rules and fields of those kinds.
 */
internal fun jsonAnswerRequest(
    model: String,
    payload: String,
    question: String?,
    kinds: Set<PanelKind>,
): ChatRequest = chatRequest(
    model = model,
    messages = listOf(
        ChatMessage(role = "system", content = jsonSystemPrompt(kinds)),
        ChatMessage(role = "user", content = userMessage(payload, question)),
    ),
).copy(
    responseFormat = ResponseFormat(
        type = "json_schema",
        jsonSchema = JsonSchemaFormat(name = AnswerSchemaName, strict = true, schema = answerSchema(kinds)),
    ),
)

@Serializable
internal data class ResponseFormat(
    val type: String,
    @SerialName("json_schema") val jsonSchema: JsonSchemaFormat,
)

@Serializable
internal data class JsonSchemaFormat(val name: String, val strict: Boolean, val schema: JsonObject)

/** The system prompt: what the payload holds, how to write a number, and what to write. */
internal const val SystemPrompt = """You answer questions for Nivy, a money manager, from a JSON payload of one person's totals. Return JSON that matches the schema: the answer, a sentence at a time, then the panels that show what it rests on.

$AnswerRules"""

/**
 * The system prompt of a request that offers the panel [kinds]: [SystemPrompt], a blank line, and the
 * rules for panels, with a line for each kind offered.
 */
internal fun jsonSystemPrompt(kinds: Set<PanelKind>): String =
    SystemPrompt + "\n\n" + kindsPrompt(PanelsPrompt, kinds)

// What every panel holds and how panels go with the answer, then the heading of the kinds' rules.
private const val PanelsPrompt = """Panels
- After the answer, return the panels that show it: charts and rows Nivy draws from the references you give, in the order to show them, the most telling first. For a question, only what the answer rests on or what the question asks to see, 1 or 2 and 3 at most; for an overview, up to 10. A panel's finding says what its chart shows, and never repeats a sentence of the answer.
- Every panel has every field: kind, title, finding, notes, series, items, highlight, against, month, rate and change. Fill only those its kind uses below and leave the others empty: "" for text, [] for a list, null for rate.
$PanelRules"""

/** The person's message: the [payload], then their [question], or, without one, a request for an overview. */
internal fun userMessage(payload: String, question: String?): String {
    val ask = question?.trim()?.takeIf { it.isNotEmpty() }
    return if (ask == null) {
        "$payload\n\nNo question: give an overview of what stands out in these totals."
    } else {
        "$payload\n\nThe person asks: $ask"
    }
}

/**
 * The answer's shape with the panel [kinds] offered, held to strictly: its sentences, each a text and
 * its role, then its panels, each with every field whatever its kind, a field its kind doesn't use
 * empty. The fields are the same whatever the kinds: only the list of kinds changes, in the catalog's
 * order. The answer comes first, and a sentence, an item and a panel each end in a short field, as an
 * answer is read while it's written, and a model may stop a list after one that ends in long text.
 */
internal fun answerSchema(kinds: Set<PanelKind>): JsonObject = strictObject(
    mapOf(
        "answer" to arraySchema(
            strictObject(mapOf("text" to textSchema(), "role" to choiceSchema(AnswerRole.entries.map { it.key }))),
        ),
        "panels" to arraySchema(panelSchema(kinds)),
    ),
)

/** The schema's name, as the request gives it. */
internal const val AnswerSchemaName = "nivy_insights"

// A panel: its kind, one of those offered, its words, and the slots of data any kind may fill.
private fun panelSchema(kinds: Set<PanelKind>): JsonObject = strictObject(
    mapOf(
        "kind" to choiceSchema(PanelKind.entries.filter { it in kinds }.map { it.key }),
        "title" to textSchema(),
        "finding" to textSchema(),
        "notes" to textsSchema(),
        "series" to textsSchema(),
        "items" to arraySchema(
            strictObject(mapOf("label" to textSchema(), "note" to textSchema(), "value" to textSchema())),
        ),
        "highlight" to textSchema(),
        "against" to textSchema(),
        "month" to textSchema(),
        "rate" to buildJsonObject {
            putJsonArray("type") {
                add("number")
                add("null")
            }
        },
        "change" to textSchema(),
    ),
)

// An object of exactly its [properties], each one required.
private fun strictObject(properties: Map<String, JsonElement>): JsonObject = buildJsonObject {
    put("type", "object")
    put("properties", JsonObject(properties))
    putJsonArray("required") { properties.keys.forEach { add(it) } }
    put("additionalProperties", false)
}

private fun arraySchema(items: JsonElement): JsonObject = buildJsonObject {
    put("type", "array")
    put("items", items)
}

private fun textSchema(): JsonObject = buildJsonObject { put("type", "string") }

private fun textsSchema(): JsonObject = arraySchema(textSchema())

// A string that's one of the [choices].
private fun choiceSchema(choices: List<String>): JsonObject = buildJsonObject {
    put("type", "string")
    putJsonArray("enum") { choices.forEach { add(it) } }
}

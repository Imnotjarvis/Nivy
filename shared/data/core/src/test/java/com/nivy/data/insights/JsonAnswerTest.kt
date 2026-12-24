package com.nivy.data.insights

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldStartWith
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/** A question asked on its own, as Insights' page asks it until it's a chat (JsonAnswer.kt): goes with it. */
class JsonAnswerTest {
    private val requests = mutableListOf<HttpRequestData>()
    private val source = OpenRouterDataSource(
        openRouterClient(
            MockEngine { request ->
                requests += request
                respond("data: [DONE]\n\n")
            },
        ),
    )

    @Test
    fun `the rules for the answer come first, then those for panels`() {
        // when
        val prompt = jsonSystemPrompt(PanelKind.entries.toSet())

        // then
        prompt shouldStartWith "$SystemPrompt\n\nPanels\n- After the answer, return the panels that show it"
        SystemPrompt shouldEndWith AnswerRules
    }

    @Test
    fun `the totals and the question go in one message, after the rules`() = runTest {
        // when
        source.ask("sk", Model, Payload, question = "Why?", kinds = setOf(PanelKind.Finding)).last()

        // then
        val messages = body().getValue("messages").jsonArray.map { it.jsonObject }
        messages.map { it["role"]?.jsonPrimitive?.content } shouldBe listOf("system", "user")
        messages[1]["content"]?.jsonPrimitive?.content shouldBe "$Payload\n\nThe person asks: Why?"
    }

    @Test
    fun `without a question, the model is asked for an overview`() = runTest {
        // when
        source.ask("sk", Model, Payload, question = " ", kinds = setOf(PanelKind.Finding)).last()

        // then
        val user = body().getValue("messages").jsonArray[1].jsonObject["content"]?.jsonPrimitive?.content.orEmpty()
        user shouldStartWith Payload
        user shouldEndWith "give an overview of what stands out in these totals."
    }

    @Test
    fun `the request holds the answer to its schema, with the rules and the names of the kinds offered only`() =
        runTest {
            // when
            val kinds = linkedSetOf(PanelKind.Split, PanelKind.Finding, PanelKind.Progress)
            source.ask("sk", Model, Payload, question = null, kinds = kinds).last()

            // then
            val body = body()
            val system = body.getValue("messages").jsonArray[0].jsonObject["content"]?.jsonPrimitive?.content.orEmpty()
            system shouldStartWith "$SystemPrompt\n\nPanels\n"
            system.substringAfter("\nThe kinds:\n").lines().map { it.substringBefore(":") } shouldBe
                listOf("- finding", "- split", "- progress")
            val format = body.getValue("response_format").jsonObject
            format["type"]?.jsonPrimitive?.content shouldBe "json_schema"
            val schema = format.getValue("json_schema").jsonObject
            schema["name"]?.jsonPrimitive?.content shouldBe "nivy_insights"
            schema["strict"]?.jsonPrimitive?.boolean shouldBe true
            val panel = schema.getValue("schema").jsonObject.getValue("properties").jsonObject
                .getValue("panels").jsonObject.getValue("items").jsonObject.getValue("properties").jsonObject
            panel.getValue("kind").jsonObject.getValue("enum").jsonArray.map { it.jsonPrimitive.content } shouldBe
                listOf("finding", "split", "progress")
        }

    // What was sent, the one time it was.
    private suspend fun body(): JsonObject =
        Json.parseToJsonElement(requests.single().body.toByteArray().decodeToString()).jsonObject

    private companion object {
        const val Model = "acme/fast-model"
        const val Payload = """{"version":1,"currency":"EUR"}"""
    }
}

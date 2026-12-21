package com.nivy.data.insights

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldStartWith
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.pluginOrNull
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Against answers as OpenRouter gives them, served by Ktor's mock engine: nothing goes out. */
class OpenRouterDataSourceTest {
    private val requests = mutableListOf<HttpRequestData>()
    private var answer: MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = {
        respondJson(Answered)
    }
    private val client = openRouterClient(
        MockEngine { request ->
            requests += request
            answer(request)
        }
    )
    private val source = OpenRouterDataSource(client)

    @Test
    fun `the totals and the question go to the chosen model with the key, held to the schema`() = runTest {
        // when
        source.ask(key = "sk-or-v1-secret", model = "acme/fast-model", payload = Payload, question = "Why?")

        // then
        val request = requests.single()
        request.method shouldBe HttpMethod.Post
        request.url.toString() shouldBe "https://openrouter.ai/api/v1/chat/completions"
        request.headers[HttpHeaders.Authorization] shouldBe "Bearer sk-or-v1-secret"
        val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
        body["model"]?.jsonPrimitive?.content shouldBe "acme/fast-model"
        body["max_tokens"]?.jsonPrimitive?.int shouldBe 8_000
        val messages = body.getValue("messages").jsonArray.map { it.jsonObject }
        messages.map { it["role"]?.jsonPrimitive?.content } shouldBe listOf("system", "user")
        messages[0]["content"]?.jsonPrimitive?.content shouldBe SystemPrompt
        messages[1]["content"]?.jsonPrimitive?.content shouldBe "$Payload\n\nThe person asks: Why?"
        val format = body.getValue("response_format").jsonObject
        format["type"]?.jsonPrimitive?.content shouldBe "json_schema"
        format.getValue("json_schema").jsonObject["strict"]?.jsonPrimitive?.boolean shouldBe true
        format.getValue("json_schema").jsonObject["schema"] shouldBe AnswerSchema
        val provider = body.getValue("provider").jsonObject
        provider["zdr"]?.jsonPrimitive?.boolean shouldBe true
        provider["data_collection"]?.jsonPrimitive?.content shouldBe "deny"
        provider["require_parameters"]?.jsonPrimitive?.boolean shouldBe true
    }

    @Test
    fun `without kinds, the request is the one for facts alone, as before panels`() {
        chatRequest(model = "acme/fast-model", payload = Payload, question = "Why?") shouldBe ChatRequest(
            model = "acme/fast-model",
            messages = listOf(
                ChatMessage(role = "system", content = SystemPrompt),
                ChatMessage(role = "user", content = "$Payload\n\nThe person asks: Why?"),
            ),
            responseFormat = ResponseFormat(
                type = "json_schema",
                jsonSchema = JsonSchemaFormat(name = "nivy_insights", strict = true, schema = AnswerSchema),
            ),
            provider = ProviderPreferences(zdr = true, dataCollection = "deny", requireParameters = true),
            maxTokens = 8_000,
        )
    }

    @Test
    fun `with kinds offered, the request carries their rules and a panel's schema with those kinds only`() =
        runTest {
            // when
            source.ask(
                key = "sk",
                model = "acme/fast-model",
                payload = Payload,
                question = "Why?",
                kinds = linkedSetOf(PanelKind.Split, PanelKind.Finding, PanelKind.Progress),
            )

            // then
            val body = Json.parseToJsonElement(requests.single().body.toByteArray().decodeToString()).jsonObject
            val messages = body.getValue("messages").jsonArray.map { it.jsonObject["content"]?.jsonPrimitive?.content }
            val system = messages[0].orEmpty()
            system shouldStartWith "$SystemPrompt\n\nPanels\n"
            system.substringAfter("\nThe kinds:\n").lines().map { it.substringBefore(":") } shouldBe
                listOf("- finding", "- split", "- progress")
            messages[1] shouldBe "$Payload\n\nThe person asks: Why?"
            val schema = body.getValue("response_format").jsonObject.getValue("json_schema").jsonObject
            schema["name"]?.jsonPrimitive?.content shouldBe "nivy_insights"
            val answer = schema.getValue("schema").jsonObject
            answer.getValue("required").jsonArray.map { it.jsonPrimitive.content } shouldBe listOf("facts", "panels")
            val panel = answer.getValue("properties").jsonObject.getValue("panels").jsonObject
                .getValue("items").jsonObject.getValue("properties").jsonObject
            panel.getValue("kind").jsonObject.getValue("enum").jsonArray.map { it.jsonPrimitive.content } shouldBe
                listOf("finding", "split", "progress")
        }

    @Test
    fun `without a question, the model is asked for an overview`() = runTest {
        // when
        source.ask(key = "sk", model = "acme/fast-model", payload = Payload, question = " ")

        // then
        val body = Json.parseToJsonElement(requests.single().body.toByteArray().decodeToString()).jsonObject
        val user = body.getValue("messages").jsonArray[1].jsonObject["content"]?.jsonPrimitive?.content.orEmpty()
        user shouldStartWith Payload
        user shouldEndWith "give an overview of what stands out in these totals."
    }

    @Test
    fun `the answer is the model's message as it wrote it`() = runTest {
        source.ask("sk", "acme/fast-model", Payload, null) shouldBe
            OpenRouterAnswer.Answered("""{"facts":[{"text":"Spending was {spending.total}","notes":[]}]}""")
    }

    @Test
    fun `each refusal says why`() = runTest {
        mapOf(
            HttpStatusCode.Unauthorized to OpenRouterAnswer.KeyRefused,
            HttpStatusCode.PaymentRequired to OpenRouterAnswer.OutOfCredit,
            HttpStatusCode.TooManyRequests to OpenRouterAnswer.TooManyRequests,
            HttpStatusCode.RequestTimeout to OpenRouterAnswer.TimedOut,
            HttpStatusCode.BadGateway to OpenRouterAnswer.Failed,
            HttpStatusCode.BadRequest to OpenRouterAnswer.Failed,
        ).forEach { (status, expected) ->
            // given
            answer = { respondJson("""{"error":{"code":${status.value},"message":"No"}}""", status) }

            // then
            source.ask("sk", "acme/fast-model", Payload, null) shouldBe expected
        }
    }

    @Test
    fun `an error in a successful answer's body counts as the error`() = runTest {
        // given: a provider's failure, sent once OpenRouter had answered 200
        answer = { respondJson("""{"error":{"code":402,"message":"Insufficient credits"}}""") }

        // then
        source.ask("sk", "acme/fast-model", Payload, null) shouldBe OpenRouterAnswer.OutOfCredit
    }

    @Test
    fun `a choice that failed is a failure`() = runTest {
        // given
        answer = { respondJson("""{"choices":[{"error":{"code":502,"message":"Provider down"}}]}""") }

        // then
        source.ask("sk", "acme/fast-model", Payload, null) shouldBe OpenRouterAnswer.Failed
    }

    @Test
    fun `an answer with nothing in it can't be read`() = runTest {
        listOf(
            """{"choices":[]}""",
            """{"choices":[{"message":{"role":"assistant","content":null}}]}""",
            """{"choices":[{"message":{"role":"assistant","content":"  "}}]}""",
            "<html>Bad gateway</html>",
        ).forEach { body ->
            // given
            answer = { respondJson(body) }

            // then
            source.ask("sk", "acme/fast-model", Payload, null) shouldBe OpenRouterAnswer.Unreadable
        }
    }

    @Test
    fun `no connection means nothing was sent`() = runTest {
        listOf(UnknownHostException("openrouter.ai"), ConnectTimeoutException("Connect timed out")).forEach { e ->
            // given
            answer = { throw e }

            // then
            source.ask("sk", "acme/fast-model", Payload, null) shouldBe OpenRouterAnswer.Unreachable
        }
    }

    @Test
    fun `an answer that doesn't come in time is a timeout`() = runTest {
        listOf(SocketTimeoutException("Read timed out"), HttpRequestTimeoutException("url", 120_000L)).forEach { e ->
            // given
            answer = { throw e }

            // then
            source.ask("sk", "acme/fast-model", Payload, null) shouldBe OpenRouterAnswer.TimedOut
        }
    }

    @Test
    fun `nothing is logged, neither the key nor what's sent or answered`() {
        client.pluginOrNull(Logging).shouldBeNull()
    }

    private fun MockRequestHandleScope.respondJson(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private companion object {
        const val Payload = """{"version":1,"currency":"EUR"}"""

        // As OpenRouter answers, the model's JSON a string in the message.
        val Answered = Json.encodeToString(
            JsonObject.serializer(),
            Json.parseToJsonElement(
                """
                {"id":"gen-1","choices":[{"finish_reason":"stop","message":{"role":"assistant",
                "content":"{\"facts\":[{\"text\":\"Spending was {spending.total}\",\"notes\":[]}]}"}}]}
                """
            ).jsonObject,
        )
    }
}

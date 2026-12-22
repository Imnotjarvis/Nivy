package com.nivy.data.insights

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldStartWith
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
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
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.close
import io.ktor.utils.io.writeStringUtf8
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Against answers as OpenRouter streams them, served by Ktor's mock engine: nothing goes out. */
@OptIn(ExperimentalCoroutinesApi::class)
class OpenRouterDataSourceTest {
    private val requests = mutableListOf<HttpRequestData>()
    private var answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = {
        respondStream(chunk(Written) + Done)
    }
    private val client = openRouterClient(
        MockEngine { request ->
            requests += request
            answer(request)
        }
    )
    private val source = OpenRouterDataSource(client)

    @Test
    fun `the totals and the question go to the chosen model with the key, for an answer as it's written`() = runTest {
        // when
        asking(key = "sk-or-v1-secret", question = "Why?").last()

        // then
        val request = requests.single()
        request.method shouldBe HttpMethod.Post
        request.url.toString() shouldBe "https://openrouter.ai/api/v1/chat/completions"
        request.headers[HttpHeaders.Authorization] shouldBe "Bearer sk-or-v1-secret"
        val body = body()
        body["model"]?.jsonPrimitive?.content shouldBe "acme/fast-model"
        body["max_tokens"]?.jsonPrimitive?.int shouldBe 16_000
        body.getValue("reasoning").jsonObject["max_tokens"]?.jsonPrimitive?.int shouldBe 3_200
        body["stream"]?.jsonPrimitive?.boolean shouldBe true
        val messages = body.getValue("messages").jsonArray.map { it.jsonObject }
        messages.map { it["role"]?.jsonPrimitive?.content } shouldBe listOf("system", "user")
        messages[1]["content"]?.jsonPrimitive?.content shouldBe "$Payload\n\nThe person asks: Why?"
        val provider = body.getValue("provider").jsonObject
        provider["zdr"]?.jsonPrimitive?.boolean shouldBe true
        provider["data_collection"]?.jsonPrimitive?.content shouldBe "deny"
        provider["require_parameters"]?.jsonPrimitive?.boolean shouldBe true
    }

    @Test
    fun `the request holds the answer to its schema, with the rules and the names of the kinds offered only`() =
        runTest {
            // when
            asking(kinds = linkedSetOf(PanelKind.Split, PanelKind.Finding, PanelKind.Progress)).last()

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

    @Test
    fun `without a question, the model is asked for an overview`() = runTest {
        // when
        asking(question = " ").last()

        // then
        val user = body().getValue("messages").jsonArray[1].jsonObject["content"]?.jsonPrimitive?.content.orEmpty()
        user shouldStartWith Payload
        user shouldEndWith "give an overview of what stands out in these totals."
    }

    @Test
    fun `the answer comes as the model writes it, all of it so far each time, then that it's done`() = runTest {
        // given: the model thinks first, comments keep the connection open, and the usage comes last
        answer = {
            respondStream(
                ": OPENROUTER PROCESSING\n\n" +
                    data("""{"choices":[{"delta":{"role":"assistant","content":"","reasoning":"Spending is up"}}]}""") +
                    ": OPENROUTER PROCESSING\n\n" +
                    chunk("""{"answer":[{"text":"Spending """) +
                    chunk("""was {spending.total}"""") +
                    chunk(""","role":"answer"}],"panels":[]}""") +
                    data("""{"choices":[{"delta":{"content":""},"finish_reason":"stop"}]}""") +
                    data("""{"choices":[],"usage":{"completion_tokens":21}}""") +
                    Done,
            )
        }

        // then
        asking().toList() shouldBe listOf(
            OpenRouterAnswer("""{"answer":[{"text":"Spending """, ended = null),
            OpenRouterAnswer("""{"answer":[{"text":"Spending was {spending.total}"""", ended = null),
            OpenRouterAnswer(Written, ended = null),
            OpenRouterAnswer(Written, OpenRouterEnd.Done),
        )
    }

    @Test
    fun `what's written shows before the rest of it comes`() = runTest {
        // given: a stream that stays open
        val stream = ByteChannel(autoFlush = true)
        val answers = mutableListOf<OpenRouterAnswer>()
        val asking = launch { askingOver(stream).collect { answers += it } }

        // when
        stream.writeStringUtf8(chunk("Spending"))
        runCurrent()

        // then
        answers shouldBe listOf(OpenRouterAnswer("Spending", ended = null))
        // and
        stream.writeStringUtf8(chunk(" rose") + Done)
        runCurrent()
        answers.last() shouldBe OpenRouterAnswer("Spending rose", OpenRouterEnd.Done)
        asking.isCompleted shouldBe true
    }

    @Test
    fun `a model that takes no limit on its thinking is asked once more without one`() = runTest {
        listOf(HttpStatusCode.NotFound, HttpStatusCode.BadRequest).forEach { refusal ->
            // given
            requests.clear()
            answer = { request ->
                if ("reasoning" in bodyOf(request)) respondError(refusal) else respondStream(chunk(Written) + Done)
            }

            // then
            asking().last() shouldBe OpenRouterAnswer(Written, OpenRouterEnd.Done)
            val (first, second) = requests.map { bodyOf(it) }
            second shouldBe JsonObject(first - "reasoning")
        }
    }

    @Test
    fun `each refusal says why`() = runTest {
        mapOf(
            HttpStatusCode.Unauthorized to OpenRouterEnd.KeyRefused,
            HttpStatusCode.PaymentRequired to OpenRouterEnd.OutOfCredit,
            HttpStatusCode.TooManyRequests to OpenRouterEnd.TooManyRequests,
            HttpStatusCode.RequestTimeout to OpenRouterEnd.TimedOut,
            HttpStatusCode.BadGateway to OpenRouterEnd.Failed,
            HttpStatusCode.BadRequest to OpenRouterEnd.Failed,
            HttpStatusCode.NotFound to OpenRouterEnd.Failed,
        ).forEach { (status, ended) ->
            // given
            answer = {
                respond(
                    content = """{"error":{"code":${status.value},"message":"No"}}""",
                    status = status,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }

            // then
            asking().toList() shouldBe listOf(OpenRouterAnswer("", ended))
        }
    }

    @Test
    fun `an error in the stream ends the answer, with what came before it`() = runTest {
        // given: a provider's failure, sent once OpenRouter had answered 200
        val error = data(
            """{"id":"gen-1","error":{"code":429,"message":"Rate limited"},""" +
                """"choices":[{"delta":{"content":""},"finish_reason":"error"}]}"""
        )
        answer = { respondStream(chunk("Spending") + error + chunk(" rose") + Done) }

        // then
        asking().last() shouldBe OpenRouterAnswer("Spending", OpenRouterEnd.TooManyRequests)
        // and in a choice, before anything came
        answer = { respondStream(data("""{"choices":[{"error":{"code":502,"message":"Provider down"}}]}""") + Done) }
        asking().toList() shouldBe listOf(OpenRouterAnswer("", OpenRouterEnd.Failed))
    }

    @Test
    fun `a stream that closes without its last mark, or with nothing to read in it, is done all the same`() = runTest {
        mapOf(
            chunk("Spending") to "Spending",
            Done to "",
            "" to "",
            data("""{"choices":[]}""") + data("not JSON") + Done to "",
            "<html>Bad gateway</html>" to "",
        ).forEach { (stream, content) ->
            // given
            answer = { respondStream(stream) }

            // then
            asking().last() shouldBe OpenRouterAnswer(content, OpenRouterEnd.Done)
        }
    }

    @Test
    fun `no connection means nothing was sent`() = runTest {
        listOf(UnknownHostException("openrouter.ai"), ConnectTimeoutException("Connect timed out")).forEach { e ->
            // given
            answer = { throw e }

            // then
            asking().toList() shouldBe listOf(OpenRouterAnswer("", OpenRouterEnd.Unreachable))
        }
    }

    @Test
    fun `an answer that doesn't come in time is a timeout`() = runTest {
        listOf(SocketTimeoutException("Read timed out"), HttpRequestTimeoutException("url", 300_000L)).forEach { e ->
            // given
            answer = { throw e }

            // then
            asking().toList() shouldBe listOf(OpenRouterAnswer("", OpenRouterEnd.TimedOut))
        }
    }

    @Test
    fun `an answer that breaks off keeps what came of it, and says how it ended`() = runTest {
        mapOf(
            SocketTimeoutException("Read timed out") to OpenRouterEnd.TimedOut,
            IOException("Connection reset") to OpenRouterEnd.Failed,
        ).forEach { (e, ended) ->
            // given
            val stream = ByteChannel(autoFlush = true)
            val answers = mutableListOf<OpenRouterAnswer>()
            launch { askingOver(stream).collect { answers += it } }
            stream.writeStringUtf8(chunk("Spending"))
            runCurrent()

            // when
            stream.close(e)
            runCurrent()

            // then
            answers shouldBe listOf(OpenRouterAnswer("Spending", ended = null), OpenRouterAnswer("Spending", ended))
        }
    }

    @Test
    fun `an answer still being written after 5 minutes is a timeout, with what came of it`() = runTest {
        // given
        val stream = ByteChannel(autoFlush = true)
        val answers = mutableListOf<OpenRouterAnswer>()
        launch { askingOver(stream).collect { answers += it } }
        stream.writeStringUtf8(chunk("Spending"))

        // when
        advanceUntilIdle()

        // then
        answers.last() shouldBe OpenRouterAnswer("Spending", OpenRouterEnd.TimedOut)
        testScheduler.currentTime shouldBe 300_000L
    }

    @Test
    fun `nothing is logged, neither the key nor what's sent or answered`() {
        client.pluginOrNull(Logging).shouldBeNull()
    }

    private fun asking(
        key: String = "sk",
        question: String? = null,
        kinds: Set<PanelKind> = setOf(PanelKind.Finding),
        from: OpenRouterDataSource = source,
    ): Flow<OpenRouterAnswer> =
        from.ask(key = key, model = "acme/fast-model", payload = Payload, question = question, kinds = kinds)

    // Asks with a clock that's the test's, and gets [stream], which the test writes, for an answer.
    private fun TestScope.askingOver(stream: ByteReadChannel): Flow<OpenRouterAnswer> {
        val engine = MockEngine.create {
            dispatcher = StandardTestDispatcher(testScheduler)
            addHandler { respond(stream, HttpStatusCode.OK, EventStream) }
        }
        return asking(from = OpenRouterDataSource(openRouterClient(engine)))
    }

    // What was sent, the one time it was.
    private suspend fun body(): JsonObject = bodyOf(requests.single())

    private suspend fun bodyOf(request: HttpRequestData): JsonObject =
        Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject

    private fun MockRequestHandleScope.respondStream(events: String) = respond(events, HttpStatusCode.OK, EventStream)

    // An event of the stream with more of the answer, [content], and one with any [json].
    private fun chunk(content: String): String =
        data("""{"id":"gen-1","choices":[{"index":0,"delta":{"content":${JsonPrimitive(content)}}}]}""")

    private fun data(json: String): String = "data: $json\n\n"

    private companion object {
        const val Payload = """{"version":1,"currency":"EUR"}"""

        // An answer as a model writes it.
        const val Written = """{"answer":[{"text":"Spending was {spending.total}","role":"answer"}],"panels":[]}"""

        // The event that ends a stream.
        const val Done = "data: [DONE]\n\n"

        val EventStream = headersOf(HttpHeaders.ContentType, "text/event-stream")
    }
}

package com.nivy.data.insights

import io.kotest.assertions.withClue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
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

/** Against answers as OpenRouter gives them, served by Ktor's mock engine: nothing goes out. */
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
    fun `a chat goes to the chosen model with the key, for an answer as it's written`() = runTest {
        // given
        val chat = AskedChat(Payload, setOf(PanelKind.Finding), AskedQuestion("Why?"))

        // when
        asking(key = "sk-or-v1-secret", chat = chat).last()

        // then
        val request = requests.single()
        request.method shouldBe HttpMethod.Post
        request.url.toString() shouldBe "https://openrouter.ai/api/v1/chat/completions"
        request.headers[HttpHeaders.Authorization] shouldBe "Bearer sk-or-v1-secret"
        val body = body()
        body.keys shouldBe setOf("model", "messages", "provider", "max_tokens", "reasoning", "stream")
        body["model"]?.jsonPrimitive?.content shouldBe "acme/fast-model"
        body["max_tokens"]?.jsonPrimitive?.int shouldBe 16_000
        body.getValue("reasoning").jsonObject["max_tokens"]?.jsonPrimitive?.int shouldBe 3_200
        body["stream"]?.jsonPrimitive?.boolean shouldBe true
        body.getValue("messages").jsonArray.map { it.jsonObject }.map { message ->
            ChatMessage(message.text("role"), message.text("content"))
        } shouldBe messagesOf(chat)
        val provider = body.getValue("provider").jsonObject
        provider["zdr"]?.jsonPrimitive?.boolean shouldBe true
        provider["data_collection"]?.jsonPrimitive?.content shouldBe "deny"
        provider["require_parameters"]?.jsonPrimitive?.boolean shouldBe true
    }

    @Test
    fun `the answer comes as it's written, all of it so far each time, then that it's done and its cost`() = runTest {
        // given: the model thinks first, comments keep the connection open, and the usage comes last
        answer = {
            respondStream(
                ": OPENROUTER PROCESSING\n\n" +
                    data("""{"choices":[{"delta":{"role":"assistant","content":"","reasoning":"Spending is up"}}]}""") +
                    ": OPENROUTER PROCESSING\n\n" +
                    chunk("""{"version":"v0.9",""") +
                    chunk(""""createSurface":{"surfaceId":"a1",""") +
                    chunk(""""catalogId":"nivy/insights/1"}}""") +
                    data("""{"choices":[{"delta":{"content":""},"finish_reason":"stop"}]}""") +
                    data("""{"choices":[],"usage":{"completion_tokens":21,"cost":0.001592325}}""") +
                    Done,
            )
        }

        // then
        asking().toList() shouldBe listOf(
            OpenRouterAnswer("""{"version":"v0.9",""", ended = null),
            OpenRouterAnswer("""{"version":"v0.9","createSurface":{"surfaceId":"a1",""", ended = null),
            OpenRouterAnswer(Written, ended = null),
            OpenRouterAnswer(Written, OpenRouterEnd.Done, cost = 0.001592325),
        )
    }

    @Test
    fun `what an answer cost is told however its chunk comes, and not when none does`() = runTest {
        mapOf(
            """{"usage":{"cost":0.0028}}""" to 0.0028,
            """{"choices":null,"usage":{"cost":0.0028}}""" to 0.0028,
            """{"choices":[{"delta":{"content":""},"finish_reason":"stop"}],"usage":{"cost":0}}""" to 0.0,
            """{"choices":[],"usage":{"completion_tokens":21}}""" to null,
            """{"choices":[],"usage":{"cost":null}}""" to null,
            """{"choices":[],"usage":{"cost":"free"}}""" to null,
            """{"choices":[],"usage":{"cost":-1}}""" to null,
            """{"choices":[],"usage":null}""" to null,
        ).forEach { (last, cost) ->
            // given
            answer = { respondStream(chunk(Written) + data(last) + Done) }

            // then
            withClue(last) {
                asking().toList() shouldBe
                    listOf(OpenRouterAnswer(Written, ended = null), OpenRouterAnswer(Written, OpenRouterEnd.Done, cost))
            }
        }
    }

    @Test
    fun `an answer that ran out of room says so, with all that came and its cost`() = runTest {
        // given
        val outOfRoom = data("""{"choices":[{"delta":{"content":" was"},"finish_reason":"length"}]}""")
        val cost = data("""{"choices":[],"usage":{"cost":0.02}}""")
        answer = { respondStream(chunk("Spending") + outOfRoom + cost + Done) }

        // then
        asking().toList() shouldBe listOf(
            OpenRouterAnswer("Spending", ended = null),
            OpenRouterAnswer("Spending was", ended = null),
            OpenRouterAnswer("Spending was", OpenRouterEnd.OutOfRoom, cost = 0.02),
        )
        // and when the thinking took all of it, or the stream closes there
        answer = { respondStream(data("""{"choices":[{"delta":{"content":""},"finish_reason":"length"}]}""")) }
        asking().toList() shouldBe listOf(OpenRouterAnswer("", OpenRouterEnd.OutOfRoom))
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
                if ("reasoning" in bodyOf(request)) {
                    respondError(refusal)
                } else {
                    respondStream(chunk(Written) + Charged + Done)
                }
            }

            // then
            asking().toList() shouldBe listOf(
                OpenRouterAnswer(Written, ended = null),
                OpenRouterAnswer(Written, OpenRouterEnd.Done, cost = 0.0028),
            )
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
    fun `an answer is done once the model says why it stopped, or the stream that it's over`() = runTest {
        mapOf(
            chunk("Spending") + data("""{"choices":[{"delta":{},"finish_reason":"stop"}]}""") to "Spending",
            chunk("Spending") + Done to "Spending",
            // with nothing to read in it too
            Done to "",
            data("""{"choices":[]}""") + data("not JSON") + Done to "",
        ).forEach { (stream, content) ->
            // given
            answer = { respondStream(stream) }

            // then
            asking().last() shouldBe OpenRouterAnswer(content, OpenRouterEnd.Done)
        }
    }

    @Test
    fun `a stream that just closes failed, with what came before`() = runTest {
        mapOf(
            chunk("Spending") + Charged to OpenRouterAnswer("Spending", OpenRouterEnd.Failed, cost = 0.0028),
            chunk("Spending") to OpenRouterAnswer("Spending", OpenRouterEnd.Failed),
            "" to OpenRouterAnswer("", OpenRouterEnd.Failed),
            "<html>Bad gateway</html>" to OpenRouterAnswer("", OpenRouterEnd.Failed),
        ).forEach { (stream, ended) ->
            // given
            answer = { respondStream(stream) }

            // then
            asking().last() shouldBe ended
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
    fun `an answer that breaks off once its cost has come still tells it`() = runTest {
        // given
        val stream = ByteChannel(autoFlush = true)
        val answers = mutableListOf<OpenRouterAnswer>()
        launch { askingOver(stream).collect { answers += it } }
        stream.writeStringUtf8(chunk("Spending") + Charged)
        runCurrent()

        // when
        stream.close(IOException("Connection reset"))
        runCurrent()

        // then
        answers.last() shouldBe OpenRouterAnswer("Spending", OpenRouterEnd.Failed, cost = 0.0028)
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
    fun `a key with a character no key has is refused before anything is sent`() = runTest {
        listOf("sk-or-v1\n-secret", "sk-or-v1-\u00E9", "sk\u200B").forEach { key ->
            asking(key = key).toList() shouldBe listOf(OpenRouterAnswer("", OpenRouterEnd.KeyRefused))
            source.spentThisMonth(key) shouldBe null
        }
        requests shouldBe emptyList()
    }

    @Test
    fun `what the key was charged this month is asked with it alone`() = runTest {
        // given
        answer = { respond("""{"data":{"label":"sk-or-v1-sec","usage":3.1,"usage_daily":0,"usage_monthly":0.1234}}""") }

        // when
        val spent = source.spentThisMonth("sk-or-v1-secret")

        // then
        spent shouldBe 0.1234
        val request = requests.single()
        request.method shouldBe HttpMethod.Get
        request.url.toString() shouldBe "https://openrouter.ai/api/v1/key"
        request.headers[HttpHeaders.Authorization] shouldBe "Bearer sk-or-v1-secret"
        request.body.toByteArray().size shouldBe 0
    }

    @Test
    fun `nothing charged this month is a figure too, not a missing one`() = runTest {
        // given
        answer = { respond("""{"data":{"usage_monthly":0}}""") }

        // then
        source.spentThisMonth("sk") shouldBe 0.0
    }

    @Test
    fun `without an answer about the key there's no figure for the month`() = runTest {
        listOf<suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData>(
            { throw UnknownHostException("openrouter.ai") },
            { throw SocketTimeoutException("Read timed out") },
            { throw IOException("Connection reset") },
            { respondError(HttpStatusCode.Unauthorized, """{"error":{"code":401,"message":"No"}}""") },
            { respondError(HttpStatusCode.BadGateway) },
            { respond("""{"data":{"usage":3.1}}""") },
            { respond("""{"data":{"usage_monthly":"some"}}""") },
            { respond("""{"data":null}""") },
            { respond("<html>Sign in to this network</html>") },
            { respond("") },
        ).forEach { reply ->
            // given
            answer = reply

            // then
            source.spentThisMonth("sk") shouldBe null
        }
    }

    @Test
    fun `nothing is logged, neither the key nor what's sent or answered`() {
        client.pluginOrNull(Logging).shouldBeNull()
    }

    private fun asking(
        key: String = "sk",
        chat: AskedChat = AskedChat(Payload, setOf(PanelKind.Finding), AskedQuestion(question = null)),
        from: OpenRouterDataSource = source,
    ): Flow<OpenRouterAnswer> = from.ask(key = key, model = "acme/fast-model", chat = chat)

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

    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content

    private fun MockRequestHandleScope.respondStream(events: String) = respond(events, HttpStatusCode.OK, EventStream)

    // An event of the stream with more of the answer, [content], and one with any [json].
    private fun chunk(content: String): String =
        data("""{"id":"gen-1","choices":[{"index":0,"delta":{"content":${JsonPrimitive(content)}}}]}""")

    private fun data(json: String): String = "data: $json\n\n"

    private companion object {
        const val Payload = """{"version":1,"currency":"EUR"}"""

        // A line of an answer, as a model writes it.
        const val Written =
            """{"version":"v0.9","createSurface":{"surfaceId":"a1","catalogId":"nivy/insights/1"}}"""

        // The event that says what the answer cost, and the one that ends a stream.
        const val Charged = "data: {\"choices\":[],\"usage\":{\"cost\":0.0028}}\n\n"
        const val Done = "data: [DONE]\n\n"

        val EventStream = headersOf(HttpHeaders.ContentType, "text/event-stream")
    }
}

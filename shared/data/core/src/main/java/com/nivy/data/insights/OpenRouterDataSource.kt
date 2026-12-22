package com.nivy.data.insights

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readLine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Asks a model on OpenRouter about the totals Insights sends, with the person's own key.
 *
 * It has an HTTP client of its own, not the app's: that one logs whole requests and answers in
 * debug builds, headers too. This one logs nothing, neither the key nor the totals, the question
 * or the answer.
 */
@Singleton
class OpenRouterDataSource internal constructor(private val client: HttpClient) {
    @Inject
    constructor() : this(openRouterClient(OkHttp.create()))

    /**
     * Sends the [payload], the person's totals in JSON, and their [question], or none for an
     * overview, to [model] with [key], offering the panel [kinds], and gives the answer as the model
     * writes it: all of it so far each time more comes, and how it [ended][OpenRouterAnswer.ended]
     * with the last. It asks each time it's collected.
     */
    fun ask(
        key: String,
        model: String,
        payload: String,
        question: String?,
        kinds: Set<PanelKind>,
    ): Flow<OpenRouterAnswer> = flow {
        var content = ""
        emitAll(
            answerTo(chatRequest(model, payload, question, kinds), key)
                .onEach { content = it.content }
                .catch { e -> emit(OpenRouterAnswer(content, ended = endOf(e) ?: throw e)) },
        )
    }

    // The answer to [request]. Not every model takes a limit on its thinking, and OpenRouter refuses a
    // request with one before the model sees it: it's sent once more without.
    private fun answerTo(request: ChatRequest, key: String): Flow<OpenRouterAnswer> = flow {
        val body = Format.encodeToString(ChatRequest.serializer(), request)
        val withoutLimit = client.preparePost(CompletionsUrl) {
            header(HttpHeaders.Authorization, "Bearer $key")
            setBody(TextContent(body, ContentType.Application.Json))
        }.execute { response ->
            val refused = request.reasoning != null && response.status in RefusedAsAsked
            when {
                response.status.isSuccess() -> emitWritten(response.bodyAsChannel())
                !refused -> emit(OpenRouterAnswer(content = "", ended = endOf(response.status.value)))
            }
            refused
        }
        if (withoutLimit) emitAll(answerTo(request.copy(reasoning = null), key))
    }
}

/**
 * An answer as it comes from OpenRouter: its [content], all the model has written so far, as it wrote
 * it, and how it [ended], null while there may be more. One that ended badly partway keeps what came.
 */
data class OpenRouterAnswer(val content: String, val ended: OpenRouterEnd?)

/** How an answer from OpenRouter ended. */
enum class OpenRouterEnd {
    /** The model wrote all it would. */
    Done,

    /** OpenRouter couldn't be reached: nothing was sent. */
    Unreachable,

    /** No answer, or no more of it, came in time. */
    TimedOut,

    /** OpenRouter refused the key (401). */
    KeyRefused,

    /** The key is out of credit, or past its limit (402). */
    OutOfCredit,

    /** Too many requests at once (429). */
    TooManyRequests,

    /** OpenRouter, or the model's provider, failed otherwise. */
    Failed,
}

/**
 * The client OpenRouter is asked through, over [engine]: no logging at all, and long enough for a
 * model to think and write. OpenRouter sends a comment now and then while the model thinks, so a
 * socket that stays quiet for long is a sign of trouble.
 */
internal fun openRouterClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) {
    install(HttpTimeout) {
        connectTimeoutMillis = ConnectTimeoutMs
        requestTimeoutMillis = RequestTimeoutMs
        socketTimeoutMillis = SocketTimeoutMs
    }
}

/**
 * The request that asks [model] about the [payload] and the [question], offering the panel [kinds]:
 * the system prompt and the answer's schema with the rules and fields of those kinds, the answer sent
 * as it's written.
 */
internal fun chatRequest(
    model: String,
    payload: String,
    question: String?,
    kinds: Set<PanelKind>,
) = ChatRequest(
    model = model,
    messages = listOf(
        ChatMessage(role = "system", content = systemPrompt(kinds)),
        ChatMessage(role = "user", content = userMessage(payload, question)),
    ),
    responseFormat = ResponseFormat(
        type = "json_schema",
        jsonSchema = JsonSchemaFormat(name = AnswerSchemaName, strict = true, schema = answerSchema(kinds)),
    ),
    // Only providers that keep no data and don't train on it, and that can hold to the schema.
    provider = ProviderPreferences(zdr = true, dataCollection = "deny", requireParameters = true),
    maxTokens = MaxTokens,
    reasoning = Reasoning(maxTokens = MaxThinkingTokens),
    stream = true,
)

// Emits the answer in [stream], server-sent events, each time a chunk brings more of it, then how it
// ended: with an error in a chunk, as a provider's failure comes once OpenRouter has answered 200, or
// with the stream.
private suspend fun FlowCollector<OpenRouterAnswer>.emitWritten(stream: ByteReadChannel) {
    val written = StringBuilder()
    var ended: OpenRouterEnd? = null
    while (ended == null) {
        val chunk = stream.nextData()?.let(::chunkIn)
        val choice = chunk?.choices?.firstOrNull()
        val error = chunk?.error ?: choice?.error
        val more = choice?.delta?.content.orEmpty()
        ended = when {
            chunk == null -> OpenRouterEnd.Done
            error != null -> endOf((error.code as? JsonPrimitive)?.intOrNull)
            else -> null
        }
        written.append(more)
        if (ended != null || more.isNotEmpty()) emit(OpenRouterAnswer(written.toString(), ended))
    }
}

// The data of the stream's next event; null once it's done. Whatever isn't data is passed over: the
// comments that keep the connection open (": OPENROUTER PROCESSING") and the blank lines between events.
private suspend fun ByteReadChannel.nextData(): String? {
    var line = readLine()
    while (line != null && !line.startsWith(DataPrefix)) line = readLine()
    return line?.removePrefix(DataPrefix)?.trim()?.takeIf { it != DoneMark }
}

// The chunk in an event's [data]; one that isn't JSON, or not a chunk's, has nothing in it.
private fun chunkIn(data: String): ChatChunk = try {
    Format.decodeFromString(ChatChunk.serializer(), data)
} catch (_: IllegalArgumentException) {
    // kotlinx.serialization's exceptions are among these.
    ChatChunk()
}

// How an error of OpenRouter's, by its [code], an HTTP status, ends an answer.
private fun endOf(code: Int?): OpenRouterEnd = when (code) {
    HttpStatusCode.Unauthorized.value -> OpenRouterEnd.KeyRefused
    HttpStatusCode.PaymentRequired.value -> OpenRouterEnd.OutOfCredit
    HttpStatusCode.TooManyRequests.value -> OpenRouterEnd.TooManyRequests
    HttpStatusCode.RequestTimeout.value -> OpenRouterEnd.TimedOut
    else -> OpenRouterEnd.Failed
}

// How [e] ends an answer, by it or what's behind it, as one that comes while the answer is read is
// wrapped: a connection that never opened sent nothing; one that opened and then went quiet is a
// timeout. Null when it isn't the connection's.
private fun endOf(e: Throwable): OpenRouterEnd? {
    val causes = generateSequence(e) { it.cause }.take(MaxCauses).toList()
    return when {
        causes.any { it is UnknownHostException || it is ConnectException || it is NoRouteToHostException } ->
            OpenRouterEnd.Unreachable
        causes.any { it is SocketTimeoutException || it is HttpRequestTimeoutException } -> OpenRouterEnd.TimedOut
        causes.any { it is IOException } -> OpenRouterEnd.Failed
        else -> null
    }
}

private val Format = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

private const val CompletionsUrl = "https://openrouter.ai/api/v1/chat/completions"
private const val ConnectTimeoutMs = 15_000L
private const val SocketTimeoutMs = 60_000L
private const val RequestTimeoutMs = 300_000L

// Room for the answer and for what the model thinks before it writes, which counts too, and how much of
// it may go on thinking. A model left to itself can think for minutes, and through all of its room, with
// nothing written. A fifth is OpenRouter's low effort, for the models that take an effort, not a number;
// a model that takes neither thinks as long as it finds it needs to.
private const val MaxTokens = 16_000
private const val MaxThinkingTokens = MaxTokens / 5

// How OpenRouter refuses a request it can't send on as it is: a setting it doesn't take, or no provider
// that takes them all.
private val RefusedAsAsked = setOf(HttpStatusCode.BadRequest, HttpStatusCode.NotFound)

// What a line of the stream with data starts with, and the data that says it's done.
private const val DataPrefix = "data:"
private const val DoneMark = "[DONE]"

// How far back what's behind an exception is looked for: enough, and never round a loop.
private const val MaxCauses = 10

@Serializable
internal data class ChatRequest(
    val model: String,
    val messages: List<ChatMessage>,
    @SerialName("response_format") val responseFormat: ResponseFormat,
    val provider: ProviderPreferences,
    @SerialName("max_tokens") val maxTokens: Int,
    val reasoning: Reasoning?,
    val stream: Boolean,
)

@Serializable
internal data class ChatMessage(val role: String, val content: String)

@Serializable
internal data class ResponseFormat(
    val type: String,
    @SerialName("json_schema") val jsonSchema: JsonSchemaFormat,
)

@Serializable
internal data class JsonSchemaFormat(val name: String, val strict: Boolean, val schema: JsonObject)

// How much of the request's tokens the model may spend thinking.
@Serializable
internal data class Reasoning(@SerialName("max_tokens") val maxTokens: Int)

@Serializable
internal data class ProviderPreferences(
    val zdr: Boolean,
    @SerialName("data_collection") val dataCollection: String,
    @SerialName("require_parameters") val requireParameters: Boolean,
)

// A piece of the answer, as OpenRouter streams it.
@Serializable
private data class ChatChunk(
    val choices: List<Choice> = emptyList(),
    val error: ApiError? = null,
)

@Serializable
private data class Choice(val delta: Delta? = null, val error: ApiError? = null)

@Serializable
private data class Delta(val content: String? = null)

// OpenRouter's error: its code is an HTTP status, as a number.
@Serializable
private data class ApiError(val code: JsonElement? = null)

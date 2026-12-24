package com.nivy.data.insights

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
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
import kotlinx.coroutines.flow.single
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Asks a model on OpenRouter about the totals Insights sends, with the person's own key, and OpenRouter
 * what that key was charged.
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
     * Sends a question of a [chat], with the totals and what was asked before it, to [model] with [key],
     * and gives the answer as the model writes it: all of it so far each time more comes, and with the
     * last how it [ended][OpenRouterAnswer.ended] and what it [cost][OpenRouterAnswer.cost]. It asks each
     * time it's collected.
     */
    fun ask(key: String, model: String, chat: AskedChat): Flow<OpenRouterAnswer> =
        written(chatRequest(model, messagesOf(chat)), key)

    /**
     * As [ask] for a chat, but for one [question] on its own, or none for an overview, over the [payload],
     * the totals in JSON, offering the panel [kinds]; the answer is JSON (JsonAnswer.kt).
     */
    fun ask(
        key: String,
        model: String,
        payload: String,
        question: String?,
        kinds: Set<PanelKind>,
    ): Flow<OpenRouterAnswer> = written(jsonAnswerRequest(model, payload, question, kinds), key)

    /**
     * What [key] was charged this month in US dollars, for all it was used for, as OpenRouter counts it;
     * null when OpenRouter can't be reached, refuses the key, or doesn't say.
     */
    suspend fun spentThisMonth(key: String): Double? {
        if (!key.canBeSent()) return null
        return flow {
            val response = client.get(KeyUrl) { header(HttpHeaders.Authorization, "Bearer $key") }
            emit(if (response.status.isSuccess()) spentIn(response.bodyAsText()) else null)
        }.catch { e -> if (endOf(e) != null) emit(null) else throw e }.single()
    }

    // The answer to [request] as it's written, and how it ended, whatever ended it.
    private fun written(request: ChatRequest, key: String): Flow<OpenRouterAnswer> = flow {
        val written = Written()
        if (key.canBeSent()) {
            emitAll(answerTo(request, key, written).catch { e -> emit(written.ended(endOf(e) ?: throw e)) })
        } else {
            emit(written.ended(OpenRouterEnd.KeyRefused))
        }
    }

    // The answer to [request], kept in [written]. Not every model takes a limit on its thinking, and
    // OpenRouter refuses a request with one before the model sees it: it's sent once more without.
    private fun answerTo(request: ChatRequest, key: String, written: Written): Flow<OpenRouterAnswer> = flow {
        val body = Format.encodeToString(ChatRequest.serializer(), request)
        val withoutLimit = client.preparePost(CompletionsUrl) {
            header(HttpHeaders.Authorization, "Bearer $key")
            setBody(TextContent(body, ContentType.Application.Json))
        }.execute { response ->
            val refused = request.reasoning != null && response.status in RefusedAsAsked
            when {
                response.status.isSuccess() -> emitWritten(response.bodyAsChannel(), written)
                !refused -> emit(written.ended(endOf(response.status.value)))
            }
            refused
        }
        if (withoutLimit) emitAll(answerTo(request.copy(reasoning = null), key, written))
    }
}

/**
 * An answer as it comes from OpenRouter: its [content], all the model has written so far, as it wrote
 * it, and how it [ended], null while there may be more. One that ended badly partway keeps what came.
 * [cost] is what it was charged in US dollars, known only once it's ended, and null where OpenRouter
 * didn't say, as when it broke off.
 */
data class OpenRouterAnswer(val content: String, val ended: OpenRouterEnd?, val cost: Double? = null)

/** How an answer from OpenRouter ended. */
enum class OpenRouterEnd {
    /** The model wrote all it would. */
    Done,

    /** The model had more to write, but no room left for it (`max_tokens`). */
    OutOfRoom,

    /** OpenRouter couldn't be reached: nothing was sent. */
    Unreachable,

    /** No answer, or no more of it, came in time. */
    TimedOut,

    /** OpenRouter refused the key (401), or it has a character no key has, and nothing was sent. */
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

/** The request that sends [model] these [messages], its answer sent as it's written. */
internal fun chatRequest(model: String, messages: List<ChatMessage>) = ChatRequest(
    model = model,
    messages = messages,
    // Only providers that keep no data and don't train on it, and that take all that's asked.
    provider = ProviderPreferences(zdr = true, dataCollection = "deny", requireParameters = true),
    maxTokens = MaxTokens,
    reasoning = Reasoning(maxTokens = MaxThinkingTokens),
    stream = true,
)

// What has come of an answer so far: what the model wrote, what it was charged, and whether it ran out of room.
private class Written {
    val content = StringBuilder()
    var cost: Double? = null
    var outOfRoom = false

    fun ended(end: OpenRouterEnd) = OpenRouterAnswer(content.toString(), end, cost)
}

// Emits the answer in [stream], server-sent events, each time a chunk brings more of it, then how it
// ended: with an error in a chunk, as a provider's failure comes once OpenRouter has answered 200, or
// with the stream. That it ran out of room, and then what it was charged, come after its last words.
private suspend fun FlowCollector<OpenRouterAnswer>.emitWritten(stream: ByteReadChannel, written: Written) {
    var ended: OpenRouterEnd? = null
    while (ended == null) {
        val chunk = stream.nextData()?.let(::chunkIn)
        val choice = chunk?.choices?.firstOrNull()
        val error = chunk?.error ?: choice?.error
        val more = choice?.delta?.content.orEmpty()
        written.content.append(more)
        if (choice?.finishReason == OutOfTokens) written.outOfRoom = true
        chunk?.usage?.cost.dollars()?.let { written.cost = it }
        ended = when {
            error != null -> endOf((error.code as? JsonPrimitive)?.intOrNull)
            chunk != null -> null
            written.outOfRoom -> OpenRouterEnd.OutOfRoom
            else -> OpenRouterEnd.Done
        }
        if (ended != null) {
            emit(written.ended(ended))
        } else if (more.isNotEmpty()) {
            emit(OpenRouterAnswer(written.content.toString(), ended = null))
        }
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

// What a key was charged this month, in OpenRouter's [answer] about it; null when it doesn't say.
private fun spentIn(answer: String): Double? = try {
    Format.decodeFromString(KeyAnswer.serializer(), answer).data?.usageMonthly.dollars()
} catch (_: IllegalArgumentException) {
    // As above.
    null
}

// This as a sum of US dollars; null when it's no number, or none that can be a charge.
private fun JsonElement?.dollars(): Double? =
    (this as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() && it >= 0 }

// Whether this key can go in a request's header, which takes only plain letters, digits and signs. One pasted
// with anything else in it is no key of OpenRouter's, and would end the app rather than the request.
private fun String.canBeSent(): Boolean = all { it in ' '..'~' }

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
private const val KeyUrl = "https://openrouter.ai/api/v1/key"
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

// Why a model stopped that ran out of tokens.
private const val OutOfTokens = "length"

// How far back what's behind an exception is looked for: enough, and never round a loop.
private const val MaxCauses = 10

@Serializable
internal data class ChatRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val provider: ProviderPreferences,
    @SerialName("max_tokens") val maxTokens: Int,
    val reasoning: Reasoning?,
    val stream: Boolean,
    // Only of a question on its own (JsonAnswer.kt).
    @SerialName("response_format") val responseFormat: ResponseFormat? = null,
)

@Serializable
internal data class ChatMessage(val role: String, val content: String)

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
    val choices: List<Choice>? = null,
    val error: ApiError? = null,
    val usage: Usage? = null,
)

@Serializable
private data class Choice(
    val delta: Delta? = null,
    val error: ApiError? = null,
    @SerialName("finish_reason") val finishReason: String? = null,
)

@Serializable
private data class Delta(val content: String? = null)

// What the answer took: its cost is what the key was charged for it, in US dollars.
@Serializable
private data class Usage(val cost: JsonElement? = null)

// OpenRouter's error: its code is an HTTP status, as a number.
@Serializable
private data class ApiError(val code: JsonElement? = null)

// What OpenRouter says of a key.
@Serializable
private data class KeyAnswer(val data: KeyData? = null)

@Serializable
private data class KeyData(@SerialName("usage_monthly") val usageMonthly: JsonElement? = null)

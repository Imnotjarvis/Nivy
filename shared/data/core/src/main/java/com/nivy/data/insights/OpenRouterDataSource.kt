package com.nivy.data.insights

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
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
     * overview, to [model] with [key], offering the panel [kinds], none for facts alone, and reads
     * the answer: the model's JSON as it wrote it.
     */
    suspend fun ask(
        key: String,
        model: String,
        payload: String,
        question: String?,
        kinds: Set<PanelKind> = emptySet(),
    ): OpenRouterAnswer {
        val request = Format.encodeToString(ChatRequest.serializer(), chatRequest(model, payload, question, kinds))
        return try {
            val response = client.post(CompletionsUrl) {
                header(HttpHeaders.Authorization, "Bearer $key")
                setBody(TextContent(request, ContentType.Application.Json))
            }
            read(response.status, response.bodyAsText())
        } catch (e: IOException) {
            failed(e)
        }
    }
}

/** What OpenRouter answered, or why there's no answer. */
sealed interface OpenRouterAnswer {
    /** The model's answer, [content] as it wrote it. */
    data class Answered(val content: String) : OpenRouterAnswer

    /** OpenRouter couldn't be reached: nothing was sent. */
    data object Unreachable : OpenRouterAnswer

    /** No answer came in time. */
    data object TimedOut : OpenRouterAnswer

    /** OpenRouter refused the key (401). */
    data object KeyRefused : OpenRouterAnswer

    /** The key is out of credit, or past its limit (402). */
    data object OutOfCredit : OpenRouterAnswer

    /** Too many requests at once (429). */
    data object TooManyRequests : OpenRouterAnswer

    /** OpenRouter, or the model's provider, failed otherwise. */
    data object Failed : OpenRouterAnswer

    /** An answer came, but without anything in it to read. */
    data object Unreadable : OpenRouterAnswer
}

/**
 * The client OpenRouter is asked through, over [engine]: no logging at all, and long enough for a
 * model to think. A model writes its whole answer before sending any of it, so a socket that's
 * quiet for a while isn't a sign of trouble: only the request's own limit ends it.
 */
internal fun openRouterClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) {
    install(HttpTimeout) {
        connectTimeoutMillis = ConnectTimeoutMs
        requestTimeoutMillis = RequestTimeoutMs
        socketTimeoutMillis = RequestTimeoutMs
    }
}

/**
 * The request that asks [model] about the [payload] and the [question], offering the panel [kinds]:
 * the system prompt and the answer's schema with the rules and fields of those kinds. Without kinds
 * it's the request for facts alone, as before panels.
 */
internal fun chatRequest(
    model: String,
    payload: String,
    question: String?,
    kinds: Set<PanelKind> = emptySet(),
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
)

// The answer in [body], as OpenRouter sent it with [status]: an error can come as a status, or in
// a successful answer's body, as a provider's does.
private fun read(status: HttpStatusCode, body: String): OpenRouterAnswer {
    if (!status.isSuccess()) return failed(status.value)
    val response = try {
        Format.decodeFromString(ChatResponse.serializer(), body)
    } catch (_: IllegalArgumentException) {
        // Not JSON, or not an answer's: kotlinx.serialization's exceptions are among these.
        null
    }
    val error = response?.error ?: response?.choices?.firstOrNull()?.error
    val content = response?.choices?.firstOrNull()?.message?.content
    return when {
        error != null -> failed((error.code as? JsonPrimitive)?.intOrNull)
        content.isNullOrBlank() -> OpenRouterAnswer.Unreadable
        else -> OpenRouterAnswer.Answered(content)
    }
}

private fun failed(code: Int?): OpenRouterAnswer = when (code) {
    HttpStatusCode.Unauthorized.value -> OpenRouterAnswer.KeyRefused
    HttpStatusCode.PaymentRequired.value -> OpenRouterAnswer.OutOfCredit
    HttpStatusCode.TooManyRequests.value -> OpenRouterAnswer.TooManyRequests
    HttpStatusCode.RequestTimeout.value -> OpenRouterAnswer.TimedOut
    else -> OpenRouterAnswer.Failed
}

// A connection that never opened sent nothing; one that opened and then went quiet is a timeout.
private fun failed(e: IOException): OpenRouterAnswer = when (e) {
    is UnknownHostException, is ConnectException, is NoRouteToHostException -> OpenRouterAnswer.Unreachable
    is SocketTimeoutException, is HttpRequestTimeoutException -> OpenRouterAnswer.TimedOut
    else -> OpenRouterAnswer.Failed
}

private val Format = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

private const val CompletionsUrl = "https://openrouter.ai/api/v1/chat/completions"
private const val ConnectTimeoutMs = 15_000L
private const val RequestTimeoutMs = 120_000L
private const val MaxTokens = 8_000

@Serializable
internal data class ChatRequest(
    val model: String,
    val messages: List<ChatMessage>,
    @SerialName("response_format") val responseFormat: ResponseFormat,
    val provider: ProviderPreferences,
    @SerialName("max_tokens") val maxTokens: Int,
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

@Serializable
internal data class ProviderPreferences(
    val zdr: Boolean,
    @SerialName("data_collection") val dataCollection: String,
    @SerialName("require_parameters") val requireParameters: Boolean,
)

@Serializable
private data class ChatResponse(
    val choices: List<Choice> = emptyList(),
    val error: ApiError? = null,
)

@Serializable
private data class Choice(val message: ResponseMessage? = null, val error: ApiError? = null)

@Serializable
private data class ResponseMessage(val content: String? = null)

// OpenRouter's error: its code is an HTTP status, as a number.
@Serializable
private data class ApiError(val code: JsonElement? = null)

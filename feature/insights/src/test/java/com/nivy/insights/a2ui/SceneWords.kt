package com.nivy.insights.a2ui

import androidx.a2ui.engine.model.A2uiCoreSurfaceModel
import androidx.a2ui.model.protocol.A2uiDataPath
import androidx.compose.runtime.staticCompositionLocalOf
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedValue
import com.nivy.domain.usecase.insights.FigureValue
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.insights.answer.Piece
import com.nivy.insights.answer.PlaceholderWriter
import com.nivy.insights.answer.line
import com.nivy.insights.answer.pieces
import kotlin.math.abs

/**
 * What writes the numbers of a scene: the phone's own [PlaceholderWriter], over the totals sent and the
 * [questions] asked so far, with one thing more it knows, what the scene's sliders are set to. The model
 * binds a slider to `/set/shopping`, and any text or value then reads it as `{set.shopping}`. The
 * [surface]'s data is Compose state, so what reads a slider is drawn again as it moves, and nothing is
 * asked of the model. A slider of another panel under the same question, one an earlier answer had and this one
 * changed, is read from [beside].
 */
internal class SceneWords(
    val payload: InsightsPayload,
    val questions: List<String>,
    private val surface: A2uiCoreSurfaceModel,
    private val beside: List<A2uiCoreSurfaceModel> = emptyList(),
) {
    private val writer = PlaceholderWriter(payload, questions.joinToString("\n"), ::setTo)

    val currency: String get() = payload.currency

    /** [text] as the page shows it, by the rules every line of an answer is held to; null when it's left out. */
    fun words(text: String?): String? = text?.takeIf { it.isNotBlank() }?.let { line(it, writer, advice = true) }

    /** The value [text] stands for, one placeholder and nothing else; null when the phone can't work it out. */
    fun value(text: String?): SavedValue? =
        (text?.let(::pieces)?.singleOrNull() as? Piece.Placeholder)?.let { writer.valueOf(it.inside) }

    /** The amount [text] stands for; null for a share, a count and what can't be worked out. */
    fun amount(text: String?): Double? = value(text)?.takeIf { it.measure == SavedMeasure.Amount }?.value

    // "set.shopping" is what's at /set/shopping, an amount; "share.aside" at /share/aside, a share. An id that also
    // names the list it's from, as "figures.buckets.finished", is that figure's: models write it so now and then.
    private fun setTo(id: String): FigureValue? {
        if (id.startsWith(FiguresList)) return payload.lookup(id.removePrefix(FiguresList))
        val (root, name) = id.split('.', limit = 2).takeIf { it.size == 2 } ?: return null
        val path = A2uiDataPath("/$root/$name")
        val value = (listOf(surface) + beside).firstNotNullOfOrNull { it.dataModel[path] as? Number }?.toDouble()
            ?: return null
        return when (root) {
            "set" -> FigureValue.Amount(value)
            "share" -> FigureValue.Share(value)
            else -> null
        }
    }

    private companion object {
        const val FiguresList = "figures."
    }
}

/** Whether the [parts] of an amount come to the [whole] of it, to the cent. */
internal fun addsUp(whole: Double, parts: List<Double>): Boolean = abs(whole - parts.sum()) < 0.01

/** What writes the numbers of the scene being drawn. */
internal val LocalSceneWords = staticCompositionLocalOf<SceneWords> { error("Outside a scene") }

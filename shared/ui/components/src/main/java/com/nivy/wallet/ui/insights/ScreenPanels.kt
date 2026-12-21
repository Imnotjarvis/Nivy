package com.nivy.wallet.ui.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.nivy.data.insights.PanelKind
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.time.LocalDate
import java.time.YearMonth

// How a screen lends Insights its panels: its own charts, over figures it works out itself, drawn
// under an answer. Each screen puts its own ScreenPanels in the set Insights reads (@IntoSet), as
// features don't depend on each other.

/**
 * The panels a screen lends Insights, each the only one of its kind in the app: [panels] draws them,
 * a kept answer's too, and [ready] works out what they show for a question.
 */
interface ScreenPanels {
    /** Every panel the screen lends, whether or not there's something to show in it now. */
    val panels: List<ScreenPanel<*>>

    /**
     * Those of [panels] with something to show in a question's answer, as [asked]: only these are
     * offered to the model. Called once a question, before it's sent, off the main thread.
     */
    suspend fun ready(asked: PanelsAsked): List<ReadyPanel>
}

/**
 * What a question's panels are worked out for: the [days] its totals cover, none after today, with
 * months from [startDayOfMonth] on and amounts in the base [currency], as in what's sent.
 */
@Immutable
data class PanelsAsked(val days: ClosedRange<LocalDate>, val startDayOfMonth: Int, val currency: String)

/**
 * A panel a screen lends: its [kind], and its [content], drawn from a [T], which the answer keeps as
 * JSON by its [serializer]. A [T] holds everything the panel shows, its names, colors and currency
 * too, so that a kept answer reads the same whatever has changed since.
 */
@Stable
class ScreenPanel<T : Any>(
    val kind: PanelKind,
    private val serializer: KSerializer<T>,
    private val content: @Composable (T) -> Unit,
) {
    /** The panel, showing [data]. */
    fun ready(data: T): ReadyPanel = ReadyPanel(kind) { Format.encodeToJsonElement(serializer, data) }

    /**
     * The panel, showing what [data] works out for the month or the amounts the answer gives, off the
     * main thread; left out of the answer where that's null.
     */
    fun readyFor(data: suspend (PanelInput) -> T?): ReadyPanel =
        ReadyPanel(kind) { input -> data(input)?.let { Format.encodeToJsonElement(serializer, it) } }

    /** Draws what an answer [kept] of the panel; null where that doesn't read, as another version's may not. */
    fun drawing(kept: JsonElement): (@Composable () -> Unit)? {
        val data = try {
            Format.decodeFromJsonElement(serializer, kept)
        } catch (_: IllegalArgumentException) {
            // What isn't a T: a SerializationException, or a T's own check.
            return null
        }
        return { content(data) }
    }

    private companion object {
        val Format = Json { ignoreUnknownKeys = true }
    }
}

/**
 * What an answer gives for a panel, where its kind takes it: the [month] it's of, what a What if
 * tries, its [change], and the floor it's set [against]. Null where the answer leaves it empty.
 */
@Immutable
data class PanelInput(val month: YearMonth? = null, val change: Double? = null, val against: Double? = null)

/**
 * A panel with something to show, of a [kind]: [data] is what the answer keeps of it, or null when
 * there's nothing to show for that input.
 */
@Stable
class ReadyPanel(val kind: PanelKind, val data: suspend (PanelInput) -> JsonElement?)

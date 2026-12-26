package com.nivy.insights.scene

import androidx.compose.runtime.Immutable
import com.nivy.data.insights.SavedLink
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedStops
import com.nivy.data.insights.SavedValue
import java.time.YearMonth

// An answer as it's drawn, with its sliders where they are: every number worked out and written by the
// phone, every part whole. What the phone can't work out in full isn't here at all.

/**
 * What answers a question: its [sentences], the answer itself first, as the page shows them, then its
 * [panels], its own and those of earlier answers it changed.
 */
@Immutable
internal data class Scene(val sentences: List<String>, val panels: List<ScenePanel>)

/**
 * A panel of an answer: its [id], and the place among its turn's scenes of the one it's in, [scene], which
 * its sliders and its choices belong to.
 */
@Immutable
internal sealed interface ScenePanel {
    val scene: Int
    val id: String

    /** One of Nivy's own, the [panel] as it was filled when the answer was read. */
    data class Nivys(override val scene: Int, override val id: String, val panel: SavedPanel) : ScenePanel

    /**
     * One the model put together: its [title], empty where it gave none, the grey [legend] beside it, its
     * [parts], one under the other, its [finding] and a grey [note], and the [link] at its foot.
     */
    data class OfParts(
        override val scene: Int,
        override val id: String,
        val title: String,
        val legend: String?,
        val parts: List<ScenePart>,
        val finding: String?,
        val note: String?,
        val link: SceneLink?,
    ) : ScenePanel
}

/** What a panel's link says, its [label], and what it [opens]. */
@Immutable
internal data class SceneLink(val label: String, val opens: SavedLink)

/** Whether a part stands out: the one the answer is about, in the accent, or money that stayed, in green. */
internal enum class Tone {
    Plain,
    Picked,
    Kept,
}

/** What a panel of the model's shows. */
@Immutable
internal sealed interface ScenePart {

    /** One figure, big, or two or three side by side. */
    data class Figures(val items: List<Item>) : ScenePart {
        /** A figure: its [label] over it, its [value], and a grey [note] under it. */
        data class Item(val label: String, val value: SavedValue, val note: String?)
    }

    /** Where an amount went: the [whole] at the start, and the streams it splits into. */
    data class Flow(val whole: Stream) : ScenePart {
        /**
         * What flows: its [label], its [value], an amount of 0 or more, how it stands out, and the [parts]
         * it splits into in turn, which come to it, to the cent; none where it ends.
         * [income] is whether it's money that came in, and so in green: of the whole alone.
         */
        data class Stream(
            val label: String,
            val value: SavedValue,
            val tone: Tone = Tone.Plain,
            val parts: List<Stream> = emptyList(),
            val income: Boolean = false,
        )
    }

    /**
     * What took an amount [from] what it was [to] what it is: the [changes] between, each above or below
     * zero, never zero, which come to the whole difference, to the cent.
     */
    data class Bridge(val from: Amount, val changes: List<Amount>, val to: Amount) : ScenePart {
        /** An amount, by its [label], [picked] where the answer is about it. */
        data class Amount(val label: String, val value: SavedValue, val picked: Boolean = false)
    }

    /**
     * How what [adds] up does over the [months] after this one, the [first] of them on, as things are,
     * [now], and with what the question tries, [tried]: one of the two at least.
     */
    data class Course(
        val adds: String,
        val first: YearMonth,
        val months: Int,
        val now: Line?,
        val tried: Line?,
        val once: Once?,
    ) : ScenePart {
        /** What adds up [eachMonth], an amount, above or below zero. */
        data class Line(val label: String, val eachMonth: Double)

        /**
         * Something that happens once, in the [month], from 1 on, or 0 for now, in the month still running: its
         * [amount], below zero for a cost.
         */
        data class Once(val label: String, val month: Int, val amount: Double)
    }

    /**
     * Of every hundred of the [whole], an amount above zero, how many went on each of the [parts], amounts
     * of 0 or more that come to no more than it.
     */
    data class Hundred(val whole: SavedValue, val parts: List<Item>) : ScenePart {
        data class Item(val label: String, val value: SavedValue, val tone: Tone)
    }

    /** How several amounts moved between two times, [before] and [after]: 2 [rows] or more. */
    data class Compare(val before: String, val after: String, val rows: List<Row>) : ScenePart {
        /** What moved: what it [was] and what it's [now], amounts of 0 or more, one of the rows' above 0. */
        data class Row(val label: String, val was: Double, val now: Double, val picked: Boolean)
    }

    /**
     * An amount the person can try others of: its [path] in the scene's data, "set/shopping", its [label],
     * the [value] it's at, and where it may stop, [stops].
     */
    data class Slider(val path: String, val label: String, val value: SavedValue, val stops: SavedStops) : ScenePart

    /** 2 or 3 views of the same figures, the one [shown] by its place, which is at [path] in the data. */
    data class Choice(val path: String, val options: List<Option>, val shown: Int) : ScenePart {
        data class Option(val label: String, val part: ScenePart)
    }
}

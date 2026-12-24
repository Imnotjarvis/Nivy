package com.nivy.insights.scene

import com.nivy.data.insights.SavedFigure
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedTurn
import com.nivy.data.insights.SavedValue
import com.nivy.domain.usecase.insights.FigureValue
import com.nivy.insights.answer.PlaceholderWriter
import com.nivy.insights.answer.Sentence
import com.nivy.insights.answer.Totals
import com.nivy.insights.answer.TypedNumbers
import com.nivy.insights.answer.line
import com.nivy.insights.answer.placeholderIn
import com.nivy.insights.answer.shown
import com.nivy.insights.answer.toSaved
import java.math.BigDecimal

/**
 * Writes the words and the numbers of an answer's scenes: as an answer's always were ([PlaceholderWriter]),
 * from the [totals] and the numbers the person [typed], and with them from where the scenes' sliders are,
 * which {set.shopping} stands for. A sentence may hold [advice] only where the person asked something, a panel
 * never.
 */
internal class SceneWords(
    private val totals: Totals,
    private val typed: TypedNumbers,
    private val advice: Boolean,
) {
    // What was written without a slider in it, which stays the same wherever they are.
    private val sentences = mutableMapOf<Sentence, String?>()
    private val words = mutableMapOf<String, String?>()
    private val values = mutableMapOf<String, SavedValue?>()

    /** What writes a scene with its sliders where they are: [set] gives the amount of each, by its name. */
    fun with(set: (String) -> Double?) = Written(set)

    /** Writes the texts of a scene whose sliders are where [set] says. */
    inner class Written(set: (String) -> Double?) {
        private val writer = PlaceholderWriter(IdsOf(totals, set), typed)

        /** The day the totals were sent. */
        val today get() = totals.today

        /** A [sentence] of the answer as the page shows it; null when it doesn't pass. */
        fun sentence(sentence: Sentence): String? =
            sentences.once(sentence, sentence.text) { it.shown(writer, advice) }

        /** The words of a panel, by the rules every line is held to; null for none, or when they don't pass. */
        fun words(text: String?): String? =
            text?.takeIf { it.isNotBlank() }?.let { words.once(it, it) { words -> line(words, writer) } }

        /** The value [text] stands for, one placeholder and nothing else; null when it can't be worked out. */
        fun value(text: String?): SavedValue? =
            text?.let { values.once(it, it) { value -> placeholderIn(value)?.let(writer::valueOf) } }

        /** As [value], an amount alone. */
        fun amount(text: String?): SavedValue? = value(text)?.takeIf { it.measure == SavedMeasure.Amount }

        /** Whether [text] is one figure of the income series, money that came in: {income.2026-11}. */
        fun isIncome(text: String?): Boolean =
            text?.let(::placeholderIn)?.trim()?.removePrefix(FiguresList)?.startsWith(Income) == true
    }

    private inline fun <K, V> MutableMap<K, V?>.once(key: K, text: String, write: (K) -> V?): V? = when {
        SetPrefix in text -> write(key)
        key in this -> get(key)
        else -> write(key).also { put(key, it) }
    }
}

/**
 * The ids of a scene: those of the [totals], also with the name of the list they're in before them,
 * "figures.balance.now", as models write them now and then; and "set.shopping", the amount [set] has.
 */
internal class IdsOf(private val totals: Totals, private val set: (String) -> Double?) : Totals by totals {
    override fun lookup(id: String): FigureValue? {
        val key = id.removePrefix(FiguresList)
        return if (key.startsWith(SetPrefix)) {
            set(key.removePrefix(SetPrefix))?.let(FigureValue::Amount)
        } else {
            totals.lookup(key)
        }
    }
}

/** The [totals], keeping what each id looked up stood for: the [figures] an answer uses. */
internal class NotedTotals(private val totals: Totals) : Totals by totals {
    /** Each id that stood for something, and what it did. */
    val figures = mutableMapOf<String, SavedFigure>()

    override fun lookup(id: String): FigureValue? = totals.lookup(id)?.also { figures[id] = it.toSaved() }
}

/**
 * The numbers the person gave in these turns, the last of them the one an answer is to: typed in the
 * questions, or by the sliders that went with them.
 */
internal fun List<SavedTurn>.typedNumbers(): TypedNumbers =
    TypedNumbers(flatMap { turn -> listOfNotNull(turn.question) + turn.set.map { plainNumber(it.amount).toString() } })

/** A [number] as it's typed, "120", or "12.5": never "120.0", nor in an exponent's form. */
internal fun plainNumber(number: Double): BigDecimal =
    BigDecimal(BigDecimal.valueOf(number).stripTrailingZeros().toPlainString())

private const val FiguresList = "figures."
private const val SetPrefix = "set."
private const val Income = "income."

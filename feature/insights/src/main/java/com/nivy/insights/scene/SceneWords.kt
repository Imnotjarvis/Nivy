package com.nivy.insights.scene

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.insights.SavedFigure
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedTurn
import com.nivy.data.insights.SavedValue
import com.nivy.domain.usecase.insights.FigureValue
import com.nivy.insights.answer.PlaceholderWriter
import com.nivy.insights.answer.Sentence
import com.nivy.insights.answer.Totals
import com.nivy.insights.answer.TypedNumbers
import com.nivy.insights.answer.belowZero
import com.nivy.insights.answer.line
import com.nivy.insights.answer.placeholderIn
import com.nivy.insights.answer.savedAmount
import com.nivy.insights.answer.shown
import com.nivy.insights.answer.toSaved
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.utils.AppNumberFormat
import java.math.BigDecimal
import java.time.YearMonth

/**
 * Writes the words and the numbers of an answer's scenes, by a [PlaceholderWriter]: from the [totals] and the
 * numbers the person [typed], and with them from where the scenes' sliders are, which {set.shopping} stands for,
 * in the [format]. A sentence may hold [advice] only where the person asked something, a panel never.
 */
internal class SceneWords(
    private val totals: Totals,
    val typed: TypedNumbers,
    private val advice: Boolean,
    private val format: NumberDisplayFormat = AppNumberFormat.chosen,
) {
    // What was written without a slider in it, which stays the same wherever they are.
    private val sentences = mutableMapOf<Sentence, String?>()
    private val words = mutableMapOf<String, String?>()
    private val values = mutableMapOf<String, SavedValue?>()

    /** What writes a scene with its sliders where they are: [set] gives the amount of each, by its name. */
    fun with(set: (String) -> Double?) = Written(set)

    /** Writes the texts of a scene whose sliders are where [set] says. */
    inner class Written(set: (String) -> Double?) {
        private val writer = PlaceholderWriter(IdsOf(totals, set), typed, format)

        /** The month that was running as the totals were sent, by the day the person's months start on. */
        val month: YearMonth get() = monthOf(totals.today, totals.monthStartDay)

        /** A [sentence] of the answer as the page shows it; null when it doesn't pass. */
        fun sentence(sentence: Sentence): String? =
            sentences.once(sentence, sentence.text) { it.shown(writer, advice) }

        /** The words of a panel, by the rules every line is held to; null for none, or when they don't pass. */
        fun words(text: String?): String? =
            text?.takeIf { it.isNotBlank() }?.let { words.once(it, it) { words -> line(words, writer) } }

        /** Whether each formula in a panel's words comes out below zero, in order; none for words that don't pass. */
        fun signsIn(text: String?): List<Boolean> =
            text?.takeIf { words(it) != null }?.let { belowZero(it, writer) }.orEmpty()

        /** The value [text] stands for, one placeholder and nothing else; null when it can't be worked out. */
        fun value(text: String?): SavedValue? =
            text?.let { values.once(it, it) { value -> placeholderIn(value)?.let(writer::valueOf) } }

        /** As [value], an amount alone. */
        fun amount(text: String?): SavedValue? = value(text)?.takeIf { it.measure == SavedMeasure.Amount }

        /** An [amount] of the totals' currency, as it's written. */
        fun amountOf(amount: Double): SavedValue = savedAmount(amount, totals.currency, format)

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
 * The numbers the person gave in these turns, the last of them the one an answer is to, over totals in this
 * [currency]: typed in the questions, or by the sliders that went with them.
 */
internal fun List<SavedTurn>.typedNumbers(currency: String): TypedNumbers =
    TypedNumbers(mapNotNull { it.question }, currency, set = flatMap { turn -> turn.set.map { it.amount } })

/** A [number] as it's typed, "120", or "12.5": never "120.0", nor in an exponent's form. */
internal fun plainNumber(number: Double): BigDecimal =
    BigDecimal(BigDecimal.valueOf(number).stripTrailingZeros().toPlainString())

private const val FiguresList = "figures."
private const val SetPrefix = "set."
private const val Income = "income."

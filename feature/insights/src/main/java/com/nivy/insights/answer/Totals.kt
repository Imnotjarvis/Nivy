package com.nivy.insights.answer

import com.nivy.data.insights.SavedFigure
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedTotals
import com.nivy.domain.usecase.insights.FigureValue
import com.nivy.domain.usecase.insights.InsightsPayload
import java.time.LocalDate

/**
 * What an answer's numbers are written from: the totals that were sent ([SentTotals]), or what the phone
 * kept of them ([KeptTotals]), which writes the same answer again.
 */
internal interface Totals {
    /** The currency of every amount. */
    val currency: String

    /** The day they were sent. */
    val today: LocalDate

    /** The day of the month months start on. */
    val monthStartDay: Int

    /** The names and dates in them with a number, in words too, which an answer may hold as is, the longest first. */
    val numberedNames: List<String>

    /** What [id] stands for; null when it's none of theirs. */
    fun lookup(id: String): FigureValue?
}

/** The totals of the [payload] that was sent. */
internal class SentTotals(private val payload: InsightsPayload) : Totals {
    override val currency: String get() = payload.currency
    override val today: LocalDate get() = payload.today
    override val monthStartDay: Int get() = payload.monthStartDay

    override val numberedNames: List<String> by lazy {
        val texts = payload.figures.values.mapNotNull { (it.value as? FigureValue.Text)?.value }
        val budgets = payload.budgets?.items.orEmpty().map { it.name }
        (payload.categories.map { it.name } + budgets + payload.buckets.map { it.name } + texts)
            .filter { name -> numbersIn(name).any() && name.any { it.isLetter() } }
            .distinct()
            .sortedByDescending { it.length }
    }

    override fun lookup(id: String): FigureValue? = payload.lookup(id)
}

/**
 * What was [kept] of the totals an answer was read over: the ids it used, each as it was. An id that stood
 * for nothing then stands for nothing now.
 */
internal class KeptTotals(private val kept: SavedTotals) : Totals {
    override val currency: String get() = kept.currency
    override val today: LocalDate get() = kept.today
    override val monthStartDay: Int get() = kept.monthStartDay
    override val numberedNames: List<String> get() = kept.names

    override fun lookup(id: String): FigureValue? = kept.figures[id]?.toValue()
}

/** This value as the phone keeps it. */
internal fun FigureValue.toSaved(): SavedFigure = when (this) {
    is FigureValue.Amount -> SavedFigure(value, SavedMeasure.Amount)
    is FigureValue.Share -> SavedFigure(value, SavedMeasure.Share)
    is FigureValue.Count -> SavedFigure(value, SavedMeasure.Count)
    is FigureValue.Tenths -> SavedFigure(value)
    is FigureValue.Text -> SavedFigure(text = value)
}

private fun SavedFigure.toValue(): FigureValue? {
    val number = value ?: return text?.let(FigureValue::Text)
    return when (measure) {
        SavedMeasure.Amount -> FigureValue.Amount(number)
        SavedMeasure.Share -> FigureValue.Share(number)
        SavedMeasure.Count -> FigureValue.Count(number)
        null -> FigureValue.Tenths(number)
    }
}

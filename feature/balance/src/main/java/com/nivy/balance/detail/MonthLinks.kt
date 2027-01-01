package com.nivy.balance.detail

import androidx.compose.runtime.Stable
import com.nivy.base.model.TransactionType
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.endOf
import com.nivy.base.time.startOf
import com.nivy.data.model.Category
import com.nivy.data.model.TransactionId
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.FigureScreen
import com.nivy.navigation.Screen
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.spending.Figure
import com.nivy.wallet.domain.pure.spending.FigureCategories
import com.nivy.wallet.domain.pure.spending.FigureKind

/**
 * What a tap on the Balance page's amounts opens: the transactions each counts, on a page titled as its
 * row is, over the [detail]'s period, [named] as the page names it.
 */
@Stable
internal class MonthLinks(
    private val detail: MonthDetail,
    private val named: String,
    private val converter: TimeConverter,
    private val open: (Screen) -> Unit,
) {
    /** The [kind] of purchases an amount of the period counts. */
    fun figure(kind: FigureKind, title: String, categories: FigureCategories = FigureCategories.All): () -> Unit =
        { open(FigureScreen(Figure(kind, detail.range, categories), title = title, period = named)) }

    /** As [figure], those of the [category], null for those without one. */
    fun category(kind: FigureKind, category: Category?, title: String): () -> Unit =
        figure(kind, title, FigureCategories.Only(category?.id))

    /** What was spent in the [index]-th of the points, [pointNamed] a day, a month or a year. */
    fun point(index: Int, title: String, pointNamed: String): () -> Unit =
        { open(FigureScreen(Figure(FigureKind.Purchases, pointRange(index)), title = title, period = pointNamed)) }

    fun purchase(id: TransactionId): () -> Unit =
        { open(EditTransactionScreen(initialTransactionId = id.value, type = TransactionType.EXPENSE)) }

    // The point's days whole, but none of them outside the period.
    private fun pointRange(index: Int): ClosedTimeRange = ClosedTimeRange(
        from = maxOf(converter.startOf(detail.points[index]), detail.range.from),
        to = minOf(converter.endOf(detail.closingDay(index)), detail.range.to),
    )
}

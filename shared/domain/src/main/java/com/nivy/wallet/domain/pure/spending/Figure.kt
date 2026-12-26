package com.nivy.wallet.domain.pure.spending

import androidx.compose.runtime.Immutable
import com.nivy.data.model.CategoryId
import com.nivy.wallet.domain.pure.data.ClosedTimeRange

/**
 * A stats page's figure as what it's made of, so that a tap on it can list the transactions behind
 * it: a [kind] of them, over the [range], in the [categories], of the accounts in the balance.
 */
@Immutable
data class Figure(
    val kind: FigureKind,
    val range: ClosedTimeRange,
    val categories: FigureCategories = FigureCategories.All,
) {
    /** Whether the figure counts the [flow], one of its range. */
    fun counts(flow: Flow): Boolean = flow.category?.id in categories && when (kind) {
        FigureKind.Income -> flow.income
        FigureKind.Expenses -> !flow.income
        FigureKind.Purchases -> flow.purchase
        FigureKind.Fixed -> flow.fixed
        FigureKind.Chosen -> flow.habit
    }
}

/** What a figure counts, by the rules of [Flow]. */
enum class FigureKind {
    /** All that came in. */
    Income,

    /** All that went out, a loan's money too. */
    Expenses,

    /** The purchases, bills and subscriptions with them, but not a loan's money. */
    Purchases,

    /**
     * The bills and subscriptions planned payments made, those a card is still to charge in the range too,
     * and those still due that count in it.
     */
    Fixed,

    /** The purchases made by choice. */
    Chosen,
}

/** The categories a figure counts, null being the purchases without one. */
sealed interface FigureCategories {
    operator fun contains(category: CategoryId?): Boolean

    data object All : FigureCategories {
        override fun contains(category: CategoryId?) = true
    }

    data class Only(val category: CategoryId?) : FigureCategories {
        override fun contains(category: CategoryId?) = category == this.category
    }

    /** What a chart draws together as the others: every category but those [drawn] on their own. */
    data class AllBut(val drawn: Set<CategoryId?>) : FigureCategories {
        override fun contains(category: CategoryId?) = category !in drawn
    }
}

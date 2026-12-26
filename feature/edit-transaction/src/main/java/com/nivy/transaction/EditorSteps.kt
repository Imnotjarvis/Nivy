package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.data.model.Category

/** What the editor asks for next. */
internal enum class Next { Amount, Title, Category, None }

/**
 * What the editor asks for once the amount is in, or the category is chosen, in a transaction that [isNew] or
 * a saved one. A transfer's title isn't asked for, nor is one again that's done, though it was left blank.
 */
internal class EditorSteps(private val isNew: Boolean) {
    private var titleDone = false
    private var titleAskedAfterCategory = false

    /** A blank title first, as its suggestions can bring the category, then the category. */
    fun afterAmount(title: String, type: TransactionType, category: Category?): Next = when {
        lacksTitle(title, type) -> Next.Title
        category == null -> Next.Category
        else -> Next.None
    }

    /** What a new transaction still lacks, as its category can be chosen first: its title, once, or its amount. */
    fun afterCategory(title: String, type: TransactionType, amount: Double): Next = when {
        isNew && !titleAskedAfterCategory && lacksTitle(title, type) -> {
            titleAskedAfterCategory = true
            Next.Title
        }
        amount == 0.0 -> Next.Amount
        else -> Next.None
    }

    /** The title is done, by Enter or by a suggestion chosen. */
    fun onTitleDone() {
        titleDone = true
    }

    private fun lacksTitle(title: String, type: TransactionType) =
        !titleDone && title.isBlank() && type != TransactionType.TRANSFER
}

/** What a title done does to the category: its suggestion's, when none is chosen; with none, one is asked for. */
internal sealed interface AfterTitle {
    data class Choose(val category: Category) : AfterTitle
    data object Keep : AfterTitle
    data object Ask : AfterTitle
}

internal fun afterTitle(chosen: Category?, suggested: Category?): AfterTitle = when {
    chosen != null -> AfterTitle.Keep
    suggested != null -> AfterTitle.Choose(suggested)
    else -> AfterTitle.Ask
}

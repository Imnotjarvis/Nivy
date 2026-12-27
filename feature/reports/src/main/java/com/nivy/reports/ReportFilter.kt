package com.nivy.reports

import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.TagId
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.utils.AmountKind

data class ReportFilter(
    val trnTypes: List<TransactionType>,
    val period: TimePeriod?,
    val accounts: List<Account>,
    val categories: List<Category>,
    val minAmount: Double?,
    val maxAmount: Double?,
    val includeKeywords: List<String>,
    val excludeKeywords: List<String>,
    val includedTags: List<TagId>,
    val excludedTags: List<TagId>,

) {
    companion object {
        fun emptyFilter() = ReportFilter(
            trnTypes = emptyList(),
            period = null,
            accounts = emptyList(),
            categories = emptyList(),
            includeKeywords = emptyList(),
            excludeKeywords = emptyList(),
            minAmount = null,
            maxAmount = null,
            includedTags = emptyList(),
            excludedTags = emptyList()
        )

        /**
         * Where a new filter starts: every type, all of [accounts] and [categories], in [period].
         * With an account and a category to choose it's complete, so it applies at once and the
         * person only narrows it.
         */
        fun everything(accounts: List<Account>, categories: List<Category>, period: TimePeriod) =
            emptyFilter().copy(
                trnTypes = TransactionType.entries.toList(),
                period = period,
                accounts = accounts,
                categories = categories,
            )
    }

    /**
     * What a total of this [kind] in the report is, to hide it by. Over all time it's a balance too
     * ([TimePeriod.totalKind]), in a report of both income and expenses that nothing but its accounts
     * narrows; [allCategories] are those there are to pick from.
     */
    fun totalKind(kind: AmountKind, allCategories: List<Category>): AmountKind {
        val bothTypes = trnTypes.containsAll(listOf(TransactionType.INCOME, TransactionType.EXPENSE))
        val everyCategory = categories.map { it.id }.containsAll(allCategories.map { it.id })
        // By amount, keyword or tag.
        val narrowed = emptyFilter() !=
            copy(trnTypes = emptyList(), period = null, accounts = emptyList(), categories = emptyList())
        return if (bothTypes && everyCategory && !narrowed) period?.totalKind(kind) ?: kind else kind
    }

    fun validate(): Boolean {
        val everythingChosen = trnTypes.isNotEmpty() && accounts.isNotEmpty() && categories.isNotEmpty()
        val amountsInOrder = minAmount == null || maxAmount == null || minAmount <= maxAmount
        return everythingChosen && period != null && amountsInOrder
    }
}

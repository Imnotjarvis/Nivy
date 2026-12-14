package com.nivy.reports

import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.TagId
import com.nivy.wallet.data.model.TimePeriod
import java.util.UUID

data class ReportFilter(
    val id: UUID = UUID.randomUUID(),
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

    fun validate(): Boolean {
        val everythingChosen = trnTypes.isNotEmpty() && accounts.isNotEmpty() && categories.isNotEmpty()
        val amountsInOrder = minAmount == null || maxAmount == null || minAmount <= maxAmount
        return everythingChosen && period != null && amountsInOrder
    }
}

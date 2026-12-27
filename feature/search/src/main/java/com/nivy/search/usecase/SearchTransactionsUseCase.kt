package com.nivy.search.usecase

import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getToAccount
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.TagRepository
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

class SearchTransactionsUseCase @Inject constructor(
    private val tagRepository: TagRepository,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * Those of the [transactions] with [query], whatever its case, in their title, their note or the
     * name of their category, their account, either account of a transfer or one of their tags, with or
     * without its #; and those of that amount, as [SearchedAmount] reads it. None for a blank query.
     */
    suspend fun matching(
        query: String,
        transactions: List<Transaction>,
        categories: List<Category>,
        accounts: List<Account>,
    ): List<Transaction> = withContext(dispatchers.io) {
        val typed = query.trim()
        if (typed.isEmpty()) return@withContext emptyList()

        val categoryIds = categories.filter { it.name.contains(typed) }.map { it.id }.toSet()
        val accountIds = accounts.filter { it.hasInName(typed) }.map { it.id }.toSet()
        val tagged = taggedWith(typed.removePrefix("#"))
        val amount = SearchedAmount.from(typed)
        transactions.filter {
            it.title.contains(typed) ||
                it.description.contains(typed) ||
                it.category in categoryIds ||
                it.getFromAccount() in accountIds ||
                it.getToAccount() in accountIds ||
                it.id.value in tagged ||
                amount != null && it.values().any(amount::isIn)
        }
    }

    // What has a tag with [name] in its own.
    private suspend fun taggedWith(name: String): Set<UUID> {
        if (name.isBlank()) return emptySet()
        val tags = tagRepository.findAll().filter { it.name.contains(name) }
        if (tags.isEmpty()) return emptySet()
        return tagRepository.findByAllAssociatedIdForTagId(tags.map { it.id })
            .values.flatten()
            .map { it.associatedId.value }
            .toSet()
    }

    // A transfer's amount is what left and, as its row shows for another currency, what arrived.
    private fun Transaction.values() = when (this) {
        is Expense -> listOf(value)
        is Income -> listOf(value)
        is Transfer -> listOf(fromValue, toValue)
    }

    private fun NotBlankTrimmedString?.contains(typed: String): Boolean =
        this?.value?.contains(typed, ignoreCase = true) == true
}

/** Whether what's [typed] is in this account's name, which finds all of its transactions. */
internal fun Account.hasInName(typed: String): Boolean = name.value.contains(typed, ignoreCase = true)

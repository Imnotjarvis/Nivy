package com.nivy.wallet.domain.logic

import com.nivy.data.db.dao.read.TransactionDao
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.repository.CategoryRepository
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

const val SUGGESTIONS_LIMIT = 10

/** A title used before, and the category it's in most, if any is still there. */
data class TitleSuggestion(val title: String, val category: Category?)

class SmartTitleSuggestionsLogic @Inject constructor(
    private val transactionDao: TransactionDao,
    private val categoryRepository: CategoryRepository,
) {

    /**
     * Suggests titles used before, each once, whatever its capitals, and written as it is most. The
     * most used first of those that start like the [title], then of the category's, and last of the
     * account's, when there are fewer than [SUGGESTIONS_LIMIT] until there.
     */
    suspend fun suggest(
        title: String?,
        categoryId: UUID?,
        accountId: UUID?
    ): List<TitleSuggestion> {
        // Each title's transactions, by the title in small letters.
        val suggested = linkedMapOf<String, List<TransactionEntity>>()
        fun add(transactions: List<TransactionEntity>) = transactions
            .filterNot { it.title.isNullOrBlank() }
            .groupBy { it.title.orEmpty().trim().lowercase() }
            .entries.sortedByDescending { it.value.size }
            .forEach { (title, used) -> suggested.putIfAbsent(title, used) }

        if (!title.isNullOrEmpty()) add(transactionDao.findAllByTitleMatchingPattern("$title%"))
        if (categoryId != null) add(transactionDao.findAllByCategory(categoryId))
        if (suggested.size < SUGGESTIONS_LIMIT && accountId != null) add(transactionDao.findAllByAccount(accountId))

        // A category deleted since brings none.
        val categories = categoryRepository.findAll().associateBy { it.id.value }
        return suggested.values
            .map { used ->
                TitleSuggestion(
                    title = used.most { it.title?.trim() }.orEmpty(),
                    category = used.most { it.categoryId }?.let(categories::get),
                )
            }
            .filter { it.title != title }
    }

    /** The category the transactions titled [title], whatever its capitals, are in most. */
    suspend fun categoryOf(title: String): Category? {
        val name = title.trim().lowercase()
        return transactionDao.findAllByTitleMatchingPattern(title.trim())
            // A % or a _ in it finds others too.
            .filter { it.title.orEmpty().trim().lowercase() == name }
            .most { it.categoryId }
            ?.let { categoryRepository.findById(CategoryId(it)) }
    }
}

// The [value] these have most; of those they have as often, the one they had last.
private fun <T : Any> List<TransactionEntity>.most(value: (TransactionEntity) -> T?): T? =
    mapNotNull { transaction -> value(transaction)?.let { it to transaction.dateTime } }
        .groupBy({ it.first }, { it.second })
        .entries
        .maxWithOrNull(
            compareBy<Map.Entry<T, List<Instant?>>> { it.value.size }
                .thenBy { it.value.filterNotNull().maxOrNull() }
        )
        ?.key

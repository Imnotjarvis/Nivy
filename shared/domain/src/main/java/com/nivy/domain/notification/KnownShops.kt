package com.nivy.domain.notification

import com.nivy.data.db.entity.KnownShopEntity
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.PaymentNotificationRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.domain.logic.SmartTitleSuggestionsLogic
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/** What a payment from a shop is titled, and the category it goes in. */
data class ShopTitle(val title: String, val category: CategoryId?)

/**
 * How the person titles each shop, and the category they give it: as the last payment from there has them
 * now, however they were changed. What's kept is which transaction that is, to look at when the next payment
 * comes. A person who sent money, or got it, is a shop too. What came in from there is kept apart from what
 * was paid, as a refund is from a purchase.
 */
class KnownShops @Inject constructor(
    private val repository: PaymentNotificationRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val titleSuggestions: SmartTitleSuggestionsLogic,
) {
    /**
     * The title and category of the last payment from [shop], or those it was added with once it's deleted.
     * For an [income] it's the last income from there, else the last expense; for an expense, the other way
     * round. Without a title it's the shop's name, and without a category the one that title is in most: so
     * are they for PayPal's own name, which a bank gives all that's paid with it. [wrongMatch], a transaction
     * the payment was taken for and isn't, doesn't count.
     */
    suspend fun titleOf(shop: String, wrongMatch: UUID? = null, income: Boolean = false): ShopTitle {
        val names = if (isPayApp(shop)) emptyList() else listOf(nameOf(shop, income), nameOf(shop, !income))
        val known = names.firstNotNullOfOrNull { name ->
            repository.findShop(name)?.takeIf { it.transactionId != wrongMatch }
        }
        val last = known?.transaction()?.asShop(shop) ?: known
        val title = last?.title ?: shop
        val category = last?.categoryId?.let { categoryRepository.findById(CategoryId(it)) }
            ?: titleSuggestions.categoryOf(title)
        return ShopTitle(title, category?.id)
    }

    /**
     * How the [first] notification's payment is titled now that another app's calls its shop [shop]: as
     * [titleOf] says. Null to leave it as it is, once a person has changed it. One that the first gave a
     * name changes only if it's titled with that very name, and that was PayPal's own or another payment from
     * [shop] is known.
     */
    suspend fun titleOnceNamed(first: KeptNotification, shop: String): ShopTitle? {
        val payment = first.transaction ?: return null
        val name = first.row.merchant
        val goesByShop = when {
            isPayApp(shop) -> false
            name == null -> payment.title == null && payment.category == null
            else -> payment.title?.value == name.trim() && isAsAdded(payment, name) &&
                (isPayApp(name) || isKnownBesides(payment, shop))
        }
        return if (goesByShop) titleOf(shop) else null
    }

    // Of PayPal's own name only the last payment is known: one before it was added with what the name gives.
    private suspend fun isAsAdded(payment: Transaction, shop: String): Boolean {
        val now = payment.asShop(shop)
        val known = repository.findShop(now.name)
        return known == now || isPayApp(shop) && known?.transactionId != now.transactionId &&
            titleOf(shop).category == payment.category
    }

    private suspend fun isKnownBesides(payment: Transaction, shop: String): Boolean =
        repository.findShop(payment.asShop(shop).name).let { it != null && it.transactionId != payment.id.value }

    /**
     * Makes the payment of the notification [id] the last one from its shop, under each name that the apps
     * telling of it gave: two can call one shop differently. One entered by hand counts as well, and a planned
     * one doesn't. [wrongMatch] as in [titleOf].
     */
    suspend fun learnFrom(id: UUID, wrongMatch: UUID? = null) {
        val told = repository.findSince(Instant.EPOCH)
            .filter { it.id == id || it.outcome == Outcome.SamePayment.name && it.about == id }
        val listed = told.find { it.outcome == Outcome.Added.name || it.why == Why.AddedByHand.name }
        val payment = listed?.transactionId?.let { transactionRepository.findById(TransactionId(it)) } ?: return
        told.mapNotNull { it.merchant }.map { payment.asShop(it) }.distinct().forEach { shop ->
            val last = repository.findShop(shop.name)?.takeIf { it.transactionId != wrongMatch }?.transaction()
            // The last one made: they're read in no order, and an old one can be added by a tap.
            if (last == null || last.madeAt() <= payment.madeAt()) repository.saveShop(shop)
        }
    }

    private suspend fun KnownShopEntity.transaction(): Transaction? =
        transactionRepository.findById(TransactionId(transactionId))

    private fun Transaction.asShop(shop: String) = KnownShopEntity(
        name = nameOf(shop, income = this is Income),
        transactionId = id.value,
        title = title?.value,
        categoryId = category?.value,
    )

    private fun nameOf(shop: String, income: Boolean): String =
        (if (income) "+" else "") + shop.trim().replace(Spaces, " ").lowercase()

    private companion object {
        val Spaces = Regex("""\s+""")
    }
}

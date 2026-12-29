package com.nivy.domain.notification

import com.nivy.data.db.entity.PaymentNotificationEntity
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.repository.PaymentNotificationRepository
import javax.inject.Inject

/**
 * An app payments are read for, by its [packageName] and [name], or one [card] seen in its notifications,
 * by its last four digits, and what they're [paidFrom]: null once that account is gone.
 */
data class PaymentSource(
    val packageName: String,
    val name: String,
    val card: String?,
    val paidFrom: PaysFrom?,
)

/** Lists what the payments of each chosen app are paid from. */
class PaymentSourcesUseCase @Inject constructor(
    private val repository: PaymentNotificationRepository,
    private val keptNotifications: KeptNotifications,
    private val paysFromUseCase: PaysFromUseCase,
) {
    /**
     * The chosen apps by name, but a wallet whose cards were seen as those cards, each with what it pays
     * from: while nobody has said, what the bank that told of its last payment does, else the wallet.
     */
    suspend fun load(): List<PaymentSource> {
        val given = repository.findSources()
        val kept = repository.findSince(keptNotifications.oldest)
        val sources = Sources(given, kept)
        val apps = given.filter { it.kind == PaymentSourceEntity.App }.sortedBy { it.appName().lowercase() }
        val cards = cards(given, apps, kept)
        return apps.flatMap { app ->
            cards[app.id].orEmpty().ifEmpty { listOf(null) }.map { card ->
                PaymentSource(
                    packageName = app.id,
                    name = app.appName(),
                    card = card,
                    paidFrom = paysFromUseCase.find(sources, listOf(ToldBy(app.id, card))),
                )
            }
        }
    }

    // Each wallet's cards: those in its notifications, and those given an account before. Two wallets can
    // have the same card, which is listed once.
    private fun cards(
        sources: List<PaymentSourceEntity>,
        apps: List<PaymentSourceEntity>,
        kept: List<PaymentNotificationEntity>,
    ): Map<String, List<String>> {
        val wallets = apps.filter { isWallet(it.id) }
        val seen = kept.filter { row -> wallets.any { it.id == row.packageName } }
            .mapNotNull { row -> row.card?.let { it to row.packageName } }
        // No longer seen, it's in the wallet it was in, or in the first when that one isn't chosen now.
        val given = sources.filter { it.kind == PaymentSourceEntity.Card }.mapNotNull { card ->
            (wallets.find { it.name == card.name } ?: wallets.firstOrNull())?.let { card.id to it.id }
        }
        return (seen + given).distinctBy { (card) -> card }.sortedBy { (card) -> card }
            .groupBy({ (_, wallet) -> wallet }, { (card) -> card })
    }

    private fun PaymentSourceEntity.appName(): String = name ?: id
}

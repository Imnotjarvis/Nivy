package com.nivy.domain.notification

import com.nivy.base.time.TimeProvider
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
    private val paysFromUseCase: PaysFromUseCase,
    private val timeProvider: TimeProvider,
) {
    /**
     * The chosen apps by name, but a wallet whose cards were seen as those cards, each with what it pays
     * from, or the wallet's while nobody has said.
     */
    suspend fun load(): List<PaymentSource> {
        val sources = repository.findSources()
        val apps = sources.filter { it.kind == PaymentSourceEntity.App }.sortedBy { it.appName().lowercase() }
        val cards = cards(sources, apps)
        return apps.flatMap { app ->
            cards[app.id].orEmpty().ifEmpty { listOf(null) }.map { card ->
                PaymentSource(
                    packageName = app.id,
                    name = app.appName(),
                    card = card,
                    paidFrom = paysFromUseCase.find(sources, app.id, card),
                )
            }
        }
    }

    // Each wallet's cards: those in its notifications, and those given an account before. Two wallets can
    // have the same card, which is listed once.
    private suspend fun cards(
        sources: List<PaymentSourceEntity>,
        apps: List<PaymentSourceEntity>,
    ): Map<String, List<String>> {
        val wallets = apps.filter { isWallet(it.id) }
        val seen = repository.findSince(timeProvider.utcNow() - PaymentsKeptFor)
            .filter { row -> wallets.any { it.id == row.packageName } }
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

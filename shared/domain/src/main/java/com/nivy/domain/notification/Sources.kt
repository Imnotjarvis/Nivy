package com.nivy.domain.notification

import com.nivy.data.db.entity.PaymentNotificationEntity
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.paymentreader.PaymentNotificationReader.PayWithOtherCards

/** An [app] that told of a payment, and the last digits of the [card] it showed. */
internal data class ToldBy(val app: String, val card: String?)

internal val PaymentNotificationEntity.toldBy: ToldBy get() = ToldBy(packageName, card)

/**
 * Who says what a payment is paid from, each surer than the ones before. It's [guessed] while nobody has said it
 * of the app, or of the card in a wallet. An account given to a wallet ([ofWallet]) is only where its payments
 * start, as its cards can be any bank's.
 */
internal enum class Says(val guessed: Boolean = false, val ofWallet: Boolean = false) {
    /** A wallet not given an account yet, or one that shows a card that wasn't. */
    NewWallet(guessed = true),
    Wallet(ofWallet = true),

    /** PayPal or Curve, which the phone's own wallet pays with. */
    PayApp(ofWallet = true),

    /** The bank that told of the last payment with the same card. */
    CardsBank(guessed = true),
    NewBank(guessed = true),
    Bank,

    /** The card itself, as a person has said. */
    Card,
}

/** The [source] that says what a payment is paid from, and who that is. */
internal data class Said(val source: PaymentSourceEntity, val by: Says)

/**
 * What says what payments are paid from: the apps and cards as they were [given] accounts, and the notifications
 * [kept], in which a bank and a wallet told of the same payment.
 */
internal class Sources(
    private val given: List<PaymentSourceEntity>,
    private val kept: List<PaymentNotificationEntity>,
) {
    /** Only what they were given: nothing of which bank told of a card. */
    val asGiven: Sources get() = Sources(given, kept = emptyList())

    fun app(packageName: String): PaymentSourceEntity? =
        given.find { it.kind == PaymentSourceEntity.App && it.id == packageName }

    fun card(digits: String?): PaymentSourceEntity? =
        given.find { it.kind == PaymentSourceEntity.Card && it.id == digits }

    /** All that these apps, which [told] of one payment, say of it. */
    fun allOf(told: List<ToldBy>): List<Said> = told.flatMap(::allOf)

    /**
     * The surest of them. When that's the bank's app on an account, and only the wallet is on a credit card of
     * that account, it's that one.
     */
    fun surestOf(told: List<ToldBy>): Said? {
        val all = allOf(told)
        val surest = all.maxByOrNull { it.by } ?: return null
        val source = surest.source
        val onCreditCard = all.map { it.source }
            .find { it.creditCardId != null && !it.guessed && it.accountId == source.accountId }
            .takeIf { source.creditCardId == null && surest.by != Says.Card }
        return surest.copy(source = source.copy(creditCardId = source.creditCardId ?: onCreditCard?.creditCardId))
    }

    private fun allOf(told: ToldBy): List<Said> {
        val app = app(told.app) ?: return emptyList()
        val cardsBank = if (told.card == null || !isWallet(told.app)) null else bankOf(told.card)?.let(::app)
        return listOfNotNull(
            card(told.card)?.let { Said(it, Says.Card) },
            cardsBank?.let { Said(it, Says.CardsBank) },
            Said(app, app.asApp(told.card)),
        )
    }

    private fun PaymentSourceEntity.asApp(card: String?): Says = when {
        !isWallet(id) -> if (guessed) Says.NewBank else Says.Bank
        guessed || card != null -> Says.NewWallet
        id in PayWithOtherCards -> Says.PayApp
        else -> Says.Wallet
    }

    // The bank's app that told of the last payment a wallet showed the [card] for, of those a bank told of too.
    private fun bankOf(card: String): String? = kept.filter { it.card == card && isWallet(it.packageName) }
        .sortedByDescending { it.postTime }
        .firstNotNullOfOrNull { row ->
            val listed = row.about.takeIf { row.outcome == Outcome.SamePayment.name } ?: row.id
            kept.toldOf(listed).find { !isWallet(it.packageName) }?.packageName
        }
}

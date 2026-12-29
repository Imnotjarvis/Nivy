package com.nivy.domain.notification

import com.nivy.data.db.entity.PaymentNotificationEntity
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.paymentreader.Handed
import com.nivy.paymentreader.PaymentNotificationReader.PayWithOtherCards

/**
 * An [app] that told of a payment, the last digits of the [card] it showed, and whether it called that a credit
 * card or a debit one ([isCredit]).
 */
internal data class ToldBy(val app: String, val card: String?, val isCredit: Boolean? = null)

internal val PaymentNotificationEntity.toldBy: ToldBy get() = ToldBy(packageName, card, isCredit)

internal val Handed.Payment.toldBy: ToldBy get() = ToldBy(app, money.card, money.isCredit)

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

/**
 * The [source] that says what a payment is paid from, and who that is. [isCredit] is whether it's with a credit
 * card of that account's, or not, once a wallet has called the card one or a debit one.
 */
internal data class Said(val source: PaymentSourceEntity, val by: Says, val isCredit: Boolean? = null)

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

    /** The surest of them, with what the others add. What a person gave the card itself is all there is to say. */
    fun surestOf(told: List<ToldBy>): Said? {
        val all = allOf(told)
        return all.maxByOrNull { it.by }?.let { if (it.by == Says.Card) it else it.with(all, told) }
    }

    // When the bank's app is on an account, and only the wallet is on a credit card of that account, it's that one.
    private fun Said.with(others: List<Said>, told: List<ToldBy>): Said {
        val onCreditCard = others.map { it.source }
            .find { it.creditCardId != null && !it.guessed && it.accountId == source.accountId }
        return copy(
            source = source.copy(creditCardId = source.creditCardId ?: onCreditCard?.creditCardId),
            isCredit = told.firstNotNullOfOrNull { it.isCredit } ?: told.firstNotNullOfOrNull { isCredit(it.card) },
        )
    }

    // What a wallet called the card of these digits, the last time one did: a bank's own app shows only those.
    private fun isCredit(card: String?): Boolean? = kept
        .filter { card != null && it.card == card && it.isCredit != null && app(it.packageName) != null }
        .maxByOrNull { it.postTime }?.isCredit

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

package com.nivy.paymentreader

import kotlin.math.roundToLong

/** A notification as an app posted it: the app, its name, and the notification's title and text. */
data class NotificationText(
    val packageName: String,
    val appName: String?,
    val title: String?,
    val text: String?,
)

/** Which way money went. */
enum class MoneyWay { Spent, Received, Sent, Cash }

/** An amount as notifications keep it: in its currency's cents. */
fun Double.inCents(): Long = (this * CentsInUnit).roundToLong()

/** An amount kept in cents, in its currency's units. */
fun Long.fromCents(): Double = this / CentsInUnit.toDouble()

private const val CentsInUnit = 100

/** An amount in its currency's [cents]. */
data class Counted(val cents: Long, val currency: String)

/** What a notification says about money. */
sealed interface Reading {
    /**
     * Money that moved: [cents] of [currency], an ISO code or the symbol shown when it's ambiguous,
     * like "$"; [way] is null when nothing says which way it went, or that it did. [merchant] is the shop or the
     * person, null then too unless a purchase there can still be to come, [card] the card's last four digits. A
     * payment abroad can come with what the bank makes of it, [counterpart]: "50 $ (47,10 €)". [isCredit] is
     * whether a wallet calls the card a credit card, or a debit one: null when it says neither.
     */
    data class Money(
        val way: MoneyWay?,
        val cents: Long,
        val currency: String,
        val merchant: String?,
        val card: String?,
        val counterpart: Counted? = null,
        val isCredit: Boolean? = null,
    ) : Reading {
        /** The same payment as an account in [account], an ISO code, counts it, when it says so. */
        fun inCurrency(account: String): Money = when {
            currency == account -> this
            counterpart != null && counterpart.currency.canBe(account) ->
                copy(cents = counterpart.cents, currency = account, counterpart = Counted(cents, currency))
            currency.canBe(account) -> copy(currency = account)
            else -> this
        }
    }

    data class Ignored(val why: NotPayment) : Reading
}

// The currencies written with a symbol that several share.
private val SymbolCurrencies = mapOf(
    "$" to setOf("USD", "CAD", "AUD", "NZD", "SGD", "HKD", "TWD", "MXN", "ARS", "COP", "CLP"),
    "¥" to setOf("JPY", "CNY"),
)

internal val CurrencySymbols: Set<String> = SymbolCurrencies.keys

/** Whether both are the same amount, one maybe with a sign that several currencies share. */
fun Counted.isSameAs(other: Counted): Boolean =
    cents == other.cents && (currency.canBe(other.currency) || other.currency.canBe(currency))

private fun String.canBe(currency: String) = this == currency || currency in SymbolCurrencies[this].orEmpty()

/**
 * One reader for every app's payment notifications, in Italian and English: the amount next to
 * its currency, which way the money went, the shop or the person, and the card's last digits; or
 * why the notification isn't a payment. Codes, holds, declines, reminders, totals and offers carry
 * amounts too, so they're told apart by their words. A sentence is read by itself where it can be: what a
 * bank adds after it (the balance, "see the receipt", "not you?") says nothing about the payment.
 * Only the wallets need rules of their own, as their payments have no verb, and Revolut for a shop's name.
 */
object PaymentNotificationReader {
    /** Google Wallet: its payments name the shop in the title and have no verb. */
    const val GoogleWallet = "com.google.android.apps.walletnfcrel"

    /** Samsung Wallet: the card in the title, then the shop and the amount, with no verb. */
    const val SamsungWallet = "com.samsung.android.spay"

    // Revolut: a payment's title is the shop, and its text says what was paid.
    private const val Revolut = "com.revolut.revolut"

    /** PayPal and Curve: they pay with the person's other cards, and can be a card in another wallet. */
    val PayWithOtherCards = setOf("com.paypal.android.p2pmobile", "com.imaginecurve.curve.prd")

    /** The apps that tell of a payment beside the bank that makes it. */
    val Wallets = setOf(GoogleWallet, SamsungWallet) + PayWithOtherCards

    /** [hiddenText] is what Android writes in place of a text it hides, null where it never does. */
    fun read(notification: NotificationText, hiddenText: String? = null): Reading {
        if (hiddenText != null && notification.text == hiddenText) return Reading.Ignored(NotPayment.Hidden)
        val title = notification.title?.let(::normalize).orEmpty()
        val said = listOf(title, notification.text?.let(::normalize).orEmpty())
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        val all = hideInNames(notification.packageName, title, said)
        val amount = amountIn(all) ?: return Reading.Ignored(withoutAmount(all))
        val money = money(notification, all.take(title.length), all, amount)
        val why = notMoney(all, amount, shop = money.merchant)
            ?: NotPayment.Summary.takeIf { isTotal(all, amount, money) }
            ?: NotPayment.Declined.takeIf { isUndone(all, amount, money) }
        val named = money.copy(merchant = money.merchant?.let(::shown))
        return when {
            why != null -> Reading.Ignored(why)
            canBeToCome(all, amount, money.merchant) -> named.copy(way = null)
            else -> named
        }
    }

    /**
     * No-break and thin spaces as spaces, or gone where they group a number's thousands, a line's
     * runs of spaces as one, round dots as Wallet's.
     */
    fun normalize(text: String): String = text
        .replace(ThousandsSpace, "")
        .replace(SpaceLike, " ")
        .replace('●', '•')
        .lines()
        .joinToString("\n") { it.replace(Spaces, " ").trim() }
        .trim()

    private fun money(notification: NotificationText, title: String, all: String, amount: Amount): Reading.Money {
        val card = CardPatterns.firstNotNullOfOrNull { it.find(all)?.groupValues?.get(1) }
        val sentence = sentenceAround(all, amount)
        val shop = when (notification.packageName) {
            GoogleWallet -> shopTitle(title, notification.appName)
            SamsungWallet -> clean(all.substring(0, amount.start).substringAfterLast('\n'))
            else -> null
        }
        val way = when (notification.packageName) {
            // The words here are the shop's name, and say nothing of the money.
            SamsungWallet -> MoneyWay.Spent.takeIf { shop != null }
            GoogleWallet -> wayOf(all, title = null, sentence, amount)
                ?: MoneyWay.Spent.takeIf { card != null || PaidWith.matchesAt(all, amount.end) }
            else -> wayOf(all, title, sentence, amount)
        }
        // With nothing that says which way the money went, a name could be any words of the text.
        val merchant = way?.let {
            val named = shop ?: merchantIn(all, sentence, amount, way)
                ?.let { if (way == MoneyWay.Received || way == MoneyWay.Sent) it.split(NoteStart).first() else it }
            val titled = titleMerchant(title, notification.appName)
            // A name cut short, "da NEGOZIO DI...", can be whole in the title.
            titled?.takeIf { named != null && it.startsWith(named, ignoreCase = true) } ?: named ?: titled
        }
        val unclear = way == MoneyWay.Spent && merchant == null && card == null &&
            !PaidWith.matchesAt(all, amount.end) && !Made.containsMatchIn(all)
        return Reading.Money(
            way = way.takeUnless { unclear },
            cents = amount.cents,
            currency = amount.currency,
            merchant = merchant,
            card = card,
            counterpart = counterpart(all, amount),
            isCredit = cardName(notification.packageName, title, all, amount)?.let(::isCredit),
        )
    }

    // What a wallet calls the card, which is the name its owner gave it: "24,61 € con BBVA Credit ••1501".
    private fun cardName(app: String, title: String, all: String, amount: Amount): String? = when (app) {
        GoogleWallet -> all.drop(amount.end).substringBefore('\n')
            .let { line -> PaidWith.find(line)?.let { line.drop(it.range.first) } }
        SamsungWallet -> title
        else -> null
    }

    // Whether a card of this [name] is a credit card, or a debit one. A bank's own name can have the word.
    private fun isCredit(name: String): Boolean? {
        val card = BankOfCredit.replace(name, " ")
        val credit = CreditWord.containsMatchIn(card)
        return credit.takeIf { it != DebitWord.containsMatchIn(card) && !PaysWithAnother.containsMatchIn(name) }
    }

    // Without an amount, only what's about a payment is told: "Login failed" and "You've received a
    // message" have some of the same words, and a bank's news must never be listed.
    private fun withoutAmount(all: String): NotPayment {
        val why = notMoney(CardBlocked.replace(all, " "), amount = null, shop = null)
            ?: if (Done.containsMatchIn(all)) NotPayment.NoAmount else NotPayment.Other
        return if (why.told && wayIn(all) != MoneyWay.Spent) NotPayment.Other else why
    }

    // The words that make it something else than a payment. A shop's name can have some of them, and
    // so can a payment made: "Promo Sport" isn't an offer, nor is "You paid 5 € with a coupon". The
    // [amount] is null without one: then there's no payment for an offer to be part of.
    private fun notMoney(text: String, amount: Amount?, shop: String?): NotPayment? {
        val done = amount != null && isDone(text, amount, shop)
        val typed = amount != null && !done && isToType(text, amount, shop)
        // The payment's own number isn't a code to type.
        val all = if (amount == null || typed) text else withoutItsCode(text, amount)
        val besidesShop = all.without(shop)
        val stated = withoutSupposed(all, amount)
        // Up to the payment's sentence, once it's told as one: what's after it is about something else.
        val told = amount != null && (done || isPurchaseAt(all, amount, shop))
        val upToIt = if (told) all.take(sentenceAround(all, amount).last + 1) else all
        val said = NotMoneySigns.entries.firstOrNull { (why, words) ->
            val where = when (why) {
                NotPayment.Declined -> stated
                NotPayment.Summary -> withoutTotals(all, amount, shop).without(shop)
                // After a payment made: "Verrà addebitato sul tuo conto", "Ricorda di lasciare una recensione".
                NotPayment.NotYet -> upToIt
                NotPayment.Offer -> upToIt.without(shop)
                else -> all
            }
            !(done && why == NotPayment.Offer) && words.containsMatchIn(where)
        }?.key
        return when {
            typed || isCode(besidesShop, done) -> NotPayment.Code
            said != null -> said
            amount == null || done -> null
            else -> notMade(all, amount, shop)
        }
    }

    private fun isDone(all: String, amount: Amount, shop: String?) =
        Done.containsMatchIn(withoutSupposed(all, amount).without(shop))

    // Told with a noun, at a shop: "Pagamento di 12,50 € presso CONAD".
    private fun isPurchaseAt(all: String, amount: Amount, shop: String?): Boolean {
        val own = plain(all.substring(sentenceAround(all, amount)))
        return shop != null && PurchaseFirst.containsMatchIn(own) &&
            listOf("presso", "c/o", "at").any { own.contains(" $it $shop", ignoreCase = true) }
    }

    // A purchase at a shop whose bank says after it when it's charged, or due: a noun can tell of either.
    private fun canBeToCome(all: String, amount: Amount, shop: String?): Boolean =
        isPurchaseAt(all, amount, shop) && !isDone(all, amount, shop) &&
            NotMoneySigns.getValue(NotPayment.NotYet).containsMatchIn(all.drop(sentenceAround(all, amount).last + 1))

    // Whether what looks like the payment's own number is one to type: something asks for it, or to keep it.
    private fun isToType(all: String, amount: Amount, shop: String?): Boolean {
        val besides = withoutItsCode(all, amount)
        return besides != all && (
            CodeAskedFor.containsMatchIn(all.take(amount.start).without(shop)) ||
                CodeToType.containsMatchIn(besides.drop(amount.end).without(shop))
            )
    }

    private fun withoutItsCode(all: String, amount: Amount): String =
        all.take(amount.end) + PaymentCode.replace(all.drop(amount.end), " ")

    // One cancelled, refused or expired, said with a noun: what came back is a refund.
    private fun isUndone(all: String, amount: Amount, money: Reading.Money): Boolean =
        money.way != MoneyWay.Received && Undone.containsMatchIn(underTitle(all, amount))

    private fun String.without(shop: String?) = if (shop == null) this else replace(shop, " ")

    // Only past the amount's sentence: in it, the same words are what became of the payment.
    private fun withoutSupposed(all: String, amount: Amount?): String {
        val after = amount?.let { sentenceAround(all, it).last + 1 } ?: 0
        return all.substring(0, after) + Supposed.replace(all.substring(after), " ")
    }

    // After a payment at a shop, a bank can add what was spent so far: "Questo mese hai speso 230 €".
    // With the shop only in the title, that's told from a week's summary by saying "hai speso" twice.
    private fun withoutTotals(all: String, amount: Amount?, shop: String?): String {
        val sentence = amount?.let { sentenceAround(all, it) } ?: return all
        val own = all.substring(sentence)
        val twice = listOf(own, all.substring(sentence.last + 1)).all(Done::containsMatchIn)
        return if (shop != null && (shop in own || twice)) all.take(sentence.last + 1) else all
    }

    // The words that count only while nothing says that the payment was made.
    private fun notMade(all: String, amount: Amount, shop: String?): NotPayment? {
        val sentence = sentenceAround(all, amount)
        val before = all.substring(sentence.first, amount.start).without(shop)
        val after = all.substring(amount.end, sentence.last + 1)
        val shopAfter = shop != null && shop in after
        val matter = AnotherMatter.split(after.without(shop)).first()
        // One about a payment can say when: "Prossimo pagamento", or "Payment made".
        val title = all.take(sentence.first).substringBefore('\n').without(shop).takeIf(::tellsOfPayment).orEmpty()
        return when {
            // A name that runs on can have the code in it: "AMAZON inserisci il codice 482913".
            ToConfirm.containsMatchIn(all) || CodeAfterWord.containsMatchIn(all) -> NotPayment.Code
            !shopAfter && ToLimit.containsMatchIn(before) -> NotPayment.Other
            OfferOfAmount.containsMatchIn(before + after.without(shop)) -> NotPayment.Offer
            isLater("$title\n$before$matter") || isLaterBelow(all, amount, shop) -> NotPayment.NotYet
            else -> AmountSigns.firstIn(before + matter)
        }
    }

    private fun isLater(text: String): Boolean =
        Later.containsMatchIn(text) && !WasMade.containsMatchIn(Later.replace(text, " "))

    // Under an amount that nothing says is a payment, "Netflix €9.99", the text can say it, and when: "Your payment
    // will be taken on 15 January". "Your next payment" is another one.
    private fun isLaterBelow(all: String, amount: Amount, shop: String?): Boolean {
        val end = sentenceAround(all, amount).last + 1
        if (tellsOfPayment(all.take(end)) || PaidWith.matchesAt(all, amount.end)) return false
        val telling = SentenceEnd.split(all.drop(end)).firstOrNull(::tellsOfPayment)?.without(shop).orEmpty()
        return isLater(telling) && !NextPayment.containsMatchIn(telling)
    }

    private fun tellsOfPayment(text: String) = wayIn(text) != null || namesCard(text)

    // Whether the amount is what was spent over a month or a day, or is set against another. A payment can say
    // "today" too, but with a shop, a card, what it was paid with or its time. The title of what was spent in a
    // month can be any words, "Well done!", so there the shop has to be in the amount's sentence.
    private fun isTotal(all: String, amount: Amount, money: Reading.Money): Boolean {
        val sentence = sentenceAround(all, amount)
        val own = all.substring(sentence)
        val before = all.substring(sentence.first, amount.start)
        val spent = SpentWord.containsMatchIn(own)
        return when {
            spent && SetAgainst.matchesAt(all, amount.end) -> true
            money.way !in MaybeSpent || own.names(money.merchant) -> false
            !spent && (money.merchant != null || money.card != null) -> false
            // What was spent with one card in a month: "In November you spent €230 with your card ending in 1501".
            money.card != null ->
                money.merchant == null && (WholeMonth.containsMatchIn(before) || Compared.containsMatchIn(own))

            WholeMonth.containsMatchIn(own) -> true
            Compared.containsMatchIn(withoutTotals(all, amount, money.merchant)) -> true
            all.take(sentence.last + 1).names(money.merchant) || PaidBy.containsMatchIn(own) -> false
            else -> spent && WholeDay.containsMatchIn(own) && !TimeOfDay.containsMatchIn(own)
        }
    }

    private val MaybeSpent = setOf(null, MoneyWay.Spent)

    private fun String.names(shop: String?) = shop != null && shop in plain(this)

    private fun <T> Map<T, Regex>.firstIn(text: String): T? =
        entries.firstOrNull { it.value.containsMatchIn(text) }?.key

    // A code to type, or a payment to confirm. A payment made can have both words and digits like
    // a code's, as in "at CARREFOUR 5566. Not you? Verify it in the app": there, only a code right
    // after its word is one.
    private fun isCode(text: String, done: Boolean): Boolean =
        StrongCode.containsMatchIn(text) || CodeAfterWord.containsMatchIn(text) ||
            !done && (
                CodeInSentence.containsMatchIn(text) ||
                    CodeWord.containsMatchIn(text) && CodeToken.containsMatchIn(text)
                )

    // ---- The amount

    private class Amount(val cents: Long, val currency: String, val start: Int, val end: Int) {
        val counted get() = Counted(cents, currency)
    }

    // The first amount that isn't a balance, nor what cashback came for, nor a discount, a fee or a limit when
    // there's another.
    private fun amountIn(all: String): Amount? {
        val amounts = amountsIn(all)
        val bought = broughtCashback(all, amounts)
        val moved = amounts.filterIndexed { i, amount ->
            !Balance.containsMatchIn(leadingTo(all, amounts.getOrNull(i - 1), amount)) &&
                !BalanceAfter.matchesAt(all, amount.end)
        }
        val own = moved.filter { it !in bought && bought.none { its -> counterpart(all, its) == it.counted } }
            .ifEmpty { moved }
        return own.firstOrNull { amount ->
            !Aside.containsMatchIn(leadingTo(all, amounts.getOrNull(amounts.indexOf(amount) - 1), amount)) &&
                !AsideAfter.matchesAt(all, amount.end)
        } ?: own.firstOrNull()
    }

    // The purchases among [amounts] that are only named for the cashback they brought, with an amount of its own.
    private fun broughtCashback(all: String, amounts: List<Amount>): List<Amount> =
        if (!CashbackNamed.containsMatchIn(all)) {
            emptyList()
        } else {
            amounts.filterNot { isToldAsCashback(all, it) }.filter {
                val marked = all.replaceRange(it.start, it.end, PurchaseMark.padEnd(it.end - it.start))
                val told = underTitle(marked, it)
                CashbackNamed.containsMatchIn(told) && AmountPattern.containsMatchIn(told) &&
                    BroughtCashback.containsMatchIn(told) && !PaidWithCashback.containsMatchIn(told)
            }
        }

    // Whether [amount] is what one of them brought: by the word beside it or in the title, or after the purchase.
    private fun isCashback(all: String, amount: Amount): Boolean {
        val named = isToldAsCashback(all, amount) || CashbackNamed.containsMatchIn(all.substringBefore('\n'))
        return broughtCashback(all, amountsIn(all)).any { bought ->
            named && amount.start != bought.start ||
                amount.start > bought.start && amount.start in sentenceAround(all, bought)
        }
    }

    private fun isToldAsCashback(all: String, amount: Amount) =
        Cashback.findAll(all).any { amount.start in it.range }

    // Each is looked for past the one before it and its code: "$64.10 CAD $46.80 USD" is two.
    private fun amountsIn(all: String): List<Amount> = buildList {
        var match = AmountPattern.find(all)
        while (match != null) {
            val amount = amountOf(match, all)
            amount?.let(::add)
            match = AmountPattern.find(all, amount?.end ?: (match.range.last + 1))
        }
    }

    private fun amountOf(match: MatchResult, all: String): Amount? {
        val groups = match.groupValues
        val sign = listOf(SymbolBefore, CodeBefore, SymbolAfter, CodeAfter)
            .map { groups[it] }
            .first { it.isNotEmpty() }
        val number = groups[NumberAfterCurrency].ifEmpty { groups[NumberBeforeCurrency] }
        val end = match.range.last + 1
        val currency = currencyCode(sign)
        val code = CodeAfterSign.matchAt(all, end)?.takeIf { currency.canBe(it.groupValues[1]) }
        return cents(number)?.let {
            Amount(it, code?.groupValues?.get(1) ?: currency, match.range.first, code?.range?.last?.plus(1) ?: end)
        }
    }

    // The words right before an amount: of its sentence, and past the amount [before] it, with what
    // that one is: "5 € di sconto e pagato 20 €".
    private fun leadingTo(all: String, before: Amount?, amount: Amount): String {
        val past = before?.let { AsideAfter.matchAt(all, it.end)?.range?.last?.plus(1) ?: it.end } ?: 0
        val from = maxOf(sentenceStart(all, amount.start), past, amount.start - LookBehind)
        return all.substring(from, amount.start)
    }

    // In its currency's cents: the last separator is the decimal mark when one or two digits
    // follow it; the others group thousands. Null when it's too long to be an amount.
    private fun cents(number: String): Long? {
        val decimals = Decimals.find(number)
        val whole = (decimals?.let { number.substring(0, it.range.first) } ?: number).filter(Char::isDigit)
        return (whole + (decimals?.groupValues?.get(1)?.padEnd(2, '0') ?: "00")).toLongOrNull()
    }

    private fun currencyCode(sign: String): String = when {
        sign == "€" || sign.startsWith("eur", ignoreCase = true) -> "EUR"
        sign == "£" -> "GBP"
        else -> CountrySigns[sign] ?: sign
    }

    // The same payment in another currency, right after it: "50 $ (47,10 €)".
    private fun counterpart(all: String, amount: Amount): Counted? = amountsIn(all)
        .firstOrNull { it.start >= amount.end }
        ?.takeIf { it.currency != amount.currency && Equals.matches(all.substring(amount.end, it.start)) }
        ?.counted

    // ---- An amount in a shop's name

    // It isn't what was paid there: when that's said too, no rule may find it.
    private fun hideInNames(app: String, title: String, all: String): String =
        amountsIn(all).filter { isInName(app, title, all, it) }
            .fold(all) { text, its -> text.replaceRange(its.start, its.end, hidden(all.substring(its.start, its.end))) }
            .takeIf { amountIn(it) != null } ?: all

    // Google Wallet's title is always a name, and so is Revolut's with no verb. Samsung Wallet writes what was paid
    // with "€" or "EUR", so the word is a name's. Another app's title can start with one, unless it's only "EURO 50".
    private fun isInName(app: String, title: String, all: String, amount: Amount): Boolean =
        AmountInName.matchesAt(all, amount.start) ||
            NameAfterPaid.matchesAt(all, amount.start) &&
            amountIn(all)?.start in sentenceStart(all, amount.start) until amount.start ||
            when (app) {
                GoogleWallet -> amount.start < title.length
                Revolut -> amount.start < title.length && wayIn(title) == null
                SamsungWallet -> all.substring(amount.start, amount.end).contains("euro", ignoreCase = true)
                else -> amount.start == 0 && amount.end < title.length && wayIn(title) == null &&
                    EuroName.matchesAt(title, 0)
            }

    // ---- Its sentence, and which way the money went

    private fun sentenceStart(all: String, at: Int): Int =
        SentenceEnd.findAll(all).takeWhile { it.range.last < at }.lastOrNull()?.range?.last?.plus(1) ?: 0

    private fun sentenceAround(all: String, amount: Amount): IntRange {
        val end = SentenceEnd.find(all, amount.end)?.range?.first ?: all.length
        return sentenceStart(all, amount.start) until end
    }

    // The amount's sentence, and the title it's under.
    private fun underTitle(all: String, amount: Amount): String {
        val sentence = sentenceAround(all, amount)
        val title = all.substringBefore('\n').takeIf { it.length < sentence.first }
        return listOfNotNull(title, all.substring(sentence)).joinToString("\n")
    }

    // By the words before the amount in its sentence, then after it, then in the title, then
    // anywhere, or else by the amount's own sign. What came in as cashback beside it says nothing of it.
    private fun wayOf(text: String, title: String?, sentence: IntRange, amount: Amount): MoneyWay? {
        val all = Cashback.replace(text) { if (amount.start in it.range) it.value else " ".repeat(it.value.length) }
        val before = all.substring(sentence.first, amount.start)
        val after = all.substring(amount.end, sentence.last + 1)
        val cameBack = wayIn(before) == MoneyWay.Spent && !Done.containsMatchIn(before) && CameIn.containsMatchIn(after)
        if (cameBack || isCashback(text, amount)) return MoneyWay.Received
        val besidesTitle = if (title == null) all.substringAfter('\n') else all
        return sequenceOf(
            before,
            after,
            title.orEmpty(),
            besidesTitle,
        ).firstNotNullOfOrNull(::wayIn) ?: when (all.getOrNull(amount.start - 1)) {
            '-', '−' -> MoneyWay.Spent
            '+' -> MoneyWay.Received
            else -> null
        }
    }

    private fun wayIn(text: String): MoneyWay? = WaySigns.firstIn(text)

    // ---- The shop or the person

    // Who gave it is before the verb, if they're named here: what's after the amount can be their
    // message. Others are after a word that names them, past the amount in its sentence or right after
    // it; else in a later sentence about the same money, else before the amount.
    private fun merchantIn(all: String, sentence: IntRange, amount: Amount, way: MoneyWay): String? {
        val before = all.substring(sentence.first, amount.start)
        Giver.find(before)?.takeIf { way == MoneyWay.Received }?.let { return clean(it.groupValues[1]) }
        val after = all.substring(amount.end, sentence.last + 1)
        val weak = LeadIns.getValue(way)
        // PayPal's title can end with the amount, and the text go on with the name: "da Mario Rossi".
        val later = SentenceEnd.split(all.substring(sentence.last + 1)).map(String::trim)
            .filter { WaySigns.getValue(way).containsMatchIn(it) || weak.matchesAt(it, 0) }
        return named(after, ShopLeadIn)
            ?: AfterAmount.matchAt(after, 0)?.let { merchantFrom(after.substring(it.range.last + 1)) }
            ?: named(after, weak)
            // A refund's: "Your payment of 12.50 € to Zalando was refunded".
            ?: named(after, LeadIns.getValue(MoneyWay.Sent)).takeIf { way == MoneyWay.Received }
            ?: CapitalsAfterAmount.matchAt(after, 0)?.let { merchantFrom(after.trimStart()) }
            ?: BeforeAmount.matchEntire(before)?.let { nameIn(it.groupValues[1]) }?.takeUnless(::offers)
            ?: later.firstNotNullOfOrNull { named(it, ShopLeadIn) ?: named(it, weak) }
            ?: named(all.substring(0, amount.start), ShopLeadIn)
            ?: named(before, PaidTo)
    }

    private fun offers(name: String) = OfferOfAmount.containsMatchIn(name) ||
        listOf(NotMoneySigns, AmountSigns).any { it.getValue(NotPayment.Offer).containsMatchIn(name) }

    private fun named(text: String, leadIn: Regex): String? = leadIn.findAll(text)
        .firstNotNullOfOrNull { merchantFrom(text.substring(it.range.last + 1)) }

    // What follows, up to the next sentence, date, time, card, second amount or balance.
    private fun merchantFrom(rest: String): String? {
        val upTo = rest.substring(0, AmountPattern.find(rest)?.range?.first ?: rest.length)
        return clean(upTo.substring(0, MerchantStop.find(upTo)?.range?.first ?: upTo.length))
    }

    // The title names the shop, maybe with the amount, unless it's the app's own name or a heading.
    private fun titleMerchant(title: String, appName: String?): String? =
        shopTitle(AmountPattern.replace(title, " "), appName)?.let(::nameIn)

    private fun shopTitle(title: String, appName: String?): String? {
        val appsOwn = !appName.isNullOrBlank() && signs(Regex.escape(appName)).containsMatchIn(title)
        return if (appsOwn) null else clean(title)
    }

    // A name with nothing about money in it, or it's a heading: "Movimento carta".
    private fun nameIn(text: String): String? =
        clean(text)?.takeUnless { name ->
            wayIn(name) != null || Heading.containsMatchIn(name) || namesCard(name)
        }

    private fun namesCard(text: String) = CardPatterns.any { it.containsMatchIn(text) }

    // On one line, without emoji and symbols or runs of spaces.
    private fun plain(text: String): String = text
        .filterNot { it.isSurrogate() || it == VariationSelector || Character.getType(it) == SymbolType }
        .replace(SpacesAndLines, " ")

    // That, without trailing punctuation; null when no word is left.
    private fun clean(text: String): String? = plain(text)
        .trim()
        .trimEnd('.', ',', ';', ':', '-', '–')
        .trim()
        .takeIf { it.length >= MerchantMinLength && it.any(Char::isLetter) }
        ?.take(MerchantMaxLength)

    private const val VariationSelector = '\uFE0F'
    private val SymbolType = Character.OTHER_SYMBOL.toInt()
    private const val MerchantMinLength = 2
    internal const val MerchantMaxLength = 60

    // How far before an amount a word like balance makes it one.
    private const val LookBehind = 25
}

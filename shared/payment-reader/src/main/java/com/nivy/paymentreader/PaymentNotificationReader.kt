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
     * person, null then too, [card] the card's last four digits. A payment abroad can come with
     * what the bank makes of it, [counterpart]: "50 $ (47,10 €)".
     */
    data class Money(
        val way: MoneyWay?,
        val cents: Long,
        val currency: String,
        val merchant: String?,
        val card: String?,
        val counterpart: Counted? = null,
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
 * Only the wallets need rules of their own: their payments have no verb.
 */
object PaymentNotificationReader {
    /** Google Wallet: its payments name the shop in the title and have no verb. */
    const val GoogleWallet = "com.google.android.apps.walletnfcrel"

    /** Samsung Wallet: the card in the title, then the shop and the amount, with no verb. */
    const val SamsungWallet = "com.samsung.android.spay"

    /** PayPal and Curve: they pay with the person's other cards, and can be a card in another wallet. */
    val PayWithOtherCards = setOf("com.paypal.android.p2pmobile", "com.imaginecurve.curve.prd")

    /** The apps that tell of a payment beside the bank that makes it. */
    val Wallets = setOf(GoogleWallet, SamsungWallet) + PayWithOtherCards

    /** [hiddenText] is what Android writes in place of a text it hides, null where it never does. */
    fun read(notification: NotificationText, hiddenText: String? = null): Reading {
        if (hiddenText != null && notification.text == hiddenText) return Reading.Ignored(NotPayment.Hidden)
        val title = notification.title?.let(::normalize).orEmpty()
        val all = listOf(title, notification.text?.let(::normalize).orEmpty())
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        val amount = amountIn(all) ?: return Reading.Ignored(withoutAmount(all))
        val money = money(notification, title, all, amount)
        val why = notMoney(all, amount, shop = money.merchant)
            ?: NotPayment.Summary.takeIf { isTotal(all, amount, money) }
        return why?.let(Reading::Ignored) ?: money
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
        )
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
    private fun notMoney(all: String, amount: Amount?, shop: String?): NotPayment? {
        val besidesShop = all.without(shop)
        val stated = withoutSupposed(all, amount)
        val done = amount != null && Done.containsMatchIn(stated.without(shop))
        val said = NotMoneySigns.entries.firstOrNull { (why, words) ->
            val where = when (why) {
                NotPayment.Declined -> stated
                NotPayment.Summary -> withoutTotals(all, amount, shop).without(shop)
                // After a payment made: "Verrà addebitato sul tuo conto", "Ricorda di lasciare una recensione".
                NotPayment.NotYet -> if (done) all.take(sentenceAround(all, amount).last + 1) else all
                NotPayment.Offer -> besidesShop
                else -> all
            }
            !(done && why == NotPayment.Offer) && words.containsMatchIn(where)
        }?.key
        return when {
            isCode(besidesShop, done) -> NotPayment.Code
            said != null -> said
            amount == null || done -> null
            else -> notMade(all, amount, shop)
        }
    }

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
        val spent = SpentWord.containsMatchIn(own)
        return when {
            spent && SetAgainst.matchesAt(all, amount.end) -> true
            money.way !in MaybeSpent || money.card != null || own.names(money.merchant) -> false
            !spent && money.merchant != null -> false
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
            !done && CodeWord.containsMatchIn(text) && CodeToken.containsMatchIn(text)

    // ---- The amount

    private class Amount(val cents: Long, val currency: String, val start: Int, val end: Int) {
        val counted get() = Counted(cents, currency)
    }

    // The first amount that isn't a balance, nor a discount, a fee or a limit when there's another.
    private fun amountIn(all: String): Amount? {
        val amounts = amountsIn(all)
        val moved = amounts.filterIndexed { i, amount ->
            !Balance.containsMatchIn(leadingTo(all, amounts.getOrNull(i - 1), amount)) &&
                !BalanceAfter.matchesAt(all, amount.end)
        }
        return moved.firstOrNull { amount ->
            !Aside.containsMatchIn(leadingTo(all, amounts.getOrNull(amounts.indexOf(amount) - 1), amount)) &&
                !AsideAfter.matchesAt(all, amount.end)
        } ?: moved.firstOrNull()
    }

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

    // ---- Its sentence, and which way the money went

    private fun sentenceStart(all: String, at: Int): Int =
        SentenceEnd.findAll(all).takeWhile { it.range.last < at }.lastOrNull()?.range?.last?.plus(1) ?: 0

    private fun sentenceAround(all: String, amount: Amount): IntRange {
        val end = SentenceEnd.find(all, amount.end)?.range?.first ?: all.length
        return sentenceStart(all, amount.start) until end
    }

    // By the words before the amount in its sentence, then after it, then in the title, then
    // anywhere, or else by the amount's own sign.
    private fun wayOf(all: String, title: String?, sentence: IntRange, amount: Amount): MoneyWay? {
        val before = all.substring(sentence.first, amount.start)
        val after = all.substring(amount.end, sentence.last + 1)
        if (wayIn(before) == MoneyWay.Spent && !Done.containsMatchIn(before) && CameIn.containsMatchIn(after)) {
            return MoneyWay.Received
        }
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
        val stop = listOfNotNull(MerchantStop.find(rest)?.range?.first, AmountPattern.find(rest)?.range?.first)
            .minOrNull() ?: rest.length
        return clean(rest.substring(0, stop))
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

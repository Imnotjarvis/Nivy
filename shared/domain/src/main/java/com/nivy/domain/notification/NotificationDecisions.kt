package com.nivy.domain.notification

import com.nivy.data.model.AccountId
import com.nivy.data.model.TransactionId
import com.nivy.paymentreader.Counted
import com.nivy.paymentreader.Handed
import com.nivy.paymentreader.MoneyWay
import com.nivy.paymentreader.NotPayment
import com.nivy.paymentreader.PaymentNotificationReader
import com.nivy.paymentreader.PaymentNotificationReader.PayWithOtherCards
import com.nivy.paymentreader.Reading
import com.nivy.paymentreader.isSameAs
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** What became of a notification that was read. The database keeps it by name. */
enum class Outcome {
    /** Its transaction was added, by itself or by a tap. */
    Added,

    /** The same payment as another notification's, which is the one that's listed. */
    SamePayment,

    /** Not added: see its [Why]. */
    NotAdded,

    /** Added, then taken back. */
    Undone,
}

/**
 * Why a notification's payment wasn't added. The database keeps it by name.
 *
 * @property canBeAdded whether a person can add it after all: one on hold, or refused, isn't paid.
 */
enum class Why(val canBeAdded: Boolean = true) {
    Hold(canBeAdded = false),
    Declined(canBeAdded = false),
    NoAmount,

    /** Android hid its text, as it took it for a security code. */
    Hidden,
    MoneyIn,
    SentToPerson,
    Cash,

    /** In another currency than the account's. */
    OtherCurrency,

    /** An amount, but nothing says which way it went, or that it did. */
    Unread,

    /** Like another, and it can be that one again: a person says. */
    LikelyRepeat,

    /** A payment like it was entered by hand. */
    AddedByHand,

    /** A planned payment is the same. */
    Planned,

    /** The app has no account to pay from any more. */
    NoAccount,
}

/**
 * A notification read before, and what became of it. [account] is what its app or its card pays from, or
 * null while that isn't certain. [about] is the one it repeats, or, when it's the [Outcome.SamePayment], the
 * one that's listed for that payment. [matchedOn] is the account of the transaction entered by hand, or planned,
 * that it was taken for.
 */
data class Earlier(
    val id: UUID,
    val app: String,
    val time: Instant,
    val keyMark: Int,
    val textMark: Int?,
    val money: Reading.Money?,
    val account: AccountId?,
    val outcome: Outcome,
    val why: Why?,
    val about: UUID?,
    val matchedOn: AccountId? = null,
)

/** A [transaction] that didn't come from a notification and is the same payment as one: [why] it isn't added. */
data class InNivy(val transaction: TransactionId, val why: Why)

sealed interface Decision {
    /** The very same notification, read again: nothing is kept of it. */
    data object Skip : Decision

    /**
     * What to keep: the [outcome] and [why], the earlier notification it's [about], and the transaction
     * it [matches], entered by hand or planned. The earlier ones it [replaces] weren't added and are this
     * same payment: they'd be listed beside it, to be added again.
     */
    data class Keep(
        val outcome: Outcome,
        val why: Why? = null,
        val about: UUID? = null,
        val matches: TransactionId? = null,
        val replaces: Set<UUID> = emptySet(),
    ) : Decision
}

/**
 * Whether a notification's payment is one to add, or one already seen. Within an hour either way, as
 * Google Wallet's notification can trail the bank's by ten minutes and come again half an hour after,
 * and as those still in the shade are read in no order:
 * - an app's update of what its notification said last, in the same words or to name the shop, is the
 *   same payment;
 * - so is another app's of the same amount, a wallet's and a bank's or two wallets', their cards equal
 *   when both show one. One bank at most tells of a payment, and each wallet once: it's the closest of
 *   those left, also when that was undone;
 * - a payment entered by hand, or planned, isn't added again;
 * - what can be another payment or the same is a likely repeat, for a person to add: the same words from
 *   the same app, an update in other words that names no shop, and another app's that's paid from
 *   another account, or that's over ten minutes away and names another shop, also of one undone;
 * - so is the same app's within ten minutes in other words, unless it names another shop or card. No list
 *   of words tells every request to approve, refusal or offer to split from the payment it's about.
 *
 * Later than that, a notification the app posts again in the same words is a likely repeat, as some do
 * when the phone restarts; unless it told of another payment too, being the one the app has for all. So is
 * a bank's payment to PayPal, which takes from an account days later what was paid with it. That one only
 * looks back: with both still in the shade as reading starts, the bank's is read first, and both are added.
 *
 * What's the same payment is kept too, though it's never listed: the next repeat is known by it.
 */
object NotificationDecisions {
    val Window: Duration = Duration.ofHours(1)

    /** Whether [handed] was read before: the reader hands over what's in the shade each time it starts. */
    fun isKept(handed: Handed, earlier: List<Earlier>): Boolean =
        earlier.any { it.isFrom(handed) && it.time == handed.time }

    /**
     * What becomes of [posted], paid [from] an account and with its money as that one counts it: null
     * when it's gone. [earlier] are those kept, and [inNivy] the same payment entered by hand or planned.
     */
    fun decide(posted: Handed.Payment, from: PaysFrom?, earlier: List<Earlier>, inNivy: InNivy?): Decision {
        if (isKept(posted, earlier)) return Decision.Skip
        val seen = Seen(posted, from, earlier)
        val same = seen.settled ?: seen.booked ?: seen.undone
        return if (same != null) {
            Decision.Keep(Outcome.SamePayment, about = same.id, replaces = seen.open)
        } else {
            decideNew(posted, from, seen, inNivy)
        }
    }

    // A payment that no other notification brought to Nivy.
    private fun decideNew(posted: Handed.Payment, from: PaysFrom?, seen: Seen, inNivy: InNivy?): Decision {
        val repeated = seen.repeated
        // An unclear one was spent when the other app's was, that isn't the one by hand it was taken for.
        val way = posted.money.way ?: seen.takenForAnother?.money?.way
        val why = when {
            inNivy != null && posted.money.way in MaybeSpent -> inNivy.why
            repeated != null -> Why.LikelyRepeat
            way != MoneyWay.Spent -> notSpent(way)
            from == null -> Why.NoAccount
            posted.money.currency != from.account.asset.code -> Why.OtherCurrency
            else -> null
        }
        val replaced = seen.open + setOfNotNull(seen.copyNotAdded?.id)
        return when {
            why == null -> Decision.Keep(Outcome.Added, replaces = replaced)
            why in Booked -> Decision.Keep(Outcome.NotAdded, why, matches = inNivy?.transaction, replaces = replaced)
            seen.copyNotAdded != null ->
                Decision.Keep(Outcome.SamePayment, about = seen.copyNotAdded.id, replaces = seen.open)

            else -> {
                val about = repeated?.id?.takeIf { why == Why.LikelyRepeat }
                Decision.Keep(Outcome.NotAdded, why, about, replaces = seen.open)
            }
        }
    }

    /** What [posted] can be, among the [earlier] ones within the hour. */
    private class Seen(
        private val posted: Handed.Payment,
        private val from: PaysFrom?,
        private val earlier: List<Earlier>,
    ) {
        private val near = earlier.filter { it.distanceTo(posted) <= Window }

        private val certain = from?.takeIf { it.isCertain }?.account?.id

        // What the notification said last, when it can be of this payment: some apps use one for all of theirs.
        private val before = near.filter { it.isFrom(posted) }.minByOrNull { it.distanceTo(posted) }
            ?.takeIf { it.isAsMuchAs(posted) && !namesAnotherShop(it) }

        /** The payment it was before the app changed it, when that says it's no other. */
        val settled = before
            ?.takeIf { it.isSettled() && (it.textMark == posted.textMark || posted.namesTheShopOf(it)) }
            ?.let(::listed)

        /** The notification itself before the app changed it, not added by what it said then. */
        val open: Set<UUID> = setOfNotNull(before?.takeUnless { it.isSettled() }?.id)

        // The payments other apps told of that this can be.
        private val others = toldByOthers(near)

        private val copies = others.filterNot(::canBeAnother)

        /** The payment as another app told of it, that's in Nivy. */
        val booked = copies.firstOrNull { it.isInNivy() && !isTakenForAnother(it) }

        /** The payment as another app told of it, taken back. */
        val undone = copies.firstOrNull { it.outcome == Outcome.Undone }

        /** The payment as another app told of it, that wasn't added either. */
        val copyNotAdded = copies.firstOrNull {
            it.outcome == Outcome.NotAdded && (!it.isInNivy() || isTakenForAnother(it))
        }

        /** That one, when it was taken for a payment by hand, or planned, on another account than this is paid from. */
        val takenForAnother = copyNotAdded?.takeIf(::isTakenForAnother)

        /** The one it can be again, or not. */
        val repeated = near.filter { it.id !in open && it.saysTheSame(posted) }.minByOrNull { it.distanceTo(posted) }
            ?: before?.takeIf { it.isSettled() }
            ?: others.firstOrNull { (it.isInNivy() || it.outcome == Outcome.Undone) && canBeAnother(it) }
            ?: near.filter { it.app == posted.app && it.isAsMuchAs(posted) && it.isMinutesFrom(posted) }
                .filter { cardsAgree(it.money?.card, posted.money.card) && it.canBeAtShopOf(posted) }
                .firstOrNull { listed(it)?.isInNivy() == true }
            ?: toldByOthers(paidWithPayPal()).firstOrNull { it.isInNivy() && it.canBeAtShopOf(posted) }
            ?: earlier.filter { it.isFrom(posted) }
                .takeIf { its -> its.all { it.saysTheSame(posted) } }
                ?.minByOrNull { it.distanceTo(posted) }

        // Of the other apps' [these], each by the one that's listed, the closest first.
        private fun toldByOthers(these: List<Earlier>): List<Earlier> =
            these.filter { it.canBe(posted) }.sortedBy { it.distanceTo(posted) }
                .mapNotNull(::listed).distinct()
                .filter { payment -> toldOf(payment).all { canShare(it.app, posted.app) } }

        // What a bank's payment to PayPal can be for: PayPal takes from an account days later.
        private fun paidWithPayPal(): List<Earlier> {
            val toPayPal = posted.money.merchant.orEmpty().startsWith("paypal", ignoreCase = true)
            if (isWallet(posted.app) || !toPayPal) return emptyList()
            val before = (posted.time - PayPalTakesWithin)..posted.time
            return earlier.filter { it.app in PayWithOtherCards && it.time in before }
        }

        private fun listed(notification: Earlier): Earlier? =
            if (notification.outcome == Outcome.SamePayment) {
                earlier.find { it.id == notification.about }
            } else {
                notification
            }

        private fun toldOf(payment: Earlier): List<Earlier> =
            earlier.filter { it.id == payment.id || it.outcome == Outcome.SamePayment && it.about == payment.id }

        // Once another app told of the payment too, its shop can be in that one's words.
        private fun namesAnotherShop(before: Earlier): Boolean =
            toldOf(before).all { it.app == before.app } && !shopsAgree(before.money?.merchant, posted.money.merchant)

        // Whether the [payment], though of the same amount, can be another than this one.
        private fun canBeAnother(payment: Earlier): Boolean = isPaidFromAnother(payment) ||
            toldOf(payment).none { it.isMinutesFrom(posted) || it.canBeAtShopOf(posted) }

        // What isn't certain can be any account.
        private fun isPaidFromAnother(payment: Earlier): Boolean =
            certain != null && toldOf(payment).any { it.account != null && it.account != certain }

        // Whether the [payment] was taken for one by hand, or planned, on another account than this is paid from.
        private fun isTakenForAnother(payment: Earlier): Boolean =
            certain != null && payment.matchedOn != null && payment.matchedOn != certain
    }

    private fun notSpent(way: MoneyWay?): Why = when (way) {
        MoneyWay.Received -> Why.MoneyIn
        MoneyWay.Sent -> Why.SentToPerson
        MoneyWay.Cash -> Why.Cash
        else -> Why.Unread
    }

    private fun Earlier.distanceTo(posted: Handed): Duration = Duration.between(time, posted.time).abs()

    private fun Earlier.isMinutesFrom(posted: Handed) = distanceTo(posted) <= AFewMinutes

    private fun Earlier.isFrom(posted: Handed) = app == posted.app && keyMark == posted.keyMark

    private fun Earlier.saysTheSame(posted: Handed.Payment) =
        app == posted.app && textMark == posted.textMark && isAsMuchAs(posted)

    // The same amount, that went the same way as far as both say.
    private fun Earlier.isAsMuchAs(posted: Handed.Payment): Boolean {
        val way = money?.way
        return money.isOf(posted.money) && (way == null || posted.money.way == null || way == posted.money.way)
    }

    // The same amount, in either of the two currencies a payment abroad comes with.
    private fun Reading.Money?.isOf(other: Reading.Money): Boolean =
        this != null && amounts().any { its -> other.amounts().any(its::isSameAs) }

    private fun Reading.Money.amounts() = listOfNotNull(Counted(cents, currency), counterpart)

    // A name can be cut short: "NEGOZIO DI...".
    private fun shopsAgree(one: String?, other: String?) = one == null || other == null ||
        one.startsWith(other, ignoreCase = true) || other.startsWith(one, ignoreCase = true)

    // Whether it names the shop where it didn't [before], or where that cut the name short.
    private fun Handed.Payment.namesTheShopOf(before: Earlier): Boolean {
        val shop = money.merchant.orEmpty()
        val known = before.money?.merchant.orEmpty()
        return shop.length > known.length && shop.startsWith(known, ignoreCase = true)
    }

    // Whether both can be from one shop: either names none, one name is in the other, as "OVS" is in "OVS
    // MILANO", or they have 4 letters or digits in a row in common, as "Joe's Diner" and "JOES NYC 04" do.
    private fun Earlier.canBeAtShopOf(posted: Handed.Payment): Boolean {
        val (one, other) = listOf(money?.merchant, posted.money.merchant).map { name ->
            name?.takeUnless(::isPayApp).orEmpty().lowercase().filter(Char::isLetterOrDigit)
        }
        return one in other || other in one || one.windowed(LettersInCommon).any(other::contains)
    }

    // Whether another app's notification can tell of the same payment.
    private fun Earlier.canBe(posted: Handed.Payment): Boolean {
        val its = money ?: return false
        return canShare(app, posted.app) && its.isOf(posted.money) &&
            isSpent(its.way, app, beside = posted.app) && isSpent(posted.money.way, posted.app, beside = app) &&
            (cardsAgree(its.card, posted.money.card) || cardsCanDiffer(app, posted.app))
    }

    // One bank at most tells of a payment, and each wallet once.
    private fun canShare(one: String, other: String) = one != other && (isWallet(one) || isWallet(other))

    // What a wallet sends to a person is a payment like any other to the bank whose card it's taken from.
    private fun isSpent(way: MoneyWay?, app: String, beside: String) =
        way in MaybeSpent || way == MoneyWay.Sent && isWallet(app) && !isWallet(beside)

    // A card tells two payments apart only when both show one.
    private fun cardsAgree(one: String?, other: String?) = one == null || other == null || one == other

    // Another wallet shows Curve's own card, and Curve the one it pays with.
    private fun cardsCanDiffer(one: String, other: String) =
        isWallet(one) && isWallet(other) && setOf(one, other).any { it in PayWithOtherCards }

    private fun Earlier.isInNivy() = outcome == Outcome.Added || outcome == Outcome.NotAdded && why in Booked

    // An update says nothing new of it. Of one not added for another reason, it may.
    private fun Earlier.isSettled() = outcome != Outcome.NotAdded || why in Booked || why == Why.LikelyRepeat

    // How far apart a request to approve and its payment can be, or a bank's and a wallet's names for it.
    private val AFewMinutes = Duration.ofMinutes(10)

    private const val LettersInCommon = 4

    private val PayPalTakesWithin = Duration.ofDays(7)

    private val MaybeSpent = setOf(MoneyWay.Spent, null)

    // Not added, as it's in Nivy already.
    private val Booked = setOf(Why.AddedByHand, Why.Planned)
}

/** Whether [app] is a wallet, which tells of a payment beside the bank that makes it. */
internal fun isWallet(app: String): Boolean = app in PaymentNotificationReader.Wallets

/**
 * Whether [shop] is PayPal's own name or Curve's, alone or as a company's: a bank can give it to all that's paid
 * with them. "PAYPAL *ZALANDO" does name a shop.
 */
internal fun isPayApp(shop: String): Boolean = PayAppName.matches(shop)

private val PayAppName = Regex("""(paypal|curve)( \(?(europe|uk|ltd|inc)\b[^*]*)?""", RegexOption.IGNORE_CASE)

/** Why what isn't a payment wasn't added, or null for what isn't kept. */
internal fun NotPayment.asWhy(): Why? = when (this) {
    NotPayment.Hold -> Why.Hold
    NotPayment.Declined -> Why.Declined
    NotPayment.NoAmount -> Why.NoAmount
    NotPayment.Hidden -> Why.Hidden
    NotPayment.Code, NotPayment.LowBalance, NotPayment.NotYet, NotPayment.Summary, NotPayment.Offer,
    NotPayment.Other,
    -> null
}

package com.nivy.domain.notification

import com.nivy.base.model.AccountType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.TransactionId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.paymentreader.Counted
import com.nivy.paymentreader.Handed
import com.nivy.paymentreader.MoneyWay
import com.nivy.paymentreader.NotPayment
import com.nivy.paymentreader.PaymentNotificationReader
import com.nivy.paymentreader.Reading
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.UUID

class NotificationDecisionsTest {
    private val intesa = "test.bank.intesa"
    private val revolut = "test.bank.revolut"
    private val wallet = PaymentNotificationReader.GoogleWallet
    private val payPal = "com.paypal.android.p2pmobile"
    private val curve = "com.imaginecurve.curve.prd"
    private val euros = paysFrom("EUR")
    private val now = Instant.parse("2026-11-27T12:04:00Z")
    private val payment = Reading.Money(MoneyWay.Spent, 1250, "EUR", "CONAD", card = "1501")

    @Test
    fun `a payment is added`() {
        decide(posted(intesa)) shouldBe Decision.Keep(Outcome.Added)
    }

    @Test
    fun `what isn't money spent on its account isn't added, with why`() {
        decide(posted(intesa, payment.copy(way = MoneyWay.Received))) shouldBe notAdded(Why.MoneyIn)
        decide(posted(intesa, payment.copy(way = MoneyWay.Sent))) shouldBe notAdded(Why.SentToPerson)
        decide(posted(intesa, payment.copy(way = MoneyWay.Cash))) shouldBe notAdded(Why.Cash)
        decide(posted(intesa, payment.copy(way = null))) shouldBe notAdded(Why.Unread)
        decide(posted(intesa, payment.copy(currency = "$"))) shouldBe notAdded(Why.OtherCurrency)
        decide(posted(intesa), from = null) shouldBe notAdded(Why.NoAccount)
    }

    @Test
    fun `the same notification again, as when the reader starts, is skipped whatever became of it`() {
        val outcomes = listOf(
            earlier(intesa),
            earlier(intesa, outcome = Outcome.Undone),
            earlier(intesa, outcome = Outcome.NotAdded, why = Why.NoAccount),
            earlier(intesa, outcome = Outcome.SamePayment, about = UUID.randomUUID()),
            earlier(intesa, outcome = Outcome.NotAdded, why = Why.NoAmount).copy(money = null),
        )
        outcomes.forEach { first ->
            val again = posted(intesa, keyMark = first.keyMark, time = first.time)
            decide(again, first) shouldBe Decision.Skip
        }
        val refused = earlier(intesa, outcome = Outcome.NotAdded, why = Why.Declined).copy(money = null)
        NotificationDecisions.isKept(
            Handed.NotAdded(intesa, refused.time, refused.keyMark, NotPayment.Declined),
            listOf(refused),
        ) shouldBe true
    }

    @Test
    fun `an app's update of its notification, in the same words or to name the shop, is the same payment`() {
        val first = earlier(intesa, keyMark = 1, textMark = 7)
        decide(posted(intesa, keyMark = 1, textMark = 7), first) shouldBe same(first)
        listOf(null, "con", "CON").forEach { cutShort ->
            val nameless = earlier(intesa, payment.copy(merchant = cutShort), keyMark = 1)
            decide(posted(intesa, keyMark = 1), nameless) shouldBe same(nameless)
        }
        // Its update again, over an hour after the first but within one of the last.
        val second = earlier(intesa, keyMark = 1, textMark = 7, outcome = Outcome.SamePayment, about = first.id)
        decide(posted(intesa, keyMark = 1, textMark = 7), first.copy(time = now.minusSeconds(4000)), second)
            .shouldBe(same(first))
    }

    @Test
    fun `an app using its notification again for another amount or shop, or money the other way, tells of another`() {
        val first = earlier(intesa, keyMark = 1)
        listOf(payment.copy(cents = 990), payment.copy(merchant = "ATM MILANO")).forEach { other ->
            decide(posted(intesa, other, keyMark = 1), first) shouldBe Decision.Keep(Outcome.Added)
        }
        val received =
            earlier(intesa, payment.copy(way = MoneyWay.Received), 1, outcome = Outcome.NotAdded, why = Why.MoneyIn)
        decide(posted(intesa, keyMark = 1), received) shouldBe Decision.Keep(Outcome.Added)
        // As much as the first again, but it told of another in between.
        val nameless = earlier(intesa, payment.copy(merchant = null), keyMark = 1, time = now.minusSeconds(1200))
        val between = earlier(intesa, payment.copy(cents = 500), keyMark = 1, time = now.minusSeconds(600))
        decide(posted(intesa, keyMark = 1), nameless, between) shouldBe Decision.Keep(Outcome.Added)
    }

    @Test
    fun `an update in other words that names no shop can be the next payment, and is listed`() {
        val first = earlier(intesa, keyMark = 1)
        decide(posted(intesa, keyMark = 1), first) shouldBe notAdded(Why.LikelyRepeat, about = first)
        // Named by the wallet, which can call the shop otherwise.
        val copy = earlier(wallet, outcome = Outcome.SamePayment, about = first.id)
        decide(posted(intesa, payment.copy(merchant = "PAC 2000A"), keyMark = 1), first, copy) shouldBe
            notAdded(Why.LikelyRepeat, about = first)
    }

    @Test
    fun `an update that says enough to add the payment takes the place of the one that didn't`() {
        val unclear =
            earlier(intesa, payment.copy(way = null), keyMark = 1, outcome = Outcome.NotAdded, why = Why.Unread)
        decide(posted(intesa, keyMark = 1), unclear) shouldBe
            Decision.Keep(Outcome.Added, replaces = setOf(unclear.id))
        // One that still doesn't is listed once.
        decide(posted(intesa, payment.copy(way = null), keyMark = 1), unclear) shouldBe
            Decision.Keep(Outcome.NotAdded, Why.Unread, replaces = setOf(unclear.id))
    }

    @Test
    fun `the same words from the same app within the hour are a likely repeat, not added`() {
        val first = earlier(intesa, textMark = 7, time = now.minusSeconds(1800))
        decide(posted(intesa, textMark = 7), first) shouldBe notAdded(Why.LikelyRepeat, about = first)
        // Wallet posting its notification again, after it matched the bank's.
        val bank = earlier(intesa)
        val walletFirst = earlier(wallet, textMark = 7, outcome = Outcome.SamePayment, about = bank.id)
        decide(posted(wallet, textMark = 7), bank, walletFirst) shouldBe notAdded(Why.LikelyRepeat, about = walletFirst)
        // And a third time, over an hour after the first.
        val repeat = earlier(intesa, textMark = 7, outcome = Outcome.NotAdded, why = Why.LikelyRepeat)
        decide(posted(intesa, textMark = 7), first.copy(time = now.minusSeconds(4000)), repeat) shouldBe
            notAdded(Why.LikelyRepeat, about = repeat)
    }

    @Test
    fun `the same amount from the same app within ten minutes, in other words, is a likely repeat`() {
        // As a request to approve it is before the payment, a refusal before the second try, or an offer to split it.
        val first = earlier(intesa, time = now.minusSeconds(600))
        listOf("CONAD", "Conad Superstore", null).forEach { shop ->
            decide(posted(intesa, payment.copy(merchant = shop)), first) shouldBe
                notAdded(Why.LikelyRepeat, about = first)
        }
        // Whoever told of the payment first, or if it was planned.
        val walletFirst = earlier(wallet)
        val copy = earlier(intesa, outcome = Outcome.SamePayment, about = walletFirst.id)
        val planned = earlier(intesa, outcome = Outcome.NotAdded, why = Why.Planned)
        decide(posted(intesa), walletFirst, copy) shouldBe notAdded(Why.LikelyRepeat, about = copy)
        decide(posted(intesa), planned) shouldBe notAdded(Why.LikelyRepeat, about = planned)
    }

    @Test
    fun `it's another payment later than that, from another shop or card, or when the first isn't in Nivy`() {
        val first = earlier(intesa, time = now.minusSeconds(60))
        val others = listOf(
            first.copy(time = now.minusSeconds(610)),
            first.copy(outcome = Outcome.Undone),
            first.copy(outcome = Outcome.NotAdded, why = Why.Unread),
            earlier(revolut),
        )
        others.forEach { decide(posted(intesa), it) shouldBe Decision.Keep(Outcome.Added) }
        listOf(payment.copy(merchant = "ATM MILANO"), payment.copy(card = "2222")).forEach { other ->
            decide(posted(intesa, other), first) shouldBe Decision.Keep(Outcome.Added)
        }
    }

    @Test
    fun `two names can be one shop's when they share 4 letters in a row, or one is in the other`() {
        fun canBeOne(names: Pair<String, String>) = decide(
            posted(intesa, payment.copy(merchant = names.second)),
            earlier(intesa, payment.copy(merchant = names.first)),
        ) != Decision.Keep(Outcome.Added)

        listOf(
            "Joe's Diner" to "JOES NYC 04",
            "Best Buy" to "BESTBUY 077",
            "Q8" to "q8",
            "H & M" to "H&M",
            "OVS" to "OVS MILANO",
            "ENI 04512 MILANO" to "ENI",
            "PAYPAL" to "Spotify",
        ).filterNot(::canBeOne).shouldBeEmpty()
        listOf("ESSELUNGA" to "Q8 EASY", "IP" to "Q8", "BAR ROMA" to "ATM MILANO", "PAYPAL *IKEA" to "Spotify")
            .filter(::canBeOne).shouldBeEmpty()
    }

    @Test
    fun `the same words over an hour apart are two payments`() {
        val first = earlier(intesa, textMark = 7, time = now.minusSeconds(3700))
        decide(posted(intesa, textMark = 7), first) shouldBe Decision.Keep(Outcome.Added)
        // One read late, after one posted since.
        val since = earlier(intesa, textMark = 7, time = now.plusSeconds(3700))
        decide(posted(intesa, textMark = 7), since) shouldBe Decision.Keep(Outcome.Added)
    }

    @Test
    fun `a notification posted again hours later is listed, unless the app has one for all its payments`() {
        val first = earlier(intesa, keyMark = 1, textMark = 7, time = now.minusSeconds(40_000))
        val again = posted(intesa, keyMark = 1, textMark = 7)
        decide(again, first) shouldBe notAdded(Why.LikelyRepeat, about = first)
        decide(again, first.copy(outcome = Outcome.Undone)) shouldBe notAdded(Why.LikelyRepeat, about = first)
        val other = earlier(intesa, payment.copy(cents = 500), keyMark = 1, time = now.minusSeconds(20_000))
        decide(again, first, other) shouldBe Decision.Keep(Outcome.Added)
        // In other words, as with the time in them.
        decide(posted(intesa, keyMark = 1), first) shouldBe Decision.Keep(Outcome.Added)
    }

    @Test
    fun `a wallet and a bank telling of one payment within the hour tell of the same`() {
        val bank = earlier(intesa, time = now.minusSeconds(570))
        decide(posted(wallet), bank) shouldBe same(bank)
        // Wallet first, the bank after.
        val walletFirst = earlier(wallet, time = now.minusSeconds(60))
        decide(posted(intesa), walletFirst) shouldBe same(walletFirst)
        // The later one read first, as those still in the shade can be.
        val later = earlier(intesa, time = now.plusSeconds(570))
        decide(posted(wallet), later) shouldBe same(later)
    }

    @Test
    fun `a payment that a bank and two wallets tell of is the same, whichever comes when`() {
        val noCard = payment.copy(card = null)
        val told = listOf(intesa to payment, payPal to noCard, wallet to noCard)
        val orders = told.flatMap { first -> (told - first).map { listOf(first, it) + (told - first - it) } }
        orders.forEach { (first, second, third) ->
            val listed = earlier(first.first, first.second)
            val copy = earlier(second.first, second.second, outcome = Outcome.SamePayment, about = listed.id)
            decide(posted(second.first, second.second), listed) shouldBe same(listed)
            decide(posted(third.first, third.second), listed, copy) shouldBe same(listed)
            // Each has told of it: the next, over ten minutes later, is another payment.
            val last = earlier(third.first, third.second, outcome = Outcome.SamePayment, about = listed.id)
            told.forEach { (app, money) ->
                decide(posted(app, money, time = now.plusSeconds(600)), listed, copy, last) shouldBe
                    Decision.Keep(Outcome.Added)
            }
        }
    }

    @Test
    fun `Curve's own card in another wallet and the one it pays with are one payment, once Curve has told of it`() {
        val inWallet = payment.copy(card = "9876")
        val fromCurve = earlier(curve)
        decide(posted(wallet, inWallet), fromCurve) shouldBe same(fromCurve)
        val fromWallet = earlier(wallet, inWallet)
        val copy = earlier(curve, outcome = Outcome.SamePayment, about = fromWallet.id)
        decide(posted(intesa), fromWallet, copy) shouldBe same(fromWallet)
        // Without it, a card in a wallet and another at the bank are two payments, and so are two phone wallets'.
        decide(posted(intesa), fromWallet) shouldBe Decision.Keep(Outcome.Added)
        decide(posted(PaymentNotificationReader.SamsungWallet), fromWallet) shouldBe Decision.Keep(Outcome.Added)
    }

    @Test
    fun `money sent to a person with a wallet is the payment of the bank that's charged`() {
        val sent = payment.copy(way = MoneyWay.Sent, merchant = "Mario Rossi", card = null)
        val bank = earlier(intesa)
        decide(posted(payPal, sent), bank) shouldBe same(bank)
        val payPalFirst = earlier(payPal, sent, outcome = Outcome.NotAdded, why = Why.SentToPerson)
        decide(posted(intesa), payPalFirst) shouldBe Decision.Keep(Outcome.Added, replaces = setOf(payPalFirst.id))
        // Not another wallet's payment, nor what the bank sent.
        decide(posted(payPal, sent), earlier(wallet)) shouldBe notAdded(Why.SentToPerson)
        decide(posted(wallet), earlier(intesa, sent)) shouldBe Decision.Keep(Outcome.Added)
    }

    @Test
    fun `another app's payment from another account isn't the same for sure, and is listed`() {
        val bank = earlier(intesa, payment.copy(card = null)).copy(account = euros.account.id)
        val card = paysFrom("EUR")
        decide(posted(wallet), bank, from = card) shouldBe notAdded(Why.LikelyRepeat, about = bank)
        // Both are known only once a person has said.
        decide(posted(wallet), bank, from = card.copy(guessed = true)) shouldBe same(bank)
        // Nor is a wallet's own account, as its cards can be any bank's.
        decide(posted(wallet), bank, from = card.copy(ofWallet = true)) shouldBe same(bank)
        decide(posted(wallet), bank.copy(account = null), from = card) shouldBe same(bank)
        decide(posted(wallet), bank) shouldBe same(bank)
        // Nor does it take the place of one that wasn't added.
        val unclear = bank.copy(outcome = Outcome.NotAdded, why = Why.Unread)
        decide(posted(wallet), unclear, from = card) shouldBe Decision.Keep(Outcome.Added)
    }

    @Test
    fun `another app's payment at another shop, over ten minutes away, is listed`() {
        val bank = earlier(
            intesa,
            payment.copy(merchant = "ESSELUNGA", card = null),
            time = now.minusSeconds(1200),
        )
        val fuel = payment.copy(merchant = "Q8 EASY")
        decide(posted(wallet, fuel), bank) shouldBe notAdded(Why.LikelyRepeat, about = bank)
        // The bank's own notification of it comes then.
        val listed = earlier(wallet, fuel, outcome = Outcome.NotAdded, why = Why.LikelyRepeat)
        decide(posted(intesa, fuel), bank, listed) shouldBe
            Decision.Keep(Outcome.Added, replaces = setOf(listed.id))
        // Two apps can name one shop differently, but then they tell of it at about the same time.
        val justNow = bank.copy(time = now.minusSeconds(600))
        decide(posted(wallet, fuel), justNow) shouldBe same(justNow)
        listOf("Esselunga Milano", null).forEach { shop ->
            decide(posted(wallet, payment.copy(merchant = shop)), bank) shouldBe same(bank)
        }
        // Taken back, it can still be the same.
        val undone = bank.copy(outcome = Outcome.Undone)
        decide(posted(wallet, fuel), undone) shouldBe notAdded(Why.LikelyRepeat, about = undone)
    }

    @Test
    fun `what PayPal takes from a bank account days later is listed, until the bank has told of it`() {
        val twoDaysAgo = now.minus(Duration.ofDays(2))
        val shoes = earlier(payPal, payment.copy(merchant = "Zalando", card = null), time = twoDaysAgo)
        val debit = payment.copy(merchant = "PAYPAL EUROPE", card = null)
        listOf(debit, debit.copy(merchant = "PAYPAL *ZALANDO")).forEach { taken ->
            decide(posted(intesa, taken), shoes) shouldBe notAdded(Why.LikelyRepeat, about = shoes)
        }
        decide(posted(intesa, debit.copy(merchant = "PAYPAL *IKEA")), shoes) shouldBe Decision.Keep(Outcome.Added)

        val copy = earlier(intesa, time = twoDaysAgo, outcome = Outcome.SamePayment, about = shoes.id)
        decide(posted(intesa, debit), shoes, copy) shouldBe Decision.Keep(Outcome.Added)
        decide(posted(intesa, debit), shoes.copy(time = now.minus(Duration.ofDays(8)))) shouldBe
            Decision.Keep(Outcome.Added)
        decide(posted(intesa, debit.copy(merchant = "Zalando")), shoes) shouldBe Decision.Keep(Outcome.Added)
        decide(posted(intesa, debit), shoes.copy(app = wallet)) shouldBe Decision.Keep(Outcome.Added)
    }

    @Test
    fun `a payment abroad is the same in either of its currencies`() {
        val both = payment.copy(cents = 5000, currency = "$", counterpart = Counted(4710, "EUR"))
        val inDollars = payment.copy(cents = 5000, currency = "$")
        val bank = earlier(intesa, both.inCurrency("EUR"))
        // The bank's was added in euros, and the wallet's has only dollars, by their sign or their code.
        listOf(both, inDollars, inDollars.copy(currency = "USD")).forEach { money ->
            decide(posted(wallet, money), bank) shouldBe same(bank)
        }
        decide(posted(wallet, inDollars.copy(currency = "GBP")), bank) shouldBe notAdded(Why.OtherCurrency)
        val walletInDollars = earlier(wallet, inDollars, outcome = Outcome.NotAdded, why = Why.OtherCurrency)
        decide(posted(intesa, both.inCurrency("EUR")), walletInDollars) shouldBe
            Decision.Keep(Outcome.Added, replaces = setOf(walletInDollars.id))
        decide(posted(intesa, inDollars.copy(currency = "USD")), walletInDollars, from = paysFrom("USD"))
            .shouldBe(Decision.Keep(Outcome.Added, replaces = setOf(walletInDollars.id)))
    }

    @Test
    fun `a card number tells payments apart only when both show one`() {
        val otherCard = earlier(intesa, payment.copy(card = "7733"))
        decide(posted(wallet), otherCard) shouldBe Decision.Keep(Outcome.Added)
        val noCard = earlier(revolut, payment.copy(card = null))
        decide(posted(wallet), noCard) shouldBe same(noCard)
    }

    @Test
    fun `a payment the wallet already matched isn't matched again, and the closest in time is`() {
        val older = earlier(intesa, time = now.minusSeconds(3000))
        val newer = earlier(revolut, time = now.minusSeconds(600))
        decide(posted(wallet), older, newer) shouldBe same(newer)
        val matched =
            earlier(wallet, time = now.minusSeconds(610), outcome = Outcome.SamePayment, about = newer.id)
        decide(posted(wallet), older, newer, matched) shouldBe same(older)
        val both = earlier(wallet, time = now.minusSeconds(610), outcome = Outcome.SamePayment, about = older.id)
        decide(posted(wallet), older, newer, matched, both) shouldBe Decision.Keep(Outcome.Added)
    }

    @Test
    fun `a wallet's payment isn't the money a bank received`() {
        val received = earlier(intesa, payment.copy(way = MoneyWay.Received))
        decide(posted(wallet), received) shouldBe Decision.Keep(Outcome.Added)
    }

    @Test
    fun `two banks' notifications are never the same payment, nor are payments over an hour apart`() {
        decide(posted(intesa), earlier(revolut)) shouldBe Decision.Keep(Outcome.Added)
        val walletLongAgo = earlier(wallet, time = now.minusSeconds(3700))
        decide(posted(intesa), walletLongAgo) shouldBe Decision.Keep(Outcome.Added)
    }

    @Test
    fun `an undone payment keeps its update and the other app's copy out`() {
        val undone = earlier(intesa, keyMark = 1, textMark = 7, outcome = Outcome.Undone)
        decide(posted(intesa, keyMark = 1, textMark = 7), undone) shouldBe same(undone)
        decide(posted(wallet), undone) shouldBe same(undone)
    }

    @Test
    fun `the same words again after an undone payment can be the next one, and are listed`() {
        val undone = earlier(intesa, textMark = 7, outcome = Outcome.Undone)
        decide(posted(intesa, textMark = 7), undone) shouldBe notAdded(Why.LikelyRepeat, about = undone)
        // The other app's copy again, matched with it before it was undone.
        val copy = earlier(wallet, textMark = 8, outcome = Outcome.SamePayment, about = undone.id)
        decide(posted(wallet, textMark = 8), undone, copy) shouldBe notAdded(Why.LikelyRepeat, about = copy)
    }

    @Test
    fun `another payment of the amount of one undone is added`() {
        val undone = earlier(intesa, outcome = Outcome.Undone)
        val copy = earlier(wallet, outcome = Outcome.SamePayment, about = undone.id)
        decide(posted(intesa), undone, copy) shouldBe Decision.Keep(Outcome.Added)
        decide(posted(wallet), undone, copy) shouldBe Decision.Keep(Outcome.Added)
    }

    @Test
    fun `one entered by hand, or planned, isn't added, and its other app's copy isn't either`() {
        val byHand = InNivy(TransactionId(UUID.randomUUID()), Why.AddedByHand)
        decide(posted(intesa), inNivy = byHand) shouldBe
            Decision.Keep(Outcome.NotAdded, Why.AddedByHand, matches = byHand.transaction)
        listOf(Why.AddedByHand, Why.Planned).forEach { why ->
            val bank = earlier(intesa, outcome = Outcome.NotAdded, why = why)
            decide(posted(wallet), bank) shouldBe same(bank)
        }
    }

    @Test
    fun `money received isn't the payment entered by hand`() {
        val byHand = InNivy(TransactionId(UUID.randomUUID()), Why.AddedByHand)
        decide(posted(intesa, payment.copy(way = MoneyWay.Received)), inNivy = byHand) shouldBe notAdded(Why.MoneyIn)
    }

    @Test
    fun `a payment neither app could add is listed once, until one can`() {
        val bank = earlier(intesa, outcome = Outcome.NotAdded, why = Why.NoAccount)
        decide(posted(wallet), bank, from = null) shouldBe same(bank)
        decide(posted(wallet), bank) shouldBe Decision.Keep(Outcome.Added, replaces = setOf(bank.id))
        // Both told of it twice in the same words.
        val bankAgain = earlier(intesa, outcome = Outcome.NotAdded, why = Why.LikelyRepeat)
        val first = earlier(intesa)
        val walletFirst = earlier(wallet, textMark = 7, outcome = Outcome.SamePayment, about = first.id)
        decide(posted(wallet, textMark = 7), first, walletFirst, bankAgain) shouldBe same(bankAgain)
    }

    private fun decide(
        posted: Handed.Payment,
        vararg earlier: Earlier,
        from: PaysFrom? = euros,
        inNivy: InNivy? = null,
    ) = NotificationDecisions.decide(posted, from, earlier.toList(), inNivy)

    private fun paysFrom(currency: String) = PaysFrom(
        account = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Account"),
            asset = AssetCode.unsafe(currency),
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.entries.first(),
            archived = false,
            orderNum = 0.0,
        ),
        creditCard = null,
        guessed = false,
    )

    private fun same(earlier: Earlier) = Decision.Keep(Outcome.SamePayment, about = earlier.id)

    private fun notAdded(why: Why, about: Earlier? = null) = Decision.Keep(Outcome.NotAdded, why, about?.id)

    // Each has a key and words of its own, unless given.
    private var marks = 100

    private fun posted(
        app: String,
        money: Reading.Money = payment,
        keyMark: Int = marks++,
        textMark: Int = marks++,
        time: Instant = now,
    ) = Handed.Payment(app, time, keyMark, textMark, money)

    private fun earlier(
        app: String,
        money: Reading.Money = payment,
        keyMark: Int = marks++,
        textMark: Int = marks++,
        time: Instant = now.minusSeconds(120),
        outcome: Outcome = Outcome.Added,
        why: Why? = null,
        about: UUID? = null,
    ) = Earlier(
        id = UUID.randomUUID(),
        app = app,
        time = time,
        keyMark = keyMark,
        textMark = textMark,
        money = money,
        account = null,
        outcome = outcome,
        why = why,
        about = about,
    )
}

package com.nivy.paymentreader

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import org.junit.Test
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class PaymentWatchTest {
    private val now = Instant.parse("2026-12-24T17:41:00Z")
    private val hiddenText = "Sensitive notification content hidden"
    private val phone = FakePhone()
    private val main = FakeMain()
    private val waits = mutableListOf<Pair<Duration, () -> Unit>>()
    private val watch = PaymentWatch(OwnApp, phone, main) { wait, what -> waits += wait to what }

    @Test
    fun `it says it's listening once it knows the apps, then reads what they still have in the shade`() {
        phone.shown = listOf(notification(), notification(app = "test.chat"), notification(app = "test.wallet"))
        main.apps = mapOf(Bank to "Bank", "test.wallet" to null)

        watch.askApps()

        main.listened shouldBe 1
        phone.asked shouldContainExactly listOf(phone.shown[0].key, phone.shown[2].key)
        main.handed.map { it.app } shouldContainExactly listOf(Bank, "test.wallet")
    }

    @Test
    fun `with nothing of theirs in the shade, it asks Android for no notification`() {
        phone.shown = listOf(notification(app = "test.chat"))

        watch.askApps()

        phone.asked.shouldBeEmpty()
        main.listened shouldBe 1
    }

    @Test
    fun `without any app chosen it stops listening`() {
        phone.shown = listOf(notification())
        main.apps = emptyMap()

        watch.askApps()

        phone.stopped shouldBe true
        main.listened shouldBe 0
        phone.asked.shouldBeEmpty()
    }

    @Test
    fun `turned on again as it stops, it says nothing and asks Android to be connected again`() {
        phone.shown = listOf(notification())
        main.apps = emptyMap()
        watch.askApps()
        phone.askedAgain shouldBe 0

        main.apps = mapOf(Bank to "Bank")
        watch.askApps()
        watch.ping()

        phone.askedAgain shouldBe 2
        main.listened shouldBe 0
        main.handed.shouldBeEmpty()
    }

    @Test
    fun `no answer isn't no apps - it asks again, later and later, and reads nothing meanwhile`() {
        phone.shown = listOf(notification())
        main.apps = null

        watch.askApps()
        repeat(5) { tryAgain() }
        watch.posted(untouched(Bank))

        waits.map { it.first } shouldContainExactly
            listOf(2.seconds, 10.seconds, 1.minutes, 5.minutes, 5.minutes, 5.minutes)
        phone.stopped shouldBe false
        main.handed.shouldBeEmpty()

        main.apps = mapOf(Bank to "Bank")
        tryAgain()

        main.handed shouldHaveSize 1
    }

    @Test
    fun `asked whether it's listening, it says so, or first asks for the apps it doesn't know`() {
        watch.ping()
        main.asked shouldBe 1
        main.listened shouldBe 1

        watch.ping()
        main.asked shouldBe 1
        main.listened shouldBe 2
    }

    @Test
    fun `nothing of an app that isn't chosen is looked at`() {
        watch.askApps()

        watch.posted(untouched("test.chat"))

        main.heard.shouldBeEmpty()
        main.handed.shouldBeEmpty()
    }

    @Test
    fun `an app that's no longer chosen isn't read any more`() {
        watch.askApps()
        main.apps = mapOf("test.wallet" to "Wallet")
        watch.askApps()

        watch.posted(untouched(Bank))

        main.handed.shouldBeEmpty()
    }

    @Test
    fun `ongoing notifications, groups' summaries and conversations aren't read`() {
        watch.askApps()

        watch.posted(notification(single = false))

        main.heard.shouldBeEmpty()
        main.handed.shouldBeEmpty()
    }

    @Test
    fun `a payment is handed over without the title or the text`() {
        watch.askApps()

        watch.posted(notification(title = "Una spesa", text = "Hai pagato 12,50 € presso CONAD. Saldo 90,10 €"))

        main.heard shouldContainExactly listOf(now)
        val handed = main.handed.single()
        handed.shouldBeInstanceOf<Handed.Payment>()
        handed.money shouldBe Reading.Money(MoneyWay.Spent, 1250, "EUR", "CONAD", card = null)
        listOf("Una spesa", "Hai pagato", "Saldo", "90").forEach { handed.toString() shouldNotContain it }
    }

    @Test
    fun `money that came in and refusals are handed over, codes, offers and news never are`() {
        watch.askApps()

        listOf(
            "Il tuo codice OTP è 123456",
            "Codice 482913 per autorizzare il pagamento di 23,99 €",
            "Acquista ora a 9,99 €",
            "Questa settimana hai speso 230,50 €",
            "Hai ricevuto un nuovo documento",
            "Operazione autorizzata di 0,00 €",
        ).forEach { watch.posted(notification(text = it)) }
        main.handed.shouldBeEmpty()
        main.heard shouldHaveSize 6

        watch.posted(notification(text = "Hai ricevuto 20 € da Mario Rossi"))
        watch.posted(notification(text = "Pagamento rifiutato: 12,50 € presso CONAD"))
        val (received, refused) = main.handed
        received.shouldBeInstanceOf<Handed.Payment>().money.way shouldBe MoneyWay.Received
        refused.shouldBeInstanceOf<Handed.NotAdded>().why shouldBe NotPayment.Declined
    }

    @Test
    fun `a payment to confirm isn't handed over, nor is its code as the shop's name`() {
        watch.askApps()

        listOf(
            "Codice di sicurezza 482913" to "Pagamento online di 50,00 EUR con la carta *1234",
            "OTP 482913" to "Pagamento online di 50,00 EUR con la carta *1234",
            null to "Per autorizzare il pagamento di 50,00 EUR presso AMAZON inserisci il codice 482913",
            null to "To authorise your payment of £50.00 at AMAZON use passcode 482913",
            null to "Acquisto online di 23,90 EUR presso AMAZON codice OTP 123456",
            null to "Autorizza l'operazione di 50,00 EUR presso AMAZON",
        ).forEach { (title, text) -> watch.posted(notification(title = title, text = text)) }

        main.handed.shouldBeEmpty()
    }

    @Test
    fun `what Android hid is told as hidden, even when the long text is still there`() {
        watch.askApps()

        watch.posted(notification(text = hiddenText, longText = "Hai pagato 12,50 €. Codice 482913"))

        main.handed.single() shouldBe
            Handed.NotAdded(Bank, now, keyMark = "0|test.bank|1|null|10001".hashCode(), why = NotPayment.Hidden)
    }

    @Test
    fun `a text it fails on is told as a payment without an amount, and the others are still read`() {
        val broken = object : Posted by notification(key = "0|test.bank|2|null|10001") {
            override val text get() = error("A text it can't read")
        }
        phone.shown = listOf(broken, notification())

        watch.askApps()

        val (failed, read) = main.handed
        failed shouldBe Handed.NotAdded(Bank, now, keyMark = broken.key.hashCode(), why = NotPayment.NoAmount)
        read.shouldBeInstanceOf<Handed.Payment>().money.cents shouldBe 1250
    }

    @Test
    fun `it reads the long text, else the text, else the lines`() {
        watch.askApps()

        watch.posted(notification(text = "Hai pagato 1 €", longText = "Hai pagato 2 €", lines = "Hai pagato 3 €"))
        watch.posted(notification(text = "Hai pagato 1 €", longText = "", lines = "Hai pagato 3 €"))
        watch.posted(notification(text = null, longText = null, lines = "Hai pagato 3 €"))

        main.payments().map { it.money.cents } shouldContainExactly listOf(200L, 100L, 300L)
    }

    @Test
    fun `the marks tell the same notification and the same text again, in 16 bits`() {
        watch.askApps()
        watch.posted(notification(text = "Hai pagato 12,50 € presso CONAD"))
        watch.posted(notification(text = "Hai pagato  12,50\u00A0€ presso CONAD ", key = "0|test.bank|2|null|10001"))
        watch.posted(notification(text = "Hai pagato 12,50 € presso COOP"))

        val (first, again, other) = main.payments()
        again.textMark shouldBe first.textMark
        again.keyMark shouldNotBe first.keyMark
        other.textMark shouldNotBe first.textMark
        other.keyMark shouldBe first.keyMark
        // Worked out apart, the first 4 hex digits: printf '\nHai pagato 12,50 € presso CONAD' | sha256sum
        first.textMark shouldBe TextMark
    }

    @Test
    fun `Nivy's own notification is read only when it's the one to try it out`() {
        watch.askApps()

        watch.posted(notification(app = OwnApp, tag = "reminder"))
        main.handed.shouldBeEmpty()

        watch.posted(notification(app = OwnApp, tag = Handover.TestTag, text = "You paid 1.00 EUR at Test Shop"))
        val handed = main.handed.single()
        handed.app shouldBe OwnApp
        handed.shouldBeInstanceOf<Handed.Payment>().money shouldBe
            Reading.Money(MoneyWay.Spent, 100, "EUR", "Test Shop", card = null)
        // Only the chosen apps' count as heard.
        main.heard.shouldBeEmpty()
    }

    @Test
    fun `what isn't answered is handed over again, a few times`() {
        watch.askApps()
        main.answers = false

        watch.posted(notification())
        tryAgain()
        main.answers = true
        tryAgain()
        main.handed shouldHaveSize 3
        waits.map { it.first } shouldContainExactly listOf(2.seconds, 10.seconds)

        main.answers = false
        waits.clear()
        watch.posted(notification())
        repeat(4) { tryAgain() }
        main.handed shouldHaveSize 8
        waits.map { it.first } shouldContainExactly listOf(2.seconds, 10.seconds, 1.minutes, 5.minutes)
    }

    private fun tryAgain() = waits.last().second()

    private fun notification(
        app: String = Bank,
        text: String? = "Hai pagato 12,50 € presso CONAD",
        title: String? = null,
        longText: String? = null,
        lines: String? = null,
        tag: String? = null,
        single: Boolean = true,
        key: String = "0|$app|1|$tag|10001",
    ) = object : Posted {
        override val app = app
        override val tag = tag
        override val key = key
        override val time = now
        override val single = single
        override val title = title
        override val text = text
        override val longText = longText
        override val lines = lines
    }

    // Anything but its app and its tag fails the test.
    private fun untouched(app: String): Posted = mockk {
        every { this@mockk.app } returns app
        every { tag } returns null
    }

    private inner class FakePhone : Shade {
        var shown = emptyList<Posted>()
        val asked = mutableListOf<String>()
        var stopped = false
        var askedAgain = 0

        override fun keys() = shown.map { it.key }
        override fun posted(keys: List<String>): List<Posted> {
            asked += keys
            return shown.filter { it.key in keys }
        }
        override fun hiddenText() = hiddenText
        override fun stopListening() {
            stopped = true
        }
        override fun listenAgain() {
            askedAgain++
        }
    }

    private class FakeMain : MainProcess {
        var apps: Map<String, String?>? = mapOf(Bank to "Bank")
        var answers = true
        var asked = 0
        var listened = 0
        val heard = mutableListOf<Instant>()
        val handed = mutableListOf<Handed>()

        fun payments() = handed.filterIsInstance<Handed.Payment>()

        override fun apps() = apps.also { asked++ }
        override fun listening() {
            listened++
        }
        override fun heard(time: Instant) {
            heard += time
        }
        override fun hand(handed: Handed): Boolean {
            this.handed += handed
            return answers
        }
    }

    private companion object {
        const val OwnApp = "com.nivy.test"
        const val Bank = "test.bank"
        const val TextMark = 42_997
    }
}

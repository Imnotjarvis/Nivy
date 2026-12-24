package com.nivy.paymentnotifications

import android.os.Bundle
import com.nivy.domain.notification.CapturePaymentNotificationUseCase
import com.nivy.domain.notification.PaymentAdded
import com.nivy.domain.notification.PaymentReader
import com.nivy.paymentreader.Handed
import com.nivy.paymentreader.Handover
import com.nivy.paymentreader.MoneyWay
import com.nivy.paymentreader.NotPayment
import com.nivy.paymentreader.Reading
import com.nivy.ui.testing.measuringPaparazzi
import io.kotest.assertions.withClue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import timber.log.Timber
import java.time.Instant

class HandoverAnswersTest {
    // For Android's own Bundle.
    @get:Rule
    val paparazzi = measuringPaparazzi {}

    private val reader = mockk<PaymentReader>(relaxed = true)
    private val capture = mockk<CapturePaymentNotificationUseCase>()
    private val notification = mockk<PaymentAddedNotification>(relaxed = true)
    private val tryItOut = mockk<TryItOut>(relaxed = true)
    private val phone = FakePaymentsOnPhone()
    private val answers = HandoverAnswers(reader, capture, notification, tryItOut, phone)
    private val added = mockk<PaymentAdded>()

    // All that goes to the phone's log.
    private val logged = StringBuilder()
    private val log = object : Timber.Tree() {
        override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
            logged.append(tag).append(message).append(t?.stackTraceToString()).append('\n')
        }
    }

    @Before
    fun setUp() {
        Timber.plant(log)
        coEvery { capture.capture(any()) } returns null
    }

    @After
    fun tearDown() = Timber.uproot(log)

    // ---- Payments

    @Test
    fun `a payment handed over is added, told, and counted by the widget, before it's answered`() = runTest {
        // given
        coEvery { capture.capture(any()) } returns added

        // when
        val answer = answers.answer(Handover.Hand, payment())

        // then
        answer.shouldNotBeNull()
        coVerifyOrder {
            capture.capture(Payment)
            notification.tell(added)
        }
        phone.widgetDrawn shouldBe 1
    }

    @Test
    fun `one that says nothing to the person still counts in the widget`() = runTest {
        // when
        answers.answer(Handover.Hand, payment()).shouldNotBeNull()

        // then
        coVerify(exactly = 0) { notification.tell(any()) }
        phone.widgetDrawn shouldBe 1
    }

    @Test
    fun `one that isn't a payment is kept, and moves no money`() = runTest {
        // when
        answers.answer(Handover.Hand, notAdded()).shouldNotBeNull()

        // then
        coVerify { capture.capture(Handed.NotAdded(Bank, Time, keyMark = 7, why = NotPayment.Declined)) }
        phone.widgetDrawn shouldBe 0
    }

    @Test
    fun `one that can't be kept isn't answered, to be handed over again`() = runTest {
        // given
        coEvery { capture.capture(any()) } throws IllegalStateException("Disk full")

        // then
        answers.answer(Handover.Hand, payment()).shouldBeNull()
    }

    @Test
    fun `one that's added but can't be told is answered`() = runTest {
        // given
        coEvery { capture.capture(any()) } returns added
        coEvery { notification.tell(any()) } throws SecurityException("Not allowed")

        // then
        answers.answer(Handover.Hand, payment()).shouldNotBeNull()
    }

    @Test
    fun `one that can't be read is answered, as it never could be`() = runTest {
        // when
        answers.answer(Handover.Hand, null).shouldNotBeNull()
        answers.answer(Handover.Hand, Bundle()).shouldNotBeNull()
        answers.answer(Handover.Hand, payment().apply { putLong("cents", 0) }).shouldNotBeNull()
        answers.answer("anything else", payment()).shouldNotBeNull().keySet() shouldBe emptySet()

        // then
        coVerify(exactly = 0) { capture.capture(any()) }
    }

    // ---- Trying it out

    @Test
    fun `Nivy's own made-up payment is never added`() = runTest {
        // given
        val madeUp = payment().apply {
            putString("app", phone.ownApp)
            putBoolean("test", true)
        }

        // when
        answers.answer(Handover.Hand, madeUp).shouldNotBeNull()

        // then
        verify(exactly = 1) { tryItOut.handedOver(Payment.copy(app = phone.ownApp)) }
        coVerify(exactly = 0) { capture.capture(any()) }
        phone.widgetDrawn shouldBe 0
    }

    @Test
    fun `another app's can't be the made-up one, nor is it added`() = runTest {
        // when
        answers.answer(Handover.Hand, payment().apply { putBoolean("test", true) }).shouldNotBeNull()

        // then
        verify(exactly = 0) { tryItOut.handedOver(any()) }
        coVerify(exactly = 0) { capture.capture(any()) }
    }

    // ---- What else the reader asks and says

    @Test
    fun `it's told the chosen apps with their names, and none only when there are none`() = runTest {
        // given
        coEvery { reader.chosenApps() } returns mapOf(Bank to "Bank", "test.wallet" to null)

        // when
        val answer = answers.answer(Handover.Apps, null).shouldNotBeNull()

        // then
        answer.keySet() shouldBe setOf(Bank, "test.wallet")
        answer.getString(Bank) shouldBe "Bank"

        // when
        coEvery { reader.chosenApps() } returns emptyMap()

        // then
        answers.answer(Handover.Apps, null).shouldNotBeNull().keySet() shouldBe emptySet()

        // when
        coEvery { reader.chosenApps() } throws IllegalStateException("Can't be read")

        // then
        answers.answer(Handover.Apps, null).shouldBeNull()
    }

    @Test
    fun `it says that it's listening, and when it heard from an app`() = runTest {
        // when
        answers.answer(Handover.Listening, null).shouldNotBeNull()
        answers.answer(Handover.Heard, Bundle().apply { putLong("time", Time.toEpochMilli()) }).shouldNotBeNull()
        answers.answer(Handover.Heard, Bundle()).shouldNotBeNull()

        // then
        verify(exactly = 1) { reader.saysListening() }
        coVerify(exactly = 1) { reader.heard(any()) }
        coVerify { reader.heard(Time) }
    }

    // ---- The phone's log

    @Test
    fun `a failure is logged without a word of the payment`() = runTest {
        // given: failures that say it all
        val said = "12.50 EUR at Esselunga, card 1501, from $Bank"
        coEvery { capture.capture(any()) } throws IllegalStateException(said, IllegalArgumentException(said))

        // when
        answers.answer(Handover.Hand, payment()).shouldBeNull()
        coEvery { capture.capture(any()) } returns added
        coEvery { notification.tell(any()) } throws SecurityException(said)
        answers.answer(Handover.Hand, payment()).shouldNotBeNull()

        // then
        logged.lines().count { "failed" in it } shouldBe 2
        listOf("12", "EUR", "Esselunga", "1501", Bank).forEach { part ->
            withClue(part) { logged.toString() shouldNotContain part }
        }
    }

    // ----

    private companion object {
        const val Bank = "test.bank"
        val Time: Instant = Instant.parse("2026-12-24T17:41:05.123Z")
        val Payment = Handed.Payment(
            app = Bank,
            time = Time,
            keyMark = 7,
            textMark = 9,
            money = Reading.Money(
                way = MoneyWay.Spent,
                cents = 1250,
                currency = "EUR",
                merchant = "Esselunga",
                card = "1501",
            ),
        )

        // As the reader writes them.
        fun payment() = handed().apply {
            putInt("textMark", 9)
            putLong("cents", 1250)
            putString("currency", "EUR")
            putString("way", "Spent")
            putString("shop", "Esselunga")
            putString("card", "1501")
        }

        fun notAdded() = handed().apply { putString("why", "Declined") }

        private fun handed() = Bundle().apply {
            putString("app", Bank)
            putLong("time", Time.toEpochMilli())
            putLong("keyMark", 7)
            putBoolean("test", false)
        }
    }
}

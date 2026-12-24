package com.nivy.paymentnotifications

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.resource.AndroidResourceProvider
import com.nivy.data.preferences.AppPreferences
import com.nivy.domain.notification.PaymentReader
import com.nivy.paymentreader.Counted
import com.nivy.paymentreader.Handed
import com.nivy.paymentreader.MoneyWay
import com.nivy.paymentreader.NotPayment
import com.nivy.paymentreader.NotificationText
import com.nivy.paymentreader.PaymentNotificationReader
import com.nivy.paymentreader.Reading
import com.nivy.paymentreader.inCents
import com.nivy.ui.R
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.withClue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class TryItOutTest {
    // For the app's words.
    @get:Rule
    val paparazzi = measuringPaparazzi {}

    private var format = NumberDisplayFormat.POINT
    private val phone = FakePaymentsOnPhone()
    private val reader = mockk<PaymentReader> { coEvery { isListening() } returns true }
    private val preferences = mockk<AppPreferences> { every { numberFormat } answers { flowOf(format) } }
    private val words by lazy { AndroidResourceProvider(paparazzi.context) }
    private val tryItOut by lazy { TryItOut(reader, phone, preferences, words) }

    @After
    fun tearDown() {
        AppNumberFormat.phoneLanguage = Locale::getDefault
    }

    // ---- What it posts

    @Test
    fun `it reads as the made-up payment, in every format and language numbers are written in`() = runTest {
        // given
        val written = mutableSetOf<String>()
        val languages = listOf("en", "it", "de-CH", "fr", "sv", "ar-EG", "fa", "mr", "bn", "my", "ne")

        assertSoftly {
            for (language in languages) for (chosen in NumberDisplayFormat.entries) {
                AppNumberFormat.phoneLanguage = { Locale.forLanguageTag(language) }
                format = chosen
                phone.onMadeUp = { written += phone.madeUp.orEmpty().replace('\u00A0', ' ') }

                // when
                tryOnce { tryItOut.handedOver(handedOver(read())) }

                // then
                withClue("$language, $chosen: ${read()}") { tryItOut.state.value shouldBe TryIt.Read }
            }
        }
        written shouldBe setOf(
            "Made-up payment\nYou paid 1.00 EUR at Test Shop",
            "Made-up payment\nYou paid 1,00 EUR at Test Shop",
        )
    }

    // ---- How it goes

    @Test
    fun `nothing is posted without Android's permission to`() = runTest {
        // given
        phone.showsThem = false

        // when
        tryItOut.run()

        // then
        tryItOut.state.value shouldBe TryIt.NeedsPermission
        phone.madeUpShown shouldBe 0
        coVerify(exactly = 0) { reader.isListening() }
    }

    @Test
    fun `nothing is posted before the reader is listening, as it would never read it`() = runTest {
        // given
        coEvery { reader.isListening() } coAnswers {
            delay(6_000)
            false
        }

        // when
        val trying = launch { tryItOut.run() }
        runCurrent()

        // then
        tryItOut.state.value shouldBe TryIt.Waiting

        // when
        trying.join()

        // then
        tryItOut.state.value shouldBe TryIt.NotHeard
        phone.madeUpShown shouldBe 0
    }

    @Test
    fun `it waits 10 seconds for it to come back, and takes it away either way`() = runTest {
        // when
        val trying = launch { tryItOut.run() }
        runCurrent()

        // then
        tryItOut.state.value shouldBe TryIt.Waiting
        phone.madeUp shouldBe "Made-up payment\nYou paid 1.00\u00A0EUR at Test Shop"

        // when
        advanceTimeBy(9_999)
        runCurrent()

        // then
        tryItOut.state.value shouldBe TryIt.Waiting

        // when
        trying.join()

        // then
        currentTime shouldBe 10_000
        tryItOut.state.value shouldBe TryIt.NotHeard
        phone.madeUp.shouldBeNull()

        // when: tried again, and it comes back
        tryOnce { tryItOut.handedOver(handedOver(madeUp)) }

        // then
        tryItOut.state.value shouldBe TryIt.Read
        phone.madeUp.shouldBeNull()
    }

    @Test
    fun `one that reads as anything but the made-up payment isn't it`() = runTest {
        // given
        val others = listOf(
            madeUp.copy(way = null, merchant = null),
            madeUp.copy(way = MoneyWay.Received),
            madeUp.copy(cents = 10_000),
            madeUp.copy(currency = "USD"),
            madeUp.copy(merchant = "Test"),
            madeUp.copy(card = "1501"),
            madeUp.copy(counterpart = Counted(110, "USD")),
        ).map(::handedOver) + Handed.NotAdded(phone.ownApp, Instant.EPOCH, 0, NotPayment.Hidden)

        // when
        tryOnce { others.forEach(tryItOut::handedOver) }

        // then
        tryItOut.state.value shouldBe TryIt.NotHeard
    }

    @Test
    fun `one that came back before isn't this one`() = runTest {
        // given
        tryItOut.handedOver(handedOver(madeUp))

        // when
        tryItOut.run()

        // then
        tryItOut.state.value shouldBe TryIt.NotHeard
    }

    @Test
    fun `a second tap posts nothing more while it waits`() = runTest {
        // when
        val trying = launch { tryItOut.run() }
        runCurrent()
        tryItOut.run()

        // then
        tryItOut.state.value shouldBe TryIt.Waiting
        phone.madeUpShown shouldBe 1
        trying.join()
    }

    @Test
    fun `the page left while it waits, it's taken away and can be tried again`() = runTest {
        // given
        val trying = launch { tryItOut.run() }
        runCurrent()

        // when
        trying.cancel()
        runCurrent()

        // then
        phone.madeUp.shouldBeNull()
        tryItOut.state.value.shouldBeNull()
    }

    // ----

    /** Tries it, with [back] once it's posted. */
    private suspend fun TestScope.tryOnce(back: () -> Unit) {
        val trying = launch { tryItOut.run() }
        runCurrent()
        back()
        trying.join()
    }

    // What the reader makes of the notification that's there, its own app's being without a name.
    private fun read(): Reading {
        val (title, text) = phone.madeUp?.split('\n') ?: listOf(null, null)
        return PaymentNotificationReader.read(NotificationText(phone.ownApp, appName = null, title, text))
    }

    private fun handedOver(reading: Reading): Handed = when (reading) {
        is Reading.Money -> Handed.Payment(phone.ownApp, Instant.EPOCH, keyMark = 0, textMark = 0, money = reading)
        is Reading.Ignored -> Handed.NotAdded(phone.ownApp, Instant.EPOCH, keyMark = 0, why = reading.why)
    }

    private val madeUp
        get() = Reading.Money(
            way = MoneyWay.Spent,
            cents = MadeUpPayment.Amount.inCents(),
            currency = MadeUpPayment.Currency,
            merchant = words.getString(R.string.payments_try_shop),
            card = null,
        )
}

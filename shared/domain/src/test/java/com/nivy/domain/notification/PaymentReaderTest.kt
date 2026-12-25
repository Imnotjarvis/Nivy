package com.nivy.domain.notification

import com.nivy.data.DataWriteEvent
import com.nivy.domain.notification.PaymentsFixture.Companion.IntesaApp
import com.nivy.domain.notification.PaymentsFixture.Companion.Noon
import com.nivy.domain.notification.PaymentsFixture.Companion.RevolutApp
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PaymentReaderTest {
    private val payments = PaymentsFixture()
    private val reader = payments.reader
    private val phone = payments.phone

    // ---- Whether it's listening

    @Test
    fun `it listens when it answers at once`() = runTest {
        // given
        phone.onPing = reader::saysListening

        // then
        reader.isListening() shouldBe true
        currentTime shouldBe 0
        phone.startedAgain shouldBe 0
    }

    @Test
    fun `one that doesn't answer is started again, once`() = runTest {
        // given
        phone.onStartAgain = {
            backgroundScope.launch {
                delay(1000)
                reader.saysListening()
            }
        }

        // then
        reader.isListening() shouldBe true
        currentTime shouldBe 4000
        phone.startedAgain shouldBe 1
    }

    @Test
    fun `one that never answers isn't listening`() = runTest {
        reader.isListening() shouldBe false
        currentTime shouldBe 6000
        phone.startedAgain shouldBe 1
    }

    @Test
    fun `an answer from before isn't one to this question`() = runTest {
        // given
        reader.saysListening()

        // then
        reader.isListening() shouldBe false
    }

    @Test
    fun `without Android's access, or before Android 11, nothing is asked of it`() = runTest {
        // given
        phone.onPing = reader::saysListening
        phone.lets = false

        // then
        reader.allowed() shouldBe false
        reader.isListening() shouldBe false
        phone.startedAgain shouldBe 0

        // when
        phone.lets = true
        phone.available = false

        // then
        reader.available shouldBe false
        reader.allowed() shouldBe false
        reader.isListening() shouldBe false
        reader.listenAgain()
        phone.startedAgain shouldBe 0
        reader.appsChanged()
        phone.toldApps shouldBe 0
    }

    @Test
    fun `turned on before Android's access is given back, it's asked to start, for Android to do so then`() = runTest {
        // given: Android keeps in mind that it stopped by itself, also once the access is given again
        phone.lets = false

        // when
        reader.listenAgain()

        // then
        phone.startedAgain shouldBe 1
    }

    // ---- What it's told and what it says

    @Test
    fun `it's told the chosen apps by name, and none while it's off`() = runTest {
        // given
        val intesa = payments.numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(RevolutApp, intesa)

        // then
        reader.chosenApps() shouldBe mapOf(IntesaApp to "Intesa Sanpaolo", RevolutApp to "Revolut")

        // when
        payments.preferences.setPaymentsFromNotifications(false)

        // then
        reader.chosenApps() shouldBe emptyMap()
    }

    @Test
    fun `when it last heard is noted at most once a minute, and never goes back`() = runTest {
        // given
        payments.chosen(IntesaApp, payments.numbers.account("Intesa"))
        val heard = Noon.minusSeconds(600)

        // when
        reader.heard(heard)
        reader.heard(heard.plusSeconds(59))
        reader.heard(heard.minusSeconds(3600))

        // then
        payments.preferences.paymentsHeardAt() shouldBe heard

        // when
        reader.heard(heard.plusSeconds(60))

        // then
        payments.preferences.paymentsHeardAt() shouldBe heard.plusSeconds(60)
    }

    @Test
    fun `a time ahead of the clock doesn't hold back the next ones`() = runTest {
        // given
        payments.chosen(IntesaApp, payments.numbers.account("Intesa"))
        reader.heard(Noon.plusSeconds(100_000))
        payments.preferences.paymentsHeardAt() shouldBe Noon

        // when: the phone's date set back by an hour
        payments.now = Noon.minusSeconds(3600)
        reader.heard(payments.now)

        // then
        payments.preferences.paymentsHeardAt() shouldBe payments.now
    }

    @Test
    fun `what it still says after it's turned off isn't noted`() = runTest {
        // when
        reader.heard(Noon)

        // then
        payments.preferences.paymentsHeardAt().shouldBeNull()
    }

    @Test
    fun `it's told when a backup changes the chosen apps, and only then`() = runTest(UnconfinedTestDispatcher()) {
        // given
        val intesa = payments.numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        reader.chosenApps()
        backgroundScope.launch { reader.tellOfChanges() }

        // when
        payments.dataObserver.post(DataWriteEvent.AllDataChange)

        // then
        phone.toldApps shouldBe 0

        // when
        payments.chosen(RevolutApp, intesa)
        payments.dataObserver.post(DataWriteEvent.AllDataChange)

        // then
        phone.toldApps shouldBe 1
        phone.startedAgain shouldBe 1

        // when: it asks, and everything is deleted then
        reader.chosenApps()
        payments.preferences.setPaymentsFromNotifications(false)
        payments.sources.deleteAll()
        payments.dataObserver.post(DataWriteEvent.AllDataChange)

        // then
        phone.toldApps shouldBe 2
        phone.startedAgain shouldBe 1
    }

    @Test
    fun `before it asks for them, the apps it knows are those chosen as Nivy opened`() =
        runTest(UnconfinedTestDispatcher()) {
            // given
            payments.chosen(IntesaApp, payments.numbers.account("Intesa"))
            backgroundScope.launch { reader.tellOfChanges() }

            // when
            payments.dataObserver.post(DataWriteEvent.AllDataChange)

            // then
            phone.toldApps shouldBe 0

            // when
            payments.preferences.setPaymentsFromNotifications(false)
            payments.dataObserver.post(DataWriteEvent.AllDataChange)

            // then
            phone.toldApps shouldBe 1
        }
}

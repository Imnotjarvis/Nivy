package com.nivy.paymentnotifications

import com.nivy.paymentnotifications.PaymentAppsEvent.Choose
import com.nivy.paymentnotifications.PaymentAppsEvent.Save
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import org.junit.Test

/** Which apps a tap chooses, on the page and in the sheet with all the phone's. */
class PaymentAppsTapTest : PaymentsTapTest() {
    private val sent = mutableListOf<PaymentAppsEvent>()

    @Test
    fun `a tap ticks an app or unticks it, and the main action counts them`() {
        // when
        onPage(tap("Revolut"), tap("PayPal"), tap("Continue with 3 apps"))

        // then
        sent shouldBe listOf(Choose("Revolut", chosen = true), Choose("PayPal", chosen = false), Save)
    }

    @Test
    fun `with one app chosen the main action says so`() {
        // when
        onPage(state = PaymentsSample.Apps.copy(chosen = persistentSetOf("PayPal")))

        // then
        words shouldContain "Continue with 1 app"
    }

    @Test
    fun `with none chosen it says what's missing, and the main action waits`() {
        // when
        onPage(tap("Continue"), state = PaymentsSample.Apps.copy(chosen = persistentSetOf()))

        // then
        words shouldContain "Pick at least one"
        sent shouldBe emptyList()
    }

    @Test
    fun `opened again to change them, they're saved`() {
        // when
        onPage(tap("Save"), state = PaymentsSample.Apps.copy(changing = true))

        // then
        sent shouldBe listOf(Save)
    }

    @Test
    fun `on a phone with none of the known ones, only the way to any other app is there`() {
        // when
        onPage(state = PaymentsSample.Apps.copy(listed = persistentListOf(), chosen = persistentSetOf()))

        // then
        words shouldNotContain "Banks and wallets on your phone"
        words shouldContain "Another app"
    }

    @Test
    fun `another app is found by any part of its name, and a tap picks it and closes the sheet`() {
        // when
        onPage(tap("Another app"), type("RED", field = 0), tap("Edenred"))

        // then
        lastOf("Edenred") shouldNotContain "Calendar"
        sent shouldBe listOf(Choose("Edenred", chosen = true))
        words shouldNotContain "Edenred"
    }

    @Test
    fun `a search no app matches says so`() {
        // when
        onPage(tap("Another app"), type("xyz", field = 0))

        // then
        words shouldContain "No app on your phone has that name"
    }

    private fun onPage(vararg steps: () -> Unit, state: AppsPage = PaymentsSample.Apps) =
        on(*steps) { PaymentAppsUI(PaymentAppsState(state), onEvent = { sent += it }) }
}

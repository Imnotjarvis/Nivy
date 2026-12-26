package com.nivy.paymentnotifications

import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The pages of the payments from notifications with the app's amounts hidden. */
class PaymentsHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `the last 30 days hide the amounts of those added and those not`() {
        val page = PaymentsSample.EveryReason.copy(added = PaymentsSample.LastDays.added)

        amountsLeftOn {
            NivyPreview(timeProvider = PaymentsSample.Now) { PaymentsCaughtUI(PaymentsCaughtState(page)) {} }
        } shouldBe emptySet()

        words shouldContain "-****\u00A0EUR"
        words shouldContain "****\u00A0CHF at Coop Lugano\nIntesa Sanpaolo Mobile\nYesterday at 6:20\u00A0PM"
    }

    @Test
    fun `the made-up payment and what the accounts hold are hidden`() {
        amountsLeftOn(tap("Intesa Sanpaolo Mobile")) {
            NivyPreview(timeProvider = PaymentsSample.Now) {
                PaymentNotificationsUI(
                    PaymentNotificationsState(PaymentsSample.On.copy(tryIt = TryIt.Read)),
                    onEvent = {},
                )
            }
        } shouldBe emptySet()

        words shouldContain "It works: Nivy read ****\u00A0EUR at Test Shop"
        words shouldContain "Add account"
    }
}

package com.nivy.paymentnotifications

import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.domain.notification.Why
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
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

    @Test
    fun `a payment hides as money in or money out, and one that says neither with any amount`() {
        // given: money received, money sent, and one nothing says the way of; and those added
        val ways = listOf(Why.MoneyIn, Why.SentToPerson, Why.Unread)
        val page = CaughtPage(
            notAdded = PaymentsSample.EveryReason.notAdded.filter { it.why in ways }.toImmutableList(),
            added = PaymentsSample.LastDays.added,
        )
        val left = { hiding: Set<AmountGroup> ->
            amountsLeftOn(hiding = hiding) {
                NivyPreview(timeProvider = PaymentsSample.Now) { PaymentsCaughtUI(PaymentsCaughtState(page)) {} }
            }.map { it.lines().first() }.toSet()
        }
        val moneyIn = setOf("25.00 EUR from Mario Rossi", "+25.00 EUR")
        val moneyOut = setOf("25.00 EUR to Mario Rossi", "-23.40 EUR", "-19.90 EUR", "-11.20 EUR")

        // then
        left(setOf(BALANCES)) shouldBe moneyIn + moneyOut
        left(setOf(INCOME)) shouldBe moneyOut
        left(setOf(SPENDING)) shouldBe moneyIn
        left(setOf(BALANCES, INCOME)) shouldBe moneyOut
    }

    @Test
    fun `the made-up payment hides with spending, and what the accounts hold with balances`() {
        val left = { hiding: Set<AmountGroup> ->
            amountsLeftOn(tap("Intesa Sanpaolo Mobile"), hiding = hiding) {
                NivyPreview(timeProvider = PaymentsSample.Now) {
                    PaymentNotificationsUI(
                        PaymentNotificationsState(PaymentsSample.On.copy(tryIt = TryIt.Read)),
                        onEvent = {},
                    )
                }
            }
        }
        val madeUp = setOf("It works: Nivy read 1.00 EUR at Test Shop")
        val held = setOf("2,410.35 EUR", "86.20 EUR")

        left(setOf(BALANCES)) shouldBe madeUp
        left(setOf(INCOME)) shouldBe madeUp + held
        left(setOf(SPENDING)) shouldBe held
        left(setOf(BALANCES, INCOME)) shouldBe madeUp
    }
}

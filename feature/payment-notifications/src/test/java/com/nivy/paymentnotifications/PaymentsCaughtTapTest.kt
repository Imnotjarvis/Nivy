package com.nivy.paymentnotifications

import com.nivy.base.model.TransactionType
import com.nivy.domain.notification.NotAddedFromNotification
import com.nivy.domain.notification.Why
import com.nivy.navigation.EditTransactionScreen
import com.nivy.paymentnotifications.PaymentsCaughtEvent.Add
import com.nivy.paymentreader.MoneyWay
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainInOrder
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/** What the last 30 days say of each payment, and what a tap on one does. */
class PaymentsCaughtTapTest : PaymentsTapTest() {
    private val sent = mutableListOf<PaymentsCaughtEvent>()

    @Test
    fun `a payment that wasn't added can be, but not one that was refused or is on hold`() {
        // when
        onPage(tap(AddIt), state = page(PaymentsSample.NoAmount))

        // then
        sent shouldBe listOf(Add(PaymentsSample.NoAmount.id))

        // when
        onPage(state = page(PaymentsSample.Refused, PaymentsSample.Refused.copy(why = Why.Hold, id = Other)))

        // then
        words shouldContain "Card refused"
        words shouldContain "On hold, not paid yet"
        words shouldNotContain AddIt
    }

    @Test
    fun `it says what's known of one, then its app and its time`() {
        // when
        onPage(state = page(PaymentsSample.NoAmount.copy(amount = 25.0, currency = "EUR", shop = "Esselunga")))
        words shouldContain "25.00\u00A0EUR at Esselunga\nPostepay\nDec\u00A022 at 6:20\u00A0PM"

        onPage(state = page(PaymentsSample.NoAmount.copy(amount = 25.0, currency = "EUR")))
        words shouldContain "25.00\u00A0EUR\nPostepay\nDec\u00A022 at 6:20\u00A0PM"

        onPage(state = page(PaymentsSample.NoAmount.copy(why = Why.Hidden)))
        words shouldContain "Your phone took it for a security code\nPostepay\nDec\u00A022 at 6:20\u00A0PM"
    }

    @Test
    fun `money received is from who sent it, and money sent is to who got it`() {
        // given
        val withPerson = PaymentsSample.NoAmount.copy(amount = 25.0, currency = "EUR", shop = "Mario Rossi")

        // then
        onPage(state = page(withPerson.copy(why = Why.MoneyIn, way = MoneyWay.Received)))
        words shouldContain "25.00\u00A0EUR from Mario Rossi\nPostepay\nDec\u00A022 at 6:20\u00A0PM"

        onPage(state = page(withPerson.copy(why = Why.SentToPerson, way = MoneyWay.Sent)))
        words shouldContain "25.00\u00A0EUR to Mario Rossi\nPostepay\nDec\u00A022 at 6:20\u00A0PM"
    }

    @Test
    fun `an amount in a sign that several currencies share shows as the notification said`() {
        // when
        onPage(state = page(PaymentsSample.NoAmount.copy(amount = 50.0, currency = "$", shop = "Apple")))

        // then
        words shouldContain "50.00\u00A0$ at Apple\nPostepay\nDec\u00A022 at 6:20\u00A0PM"
    }

    @Test
    fun `one that was added opens its transaction`() {
        // when
        onPage(tap("Esselunga"))

        // then
        nav.currentScreen shouldBe EditTransactionScreen(
            initialTransactionId = PaymentsSample.Esselunga.transactionId,
            type = TransactionType.EXPENSE,
        )
    }

    @Test
    fun `it names both apps that told of one, and one without its shop is a payment`() {
        // when
        onPage()

        // then
        words shouldContainInOrder
            listOf("Esselunga", "Google Wallet and Intesa Sanpaolo\nToday at 9:41\u00A0PM", "-23.40\u00A0EUR")
        words shouldContainInOrder listOf("Payment", "Google Wallet\nYesterday at 9:30\u00A0AM", "-11.20\u00A0EUR")
    }

    @Test
    fun `money received that was added has a plus sign`() {
        // when
        onPage()

        // then
        words shouldContainInOrder
            listOf("Mario Rossi", "Intesa Sanpaolo\nYesterday at 10:02\u00A0AM", "+25.00\u00A0EUR")
    }

    @Test
    fun `a section without payments is left out, and with neither the page says there are none`() {
        // when
        onPage(state = PaymentsSample.LastDays.copy(added = persistentListOf()))

        // then
        words shouldContain "2 not added"
        words shouldNotContain "0 added"

        // when
        onPage(state = CaughtPage(persistentListOf(), persistentListOf()))

        // then
        words shouldContain "No payments yet"
        words shouldNotContain "0 not added"
    }

    private fun page(vararg notAdded: NotAddedFromNotification) =
        CaughtPage(notAdded = persistentListOf(*notAdded), added = persistentListOf())

    private fun onPage(vararg steps: () -> Unit, state: CaughtPage = PaymentsSample.LastDays) =
        on(*steps) { PaymentsCaughtUI(PaymentsCaughtState(state), onEvent = { sent += it }) }

    private companion object {
        const val AddIt = "Add it"
        val Other = PaymentsSample.Esselunga.id
    }
}

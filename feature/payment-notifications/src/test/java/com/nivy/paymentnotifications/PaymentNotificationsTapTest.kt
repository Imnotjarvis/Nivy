package com.nivy.paymentnotifications

import com.nivy.navigation.PaymentAppsScreen
import com.nivy.navigation.PaymentsCaughtScreen
import com.nivy.paymentnotifications.PaymentNotificationsEvent.ChooseAccount
import com.nivy.paymentnotifications.PaymentNotificationsEvent.KeepAwake
import com.nivy.paymentnotifications.PaymentNotificationsEvent.OpenAccess
import com.nivy.paymentnotifications.PaymentNotificationsEvent.OpenAppInfo
import com.nivy.paymentnotifications.PaymentNotificationsEvent.SetOn
import com.nivy.paymentnotifications.PaymentNotificationsEvent.SetTellEachTime
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/** What the page says of how it's going, and what a tap on each of its rows does. */
class PaymentNotificationsTapTest : PaymentsTapTest() {
    private val sent = mutableListOf<PaymentNotificationsEvent>()

    @Test
    fun `before any app is chosen, the main action goes to the apps`() {
        // when
        onPage(tap("Choose apps"), state = PaymentsPage.FirstTime)

        // then
        nav.currentScreen shouldBe PaymentAppsScreen
    }

    @Test
    fun `each switch sends what it's turned to`() {
        // when
        onPage(tap("Add payments"), tap("Tell me each time"))
        onPage(tap("Add payments"), state = PaymentsSample.On.copy(on = false))

        // then
        sent shouldBe listOf(SetOn(false), SetTellEachTime(false), SetOn(true))
    }

    @Test
    fun `the last 30 days and the apps open their pages`() {
        onPage(tap("Payments"))
        nav.currentScreen shouldBe PaymentsCaughtScreen

        onPage(tap("Change apps"))
        nav.currentScreen shouldBe PaymentAppsScreen
    }

    @Test
    fun `just turned on, it's checking whether it's listening, and there's no payment yet`() {
        // when
        onPage(state = PaymentsSample.On.copy(listening = null, heardAt = null, added = 0, notAdded = 0))

        // then
        words shouldContain "Checking if it's listening\nNothing heard from your apps yet"
        words shouldContain "None yet"
    }

    @Test
    fun `without Android's access, it says so and opens where to give it`() {
        // when
        onPage(tap("Allow it"), tap("If the switch is grey"), state = PaymentsSample.NoAccess)

        // then
        words shouldContain "Not listening\nAndroid doesn't let Nivy read notifications yet"
        sent shouldBe listOf(OpenAccess, OpenAppInfo)
    }

    @Test
    fun `off, it reads nothing, and where Android's access is taken back opens`() {
        // when
        onPage(tap("Notification access"), state = PaymentsSample.On.copy(on = false))

        // then
        words shouldContain "Nivy reads nothing while it's off"
        sent shouldBe listOf(OpenAccess)
    }

    @Test
    fun `stopped, it says how to keep it awake, in a Samsung's words on a Samsung`() {
        // when
        onPage(tap("Keep Nivy awake"), state = PaymentsSample.Stopped)

        // then
        words shouldContain "Add it to Never sleeping apps in your phone's battery settings"
        sent shouldBe listOf(KeepAwake)

        // when
        onPage(state = PaymentsSample.Stopped.copy(samsung = false))

        // then
        words shouldContain "Let it run in the background in your phone's battery settings"
    }

    @Test
    fun `trying it sends the made-up payment, and says how that went`() {
        // when
        onPage(tap("Try it"))

        // then
        words shouldContain "Sends you a made-up payment and adds nothing"
        sent shouldBe listOf(PaymentNotificationsEvent.TryIt)
        mapOf(
            TryIt.Waiting to "Waiting for it to arrive",
            TryIt.Read to "It works: Nivy read 1.00\u00A0EUR at Test Shop",
            TryIt.NotHeard to "It didn't arrive",
            TryIt.NeedsPermission to "Allow notifications first",
        ).forEach { (tryIt, said) ->
            onPage(state = PaymentsSample.On.copy(tryIt = tryIt))
            words shouldContain said
        }
    }

    @Test
    fun `an app's row opens the accounts, and the one tapped is sent for it`() {
        // when
        onPage(tap("Intesa Sanpaolo Mobile"), tap("PayPal"))

        // then
        sent shouldBe listOf(ChooseAccount(PaymentsSample.Bank, PaymentsSample.PayPal, creditCard = null))
        words shouldNotContain AddAccount
    }

    @Test
    fun `the account shown can be a guess, so a tap on it is sent as well`() {
        // when
        onPage(tap("Card ending 0932"), tap("Charged on day\u00A05"))

        // then
        sent shouldBe
            listOf(ChooseAccount(PaymentsSample.OtherWalletCard, PaymentsSample.Checking, PaymentsSample.Card))
        words shouldNotContain AddAccount
    }

    @Test
    fun `a card in a wallet can pay from a credit card`() {
        // when
        onPage(tap("Card ending 4417"), tap("Charged on day\u00A05"))

        // then
        lastOf(AddAccount) shouldContain "Card ending 4417"
        sent shouldBe listOf(ChooseAccount(PaymentsSample.WalletCard, PaymentsSample.Checking, PaymentsSample.Card))
    }

    @Test
    fun `a source whose account is gone asks for another`() {
        // given
        val gone = PaymentsSample.WalletCard.copy(paidFrom = null)

        // when
        onPage(tap("Choose"), tap("Checking"), state = PaymentsSample.On.copy(sources = persistentListOf(gone)))

        // then
        sent shouldBe listOf(ChooseAccount(gone, PaymentsSample.Checking, creditCard = null))
    }

    @Test
    fun `a new account can be made for it`() {
        // when
        onPage(tap("Intesa Sanpaolo Mobile"), tap(AddAccount))

        // then
        words shouldContain "New account"
    }

    private fun onPage(vararg steps: () -> Unit, state: PaymentsPage = PaymentsSample.On) =
        on(*steps) { PaymentNotificationsUI(PaymentNotificationsState(state), onEvent = { sent += it }) }

    private companion object {
        /** The end of the sheet the accounts are chosen on. */
        const val AddAccount = "Add account"
    }
}

package com.nivy.domain.notification

import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.domain.notification.PaymentsFixture.Companion.IntesaApp
import com.nivy.domain.notification.PaymentsFixture.Companion.Noon
import com.nivy.domain.notification.PaymentsFixture.Companion.PayPal
import com.nivy.domain.notification.PaymentsFixture.Companion.RevolutApp
import com.nivy.domain.notification.PaymentsFixture.Companion.Wallet
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** What a payment is paid from when a wallet tells of it, by itself or beside the bank that's charged. */
class WalletPaymentsPaidFromTest {
    private val payments = PaymentsFixture()
    private val numbers = payments.numbers

    @Test
    fun `the bank says what a wallet's payment is paid from, whichever tells first and whatever the wallet has`() =
        runTest {
            // given: a wallet that shows no card, on the account of one of its two banks
            val intesa = numbers.account("Intesa")
            val revolut = numbers.account("Revolut")
            val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
            payments.chosen(Wallet, revolut)
            payments.chosen(RevolutApp, revolut)
            payments.chosen(IntesaApp, intesa, creditCard = card)

            // when
            payments.capture(Wallet, "12,50 € con Visa", title = "CONAD")
            added().single().account shouldBe revolut.id
            val told = payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD", at = Noon.plusSeconds(5))
            payments.capture(IntesaApp, "Hai pagato 4,20 € presso BAR ROMA", at = Noon.plusSeconds(60))
            payments.capture(Wallet, "4,20 € con Visa", title = "BAR ROMA", at = Noon.plusSeconds(65))
            payments.capture(Wallet, "9,00 € con Mastercard", title = "EDICOLA", at = Noon.plusSeconds(120))
            payments.capture(RevolutApp, "Hai pagato 9,00 € presso EDICOLA", at = Noon.plusSeconds(125))

            // then
            told?.paidFrom shouldBe "Visa Gold"
            paidFrom() shouldBe mapOf(
                "CONAD" to (intesa.id to card),
                "BAR ROMA" to (intesa.id to card),
                "EDICOLA" to (revolut.id to null),
            )
            added().single { it.title?.value == "CONAD" }.time shouldBe Instant.parse("2026-12-15T12:00:00Z")
            payments.list.load().notAdded.shouldBeEmpty()
            payments.kept().mapNotNull { it.guessedAccount }.shouldBeEmpty()
        }

    @Test
    fun `a wallet on a credit card of the bank's account has its payments there on that card, and no others`() =
        runTest {
            // given: the bank's own app is on the account
            val intesa = numbers.account("Intesa")
            val revolut = numbers.account("Revolut")
            val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
            payments.chosen(Wallet, intesa, creditCard = card)
            payments.chosen(RevolutApp, revolut)
            payments.chosen(IntesaApp, intesa)

            // when
            payments.capture(Wallet, "12,50 € con Visa", title = "CONAD")
            payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD", at = Noon.plusSeconds(5))
            payments.capture(IntesaApp, "Hai pagato 4,20 € presso BAR ROMA", at = Noon.plusSeconds(60))
            payments.capture(Wallet, "4,20 € con Visa", title = "BAR ROMA", at = Noon.plusSeconds(65))
            payments.capture(Wallet, "9,00 € con Mastercard", title = "EDICOLA", at = Noon.plusSeconds(120))
            payments.capture(RevolutApp, "Hai pagato 9,00 € presso EDICOLA", at = Noon.plusSeconds(125))
            payments.capture(IntesaApp, "Hai pagato 30,00 € presso ENEL", at = Noon.plusSeconds(180))

            // then
            paidFrom() shouldBe mapOf(
                "CONAD" to (intesa.id to card),
                "BAR ROMA" to (intesa.id to card),
                "EDICOLA" to (revolut.id to null),
                "ENEL" to (intesa.id to null),
            )
        }

    @Test
    fun `a wallet's card that a person gave a credit card, or the account, is paid with that`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
        payments.chosen(Wallet, intesa, creditCard = card)
        payments.chosen(IntesaApp, intesa)
        payments.actions.setCardAccount("1501", intesa.id, card)
        payments.actions.setCardAccount("7733", intesa.id, creditCard = null)

        // when
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")
        val told = payments.capture(Wallet, "12,50 € con Visa ••1501", title = "CONAD", at = Noon.plusSeconds(5))
        payments.capture(Wallet, "4,20 € con Visa ••1501", title = "BAR ROMA", at = Noon.plusSeconds(60))
        payments.capture(IntesaApp, "Hai pagato 4,20 € presso BAR ROMA", at = Noon.plusSeconds(65))
        payments.capture(IntesaApp, "Hai pagato 9,00 € presso EDICOLA", at = Noon.plusSeconds(120))
        payments.capture(Wallet, "9,00 € con Maestro ••7733", title = "EDICOLA", at = Noon.plusSeconds(125))

        // then
        told?.paidFrom shouldBe "Visa Gold"
        paidFrom() shouldBe mapOf(
            "CONAD" to (intesa.id to card),
            "BAR ROMA" to (intesa.id to card),
            "EDICOLA" to (intesa.id to null),
        )
        payments.sources.findAll().filter { it.kind == PaymentSourceEntity.Card }
            .associate { it.id to (it.creditCardId to it.guessed) } shouldBe
            mapOf("1501" to (card.value to false), "7733" to (null to false))
    }

    @Test
    fun `a wallet's card starts on the account of the bank that told of it, until the bank says another`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val revolut = numbers.account("Revolut")
        val n26 = numbers.account("N26")
        payments.chosen(Wallet, intesa)
        payments.chosen(IntesaApp, intesa)
        payments.chosen(RevolutApp, revolut, creditCard = payments.creditCard(revolut, "Visa Gold", chargeDay = 15))

        // when: whichever told first
        payments.capture(Wallet, "12,50 € con Mastercard ••7733", title = "CONAD")
        payments.capture(RevolutApp, "Hai pagato 12,50 € presso CONAD", at = Noon.plusSeconds(5))
        payments.capture(IntesaApp, "Hai pagato 4,20 € con la carta *1501 presso BAR ROMA", at = Noon.plusSeconds(60))
        payments.capture(Wallet, "4,20 € con Visa ••1501", title = "BAR ROMA", at = Noon.plusSeconds(65))
        payments.now += Duration.ofDays(1)
        val told = payments.capture(Wallet, "3,00 € con Mastercard ••7733", title = "EDICOLA")

        // then
        told?.paidFrom shouldBe "Visa Gold"
        payments.kept().first().guessedAccount shouldBe revolut.id.value
        payments.paymentSources.load().filter { it.packageName == Wallet }
            .map { Triple(it.card, it.paidFrom?.name, it.paidFrom?.guessed) } shouldBe
            listOf(Triple("1501", "Intesa", true), Triple("7733", "Visa Gold", true))

        // when: the bank's app is given another account
        payments.actions.setAppAccount(RevolutApp, n26.id, creditCard = null)
        payments.capture(Wallet, "8,00 € con Mastercard ••7733", title = "FARMACIA", at = payments.now.plusSeconds(60))

        // then
        paidFrom().filterKeys { it == "EDICOLA" || it == "FARMACIA" }.values.toSet() shouldBe setOf(n26.id to null)

        // when: that account is deleted
        numbers.accounts.deleteById(n26.id)
        payments.capture(Wallet, "7,00 € con Mastercard ••7733", title = "TABACCHI", at = payments.now.plusSeconds(120))

        // then
        paidFrom()["TABACCHI"] shouldBe (intesa.id to null)
    }

    @Test
    fun `two payments with a card whose bank tells of both only then are both on the bank's credit card`() = runTest {
        // given: the wallet is on the account
        val intesa = numbers.account("Intesa")
        val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
        payments.chosen(Wallet, intesa)
        payments.chosen(IntesaApp, intesa, creditCard = card)

        // when
        payments.capture(Wallet, "12,50 € con Visa ••1501", title = "CONAD")
        payments.capture(Wallet, "4,20 € con Visa ••1501", title = "BAR ROMA", at = Noon.plusSeconds(60))
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD", at = Noon.plusSeconds(120))
        payments.capture(IntesaApp, "Hai pagato 4,20 € presso BAR ROMA", at = Noon.plusSeconds(125))

        // then
        paidFrom() shouldBe mapOf("CONAD" to (intesa.id to card), "BAR ROMA" to (intesa.id to card))
    }

    @Test
    fun `a card whose bank is on dollars still has its euros added, on the wallet's account until the bank tells`() =
        runTest {
            // given
            val intesa = numbers.account("Intesa")
            val dollars = numbers.account("Dollars", currency = "USD")
            numbers.rate("USD", perEuro = 1.25)
            payments.chosen(Wallet, intesa)
            payments.chosen(RevolutApp, dollars)
            payments.capture(Wallet, "12,00 € con Mastercard ••7733", title = "CONAD")
            payments.capture(RevolutApp, "Hai pagato 12,00 € presso CONAD", at = Noon.plusSeconds(5))

            // when
            payments.capture(Wallet, "4,00 € con Mastercard ••7733", title = "BAR ROMA", at = Noon.plusSeconds(60))
            paidFrom()["BAR ROMA"] shouldBe (intesa.id to null)
            payments.capture(RevolutApp, "Hai pagato 4,00 € presso BAR ROMA", at = Noon.plusSeconds(65))

            // then
            added().associate { it.title?.value to (it.account to it.value.amount.value) } shouldBe
                mapOf("CONAD" to (dollars.id to 15.0), "BAR ROMA" to (dollars.id to 5.0))
        }

    @Test
    fun `a payment that one of its two apps couldn't add is paid from what both say, whichever tells first`() =
        runTest {
            // given: the bank's app is on the account, and a card of it on its credit card
            val intesa = numbers.account("Intesa")
            val revolut = numbers.account("Revolut")
            val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
            payments.chosen(Wallet, revolut)
            payments.chosen(IntesaApp, intesa)
            payments.actions.setCardAccount("1501", intesa.id, card)

            // when: words that don't say which way it went, and dollars
            payments.capture(IntesaApp, "Movimento carta di 12,50 €")
            added().shouldBeEmpty()
            payments.capture(Wallet, "12,50 € con Visa", title = "CONAD", at = Noon.plusSeconds(5))
            payments.capture(Wallet, "$50.00 with Visa ••1501", title = "JOE'S DINER", at = Noon.plusSeconds(60))
            added().size shouldBe 1
            payments.capture(
                IntesaApp,
                "Hai pagato 50,00 $ (47,10 €) presso JOE'S DINER",
                at = Noon.plusSeconds(65),
            )

            // then
            paidFrom() shouldBe mapOf("CONAD" to (intesa.id to null), "JOE'S DINER" to (intesa.id to card))
        }

    @Test
    fun `PayPal's account says more than the phone's wallet, whichever tells first`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val paypal = numbers.account("PayPal")
        payments.chosen(Wallet, intesa)
        payments.chosen(PayPal, paypal)

        // when
        payments.capture(Wallet, "12,50 € con PayPal", title = "CONAD")
        payments.capture(PayPal, "Hai pagato 12,50 € a CONAD", at = Noon.plusSeconds(5))
        payments.capture(PayPal, "Hai pagato 4,20 € a BAR ROMA", at = Noon.plusSeconds(60))
        payments.capture(Wallet, "4,20 € con PayPal", title = "BAR ROMA", at = Noon.plusSeconds(65))

        // then
        paidFrom() shouldBe mapOf("CONAD" to (paypal.id to null), "BAR ROMA" to (paypal.id to null))
    }

    @Test
    fun `a payment by hand that only the wallet's was taken for doesn't keep out the bank's, on another account`() =
        runTest {
            // given
            val intesa = numbers.account("Intesa")
            val cash = numbers.account("Cash")
            payments.chosen(Wallet, intesa)
            payments.chosen(IntesaApp, intesa)
            val byHand = numbers.expense(cash, 5.0, on = Noon.minusSeconds(600))
            numbers.transactionDao.save(numbers.transactionDao.findAll().single().copy(title = "Coffee"))
            payments.capture(Wallet, "5,00 € con Visa", title = "CONAD")
            payments.kept().single().why shouldBe Why.AddedByHand.name

            // when
            payments.capture(IntesaApp, "Hai pagato 5,00 € presso CONAD", at = Noon.plusSeconds(5))

            // then
            added().filter { it.id.value != byHand }.map { it.title?.value to it.account } shouldBe
                listOf("CONAD" to intesa.id)
            payments.list.load().notAdded.shouldBeEmpty()

            // when: that one's own notification comes
            payments.chosen(RevolutApp, cash)
            payments.capture(RevolutApp, "Hai pagato 5,00 € presso EDICOLA", at = Noon.plusSeconds(60))

            // then
            added().size shouldBe 2
            payments.list.load().notAdded.single().why shouldBe Why.AddedByHand
        }

    @Test
    fun `nor when the bank's words are unclear, whichever tells first`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val cash = numbers.account("Cash")
        payments.chosen(Wallet, intesa)
        payments.chosen(IntesaApp, intesa)
        numbers.expense(cash, 5.0, on = Noon.minusSeconds(600))
        numbers.expense(cash, 9.0, on = Noon.minusSeconds(600))

        // when
        payments.capture(IntesaApp, "Movimento carta di 5,00 €")
        payments.capture(Wallet, "5,00 € con Visa", title = "CONAD", at = Noon.plusSeconds(5))
        payments.capture(Wallet, "9,00 € con Visa", title = "BAR ROMA", at = Noon.plusSeconds(60))
        payments.capture(IntesaApp, "Movimento carta di 9,00 €", at = Noon.plusSeconds(65))

        // then
        paidFrom().filterKeys { it != null } shouldBe
            mapOf("CONAD" to (intesa.id to null), "BAR ROMA" to (intesa.id to null))
        payments.list.load().notAdded.shouldBeEmpty()

        // when: one by hand on the bank's account is the same payment
        numbers.expense(intesa, 7.0, on = Noon)
        payments.capture(IntesaApp, "Movimento carta di 7,00 €", at = Noon.plusSeconds(120))
        payments.capture(Wallet, "7,00 € con Visa", title = "EDICOLA", at = Noon.plusSeconds(125))

        // then
        added().size shouldBe 5
        payments.list.load().notAdded.single().why shouldBe Why.AddedByHand
    }

    @Test
    fun `the bank's own notification leaves a payment that a person put on a credit card, or on another account`() =
        runTest {
            // given: a wallet with an account of its own, and no card shown
            val intesa = numbers.account("Intesa")
            val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
            val revolut = numbers.account("Revolut")
            val cash = numbers.account("Cash")
            payments.chosen(Wallet, intesa)
            payments.chosen(IntesaApp, intesa)
            payments.chosen(RevolutApp, revolut)
            payments.capture(Wallet, "4,20 € con Visa", title = "BAR ROMA")
            payments.capture(Wallet, "9,00 € con Visa", title = "CONAD")
            numbers.transactionDao.findAll().forEach {
                numbers.transactionDao.save(
                    if (it.title == "CONAD") it.copy(accountId = cash.id.value) else it.copy(creditCardId = card.value)
                )
            }

            // when
            payments.capture(IntesaApp, "Hai pagato 4,20 € presso BAR ROMA", at = Noon.plusSeconds(5))
            payments.capture(RevolutApp, "Hai pagato 9,00 € presso CONAD", at = Noon.plusSeconds(9))

            // then
            paidFrom() shouldBe mapOf("BAR ROMA" to (intesa.id to card), "CONAD" to (cash.id to null))
        }

    @Test
    fun `the bank moves a payment from where the wallet put it, though the wallet was given another account since`() =
        runTest {
            // given
            val intesa = numbers.account("Intesa")
            val revolut = numbers.account("Revolut")
            payments.chosen(Wallet, intesa)
            payments.chosen(RevolutApp, revolut)
            payments.capture(Wallet, "9,00 € con Visa", title = "EDICOLA")
            payments.actions.setAppAccount(Wallet, revolut.id, creditCard = null)
            paidFrom() shouldBe mapOf("EDICOLA" to (intesa.id to null))

            // when
            payments.capture(RevolutApp, "Hai pagato 9,00 € presso EDICOLA", at = Noon.plusSeconds(5))

            // then
            paidFrom() shouldBe mapOf("EDICOLA" to (revolut.id to null))
        }

    @Test
    fun `a bank's app not given an account yet still says more than a wallet that was`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val revolut = numbers.account("Revolut")
        val n26 = numbers.account("N26")
        payments.chosen(Wallet, intesa)
        payments.chosen(RevolutApp, revolut, guessed = true)

        // when
        payments.capture(Wallet, "12,50 € con Visa", title = "CONAD")
        payments.capture(RevolutApp, "Hai pagato 12,50 € presso CONAD", at = Noon.plusSeconds(5))
        payments.capture(RevolutApp, "Hai pagato 4,20 € presso BAR ROMA", at = Noon.plusSeconds(60))
        payments.capture(Wallet, "4,20 € con Visa", title = "BAR ROMA", at = Noon.plusSeconds(65))

        // then
        added().map { it.account } shouldBe listOf(revolut.id, revolut.id)

        // when
        payments.actions.setAppAccount(RevolutApp, n26.id, creditCard = null)

        // then
        added().map { it.account } shouldBe listOf(n26.id, n26.id)
    }

    @Test
    fun `a payment by hand is found on any account when only a wallet told of it`() = runTest {
        // given
        val revolut = numbers.account("Revolut")
        payments.chosen(Wallet, numbers.account("Intesa"))
        numbers.expense(revolut, 4.2, on = Noon.minusSeconds(60))

        // when
        payments.capture(Wallet, "4,20 € con Mastercard", title = "Bar Roma")

        // then
        payments.kept().single().why shouldBe Why.AddedByHand.name
    }

    private suspend fun added(): List<Expense> = payments.transactions().filterIsInstance<Expense>()

    /** The account and the credit card that each payment added is on, by its title. */
    private suspend fun paidFrom(): Map<String?, Pair<AccountId, CreditCardId?>> =
        added().associate { it.title?.value to (it.account to it.metadata.creditCard) }
}

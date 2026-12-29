package com.nivy.domain.notification

import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.domain.notification.PaymentsFixture.Companion.IntesaApp
import com.nivy.domain.notification.PaymentsFixture.Companion.Noon
import com.nivy.domain.notification.PaymentsFixture.Companion.Wallet
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Duration

/** What a payment is paid from once a wallet has called its card a credit card, or a debit one. */
class CreditOrDebitCardTest {
    private val payments = PaymentsFixture()
    private val numbers = payments.numbers

    @Test
    fun `a card the wallet calls credit or debit is the bank account's credit card or not, whichever tells first`() =
        runTest {
            // given: the wallet is on another bank's account
            val intesa = numbers.account("Intesa")
            val revolut = numbers.account("Revolut")
            val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
            payments.chosen(Wallet, revolut)
            payments.chosen(IntesaApp, intesa)

            // when
            payments.capture(Wallet, "12,50 € con Intesa Credit", title = "CONAD")
            paidFrom() shouldBe mapOf("CONAD" to (revolut.id to null))
            val told = payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD", at = Noon.plusSeconds(5))
            payments.capture(IntesaApp, "Hai pagato 4,20 € presso BAR ROMA", at = Noon.plusSeconds(60))
            payments.capture(Wallet, "4,20 € con Intesa Credit", title = "BAR ROMA", at = Noon.plusSeconds(65))
            payments.capture(Wallet, "9,00 € con Intesa Debit", title = "EDICOLA", at = Noon.plusSeconds(120))
            payments.capture(IntesaApp, "Hai pagato 9,00 € presso EDICOLA", at = Noon.plusSeconds(125))

            // then
            told?.paidFrom shouldBe "Visa Gold"
            paidFrom() shouldBe mapOf(
                "CONAD" to (intesa.id to card),
                "BAR ROMA" to (intesa.id to card),
                "EDICOLA" to (intesa.id to null),
            )

            // when: the bank's app is on the credit card, and a debit one pays
            payments.actions.setAppAccount(IntesaApp, intesa.id, card)
            payments.capture(Wallet, "7,00 € con Intesa Debit", title = "TABACCHI", at = Noon.plusSeconds(180))
            payments.capture(IntesaApp, "Hai pagato 7,00 € presso TABACCHI", at = Noon.plusSeconds(185))
            payments.capture(IntesaApp, "Hai pagato 6,00 € presso FARMACIA", at = Noon.plusSeconds(240))
            payments.capture(Wallet, "6,00 € con Intesa Debit", title = "FARMACIA", at = Noon.plusSeconds(245))

            // then
            paidFrom().filterKeys { it == "TABACCHI" || it == "FARMACIA" }.values.toSet() shouldBe
                setOf(intesa.id to null)
        }

    @Test
    fun `the digits of a card the wallet called credit put the bank's own payments on the credit card too`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
        payments.chosen(Wallet, intesa)
        payments.chosen(IntesaApp, intesa)
        payments.capture(Wallet, "12,50 € con Intesa Credit ••1501", title = "CONAD")
        payments.capture(Wallet, "4,20 € con Intesa Debit ••7733", title = "BAR ROMA", at = Noon.plusSeconds(60))

        // when: online, without the wallet
        payments.now += Duration.ofDays(1)
        payments.capture(IntesaApp, "Hai pagato 9,00 € presso ZARA con la tua carta che termina in 1501")
        payments.capture(IntesaApp, "Hai pagato 8,00 € presso IKEA con la tua carta che termina in 7733")

        // then
        paidFrom().filterKeys { it == "ZARA" || it == "IKEA" } shouldBe
            mapOf("ZARA" to (intesa.id to card), "IKEA" to (intesa.id to null))
        payments.paymentSources.load().filter { it.packageName == Wallet }
            .associate { it.card to it.paidFrom?.name } shouldBe mapOf("1501" to "Visa Gold", "7733" to "Intesa")
    }

    @Test
    fun `of an account's two credit cards none is picked for credit alone, only what a person gave the card`() =
        runTest {
            // given
            val intesa = numbers.account("Intesa")
            val gold = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
            payments.creditCard(intesa, "Visa Blue", chargeDay = 10)
            payments.chosen(Wallet, intesa)
            payments.chosen(IntesaApp, intesa)
            payments.actions.setCardAccount("1501", intesa.id, gold)
            payments.actions.setCardAccount("7733", intesa.id, creditCard = null)

            // when
            payments.capture(Wallet, "12,50 € con Intesa Credit", title = "CONAD")
            payments.capture(Wallet, "4,20 € con Intesa Credit ••1501", title = "BAR ROMA", at = Noon.plusSeconds(60))
            payments.capture(Wallet, "9,00 € con Intesa Credit ••7733", title = "EDICOLA", at = Noon.plusSeconds(120))

            // then
            paidFrom() shouldBe mapOf(
                "CONAD" to (intesa.id to null),
                "BAR ROMA" to (intesa.id to gold),
                "EDICOLA" to (intesa.id to null),
            )
        }

    @Test
    fun `a card is what a wallet last called it, for as long as that wallet is chosen`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
        payments.chosen(Wallet, intesa)
        payments.chosen(IntesaApp, intesa)
        payments.capture(Wallet, "1,00 € con Intesa Debit ••1501", title = "BAR ROMA")
        payments.capture(Wallet, "2,00 € con Intesa Credit ••1501", title = "CONAD", at = Noon.plusSeconds(60))
        payments.now += Duration.ofDays(1)

        // when
        payments.capture(IntesaApp, "Hai pagato 9,00 € presso ZARA con la tua carta che termina in 1501")
        payments.actions.choose(mapOf(IntesaApp to "Intesa"))
        payments.capture(IntesaApp, "Hai pagato 8,00 € presso IKEA con la tua carta che termina in 1501")

        // then
        paidFrom() shouldBe mapOf(
            "BAR ROMA" to (intesa.id to null),
            "CONAD" to (intesa.id to card),
            "ZARA" to (intesa.id to card),
            "IKEA" to (intesa.id to null),
        )
    }

    @Test
    fun `a payment read before Nivy kept where it put it stays on the credit card a person put it on`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val revolut = numbers.account("Revolut")
        val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
        payments.chosen(IntesaApp, intesa, guessed = true)
        payments.capture(IntesaApp, "Hai pagato 9,00 € presso ZARA")
        payments.capture(IntesaApp, "Hai pagato 8,00 € presso IKEA")
        payments.kept().forEach { payments.rows.save(it.copy(accountId = null, creditCardId = null)) }
        val zara = numbers.transactionDao.findAll().single { it.title == "ZARA" }
        numbers.transactionDao.save(zara.copy(creditCardId = card.value))

        // when
        payments.actions.setAppAccount(IntesaApp, revolut.id, creditCard = null)

        // then
        paidFrom() shouldBe mapOf("ZARA" to (intesa.id to card), "IKEA" to (revolut.id to null))
    }

    @Test
    fun `the card's own account, once picked, moves payments put before the account had that credit card`() = runTest {
        // given: the wallet's card, not given an account, called credit before Nivy had one
        val intesa = numbers.account("Intesa")
        payments.chosen(Wallet, intesa)
        payments.capture(Wallet, "12,50 € con Intesa Credit ••1501", title = "CONAD")
        paidFrom() shouldBe mapOf("CONAD" to (intesa.id to null))

        // when
        val gold = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
        payments.actions.setCardAccount("1501", intesa.id, gold)

        // then
        paidFrom() shouldBe mapOf("CONAD" to (intesa.id to gold))

        // when: it's another one, new too
        val blue = payments.creditCard(intesa, "Visa Blue", chargeDay = 10)
        payments.actions.setCardAccount("1501", intesa.id, blue)

        // then
        paidFrom() shouldBe mapOf("CONAD" to (intesa.id to blue))
    }

    @Test
    fun `a payment that a person took off the credit card, or put on it, stays there`() = runTest {
        // given: the bank's app isn't given an account, and its cards were called credit and debit
        val intesa = numbers.account("Intesa")
        val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
        payments.chosen(Wallet, intesa)
        payments.chosen(IntesaApp, intesa, guessed = true)
        payments.capture(Wallet, "1,00 € con Intesa Credit ••1501", title = "BAR ROMA", at = Noon.minusSeconds(9000))
        payments.capture(Wallet, "2,00 € con Intesa Debit ••7733", title = "BAR ROMA", at = Noon.minusSeconds(8000))
        payments.capture(IntesaApp, "Hai pagato 9,00 € presso ZARA con la tua carta che termina in 1501")
        payments.capture(IntesaApp, "Hai pagato 8,00 € presso IKEA con la tua carta che termina in 7733")
        val zara = numbers.transactionDao.findAll().single { it.title == "ZARA" }
        val ikea = numbers.transactionDao.findAll().single { it.title == "IKEA" }
        zara.creditCardId shouldBe card.value
        ikea.creditCardId shouldBe null
        numbers.transactionDao.save(zara.copy(creditCardId = null))
        numbers.transactionDao.save(ikea.copy(creditCardId = card.value))
        val changed = mapOf("ZARA" to (intesa.id to null), "IKEA" to (intesa.id to card))

        // when: the wallet tells of them too, then the bank's app is confirmed
        payments.capture(Wallet, "9,00 € con Intesa Credit ••1501", title = "ZARA", at = Noon.plusSeconds(60))
        payments.capture(Wallet, "8,00 € con Intesa Debit ••7733", title = "IKEA", at = Noon.plusSeconds(60))
        paidFrom().filterKeys { it in changed } shouldBe changed
        payments.actions.setAppAccount(IntesaApp, intesa.id, creditCard = null)

        // then
        paidFrom().filterKeys { it in changed } shouldBe changed
    }

    @Test
    fun `a debit card that pays with another one says nothing of the one it pays with`() = runTest {
        // given: Curve's card in the wallet, over the bank's credit card
        val intesa = numbers.account("Intesa")
        val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
        payments.chosen(Wallet, intesa)
        payments.chosen(IntesaApp, intesa, creditCard = card)

        // when
        payments.capture(Wallet, "12,50 € con Curve Debit ••9876", title = "CONAD")
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CRV*CONAD", at = Noon.plusSeconds(5))
        payments.capture(IntesaApp, "Hai pagato 4,20 € presso CRV*BAR ROMA", at = Noon.plusSeconds(60))
        payments.capture(Wallet, "4,20 € con Curve Debit ••9876", title = "BAR ROMA", at = Noon.plusSeconds(65))

        // then
        paidFrom().values.toList() shouldBe listOf(intesa.id to card, intesa.id to card)
    }

    /** The account and the credit card that each payment added is on, by its title. */
    private suspend fun paidFrom(): Map<String?, Pair<AccountId, CreditCardId?>> =
        payments.transactions().filterIsInstance<Expense>()
            .associate { it.title?.value to (it.account to it.metadata.creditCard) }
}

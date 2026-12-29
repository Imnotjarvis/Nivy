package com.nivy.domain.notification

import com.nivy.base.model.TransactionType
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.primitive.AssetCode
import com.nivy.domain.notification.PaymentsFixture.Companion.IntesaApp
import com.nivy.domain.notification.PaymentsFixture.Companion.Noon
import com.nivy.domain.notification.PaymentsFixture.Companion.PayPal
import com.nivy.domain.notification.PaymentsFixture.Companion.RevolutApp
import com.nivy.domain.notification.PaymentsFixture.Companion.Wallet
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class CapturePaymentNotificationUseCaseTest {
    private val payments = PaymentsFixture()
    private val numbers = payments.numbers

    @Test
    fun `a chosen app's payment is added on its account, titled and in its shop's category`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        val groceries = payments.category("Groceries", intesa, "Conad Superstore")

        // when
        val told = payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD SUPERSTORE")

        // then
        val expense = added().single()
        expense.value.amount.value shouldBe 12.5
        expense.value.asset shouldBe AssetCode.EUR
        expense.account shouldBe intesa.id
        expense.title?.value shouldBe "CONAD SUPERSTORE"
        expense.category?.value shouldBe groceries
        expense.time shouldBe Noon
        expense.settled shouldBe true
        val kept = payments.kept().single()
        kept.outcome shouldBe Outcome.Added.name
        kept.transactionId shouldBe expense.id.value
        kept.appName shouldBe "Intesa Sanpaolo"
        told shouldBe PaymentAdded(kept.id, expense.id, expense.value, "CONAD SUPERSTORE", paidFrom = "Intesa")
    }

    @Test
    fun `several banks' payment notifications each add their expense, with its amount and shop`() = runTest {
        // given: a real one with a balance line, thousands with a card, and English
        val account = numbers.account("Everyday")
        val texts = mapOf(
            RevolutApp to "Hai pagato 10 € presso Vega Carburanti ⛽\n⚠️ Saldo: 24,53 €",
            "test.bank.nexi" to "Autorizzato pagamento di 1.234,56 EUR presso Mediaworld con carta ****1234",
            "test.bank.n26" to "You spent €23.49 at Lidl",
        )
        texts.keys.forEach { payments.chosen(it, account) }

        // when
        texts.forEach { (app, text) -> payments.capture(app, text) }

        // then
        added().map { it.value.amount.value to it.title?.value }.toSet() shouldBe
            setOf(10.0 to "Vega Carburanti", 1234.56 to "Mediaworld", 23.49 to "Lidl")
    }

    @Test
    fun `the payment, what's kept of its notification and its shop land together`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))

        // when
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")

        // then
        payments.landed shouldContainExactly listOf(Triple(1, 1, 1))
    }

    @Test
    fun `nothing is read of an app that isn't chosen, or while it's off`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))

        // when
        payments.capture(RevolutApp, "Hai pagato 12,50 € presso CONAD").shouldBeNull()
        payments.preferences.setPaymentsFromNotifications(false)
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD").shouldBeNull()

        // then
        payments.transactions().shouldBeEmpty()
        payments.kept().shouldBeEmpty()
    }

    @Test
    fun `the same notifications read again, as when the reader starts, add nothing`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))
        val shade = listOf(
            payments.handed(IntesaApp, "Hai pagato 12,50 € presso CONAD", at = Noon.minusSeconds(7200)),
            payments.handed(IntesaApp, "Hai pagato 3,00 € presso BAR ROMA", at = Noon.minusSeconds(60)),
            payments.handed(IntesaApp, "Pagamento rifiutato presso ZARA", at = Noon),
        )
        shade.forEach { payments.capture.capture(it) }
        val before = payments.kept()

        // when: the next day, in another order
        payments.now += Duration.ofDays(1)
        val told = shade.reversed().map { payments.capture.capture(it) }

        // then
        told shouldBe listOf(null, null, null)
        added().size shouldBe 2
        payments.kept() shouldBe before
    }

    @Test
    fun `one still in the shade after what became of it is gone isn't added again`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))
        val left = payments.handed(IntesaApp, "Hai pagato 12,50 € presso CONAD")
        payments.capture.capture(left)
        payments.actions.undo(payments.kept().single().id)

        // when
        payments.now += Duration.ofDays(31)
        payments.capture(IntesaApp, "Hai pagato 3,00 € presso BAR ROMA")
        payments.capture.capture(left)

        // then
        added().map { it.value.amount.value } shouldBe listOf(3.0)
        payments.kept().single().merchant shouldBe "BAR ROMA"
    }

    @Test
    fun `a bank and a wallet telling of one payment at once add one expense`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)

        // when
        listOf(
            async { payments.capture(IntesaApp, "Hai pagato 12,50 € con la carta *1501 da CONAD") },
            async { payments.capture(Wallet, "12,50 € con Carta Visa ••1501", title = "CONAD") },
        ).awaitAll()

        // then
        added().size shouldBe 1
        payments.kept().map { it.outcome }.toSet() shouldBe setOf(Outcome.Added.name, Outcome.SamePayment.name)
    }

    @Test
    fun `a bank, PayPal and a wallet telling of one payment add one expense`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        listOf(IntesaApp, PayPal, Wallet).forEach { payments.chosen(it, intesa) }

        // when
        payments.capture(IntesaApp, "Hai pagato 12,50 € con la carta *1501 presso PAYPAL *CONAD")
        payments.capture(PayPal, "Hai pagato 12,50 € a CONAD", at = Noon.plusSeconds(3))
        payments.capture(Wallet, "12,50 € con PayPal", title = "CONAD", at = Noon.plusSeconds(6))

        // then
        added().size shouldBe 1
        payments.list.load().notAdded.shouldBeEmpty()
    }

    @Test
    fun `a PayPal purchase that the bank account is debited for two days later is added once`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        listOf(IntesaApp, PayPal).forEach { payments.chosen(it, intesa) }

        // when
        payments.capture(PayPal, "Hai pagato 60,00 € EUR a Zalando")
        payments.now += Duration.ofDays(2)
        payments.capture(IntesaApp, "Addebito diretto di 60,00 € da parte di PAYPAL EUROPE").shouldBeNull()

        // then
        added().single().title?.value shouldBe "Zalando"
        payments.list.load().notAdded.single().why shouldBe Why.LikelyRepeat
    }

    @Test
    fun `an app with one notification for all its payments has each added, or listed`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))
        listOf(
            "Hai pagato 1,50 € presso BAR ROMA",
            "Hai pagato 5,00 € presso EDICOLA",
            "Hai pagato 1,50 € presso ATM MILANO alle 12:20",
            "Hai pagato 1,50 € presso ATM MILANO alle 12:30",
        ).forEachIndexed { i, text ->
            // when
            payments.capture(IntesaApp, text, at = Noon.plusSeconds(600L * i), key = "one for all")
        }

        // then
        added().map { it.title?.value } shouldContainExactlyInAnyOrder listOf("BAR ROMA", "EDICOLA", "ATM MILANO")
        payments.list.load().notAdded.single().let { it.why to it.shop } shouldBe (Why.LikelyRepeat to "ATM MILANO")
    }

    @Test
    fun `a wallet's payment from another account than the bank's is listed, to be added by a tap`() = runTest {
        // given: the wallet's card has the account of a bank whose app isn't chosen
        val intesa = numbers.account("Intesa")
        val revolut = numbers.account("Revolut")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)
        payments.actions.setCardAccount("7733", revolut.id, creditCard = null)

        // when
        payments.capture(IntesaApp, "Hai pagato 10,00 € presso VEGA CARBURANTI")
        payments.capture(Wallet, "10,00 € con Mastercard ••7733", title = "Farmacia", at = Noon.plusSeconds(1800))

        // then
        added().single().account shouldBe intesa.id
        payments.list.load().added.single().otherApp.shouldBeNull()
        val listed = payments.list.load().notAdded.single()
        listed.why shouldBe Why.LikelyRepeat

        // when
        payments.actions.add(listed.id)

        // then
        added().map { it.account }.toSet() shouldBe setOf(intesa.id, revolut.id)
    }

    @Test
    fun `the bank's own notification moves a payment from the account guessed for the wallet's card`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val revolut = numbers.account("Revolut")
        payments.chosen(Wallet, intesa)
        payments.chosen(RevolutApp, revolut, creditCard = payments.creditCard(revolut, "Visa Gold", chargeDay = 15))
        payments.capture(Wallet, "12,50 € con Mastercard ••7733")
        payments.kept().single().guessedAccount shouldBe intesa.id.value

        // when
        val told = payments.capture(RevolutApp, "Hai pagato 12,50 € presso CONAD", at = Noon.plusSeconds(5))

        // then
        told?.paidFrom shouldBe "Visa Gold"
        val expense = added().single()
        expense.account shouldBe revolut.id
        expense.time shouldBe Instant.parse("2026-12-15T12:00:00Z")
        expense.title?.value shouldBe "CONAD"
        payments.kept().map { it.guessedAccount } shouldBe listOf(null, null)
    }

    @Test
    fun `the bank's own notification leaves a payment where a person moved it, and one on a card they gave`() =
        runTest {
            // given
            val intesa = numbers.account("Intesa")
            val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
            val cash = numbers.account("Cash")
            payments.chosen(Wallet, intesa)
            payments.chosen(IntesaApp, intesa)
            payments.capture(Wallet, "4,20 € con Mastercard ••7733", title = "Bar Roma")
            numbers.transactionDao.save(numbers.transactionDao.findAll().single().copy(accountId = cash.id.value))
            payments.capture(Wallet, "9,00 € con Visa ••1501", title = "Conad")
            payments.actions.setCardAccount("1501", intesa.id, card)

            // when
            payments.capture(IntesaApp, "Hai pagato 4,20 € presso BAR ROMA", at = Noon.plusSeconds(5))
            payments.capture(IntesaApp, "Hai pagato 9,00 € presso CONAD", at = Noon.plusSeconds(9))

            // then
            added().associate { it.title?.value to (it.account to it.metadata.creditCard) } shouldBe
                mapOf("Bar Roma" to (cash.id to null), "Conad" to (intesa.id to card))
        }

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
        payments.capture(RevolutApp, "Hai pagato 3,00 € presso EDICOLA", at = payments.now.plusSeconds(5))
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
    fun `all data deleted just before a payment is saved leaves nothing of it`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.asOneStarts = {
            runBlocking {
                payments.sources.deleteAll()
                numbers.accounts.deleteById(intesa.id)
            }
        }

        // when
        val told = payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")

        // then
        told.shouldBeNull()
        numbers.transactionDao.findAll().shouldBeEmpty()
        payments.kept().shouldBeEmpty()
    }

    @Test
    fun `the second app's shop titles the payment, in its category, when the first had none`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)
        val groceries = payments.category("Groceries", intesa, "CONAD")
        payments.capture(IntesaApp, "Hai pagato 12,50 € con la carta *1501")
        added().single().title.shouldBeNull()

        // when
        val told = payments.capture(Wallet, "12,50 € con Carta Visa ••1501", title = "CONAD")

        // then
        val payment = added().single()
        val first = payments.kept().single { it.outcome == Outcome.Added.name }
        told shouldBe PaymentAdded(first.id, payment.id, payment.value, "CONAD", "Intesa", isNew = false)
        added().single().title?.value shouldBe "CONAD"
        added().single().category?.value shouldBe groceries
        payments.kept().find { it.outcome == Outcome.Added.name }?.merchant shouldBe "CONAD"
    }

    @Test
    fun `the second app's shop leaves alone a title or a category that a person gave it`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)
        payments.capture(IntesaApp, "Hai pagato 12,50 € con la carta *1501")
        val gift = UUID.randomUUID()
        numbers.transactionDao.save(numbers.transactionDao.findAll().single().copy(categoryId = gift))

        // when
        val told = payments.capture(Wallet, "12,50 € con Carta Visa ••1501", title = "CONAD")

        // then
        told.shouldBeNull()
        added().single().title.shouldBeNull()
        added().single().category?.value shouldBe gift
    }

    @Test
    fun `paid with a credit card, it's on the card's charge date and keeps the day of the purchase`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
        payments.chosen(IntesaApp, intesa, creditCard = card)

        // when
        val told = payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")

        // then
        val expense = added().single()
        expense.time shouldBe Instant.parse("2026-12-15T12:00:00Z")
        expense.metadata.purchaseDateTime shouldBe Noon
        expense.metadata.creditCard shouldBe card
        told?.paidFrom shouldBe "Visa Gold"
    }

    @Test
    fun `a wallet's known card pays from its account, and one not known yet from the wallet's, as a guess`() =
        runTest {
            // given
            val intesa = numbers.account("Intesa")
            val revolut = numbers.account("Revolut")
            payments.chosen(Wallet, intesa)
            payments.sources.save(PaymentSourceEntity(PaymentSourceEntity.Card, "1501", null, revolut.id.value))

            // when
            payments.capture(Wallet, "12,50 € con Carta Visa ••1501", title = "CONAD")
            payments.capture(Wallet, "4,20 € con Mastercard ••7733", title = "Bar Roma")

            // then
            added().associate { it.title?.value to it.account } shouldBe
                mapOf("CONAD" to revolut.id, "Bar Roma" to intesa.id)
            payments.kept().associate { it.card to it.guessedAccount } shouldBe
                mapOf("1501" to null, "7733" to intesa.id.value)
        }

    @Test
    fun `two equal payments, one entered by hand, are one by hand and one added`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        val byHand = numbers.expense(intesa, 1.2, on = Noon.minusSeconds(900))

        // when: over ten minutes apart
        payments.capture(IntesaApp, "Hai pagato 1,20 € presso BAR ROMA alle 11:44", at = Noon.minusSeconds(890))
        payments.capture(IntesaApp, "Hai pagato 1,20 € presso BAR ROMA alle 11:58")

        // then
        added().size shouldBe 2
        val (second, first) = payments.kept()
        first.why shouldBe Why.AddedByHand.name
        first.transactionId shouldBe byHand
        second.outcome shouldBe Outcome.Added.name
    }

    @Test
    fun `one read long after it was posted finds the payment entered by hand meanwhile`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        numbers.expense(intesa, 12.5, on = Noon.minusSeconds(600))

        // when: posted 8 hours ago, read as reading was turned on
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD", at = Noon.minusSeconds(28_800))

        // then
        payments.kept().single().why shouldBe Why.AddedByHand.name
        added().size shouldBe 1
    }

    @Test
    fun `an expense by hand from over an hour before, or of another account, isn't that payment`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        numbers.expense(intesa, 12.5, on = Noon.minusSeconds(3700))
        numbers.expense(numbers.account("Cash"), 12.5, on = Noon)

        // when
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")

        // then
        payments.kept().single().outcome shouldBe Outcome.Added.name
    }

    @Test
    fun `while a wallet's card or a new app is a guess, a payment by hand is found on any account`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val revolut = numbers.account("Revolut")
        payments.chosen(Wallet, intesa)
        payments.chosen(RevolutApp, intesa, guessed = true)
        numbers.expense(revolut, 4.2, on = Noon.minusSeconds(60))
        numbers.expense(revolut, 8.0, on = Noon.minusSeconds(60))

        // when
        payments.capture(Wallet, "4,20 € con Mastercard ••7733", title = "Bar Roma")
        payments.capture(RevolutApp, "Hai pagato 8,00 € presso BAR ROMA")

        // then
        payments.kept().map { it.why } shouldBe listOf(Why.AddedByHand.name, Why.AddedByHand.name)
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

    @Test
    fun `a credit card's purchase by hand is found by when it was made, not when it's charged`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
        payments.chosen(IntesaApp, intesa, creditCard = card)
        numbers.transactionDao.save(
            payments.expense(intesa, 12.5, Instant.parse("2026-12-15T11:55:00Z"))
                .copy(purchaseDateTime = Noon.minusSeconds(300), creditCardId = card.value)
        )

        // when
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")

        // then
        payments.kept().single().why shouldBe Why.AddedByHand.name
    }

    @Test
    fun `money moved by hand to another account is the payment that tops it up`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        numbers.transfer(from = intesa, to = numbers.account("Revolut"), amount = 50.0, on = Noon.minusSeconds(60))

        // when
        payments.capture(IntesaApp, "Hai pagato 50,00 € presso REVOLUT")

        // then
        payments.kept().single().why shouldBe Why.AddedByHand.name
    }

    @Test
    fun `a planned payment within 3 days isn't added again, due or paid`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        numbers.planned(intesa, TransactionType.EXPENSE, 650.0, Noon.plus(Duration.ofDays(3)), rule = UUID.randomUUID())
        numbers.transactionDao.save(paidPlan(intesa.id.value, 9.99, paid = Noon.minus(Duration.ofDays(2))))
        // Paid weeks ahead of its day, which is today.
        numbers.transactionDao.save(
            paidPlan(intesa.id.value, 30.0, paid = Noon.minus(Duration.ofDays(20)), due = Noon)
        )

        // when
        payments.capture(IntesaApp, "Hai pagato 650,00 € presso IMMOBILIARE")
        payments.capture(IntesaApp, "Hai pagato 9,99 € presso NETFLIX")
        payments.capture(IntesaApp, "Hai pagato 30,00 € presso PALESTRA")

        // then
        payments.kept().map { it.why } shouldBe List(3) { Why.Planned.name }
        payments.transactions().size shouldBe 3
    }

    @Test
    fun `a planned payment 4 days away, or matched before, doesn't keep one out`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        numbers.planned(intesa, TransactionType.EXPENSE, 650.0, Noon.plus(Duration.ofDays(4)), rule = UUID.randomUUID())
        numbers.planned(intesa, TransactionType.EXPENSE, 9.99, Noon, rule = UUID.randomUUID())

        // when
        payments.capture(IntesaApp, "Hai pagato 650,00 € presso IMMOBILIARE")
        payments.capture(IntesaApp, "Hai pagato 9,99 € presso NETFLIX")
        payments.capture(IntesaApp, "Hai pagato 9,99 € presso SPOTIFY")

        // then
        payments.kept().associate { it.merchant to it.why } shouldBe
            mapOf("IMMOBILIARE" to null, "NETFLIX" to Why.Planned.name, "SPOTIFY" to null)
    }

    @Test
    fun `the wallet's copy of a payment entered by hand isn't added`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)
        numbers.expense(intesa, 12.5, on = Noon.minusSeconds(60))

        // when
        payments.capture(IntesaApp, "Hai pagato 12,50 € con la carta *1501 da CONAD")
        payments.capture(Wallet, "12,50 € con Carta Visa ••1501", title = "CONAD")

        // then
        added().size shouldBe 1
        payments.list.load().notAdded.single().why shouldBe Why.AddedByHand
    }

    @Test
    fun `a payment abroad is added as the bank counts it, and the wallet's in dollars gives way to it`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)

        // when
        payments.capture(Wallet, "$50.00 with Visa ••1501", title = "Joe's Diner")
        payments.capture(IntesaApp, "Hai pagato 50,00 $ (47,10 €) con la carta *1501 presso JOE'S DINER")

        // then
        added().single().value.amount.value shouldBe 47.1
        payments.list.load().notAdded.shouldBeEmpty()
        payments.list.load().added.single().otherApp shouldBe "Google Wallet"
    }

    @Test
    fun `a payment abroad that the bank told of first isn't listed again in dollars`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)

        // when
        payments.capture(IntesaApp, "Hai pagato 50,00 $ (47,10 €) con la carta *1501 presso JOE'S DINER")
        payments.capture(Wallet, "50.00 USD with Visa ••1501", title = "Joe's Diner", at = Noon.plusSeconds(60))

        // then
        payments.list.load().added.single().otherApp shouldBe "Google Wallet"
        payments.list.load().notAdded.shouldBeEmpty()
    }

    @Test
    fun `a payment keeps the shop named by the one it takes the place of`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)
        val dinner = payments.category("Dinner", intesa, "Joe's Diner")

        // when
        payments.capture(Wallet, "$50.00 with Visa ••1501", title = "Joe's Diner")
        val told = payments.capture(IntesaApp, "Hai pagato 50,00 $ (47,10 €) con la carta *1501")

        // then
        added().single().title?.value shouldBe "Joe's Diner"
        added().single().category?.value shouldBe dinner
        told?.shop shouldBe "Joe's Diner"
    }

    @Test
    fun `a payment deleted from Nivy keeps its copy out, and lists the same words again`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)
        payments.capture(IntesaApp, "Hai pagato 12,50 € con la carta *1501 da CONAD", key = "first")
        numbers.transactions.deleteById(added().single().id)

        // when
        payments.capture(IntesaApp, "Hai pagato 12,50 € con la carta *1501 da CONAD", key = "again")
        payments.capture(Wallet, "12,50 € con Carta Visa ••1501", title = "CONAD")

        // then
        payments.transactions().shouldBeEmpty()
        payments.list.load().notAdded.map { it.why }.toSet() shouldBe setOf(null, Why.LikelyRepeat)
    }

    @Test
    fun `one on hold, refused, without an amount or hidden by the phone is kept with why`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))

        // when
        payments.capture(IntesaApp, "Pagamento rifiutato presso ZARA")
        payments.capture(IntesaApp, "Hai effettuato un pagamento presso ZARA")
        payments.capture(IntesaApp, PaymentsFixture.HiddenText)
        payments.capture(IntesaApp, "Il tuo codice è 123456")

        // then
        payments.transactions().shouldBeEmpty()
        payments.kept().map { it.why }.toSet() shouldBe
            setOf(Why.Declined.name, Why.NoAmount.name, Why.Hidden.name)
    }

    @Test
    fun `an app whose account is gone keeps its payments, not added`() = runTest {
        // given
        val gone = numbers.account("Gone")
        payments.chosen(IntesaApp, gone)
        numbers.accounts.deleteById(gone.id)

        // when
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")

        // then
        payments.kept().single().why shouldBe Why.NoAccount.name
        payments.transactions().shouldBeEmpty()
    }

    @Test
    fun `a person who doesn't want to be told isn't, and the payment is added`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))
        payments.preferences.setTellPayments(false)

        // when
        val told = payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")

        // then
        told.shouldBeNull()
        added().size shouldBe 1
    }

    @Test
    fun `the pages hear of what's kept, and of a transaction only when one is added`() =
        runTest(UnconfinedTestDispatcher()) {
            // given
            payments.chosen(IntesaApp, numbers.account("Intesa"))
            val heard = mutableListOf<DataWriteEvent>()
            backgroundScope.launch { payments.dataObserver.writeEvents.collect { heard += it } }

            // when
            payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")

            // then
            heard shouldBe listOf(DataWriteEvent.PaymentNotificationsChanged, DataWriteEvent.TransactionsChanged)

            // when
            heard.clear()
            payments.capture(IntesaApp, "Hai ricevuto 57 € da Marco")

            // then
            heard shouldBe listOf(DataWriteEvent.PaymentNotificationsChanged)
        }

    private suspend fun added(): List<Expense> = payments.transactions().filterIsInstance<Expense>()
        // Not those that only teach a shop's category.
        .filter { it.time.isAfter(Instant.parse("2026-01-01T00:00:00Z")) }

    private suspend fun paidFrom(): Map<String?, Pair<AccountId, CreditCardId?>> =
        added().associate { it.title?.value to (it.account to it.metadata.creditCard) }

    private fun paidPlan(account: UUID, amount: Double, paid: Instant, due: Instant = paid) = TransactionEntity(
        accountId = account,
        type = TransactionType.EXPENSE,
        amount = amount,
        dateTime = paid,
        paidForDateTime = due,
        recurringRuleId = UUID.randomUUID(),
    )
}

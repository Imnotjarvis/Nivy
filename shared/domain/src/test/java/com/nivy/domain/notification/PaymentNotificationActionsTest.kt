package com.nivy.domain.notification

import com.nivy.base.model.TransactionType
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getFromValue
import com.nivy.domain.Undoable
import com.nivy.domain.notification.PaymentsFixture.Companion.IntesaApp
import com.nivy.domain.notification.PaymentsFixture.Companion.Noon
import com.nivy.domain.notification.PaymentsFixture.Companion.RevolutApp
import com.nivy.domain.notification.PaymentsFixture.Companion.Wallet
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class PaymentNotificationActionsTest {
    private val payments = PaymentsFixture()
    private val numbers = payments.numbers
    private val actions = payments.actions

    // ---- Undo and Add

    @Test
    fun `Undo deletes the expense and only lists its repeat, and Add adds it again`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD", key = "first")
        val id = payments.kept().single().id

        // when
        actions.undo(id)
        payments.now += Duration.ofMinutes(10)
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD", key = "again")

        // then
        payments.transactions().shouldBeEmpty()
        payments.list.load().notAdded.map { it.why } shouldBe listOf(Why.LikelyRepeat, null)

        // when
        actions.add(id) shouldBe AddResult.Added

        // then
        val expense = payments.transactions().single().shouldBeInstanceOf<Expense>()
        expense.value.amount.value shouldBe 12.5
        expense.time shouldBe Noon
        expense.title?.value shouldBe "CONAD"
        payments.list.load().added.single().transaction shouldBe expense
    }

    @Test
    fun `a second tap on Undo or Add changes nothing`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))
        payments.capture(IntesaApp, "Hai ricevuto 57 € da Marco")
        val id = payments.kept().single().id

        // when
        val results = listOf(async { actions.add(id) }, async { actions.add(id) }).awaitAll()

        // then
        results shouldBe listOf(AddResult.Added, AddResult.Added)
        payments.transactions().size shouldBe 1

        // when
        listOf(async { actions.undo(id) }, async { actions.undo(id) }).awaitAll()

        // then
        payments.transactions().shouldBeEmpty()
        payments.kept().single().outcome shouldBe Outcome.Undone.name
    }

    @Test
    fun `a payment added by a tap just as the other app tells of it is added once`() = runTest {
        // given: the wallet's in dollars, which the bank is about to count in euros
        val intesa = numbers.account("Intesa")
        numbers.rate("USD", perEuro = 1.06)
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)
        payments.capture(Wallet, "50.00 USD with Visa ••1501", title = "Joe's Diner")
        val id = payments.list.load().notAdded.single().id

        // when
        payments.asOneStarts = {
            launch { actions.add(id) }
            runCurrent()
        }
        payments.capture(IntesaApp, "Hai pagato 50,00 USD (47,10 €) con la carta *1501 presso JOE'S DINER")
        runCurrent()

        // then
        payments.transactions().size shouldBe 1
        payments.list.load().added.size shouldBe 1
        payments.list.load().notAdded.shouldBeEmpty()
    }

    @Test
    fun `what's undone or added, what's kept of its notification and its shop land together`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")
        val id = payments.kept().single().id
        payments.shops.deleteAll()
        payments.landed.clear()

        // when
        actions.undo(id)
        actions.add(id)

        // then
        payments.landed shouldBe listOf(Triple(0, 1, 0), Triple(1, 1, 1))
    }

    @Test
    fun `what the editor saves lands together with what's kept of its notification`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.capture(IntesaApp, "Hai effettuato un pagamento presso CONAD")
        val expense = payments.expense(intesa, 12.5, Noon)
        payments.landed.clear()
        var begun = false
        payments.asOneStarts = { begun = true }

        // when
        actions.addedAs(payments.kept().single().id, TransactionId(expense.id)) {
            begun shouldBe true
            numbers.transactionDao.save(expense)
        }

        // then
        payments.landed shouldBe listOf(Triple(1, 1, 0))
        payments.kept().single().transactionId shouldBe expense.id
    }

    @Test
    fun `money received is added as an income, and money sent as an expense`() = runTest {
        // given
        val revolut = numbers.account("Revolut")
        payments.chosen(RevolutApp, revolut)
        payments.capture(RevolutApp, "Hai ricevuto 57 € da Marco")
        payments.capture(RevolutApp, "Hai inviato 28 € a Giulia")

        // when
        payments.kept().forEach { actions.add(it.id) shouldBe AddResult.Added }

        // then
        val transactions = payments.transactions()
        transactions.filterIsInstance<Income>().single().let { it.value.amount.value to it.title?.value } shouldBe
            (57.0 to "Marco")
        transactions.filterIsInstance<Expense>().single().let { it.value.amount.value to it.title?.value } shouldBe
            (28.0 to "Giulia")
        payments.list.load().notAdded.shouldBeEmpty()
    }

    @Test
    fun `a likely repeat, one by hand and one planned are added by a tap`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        numbers.expense(intesa, 5.0)
        numbers.expense(intesa, 7.0, on = Noon)
        numbers.planned(intesa, TransactionType.EXPENSE, 9.0, Noon, rule = UUID.randomUUID())
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD", key = "first")
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD", key = "again")
        payments.capture(IntesaApp, "Hai pagato 7,00 € presso BAR ROMA")
        payments.capture(IntesaApp, "Hai pagato 9,00 € presso NETFLIX")
        val notAdded = payments.list.load().notAdded
        notAdded.map { it.why }.toSet() shouldBe setOf(Why.LikelyRepeat, Why.AddedByHand, Why.Planned)

        // when
        notAdded.forEach { actions.add(it.id) shouldBe AddResult.Added }

        // then
        payments.list.load().added.size shouldBe 4
        payments.list.load().notAdded.shouldBeEmpty()
    }

    @Test
    fun `another currency is added at the day's rate, and left to the person without one`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.capture(IntesaApp, "You paid 20.00 GBP at Boots")
        val id = payments.kept().single().id

        // when
        val without = actions.add(id)

        // then
        without shouldBe AddResult.FillIn(
            id = id,
            time = Noon,
            type = TransactionType.EXPENSE,
            account = intesa.id,
            creditCard = null,
            amount = null,
            title = "Boots",
            category = null,
        )
        payments.transactions().shouldBeEmpty()

        // when
        numbers.rate("GBP", perEuro = 0.8)
        actions.add(id) shouldBe AddResult.Added

        // then
        payments.transactions().single().getFromValue().amount.value shouldBe 25.0
    }

    @Test
    fun `what only the person knows is left to the editor`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
        payments.chosen(IntesaApp, intesa, creditCard = card)
        payments.capture(IntesaApp, "Hai prelevato 50 €")
        payments.capture(IntesaApp, "Movimento carta di 12,50 €")
        payments.capture(IntesaApp, PaymentsFixture.HiddenText)

        // when
        val fillIns = payments.kept().associate { row ->
            row.why to actions.add(row.id).shouldBeInstanceOf<AddResult.FillIn>()
        }

        // then
        fillIns.mapValues { (_, it) -> it.type to it.amount } shouldBe mapOf(
            Why.Cash.name to (TransactionType.TRANSFER to 50.0),
            Why.Unread.name to (TransactionType.EXPENSE to 12.5),
            Why.Hidden.name to (TransactionType.EXPENSE to null),
        )
        fillIns.values.map { it.account to it.creditCard }.toSet() shouldBe setOf(intesa.id to card)
        payments.transactions().shouldBeEmpty()
    }

    @Test
    fun `without its account, the editor starts without one, and with the amount in the base currency`() = runTest {
        // given
        val gone = numbers.account("Gone")
        payments.chosen(IntesaApp, gone)
        numbers.accounts.deleteById(gone.id)
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")
        payments.capture(IntesaApp, "You paid 20.00 GBP at Boots")

        // when
        val fillIns = payments.kept().map { actions.add(it.id).shouldBeInstanceOf<AddResult.FillIn>() }

        // then
        fillIns.associate { it.title to it.amount } shouldBe mapOf("CONAD" to 12.5, "Boots" to null)
        fillIns.map { it.account } shouldBe listOf(null, null)
    }

    @Test
    fun `without its account, the amount is in the currency of the account the editor starts on`() = runTest {
        // given
        val gone = numbers.account("Gone")
        numbers.account("Intesa")
        val dollars = numbers.account("Dollars", currency = "USD")
        payments.preferences.setLastSelectedAccountId(dollars.id.value.toString())
        payments.chosen(IntesaApp, gone)
        numbers.accounts.deleteById(gone.id)
        payments.capture(IntesaApp, "You paid 25.00 EUR at Esselunga")
        val id = payments.kept().single().id

        // when
        val without = actions.add(id).shouldBeInstanceOf<AddResult.FillIn>()
        numbers.rate("USD", perEuro = 1.2)
        val withRate = actions.add(id).shouldBeInstanceOf<AddResult.FillIn>()

        // then
        without.account to without.amount shouldBe (dollars.id to null)
        withRate.account to withRate.amount shouldBe (dollars.id to 30.0)
    }

    @Test
    fun `nothing is added for a refusal or a hold, or a notification that's gone`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))
        payments.capture(IntesaApp, "Pagamento rifiutato presso ZARA")

        // then
        actions.add(payments.kept().single().id) shouldBe AddResult.Nothing
        actions.add(UUID.randomUUID()) shouldBe AddResult.Nothing
    }

    @Test
    fun `one filled in is added as what the editor saved, and the wallet's copy of it isn't`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)
        payments.capture(IntesaApp, "Hai effettuato un pagamento presso CONAD")
        val id = payments.kept().single().id
        val saved = numbers.expense(intesa, 12.5, on = Noon)

        // when
        actions.addedAs(id, TransactionId(saved)) {}
        payments.capture(Wallet, "12,50 € con Carta Visa ••1501", title = "CONAD")

        // then
        val listed = payments.list.load()
        listed.notAdded.shouldBeEmpty()
        listed.added.single().transaction.id shouldBe TransactionId(saved)
        listed.added.single().otherApp shouldBe "Google Wallet"
        payments.transactions().size shouldBe 1
    }

    @Test
    fun `one filled in stays alone when the wallet's copy was added while the editor was open`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)
        payments.capture(IntesaApp, "Movimento carta di 12,50 €")
        val id = payments.kept().single().id
        actions.add(id).shouldBeInstanceOf<AddResult.FillIn>()
        payments.capture(Wallet, "12,50 € con Carta Visa ••1501", title = "CONAD")
        payments.transactions().size shouldBe 1

        // when
        val saved = numbers.expense(intesa, 12.5, on = Noon)
        repeat(2) { actions.addedAs(id, TransactionId(saved)) {} }

        // then
        payments.transactions().single().id shouldBe TransactionId(saved)
        payments.list.load().added.single().transaction.id shouldBe TransactionId(saved)
        payments.list.load().notAdded.shouldBeEmpty()
    }

    @Test
    fun `a payment abroad added by a tap or in the editor isn't added again in euros`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)
        payments.capture(Wallet, "$50.00 with Visa ••1501", title = "Joe's Diner")
        val filledIn = payments.kept().single().id
        actions.addedAs(filledIn, TransactionId(numbers.expense(intesa, 47.5, on = Noon))) {}
        numbers.rate("USD", perEuro = 1.06)
        payments.capture(Wallet, "80.00 USD with Visa ••1501", title = "Best Buy")
        actions.add(payments.kept().single { it.id != filledIn }.id) shouldBe AddResult.Added

        // when
        payments.capture(IntesaApp, "Hai pagato 50,00 $ (47,10 €) con la carta *1501 presso JOE'S DINER")
        payments.capture(IntesaApp, "Hai pagato 80,00 $ (75,30 €) con la carta *1501 presso BEST BUY")

        // then
        payments.transactions().size shouldBe 2
        payments.list.load().notAdded.shouldBeEmpty()
    }

    @Test
    fun `one deleted a moment ago and added again can't be brought back beside it`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")
        val added = payments.transactions().single()
        numbers.transactions.deleteById(added.id)
        payments.undoOffers.offer(Undoable.DeletedTransaction(added)) { numbers.transactions.save(added) }

        // when
        actions.add(payments.kept().single().id) shouldBe AddResult.Added

        // then
        payments.undoOffers.current.value.shouldBeNull()
        payments.transactions().size shouldBe 1
    }

    // ---- What an app or a card pays from

    @Test
    fun `a card's account, once given, takes the payments guessed for it, as a person left them`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val revolut = numbers.account("Revolut")
        val card = payments.creditCard(revolut, "Visa Gold", chargeDay = 15)
        payments.chosen(Wallet, intesa)
        payments.capture(Wallet, "4,20 € con Mastercard ••7733", title = "Bar Roma")
        payments.capture(Wallet, "9,00 € con Visa ••1501", title = "Conad")
        val tip = numbers.transactionDao.findAll().single { it.title == "Bar Roma" }
            .copy(amount = 5.0, title = "Breakfast")
        numbers.transactionDao.save(tip)

        // when
        actions.setCardAccount("7733", revolut.id, card)

        // then
        val (moved, other) = payments.transactions().partition { it.id.value == tip.id }
        moved.single().shouldBeOn(revolut.id.value, amount = 5.0, at = Instant.parse("2026-12-15T12:00:00Z"))
        moved.single().title?.value shouldBe "Breakfast"
        moved.single().metadata.creditCard shouldBe card
        moved.single().metadata.purchaseDateTime shouldBe Noon
        other.single().getFromAccount() shouldBe intesa.id
        payments.kept().associate { it.card to it.guessedAccount } shouldBe
            mapOf("7733" to revolut.id.value, "1501" to intesa.id.value)

        // when: from now on
        payments.capture(Wallet, "3,00 € con Mastercard ••7733", title = "Bar Roma")

        // then
        payments.transactions().single { it.getFromValue().amount.value == 3.0 }.getFromAccount() shouldBe revolut.id
    }

    @Test
    fun `a guessed payment leaves the credit card it was on, back to the day it was made`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val revolut = numbers.account("Revolut")
        payments.chosen(Wallet, intesa, creditCard = payments.creditCard(intesa, "Visa Gold", chargeDay = 15))
        payments.capture(Wallet, "4,20 € con Mastercard ••7733", title = "Bar Roma")

        // when
        actions.setCardAccount("7733", revolut.id, creditCard = null)

        // then
        val moved = payments.transactions().single()
        moved.shouldBeOn(revolut.id.value, amount = 4.2, at = Noon)
        moved.metadata.creditCard.shouldBeNull()
        moved.metadata.purchaseDateTime.shouldBeNull()
    }

    @Test
    fun `a guessed payment moved to another currency is converted, and stays where it is without a rate`() = runTest {
        // given
        val dollars = numbers.account("Dollars", currency = "USD")
        val intesa = numbers.account("Intesa")
        payments.chosen(Wallet, intesa)
        payments.capture(Wallet, "4,00 € con Mastercard ••7733", title = "Bar Roma")

        // when
        actions.setCardAccount("7733", dollars.id, creditCard = null)

        // then
        payments.transactions().single().shouldBeOn(intesa.id.value, amount = 4.0, at = Noon)

        // when
        numbers.rate("USD", perEuro = 1.25)
        actions.setCardAccount("7733", dollars.id, creditCard = null)

        // then
        payments.transactions().single().shouldBeOn(dollars.id.value, amount = 5.0, at = Noon)
    }

    @Test
    fun `a guessed payment abroad moved to dollars is what the notification said, or a person since`() = runTest {
        // given
        val dollars = numbers.account("Dollars", currency = "USD")
        payments.chosen(Wallet, numbers.account("Intesa"))
        numbers.rate("USD", perEuro = 1.25)
        payments.capture(Wallet, "$50.00 (47,10 €) with Visa ••7733", title = "Joe's Diner")
        payments.capture(Wallet, "$80.00 (75,30 €) with Visa ••7733", title = "Best Buy")
        val shared = numbers.transactionDao.findAll().single { it.title == "Best Buy" }.copy(amount = 30.0)
        numbers.transactionDao.save(shared)

        // when
        actions.setCardAccount("7733", dollars.id, creditCard = null)

        // then
        val (half, whole) = payments.transactions().partition { it.id.value == shared.id }
        whole.single().shouldBeOn(dollars.id.value, amount = 50.0, at = Noon)
        half.single().shouldBeOn(dollars.id.value, amount = 37.5, at = Noon)
    }

    @Test
    fun `a card's account set right after a wrong one takes the payments along, but one a person moved`() = runTest {
        // given
        val revolut = numbers.account("Revolut")
        val n26 = numbers.account("N26")
        val cash = numbers.account("Cash")
        payments.chosen(Wallet, numbers.account("Intesa"))
        payments.capture(Wallet, "4,20 € con Mastercard ••7733", title = "Bar Roma")
        payments.capture(Wallet, "9,00 € con Mastercard ••7733", title = "Conad")
        actions.setCardAccount("7733", revolut.id, creditCard = null)
        val byHand = numbers.transactionDao.findAll().single { it.title == "Conad" }.copy(accountId = cash.id.value)
        numbers.transactionDao.save(byHand)

        // when
        actions.setCardAccount("7733", n26.id, creditCard = null)

        // then
        payments.transactions().associate { it.title?.value to it.getFromAccount() } shouldBe
            mapOf("Bar Roma" to n26.id, "Conad" to cash.id)
    }

    @Test
    fun `new apps' payments, read before their accounts are given, move to them then`() = runTest {
        // given: both start on the account used most
        val intesa = numbers.account("Intesa")
        val revolut = numbers.account("Revolut")
        val used = numbers.expense(intesa, 1.0, on = Noon.minus(Duration.ofDays(1)))
        actions.choose(mapOf(IntesaApp to "Intesa Sanpaolo", RevolutApp to "Revolut", Wallet to "Google Wallet"))
        actions.turnOn()
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")
        payments.capture(RevolutApp, "Hai pagato 8,00 € presso BAR ROMA")
        // Told by the wallet first, and by the bank that's charged.
        payments.capture(Wallet, "3,00 € con Mastercard ••7733", title = "EDICOLA")
        payments.capture(RevolutApp, "Hai pagato 3,00 € presso EDICOLA")
        payments.paymentSources.load().map { it.paidFrom?.guessed }.toSet() shouldBe setOf(true)

        // when
        actions.setAppAccount(RevolutApp, revolut.id, creditCard = null)

        // then
        payments.transactions().filter { it.id.value != used }
            .associate { it.title?.value to it.getFromAccount() } shouldBe
            mapOf("CONAD" to intesa.id, "BAR ROMA" to revolut.id, "EDICOLA" to revolut.id)
        payments.paymentSources.load().single { it.packageName == RevolutApp }.paidFrom?.guessed shouldBe false
    }

    @Test
    fun `a credit card given to a wallet takes its guessed payments that the bank told of too`() = runTest {
        // given: both still on the account they started with
        val intesa = numbers.account("Intesa")
        val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
        payments.chosen(Wallet, intesa, guessed = true)
        payments.chosen(IntesaApp, intesa, guessed = true)
        payments.capture(Wallet, "4,20 € con Visa", title = "Bar Roma")
        payments.capture(IntesaApp, "Hai pagato 4,20 € presso BAR ROMA", at = Noon.plusSeconds(5))

        // when
        actions.setAppAccount(IntesaApp, intesa.id, creditCard = null)
        actions.setAppAccount(Wallet, intesa.id, card)

        // then
        payments.transactions().single().metadata.creditCard shouldBe card
    }

    @Test
    fun `money received moves from a guessed account with a credit card to the one its app is given`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val amex = numbers.account("Amex")
        val card = payments.creditCard(amex, "Amex Gold", chargeDay = 15)
        payments.chosen(IntesaApp, amex, creditCard = card, guessed = true)
        payments.capture(IntesaApp, "Hai ricevuto 57,00 € da Mario Rossi")
        actions.add(payments.list.load().notAdded.single().id)

        // when
        actions.setAppAccount(IntesaApp, intesa.id, creditCard = null)

        // then
        payments.transactions().single().getFromAccount() shouldBe intesa.id
    }

    @Test
    fun `an app's account, once confirmed, leaves the credit card that a person gave a payment`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val card = payments.creditCard(intesa, "Visa Gold", chargeDay = 15)
        payments.chosen(IntesaApp, intesa, guessed = true)
        payments.capture(IntesaApp, "Hai pagato 4,20 € presso BAR ROMA")
        numbers.transactionDao.save(numbers.transactionDao.findAll().single().copy(creditCardId = card.value))

        // when
        actions.setAppAccount(IntesaApp, intesa.id, creditCard = null)

        // then
        payments.transactions().single().metadata.creditCard shouldBe card
    }

    @Test
    fun `another account given to a wallet is for the next payments`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val revolut = numbers.account("Revolut")
        payments.chosen(Wallet, intesa)
        payments.capture(Wallet, "4,20 € con Mastercard", title = "Bar Roma")

        // when
        actions.setAppAccount(Wallet, revolut.id, creditCard = null)
        payments.capture(Wallet, "9,00 € con Mastercard", title = "Conad")

        // then
        payments.transactions().associate { it.title?.value to it.getFromAccount() } shouldBe
            mapOf("Bar Roma" to intesa.id, "Conad" to revolut.id)
    }

    @Test
    fun `a wallet's payment that the bank told of too is added again on the bank's account`() = runTest {
        // given
        val revolut = numbers.account("Revolut")
        payments.chosen(Wallet, numbers.account("Intesa"))
        payments.chosen(RevolutApp, revolut)
        payments.capture(Wallet, "4,20 € con Mastercard", title = "Bar Roma")
        payments.capture(RevolutApp, "Hai pagato 4,20 € presso BAR ROMA", at = Noon.plusSeconds(5))
        val id = payments.list.load().added.single().id
        actions.undo(id)

        // when
        actions.add(id)

        // then
        payments.transactions().single().getFromAccount() shouldBe revolut.id
    }

    @Test
    fun `an app's account is given to the next payments`() = runTest {
        // given
        val revolut = numbers.account("Revolut")
        payments.chosen(IntesaApp, numbers.account("Intesa"))

        // when
        actions.setAppAccount(IntesaApp, revolut.id, creditCard = null)
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")

        // then
        payments.transactions().single().getFromAccount() shouldBe revolut.id
        payments.kept().single().appName shouldBe "Intesa Sanpaolo"
    }

    // ---- The apps

    @Test
    fun `a new app starts on the account used most for expenses, and the ones before keep theirs`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val revolut = numbers.account("Revolut")
        payments.chosen(IntesaApp, intesa)
        repeat(3) { numbers.expense(revolut, 10.0) }
        repeat(2) { numbers.expense(intesa, 10.0) }

        // when
        actions.choose(mapOf(IntesaApp to "Intesa Sanpaolo Mobile", RevolutApp to "Revolut"))

        // then
        payments.sources.findAll().associate { it.id to Triple(it.name, it.accountId, it.guessed) } shouldBe mapOf(
            IntesaApp to Triple("Intesa Sanpaolo Mobile", intesa.id.value, false),
            RevolutApp to Triple("Revolut", revolut.id.value, true),
        )
    }

    @Test
    fun `without expenses a new app starts on the first account, and on a credit card account with its card`() =
        runTest {
            // given
            val amex = payments.creditCardAccount("Amex")
            val card = payments.creditCard(amex, "Amex", chargeDay = 10)

            // when
            actions.choose(mapOf(IntesaApp to "Intesa Sanpaolo"))

            // then
            payments.sources.findAll().single().let { it.accountId to it.creditCardId } shouldBe
                (amex.id.value to card.value)
        }

    @Test
    fun `an app chosen before there's any account asks for one`() = runTest {
        // when
        actions.choose(mapOf(IntesaApp to "Intesa Sanpaolo"))

        // then
        payments.paymentSources.load().single().paidFrom.shouldBeNull()
    }

    @Test
    fun `an app left out goes, and the cards with the last wallet`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)
        payments.sources.save(PaymentSourceEntity(PaymentSourceEntity.Card, "7733", "Google Wallet", intesa.id.value))

        // when
        actions.choose(mapOf(Wallet to "Google Wallet"))

        // then
        payments.sources.findAll().map { it.id }.toSet() shouldBe setOf(Wallet, "7733")

        // when
        actions.choose(mapOf(IntesaApp to "Intesa Sanpaolo"))

        // then
        payments.sources.findAll().map { it.id } shouldBe listOf(IntesaApp)
        payments.preferences.paymentsFromNotifications.first() shouldBe true
    }

    @Test
    fun `choosing no app turns it off`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))

        // when
        actions.choose(emptyMap())

        // then
        payments.sources.findAll().shouldBeEmpty()
        payments.preferences.paymentsFromNotifications.first() shouldBe false
        payments.phone.toldApps shouldBe 1
    }

    @Test
    fun `it turns on only with an app chosen, and has the reader start`() = runTest {
        // when
        actions.turnOn()

        // then
        payments.preferences.paymentsFromNotifications.first() shouldBe false

        // when
        numbers.account("Intesa")
        actions.choose(mapOf(IntesaApp to "Intesa Sanpaolo"))
        payments.phone.startedAgain = 0
        actions.turnOn()

        // then
        payments.preferences.paymentsFromNotifications.first() shouldBe true
        payments.phone.startedAgain shouldBe 1
    }

    @Test
    fun `turned off, the apps stay chosen, and what's over 30 days old goes`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")
        payments.now += Duration.ofDays(20)
        payments.capture(IntesaApp, "Hai pagato 3,00 € presso BAR ROMA")
        payments.now += Duration.ofDays(11)

        // when
        actions.turnOff()

        // then
        payments.preferences.paymentsFromNotifications.first() shouldBe false
        payments.sources.findAll().size shouldBe 1
        payments.kept().map { it.merchant } shouldBe listOf("BAR ROMA")
        payments.transactions().size shouldBe 2
        payments.phone.toldApps shouldBe 1
    }

    @Test
    fun `the pages hear of a payment undone, and of an app's account`() = runTest(UnconfinedTestDispatcher()) {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")
        val heard = mutableListOf<DataWriteEvent>()
        backgroundScope.launch { payments.dataObserver.writeEvents.collect { heard += it } }

        // when
        actions.undo(payments.kept().single().id)

        // then
        heard shouldBe listOf(DataWriteEvent.PaymentNotificationsChanged, DataWriteEvent.TransactionsChanged)

        // when
        heard.clear()
        actions.setAppAccount(IntesaApp, intesa.id, creditCard = null)

        // then
        heard shouldBe listOf(DataWriteEvent.PaymentNotificationsChanged)
    }

    private fun Transaction.shouldBeOn(account: UUID, amount: Double, at: Instant) {
        shouldNotBeNull()
        getFromAccount().value shouldBe account
        getFromValue().amount.value shouldBe amount
        time shouldBe at
    }
}

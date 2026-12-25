package com.nivy.domain.notification

import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.domain.notification.PaymentsFixture.Companion.IntesaApp
import com.nivy.domain.notification.PaymentsFixture.Companion.Noon
import com.nivy.domain.notification.PaymentsFixture.Companion.PayPal
import com.nivy.domain.notification.PaymentsFixture.Companion.RevolutApp
import com.nivy.domain.notification.PaymentsFixture.Companion.Wallet
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Duration
import java.util.UUID

/** The next payment from a shop is saved as the person left the last one from there. */
class KnownShopsTest {
    private val payments = PaymentsFixture()
    private val numbers = payments.numbers
    private val intesa: Account = runBlocking { numbers.account("Intesa") }
    private val dinner: UUID = runBlocking { payments.category("Dinner", intesa) }

    init {
        runBlocking { listOf(IntesaApp, Wallet).forEach { payments.chosen(it, intesa) } }
    }

    @Test
    fun `a payment titled and put in a category once has the next from its shop saved the same way`() = runTest {
        // given
        val first = paid("Hai pagato 12,50 € presso THE LION PUB")
        first.saved() shouldBe ("THE LION PUB" to null)
        first.changeTo("Pub night", dinner)

        // when
        val next = paid("Hai pagato 9,00 € presso The Lion Pub")

        // then: what tells of it calls the shop as the notification did
        next.saved() shouldBe ("Pub night" to dinner)
        next.shop shouldBe "The Lion Pub"
        // However it's spaced.
        payments.knownShops.titleOf(" the lion   pub ") shouldBe ShopTitle("Pub night", CategoryId(dinner))
    }

    @Test
    fun `a category alone, changed once, counts over the one the shop's others are in`() = runTest {
        // given
        payments.category("Groceries", intesa, "CONAD", "CONAD", "CONAD")
        paid("Hai pagato 12,50 € presso CONAD").changeTo("CONAD", dinner)

        // then
        paid("Hai pagato 9,00 € presso CONAD").saved() shouldBe ("CONAD" to dinner)
    }

    @Test
    fun `changed again, the last payment counts, and the ones before stay as they are`() = runTest {
        // given
        val first = paid("Hai pagato 12,50 € presso THE LION PUB")
        first.changeTo("Pub night", dinner)
        paid("Hai pagato 9,00 € presso THE LION PUB").changeTo("Darts", null)

        // then
        paid("Hai pagato 5,00 € presso THE LION PUB").saved() shouldBe ("Darts" to null)
        first.saved() shouldBe ("Pub night" to dinner)
    }

    @Test
    fun `a last payment left without a title or a category gives the shop's name and what that is in most`() = runTest {
        // given
        val groceries = payments.category("Groceries", intesa, "CONAD", "Weekly shop")
        paid("Hai pagato 12,50 € presso CONAD").changeTo(null, null)
        paid("Hai pagato 5,00 € presso ESSELUNGA").changeTo("Weekly shop", null)

        // then
        paid("Hai pagato 9,00 € presso CONAD").saved() shouldBe ("CONAD" to groceries)
        paid("Hai pagato 7,00 € presso ESSELUNGA").saved() shouldBe ("Weekly shop" to groceries)
    }

    @Test
    fun `the two names two apps have for one shop both lead to its last payment`() = runTest {
        // given
        val first = paid("Hai pagato 12,50 € con la carta *1501 da THE LION PUB MILANO IT")
        payments.capture(Wallet, "12,50 € con Carta Visa ••1501", title = "The Lion Pub").shouldBeNull()
        first.changeTo("Pub night", dinner)

        // then
        paid("9,00 € con Visa ••1501", Wallet, title = "The Lion Pub").saved() shouldBe ("Pub night" to dinner)
        paid("Hai pagato 5,00 € presso THE LION PUB MILANO IT").saved() shouldBe ("Pub night" to dinner)
    }

    @Test
    fun `purchases with PayPal go by the shop it names, when the bank calls each one PAYPAL`() = runTest {
        // given: whichever tells first
        payments.chosen(PayPal, intesa)
        payments.category("Online", intesa, "PAYPAL")
        listOf("9,99 €" to "Spotify", "60,00 €" to "Zalando").forEach { (amount, shop) ->
            paid("Hai pagato $amount EUR a $shop", PayPal)
            payments.capture(IntesaApp, "Hai pagato $amount presso PAYPAL").shouldBeNull()
        }
        val bankFirst = paid("Hai pagato 25,00 € presso PAYPAL")
        payments.capture(PayPal, "Hai pagato 25,00 € EUR a Trenitalia")
        val alone = paid("Hai pagato 5,00 € presso PAYPAL EUROPE")

        // then
        bankFirst.saved() shouldBe ("Trenitalia" to null)
        alone.saved() shouldBe ("PAYPAL EUROPE" to null)
        listOf("SPOTIFY", "ZALANDO", "TRENITALIA").map { paid("Hai pagato 7,00 € presso $it").saved().first } shouldBe
            listOf("Spotify", "Zalando", "Trenitalia")
    }

    @Test
    fun `and so do two of them, when the bank tells of both before PayPal does, or they're read newest first`() =
        runTest {
            // given
            payments.chosen(PayPal, intesa)
            val twoHours = Duration.ofHours(2)
            suspend fun fromBank(amount: String, ago: Duration = Duration.ZERO) =
                checkNotNull(payments.capture(IntesaApp, "Hai pagato $amount presso PAYPAL", at = payments.now - ago))

            suspend fun fromPayPal(amount: String, shop: String, ago: Duration = Duration.ZERO) =
                payments.capture(PayPal, "Hai pagato $amount EUR a $shop", at = payments.now.minusSeconds(5) - ago)

            // when
            val newest = fromBank("60,00 €")
            fromPayPal("60,00 €", "Zalando")
            val older = fromBank("25,00 €", twoHours)
            fromPayPal("25,00 €", "Trenitalia", twoHours)
            val both = listOf(fromBank("9,99 €"), fromBank("4,00 €"))
            fromPayPal("9,99 €", "Spotify")
            fromPayPal("4,00 €", "Steam")
            val changed = fromBank("8,00 €")
            changed.changeTo("PAYPAL", dinner)
            fromPayPal("8,00 €", "Deliveroo")

            // then
            (listOf(newest, older) + both).map { it.saved().first } shouldBe
                listOf("Zalando", "Trenitalia", "Spotify", "Steam")
            paid("Hai pagato 9,00 € presso TRENITALIA").saved() shouldBe ("Trenitalia" to null)
            // One whose category a person has changed stays as it is.
            changed.saved() shouldBe ("PAYPAL" to dinner)
        }

    @Test
    fun `so does the name of a notification that wasn't added, as another app's was`() = runTest {
        // given: the wallet's in dollars gives way to the bank's
        payments.capture(Wallet, "$50.00 with Visa ••1501", title = "Joe's Diner").shouldBeNull()
        val added = payments.capture(IntesaApp, "Hai pagato 50,00 $ (47,10 €) con la carta *1501 presso JOES NYC 04")
        checkNotNull(added).changeTo("Lunch", dinner)

        // then
        paid("9,00 € con Visa ••1501", Wallet, title = "Joe's Diner").saved() shouldBe ("Lunch" to dinner)
    }

    @Test
    fun `both names of a payment added by a tap lead to it`() = runTest {
        // given
        numbers.rate("USD", perEuro = 1.06)
        payments.capture(Wallet, "80.00 USD with Visa ••1501", title = "Best Buy").shouldBeNull()
        payments.capture(IntesaApp, "Hai pagato 80,00 USD con la carta *1501 presso BESTBUY 077").shouldBeNull()

        // when
        payments.actions.add(payments.list.load().notAdded.single().id) shouldBe AddResult.Added
        change(payments.list.load().added.single().transaction.id.value, "Headphones", dinner)

        // then
        paid("7,00 € con Visa ••1501", Wallet, title = "Best Buy").saved() shouldBe ("Headphones" to dinner)
        paid("Hai pagato 6,00 € presso BESTBUY 077").saved() shouldBe ("Headphones" to dinner)
    }

    @Test
    fun `a payment that's only like another one keeps its shop apart`() = runTest {
        // given: the wallet's card pays from another account, so it's listed as a likely repeat of the bank's
        payments.actions.setCardAccount("7733", numbers.account("Revolut").id, creditCard = null)
        val fuel = checkNotNull(payments.capture(IntesaApp, "Hai pagato 10,00 € presso VEGA CARBURANTI"))
        payments.capture(Wallet, "10,00 € con Mastercard ••7733", title = "Farmacia").shouldBeNull()
        payments.list.load().notAdded.single().why shouldBe Why.LikelyRepeat

        // when
        payments.actions.undo(fuel.id)
        payments.actions.add(fuel.id) shouldBe AddResult.Added

        // then
        paid("Hai pagato 9,00 € presso FARMACIA").saved() shouldBe ("FARMACIA" to null)
    }

    @Test
    fun `the second app names a payment without a shop as the last one from there`() = runTest {
        // given
        paid("Hai pagato 12,50 € presso THE LION PUB").changeTo("Pub night", dinner)
        val unnamed = paid("Hai pagato 9,00 € con la carta *1501")
        unnamed.saved() shouldBe (null to null)

        // when
        payments.capture(Wallet, "9,00 € con Carta Visa ••1501", title = "The Lion Pub")

        // then
        unnamed.saved() shouldBe ("Pub night" to dinner)

        // when: it's the last one now
        unnamed.changeTo("Darts", dinner)

        // then
        paid("Hai pagato 5,00 € presso THE LION PUB").saved() shouldBe ("Darts" to dinner)
    }

    @Test
    fun `one added by a new name goes as the last from its shop, once the second app names that`() = runTest {
        // given: only the wallet told of the last one
        paid("12,50 € con Visa ••1501", Wallet, title = "The Lion Pub").changeTo("Pub night", dinner)
        val new = paid("Hai pagato 9,00 € con la carta *1501 da THE LION PUB MILANO IT")
        new.saved() shouldBe ("THE LION PUB MILANO IT" to null)

        // when
        payments.capture(Wallet, "9,00 € con Visa ••1501", title = "The Lion Pub")

        // then
        new.saved() shouldBe ("Pub night" to dinner)
        paid("Hai pagato 5,00 € presso THE LION PUB MILANO IT").saved() shouldBe ("Pub night" to dinner)
    }

    @Test
    fun `but not once a person has changed its title or its category, nor by a name that's new as well`() = runTest {
        // given
        paid("12,50 € con Visa ••1501", Wallet, title = "The Lion Pub").changeTo("Pub night", dinner)
        val lunch = payments.category("Lunch", intesa)
        listOf("Quiz" to null, "THE LION PUB 2" to lunch).forEachIndexed { number, (title, category) ->
            val new = paid("Hai pagato 9,00 € con la carta *1501 da THE LION PUB ${number + 1}")
            new.changeTo(title, category)

            // when
            payments.capture(Wallet, "9,00 € con Visa ••1501", title = "The Lion Pub")

            // then
            new.saved() shouldBe (title to category)
        }

        // when
        val both = paid("Hai pagato 9,00 € con la carta *1501 da CONAD 04")
        payments.capture(Wallet, "9,00 € con Visa ••1501", title = "Conad")

        // then
        both.saved() shouldBe ("CONAD 04" to null)
    }

    @Test
    fun `a shop's refund added by a tap doesn't title what's bought there next`() = runTest {
        // given
        paid("Hai pagato 60,00 € presso ZALANDO").changeTo("Clothes online", dinner)
        payments.capture(IntesaApp, "Rimborso di 20,00 € da ZALANDO").shouldBeNull()
        payments.actions.add(payments.list.load().notAdded.single().id) shouldBe AddResult.Added
        val refund = payments.transactions().filterIsInstance<Income>().single()
        change(refund.id.value, "Money back", payments.category("Refunds", intesa))

        // then
        paid("Hai pagato 45,00 € presso ZALANDO").saved() shouldBe ("Clothes online" to dinner)
    }

    @Test
    fun `one entered by hand titles the next from its shop, and a planned one doesn't`() = runTest {
        // given
        change(numbers.expense(intesa, 7.0, on = payments.now.minusSeconds(60)), "Breakfast", dinner)
        numbers.planned(intesa, TransactionType.EXPENSE, 9.99, Noon, rule = UUID.randomUUID())
        numbers.transactionDao.findAll().single { it.amount == 9.99 }.let { change(it.id, "Subscription", dinner) }

        // when
        payments.capture(IntesaApp, "Hai pagato 7,00 € presso BAR ROMA").shouldBeNull()
        payments.capture(IntesaApp, "Hai pagato 9,99 € presso NETFLIX").shouldBeNull()

        // then
        payments.kept().map { it.why }.toSet() shouldBe setOf(Why.AddedByHand.name, Why.Planned.name)
        paid("Hai pagato 3,00 € presso BAR ROMA").saved() shouldBe ("Breakfast" to dinner)
        paid("Hai pagato 4,00 € presso NETFLIX").saved() shouldBe ("NETFLIX" to null)
    }

    @Test
    fun `one added by a tap after all isn't titled as what was taken for it, nor is the next`() = runTest {
        // given: a taxi entered as the notifications came, which both the bank and the wallet are taken for
        change(numbers.expense(intesa, 7.0, on = payments.now.plusSeconds(60)), "Taxi", dinner)
        payments.now += Duration.ofMinutes(2)
        payments.capture(IntesaApp, "Hai pagato 7,00 € presso BAR ROMA MILANO", at = Noon).shouldBeNull()
        payments.capture(Wallet, "7,00 € con Visa ••1501", title = "Bar Roma", at = Noon).shouldBeNull()
        val listed = payments.list.load().notAdded.single()
        listed.why shouldBe Why.AddedByHand

        // when
        payments.actions.add(listed.id) shouldBe AddResult.Added

        // then
        payments.list.load().added.single().transaction.saved() shouldBe ("BAR ROMA MILANO" to null)
        paid("3,00 € con Visa ••1501", Wallet, title = "Bar Roma").saved() shouldBe ("BAR ROMA MILANO" to null)
        paid("Hai pagato 4,00 € presso BAR ROMA MILANO").saved() shouldBe ("BAR ROMA MILANO" to null)
    }

    @Test
    fun `nor does the editor start as what was taken for it, and what it saves is the shop's last`() = runTest {
        // given: read on an account by a guess, so the taxi is found on another one, and that account is gone
        val gone = numbers.account("Gone")
        payments.chosen(RevolutApp, gone, guessed = true)
        change(numbers.expense(intesa, 7.0, on = payments.now.plusSeconds(60)), "Taxi", dinner)
        payments.now += Duration.ofMinutes(2)
        payments.capture(RevolutApp, "Hai pagato 7,00 € presso BAR ROMA", at = Noon).shouldBeNull()
        numbers.accounts.deleteById(gone.id)
        val id = payments.kept().single().id

        // when
        val start = payments.actions.add(id).shouldBeInstanceOf<AddResult.FillIn>()

        // then
        start.title to start.category shouldBe ("BAR ROMA" to null)

        // when
        val saved = numbers.expense(intesa, 7.0, on = Noon)
        change(saved, "Breakfast", dinner)
        payments.actions.addedAs(id, TransactionId(saved)) {}

        // then
        paid("Hai pagato 3,00 € presso BAR ROMA").saved() shouldBe ("Breakfast" to dinner)
    }

    @Test
    fun `the editor starts as the last payment from the shop is`() = runTest {
        // given: in pounds, without a rate
        paid("Hai pagato 12,50 € presso BOOTS").changeTo("Pharmacy", dinner)
        payments.capture(IntesaApp, "You paid 20.00 GBP at Boots").shouldBeNull()

        // when
        val start = payments.actions.add(payments.list.load().notAdded.single().id)

        // then
        start.shouldBeInstanceOf<AddResult.FillIn>()
        start.title to start.category shouldBe ("Pharmacy" to CategoryId(dinner))
    }

    @Test
    fun `once the last payment is deleted or taken back, what it was added with counts`() = runTest {
        // given: the second one is added as the first was left, then changed
        listOf("THE LION PUB", "BAR ROMA").forEach { shop ->
            paid("Hai pagato 12,50 € presso $shop").changeTo("Pub night", dinner)
        }
        val deleted = paid("Hai pagato 9,00 € presso THE LION PUB")
        deleted.changeTo("Darts", null)
        val undone = paid("Hai pagato 8,00 € presso BAR ROMA")
        undone.changeTo("Darts", null)

        // when
        numbers.transactions.deleteById(deleted.transactionId)
        payments.actions.undo(undone.id)

        // then
        paid("Hai pagato 5,00 € presso THE LION PUB").saved() shouldBe ("Pub night" to dinner)
        paid("Hai pagato 4,00 € presso BAR ROMA").saved() shouldBe ("Pub night" to dinner)
    }

    @Test
    fun `a category deleted since is left out, whether or not the last payment is still there`() = runTest {
        // given
        listOf("THE LION PUB", "BAR ROMA").forEach { shop ->
            paid("Hai pagato 12,50 € presso $shop").changeTo("Pub night", dinner)
        }
        numbers.transactions.deleteById(paid("Hai pagato 9,00 € presso THE LION PUB").transactionId)

        // when
        payments.categories.deleteById(CategoryId(dinner))

        // then
        paid("Hai pagato 5,00 € presso THE LION PUB").saved() shouldBe ("Pub night" to null)
        paid("Hai pagato 4,00 € presso BAR ROMA").saved() shouldBe ("Pub night" to null)
    }

    @Test
    fun `a shop is known for longer than its notifications are kept, also with reading turned off`() = runTest {
        // given
        paid("Hai pagato 12,50 € presso THE LION PUB").changeTo("Pub night", dinner)

        // when
        payments.now += Duration.ofDays(400)
        payments.actions.turnOff()
        payments.kept().size shouldBe 0
        payments.actions.turnOn()

        // then
        paid("Hai pagato 9,00 € presso THE LION PUB").saved() shouldBe ("Pub night" to dinner)
    }

    @Test
    fun `the last one made counts, not the last one read`() = runTest {
        // given: read from the shade, the newest first, and the wallet's copy of the older one last
        val yesterday = Noon.minus(Duration.ofDays(1))
        val newest = checkNotNull(payments.capture(IntesaApp, "Hai pagato 12,50 € presso THE LION PUB"))
        payments.capture(IntesaApp, "Hai pagato 9,00 € presso THE LION PUB", at = yesterday)
        newest.changeTo("Pub night", dinner)
        payments.capture(Wallet, "9,00 € con Visa ••1501", title = "The Lion Pub", at = yesterday)

        // then
        paid("Hai pagato 5,00 € presso THE LION PUB").saved() shouldBe ("Pub night" to dinner)
    }

    @Test
    fun `money received from a person, or sent to them, goes by the name on it`() = runTest {
        // given
        payments.capture(IntesaApp, "Hai ricevuto 57 € da Marco").shouldBeNull()
        payments.actions.add(payments.kept().single().id) shouldBe AddResult.Added
        change(payments.list.load().added.single().transaction.id.value, "Rent share", dinner)

        // when
        payments.now += Duration.ofDays(1)
        payments.capture(IntesaApp, "Hai ricevuto 58 € da Marco").shouldBeNull()
        payments.capture(IntesaApp, "Hai inviato 28 € a Marco").shouldBeNull()
        payments.list.load().notAdded.forEach { payments.actions.add(it.id) shouldBe AddResult.Added }

        // then
        payments.list.load().added.map { it.transaction.saved() } shouldBe List(3) { "Rent share" to dinner }
    }

    @Test
    fun `what a person sends goes by the last money from them, whatever was sent to them since`() = runTest {
        // given
        suspend fun byTap(text: String): UUID {
            payments.now += Duration.ofDays(1)
            payments.capture(IntesaApp, text).shouldBeNull()
            payments.actions.add(payments.list.load().notAdded.single().id) shouldBe AddResult.Added
            return payments.list.load().added.first().transaction.id.value
        }
        change(byTap("Hai ricevuto 300,00 € da Marco Rossi"), "Rent share", dinner)
        change(byTap("Hai inviato 15,00 € a Marco Rossi"), "Pizza", null)

        // when
        byTap("Hai ricevuto 301,00 € da Marco Rossi")
        change(byTap("Hai ricevuto 302,00 € da Marco Rossi"), "Rent", dinner)
        byTap("Hai ricevuto 303,00 € da Marco Rossi")
        byTap("Hai inviato 20,00 € a Marco Rossi")

        // then
        payments.list.load().added.map { it.transaction.saved().first } shouldBe
            listOf("Pizza", "Rent", "Rent", "Rent share", "Pizza", "Rent share")
    }

    /** A payment that's added by itself, the day after the one before. */
    private suspend fun paid(text: String, app: String = IntesaApp, title: String = PaymentsFixture.nameOf(app)) =
        payments.run {
            now += Duration.ofDays(1)
            checkNotNull(capture(app, text, title))
        }

    /** The title and category its transaction has now. */
    private suspend fun PaymentAdded.saved() = checkNotNull(numbers.transactions.findById(transactionId)).saved()

    private fun Transaction.saved(): Pair<String?, UUID?> = title?.value to category?.value

    private suspend fun PaymentAdded.changeTo(title: String?, category: UUID?) =
        change(transactionId.value, title, category)

    private suspend fun change(transaction: UUID, title: String?, category: UUID?) {
        val now = checkNotNull(numbers.transactionDao.findById(transaction))
        numbers.transactionDao.save(now.copy(title = title, categoryId = category))
    }
}

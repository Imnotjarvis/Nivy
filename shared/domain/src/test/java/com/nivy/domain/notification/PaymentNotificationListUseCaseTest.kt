package com.nivy.domain.notification

import com.nivy.domain.notification.PaymentsFixture.Companion.IntesaApp
import com.nivy.domain.notification.PaymentsFixture.Companion.Noon
import com.nivy.domain.notification.PaymentsFixture.Companion.RevolutApp
import com.nivy.domain.notification.PaymentsFixture.Companion.Wallet
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.model.getFromValue
import com.nivy.paymentreader.MoneyWay
import com.nivy.paymentreader.PaymentNotificationReader.SamsungWallet
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Duration

class PaymentNotificationListUseCaseTest {
    private val payments = PaymentsFixture()
    private val numbers = payments.numbers

    @Test
    fun `it lists what was added and what wasn't, the newest first, each payment once`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(IntesaApp, intesa)
        payments.chosen(Wallet, intesa)
        payments.capture(IntesaApp, "Hai pagato 12,50 € con la carta *1501 da CONAD", at = Noon.minusSeconds(900))
        payments.capture(Wallet, "12,50 € con Carta Visa ••1501", title = "CONAD", at = Noon.minusSeconds(890))
        payments.capture(IntesaApp, "Hai pagato 3,00 € presso BAR ROMA", at = Noon.minusSeconds(600))
        payments.capture(IntesaApp, "Hai ricevuto 57 € da Marco", at = Noon.minusSeconds(300))

        // when
        val listed = payments.list.load()

        // then
        listed.added.map { Triple(it.transaction.title?.value, it.app, it.otherApp) } shouldBe listOf(
            Triple("BAR ROMA", "Intesa Sanpaolo", null),
            Triple("CONAD", "Intesa Sanpaolo", "Google Wallet"),
        )
        listed.notAdded shouldBe listOf(
            NotAddedFromNotification(
                id = payments.kept().first().id,
                why = Why.MoneyIn,
                app = "Intesa Sanpaolo",
                time = Noon.minusSeconds(300),
                amount = 57.0,
                currency = "EUR",
                shop = "Marco",
                way = MoneyWay.Received,
            )
        )
    }

    @Test
    fun `a purchase that can still be to come is listed with its shop, and not added`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))

        // when
        payments.capture(IntesaApp, "Pagamento di 12,50 € presso CONAD. Verrà addebitato il 15/02")

        // then
        val listed = payments.list.load()
        listed.added.shouldBeEmpty()
        listed.notAdded.single().let { Triple(it.why, it.shop, it.amount) } shouldBe Triple(Why.Unread, "CONAD", 12.5)
    }

    @Test
    fun `a payment cancelled later isn't added again, and cashback is listed with its own amount`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD", at = Noon.minusSeconds(7200))

        // when
        payments.capture(IntesaApp, "Annullamento pagamento di 12,50 € presso CONAD", at = Noon.minusSeconds(60))
        payments.capture(IntesaApp, "Hai ricevuto 0,10 € di cashback per il tuo acquisto di 9,99 € presso ZARA")

        // then
        val listed = payments.list.load()
        listed.added.map { it.shop } shouldBe listOf("CONAD")
        listed.notAdded.map { it.why to it.amount } shouldBe listOf(Why.MoneyIn to 0.1, Why.Declined to null)
    }

    @Test
    fun `an app's update of its own notification isn't another app`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))
        payments.capture(IntesaApp, "Hai pagato 12,50 €", key = "k")
        payments.now += Duration.ofMinutes(1)

        // when
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD", key = "k")

        // then
        val added = payments.list.load().added.single()
        added.otherApp shouldBe null
        added.transaction.title?.value shouldBe "CONAD"
    }

    @Test
    fun `a payment is listed as a person changed it, by its shop, and as taken back once they delete it`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")
        numbers.transactionDao.save(numbers.transactionDao.findAll().single().copy(amount = 13.0, title = "Groceries"))

        // then
        val added = payments.list.load().added.single()
        added.transaction.getFromValue().amount.value shouldBe 13.0
        added.transaction.title?.value shouldBe "Groceries"
        added.shop shouldBe "CONAD"

        // when
        numbers.transactions.deleteById(payments.transactions().single().id)

        // then
        val listed = payments.list.load()
        listed.added.shouldBeEmpty()
        listed.notAdded.single().let { it.why to it.amount } shouldBe (null to 12.5)
    }

    @Test
    fun `what's over 30 days old isn't listed, and goes as Nivy opens, but its payment stays`() = runTest {
        // given
        payments.chosen(IntesaApp, numbers.account("Intesa"))
        payments.capture(IntesaApp, "Hai pagato 12,50 € presso CONAD")
        payments.now += Duration.ofDays(31)

        // when
        val listed = payments.list.load()

        // then
        listed shouldBe PaymentsFromNotifications(added = emptyList(), notAdded = emptyList())

        // when
        payments.keptNotifications.deleteOld()

        // then
        payments.kept().shouldBeEmpty()
        payments.transactions().size shouldBe 1
    }

    @Test
    fun `an app is a source, and a wallet its cards once they're seen`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        val revolut = numbers.account("Revolut")
        payments.chosen(RevolutApp, revolut)
        payments.chosen(Wallet, intesa)

        // then
        payments.paymentSources.load().map { Triple(it.name, it.card, it.paidFrom?.name) } shouldBe listOf(
            Triple("Google Wallet", null, "Intesa"),
            Triple("Revolut", null, "Revolut"),
        )

        // when
        payments.capture(Wallet, "4,20 € con Mastercard ••7733", title = "Bar Roma")
        payments.capture(Wallet, "9,00 € con Visa ••1501", title = "Conad")
        payments.actions.setCardAccount("7733", revolut.id, creditCard = null)
        payments.sources.save(PaymentSourceEntity(PaymentSourceEntity.Card, "9900", null, revolut.id.value))

        // then
        payments.paymentSources.load().map { Triple(it.packageName, it.card, it.paidFrom?.name) } shouldBe listOf(
            Triple(Wallet, "1501", "Intesa"),
            Triple(Wallet, "7733", "Revolut"),
            Triple(Wallet, "9900", "Revolut"),
            Triple(RevolutApp, null, "Revolut"),
        )
    }

    @Test
    fun `a card that two wallets have is a source once`() = runTest {
        // given
        val intesa = numbers.account("Intesa")
        payments.chosen(Wallet, intesa)
        payments.chosen(SamsungWallet, intesa)

        // when
        payments.capture(Wallet, "4,20 € con Mastercard ••7733", title = "Bar Roma")
        payments.capture(SamsungWallet, "CONAD EUR 9.00", title = "Mastercard ••7733")

        // then
        payments.kept().map { it.packageName to it.card } shouldContainExactlyInAnyOrder
            listOf(Wallet to "7733", SamsungWallet to "7733")
        payments.paymentSources.load().mapNotNull { it.card } shouldBe listOf("7733")
    }
}

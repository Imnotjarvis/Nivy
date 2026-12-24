package com.nivy.domain.notification

import com.nivy.domain.notification.MoneyWay.Received
import com.nivy.domain.notification.MoneyWay.Sent
import com.nivy.domain.notification.MoneyWay.Spent
import com.nivy.domain.notification.Why.Declined
import com.nivy.domain.notification.Why.NoAmount
import com.nivy.domain.notification.Why.NotYet
import com.nivy.domain.notification.Why.Offer
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * The reader, on the wordings other open-source trackers caught on phones or were shown by the
 * people who use them, with the shops, people and digits changed.
 */
class PaymentNotificationWordingsTest {

    @Test
    fun `Google Wallet, in any language and whatever it shows of the card`() = expect(
        // The shop's own number, on the line above the amount, isn't the amount.
        wallet("MARKET CENTRO  1234", "$3.89 with Rewards Visa ••0000")
            to money(Spent, 389, "MARKET CENTRO 1234", currency = "$", card = "0000"),
        wallet("NEGOZIO, CITTÀ", "12,00 EUR con Visa 4797") to money(Spent, 1200, "NEGOZIO, CITTÀ", card = "4797"),
        wallet("NEGOZIO", "7,59 EUR con Visa") to money(Spent, 759, "NEGOZIO"),
        wallet("NEGOZIO", "35,00 € con Prova Card Plus ••1234") to money(Spent, 3500, "NEGOZIO", card = "1234"),
        wallet("LADEN AM PLATZ", "CHF\u00A05.50 mit Platin MasterCard")
            to money(Spent, 550, "LADEN AM PLATZ", currency = "CHF"),
        wallet(null, "€9,90 with Demo Card ••0000") to money(Spent, 990, null, card = "0000"),
        wallet("Pagamento rifiutato", "€12,40 con Visa ••0000") to Reading.Ignored(Declined),
    )

    @Test
    fun `Samsung Wallet, the card in the title and the shop before the amount`() = expect(
        samsung("Prova Visa Card", "NEGOZIO LOUNGE CAD 31.30")
            to money(Spent, 3130, "NEGOZIO LOUNGE", currency = "CAD"),
        samsung("Prova Visa Card", "SQ *BAR TRANSFER'S PLA EUR 3.75") to money(Spent, 375, "SQ *BAR TRANSFER'S PLA"),
        samsung("Prova Visa Card", "NEGOZIO # 284 EUR 5.99") to money(Spent, 599, "NEGOZIO # 284"),
        samsung("Samsung Wallet", "You earned 8 points.") to Reading.Ignored(NoAmount),
    )

    @Test
    fun `Intesa Sanpaolo's, the shop last and the balance after it`() = expect(
        bank("NEGOZIO", "💸 Hai pagato 35,00 € con la carta *1234 il 18.12 alle ore 16:34 da NEGOZIO, CITTÀ.")
            to money(Spent, 3500, "NEGOZIO", card = "1234"),
        bank(null, "💸 Hai pagato 1.250,90 € con la carta *1234 il 19.12 alle ore 9:05 da CARTA E PENNA, ROMA.")
            to money(Spent, 125_090, "CARTA E PENNA", card = "1234"),
        bank(null, "Hai pagato 2,40 € con la carta *1234 il 19.12 alle ore 09:05 da BAR CODICE.")
            to money(Spent, 240, "BAR CODICE", card = "1234"),
        bank(
            null,
            "💸 Hai pagato 3,10 € con la carta virtuale *0000 rif. carta *0000 il 05.04 alle ore 06:15 " +
                "da SERVIZIO *PARKING.",
        ) to money(Spent, 310, "SERVIZIO *PARKING", card = "0000"),
        bank(
            null,
            "💸 Hai pagato 65,08 EUR con la carta *0000 il 26.10 alle ore 11:59 da NEGOZIO, NLD_00000,Local. " +
                "Hai ancora a disposizione 1234,56€.",
        ) to money(Spent, 6508, "NEGOZIO", card = "0000"),
        // Cut short, but whole in the title; or only a card there.
        bank("NEGOZIO DI PROVA", "Hai pagato 18,40 € con la carta *0000 alle ore 08:49 da NEGOZIO DI...")
            to money(Spent, 1840, "NEGOZIO DI PROVA", card = "0000"),
        bank("VISA 8870", "Hai pagato 18,40 € con la carta *0000") to money(Spent, 1840, null, card = "0000"),
        bank(null, "Hai pagato 24,50 € con la carta *0000: operazione non autorizzata")
            to Reading.Ignored(Declined),
        bank(null, "Non hai pagato 7,50 € presso BAR.") to Reading.Ignored(Declined),
    )

    @Test
    fun `UniCredit's, Fineco's, Trade Republic's and Revolut's, as terse as they are`() = expect(
        bank("Negozio", "Spesi 36,99 € presso Negozio.") to money(Spent, 3699, "Negozio"),
        bank(null, "Fineco: Autorizzato utilizzo Carta ***1234 Importo: 6,01 EUR, per: NEGOZIO il 23/12/2026")
            to money(Spent, 601, "NEGOZIO", card = "1234"),
        bank(
            null,
            "UniCredit: autorizzata op.Internet 19,99 EUR carta *1210 c/o NEGOZIO*7215 Dublin 01/01/26 21:59. " +
                "Per info o blocco 800078777 o +390458064686",
        ) to money(Spent, 1999, "NEGOZIO*7215 Dublin", card = "1210"),
        bank(null, "autorizzata op.Internet 60,40 EUR carta *1210 c/o PAYPAL *NEGOZIO.IT")
            to money(Spent, 6040, "PAYPAL *NEGOZIO.IT", card = "1210"),
        bank("Stazione di prova", "🚌 Paid €4.55 at Stazione di prova\nEUR Balance: €1,234.56")
            to money(Spent, 455, "Stazione di prova"),
        bank("Bank", "🛒 Pagato 12,30 € presso Negozio\nSaldo EUR: 1.234,56 €") to money(Spent, 1230, "Negozio"),
    )

    @Test
    fun `PayPal's, the name in the title or the text, before the amount or after`() = expect(
        bank(
            "Il tuo acquisto presso NEGOZIO DI PROVA",
            "Il tuo pagamento di €12,40 EUR è stato completato. Tocca per vedere i dettagli.",
        ) to money(Spent, 1240, "NEGOZIO DI PROVA"),
        bank("Bank", "Pagamento a Negozio di 9,99 €") to money(Spent, 999, "Negozio"),
        bank("Bank", "Payment to Negozio: €9.99") to money(Spent, 999, "Negozio"),
        bank("Bank", "Hai pagato 10,00 € a Rimborso Spese Srl") to money(Spent, 1000, "Rimborso Spese Srl"),
        bank("Hai ricevuto 8,50 € EUR", "da Persona Di Prova") to money(Received, 850, "Persona Di Prova"),
        bank("Persona ti ha inviato 20,00 € EUR", "") to money(Received, 2000, "Persona"),
        bank("Bank", "Persona sent you €20.00") to money(Received, 2000, "Persona"),
        bank("Bank", "Persona ha pagato la tua richiesta di 20,00 €") to money(Received, 2000, "Persona"),
        bank("Bank", "Persona ti ha richiesto 20,00 €") to Reading.Ignored(NotYet),
        bank("Bank", "Hai rimborsato 10,00 € a Persona") to money(Sent, 1000, "Persona"),
        // What someone writes with the money says nothing about it.
        bank("Bank", "Persona ti ha inviato 20,00 € EUR: promo cena") to money(Received, 2000, "Persona"),
        bank("Bank", "Persona ti ha inviato 20,00 € EUR: password del wifi") to money(Received, 2000, "Persona"),
        bank("Bank", "Persona ti ha inviato 20 € (hai pagato tu)") to money(Received, 2000, "Persona"),
        bank(null, "euro 50,00 per Bonifico a tuo favore disposto da PERSONA") to money(Received, 5000, "PERSONA"),
    )

    @Test
    fun `an offer's amount isn't a payment, and an offer after a payment leaves it one`() = expect(
        bank("Bank", "Scopri l'offerta PayPal: 10 € di sconto sul tuo prossimo acquisto") to Reading.Ignored(Offer),
        bank("Bank", "Scopri il piano Premium a solo 7,99 € al mese") to Reading.Ignored(Offer),
        bank("Bank", "Guadagna 5 € di cashback sul prossimo acquisto") to Reading.Ignored(Offer),
        bank("Bank", "Invita un amico e ricevi 10 € di bonus") to Reading.Ignored(Offer),
        bank("Bank", "Pagamento di 12,50 € presso NEGOZIO. Scopri tutti i vantaggi della tua carta")
            to money(Spent, 1250, "NEGOZIO"),
        bank("Bank", "Pagamento di 12,50 € presso SCOPRI VIAGGI") to money(Spent, 1250, "SCOPRI VIAGGI"),
    )

    private fun expect(vararg cases: Pair<NotificationText, Reading>) {
        assertSoftly {
            cases.forEach { (notification, reading) ->
                withClue("${notification.title} / ${notification.text}") {
                    PaymentNotificationReader.read(notification) shouldBe reading
                }
            }
        }
    }

    private fun wallet(title: String?, text: String) = NotificationText(
        packageName = PaymentNotificationReader.GoogleWallet,
        appName = "Wallet",
        title = title,
        text = text,
    )

    private fun samsung(title: String?, text: String) = NotificationText(
        packageName = PaymentNotificationReader.SamsungWallet,
        appName = "Samsung Wallet",
        title = title,
        text = text,
    )

    private fun bank(title: String?, text: String) = NotificationText(
        packageName = "test.bank",
        appName = "Bank",
        title = title,
        text = text,
    )

    private fun money(
        way: MoneyWay?,
        cents: Long,
        merchant: String?,
        currency: String = "EUR",
        card: String? = null,
    ) = Reading.Money(way = way, cents = cents, currency = currency, merchant = merchant, card = card)
}

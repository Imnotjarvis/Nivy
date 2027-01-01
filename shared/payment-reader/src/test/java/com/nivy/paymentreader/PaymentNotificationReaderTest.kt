package com.nivy.paymentreader

import com.nivy.paymentreader.MoneyWay.Cash
import com.nivy.paymentreader.MoneyWay.Received
import com.nivy.paymentreader.MoneyWay.Sent
import com.nivy.paymentreader.MoneyWay.Spent
import com.nivy.paymentreader.NotPayment.Code
import com.nivy.paymentreader.NotPayment.Declined
import com.nivy.paymentreader.NotPayment.Hidden
import com.nivy.paymentreader.NotPayment.Hold
import com.nivy.paymentreader.NotPayment.NoAmount
import com.nivy.paymentreader.NotPayment.NotYet
import com.nivy.paymentreader.NotPayment.Offer
import com.nivy.paymentreader.NotPayment.Other
import com.nivy.paymentreader.NotPayment.Summary
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * The reader, on notifications of many apps. Revolut's and the ING one are real; Google Wallet's
 * follow its known layout, from Spanish and Italian projects' tests; the rest are made up in the
 * shapes Italian banks use, so they're marked "made up". Real ones join them as people send them:
 * the log never keeps a text.
 */
class PaymentNotificationReaderTest {

    @Test
    fun `Revolut's captured payments, transfers and pushes that aren't payments`() = expect(
        // Captured on an Android phone: a no-break space before each €, a balance line after.
        revolut("Vega Carburanti", "Hai pagato 10 € presso Vega Carburanti ⛽\n⚠️ Saldo: 24,53 €")
            to money(Spent, 1000, "Vega Carburanti"),
        // The shop only in the title, and the balance after.
        revolut("Pizzeria Rosticceria N", "🍕 Hai speso 17 €\nSaldo di EUR: 1.722,83 €")
            to money(Spent, 1700, "Pizzeria Rosticceria N"),
        // A transfer in: the amount in the title, the payer in the text.
        revolut("Hai ricevuto 57 €", "Pagamento ricevuto da Persona di test. Premi per i dettagli")
            to money(Received, 5700, "Persona di test"),
        revolut("Denaro inviato ✅", "Hai inviato 28 € a Persona di test. Arriverà in pochi secondi")
            to money(Sent, 2800, "Persona di test"),
        // One fuel payment's other three pushes: a hold, its update and a low balance, in two languages.
        revolut("Vega Carburanti", "34,53 € temporary hold") to Reading.Ignored(Hold),
        revolut("Vega Carburanti", "Pagamento aggiornato da 34,53 € a 10 €") to Reading.Ignored(Hold),
        revolut("Revolut", "Saldo inferiore a €30") to Reading.Ignored(Other),
        revolut(
            "Audi Revolut F1® Team: Brasile",
            "Vantaggi del valore di 4.100 € gratis. Si applicano i Termini e condizioni",
        ) to Reading.Ignored(Offer),
        revolut("Pagamento in sospeso", "Hai inviato 28 € a Persona. Pagamento in sospeso")
            to Reading.Ignored(NotYet),
    )

    @Test
    fun `Google Wallet's payments have the shop as title and no verb, in any currency`() = expect(
        wallet("Example Market", "24,61 € con Carta Visa ••1501")
            to money(Spent, 2461, "Example Market", card = "1501"),
        wallet("PANIFICIO DI PROVA", "€12,40 with TEST Card Plus ••0000")
            to money(Spent, 1240, "PANIFICIO DI PROVA", card = "0000"),
        // Captured in Colombia: the currency before the amount, then after it since August 2026.
        wallet("PERGAMINO VIVA ENVIGAD", "COP7,525.00 con TARJETA NEGRA RAPPICARD CO ••3679")
            to money(Spent, 752_500, "PERGAMINO VIVA ENVIGAD", currency = "COP", card = "3679"),
        wallet("IKEA ENVIGADO", "216.333 COP con Tarjeta Visa ••3679")
            to money(Spent, 21_633_300, "IKEA ENVIGADO", currency = "COP", card = "3679"),
        wallet("Starbucks", "$23.49 with Mastercard **** 1234") to money(Spent, 2349, "Starbucks", "$", "1234"),
        wallet("CONAD", "Rimborso di 12,50 € su Carta Visa ••1501")
            to money(Received, 1250, "CONAD", card = "1501"),
        wallet("CONAD", "Pagamento rifiutato: 12,50 € con Carta Visa ••1501") to Reading.Ignored(Declined),
        wallet("Your pass is ready", "Boarding pass from MDE to CLO") to Reading.Ignored(Other),
    )

    @Test
    fun `banks' card payments, in the shapes Italian banks use`() = expect(
        // A real ING Italia push: the amount with a point, the shop after a comma.
        bank("ING", "Operazione autorizzata: 98.25 euro, PAYPAL *PAG PUB AMM PA 353143XXXXX. Non sei stato tu?")
            to money(Spent, 9825, "PAYPAL *PAG PUB AMM PA 353143XXXXX"),
        // Made up: the card, the date and time, then the shop and its town, then what's left.
        bank(
            "Intesa Sanpaolo",
            "Hai pagato 24,50 € con la carta *0000 il 12.03 alle ore 14:25 da NEGOZIO DI PROVA, ROMA. " +
                "Hai ancora a disposizione 1234,56€.",
        ) to money(Spent, 2450, "NEGOZIO DI PROVA", card = "0000"),
        // Made up.
        bank("isybank", "Pagamento di 12,50 € con carta *1234 presso CONAD")
            to money(Spent, 1250, "CONAD", card = "1234"),
        bank("UniCredit", "Pagamento con carta di EUR 12,50 presso CONAD SUPERSTORE il 27/11")
            to money(Spent, 1250, "CONAD SUPERSTORE"),
        bank("Fineco", "Addebito carta: 12,50 EUR - CONAD SUPERSTORE") to money(Spent, 1250, "CONAD SUPERSTORE"),
        bank("HYPE", "Pagamento di 12,50 € effettuato presso CONAD") to money(Spent, 1250, "CONAD"),
        bank("BBVA", "Hai effettuato un pagamento di 12,50 € presso CONAD con la carta che termina con 1234")
            to money(Spent, 1250, "CONAD", card = "1234"),
        bank("Nexi Pay", "Autorizzato pagamento di 12,50 EUR presso CONAD SUPERSTORE con carta ****1234")
            to money(Spent, 1250, "CONAD SUPERSTORE", card = "1234"),
        bank("Mediolanum", "Pagamento carta di 12,50 EUR effettuato presso CONAD") to money(Spent, 1250, "CONAD"),
        bank("N26", "You spent €12.50 at Lidl") to money(Spent, 1250, "Lidl"),
        bank("N26", "Hai speso 12,50 € da Lidl") to money(Spent, 1250, "Lidl"),
        bank("Satispay", "Hai pagato 3,50 € a Bar Roma") to money(Spent, 350, "Bar Roma"),
        // The shop in the title, before the amount.
        bank("PayPal", "Il tuo acquisto presso Zalando", "Hai pagato 49,90 € EUR") to money(Spent, 4990, "Zalando"),
    )

    @Test
    fun `amounts in any format, next to their currency, before or after`() = expect(
        bank("Bank", "Hai pagato 1.234,56 € presso Mediaworld") to money(Spent, 123_456, "Mediaworld"),
        bank("Bank", "You paid €1,234.56 to Apple") to money(Spent, 123_456, "Apple"),
        bank("Bank", "Pagati 30 euro presso Benzinaio") to money(Spent, 3000, "Benzinaio"),
        bank("Bank", "Addebito di EUR 7,90 presso Netflix") to money(Spent, 790, "Netflix"),
        bank("Bank", "Hai pagato 15 £ presso Pret A Manger") to money(Spent, 1500, "Pret A Manger", "GBP"),
        bank("Bank", "You spent $23.49 at Starbucks") to money(Spent, 2349, "Starbucks", "$"),
        bank("Bank", "Hai speso 0,5 € presso Parcometro") to money(Spent, 50, "Parcometro"),
        // Four decimals aren't an amount.
        bank("Bank", "Hai pagato 12,3456 € presso Bar") to Reading.Ignored(NoAmount),
        // Only a balance isn't an amount either.
        bank("Bank", "Saldo disponibile: 1.234,56 €") to Reading.Ignored(Other),
    )

    @Test
    fun `a card's or a shop's number, a date and a time aren't the amount beside them`() = expect(
        bank("Bank", "Utilizzo carta *1234 EUR 12,50 c/o ESSELUNGA MILANO")
            to money(Spent, 1250, "ESSELUNGA MILANO", card = "1234"),
        bank("Bank", "Acquisto con carta 1234 € 12,50 presso CONAD") to money(Spent, 1250, "CONAD", card = "1234"),
        bank("Bank", "Addebito del 24/12/2026 € 12,50 presso CONAD") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Operazione del 24-12-2026 EUR 12,50 presso CONAD") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Acquisto 24/12 EUR 12,50 presso Lidl") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Acquisto ore 14:25 EUR 12,50 presso Lidl") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Pagamento effettuato 12,50 EUR 14.25") to money(Spent, 1250, merchant = null),
        // Whole amounts before a date, or before another amount, are still the amount.
        bank("Bank", "Hai pagato 12 EUR 12.03.2026 presso Lidl") to money(Spent, 1200, "Lidl"),
        bank("Bank", "Hai speso 12 € 24.12.26 presso BAR ROMA") to money(Spent, 1200, "BAR ROMA"),
        bank("Bank", "Hai pagato 20 EUR 2,50 EUR di commissioni presso Lidl") to money(Spent, 2000, "Lidl"),
        bank("Bank", "Acquisto con carta 1250 €") to money(Spent, 125_000, merchant = null, card = "1250"),
        // Right after a card's star or a date's dash, by its decimals.
        bank("Bank", "CARTA *1234*12,50 EUR*CONAD MILANO*24/12/2026 pagamento")
            to money(Spent, 1250, merchant = null, card = "1234"),
        bank("Bank", "Pagamento 24/12/2026-12,50 EUR presso CONAD") to money(Spent, 1250, "CONAD"),
    )

    @Test
    fun `money in, money sent to a person, cash and what can't be told`() = expect(
        bank("Bank", "Bonifico ricevuto: 1.250,00 € da ACME SRL") to money(Received, 125_000, "ACME SRL"),
        revolut("Zalando", "Rimborso di 17 €") to money(Received, 1700, "Zalando"),
        bank("HYPE", "Accredito stipendio di 1.850,00 EUR") to money(Received, 185_000, merchant = null),
        bank("Bank", "Hai inviato un bonifico di 200 € a Giulia Bianchi") to money(Sent, 20_000, "Giulia Bianchi"),
        bank("PayPal", "Hai inviato 12,40 € a Mario Rossi") to money(Sent, 1240, "Mario Rossi"),
        bank("Bank", "Prelievo di 50,00 € presso ATM Intesa Sanpaolo") to money(Cash, 5000, "ATM Intesa Sanpaolo"),
        // Milan's transport is called ATM: a payment there isn't cash.
        bank("Bank", "Hai pagato 2 € presso ATM Milano") to money(Spent, 200, "ATM Milano"),
        // An amount and a card, but nothing says which way: not a payment until a person says so.
        bank("Fineco", "Carta *1234: 12,50 EUR") to money(way = null, cents = 1250, merchant = null, card = "1234"),
        // Its title could be a shop's name, or any words: it isn't passed on for one.
        bank("Bank", "Per te, Marco", "Il tuo preventivo da 120 € è pronto")
            to money(way = null, cents = 12_000, merchant = null),
    )

    @Test
    fun `codes, declines, reminders, offers and access alerts aren't payments`() = expect(
        bank("Bank", "Codice 482913 per autorizzare il pagamento di 23,99 €") to Reading.Ignored(Code),
        bank("Bank", "Il tuo codice OTP è 1234") to Reading.Ignored(Code),
        bank("Bank", "Your One-Time Password for an Amex SafeKey purchase of €49.00 is 123456")
            to Reading.Ignored(Code),
        bank("Bank", "Conferma il pagamento di 12,50 € su Amazon nell'app") to Reading.Ignored(Code),
        bank("Bank", "Pagamento rifiutato: 12,50 € presso CONAD") to Reading.Ignored(Declined),
        bank("Bank", "Il pagamento di 12,50 € non è andato a buon fine") to Reading.Ignored(Declined),
        bank("Bank", "Operazione non autorizzata: 98,25 €") to Reading.Ignored(Declined),
        bank("Bank", "Il 1° dicembre ti verrà addebitato 9,99 € per Spotify") to Reading.Ignored(NotYet),
        bank("Bank", "Promemoria: la rata di 120 € scade domani") to Reading.Ignored(NotYet),
        bank("Bank", "Nuovo accesso da un dispositivo Android") to Reading.Ignored(Other),
    )

    @Test
    fun `words that look like those filters in a payment don't stop it`() = expect(
        // "due" is two in Italian; a discount and a shop called CODE are still payments.
        bank("Bank", "Hai pagato 3 € per due caffè presso Bar Roma") to money(Spent, 300, "Bar Roma"),
        bank("Bank", "Hai pagato 12,50 € con lo sconto del 10% presso CONAD") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Hai pagato 5 € con carta *1234 presso CODE CAFE")
            to money(Spent, 500, "CODE CAFE", card = "1234"),
        // A title with an emoji is a shop without it.
        revolut("☕ Bar Roma", "Hai speso 1,20 €") to money(Spent, 120, "Bar Roma"),
    )

    @Test
    fun `a shop's name stays whole, whatever words are in it`() = expect(
        wallet("Trattoria da Mario", "24,61 € con Carta Visa ••1501")
            to money(Spent, 2461, "Trattoria da Mario", card = "1501"),
        wallet("Bar A Modo Mio", "3,20 € con Mastercard ••1501") to money(Spent, 320, "Bar A Modo Mio", card = "1501"),
        wallet("Carta e Penna", "3,20 € con Mastercard ••1501") to money(Spent, 320, "Carta e Penna", card = "1501"),
        wallet("Cashback World", "3,20 € con Visa ••1501") to money(Spent, 320, "Cashback World", card = "1501"),
        revolut("Trattoria da Mario", "Hai speso 17 €\nSaldo di EUR: 100 €")
            to money(Spent, 1700, "Trattoria da Mario"),
        bank("Bank", "Hai pagato 12,50 € presso BAR IL GATTO. Saldo 100,00 €") to money(Spent, 1250, "BAR IL GATTO"),
        bank("Bank", "Hai pagato 12,50 € presso TRATTORIA CON CUCINA il 27/11 alle 13:20")
            to money(Spent, 1250, "TRATTORIA CON CUCINA"),
        bank("Bank", "Hai pagato 12,50 € presso DR. MAX FARMACIA") to money(Spent, 1250, "DR. MAX FARMACIA"),
        bank("Bank", "Hai pagato 12,50 € presso BAR SIG. ROSSI") to money(Spent, 1250, "BAR SIG. ROSSI"),
        // The end of a sentence, not an abbreviation.
        bank("Bank", "Hai pagato 12,50 € presso CAFFÈ. A presto") to money(Spent, 1250, "CAFFÈ"),
        bank("Bank", "Hai pagato 12,50 € presso LIDL 5B. A presto") to money(Spent, 1250, "LIDL 5B"),
        bank("Bank", "Hai pagato 40,00 € presso TRATTORIA SULL'ACQUA") to money(Spent, 4000, "TRATTORIA SULL'ACQUA"),
        bank("Bank", "Hai pagato 40,00 € presso Trattoria sull'Acqua") to money(Spent, 4000, "Trattoria sull'Acqua"),
        bank("Bank", "Hai pagato 40,00 € presso ZALANDO nell'app") to money(Spent, 4000, "ZALANDO"),
        bank("Bank", "Hai pagato 12,50 € presso PROMO SPORT") to money(Spent, 1250, "PROMO SPORT"),
        bank("Bank", "Hai pagato 120 € presso BUDGET RENT") to money(Spent, 12_000, "BUDGET RENT"),
        bank("Bank", "Hai pagato 12,50 € presso TRANSFERMARKT") to money(Spent, 1250, "TRANSFERMARKT"),
        // The app's name is in the shop's, but isn't it.
        bank("ING", "PARKING ROMA", "Hai pagato 2 €") to money(Spent, 200, "PARKING ROMA"),
    )

    @Test
    fun `the shop is after the words that name it, not how it was paid`() = expect(
        bank("Bank", "Addebito di 10,99 € su conto 1234 da NETFLIX") to money(Spent, 1099, "NETFLIX"),
        bank("Bank", "Addebito diretto di 35,90 € da parte di VODAFONE ITALIA")
            to money(Spent, 3590, "VODAFONE ITALIA"),
        bank("Bank", "Pagamento di 80,00 € a favore di ENEL ENERGIA") to money(Spent, 8000, "ENEL ENERGIA"),
        bank("Bank", "Pagamento di 12,50 € effettuato a mezzo carta *1234 presso CONAD")
            to money(Spent, 1250, "CONAD", card = "1234"),
        bank("Bank", "Operazione autorizzata: 98.25 euro, PAYPAL *PAG PUB. Non sei stato tu? Blocca la carta da app")
            to money(Spent, 9825, "PAYPAL *PAG PUB"),
        bank("Bank", "Autorizzata operazione carta n. 1234 di 12,50 EUR presso CONAD")
            to money(Spent, 1250, "CONAD", card = "1234"),
        bank("Bank", "Utilizzo carta *1234 di EUR 12,50 c/o ESSELUNGA MILANO il 24/12 ore 18:02")
            to money(Spent, 1250, "ESSELUNGA MILANO", card = "1234"),
        bank("Bank", "Il pagamento di 12,50 € presso CONAD è stato autorizzato") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Acquisto presso CONAD di 12,50 €") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento con carta", "CONAD SUPERSTORE - 12,50 EUR") to money(Spent, 1250, "CONAD SUPERSTORE"),
        bank("Bank", "Pagamento con carta", "12,50 EUR CONAD SUPERSTORE") to money(Spent, 1250, "CONAD SUPERSTORE"),
        bank("Bank", "Lidl -12,50 €", "Pagamento con carta *1234") to money(Spent, 1250, "Lidl", card = "1234"),
        bank("PayPal", "Hai inviato un pagamento di 10,00 € EUR a Spotify") to money(Spent, 1000, "Spotify"),
        bank("PayPal", "You sent a payment of €10.00 EUR to Spotify") to money(Spent, 1000, "Spotify"),
        bank("Bank", "PAGAMENTO DI EUR 12,50 PRESSO CONAD IL 27/11 ALLE ORE 14:25") to money(Spent, 1250, "CONAD"),
    )

    @Test
    fun `what comes with a payment doesn't change it`() = expect(
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Visualizza la ricevuta") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Hai pagato 10,00 € presso IP. Cashback 0,10 €") to money(Spent, 1000, "IP"),
        bank("Bank", "Hai pagato 10,00 € presso IP. Ti abbiamo inviato la ricevuta") to money(Spent, 1000, "IP"),
        bank("Bank", "Hai pagato 24,50 € presso CARREFOUR 5566. Non sei stato tu? Verifica nell'app")
            to money(Spent, 2450, "CARREFOUR 5566"),
        bank("Bank", "Hai pagato 24,50 € presso CARREFOUR 5566 con carta *1234. Verifica nell'app")
            to money(Spent, 2450, "CARREFOUR 5566", card = "1234"),
        bank("Bank", "Hai pagato 12,50 € presso CONAD. Codice operazione 12345678") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Saldo aggiornato. Pagati 10,00 € presso CONAD") to money(Spent, 1000, "CONAD"),
        bank("Bank", "Sconto di 5,00 € applicato: hai pagato 20,00 € presso ZARA") to money(Spent, 2000, "ZARA"),
        bank("Bank", "Hai avuto 5,00 € di sconto e pagato 20,00 € presso ZARA") to money(Spent, 2000, "ZARA"),
        bank("Bank", "Hai pagato 5 € con un coupon presso ZARA") to money(Spent, 500, "ZARA"),
        bank("Bank", "La tua banca conferma il pagamento di 12,50 € presso CONAD") to money(Spent, 1250, "CONAD"),
        // Only a fee is one.
        bank("Bank", "Commissione di 2,00 € addebitata") to money(Spent, 200, merchant = null),
    )

    @Test
    fun `a payment's own code isn't one to type`() = expect(
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Codice autorizzazione 123456") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD, codice di approvazione: 123456")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD (codice riferimento 123456)") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD\nCodice di transazione 123456\nSaldo 100,00 €")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Codice autorizzazione 123456. Usa l'app per i dettagli")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "You paid €12.50 at Lidl. Authorisation code 123456") to money(Spent, 1250, "Lidl"),
        bank("Bank", "You paid €12.50 at Lidl. Auth code: 123456") to money(Spent, 1250, "Lidl"),
        bank("Bank", "You received €20.00 from Mario. Transaction code 123456") to money(Received, 2000, "Mario"),
        bank("Bank", "Payment of €12.50 at Lidl. Approval code 123456") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Payment of €12.50 at Lidl - reference code 123456") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Codice autorizzazione n. 0A12B3")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento con QR code di 12,50 € presso CONAD. Codice autorizzazione 123456")
            to money(Spent, 1250, "CONAD"),
        // A bank's advice on codes isn't about this one.
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Codice autorizzazione 123456. Non ti chiederemo mai il codice")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Payment of €12.50 at Lidl. Auth code 123456. Never share your PIN with anyone")
            to money(Spent, 1250, "Lidl"),
        // One to type, or to keep, by what's said of it or by where it is.
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Codice autorizzazione 123456, inseriscilo per confermare")
            to Reading.Ignored(Code),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Codice autorizzazione 123456. Non condividere questo codice")
            to Reading.Ignored(Code),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Codice autorizzazione: 123456. Scade tra 5 minuti")
            to Reading.Ignored(Code),
        bank("Bank", "Codice autorizzazione 123456 per il pagamento di 12,50 € presso CONAD") to Reading.Ignored(Code),
        bank("Bank", "Pagamento di 12,50 € presso CONAD: usa il codice autorizzazione 123456") to Reading.Ignored(Code),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Il tuo codice di autorizzazione è 123456")
            to Reading.Ignored(Code),
        bank("Bank", "Conferma il pagamento di 12,50 € presso CONAD. Codice autorizzazione 123456")
            to Reading.Ignored(Code),
        bank("Bank", "Payment of €12.50 at Lidl. Authorisation code: 123456. Do not share it") to Reading.Ignored(Code),
        bank("Bank", "Payment of €12.50 at Lidl. Your authorisation code is 123456") to Reading.Ignored(Code),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Codice autorizzazione 123456. Non darlo a nessuno")
            to Reading.Ignored(Code),
        bank("Bank", "Payment of €12.50 at Lidl. Authorisation code 123456. Never share this with anyone")
            to Reading.Ignored(Code),
        bank("Bank", "OTP", "Pagamento di 12,50 € presso CONAD. Codice autorizzazione 123456.")
            to Reading.Ignored(Code),
        bank("Bank", "Codice di sicurezza", "Pagamento di 12,50 € presso CONAD. Codice autorizzazione 123456")
            to Reading.Ignored(Code),
        bank("Bank", "Autorizza", "Pagamento di 12,50 € presso CONAD. Codice autorizzazione 123456")
            to Reading.Ignored(Code),
        bank("Bank", "Security code", "Payment of €12.50 at Lidl. Authorisation code 123456") to Reading.Ignored(Code),
        // A one-time code, at the end of its sentence too.
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Codice per autorizzare il pagamento: 123456.")
            to Reading.Ignored(Code),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Codice di sicurezza: 123456.") to Reading.Ignored(Code),
        bank("Bank", "Il codice per il pagamento di 12,50 € presso CONAD è 123456.") to Reading.Ignored(Code),
        bank("Bank", "Payment of €12.50 at Lidl. OTP: 123456.") to Reading.Ignored(Code),
        bank("Bank", "Payment of €12.50 at Lidl. Code: 123456.") to Reading.Ignored(Code),
        bank("Bank", "Payment of €12.50 at Lidl. To authorise this payment, enter code 123456.")
            to Reading.Ignored(Code),
    )

    @Test
    fun `euros in capitals, thousands after a thin space, a sign for a word`() = expect(
        bank("Bank", "Pagamento carta EURO 12,50 presso CONAD") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 EURO presso CONAD") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 1\u202F234,56 € presso MEDIAWORLD") to money(Spent, 123_456, "MEDIAWORLD"),
        bank("Bank", "Pagamento di CHF 1'234.50 presso MIGROS") to money(Spent, 123_450, "MIGROS", "CHF"),
        bank("Bank", "Lidl", "-12,50 €") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Mario Rossi", "+12,50 €") to money(Received, 1250, "Mario Rossi"),
        // An IBAN's digits aren't an amount.
        bank("Bank", "Bonifico su 01234567890123456789012 EUR") to Reading.Ignored(Other),
    )

    @Test
    fun `money that came in isn't spent, whoever tells of it`() = expect(
        bank("Bank", "Mario Rossi ti ha inviato 20 €") to money(Received, 2000, "Mario Rossi"),
        bank("Bank", "Mario Rossi ti ha pagato 20 €") to money(Received, 2000, "Mario Rossi"),
        bank("Bank", "Hai ricevuto un bonifico di 1.250,00 € da ACME SRL") to money(Received, 125_000, "ACME SRL"),
        bank("Bank", "Bonifico in entrata", "1.250,00 € da ACME SRL") to money(Received, 125_000, "ACME SRL"),
        bank("Bank", "Storno di 12,50 € presso CONAD") to money(Received, 1250, "CONAD"),
    )

    @Test
    fun `totals, requests, offers and what's still to come aren't payments`() = expect(
        bank("Bank", "Questa settimana hai speso 230,50 €") to Reading.Ignored(Summary),
        bank("Bank", "Hai speso 120 € da Esselunga questa settimana") to Reading.Ignored(Summary),
        bank("Bank", "Hai speso 80 € del tuo budget di 100 €") to Reading.Ignored(Summary),
        bank("Bank", "You spent €230.50 this month") to Reading.Ignored(Summary),
        bank("Bank", "Richiesta di pagamento di 20 € da Mario") to Reading.Ignored(NotYet),
        bank("Bank", "Mario ti ha richiesto 20 €") to Reading.Ignored(NotYet),
        bank("Bank", "Domani ti addebiteremo 9,99 € per Spotify") to Reading.Ignored(NotYet),
        bank("Bank", "Avviso di pagamento di 80 € da Comune di Milano") to Reading.Ignored(NotYet),
        bank("Bank", "Acquista ora a 9,99 €") to Reading.Ignored(Offer),
        bank("Bank", "5 € di sconto su una spesa minima di 30 €") to Reading.Ignored(Offer),
        bank("Bank", "Promo Zalando", "Fino a 50 € di sconto") to Reading.Ignored(Offer),
        bank("Bank", "Codice 482913 per il pagamento di 23,99 € presso ZALANDO") to Reading.Ignored(Code),
        bank("Bank", "Il codice di verifica per il pagamento di 12,50 € presso AMAZON è 123456")
            to Reading.Ignored(Code),
        bank("Bank", "Pagamento di 12,50 € presso CONAD rifiutato") to Reading.Ignored(Declined),
        bank("Bank", "Pagamento di 12,50 € presso CONAD non autorizzato") to Reading.Ignored(Declined),
    )

    @Test
    fun `a request, an invoice or a bill sent to be paid isn't money that came in`() = expect(
        bank("PayPal", "Netflix sent you a money request for €9.99") to Reading.Ignored(NotYet),
        bank("PayPal", "Mario Rossi", "Mario Rossi sent you a request for €9.99") to Reading.Ignored(NotYet),
        bank("PayPal", "Netflix sent you a new invoice for €9.99") to Reading.Ignored(NotYet),
        bank("PayPal", "Netflix sent you a €9.99 bill") to Reading.Ignored(NotYet),
        bank("PayPal", "You received an invoice for €9.99 from Netflix") to Reading.Ignored(NotYet),
        bank("PayPal", "You sent Mario a money request for €9.99") to Reading.Ignored(NotYet),
        bank("PayPal", "Mario ti ha inviato una richiesta di 9,99 €") to Reading.Ignored(NotYet),
        bank("PayPal", "ENEL ti ha mandato una nuova bolletta di 45,00 €") to Reading.Ignored(NotYet),
        bank("PayPal", "ENEL ti ha inviato la bolletta di gennaio: 45,00 €") to Reading.Ignored(NotYet),
        bank("PayPal", "Netflix sent you the invoice for €9.99") to Reading.Ignored(NotYet),
        bank("PayPal", "Hai inviato a Mario una richiesta di 9,99 €") to Reading.Ignored(NotYet),
        // Money sent, whatever it's for, and a request that was paid.
        bank("PayPal", "Mario sent you €10") to money(Received, 1000, "Mario"),
        bank("PayPal", "Mario sent you a bill payment of €20.00") to money(Received, 2000, "Mario"),
        bank("PayPal", "You received a bill credit of €10.00 from Vodafone") to money(Received, 1000, "Vodafone"),
        bank("PayPal", "Mario sent you €20.00 for an invoice") to money(Received, 2000, "Mario"),
        bank("PayPal", "Mario ti ha inviato 20,00 € per una bolletta") to money(Received, 2000, "Mario"),
        bank("PayPal", "Mario ha pagato la tua richiesta di 20,00 €") to money(Received, 2000, "Mario"),
        bank("PayPal", "You paid €9.99 to Netflix, Netflix sent you an invoice") to money(Spent, 999, "Netflix"),
    )

    @Test
    fun `a payment that came back, or came in, isn't spent`() = expect(
        bank("Bank", "Il tuo pagamento di 23,99 € a ZALANDO è stato rimborsato") to money(Received, 2399, "ZALANDO"),
        bank("Bank", "Your payment of €12.50 to Zalando was refunded") to money(Received, 1250, "Zalando"),
        bank("Bank", "Your purchase of €12.50 at Zalando has been refunded") to money(Received, 1250, "Zalando"),
        bank("Bank", "Payment of €20.00 from Mario received") to money(Received, 2000, "Mario"),
        bank("Bank", "Pagamento di 20 € da Mario ricevuto") to money(Received, 2000, "Mario"),
        bank("Bank", "Pagamento di 20 € ricevuto") to money(Received, 2000, merchant = null),
        // The shop received it.
        bank("Bank", "Pagamento di 12,50 € ricevuto da CONAD") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Your payment of €12.50 to Lidl was received") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Pagamento di 12,50 € ricevuto correttamente da CONAD") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Il pagamento di 12,50 € a Zalando è stato riaccreditato") to money(Received, 1250, "Zalando"),
        bank("Bank", "Your payment of €12.50 to Zalando was returned") to money(Received, 1250, "Zalando"),
        // It could still.
        bank("Bank", "Pagamento di 89,00 € presso DECATHLON, può essere rimborsato entro 365 giorni")
            to money(Spent, 8900, "DECATHLON"),
        // Something else came back.
        bank("Bank", "Hai pagato 12,50 € presso CONAD, commissione rimborsata") to money(Spent, 1250, "CONAD"),
    )

    @Test
    fun `New Balance is a shop, and a balance can be what's paid with`() = expect(
        bank("Bank", "Acquisto presso NEW BALANCE di 120,00 €") to money(Spent, 12_000, "NEW BALANCE"),
        bank("Bank", "Pagamento a New Balance: 120,00 €") to money(Spent, 12_000, "New Balance"),
        bank("Bank", "Hai pagato 120,00 € presso NEW BALANCE") to money(Spent, 12_000, "NEW BALANCE"),
        revolut("New Balance", "Hai speso 120 €") to money(Spent, 12_000, "New Balance"),
        bank("PayPal", "Hai pagato con il saldo PayPal 12,50 € a Spotify") to money(Spent, 1250, "Spotify"),
        bank("Bank", "New balance €120.00 after a payment of €12.50 at Lidl") to money(Spent, 1250, "Lidl"),
        bank("Bank", "New Balance: €450.00. Card payment of €12.50 at Lidl") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Acquisto presso NEW BALANCE di 120,00 €. Questo mese hai speso 500,00 €")
            to money(Spent, 12_000, "NEW BALANCE"),
    )

    @Test
    fun `what a person writes with the money, and an account's number, aren't in the name`() = expect(
        bank("Bank", "Hai ricevuto 500,00 € da Mario Rossi per Visita psichiatra")
            to money(Received, 50_000, "Mario Rossi"),
        bank("Bank", "Hai ricevuto un bonifico di 500,00 € da Mario Rossi: visita psichiatra")
            to money(Received, 50_000, "Mario Rossi"),
        bank("Bank", "Hai ricevuto 20,00 € da Mario Rossi \"buon compleanno\"") to money(Received, 2000, "Mario Rossi"),
        bank("Bank", "You received €20.00 from Mario Rossi with the message Happy birthday my love")
            to money(Received, 2000, "Mario Rossi"),
        bank("Bank", "Mario ti ha inviato 20,00 € - regalo per la nonna malata") to money(Received, 2000, "Mario"),
        revolut("Mario Rossi", "Ti ha inviato 20 € · visita psichiatra") to money(Received, 2000, "Mario Rossi"),
        bank("Bank", "Hai inviato 500,00 € a IT60X0542811101000000123456") to money(Sent, 50_000, merchant = null),
        bank("Bank", "Your payment of 50.00 EUR to Jane Doe IBAN IT60X0542811101000000123456 was made")
            to money(Spent, 5000, "Jane Doe"),
        bank("Bank", "Your payment of 50.00 EUR to Jane Doe GB29 NWBK 6016 1331 9268 19 was made")
            to money(Spent, 5000, "Jane Doe"),
        // A shop's name can have the same words.
        bank("Bank", "Hai pagato 20,00 € presso BLUE NOTE MILANO") to money(Spent, 2000, "BLUE NOTE MILANO"),
        bank("Bank", "Hai pagato 20,00 € presso RISTORANTE \"DA MARIO\"")
            to money(Spent, 2000, "RISTORANTE \"DA MARIO\""),
        bank("Bank", "Hai pagato 20,00 € presso Bar per Tutti") to money(Spent, 2000, "Bar per Tutti"),
        revolut("Bar per Tutti", "Rimborso di 17 €") to money(Received, 1700, "Bar per Tutti"),
        bank("Bank", "Hai pagato 20,00 € presso AB12 CAFE ROMA") to money(Spent, 2000, "AB12 CAFE ROMA"),
    )

    @Test
    fun `without an amount, only a payment's own words are worth telling`() = expect(
        bank("Bank", "Hai pagato con la carta *1234 presso CONAD") to Reading.Ignored(NoAmount),
        bank("Bank", "Pagamento autorizzato presso CONAD") to Reading.Ignored(NoAmount),
        bank("Bank", "You paid at Lidl with your card") to Reading.Ignored(NoAmount),
        bank("Bank", "Pagamento rifiutato presso CONAD") to Reading.Ignored(Declined),
        // A bank's news, and what's about something else than a payment.
        bank("Bank", "Scopri le novità sui pagamenti con smartphone") to Reading.Ignored(Other),
        bank("Bank", "Proteggi i tuoi pagamenti: la carta può restare bloccata") to Reading.Ignored(Other),
        bank("Bank", "La tua carta *1234 è stata bloccata per i pagamenti online") to Reading.Ignored(Other),
        bank("Bank", "Hai ricevuto un nuovo documento") to Reading.Ignored(Other),
        bank("Bank", "Hai inviato la richiesta") to Reading.Ignored(Other),
        bank("Bank", "Hai effettuato l'accesso da un nuovo telefono") to Reading.Ignored(Other),
        bank("Bank", "Accesso non riuscito") to Reading.Ignored(Other),
        bank("Bank", "Il tuo appuntamento in filiale è stato annullato") to Reading.Ignored(Other),
        bank("Bank", "Hai pagato con la carta? Approfitta della promozione") to Reading.Ignored(Offer),
    )

    @Test
    fun `a text Android hid says so, whatever its title`() {
        val hiddenText = "Contenuti della notifica sensibili nascosti"

        PaymentNotificationReader.read(bank("Bank", hiddenText), hiddenText) shouldBe Reading.Ignored(Hidden)
        PaymentNotificationReader.read(bank("Bank", "Hai pagato 3 € a Bar Roma"), hiddenText) shouldBe
            money(Spent, 300, "Bar Roma")
    }

    @Test
    fun `a title on two lines names a shop on one, and too long a number isn't an amount`() = expect(
        bank("Bank", "BAR\u2028ROMA\nCENTRO", "Hai pagato 2 €") to money(Spent, 200, "BAR ROMA CENTRO"),
        bank("Bank", "Hai pagato 123.456.789.123.456.789.123 € presso CONAD") to Reading.Ignored(NoAmount),
    )

    @Test
    fun `a payment abroad counts as the account does, when the bank says what it makes`() {
        val abroad = PaymentNotificationReader.read(bank("Bank", "Hai pagato 50,00 $ (47,10 €) presso AMAZON"))
            as Reading.Money

        abroad shouldBe money(Spent, 5000, "AMAZON", "$").copy(counterpart = Counted(4710, "EUR"))
        abroad.inCurrency("EUR") shouldBe money(Spent, 4710, "AMAZON").copy(counterpart = Counted(5000, "$"))
        abroad.inCurrency("USD").currency shouldBe "USD"
        abroad.inCurrency("GBP") shouldBe abroad
        // And back, with the bank's own amount kept by its sign.
        abroad.inCurrency("EUR").inCurrency("USD") shouldBe
            money(Spent, 5000, "AMAZON", "USD").copy(counterpart = Counted(4710, "EUR"))
    }

    @Test
    fun `what the bank makes of a payment abroad is read however it's written`() {
        listOf(
            "Hai pagato 50,00 USD (pari a 47,10 €) presso AMAZON",
            "Hai pagato 50,00 USD, pari a 47,10 €, presso AMAZON",
            "Hai pagato 50,00 USD (controvalore EUR 47,10) presso AMAZON",
            "Hai pagato 50,00 USD / 47,10 EUR presso AMAZON",
        ).map { bank("Bank", it) to money(Spent, 5000, "AMAZON", "USD").copy(counterpart = Counted(4710, "EUR")) }
            .let { expect(*it.toTypedArray()) }
        // Two amounts, maybe of two things.
        expect(bank("Bank", "Hai pagato 50,00 USD, 47,10 EUR presso AMAZON") to money(Spent, 5000, "AMAZON", "USD"))
    }

    @Test
    fun `a sign that says its country is in that country's currency`() {
        listOf(
            "HK$500.00" to "HKD", "CA$500.00" to "CAD", "C$500.00" to "CAD", "A$500.00" to "AUD", "AU$500.00" to "AUD",
            "NZ$500.00" to "NZD", "S$500.00" to "SGD", "MX$500.00" to "MXN", "R$ 500,00" to "BRL", "NT$500" to "TWD",
            "AR$500.00" to "ARS", "COL$500.00" to "COP", "RD$500.00" to "DOP", "EC$500.00" to "XCD",
            "J$500.00" to "JMD", "500.00 TT$" to "TTD", "BB$500.00" to "BBD", "BZ$500.00" to "BZD",
            "GY$500.00" to "GYD", "FJ$500.00" to "FJD", "N$500.00" to "NAD", "CN¥500" to "CNY", "JP¥500" to "JPY",
            "US$500.00" to "USD", "500,00 HK$" to "HKD", "500,00CA$" to "CAD",
            // A code beside it says so too.
            "$500.00 CAD" to "CAD", "500,00 $ USD" to "USD", "CAD$500.00" to "CAD", "AUD $500.00" to "AUD",
            "¥500 JPY" to "JPY", "$500.00 TWD" to "TWD", "TWD 500.00" to "TWD",
            // Alone it doesn't, nor does a word before it.
            "$500.00" to "$", "¥500" to "¥", "VISA$500.00" to "$",
        ).map { (amount, currency) ->
            bank("Bank", "You paid $amount at Apple") to money(Spent, 50_000, "Apple", currency)
        }.let { expect(*it.toTypedArray()) }
        expect(
            wallet("7-Eleven", "HK$50.00 with Visa ••1234") to money(Spent, 5000, "7-Eleven", "HKD", card = "1234"),
            bank("Bank", "Lidl -CA$12.50", "Card payment") to money(Spent, 1250, "Lidl", "CAD"),
            // The number before it is a shop's or a card's, though this one has no decimals.
            samsung("Prova Visa Card", "MARKET 284 HK$50") to money(Spent, 5000, "MARKET 284", "HKD"),
            bank("Bank", "You paid with card 1234 HK$50 at Apple") to money(Spent, 5000, "Apple", "HKD", card = "1234"),
            // The code is the next amount's.
            bank("Bank", "You paid $64.10 HKD 500.00 at Apple") to money(Spent, 6410, "Apple", "$"),
        )
    }

    @Test
    fun `an amount and its code are apart from another right after them`() = expect(
        bank("Bank", "You paid $64.10 CAD $46.80 USD at Lidl") to money(Spent, 6410, "Lidl", "CAD"),
        bank("Bank", "You spent $20.00 AUD $5.00 cashback at Lidl") to money(Spent, 2000, "Lidl", "AUD"),
        bank("Bank", "Payment of $20.00 CAD $0.50 fee at Lidl") to money(Spent, 2000, "Lidl", "CAD"),
        bank("Bank", "Card 1234: $54.20 CAD $1,200.00 available") to money(null, 5420, null, "CAD", card = "1234"),
        bank("Bank", "Purchase of $54.20 USD: 12/24 at STARBUCKS") to money(Spent, 5420, "STARBUCKS", "USD"),
        bank("Bank", "You paid ¥500 JPY ¥30 CNY at Lidl") to money(Spent, 50_000, "Lidl", "JPY"),
    )

    @Test
    fun `another country's dollars aren't the account's, but for what the bank makes of them`() {
        fun counted(text: String, account: String) =
            (PaymentNotificationReader.read(bank("Bank", text)) as Reading.Money).inCurrency(account)
                .let { Counted(it.cents, it.currency) }

        counted("You paid HK$500.00 at Apple", "USD") shouldBe Counted(50_000, "HKD")
        counted("You paid HK$500.00 at Apple", "HKD") shouldBe Counted(50_000, "HKD")
        counted("You paid US$20.00 at Apple", "CAD") shouldBe Counted(2000, "USD")
        counted("You paid $20.00 USD at Apple", "CAD") shouldBe Counted(2000, "USD")
        counted("You paid CN¥30.00 at Luckin", "JPY") shouldBe Counted(3000, "CNY")
        counted("You paid $20.00 at Apple", "CAD") shouldBe Counted(2000, "CAD")
        counted("You paid $120 at 7-Eleven", "TWD") shouldBe Counted(12_000, "TWD")
        counted("You paid HK$500.00 ($64.10) at Apple", "USD") shouldBe Counted(6410, "USD")
        counted("You paid $20.00 CAD ($14.60 USD) at Apple", "USD") shouldBe Counted(1460, "USD")
        counted("You paid $64.10 (HK$500.00) at Apple", "USD") shouldBe Counted(6410, "USD")
    }

    @Test
    fun `an amount with a sign that several currencies share is the same in any of them`() {
        Counted(5000, "$").isSameAs(Counted(5000, "USD")) shouldBe true
        Counted(5000, "CAD").isSameAs(Counted(5000, "$")) shouldBe true
        Counted(5000, "CAD").isSameAs(Counted(5000, "USD")) shouldBe false
        Counted(5000, "$").isSameAs(Counted(5000, "EUR")) shouldBe false
        Counted(5000, "$").isSameAs(Counted(4710, "USD")) shouldBe false
    }
}

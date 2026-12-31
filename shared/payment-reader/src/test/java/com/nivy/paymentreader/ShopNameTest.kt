package com.nivy.paymentreader

import com.nivy.paymentreader.MoneyWay.Cash
import com.nivy.paymentreader.MoneyWay.Received
import com.nivy.paymentreader.MoneyWay.Spent
import com.nivy.paymentreader.NotPayment.Declined
import com.nivy.paymentreader.NotPayment.Hold
import com.nivy.paymentreader.NotPayment.Summary
import org.junit.Test

/** The reader, on shops with an amount in their name, and on amounts beside a name that aren't part of it. */
class ShopNameTest {

    @Test
    fun `at a shop with an amount in its name, Google Wallet's payment is what was paid there`() = expect(
        wallet("EURO 2000 SRL", "24,61 € con Intesa Visa ••1234") to money(Spent, 2461, "EURO 2000 SRL", card = "1234"),
        wallet("TUTTO A 1 EURO", "8,50 € con Intesa Visa ••1234") to money(Spent, 850, "TUTTO A 1 EURO", card = "1234"),
        wallet("1€ SHOP", "8,50 € con Intesa Visa ••1234") to money(Spent, 850, "1€ SHOP", card = "1234"),
        wallet("EURO3", "8,50 € con Visa") to money(Spent, 850, "EURO3"),
        wallet("TUTTO A 0,99 €", "8,50 € con Visa") to money(Spent, 850, "TUTTO A 0,99 €"),
        wallet("TUTTO A 1 EURO", "1,00 € con Visa") to money(Spent, 100, "TUTTO A 1 EURO"),
        wallet("EURO 2000 SRL", "$20.00 with Visa ••1234")
            to money(Spent, 2000, "EURO 2000 SRL", currency = "$", card = "1234"),
        wallet("EURO 2000 SRL", "Rimborso di 24,61 € su Carta Visa ••1234")
            to money(Received, 2461, "EURO 2000 SRL", card = "1234"),
        wallet("EURO 2000 SRL", "Pagamento rifiutato: 24,61 € con Carta Visa ••1234") to Reading.Ignored(Declined),
    )

    @Test
    fun `at a shop with an amount in its name, Revolut's payment is what was paid there`() = expect(
        revolut("Tutto a 1 euro", "Hai pagato 8,50 € presso Tutto a 1 euro\nSaldo: 24,53 €")
            to money(Spent, 850, "Tutto a 1 euro"),
        revolut("Tutto a 1 euro", "Hai pagato 1 € presso Tutto a 1 euro\nSaldo: 24,53 €")
            to money(Spent, 100, "Tutto a 1 euro"),
        revolut("Tutto a 1 euro", "🍕 Hai speso 17 €\nSaldo di EUR: 1.722,83 €")
            to money(Spent, 1700, "Tutto a 1 euro"),
        revolut("Tutto a 1 euro", "Paid €4.55 at Tutto a 1 euro\nEUR Balance: €1,234.56")
            to money(Spent, 455, "Tutto a 1 euro"),
        revolut("Tutto a 1 euro", "Hai speso 1 €") to money(Spent, 100, "Tutto a 1 euro"),
        revolut("1€ SHOP", "Hai speso 8,50 €") to money(Spent, 850, "1€ SHOP"),
        revolut("Euro 2000 Srl", "Hai speso 24,61 €") to money(Spent, 2461, "Euro 2000 Srl"),
        revolut("Bar Euro 2000", "🍕 Hai speso 17 €\nSaldo di EUR: 1.722,83 €") to money(Spent, 1700, "Bar Euro 2000"),
        revolut("Pizza 5 Euro", "Hai pagato 8,50 € presso Pizza 5 Euro\nSaldo: 24,53 €")
            to money(Spent, 850, "Pizza 5 Euro"),
        revolut("Farmacia EUR 1960", "Hai speso 8,50 €") to money(Spent, 850, "Farmacia EUR 1960"),
        revolut("EURO3", "Hai speso 500 CZK (20,10 €)")
            to money(Spent, 50_000, "EURO3", currency = "CZK").copy(counterpart = Counted(2010, "EUR")),
        revolut("Tutto a 1 euro", "Rimborso di 17 €") to money(Received, 1700, "Tutto a 1 euro"),
        revolut("Tutto a 1 euro", "34,53 € temporary hold") to Reading.Ignored(Hold),
    )

    @Test
    fun `at a shop with an amount in its name, Samsung Wallet's payment is the amount after the name`() = expect(
        samsung("Prova Visa Card", "EURO 2000 SRL 17,00 €") to money(Spent, 1700, "EURO 2000 SRL"),
        samsung("Prova Visa Card", "PIZZERIA EURO 2000 SRL 17,00 €") to money(Spent, 1700, "PIZZERIA EURO 2000 SRL"),
        samsung("Prova Visa Card", "PIZZA 5 EURO EUR 17.00") to money(Spent, 1700, "PIZZA 5 EURO"),
        samsung("Prova Visa Card", "TUTTO A 1 EURO 8 €") to money(Spent, 800, "TUTTO A 1 EURO"),
        samsung("Prova Visa Card", "1€ SHOP EUR 17.00") to money(Spent, 1700, "1€ SHOP"),
        samsung("Prova Visa Card", "TUTTO A 0,99 € 8,50 €") to money(Spent, 850, "TUTTO A 0,99 €"),
    )

    @Test
    fun `a bank's text can name the shop before what was paid or after it`() = expect(
        bank("Bank", "Pagamento di 24,61 € presso EURO 2000 SRL") to money(Spent, 2461, "EURO 2000 SRL"),
        bank("Bank", "Hai pagato presso EURO 2000 SRL 24,61 €") to money(Spent, 2461, "EURO 2000 SRL"),
        bank("Bank", "Acquisto presso EURO 2000 SRL di 24,61 €. Saldo 100,00 €") to money(Spent, 2461, "EURO 2000 SRL"),
        bank("Bank", "Hai pagato presso TUTTO A 1 EURO 8 €") to money(Spent, 800, "TUTTO A 1 EURO"),
        bank("Bank", "Pagamento di 8,50 € presso 1€ SHOP") to money(Spent, 850, "1€ SHOP"),
        bank("Bank", "You spent €12.50 at EURO 2000 SRL") to money(Spent, 1250, "EURO 2000 SRL"),
        bank("Bank", "Hai pagato 35,00 € con la carta *1234 il 18.12 da EURO 2000 SRL, CITTÀ.")
            to money(Spent, 3500, "EURO 2000 SRL", card = "1234"),
        bank("Bank", "Operazione sopra soglia: 150,00 € presso EURO 2000 SRL")
            to money(Spent, 15_000, "EURO 2000 SRL"),
        bank("Bank", "EURO 2000 SRL", "Hai pagato 35,00 € con la carta *1234 il 18.12 da EURO 2000 SRL, CITTÀ.")
            to money(Spent, 3500, "EURO 2000 SRL", card = "1234"),
        bank("PayPal", "Pagamento a EURO 2000 SRL di 9,99 €") to money(Spent, 999, "EURO 2000 SRL"),
        bank("PayPal", "Il tuo acquisto presso EURO 2000 SRL", "Hai pagato 49,90 € EUR")
            to money(Spent, 4990, "EURO 2000 SRL"),
        bank("Bank", "Rimborso di 24,61 € da EURO 2000 SRL") to money(Received, 2461, "EURO 2000 SRL"),
        bank("Bank", "Storno di 24,61 € presso EURO 2000 SRL") to money(Received, 2461, "EURO 2000 SRL"),
    )

    @Test
    fun `an amount in the title stays the payment's over what the text says of other money`() = expect(
        bank("Bank", "You paid €12.50 at Lidl", "Round-up: €0.50 to Savings") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Hai pagato 12,50 €", "LIDL. Conto: 1.234,00 €") to money(Spent, 1250, null),
        bank("Bank", "Hai ricevuto 200 €", "Nuovo totale 1.250 €") to money(Received, 20_000, null),
        bank("Bank", "You paid €12.50 at Lidl", "You've spent €230 this month") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Hai pagato 12 € a Lidl", "Hai speso 230 € con la carta *1234")
            to money(Spent, 1200, "Lidl", card = "1234"),
        bank("Bank", "Hai pagato presso Lidl 12 €", "Hai speso 230 € con la carta *1234")
            to money(Spent, 1200, "Lidl", card = "1234"),
        // Whole euros and no verb, as a name can be.
        bank("Bank", "LIDL 12 €", "Totale speso: 230 €") to money(Spent, 1200, "LIDL"),
        bank("Bank", "12 € LIDL", "Totale speso: 230 €") to money(Spent, 1200, "LIDL"),
        bank("Bank", "Euro 12 presso LIDL", "Totale speso: 230 €") to money(Spent, 1200, "LIDL"),
        bank("Bank", "Euro 50", "Pagamento con carta *1234 presso LIDL. Commissione 1 €")
            to money(Spent, 5000, "LIDL", card = "1234"),
        bank("Bank", "€12 at Lidl", "You've spent €230 on Groceries") to money(Spent, 1200, "Lidl"),
        bank("Bank", "Lidl €12", "You've spent €230 today") to money(Spent, 1200, "Lidl"),
        bank("Bank", "LIDL 12 €", "Costo operazione 1 €") to money(Spent, 1200, "LIDL"),
        bank("Bank", "Netflix 12 €", "Ultimo pagamento: 10 €") to money(Spent, 1200, "Netflix"),
        bank("Bank", "Netflix €9", "Your next payment of €12 will be taken on 15 January")
            to money(Spent, 900, "Netflix"),
        bank("Bank", "LIDL -12 €", "Hai speso 230 € con carta *1234 a dicembre")
            to money(Spent, 1200, "LIDL", card = "1234"),
        bank("Bank", "-12 €", "Hai pagato con carta. Spesi 230 €") to money(Spent, 1200, null),
        bank("Bank", "12 EUR", "Hai pagato 12 EUR con carta *1234") to money(Spent, 1200, null, card = "1234"),
        bank("Bank", "Amazon 50 €", "Hai pagato 54,20 USD con carta *1234")
            to money(Spent, 5000, "Amazon", card = "1234"),
    )

    @Test
    fun `an amount after a shop's name stays what was paid there, with others after it`() = expect(
        samsung("Prova Visa Card", "LIDL $20.00 (€18.50)")
            to money(Spent, 2000, "LIDL", currency = "$").copy(counterpart = Counted(1850, "EUR")),
        samsung("Prova Visa Card", "LIDL €12. You've spent €230 this month") to money(Spent, 1200, "LIDL"),
        samsung("Prova Visa Card", "LIDL €12 Total €230") to money(Spent, 1200, "LIDL"),
        bank("Bank", "Acquisto presso CONAD 12 EUR Disp: 1.230,00 EUR") to money(Spent, 1200, "CONAD"),
        bank("Bank", "Acquisto presso CONAD 12 EUR Totale: 230 EUR") to money(Spent, 1200, "CONAD"),
        bank("Bank", "Acquisto presso CONAD 12 €, costo operazione 1 €") to money(Spent, 1200, "CONAD"),
        bank("Bank", "Acquisto presso AMAZON 50 EUR 54,20 USD") to money(Spent, 5000, "AMAZON"),
        bank("Bank", "Pagamento a ENEL 50 EUR Spese 1 EUR") to money(Spent, 5000, "ENEL"),
        bank("Bank", "Hai prelevato presso ATM ROMA 100 EUR Costo 2,00 EUR") to money(Cash, 10_000, "ATM ROMA"),
        bank("Bank", "Hai ricevuto da Mario Rossi 100 € Totale 1.100 €") to money(Received, 10_000, null),
        bank("Bank", "You've spent at Lidl €80 of €100") to Reading.Ignored(Summary),
        bank("Bank", "Hai pagato presso CONAD 12 € con un buono da 5 €") to money(Spent, 1200, "CONAD"),
        bank("Bank", "Hai pagato presso CONAD 12 €. Questo mese hai speso 230 €") to money(Spent, 1200, "CONAD"),
    )

    @Test
    fun `an amount before a shop's name stays what was paid there, with others around it`() = expect(
        bank("Bank", "Pagamento da 12 € CONAD, costo operazione 1 €") to money(Spent, 1200, "CONAD"),
        bank("Bank", "Pagamento da Euro 12 CONAD, costo operazione 1 €") to money(Spent, 1200, "CONAD"),
        bank("Bank", "Sconto di 5 € sul pagamento da Euro 50 CONAD") to money(Spent, 5000, "CONAD"),
    )
}

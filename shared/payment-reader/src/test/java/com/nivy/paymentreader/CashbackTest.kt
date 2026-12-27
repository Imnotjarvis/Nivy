package com.nivy.paymentreader

import com.nivy.paymentreader.MoneyWay.Received
import com.nivy.paymentreader.MoneyWay.Spent
import org.junit.Test

/** The reader, on messages that name cashback, and the purchase that brought it. */
class CashbackTest {

    @Test
    fun `what came in is the cashback, not the purchase that brought it`() = expect(
        bank("Bank", "Hai ricevuto 0,12 € di cashback per il tuo acquisto di 12,50 € presso CONAD")
            to money(Received, 12, "CONAD"),
        bank("Bank", "Hai guadagnato 0,12 € di cashback sul pagamento di 12,50 € a CONAD")
            to money(Received, 12, "CONAD"),
        bank("Bank", "Cashback ricevuto: 0,12 € per il tuo acquisto di 12,50 € presso CONAD")
            to money(Received, 12, "CONAD"),
        bank("Bank", "Ti è stato accreditato un cashback di 0,12 € per l'acquisto di 12,50 € presso CONAD")
            to money(Received, 12, "CONAD"),
        bank("Bank", "Hai ricevuto 0,50 € di cashback su 12,50 € spesi presso CONAD") to money(Received, 50, "CONAD"),
        bank("Bank", "You received €0.12 cashback for your purchase of €12.50 at Lidl") to money(Received, 12, "Lidl"),
        bank("Bank", "You've earned €0.12 in cash back on your €12.50 purchase at Lidl") to money(Received, 12, "Lidl"),
        bank("Bank", "€0.12 cashback credited for your payment of €12.50 at Lidl") to money(Received, 12, "Lidl"),
        bank("Bank", "Hai ricevuto 5,00 € di cashback da SATISPAY") to money(Received, 500, "SATISPAY"),
        // A purchase abroad, with what the bank makes of it.
        bank("Bank", "Hai ricevuto 0,12 € di cashback per il tuo acquisto di 12,50 $ (11,40 €) presso AMAZON")
            to money(Received, 12, "AMAZON"),
    )

    @Test
    fun `a purchase named after its cashback is never spent, whatever joins the two`() = expect(
        bank("Bank", "Hai ricevuto un cashback di 0,12 € relativo al tuo acquisto di 12,50 € presso CONAD")
            to money(Received, 12, "CONAD"),
        bank("Bank", "Hai ricevuto 0,12 € di cashback grazie al tuo acquisto da 12,50 € presso CONAD")
            to money(Received, 12, "CONAD"),
        bank("Bank", "Hai ricevuto 0,12 € di cashback perché hai speso 12,50 € presso CONAD")
            to money(Received, 12, "CONAD"),
        bank("Bank", "Hai ricevuto 0,12 € di cashback: acquisto presso CONAD di 12,50 €")
            to money(Received, 12, "CONAD"),
        bank("Bank", "You've earned €0.12 cashback for your recent card purchase of €12.50 at Lidl")
            to money(Received, 12, "Lidl"),
        bank("Bank", "You received €0.12 cashback for the €12.50 you spent at Lidl") to money(Received, 12, "Lidl"),
    )

    @Test
    fun `cashback is what came in after the purchase that brought it too, or with only the title saying so`() = expect(
        bank("Bank", "Per il tuo acquisto di 12,50 € presso CONAD hai ricevuto 0,12 € di cashback")
            to money(Received, 12, "CONAD"),
        bank("Bank", "Grazie al tuo acquisto di 12,50 € presso CONAD hai ricevuto 0,12 € di cashback")
            to money(Received, 12, "CONAD"),
        bank("Bank", "Per il tuo acquisto di 12,50 $ (11,40 €) presso AMAZON hai ricevuto 0,12 € di cashback")
            to money(Received, 12, "AMAZON"),
        bank("Bank", "Il tuo acquisto di 12,50 € presso CONAD ti ha fatto guadagnare 0,12 € di cashback")
            to money(Received, 12, "CONAD"),
        bank("Bank", "Your €12.50 purchase at Lidl earned you €0.12 cashback") to money(Received, 12, "Lidl"),
        bank("Bank", "With your purchase of €12.50 at Lidl you earned €0.12 cashback") to money(Received, 12, "Lidl"),
        bank("Bank", "Cashback ricevuto", "0,12 € per il tuo acquisto di 12,50 € presso CONAD")
            to money(Received, 12, "CONAD"),
        bank("Bank", "Cashback received", "€0.12 for your €12.50 purchase at Lidl") to money(Received, 12, "Lidl"),
    )

    @Test
    fun `a purchase that only mentions its cashback is one, of its own amount`() = expect(
        bank("Bank", "Hai pagato 12,50 € presso CONAD e hai ricevuto 0,12 € di cashback")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Hai ricevuto 0,12 € di cashback")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD, cashback 0,12 €") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD con 0,12 € di cashback") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Per il tuo acquisto di 12,50 € presso CONAD riceverai 0,12 € di cashback")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Hai ricevuto 0,12 € di cashback. Grazie per il tuo acquisto di 12,50 € presso CONAD")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Cashback di 0,12 € in arrivo: hai pagato 12,50 € presso CONAD") to money(Spent, 1250, "CONAD"),
        bank("Bank", "You paid €12.50 at Lidl and earned €0.12 cashback") to money(Spent, 1250, "Lidl"),
        revolut("CONAD", "Hai speso 12,50 €\nCashback 0,12 €") to money(Spent, 1250, "CONAD"),
        revolut("Lidl", "You spent €12.50\n+€0.12 cashback") to money(Spent, 1250, "Lidl"),
        wallet("CONAD", "12,50 € con Visa ••1501\nCashback 0,12 €") to money(Spent, 1250, "CONAD", card = "1501"),
        wallet("Lidl", "€12.50 with Visa ••1501\nYou earned €0.12 cashback")
            to money(Spent, 1250, "Lidl", card = "1501"),
        // One paid with cashback.
        bank("Bank", "Hai usato 2,00 € di cashback per il tuo acquisto di 12,50 € presso CONAD")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "With €2.00 cashback, you paid €12.50 at Lidl") to money(Spent, 1250, "Lidl"),
    )

    @Test
    fun `cashback told again, or as a total, leaves the purchase and what else came in as they are`() = expect(
        bank("Bank", "Acquisto di 12,50 € presso CONAD, cashback 0,12 € (totale cashback 4,30 €)")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Acquisto di 12,50 € presso CONAD, 0,12 € di cashback su 12,50 €") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Hai pagato 12,50 € presso CONAD. Hai ricevuto 0,12 € di cashback su 12,50 €")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Payment of €20.00 from Mario received\nCashback €0.12") to money(Received, 2000, "Mario"),
        bank("Bank", "Saldo cashback: 4,30 € dopo il tuo acquisto di 12,50 € presso CONAD")
            to money(Spent, 1250, "CONAD"),
    )

    @Test
    fun `a card named for its cashback says nothing of the money`() = expect(
        bank("Bank", "Carta Cashback", "Addebito per il pagamento di 12,50 € presso CONAD")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento con Carta Cashback di 12,50 € presso CONAD") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Your Cashback Everyday Card was charged for a purchase of €12.50 at Lidl")
            to money(Spent, 1250, "Lidl"),
        wallet("CONAD", "12,50 € con Cashback Visa ••1501") to money(Spent, 1250, "CONAD", card = "1501"),
    )
}

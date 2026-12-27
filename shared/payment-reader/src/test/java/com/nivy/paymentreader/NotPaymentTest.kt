package com.nivy.paymentreader

import com.nivy.paymentreader.MoneyWay.Received
import com.nivy.paymentreader.MoneyWay.Spent
import com.nivy.paymentreader.NotPayment.Code
import com.nivy.paymentreader.NotPayment.Declined
import com.nivy.paymentreader.NotPayment.LowBalance
import com.nivy.paymentreader.NotPayment.NotYet
import com.nivy.paymentreader.NotPayment.Offer
import com.nivy.paymentreader.NotPayment.Other
import com.nivy.paymentreader.NotPayment.Summary
import org.junit.Test

/**
 * What isn't a payment, however it's said, beside the same words in a payment made: in its shop's
 * name, or in what a bank adds to it. All made up, in the shapes banks use.
 */
class NotPaymentTest {

    @Test
    fun `a payment to approve isn't one made`() = expect(
        bank("Bank", "Apri l'app per autorizzare il pagamento di 23,99 € presso ZALANDO") to Reading.Ignored(Code),
        bank("Bank", "Pagamento online di 23,99 € presso ZALANDO. Conferma nell'app") to Reading.Ignored(Code),
        bank("Bank", "Pagamento di 23,99 € presso ZALANDO da autorizzare") to Reading.Ignored(Code),
        bank("Bank", "Autorizza pagamento di 23,99 € presso ZALANDO") to Reading.Ignored(Code),
        bank("Bank", "Autorizza l'operazione di 23,99 € presso ZALANDO") to Reading.Ignored(Code),
        bank("Bank", "Conferma l’acquisto di 23,99 € presso ZALANDO") to Reading.Ignored(Code),
        bank("Bank", "Tocca per confermare il pagamento di 23,99 € presso ZALANDO") to Reading.Ignored(Code),
        bank("Bank", "Per completare l'acquisto di 23,99 € presso ZALANDO apri l'app") to Reading.Ignored(Code),
        bank("Bank", "Hai una nuova richiesta di autorizzazione: pagamento di 23,99 € presso ZALANDO")
            to Reading.Ignored(Code),
        bank("Bank", "Confirm your payment of €23.99 at Zalando") to Reading.Ignored(Code),
        bank("Bank", "Approve this €23.99 purchase at Zalando") to Reading.Ignored(Code),
        bank("Bank", "Authorise payment of €23.99 to Zalando") to Reading.Ignored(Code),
        bank("Bank", "To complete your purchase of €23.99 at Zalando, open the app") to Reading.Ignored(Code),
        bank("Bank", "Autorizza spesa di 23,99 € presso ZALANDO") to Reading.Ignored(Code),
        bank("Bank", "Autorizza con PosteID l'operazione di 23,99 € presso ZALANDO") to Reading.Ignored(Code),
        bank("Bank", "Convalida il pagamento di 23,99 € presso ZALANDO") to Reading.Ignored(Code),
        bank("Bank", "Hai una richiesta di approvazione per un pagamento di 23,99 € presso ZALANDO")
            to Reading.Ignored(Code),
        bank("Bank", "Operazione in uscita di 9.682,05 EUR in fase di autorizzazione") to Reading.Ignored(Code),
        bank("Bank", "Stai effettuando un pagamento di 23,99 € presso ZALANDO: conferma con Mobile Token")
            to Reading.Ignored(Code),
        bank("Bank", "Stai pagando 23,99 € presso ZALANDO. Usa l'impronta") to Reading.Ignored(Code),
        bank("Bank", "Tap to approve: payment of €23.99 at Zalando") to Reading.Ignored(Code),
        bank("Bank", "Approval needed", "Payment of €23.99 at Zalando") to Reading.Ignored(Code),
        bank("Bank", "Zalando", "Payment of €23.99 needs your approval") to Reading.Ignored(Code),
        bank("Bank", "Payment of €23.99 at Zalando. Please confirm in the app") to Reading.Ignored(Code),
        bank("Bank", "Payment of €23.99 to Zalando. Open the app to approve") to Reading.Ignored(Code),
        bank("Bank", "Confirm it's you: payment of €23.99 to Zalando") to Reading.Ignored(Code),
        bank("Bank", "Pagamento di 23,99 € presso ZALANDO: serve la tua conferma") to Reading.Ignored(Code),
        bank("Bank", "Verify your payment of €23.99 at Zalando") to Reading.Ignored(Code),
        bank("Bank", "Richiesta di conferma: pagamento di 23,99 € presso ZALANDO") to Reading.Ignored(Code),
        bank("Bank", "Pagamento 3D Secure di 23,99 € presso ZALANDO. Apri l'app") to Reading.Ignored(Code),
        // "If you didn't make this payment" doesn't say that it was made.
        bank("Bank", "Pagamento di 23,99 € a ZARA: conferma nell'app. Se non hai effettuato tu il pagamento, chiama")
            to Reading.Ignored(Code),
        bank("Bank", "Pagamento di 23,99 € a ZARA. Entra in app per confermare. Se non hai autorizzato il pagamento")
            to Reading.Ignored(Code),
        bank("Bank", "Pagamento di 23,99 € presso ZALANDO. Se hai effettuato tu il pagamento, conferma nell'app")
            to Reading.Ignored(Code),
        bank("Bank", "Payment of €23.99 at Zalando. Don't approve this payment if it wasn't you")
            to Reading.Ignored(Code),
        // The same words of one made.
        bank("Bank", "Hai autorizzato il pagamento di 23,99 € presso ZALANDO") to money(Spent, 2399, "ZALANDO"),
        bank("Bank", "Pagamento approvato: 23,99 € presso ZALANDO") to money(Spent, 2399, "ZALANDO"),
        bank("Bank", "La tua banca conferma l'acquisto di 23,99 € presso ZALANDO")
            to money(Spent, 2399, "ZALANDO"),
        bank("Bank", "Nexi conferma l'avvenuto pagamento di 23,99 € presso ZALANDO")
            to money(Spent, 2399, "ZALANDO"),
        bank("Bank", "Conferma pagamento", "Pagamento di 23,99 € presso ZALANDO") to money(Spent, 2399, "ZALANDO"),
        bank("Bank", "We can confirm your payment of €23.99 to Zalando") to money(Spent, 2399, "Zalando"),
        bank("Bank", "This is to confirm your payment of €23.99 to Zalando") to money(Spent, 2399, "Zalando"),
        bank("Bank", "Hai pagato 23,99 € presso ZALANDO. Per autorizzare i prossimi pagamenti usa l'impronta")
            to money(Spent, 2399, "ZALANDO"),
        bank("Bank", "We're pleased to confirm your payment of €23.99 to Zalando") to money(Spent, 2399, "Zalando"),
    )

    @Test
    fun `what a bank adds about approving doesn't ask for it`() = expect(
        bank("Bank", "Card ending 1005 was charged €112.50 at HILTON. If you did not authorize this transaction call")
            to money(Spent, 11_250, "HILTON", card = "1005"),
        bank("Bank", "You’ve paid €12.50 at Lidl. Didn’t authorise this payment? Freeze your card")
            to money(Spent, 1250, "Lidl"),
        bank("Bank", "Payment of €12.50 at Lidl. We'll never call you to confirm a payment")
            to money(Spent, 1250, "Lidl"),
        bank("Bank", "Payment of €12.50 at Lidl. Use Face ID to approve your next payments")
            to money(Spent, 1250, "Lidl"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Se non sei stato tu ad autorizzare l'operazione chiamaci")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Non ti chiederemo mai di autorizzare un'operazione")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Puoi autorizzare o bloccare i pagamenti online dall'app")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Trovi la conferma nell'app") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Stai pagando troppo per la luce?")
            to money(Spent, 1250, "CONAD"),
        // A card's digits and a year aren't a code.
        bank("Bank", "Pagamento di 12,50 € con carta 1234 presso CONAD. Non sei stato tu? Verifica nell'app")
            to money(Spent, 1250, "CONAD", card = "1234"),
        bank("Bank", "Acquisto di 12,50 € il 24 dicembre 2026 presso CONAD. Verifica i movimenti nell'app")
            to money(Spent, 1250, "CONAD"),
    )

    @Test
    fun `a code isn't taken for the shop, nor for a part of its name`() = expect(
        bank("Bank", "Codice di sicurezza 482913", "Pagamento online di 50,00 EUR con la carta *1234")
            to Reading.Ignored(Code),
        bank("Bank", "Your code is 482913", "Online payment of €50.00 with card *1234") to Reading.Ignored(Code),
        bank("Bank", "Acquisto online di 23,90 EUR presso AMAZON codice OTP 123456") to Reading.Ignored(Code),
        bank("Bank", "Codice per il pagamento di 50,00 EUR presso AMAZON: 482913") to Reading.Ignored(Code),
        bank("Bank", "To authorise your payment of £50.00 at AMAZON use passcode 482913") to Reading.Ignored(Code),
        bank("Bank", "Per il pagamento di 50,00 € presso AMAZON inserisci 482913") to Reading.Ignored(Code),
        // Shops whose name has such a word, or a number of its own.
        bank("Bank", "Hai pagato 2,40 € presso PIN 2000") to money(Spent, 240, "PIN 2000"),
        bank("Bank", "Pagamento di 2,40 € presso CODE CAFE 5566") to money(Spent, 240, "CODE CAFE 5566"),
        bank("Bank", "Pagamento di 24,50 € presso ESSO 12345. Verifica nell'app") to money(Spent, 2450, "ESSO 12345"),
    )

    @Test
    fun `a payment that didn't go through isn't one, however it's said`() = expect(
        bank("Bank", "Pagamento non eseguito: 12,50 € presso CONAD") to Reading.Ignored(Declined),
        bank("Bank", "Il pagamento di 12,50 € presso CONAD non è stato completato") to Reading.Ignored(Declined),
        bank("Bank", "Il pagamento di 12,50 € presso CONAD non può essere completato") to Reading.Ignored(Declined),
        bank("Bank", "Impossibile completare il pagamento di 12,50 € presso CONAD") to Reading.Ignored(Declined),
        bank("Bank", "Non è stato possibile eseguire il pagamento di 12,50 € presso CONAD")
            to Reading.Ignored(Declined),
        bank("Bank", "Transazione bloccata: 12,50 € presso CONAD") to Reading.Ignored(Declined),
        bank("Bank", "Pagamento di 12,50 € presso CONAD fallito") to Reading.Ignored(Declined),
        bank("Bank", "Payment of €12.50 at Lidl was denied") to Reading.Ignored(Declined),
        bank("Bank", "Payment refused: €12.50 at Lidl") to Reading.Ignored(Declined),
        bank("Bank", "We blocked a payment of €12.50 at Lidl") to Reading.Ignored(Declined),
        bank("Bank", "Your payment of €12.50 at Lidl didn't go through") to Reading.Ignored(Declined),
        bank("Bank", "Your payment of €12.50 at Lidl was not completed") to Reading.Ignored(Declined),
        bank("Bank", "Your payment of €12.50 at Lidl couldn't be processed") to Reading.Ignored(Declined),
        bank("Bank", "We were unable to process your payment of €12.50 at Lidl") to Reading.Ignored(Declined),
        bank("Bank", "Hai effettuato un pagamento di 12,50 € presso CONAD. L'operazione è stata annullata")
            to Reading.Ignored(Declined),
        bank("Bank", "Il pagamento di 12,50 € presso CONAD non è stato accettato") to Reading.Ignored(Declined),
        bank("Bank", "Operazione non consentita: pagamento di 12,50 € presso CONAD") to Reading.Ignored(Declined),
        bank("Bank", "Non siamo riusciti ad addebitare 9,99 € per Netflix") to Reading.Ignored(Declined),
        bank("Bank", "Your payment of €12.50 at Lidl wasn’t processed") to Reading.Ignored(Declined),
        bank("Bank", "Your payment of €12.50 at Lidl has not gone through") to Reading.Ignored(Declined),
        bank("Bank", "Your payment of €12.50 to Spotify cannot be completed") to Reading.Ignored(Declined),
        bank("Bank", "We couldn't take your payment of €9.99 for Netflix") to Reading.Ignored(Declined),
        bank("Bank", "Your payment of €9.99 to Netflix could not be collected") to Reading.Ignored(Declined),
        bank("Bank", "There was a problem with your payment of €9.99 to Netflix") to Reading.Ignored(Declined),
        bank("Bank", "Credito insufficiente per il pagamento di 12,50 € presso CONAD") to Reading.Ignored(LowBalance),
        bank("Bank", "Saldo basso: ricarica per il pagamento di 9,99 € a Netflix") to Reading.Ignored(LowBalance),
        bank("Bank", "You don’t have enough money for the €12.50 payment to Lidl") to Reading.Ignored(LowBalance),
        bank("Bank", "We stopped a €12.50 payment to Lidl") to Reading.Ignored(Declined),
        bank("Bank", "Errore nel pagamento di 9,99 € a Netflix. Riprova") to Reading.Ignored(Declined),
        bank("Bank", "C'è stato un problema con il pagamento di 9,99 € a Netflix") to Reading.Ignored(Declined),
        // With a question, an "if" or "be cancelled" beside it.
        bank("Bank", "Pagamento di 12,50 € presso CONAD rifiutato: vuoi riprovare?") to Reading.Ignored(Declined),
        bank("Bank", "Il pagamento di 12,50 € presso CONAD non è andato a buon fine: vuoi riprovare?")
            to Reading.Ignored(Declined),
        bank("Bank", "Payment of €12.50", "Your payment to Lidl wasn't completed - try again?")
            to Reading.Ignored(Declined),
        bank("Bank", "Tell us if this was you: declined payment of €12.50 at Lidl") to Reading.Ignored(Declined),
        bank("Bank", "Your payment of €12.50 to Lidl had to be cancelled") to Reading.Ignored(Declined),
        bank("Bank", "Payment of €12.50 to Lidl. It had to be cancelled") to Reading.Ignored(Declined),
        bank("Bank", "Operazione sospetta di 50,00 € presso AMAZON. La tua carta è stata bloccata")
            to Reading.Ignored(Declined),
        // The end of a company's name, not "if".
        bank("Bank", "Il pagamento di 12,50 € a ZALANDO SE è stato rifiutato") to Reading.Ignored(Declined),
    )

    @Test
    fun `what a bank adds in case of a refusal isn't one`() = expect(
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Se non è stata eseguita da te, blocca la carta")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Operazione non autorizzata? Chiamaci")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Hai pagato 12,50 € presso CONAD. La carta può essere bloccata dall'app")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Hai pagato 12,50 € presso CONAD. Può essere annullato entro 24 ore")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. L'operazione non può essere annullata")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "You paid €12.50 at Lidl. If this was not authorised, contact us") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. In caso di operazione non autorizzata chiama 800.52.52.52")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Payment of €12.50 at Lidl. To report a transaction not authorised by you call 800123456")
            to money(Spent, 1250, "Lidl"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Se non sei stato tu, la carta verrà bloccata su tua richiesta")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Payment of €12.50 at Lidl. Unauthorised? Tap to have the card blocked")
            to money(Spent, 1250, "Lidl"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Non è stato possibile inviare la ricevuta")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Payment of €12.50 at Lidl. A problem with your payment? Call us") to money(Spent, 1250, "Lidl"),
    )

    @Test
    fun `a payment cancelled, refused or expired isn't one, said with a noun too`() = expect(
        bank("Bank", "Annullamento operazione di 12,50 € presso CONAD") to Reading.Ignored(Declined),
        bank("Bank", "Annullamento operazione", "12,50 € presso CONAD") to Reading.Ignored(Declined),
        bank("Bank", "Ti confermiamo l'annullamento del pagamento di 12,50 € presso CONAD")
            to Reading.Ignored(Declined),
        bank("Bank", "Rifiuto pagamento di 12,50 € presso CONAD") to Reading.Ignored(Declined),
        bank("Bank", "Revoca dell'addebito di 12,50 € da NETFLIX") to Reading.Ignored(Declined),
        bank("Bank", "Errore pagamento: 12,50 € presso CONAD") to Reading.Ignored(Declined),
        bank("Bank", "Il tuo pagamento di 12,50 € a Lidl è scaduto") to Reading.Ignored(Declined),
        bank("Bank", "Il pagamento di 12,50 € presso CONAD risulta scaduto") to Reading.Ignored(Declined),
        bank("Bank", "Errore durante il pagamento di 12,50 € presso CONAD") to Reading.Ignored(Declined),
        bank("Bank", "Reversal of your €12.50 payment at Lidl") to Reading.Ignored(Declined),
        bank("Bank", "Cancellation of your payment of €12.50 at Lidl") to Reading.Ignored(Declined),
        bank("Bank", "Your payment of €12.50 to Lidl has expired") to Reading.Ignored(Declined),
        bank("Bank", "Payment error", "€12.50 at Lidl") to Reading.Ignored(Declined),
        bank("Bank", "There was an error with your payment of €12.50 to Netflix") to Reading.Ignored(Declined),
        // The same words in a payment made.
        bank("Bank", "Pagamento di 120,00 € presso BOOKING. Annullamento gratuito fino al 12/01")
            to money(Spent, 12_000, "BOOKING"),
        bank("Bank", "Hai pagato 120,00 € presso BOOKING, annullamento operazione entro 24 ore")
            to money(Spent, 12_000, "BOOKING"),
        bank("Bank", "Commissione di 10,00 € per annullamento operazione addebitata su carta *1234")
            to money(Spent, 1000, merchant = null, card = "1234"),
        bank("Bank", "Hai pagato 12,50 € per la revoca dell'operazione con carta *1234")
            to money(Spent, 1250, merchant = null, card = "1234"),
        bank("Bank", "Pagamento di 45,00 € per tassa rifiuti a COMUNE DI MILANO")
            to money(Spent, 4500, "COMUNE DI MILANO"),
        bank("Bank", "Pagamento di 45,00 € a ENEL per la bolletta che è scaduta il 15/12")
            to money(Spent, 4500, "ENEL"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. La tua carta è scaduta") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Payment of €120.00 at BOOKING.COM, free cancellation until 12 January")
            to money(Spent, 12_000, "BOOKING.COM"),
        bank("Bank", "You paid a €10.00 cancellation fee to Booking") to money(Spent, 1000, "Booking"),
        bank("Bank", "Payment of €9.99 for your expired subscription to Netflix") to money(Spent, 999, "Netflix"),
        // What came back is a refund.
        bank("Bank", "Rimborso di 12,50 € per annullamento operazione presso CONAD") to money(Received, 1250, "CONAD"),
        bank("Bank", "Annullamento operazione: storno di 12,50 € presso CONAD") to money(Received, 1250, "CONAD"),
        bank("Bank", "Refund for cancellation of your purchase of €12.50 at Zara") to money(Received, 1250, "Zara"),
    )

    @Test
    fun `an offer to pay in instalments isn't another payment`() = expect(
        bank("Bank", "Puoi dividere in 3 rate il tuo acquisto di 350,00 € presso MEDIAWORLD")
            to Reading.Ignored(Offer),
        bank("Bank", "Vuoi dividere il tuo acquisto di 350,00 € in 3 rate?") to Reading.Ignored(Offer),
        bank("Bank", "Rateizza il tuo acquisto di 350,00 € presso MEDIAWORLD") to Reading.Ignored(Offer),
        bank("Bank", "Vuoi rateizzare il pagamento di 350,00 € presso MEDIAWORLD?") to Reading.Ignored(Offer),
        bank("PayPal", "Paga in 3 rate il tuo acquisto di 90,00 € su Zalando") to Reading.Ignored(Offer),
        bank("PayPal", "Pay in 3 for your €90.00 purchase at Zalando") to Reading.Ignored(Offer),
        bank("Bank", "Split your €90.00 purchase at Zalando") to Reading.Ignored(Offer),
        bank("Bank", "Trasforma in rate il tuo acquisto di 350,00 € presso MEDIAWORLD") to Reading.Ignored(Offer),
        bank("Bank", "Suddividi in 3 rate il pagamento di 350,00 € presso MEDIAWORLD") to Reading.Ignored(Offer),
        bank("Bank", "Puoi pagare a rate l'acquisto di 350,00 € presso MEDIAWORLD") to Reading.Ignored(Offer),
        bank("Bank", "Il tuo acquisto di 350,00 € presso MEDIAWORLD è rateizzabile") to Reading.Ignored(Offer),
        bank("Bank", "Dilaziona il tuo acquisto di 350,00 € presso MEDIAWORLD") to Reading.Ignored(Offer),
        bank("Bank", "Your purchase of €350.00 at MediaWorld can be split into 3 payments") to Reading.Ignored(Offer),
        bank("Bank", "Your €350.00 purchase at MediaWorld is eligible for instalments") to Reading.Ignored(Offer),
        // An instalment paid, and a payment with the offer after it.
        bank("Bank", "Pagamento a rate di 30,00 € presso MEDIAWORLD") to money(Spent, 3000, "MEDIAWORLD"),
        bank("Bank", "Pagamento di 350,00 € presso MEDIAWORLD: vuoi rateizzare?") to money(Spent, 35_000, "MEDIAWORLD"),
        bank("Bank", "Purchase of €112.50 at HILTON - Pay in 3 with Plan It") to money(Spent, 11_250, "HILTON"),
        bank("Bank", "Hai pagato la rata 1 di 3: 20,00 €") to money(Spent, 2000, merchant = null),
        bank("PayPal", "Il tuo pagamento con Paga in 3 rate di 30,00 € a Zalando") to money(Spent, 3000, "Zalando"),
        bank("Bank", "Acquisto di 350,00 €, da pagare in 3 rate, presso MEDIAWORLD")
            to money(Spent, 35_000, "MEDIAWORLD"),
        bank("PayPal", "Your Pay in 3 payment of €30.00 to Zalando") to money(Spent, 3000, "Zalando"),
        bank("Bank", "Pagamento di 350,00 € presso MEDIAWORLD. Vuoi rateizzare?") to money(Spent, 35_000, "MEDIAWORLD"),
        bank("Bank", "Payment of €9.00 at SPLIT THE BILL CAFE") to money(Spent, 900, "SPLIT THE BILL CAFE"),
    )

    @Test
    fun `what's charged later, a limit and a prize aren't payments`() = expect(
        bank("Bank", "Domani addebito di 12,99 € per Netflix") to Reading.Ignored(NotYet),
        bank("Bank", "Prossimo addebito: 9,99 € per Netflix il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Pagamento ricorrente di 12,99 € previsto il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "È disponibile l'estratto conto: 450,00 € saranno addebitati il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Your next payment of €12.99 to Netflix is on 15 January") to Reading.Ignored(NotYet),
        bank("Bank", "Payment of €12.99 to Netflix tomorrow") to Reading.Ignored(NotYet),
        bank("Bank", "Addebito di 12,99 € da NETFLIX previsto il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Addebito di 12,99 € da NETFLIX, previsto il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Stiamo per addebitare 9,99 € per Netflix") to Reading.Ignored(NotYet),
        bank("Bank", "Netflix will charge you €9.99 on 15 January") to Reading.Ignored(NotYet),
        bank("Bank", "Pagamento di 45,00 € a ENEL da effettuare entro il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Hai un pagamento di 45,00 € a ENEL da saldare") to Reading.Ignored(NotYet),
        bank("Bank", "Addebito SDD di 45,00 € ENEL con scadenza 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Addebito pianificato di 45,00 € per ENEL") to Reading.Ignored(NotYet),
        bank("Bank", "Tra 3 giorni pagamento di 9,99 € a Netflix") to Reading.Ignored(NotYet),
        bank("Bank", "Ricordati del pagamento di 45,00 € a ENEL entro il 15/01") to Reading.Ignored(NotYet),
        bank("PayPal", "Mario ti chiede un pagamento di 20,00 €") to Reading.Ignored(NotYet),
        bank("PayPal", "We'll charge €9.99 to your card on 15 January") to Reading.Ignored(NotYet),
        bank("PayPal", "Your payment of €9.99 to Netflix is coming up") to Reading.Ignored(NotYet),
        bank("Bank", "Hai modificato il limite di pagamento a 500 €") to Reading.Ignored(Other),
        bank("Bank", "Il tuo limite di pagamento contactless è ora 50 € a operazione") to Reading.Ignored(Other),
        bank("Bank", "Hai raggiunto l'80% del limite di spesa: 400 € su 500 €") to Reading.Ignored(Summary),
        bank("Bank", "Il tuo limite di spesa è stato modificato a 500 €") to Reading.Ignored(Other),
        bank("Bank", "Your payment limit is now €500") to Reading.Ignored(Other),
        bank("Bank", "Con la nuova carta 50 € in regalo sul primo acquisto") to Reading.Ignored(Offer),
        bank("Bank", "Win €500 with every payment") to Reading.Ignored(Offer),
        // The same words after a payment, or in a shop's name.
        bank("Bank", "Pagamento di 9,99 € a Netflix. Prossimo addebito il 15/01") to money(Spent, 999, "Netflix"),
        bank("Bank", "Addebito di 9,99 € da Netflix, come previsto") to money(Spent, 999, "Netflix"),
        bank("Bank", "Pagamento di 9,99 € a Netflix, prossimo rinnovo il 15/01") to money(Spent, 999, "Netflix"),
        bank("Bank", "Card payment of €9.99 to Netflix (next payment on 15 January)") to money(Spent, 999, "Netflix"),
        bank("Bank", "Acquisto di 25,00 € presso FELTRINELLI, 5 € in regalo sul prossimo acquisto")
            to money(Spent, 2500, "FELTRINELLI"),
        bank("Bank", "Limite quasi raggiunto: pagamento di 12,50 € presso CONAD") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Operazione sopra soglia: 150,00 € presso MEDIAWORLD") to money(Spent, 15_000, "MEDIAWORLD"),
        bank("Bank", "Charge above your alert limit: €112.50 at HILTON") to money(Spent, 11_250, "HILTON"),
        bank("Bank", "Payment of €30.00 at NEXT") to money(Spent, 3000, "NEXT"),
        bank("Bank", "Pagamento di 2,00 € presso EDICOLA DOMANI") to money(Spent, 200, "EDICOLA DOMANI"),
        bank("Bank", "Acquisto di 2,00 € presso WIN FOR LIFE") to money(Spent, 200, "WIN FOR LIFE"),
        bank("Bank", "Acquisto presso OFF LIMIT di 12,50 €") to money(Spent, 1250, "OFF LIMIT"),
    )

    @Test
    fun `a payment still to be made isn't one, whatever verb or title says it`() = expect(
        bank("Bank", "Your payment of €9.99 to Netflix will be taken on 15 January") to Reading.Ignored(NotYet),
        bank("Bank", "A payment of €9.99 to Netflix will be made on 15 January") to Reading.Ignored(NotYet),
        bank("Bank", "A payment of €9.99 to Netflix will automatically be collected") to Reading.Ignored(NotYet),
        bank("Bank", "Payment of €9.99 to Netflix, which will be taken on 15 January") to Reading.Ignored(NotYet),
        bank("Bank", "Netflix", "Your €9.99 payment will be taken on 15 Jan") to Reading.Ignored(NotYet),
        bank("Bank", "Your payment of €20.00 with card ••1234 will be collected on 15 January")
            to Reading.Ignored(NotYet),
        bank("Bank", "We'll take your payment of €20.00 to Zalando on 15 January") to Reading.Ignored(NotYet),
        bank("Bank", "Payment of €9.99 to Netflix due 15 January") to Reading.Ignored(NotYet),
        bank("Bank", "Payment of €9.99 to Netflix, due January 15, 2027") to Reading.Ignored(NotYet),
        bank("Bank", "€45.00 payment to ENEL due by the 15th") to Reading.Ignored(NotYet),
        bank("Bank", "Il pagamento di 9,99 € a Netflix verrà effettuato il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Il pagamento di 9,99 € a Netflix sarà eseguito il 15/01/2027") to Reading.Ignored(NotYet),
        bank("Bank", "Il 15/01 verrà effettuato il pagamento di 45,00 € a ENEL ENERGIA") to Reading.Ignored(NotYet),
        bank("Bank", "Il pagamento di 45,00 € a ENEL: verrà effettuato il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "PAGAMENTO DI EUR 45,00 A ENEL VERRA' EFFETTUATO IL 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "La rata di 120,00 € verrà pagata il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Effettueremo il pagamento di 45,00 € a ENEL il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Hai un pagamento di 45,00 € a ENEL in programma il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Pagamento di 45,00 € a ENEL, in programma il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "You'll be charged €9.99 for Netflix on 15 January") to Reading.Ignored(NotYet),
        bank("Bank", "Your card ••1234 will automatically be charged €9.99 on 15 January") to Reading.Ignored(NotYet),
        bank("Bank", "€9.99 payment to Netflix due to be taken on 15 January") to Reading.Ignored(NotYet),
        bank("Bank", "Il pagamento di 9,99 € a Netflix verrà automaticamente addebitato il 15/01")
            to Reading.Ignored(NotYet),
        bank("Bank", "Il pagamento di 9,99 € a Netflix sta per essere addebitato") to Reading.Ignored(NotYet),
        bank("Bank", "Il pagamento di 9,99 € a Netflix avverrà il 15/01") to Reading.Ignored(NotYet),
        // What was made is something else, or the shop's name, or it wasn't.
        bank("Bank", "Your card bill of €450.00 for purchases made in December will be taken on 15 January")
            to Reading.Ignored(NotYet),
        bank("Bank", "L'addebito di 45,00 € per l'acquisto effettuato il 24/12 verrà eseguito il 15/01")
            to Reading.Ignored(NotYet),
        bank("Bank", "L'addebito di 450,00 € per gli acquisti effettuati con la carta *1234 è previsto il 15/01")
            to Reading.Ignored(NotYet),
        bank("Bank", "A payment of €9.99 to Netflix has been set up and will be taken on 15 January")
            to Reading.Ignored(NotYet),
        bank("Bank", "Payment of €9.99 to MADE.COM will be taken on 15 January") to Reading.Ignored(NotYet),
        bank("Bank", "Not yet paid: €45.00 to ENEL due 15 January") to Reading.Ignored(NotYet),
        bank("Bank", "€45.00 to be paid to ENEL, due 15 January") to Reading.Ignored(NotYet),
        // The amount's own sentence doesn't say that it's a payment: the other one does, and when.
        bank("Bank", "Pagamento in programma", "45,00 € a ENEL il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Prossimo pagamento", "45,00 € a ENEL il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Next payment", "€9.99 to Netflix on 15 January") to Reading.Ignored(NotYet),
        bank("Bank", "Netflix €9.99", "Your payment will be taken on 15 January") to Reading.Ignored(NotYet),
    )

    @Test
    fun `a payment that was made is one, also beside the words of one to come`() = expect(
        bank("Bank", "Payment of €12.50 at Lidl was approved and will be taken from your account on 15 January")
            to money(Spent, 1250, "Lidl"),
        bank("Bank", "Payment of €12.50 at Lidl approved and will be collected within 2 days")
            to money(Spent, 1250, "Lidl"),
        bank("Bank", "Your payment of €250.00 to Barclaycard has been received and will be processed within 2 days")
            to money(Spent, 25_000, "Barclaycard"),
        bank("Bank", "Il pagamento di 12,50 € presso CONAD è stato autorizzato e verrà elaborato entro 2 giorni")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD autorizzato, verrà eseguito entro 2 giorni")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "We've taken your payment of €20.00 to Klarna due on 15 January") to money(Spent, 2000, "Klarna"),
        bank("Bank", "You made a payment of €45.00 to ENEL due 15 January") to money(Spent, 4500, "ENEL"),
        bank("Bank", "Paid: €45.00 to ENEL, due 15 January") to money(Spent, 4500, "ENEL"),
        bank("Bank", "Your payment of €45.00 to ENEL, due 15 January, was made") to money(Spent, 4500, "ENEL"),
        bank("Bank", "Payment successful: €45.00 to ENEL due 15 January") to money(Spent, 4500, "ENEL"),
        bank("Bank", "Abbiamo eseguito il pagamento di 45,00 € a ENEL in programma oggi")
            to money(Spent, 4500, "ENEL"),
        bank("Bank", "Il pagamento in programma di 45,00 € a ENEL è andato a buon fine") to money(Spent, 4500, "ENEL"),
        bank("Bank", "Pagamento in programma eseguito", "45,00 € a ENEL") to money(Spent, 4500, "ENEL"),
        bank("Bank", "Payment made", "€45.00 to ENEL due 15 January") to money(Spent, 4500, "ENEL"),
        // A bank's own name.
        bank("Tomorrow", "Payment of €12.50 at Lidl") to money(Spent, 1250, "Lidl"),
    )

    @Test
    fun `what's to come after a payment, or beside it, leaves it one`() = expect(
        bank("Bank", "Your payment of €9.99 to Netflix was made") to money(Spent, 999, "Netflix"),
        bank("Bank", "Card payment of €9.99 to Netflix. Your next payment will be taken on 15 January")
            to money(Spent, 999, "Netflix"),
        bank("Bank", "Payment of €12.50 at Lidl. Your points will be collected within 2 days")
            to money(Spent, 1250, "Lidl"),
        bank("Bank", "Payment of €12.50 at Lidl will be on your next statement") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Lidl €12.50", "Card payment ••1234. Your next payment will be made on 15 January")
            to money(Spent, 1250, "Lidl", card = "1234"),
        wallet("7-Eleven", "€5.00 with Visa ••1234\nYour next payment earns points")
            to money(Spent, 500, "7-Eleven", card = "1234"),
        wallet("7-Eleven", "€5.00 with Visa\nTomorrow you'll see this payment in your statement")
            to money(Spent, 500, "7-Eleven"),
        revolut("Netflix", "-€9.99\nNext payment: 15 January") to money(Spent, 999, "Netflix"),
        bank("Bank", "Payment of €12.50 at Lidl. You'll be charged on 15 February with your statement")
            to money(Spent, 1250, "Lidl"),
        bank("Bank", "Your payment of €9.99 to Netflix due on 15 January has been taken")
            to money(Spent, 999, "Netflix"),
        bank("Bank", "Il pagamento di 45,00 € a ENEL in programma oggi è stato effettuato")
            to money(Spent, 4500, "ENEL"),
        // What the card pays later.
        bank("Bank", "Pagamento di 12,50 € presso CONAD con carta *1234. L'addebito verrà effettuato il 15/02")
            to money(Spent, 1250, "CONAD", card = "1234"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD, verrà effettuato l'addebito il 15/02")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD verrà contabilizzato entro 2 giorni")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 9,99 € a Netflix (il prossimo verrà effettuato il 15/01)")
            to money(Spent, 999, "Netflix"),
        // Two, in Italian, and a name.
        bank("Bank", "Pagamento di 20,00 € per due caffè presso BAR ROMA") to money(Spent, 2000, "BAR ROMA"),
        bank("Bank", "Pagamento di 20,00 € presso TEATRO DUE 15/01") to money(Spent, 2000, "TEATRO DUE"),
        bank("Bank", "Pagamento di 20,00 € presso DUE BY NIGHT") to money(Spent, 2000, "DUE BY NIGHT"),
        bank("Bank", "Pagamento di 20,00 € a Maria Sara Rossi") to money(Spent, 2000, "Maria Sara Rossi"),
    )

    @Test
    fun `what was spent over a month or a day, or beside something else, isn't a payment`() = expect(
        bank("Bank", "You spent €1,250.00 in November") to Reading.Ignored(Summary),
        bank("Bank", "In November 2026 you spent €1,250.00") to Reading.Ignored(Summary),
        bank("Bank", "You paid €320.00 in November") to Reading.Ignored(Summary),
        bank("Bank", "A novembre hai speso 1.250,00 €") to Reading.Ignored(Summary),
        bank("Bank", "Nel mese di novembre hai speso 1.250,00 €") to Reading.Ignored(Summary),
        bank("Bank", "Hai speso 1.250,00 € a novembre, il 10% in più rispetto a ottobre") to Reading.Ignored(Summary),
        bank("Bank", "Oggi hai speso 50,00 €") to Reading.Ignored(Summary),
        bank("Bank", "Oggi hai speso 50,00 €. Tocca per vedere i pagamenti") to Reading.Ignored(Summary),
        bank("Bank", "You've spent €50.00 today") to Reading.Ignored(Summary),
        bank("Bank", "You've spent €50.00 today at 3 shops") to Reading.Ignored(Summary),
        bank("Bank", "Hai speso 50,00 € oggi con 3 pagamenti") to Reading.Ignored(Summary),
        bank("Bank", "You spent €50.00 yesterday") to Reading.Ignored(Summary),
        bank("Bank", "Hai speso 200 € in più rispetto a ottobre") to Reading.Ignored(Summary),
        bank("Bank", "Hai speso 50,00 €. Sono 20 € in più rispetto a ieri") to Reading.Ignored(Summary),
        bank("Bank", "You spent €200 less than in October") to Reading.Ignored(Summary),
        bank("Bank", "You spent €1,250.00, up 10% compared to October") to Reading.Ignored(Summary),
        bank("Bank", "Hai speso 80 € su 100 €") to Reading.Ignored(Summary),
        // The title is a category, a greeting or what it is.
        bank("Bank", "Groceries", "You've spent €80 of €100") to Reading.Ignored(Summary),
        bank("Bank", "Groceries", "You spent €300.00 in November") to Reading.Ignored(Summary),
        bank("Bank", "Ottimo lavoro!", "Hai speso 1.250,00 € a novembre") to Reading.Ignored(Summary),
        bank("Bank", "Your November report", "You spent €1,250.00") to Reading.Ignored(Summary),
        bank("Bank", "Riepilogo novembre", "Hai speso 1.250,00 €") to Reading.Ignored(Summary),
    )

    @Test
    fun `a payment that says today or a month is one, by its shop, its card or its time`() = expect(
        bank("Bank", "Oggi hai speso 12,50 € da Lidl") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Hai speso 12,50 € da Lidl oggi") to money(Spent, 1250, "Lidl"),
        bank("Bank", "You spent €12.50 at Lidl today") to money(Spent, 1250, "Lidl"),
        revolut("Lidl", "Hai speso 12,50 € oggi") to money(Spent, 1250, "Lidl"),
        bank("Bank", "You spent €12.50 today with card ••1234") to money(Spent, 1250, merchant = null, card = "1234"),
        bank("Bank", "Hai speso 12,50 € con Visa oggi") to money(Spent, 1250, merchant = null),
        bank("Bank", "Hai speso 12,50 € oggi alle 14:25") to money(Spent, 1250, merchant = null),
        bank("Bank", "You spent €12.50 today at 2.25 pm") to money(Spent, 1250, merchant = null),
        bank("Bank", "Alle 14:25 di oggi hai speso 12,50 €") to money(Spent, 1250, merchant = null),
        bank("Bank", "You spent €12.50 at 14:25 today") to money(Spent, 1250, merchant = null),
        bank("Bank", "You spent €12.50 today using Apple Pay") to money(Spent, 1250, merchant = null),
        bank("Bank", "Hai speso 12,50 € oggi con la tua carta") to money(Spent, 1250, merchant = null),
        revolut("Caffè ☕ Roma", "Hai speso 3,00 € oggi") to money(Spent, 300, "Caffè Roma"),
        bank("Bank", "Your payment of €12.50 was made today") to money(Spent, 1250, merchant = null),
        bank("Bank", "Hai speso 12,50 € il 24 novembre") to money(Spent, 1250, merchant = null),
        bank("Bank", "You paid €12.50 at Lidl on 3 November") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Hai pagato la rata di novembre: 120,00 €") to money(Spent, 12_000, merchant = null),
        bank("Bank", "You paid €320.00 to Booking for your stay in November") to money(Spent, 32_000, "Booking"),
        bank("Bank", "Hai pagato 50,00 €. La prossima rata è a novembre") to money(Spent, 5000, merchant = null),
        bank("Bank", "Mare Hotel", "You paid €200.00 for your stay in May") to money(Spent, 20_000, "Mare Hotel"),
        bank("Bank", "Hai ricevuto 800,00 € per l'affitto da novembre") to money(Received, 80_000, merchant = null),
        // With a total after it.
        bank("Bank", "Hai speso 12,50 € da Lidl. Oggi hai speso 50,00 €") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Hai speso 12,50 € da Lidl, 5 € in più rispetto a ottobre") to money(Spent, 1250, "Lidl"),
        revolut("Lidl", "You spent €12.50\nYou've spent €80 of €100 on groceries") to money(Spent, 1250, "Lidl"),
        revolut("Lidl", "Hai speso 12,50 €\nA novembre hai speso 230 €") to money(Spent, 1250, "Lidl"),
        bank("Bank", "ENEL", "Pagamento di 45,00 € effettuato. 5 € in più rispetto a ottobre")
            to money(Spent, 4500, "ENEL"),
        bank("Bank", "Payment of €12.50 at Lidl. If it wasn't you, you may report it") to money(Spent, 1250, "Lidl"),
        // A part of what's owed, and what's off the price.
        bank("Bank", "You paid €20.00 of €60.00 to Zalando") to money(Spent, 2000, "Zalando"),
        bank("Bank", "You spent €12.50 less €2.00 cashback at Lidl") to money(Spent, 1250, "Lidl"),
        // A month's name is a shop's too, and a person's.
        bank("Bank", "Hai pagato 30,00 € presso MAGGIO") to money(Spent, 3000, "MAGGIO"),
        bank("Bank", "Hai pagato 30,00 € a Maggio") to money(Spent, 3000, "Maggio"),
        bank("Bank", "You paid €30.00 to April") to money(Spent, 3000, "April"),
        revolut("Caffè Novembre", "Hai speso 3,00 €") to money(Spent, 300, "Caffè Novembre"),
        bank("Bank", "Hai speso 12,50 € presso USA TODAY") to money(Spent, 1250, "USA TODAY"),
    )

    @Test
    fun `a payment counts whatever its bank adds up after it, a total doesn't`() = expect(
        bank("Bank", "Hai speso 12,50 € da Lidl. Questo mese hai speso 230,50 €") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Il tuo budget Spesa è al 50%")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Hai pagato 12,50 € presso CONAD. Operazione in attesa di contabilizzazione")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Codice operazione 12345678") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € da Lidl. Se non l'hai richiesto tu, blocca la carta")
            to money(Spent, 1250, "Lidl"),
        bank("Bank", "Pagamento di 12,50 € presso COOP. Ricorda: non ti chiediamo mai i codici")
            to money(Spent, 1250, "COOP"),
        revolut("Lidl", "Hai speso 12,50 €\nQuesto mese hai speso 230 €") to money(Spent, 1250, "Lidl"),
        // The title isn't a shop.
        bank("Bank", "La tua settimana", "Hai speso 230 €. La scorsa settimana hai speso 190 €")
            to Reading.Ignored(Summary),
        bank("Bank", "Ottimo lavoro!", "Hai speso 230 €. È il 10% in meno del mese scorso") to Reading.Ignored(Summary),
        bank("Bank", "Pagamento di 45,00 € a ENEL. Ricorda di pagare entro il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Hai speso 230,50 €. Ecco il riepilogo mensile") to Reading.Ignored(Summary),
        bank("Bank", "Riepilogo settimanale", "Hai speso 230 €") to Reading.Ignored(Summary),
        bank("Bank", "Pagamento di 12,50 € presso CONAD in attesa di conferma") to Reading.Ignored(NotYet),
    )

    @Test
    fun `what a bank adds after a payment about something else leaves it one`() = expect(
        bank("PayPal", "Hai pagato 12,50 € a Spotify. Verrà addebitato sul tuo conto bancario")
            to money(Spent, 1250, "Spotify"),
        revolut("Spotify", "Hai pagato 12,50 €\nVerrà addebitato sul tuo conto bancario")
            to money(Spent, 1250, "Spotify"),
        bank("Bank", "Hai pagato 12,50 € presso CONAD. Ricorda di lasciare una recensione")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 9,99 € a Netflix · Prossimo pagamento: 15/01") to money(Spent, 999, "Netflix"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Operazione autorizzata con 3D Secure")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Saldo basso: ricarica") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Accesso all'app per i dettagli")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento di 50,00 USD presso AMAZON. Si applicano commissioni")
            to money(Spent, 5000, "AMAZON", currency = "USD"),
    )

    @Test
    fun `an offer after a purchase, said with a noun too, leaves it one`() = expect(
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Approfitta delle offerte") to money(Spent, 1250, "CONAD"),
        bank("Bank", "Pagamento con carta di EUR 12,50 presso CONAD il 27/11. Vinci un viaggio")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "È stato effettuato un pagamento di 12,50 € presso CONAD. Promo di Natale attiva")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Intesa Sanpaolo: pagamento di 12,50 € presso CONAD. Approfitta delle offerte")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Gentile Cliente, ti confermiamo il pagamento di 12,50 € presso CONAD. Approfitta delle offerte")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Hai fatto un acquisto di 12,50 € presso CONAD. Approfitta delle offerte")
            to money(Spent, 1250, "CONAD"),
        bank("Bank", "Payment of €12.50 at Lidl. Terms and conditions apply") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Your €12.50 purchase at Lidl. Save up to 20% with our offers") to money(Spent, 1250, "Lidl"),
        bank("Bank", "Paid €12.50 at Lidl. Terms apply") to money(Spent, 1250, "Lidl"),
        bank("Bank", "You've made a purchase of €12.50 at Lidl. Terms apply") to money(Spent, 1250, "Lidl"),
        bank("Bank", "You have paid €12.50 at Lidl. New offer for you") to money(Spent, 1250, "Lidl"),
        revolut("Lidl", "🛒 Paid €12.50\nYou've spent €230 this month") to money(Spent, 1250, "Lidl"),
        revolut("Lidl", "Pagato 12,50 €\nApprofitta delle offerte") to money(Spent, 1250, "Lidl"),
        // The offer's own purchase.
        bank("Bank", "Acquisto minimo di 50 € presso ZARA. Approfitta delle offerte") to Reading.Ignored(Offer),
        bank("Bank", "Con un acquisto di 50 € presso ZARA ricevi un buono. Approfitta") to Reading.Ignored(Offer),
        bank("Bank", "Your next purchase of €50 at Zara earns double points. Terms apply") to Reading.Ignored(Offer),
        bank("Bank", "€10 off your purchase of €50 at Zara. Terms apply") to Reading.Ignored(Offer),
        bank("Bank", "Paid plans from €9.99. Terms apply") to Reading.Ignored(Offer),
        bank("Bank", "Spent €50 at Zara? Get points. Terms apply") to Reading.Ignored(Offer),
        bank("Bank", "When you have made a purchase of €50 at Zara, terms apply") to Reading.Ignored(Offer),
        bank("Bank", "Hai fatto un acquisto di almeno 50 € presso ZARA? Approfitta") to Reading.Ignored(Offer),
        bank("Bank", "Promo Zara", "Acquisto di 50,00 € presso ZARA") to Reading.Ignored(Offer),
    )

    @Test
    fun `a purchase whose bank says after it when it's charged isn't clear`() = expect(
        bank("Bank", "Pagamento di 12,50 € presso CONAD. Verrà addebitato il 15/02")
            to money(way = null, 1250, "CONAD"),
        bank("Bank", "Acquisto di 12,50 € presso CONAD con carta *1234. Sarà addebitato il 15/02")
            to money(way = null, 1250, "CONAD", card = "1234"),
        bank("Bank", "Pagamento di 45,00 € presso ENEL. Ricorda di pagare entro il 15/01")
            to money(way = null, 4500, "ENEL"),
        bank("Bank", "Payment of €12.50 at Lidl. It will be charged on 15 February") to money(way = null, 1250, "Lidl"),
        // Said to be made, or to come.
        bank("Bank", "You made a payment of €12.50 at Lidl. It will be charged on 15 February")
            to money(Spent, 1250, "Lidl"),
        revolut("Spotify", "Paid €9.99\nIt will be charged to your bank account") to money(Spent, 999, "Spotify"),
        bank("Bank", "Il pagamento di 45,00 € presso ENEL verrà addebitato il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "Pagamento di 45,00 € a ENEL. Verrà addebitato il 15/01") to Reading.Ignored(NotYet),
        bank("Bank", "If you made a payment of €45.00 to ENEL, ignore this reminder") to Reading.Ignored(NotYet),
    )

    @Test
    fun `without a shop, a card or a word that it was made, nothing says that it's a payment`() = expect(
        bank("Bank", "Get €10 when you make your first purchase") to money(way = null, 1000, merchant = null),
        bank("Bank", "Un buono da 10 € ti aspetta: fai un acquisto entro il 31/12")
            to money(way = null, 1000, merchant = null),
        bank("Bank", "Il pagamento minimo dovuto è di 45,00 €") to money(way = null, 4500, merchant = null),
        bank("Bank", "Addebito di 45,00 € sul tuo conto") to money(way = null, 4500, merchant = null),
        // With any of them, it is one.
        bank("Bank", "Addebito di 9,99 € per NETFLIX sul tuo conto") to money(Spent, 999, "NETFLIX"),
        bank("Bank", "Pagamento di 12,50 € con carta *1234") to money(Spent, 1250, merchant = null, card = "1234"),
        bank("Bank", "Acquisto di 12,50 € con Visa") to money(Spent, 1250, merchant = null),
        bank("Bank", "Pagamento di 12,50 € effettuato") to money(Spent, 1250, merchant = null),
        bank("Bank", "Payment of €12.50 was successful") to money(Spent, 1250, merchant = null),
    )
}

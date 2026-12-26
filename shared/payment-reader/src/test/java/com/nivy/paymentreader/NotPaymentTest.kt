package com.nivy.paymentreader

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

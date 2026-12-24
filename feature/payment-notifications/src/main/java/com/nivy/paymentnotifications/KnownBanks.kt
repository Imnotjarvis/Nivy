package com.nivy.paymentnotifications

/**
 * The package names of wallets, and of the banks and cards common in Italy, that post a notification for a
 * payment: those on the phone are offered first. "Another app" is for any that's missing.
 */
internal val KnownBanks: Set<String> = setOf(
    // Wallets
    "com.google.android.apps.walletnfcrel", // Google Wallet
    "com.samsung.android.spay", // Samsung Wallet
    "com.paypal.android.p2pmobile", // PayPal
    "com.satispay.customer", // Satispay
    "com.imaginecurve.curve.prd", // Curve

    // Cards
    "it.icbpi.mobile", // Nexi Pay
    "com.americanexpress.android.acctsvcs.it", // American Express
    "it.gruppobper.smartbpercard", // BPER's cards

    // Banks
    "com.latuabancaperandroid", // Intesa Sanpaolo
    "com.intesasanpaolo.isybank.mobile", // isybank
    "com.unicredit", // UniCredit
    "eu.unicredit.internet.buddybank", // buddy UniCredit
    "com.posteitaliane.spim", // Poste Italiane
    "posteitaliane.posteapp.apppostepay", // Postepay
    "posteitaliane.posteapp.appbpol", // BancoPosta
    "com.lynxspa.bancopopolare", // Banco BPM
    "com.opentecheng.android.webank", // Webank
    "it.gruppobper.ams.android.bper", // BPER
    "it.bnl.apps.banking", // BNL
    "it.bnl.apps.enterprise.hellobank", // Hello bank!
    "it.caitalia.apphub", // Crédit Agricole Italia
    "it.ing.banking", // ING
    "it.ingdirect.app", // ING, its app before
    "com.fineco.it", // Fineco
    "com.mediolanum.android.fullbanca", // Mediolanum
    "com.sella.BancaSella", // Sella
    "com.CredemMobile", // Credem
    "it.widiba.bol", // Widiba
    "it.hype.app", // Hype
    "com.bbva.italy", // BBVA
    "com.revolut.revolut", // Revolut
    "de.number26.android", // N26
    "com.transferwise.android", // Wise
    "de.traderepublic.app", // Trade Republic
)

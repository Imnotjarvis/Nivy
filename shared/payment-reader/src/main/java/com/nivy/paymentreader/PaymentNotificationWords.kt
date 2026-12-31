package com.nivy.paymentreader

// The words and shapes PaymentNotificationReader reads by, grouped by what they decide. In a list,
// Italian comes first, then English.

// Whole words, in any case.
internal fun signs(vararg words: String) =
    Regex("""(?<!\w)(?:${words.joinToString("|")})(?!\w)""", RegexOption.IGNORE_CASE)

// ---- The text

// No-break, narrow no-break, thin and figure spaces.
private const val NoBreak = "\u00A0\u202F\u2009\u2007"
internal val SpaceLike = Regex("[$NoBreak]")
internal val ThousandsSpace = Regex("""(?<=\d)[$NoBreak](?=\d{3}(?!\d))""")
internal val Spaces = Regex("[ \t]+")
internal val SpacesAndLines = Regex("""[\s\p{Z}]+""")

// A line's end, or a full stop, but not an abbreviation's: "DR. MAX", "n. 1234".
internal val SentenceEnd = Regex(
    """\n|[!?;](?=\s|$)|(?<!(?<![\p{L}\d])(?:\p{L}|dr|st|mr|mrs|sig|dott|prof|fam|loc|nr|num|art|rif|ca))\.(?=\s|$)""",
    RegexOption.IGNORE_CASE,
)

// ---- The amount

// Up to nine digits: a longer number is something else, as an IBAN's. So is a whole one after a card's
// dots or in a date or a time: "*1234*12,50 EUR", "24/12/2026-12,50 EUR".
private const val NotWhole = """(?!(?<=[•*]|\d[/:-])\d+(?!\d|[.,]\d))"""
private const val Number = """(?<![\d.,'’])$NotWhole\d{1,9}(?:[.,'’]\d{3})*(?:[.,]\d{1,2})?(?!\d)"""

// The signs that say which country's money it is. A "$" or a "¥" alone can be of several.
internal val CountrySigns = mapOf(
    "US$" to "USD", "CA$" to "CAD", "C$" to "CAD", "AU$" to "AUD", "A$" to "AUD", "NZ$" to "NZD", "S$" to "SGD",
    "HK$" to "HKD", "NT$" to "TWD", "MX$" to "MXN", "R$" to "BRL", "CN¥" to "CNY", "JP¥" to "JPY",
    "AR$" to "ARS", "COL$" to "COP", "RD$" to "DOP", "EC$" to "XCD", "TT$" to "TTD", "J$" to "JMD", "BB$" to "BBD",
    "BZ$" to "BZD", "GY$" to "GYD", "FJ$" to "FJD", "N$" to "NAD",
)
private val Symbol = """(?<!\p{L})(?:${CountrySigns.keys.joinToString("|", transform = Regex::escape)})|€|\$|£|¥"""
private val Codes = listOf(
    "USD", "GBP", "CHF", "JPY", "CNY", "SEK", "NOK", "DKK", "PLN", "CZK", "HUF", "RON",
    "BGN", "TRY", "AUD", "CAD", "NZD", "MXN", "BRL", "ARS", "COP", "CLP", "PEN", "INR", "AED",
    "SAR", "ZAR", "THB", "SGD", "HKD", "TWD", "KRW", "ILS", "EGP", "MAD", "RUB", "UAH", "ISK",
    "(?i:eur(?:os?)?)",
).joinToString("|")
private val Currency = """(?:$Symbol|(?:$Codes)(?![A-Za-z]))"""

// A card's or a shop's number, before a currency that belongs to the amount after it: "MARKET 284
// EUR 5.99", "carta 1234 € 12,50". In "12 € 24.12.26" that's a date.
private val NumberOfElse =
    """(?<!\d)\d+ ?$Currency ?(?!\d{1,2}\.\d{1,2}\.\d)\d[\d.,'’]*[.,]\d{2}(?![.:/]?\d| ?$Currency)"""

// AmountPattern's groups: a currency, as a symbol or a code, then the number; or the number,
// then its currency as a symbol or a code. Codes are in capitals, as apps write them, but euro's.
// Both are on one line: a title like "MARKET 1234" isn't the number of the "$3.89" under it. Nor is
// a card's of what's after it: "card 1234 HK$50".
internal const val SymbolBefore = 1
internal const val CodeBefore = 2
internal const val NumberAfterCurrency = 3
internal const val NumberBeforeCurrency = 4
internal const val SymbolAfter = 5
internal const val CodeAfter = 6
internal val AmountPattern = Regex(
    """(?:($Symbol)|\b($Codes)(?![A-Za-z])(?: ?\$)?):? ?($Number)|""" +
        """(?!$NumberOfElse)($Number) ?(?:($Symbol)(?!(?<=\p{L}[\$¥])\d)|($Codes)\b)""",
)

// The code after an amount, which says what its sign doesn't: "$20.00 CAD", with a "$" of its own on the next
// amount too, "$20.00 CAD $0.50". In "$64.10 HKD 500.00" it's the next one's.
internal val CodeAfterSign = Regex(""" ?($Codes)\b(?! ?\d)""")
internal val Decimals = Regex("""[.,](\d{1,2})$""")

// New Balance is a shop, by its capitals: "new balance" isn't.
private const val BalanceWord = "(?:(?-i:balance)|(?<!new )balance)"

// What's left on the account, unless it's what was paid with: "con il saldo PayPal".
internal val Balance = Regex(
    """(?<!con (?:il )?(?:tuo )?)saldo|disponibil|disposizione|$BalanceWord|available|plafond|residu""",
    RegexOption.IGNORE_CASE,
)
internal val BalanceAfter = Regex(
    """\s*(?:di saldo|disponibil|a disposizione|available|left\b)""",
    RegexOption.IGNORE_CASE,
)

private const val LimitWords = "limite|massimale|soglia|limit"

// What goes with a payment without being it. "New Balance: €450" can be a bank's heading.
internal val Aside = signs(
    LimitWords, "sconto", "scontat[oi]", CashbackWord, "commission[ei]", "risparmi\\w*",
    "discount", "fee", "fees", "saved", "(?<!(?:presso|da|a|at|to) )new balance",
)
internal val AsideAfter = Regex(
    """ ?(?:(?:di|in|of) )?(?:sconto|$CashbackWord|commissioni|discount|off|fees?)\b""",
    RegexOption.IGNORE_CASE,
)

// What leads to a limit's own amount, unless a shop is named after it: "Hai modificato il limite di
// pagamento a 500 €". What follows a colon is something else: "Limite quasi raggiunto: pagamento di 12,50 €".
internal val ToLimit = Regex("""\b(?:$LimitWords)\b[^:]*:?\s*$""", RegexOption.IGNORE_CASE)

// Between an amount and the same one in another currency. A comma alone can part two amounts.
private const val SameAs = """(?:pari a|equivalent[ei] a|controvalore(?: di)?)\b"""
internal val Equals = Regex(
    """\s*(?:[(/=≈~]\s*(?:$SameAs)?|,?\s*$SameAs)\s*(?:ca\.?|circa|about)?\s*""",
    RegexOption.IGNORE_CASE,
)

// ---- The card

// What the card's last digits are after. "Ends" alone can be a shop's, "ODDS & ENDS 1234", or a day's.
private const val CardEnds =
    """(?:(?:termina(?:nte)?|ending)(?: (?:con|in|per|with))?|(?:terminata|finisce|ends) (?:con|in|per|with))"""

internal val CardPatterns = listOf(
    Regex(
        """\b(?:carta|card)\s+(?:di\s+(?:credito|debito)\s+)?(?:n[.°r]*\s*)?[•*xX]*\s?(\d{4})\b""",
        RegexOption.IGNORE_CASE,
    ),
    Regex("""(?:[•*]{1,4}|[Xx]{2,4})\s?(\d{4})\b"""),
    Regex("""\b(?:visa|mastercard|maestro|amex|bancomat)\s+(\d{4})\b""", RegexOption.IGNORE_CASE),
    Regex("""\b$CardEnds\s+(\d{4})\b""", RegexOption.IGNORE_CASE),
)

/** What it was paid with, right after the amount, as Google Wallet says without digits: "7,59 € con Visa". */
internal val PaidWith = Regex("""\s(?:con|with|mit|avec)\s+\S""")

internal val CreditWord = Regex("""\bcr[eé]dito?\b""", RegexOption.IGNORE_CASE)
internal val DebitWord = Regex("""\bd[eé]bito?\b""", RegexOption.IGNORE_CASE)

/** The cards that pay with another one, whose own name says nothing of that one. */
internal val PaysWithAnother = Regex("""\b(?:curve|paypal)\b""", RegexOption.IGNORE_CASE)

/** The banks with "credit" in their own name, which says nothing of the card. */
internal val BankOfCredit = Regex(
    """\bcr[eé]dito? (?:agricole|cooperativo|emiliano|valtellinese|mutuel|lyonnais|suisse|union)\b|""" +
        """\b(?:banc[ao]|cassa) di credito\b""",
    RegexOption.IGNORE_CASE,
)

// ---- What isn't a payment

// Who sent money tells that it's here: "Mario Rossi ti ha inviato 20 €".
private const val GaveYou =
    "ti ha (?:inviato|mandato|pagato|trasferito)|ha pagato la tua richiesta|(?:sent|paid) you|paid your request"

// What's sent, or received, to ask for money: "Netflix sent you an invoice for €9.99", "Mario ti ha inviato una
// richiesta di 9,99 €". A "bill payment" is money, and so is a "bill credit".
private const val SomeName = """(?: (?-i:\p{Lu})\S*){1,2}"""
private const val ToPay = "(?:request|(?:e-)?invoice|bill)(?! (?:payment|credit|refund))"
private val SentToAsk =
    "(?:(?:ricevuto|inviato|mandato)(?: a$SomeName)? (?:una|la) (?:(?:nuova|tua|sua) )?" +
        "(?:richiesta|fattura|bolletta)|" +
        "(?:received|got|sent(?: you|$SomeName)?) (?:an?|the|your|his|her|their|its) (?:\\S+ )?(?:money )?$ToPay)" +
        "(?=[^.!?]*(?:${AmountPattern.pattern}))|" +
        "sent you an? (?:${AmountPattern.pattern}) (?:money )?$ToPay"

private const val OnlyIf = "(?:if|when|once|after)"
private const val NotAsked = """(?!(?:[^.!?\n]|\.(?=\d))*\?)"""

// A payment made, said in so many words. "Hai effettuato tu" only asks: "Se hai effettuato tu il pagamento…", and so
// does "Spent €50 at Zara?".
internal val Done = signs(
    "hai (?:pagato|speso|effettuato|prelevato|ricevuto|inviato|rimborsato)(?! tu\\b)",
    "(?<!(?:se|quando|che) )hai fatto (?:un |il |l['’])(?:pagamento|acquisto|bonifico)$NotAsked",
    "(?:operazione|transazione) (?:autorizzata|eseguita)",
    "pagamento (?:autorizzato|effettuato|eseguito|riuscito)",
    "autorizzat[oa] (?:il |la )?(?:pagamento|operazione)",
    "you(?:['’]ve)? (?:paid|spent|sent|received)",
    "(?<!$OnlyIf )you have (?:paid|spent|sent|received)",
    "(?<!(?:$OnlyIf|have) )you(?:['’]ve| have)? made (?:a|the|your) (?:\\S+ ){0,2}" +
        "(?:payment|purchase|transaction)$NotAsked",
    // As a sentence starts: "Paid €4.55 at Lidl".
    "(?<=(?:^|[\n.!?])[^\\p{L}\\p{N}]{0,4})(?:paid|spent|pagat[oi]|spes[oi]):?" +
        "(?= (?:${AmountPattern.pattern}))$NotAsked",
    GaveYou,
)

// A purchase told with a noun, as its sentence starts: "Il tuo pagamento di 12,50 €", "€12.50 purchase",
// "Registrato un acquisto di 12,50 €". Not "Acquisto minimo di 50 €", nor "Con un acquisto di 50 €".
internal val PurchaseFirst = Regex(
    """^[^\p{L}\p{N}€\$£¥]*(?:\p{L}+(?: [•*]*\d{4}| (?-i:\p{Lu})\p{L}*){0,2}: |""" +
        """(?:gentile|ciao|dear|hi|hello) [^,:]+, )?""" +
        """(?:(?:(?:è stat[oa]|abbiamo) )?(?:effettuat|eseguit|registrat|addebitat|autorizzat)[oa] (?:una? )?|""" +
        """we(?:['’]ve| have)? (?:processed|taken|approved|authori[sz]ed) (?:a )?|""" +
        """(?:ti )?confermiamo |we confirm |hai un )?""" +
        """(?:l['’]|(?:il|la|tuo|tua|nuovo|nuova|the|your|new|card|debit|credit|online|contactless|""" +
        """${AmountPattern.pattern}) )*""" +
        """(?:pagamento|acquisto|spesa|addebito|operazione|transazione|utilizzo|""" +
        """payment|purchase|transaction|charge)""" +
        """\b(?!.*\b(?:minim[oa]|almeno|minimum|at least)\b)""",
    RegexOption.IGNORE_CASE,
)

// What a payment that names no shop, nor how it was paid, has to say to be one: "Get 10 € when you make your
// first purchase" and "We'll charge 9,99 €" don't.
internal val Made = signs(
    "(?:pagat|addebitat|effettuat|eseguit|riuscit|completat|autorizzat|accettat)[oa]", "hai speso",
    "paid", "spent", "charged", "debited", "made", "successful", "completed", "accepted",
)

// A code to type, or a payment to confirm, whatever else the text says. "La banca conferma il
// pagamento" tells of one made, and so can "Conferma pagamento", a receipt's title.
internal val StrongCode = signs(
    "da autorizzare", "in fase di autorizzazione", "richiesta di (?:autorizzazione|approvazione|conferma)", "approva",
    "autorizza (?:il|la|questo|questa|l['’]\\w+)",
    "autorizza (?:\\S+ ){0,4}(?:l['’])?(?:pagamento|operazione|acquisto|spesa|transazione)",
    "(?<!banca )(?<!ti )(?<!si )(?:conferma|convalida) (?:il|la|questo|questa|l['’](?:acquisto|operazione))",
    "password monouso", "codice monouso", "one-?time",
)

// Asks for the same, unless something says that the payment was made: "Hai pagato 10 €. Per
// autorizzare i prossimi, usa l'app". A bank can confirm one too, "We confirm your payment", or tell of
// this without asking: "Non ti chiederemo mai di autorizzare operazioni", "If you did not authorise it".
internal val ToConfirm = signs(
    "(?<!(?:tu ad?|mai di) )(?:autorizz|approv|conferm)are(?! (?:\\S+ ){0,4}(?:pagamenti|operazioni|acquisti))",
    "per completare (?:il pagamento|l['’](?:acquisto|operazione))", "stai (?:effettuando|per pagare|pagando \\S*\\d)",
    "(?<!(?:trovi|riceverai)(?: la| una)? )(?:autorizza|conferma) (?:in|nell['’]|dall['’]) ?app",
    "(?:verifica|(?:inserisci|digita|usa) (?:il|la) [^.\n\\d]{0,60}per) " +
        "(?:il pagamento|l['’](?:acquisto|operazione)) di",
    "(?:verify|(?:enter|use) (?:the|your) [^.\n\\d]{0,60}for) (?:the |this |your )?(?:payment|purchase|transaction) of",
    "(?:inserisci|digita|usa|enter|use) \\d{5,8}", "(?:serve|richiesta) la tua (?:conferma|autorizzazione)",
    "conferma di essere", "confirm it['’]s you",
    "(?<!(?:we|we can|(?:is|pleased|happy|writing) to|did not|didn['’]t|never[^.\n]{0,20}) )" +
        "(?:approve|confirm|authori[sz]e)(?: \\S+){0,3} (?:payment|purchase|transaction)",
    "to complete (?:your |the |this )?(?:payment|purchase)", "verify your (?:payment|purchase)",
    "(?<!never[^.\n]{0,20} )to (?:approve|authori[sz]e)(?! (?:\\S+ ){0,3}payments)", "tap to confirm",
    "(?:approve|confirm)(?: it)? in (?:the |your )?app", "to be (?:approved|authori[sz]ed)",
    "(?:needs|requires|awaiting|waiting for) (?:your )?approval", "approval (?:needed|required)",
    "3d ?secure", "3ds", "securecode", "safekey",
)

// "Codice operazione 12345678" is only a payment's number.
private const val OneTimeCode = "codice(?! (?:operazione|transazione|cliente))|code|otp|passcode"
private const val CodeNouns = "$OneTimeCode|pin|password"
private const val ToVerify = "verifica|verify|verification"
private const val CodeWords = "$CodeNouns|$ToVerify"
internal val CodeWord = signs(CodeWords)

private const val Months =
    "gen|feb|mar|apr|mag|giu|lug|ago|set|ott|nov|dic|jan|may|jun|jul|aug|sep|oct|dec"

private const val ItalianMonths =
    "gennaio|febbraio|marzo|aprile|maggio|giugno|luglio|agosto|settembre|ottobre|novembre|dicembre"
private const val EnglishMonths =
    "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|" +
        "oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"

// What a card's digits or a year are after.
private const val CardOrMonth =
    """(?i:carta|card|visa|mastercard|bancomat|$CardEnds|(?:$Months)\p{L}{0,7})"""

// A code: four to eight digits, not a card's, a time, a date or an amount.
private const val CodeStart = """(?<![\d•*xX.,:/])(?<!\b$CardOrMonth )\d{4,8}"""
private const val CodeDigits = """$CodeStart(?![\d.,:/])"""
internal val CodeToken = Regex(CodeDigits)
internal val CodeAfterWord = Regex(
    """\b(?:$CodeWords)\b(?:\s+(?:otp|pin|di (?:verifica|sicurezza|accesso)|è|e'|is)){0,3}:?\s+$CodeDigits""",
    RegexOption.IGNORE_CASE,
)

// What's said of a code to type, or to keep to oneself: "Inseriscilo", "Never share it", "Scade tra 5 minuti". A bank
// can say after any payment that it "non chiederà mai il codice".
internal val CodeToType = Regex(
    """\b(?:(?:questo|this) (?:codice|code)|(?<!\b(?:chied|ask)[^.\n]{0,30} )(?:$OneTimeCode)|""" +
        """(?:inseri|digita|usa|utilizza|condivid|comunic|rivel|dar|forni|tieni)\w*lo|""" +
        """(?:enter|type|use|keep|share|disclose|give|tell) (?:it|this|anyone)|""" +
        """(?:valid[oa]?|scad\w*|expires?)(?: \S+){0,2} (?:\d+ (?:min|sec)\w*|(?:alle|at|until) \d+))\b""",
    RegexOption.IGNORE_CASE,
)

// And before the payment: "OTP", "Autorizza". One "con QR code" asks for nothing.
internal val CodeAskedFor = signs("(?<!qr )(?:$OneTimeCode)(?! qr\\b)", ToVerify, "autorizza")

// One that ends its sentence, said so that it's nothing else: "Il codice per il pagamento di 12,50 € è 123456."
private const val SameClause = """(?:[^.,\n]|[.,](?=\S)){0,120}?"""
internal val CodeInSentence = Regex(
    """\b(?:(?:$CodeNouns)\b(?:$SameClause\s(?:è|e['’]|is)| (?:per|for|to)\b$SameClause:)|""" +
        """(?:otp|pin|password|il tuo codice|codice di (?:verifica|sicurezza)|""" +
        """(?:your|verification|security) code|(?<!\p{L} )(?:codice|code)):?)""" +
        """\s+$CodeStart(?![\d:/]|[.,]\d)""",
    RegexOption.IGNORE_CASE,
)

// A payment's own number, alone after it: "Codice autorizzazione 123456", "Auth code: 123456".
internal val PaymentCode = Regex(
    """(?<=[.,;(\n] ?| [-–·|] )""" +
        """(?:codice (?:di )?(?:autorizzazione|approvazione|riferimento|transazione|operazione)|""" +
        """(?:authori[sz]ation|auth|approval|transaction|reference|ref) code)""" +
        """:? (?:n[.°r]* )?(?-i:[A-Z\d]{4,8})(?=\s*(?:$|[;)\n]|[.,](?!\d)|[-–·|] ))""",
    RegexOption.IGNORE_CASE,
)

/** What tells each reason, anywhere in the text. The first one found counts. */
internal val NotMoneySigns = linkedMapOf(
    NotPayment.Hold to signs(
        "blocco temporaneo", "importo bloccato", "bloccat[oi] temporaneamente", "pre-?autorizzazione",
        "pagamento aggiornato",
        "temporary hold", "on hold", "pre-?authori[sz]ation", "authori[sz]ation hold", "payment updated",
    ),
    NotPayment.Declined to signs(
        "non (?:è |e['’] |può essere )?(?:stat[oa] )?" +
            "(?:riuscit|eseguit|completat|autorizzat|elaborat|effettuat|processat|approvat|accettat|consentit)[oa]",
        "non (?:è |e )?andat[oa] a buon fine", "non hai pagato",
        "(?:impossibile|non è stato possibile|non siamo riusciti ad?) " +
            "(?:completare|eseguire|effettuare|elaborare|addebitare|autorizzare)",
        "(?:rifiutat|negat|respint|annullat|stornat|revocat|bloccat|fallit)[oa]",
        "errore nel pagamento", "(?:è|c['’]è) stato un problema con il (?:tuo )?pagamento",
        "declined", "denied", "refused", "rejected", "failed", "cancell?ed", "reversed", "blocked",
        "unsuccessful", "(?:was|we) stopped",
        "(?:not|cannot|\\w+n['’]t) (?:be |been )?" +
            "(?:successful|completed|authori[sz]ed|approved|processed|accepted|go through|gone through)",
        "(?:could not|couldn['’]t|unable to) be",
        "(?:could not|couldn['’]t|cannot|can['’]t|unable to) (?:process|complete|take|charge)",
        "(?:is|was) a problem with your payment",
    ),
    NotPayment.LowBalance to signs(
        "saldo insufficiente", "fondi insufficienti",
        "(?:disponibilit[àa]|credito) insufficiente", "non hai abbastanza (?:saldo|fondi|credito)",
        "insufficient funds", "(?:not|\\w+n['’]t have) enough (?:funds|money)",
    ),
    NotPayment.NotYet to signs(
        "(?:verr[àa]|sar[àa]|verranno|saranno) (?:addebitat|prelevat)[oaie]", "addebiter(?:emo|[àa])",
        "in scadenza", "scade", "scadr[àa]", "promemoria", "ti ricordiamo", "in sospeso",
        // Not "Ricorda: non ti chiederemo mai i codici", nor "Se non l'hai richiesto tu, blocca la carta".
        "ricorda(?:ti)?(?![^.\n]* mai\\b)", "(?<!non (?:l['’])?hai )(?:chiesto|richiesto)",
        "in attesa(?! di contabilizzazione)", "programmat[oa]", "avviso di pagamento",
        "richiesta di (?:pagamento|denaro)",
        "will be (?:debited|charged)", "payment due", "is due", "due date", "upcoming", "reminder", "pending",
        "scheduled", "payment request", "request(?:s|ed)", SentToAsk,
    ),
    NotPayment.Summary to signs(
        "(?:quest[ao]|scors[ao]|ultim[ao]|quell[ao]) (?:settimana|mese|anno)", "(?:settimana|mese|anno) scors[ao]",
        "ultimi \\d+ (?:giorni|mesi)", "riepilogo (?:settimanale|mensile|di|delle|$ItalianMonths)",
        "estratto conto (?:è|di|mensile|disponibile)", "in totale", "finora", "budget",
        "\\d+ ?% (?:del (?:tuo )?limite|of your (?:\\S+ )?limit)",
        "(?:this|last) (?:week|month|year)", "last \\d+ days", "so far", "in total",
        // Not "You may report it".
        "(?:weekly|monthly|(?!may report)(?:$EnglishMonths)) (?:summary|report|recap)", "statement (?:is|of)",
    ),
    NotPayment.Offer to signs(
        "termini e condizioni", "offerta", "promozione", "promo", "gratis", "(?:spesa|acquisto) minim[ao]",
        "spendi", "acquista", "approfitt\\w*", "risparmia", "vinci", "in palio", "coupon", "codice sconto",
        "terms and conditions", "terms apply", "promotion", "offer", "save up to", "minimum (?:spend|purchase)",
    ),
)

private const val Operation = "(?:pagamento|operazione|transazione|acquisto|addebito|autorizzazione|bonifico)"
private const val Transaction = "(?:payment|purchase|transaction|charge|transfer|authori[sz]ation)"

// A payment that was cancelled or refused, said with a noun, or that expired, in its sentence or its title:
// "Annullamento operazione di 12,50 €". Not what's paid for one, "per annullamento operazione", nor what a purchase
// comes with, "free cancellation of your purchase".
internal val Undone = signs(
    "(?<!(?:per|con|senza|commissione|penale) (?:di |la |il |l['’])?)(?:annullamento|rifiuto|revoca):?\\s+" +
        "(?:(?:di|del|della|un|tuo|tua)\\s+|dell['’]|un['’])*$Operation(?! (?:gratuit|possibil|disponibil|entro))",
    "errore (?:di |durante il (?:tuo )?)?pagamento",
    "$Operation(?:(?:\\s+(?!(?:che|perché|poiché|e|ma|carta) )[^\\s,:]+(?:,\\d+)?){0,12}" +
        "\\s+(?:è|risulta))? scadut[oa]",
    "$Transaction (?:reversal|cancell?ation|error)(?! (?:fee|cover|insurance|policy))",
    "(?<!(?:free|for|for the|for a) )(?:reversal|cancell?ation)(?:(?: of|:)\\s+(?:\\S+\\s+){0,2}|\\s+)$Transaction",
    "error (?:with|in|processing) (?:\\S+ ){0,2}$Transaction",
    "$Transaction(?:\\s+(?!(?:that|which|as|because|since|and|but|card) )[^\\s,:]+(?:,\\d+)?){0,12}\\s+" +
        "(?:has expired|expired(?=\\s*(?:$|[.,;:!(\n]|(?:on|at|after) )))",
)

// What a bank can add after a payment's sentence with the words of a refusal, or of a payment made: what's
// only in case, "Se non è stata autorizzata da te", "Non autorizzata?", and what can be done about it,
// "Può essere annullato entro 24 ore".
private const val Clause = """[^.,:;!?\n–\-]*"""
private const val Denied = """(?=$Clause(?:\bnon|\bnot|n['’]t)\b)$Clause"""
internal val Supposed = Regex(
    """(?<!\w)(?:(?:se|if|in caso di|qualora|per segnalare|to report) $Denied|$Denied\?|""" +
        """(?:può|possono|can|cannot|can['’]t|may) (?:essere|be) """ +
        """(?:annullat|bloccat|stornat|revocat|cancell?ed|blocked)\w*|""" +
        """carta (?:va|verrà|sarà) bloccata|have (?:the|your) card blocked)""",
    RegexOption.IGNORE_CASE,
)

// A card that's blocked isn't a payment that was: without an amount, it's a bank's news.
internal val CardBlocked = Regex(
    """\b(?:carta $Clause(?:è stata|restare|resta) bloccata|card $Clause(?:is|was|has been) blocked)\b""",
    RegexOption.IGNORE_CASE,
)

// "Due" is two in Italian: "per due", "il due gennaio 2027", "RISTORANTE DUE BY NIGHT".
private const val DueDate =
    """(?<!\b(?:il|per) )(?-i:due) (?:on|by|today|tomorrow|in \d+|""" +
        """(?:the )?\d{1,2}(?:st|nd|rd|th|[/.-]\d+| (?:$Months)\w*)|(?:$Months)\w* \d{1,2}(?!\d|[:.]\d))"""

// A payment still to be made, by what's said of it: "verrà effettuato", "will be taken", "due 15 January".
private const val ToCome =
    """(?:(?:(?:verr|sar)(?:à|a['’]?)|verranno|saranno) (?:\w+mente )?""" +
        """(?:addebitat|prelevat|effettuat|eseguit|pagat|saldat|incassat|processat|elaborat)[oaie]|""" +
        """avverr(?:à|a['’]?)|""" +
        """(?:(?:will|\w+['’]ll) (?:\w+ly )?|(?:about|due|going) to )be (?:\w+ly )?""" +
        """(?:charged|debited|taken|made|paid|collected|processed|deducted|withdrawn)|in programma|$DueDate)"""

// These tell a reason only in the amount's own sentence, the shop's name aside, and when nothing says
// that the payment was made: after one, a bank can add "Scopri i vantaggi".
internal val OfferOfAmount = signs(
    "scopri", "invita", "guadagna", "ricevi", "a (?:solo|partire da)", "fino a",
    "discover", "invite", "earn", "for (?:only|just)", "up to",
)

/** And these only up to [AnotherMatter]. */
internal val AmountSigns = linkedMapOf(
    NotPayment.LowBalance to signs("saldo (?:inferiore|basso)", "low balance", "balance is low"),
    NotPayment.Offer to signs(
        "in regalo", "rateizza(?:re|bile)?", "dilaziona",
        "(?<!con |da )(?:paga|pagare|(?:sud)?divid(?:i|ere)|trasforma)\\b.* (?:in|a) (?:\\d+ )?rate",
        "win", "(?<!with |your )pay in \\d+", "split (?:your|this|the)", "be split into",
        "eligible for",
    ),
)

// A payment after this one, or a title over what's to be paid.
private const val Next = """(?:prossim[oa] (?:addebito|pagamento|rinnovo)|next(?: \S+)? (?:payment|charge|bill))"""
internal val NextPayment = signs(Next)

private const val Purchases =
    "acquist[oi]|operazion[ei]|spese|pagamenti|movimenti|purchases?|transactions?|payments"

/** That it's still to be made, up to [AnotherMatter] too, unless [WasMade] says that it was. */
internal val Later = signs(
    "domani", "(?<!come )previst[oa]", "st(?:iamo|a|anno) per",
    "da (?:effettuare|saldare)", "con scadenza", "pianificat[oa]", "tra \\d+ giorni", "ti chiede",
    "(?:effettue|esegui|incasse|preleve)r(?:emo|[àa])",
    "tomorrow", "coming up",
    "(?:will|\\w+['’]ll) (?:charge|(?:collect|make|take) (?:a|the|this|your)\\s+(?:\\S+\\s+)?payment)", Next, ToCome,
)

// That it was made, beside the words of one to come: "due today was made", "was approved and will be taken". Not
// "to be paid" or "not yet paid", nor what a card's bill is for: "for purchases made in December".
internal val WasMade = signs(
    "(?<!(?:\\b(?:be|to|not|yet|already|non|ancora|già|va|essere|$Purchases)|(?:\\bnot|n['’]t) been) )" +
        "(?:(?:addebitat|prelevat|effettuat|eseguit|pagat|saldat|incassat|completat|riuscit)[oaie]|" +
        "charged|debited|taken|made|paid|collected|completed?|successful)",
    "andat[oa] a buon fine",
    "(?<!non )è stat[oa] (?:autorizzat|approvat)[oa]",
    "received your payment",
    "(?:was|(?<!not |n['’]t )been) (?:approved|authori[sz]ed|processed|received|sent)",
    "(?:autorizzat[oa]|approvat[oa]|approved|authori[sz]ed)(?:,| e| and)",
)

// Where the sentence of a payment goes on to something else: "a Netflix, prossimo rinnovo il 15/01",
// "presso UNIEURO - Rateizza". ", previsto il 15/01", ", verrà effettuato il 15/01" and ", was made" are still
// about it, but ", verrà effettuato l'addebito" isn't.
internal val AnotherMatter = Regex(
    """(?:[,:(]| [-–·|] )(?! ?(?:previst[oa]|domani|tomorrow|è stat[oa]|was|has been|""" +
        """(?i:(?:che |which )?$ToCome(?! l['’]addebito)))\b)""",
)

// What was spent over a month or a day. A payment says its day, "il 24 novembre", or its time, "alle 14:25 di oggi".
internal val WholeMonth = signs(
    "(?:a|ad|da|in|nel) (?:$ItalianMonths)",
    "nel mese di",
    "(?:in|during|since) (?:$EnglishMonths)",
)
internal val WholeDay = signs("oggi", "ieri", "today", "yesterday")
internal val TimeOfDay = signs("(?:alle|ore) \\d+", "\\d+:\\d\\d", "\\d+ ?[ap]m")
internal val SpentWord = signs("spes[oi]", "spent")

// What sets it against another month or day; and, right after the amount, against anything: "200 € in più",
// "€80 of €100".
internal val Compared = signs("rispetto a\\w*", "compared (?:to|with)", "(?:more|less) than (?:in|usual|yesterday)")
internal val SetAgainst = Regex(
    """\s*(?:in (?:più|meno)(?!\w)|(?:more|less) (?=.*\bthan\b)|""" +
        """(?:su|di|dei|(?:out )?of) (?:your )?(?=${AmountPattern.pattern}))""",
    RegexOption.IGNORE_CASE,
)

// ---- Which way the money went

// Checked in this order: money in, money sent, cash, then a payment. "Ricevuta" is a receipt too,
// so it only counts as money in where it can't be one.
internal val WaySigns = linkedMapOf(
    MoneyWay.Received to signs(
        "ricevut[oi]", "somma ricevuta", "in entrata", "in arrivo", "accredit\\w*", "(?<!hai )rimbors\\w*",
        "storno", CashbackWord, "versament\\w*", "stipendio", "a tuo favore", GaveYou, "received",
        "(?<!you )refund\\w*", "credited", "incoming", "salary",
    ),
    MoneyWay.Sent to signs(
        "hai rimborsato", "inviat[oaie](?! un pagamento)", "bonific\\w*", "giroconto", "trasferi(?:t[oa]|ment[oi])",
        "you refunded", "sent(?! a payment)", "transfer(?:red|s)?", "outgoing",
    ),
    MoneyWay.Cash to signs("preliev\\w*", "prelevat\\w*", "withdrawal", "withdrew"),
    MoneyWay.Spent to signs(
        "pagat\\w*", "spes[oai]", "pagament\\w*", "acquisto", "acquisti", "acquistat[oa]", "addebit\\w*",
        "operazion\\w*", "autorizzat\\w*", "transazion\\w*", "utilizzo", "utilizzat[oa]",
        "paid", "spent", "payment", "purchased?", "purchases", "charged?", "debited", "transaction",
    ),
)

// After the amount of a payment, that it came back, or in: "Il tuo pagamento di 12,50 € a ZARA è stato
// rimborsato", "Payment of €20.00 from Mario received". One "ricevuto da CONAD" didn't, nor did one
// that "può essere rimborsato".
internal val CameIn = signs(
    "(?<!essere )(?:rimborsat|riaccreditat|restituit)[oa]",
    "(?<!be )(?:refunded|returned|credited back)",
    "(?:^|(?:da|from) [^,]+) (?:ricevuto(?!(?: \\w+mente)? da)|received(?!(?: \\w+ly)? by))",
)

// ---- The shop or the person

// What only comes before a shop's name.
internal const val ShopWords = "presso|c/o|at|@|(?:a|in) favore di|da parte di"
internal val ShopLeadIn = leadIns(ShopWords, "per:")

// The other words before a shop, or a person, by which way the money went.
internal val LeadIns: Map<MoneyWay, Regex> = mapOf(
    MoneyWay.Spent to leadIns("da", "(?<!rispetto )a", "su", "per(?= (?-i:\\p{Lu}))", "(?<!compared )to", "by"),
    MoneyWay.Received to leadIns("da", "from", "by"),
    MoneyWay.Sent to leadIns("a", "to"),
    MoneyWay.Cash to leadIns("da"),
)

// The words that take a name before them, unless what follows is how it was paid: "su conto 1234",
// "a mezzo carta", "da app".
private fun leadIns(vararg words: String) = Regex(
    """(?<!\w)(?:${words.joinToString("|")})\s+(?=\S)(?!$NotNames)""",
    RegexOption.IGNORE_CASE,
)

private const val NotNames =
    """(?:(?:il|la|un|una|tuo|tua|your|the|my|bank)\s+)*(?:conto|c/c|carta(?! e )|card|account|app|mezzo|""" +
        """favore|parte|rate|distanza|te|buon fine|debito|credito|remoto|partire|oggi|domicilio|""" +
        """smartphone|telefono|dispositivo|phone|device|you|me|spesa|acquisto|operazione|ordine|importo|""" +
        """totale|(?-i:$ItalianMonths)|\d)\b"""

// A dash or a dot, or a comma and a capital, right after the amount; or a name in capitals.
internal val AfterAmount = Regex("""\s*(?:[-–·•|]\s+|,\s+(?=\p{Lu}))""")
internal val CapitalsAfterAmount = Regex("""\s+(?=\p{Lu}{2})(?!(?:$Codes)\b)""")

// A name and a dash or a colon, right before the amount.
internal val BeforeAmount = Regex("""(.+?)\s*[-–:|]\s*""")

// Who gave the money, before the verb if at all: "Mario Rossi ti ha inviato 20 €".
internal val Giver = Regex("""(?:^|[.\n]\s*)([^.\n]*?)\s*\b(?:$GaveYou)\b""", RegexOption.IGNORE_CASE)

// Who was paid, before the amount: "Pagamento a Spotify di 9,99 €".
internal val PaidTo = Regex(
    """\b(?:pagamento|acquisto|addebito|payment|purchase)\s+(?:a|da|su|to|by|from)\s+(?=\S)(?!$NotNames)""",
    RegexOption.IGNORE_CASE,
)

private const val Means =
    """(?:(?:la|il|un|tua|tuo|your|the|a)\s+)*(?:[•*]|carta|card|conto|c/c|account|google|apple|samsung|visa|""" +
        """mastercard|maestro|amex|bancomat|pagobancomat|debit|credit|addebito|app|pos|wallet)"""

/** What it was paid with, anywhere: "You spent €12.50 today using Apple Pay". */
internal val PaidBy = Regex("""\s(?:con|with|using|tramite)\s+$Means""", RegexOption.IGNORE_CASE)

// An account's number: its country, two digits, maybe the bank in letters, then digits.
private const val Iban = """\b(?-i:[A-Z]{2}\d{2} ?(?:[A-Z]{1,4} ?)?\d[\d ]{6,})"""

// Where a name ends: a sentence, a date, a time, how it was paid, what became of it, an account's
// number or a message. Words like "il" and "con" are in names too, "Bar il Gatto": what follows
// them tells.
internal val MerchantStop = Regex(
    listOf(
        """[,;:!?](?:\s|$)""",
        SentenceEnd.pattern,
        """\s[-–·|]\s""",
        """\s\(""",
        """\s(?:il|in data|del|on|le|the)\s+(?:giorno\s+)?(?:\d|(?:$Months)\w*\b)""",
        """\s(?:alle|ore|at|dalle)\s+(?:ore\s+)?\d""",
        """\s\d{1,2}[/.-]\d{1,2}(?:[/.-]\d{2,4})?(?!\w)""",
        """\s(?:con|with|using|tramite|mediante|via|per mezzo|a mezzo|su|sulla|sul|dal|dalla|from)\s+$Means""",
        """\s(?:per|for)\s+(?-i:[a-z€])""",
        """\s(?:è|e'|e’|is|was|has been)\s""",
        """\s(?-i:ricevut[oa]|rimborsat[oa]|previst[oa]|eseguit[oa]|autorizzat[oa]|andat[oa] a buon fine)\b""",
        """\s(?-i:da effettuare|da saldare|con scadenza|oggi|domani)\b""",
        """\s(?-i:received|refunded|approved|can be|today|tomorrow)\b""",
        """\s$ToCome(?!\w)""",
        """\s(?-i:(?:(?:e|and) )?(?:hai|guadagnato|riceverai|(?:ti )?ha|has|earned|gave|""" +
            """you(?:['’](?:ve|ll))? (?:earn|receive|g[eo]t)\w*))\s""",
        """\s(?:will be|verrà|sarà|verranno|saranno|sta(?:nno)? per)\s""",
        """\s(?:saldo|$BalanceWord|disponibil\w*|importo|causale)\b""",
        """\s(?:con|with)\s+(?:(?:il|la|un|una|the|a)\s+)?""" +
            """(?:messaggio|motivo|nota|descrizione|causale|message|note|$CashbackWord)\b""",
        """\bIBAN\b""",
        Iban,
        """\s(?-i:(?:nell|sull)['’]\p{Ll})""",
        """\s(?:quest[ao]|nell[ao]|this|last)\s""",
        // Right before the amount: "Acquisto presso CONAD di 12,50 €".
        """\s(?:di|per|of|for|con|with)\s*$""",
    ).joinToString("|"),
    RegexOption.IGNORE_CASE,
)

// What a person writes with the money: "per Visita", or a quote. A shop's name can have either.
internal val NoteStart = Regex("""\s(?:(?:per|for)\s|["“«])""", RegexOption.IGNORE_CASE)

internal val Heading = signs(
    "notifica", "avviso", "movimento", "carta", "conto", "importo", "totale", "saldo", "riepilogo",
    "settimana(?:le)?", "mese", "mensile",
    "notification", "alert", "card", "account", "amount", "total", BalanceWord, "summary", "recap", "report",
    "week(?:ly)?", "month(?:ly)?",
)

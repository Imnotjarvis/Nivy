package com.nivy.paymentreader

// The words and shapes PaymentNotificationReader reads by, in Italian and English.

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
    """\n|[!?;](?=\s|$)|(?<!\b(?:\p{L}|dr|st|mr|mrs|sig|dott|prof|fam|loc|nr|num|art|rif|ca))\.(?=\s|$)""",
    RegexOption.IGNORE_CASE,
)

// ---- The amount

// Up to nine digits: a longer number is something else, as an IBAN's.
private const val Number = """(?<![\d.,'’])\d{1,9}(?:[.,'’]\d{3})*(?:[.,]\d{1,2})?(?!\d)"""
private const val Symbol = """€|US\$|\$|£|¥"""
private val Codes = listOf(
    "EUR", "USD", "GBP", "CHF", "JPY", "CNY", "SEK", "NOK", "DKK", "PLN", "CZK", "HUF", "RON",
    "BGN", "TRY", "AUD", "CAD", "NZD", "MXN", "BRL", "ARS", "COP", "CLP", "PEN", "INR", "AED",
    "SAR", "ZAR", "THB", "SGD", "HKD", "KRW", "ILS", "EGP", "MAD", "RUB", "UAH", "ISK",
    "(?i:euros?)", "(?i:eur)",
).joinToString("|")

// AmountPattern's groups: a currency, as a symbol or a code, then the number; or the number,
// then its currency as a symbol or a code. Codes are in capitals, as apps write them, but euro's.
// Both are on one line: a title like "MARKET 1234" isn't the number of the "$3.89" under it, nor
// is the shop's in Samsung Wallet's "MARKET 284 EUR 5.99".
internal const val SymbolBefore = 1
internal const val CodeBefore = 2
internal const val NumberAfterCurrency = 3
internal const val NumberBeforeCurrency = 4
internal const val SymbolAfter = 5
internal const val CodeAfter = 6
internal val AmountPattern = Regex(
    """(?:($Symbol)|\b($Codes)(?![A-Za-z])):? ?($Number)|""" +
        """($Number) ?(?:($Symbol)|($Codes)\b(?! ?\d+[.,]\d{2}(?:\n|$)))""",
)
internal val Decimals = Regex("""[.,](\d{1,2})$""")

internal val Balance = Regex(
    """saldo|disponibil|disposizione|balance|available|plafond|residu""",
    RegexOption.IGNORE_CASE,
)
internal val BalanceAfter = Regex(
    """\s*(?:di saldo|disponibil|a disposizione|available|left\b)""",
    RegexOption.IGNORE_CASE,
)

// What goes with a payment without being it.
internal val Aside = signs(
    "sconto", "scontat[oi]", "cashback", "commission[ei]", "risparmi\\w*", "limite", "massimale", "soglia",
    "discount", "fee", "fees", "saved", "limit",
)
internal val AsideAfter = Regex(
    """\s*(?:di|in|of)?\s*(?:sconto|cashback|commissioni|discount|off|fees?)\b""",
    RegexOption.IGNORE_CASE,
)

// Between an amount and the same one in another currency.
internal val Equals = Regex(
    """\s*(?:\(|=|≈|~|\bpari a\b|\bequivalent[ei] a\b|\bcontrovalore(?: di)?\b)\s*(?:ca\.?|circa|about)?\s*""",
    RegexOption.IGNORE_CASE,
)

// ---- The card

internal val CardPatterns = listOf(
    Regex(
        """\b(?:carta|card)\s+(?:di\s+(?:credito|debito)\s+)?(?:n[.°r]*\s*)?[•*xX]*\s?(\d{4})\b""",
        RegexOption.IGNORE_CASE,
    ),
    Regex("""(?:[•*]{1,4}|[Xx]{2,4})\s?(\d{4})\b"""),
    Regex("""\b(?:visa|mastercard|maestro|amex|bancomat)\s+(\d{4})\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:termina(?:nte)?|ending)(?:\s+(?:con|in|with))?\s+(\d{4})\b""", RegexOption.IGNORE_CASE),
)

/** Google Wallet's payment, right after its amount, when it shows no digits: "7,59 € con Visa". */
internal val PaidWith = Regex("""\s(?:con|with|mit|avec)\s+\S""")

// ---- What isn't a payment

// "La banca conferma il pagamento" tells of one: only "Conferma il pagamento" asks for it.
internal val StrongCode = signs(
    "da autorizzare", "autorizza (?:il|la|l'|questo|questa)", "approva",
    "(?<!banca )(?<!ti )(?<!si )conferma (?:il|la|l'|questo|questa)",
    "3d ?secure", "3ds", "securecode", "safekey", "one-?time", "password monouso", "codice monouso",
)
private const val CodeWords = "codice|code|otp|pin|password|passcode|verifica|verify|verification"
internal val CodeWord = signs(CodeWords)

// A code: four to eight digits, not a card's, a time, a date or an amount.
private const val CodeDigits = """(?<![\d•*xX.,:/])\d{4,8}(?![\d.,:/])"""
internal val CodeToken = Regex(CodeDigits)
internal val CodeAfterWord = Regex(
    """\b(?:$CodeWords)\b(?:\s+(?:otp|pin|di (?:verifica|sicurezza|accesso)|è|e'|is))*:?\s+$CodeDigits""",
    RegexOption.IGNORE_CASE,
)

// A payment made, said in so many words.
internal val Done = signs(
    "hai (?:pagato|speso|effettuato|prelevato|ricevuto|inviato|rimborsato)",
    "ti ha (?:inviato|mandato|pagato|trasferito)",
    "(?:sent|paid) you",
    "you(?:'ve)? (?:paid|spent|sent|received)",
    "(?:operazione|transazione) (?:autorizzata|eseguita)",
    "pagamento (?:autorizzato|effettuato|eseguito|riuscito)",
    "autorizzat[oa] (?:il |la )?(?:pagamento|operazione)",
)

/** The reasons whose words a shop's name can have: "Promo Sport", "Budget Rent". */
internal val InShopNames = setOf(NotPayment.Summary, NotPayment.Offer, NotPayment.Access)

/** The reasons whose words a payment made can have: "You paid 5 € with a coupon". */
internal val InPayments = setOf(NotPayment.Offer, NotPayment.Access)

internal val NotMoneySigns = linkedMapOf(
    NotPayment.Hold to signs(
        "blocco temporaneo", "importo bloccato", "bloccat[oi] temporaneamente", "pre-?autorizzazione",
        "pagamento aggiornato", "temporary hold", "on hold", "pre-?authori[sz]ation", "payment updated",
        "authori[sz]ation hold",
    ),
    NotPayment.Declined to signs(
        "rifiutat[oa]", "non riuscit[oa]", "non (?:è |e )?andat[oa] a buon fine", "negat[oa]", "respint[oa]",
        "non hai pagato", "annullat[oa]", "stornat[oa]", "revocat[oa]", "non autorizzat[oa]", "declined", "failed",
        "cancell?ed", "reversed", "rejected", "unsuccessful",
    ),
    NotPayment.LowBalance to signs(
        "saldo (?:inferiore|basso|insufficiente)", "fondi insufficienti", "disponibilit[àa] insufficiente",
        "low balance", "insufficient funds", "balance is low",
    ),
    NotPayment.NotYet to signs(
        "verr[àa] (?:addebitat|prelevat)[oa]", "sar[àa] (?:addebitat|prelevat)[oa]", "verranno addebitat[ie]",
        "addebiter(?:emo|[àa])", "in scadenza", "scade", "scadr[àa]", "promemoria", "ricorda", "ti ricordiamo",
        "in sospeso", "in attesa", "programmat[oa]", "avviso di pagamento", "richiesta di (?:pagamento|denaro)",
        "(?:chiesto|richiesto)", "will be (?:debited|charged)", "payment due", "is due", "due date", "upcoming",
        "reminder", "pending", "scheduled", "payment request", "request(?:s|ed)",
    ),
    NotPayment.Summary to signs(
        "(?:quest[ao]|scors[ao]|ultim[ao]|quell[ao]) (?:settimana|mese|anno)", "(?:settimana|mese|anno) scors[ao]",
        "ultimi \\d+ (?:giorni|mesi)", "riepilogo (?:settimanale|mensile|di|delle)",
        "estratto conto (?:è|di|mensile|disponibile)",
        "in totale", "finora", "budget", "(?:this|last) (?:week|month|year)", "last \\d+ days", "so far",
        "in total", "(?:weekly|monthly) (?:summary|report|recap)", "statement (?:is|of)",
    ),
    NotPayment.Offer to signs(
        "termini e condizioni", "si applicano", "offerta", "promozione", "promo", "gratis", "spesa minima",
        "spendi", "acquista", "approfitt\\w*", "risparmia", "vinci", "in palio", "coupon", "codice sconto",
        "terms and conditions", "terms apply", "promotion", "offer", "save up to", "minimum spend",
    ),
    NotPayment.Access to signs(
        "accesso", "login", "log-in", "nuovo dispositivo", "new device", "sign-?in", "signed in",
    ),
)

// An offer's too, but only next to its amount: a bank can end a payment's with "Scopri i vantaggi".
internal val OfferOfAmount = signs(
    "scopri", "invita", "guadagna", "ricevi", "a (?:solo|partire da)", "fino a",
    "discover", "invite", "earn", "for (?:only|just)", "up to",
)

// ---- Which way the money went

// Checked in this order: money in, money sent, cash, then a payment. "Ricevuta" is a receipt too,
// so it only counts as money in where it can't be one.
private const val GaveYou =
    "ti ha (?:inviato|mandato|pagato|trasferito)|ha pagato la tua richiesta|(?:sent|paid) you|paid your request"
internal val WaySigns = linkedMapOf(
    MoneyWay.Received to signs(
        "ricevut[oi]", "somma ricevuta", "in entrata", "in arrivo", "accredit\\w*", "(?<!hai )rimbors\\w*",
        "storno", "cashback", "versament\\w*", "stipendio", "a tuo favore", GaveYou, "received",
        "(?<!you )refund\\w*", "credited", "incoming", "salary",
    ),
    MoneyWay.Sent to signs(
        "hai rimborsato", "you refunded",
        "inviat[oaie](?! un pagamento)", "bonific\\w*", "giroconto", "trasferi(?:t[oa]|ment[oi])",
        "sent(?! a payment)", "transfer(?:red|s)?", "outgoing",
    ),
    MoneyWay.Cash to signs("preliev\\w*", "prelevat\\w*", "withdrawal", "withdrew"),
    MoneyWay.Spent to signs(
        "pagat\\w*", "spes[oai]", "pagament\\w*", "acquisto", "acquisti", "acquistat[oa]", "addebit\\w*",
        "operazion\\w*",
        "autorizzat\\w*", "transazion\\w*", "utilizzo", "utilizzat[oa]", "paid", "spent", "payment", "purchased?",
        "purchases", "charged?", "debited", "transaction",
    ),
)

// ---- The shop or the person

// What only comes before a shop's name.
internal val ShopLeadIn = leadIns("presso", "c/o", "at", "@", "(?:a|in) favore di", "da parte di", "per:")

// The other words before a shop, or a person, by which way the money went.
internal val LeadIns: Map<MoneyWay?, Regex> = mapOf(
    MoneyWay.Spent to leadIns("da", "a", "su", "to", "by"),
    MoneyWay.Received to leadIns("da", "from", "by"),
    MoneyWay.Sent to leadIns("a", "to"),
    MoneyWay.Cash to leadIns("da"),
    null to leadIns("da"),
)

// The words that take a name before them, unless what follows is how it was paid: "su conto 1234",
// "a mezzo carta", "da app".
private fun leadIns(vararg words: String) = Regex(
    """(?<!\w)(?:${words.joinToString("|")})\s+(?=\S)(?!$NotNames)""",
    RegexOption.IGNORE_CASE,
)

private const val NotNames =
    """(?:(?:il|la|un|una|tuo|tua|your|the|my)\s+)*(?:conto|c/c|carta(?! e )|card|account|app|mezzo|""" +
        """favore|parte|rate|distanza|te|buon fine|debito|credito|remoto|partire|oggi|domicilio|""" +
        """smartphone|telefono|dispositivo|phone|device|you|me|spesa|acquisto|ordine|importo|""" +
        """totale|\d)\b"""

// A dash or a dot, or a comma and a capital, right after the amount; or a name in capitals.
internal val AfterAmount = Regex("""\s*(?:[-–·•|]\s+|,\s+(?=\p{Lu}))""")
internal val CapitalsAfterAmount = Regex("""\s+(?=\p{Lu}{2})(?!(?:$Codes)\b)""")

// A name and a dash or a colon, right before the amount.
internal val BeforeAmount = Regex("""(.+?)\s*[-–:|]\s*""")

// Who gave the money, before the verb: "Mario Rossi ti ha inviato 20 €".
internal val Giver = Regex("""(?:^|[.\n]\s*)([^.\n]+?)\s+(?:$GaveYou)\b""", RegexOption.IGNORE_CASE)

// Who was paid, before the amount: "Pagamento a Spotify di 9,99 €".
internal val PaidTo = Regex(
    """\b(?:pagamento|acquisto|addebito|payment|purchase)\s+(?:a|da|su|to|by|from)\s+(?=\S)(?!$NotNames)""",
    RegexOption.IGNORE_CASE,
)

private const val Months =
    "gen|feb|mar|apr|mag|giu|lug|ago|set|ott|nov|dic|jan|may|jun|jul|aug|sep|oct|dec"
private const val Means =
    """(?:(?:la|il|un|tua|tuo|your|the|a)\s+)*(?:[•*]|carta|card|conto|c/c|account|google|apple|samsung|visa|""" +
        """mastercard|maestro|amex|bancomat|pagobancomat|debit|credit|addebito|app|pos|wallet)"""

// Where a name ends: a sentence, a date, a time, how it was paid, or what became of it. Words like
// "il" and "con" are in names too, "Bar il Gatto": what follows them tells.
internal val MerchantStop = Regex(
    listOf(
        """[,;!?](?:\s|$)""",
        SentenceEnd.pattern,
        """\s[-–·|]\s""",
        """\s\(""",
        """\s(?:il|in data|del|on|le|the)\s+(?:giorno\s+)?(?:\d|(?:$Months)\w*\b)""",
        """\s(?:alle|ore|at|dalle)\s+(?:ore\s+)?\d""",
        """\s\d{1,2}[/.-]\d{1,2}(?:[/.-]\d{2,4})?(?!\w)""",
        """\s(?:con|with|using|tramite|mediante|via|per mezzo|a mezzo|su|sulla|sul|dal|dalla|from)\s+$Means""",
        """\s(?:per|for)\s+(?-i:[a-z€])""",
        """\s(?:è|e'|e’|is|was|has been)\s""",
        """\s(?:saldo|balance|disponibil\w*|importo|causale)\b""",
        """\s(?:nell|sull)['’]""",
        """\s(?:quest[ao]|nell[ao]|this|last)\s""",
        // Right before the amount: "Acquisto presso CONAD di 12,50 €".
        """\s(?:di|per|of|for)\s*$""",
    ).joinToString("|"),
    RegexOption.IGNORE_CASE,
)

internal val Heading = signs(
    "notifica", "avviso", "movimento", "alert", "notification", "carta", "card", "conto", "account", "importo",
    "totale", "saldo", "amount", "total", "balance",
)

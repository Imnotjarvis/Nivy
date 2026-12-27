package com.nivy.paymentreader

// The words of cashback, and what tells it from the purchase that brought it.

// Not a card's name: "Carta Cashback", "Cashback Visa".
private const val Cards = "(?:carta|card|visa|mastercard|amex)"
internal const val CashbackWord =
    "(?<!\\b$Cards )cash[ -]?back(?!(?: (?-i:\\p{Lu})\\S*){0,2} $Cards\\b)"
internal val CashbackNamed = signs(CashbackWord)

// A cashback's amount, with the word that it came in.
private const val CameToYou = "(?:(?:ricevut|accreditat|maturat|guadagnat)[oi]|in arrivo|received|credited|earned)"
internal val Cashback = Regex(
    """(?:\b$CameToYou (?:un |an? )?)?""" +
        """(?:\b$CashbackWord(?: $CameToYou)?(?: di| of)?:? (?:${AmountPattern.pattern})|""" +
        """(?:${AmountPattern.pattern}) ?(?:di |in |of )?$CashbackWord\b)(?: $CameToYou\b)?""",
    RegexOption.IGNORE_CASE,
)

// A purchase, [PurchaseMark] for its amount, named only for the cashback it brought. The cashback is first, whatever
// joins the two, "0,12 € di cashback per il tuo acquisto di ¤", unless it's an "and", or the title says what it is,
// "Cashback" over "0,12 € per il tuo acquisto di ¤"; or it's what the purchase was for, or did: "Con il tuo acquisto
// di ¤ hai ricevuto…", "Your ¤ purchase earned you…", but not "riceverai".
internal const val PurchaseMark = "¤"
private const val Bought =
    "(?:acquist[oi]|pagament[oi]|spes[aeoi]|ordin[ei]|operazion[ei]|transazion[ei]|" +
        "(?:purchase|payment|order|transaction)s?|spent)"
private const val For = "(?:per|con|su\\w*|dal\\w*|grazie a\\w*|for|with|on|from|thanks to)"
private const val ForPurchase =
    """$For(?:['’]|\s+)""" +
        """(?:l['’]|(?:il|la|i|gli|le|una?|tuo|tua|the|an?|your)\s+(?:\p{L}+\s+){0,2}?)?""" +
        """(?:$Bought\s+(?:(?![\d€\$£¥])\S+\s+){0,6}?$PurchaseMark|$PurchaseMark\s+(?:\p{L}+\s+)?$Bought\b)"""
internal val BroughtCashback = Regex(
    """(?:${Cashback.pattern}|^.*\b$CashbackWord\b.*\n.*?(?:${AmountPattern.pattern}) (?:\p{L}+ ){0,2}?$For\b)""" +
        """(?:(?! (?:e|and) ).)*$PurchaseMark|""" +
        """(?<![^\n])\W*$ForPurchase(?!.*\b(?:(?:ricever|guadagner|otterr)\w+|will|you['’]ll)\b)|""" +
        """$PurchaseMark[^,:]*\b(?:ti ha (?:fatto guadagnare|dato)|(?:earned|gave|got) you)\b""",
    RegexOption.IGNORE_CASE,
)

// Cashback that was paid with, or a purchase told beside it. "Because you spent ¤", "the ¤ you spent" say what for.
internal val PaidWithCashback = signs(
    "(?:usat|utilizzat|applicat)[oi]",
    "(?<!(?:perché|quando|che) )hai (?:pagato|speso)",
    "used|applied|redeemed",
    "(?<!(?:because|when|since|that) )(?<!$PurchaseMark\\s{0,20})you(?:['’]ve| have)? (?:paid|spent)",
)

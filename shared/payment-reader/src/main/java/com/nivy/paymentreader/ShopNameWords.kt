package com.nivy.paymentreader

// The shops with an amount in their name: how a text names one, and how that amount is kept from passing for what was
// paid there. Where the app doesn't tell a name by its place, only the forms that such names have count: "CONAD 12 EUR"
// and "12 € CONAD" are payments.

// A name that starts with one, "EURO 2000 SRL". What was paid has cents, "EURO 12,50", or the shop after it, "EURO 12
// presso LIDL".
internal val EuroName = Regex("""euro ?\d+\b(?![.,'’]\d| (?:$ShopWords) )""", RegexOption.IGNORE_CASE)

/** An amount in a name, by the words around it: "TUTTO A 1 EURO", "1€ SHOP", "presso EURO 2000 SRL". */
internal val AmountInName = Regex(
    """(?<=(?<!\w)tutto a )|1 ?(?:€|euro) ?shop\b|""" +
        """(?<=(?<!\w)(?:$ShopWords|pagamento a|payment to) )${EuroName.pattern}""",
    RegexOption.IGNORE_CASE,
)

/** One in a name only after what was paid, "24,61 € da EURO 2000 SRL": "Pagamento da EURO 12" is a payment. */
internal val NameAfterPaid =
    Regex("""(?<=(?<!\w)(?:a|da|to|from) )${EuroName.pattern}(?= (?-i:\p{Lu}))""", RegexOption.IGNORE_CASE)

// What an amount in euros is known by, and what stands for that while it's hidden: characters of no alphabet.
private const val InAmount = "0123456789€Ee"
private const val Hidden = '\uE000'

/** An amount that no rule finds, as long, until the name it's in is [shown]. */
internal fun hidden(amount: String): String =
    amount.map { char -> InAmount.indexOf(char).let { if (it < 0) char else Hidden + it } }.joinToString("")

internal fun shown(name: String): String =
    name.map { char -> InAmount.getOrElse(char - Hidden) { char } }.joinToString("")

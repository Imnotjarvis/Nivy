package com.nivy.wallet.ui.component.amount

/**
 * This amount after [keys], one press each, as they look on the pad: "12.50+30". "." is the phone's own
 * separator, "<" backspace, and "±" turns the amount's sign.
 */
internal fun TypedAmount.press(keys: String): TypedAmount = keys.fold(this) { amount, key ->
    amount.press(
        when (key) {
            '.' -> AmountKey.Separator
            '<' -> AmountKey.Backspace
            '±' -> AmountKey.PlusMinus
            in '0'..'9' -> AmountKey.Digit(key.digitToInt())
            else -> AmountKey.Sign.entries.single { it.symbol == key.toString() }
        }
    )
}

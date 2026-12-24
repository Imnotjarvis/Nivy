package com.nivy.wallet.ui.component.amount

/** What a key does to the amount being typed ([TypedAmount.press]). */
sealed interface AmountKey {
    data class Digit(val value: Int) : AmountKey

    /** The decimal separator, as the app writes numbers. */
    data object Separator : AmountKey

    /** The signs of a sum, as their keys show them. */
    enum class Sign(val symbol: String) : AmountKey {
        DividedBy("÷"),
        Times("×"),
        Minus("−"),
        Plus("+"),
    }

    /** Takes the last thing typed away. */
    data object Backspace : AmountKey

    /** Takes everything away. */
    data object Clear : AmountKey

    /** Turns the amount's sign, for one that can be below zero. */
    data object PlusMinus : AmountKey
}

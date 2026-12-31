package com.nivy.paymentreader

/** Why a notification isn't a payment. Only the [told] ones are handed over, to show what wasn't added. */
enum class NotPayment(val told: Boolean) {
    Code(told = false),
    Hold(told = true),
    Declined(told = true),
    LowBalance(told = false),
    NotYet(told = false),
    Summary(told = false),
    Offer(told = false),

    /** The words of a payment, without an amount, or a text the reader failed on. */
    NoAmount(told = true),

    /** Android hid what it says, as it took it for a security code. */
    Hidden(told = true),

    /** Nothing about a payment. */
    Other(told = false),
}

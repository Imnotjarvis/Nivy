package com.nivy.wallet.ui.theme.modal

import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.formatAlways
import com.nivy.wallet.utils.showsAsZero

/**
 * Whether a form or a sheet hides its [amount] of [currency] while the app hides amounts of its [kind]. What's
 * typed in one shows, as it couldn't be checked before it's saved otherwise. The amount it was opened
 * with, [saved], stays hidden until it's changed: nothing was typed yet. An amount of 0 always shows,
 * as a field left empty does. A form that starts anew has no [saved].
 */
fun hiddenInForm(
    amount: Double,
    saved: Double?,
    currency: String,
    kind: AmountKind = AmountKind.Mixed,
): Boolean {
    val inCurrency = NivyCurrency.fromCode(currency)
    return AmountPrivacy.hides(kind) && saved != null && !amount.showsAsZero(inCurrency) &&
        // To the last decimal shown: the keypad, closed as it opened, gives back no more of them.
        (amount - saved).showsAsZero(inCurrency)
}

/** A form's [amount] with its code: hidden while it's the [saved] one, and shown once it's typed ([hiddenInForm]). */
fun formAmountAndCode(
    amount: Double,
    saved: Double?,
    currency: String,
    kind: AmountKind = AmountKind.Mixed,
): String = workedOutAmount(amount, currency, hidden = hiddenInForm(amount, saved, currency, kind))

/**
 * An [amount] with its code as a form writes one worked out from what it holds: [hidden] while that is,
 * which it would tell, and shown with it.
 */
fun workedOutAmount(amount: Double, currency: String, hidden: Boolean): String =
    if (hidden) amountAndCode(amount, currency) else "${amount.formatAlways(currency)} $currency"

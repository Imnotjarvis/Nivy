package com.nivy.wallet.utils

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether the app hides its amounts, writing [HiddenAmount] in their place. The app's root view model
 * sets it from the settings: before the first screen, and as it changes. Every formatter that writes
 * an amount to show reads it ([format], [formatAmount], [amountAndCode], [keptAmount], [shortenAmount],
 * and the stats screens' own), so switching it redraws what's on screen. What's typed, saved or
 * compared goes by [formatAlways] instead. The balance widget reads the setting itself: it's drawn
 * without the app open too, and nothing sets this then.
 */
object AmountPrivacy {
    var hidden: Boolean by mutableStateOf(false)
}

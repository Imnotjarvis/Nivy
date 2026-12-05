package com.nivy.data.preferences

import com.nivy.base.model.Theme

/** The user's settings: what they set in onboarding and on the settings screen. */
data class AppSettings(
    val theme: Theme,
    // ISO code of the currency balances are shown in
    val baseCurrency: String,
    // what's set aside of each month's salary, kept locked: Budgets takes it out before what's free to spend
    val bufferAmount: Double,
    val name: String,
)

package com.nivy.exchangerates.data

import androidx.compose.runtime.Immutable

/** A [rate] as it's kept: set [byHand], until it's changed, or downloaded. */
@Immutable
data class SavedRate(val rate: RateUi, val byHand: Boolean)

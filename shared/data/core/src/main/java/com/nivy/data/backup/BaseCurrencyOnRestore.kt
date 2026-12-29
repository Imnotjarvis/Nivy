package com.nivy.data.backup

import com.nivy.data.model.MissingRate

/**
 * The base currency when a backup is restored. What the wallet has in its own is converted where a change in
 * Settings converts it: in shared:domain, which this module doesn't see.
 */
interface BaseCurrencyOnRestore {
    /**
     * Runs [restore], which saves the [backup] and its settings. When its base currency is another than the
     * wallet's, that's in one database transaction with the wallet's own amounts, converted before it: [restore]
     * is handed what one of the wallet's currency is worth in the backup's, for what the settings hold, and 1
     * when nothing is converted.
     *
     * A rate the phone doesn't have is downloaded before the transaction. Returns it when it's needed and
     * there's none to be had, so that the amounts kept their numbers.
     */
    suspend fun changeTo(backup: NivyCompleteData, restore: suspend (rate: Double) -> Unit): MissingRate?
}

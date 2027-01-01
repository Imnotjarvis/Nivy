package com.nivy.data.backup

import com.nivy.data.model.MissingRate

/**
 * The base currency when a backup is restored. What the wallet has in its own is converted where a change in
 * Settings converts it: in shared:domain, which this module doesn't see.
 */
interface BaseCurrencyOnRestore {
    /**
     * Runs [restore], which saves the [backup] and its settings, in one database transaction: when it fails, the
     * settings are put back with the rows. When the backup's base currency is another than the wallet's, the
     * wallet's own amounts are converted before it, in the same transaction: [restore] is handed what one of the
     * wallet's currency is worth in the backup's, for what the settings hold, and 1 when nothing is converted.
     *
     * A rate the phone doesn't have is downloaded before the transaction. Returns it when it's needed and
     * there's none to be had, so that the amounts kept their numbers.
     */
    suspend fun changeTo(backup: NivyCompleteData, restore: suspend (rate: Double) -> Unit): MissingRate?
}

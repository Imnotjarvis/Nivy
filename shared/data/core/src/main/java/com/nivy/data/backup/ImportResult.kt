package com.nivy.data.backup

import com.nivy.data.model.AccountId
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf

data class ImportResult(
    val rowsFound: Int,
    val transactionsImported: Int,
    val accountsImported: Int,
    val categoriesImported: Int,
    val failedRows: ImmutableList<RowNotImported>,
    /** Why nothing was imported, when the import failed as a whole. */
    val error: String? = null,
    /**
     * Whether a CSV file says the currency of each account made for it: without one, an account is in
     * the base currency. One that was there before is here only when the file says the currency it has.
     */
    val currencyStated: ImmutableMap<AccountId, Boolean> = persistentMapOf(),
    /**
     * Whether the import changed the base currency with no rate to be had for it: the wallet's own amounts in
     * the one before kept their numbers.
     */
    val ratesMissing: Boolean = false,
) {
    /**
     * Whether the import went well: more than half the rows came in. The result page says so, and
     * onboarding takes the wallet as restored only then.
     */
    val succeeded: Boolean get() = transactionsImported > 0 && transactionsImported * 2 > rowsFound
}

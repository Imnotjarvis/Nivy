package com.nivy.base.model

import androidx.annotation.Keep

/**
 * What Hide amounts can hide, each chosen by itself in the settings: [BALANCES], what's held or owed
 * now; [INCOME], what comes in; [SPENDING], what goes out, transfers and budgets with it.
 */
@Keep
enum class AmountGroup {
    BALANCES,
    INCOME,
    SPENDING;

    companion object {
        /** All of them, as Hide amounts hides until some are chosen. */
        val All: Set<AmountGroup> = entries.toSet()

        /** The groups with these [names], as they're kept in the settings and in a backup; null for none of them. */
        fun stored(names: Collection<String>?): Set<AmountGroup>? =
            entries.filter { it.name in names.orEmpty() }.toSet().ifEmpty { null }
    }
}

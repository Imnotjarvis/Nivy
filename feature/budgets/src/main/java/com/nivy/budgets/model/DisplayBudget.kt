package com.nivy.budgets.model

import androidx.compose.runtime.Immutable
import com.nivy.data.model.Budget

/** A budget in a month: what it [spentAmount], in the base currency. */
@Immutable
data class DisplayBudget(
    val budget: Budget,
    val spentAmount: Double,
)

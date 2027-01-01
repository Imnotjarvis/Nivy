package com.nivy.wallet.domain.pure.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * What a period's figures left out, its transactions left out of the statistics, in the base
 * currency: the [spending] by choice, the [bills] and the [income] they would have counted, and the
 * transfers that would have counted as investments, those [invested] into them and those [withdrawn]
 * back out of them. Those transactions still count in the balances; a screen says how much its
 * figures leave out, so that they still add up to them. An answer of Insights keeps it, by these names.
 */
@Serializable
@Immutable
data class LeftOut(
    val spending: Double = 0.0,
    val bills: Double = 0.0,
    val income: Double = 0.0,
    val invested: Double = 0.0,
    val withdrawn: Double = 0.0,
) {
    operator fun plus(other: LeftOut): LeftOut = LeftOut(
        spending = spending + other.spending,
        bills = bills + other.bills,
        income = income + other.income,
        invested = invested + other.invested,
        withdrawn = withdrawn + other.withdrawn,
    )
}

package com.nivy.wallet.domain.pure.data

import androidx.compose.runtime.Immutable
import com.nivy.wallet.utils.AmountKind
import java.math.BigDecimal

/** What came in, [income], and what went out, [expense], with what each is, to hide it by. */
@Immutable
data class IncomeExpensePair(
    val income: BigDecimal,
    val expense: BigDecimal,
    val incomeKind: AmountKind = AmountKind.Income,
    val expenseKind: AmountKind = AmountKind.Spending,
) {
    companion object {
        fun zero(): IncomeExpensePair = IncomeExpensePair(BigDecimal.ZERO, BigDecimal.ZERO)
    }
}

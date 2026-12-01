package com.nivy.wallet.domain.pure.simulator

import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** An expense or an income a simulation adds, and the months it falls in. */
sealed interface WhatIf {
    /** What it spends in [month]; nothing for money in. */
    fun spentIn(month: YearMonth): Double

    /** What it brings in in [month]. */
    fun receivedIn(month: YearMonth): Double

    /** [amount] once, in [month]; money in when [income]. */
    data class Once(val amount: Double, val month: YearMonth, val income: Boolean = false) : WhatIf {
        override fun spentIn(month: YearMonth): Double = if (!income && month == this.month) amount else 0.0

        override fun receivedIn(month: YearMonth): Double = if (income && month == this.month) amount else 0.0
    }

    /**
     * [amount] every [months] months from [from] on, 1 for every month and 12 for every year, up
     * to [until] when it ends; money in when [income].
     */
    data class Repeating(
        val amount: Double,
        val months: Int,
        val from: YearMonth,
        val until: YearMonth? = null,
        val income: Boolean = false,
    ) : WhatIf {
        override fun spentIn(month: YearMonth): Double = if (!income && fallsIn(month)) amount else 0.0

        override fun receivedIn(month: YearMonth): Double = if (income && fallsIn(month)) amount else 0.0

        private fun fallsIn(month: YearMonth): Boolean {
            val since = from.until(month, ChronoUnit.MONTHS)
            val ended = until != null && month.isAfter(until)
            return since >= 0 && since % months == 0L && !ended
        }
    }

    /**
     * [financing], bought in [start]: its down payment and start costs then, its payments in the
     * months after, and its final payment a month after the last.
     */
    data class Financed(val financing: Financing, val start: YearMonth) : WhatIf {
        override fun spentIn(month: YearMonth): Double {
            val after = start.until(month, ChronoUnit.MONTHS)
            return when (after) {
                0L -> financing.downPayment + financing.startCosts
                in 1L..financing.payments.toLong() -> financing.monthly
                financing.payments + 1L -> financing.finalPayment
                else -> 0.0
            }
        }

        override fun receivedIn(month: YearMonth): Double = 0.0
    }
}

package com.nivy.wallet.domain.pure.simulator

import java.time.YearMonth

/**
 * A made-up person's year, the same as the simulator's mockups: 1,980 a month, twice in December;
 * 760 of planned payments (rent, utilities, phone, streaming and the gym); 720 of everyday
 * spending, 350 more in December and 620 more in August. And a first car for March 2027.
 */
internal object SimulatorSample {
    val Past = (0L until 12L).map { back ->
        val month = YearMonth.of(2025, 12).plusMonths(back)
        PastMonth(
            month = month,
            income = if (month.monthValue == 12) 3_960.0 else 1_980.0,
            everyday = 720.0 + when (month.monthValue) {
                12 -> 350.0
                8 -> 620.0
                else -> 0.0
            },
        )
    }

    /** The twelve months ahead of November 9th, 2026: December 2026 to November 2027. */
    val YearMonths = (0L until 12L).map { YearMonth.of(2026, 12).plusMonths(it) }

    val Planned = YearMonths.associateWith { PlannedMonth(income = 0.0, expenses = 760.0) }

    /** The same planned payments with the pay planned too, and a thirteenth in December. */
    val PlannedPay = YearMonths.associateWith {
        PlannedMonth(income = if (it.monthValue == 12) 3_960.0 else 1_980.0, expenses = 760.0)
    }

    /** That pay, as it repeats among the planned payments. */
    val PayRepeats = listOf(RepeatingIncome(from = YearMonth.of(2026, 12), aMonth = 1_980.0))

    /** 4,900 down on a 15,900 car, 60 payments at 6.45%, with its costs. */
    val Car = Financing(
        price = 15_900.0,
        downPayment = 4_900.0,
        payments = 60,
        rate = 0.0645,
        startCosts = 316.0,
        paymentCost = 3.5,
    )

    /** [Car] from March 2027, a yearly insurance and fuel. */
    val FirstCar = listOf(
        WhatIf.Financed(
            financing = Car,
            start = YearMonth.of(2027, 3),
        ),
        WhatIf.Repeating(amount = 480.0, months = 12, from = YearMonth.of(2027, 3)),
        WhatIf.Repeating(amount = 60.0, months = 1, from = YearMonth.of(2027, 3)),
    )

    /** The savings now. */
    const val Savings = 8_109.55
}

package com.nivy.wallet.utils

/** "+" before a total that is only income; nothing before expenses, or a mix of both. */
fun balancePrefix(
    income: Double,
    expenses: Double
): String? = "+".takeIf { income > 0.0 && expenses == 0.0 }

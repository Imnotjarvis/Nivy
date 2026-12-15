package com.nivy.wallet.utils

/**
 * "+" before a total whose income is more than its expenses, so that it reads as money in;
 * nothing before one that's zero, nor before one below zero, which is written with its own minus.
 */
fun balancePrefix(
    income: Double,
    expenses: Double
): String? = "+".takeIf { income - expenses > 0.0 }

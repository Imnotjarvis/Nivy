package com.nivy.piechart

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.YearMonth

/**
 * How much more the shown month comes to than the one before, [month], or, below zero, how much less,
 * in the base currency. While the shown month runs, only the same days of both count: up to today, and
 * up to [sameDay] of the month before. Null once it's finished: then all of both count.
 */
@Immutable
data class ChangeFromBefore(
    val amount: Double,
    val month: YearMonth,
    val sameDay: LocalDate?,
)

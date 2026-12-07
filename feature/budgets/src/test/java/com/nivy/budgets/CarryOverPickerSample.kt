package com.nivy.budgets

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.nivy.budgets.buckets.BucketsSheet
import com.nivy.budgets.buckets.CarryOverPicker
import com.nivy.budgets.buckets.carryChoices
import com.nivy.wallet.domain.pure.split.MonthSplit
import java.time.YearMonth
import java.util.UUID

/** The first transaction paid in January of last year: this year's months and last year's offered. */
internal val PickerFirstMonth: YearMonth = YearMonth.of(2025, 1)

/**
 * The buckets' sheet carrying over [since] a month, or not, with the month picker open over it, as a
 * tap on the row opens it: on [year], or the year it opens on.
 */
@Composable
internal fun BoxWithConstraintsScope.CarryOverPickerOverSheet(
    since: YearMonth?,
    year: Int?,
    split: MonthSplit = SampleSplit,
) {
    BucketsSheet(
        id = UUID(0, 1),
        split = split,
        setAsideShare = 0.2,
        salary = split.salary,
        fromIncome = false,
        carrySince = since,
        firstMonth = PickerFirstMonth,
        currency = "EUR",
        dismiss = {},
        onSave = {},
    )
    val choices = carryChoices(running = YearMonth.of(2026, 11), since = since, firstMonth = PickerFirstMonth)
    CarryOverPicker(
        id = UUID(0, 2),
        visible = true,
        choices = choices,
        picked = since,
        dismiss = {},
        onPick = {},
        year = year ?: choices.openYear(since),
    )
}

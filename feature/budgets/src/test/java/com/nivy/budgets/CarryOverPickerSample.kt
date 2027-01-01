package com.nivy.budgets

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.nivy.budgets.buckets.BucketsSheet
import com.nivy.budgets.buckets.carryChoices
import com.nivy.data.preferences.BucketsSettings
import com.nivy.ui.testing.rememberScrolledToEnd
import com.nivy.wallet.domain.pure.split.MonthSplit
import java.time.YearMonth
import java.util.UUID

/** The first transaction paid in January of last year: this year's months and last year's offered. */
internal val PickerFirstMonth: YearMonth = YearMonth.of(2025, 1)

/**
 * The buckets' sheet carrying over [since] a month, or not, with the month picker open in place
 * under its Carry over line, as a tap on the month opens it: on [year], or the year it opens on.
 * Scrolled to its end, where the picker is, as the sheet follows the picker down when it opens.
 */
@Composable
internal fun BoxWithConstraintsScope.SheetWithPickerOpen(
    since: YearMonth?,
    year: Int?,
    split: MonthSplit = SampleSplit,
) {
    val choices = carryChoices(running = YearMonth.of(2026, 11), since = since, firstMonth = PickerFirstMonth)
    BucketsSheet(
        id = UUID(0, 1),
        split = split,
        buckets = BucketsSettings(salary = split.salary, setAside = split.setAside, share = 0.2, carrySince = since),
        firstMonth = PickerFirstMonth,
        currency = "EUR",
        dismiss = {},
        onSave = {},
        scrollState = rememberScrolledToEnd(),
        pickerYear = year ?: choices.openYear(since),
    )
}

package com.nivy.budgets.range

import androidx.compose.runtime.Immutable
import com.nivy.base.kotlinxserilzation.KSerializerYearMonth
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.BarLook
import kotlinx.serialization.Serializable
import java.time.YearMonth

/**
 * When each bar of a range's charts is, its [parts] in order: a month each or, with [years], a year.
 * It's what the charts draw of a range besides the amounts, so that an answer's draw without the range.
 */
@Serializable
@Immutable
internal data class RangeTimes(val parts: List<PartTime>, val years: Boolean = false) {
    /** How long each of the [parts] is. */
    val step: ChartStep get() = if (years) ChartStep.Year else ChartStep.Month
}

/** When a bar is: its [month], January for a year's, the [look] it's drawn with, and whether it's [running]. */
@Serializable
@Immutable
internal data class PartTime(
    @Serializable(with = KSerializerYearMonth::class) val month: YearMonth,
    val look: BarLook = BarLook.Whole,
    val running: Boolean = false,
)

/** When the parts of [range] are, with months from [startDayOfMonth] on. */
internal fun rangeTimes(range: BudgetRange, startDayOfMonth: Int): RangeTimes = RangeTimes(
    parts = range.parts.map {
        PartTime(YearMonth.from(partPoint(it, range.step, startDayOfMonth)), it.look, it.running)
    },
    years = range.step == ChartStep.Year,
)

package com.nivy.balance.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.balance.BalanceSample
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.forecast.Band
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * The month day by day without an outlook, before there's history enough for one: the balance,
 * what's planned, and the lowest point the planned payments take it to; and near its end, today's
 * balance level with the end's, the likely end's by it, today's figure giving way to theirs; a day
 * held; and, with a salary late in the month, the likely lowest before it, said with its day. In
 * light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class DayByDayPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the lowest point without an outlook`() =
        panel(checkNotNull(BalanceSample.State.detail).copy(outlook = null))

    @Test
    fun `snapshot today's balance, the end's and the likely end's side by side`() {
        val detail = checkNotNull(BalanceSample.State.detail)
        val likely = listOf(
            Band(3_000.0, 3_000.0, 3_000.0),
            Band(2_945.0, 2_975.0, 3_000.0),
            Band(2_870.0, 2_925.0, 2_960.0),
            Band(2_830.0, 2_900.0, 2_950.0),
        )
        panel(
            detail.copy(
                today = LocalDate.of(2026, 11, 27),
                actualPoints = 27,
                balances = ((1..27).map { 5_200.0 - (it - 1) * (2_200.0 / 26) } + listOf(3_000.0, 2_960.0, 2_960.0))
                    .toImmutableList(),
                lowest = null,
                outlook = detail.outlook?.copy(balances = likely.toImmutableList(), lowest = null),
            )
        )
    }

    // A finger on November 18th, after today: the planned balance, read in the legend's place.
    @Test
    fun `snapshot a day held after today`() = panel(checkNotNull(BalanceSample.State.detail), held = 17)

    // A salary on November 28th: the balance likely lowest before it, not at the month's end.
    @Test
    fun `snapshot the likely lowest point before the month's end`() =
        panel(BalanceSample.salaryOn(LocalDate.of(2026, 11, 28), amount = 2_400.0))

    private fun panel(detail: MonthDetail, held: Int? = null) {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = BalanceSample.November9) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 24.dp)) {
                    DayByDayPanel(detail, currency = "EUR", held = held)
                }
            }
        }
    }
}

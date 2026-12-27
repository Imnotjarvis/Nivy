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
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

/**
 * The month's spending against the month before's on March 30th, after a February of 28 days: with
 * no day of February to compare today with, where the month's spending is heading is the finding,
 * the range it's 80% likely to end in under it. In light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class PacePaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot where the spending is heading with no day of the month before to compare`() {
        val dark = theme == PaparazziTheme.Dark
        val february = (1..28).map { LocalDate.of(2026, 2, it) }
        val march = (1..31).map { LocalDate.of(2026, 3, it) }
        val elapsed = march.take(30)
        val current = elapsed.map(::spentOn).runningReduce(Double::plus)
        val pace = Pace(
            current = current.toImmutableList(),
            previous = february.map(::spentOn).runningReduce(Double::plus).toImmutableList(),
            previousMonth = Month.fromMonthValue(2),
            // February has no 30th to compare today with.
            comparedTo = null,
        )
        // The days before today are the history the outlook draws on.
        val outlook = monthOutlook(
            days = march,
            actualDays = elapsed.size,
            balances = List(march.size) { 4_000.0 },
            spentSoFar = current.last(),
            planned = List(march.size - elapsed.size + 1) { 0.0 },
            history = (february + elapsed.dropLast(1)).associateWith(::spentOn),
            free = null,
            random = Random(elapsed.last().toEpochDay()),
            cards = CardCharges(history = emptyMap(), known = emptyList()),
        )
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = March30) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 24.dp)) {
                    PacePanel(
                        pace = pace,
                        currency = "EUR",
                        month = Month.fromMonthValue(3),
                        outlook = outlook,
                        days = march,
                    )
                }
            }
        }
    }
}

// What was spent on [day]: most at the week's end, nothing on Wednesdays, a little more in March.
private fun spentOn(day: LocalDate): Double = Week[day.dayOfWeek.ordinal] * if (day.monthValue == 3) 1.15 else 1.0

// Each weekday's spending, Monday first.
private val Week = listOf(18.4, 31.5, 0.0, 52.0, 74.9, 96.8, 12.3)

/** March 30, 2026, noon, in UTC. */
private val March30 = FixedTimeProvider(LocalDateTime.of(2026, 3, 30, 12, 0))

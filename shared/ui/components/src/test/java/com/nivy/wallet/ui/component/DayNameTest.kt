package com.nivy.wallet.ui.component

import androidx.compose.runtime.Composable
import app.cash.paparazzi.Paparazzi
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.wordsOn
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** What a day is called on November 15, 2026: by its name while it's near. */
class DayNameTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `yesterday, today and tomorrow go by their names, any other day by its date`() {
        val days = listOf(13, 14, 15, 16, 17).map { LocalDate.of(2026, 11, it) } + LocalDate.of(2027, 11, 15)

        days.map { read { dayName(it) } } shouldBe
            listOf("Nov 13", "Yesterday", "Today", "Tomorrow", "Nov 17", "Nov 15, 2027")
        days.map { read { nearDayName(it) } } shouldBe listOf(null, "Yesterday", "Today", "Tomorrow", null, null)
    }

    private fun <T> read(name: @Composable () -> T): T =
        wordsOn(FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0)), paparazzi.context, name)
}

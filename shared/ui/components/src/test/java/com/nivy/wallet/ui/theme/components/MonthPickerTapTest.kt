package com.nivy.wallet.ui.theme.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.cash.paparazzi.DeviceConfig
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.YearMonth

/** The months a tap picks, opened on 2026, and what they read where a whole name doesn't fit. */
class MonthPickerTapTest : PageTapTest() {
    private val picked = mutableListOf<YearMonth>()

    @Test
    fun `a tap picks the month of the year in sight`() {
        // when
        onThePicker(tap("March"), tapNamed(Earlier), tap("March"), tapNamed(Later), tapNamed(Later), tap("May"))

        // then
        picked shouldBe listOf(YearMonth.of(2026, 3), YearMonth.of(2025, 3), YearMonth.of(2027, 5))
    }

    @Test
    fun `the arrows stop at the first and the last year there is`() {
        // when each is tapped once more than there are years
        onThePicker(
            tapNamed(Earlier),
            tapNamed(Earlier),
            tap("March"),
            tapNamed(Later),
            tapNamed(Later),
            tap("May"),
            years = 2025..2026,
        )

        // then
        picked shouldBe listOf(YearMonth.of(2025, 3), YearMonth.of(2026, 5))
    }

    @Test
    fun `a month that can't be picked takes no tap`() {
        // given
        val november = YearMonth.of(2026, 11)

        // when
        onThePicker(tap("December"), tap("November"), canPick = { it <= november })

        // then
        picked shouldBe listOf(november)
    }

    // "September" is the longest, and doesn't fit a third of a phone 360 dp wide.
    @Test
    fun `where a whole name doesn't fit, every month is written short, and still read whole`() {
        // when
        onThePicker(tapNamed("September"), phone = phoneAt2x(width = 720))

        // then
        words shouldContainAll listOf("Jan", "May", "Sep")
        words shouldNotContain "January"
        picked shouldBe listOf(YearMonth.of(2026, 9))
    }

    private fun onThePicker(
        vararg steps: () -> Unit,
        years: IntRange = 1..9999,
        canPick: (YearMonth) -> Boolean = { true },
        phone: DeviceConfig = phoneAt2x(),
    ) = tapThrough(*steps, phone = phone) {
        NivyPreview {
            var year by remember { mutableIntStateOf(2026) }
            MonthPicker(
                year = year,
                picked = null,
                onYear = { year = it },
                onPick = { picked += it },
                years = years,
                canPick = canPick,
            )
        }
    }

    private companion object {
        const val Earlier = "A year earlier"
        const val Later = "A year later"
    }
}

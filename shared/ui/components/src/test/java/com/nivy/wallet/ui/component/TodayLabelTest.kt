package com.nivy.wallet.ui.component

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

/** How an answer worked out on November 15, 2026 names that day, read then and later. */
class TodayLabelTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `the day it was asked on is today only on that day, and its date from the next one on`() {
        read(LocalDateTime.of(2026, 11, 15, 23, 55)) shouldBe "Today"
        read(LocalDateTime.of(2026, 11, 16, 0, 5)) shouldBe "Nov 15"
        read(LocalDateTime.of(2027, 1, 3, 9, 0)) shouldBe "Nov 15, 2026"
    }

    // What the label says [at] this time.
    private fun read(at: LocalDateTime): String =
        wordsOn(FixedTimeProvider(at), paparazzi.context) { todayLabel(LocalDate.of(2026, 11, 15)) }
}

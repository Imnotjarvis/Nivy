package com.nivy.planned.edit

import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.IntervalType
import com.nivy.ui.testing.wordsOn
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime
import java.util.Locale

/** What the row of a plan's schedule reads on November 16, 2026, for each kind of schedule. */
class ScheduleWordsTest {
    @get:Rule
    val paparazzi = Paparazzi()

    private val nov20 = LocalDateTime.of(2026, 11, 20, 12, 0)
    private val dec31 = LocalDateTime.of(2027, 12, 31, 12, 0)

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `without a schedule yet, it offers to set the day it's planned for`() {
        words(ScheduleShown.None) shouldBe ScheduleWords(name = "Planned for", value = "Add")
    }

    @Test
    fun `a one-time plan's says its day, by its name while it's near, with the year when it's another`() {
        mapOf(
            LocalDateTime.of(2026, 11, 15, 12, 0) to "Yesterday",
            LocalDateTime.of(2026, 11, 16, 23, 59) to "Today",
            LocalDateTime.of(2026, 11, 17, 0, 0) to "Tomorrow",
            nov20 to "Nov 20",
            dec31 to "Dec 31, 2027",
        ).forEach { (date, day) ->
            withClue(day) {
                words(ScheduleShown.Once(date)) shouldBe ScheduleWords(name = "Planned for", value = day)
            }
        }
    }

    @Test
    fun `a repeating plan's says how often, from when, and until when for one that ends`() {
        val monthly = ScheduleShown.Repeating(1, IntervalType.MONTH, from = nov20, until = null)

        words(monthly) shouldBe
            ScheduleWords(name = "Repeats", value = "Every month", note = "From Nov\u00A020, no end")
        words(monthly.copy(until = dec31)) shouldBe
            ScheduleWords(name = "Repeats", value = "Every month", note = "From Nov\u00A020 to Dec\u00A031,\u00A02027")
        words(monthly.copy(from = dec31)).note shouldBe "From Dec\u00A031,\u00A02027, no end"
    }

    @Test
    fun `how often is said in its unit, with its number from two on`() {
        mapOf(
            (1 to IntervalType.DAY) to "Every day",
            (10 to IntervalType.DAY) to "Every 10 days",
            (1 to IntervalType.WEEK) to "Every week",
            (2 to IntervalType.WEEK) to "Every 2 weeks",
            (6 to IntervalType.MONTH) to "Every 6 months",
            (1 to IntervalType.YEAR) to "Every year",
        ).forEach { (interval, every) ->
            val (n, type) = interval
            words(ScheduleShown.Repeating(n, type, from = nov20, until = null)).value shouldBe every
        }
    }

    private fun words(schedule: ScheduleShown): ScheduleWords =
        wordsOn(November16, paparazzi.context) { scheduleWords(schedule) }
}

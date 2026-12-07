package com.nivy.planned.edit

import com.nivy.base.model.IntervalType
import com.nivy.ui.R
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDateTime

class ScheduleTest {
    private val nov20 = LocalDateTime.of(2026, 11, 20, 12, 0)
    private val dec31 = LocalDateTime.of(2027, 12, 31, 12, 0)

    @Test
    fun `each interval is said in its own unit`() {
        everyPlural(IntervalType.DAY) shouldBe R.plurals.every_days
        everyPlural(IntervalType.WEEK) shouldBe R.plurals.every_weeks
        everyPlural(IntervalType.MONTH) shouldBe R.plurals.every_months
        everyPlural(IntervalType.YEAR) shouldBe R.plurals.every_years
    }

    @Test
    fun `a plan without a date, or without an interval and not one time, has no schedule yet`() {
        scheduleShown(null, 1, IntervalType.MONTH, oneTime = false, endDate = null) shouldBe ScheduleShown.None
        scheduleShown(null, null, null, oneTime = true, endDate = null) shouldBe ScheduleShown.None
        scheduleShown(nov20, null, null, oneTime = false, endDate = null) shouldBe ScheduleShown.None
        scheduleShown(nov20, 1, null, oneTime = false, endDate = null) shouldBe ScheduleShown.None
    }

    @Test
    fun `a one time plan is planned for its date, whatever interval it kept`() {
        scheduleShown(nov20, 1, IntervalType.MONTH, oneTime = true, endDate = dec31) shouldBe ScheduleShown.Once(nov20)
    }

    @Test
    fun `a repeating plan says how often from when, and when it ends`() {
        scheduleShown(nov20, 2, IntervalType.WEEK, oneTime = false, endDate = null) shouldBe
            ScheduleShown.Repeating(2, IntervalType.WEEK, from = nov20, until = null)
        scheduleShown(nov20, 1, IntervalType.MONTH, oneTime = false, endDate = dec31) shouldBe
            ScheduleShown.Repeating(1, IntervalType.MONTH, from = nov20, until = dec31)
    }
}

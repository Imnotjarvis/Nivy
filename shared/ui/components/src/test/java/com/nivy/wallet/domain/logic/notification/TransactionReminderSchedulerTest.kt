package com.nivy.wallet.domain.logic.notification

import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import com.nivy.base.time.impl.FixedTimeProvider
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class TransactionReminderSchedulerTest {
    private val policy = slot<ExistingPeriodicWorkPolicy>()
    private val reminder = slot<PeriodicWorkRequest>()
    private val workManager = mockk<WorkManager> {
        every { enqueueUniquePeriodicWork(any(), capture(policy), capture(reminder)) } returns mockk()
    }

    @Before
    fun setUp() {
        mockkObject(WorkManager.Companion)
        every { WorkManager.getInstance(any()) } returns workManager
    }

    @After
    fun tearDown() = unmockkObject(WorkManager.Companion)

    private fun scheduledAt(now: String): Instant {
        val time = FixedTimeProvider(LocalDateTime.parse(now), ZoneId.of("Europe/Rome"))
        TransactionReminderScheduler(appContext = mockk(), timeProvider = time).scheduleReminder()
        return Instant.ofEpochMilli(reminder.captured.workSpec.nextScheduleTimeOverride)
    }

    @Test
    fun `the next reminder is at 8 PM, today's while it's ahead`() {
        scheduledAt("2026-11-10T09:30:00") shouldBe Instant.parse("2026-11-10T19:00:00Z")
        scheduledAt("2026-11-10T19:59:59") shouldBe Instant.parse("2026-11-10T19:00:00Z")
        // As a reminder runs, on time or an hour and a half late.
        scheduledAt("2026-11-10T20:00:00") shouldBe Instant.parse("2026-11-11T19:00:00Z")
        scheduledAt("2026-11-10T21:30:00") shouldBe Instant.parse("2026-11-11T19:00:00Z")
    }

    @Test
    fun `it stays at 8 PM when the clocks change`() {
        // 25 October 2026 goes back an hour: from UTC+2 to UTC+1.
        scheduledAt("2026-10-23T20:00:00") shouldBe Instant.parse("2026-10-24T18:00:00Z")
        scheduledAt("2026-10-24T20:00:00") shouldBe Instant.parse("2026-10-25T19:00:00Z")
    }

    @Test
    fun `it takes the place of the one scheduled before`() {
        // when
        scheduledAt("2026-11-10T09:30:00")

        // then
        policy.captured shouldBe ExistingPeriodicWorkPolicy.UPDATE
    }
}

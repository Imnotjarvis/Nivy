package com.nivy.domain.usecase.backup

import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import io.mockk.verify
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class WeeklyBackupSchedulerTest {
    private val look = slot<PeriodicWorkRequest>()
    private val workManager = mockk<WorkManager> {
        every { enqueueUniquePeriodicWork("weekly_backup", any(), capture(look)) } returns mockk()
        every { cancelUniqueWork("weekly_backup") } returns mockk()
    }
    private val scheduler = WeeklyBackupScheduler(context = mockk())

    @Before
    fun setUp() {
        mockkObject(WorkManager.Companion)
        every { WorkManager.getInstance(any()) } returns workManager
    }

    @After
    fun tearDown() = unmockkObject(WorkManager.Companion)

    @Test
    fun `it looks every day, and scheduled again, goes on as it was`() {
        // when
        scheduler.schedule()

        // then
        look.captured.workSpec.intervalDuration shouldBe TimeUnit.DAYS.toMillis(1)
        look.captured.workSpec.workerClassName shouldBe WeeklyBackupWorker::class.java.name
        verify { workManager.enqueueUniquePeriodicWork(any(), ExistingPeriodicWorkPolicy.UPDATE, any()) }
    }

    @Test
    fun `it stops looking`() {
        // when
        scheduler.cancel()

        // then
        verify { workManager.cancelUniqueWork("weekly_backup") }
    }
}

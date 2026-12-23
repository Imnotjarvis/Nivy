package com.nivy.wallet.domain.logic.notification

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.ivy.wallet.domain.logic.notification.TransactionReminderWorker
import com.nivy.base.time.TimeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Schedules the evening reminder to add the day's transactions. It runs every evening: the worker
 * sees whether it's on, and whether there's something to remind of.
 */
class TransactionReminderScheduler @Inject constructor(
    @ApplicationContext
    private val appContext: Context,
    private val timeProvider: TimeProvider,
) {
    /**
     * Schedules the next reminder, or moves it to its time: as the app starts, and as each reminder
     * runs. Left to itself, WorkManager counts a day from when the last one ran, so one run late, as
     * a sleeping phone does, would make all those after it as late.
     */
    fun scheduleReminder() {
        val reminder = PeriodicWorkRequestBuilder<TransactionReminderWorker>(1, TimeUnit.DAYS)
            .setNextScheduleTimeOverride(nextReminder().toEpochMilli())
            .build()
        WorkManager.getInstance(appContext)
            .enqueueUniquePeriodicWork(UniqueWorkName, ExistingPeriodicWorkPolicy.UPDATE, reminder)
    }

    /** The next [ReminderTime]: today's while it's ahead, or tomorrow's. */
    private fun nextReminder(): Instant {
        val now = timeProvider.localNow()
        val today = now.toLocalDate().atTime(ReminderTime)
        val next = if (today.isAfter(now)) today else today.plusDays(1)
        return next.atZone(timeProvider.getZoneId()).toInstant()
    }

    companion object {
        private const val UniqueWorkName = "transaction_reminder_work_v2"

        /** When the reminder comes, each day there's no transaction yet: 8 PM, as Settings says. */
        val ReminderTime: LocalTime = LocalTime.of(20, 0)
    }
}

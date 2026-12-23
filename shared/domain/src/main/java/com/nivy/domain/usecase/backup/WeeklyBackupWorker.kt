package com.nivy.domain.usecase.backup

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Saves the weekly backup when it's due. WorkManager keeps this class's name on the phone: under
 * another one, it's scheduled again as the app next starts.
 */
@HiltWorker
class WeeklyBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val weeklyBackupUseCase: WeeklyBackupUseCase,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        weeklyBackupUseCase.saveIfDue()
        return Result.success()
    }
}

/**
 * Has the phone look every day whether the weekly backup is due, rather than once a week: on a phone
 * that was off, or whose folder was out of reach, it comes the day after, not the week after.
 */
class WeeklyBackupScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** Starts looking; already started, it goes on as it was. */
    fun schedule() {
        val everyDay = PeriodicWorkRequestBuilder<WeeklyBackupWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(UniqueName, ExistingPeriodicWorkPolicy.UPDATE, everyDay)
    }

    /** Stops looking. */
    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(UniqueName)
    }

    private companion object {
        const val UniqueName = "weekly_backup"
    }
}

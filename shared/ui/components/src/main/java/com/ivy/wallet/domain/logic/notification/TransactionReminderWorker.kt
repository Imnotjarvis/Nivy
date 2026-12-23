package com.ivy.wallet.domain.logic.notification

import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nivy.base.time.INSTANT_MAX_SAFE
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.db.dao.read.TransactionDao
import com.nivy.data.preferences.AppPreferences
import com.nivy.domain.AppStarter
import com.nivy.wallet.utils.atEndOfDay
import com.nivy.ui.R
import com.nivy.wallet.android.notification.NivyNotificationChannel
import com.nivy.wallet.android.notification.NotificationService
import com.nivy.wallet.domain.logic.notification.TransactionReminderScheduler
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

// Stays in com.ivy.wallet.domain.logic.notification: WorkManager stores this class name; a new one breaks the reminder.
@HiltWorker
class TransactionReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val transactionDao: TransactionDao,
    private val notificationService: NotificationService,
    private val appPreferences: AppPreferences,
    private val appStarter: AppStarter,
    private val scheduler: TransactionReminderScheduler,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // It runs late on a phone that was off or asleep at its time, and early on one that changed
        // time zone. After midnight or during the day, it waits for the evening.
        val evening = timeProvider.localTimeNow() >= TransactionReminderScheduler.ReminderTime
        if (evening && appPreferences.showNotifications() && !hasTransactionToday()) showReminder()
        scheduler.scheduleReminder()
        return Result.success()
    }

    // One paid with a card today is dated when the card charges it, later on.
    private suspend fun hasTransactionToday(): Boolean = with(timeConverter) {
        val today = timeProvider.localDateNow()
        val start = today.atStartOfDay().toUTC()
        val end = today.atEndOfDay().toUTC()
        transactionDao.findAllBetween(startDate = start, endDate = INSTANT_MAX_SAFE)
            .any { transaction ->
                listOfNotNull(transaction.dateTime, transaction.purchaseDateTime).any { it in start..end }
            }
    }

    private fun showReminder() {
        val notification = notificationService
            .defaultNivyNotification(
                channel = NivyNotificationChannel.TRANSACTION_REMINDER,
                priority = NotificationCompat.PRIORITY_HIGH
            )
            .setContentTitle(applicationContext.applicationInfo.loadLabel(applicationContext.packageManager))
            .setContentText(randomText())
            .setContentIntent(
                PendingIntent.getActivity(
                    applicationContext,
                    1,
                    appStarter.getRootIntent(),
                    PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_UPDATE_CURRENT
                        or PendingIntent.FLAG_IMMUTABLE
                )
            )

        notificationService.showNotification(notification, 1)
    }

    private fun randomText(): String =
        listOf(
            applicationContext.getString(R.string.notification_1),
            applicationContext.getString(R.string.notification_2),
            applicationContext.getString(R.string.notification_3),
        ).shuffled().first()
}

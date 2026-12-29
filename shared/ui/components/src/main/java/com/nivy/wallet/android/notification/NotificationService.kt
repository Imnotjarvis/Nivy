package com.nivy.wallet.android.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nivy.ui.R
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject

// How the notification light blinks.
private const val LightOnMs = 1000
private const val LightOffMs = 200

/** The channel of the daily reminder: there once the first one is shown. */
const val ReminderChannel = "transaction_reminder"

/**
 * Whether Android shows the notifications on [channel]: it needs the permission, and the channel left on. One
 * that isn't there yet comes on.
 */
fun NotificationManager.shows(channel: String): Boolean = areNotificationsEnabled() &&
    getNotificationChannel(channel)?.importance != NotificationManager.IMPORTANCE_NONE

/** The daily reminder's notification, on a channel of its own. */
class NotificationService @Inject constructor(
    @ApplicationContext
    private val context: Context
) {

    fun defaultNotification(): NotificationCompat.Builder {
        val color = ContextCompat.getColor(context, R.color.nivy_icon)
        return NotificationCompat.Builder(context, ReminderChannel)
            .setSmallIcon(R.drawable.ic_nivy_mark)
            .setColor(color)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setColorized(true)
            .setLights(color, LightOnMs, LightOffMs)
            .setAutoCancel(true)
    }

    fun showNotification(
        notification: NotificationCompat.Builder,
        notificationId: Int
    ) {
        try {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
            notificationManager.createNotificationChannel(reminderChannel())
            notificationManager.notify(notificationId, notification.build())
        } catch (e: SecurityException) {
            // Some devices refuse to post without the notification permission.
            Timber.e(e)
        }
    }

    // Android makes the channel once: after that, this only keeps its name and description up to
    // date.
    private fun reminderChannel() = NotificationChannel(
        ReminderChannel,
        "Transaction reminder",
        NotificationManager.IMPORTANCE_HIGH,
    ).apply {
        description = "Reminding you to record your transactions on a daily basis."
        lightColor = ContextCompat.getColor(context, R.color.nivy_icon)
        enableLights(true)
        enableVibration(true)
        setBypassDnd(false)
    }
}

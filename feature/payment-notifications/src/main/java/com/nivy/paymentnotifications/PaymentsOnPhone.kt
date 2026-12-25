package com.nivy.paymentnotifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ivy.widget.balance.WalletBalanceWidgetReceiver
import com.nivy.domain.AppStarter
import com.nivy.paymentreader.Handover
import com.nivy.ui.R
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.UUID
import javax.inject.Inject

/** What only Android can do around a payment that's added: apart, so that the rest runs without a phone. */
interface PaymentsOnPhone {
    /** Nivy's own package name. */
    val ownApp: String

    /** Whether Android shows these notifications: it needs the permission, and their channel left on. */
    fun showsNotifications(): Boolean

    /** Shows the notification of the payment [id], with Undo, in place of the one there is, if any. */
    fun show(id: UUID, title: String, text: String)

    /** The payments whose notification is still there. */
    fun shown(): Set<UUID>

    fun takeAway(id: UUID)

    /** Shows the made-up payment's notification, the only one of Nivy's own that the reader reads. */
    fun showMadeUp(title: String, text: String)

    fun takeAwayMadeUp()

    /** Has the balance widget show what the accounts hold now. */
    fun redrawBalanceWidget()
}

class AndroidPaymentsOnPhone @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val appStarter: AppStarter,
) : PaymentsOnPhone {
    private val manager get() = context.getSystemService(NotificationManager::class.java)

    override val ownApp: String get() = context.packageName

    // The channel isn't there until the first one is shown.
    override fun showsNotifications(): Boolean = manager.areNotificationsEnabled() &&
        manager.getNotificationChannel(Channel)?.importance != NotificationManager.IMPORTANCE_NONE

    // Each is under its payment's id, so that several stay side by side.
    override fun show(id: UUID, title: String, text: String) = post(
        id.toString(),
        PaymentId,
        silent(title, text)
            .setContentIntent(openNivy())
            .addAction(0, context.getString(R.string.undo), undoIntent(id)),
    )

    override fun shown(): Set<UUID> = manager.activeNotifications
        .filter { it.id == PaymentId }
        .mapTo(HashSet()) { UUID.fromString(it.tag) }

    override fun takeAway(id: UUID) = manager.cancel(id.toString(), PaymentId)

    override fun showMadeUp(title: String, text: String) =
        // Android takes it away by itself should this process end before it does.
        post(Handover.TestTag, MadeUpId, silent(title, text).setTimeoutAfter(MadeUpFor))

    override fun takeAwayMadeUp() = manager.cancel(Handover.TestTag, MadeUpId)

    override fun redrawBalanceWidget() = WalletBalanceWidgetReceiver.updateBroadcast(context)

    private fun post(tag: String, id: Int, notification: NotificationCompat.Builder) {
        // Android makes the channel once: after that, this only keeps its name up to date. Low is without a
        // sound, a vibration or a banner over the screen.
        manager.createNotificationChannel(
            NotificationChannel(
                Channel,
                context.getString(R.string.payments_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = context.getString(R.string.payments_channel_note) }
        )
        manager.notify(tag, id, notification.build())
    }

    // It shows on the phone alone, once that's unlocked: not on the lock screen, on a watch or in a car.
    // Changed, it makes no sound even where the person has given the channel one.
    private fun silent(title: String, text: String) = NotificationCompat.Builder(context, Channel)
        .setSmallIcon(R.drawable.ic_nivy_mark)
        .setColor(ContextCompat.getColor(context, R.color.nivy_icon))
        .setContentTitle(title)
        .setContentText(text)
        .setCategory(NotificationCompat.CATEGORY_STATUS)
        .setVisibility(NotificationCompat.VISIBILITY_SECRET)
        .setLocalOnly(true)
        .setOnlyAlertOnce(true)
        .setAutoCancel(true)

    // As its icon opens it: where it was left, rather than a second one over it.
    private fun openNivy(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        appStarter.getRootIntent()
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun undoIntent(id: UUID): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        UndoPaymentReceiver.intent(context, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val Channel = "payments_added"
        const val PaymentId = 2
        const val MadeUpId = 3
        const val MadeUpFor = 15_000L
    }
}

@Module
@InstallIn(SingletonComponent::class)
interface PaymentsOnPhoneModule {
    @Binds
    fun bindPaymentsOnPhone(phone: AndroidPaymentsOnPhone): PaymentsOnPhone
}

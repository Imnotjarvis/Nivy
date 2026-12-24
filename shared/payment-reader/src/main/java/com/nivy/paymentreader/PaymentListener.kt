package com.nivy.paymentreader

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.app.Notification
import android.content.ComponentName
import android.content.ContentResolver
import android.content.res.Resources
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.time.Instant

/**
 * Hears from Android about notifications, in a process of its own that Android keeps offline. What
 * becomes of them is [PaymentWatch]'s: this only stands between it and Android.
 *
 * Android keeps the access a person gave under this class's name: renaming or moving it takes the
 * access away. Its manifest entry turns it on from Android 11.
 */
@TargetApi(Build.VERSION_CODES.R)
class PaymentListener : NotificationListenerService() {
    // Everything happens on this thread, as waiting for the main process would hold up Android's.
    private val thread = HandlerThread("payment-reader")
    private val handler by lazy { Handler(thread.looper) }
    private val main by lazy { ProviderMainProcess(contentResolver, packageName) }
    private val watch by lazy {
        PaymentWatch(ownApp = packageName, shade = PhoneShade(), main = main) { wait, what ->
            handler.postDelayed(what, wait.inWholeMilliseconds)
        }
    }
    private val observers = mutableListOf<ContentObserver>()

    override fun onCreate() {
        super.onCreate()
        thread.start()
    }

    override fun onListenerConnected() {
        observe(Handover.appsUri(packageName)) { watch.askApps() }
        observe(Handover.pingUri(packageName)) { watch.ping() }
        handler.post { watch.askApps() }
    }

    override fun onNotificationPosted(notification: StatusBarNotification, ranking: RankingMap?) {
        handler.post { watch.posted(PhonePosted(notification, ranking)) }
    }

    // Android calls it as it destroys the service.
    override fun onListenerDisconnected() {
        observers.forEach(contentResolver::unregisterContentObserver)
        observers.clear()
        if (!watch.stopped) connectAgain()
    }

    override fun onDestroy() {
        super.onDestroy()
        // What was already posted is still read.
        thread.quitSafely()
    }

    private fun connectAgain() = requestRebind(ComponentName(this, PaymentListener::class.java))

    private fun observe(uri: Uri, changed: () -> Unit) {
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = changed()
        }
        contentResolver.registerContentObserver(uri, false, observer)
        observers += observer
    }

    // Android refuses whatever a listener asks once it's disconnected.
    private fun <T> ifConnected(ask: () -> T): T? = try {
        ask()
    } catch (_: SecurityException) {
        null
    }

    private inner class PhoneShade : Shade {
        // Android has no ranking to give before it's connected, or when it couldn't pass it on.
        override fun keys(): List<String> = currentRanking?.orderedKeys.orEmpty().toList()

        override fun posted(keys: List<String>): List<Posted> {
            val ranking = currentRanking
            return ifConnected { getActiveNotifications(keys.toTypedArray()) }.orEmpty()
                .map { PhonePosted(it, ranking) }
        }

        // In the phone's language, as the app's own resources are in English only. Android has had it
        // since 15, without a public name.
        @SuppressLint("DiscouragedApi")
        override fun hiddenText(): String? {
            val android = Resources.getSystem()
            return android.getIdentifier("redacted_notification_message", "string", "android")
                .takeIf { it != 0 }
                ?.let(android::getString)
        }

        override fun stopListening() {
            ifConnected { requestUnbind() }
        }

        override fun listenAgain() = connectAgain()
    }
}

private class PhonePosted(
    private val notification: StatusBarNotification,
    private val ranking: NotificationListenerService.RankingMap?,
) : Posted {
    private val extras get() = notification.notification.extras

    override val app: String get() = notification.packageName
    override val tag: String? get() = notification.tag
    override val key: String get() = notification.key
    override val time: Instant get() = Instant.ofEpochMilli(notification.postTime)
    override val single: Boolean
        get() = !notification.isOngoing &&
            notification.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 &&
            !isConversation()
    override val title: String? get() = text(Notification.EXTRA_TITLE)
    override val text: String? get() = text(Notification.EXTRA_TEXT)
    override val longText: String? get() = text(Notification.EXTRA_BIG_TEXT)
    override val lines: String?
        get() = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n")

    private fun text(name: String): String? = extras.getCharSequence(name)?.toString()

    // The manifest asks for none, which Android 11 doesn't know of. Nor does it tell a listener: there
    // it's one by its style.
    private fun isConversation(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return extras.getString(Notification.EXTRA_TEMPLATE) == Notification.MessagingStyle::class.java.name
        }
        val its = NotificationListenerService.Ranking()
        return ranking?.getRanking(key, its) == true && its.isConversation
    }
}

/** The main process, asked through its content provider. */
private class ProviderMainProcess(
    private val resolver: ContentResolver,
    applicationId: String,
) : MainProcess {
    private val authority = Handover.authority(applicationId)

    override fun apps(): Map<String, String?>? = call(Handover.Apps)?.apps()

    override fun listening() {
        call(Handover.Listening)
    }

    override fun heard(time: Instant) {
        call(Handover.Heard, Bundle().apply { putTime(time) })
    }

    override fun hand(handed: Handed, test: Boolean): Boolean =
        call(Handover.Hand, Bundle().apply { putHanded(handed, test) }) != null

    // Unstable, or Android would end this process with the main one when that ends while it answers.
    // Whatever goes wrong there, a crash or a full disk, is no answer here.
    private fun call(method: String, extras: Bundle? = null): Bundle? = runCatching {
        resolver.acquireUnstableContentProviderClient(authority)?.use { it.call(method, null, extras) }
    }.getOrNull()
}

package com.nivy.domain.notification

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Build
import android.service.notification.NotificationListenerService
import androidx.annotation.ChecksSdkIntAtLeast
import com.nivy.paymentreader.Handover
import com.nivy.paymentreader.PaymentListener
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** What only Android can say of [PaymentReader], or do with it: apart, so that the rest runs without a phone. */
interface ReaderOnPhone {
    /** Whether this Android can have the reader. */
    val available: Boolean

    /** Whether Android gives it access to the notifications. */
    fun allowed(): Boolean

    /** Reaches the reader if it's running: the chosen apps changed. */
    fun tellAppsChanged()

    /** Asks the reader, if it's running, to say that it's listening. */
    fun ping()

    /** Asks Android to start the reader again, once it has stopped by itself. */
    fun startAgain()
}

class AndroidReaderOnPhone @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ReaderOnPhone {
    // The access is the listener's, not the app's: another of Nivy's could have it without this one.
    private val listener = ComponentName(context, PaymentListener::class.java)

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.R)
    override val available: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    override fun allowed(): Boolean =
        context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(listener)

    override fun tellAppsChanged() = tell(Handover.appsUri(context.packageName))

    override fun ping() = tell(Handover.pingUri(context.packageName))

    override fun startAgain() = NotificationListenerService.requestRebind(listener)

    private fun tell(uri: Uri) = context.contentResolver.notifyChange(uri, null)
}

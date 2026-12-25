package com.nivy.paymentnotifications

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.nivy.domain.RootScreen
import com.nivy.paymentreader.PaymentListener
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The phone's own pages that let Nivy read notifications and go on doing it, and what they depend on. */
class PhonePages @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val phone: PaymentsOnPhone,
) {
    /** Whether it's a Samsung phone, whose battery settings have a list of their own. */
    val samsung: Boolean get() = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

    /**
     * Whether Nivy was installed from a file on Android 13 or later, where Android keeps the switch that lets
     * it read notifications grey until the person allows it on [openAppInfo]'s page.
     */
    val fromFile: Boolean by lazy {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.packageManager.getInstallSourceInfo(context.packageName).packageSource in setOf(
                PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE,
                PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE,
            )
    }

    /** Whether Android shows the notifications of the payments added. */
    fun canNotify(): Boolean = phone.showsNotifications()

    /** Opens where Android lets Nivy read notifications, or stops it. */
    fun openAccess(from: RootScreen) {
        val listener = ComponentName(context, PaymentListener::class.java).flattenToString()
        val opened = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && from.openPage(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener)
        )
        // Without that page the phone has a list of every app's switch.
        if (!opened) from.openPage(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    /** Opens Android's page about Nivy. */
    fun openAppInfo(from: RootScreen) {
        from.openPage(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        )
    }

    /** Opens the apps a Samsung never puts to sleep, or else Android's page about Nivy, with its battery's in it. */
    fun openBattery(from: RootScreen) {
        val opened = samsung && from.openPage(
            Intent(SamsungSleepingApps).setPackage(SamsungBattery).putExtra(SamsungList, SamsungNeverSleeping)
        )
        if (!opened) openAppInfo(from)
    }

    private companion object {
        // As Samsung tells developers to open it: developer.samsung.com/mobile/app-management.html
        const val SamsungSleepingApps = "com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY"
        const val SamsungBattery = "com.samsung.android.lool"
        const val SamsungList = "activity_type"
        const val SamsungNeverSleeping = 2
    }
}

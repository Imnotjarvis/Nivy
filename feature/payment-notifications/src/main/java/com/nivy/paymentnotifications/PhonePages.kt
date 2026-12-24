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

/**
 * The phone's own pages that let Nivy read notifications and go on doing it, and what they depend on:
 * apart, so that the page that opens them is tested without a phone.
 */
interface PhonePages {
    /** Whether it's a Samsung phone, whose battery settings have a list of their own. */
    val samsung: Boolean

    /**
     * Whether Nivy was installed from a file on Android 13 or later, where Android keeps the switch that lets
     * it read notifications grey until the person allows it on [openAppInfo]'s page.
     */
    val fromFile: Boolean

    /** Whether Android shows the notifications of the payments added. */
    fun canNotify(): Boolean

    /** Opens where Android lets Nivy read notifications, or stops it. */
    fun openAccess(from: RootScreen)

    /** Opens Android's page about Nivy. */
    fun openAppInfo(from: RootScreen)

    /** Opens the apps a Samsung never puts to sleep, or else Android's page about Nivy, with its battery's in it. */
    fun openBattery(from: RootScreen)
}

class AndroidPhonePages @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val phone: PaymentsOnPhone,
) : PhonePages {
    override val samsung: Boolean get() = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

    override val fromFile: Boolean by lazy {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.packageManager.getInstallSourceInfo(context.packageName).packageSource in FromFile
    }

    override fun canNotify(): Boolean = phone.showsNotifications()

    // Nivy's own switch, or the list of all the apps' on a phone without that page.
    override fun openAccess(from: RootScreen) {
        val listener = ComponentName(context, PaymentListener::class.java).flattenToString()
        val own = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener)
        if (!from.openPage(own)) from.openPage(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    override fun openAppInfo(from: RootScreen) {
        from.openPage(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        )
    }

    override fun openBattery(from: RootScreen) {
        val opened = samsung && from.openPage(
            Intent(SamsungSleepingApps).setPackage(SamsungBattery).putExtra(SamsungList, SamsungNeverSleeping)
        )
        if (!opened) openAppInfo(from)
    }

    private companion object {
        val FromFile = setOf(
            PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE,
            PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE,
        )

        // As Samsung tells developers to open it: developer.samsung.com/mobile/app-management.html
        const val SamsungSleepingApps = "com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY"
        const val SamsungBattery = "com.samsung.android.lool"
        const val SamsungList = "activity_type"
        const val SamsungNeverSleeping = 2
    }
}

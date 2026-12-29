package com.nivy.settings

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.nivy.domain.RootScreen
import com.nivy.wallet.utils.hasLockScreen
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** What Nivy's own settings need of the phone's, and the phone's pages that give it to them. */
class PhoneSettings @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    /** Whether the phone has a screen lock: without one, Lock app has nothing to ask for. */
    fun hasScreenLock(): Boolean = hasLockScreen(context)

    /** Opens where the phone's screen lock is chosen. */
    fun openScreenLock(from: RootScreen) {
        val opened = from.openPage(Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD))
        // Without that page the lock is in the phone's settings about security.
        if (!opened) from.openPage(Intent(Settings.ACTION_SECURITY_SETTINGS))
    }
}

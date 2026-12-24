package com.nivy.paymentnotifications

import android.content.Context
import android.content.Intent
import com.nivy.base.threading.DispatchersProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** The apps on the phone: apart, so that choosing them is tested without one. */
interface PhoneApps {
    /** Every app with an icon on the home screen but Nivy, by name. */
    suspend fun all(): List<PhoneApp>
}

class AndroidPhoneApps @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatchers: DispatchersProvider,
) : PhoneApps {
    // Each name is read from its app, which takes a while where there are many.
    override suspend fun all(): List<PhoneApp> = withContext(dispatchers.io) {
        val packages = context.packageManager
        packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.applicationInfo }
            // An app can have more than one icon.
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .map { PhoneApp(packageName = it.packageName, name = it.loadLabel(packages).toString()) }
            .byName()
    }
}

/** These apps as the pages list them. */
internal fun Iterable<PhoneApp>.byName(): List<PhoneApp> = sortedBy { it.name.lowercase() }

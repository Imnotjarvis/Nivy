package com.nivy.wallet

import android.app.Application
import android.os.LocaleList
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.nivy.wallet.utils.AppNumberFormat
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber
import timber.log.Timber.DebugTree
import javax.inject.Inject

/**
 * Android makes one in each of the app's processes, the one that reads notifications too: what
 * only one process may have open, the database and the settings, isn't opened here.
 */
@HiltAndroidApp
class NivyAndroidApp : Application(), Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()

        // The phone's languages in the person's order. The app's texts are in English only: on a phone
        // that lists it, second to Italian say, Locale.getDefault() is English, and Italian is still first
        // here. Set before the first screen, and before the balance widget when it's drawn without the app
        // open; read again each time, as the phone's language can change meanwhile.
        AppNumberFormat.phoneLanguage = { LocaleList.getDefault()[0] }

        if (BuildConfig.DEBUG) {
            Timber.plant(DebugTree())
        }
    }
}

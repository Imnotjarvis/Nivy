package com.nivy.domain

import android.content.Intent
import android.net.Uri
import java.time.LocalDate

interface RootScreen {
    /**
     * BuildConfig.VERSION_NAME
     */
    val buildVersionName: String

    /**
     * BuildConfig.VERSION_CODE
     */
    val buildVersionCode: Int

    /** Offers the file at [fileUri], a [mimeType], to the other apps: once the app is unlocked, if it's locked. */
    fun shareFile(fileUri: Uri, mimeType: String)

    fun <T> pinWidget(widget: Class<T>)

    /**
     * Shows a date picker on [initialDate] that allows dates from [minDate] to [maxDate];
     * [onPicked] gets the chosen date. Dismissing it picks nothing.
     */
    fun pickDate(
        initialDate: LocalDate?,
        minDate: LocalDate? = null,
        maxDate: LocalDate? = null,
        onPicked: (LocalDate) -> Unit,
    )

    /** Asks the user where to save a new file called [fileName]. */
    fun createNewFile(fileName: String, onCreated: (Uri) -> Unit)

    /** Asks the user to pick a file to open. */
    fun openFile(onOpened: (Uri) -> Unit)

    /** Asks the user to pick a folder, for the app to read and write the files in it. */
    fun openFolder(onOpened: (Uri) -> Unit)

    /** Opens [page], one of Android's or of the phone's own, over the app: false when the phone doesn't have it. */
    fun openPage(page: Intent): Boolean

    /**
     * Asks the person to let Nivy post notifications or, where Android won't ask them, opens its page about
     * Nivy's. What they chose is Android's to say, once the page that asked is back at the front.
     */
    fun askToNotify()
}

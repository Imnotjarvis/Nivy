package com.nivy.settings

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import com.nivy.domain.RootScreen
import java.time.LocalDate

/** The activity as Settings reads it: only its version shows, fixed so the screenshot stays put. */
internal class ActivityStandIn(base: Context) : ContextWrapper(base), RootScreen {
    override val buildVersionName = "2026.11.10"
    override val buildVersionCode = 1_503_360

    override fun shareFile(fileUri: Uri, mimeType: String) = Unit

    override fun <T> pinWidget(widget: Class<T>) = Unit

    override fun pickDate(
        initialDate: LocalDate?,
        minDate: LocalDate?,
        maxDate: LocalDate?,
        onPicked: (LocalDate) -> Unit,
    ) = Unit

    override fun createNewFile(fileName: String, onCreated: (Uri) -> Unit) = Unit

    override fun openFile(onOpened: (Uri) -> Unit) = Unit

    override fun openFolder(onOpened: (Uri) -> Unit) = Unit

    override fun openPage(page: Intent) = false

    override fun askToNotify() = Unit
}

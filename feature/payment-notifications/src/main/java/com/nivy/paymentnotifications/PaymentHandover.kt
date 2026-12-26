package com.nivy.paymentnotifications

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * Where the reader, in its own process, hands payments over to this one: the only way between the two.
 * A call starts this process when it isn't running, and nothing else of Nivy is open then.
 */
class PaymentHandover : ContentProvider() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Answers {
        fun handoverAnswers(): HandoverAnswers
    }

    // Android makes it before the application itself starts: there's nothing to get ready yet.
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        // It isn't exported, but Android's own processes can reach it, and Android checks nothing for a call.
        if (Binder.getCallingUid() != Process.myUid()) return null
        val application = context?.applicationContext ?: return null
        return runBlocking {
            // A call can come while the application is still starting, on the main thread. That gets to this
            // once it's done, with what it sets up, as the language that amounts are written in.
            withContext(Dispatchers.Main) {}
            EntryPointAccessors.fromApplication(application, Answers::class.java)
                .handoverAnswers()
                .answer(method, extras)
        }
    }

    // It holds no data to ask for: only call() does something.
    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?,
    ): Int = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = 0
}

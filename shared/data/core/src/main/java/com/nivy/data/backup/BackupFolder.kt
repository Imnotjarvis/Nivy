package com.nivy.data.backup

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.io.FileNotFoundException
import javax.inject.Inject

/**
 * The folder the weekly backups are saved to, picked by the person in Android's own page: on the
 * phone, on a card, or in another app that keeps files, as a cloud's does. Nivy gets into that folder
 * and no other, so it needs no storage permission. Each call asks the app that keeps the folder, and
 * throws what it answers: a folder deleted, a card taken out, an access taken back.
 */
class BackupFolder internal constructor(
    private val resolver: () -> ContentResolver,
    // Asks for a uri's rows, as the content resolver does; tests give their own.
    private val query: (uri: Uri, columns: Array<String>) -> Cursor?,
) {
    @Inject
    constructor(@ApplicationContext appContext: Context) : this(
        resolver = { appContext.contentResolver },
        query = { uri, columns -> appContext.contentResolver.query(uri, columns, null, null, null) },
    )

    /** Keeps the access to [folder] the person just gave, which otherwise ends when the phone restarts. */
    fun keepAccess(folder: Uri) = resolver().takePersistableUriPermission(folder, ReadAndWrite)

    /** Gives the access to [folder] back; an access already gone is no failure. */
    fun giveBackAccess(folder: Uri) {
        try {
            resolver().releasePersistableUriPermission(folder, ReadAndWrite)
        } catch (e: SecurityException) {
            Timber.w(e, "The folder's access was already gone")
        }
    }

    /**
     * [folder]'s name as the person knows it: on the phone or a card, the folders that lead to it
     * ("Documents, Nivy backups"); in another app, its own.
     */
    fun name(folder: Uri): String {
        val id = DocumentsContract.getTreeDocumentId(folder)
        // "primary:Documents/Nivy backups"; nothing after the colon is the whole card.
        val path = if (folder.authority == PhoneStorage) id.substringAfter(':') else ""
        return path.split('/').filter { it.isNotEmpty() }.joinToString(", ")
            .ifEmpty { currentName(folder.document()) ?: id }
    }

    /** Makes an empty zip called [name] in [folder]; Android numbers a name that's taken. */
    fun newZip(folder: Uri, name: String): Uri =
        DocumentsContract.createDocument(resolver(), folder.document(), "application/zip", name)
            ?: throw FileNotFoundException("The folder gave no file to write")

    /** What [document], a file in the folder or the folder itself, is called now; null when it's gone. */
    fun currentName(document: Uri): String? = query(document, arrayOf(Document.COLUMN_DISPLAY_NAME))
        ?.use { row -> if (row.moveToFirst()) row.getString(0) else null }

    fun delete(file: Uri) {
        DocumentsContract.deleteDocument(resolver(), file)
    }

    // The folder itself, as reached through the access to it.
    private fun Uri.document(): Uri =
        DocumentsContract.buildDocumentUriUsingTree(this, DocumentsContract.getTreeDocumentId(this))

    private companion object {
        const val ReadAndWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        // Android's own provider of the phone's files and its cards'.
        const val PhoneStorage = "com.android.externalstorage.documents"
    }
}

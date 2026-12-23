package com.nivy.data.backup

import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileNotFoundException

/** An app that keeps files, as Android's own does: one folder, called [FolderName], and the files in it. */
class TestFolderProvider : DocumentsProvider() {
    override fun onCreate() = true

    override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(projection.orEmpty())

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        if (documentId != FolderId && documentId !in files(context!!)) throw FileNotFoundException(documentId)
        return rows(projection, listOf(documentId))
    }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?,
    ): Cursor = rows(projection, files(context!!))

    override fun isChildDocument(parentDocumentId: String, documentId: String) = parentDocumentId == FolderId

    // A name that's taken gets a number, as Android's own provider gives it.
    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        check(mimeType == MimeTypeMap.getSingleton().getMimeTypeFromExtension("zip")) { mimeType }
        val name = displayName.removeSuffix(".zip")
        val names = sequenceOf(displayName) + generateSequence(1) { it + 1 }.map { "$name ($it).zip" }
        return names.first { File(folder(context!!), it).createNewFile() }
    }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?,
    ): ParcelFileDescriptor =
        ParcelFileDescriptor.open(File(folder(context!!), documentId), ParcelFileDescriptor.parseMode(mode))

    override fun deleteDocument(documentId: String) {
        check(File(folder(context!!), documentId).delete()) { "No file $documentId" }
    }

    private fun rows(projection: Array<out String>?, documentIds: List<String>): Cursor {
        val columns = projection.orEmpty()
        return MatrixCursor(columns).apply {
            for (id in documentIds) {
                addRow(
                    columns.map { column ->
                        when (column) {
                            Document.COLUMN_DOCUMENT_ID -> id
                            Document.COLUMN_DISPLAY_NAME -> if (id == FolderId) FolderName else id
                            else -> null
                        }
                    }
                )
            }
        }
    }

    companion object {
        const val FolderName = "Nivy backups"
        private const val FolderId = "folder"

        /** The folder, as Android's own page gives it once picked. */
        val Folder: Uri = DocumentsContract.buildTreeDocumentUri("com.nivy.data.test.folder", FolderId)

        /** Where its files are. */
        fun folder(context: Context): File = File(context.filesDir, "test-folder").apply { mkdirs() }

        /** The names of the files in it. */
        fun files(context: Context): List<String> = folder(context).list().orEmpty().toList()
    }
}

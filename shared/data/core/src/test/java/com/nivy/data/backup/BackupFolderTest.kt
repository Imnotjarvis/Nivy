package com.nivy.data.backup

import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import com.nivy.data.backup.BackupFolder.BackupFile
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * The folder as Android's contract for documents reaches it: which uris Nivy asks about, and what it
 * reads in the answers. BackupFolderAndroidTest saves real files.
 */
class BackupFolderTest {
    // The rows the app that keeps the folder answers each uri with.
    private val answers = mutableMapOf<Uri, List<Map<String, String?>>>()
    private val backupFolder = BackupFolder(
        resolver = { error("Only asked for in BackupFolderAndroidTest") },
        query = { uri, columns ->
            answers[uri]?.let { rows ->
                MatrixCursor(columns).apply { rows.forEach { row -> addRow(columns.map { row[it] }) } }
            }
        },
    )

    @Test
    fun `a folder on the phone goes by the folders that lead to it`() {
        backupFolder.name(folder("primary:Documents/Nivy backups")) shouldBe "Documents, Nivy backups"
        backupFolder.name(folder("1A2B-3C4D:Backups")) shouldBe "Backups"
    }

    @Test
    fun `a whole card goes by its own name, and so does a folder in another app`() {
        // given
        val card = folder("1A2B-3C4D:")
        val cloud = folder("folder/42", authority = "org.cloud.documents")
        answers[document(card, "1A2B-3C4D:")] = listOf(mapOf(Name to "SD card"))
        answers[document(cloud, "folder/42")] = listOf(mapOf(Name to "Nivy"))

        // then
        backupFolder.name(card) shouldBe "SD card"
        backupFolder.name(cloud) shouldBe "Nivy"
    }

    @Test
    fun `an app that doesn't say a folder's name leaves its id`() {
        backupFolder.name(folder("folder-42", authority = "org.cloud.documents")) shouldBe "folder-42"
    }

    @Test
    fun `the files are read by name, each reached through the folder`() {
        // given
        answers[DocumentsContract.buildChildDocumentsUriUsingTree(Folder, FolderId)] = listOf(
            mapOf(Id to "$FolderId/a.zip", Name to "a.zip"),
            mapOf(Id to "$FolderId/b", Name to null),
        )

        // then
        backupFolder.files(Folder) shouldBe listOf(
            BackupFile("a.zip", document(Folder, "$FolderId/a.zip")),
            BackupFile("", document(Folder, "$FolderId/b")),
        )
    }

    @Test
    fun `a folder whose app gives no list has no files`() {
        backupFolder.files(Folder).shouldBeEmpty()
    }

    private companion object {
        const val Id = Document.COLUMN_DOCUMENT_ID
        const val Name = Document.COLUMN_DISPLAY_NAME
        const val FolderId = "primary:Documents/Nivy backups"
        val Folder = folder(FolderId)

        fun folder(id: String, authority: String = "com.android.externalstorage.documents"): Uri =
            DocumentsContract.buildTreeDocumentUri(authority, id)

        fun document(folder: Uri, id: String): Uri = "$folder/document/${Uri.encode(id)}".toUri()
    }
}

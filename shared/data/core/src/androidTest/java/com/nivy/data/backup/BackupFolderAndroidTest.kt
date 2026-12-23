package com.nivy.data.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nivy.data.backup.TestFolderProvider.Companion.Folder
import com.nivy.data.file.FileSystem
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The folder the weekly backups go to, through Android and an app that keeps files. */
@RunWith(AndroidJUnit4::class)
class BackupFolderAndroidTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val backupFolder = BackupFolder(context)

    @Before
    @After
    fun emptyTheFolder() {
        TestFolderProvider.folder(context).deleteRecursively()
    }

    @Test
    fun aZipSavedInTheFolderReadsBackAndCanBeDeleted() {
        // given
        val fileSystem = FileSystem(context)
        val data = File.createTempFile("data", ".json", context.cacheDir).apply { writeText("everything") }
        val unzipped = File(context.cacheDir, "unzipped-${System.nanoTime()}")

        // when
        val zip = backupFolder.newZip(Folder, "backup.zip")
        fileSystem.zip(zip, listOf(data))

        // then: in the folder, and whole
        TestFolderProvider.files(context) shouldBe listOf("backup.zip")
        backupFolder.currentName(zip) shouldBe "backup.zip"
        fileSystem.isZip(zip) shouldBe true
        fileSystem.unzip(zip, unzipped)
        File(unzipped, data.name).readText() shouldBe "everything"

        // when
        backupFolder.delete(zip)

        // then
        TestFolderProvider.files(context).shouldBeEmpty()
        backupFolder.currentName(zip) shouldBe null
    }

    @Test
    fun aNameThatIsTakenGetsAFileOfItsOwn() {
        // when
        backupFolder.newZip(Folder, "backup.zip")
        val second = backupFolder.newZip(Folder, "backup.zip")

        // then
        backupFolder.currentName(second) shouldBe "backup (1).zip"
        TestFolderProvider.files(context).shouldContainExactlyInAnyOrder("backup.zip", "backup (1).zip")
    }

    @Test
    fun anotherAppsFolderGoesByItsOwnName() {
        backupFolder.name(Folder) shouldBe TestFolderProvider.FolderName
    }

    @Test
    fun anAccessAlreadyGoneIsNoFailureToGiveBack() {
        backupFolder.giveBackAccess(Folder)
    }
}

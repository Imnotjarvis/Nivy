package com.nivy.data.backup

import android.net.Uri
import android.os.ParcelFileDescriptor
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.data.file.FileSystem
import com.nivy.data.testResource
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import io.kotest.matchers.string.shouldStartWith
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** A backup's file, saved and read as it is on a phone: a zip with the JSON in it, or the JSON itself. */
class BackupFileTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()

    @get:Rule
    val folder = TemporaryFolder()

    private val files = mutableMapOf<Uri, File>()
    private val fileSystem = FileSystem(
        openFile = { uri, mode ->
            val file = files.getValue(uri)
            val opened = if (mode == "r") FileInputStream(file).fd else FileOutputStream(file).fd
            mockk<ParcelFileDescriptor>(relaxUnitFun = true) { every { fileDescriptor } returns opened }
        },
    )

    @Test
    fun `a backup is saved as one JSON file in a zip, in UTF-16, and brings the same wallet back`() = runTest {
        // given
        val wallet = newBackupDataUseCase(fileSystem = fileSystem)
        wallet.importJson(testResource("backups/nivy-2026-11.json").readText())
        val saved = folder.newFile("backup.zip")

        // when
        wallet.exportToFile(uri(saved))

        // then: what every version has written and reads
        val text = wallet.generateJsonBackup()
        ZipFile(saved).use { zip ->
            val file = zip.entries().toList().single()
            file.name shouldMatch "data\\d+\\.json"
            zip.getInputStream(file).readBytes() shouldBe text.toByteArray(Charsets.UTF_16)
        }
        restoredFrom(saved) shouldBe text
    }

    @Test
    fun `a backup comes back from a zip made again, or from its JSON alone`() = runTest {
        // given
        val text = newBackupDataUseCase().run {
            importJson(testResource("backups/nivy-2026-11.json").readText())
            generateJsonBackup()
        }

        listOf(
            zip("data4086820307978379591.json" to text),
            // As a Mac zips it, beside what the Mac keeps of it.
            zip("data1.json" to text, "__MACOSX/" to "", "__MACOSX/._data1.json" to "Mac"),
            zip("./Backup.JSON" to text),
            zip("old/data2.json" to "{}", "photo.jpg" to "JPG", "data1.json" to text),
            file(text),
        ).forEachIndexed { index, file ->
            // when, then
            withClue("File $index") { restoredFrom(file) shouldBe text }
        }
    }

    @Test
    fun `a zip's file that would land outside its folder does nothing, and the backup beside it comes back`() =
        runTest {
            // given
            val text = newBackupDataUseCase().generateJsonBackup()

            listOf("../data2.json", "old/../../data2.json", "/data2.json").forEach { name ->
                // when, then
                withClue(name) { restoredFrom(zip(name to "{}", "data1.json" to text)) shouldBe text }
            }
            File(folder.root.parentFile, "data2.json").exists() shouldBe false
        }

    @Test
    fun `a zip that isn't a backup says why`() = runTest {
        val backup = zip("data1.json" to testResource("backups/nivy-2026-11.json").readText())

        errorOf(file("PK, and no zip after all", Charsets.UTF_8)) shouldBe "Couldn't unzip"
        errorOf(zip("photo.jpg" to "JPG")) shouldBe NotOneJson
        errorOf(zip("old/data1.json" to "{}")) shouldBe NotOneJson
        errorOf(zip("data1.json" to "{}", "data2.json" to "{}")) shouldBe NotOneJson
        errorOf(backup.apply { writeBytes(readBytes().copyOf(length().toInt() / 2)) }) shouldBe
            "Unexpected end of ZLIB input stream"
        errorOf(zip("data1.json" to "Date,Amount")) shouldStartWith "Unexpected JSON token at offset 0"
        errorOf(file("Date,Amount")) shouldStartWith "Unexpected JSON token at offset 0"
    }

    @Test
    fun `a zip with more than 256 MB in it is refused, whatever it's in`() = runTest {
        // given: a file the import doesn't read, and the one it would
        listOf("films/holiday.mp4", "data1.json").forEach { name ->
            // when, then
            errorOf(bigZip(name to 257, "data2.json" to 1)) shouldBe "Zip inflates past the 256 MB limit: $name"
        }
    }

    // The backup an empty wallet makes once [file] is restored in it.
    private suspend fun restoredFrom(file: File): String = newBackupDataUseCase(fileSystem = fileSystem).run {
        importBackupFile(uri(file), onProgress = {}).error shouldBe null
        generateJsonBackup()
    }

    private suspend fun errorOf(file: File): String? =
        newBackupDataUseCase(fileSystem = fileSystem).importBackupFile(uri(file), onProgress = {}).error

    private fun uri(file: File): Uri = mockk<Uri>().also { files[it] = file }

    private fun file(text: String, charset: Charset = Charsets.UTF_16): File =
        folder.newFile().apply { writeText(text, charset) }

    private fun zip(vararg entries: Pair<String, String>): File = folder.newFile().also { file ->
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_16))
            }
        }
    }

    // Files of so many MB of zeros each, which zip to a few hundred KB.
    private fun bigZip(vararg megabytes: Pair<String, Int>): File = folder.newFile().also { file ->
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            megabytes.forEach { (name, size) ->
                zip.putNextEntry(ZipEntry(name))
                repeat(size) { zip.write(ByteArray(1024 * 1024)) }
            }
        }
    }

    private companion object {
        const val NotOneJson = "Didn't unzip exactly one file."
    }
}

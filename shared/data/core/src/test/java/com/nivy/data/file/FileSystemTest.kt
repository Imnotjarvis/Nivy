package com.nivy.data.file

import android.net.Uri
import android.os.ParcelFileDescriptor
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import org.junit.Test
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream

class FileSystemTest {
    private val uri = mockk<Uri>()

    // A provider that gives no file for the uri: the document is gone, or the provider refuses.
    private val fileSystem = FileSystem(openFile = { _, _ -> null })

    @Test
    fun `a write the provider gives no file for fails, as not found`() {
        fileSystem.writeToFile(uri, "data").leftOrNull().shouldBeInstanceOf<FileSystem.Failure.FileNotFound>()
    }

    @Test
    fun `a file is written in UTF-16, which the CSV import tells from UTF-8 by its empty characters`() {
        // given
        val file = File.createTempFile("export", ".csv")
        FileOutputStream(file).use { stream ->
            val descriptor = mockk<ParcelFileDescriptor>(relaxUnitFun = true) {
                every { fileDescriptor } returns stream.fd
            }

            // when
            FileSystem(openFile = { _, _ -> descriptor }).writeToFile(uri, "Date,Amount")
        }

        // then
        file.readText(Charsets.UTF_16) shouldBe "Date,Amount"
        file.readText(Charsets.UTF_8).contains('\u0000') shouldBe true
    }

    @Test
    fun `a read the provider gives no file for fails, as not found`() {
        fileSystem.read(uri).leftOrNull().shouldBeInstanceOf<FileSystem.Failure.FileNotFound>()
    }

    @Test
    fun `a copy the provider gives no file for fails, as not found, and writes nothing`() {
        val copy = File.createTempFile("copy", ".db").apply { delete() }

        shouldThrow<FileNotFoundException> { fileSystem.copy(uri, copy) }
        copy.exists() shouldBe false
    }
}

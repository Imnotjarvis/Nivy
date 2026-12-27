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
import java.io.IOException

class FileSystemTest {
    private val uri = mockk<Uri>()

    // A provider that gives no file for the uri: the document is gone, or the provider refuses.
    private val fileSystem = FileSystem(openFile = { _, _ -> null })

    @Test
    fun `a write the provider gives no file for fails, as not found`() {
        fileSystem.writeToFile(uri, "data").leftOrNull().shouldBeInstanceOf<FileNotFoundException>()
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
    fun `a CSV or a backup saved over an older file takes the place of all of it`() {
        // given
        val modes = mutableListOf<String>()
        val files = FileSystem(
            openFile = { _, mode ->
                modes += mode
                null
            }
        )

        // when
        files.writeToFile(uri, "Date,Amount")
        shouldThrow<IOException> { files.zip(uri, emptyList()) }

        // then: cut to nothing first
        modes shouldBe listOf("wt", "wt")
    }

    @Test
    fun `a read the provider gives no file for fails, as not found`() {
        fileSystem.read(uri).leftOrNull().shouldBeInstanceOf<FileNotFoundException>()
    }

    @Test
    fun `a copy the provider gives no file for fails, as not found, and writes nothing`() {
        val copy = File.createTempFile("copy", ".db").apply { delete() }

        shouldThrow<FileNotFoundException> { fileSystem.copy(uri, copy) }
        copy.exists() shouldBe false
    }

    @Test
    fun `only a file with nothing in it is deleted, not one that has something or doesn't say`() {
        sizesDeleted(0, 1, -1) shouldBe listOf(0L)
    }

    @Test
    fun `an empty file the provider doesn't delete, or doesn't give, is left`() {
        // when
        fileSystem.deleteIfEmpty(uri)
        FileSystem(openFile = { _, _ -> sized(0) }, deleteFile = { throw FileNotFoundException() }).deleteIfEmpty(uri)
        FileSystem(openFile = { _, _ -> sized(0) }, deleteFile = { throw SecurityException() }).deleteIfEmpty(uri)

        // then: none of them throws
    }

    // Which files, by the size the provider gives for each, are deleted.
    private fun sizesDeleted(vararg sizes: Long): List<Long> = sizes.filter { size ->
        var deleted = false
        FileSystem(openFile = { _, _ -> sized(size) }, deleteFile = { deleted = true }).deleteIfEmpty(uri)
        deleted
    }

    private fun sized(size: Long) = mockk<ParcelFileDescriptor>(relaxUnitFun = true) {
        every { statSize } returns size
    }
}

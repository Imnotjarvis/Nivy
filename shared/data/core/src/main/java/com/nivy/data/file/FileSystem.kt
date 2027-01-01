package com.nivy.data.file

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import arrow.core.Either
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.Reader
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject

class FileSystem internal constructor(
    // Opens the uri's file in a mode, as the content resolver does; tests give their own.
    private val openFile: (uri: Uri, mode: String) -> ParcelFileDescriptor?,
    // Deletes it, as the app that keeps it does.
    private val deleteFile: (uri: Uri) -> Unit = {},
) {
    @Inject
    constructor(@ApplicationContext appContext: Context) : this(
        openFile = { uri, mode -> appContext.contentResolver.openFileDescriptor(uri, mode) },
        deleteFile = { uri -> DocumentsContract.deleteDocument(appContext.contentResolver, uri) },
    )

    // Whatever fails, the caller gets the exception as a value rather than thrown, and it's logged.
    @Suppress("TooGenericExceptionCaught")
    fun writeToFile(uri: Uri, content: String): Either<Exception, Unit> = try {
        write(uri) { file -> file.writer(charset = Charsets.UTF_16).use { it.write(content) } }
        Either.Right(Unit)
    } catch (e: Exception) {
        Timber.e(e, "Writing the file failed")
        Either.Left(e)
    }

    // Whatever fails, the caller gets the exception as a value rather than thrown, and it's logged.
    @Suppress("TooGenericExceptionCaught")
    fun read(
        uri: Uri,
        charset: Charset = Charsets.UTF_8
    ): Either<Exception, String> = try {
        Either.Right(read(uri) { it.reader(charset).readUpToLimit() })
    } catch (e: Exception) {
        Timber.e(e, "Reading the file failed")
        Either.Left(e)
    }

    /** Saves [text] as a zip with one file in it, called [name]. @throws IOException when it can't be written. */
    fun writeZip(uri: Uri, name: String, text: String) = write(uri) { file ->
        ZipOutputStream(BufferedOutputStream(file)).use {
            it.putNextEntry(ZipEntry(name))
            it.write(text.toByteArray(Charsets.UTF_16))
        }
    }

    /**
     * The text of the one .json in the uri's zip, which [writeZip] saved. What's in the zip's own folders doesn't
     * count: a Mac adds one. Nothing is written, so it doesn't matter where an entry says it goes.
     * @throws IOException when it can't be read or isn't a backup's.
     */
    fun readZip(uri: Uri): String {
        // First without keeping any of it: what isn't a backup is refused before it fills the phone's memory.
        val backups = readZip(uri) { _, entries ->
            entries.ifEmpty { throw IOException("Couldn't unzip") }.count { it.isTopLevelJson() }
        }
        if (backups != 1) throw IOException("Didn't unzip exactly one file.")
        return readZip(uri) { zip, entries ->
            entries.first { it.isTopLevelJson() }
            zip.reader(Charsets.UTF_16).readText()
        }
    }

    private fun <T> readZip(uri: Uri, read: (BackupZip, entries: Sequence<ZipEntry>) -> T): T = read(uri) { file ->
        BackupZip(file).use { zip -> read(zip, generateSequence { zip.nextEntry }) }
    }

    private fun ZipEntry.isTopLevelJson(): Boolean {
        val file = File(name).normalize()
        return !isDirectory && file.parent == null && file.extension.equals("json", ignoreCase = true)
    }

    /** Copies the uri's file into [file]. @throws IOException when it can't be read or written. */
    fun copy(uri: Uri, file: File) {
        read(uri) { input -> FileOutputStream(file).use(input::copyTo) }
    }

    /**
     * Deletes the uri's file when there's nothing in it: one just made, that nothing was written to. One
     * with something in it stays, and so does one whose size or deletion its provider refuses.
     */
    // Whatever fails, the file is left where it is, and that's logged.
    @Suppress("TooGenericExceptionCaught")
    fun deleteIfEmpty(uri: Uri) {
        try {
            if (descriptor(uri, mode = "r").use { it.statSize } == 0L) deleteFile(uri)
        } catch (e: Exception) {
            Timber.w(e, "The empty file wasn't deleted")
        }
    }

    /** Whether the uri's file starts as a zip archive does; false when it can't be read. */
    fun isZip(uri: Uri): Boolean = try {
        read(uri) { input ->
            val start = ByteArray(ZipSignature.size)
            input.read(start) == start.size && start.contentEquals(ZipSignature)
        }
    } catch (e: IOException) {
        Timber.w(e, "Couldn't read the file's start")
        false
    }

    private fun <T> read(uri: Uri, read: (FileInputStream) -> T): T =
        descriptor(uri, mode = "r").use { FileInputStream(it.fileDescriptor).use(read) }

    private fun write(uri: Uri, write: (FileOutputStream) -> Unit) =
        descriptor(uri, mode = Replace).use { FileOutputStream(it.fileDescriptor).use(write) }

    // The provider can give no file at all for the uri: that's a file not found, not a success.
    private fun descriptor(uri: Uri, mode: String): ParcelFileDescriptor =
        openFile(uri, mode) ?: throw FileNotFoundException("The provider gave no file to open")

    // Counted as it's read: a provider may not say how long its file is, and one without lines is one long line.
    private fun Reader.readUpToLimit(): String = buildString {
        val part = CharArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = read(part)
            if (read < 0) break
            if (length + read > MaxCharacters) throw IOException("The file is longer than 32 million characters")
            append(part, 0, read)
        }
    }

    private companion object {
        // Every zip archive starts with "PK".
        val ZipSignature = byteArrayOf(0x50, 0x4B)

        // With "w" alone, what an older and longer file at the uri has past the new content would stay in it.
        const val Replace = "wt"

        // Any file on the phone can be picked, and a film read whole would take more memory than the app has. A
        // backup of 100,000 transactions is about this long.
        const val MaxCharacters = 32_000_000
    }
}

/** A zip of which at most [MaxMegabytes] come out, whatever it says of its files' sizes: a backup has a few. */
private class BackupZip(file: InputStream) : ZipInputStream(BufferedInputStream(file)) {
    private var bytesLeft = MaxMegabytes * 1024L * 1024
    private var name = ""

    override fun getNextEntry(): ZipEntry? = super.getNextEntry()?.also { name = it.name }

    // The files passed over come through here too.
    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also {
        if (it > 0) bytesLeft -= it
        if (bytesLeft < 0) throw IOException("Zip inflates past the $MaxMegabytes MB limit: $name")
    }

    private companion object {
        const val MaxMegabytes = 256
    }
}

package com.nivy.paymentreader

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/**
 * What reads notifications can't send or keep them: none of the module's compiled classes names a
 * way online, out of the app or onto the disk. Its only way out is the content provider it calls,
 * Nivy's own.
 */
class StaysOfflineTest {

    @Test
    fun `no class of it names a way online, out of the app or onto the disk`() {
        val classes = classes()

        classes.keys.filter { it.endsWith("PaymentListener.class") }.shouldNotBeEmpty()
        classes.flatMap { (name, code) -> WaysOut.findAll(code).map { "$name: ${it.value}" } }
            .distinct()
            .shouldBeEmpty()
    }

    // By name, each as text: the names a class uses are in it as they are.
    private fun classes(): Map<String, String> {
        val location = PaymentListener::class.java.protectionDomain?.codeSource?.location.shouldNotBeNull()
        val place = File(location.toURI())
        val files = if (place.isDirectory) {
            place.walk().filter(File::isFile).associate { it.path to it.readBytes() }
        } else {
            ZipFile(place).use { jar ->
                jar.entries().asSequence().associate { it.name to jar.getInputStream(it).readBytes() }
            }
        }
        return files.filterKeys { it.endsWith(".class") }.mapValues { (_, bytes) -> String(bytes, Charsets.ISO_8859_1) }
    }

    private companion object {
        val WaysOut = listOf(
            // Online.
            "java/net/", "javax/net/", "java/nio/channels/", """android/net/(?!Uri\b)""", "android/webkit/",
            "io/ktor/", "okhttp3/", "android/app/DownloadManager", "android/system/", "android/bluetooth/",
            "android/telephony/",
            // To another app, or to a program.
            "android/content/Intent", "android/content/Clip", "android/content/ContentValues",
            "java/lang/ProcessBuilder", """java/lang/Runtime\b""",
            // Onto the disk, or into a log.
            "java/io/", "java/nio/file/", "android/os/ParcelFileDescriptor", "android/content/SharedPreferences",
            "android/database/sqlite/", "androidx/", "android/util/Log", "java/util/logging/", "timber/",
            // Whatever the code doesn't name.
            "java/lang/reflect/", "java/lang/ClassLoader", """\bforName\b""", "dalvik/system/",
        ).joinToString("|").toRegex()
    }
}

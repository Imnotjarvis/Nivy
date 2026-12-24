package com.nivy.data.backup

import android.content.Context
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.data.testResource
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.text.DecimalFormat
import java.util.Locale

/**
 * The numbers in a backup are plain ones, with a dot, whatever the phone's language writes: the file is
 * read on another phone, and by other versions of the app.
 */
class BackupNumbersTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()

    @get:Rule
    val cache = TemporaryFolder()

    // The app's cache directory is the temporary folder.
    override val context = mockk<Context>(relaxed = true) { every { cacheDir } answers { cache.root } }

    private val defaultLocale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(defaultLocale)

    @Test
    fun `a backup is the same to the last character whatever the phone's language`() = runTest {
        // given
        val file = backupOfAwkwardNumbers()
        val made = importedAndExported(file, phone = Locale.US)
        amountsIn(made).sorted() shouldBe amountsIn(file).sorted()
        made.contains(""""buckets_salary":"1234567.89"""") shouldBe true

        for (language in OtherLanguages) {
            withClue(language) {
                // when
                val madeHere = importedAndExported(file, phone = language)

                // then: the language writes numbers its own way, and the file doesn't
                DecimalFormat("#,##0.00").format(1_234.5) shouldNotBe "1,234.50"
                madeHere shouldBe made
            }
        }
    }

    @Test
    fun `a backup made on a phone in one language is restored whole on a phone in another`() = runTest {
        // given
        val file = backupOfAwkwardNumbers()
        val languages = OtherLanguages + Locale.US

        languages.forEachIndexed { index, language ->
            val next = languages[(index + 1) % languages.size]
            withClue("From a phone in $language to one in $next") {
                // when
                val made = importedAndExported(file, phone = language)
                val restored = importedAndExported(made, phone = next)

                // then
                restored shouldBe made
                amountsIn(restored).sorted() shouldBe amountsIn(file).sorted()
            }
        }
    }

    // The backup a new wallet makes of [backup], on a phone in the language [phone].
    private suspend fun importedAndExported(backup: String, phone: Locale): String {
        Locale.setDefault(phone)
        return newBackupDataUseCase().run {
            importJson(backup)
            generateJsonBackup()
        }
    }

    // The test backup with each amount, in turn, one that's easily lost on the way: past a million, with
    // every digit a number holds, or so small that it's written with an exponent.
    private fun backupOfAwkwardNumbers(): String {
        var next = 0
        return testResource("backups/nivy-2026-11.json").readText()
            .replace(Amount) { """"amount": ${AwkwardNumbers[next++ % AwkwardNumbers.size]}""" }
            .replace(""""buckets_salary": "2000.0"""", """"buckets_salary": "1234567.89"""")
    }

    private fun amountsIn(backup: String): List<String> = Amount.findAll(backup).map { it.groupValues[1] }.toList()
}

private val Amount = Regex(""""amount": *([-0-9.E]+)""")

private val AwkwardNumbers = listOf("1234567.89", "0.30000000000000004", "9.99E-10")

// Languages with a decimal comma, with thousands apart by a dot or a space, and with digits of their own.
private val OtherLanguages = listOf("it", "de", "sv", "ar-EG", "fr-CH").map(Locale::forLanguageTag)

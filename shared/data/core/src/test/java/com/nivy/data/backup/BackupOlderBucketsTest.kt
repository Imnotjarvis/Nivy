package com.nivy.data.backup

import android.content.Context
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.YearMonth

/** Backups made before the buckets' newer settings, or with one of them damaged, as they come back. */
class BackupOlderBucketsTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()

    @get:Rule
    val cache = TemporaryFolder()

    // The app's cache directory is the temporary folder.
    override val context = mockk<Context>(relaxed = true) { every { cacheDir } answers { cache.root } }

    // The settings here, which each test sets before restoring.
    private val appPreferences = AppPreferences(InMemoryPreferencesDataStore())

    @Test
    fun `a backup from before the newer buckets' settings brings back a fixed salary, no carry-over, no share`() =
        runTest {
            // given: a backup with its salary and 300 set aside, and none of the newer keys
            appPreferences.setBuckets(
                salary = 2_000.0,
                setAside = 400.0,
                share = 0.2,
                fromIncome = true,
                carrySince = YearMonth.of(2026, 6),
            )
            val backupJson = """
                {
                    "settings": [{"theme": "AUTO", "currency": "EUR", "bufferAmount": 300.0, "name": ""}],
                    "sharedPrefs": {"buckets_salary": "2500.0"}
                }
            """.trimIndent()

            // when
            newBackupDataUseCase(appPreferences = appPreferences).importJson(backupJson)

            // then
            appPreferences.salary() shouldBe 2_500.0
            appPreferences.salaryFromIncome() shouldBe false
            appPreferences.carrySince() shouldBe null
            appPreferences.setAsideShare() shouldBe null
            appPreferences.settings()?.bufferAmount shouldBe 300.0
        }

    @Test
    fun `a backup whose salary from income is neither true nor false brings back a fixed salary`() = runTest {
        // given
        appPreferences.setBuckets(salary = 2_000.0, setAside = 400.0, share = 0.2, fromIncome = true)
        val backupJson = """{"sharedPrefs": {"buckets_salary": "2500.0", "buckets_salary_from_income": "maybe"}}"""

        // when
        newBackupDataUseCase(appPreferences = appPreferences).importJson(backupJson)

        // then
        appPreferences.salary() shouldBe 2_500.0
        appPreferences.salaryFromIncome() shouldBe false
    }
}

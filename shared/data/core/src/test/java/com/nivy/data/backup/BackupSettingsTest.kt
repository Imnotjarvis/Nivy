package com.nivy.data.backup

import android.content.Context
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import io.kotest.matchers.maps.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

class BackupSettingsTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()

    @get:Rule
    val cache = TemporaryFolder()

    override val context = mockk<Context>(relaxed = true) { every { cacheDir } answers { cache.root } }

    private val dataStore = InMemoryPreferencesDataStore()
    private val settings = BackupSettings(dataStore)

    private suspend fun turnOn() = settings.turnWeeklyOn(On)

    @Test
    fun `before the first backup, the weekly one is off and there's no last one`() = runTest {
        settings.weekly.first() shouldBe null
        settings.lastBackupAt.first() shouldBe null
    }

    @Test
    fun `the weekly backup is on from its first one, which is the last backup`() = runTest {
        // when
        turnOn()

        // then
        settings.weekly.first() shouldBe On
        settings.lastBackupAt.first() shouldBe Dec13
    }

    @Test
    fun `one that couldn't be saved is remembered until one is`() = runTest {
        // given
        turnOn()

        // when
        settings.weeklyFailed()

        // then: it's still the one before that was saved last
        settings.weekly.first()!!.failed shouldBe true
        settings.weekly.first()!!.savedAt shouldBe Dec13
        settings.lastBackupAt.first() shouldBe Dec13

        // when
        settings.weeklySaved(at = Dec21, files = listOf("content://folder/1", "content://folder/2"))

        // then
        settings.weekly.first() shouldBe
            On.copy(savedAt = Dec21, files = listOf("content://folder/1", "content://folder/2"))
        settings.lastBackupAt.first() shouldBe Dec21
    }

    @Test
    fun `one that was started is unfinished until it's saved`() = runTest {
        // given
        turnOn()
        settings.unfinishedWeekly() shouldBe null

        // when
        settings.weeklyStarted("content://folder/2")

        // then
        settings.unfinishedWeekly() shouldBe "content://folder/2"

        // when
        settings.weeklySaved(at = Dec21, files = listOf("content://folder/1", "content://folder/2"))

        // then
        settings.unfinishedWeekly() shouldBe null
    }

    @Test
    fun `one made by hand is the last backup, and leaves the weekly one as it was`() = runTest {
        // given
        turnOn()

        // when
        settings.savedByHand(at = Dec21)

        // then
        settings.lastBackupAt.first() shouldBe Dec21
        settings.weekly.first()!!.savedAt shouldBe Dec13
    }

    @Test
    fun `turned off, only when the last backup was saved stays`() = runTest {
        // given
        turnOn()
        settings.weeklyStarted("content://folder/2")
        settings.weeklyFailed()

        // when
        settings.turnWeeklyOff()

        // then
        settings.weekly.first() shouldBe null
        settings.lastBackupAt.first() shouldBe Dec13
        dataStore.data.first().asMap() shouldHaveSize 1
    }

    @Test
    fun `turned off while one was being saved, it stays off`() = runTest {
        // given
        turnOn()
        settings.turnWeeklyOff()

        // when
        settings.weeklySaved(at = Dec21, files = listOf("content://folder/2"))
        settings.weeklyFailed()

        // then
        settings.weekly.first() shouldBe null
        dataStore.data.first().asMap() shouldHaveSize 1
    }

    @Test
    fun `a backup carries none of it, as the folder is this phone's`() = runTest {
        // given
        turnOn()
        settings.weeklyStarted("content://folder/2")
        settings.weeklyFailed()
        val kept = dataStore.data.first().asMap()
        kept shouldHaveSize 7

        // when
        val backup = newBackupDataUseCase(appPreferences = AppPreferences(dataStore)).generateJsonBackup()

        // then
        kept.keys.forEach { backup shouldNotContain it.name }
        backup shouldNotContain "content://folder"
    }

    private companion object {
        val Dec13: Instant = Instant.parse("2026-12-13T09:00:00Z")
        val Dec21: Instant = Instant.parse("2026-12-21T09:00:00Z")
        val On = WeeklyBackup(
            folder = "content://folder",
            folderName = "Documents, Nivy",
            savedAt = Dec13,
            files = listOf("content://folder/1"),
        )
    }
}

package com.nivy.domain.usecase.backup

import android.net.Uri
import androidx.core.net.toUri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.backup.BackupDataUseCase
import com.nivy.data.backup.BackupFolder
import com.nivy.data.backup.BackupFolder.BackupFile
import com.nivy.data.backup.BackupSettings
import com.nivy.data.backup.WeeklyBackup
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime

class WeeklyBackupUseCaseTest {
    @get:Rule
    val temporary = TemporaryFolder()

    // What's in the folder, by name, and whether Nivy may still get in.
    private val inFolder = mutableListOf<String>()
    private var access = false
    private val backupFolder = mockk<BackupFolder> {
        every { keepAccess(Folder) } answers { access = true }
        every { giveBackAccess(Folder) } answers { access = false }
        every { name(Folder) } returns "Documents, Nivy"
        every { newZip(Folder, any()) } answers {
            if (!access) throw SecurityException("No access")
            inFolder += secondArg<String>()
            file(secondArg())
        }
        every { files(Folder) } answers { inFolder.map { BackupFile(it, file(it)) } }
        every { delete(any()) } answers { inFolder.removeAll { file(it) == firstArg<Uri>() } }
    }

    private var export: () -> Unit = {}
    private val backupDataUseCase = mockk<BackupDataUseCase> {
        coEvery { exportToFile(any()) } answers { export() }
    }
    private val settings by lazy {
        BackupSettings(
            PreferenceDataStoreFactory.create(produceFile = { File(temporary.root, "settings.preferences_pb") })
        )
    }
    private val scheduler = mockk<WeeklyBackupScheduler>(relaxed = true)

    private fun at(now: String) = WeeklyBackupUseCase(
        backupDataUseCase = backupDataUseCase,
        backupFolder = backupFolder,
        backupSettings = settings,
        scheduler = scheduler,
        timeProvider = FixedTimeProvider(LocalDateTime.parse(now)),
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `turned on, it saves its first backup at once and looks every day from then on`() = runTest {
        // when
        at("2026-12-13T09:05:00").turnOn(Folder) shouldBe true

        // then
        inFolder shouldBe listOf("NivyWeeklyBackup_20261213-0905.zip")
        settings.weekly.first() shouldBe
            WeeklyBackup("$Folder", "Documents, Nivy", savedAt = Instant.parse("2026-12-13T09:05:00Z"))
        access shouldBe true
        verify(exactly = 1) { scheduler.schedule() }
    }

    @Test
    fun `a folder that doesn't take the first backup leaves it off, with no half backup there`() = runTest {
        // given
        export = { throw IOException("No space left on device") }

        // when
        at("2026-12-13T09:05:00").turnOn(Folder) shouldBe false

        // then
        inFolder.shouldBeEmpty()
        settings.weekly.first() shouldBe null
        settings.lastBackupAt.first() shouldBe null
        access shouldBe false
        verify(exactly = 0) { scheduler.schedule() }
    }

    @Test
    fun `the next one comes a week later, by the day, even earlier in it`() = runTest {
        // given
        at("2026-12-13T09:05:00").turnOn(Folder)

        // when: the day before, late
        at("2026-12-19T23:59:00").saveIfDue()

        // then
        inFolder.size shouldBe 1

        // when
        at("2026-12-20T07:00:00").saveIfDue()

        // then
        inFolder shouldBe listOf("NivyWeeklyBackup_20261213-0905.zip", "NivyWeeklyBackup_20261220-0700.zip")
        settings.lastBackupAt.first() shouldBe Instant.parse("2026-12-20T07:00:00Z")
    }

    @Test
    fun `the last five stay, and what else is in the folder isn't touched`() = runTest {
        // given
        val others = listOf("NivyBackup_20200101-0900.zip", "NivyWeeklyBackup_notes.txt", "holiday.jpg")
        inFolder += others
        at("2026-10-25T09:00:00").turnOn(Folder)

        // when: seven more
        listOf("2026-11-01", "2026-11-08", "2026-11-15", "2026-11-22", "2026-11-29", "2026-12-06", "2026-12-13")
            .forEach { at("${it}T09:00:00").saveIfDue() }

        // then
        inFolder shouldContainExactlyInAnyOrder others + listOf(
            "NivyWeeklyBackup_20261115-0900.zip",
            "NivyWeeklyBackup_20261122-0900.zip",
            "NivyWeeklyBackup_20261129-0900.zip",
            "NivyWeeklyBackup_20261206-0900.zip",
            "NivyWeeklyBackup_20261213-0900.zip",
        )
    }

    @Test
    fun `the new one stays among older ones a wrong clock dated later`() = runTest {
        // given
        inFolder += (1..6).map { "NivyWeeklyBackup_2030010$it-0900.zip" }

        // when
        at("2026-12-13T09:05:00").turnOn(Folder)

        // then
        inFolder shouldContainExactlyInAnyOrder
            (3..6).map { "NivyWeeklyBackup_2030010$it-0900.zip" } + "NivyWeeklyBackup_20261213-0905.zip"
    }

    @Test
    fun `old ones that can't be deleted don't make the new one a failure`() = runTest {
        // given
        every { backupFolder.files(Folder) } throws UnsupportedOperationException("No list")

        // then
        at("2026-12-13T09:05:00").turnOn(Folder) shouldBe true
    }

    @Test
    fun `one that can't be saved is tried again the next day`() = runTest {
        // given
        at("2026-12-13T09:05:00").turnOn(Folder)
        access = false

        // when
        at("2026-12-20T09:05:00").saveIfDue()

        // then
        settings.weekly.first()!!.failed shouldBe true
        settings.lastBackupAt.first() shouldBe Instant.parse("2026-12-13T09:05:00Z")

        // when
        access = true
        at("2026-12-21T09:05:00").saveIfDue()

        // then
        settings.weekly.first()!!.failed shouldBe false
        inFolder shouldBe listOf("NivyWeeklyBackup_20261213-0905.zip", "NivyWeeklyBackup_20261221-0905.zip")
    }

    @Test
    fun `cut short, it leaves no half backup, and isn't a failure`() = runTest {
        // given
        at("2026-12-13T09:05:00").turnOn(Folder)
        export = { throw CancellationException("Stopped") }

        // when
        shouldThrow<CancellationException> { at("2026-12-20T09:05:00").saveIfDue() }

        // then
        inFolder shouldBe listOf("NivyWeeklyBackup_20261213-0905.zip")
        settings.weekly.first()!!.failed shouldBe false
    }

    @Test
    fun `saved while the phone's clock was years ahead, the next one doesn't wait for that day`() = runTest {
        // given
        at("2030-01-01T09:00:00").turnOn(Folder)

        // when
        at("2026-12-13T09:05:00").saveIfDue()

        // then
        settings.weekly.first()!!.savedAt shouldBe Instant.parse("2026-12-13T09:05:00Z")
    }

    @Test
    fun `a time zone where it's still the day before brings no other one`() = runTest {
        // given
        at("2026-12-13T00:30:00").turnOn(Folder)

        // when
        at("2026-12-12T16:30:00").saveIfDue()

        // then
        inFolder.size shouldBe 1
    }

    @Test
    fun `turned off, it saves no more, gives the folder back and leaves the backups there`() = runTest {
        // given
        at("2026-12-13T09:05:00").turnOn(Folder)

        // when
        at("2026-12-14T09:05:00").turnOff()
        at("2026-12-20T09:05:00").saveIfDue()

        // then
        inFolder shouldBe listOf("NivyWeeklyBackup_20261213-0905.zip")
        access shouldBe false
        verify { scheduler.cancel() }
    }

    @Test
    fun `as the app starts, it's scheduled only while it's on`() = runTest {
        // when
        at("2026-12-13T09:05:00").keepScheduled()

        // then
        verify(exactly = 0) { scheduler.schedule() }

        // when
        at("2026-12-13T09:05:00").turnOn(Folder)
        at("2026-12-14T09:05:00").keepScheduled()

        // then
        verify(exactly = 2) { scheduler.schedule() }
    }

    private companion object {
        val Folder: Uri =
            "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FNivy".toUri()

        fun file(name: String): Uri = "$Folder/document/${Uri.encode(name)}".toUri()
    }
}

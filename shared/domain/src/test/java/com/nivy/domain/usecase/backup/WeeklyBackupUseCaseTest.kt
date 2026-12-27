package com.nivy.domain.usecase.backup

import android.net.Uri
import androidx.core.net.toUri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.backup.BackupDataUseCase
import com.nivy.data.backup.BackupFolder
import com.nivy.data.backup.BackupSettings
import com.nivy.data.backup.WeeklyBackup
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

class WeeklyBackupUseCaseTest {
    @get:Rule
    val temporary = TemporaryFolder()

    // What's in the folder, by name, as in Android's own provider, whose uris are the files' names; and
    // whether Nivy may still get in.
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
        every { currentName(any()) } answers { inFolder.find { file(it) == firstArg<Uri>() } }
        every { delete(any()) } answers {
            if (!access) throw SecurityException("No access")
            check(inFolder.removeAll { file(it) == firstArg<Uri>() }) { "No such file" }
        }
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
    private var now = LocalDateTime.parse("2026-12-13T09:05:00")
    private val clock = mockk<TimeProvider> {
        every { localNow() } answers { now }
        every { localDateNow() } answers { now.toLocalDate() }
        every { utcNow() } answers { now.toInstant(ZoneOffset.UTC) }
    }
    private val weeklyBackup by lazy { weeklyBackup(settings) }

    private fun weeklyBackup(settings: BackupSettings) = WeeklyBackupUseCase(
        backupDataUseCase = backupDataUseCase,
        backupFolder = backupFolder,
        backupSettings = settings,
        scheduler = scheduler,
        timeProvider = clock,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    private fun at(now: String) = weeklyBackup.also { this.now = LocalDateTime.parse(now) }

    @Test
    fun `turned on, it saves its first backup at once and looks every day from then on`() = runTest {
        // when
        at("2026-12-13T09:05:00").turnOn(Folder) shouldBe true

        // then
        inFolder shouldBe listOf("NivyWeeklyBackup_20261213-0905.zip")
        settings.weekly.first() shouldBe WeeklyBackup(
            folder = "$Folder",
            folderName = "Documents, Nivy",
            savedAt = Instant.parse("2026-12-13T09:05:00Z"),
            files = listOf("${file("NivyWeeklyBackup_20261213-0905.zip")}"),
        )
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
        // given: one made by hand, another phone's or one from before it was turned on, and the rest
        val others = listOf("NivyBackup_20200101-0900.zip", "NivyWeeklyBackup_20200101-0900.zip", "holiday.jpg")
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
    fun `turned off and on, the ones from before stay`() = runTest {
        // given
        (1..5).forEach {
            at("2026-11-0${it}T09:00:00").turnOn(Folder)
            weeklyBackup.turnOff()
        }

        // when
        at("2026-12-13T09:05:00").turnOn(Folder)

        // then
        inFolder.size shouldBe 6
    }

    @Test
    fun `an old one renamed to be kept stays`() = runTest {
        // given: an app that keeps a file's uri when it's renamed
        at("2026-11-01T09:00:00").turnOn(Folder)
        val first = file("NivyWeeklyBackup_20261101-0900.zip")
        every { backupFolder.currentName(first) } returns "NivyWeeklyBackup_20261101-0900 before moving.zip"

        // when
        listOf("2026-11-08", "2026-11-15", "2026-11-22", "2026-11-29", "2026-12-06", "2026-12-13")
            .forEach { at("${it}T09:00:00").saveIfDue() }

        // then
        verify(exactly = 0) { backupFolder.delete(first) }
        verify(exactly = 1) { backupFolder.delete(file("NivyWeeklyBackup_20261108-0900.zip")) }
    }

    @Test
    fun `one numbered by the folder's app is Nivy's all the same`() = runTest {
        // given
        at("2026-11-01T09:00:00").turnOn(Folder)
        val first = file("NivyWeeklyBackup_20261101-0900.zip")
        every { backupFolder.currentName(first) } returns "NivyWeeklyBackup_20261101-0900 (1).zip"

        // when
        listOf("2026-11-08", "2026-11-15", "2026-11-22", "2026-11-29", "2026-12-06")
            .forEach { at("${it}T09:00:00").saveIfDue() }

        // then
        verify(exactly = 1) { backupFolder.delete(first) }
    }

    @Test
    fun `an old one that can't be deleted doesn't make the new one a failure`() = runTest {
        // given
        at("2026-11-01T09:00:00").turnOn(Folder)
        every { backupFolder.delete(any()) } throws UnsupportedOperationException("Can't be deleted")

        // when
        listOf("2026-11-08", "2026-11-15", "2026-11-22", "2026-11-29", "2026-12-06")
            .forEach { at("${it}T09:00:00").saveIfDue() }

        // then
        settings.weekly.first()!!.failed shouldBe false
        settings.lastBackupAt.first() shouldBe Instant.parse("2026-12-06T09:00:00Z")
    }

    @Test
    fun `half a backup from when the phone stopped the app goes with the next one`() = runTest {
        // given
        at("2026-12-13T09:05:00").turnOn(Folder)
        inFolder += "NivyWeeklyBackup_20261220-0905.zip"
        settings.weeklyStarted("${file("NivyWeeklyBackup_20261220-0905.zip")}")

        // when
        at("2026-12-20T18:00:00").saveIfDue()

        // then
        inFolder shouldBe listOf("NivyWeeklyBackup_20261213-0905.zip", "NivyWeeklyBackup_20261220-1800.zip")
        settings.weekly.first()!!.files shouldBe inFolder.map { "${file(it)}" }
    }

    @Test
    fun `turned off while one is being saved, the folder is given back once it's cut short`() = runTest {
        // given
        at("2026-12-13T09:05:00").turnOn(Folder)
        val writing = CompletableDeferred<Unit>()
        coEvery { backupDataUseCase.exportToFile(any()) } coAnswers {
            writing.complete(Unit)
            awaitCancellation()
        }
        val worker = launch(Dispatchers.Default) { at("2026-12-20T09:05:00").saveIfDue() }
        every { scheduler.cancel() } answers { worker.cancel() }
        writing.await()

        // when
        weeklyBackup.turnOff()

        // then
        inFolder shouldBe listOf("NivyWeeklyBackup_20261213-0905.zip")
        access shouldBe false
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
    fun `one that can't be turned off, the phone's storage full, goes on`() = runTest {
        // given
        val phone = InMemoryPreferencesDataStore()
        val weeklyBackup = weeklyBackup(BackupSettings(phone))
        weeklyBackup.turnOn(Folder)
        phone.full = true

        // when
        shouldThrow<IOException> { weeklyBackup.turnOff() }

        // then
        access shouldBe true
        verifyOrder {
            scheduler.cancel()
            scheduler.schedule()
        }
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

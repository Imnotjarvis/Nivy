package com.nivy.domain.usecase.backup

import android.net.Uri
import androidx.core.net.toUri
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.backup.BackupDataUseCase
import com.nivy.data.backup.BackupFolder
import com.nivy.data.backup.BackupSettings
import com.nivy.data.backup.WeeklyBackup
import com.nivy.wallet.utils.getISOFormattedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The weekly backup: the same file as one made by hand, saved by itself to a folder the person
 * picked, where the last [Kept] stay. The only files ever deleted there are those it saved itself
 * since it was turned on, which it remembers: not another phone's, nor the ones from before.
 */
@Singleton
class WeeklyBackupUseCase @Inject constructor(
    private val backupDataUseCase: BackupDataUseCase,
    private val backupFolder: BackupFolder,
    private val backupSettings: BackupSettings,
    private val scheduler: WeeklyBackupScheduler,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    // One thing at a time: the folder isn't given back while a backup is still being saved there.
    private val mutex = Mutex()

    /**
     * Turns it on, to [folder], and saves the first one there at once, which shows that the folder
     * takes it. False when it doesn't: the weekly backup stays off.
     */
    suspend fun turnOn(folder: Uri): Boolean = alone {
        val turnedOn = attempt {
            backupFolder.keepAccess(folder)
            val name = backupFolder.name(folder)
            val file = save(folder)
            backupSettings.turnWeeklyOn(
                WeeklyBackup("$folder", name, savedAt = timeProvider.utcNow(), files = listOf("$file"))
            )
            scheduler.schedule()
        }
        if (turnedOn == null) backupFolder.giveBackAccess(folder)
        turnedOn != null
    }

    /**
     * Turns it off, cutting short one being saved. The backups already saved stay in their folder.
     * @throws IOException when the phone has no room to write that it's off: it goes on.
     */
    suspend fun turnOff() {
        scheduler.cancel()
        alone {
            backupSettings.weekly.first()?.let { weekly ->
                try {
                    backupSettings.turnWeeklyOff()
                } catch (e: IOException) {
                    scheduler.schedule()
                    throw e
                }
                backupFolder.giveBackAccess(weekly.folder.toUri())
            }
        }
    }

    /**
     * Saves this week's, if it's on and a week has gone by since the last one. One that can't be saved
     * is still due the next day.
     */
    suspend fun saveIfDue() = alone {
        val weekly = backupSettings.weekly.first()
        if (weekly == null || !weekly.isDue()) return@alone
        val file = attempt { save(weekly.folder.toUri()) }
        if (file == null) {
            backupSettings.weeklyFailed()
            return@alone
        }
        val files = weekly.files + "$file"
        backupSettings.weeklySaved(at = timeProvider.utcNow(), files = files.takeLast(Kept))
        // The new one is saved: an old one that can't be deleted only stays longer.
        files.dropLast(Kept).forEach { attempt { delete(it.toUri()) } }
    }

    /** While it's on, makes sure it's scheduled, as the app starts. */
    suspend fun keepScheduled() = alone {
        if (backupSettings.weekly.first() != null) scheduler.schedule()
    }

    // By the days, not the hours: the look a week later can come a little earlier in the day. A last
    // one saved after today is from when the phone's clock was wrong, and would hold the next one back;
    // a day after is only another time zone.
    private fun WeeklyBackup.isDue(): Boolean {
        val last = with(timeConverter) { savedAt.toLocalDate() }
        return ChronoUnit.DAYS.between(last, timeProvider.localDateNow()) !in -1 until DaysInWeek
    }

    private suspend fun save(folder: Uri): Uri {
        // Half a backup from when the phone stopped the app doesn't stay among the whole ones.
        backupSettings.unfinishedWeekly()?.let { attempt { delete(it.toUri()) } }
        val time = timeProvider.localNow().getISOFormattedDateTime()
        val file = backupFolder.newZip(folder, name = "$NamePrefix$time.zip")
        var whole = false
        try {
            backupSettings.weeklyStarted("$file")
            backupDataUseCase.exportToFile(file)
            whole = true
        } finally {
            // Nor does one that failed or was cut short.
            if (!whole) attempt { backupFolder.delete(file) }
        }
        return file
    }

    // Under another name, it's one the person means to keep.
    private fun delete(file: Uri) {
        if (backupFolder.currentName(file)?.matches(OwnName) == true) backupFolder.delete(file)
    }

    private suspend fun <T> alone(block: suspend () -> T): T =
        withContext(dispatchers.io) { mutex.withLock { block() } }

    // Whatever fails, a folder that's gone, a full disk or the other app's own error, ends the same
    // way: no backup, which Settings says.
    @Suppress("TooGenericExceptionCaught")
    private inline fun <T : Any> attempt(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.e(e, "The weekly backup failed")
        null
    }

    companion object {
        /** How many weekly backups stay in the folder, the new one among them. */
        const val Kept = 5

        // Not the name of one made by hand, NivyBackup_. The folder's app can number it, as "… (1).zip".
        private const val NamePrefix = "NivyWeeklyBackup_"
        private val OwnName = Regex("""$NamePrefix\d{8}-\d{4}[^\p{L}]*(\.zip)+""")
        private const val DaysInWeek = 7
    }
}

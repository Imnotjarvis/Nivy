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
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/**
 * The weekly backup: the same file as one made by hand, saved by itself to a folder the person
 * picked, where the last [Kept] stay. Only its own files are ever deleted there, told by their name.
 */
class WeeklyBackupUseCase @Inject constructor(
    private val backupDataUseCase: BackupDataUseCase,
    private val backupFolder: BackupFolder,
    private val backupSettings: BackupSettings,
    private val scheduler: WeeklyBackupScheduler,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * Turns it on, to [folder], and saves the first one there at once, which shows that the folder
     * takes it. False when it doesn't: the weekly backup stays off.
     */
    suspend fun turnOn(folder: Uri): Boolean = withContext(dispatchers.io) {
        val saved = succeeds {
            backupFolder.keepAccess(folder)
            val name = backupFolder.name(folder)
            saveTo(folder)
            backupSettings.turnWeeklyOn(folder.toString(), name, savedAt = timeProvider.utcNow())
            scheduler.schedule()
        }
        if (!saved) backupFolder.giveBackAccess(folder)
        saved
    }

    /** Turns it off. The backups already saved stay in their folder. */
    suspend fun turnOff() = withContext(dispatchers.io) {
        scheduler.cancel()
        backupSettings.weekly.first()?.let { weekly ->
            backupSettings.turnWeeklyOff()
            backupFolder.giveBackAccess(weekly.folder.toUri())
        }
        Unit
    }

    /**
     * Saves this week's, if it's on and a week has gone by since the last one. One that can't be saved
     * is still due the next day.
     */
    suspend fun saveIfDue() = withContext(dispatchers.io) {
        val weekly = backupSettings.weekly.first()
        if (weekly == null || !weekly.isDue()) return@withContext
        if (succeeds { saveTo(weekly.folder.toUri()) }) {
            backupSettings.weeklySaved(at = timeProvider.utcNow())
        } else {
            backupSettings.weeklyFailed()
        }
    }

    /** While it's on, makes sure it's scheduled, as the app starts. */
    suspend fun keepScheduled() = withContext(dispatchers.io) {
        if (backupSettings.weekly.first() != null) scheduler.schedule()
    }

    // By the days, not the hours: the look a week later can come a little earlier in the day. A last
    // one saved after today is from when the phone's clock was wrong, and would hold the next one back;
    // a day after is only another time zone.
    private fun WeeklyBackup.isDue(): Boolean {
        val last = with(timeConverter) { savedAt.toLocalDate() }
        return ChronoUnit.DAYS.between(last, timeProvider.localDateNow()) !in -1 until DaysInWeek
    }

    private suspend fun saveTo(folder: Uri) {
        val time = timeProvider.localNow().getISOFormattedDateTime()
        val file = backupFolder.newZip(folder, name = "$NamePrefix$time$NameSuffix")
        var whole = false
        try {
            backupDataUseCase.exportToFile(file)
            whole = true
        } finally {
            // Failed or cut short, half a backup doesn't stay among the whole ones.
            if (!whole) succeeds { backupFolder.delete(file) }
        }
        // The new one is saved: old ones that can't be deleted don't make it a failure.
        succeeds { deleteOld(folder, new = file) }
    }

    // The names go by date. The new one stays whatever its date says, as a phone's clock can be wrong.
    private fun deleteOld(folder: Uri, new: Uri) {
        backupFolder.files(folder)
            .filter { it.uri != new && it.name.startsWith(NamePrefix) && it.name.endsWith(NameSuffix) }
            .sortedByDescending { it.name }
            .drop(Kept - 1)
            .forEach { backupFolder.delete(it.uri) }
    }

    // Whatever fails, a folder that's gone, a full disk or the other app's own error, ends the same
    // way: no backup, which Settings says.
    @Suppress("TooGenericExceptionCaught")
    private inline fun succeeds(block: () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.e(e, "The weekly backup failed")
        false
    }

    companion object {
        /** How many weekly backups stay in the folder, the new one among them. */
        const val Kept = 5

        // Not the name of one made by hand, NivyBackup_, which is never deleted.
        private const val NamePrefix = "NivyWeeklyBackup_"
        private const val NameSuffix = ".zip"
        private const val DaysInWeek = 7
    }
}

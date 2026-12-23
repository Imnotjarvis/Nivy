package com.nivy.data.backup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.nivy.data.datastore.DatastoreKeys.LastBackupAt
import com.nivy.data.datastore.DatastoreKeys.WeeklyBackupFailed
import com.nivy.data.datastore.DatastoreKeys.WeeklyBackupFiles
import com.nivy.data.datastore.DatastoreKeys.WeeklyBackupFolder
import com.nivy.data.datastore.DatastoreKeys.WeeklyBackupFolderName
import com.nivy.data.datastore.DatastoreKeys.WeeklyBackupSavedAt
import com.nivy.data.datastore.DatastoreKeys.WeeklyBackupUnfinished
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The weekly backup, while it's on: the [folder] it's saved to, a uri, and its [name][folderName] as
 * Settings says it; when it was last [saved][savedAt]; the [files] it saved since it's on and still
 * keeps, as their uris, oldest first; and whether it [couldn't be][failed] the last time it was due.
 */
data class WeeklyBackup(
    val folder: String,
    val folderName: String,
    val savedAt: Instant,
    val files: List<String>,
    val failed: Boolean = false,
)

/**
 * What Nivy remembers of its backups: the weekly one, and when the last of either kind was saved. In
 * the app's DataStore under keys of their own, which a backup never carries, as the folder is this
 * phone's, and Delete all data clears with the rest.
 */
@Singleton
class BackupSettings @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    /** The weekly backup, as it changes; null while it's off. */
    val weekly: Flow<WeeklyBackup?> = dataStore.data.map { prefs ->
        prefs[WeeklyBackupFolder]?.let { folder ->
            WeeklyBackup(
                folder = folder,
                folderName = prefs[WeeklyBackupFolderName].orEmpty(),
                savedAt = Instant.ofEpochMilli(prefs[WeeklyBackupSavedAt] ?: 0),
                files = prefs[WeeklyBackupFiles].orEmpty().lines().filter { it.isNotEmpty() },
                failed = prefs[WeeklyBackupFailed] ?: false,
            )
        }
    }.distinctUntilChanged()

    /** When the last backup was saved, by hand or the weekly one, as it changes; null before the first. */
    val lastBackupAt: Flow<Instant?> = dataStore.data.map { it[LastBackupAt]?.let(Instant::ofEpochMilli) }
        .distinctUntilChanged()

    /** Turns the [weekly] backup on, its first one saved. */
    suspend fun turnWeeklyOn(weekly: WeeklyBackup) {
        dataStore.edit {
            it[WeeklyBackupFolder] = weekly.folder
            it[WeeklyBackupFolderName] = weekly.folderName
            it.weeklySaved(weekly.savedAt, weekly.files)
        }
    }

    /**
     * A week's backup was saved [at] this time, and [files] are now those kept; nothing to remember
     * once it's been turned off meanwhile.
     */
    suspend fun weeklySaved(at: Instant, files: List<String>) {
        dataStore.edit { if (WeeklyBackupFolder in it) it.weeklySaved(at, files) }
    }

    /** A weekly backup is being saved to [file]: until it's saved, it's an [unfinishedWeekly] one. */
    suspend fun weeklyStarted(file: String) {
        dataStore.edit { it[WeeklyBackupUnfinished] = file }
    }

    /** The file of a weekly backup that was started and never saved, if there's one. */
    suspend fun unfinishedWeekly(): String? = dataStore.data.first()[WeeklyBackupUnfinished]

    /** A week's backup couldn't be saved: it's still due. */
    suspend fun weeklyFailed() {
        dataStore.edit { if (WeeklyBackupFolder in it) it[WeeklyBackupFailed] = true }
    }

    /** Turns the weekly backup off. When the last one was saved stays. */
    suspend fun turnWeeklyOff() {
        dataStore.edit {
            it.remove(WeeklyBackupFolder)
            it.remove(WeeklyBackupFolderName)
            it.remove(WeeklyBackupSavedAt)
            it.remove(WeeklyBackupFiles)
            it.remove(WeeklyBackupUnfinished)
            it.remove(WeeklyBackupFailed)
        }
    }

    /** A backup was saved by hand [at] this time. The weekly one comes when it's due all the same. */
    suspend fun savedByHand(at: Instant) {
        dataStore.edit { it[LastBackupAt] = at.toEpochMilli() }
    }

    private fun MutablePreferences.weeklySaved(at: Instant, files: List<String>) {
        this[WeeklyBackupSavedAt] = at.toEpochMilli()
        this[LastBackupAt] = at.toEpochMilli()
        this[WeeklyBackupFiles] = files.joinToString("\n")
        remove(WeeklyBackupUnfinished)
        remove(WeeklyBackupFailed)
    }
}

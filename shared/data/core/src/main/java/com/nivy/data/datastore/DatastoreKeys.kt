package com.nivy.data.datastore

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

object DatastoreKeys {
    fun nivyFeature(key: String): Preferences.Key<Boolean> {
        return booleanPreferencesKey("feature_$key")
    }

    // Insights' own (InsightsSettings). A backup carries only the settings it names, so never
    // these, and Delete everything clears them with the rest of the DataStore.

    /** The person's OpenRouter key, sealed by the Keystore's key, in Base64. */
    val InsightsKey: Preferences.Key<String> = stringPreferencesKey("insights_key")

    /** The IV that opens [InsightsKey], in Base64. */
    val InsightsKeyIv: Preferences.Key<String> = stringPreferencesKey("insights_key_iv")

    /** The OpenRouter model Insights asks, when one other than the default was chosen. */
    val InsightsModel: Preferences.Key<String> = stringPreferencesKey("insights_model")

    /** Insights' chat, its questions and their answers, in JSON. */
    val InsightsChat: Preferences.Key<String> = stringPreferencesKey("insights_chat")

    /** The last answer, alone, as it was kept before the chat was: a chat kept or cleared takes its place. */
    val InsightsLastAnswer: Preferences.Key<String> = stringPreferencesKey("insights_last_answer")

    // The backups' own (BackupSettings). Android lets this phone alone into the folder, so a backup
    // carries none of these either.

    /** The folder the weekly backup is saved to, as its uri: there while the weekly backup is on. */
    val WeeklyBackupFolder: Preferences.Key<String> = stringPreferencesKey("weekly_backup_folder")

    /** That folder's name, as Settings says it. */
    val WeeklyBackupFolderName: Preferences.Key<String> = stringPreferencesKey("weekly_backup_folder_name")

    /** When the weekly backup was last saved, in epoch milliseconds. */
    val WeeklyBackupSavedAt: Preferences.Key<Long> = longPreferencesKey("weekly_backup_saved_at")

    /** The weekly backups Nivy saved there and still keeps, as their uris, oldest first, one a line. */
    val WeeklyBackupFiles: Preferences.Key<String> = stringPreferencesKey("weekly_backup_files")

    /** The one being saved, as its uri; one that's still here later was cut short. */
    val WeeklyBackupUnfinished: Preferences.Key<String> = stringPreferencesKey("weekly_backup_unfinished")

    /** Whether the weekly backup couldn't be saved the last time it was due. */
    val WeeklyBackupFailed: Preferences.Key<Boolean> = booleanPreferencesKey("weekly_backup_failed")

    /** When a backup was last saved, by hand or the weekly one, in epoch milliseconds. */
    val LastBackupAt: Preferences.Key<Long> = longPreferencesKey("last_backup_at")
}

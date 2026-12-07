package com.nivy.data.backup

import android.content.Context
import kotlinx.serialization.json.Json

/** What a backup test makes its use case with: its JSON, and a context whose cache folder is the test's. */
internal interface BackupTestSetup {
    val json: Json
    val context: Context
}

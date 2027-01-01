package com.nivy.data.backup

import kotlinx.serialization.json.Json

/** What a backup test makes its use case with: its JSON. */
internal interface BackupTestSetup {
    val json: Json
}

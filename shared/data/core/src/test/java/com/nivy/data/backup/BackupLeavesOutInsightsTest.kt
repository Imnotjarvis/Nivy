package com.nivy.data.backup

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.data.datastore.DatastoreKeys
import com.nivy.data.insights.FakeKeyCipher
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedChat
import com.nivy.data.insights.SavedScene
import com.nivy.data.insights.SavedTurn
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What Insights keeps stays on the phone: a backup made beside it carries none of it. */
class BackupLeavesOutInsightsTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()

    @get:Rule
    val cache = TemporaryFolder()

    // The app's cache directory is the temporary folder.
    override val context = mockk<Context>(relaxed = true) { every { cacheDir } answers { cache.root } }

    @Test
    fun `a backup carries neither the OpenRouter key, nor the model, nor the chat`() = runTest {
        // given: Insights' key, model and chat, in the DataStore the settings are in, and the last answer
        // of a version before the chat
        val dataStore = InMemoryPreferencesDataStore()
        val insights = InsightsSettings(dataStore, FakeKeyCipher(), TestDispatchersProvider)
        insights.saveKey("sk-or-v1-secret")
        insights.setModel("acme/fast-model")
        insights.saveChat(
            SavedChat(
                turns = listOf(
                    SavedTurn(
                        question = "Where did it go",
                        period = "Last 12 months",
                        askedAt = 0L,
                        model = "acme/fast-model",
                        scenes = listOf(
                            SavedScene(
                                answers = 0L,
                                parts = listOf(buildJsonObject { put("text", "Spending was highest in {2026-11}") }),
                            ),
                        ),
                    ),
                ),
                cost = 0.0028,
            )
        )
        dataStore.edit { it[DatastoreKeys.InsightsLastAnswer] = """{"lines":["Shopping was lower in May"]}""" }
        val kept = dataStore.data.first().asMap()
        kept.keys shouldBe setOf(
            DatastoreKeys.InsightsKey,
            DatastoreKeys.InsightsKeyIv,
            DatastoreKeys.InsightsModel,
            DatastoreKeys.InsightsChat,
            DatastoreKeys.InsightsLastAnswer,
        )

        // when
        val backup = newBackupDataUseCase(appPreferences = AppPreferences(dataStore)).generateJsonBackup()

        // then: neither what's kept nor its names
        kept.forEach { (key, value) ->
            backup shouldNotContain key.name
            backup shouldNotContain value.toString()
        }
        listOf("secret", "acme/fast-model", "Where did it go", "Spending was highest", "Shopping was lower").forEach {
            backup shouldNotContain it
        }
    }
}

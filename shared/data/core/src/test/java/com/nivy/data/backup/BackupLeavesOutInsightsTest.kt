package com.nivy.data.backup

import android.content.Context
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.data.insights.FakeKeyCipher
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedAnswer
import com.nivy.data.insights.SavedFact
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import io.kotest.matchers.maps.shouldHaveSize
import io.kotest.matchers.string.shouldNotContain
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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
    fun `a backup carries neither the OpenRouter key, nor the model, nor the last answer`() = runTest {
        // given: Insights' key, model and answer, in the DataStore the settings are in
        val dataStore = InMemoryPreferencesDataStore()
        val insights = InsightsSettings(dataStore, FakeKeyCipher(), TestDispatchersProvider)
        insights.saveKey("sk-or-v1-secret")
        insights.setModel("acme/fast-model")
        insights.saveAnswer(
            SavedAnswer(
                facts = listOf(SavedFact("Spending was highest in November", listOf("On average a month"))),
                question = "Where did it go",
                period = "Last 12 months",
                grouping = "Month",
                askedAt = 0L,
                model = "acme/fast-model",
            )
        )
        val kept = dataStore.data.first().asMap()
        kept shouldHaveSize 4

        // when
        val backup = newBackupDataUseCase(appPreferences = AppPreferences(dataStore)).generateJsonBackup()

        // then: neither what's kept nor its names
        kept.forEach { (key, value) ->
            backup shouldNotContain key.name
            backup shouldNotContain value.toString()
        }
        listOf("secret", "acme/fast-model", "Where did it go", "Spending was highest").forEach {
            backup shouldNotContain it
        }
    }
}

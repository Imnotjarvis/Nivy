package com.nivy.data.insights

import com.nivy.base.TestDispatchersProvider
import com.nivy.data.datastore.DatastoreKeys
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

class InsightsSettingsTest {
    private val dataStore = InMemoryPreferencesDataStore()
    private val cipher = FakeKeyCipher()
    private val settings = InsightsSettings(dataStore, cipher, TestDispatchersProvider)

    @Test
    fun `a key is kept sealed, never as it was typed, and read back`() = runTest {
        // when
        settings.saveKey("  sk-or-v1-secret  ")

        // then
        settings.key() shouldBe "sk-or-v1-secret"
        dataStore.data.first().asMap().values.joinToString() shouldNotContain "secret"
    }

    @Test
    fun `Insights shows once a key is added, and not once it's removed`() = runTest {
        settings.keyAdded.first() shouldBe false

        // when
        settings.saveKey("sk-or-v1-secret")

        // then
        settings.keyAdded.first() shouldBe true

        // when
        settings.removeKey()

        // then
        settings.keyAdded.first() shouldBe false
        settings.key() shouldBe null
        cipher.forgotten shouldBe 1
    }

    @Test
    fun `a key the Keystore won't seal isn't kept`() = runTest {
        // given
        cipher.refuses = true

        // when
        val saved = settings.saveKey("sk-or-v1-secret")

        // then
        saved shouldBe false
        settings.keyAdded.first() shouldBe false
    }

    @Test
    fun `a key that no longer opens, as on a new phone, is removed to be added again`() = runTest {
        // given
        settings.saveKey("sk-or-v1-secret")
        cipher.loseKey()

        // when
        val key = settings.key()

        // then
        key shouldBe null
        settings.keyAdded.first() shouldBe false
    }

    @Test
    fun `the model is the default until another is chosen, and again once it's cleared`() = runTest {
        settings.model.first() shouldBe "~anthropic/claude-opus-latest"

        // when
        settings.setModel(" acme/fast-model ")

        // then
        settings.model.first() shouldBe "acme/fast-model"

        // when
        settings.setModel("  ")

        // then
        settings.model.first() shouldBe InsightsSettings.DefaultModel
    }

    @Test
    fun `a model's short name is its id's last part`() {
        InsightsSettings.shortName("~anthropic/claude-opus-latest") shouldBe "claude-opus-latest"
        InsightsSettings.shortName("acme/fast-model") shouldBe "fast-model"
        InsightsSettings.shortName("fast-model") shouldBe "fast-model"
    }

    @Test
    fun `the last answer is kept as it was shown`() = runTest {
        // when
        settings.saveAnswer(Answer)

        // then
        settings.lastAnswer.first() shouldBe Answer
    }

    @Test
    fun `an answer kept in a form that no longer reads is none`() = runTest {
        // given
        dataStore.updateData { prefs ->
            prefs.toMutablePreferences().apply { this[DatastoreKeys.InsightsLastAnswer] = "{\"facts\":3}" }
        }

        // then
        settings.lastAnswer.first() shouldBe null
    }

    @Test
    fun `clearing forgets the key, the model and the last answer`() = runTest {
        // given
        settings.saveKey("sk-or-v1-secret")
        settings.setModel("acme/fast-model")
        settings.saveAnswer(Answer)

        // when
        settings.clear()

        // then
        dataStore.data.first().asMap() shouldBe emptyMap()
        settings.keyAdded.first() shouldBe false
        settings.model.first() shouldBe InsightsSettings.DefaultModel
        settings.lastAnswer.first() shouldBe null
        cipher.forgotten shouldBe 1
    }

    private companion object {
        val Answer = SavedAnswer(
            facts = listOf(
                SavedFact(
                    text = "Spending was highest in November, at 2,042.66\u00A0EUR",
                    notes = listOf("1,795.80\u00A0EUR a month"),
                ),
            ),
            question = null,
            period = "Last 12 months",
            grouping = "Month",
            askedAt = 1_797_433_500_000L,
            model = "~anthropic/claude-opus-latest",
        )
    }
}

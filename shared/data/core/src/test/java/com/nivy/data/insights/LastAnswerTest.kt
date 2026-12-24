package com.nivy.data.insights

import com.nivy.base.TestDispatchersProvider
import com.nivy.data.datastore.DatastoreKeys
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** The last answer alone, as it's kept until Insights' page is a chat (JsonAnswer.kt): goes with it. */
class LastAnswerTest {
    private val dataStore = InMemoryPreferencesDataStore()
    private val settings = InsightsSettings(dataStore, FakeKeyCipher(), TestDispatchersProvider)

    @Test
    fun `the last answer is kept as it was shown`() = runTest {
        // when
        settings.saveAnswer(Answer)

        // then
        settings.lastAnswer.first() shouldBe Answer
    }

    @Test
    fun `an answer with panels is kept and read back as it was`() = runTest {
        // when
        settings.saveAnswer(Answer.copy(panels = PanelsOfEachShape))

        // then
        settings.lastAnswer.first() shouldBe Answer.copy(panels = PanelsOfEachShape)
    }

    @Test
    fun `an answer's currency and its buckets cut short or still running are kept as they were`() = runTest {
        // given
        val answer = Answer.copy(currency = "EUR", panels = listOf(CutShort))

        // when
        settings.saveAnswer(answer)

        // then
        settings.lastAnswer.first() shouldBe answer
    }

    @Test
    fun `a split keeps what earlier months went over, where it counts them`() = runTest {
        // given
        val answer = Answer.copy(panels = listOf(SplitWithOver))

        // when
        settings.saveAnswer(answer)

        // then
        settings.lastAnswer.first() shouldBe answer
    }

    @Test
    fun `an answer kept by a later version reads with what this version knows of it`() = runTest {
        // given: a kind, and fields of the answer and of a panel, this version doesn't know
        val later = """
            {"lines": ["Spending was highest in November, at 2,042.66\u00A0EUR"], "question": null,
            "period": "Last 12 months", "grouping": "Month", "askedAt": 1797433500000,
            "model": "acme/fast-model", "tone": "short",
            "panels": [{"kind": "heatmap", "title": "Spending by day", "finding": "Most on Saturdays",
            "notes": [], "shading": "days"}]}
        """
        dataStore.updateData { prefs ->
            prefs.toMutablePreferences().apply { this[DatastoreKeys.InsightsLastAnswer] = later }
        }

        // then
        settings.lastAnswer.first() shouldBe Answer.copy(
            panels = listOf(
                SavedPanel(
                    kind = "heatmap",
                    title = "Spending by day",
                    finding = "Most on Saturdays",
                    notes = emptyList(),
                ),
            ),
        )
    }

    @Test
    fun `an answer kept without a sentence, or in a form that no longer reads, is none`() = runTest {
        // given: one the versions that answered with facts kept, one of a version that showed panels
        // without a sentence, and others that never read
        listOf(
            """{"facts":[{"text":"Spending was highest in November","notes":["In all"]}],"question":null,""" +
                """"period":"Last 12 months","grouping":"Month","askedAt":1797433500000,"model":"acme/fast-model"}""",
            """{"lines":[],"leftOut":true,"question":null,"period":"Last 12 months","grouping":"Month",""" +
                """"askedAt":1797433500000,"model":"acme/fast-model"}""",
            """{"lines":3}""",
            "Spending was highest in November",
        ).forEach { kept ->
            dataStore.updateData { prefs ->
                prefs.toMutablePreferences().apply { this[DatastoreKeys.InsightsLastAnswer] = kept }
            }

            // then
            settings.lastAnswer.first() shouldBe null
        }
    }

    private companion object {
        val Answer = SavedAnswer(
            lines = listOf("Spending was highest in November, at 2,042.66\u00A0EUR"),
            question = null,
            period = "Last 12 months",
            grouping = "Month",
            askedAt = 1_797_433_500_000L,
            model = "acme/fast-model",
        )
    }
}

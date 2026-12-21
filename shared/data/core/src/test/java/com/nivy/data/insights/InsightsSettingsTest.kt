package com.nivy.data.insights

import com.nivy.base.TestDispatchersProvider
import com.nivy.data.datastore.DatastoreKeys
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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
    fun `an answer kept before panels reads with its facts as they were, and no panels`() = runTest {
        // given: as the version before panels kept it
        dataStore.updateData { prefs ->
            prefs.toMutablePreferences().apply { this[DatastoreKeys.InsightsLastAnswer] = BeforePanels }
        }

        // when
        val answer = settings.lastAnswer.first()

        // then
        answer shouldBe Before
        answer?.panels shouldBe emptyList()
    }

    @Test
    fun `an answer with panels is kept and read back as it was`() = runTest {
        // when
        settings.saveAnswer(WithPanels)

        // then
        settings.lastAnswer.first() shouldBe WithPanels
    }

    @Test
    fun `an answer kept by the version before reads its buckets as finished and whole, and no currency`() =
        runTest {
            // given: as the version before kept it, its buckets without finished or whole, and no currency
            val before = BeforePanels.dropLast(1) + """,
                "panels": [{"kind": "bars", "title": "Shopping by month", "finding": "Highest in November",
                "notes": [], "buckets": [{"key": "2026-10", "name": "October"}, {"key": "2026-11", "name": "November"}],
                "series": [{"name": "Shopping", "measure": "Amount", "values": [281.0, 425.0]}], "highlight": 1}]}"""
            dataStore.updateData { prefs ->
                prefs.toMutablePreferences().apply { this[DatastoreKeys.InsightsLastAnswer] = before }
            }

            // when
            val answer = settings.lastAnswer.first()

            // then
            answer?.currency shouldBe ""
            answer?.panels?.single()?.buckets shouldBe listOf(
                SavedBucket(key = "2026-10", name = "October", finished = true, whole = true),
                SavedBucket(key = "2026-11", name = "November", finished = true, whole = true),
            )
            answer shouldBe Before.copy(
                panels = listOf(
                    SavedPanel(
                        kind = "bars",
                        title = "Shopping by month",
                        finding = "Highest in November",
                        notes = emptyList(),
                        buckets = listOf(SavedBucket("2026-10", "October"), SavedBucket("2026-11", "November")),
                        series = listOf(SavedSeries("Shopping", SavedMeasure.Amount, listOf(281.0, 425.0))),
                        highlight = 1,
                    ),
                ),
            )
        }

    @Test
    fun `an answer's currency and its buckets cut short or still running are kept as they were`() = runTest {
        // given
        val answer = WithPanels.copy(
            currency = "EUR",
            panels = listOf(
                WithPanels.panels.first().copy(
                    buckets = listOf(
                        SavedBucket("2026-07", "July", finished = true, whole = false),
                        SavedBucket("2026-12", "December", finished = false, whole = false),
                    ),
                ),
            ),
        )

        // when
        settings.saveAnswer(answer)

        // then
        settings.lastAnswer.first() shouldBe answer
    }

    @Test
    fun `a panel kept by a later version reads with what this version knows of it`() = runTest {
        // given: a kind and a field this version doesn't know
        val later = BeforePanels.dropLast(1) + """,
            "panels": [{"kind": "heatmap", "title": "Spending by day", "finding": "Most on Saturdays",
            "notes": [], "shading": "days"}]}"""
        dataStore.updateData { prefs ->
            prefs.toMutablePreferences().apply { this[DatastoreKeys.InsightsLastAnswer] = later }
        }

        // then
        settings.lastAnswer.first() shouldBe Before.copy(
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

        // An answer from before panels, as it reads now.
        val Before = Answer.copy(model = "acme/fast-model")

        // [Before] as the version before panels kept it.
        const val BeforePanels = """{"facts":[{"text":"Spending was highest in November, at 2,042.66\u00A0EUR",""" +
            """"notes":["1,795.80\u00A0EUR a month"]}],"question":null,"period":"Last 12 months",""" +
            """"grouping":"Month","askedAt":1797433500000,"model":"acme/fast-model"}"""

        private val Spent = SavedValue(573.16, SavedMeasure.Amount, "573.16\u00A0EUR")

        private fun amount(value: Double, written: String) = SavedValue(value, SavedMeasure.Amount, written)

        // [Answer] with a panel of each shape: buckets and series, figures with a trend, the split as
        // asked, budgets, a goal, categories in their colors, a kind with a month and a change, and one
        // of Nivy's own, with all it shows.
        val WithPanels = Answer.copy(
            panels = listOf(
                SavedPanel(
                    kind = "bars",
                    title = "Shopping by month",
                    finding = "Shopping was highest in November, at 425.00\u00A0EUR",
                    notes = listOf("270.44\u00A0EUR a month on average"),
                    buckets = listOf(SavedBucket("2026-10", "October"), SavedBucket("2026-11", "November")),
                    series = listOf(SavedSeries("Shopping", SavedMeasure.Amount, listOf(281.0, 425.0))),
                    highlight = 1,
                ),
                SavedPanel(
                    kind = "tiles",
                    title = "This month",
                    finding = "573.16\u00A0EUR spent by choice",
                    notes = emptyList(),
                    items = listOf(
                        SavedItem("Spent", Spent, note = "By choice", trend = listOf(null, 1_232.66, 573.16)),
                        SavedItem("Weekends", SavedValue(0.4123, SavedMeasure.Share, "41.2%"), note = ""),
                        SavedItem("Purchases", SavedValue(62.0, SavedMeasure.Count, "62"), note = ""),
                    ),
                ),
                SavedPanel(
                    kind = "split",
                    title = "Your salary split",
                    finding = "Setting aside 40% leaves 440.00\u00A0EUR of spending money",
                    notes = emptyList(),
                    split = SavedSplit(
                        now = SavedSplitParts(
                            salary = amount(2_400.0, "2,400.00\u00A0EUR"),
                            bills = amount(900.0, "900.00\u00A0EUR"),
                            investments = amount(100.0, "100.00\u00A0EUR"),
                            setAside = amount(240.0, "240.00\u00A0EUR"),
                            spendingMoney = amount(1_160.0, "1,160.00\u00A0EUR"),
                            left = amount(586.84, "586.84\u00A0EUR"),
                        ),
                        asked = SavedSplitParts(
                            salary = amount(2_400.0, "2,400.00\u00A0EUR"),
                            bills = amount(900.0, "900.00\u00A0EUR"),
                            investments = amount(100.0, "100.00\u00A0EUR"),
                            setAside = amount(960.0, "960.00\u00A0EUR"),
                            spendingMoney = amount(440.0, "440.00\u00A0EUR"),
                            left = amount(-133.16, "-133.16\u00A0EUR"),
                        ),
                    ),
                    rate = 0.4,
                ),
                SavedPanel(
                    kind = "budgets",
                    title = "Budgets",
                    finding = "Groceries went over in 3 of 4 months",
                    notes = emptyList(),
                    budgets = listOf(
                        SavedBudget(
                            name = "Groceries",
                            spent = amount(1_686.7, "1,686.70\u00A0EUR"),
                            limit = amount(1_577.42, "1,577.42\u00A0EUR"),
                        ),
                    ),
                ),
                SavedPanel(
                    kind = "progress",
                    title = "Spending money",
                    finding = "586.84\u00A0EUR of it is left",
                    notes = emptyList(),
                    items = listOf(SavedItem("Spent", Spent, note = "")),
                    against = amount(1_160.0, "1,160.00\u00A0EUR"),
                ),
                SavedPanel(
                    kind = "stackedBars",
                    title = "Where it goes",
                    finding = "Groceries were 1,686.70\u00A0EUR in all",
                    notes = emptyList(),
                    buckets = listOf(SavedBucket("2026-10", "October"), SavedBucket("2026-11", "November")),
                    series = listOf(
                        SavedSeries("Shopping", SavedMeasure.Amount, listOf(281.0, 425.0), color = -9_868_084),
                        SavedSeries("Groceries", SavedMeasure.Amount, listOf(402.1, 377.8), color = -13_594_260),
                    ),
                ),
                SavedPanel(
                    kind = "spendingLeft",
                    title = "",
                    finding = "",
                    notes = emptyList(),
                    data = buildJsonObject {
                        put("left", 520.8)
                        put("currency", "EUR")
                        put("days", buildJsonArray { listOf(740.0, 702.5, 520.8).forEach { add(it) } })
                    },
                ),
                SavedPanel(
                    kind = "pace",
                    title = "November's pace",
                    finding = "Spending ran ahead of October's",
                    notes = emptyList(),
                    month = "2026-11",
                    change = amount(150.0, "150.00\u00A0EUR"),
                ),
            ),
        )
    }
}

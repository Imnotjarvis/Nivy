package com.nivy.data.insights

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.nivy.base.TestDispatchersProvider
import com.nivy.data.datastore.DatastoreKeys
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test
import java.time.LocalDate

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
    fun `a key the phone has no room for isn't kept, and the one before stays`() = runTest {
        // given
        settings.saveKey("sk-or-v1-secret")
        dataStore.full = true

        // when
        val saved = settings.saveKey("sk-or-v1-other")

        // then
        saved shouldBe false
        settings.key() shouldBe "sk-or-v1-secret"
    }

    @Test
    fun `a key that no longer opens, as on a new phone, is removed to be added again`() = runTest {
        // given
        settings.saveKey("sk-or-v1-secret")
        cipher.loseKey()

        // when: with no room to write that it's gone, then with some
        dataStore.full = true
        settings.key() shouldBe null
        dataStore.full = false
        val key = settings.key()

        // then
        key shouldBe null
        settings.keyAdded.first() shouldBe false
    }

    @Test
    fun `the model is the default until another is chosen, and again once it's cleared`() = runTest {
        settings.model.first() shouldBe InsightsSettings.DefaultModel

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
        InsightsSettings.shortName("~acme/strong-model-latest") shouldBe "strong-model-latest"
        InsightsSettings.shortName("acme/fast-model") shouldBe "fast-model"
        InsightsSettings.shortName("fast-model") shouldBe "fast-model"
    }

    @Test
    fun `a chat is kept whole, every field of it, and read back as it was`() = runTest {
        // when
        settings.saveChat(Chat)

        // then
        settings.chat.first() shouldBe Chat
        // Nothing of the chat above is as it is by default, which wouldn't be written, nor missed.
        val kept = dataStore.data.first()[DatastoreKeys.InsightsChat].orEmpty()
        listOf(
            SavedChat.serializer(),
            SavedTurn.serializer(),
            SavedSet.serializer(),
            SavedTotals.serializer(),
            SavedFigure.serializer(),
            SavedScene.serializer(),
            SavedPanel.serializer(),
            SavedLink.serializer(),
            SavedStops.serializer(),
        ).flatMap { it.descriptor.elementNames }.filter { "\"$it\":" !in kept } shouldBe emptyList()
    }

    @Test
    fun `the last chat kept takes the place of the one before, and of the last answer kept before there was one`() =
        runTest {
            // given
            keep(DatastoreKeys.InsightsLastAnswer, """{"lines":["Spending was highest in November"]}""")
            settings.saveChat(Chat)

            // when
            val longer = Chat.copy(turns = Chat.turns + Chat.turns.last().copy(askedAt = 1_797_433_900_000L))
            settings.saveChat(longer)

            // then
            settings.chat.first() shouldBe longer
            dataStore.data.first().asMap().keys shouldBe setOf(DatastoreKeys.InsightsChat)
        }

    @Test
    fun `a chat cleared is gone, and the last answer kept before there was one`() = runTest {
        // given
        settings.chat.first() shouldBe null
        settings.saveChat(Chat)
        keep(DatastoreKeys.InsightsLastAnswer, """{"lines":["Spending was highest in November"]}""")

        // when
        settings.clearChat()

        // then
        settings.chat.first() shouldBe null
        dataStore.data.first().asMap() shouldBe emptyMap()
    }

    @Test
    fun `a chat kept by another version reads with what this version knows of it`() = runTest {
        // given: a kind of panel, and fields of the chat, of a turn, of a scene, of a panel and of a series
        // this version doesn't know
        keep(
            DatastoreKeys.InsightsChat,
            """
            {"name": "Shopping", "turns": [{"question": "Where does it go?", "period": "Last 12 months",
            "askedAt": 1797433500000, "model": "acme/fast-model", "pinned": true,
            "scenes": [{"answers": 1797433500000, "parts": [{"id": "root", "component": "Answer"}], "shown": 2,
            "panels": {"n1": {"kind": "heatmap", "title": "Spending by day", "finding": "Most on Saturdays",
            "notes": [], "buckets": [{"key": "2026-11", "name": "November"}],
            "series": [{"name": "Shopping", "measure": "Amount", "values": [425.0], "color": -9868084}],
            "shading": "days"}}}]}]}
            """,
        )

        // then
        settings.chat.first() shouldBe SavedChat(
            turns = listOf(
                SavedTurn(
                    question = "Where does it go?",
                    period = "Last 12 months",
                    askedAt = 1_797_433_500_000L,
                    model = "acme/fast-model",
                    scenes = listOf(
                        SavedScene(
                            answers = 1_797_433_500_000L,
                            parts = listOf(part("root", "Answer")),
                            panels = mapOf(
                                "n1" to SavedPanel(
                                    kind = "heatmap",
                                    title = "Spending by day",
                                    finding = "Most on Saturdays",
                                    notes = emptyList(),
                                    buckets = listOf(SavedBucket("2026-11", "November")),
                                    series = listOf(SavedSeries("Shopping", listOf(425.0), color = -9_868_084)),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `a chat that doesn't read is none`() = runTest {
        listOf(
            """{"turns":3}""",
            """{"turns":[{"question":"Where does it go?"}]}""",
            """{"turns":[],"cost":"a little"}""",
            """{"turns":[{"question":null,"period":"July","askedAt":1,"model":"acme/fast-model",""" +
                """"totals":{"id":"a","grouping":"Day","currency":"EUR","today":"2026-02-30"}}]}""",
            """{"turns":[{"question":null""",
            "Where does it go?",
            "",
        ).forEach { kept ->
            keep(DatastoreKeys.InsightsChat, kept)

            // then
            settings.chat.first() shouldBe null
        }
    }

    @Test
    fun `clearing forgets the key, the model and the chat, and the last answer kept before there was one`() = runTest {
        // given
        settings.saveKey("sk-or-v1-secret")
        settings.setModel("acme/fast-model")
        settings.saveChat(Chat)
        keep(DatastoreKeys.InsightsLastAnswer, """{"lines":["Spending was highest in November"]}""")

        // when
        settings.clear()

        // then
        dataStore.data.first().asMap() shouldBe emptyMap()
        settings.keyAdded.first() shouldBe false
        settings.model.first() shouldBe InsightsSettings.DefaultModel
        settings.chat.first() shouldBe null
        cipher.forgotten shouldBe 1
    }

    // Keeps [text] under [key], as another version of the app may have.
    private suspend fun keep(key: Preferences.Key<String>, text: String) {
        dataStore.edit { it[key] = text }
    }

    private companion object {
        fun part(id: String, component: String): JsonObject = buildJsonObject {
            put("id", id)
            put("component", component)
        }

        // Two questions, the second from where a slider of the first one's answer was, its answer in a scene
        // of its own and one of the first answer's that it changed.
        val Chat = SavedChat(
            turns = listOf(
                SavedTurn(
                    question = null,
                    period = "This month",
                    askedAt = 1_797_433_500_000L,
                    model = "acme/fast-model",
                ),
                SavedTurn(
                    question = "What if it was 120?",
                    period = "Last 12 months",
                    askedAt = 1_797_433_700_000L,
                    model = "acme/fast-model",
                    set = listOf(SavedSet("shopping", "Shopping a month", 120.0)),
                    totals = SavedTotals(
                        id = "9f86d081",
                        grouping = "Month",
                        currency = "EUR",
                        today = LocalDate.of(2026, 12, 16),
                        monthStartDay = 25,
                        figures = mapOf(
                            "saved.avg" to SavedFigure(value = 620.4, measure = SavedMeasure.Amount),
                            "2026-11" to SavedFigure(text = "November 2026"),
                        ),
                        names = listOf("Car 2"),
                    ),
                    scenes = listOf(
                        SavedScene(
                            answers = 1_797_433_700_000L,
                            parts = listOf(part("root", "Answer"), part("n1", "NivyPanel"), part("l1", "Link")),
                            panels = mapOf("n1" to SplitWithOver, "n2" to CutShort) +
                                PanelsOfEachShape.mapIndexed { i, panel -> "p$i" to panel },
                            links = mapOf(
                                "l1" to SavedLink(
                                    title = "Shopping",
                                    period = "November",
                                    from = LocalDate.of(2026, 11, 1),
                                    to = LocalDate.of(2026, 11, 30),
                                    category = "5b0f3a5e-6c53-4f0f-8d8a-0d7f5a3f9c11",
                                ),
                                "l2" to SavedLink(
                                    title = "Spending",
                                    period = "Last 12 months",
                                    from = LocalDate.of(2026, 1, 1),
                                    to = LocalDate.of(2026, 12, 16),
                                    everyCategory = true,
                                ),
                            ),
                        ),
                        SavedScene(
                            answers = 1_797_433_500_000L,
                            parts = listOf(part("root", "Answer"), part("s1", "Slider")),
                            changed = listOf("s1"),
                            start = mapOf("set/shopping" to 300.0),
                            data = mapOf("set/shopping" to 120.0),
                            stops = mapOf("set/shopping" to SavedStops(least = 0.0, most = 600.0, step = 20.0)),
                            sliderless = setOf("set/groceries"),
                        ),
                    ),
                ),
            ),
            cost = 0.0028,
        )
    }
}

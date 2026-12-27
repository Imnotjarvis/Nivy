package com.nivy.insights.scene

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.InsightsSample
import com.nivy.insights.scene.ScenePart.Slider
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** The answers of a chat as they go with its next question, each as a model writes one. */
class WrittenAgainTest {
    @Before
    fun setUp() {
        // Amounts as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    @After
    fun restoreFormat() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    private val totals = InsightsSample.Payload.totalsId()

    private fun lines(messages: String) = messages.lines().map { Json.parseToJsonElement(it).jsonObject }

    // The replies written again, read as they were asked, a turn after the other.
    private suspend fun readAgain(chat: List<SavedTurn>): List<SavedTurn> {
        val surfaces = surfacesOf(chat, totals)
        return chat.fold(emptyList()) { read, turn ->
            val surface = surfaces.entries.single { it.value === turn }.key
            val asked = turn.copy(totals = null, scenes = emptyList())
            read + readingOf(asked, read).read(writtenAgain(surface, surfaces), over = true).turn.shouldNotBeNull()
        }
    }

    @Test
    fun `an answer is written again in the messages it came in`() = runTest {
        // given
        val chat = sampleChat(3)
        val surfaces = surfacesOf(chat, totals)

        // then: the same messages, each on a line
        lines(writtenAgain("a1", surfaces)) shouldBe lines(replyAt("chat/1-where-it-went"))
        lines(writtenAgain("a3", surfaces)) shouldBe lines(replyAt("chat/3-a-cap"))
    }

    @Test
    fun `its numbers have a dot, whichever format the app writes them in`() = runTest {
        // given: a slider that starts at 1250.5
        val slider = part("v1", "Slider", """"label":"A cap","most":"{income.avg}","value":{"path":"/set/cap"}""")
        val figure = part("x1", "Figures", """"items":[{"label":"The cap","value":"{set.cap}"}]""")
        val panel = part("p1", "Panel", """"title":"With a cap",${children("x1", "v1")}""")
        val reply = answered(listOf("p1"), panel, figure, slider, set = """"cap":1250.5""")

        NumberDisplayFormat.entries.forEach { format ->
            // when
            AppNumberFormat.chosen = format
            val chat = emptyList<SavedTurn>().andAsked("What if I kept to 1.250,50?", reply)

            // then
            withClue("in $format") {
                lines(writtenAgain("a1", surfacesOf(chat, totals))) shouldBe lines(reply)
            }
        }
    }

    @Test
    fun `where its sliders and its views are now isn't in it, only where it had them`() = runTest {
        // given
        val capped = sampleChat(3)
        val views = emptyList<SavedTurn>().andAsked("What did November go on?", replyAt("chat/two-views"))
        val turned = listOf(views.single().with(0, "view/what", 1.0))

        // then
        writtenAgain("a3", surfacesOf(capped.moved("shopping", 120.0), totals)) shouldBe
            writtenAgain("a3", surfacesOf(capped, totals))
        lines(writtenAgain("a1", surfacesOf(turned, totals))) shouldBe lines(replyAt("chat/two-views"))
    }

    @Test
    fun `what it changed of an earlier answer comes after its own, the parts it wrote alone`() = runTest {
        // given
        val chat = sampleChat(3).moved("shopping", 120.0)
            .andAsked(SampleQuestions[3], replyAt("chat/4-a-trip-at-120"))
        val written = lines(writtenAgain("a4", surfacesOf(chat, totals)))

        // then
        val asked = lines(replyAt("chat/4-a-trip-at-120"))
        written.size shouldBe 3
        written.take(2) shouldBe asked.take(2)
        replyIn(written[2].toString()).partsOf("a3", own = "a4") shouldBe
            replyIn(asked[2].toString()).partsOf("a3", own = "a4")
    }

    @Test
    fun `an amount it set anew in an earlier answer goes with it`() = runTest {
        // given
        val chat = listOf("Is my food spending getting out of hand?", "What if I cut it by 50 a month?", "Make it 100")
            .zip(listOf("food-1", "food-2", "food-3"))
            .fold(emptyList<SavedTurn>()) { chat, (question, reply) ->
                chat.andAsked(question, replyAt("replies/$reply"))
            }
        val written = writtenAgain("a3", surfacesOf(chat, totals))

        // then
        replyIn(written).dataOf("a2", own = "a3") shouldBe mapOf("set/cut" to 100.0)
        readAgain(chat).map { sceneOf(it, chat) } shouldBe chat.map { sceneOf(it, chat) }
    }

    @Test
    fun `written again and read again, each answer is the same`() = runTest {
        // given
        val chat = sampleChat(4)

        // then
        readAgain(chat) shouldBe chat

        // and so are the ones models wrote
        listOf("november-1", "november-2", "november-3", "november-4").zip(SampleQuestions)
            .fold(emptyList<SavedTurn>()) { turns, (reply, question) ->
                turns.andAsked(question, replyAt("replies/$reply"))
            }
            .let { turns -> readAgain(turns) shouldBe turns }
    }

    @Test
    fun `of the last 20 turns those over the same totals go, numbered from the first of them`() = runTest {
        // given: 22 over the same, and between them one over others and one that never came
        val answered = List(22) { asked("Is 300 enough?").copy(askedAt = it + 1L) }.map {
            readingOf(it).read(answered(emptyList()), over = true).turn.shouldNotBeNull()
        }
        val other = answered.first().copy(askedAt = 100, totals = answered.first().totals?.copy(id = "another"))
        val none = asked("Is 300 enough?").copy(askedAt = 101)
        val chat = answered.take(5) + other + none + answered.drop(5)

        // when
        val surfaces = surfacesOf(chat, totals)

        // then
        surfaces.keys.toList() shouldContainExactly (1..18).map { "a$it" }
        surfaces.values.map { it.askedAt } shouldContainExactly (5L..22L).toList()
        surfacesOf(chat, "another").values.toList() shouldContainExactly listOf(other)
        surfacesOf(chat, "a third").entries.shouldBeEmpty()
        // and one before the last 20 doesn't, though there's room for it
        surfacesOf(listOf(other) + answered, "another").entries.shouldBeEmpty()
    }

    @Test
    fun `a change to an answer that doesn't go isn't written`() = runTest {
        // given: the fourth without the third it changed
        val chat = sampleChat(4)
        val surfaces = surfacesOf(chat - chat[2], totals)

        // then
        val written = writtenAgain("a3", surfaces)
        lines(written).size shouldBe 2
        replyIn(written).named shouldContainExactly listOf("a3")
    }

    @Test
    fun `an answer as it is now is the last copy of it`() = runTest {
        // given
        val chat = sampleChat(4).moved("shopping", 120.0, scene = 1)

        // then
        chat.sceneNow(3) shouldBe chat[3].scenes[1]
        chat.sceneNow(3)?.data shouldBe mapOf("set/shopping" to 120.0)
        chat.sceneNow(2) shouldBe chat[1].scenes[0]
        chat.sceneNow(9).shouldBeNull()
        chat.scene.first<Slider>().value.value shouldBe 120.0
    }

    @Test
    fun `an amount is written as a number is typed`() {
        plainNumber(200.0).toString() shouldBe "200"
        plainNumber(12.5).toString() shouldBe "12.5"
        plainNumber(12_000_000.0).toString() shouldBe "12000000"
        plainNumber(0.0).toString() shouldBe "0"
    }
}

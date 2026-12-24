package com.nivy.insights.scene.draw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.scene.ScenePart
import com.nivy.insights.scene.all
import com.nivy.insights.scene.first
import com.nivy.insights.scene.moved
import com.nivy.insights.scene.scene
import com.nivy.insights.scene.with
import com.nivy.ui.testing.FingerTest
import io.kotest.matchers.collections.shouldBeIn
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.Test

/** A finger on a panel's slider and on its choice, on a page that keeps what it's told, as Insights' does. */
class PanelControlsTest : FingerTest() {
    private data class Told(val scene: Int, val path: String, val value: Double)

    private val told = mutableListOf<Told>()

    // Draws the panels of the [chat], each change told put in its last turn, takes a finger along [path], and gives
    // back the turns as that leaves them. What's on the page then is looked at by [then].
    private fun touched(
        chat: List<SavedTurn>,
        then: () -> Unit = {},
        path: () -> List<Offset>,
    ): List<SavedTurn> {
        var turns by mutableStateOf(chat)
        touches({
            DrawnPanels(
                chats = listOf(turns),
                onSet = { scene, at, value ->
                    told += Told(scene, at, value)
                    turns = turns.dropLast(1) + turns.last().with(scene, at, value)
                },
            )
        }) {
            touch(path())
            rest()
            then()
        }
        return turns
    }

    @Test
    fun `a slider goes from stop to stop, and tells the page each with a tick`() {
        // given: shopping at 200 a month, which can go from 0 to 420 by 10
        val chat = sampleChats()[2]

        // when
        val after = touched(chat) { listOf(part(Shopping).at(Middle), part(Shopping).at(0f)) }

        // then
        val stops = chat.scene.first<ScenePart.Slider>().stops.all
        told.map { it.scene to it.path }.distinct() shouldContainExactly listOf(0 to "set/shopping")
        told.forEach { it.value shouldBeIn stops }
        told.map { it.value } shouldBe told.map { it.value }.distinct().sortedDescending()
        told.last().value shouldBe 0.0
        felt shouldBe List(told.size) { HapticFeedbackType.SegmentTick }
        // and what follows it has the last of them
        after.scene.first<ScenePart.Slider>().value.value shouldBe 0.0
        after.scene.first<ScenePart.Course>().tried?.label shouldBe "Shopping at 0.00\u00A0EUR"
    }

    @Test
    fun `a finger still on the stop it's at tells nothing`() {
        // given: at one end
        val chat = sampleChats()[2].moved("shopping", 0.0)

        // when
        touched(chat) { listOf(part(Shopping).at(0f)) }

        // then
        told shouldBe emptyList()
        felt shouldBe emptyList()
    }

    @Test
    fun `another view of a choice shows once the page has it`() {
        // given: on what each hundred went on
        val chat = twoViews().first()
        chat.scene.first<ScenePart.Choice>().shown shouldBe 0

        // when
        var chosen = false
        var row = Rect.Zero
        val after = touched(
            chat = chat,
            then = {
                chosen = isSelected("Since October")
                row = part("October 281.00\u00A0EUR, November 425.00\u00A0EUR")
            },
        ) { listOf(part("Since October").at(Middle)) }

        // then
        told shouldContainExactly listOf(Told(scene = 0, path = "view/what", value = 1.0))
        after.scene.first<ScenePart.Choice>().shown shouldBe 1
        chosen shouldBe true
        // a row of the other view
        row.isEmpty shouldBe false
    }

    private companion object {
        const val Shopping = "Shopping a month"
        const val Middle = 0.5f
    }
}

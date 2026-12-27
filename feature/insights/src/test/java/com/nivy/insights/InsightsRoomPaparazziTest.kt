package com.nivy.insights

import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.domain.Undoable
import com.nivy.insights.scene.sampleChat
import com.nivy.ui.testing.LargeTextPhone
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.PhoneWindow
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.UndoMessage
import com.nivy.wallet.ui.theme.components.PageFoot
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * Insights' page where there's little room, in light, with text twice as large: a chat on a phone 360 dp wide; on
 * one 320 dp wide an answer that broke off, with Try again and what the chat cost in the box, and over the
 * keyboard, where the cost has no room; and the message that the chat was cleared, over the box there too.
 */
class InsightsRoomPaparazziTest : PaparazziScreenshotTest(useDeviceResolution = true) {
    @Test
    fun `snapshot a chat with large text`() = page(chatState(chat, cost = 0.003), LargeTextPhone)

    @Test
    fun `snapshot an answer that broke off with large text on a narrow phone`() = page(Broken, Narrowest)

    @Test
    fun `snapshot an answer that broke off with large text over the keyboard`() =
        page(Broken, Narrowest, keyboard = 300.dp)

    @Test
    fun `snapshot the chat cleared with large text over the keyboard`() =
        page(pageState(), Narrowest, keyboard = 300.dp, cleared = true)

    private fun page(state: InsightsState, phone: DeviceConfig, keyboard: Dp = 0.dp, cleared: Boolean = false) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        snapshot(PaparazziTheme.Light) {
            PhoneWindow(keyboard = keyboard, navigationBar = NavigationBar) {
                NivyPreview(timeProvider = FixedTimeProvider(InsightsSample.Now)) {
                    val foot = remember { PageFoot() }
                    InsightsUi(state = state, lent = lentBy(), onEvent = {}, foot = foot)
                    UndoMessage(
                        done = Undoable.ClearedChat.takeIf { cleared },
                        categories = persistentListOf(),
                        onUndo = {},
                        foot = foot,
                    )
                }
            }
        }
    }

    private companion object {
        // Three buttons', as the pictures have it drawn.
        val NavigationBar = 48.dp

        val chat = runBlocking { sampleChat(3) }.today()

        val Broken = pageState(
            shows = InsightsShows.Answer(InsightsSample.answerSoFar(sentences = 2), AnswerProgress.Stopped),
            before = chat.take(1),
            question = InsightsSample.Question,
            cost = 0.003,
        )

        // 320 by 711 dp, as a phone 1,080 pixels wide is with everything on it made as large as it goes.
        val Narrowest = phoneAt2x(width = 640, height = 1_422).copy(fontScale = 2f)
    }
}

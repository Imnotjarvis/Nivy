package com.nivy.wallet.ui.component

import androidx.compose.ui.geometry.Offset
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** [TallRows]: the room the first and the last row keep around their text still takes a tap. */
class TallRowsTapTest : FingerTest() {
    @Test
    fun `a tap 12 dp over the first name, or under the last, opens its row`() {
        // given
        val opened = mutableListOf<String>()
        val away = Offset(0f, 24f) // at 2 pixels a dp

        // when
        touches({
            NivyPreview {
                ChartPanel(title = "Categories", legend = {}) {
                    TallRows {
                        listOf("Groceries", "Rent").forEach { name ->
                            InfoRow(title = name, value = "30.30 EUR", onOpen = { opened += name })
                        }
                    }
                }
            }
        }) {
            touch(listOf(part("Groceries").topCenter - away))
            touch(listOf(part("Rent").bottomCenter + away))
        }

        // then
        opened shouldBe listOf("Groceries", "Rent")
    }
}

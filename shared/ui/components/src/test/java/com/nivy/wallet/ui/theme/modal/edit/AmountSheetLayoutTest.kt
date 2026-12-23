package com.nivy.wallet.ui.theme.modal.edit

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.toSize
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.amount.AmountRules
import com.nivy.wallet.ui.component.amount.TypedAmount
import com.nivy.wallet.ui.component.amount.press
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.floats.shouldBeLessThan
import org.junit.Rule
import org.junit.Test

/** The sheet an amount is typed on, on a phone 360 by 640 dp, as a sum grows past what it can show. */
class AmountSheetLayoutTest {
    private lateinit var root: RootForTest
    private var typed by mutableStateOf(TypedAmount.of(12.5, AmountRules("EUR")))
    private var frame = emptyMap<String, Rect>()

    // Where each text on the sheet is, a frame at a time, from before the sum is typed.
    private val frames = mutableListOf<Map<String, Rect>>()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        frame = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).mapNotNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.let { it.text to node.place() }
        }.toMap()
        if (frames.isNotEmpty()) frames += frame
    }

    @Test
    fun `the keys stay where they are, under the finger, and what it comes to stays over them`() {
        // when, a number more on each frame
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(width = 720, height = 1_280))
        paparazzi.gif(start = 0, end = 1_000, fps = 25) {
            root = LocalView.current as RootForTest
            LaunchedEffect(Unit) {
                // At rest, its foot measured, before the first.
                repeat(RestFrames) { withFrameNanos {} }
                frames += frame
                repeat(MoreNumbers) {
                    typed = typed.press("+12.50")
                    withFrameNanos {}
                }
            }
            NivyPreview {
                // The keys ask the app for a setting of their own, which a preview doesn't have.
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    BoxWithConstraints {
                        AmountSheet(
                            visible = true,
                            title = Title,
                            typed = typed,
                            unit = "EUR",
                            onKey = {},
                            onEnter = {},
                            dismiss = {},
                        )
                    }
                }
            }
        }

        // then
        frames.map { it.filterKeys { text -> text in Keys } }.distinct() shouldHaveSize 1
        frames.first().keys shouldContainAll Keys
        val last = frames.last()
        last.getValue(Title).bottom shouldBeLessThan 0f
        last.getValue("= 162.50 EUR").bottom shouldBeLessThan last.getValue("7").top
    }

    private fun SemanticsNode.place() = Rect(positionInRoot, size.toSize())

    private companion object {
        const val Title = "Budget amount"
        const val RestFrames = 5
        const val MoreNumbers = 12
        val Keys = ('0'..'9').map { it.toString() } + listOf(".", "÷", "×", "−", "+", "Enter")
    }
}

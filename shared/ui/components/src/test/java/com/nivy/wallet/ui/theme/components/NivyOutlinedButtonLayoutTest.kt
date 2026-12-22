package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.nivy.ui.R
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test

/** An outlined button across a page, as a simulation's name has it, with a text of any length. In dp. */
class NivyOutlinedButtonLayoutTest {
    private lateinit var root: RootForTest
    private lateinit var button: Rect
    private lateinit var text: Rect

    @get:Rule
    val paparazzi = measuringPaparazzi {
        // Where both are, read while the frame is up.
        val nodes = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).map {
            it.config to Rect(it.positionInRoot / PxPerDp.toFloat(), it.size.toSize() / PxPerDp.toFloat())
        }
        button = nodes.single { it.first.getOrNull(SemanticsProperties.TestTag) == "button" }.second
        text = nodes.single { SemanticsProperties.Text in it.first }.second
    }

    @Test
    fun `a text on two lines keeps the room at the button's end`() {
        // given
        draw("First car")
        val line = text.height

        // when
        draw("A new car for the family, financed over five years")

        // then
        text.height shouldBeGreaterThan 1.5f * line
        button.right - text.right shouldBe (28f plusOrMinus Pixel)
    }

    private fun draw(name: String) {
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            NivyPreview {
                Column {
                    NivyOutlinedButton(
                        text = name,
                        iconStart = R.drawable.ic_vue_edu_calculator,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("button"),
                        onClick = {},
                    )
                }
            }
        }
    }

    private companion object {
        // Rounded to a whole pixel here and there.
        const val Pixel = 0.3f
    }
}

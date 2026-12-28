package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.toSize
import com.nivy.ui.R
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.transaction.PanelPiece
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test

/** Where a setting's row has its name and the value set, on a phone 411 dp wide. In dp. */
class SettingRowLayoutTest {
    private lateinit var root: RootForTest
    private var places = emptyMap<String, Rect>()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        // Read while the frame is up.
        places = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).mapNotNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.single()?.let {
                it.text to Rect(node.positionInRoot / PxPerDp.toFloat(), node.size.toSize() / PxPerDp.toFloat())
            }
        }.toMap()
    }

    @Test
    fun `a value beside its name is whole, also over half the row`() {
        // when
        draw("mistral-5-flash")

        // then
        places.getValue("mistral-5-flash").height shouldBe (Line plusOrMinus Pixel)
        places.getValue("mistral-5-flash").center.y shouldBe (places.getValue("Model").center.y plusOrMinus Pixel)
    }

    @Test
    fun `a value that leaves the name's word no room goes under it, both whole`() {
        // when
        draw("llama-3.3-70b-instruct:free")

        // then
        val name = places.getValue("Model")
        val value = places.getValue("llama-3.3-70b-instruct:free")
        name.height shouldBe (Line plusOrMinus Pixel)
        value.height shouldBe (Line plusOrMinus Pixel)
        value.top shouldBe (name.bottom + 4f plusOrMinus Pixel)
        value.right shouldBe (ScreenWidth - RowEnd plusOrMinus Pixel)
    }

    private fun draw(model: String) {
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            NivyPreview {
                Column { SettingRow(icon = R.drawable.ic_bot, name = "Model", value = model, piece = PanelPiece.Alone) }
            }
        }
    }

    private companion object {
        const val Line = 24f
        const val ScreenWidth = 1440 / PxPerDp.toFloat()

        // The panel's 16 dp from the screen's edge, and the row's 16 from the panel's.
        const val RowEnd = 32f

        // Rounded to a whole pixel here and there.
        const val Pixel = 0.6f
    }
}

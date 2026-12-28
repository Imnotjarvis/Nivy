package com.nivy.wallet.ui.theme.modal

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test

/** Where the icon picker's icons are, over its first section, which ends in a row of four. */
class IconPickerColumnsTest {
    private lateinit var root: RootForTest
    private lateinit var icons: List<Rect>

    @get:Rule
    val paparazzi = measuringPaparazzi {
        val names = NivyIconSections.flatMap { it.icons }.toSet()
        icons = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
            .filter { it.config.getOrNull(SemanticsProperties.TestTag) in names }
            .map { it.boundsInRoot }
    }

    @Test
    fun `every row is in the same five columns, from one side of the sheet to the other`() {
        // when
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = TallHeight))
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            NivyPreview {
                ChooseIconModal(visible = true, initialIcon = "loan", dismiss = {}) {}
            }
        }

        // then
        val rows = icons.groupBy { it.top }.values.map { it.size }
        rows shouldContain 4
        icons.map { it.left }.distinct() shouldHaveSize 5
        icons.maxOf { it.right } shouldBe (ScreenWidth - icons.minOf { it.left } plusOrMinus 1f)
    }

    private companion object {
        // In pixels, two a dp.
        const val ScreenWidth = 822f

        // As far as the first section's end: the tests' renderer can't draw the next one's first icon.
        const val TallHeight = 2_240
    }
}

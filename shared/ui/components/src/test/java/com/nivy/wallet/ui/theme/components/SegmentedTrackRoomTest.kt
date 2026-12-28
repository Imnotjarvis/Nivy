package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.dp
import com.nivy.ui.testing.NarrowPhone
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldBeStrictlyIncreasing
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.floats.shouldBeGreaterThan
import org.junit.Rule
import org.junit.Test

/** Where a [SegmentedTrack]'s options are as its words run out of room: in a dialog, on a phone 360 dp wide. */
class SegmentedTrackRoomTest {
    private lateinit var root: RootForTest
    private lateinit var options: List<Rect>

    @get:Rule
    val paparazzi = measuringPaparazzi {
        options = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
            .filter { SemanticsProperties.Selected in it.config }
            .map { it.boundsInRoot }
    }

    @Test
    fun `an option on two lines has the other as tall beside it`() {
        // given
        draw("One time", "Never")
        val line = options.first().height

        // when
        draw("One time", "Multiple times")

        // then
        options.map { it.top }.distinct() shouldHaveSize 1
        options.map { it.height }.distinct() shouldHaveSize 1
        options.first().height shouldBeGreaterThan 1.2f * line
    }

    @Test
    fun `a word with less than 8 dp at its sides has the options one under the other`() {
        // when
        draw("Once", "Repeating", "Financing")

        // then
        options.map { it.left }.distinct() shouldHaveSize 1
        options.map { it.top }.shouldBeStrictlyIncreasing()
    }

    private fun draw(vararg labels: String) {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            NivyPreview {
                Column {
                    SegmentedTrack(
                        labels = labels.toList(),
                        selected = 0,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    ) {}
                }
            }
        }
    }
}

package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.dp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/** How much of a long list is shown, and the chip that shows the rest. */
class ShowAllTest {
    private lateinit var root: RootForTest
    private var said = ""
    private var touched = Rect.Zero

    @get:Rule
    val paparazzi = measuringPaparazzi {
        val chip = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
            .single { SemanticsActions.OnClick in it.config }
        said = chip.config[SemanticsProperties.Text].single().text
        touched = chip.touchBoundsInRoot
    }

    @Test
    fun `five are all shown, and of six the first four, until they're asked for`() {
        shownOf(listOf(1, 2, 3, 4, 5), whole = false) shouldBe listOf(1, 2, 3, 4, 5)
        shownOf(listOf(1, 2, 3, 4, 5, 6), whole = false) shouldBe listOf(1, 2, 3, 4)
        shownOf(listOf(1, 2, 3, 4, 5, 6), whole = true) shouldBe listOf(1, 2, 3, 4, 5, 6)
    }

    @Test
    fun `the chip says how many there are, and answers a finger across 48 dp`() {
        // when
        Locale.setDefault(Locale.US)
        paparazzi.unsafeUpdateConfig(phoneAt2x())
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            NivyPreview { Box(Modifier.padding(40.dp)) { ShowAllChip(1_248) {} } }
        }

        // then: at 2 pixels a dp
        said shouldBe "Show all 1,248"
        touched.height shouldBe 48f * 2
    }
}

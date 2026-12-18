package com.nivy.accounts

import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.dp
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.assertMainScreenHeader
import com.nivy.ui.testing.measuringPaparazzi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AccountsEdgeTest {
    private lateinit var root: RootForTest

    @get:Rule
    val paparazzi = measuringPaparazzi { frame ->
        val list = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
            .single { SemanticsProperties.VerticalScrollAxisRange in it.config }
        assertEquals(0f, list.positionInRoot.y, 0f)
        assertEquals(frame.height, list.size.height)

        val top = (StatusBar * PxPerDp).toInt()
        frame.getSubimage(0, top, frame.width, frame.height - top).assertMainScreenHeader()
    }

    @Test
    fun `the list fills the screen and its header starts below the status bar`() {
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            WithNavigationBar(24.dp, statusBar = StatusBar.dp) {
                AccountsTabNonCompactUITest(dark = false)
            }
        }
    }

    private companion object {
        const val StatusBar = 32
    }
}

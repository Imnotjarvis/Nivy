package com.nivy.categories

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.nivy.ui.testing.PhoneWindow
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import io.kotest.matchers.floats.shouldBeGreaterThanOrEqual
import org.junit.Rule
import org.junit.Test

/** Categories with the phone's keyboard open, as while its search bar is typed in. */
class CategoriesKeyboardTest {
    private lateinit var root: RootForTest

    // From the last card to the bottom of the screen, the most it gets, in dp.
    private var underLastCard = 0f

    @get:Rule
    val paparazzi = measuringPaparazzi { frame ->
        val card = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).lastOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Shisha" }
        }
        if (card != null) {
            val under = (frame.height - card.positionInRoot.y - card.size.height) / PxPerDp.toFloat()
            underLastCard = maxOf(underLastCard, under)
        }
    }

    @Test
    fun `the last card scrolls clear of the keyboard`() {
        // when
        paparazzi.gif(start = 0, end = 500, fps = 20) {
            root = LocalView.current as RootForTest
            LaunchedEffect(Unit) {
                withFrameNanos {}
                val list = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
                    .first { SemanticsActions.ScrollBy in it.config }
                val scrollBy = checkNotNull(list.config[SemanticsActions.ScrollBy].action)
                scrollBy(0f, 100_000f)
                repeat(3) { withFrameNanos {} }
                // Back at the top: the page keeps where it was left, also for the tests after this one.
                scrollBy(0f, -100_000f)
            }
            PhoneWindow(keyboard = 300.dp) { CategoriesSample(isDark = false, searchBar = true) }
        }

        // then
        underLastCard shouldBeGreaterThanOrEqual 300f
    }
}

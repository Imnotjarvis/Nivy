package com.nivy.home

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PageHeader
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/** Home's menu button sits where the tabs' headers have theirs. */
class HomeHeaderLayoutTest {
    private var frame: BufferedImage? = null

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `the menu button lines up with the tabs' buttons`() {
        // when
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    MoreMenu(expanded = false, headerExpanded = true, setExpanded = {})
                }
            }
        }

        // then
        PageHeader.measure(frame!!).assertMainScreenHeader(hasTitle = false)
    }
}

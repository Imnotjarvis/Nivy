package com.nivy.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** Settings' arrow and title sit where every page's do, with the version at the end. */
class SettingsHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the header is where every page has it`() = assertHeader {
        NivyPreview {
            CompositionLocalProvider(LocalContext provides ActivityStandIn(LocalContext.current)) {
                UI(state = SampleSettingsState, onEvent = {})
            }
        }
    }
}

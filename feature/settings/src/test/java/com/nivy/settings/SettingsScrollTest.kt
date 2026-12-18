package com.nivy.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsScrollTest {
    private lateinit var root: RootForTest
    private lateinit var activity: ActivityStandIn
    private val toolbar = mutableListOf<Pair<Boolean, Boolean>>()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        val nodes = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
        val back = nodes.any { it.config.getOrNull(SemanticsProperties.TestTag) == "toolbar_back" }
        val version = nodes.any { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any {
                it.text.contains(activity.buildVersionName)
            }
        }
        toolbar += back to version
    }

    @Test
    fun `the back button and build number scroll away with the Settings title`() {
        paparazzi.gif(start = 0, end = 680, fps = 10) {
            WithNavigationBar(24.dp, statusBar = 42.dp) {
                NivyPreview(theme = Theme.AMOLED_DARK) {
                    root = LocalView.current as RootForTest
                    activity = ActivityStandIn(LocalContext.current)
                    LaunchedEffect(Unit) {
                        withFrameNanos {}
                        val list = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
                            .single { SemanticsActions.ScrollBy in it.config }
                        checkNotNull(list.config[SemanticsActions.ScrollBy].action)(0f, (228 * PxPerDp).toFloat())
                    }
                    CompositionLocalProvider(LocalContext provides activity) {
                        UI(currencyCode = "EUR", theme = Theme.AMOLED_DARK, lockApp = false, onSetCurrency = {})
                    }
                }
            }
        }
        assertEquals("At the top", true to true, toolbar.first())
        assertEquals("At Exchange rates", false to false, toolbar.last())
    }
}

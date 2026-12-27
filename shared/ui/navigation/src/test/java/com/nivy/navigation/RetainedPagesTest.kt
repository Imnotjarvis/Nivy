package com.nivy.navigation

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.retain.LocalRetainedValuesStoreProvider
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.retain.retainManagedRetainedValuesStore
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestBack
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What a page retains, while the pages aren't on screen and once it's left. */
class RetainedPagesTest : PageTapTest() {
    private val navigation = Navigation()
    private var locked by mutableStateOf(false)
    private var activityIsThere by mutableStateOf(true)

    @Test
    fun `it's kept while the app is locked, as often as that is`() {
        // when
        open(tap("0"), lock, unlock, tap("1"), lock, unlock)

        // then
        words shouldBe listOf("2")
    }

    @Test
    fun `it's kept as Android recreates the activity, locked or not`() {
        // when
        open(tap("0"), destroy, create, tap("1"), lock, destroy, create, unlock)

        // then
        words shouldBe listOf("2")
    }

    @Test
    fun `it goes with the page, and the same one opened again starts anew`() {
        // when
        open(tap("0"), lock, unlock, { navigation.back() }, { navigation.navigateTo(SettingsScreen) })

        // then
        words shouldBe listOf("0")
    }

    private val lock = { locked = true }
    private val unlock = { locked = false }
    private val destroy = { activityIsThere = false }
    private val create = { activityIsThere = true }

    private fun open(vararg steps: () -> Unit) {
        navigation.navigateTo(MainScreen)
        navigation.navigateTo(SettingsScreen)
        tapThrough(*steps) {
            CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides TestBack()) {
                // What's kept of the activity's own as Android recreates it.
                val ofActivity = retainManagedRetainedValuesStore()
                if (activityIsThere) LocalRetainedValuesStoreProvider(ofActivity) { Pages() }
            }
        }
    }

    /** The pages as the activity has them, each in a box like its theme's, which draws it once it's measured. */
    @Composable
    private fun Pages() {
        val kept = retainManagedRetainedValuesStore()
        if (!locked) {
            LocalRetainedValuesStoreProvider(kept) {
                NavigationRoot(navigation) { screen ->
                    BoxWithConstraints {
                        if (screen == SettingsScreen) CountingPage(Modifier.size(maxWidth, maxHeight))
                    }
                }
            }
        }
    }

    /** Reads how many times it was tapped. */
    @Composable
    private fun CountingPage(modifier: Modifier = Modifier) {
        val taps = retain { Taps() }
        BasicText(text = "${taps.count}", modifier = modifier.clickable { taps.count++ })
    }

    private class Taps {
        var count by mutableIntStateOf(0)
    }
}

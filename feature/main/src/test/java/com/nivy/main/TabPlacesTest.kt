package com.nivy.main

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nivy.navigation.MainScreen
import com.nivy.navigation.SettingsScreen
import com.nivy.ui.testing.BackToPageTest
import com.nivy.wallet.data.model.MainTab
import io.kotest.assertions.withClue
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Where a tab is, left scrolled down, once it's back. */
class TabPlacesTest : BackToPageTest() {
    private var tab by mutableStateOf(MainTab.HOME)

    @Test
    fun `after another tab, Home and Accounts are where they were left, Budget and Trends at their top`() {
        val kept = MainTab.entries.filter { shown ->
            val (left, found) = after(shown) {
                tab = if (shown == MainTab.TRENDS) MainTab.HOME else MainTab.TRENDS
            }
            withClue("$shown, left at $left") { found shouldBe if (found == 0f) 0f else left }
            found > 0f
        }

        kept shouldBe listOf(MainTab.HOME, MainTab.ACCOUNTS)
    }

    @Test
    fun `after a page opened from it, every tab is where it was left`() {
        MainTab.entries.forEach { shown ->
            val (left, found) = after(shown) { navigation.navigateTo(SettingsScreen) }
            withClue(shown) { found shouldBe left }
        }
    }

    // How far down [shown] is as it's left, for what [leave] shows, and once it's back.
    private fun after(shown: MainTab, leave: () -> Unit): Pair<Float, Float> {
        tab = shown
        var left = 0f
        go(
            scrollDown,
            {
                left = checkNotNull(places.last())
                leave()
            },
            {
                tab = shown
                navigation.back()
            },
        ) { screen ->
            if (screen == MainScreen) {
                TabPages(tab) { _, content ->
                    LazyColumn(content.fillMaxSize()) { items(20) { Spacer(Modifier.height(100.dp)) } }
                }
            } else {
                BasicText("Another page")
            }
        }
        left shouldBeGreaterThan 0f
        return left to checkNotNull(places.last())
    }
}

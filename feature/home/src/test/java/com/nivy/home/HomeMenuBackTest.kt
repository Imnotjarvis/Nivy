package com.nivy.home

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.navigation.SettingsScreen
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.collections.shouldNotContainAnyOf
import org.junit.Test
import org.junit.runner.RunWith

/** Home's menu once another screen has been open over it: Back finds Home with the menu closed. */
@RunWith(TestParameterInjector::class)
class HomeMenuBackTest : PageTapTest() {
    private val navigation = Navigation().apply { navigateTo(MainScreen) }

    // Insights' view model has a store of its own beside this one: nothing here asks for any.
    private val activity = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    @Test
    fun `the menu is closed after Back from the screen a row opened`(
        @TestParameter("Search", "Settings", "Categories", "Planned payments", "Loans", "Insights") row: String,
    ) = closedAfter { tap(row)() }

    @Test
    fun `it's closed after Back from a screen that something else opened over it, as a notification`() =
        closedAfter { navigation.navigateTo(SettingsScreen) }

    @Test
    fun `it closes with Back pressed before a row's screen is there`() {
        // when
        tapThrough(
            tapNamed(QuickAccess),
            {
                words shouldContainAll Rows
                tap("Settings")()
                navigation.back()
            },
        ) {
            App()
        }

        // then
        words shouldContain Balance
        words shouldNotContainAnyOf Rows
    }

    // Opens the menu, then another screen over it as [open] does, and goes back.
    private fun closedAfter(open: () -> Unit) {
        // when
        tapThrough(
            tapNamed(QuickAccess),
            {
                words shouldContainAll Rows
                open()
            },
            {
                words shouldContain OtherScreen
                words shouldNotContain Balance
                navigation.back()
            },
        ) {
            App()
        }

        // then
        words shouldContain Balance
        words shouldNotContainAnyOf Rows + OtherScreen
    }

    // Home, and a screen that only says it's another in place of the others.
    @Composable
    private fun App() = NivyPreview(timeProvider = FullHomeDay) {
        val box = this
        CompositionLocalProvider(LocalViewModelStoreOwner provides activity) {
            NavigationRoot(navigation) { screen ->
                if (screen == MainScreen) {
                    box.HomeUi(uiState = FullHome.copy(insights = true), onEvent = {})
                } else {
                    Text(OtherScreen)
                }
            }
        }
    }

    private companion object {
        const val QuickAccess = "Quick access"
        const val Balance = "Active balance"
        const val OtherScreen = "Another screen"
        val Rows = listOf("Search", "Settings", "Categories", "Planned payments", "Loans", "Insights")
    }
}

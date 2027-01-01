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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestBack
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID

/** What a page saves, as how far it's scrolled: while it isn't on screen, and once it's left. */
class SavedPagesTest : PageTapTest() {
    private var navigation by mutableStateOf(opened())
    private var locked by mutableStateOf(false)
    private var activityIsThere by mutableStateOf(true)
    private val back = TestBack()

    @Test
    fun `it's kept while other pages cover it, those of its own kind too`() {
        // given: an account's page, another's over it, and Settings over that
        open(
            { navigation.navigateTo(account(1)) },
            tap("0"),
            { navigation.navigateTo(account(2)) },
            tap("0"),
            tap("1"),
            { navigation.navigateTo(SettingsScreen) },
            { words shouldBe listOf("0") },
            // when
            back::letGo,
            { words shouldBe listOf("2") },
            back::letGo,
        )

        // then
        words shouldBe listOf("1")
    }

    @Test
    fun `it's there behind the page over it while Back is held, and after, gone back or not`() {
        open(
            tap("0"),
            { navigation.navigateTo(ExchangeRatesScreen) },
            { back.hold(progress = 1f) },
            { words shouldContainExactlyInAnyOrder listOf("0", "1") },
            back::carryBack,
            { back.hold(progress = 1f) },
            back::letGo,
        )

        words shouldBe listOf("1")
    }

    @Test
    fun `it's kept while the app is locked, on screen or covered`() {
        open(tap("0"), lock, unlock, { navigation.navigateTo(ExchangeRatesScreen) }, lock, unlock, back::letGo)

        words shouldBe listOf("1")
    }

    @Test
    fun `it's kept as Android recreates the activity, locked or not, on screen or covered`() {
        open(
            tap("0"),
            destroy,
            create,
            tap("1"),
            { navigation.navigateTo(ExchangeRatesScreen) },
            destroy,
            create,
            lock,
            destroy,
            create,
            unlock,
            back::letGo,
        )

        words shouldBe listOf("2")
    }

    @Test
    fun `it goes with the page, and the same one opened again starts anew`() {
        open(tap("0"), back::letGo, { navigation.navigateTo(SettingsScreen) })

        words shouldBe listOf("0")
    }

    @Test
    fun `it goes with a page left while another covers it, or the app is locked`() {
        val home = {
            navigation.resetBackStack()
            navigation.navigateTo(MainScreen)
        }
        open(
            tap("0"),
            { navigation.navigateTo(ExchangeRatesScreen) },
            home,
            { navigation.navigateTo(SettingsScreen) },
            { words shouldBe listOf("0") },
            tap("0"),
            lock,
            home,
            unlock,
            { navigation.navigateTo(SettingsScreen) },
        )

        words shouldBe listOf("0")
    }

    @Test
    fun `none of it is there once Android has closed the app, whose pages went with it`() {
        open(
            tap("0"),
            destroy,
            { navigation = Navigation().apply { navigateTo(MainScreen) } },
            create,
            { navigation.navigateTo(SettingsScreen) },
        )

        words shouldBe listOf("0")
    }

    private val lock = { locked = true }
    private val unlock = { locked = false }
    private val destroy = { activityIsThere = false }
    private val create = { activityIsThere = true }

    // Settings over the app's home.
    private fun opened() = Navigation().apply {
        navigateTo(MainScreen)
        navigateTo(SettingsScreen)
    }

    private fun account(id: Long) = TransactionsScreen(accountId = UUID(0, id))

    private fun open(vararg steps: () -> Unit) = tapThrough(*steps) {
        CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides back) {
            // What Android keeps of the activity as it recreates it, or closes the app.
            val ofActivity = rememberSaveableStateHolder()
            if (activityIsThere) ofActivity.SaveableStateProvider("activity") { Pages() }
        }
    }

    /** The pages as the activity has them, each in a box like its theme's, which draws it once it's measured. */
    @Composable
    private fun Pages() {
        val saved = rememberSaveableStateHolder()
        if (!locked) {
            NavigationRoot(navigation, saved) { screen ->
                BoxWithConstraints {
                    if (screen != MainScreen) CountingPage(Modifier.size(maxWidth, maxHeight))
                }
            }
        }
    }

    /** Reads how many times it was tapped. */
    @Composable
    private fun CountingPage(modifier: Modifier = Modifier) {
        var taps by rememberSaveable { mutableIntStateOf(0) }
        BasicText(text = "$taps", modifier = modifier.clickable { taps++ })
    }
}

package com.nivy.wallet.ui.theme.modal

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.navigation.Screen
import com.nivy.navigation.SettingsScreen
import com.nivy.ui.testing.FingerTest
import com.nivy.ui.testing.TestBack
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A finger down the screen while a dialog is open: from anywhere, the dim too, it's the dialog that
 * comes down and closes. Its page stays where it is, and what's behind that never shows.
 */
@RunWith(TestParameterInjector::class)
class SheetSwipeTest : FingerTest() {
    private val navigation = Navigation().apply {
        navigateTo(MainScreen)
        navigateTo(SettingsScreen)
    }
    private var open by mutableStateOf(true)
    private var closable = true
    private var asked = 0
    private val composed = mutableListOf<Screen?>()

    enum class From { Dim, Sheet, Actions }

    @Test
    fun `the dialog closes, and only it`(@TestParameter from: From) {
        // when
        touch({ Page() }) { downFrom(from) }

        // then
        asked shouldBe 1
        open shouldBe false
        navigation.currentScreen shouldBe SettingsScreen
        composed shouldContainExactly listOf(SettingsScreen)
    }

    @Test
    fun `one that only waits slides back into its place`() {
        closable = false
        var before = 0f
        var after = 0f

        // when
        touches({ Page() }) {
            before = part(Title).top
            touch(downFrom(From.Sheet))
            rest()
            after = part(Title).top
        }

        // then
        asked shouldBe 1
        after shouldBe before
    }

    @Test
    fun `a tap on the dim still closes it`() {
        // when
        touch({ Page() }) { listOf(downFrom(From.Dim).first()) }

        // then
        open shouldBe false
        navigation.currentScreen shouldBe SettingsScreen
    }

    // 200 dp down, past the point where it closes.
    private fun downFrom(from: From): List<Offset> {
        val start = when (from) {
            From.Dim -> Offset(x = 400f, y = 200f)
            From.Sheet -> part(Title).center
            From.Actions -> part(Action).center
        }
        return listOf(start, start + Offset(x = 0f, y = 400f))
    }

    @Composable
    private fun Page() = CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides TestBack()) {
        NavigationRoot(navigation) { screen ->
            LaunchedEffect(Unit) { composed += screen }
            NivyPreview {
                Box(Modifier.fillMaxSize()) {
                    NivyModal(
                        visible = open && screen == SettingsScreen,
                        dismiss = {
                            asked++
                            open = !closable
                        },
                        primaryAction = { Text(Action) },
                        closable = closable,
                    ) {
                        Text(Title)
                        Spacer(Modifier.height(300.dp))
                    }
                }
            }
        }
    }

    private companion object {
        const val Title = "Title"
        const val Action = "Action"
    }
}

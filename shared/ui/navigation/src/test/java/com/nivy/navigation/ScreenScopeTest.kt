package com.nivy.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.phoneAt2x
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test

/** How long a screen's own view models live, as pages open over it, go back, or are left at once. */
class ScreenScopeTest {
    private val navigation = Navigation().apply { navigateTo(MainScreen) }

    // The view models made so far, in turn, by their screen; and those cleared.
    private val made = mutableListOf<Screen>()
    private val cleared = mutableListOf<Screen>()

    // Whether the pages show: they don't while the app is locked.
    private var unlocked by mutableStateOf(true)

    private val activity = object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
        override val viewModelStore = ViewModelStore()
        override val defaultViewModelProviderFactory =
            viewModelFactory { initializer { Model(checkNotNull(navigation.currentScreen)) } }
    }

    @get:Rule
    val paparazzi = measuringPaparazzi {}

    @Test
    fun `Insights keeps its view models under another page, which has none of its own once it's covered`() = play(
        { navigation.navigateTo(InsightsScreen) },
        { navigation.navigateTo(PaymentAppsScreen) },
        { cleared.shouldContainExactly() },
        { navigation.navigateTo(PaymentsCaughtScreen) },
        { cleared shouldContainExactly listOf(PaymentAppsScreen) },
        { navigation.back() },
        { navigation.back() },
        {
            // then: made anew as it's back, but for Insights
            made shouldContainExactly
                listOf(InsightsScreen, PaymentAppsScreen, PaymentsCaughtScreen, PaymentAppsScreen)
            cleared shouldContainExactly listOf(PaymentAppsScreen, PaymentsCaughtScreen, PaymentAppsScreen)
        },
    )

    @Test
    fun `gone back from, Insights' are cleared, and it starts anew the next time`() = play(
        { navigation.navigateTo(InsightsScreen) },
        { navigation.back() },
        { cleared shouldContainExactly listOf(InsightsScreen) },
        { navigation.navigateTo(InsightsScreen) },
        { made shouldContainExactly listOf(InsightsScreen, InsightsScreen) },
    )

    @Test
    fun `left for home from the page over it, Insights' are cleared, and it starts anew the next time`() = play(
        { navigation.navigateTo(InsightsScreen) },
        { navigation.navigateTo(PaymentAppsScreen) },
        {
            navigation.resetBackStack()
            navigation.navigateTo(MainScreen)
        },
        { cleared.toSet() shouldBe setOf(InsightsScreen, PaymentAppsScreen) },
        { navigation.navigateTo(InsightsScreen) },
        { made shouldContainExactly listOf(InsightsScreen, PaymentAppsScreen, InsightsScreen) },
    )

    @Test
    fun `Insights' stay while the app is locked, on screen or covered, but not once it's left meanwhile`() = play(
        { navigation.navigateTo(InsightsScreen) },
        { unlocked = false },
        { unlocked = true },
        {
            made shouldContainExactly listOf(InsightsScreen)
            cleared.shouldContainExactly()
            unlocked = false
        },
        {
            navigation.resetBackStack()
            navigation.navigateTo(MainScreen)
            unlocked = true
        },
        { cleared shouldContainExactly listOf(InsightsScreen) },
    )

    // Does [steps] in turn, each once what the one before it opened is there.
    private fun play(vararg steps: () -> Unit) {
        var done = 0
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        paparazzi.gif(start = 0, end = (steps.size + 1) * StepMillis, fps = Fps) {
            LaunchedEffect(Unit) {
                steps.forEach { step ->
                    repeat(StepFrames) { withFrameNanos {} }
                    step()
                    done++
                }
            }
            CompositionLocalProvider(LocalViewModelStoreOwner provides activity) {
                NivyMaterial3Theme(dark = false) {
                    if (unlocked) {
                        NavigationRoot(navigation) { screen ->
                            if (screen?.isLegacy == false) screenScopedViewModel<Model>()
                        }
                    }
                }
            }
        }
        withClue("the steps were done by the last frame") { done shouldBe steps.size }
    }

    private inner class Model(private val screen: Screen) : ViewModel() {
        init {
            made += screen
        }

        override fun onCleared() {
            cleared += screen
        }
    }

    private companion object {
        // A step has the time a page takes to come or to go.
        const val Fps = 25
        const val StepFrames = 10
        const val StepMillis = 1_000L * StepFrames / Fps
    }
}

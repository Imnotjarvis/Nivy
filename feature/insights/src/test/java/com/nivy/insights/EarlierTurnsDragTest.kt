package com.nivy.insights

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.insights.scene.sampleChat
import com.nivy.navigation.InsightsScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.ui.testing.FingerTest
import com.nivy.ui.testing.TestBack
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** A finger that drags a long chat down to its top, in the app's own navigation, where a drag there goes back. */
class EarlierTurnsDragTest : FingerTest() {
    private val long = longChat(runBlocking { sampleChat(1) })
    private val navigation = Navigation().apply {
        navigateTo(MainScreen)
        navigateTo(InsightsScreen)
    }
    private val activity = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }
    private val back = TestBack()
    private val seen = SeenOnFrames()
    private val scroll = ScrollState(AtLastQuestion)
    private var state by mutableStateOf(chatState(long))

    @Test
    fun `while turns are left off the page, a drag past its top brings them, and the page stays where it is`() {
        // at the pace of a finger, and all at once, as after a slow frame
        listOf(20, 2).forEach { moves ->
            // given
            state = chatState(long).copy(earlier = 14)

            // when
            dragDown(moves)

            // then: ten more came over those there, which the drag goes on through
            state.earlier shouldBe 4
            scroll.value shouldBeGreaterThan 0
            seen.placesOf(Title) shouldHaveSize 1
            navigation.currentScreen shouldBe InsightsScreen
        }
    }

    @Test
    fun `with all of them there, a drag past its top takes the page down, and goes back`() {
        // given
        state = chatState(long)

        // when
        dragDown(moves = 20)

        // then
        seen.placesOf(Title).run { max() - min() } shouldBeGreaterThan 100f
        navigation.currentScreen shouldBe MainScreen
    }

    // Drags the page down by 300 dp in so many [moves], from a little under the top of the turns on it.
    private fun dragDown(moves: Int) = touches({ Page() }) {
        scroll.dispatchRawDelta((NearTop - scroll.value).toFloat())
        rest()
        seen.startAnew()
        touch(listOf(Offset(400f, 500f), Offset(400f, 1_100f)), legFrames = moves)
        rest()
    }

    @Composable
    private fun Page() {
        seen.Watch()
        NivyPreview(timeProvider = Time) {
            CompositionLocalProvider(
                LocalViewModelStoreOwner provides activity,
                LocalOnBackPressedDispatcherOwner provides back,
            ) {
                NavigationRoot(navigation) { screen ->
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        if (screen is InsightsScreen) {
                            InsightsUi(state = state, lent = lentBy(), onEvent = ::onEvent, scroll = scroll)
                        }
                    }
                }
            }
        }
    }

    // As the view model brings them.
    private fun onEvent(event: InsightsEvent) {
        if (event == InsightsEvent.ShowEarlier) state = state.copy(earlier = maxOf(state.earlier - 10, 0))
    }

    private companion object {
        const val Title = "Insights"
        const val NearTop = 50
        val Time = FixedTimeProvider(InsightsSample.Now)
    }
}

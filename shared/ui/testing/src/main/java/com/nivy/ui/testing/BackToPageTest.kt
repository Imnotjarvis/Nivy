package com.nivy.ui.testing

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import app.cash.paparazzi.DeviceConfig
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.DeviceTimeProvider
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.navigation.Screen
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.shouldBe

/**
 * A test of where a page is found: Back finds it where it was left, from its first frame, and opened anew it
 * starts at its top. The pages are drawn on a phone low enough for them to scroll.
 */
abstract class BackToPageTest : PageTapTest() {
    protected val navigation = Navigation().apply { navigateTo(MainScreen) }

    protected open val phone: DeviceConfig = phoneAt2x(height = 900)

    private val activity = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    /** How far down the page is on each frame so far; null on one without a page that scrolls, or with two. */
    protected val places = mutableListOf<Float?>()

    /** How far down the page is now, or the sheet that's open over it. */
    protected val topPlace: Float get() = scrolls.last().place

    // What scrolls on the last frame: the page, then the sheet over it.
    private var scrolls = emptyList<SemanticsNode>()

    override fun onFrame(root: RootForTest) {
        scrolls = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).filter {
            SemanticsProperties.VerticalScrollAxisRange in it.config && SemanticsActions.ScrollBy in it.config
        }
        places += scrolls.singleOrNull()?.place
    }

    /** Scrolls the page down by a third of the screen, or the sheet that's open over it. */
    protected val scrollDown: () -> Unit = { scrollBy(phone.screenHeight / 3f) }

    /** Scrolls it to its end. */
    protected val scrollToEnd: () -> Unit = { scrollBy(100f * phone.screenHeight) }

    private fun scrollBy(pixels: Float) {
        checkNotNull(scrolls.last().config[SemanticsActions.ScrollBy].action)(0f, pixels)
    }

    /**
     * [screen]'s [page], left scrolled down for the one [open] opens over it, is there once it's gone back to.
     * What's to do on it before it's scrolled is [first].
     */
    protected fun foundWhereItWasLeft(
        screen: Screen,
        timeProvider: TimeProvider = DeviceTimeProvider(),
        first: () -> Unit = {},
        open: () -> Unit,
        page: @Composable BoxWithConstraintsScope.() -> Unit,
    ) {
        var left: Float? = null
        var back = 0
        go(
            { if (navigation.currentScreen != screen) navigation.navigateTo(screen) },
            first,
            scrollDown,
            { left = places.last() },
            open,
            {
                places.last() shouldBe null
                back = places.size
                navigation.back()
            },
            timeProvider = timeProvider,
        ) { if (it == screen) page() else BasicText("Another page") }

        checkNotNull(left) shouldBeGreaterThan 0f
        places.drop(back).filterNotNull().distinct() shouldBe listOf(left)
    }

    /** [screen]'s [page], left for good scrolled down, after what's [first], and opened again, starts at its top. */
    protected fun startsAtItsTop(
        screen: Screen,
        timeProvider: TimeProvider = DeviceTimeProvider(),
        first: () -> Unit = {},
        page: @Composable BoxWithConstraintsScope.() -> Unit,
    ) {
        var left: Float? = null
        var again = 0
        go(
            { navigation.navigateTo(screen) },
            first,
            scrollDown,
            {
                left = places.last()
                navigation.back()
            },
            {
                again = places.size
                navigation.navigateTo(screen)
            },
            timeProvider = timeProvider,
        ) { if (it == screen) page() else BasicText("Another page") }

        checkNotNull(left) shouldBeGreaterThan 0f
        places.drop(again).filterNotNull().distinct() shouldBe listOf(0f)
    }

    /** Does [steps] in turn on the app's pages, each drawn by [page]. */
    protected fun go(
        vararg steps: () -> Unit,
        timeProvider: TimeProvider = DeviceTimeProvider(),
        page: @Composable BoxWithConstraintsScope.(Screen) -> Unit,
    ) = tapThrough(*steps, phone = phone) {
        NivyPreview(timeProvider = timeProvider) {
            CompositionLocalProvider(LocalViewModelStoreOwner provides activity) {
                NavigationRoot(navigation) { shown -> BoxWithConstraints { page(checkNotNull(shown)) } }
            }
        }
    }

    private val SemanticsNode.place get() = config[SemanticsProperties.VerticalScrollAxisRange].value()
}

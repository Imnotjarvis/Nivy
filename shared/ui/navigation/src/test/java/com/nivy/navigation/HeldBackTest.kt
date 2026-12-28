package com.nivy.navigation

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nivy.base.model.TransactionType
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.design.system.colors.CardDark
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.design.utils.LocalPageHasStatusBar
import com.nivy.ui.testing.TestBack
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.phoneAt2x
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.util.UUID

/**
 * Back held on a page, or the page swiped down: it shrinks, or comes down, off the page behind it,
 * dimmed, and closes from there once it's let go. Each page is one plain color, read from the pixels.
 */
class HeldBackTest {
    private val navigation = Navigation().apply { navigateTo(MainScreen) }
    private val back = TestBack()
    private lateinit var frame: BufferedImage
    private var resumed = mutableListOf<Screen>()
    private var started = mutableListOf<Screen>()
    private var composed = mutableListOf<Screen>()
    private var gone = mutableListOf<Screen>()
    private var taken = mutableListOf<Screen>()
    private val statusBars = mutableMapOf<Screen, () -> Boolean>()
    private var frames = 0

    @get:Rule
    val paparazzi = measuringPaparazzi {
        frame = it
        frames++
    }

    @Before
    fun setup() {
        AppCornerRadius.setting = 24.dp
        navigation.navigateTo(Account)
    }

    @After
    fun tearDown() {
        AppCornerRadius.setting = null
    }

    @Test
    fun `held from the left edge, the page is a tenth smaller, 8 dp from the right one, over the one behind`() {
        play {
            back.hold(1f)
            rest()

            // then: 411 dp wide, at 90% it's 370, from 33 to 403; 891 dp tall, from 45 to 846
            at(x = 31, y = 400) shouldLookLike MainColor.behind()
            at(x = 35, y = 400) shouldLookLike AccountColor
            at(x = 401, y = 400) shouldLookLike AccountColor
            at(x = 405, y = 400) shouldLookLike MainColor.behind()
            at(x = 200, y = 42) shouldLookLike MainColor.behind()
            at(x = 200, y = 47) shouldLookLike AccountColor
            at(x = 200, y = 844) shouldLookLike AccountColor
            at(x = 200, y = 849) shouldLookLike MainColor.behind()
            // Its corners are the app's.
            at(x = 36, y = 48) shouldLookLike MainColor.behind()
            at(x = 45, y = 57) shouldLookLike AccountColor
        }
    }

    @Test
    fun `held from the right edge, the page goes left, and straight back for the button`() {
        play {
            back.hold(1f, BackEventCompat.EDGE_RIGHT)
            rest()
            at(x = 6, y = 400) shouldLookLike MainColor.behind()
            at(x = 10, y = 400) shouldLookLike AccountColor
            at(x = 380, y = 400) shouldLookLike MainColor.behind()

            back.carryBack()
            rest()
            back.hold(1f, BackEventCompat.EDGE_NONE)
            rest()
            at(x = 18, y = 400) shouldLookLike MainColor.behind()
            at(x = 23, y = 400) shouldLookLike AccountColor
            at(x = 388, y = 400) shouldLookLike AccountColor
            at(x = 393, y = 400) shouldLookLike MainColor.behind()
        }
    }

    @Test
    fun `let go, the page is gone in 150 ms, and the one behind is as bright as ever`() {
        play {
            back.hold(1f)
            rest()

            back.letGo()
            navigation.currentScreen shouldBe MainScreen
            millisTo { at(x = 200, y = 400).looksLike(MainColor) && at(x = 6, y = 400).looksLike(MainColor) }
                .let { withClue("closed in $it ms") { (it in 120..180) shouldBe true } }
        }
    }

    @Test
    fun `carried back to the edge, the page is in its place, and the one behind gone`() {
        play {
            back.hold(1f)
            rest()

            back.carryBack()
            rest()

            navigation.currentScreen shouldBe Account
            at(x = 1, y = 400) shouldLookLike AccountColor
            at(x = 410, y = 890) shouldLookLike AccountColor
            // Covered by then, it's left once the library's own transition has ended.
            rest()
            gone shouldContainExactly listOf(MainScreen)
        }
        // Once each: held, the page kept what it was, and the one behind only waited.
        composed shouldContainExactly listOf(Account, MainScreen)
        resumed shouldContainExactly listOf(Account)
    }

    @Test
    fun `the page behind takes no Back, and does what it does as it's shown only once it is`() {
        play {
            back.hold(0.5f)
            rest()
            started shouldContainExactly listOf(Account)
            resumed shouldContainExactly listOf(Account)

            back.letGo()
            rest()
            resumed shouldContainExactly listOf(Account, MainScreen)
            // Main's own BackHandler.
            taken shouldBe emptyList()
            back.letGo()
            taken shouldContainExactly listOf(MainScreen)
            back.left shouldBe 0
        }
    }

    @Test
    fun `the status bar's icons are those of the page under it`() {
        play {
            underStatusBar() shouldContainExactly listOf(Account)

            back.hold(1f)
            rest()
            underStatusBar() shouldContainExactly listOf(MainScreen)

            back.carryBack()
            rest()
            underStatusBar() shouldContainExactly listOf(Account)

            back.hold(1f)
            rest()
            back.letGo()
            // The account's page still leaves.
            frames(3)
            underStatusBar() shouldContainExactly listOf(MainScreen)
        }
    }

    @Test
    fun `a page that takes Back itself stays in its place while it's held, and takes it`() {
        accountTakesBack = true
        play {
            back.hold(1f)
            rest()
            at(x = 1, y = 400) shouldLookLike AccountColor

            back.letGo()
            taken shouldContainExactly listOf(Account)
            navigation.currentScreen shouldBe Account
        }
        composed shouldContainExactly listOf(Account)
    }

    @Test
    fun `a second Back doesn't leave the app before the page it uncovered takes it`() {
        play {
            (0..BackToMainFrames).forEach { framesApart ->
                navigation.navigateTo(Account)
                rest()
                back.letGo()
                frames(framesApart)
                back.letGo()
                withClue("$framesApart frames apart") { back.left shouldBe 0 }
                rest()
            }
        }
    }

    @Test
    fun `with nowhere to go back to, Back is Android's`() {
        mainTakesBack = false
        play {
            back.letGo()
            rest()
            navigation.currentScreen shouldBe MainScreen

            back.letGo()
            back.left shouldBe 1
        }
    }

    @Test
    fun `Back pressed twice in a row goes back twice, each page over the one it uncovers`() {
        navigation.navigateTo(Transaction)
        play {
            back.letGo()
            frames(3)
            back.letGo()
            frames(2)

            // then: the transaction's page still fades, over the account's, over Main
            navigation.currentScreen shouldBe MainScreen
            withClue("the pages, one through the other") {
                val seen = Color(at(x = 200, y = 200))
                (seen.blue > MainColor.blue && seen.green > MainColor.green) shouldBe true
            }
            rest()
            at(x = 200, y = 400) shouldLookLike MainColor
            back.left shouldBe 0
        }
    }

    @Test
    fun `over another of its kind, the page shrinks alone, as the two share what they show`() {
        navigation.navigateTo(Account.copy(accountId = UUID.randomUUID()))
        play {
            back.hold(1f)
            rest()

            composed.count { it is TransactionsScreen } shouldBe 1
            at(x = 200, y = 400) shouldLookLike AccountColor
            back.letGo()
            repeat(3) {
                withFrameNanos {}
                withClue("the page it uncovers, as it comes") {
                    at(x = 1, y = 400) shouldNotLookLike AccountColor.behind()
                }
            }
            rest()
            navigation.currentScreen shouldBe Account
            at(x = 1, y = 400) shouldLookLike AccountColor
        }
    }

    @Test
    fun `swiped down, the page shows the one behind it, and goes back once it's 80 dp down`() {
        dark = true
        play {
            finger(MotionEvent.ACTION_DOWN, y = 200)
            (210..400 step 10).forEach { y -> finger(MotionEvent.ACTION_MOVE, y) }
            rest()

            // then: 80 dp down, with the line that parts it from the page behind
            at(x = 200, y = 78) shouldLookLike MainColor.behindInDark()
            at(x = 200, y = 80) shouldLookLike CardDark
            at(x = 200, y = 84) shouldLookLike AccountColor
            at(x = 0, y = 400) shouldLookLike AccountColor

            finger(MotionEvent.ACTION_UP, y = 400)
            navigation.currentScreen shouldBe MainScreen
            rest()
            at(x = 200, y = 400) shouldLookLike MainColor
        }
    }

    @Test
    fun `swiped down on a page with a step to go back to, it shows nothing behind it, and stays`() {
        accountStepsBack = true
        play {
            finger(MotionEvent.ACTION_DOWN, y = 200)
            (210..400 step 10).forEach { y -> finger(MotionEvent.ACTION_MOVE, y) }
            rest()
            at(x = 200, y = 84) shouldLookLike AccountColor

            finger(MotionEvent.ACTION_UP, y = 400)
            rest()
            taken shouldContainExactly listOf(Account)
            at(x = 200, y = 1) shouldLookLike AccountColor
        }
        composed shouldContainExactly listOf(Account)
    }

    @Test
    fun `swiped down on a page opened from outside, its own step goes back, and then nothing moves`() {
        // given: an editor a widget opened, its number keys up
        navigation.resetBackStack()
        navigation.navigateTo(Account)
        accountStepsBack = true
        play {
            finger(MotionEvent.ACTION_DOWN, y = 200)
            (210..400 step 10).forEach { y -> finger(MotionEvent.ACTION_MOVE, y) }
            rest()
            at(x = 200, y = 76) shouldNotLookLike AccountColor
            at(x = 200, y = 84) shouldLookLike AccountColor

            finger(MotionEvent.ACTION_UP, y = 400)
            rest()
            taken shouldContainExactly listOf(Account)
            at(x = 200, y = 1) shouldLookLike AccountColor

            // when: the keys are down, and there's no page to go back to
            accountStepsBack = false
            rest()
            finger(MotionEvent.ACTION_DOWN, y = 200)
            (210..400 step 10).forEach { y -> finger(MotionEvent.ACTION_MOVE, y) }
            rest()

            // then
            at(x = 200, y = 1) shouldLookLike AccountColor
            finger(MotionEvent.ACTION_UP, y = 400)
            navigation.currentScreen shouldBe Account
            back.left shouldBe 0
        }
    }

    @Test
    fun `a page that takes another's place comes over it, which stays still under it`() {
        navigation.navigateTo(Transaction)
        play {
            navigation.back()
            navigation.navigateTo(Plan)
            // The plan's page rises: over its top, there's the transaction's, dimmed.
            repeat(ReplacingFrames) {
                withFrameNanos {}
                val top = Color(at(x = 200, y = 1))
                withClue("$it frames in, at the top: $top") { (top.blue > top.green * 2) shouldBe true }
            }
            rest()
            at(x = 200, y = 1) shouldLookLike PlanColor
        }
    }

    @Test
    fun `in dark, a line in the panels' grey parts the page from the one behind`() {
        dark = true
        play {
            back.hold(1f)
            rest()

            at(x = 34, y = 400) shouldLookLike CardDark
            at(x = 38, y = 400) shouldLookLike AccountColor
            at(x = 200, y = 45) shouldLookLike CardDark
        }
    }

    private var mainTakesBack = true
    private var accountTakesBack = false
    private var accountStepsBack by mutableStateOf(false)
    private var dark = false
    private lateinit var view: View

    // Plays the pages, and [steps] once they're at rest.
    private fun play(steps: suspend () -> Unit) {
        var done = false
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        paparazzi.gif(start = 0, end = PlayMillis, fps = Fps) {
            view = LocalView.current
            LaunchedEffect(Unit) {
                rest()
                steps()
                done = true
            }
            CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides back) {
                NivyMaterial3Theme(dark = dark) {
                    NavigationRoot(navigation) { screen -> PlainPage(checkNotNull(screen)) }
                }
            }
        }
        withClue("the steps were done by the last frame") { done shouldBe true }
    }

    @Composable
    private fun PlainPage(screen: Screen) {
        DisposableEffect(Unit) {
            composed += screen
            onDispose {
                gone += screen
                statusBars -= screen
            }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_START) { started += screen }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumed += screen }
        val hasStatusBar = LocalPageHasStatusBar.current
        SideEffect { statusBars[screen] = hasStatusBar }
        val takesBack = screen == MainScreen && mainTakesBack || screen == Account && accountTakesBack
        BackHandler(enabled = takesBack) { taken += screen }
        PageStepBackHandler(enabled = screen == Account && accountStepsBack) { taken += screen }
        val color = when (screen) {
            MainScreen -> MainColor
            is TransactionsScreen -> AccountColor
            Plan -> PlanColor
            else -> TransactionColor
        }
        Box(Modifier.fillMaxSize().background(color))
    }

    private fun underStatusBar(): List<Screen> = statusBars.filterValues { it() }.keys.toList()

    private suspend fun frames(count: Int) = repeat(count) { withFrameNanos {} }

    private suspend fun rest() = frames(RestFrames)

    // The finger on the middle of the page, [y] dp down it, for a frame.
    private suspend fun finger(action: Int, y: Int) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, 400f, y * 2f, 0)
        view.dispatchTouchEvent(event)
        event.recycle()
        withFrameNanos {}
    }

    // The time until the page [looks] so, frame by frame.
    private suspend fun millisTo(looks: () -> Boolean): Int {
        val start = frames
        while (!looks()) withFrameNanos {}
        return (frames - start) * MillisPerSecond / Fps
    }

    // The last frame's pixel, [x] and [y] in dp.
    private fun at(x: Int, y: Int): Int = frame.getRGB(x * 2, y * 2)

    private infix fun Int.shouldLookLike(color: Color) =
        withClue("${Integer.toHexString(this)}, for ${Integer.toHexString(color.toArgb())}") {
            colorDistance(this, color.toArgb()) shouldBeLessThan Rounding
        }

    private infix fun Int.shouldNotLookLike(color: Color) =
        withClue(Integer.toHexString(this)) { looksLike(color) shouldBe false }

    private fun Int.looksLike(color: Color) = colorDistance(this, color.toArgb()) < Rounding

    // Behind a page held back: 20% black over it in light, and 60% in dark.
    private fun Color.behind() = Color(red * 0.8f, green * 0.8f, blue * 0.8f)
    private fun Color.behindInDark() = Color(red * 0.4f, green * 0.4f, blue * 0.4f)

    private companion object {
        val Account = TransactionsScreen(accountId = UUID.randomUUID())
        val Transaction = EditTransactionScreen(initialTransactionId = null, type = TransactionType.EXPENSE)
        val Plan = EditPlannedScreen(plannedPaymentRuleId = null, type = TransactionType.EXPENSE)
        val MainColor = Color(0xFFC04040)
        val AccountColor = Color(0xFF40C040)
        val TransactionColor = Color(0xFF4040C0)
        val PlanColor = Color(0xFFC0C040)

        const val Fps = 50
        const val RestFrames = 16
        const val BackToMainFrames = 3
        const val ReplacingFrames = 6
        const val PlayMillis = 3_000L
        const val MillisPerSecond = 1_000
        const val Rounding = 12
    }
}

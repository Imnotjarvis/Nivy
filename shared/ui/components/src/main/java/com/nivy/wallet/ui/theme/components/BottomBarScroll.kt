package com.nivy.wallet.ui.theme.components

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.shapes.AppBottomBar
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.sign

// The bottom bar hiding as the page under it scrolls, in a file of its own: TabsBottomBar.kt holds
// the bar, its tabs, its menu and its +.

/** How far the page scrolls down before the bar hides: hiding needs intent. */
private val HideAfter = 24.dp

/** How far the page scrolls up before the bar comes back: coming back should be quick. */
private val ShowAfter = 12.dp

/**
 * Whether the bottom bar shows over a page that scrolls, as Material's bottom bars do: it hides as
 * the page scrolls down and comes back as it scrolls up. The page's scrolling reaches it through
 * [connection]; [hiddenFraction] is how far the bar has gone, for the bar ([TabsBottomBar]), its +
 * ([BottomBarFab]) and the message above it ([BottomBarMessage]) to slide by.
 */
@Stable
class BottomBarScroll internal constructor(density: Density) {
    private val hideAfter = with(density) { HideAfter.toPx() }
    private val showAfter = with(density) { ShowAfter.toPx() }

    // How far the page has scrolled since it last turned, in px: down below 0, up above it.
    private var travel = 0f

    private val fraction = Animatable(0f)

    /** Whether the bar shows: not once the page has scrolled far enough down, until it comes back. */
    var shown by mutableStateOf(true)
        private set

    /** How far the bar has gone, from 0, shown, to 1, hidden, as it slides: read it as it's drawn. */
    val hiddenFraction: Float
        get() = fraction.value

    /** While true, as while a menu the bar opens is open, the bar shows: nothing hides it. */
    var keepShown: Boolean
        get() = kept
        set(value) {
            kept = value
            if (value) show()
        }
    private var kept by mutableStateOf(false)

    // While a screen reader explores the screen by touch, as TalkBack does, the bar shows: controls
    // don't vanish under it.
    internal var touchExploration: Boolean
        get() = exploring
        set(value) {
            exploring = value
            if (value) show()
        }
    private var exploring by mutableStateOf(false)

    /**
     * Reads what the page scrolled: the bar hides once the page has gone 24 dp down, and comes back
     * once it has gone 12 dp up, counted from where it last turned. A page that can't scroll
     * doesn't hide it; pulled down past its top, the bar comes back at once.
     */
    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            scrolled(consumed.y, available.y)
            return Offset.Zero
        }
    }

    /** Shows the bar at once, and counts the page's scrolling from here. */
    fun show() {
        travel = 0f
        shown = true
    }

    private fun scrolled(consumed: Float, available: Float) {
        if (keepShown || touchExploration) return
        if (consumed == 0f) {
            // Pulled down past the top, which the page can't scroll: the bar comes back.
            if (available > 0f) show()
            return
        }
        if (sign(consumed) != sign(travel)) travel = 0f
        travel += consumed
        if (travel <= -hideAfter) shown = false
        if (travel >= showAfter) shown = true
    }

    // Slides the bar as it hides and shows, in the app's 200 ms: leaving with Material's accelerate
    // easing, it speeds away; arriving with its decelerate easing, it settles. Turned midway, it
    // goes back from where it is.
    internal suspend fun slide() {
        snapshotFlow { shown }.collectLatest { showing ->
            val target = if (showing) 0f else 1f
            if (fraction.value != target) fraction.animateTo(target, if (showing) ShowSpec else HideSpec)
        }
    }
}

/**
 * A [BottomBarScroll] for the screen it's remembered on: in its density, sliding the bar as it
 * hides and shows. While TalkBack explores by touch, as the system's accessibility settings say
 * and as they change, the bar doesn't hide.
 */
@Composable
fun rememberBottomBarScroll(): BottomBarScroll {
    val density = LocalDensity.current
    val bar = remember(density) { BottomBarScroll(density) }
    val context = LocalContext.current
    DisposableEffect(bar, context) {
        val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        bar.touchExploration = accessibility?.isTouchExplorationEnabled == true
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { bar.touchExploration = it }
        accessibility?.addTouchExplorationStateChangeListener(listener)
        onDispose { accessibility?.removeTouchExplorationStateChangeListener(listener) }
    }
    LaunchedEffect(bar) { bar.slide() }
    return bar
}

/**
 * How far the bar slides down to be off the screen, in px: its height; the classic bar's hairline,
 * or the island's margin under it and its shadow above it; and the navigation bar under them, each
 * in whole px as the bar is laid out. Its + slides as far, and the message above it too, but for the
 * navigation bar.
 */
@Composable
internal fun hidingDistance(): Float {
    val density = LocalDensity.current
    val past = when (AppBottomBar.style) {
        BottomBarStyle.PILL -> 0.dp
        BottomBarStyle.CLASSIC -> ClassicHairline
        BottomBarStyle.ISLAND -> IslandInset + IslandShadowReach
    }
    val bar = with(density) { BarHeight.roundToPx() + past.roundToPx() }
    return (bar + WindowInsets.navigationBars.getBottom(density)).toFloat()
}

// How far the island's shadow reaches above it: half its elevation. With the island's top at the
// screen's edge, its shadow would still show along it; the pill's tray sits 8 dp inside its bar.
private val IslandShadowReach = MessageElevation / 2

/** Slides what it's on down [distance], in px, times [hiddenFraction], as it's drawn: taps follow it. */
internal fun Modifier.slideOff(distance: Float, hiddenFraction: () -> Float): Modifier =
    graphicsLayer { translationY = distance * hiddenFraction() }

// The app's 200 ms: leaving, Material's accelerate easing; arriving, its decelerate easing.
private val HideSpec = tween<Float>(appearTween<Float>().durationMillis, easing = FastOutLinearInEasing)
private val ShowSpec = tween<Float>(appearTween<Float>().durationMillis, easing = LinearOutSlowInEasing)

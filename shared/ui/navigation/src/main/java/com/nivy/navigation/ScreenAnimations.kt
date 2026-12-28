package com.nivy.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.DeferredAnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.DeferredTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberDeferredTransition
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import com.nivy.design.system.colors.isLight
import com.nivy.design.system.motion.AppearRiseFraction
import com.nivy.design.system.motion.CoveredDimAlpha
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.motion.leaveTween
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.design.system.shapes.cornerReach
import com.nivy.design.system.shapes.smoothCorners
import com.nivy.design.utils.LocalPageHasStatusBar
import com.nivy.design.utils.blockTouches
import com.nivy.design.utils.thenIf

/**
 * The current screen. A screen opening rises a little from below as it fades in, over the one it
 * covers, which stays still, dims and takes no touches meanwhile; going back, it sinks as it fades
 * out, off the one it uncovers. Other changes are instant.
 *
 * Back, held or swiped down (BackPreview, SwipeBack), shows the screen it leads to before it's let
 * go: behind this one, which shrinks or comes down, dimmed. Let go, this one leaves from there.
 */
@Composable
internal fun AnimatedScreens(
    navigation: Navigation,
    content: @Composable (Page) -> Unit,
) {
    val page = navigation.page
    val pages = remember { DeferredTransitionState(page) }
    if (pages.targetState != page) pages.animateTo(page)

    rememberDeferredTransition(pages, label = "screens").DeferredAnimatedContent(
        transitionSpec = {
            ContentTransform(
                targetContentEnter = EnterTransition.None,
                initialContentExit = ExitTransition.None,
                // Over the pages it was opened from, whichever way it goes.
                targetContentZIndex = targetState.depth.toFloat(),
                sizeTransform = null,
            )
        },
    ) { shown ->
        AnimatedPage(
            navigation = navigation,
            page = shown,
            showBehind = { pages.defer(it ?: shown) },
        ) {
            content(shown)
        }
    }
}

// [page] as it comes, is there and goes, or waits behind the one that's shown while Back is held.
// While it's shown, [showBehind] takes the page to show behind it, or null for none.
@Composable
private fun AnimatedVisibilityScope.AnimatedPage(
    navigation: Navigation,
    page: Page,
    showBehind: (Page?) -> Unit,
    content: @Composable () -> Unit,
) {
    val shown = transition.targetState == EnterExitState.Visible
    // Taken before what's on the page takes Back, so that its dialogs come first.
    val preview = rememberBackPreview(enabled = shown && !navigation.backStackEmpty()) { navigation.back() }
    val swipe = rememberScreenSwipeBack(navigation)
    if (shown) {
        val held by remember { derivedStateOf { preview.held || swipe.offsetPx > 0f } }
        val behind = navigation.pageBehind
        val currentShowBehind by rememberUpdatedState(showBehind)
        LaunchedEffect(held, behind) { currentShowBehind(behind.takeIf { held }) }
        val clockPx = with(LocalDensity.current) { ClockCenter.toPx() }
        val offClock by remember(clockPx) {
            derivedStateOf { preview.progress > HeldBackOffClock || swipe.offsetPx > clockPx }
        }
        LaunchedEffect(offClock) { navigation.drawnBack = page.takeIf { offClock } }
    }

    val animation = navigation.animation
    val progress = screenProgress(animation)
    // On top, coming or going; a page it covers or uncovers stays still under it. So does one that
    // another took the place of: as deep, but covered.
    val covered = remember(shown) { !shown && animation == ScreenAnimation.Opening }
    val onTop = when {
        shown -> animation == ScreenAnimation.Opening
        covered -> page.depth > navigation.page.depth
        else -> page.depth >= navigation.page.depth
    }
    val colors = MaterialTheme.colorScheme
    val dim = if (colors.isLight()) BehindDimAlphaLight else BehindDimAlphaDark
    Box(
        modifier = Modifier
            .thenIf(!shown) { blockTouches() }
            // What's under it dims as it's covered, and brightens as it's uncovered; held back, it's
            // dimmer than this page by the same all along.
            .drawBehind {
                val covering = progress.value
                val alpha = when {
                    preview.progress > 0f || swipe.offsetPx > 0f -> when {
                        shown -> dim
                        animation == null -> 0f
                        else -> dim * covering
                    }
                    onTop && covering < 1f -> CoveredDimAlpha * covering
                    else -> 0f
                }
                if (alpha > 0f) drawRect(Color.Black, alpha = alpha)
            },
        propagateMinConstraints = true,
    ) {
        Box(
            modifier = Modifier
                .thenIf(onTop) { risesAndSinks(animation, progress) }
                .thenIf(page.screen.swipesBack) { swipeBack(swipe, dragAnywhere = true) }
                .shrinksBack(preview)
                .thenIf(!colors.isLight()) { pageEdge(colors.surfaceVariant, preview, swipe) },
            propagateMinConstraints = true,
        ) {
            // A page behind isn't there yet, and one leaving is gone: Back isn't theirs, and what a page
            // does as it's shown waits.
            val lifecycle = rememberLifecycleOwner(
                maxLifecycle = if (shown) Lifecycle.State.RESUMED else Lifecycle.State.CREATED,
            )
            CompositionLocalProvider(
                LocalLifecycleOwner provides lifecycle,
                LocalPageHasStatusBar provides { navigation.hasStatusBar(page) },
                content = content,
            )
        }
    }
}

// Back, as Back does it: a dialog open on the screen closes first. Left, the screen sinks on from
// where the finger let it go.
@Composable
private fun rememberScreenSwipeBack(navigation: Navigation): SwipeBack {
    val onBack = rememberOnBack()
    return rememberSwipeBack(
        // A page opened from outside has none to go back to, but its own steps, an editor's number keys say.
        canGoBack = { !navigation.backStackEmpty() || navigation.pageSteps > 0 },
        goBack = {
            val shown = navigation.currentScreen
            onBack()
            navigation.currentScreen != shown
        },
    )
}

// Main, the app's home, has nowhere to go back to, and Home pulls down for its search.
private val Screen?.swipesBack: Boolean get() = this != null && this !is MainScreen

// From 0 to 1 as a screen enters, from 1 to 0 as it leaves; animated only when [animation] is, and
// part of the screen's transition, so a screen leaving, or covered, is kept until it's done.
@Composable
private fun AnimatedVisibilityScope.screenProgress(animation: ScreenAnimation?): State<Float> =
    transition.animateFloat(
        transitionSpec = {
            when (animation) {
                ScreenAnimation.Opening -> appearTween()
                ScreenAnimation.Closing -> leaveTween()
                null -> snap()
            }
        },
        label = "screen",
    ) { state -> if (state == EnterExitState.Visible) 1f else 0f }

// Rises into its place as it fades in, and sinks as it fades out; with no [animation], it's gone at once.
private fun Modifier.risesAndSinks(animation: ScreenAnimation?, progress: State<Float>) = graphicsLayer {
    translationY = (1f - progress.value) * AppearRiseFraction * size.height
    alpha = if (animation == null) 0f else progress.value
}

// Held back, it shrinks to 90%, toward the edge the finger goes to, short of it by 8 dp, on rounded
// corners: Android's measures for a page going back.
private fun Modifier.shrinksBack(preview: BackPreview) = graphicsLayer {
    val back = preview.progress
    val scale = 1f - back * (1f - HeldBackScale)
    scaleX = scale
    scaleY = scale
    translationX = preview.side * back * (size.width * (1f - HeldBackScale) / 2 - HeldBackMargin.toPx())
    shape = smoothCorners(AppCornerRadius.value * back)
    clip = back > 0f
}

// In dark, a page is as black as the one behind it: a line in the panels' grey parts them, as it does a
// sheet from its page. Swiped down, only along the top: the rest lies on the screen's own edges.
private fun Modifier.pageEdge(color: Color, preview: BackPreview, swipe: SwipeBack) = drawWithContent {
    drawContent()
    val back = preview.progress
    if (back == 0f && swipe.offsetPx == 0f) return@drawWithContent
    val line = PageEdge.toPx()
    val radius = if (back > 0f) AppCornerRadius.value * back else swipe.corner(density = this)
    clipRect(bottom = if (back > 0f) size.height else maxOf(cornerReach(radius).toPx(), line)) {
        // Its outer half is outside the page, which is clipped to its corners.
        drawOutline(smoothCorners(radius).createOutline(size, layoutDirection, this), color, style = Stroke(line * 2))
    }
}

private const val HeldBackScale = 0.9f
private val HeldBackMargin = 8.dp
private val PageEdge = 2.dp

// How far a page draws back before the middle of the status bar, its clock, is over the page behind.
private const val HeldBackOffClock = 0.5f
private val ClockCenter = 20.dp

// How much darker than the page held back the one behind it is: Android's, on white; on black more, or
// what shows of it would seem part of the page in front.
private const val BehindDimAlphaLight = 0.2f
private const val BehindDimAlphaDark = 0.6f

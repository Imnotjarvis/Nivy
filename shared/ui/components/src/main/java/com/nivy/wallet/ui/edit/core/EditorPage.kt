package com.nivy.wallet.ui.edit.core

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.glass.glassPage
import com.nivy.design.system.glass.glassPane
import com.nivy.design.system.motion.AppearRiseFraction
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.shapes.ShapeTop
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.design.utils.blockTouches
import com.nivy.design.utils.consumeClicks
import com.nivy.design.utils.hideKeyboard
import com.nivy.design.utils.keyboardHeight
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.design.utils.thenIf
import com.nivy.design.utils.uncoveredNavigationBar
import com.nivy.navigation.PageStepBackHandler
import com.nivy.ui.R
import com.nivy.wallet.ui.component.amount.AmountFigure
import com.nivy.wallet.ui.component.amount.NumberKeys
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.ui.theme.components.BarRoom
import com.nivy.wallet.ui.theme.components.MainActionBar
import com.nivy.wallet.ui.theme.components.PageEnd
import com.nivy.wallet.ui.theme.components.PageHeaderTop
import com.nivy.wallet.ui.theme.components.topOutline
import com.nivy.wallet.ui.theme.modal.ModalPositiveButton
import kotlin.math.roundToInt

/**
 * An editor's page: its [toolbar], its amount, its [text], which is its title and description, and the
 * rest of what it has as [rows] on one panel ([EditorRow]). [mainAction] stays at its foot, over the
 * phone's keyboard while the title is typed.
 *
 * A tap on the amount types it in place ([typing]), on number keys docked at the foot as the phone's
 * keyboard is: they rise and sink as the sheets do, and the page under them still scrolls. Once Enter
 * takes the amount, [onEnter] asks for what's next. Back closes the keys before it leaves the page, and
 * so does the title as it's typed; whatever else is tapped closes them first ([AmountTyping.closing]).
 *
 * [underAmount] is the line under the amount, as a transfer's in the other currency; while a sum is
 * typed, what it comes to is there instead.
 */
@Composable
fun BoxWithConstraintsScope.EditorPage(
    typing: AmountTyping,
    onEnter: () -> Unit,
    toolbar: @Composable () -> Unit,
    text: @Composable ColumnScope.() -> Unit,
    mainAction: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    underAmount: () -> String? = { null },
    rows: @Composable ColumnScope.() -> Unit,
) {
    val keys = rememberDockedKeys(typing)

    KeysOrKeyboard(typing)
    PageStepBackHandler(enabled = typing.isOpen, onBack = typing::close)

    Column(
        modifier = modifier
            .fillMaxSize()
            // What scrolls here is what the number keys' sheet shows through its glass.
            .glassPage()
            .verticalScroll(scrollState)
            .statusBarsPadding()
    ) {
        Spacer(Modifier.height(PageHeaderTop))
        toolbar()
        Spacer(Modifier.height(20.dp))
        EditorAmount(typing = typing, keys = keys, scrollState = scrollState, underAmount = underAmount)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.onFocusChanged { if (it.hasFocus) typing.close() }) { text() }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.panelPiece(PanelPiece.Alone, MaterialTheme.colorScheme.surfaceVariant)) { rows() }
        RoomAtFoot(keys)
    }

    MainAction(mainAction)

    DockedKeys(typing = typing, keys = keys, onEnter = { if (typing.enter()) onEnter() })
}

/** How the docked keys lie over the page: how far they've come up, from 0 to 1, and how tall they are. */
@Stable
private class DockedKeysPlace(private val progress: State<Float>) {
    var height by mutableIntStateOf(0)

    val shown: Boolean by derivedStateOf { progress.value > 0f }

    /** How much of the page's foot they cover, in pixels: more as they come up, less as they go. */
    val covered: Int get() = (progress.value * height).roundToInt()

    /** Read as the keys' glass is drawn, which is drawn again as they come and go. */
    val moving: () -> Unit = { progress.value }

    /** As the sheets come and go: rising a little as they fade in, sinking as they fade out. */
    val motion = Modifier.graphicsLayer {
        translationY = (1f - progress.value) * AppearRiseFraction * size.height
        alpha = progress.value
    }
}

@Composable
private fun rememberDockedKeys(typing: AmountTyping): DockedKeysPlace {
    val progress = animateFloatAsState(if (typing.isOpen) 1f else 0f, appearTween(), label = "keys")
    return remember { DockedKeysPlace(progress) }
}

// The number keys and the phone's keyboard are never up together.
@Composable
private fun KeysOrKeyboard(typing: AmountTyping) {
    val focus = LocalFocusManager.current
    val view = LocalView.current
    LaunchedEffect(typing.isOpen) {
        if (typing.isOpen) {
            focus.clearFocus()
            hideKeyboard(view)
        }
    }
}

/**
 * The amount, the same figure typed or not, so nothing moves as the keys come up. While it's typed it
 * stays in sight above them: the page scrolls to it, and to the end of one on many lines.
 */
@Composable
private fun EditorAmount(
    typing: AmountTyping,
    keys: DockedKeysPlace,
    scrollState: ScrollState,
    underAmount: () -> String?,
) {
    val typed = typing.shown
    var place by remember { mutableStateOf(Rect.Zero) }
    val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current)
    val apart = with(LocalDensity.current) { 16.dp.toPx() }
    LaunchedEffect(typing.isOpen, typed.text, place, keys.height) {
        if (!typing.isOpen || keys.height == 0) return@LaunchedEffect
        val toItsTop = place.top - apart
        val toItsEnd = statusBar + place.bottom + apart + keys.height - scrollState.viewportSize
        val inSight = minOf(scrollState.value.toFloat(), toItsTop).coerceAtLeast(maxOf(toItsEnd, 0f)).roundToInt()
        if (inSight != scrollState.value) scrollState.animateScrollTo(inSight, appearTween())
    }

    Column(Modifier.onPlaced { place = it.boundsInParent() }) {
        AmountFigure(
            // The ripple goes 8 dp past the page's text edge.
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClick = typing::open)
                .padding(horizontal = 8.dp),
            typed = typed,
            unit = typing.currency,
            typing = typing.isOpen,
            hidden = typing.isHidden,
            textAlign = TextAlign.Start,
            emptyAmount = typing.emptyAmount,
        )
        val under = underAmount()
        if (under != null && !typed.isSum) {
            Text(
                modifier = Modifier.padding(horizontal = 24.dp),
                text = under,
                style = MaterialTheme.typography.numberBodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

// At the page's foot, over the phone's keyboard while the title is typed.
@Composable
private fun BoxWithConstraintsScope.MainAction(action: @Composable () -> Unit) {
    MainActionBar(bottomInset = keyboardOrNavigationBar(), action = action)
}

// The number keys at the page's foot, as the phone's keyboard is, with Enter under them. The page isn't
// dimmed: it's still there to scroll and to tap.
@Composable
private fun BoxScope.DockedKeys(typing: AmountTyping, keys: DockedKeysPlace, onEnter: () -> Unit) {
    if (!typing.isOpen && !keys.shown) return

    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .matchParentSize()
            .then(keys.motion)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { keys.height = it.height }
                // Closing, they take no more taps.
                .thenIf(!typing.isOpen) { blockTouches() }
                .clip(ShapeTop)
                .topOutline(colors.surfaceVariant)
                .glassPane(colors.surface, ShapeTop, rim = false, moving = keys.moving)
                .consumeClicks(rememberInteractionSource())
                .navigationBarsPadding()
        ) {
            Spacer(Modifier.height(12.dp))
            NumberKeys(onKey = typing::press, hasSeparator = typing.shown.takesDecimals)
            ModalPositiveButton(
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(horizontal = 24.dp)
                    .padding(top = 12.dp, bottom = 16.dp),
                text = stringResource(R.string.enter),
                iconStart = R.drawable.ic_check,
                onClick = onEnter,
            )
        }
    }
}

// The last row scrolls clear of the main action, and of the number keys while they're up. Those are
// followed as the page is laid out, so that it doesn't recompose as they come and go.
@Composable
private fun RoomAtFoot(keys: DockedKeysPlace) {
    val underMainAction = BarRoom + keyboardOrNavigationBar()
    Layout { _, _ -> layout(0, maxOf(underMainAction.roundToPx(), keys.covered + PageEnd.roundToPx())) {} }
}

@Composable
private fun keyboardOrNavigationBar(): Dp = keyboardHeight() + uncoveredNavigationBar()

package com.nivy.wallet.ui.theme.modal

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivy.design.utils.LocalScreenSize
import com.nivy.design.utils.PageDim
import com.nivy.design.utils.blockTouches
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.design.utils.keyboardHeight
import com.nivy.design.utils.consumeClicks
import com.nivy.design.utils.densityScope
import com.nivy.design.utils.hideKeyboard
import com.nivy.design.utils.isKeyboardVisible
import com.nivy.design.utils.thenIf
import com.nivy.design.utils.uncoveredNavigationBar
import com.nivy.navigation.rememberBackPreview
import com.nivy.navigation.rememberSwipeBack
import com.nivy.navigation.swipeBack
import com.nivy.wallet.ui.theme.components.CloseButton
import com.nivy.wallet.ui.theme.components.sheetBack
import com.nivy.wallet.ui.theme.components.topOutline
import com.nivy.design.system.colors.gradientCutBackgroundTop
import com.nivy.design.system.colors.isLight
import com.nivy.design.system.motion.AppearRiseFraction
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.motion.leaveTween
import kotlinx.coroutines.delay
import java.util.UUID
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.shapes.ShapeTop

@Composable
fun BoxScope.NivyModal(
    visible: Boolean,
    dismiss: () -> Unit,
    primaryAction: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    secondaryActions: (@Composable () -> Unit)? = null,
    // At its top each time it opens.
    scrollState: ScrollState? = remember(dialogOpening(visible)) { ScrollState(0) },
    includeActionsRowPadding: Boolean = true,
    // A dialog that only waits has nothing to cancel, so it shows no close button.
    closable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val rootView = LocalView.current
    // The keyboard's height follows it as it opens and closes, and the actions above it with it.
    val keyboardShownInsetDp = keyboardHeight()
    // Like a screen: the dialog, sheet and actions together, rises a little as it fades in over
    // what it covers, which dims; closing, faster, it sinks as it fades out.
    val progress = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (visible) appearTween() else leaveTween(),
        label = "modal",
    )
    val shown by remember { derivedStateOf { progress.value > 0f } }
    if (!visible && !shown) return

    // Swiped down, the dialog closes, as Back would close it.
    val swipe = rememberSwipeBack(
        canGoBack = { visible },
        goBack = {
            hideKeyboard(rootView)
            dismiss()
            // One that only waits takes it and stays.
            closable
        },
    )

    // Registered as the dialog opens: Back closes the one opened last first.
    val preview = rememberBackPreview(enabled = visible, onBack = dismiss)

    val colors = MaterialTheme.colorScheme
    // In dark, the sheet and the page it covers are the same black: a line parts them.
    val edge = colors.surfaceVariant.takeUnless { colors.isLight() }
    var sheetHeight by remember { mutableIntStateOf(0) }
    Box(
        modifier
            .fillMaxSize()
            .zIndex(1000f)
            // Swiped down from anywhere on the screen, it's the dialog that comes down, not its page.
            .draggable(swipe.draggable, Orientation.Vertical, onDragStopped = { swipe.release() })
    ) {
        PageDim(
            shown = { progress.value },
            open = visible,
            modifier = Modifier.testTag("modal_outside_blur"),
        ) {
            hideKeyboard(rootView)
            dismiss()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                // Closing, it takes no touches: a second tap on Add would add twice.
                .thenIf(!visible) { blockTouches() }
                .swipeBack(swipe, dragAnywhere = false)
                .graphicsLayer {
                    translationY = (1f - progress.value) * AppearRiseFraction * size.height
                    alpha = progress.value
                }
                .sheetBack(preview, sheetHeight = { sheetHeight }, fill = colors.surface, edge = edge)
        ) {
            var actionsRowHeight by remember { mutableIntStateOf(0) }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 24.dp)
                    .onSizeChanged { sheetHeight = it.height }
                    .thenIf(edge != null) { clip(ShapeTop).topOutline(edge!!) }
                    .background(colors.surface, ShapeTop)
                    .consumeClicks(rememberInteractionSource())
                    .thenIf(scrollState != null) {
                        verticalScroll(scrollState!!)
                    }
                    .zIndex(1000f)
            ) {
                content()

                // Bottom padding
                if (includeActionsRowPadding) {
                    Spacer(Modifier.height(densityScope { actionsRowHeight.toDp() }))
                }

                Spacer(Modifier.height(keyboardShownInsetDp))
            }

            ModalActionsRow(
                keyboardShownInsetDp = keyboardShownInsetDp,
                navBarPadding = uncoveredNavigationBar(),
                onHeightChanged = {
                    actionsRowHeight = it
                },
                onClose = {
                    hideKeyboard(rootView)
                    dismiss()
                }.takeIf { closable },
                secondaryActions = secondaryActions,
                primaryAction = primaryAction
            )
        }
    }
}

/**
 * A dialog's [data] as it shows it: the last that wasn't null. A dialog closed by clearing its data
 * keeps showing it while it fades out, instead of emptying as it goes.
 */
@Composable
fun <T : Any> dialogData(data: T?): T? = dialogData(data, visible = data != null)

/**
 * A dialog's [data] as it shows it, for data its page changes, rather than clears, as the dialog closes:
 * as it was when the dialog was last [visible].
 */
@Composable
fun <T> dialogData(data: T, visible: Boolean): T {
    val kept = remember { Kept(data) }
    if (visible) kept.value = data
    return kept.value
}

private class Kept<T>(var value: T)

/**
 * One opening of a dialog, to remember what's typed or chosen in it by: another each time it opens, and
 * on another [restart] while it's open, so that it starts anew; the same while it fades out, so that it stays
 * as it was left. It's the same too once the page is drawn anew under a dialog that's still open, as the app
 * is unlocked or Android recreates the page: what such a dialog has is still there with [retainState].
 */
@Composable
fun dialogOpening(visible: Boolean, restart: Any? = null): UUID =
    dialogData(retain(visible, restart) { UUID.randomUUID() }, visible)

/**
 * What's typed or chosen in a dialog, or whether its page has it open: [initial] at first, and again on other
 * [keys], and still there once the page is drawn anew.
 */
@Composable
fun <T> retainState(vararg keys: Any?, initial: () -> T): MutableState<T> = retain(*keys) { stateOf(initial()) }

private fun <T> stateOf(value: T): MutableState<T> = mutableStateOf(value)

/**
 * Puts the cursor in a dialog's [field] as it opens, which brings the keyboard up: once, and not again as the
 * dialog is drawn anew ([dialogOpening]).
 */
@Composable
internal fun FocusAsOpened(field: FocusRequester) {
    var done by retainState { false }
    LaunchedEffect(Unit) {
        if (!done) field.requestFocus()
        done = true
    }
}

/**
 * Scrolls a dialog to its end once the keyboard is open, for the field there, which the keyboard would
 * cover, and again as [typed], what's in it, takes another line. A field higher up is in sight as it is:
 * while it's the one typed in, [typing] is false.
 */
@Composable
fun ScrollToEndAsTyped(scrollState: ScrollState, typing: Boolean = true, typed: String = "") {
    val keyboardShown = isKeyboardVisible()
    LaunchedEffect(keyboardShown, typing, typed) {
        if (keyboardShown && typing) {
            delay(200)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }
}

@Suppress("ParameterNaming")
@Composable
private fun ModalActionsRow(
    keyboardShownInsetDp: Dp,
    navBarPadding: Dp,

    onHeightChanged: (Int) -> Unit,

    // Null for a dialog that can't be closed: no close button then.
    onClose: (() -> Unit)?,
    secondaryActions: (@Composable () -> Unit)? = null,
    primaryAction: @Composable () -> Unit
) {
    val screenSize = LocalScreenSize.current
    // The × and the main action on the sheet's color, with no line drawn through them.
    Row(
        modifier = Modifier
            .onSizeChanged {
                onHeightChanged(it.height)
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)

                val systemOffsetBottom = keyboardShownInsetDp.toPx()
                val y = screenSize.height - placeable.height - systemOffsetBottom

                layout(placeable.width, placeable.height) {
                    placeable.place(
                        0,
                        y.roundToInt()
                    )
                }
            }
            .gradientCutBackgroundTop(
                pure = MaterialTheme.colorScheme.surface,
                density = LocalDensity.current,
                endY = 16.dp
            )
            .padding(top = 8.dp, bottom = 12.dp)
            .padding(bottom = navBarPadding)
            .zIndex(1100f)
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(24.dp))

        if (onClose != null) {
            CloseButton(
                modifier = Modifier.testTag("modal_close_button"),
                onClick = onClose
            )
        }

        secondaryActions?.invoke()

        Spacer(Modifier.weight(1f))

        primaryAction()

        Spacer(Modifier.width(24.dp))
    }
}

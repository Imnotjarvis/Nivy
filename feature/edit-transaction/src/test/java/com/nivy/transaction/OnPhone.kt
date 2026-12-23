package com.nivy.transaction

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import kotlinx.coroutines.awaitCancellation
import java.time.LocalDateTime
import java.util.UUID

/** November 7, 2026, noon, in UTC: the clock is stopped on it, so dates read the same on every run. */
internal val November7 = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))

/** What [OnPhone] draws. */
internal typealias OnPhonePage = @Composable BoxWithConstraintsScope.() -> Unit

/** 360 by 740 dp, as many phones are. */
internal val NarrowPhone = phoneAt2x(width = 720, height = 1_480)

/** The same phone with its text twice as large. */
internal val LargeTextPhone = NarrowPhone.copy(fontScale = 2f)

/**
 * The editor on a phone, in the app's [theme], clear of its bars and of its [keyboard] while that's open.
 * A field that's typed in asks for the phone's own keyboard, which the tests' renderer can crash starting:
 * here the asking ends.
 */
@Composable
internal fun OnPhone(
    theme: Theme = Theme.LIGHT,
    keyboard: Dp = 0.dp,
    content: OnPhonePage,
) {
    WithNavigationBar(height = 24.dp, statusBar = 40.dp, keyboard = keyboard) {
        NivyPreview(theme = theme, timeProvider = November7) {
            InterceptPlatformTextInput(interceptor = { _, _ -> awaitCancellation() }) {
                CompositionLocalProvider(
                    LocalSoftwareKeyboardController provides NoKeyboard,
                    // The number keys ask the app for a setting of their own, which a preview doesn't have.
                    LocalInspectionMode provides true,
                ) {
                    content()
                }
            }
        }
    }
}

private object NoKeyboard : SoftwareKeyboardController {
    override fun show() = Unit
    override fun hide() = Unit
}

/** The editor's page showing [state]: a transaction saved already, unless its [screen] opens another. */
@Composable
@NonRestartableComposable
internal fun BoxWithConstraintsScope.Editor(
    state: EditTransactionViewState,
    screen: EditTransactionScreen = state.saved(),
    scrollState: ScrollState = rememberScrollState(),
    onEvent: (EditTransactionViewEvent) -> Unit = {},
) {
    UI(screen = screen, state = state, scrollState = scrollState, onEvent = onEvent)
}

/** One of the editor's sheets over its page showing [state], the one [open] opens. */
@Composable
internal fun BoxWithConstraintsScope.EditorSheet(state: EditTransactionViewState, open: OpenModals.() -> Unit) {
    Editor(state)
    EditTransactionModals(
        open = remember { OpenModals().apply(open) },
        screen = state.saved(),
        state = state,
        onEvent = {},
        afterCategoryChoice = {},
    )
}

private fun EditTransactionViewState.saved() =
    EditTransactionScreen(initialTransactionId = UUID(0, 1), type = transactionType)

/** Types [keys] on the page's number keys as it's first drawn, "12.50+30". */
@Composable
internal fun Typed(keys: String) {
    val root = LocalView.current as RootForTest
    LaunchedEffect(Unit) {
        keys.forEach { key ->
            root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
                .last { node ->
                    SemanticsActions.OnClick in node.config &&
                        node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == key.toString() }
                }
                .let { checkNotNull(it.config[SemanticsActions.OnClick].action)() }
        }
    }
}

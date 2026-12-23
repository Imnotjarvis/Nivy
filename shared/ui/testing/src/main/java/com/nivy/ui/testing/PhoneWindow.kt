package com.nivy.ui.testing

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import kotlinx.coroutines.awaitCancellation

/** What an editor's tests draw on a phone. */
typealias OnPhonePage = @Composable BoxWithConstraintsScope.() -> Unit

/** 360 by 740 dp, as many phones are. */
val NarrowPhone = phoneAt2x(width = 720, height = 1_480)

/** The same phone with its text twice as large. */
val LargeTextPhone = NarrowPhone.copy(fontScale = 2f)

/**
 * A phone's window around a test's [preview], with its bars, and its [keyboard] while that's open. A field
 * that's typed in asks for the phone's own keyboard, which the tests' renderer can crash starting: here the
 * asking ends.
 */
@Composable
fun PhoneWindow(keyboard: Dp = 0.dp, preview: @Composable () -> Unit) {
    WithNavigationBar(height = 24.dp, statusBar = 40.dp, keyboard = keyboard) {
        InterceptPlatformTextInput(interceptor = { _, _ -> awaitCancellation() }) {
            CompositionLocalProvider(
                LocalSoftwareKeyboardController provides NoKeyboard,
                // The number keys ask the app for a setting of their own, which a preview doesn't have.
                LocalInspectionMode provides true,
                content = preview,
            )
        }
    }
}

private object NoKeyboard : SoftwareKeyboardController {
    override fun show() = Unit
    override fun hide() = Unit
}

/** Types [keys] on the page's number keys as it's first drawn, "12.50+30". */
@Composable
fun Typed(keys: String) {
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

/** The phone's Back, for a test to [press] on the page it's given to; what the page doesn't take [leaves] it. */
class PhoneBack(leaves: () -> Unit) : OnBackPressedDispatcherOwner {
    private val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    override val lifecycle: Lifecycle get() = registry
    override val onBackPressedDispatcher = OnBackPressedDispatcher(leaves)

    fun press() = onBackPressedDispatcher.onBackPressed()
}
